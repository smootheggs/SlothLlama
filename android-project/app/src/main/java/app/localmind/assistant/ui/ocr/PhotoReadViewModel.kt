package app.localmind.assistant.ui.ocr

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.ask.AskInbox
import app.localmind.assistant.data.ask.LaunchRequest
import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.data.japanese.JaEntry
import app.localmind.assistant.data.japanese.JaWord
import app.localmind.assistant.data.japanese.JapaneseDictionary
import app.localmind.assistant.domain.japanese.Deinflect
import app.localmind.assistant.data.dictionary.DictionaryEntry
import app.localmind.assistant.data.dictionary.WordLookup
import app.localmind.assistant.data.ocr.TextReader
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.ocr.OcrHit
import app.localmind.assistant.domain.ocr.OcrPage
import app.localmind.assistant.domain.ocr.OcrScript
import app.localmind.assistant.domain.ocr.OcrText
import app.localmind.assistant.domain.persona.ChineseStyle
import app.localmind.assistant.domain.persona.SpeechLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** A line of the photo's text with its reading and gloss, from the offline dictionary. */
data class ReadLine(val text: String, val reading: String, val gloss: String)

/** What a tap picked: the characters [start, end) of line [line], and what the dictionary says. */
data class Picked(val line: Int, val start: Int, val end: Int, val word: String, val lookup: WordLookup?, val ja: JaWord? = null)

/**
 * Read a photo (1.64): the camera or a picked photo, its text found on the device, a tap on a
 * word for its dictionary entry, all its text with readings, and hand-offs to flashcards, Notes or
 * a tutor. The photo is never stored; the text goes on only when you tap.
 */
