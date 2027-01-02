package app.localmind.assistant.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.books.BookShelf
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.data.voice.VoiceRecorder
import app.localmind.assistant.data.voice.VoiceTranscriber
import app.localmind.assistant.domain.books.Status
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteDraft
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.voice.SpeechSegments
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class DictationState { IDLE, LISTENING, WRITING }

/**
 * (1.82) The bubble's Note tab: a note written while you read, with what you're reading as its
 * source. What you type is kept as a draft until you save it; saving keeps the box open for the
 * next one, with Undo.
 */
@HiltViewModel
class QuickNoteViewModel @Inject constructor(
    private val store: NotesStore,
    private val shelf: BookShelf,
    private val recorder: VoiceRecorder,
    private val transcriber: VoiceTranscriber,
    // (2.81) Jots for Write's projects.
    private val writing: app.localmind.assistant.data.write.WritingStore,
    private val writePrefs: app.localmind.assistant.data.write.WritingPrefs
) : ViewModel() {
    /** (2.81) Write's projects a jot can go to, the last changed first. */
    val projects: StateFlow<List<app.localmind.assistant.domain.write.Project>> =
        writing.projects.map { all -> all.filter { it.deletedAt == 0L }.sortedByDescending { it.updatedAt } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** (2.81) The project the next jot goes to, or null for Notes (as before). */
    val jotTo: StateFlow<app.localmind.assistant.domain.write.Project?> =
        combine(writePrefs.jotTo, projects) { id, all -> id?.let { i -> all.firstOrNull { it.id == i } } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** (2.81) Keep a copy in Notes of a jot; off unless you turn it on. */
    val keepCopy: StateFlow<Boolean> = writePrefs.keepCopy

    fun setJotTo(project: String?) = writePrefs.setJotTo(project)

    fun setKeepCopy(on: Boolean) = writePrefs.setKeepCopy(on)

    /** (2.81) A jot just made: where it went, its copy in Notes (if kept), and the words, for Undo. */
    data class Jotted(val project: String, val doc: String, val title: String, val copy: Note?, val draft: NoteDraft)

    private val _jotted = MutableStateFlow<Jotted?>(null)
    val jotted: StateFlow<Jotted?> = _jotted.asStateFlow()

    val reading: StateFlow<NoteSource?> = store.reading

    /** Sources you've noted lately, then books you're reading in SlothBooks that aren't among them. */
    val choices: StateFlow<List<NoteSource>> = combine(store.notes, shelf.books) { notes, books ->
        val recent = NoteRules.recentSources(notes)
        val have = recent.map { NoteRules.fold(it.title).trim() }.toSet()
        recent + books.filter { it.status == Status.READING && NoteRules.fold(it.title).trim() !in have }
            .map { NoteSource(SourceKind.BOOK, it.title) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The newest notes from what you're reading. */
    val latest: StateFlow<List<Note>> = combine(store.notes, store.reading) { notes, r -> NoteRules.latestFrom(notes, r) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** How many notes there are from what you're reading. */
    val count: StateFlow<Int> = combine(store.notes, store.reading) { notes, r -> NoteRules.latestFrom(notes, r, Int.MAX_VALUE).size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _draft = MutableStateFlow(store.draft())
    val draft: StateFlow<NoteDraft> = _draft.asStateFlow()

    private val _dictation = MutableStateFlow(DictationState.IDLE)
    val dictation: StateFlow<DictationState> = _dictation.asStateFlow()
    /** Loudness while listening, 0..1. */
    val level: StateFlow<Float> = recorder.level
    /** (1.88) Seconds recorded so far. */
    val seconds: StateFlow<Int> = recorder.seconds

    private val _piece = MutableStateFlow<Pair<Int, Int>?>(null)
    /** (1.88) While a long recording is written down: (piece, of). */
    val piece: StateFlow<Pair<Int, Int>?> = _piece.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** The note just saved, for Undo. */
    private val _saved = MutableStateFlow<Note?>(null)
    val saved: StateFlow<Note?> = _saved.asStateFlow()

    private var keepDraft: Job? = null
    private var voice: Job? = null

    init {
        // SlothBooks' shelf is read from its file the first time it's wanted.
        viewModelScope.launch { runCatching { shelf.load() } }
    }

    fun setText(text: String) = change { it.copy(text = text.take(NoteRules.MAX_TEXT)) }

    fun setQuote(quote: String) = change { it.copy(quote = quote.take(NoteRules.MAX_QUOTE)) }

    /** The draft before a pasted or selected quote replaced one you hadn't saved, for Undo. */
    private val _replaced = MutableStateFlow<NoteDraft?>(null)
    val replaced: StateFlow<NoteDraft?> = _replaced.asStateFlow()

    /**
     * Text pasted, or selected in another app, becomes the quote. A different quote you hadn't
     * saved isn't lost: Undo brings it back.
     */
    fun pasteQuote(text: String) {
        val t = text.trim().take(NoteRules.MAX_QUOTE)
        if (t.isEmpty()) return
        val before = _draft.value
        if (before.quote.isNotBlank() && before.quote.trim() != t) _replaced.value = before
        setQuote(t)
    }

    fun undoReplace() {
        val before = _replaced.value ?: return
        _replaced.value = null
        change { before }
    }

    fun clearReplaced() {
        _replaced.value = null
    }

    private fun change(edit: (NoteDraft) -> NoteDraft) {
        // Emptied, the box is yours again.
        _draft.value = edit(_draft.value).let { if (it.text.isBlank()) it.copy(outside = false) else it }
        keepDraft?.cancel()
        keepDraft = viewModelScope.launch {
            delay(DRAFT_AFTER_MS)
            store.saveDraft(_draft.value)
        }
    }

    /**
     * (1.84) A line from elsewhere in the bubble (a looked-up word) added to your words.
     * (2.95.10) [outside]: it was read from a photo, so the note is marked as holding outside words.
     */
    fun appendText(line: String, outside: Boolean = false) {
        val l = line.trim()
        if (l.isEmpty()) return
        change { d ->
            val text = d.text.trimEnd().let { if (it.isEmpty()) l else "$it\n$l" }
            d.copy(text = text.take(NoteRules.MAX_TEXT), outside = d.outside || outside)
        }
    }

    fun setReading(source: NoteSource?) = store.setReading(source)

    fun setPage(page: String) {
        reading.value?.let { store.setReading(it.copy(page = page.take(NoteRules.MAX_PAGE))) }
    }

    /** Saves the note with what you're reading as its source; the box empties for the next one. */
    fun save() {
        val d = _draft.value
        if (d.isEmpty) return
        // (2.81) Into a Write project, when one's chosen.
        jotTo.value?.let { jot(it, d); return }
        stopDictation()
        val note = store.add(text = d.text, quote = d.quote, source = reading.value, outside = d.outside)
        if (note.isEmpty) return
        keepDraft?.cancel()
        _draft.value = NoteDraft()
        store.saveDraft(NoteDraft())
        _saved.value = note
    }

    /**
     * (2.81) The words (with the quote and what you're reading) jotted into [p]: a new document in
     * its Notes folder. A copy goes to Notes only when you've asked for one.
     */
    private fun jot(p: app.localmind.assistant.domain.write.Project, d: NoteDraft) {
        stopDictation()
        val source = reading.value
        val text = app.localmind.assistant.domain.write.Jots.text(d.text, d.quote, source?.label.orEmpty(), source?.url.orEmpty())
        val outside = app.localmind.assistant.domain.write.Jots.outside(d.quote, d.outside, source)
        keepDraft?.cancel()
        _draft.value = NoteDraft()
        store.saveDraft(NoteDraft())
        viewModelScope.launch {
            val id = runCatching {
                writing.jot(p.id, app.localmind.assistant.domain.write.Jots.title(System.currentTimeMillis()), text, app.localmind.assistant.domain.write.Jots.FROM_BUBBLE, outside)
            }.getOrNull()
            if (id == null) {
                // Nothing was lost: the words go back in the box.
                _draft.value = d
                store.saveDraft(d)
                _message.value = "Couldn't jot into “${p.title}”. Your words are still here."
                return@launch
            }
            val copy = if (writePrefs.keepCopy.value) store.add(text = d.text, quote = d.quote, source = source, outside = d.outside).takeIf { !it.isEmpty } else null
            _jotted.value = Jotted(p.id, id, p.title, copy, d)
        }
    }

    /** (2.81) The jot taken back (to its project's trash), its copy in Notes too, and the words back in the box. */
    fun undoJot() {
        val j = _jotted.value ?: return
        _jotted.value = null
        viewModelScope.launch { runCatching { writing.unjot(j.project, j.doc) } }
        j.copy?.let { store.remove(it.id, keep = false) }
        _draft.value = j.draft
        store.saveDraft(j.draft)
    }

    fun clearJotted() {
        _jotted.value = null
    }

    /** Takes the note back and puts its words in the box again. */
    fun undoSave() {
        val n = _saved.value ?: return
        _saved.value = null
        store.remove(n.id, keep = false)
        val back = NoteDraft(n.text, n.quote, n.outside)
        _draft.value = back
        store.saveDraft(back)
    }

    fun clearSaved() {
        _saved.value = null
    }

    /**
     * Listens (the caller has the microphone permission) and adds what was said to the note.
     * (1.88) Up to ten minutes, a voice memo: written down on the device in pieces, then the
     * recording is let go (it's only ever in memory).
     */
    fun startDictation() {
        if (_dictation.value != DictationState.IDLE) return
        if (!transcriber.isReadyFor(LANGUAGE)) {
            // (2.86.2) Which one, and that it's this device's: models are kept per device, and a chat
            // model (for talking) isn't the voice model (for hearing).
            _message.value = "Dictation needs ${transcriber.modelNeededFor(LANGUAGE)} on this device (not the chat model): Models → Voice input → Import."
            return
        }
        voice = viewModelScope.launch {
            try {
                _dictation.value = DictationState.LISTENING
                val samples = recorder.record(maxSeconds = SpeechSegments.MEMO_SECONDS)
                if (samples.size < VoiceTranscriber.SAMPLE_RATE / 3) {
                    _message.value = "That was too short to hear anything."
                    return@launch
                }
                _dictation.value = DictationState.WRITING
                val heard = transcriber.transcribeLong(samples, LANGUAGE) { i, n -> _piece.value = (i to n).takeIf { n > 1 } }.trim()
                if (heard.isEmpty()) _message.value = "Didn't catch any words. Try again a little closer."
                else setText(_draft.value.text.trimEnd().let { if (it.isEmpty()) heard else "$it $heard" })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _message.value = "Dictation stopped: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _piece.value = null
                _dictation.value = DictationState.IDLE
            }
        }
    }

    /** Stops listening; what was said is still written down. */
    fun finishDictation() = recorder.stop()

    /** (1.88) Stops listening or writing down and drops the recording; the note is unchanged. */
    fun cancelDictation() = stopDictation()

    private fun stopDictation() {
        if (_dictation.value == DictationState.IDLE) return
        recorder.stop()
        voice?.cancel()
        voice = null
    }

    fun clearMessage() {
        _message.value = null
    }

    override fun onCleared() {
        stopDictation()
        keepDraft?.cancel()
        store.saveDraft(_draft.value)
    }

    companion object {
        private const val DRAFT_AFTER_MS = 400L
        /** Dictation guesses the language (SenseVoice or Whisper, whichever is imported). */
        private const val LANGUAGE = "auto"
    }
}