@HiltViewModel
class PhotoReadViewModel @Inject constructor(
    private val reader: TextReader,
    private val dictionary: ChineseDictionary,
    /** (2.62) For words in Japanese photos. */
    private val japanese: JapaneseDictionary,
    private val flashcards: FlashcardRepository,
    private val notes: NotesStore,
    private val attachments: AttachmentStore,
    private val askInbox: AskInbox,
    styleStore: ChineseStyleStore
) : ViewModel() {

    val style: StateFlow<ChineseStyle> = styleStore.style

    private val _photo = MutableStateFlow<Bitmap?>(null)
    val photo: StateFlow<Bitmap?> = _photo.asStateFlow()

    private val _page = MutableStateFlow<OcrPage?>(null)
    val page: StateFlow<OcrPage?> = _page.asStateFlow()

    private val _script = MutableStateFlow(OcrScript.CHINESE)
    val script: StateFlow<OcrScript> = _script.asStateFlow()
    /** True once the script was chosen by hand (then a new photo keeps it). */
    private var scriptChosen = false

    private val _picked = MutableStateFlow<Picked?>(null)
    val picked: StateFlow<Picked?> = _picked.asStateFlow()

    private val _lines = MutableStateFlow<List<ReadLine>>(emptyList())
    val lines: StateFlow<List<ReadLine>> = _lines.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var readJob: Job? = null

    init {
        viewModelScope.launch { runCatching { dictionary.warmUp() } }
        viewModelScope.launch(Dispatchers.IO) { runCatching { reader.clearCamera() } }
    }

    /** A photo from the Photo Picker. */
    fun open(uri: Uri) = show { reader.decode(uri) }

    /**
     * (1.87) A picture from the camera inside the app: [bitmap] as the camera gave it, needing
     * [rotation] degrees to stand upright. It's only ever in memory.
     */
    fun openShot(bitmap: Bitmap, rotation: Int) = show { withContext(Dispatchers.Default) { reader.upright(bitmap, rotation) } }

    private fun show(load: suspend () -> Bitmap) {
        readJob?.cancel()
        readJob = viewModelScope.launch {
            _busy.value = true
            try {
                val bitmap = load()
                _photo.value = bitmap
                _picked.value = null
                readPhoto(bitmap, guess = !scriptChosen)
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _message.value = e.message?.takeIf { it.length < 80 } ?: "That photo couldn't be read."
            } finally {
                _busy.value = false
            }
        }
    }

    /** Reads the photo again with another script's recognizer. */
    fun setScript(script: OcrScript) {
        scriptChosen = true
        if (script == _script.value) return
        _script.value = script
        val bitmap = _photo.value ?: return
        readJob?.cancel()
        readJob = viewModelScope.launch {
            _busy.value = true
            try {
                _picked.value = null
                readPhoto(bitmap, guess = false)
            } finally {
                _busy.value = false
            }
        }
    }

    private suspend fun readPhoto(bitmap: Bitmap, guess: Boolean) {
        var page = reader.read(bitmap, _script.value)
        if (guess) {
            // The Chinese recognizer reads Latin letters too; switch when the text says otherwise.
            val better = OcrScript.guess(page.text)
            if (better != _script.value) {
                _script.value = better
                page = reader.read(bitmap, better)
            }
        }
        _page.value = page
        _lines.value = page.lines.map { line -> describe(line.text) }
        if (page.isEmpty) _message.value = "No text found. Try a sharper photo, closer to the text."
    }

    private suspend fun describe(text: String): ReadLine {
        if (_script.value != OcrScript.CHINESE || !dictionary.isAvailable) return ReadLine(text, "", "")
        val segments = runCatching { dictionary.segment(text, SpeechLanguage.MANDARIN) }.getOrDefault(emptyList())
        val reading = segments.mapNotNull { it.reading }.joinToString(" ")
        val gloss = if (segments.any { it.meaning != null }) OcrText.gloss(segments.map { it.text to it.meaning }) else ""
        return ReadLine(text, reading, gloss)
    }

    /** A tap on the photo at ([x], [y]) in its pixels. */
    fun tap(x: Float, y: Float) {
        val page = _page.value ?: return
        val hit = page.hit(x, y) ?: run { _picked.value = null; return }
        pick(page, hit)
    }

    private fun pick(page: OcrPage, hit: OcrHit) {
        val text = page.lines[hit.line].text
        viewModelScope.launch {
            if (_script.value == OcrScript.CHINESE && ChineseDictionary.isHan(text[hit.offset])) {
                val lookup = runCatching { dictionary.lookupAt(text, hit.offset) }.getOrNull()
                val len = lookup?.word?.length?.coerceAtLeast(1) ?: 1
                val end = (hit.offset + len).coerceAtMost(text.length)
                _picked.value = Picked(hit.line, hit.offset, end, text.substring(hit.offset, end), lookup)
            } else if (_script.value == OcrScript.JAPANESE && Deinflect.isJapanese(text[hit.offset]) && japanese.isAvailable) {
                // (2.62) The Japanese word starting there, its endings undone.
                val word = runCatching { japanese.wordAt(text, hit.offset) }.getOrNull()
                val len = word?.lookup?.met?.length?.coerceAtLeast(1) ?: 1
                val end = (hit.offset + len).coerceAtMost(text.length)
                _picked.value = Picked(hit.line, hit.offset, end, text.substring(hit.offset, end), null, word)
            } else {
                val range = OcrText.wordAt(text, hit.offset) ?: (hit.offset..hit.offset)
                _picked.value = Picked(hit.line, range.first, range.last + 1, text.substring(range.first, range.last + 1), null)
            }
        }
    }

    fun clearPick() {
        _picked.value = null
    }

    fun addCard(entry: DictionaryEntry) {
        viewModelScope.launch {
            val added = flashcards.add(
                language = StudyLanguage.from(SpeechLanguage.MANDARIN),
                term = entry.headword(style.value.script, SpeechLanguage.MANDARIN),
                pronunciation = entry.reading(SpeechLanguage.MANDARIN),
                meaning = entry.definitions.take(3).joinToString("; "),
                example = _picked.value?.let { p -> _page.value?.lines?.getOrNull(p.line)?.text }.orEmpty().take(120)
            )
            _message.value = if (added) "Added to flashcards" else "Already in your flashcards"
        }
    }

    /** (2.62) A Japanese word from the photo to flashcards, with the line it was in. */
    fun addJapaneseCard(entry: JaEntry) {
        viewModelScope.launch {
            val added = flashcards.add(
                language = StudyLanguage.JAPANESE,
                term = entry.headword,
                pronunciation = entry.kana.firstOrNull().orEmpty(),
                meaning = entry.senses.flatMap { it.g }.take(3).joinToString("; "),
                example = _picked.value?.let { p -> _page.value?.lines?.getOrNull(p.line)?.text }.orEmpty().take(120)
            )
            _message.value = if (added) "Added to flashcards" else "Already in your flashcards"
        }
    }

    /** (1.87) The picked word as a line for a note: "麻婆豆腐 má pó dòu fu — mapo tofu", or the word alone. */
    fun noteLine(): String? {
        val p = _picked.value ?: return null
        p.ja?.lookup?.hits?.firstOrNull()?.entry?.let { e ->
            return "${e.headword} ${e.kana.firstOrNull().orEmpty()} — ${e.senses.flatMap { it.g }.take(2).joinToString("; ")}".trim()
        }
        val entry = p.lookup?.entries?.firstOrNull() ?: return p.word
        return "${entry.headword(style.value.script, SpeechLanguage.MANDARIN)} ${entry.reading(SpeechLanguage.MANDARIN)} — ${entry.definitions.take(2).joinToString("; ")}".trim()
    }

    fun saveToNotes() {
        val text = _page.value?.text?.takeIf { it.isNotBlank() } ?: return
        notes.add(
            text = "",
            quote = text.take(MAX_NOTE_CHARS),
            source = app.localmind.assistant.domain.notes.NoteSource(app.localmind.assistant.domain.notes.SourceKind.PHOTO, "A photo")
        )
        _message.value = "Saved to Notes 📝"
    }

    /**
     * A new chat with a tutor for the script, the photo's text attached as a document (so it stays
     * reference material, not your message) and a question waiting in the box. Nothing is sent
     * until you tap send.
     */
    fun askTutor(aboutWord: Boolean) {
        val page = _page.value ?: return
        val word = _picked.value?.word?.takeIf { aboutWord }
        val document = attachments.textDocument("Text from a photo", page.text.take(MAX_ASK_CHARS))
        val prompt = when {
            word != null -> "What does “$word” mean in the text from my photo, and how is it used?"
            else -> "Explain the text from my photo: what it says, and the words worth learning."
        }
        askInbox.post(LaunchRequest.Shared(prompt = prompt, document = document, personaId = tutorFor(_script.value)))
    }

    /** Leaving the screen: the photo and its text are let go (they're never stored). */
    fun close() {
        readJob?.cancel()
        _photo.value = null
        _page.value = null
        _picked.value = null
        _lines.value = emptyList()
        scriptChosen = false
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun tutorFor(script: OcrScript): String = when (script) {
        OcrScript.CHINESE -> "persona-mandarin-teacher"
        OcrScript.JAPANESE -> "persona-japanese-partner"
        OcrScript.LATIN -> "persona-language-partner"
    }

    private companion object {
        const val MAX_NOTE_CHARS = 8_000
        const val MAX_ASK_CHARS = 8_000
    }
}
