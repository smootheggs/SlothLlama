package app.localmind.assistant.ui.notes

import app.localmind.assistant.data.files.Locks
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.ask.AskInbox
import app.localmind.assistant.data.ask.LaunchRequest
import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.bubble.BadgeColors
import app.localmind.assistant.data.bubble.ChatBubbles
import app.localmind.assistant.data.ink.InkStore
import app.localmind.assistant.data.recall.RecallIndex
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.data.voice.AudioFileDecoder
import app.localmind.assistant.data.voice.VoiceTranscriber
import app.localmind.assistant.domain.bubble.BubbleOutcome
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.GoneNote
import app.localmind.assistant.domain.notes.NoteCopy
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteTemplates
import app.localmind.assistant.domain.notes.NoteTyping
import app.localmind.assistant.domain.notes.NoteFilter
import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.domain.notes.NoteNear
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.SmartFolder
import app.localmind.assistant.domain.notes.Notebook
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.voice.SpeechSegments
import app.localmind.assistant.ui.ink.InkPainter
import app.localmind.assistant.domain.ink.InkShare
import app.localmind.assistant.data.files.readAtMost
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

/**
 * The Notes page: notebooks, filters and search over the notes, and the one note open in the
 * editor. The editor's changes show at once and are saved a moment after you stop typing, and
 * at once when you close the note or leave the page. A new note isn't kept until it has words.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
@HiltViewModel
class NotesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: NotesStore,
    private val attachments: AttachmentStore,
    private val askInbox: AskInbox,
    private val bubbles: ChatBubbles,
    private val audio: AudioFileDecoder,
    private val transcriber: VoiceTranscriber,
    private val ink: InkStore,
    private val saved: SavedStateHandle,
    // (2.44) Long recordings, written down as they go.
    private val longRecorder: app.localmind.assistant.data.voice.LongRecorder,
    // (2.81) Sending a note to a Write project.
    private val writeStore: app.localmind.assistant.data.write.WritingStore,
    private val writePrefs: app.localmind.assistant.data.write.WritingPrefs,
    // (3.0.8) Ask my tablet's index, for what notes mean. Not made until it's wanted.
    private val recall: dagger.Lazy<RecallIndex>
) : ViewModel() {
    /** (2.81) Write's projects a note can go to, the last changed first. */
    val writeProjects: StateFlow<List<app.localmind.assistant.domain.write.Project>> =
        writeStore.projects.map { all -> all.filter { it.deletedAt == 0L }.sortedByDescending { it.updatedAt } }
            .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), emptyList())

    /** (2.81) Keep a copy in Notes of what's sent to a project: off unless you turn it on (the bubble's switch too). */
    val keepCopy: StateFlow<Boolean> = writePrefs.keepCopy

    fun setKeepCopy(on: Boolean) = writePrefs.setKeepCopy(on)

    /**
     * (2.81) The open note sent to Write [project]: a jot in its Notes folder (the words, the
     * list, the quote and the source; marked as outside words when the note was). Without
     * [keep], the note leaves Notes (Undo on the page brings it back).
     */
    fun sendToWrite(project: String, keep: Boolean) {
        val n = _editing.value ?: return
        if (n.handwritten) return
        flush()
        val words = (listOf(n.text) + n.checklist.filter { it.text.isNotBlank() }.map { (if (it.done) "- [x] " else "- [ ] ") + it.text })
            .filter { it.isNotBlank() }.joinToString("\n")
        val text = app.localmind.assistant.domain.write.Jots.text(words, n.quote, n.source?.label.orEmpty(), n.source?.url.orEmpty())
        val outside = app.localmind.assistant.domain.write.Jots.outside(n.quote, n.outside, n.source)
        viewModelScope.launch {
            val title = writeProjects.value.firstOrNull { it.id == project }?.title ?: "the project"
            val id = runCatching {
                writeStore.jot(project, app.localmind.assistant.domain.write.Jots.title(n.createdAt), text, app.localmind.assistant.domain.write.Jots.FROM_NOTES, outside)
            }.getOrNull()
            if (id == null) {
                _message.value = "Couldn't send it to “$title”."
                return@launch
            }
            if (keep) _message.value = "Sent to “$title”, and kept here." else {
                // Moved: Undo brings the note back and takes the jot back out of the project.
                // The note that was sent, even if another one is open by now.
                _moved.value = Moved(project, id, title)
                remove(n)
            }
        }
    }
    val notes: StateFlow<List<Note>> = store.notes

    // --- (2.44) long recordings ---------------------------------------------------------------

    val recording: StateFlow<app.localmind.assistant.data.voice.LongRecordingState> = longRecorder.state

    private val recordingPrefs = context.getSharedPreferences("recordings", Context.MODE_PRIVATE)
    private val _recordingLanguage = MutableStateFlow(recordingPrefs.getString("language", "auto") ?: "auto")
    /** The language recordings are written down in; remembered for next time. */
    val recordingLanguage: StateFlow<String> = _recordingLanguage.asStateFlow()

    private val _leftOver = MutableStateFlow(longRecorder.leftOver())
    /** Recordings cut short before (the app was closed mid-way), to finish or let go. */
    val leftOver: StateFlow<List<app.localmind.assistant.domain.voice.Recordings.Meta>> = _leftOver.asStateFlow()

    init {
        viewModelScope.launch {
            longRecorder.state.map { it.phase }.distinctUntilChanged().collect {
                if (it == app.localmind.assistant.data.voice.RecordingPhase.IDLE) _leftOver.value = longRecorder.leftOver()
            }
        }
    }

    fun setRecordingLanguage(code: String) {
        _recordingLanguage.value = code
        recordingPrefs.edit().putString("language", code).apply()
    }

    fun recordingReadyFor(code: String): Boolean = longRecorder.isReadyFor(code)

    fun recordingModelFor(code: String): String = longRecorder.modelNeededFor(code)

    /** Starts recording (the caller holds the microphone permission), kept going by its service. */
    fun startRecording() {
        if (longRecorder.start(_recordingLanguage.value)) {
            app.localmind.assistant.data.voice.RecordingService.start(context)
        }
    }

    fun stopRecording() = longRecorder.stop()

    fun finishLeftOver(id: String) {
        longRecorder.finishLeftOver(id)
        _leftOver.value = _leftOver.value.filterNot { it.id == id }
    }

    fun discardLeftOver(id: String) {
        longRecorder.discardLeftOver(id)
        _leftOver.value = longRecorder.leftOver()
    }

    fun clearRecordingMessage() = longRecorder.clearMessage()

    /** (2.21) Bumped when handwriting is saved, so the list's pictures are drawn again. */
    val inkChanged: StateFlow<Long> = ink.changed

    private val _notebook = MutableStateFlow(saved.get<String>(NOTEBOOK) ?: NoteRules.ALL)
    val notebook: StateFlow<String> = _notebook.asStateFlow()
    private val _filter = MutableStateFlow(NoteFilter.ALL)
    val filter: StateFlow<NoteFilter> = _filter.asStateFlow()
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val notebooks: StateFlow<List<Notebook>> = notes.map(NoteRules::notebooks)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteRules.notebooks(notes.value))

    val shown: StateFlow<List<Note>> = combine(notes, _notebook, _filter, _query) { all, book, f, q ->
        // A notebook emptied by a delete falls back to All rather than showing nothing.
        val b = if (book == NoteRules.ALL || all.any { NoteRules.notebookOf(it) == book }) book else NoteRules.ALL
        NoteRules.view(all, b, f, q)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteRules.view(notes.value))

    /** The note open in the editor (a new one isn't in [notes] until it has words). */
    private val _editing = MutableStateFlow<Note?>(saved.get<String>(OPEN)?.let(store::get))
    val editing: StateFlow<Note?> = _editing.asStateFlow()

    // --- (2.93) tags, links and smart folders ---------------------------------------------------

    /** How the notes link, worked out again when a note is saved (not on every key). */
    val index: StateFlow<NoteLinks.Index> = notes.map { NoteLinks.Index(it) }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NoteLinks.Index(notes.value))

    /** Every tag with its count, most used first (nested tags count for their parents too). */
    val tags: StateFlow<List<Pair<String, Int>>> = notes.map(NoteLinks::tagCounts).flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val smartFolders: StateFlow<List<SmartFolder>> = store.smartFolders

    /** What links from the open note, what links to it, and where it's named without a link. */
    data class Linked(val out: List<Pair<NoteLinks.Link, Note?>>, val back: List<NoteLinks.Backlink>, val mentions: List<NoteLinks.Backlink>)

    val linked: StateFlow<Linked?> = combine(index, _editing.map { it?.id }.distinctUntilChanged()) { ix, id ->
        val n = id?.let(store::get) ?: return@combine null
        Linked(NoteLinks.links(n).map { it to ix.resolve(it.target) }, ix.backlinks(n), ix.mentions(n))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // --- (3.0.8) by meaning ---

    /** The open note's nearest in meaning, without the ones it's already linked with; and tags they share that it hasn't. */
    data class Related(val of: String, val near: List<NoteNear.Near>, val tags: List<String>)

    /** Read for meaning as the page opens, and a while after you stop writing: reading takes the processor. */
    private val keptRead = flow {
        emitAll(store.notes.drop(1).debounce(READ_AFTER_MS).map { }.onStart { emit(Unit) }.onEach {
            runCatching { recall.get().refresh(notesOnly = true) }.onFailure { if (it is CancellationException) throw it }
        })
    }

    val related: StateFlow<Related?> = combine(
        keptRead.onStart { emit(Unit) }, flow { emitAll(recall.get().state.map { it.read }.distinctUntilChanged()) }, linked
    ) { _, _, l -> _editing.value?.id to l }.mapLatest { (id, l) ->
        val n = id?.let(store::get) ?: return@mapLatest null
        val here = store.notes.value.associateBy { it.id }
        val linkedTo = l?.let { (it.out.mapNotNull { o -> o.second?.id } + it.back.map { b -> b.from.id }).toSet() }.orEmpty()
        // Measured against all of them, linked or not; only then are the linked ones left to their own list.
        val close = NoteNear.standOut(recall.get().notesLike(n.id).filter { it.first in here }, NoteNear.MAX_RELATED + linkedTo.size)
        val near = close.map { (other, s) -> NoteNear.Near(here.getValue(other), NoteNear.gauge(s)) }
        Related(n.id, near.filter { it.note.id !in linkedTo }.take(NoteNear.MAX_RELATED), NoteNear.tags(n, near.map { it.note })).takeIf { it.near.isNotEmpty() || it.tags.isNotEmpty() }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Under what a search's words found: the notes near it in meaning. */
    val about: StateFlow<List<NoteNear.Near>> = combine(
        // Looked for again once more has been read: the first time, nothing has been yet. By how much, not by whether
        // it's reading, which looking itself sets going.
        _query, flow { emitAll(recall.get().state.map { it.read }.distinctUntilChanged()) }
    ) { q, _ -> q }.mapLatest { q ->
        val words = NoteNear.about(q)
        if (words.isEmpty() || !recall.get().notesByMeaning) return@mapLatest q to emptyList()
        // Not at each letter.
        delay(SEARCH_AFTER_MS)
        val found = runCatching { recall.get().notesAbout(words) }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
        val here = store.notes.value.associateBy { it.id }
        q to found.mapNotNull { (id, s) -> here[id]?.let { NoteNear.Near(it, NoteNear.gauge(s)) } }
    }.let { found ->
        combine(found, shown, _notebook, _filter, _query) { (q, near), shown, book, f, now ->
            if (q != now) emptyList() else NoteNear.others(q, near, book, f, shown.mapTo(HashSet()) { it.id })
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** [other] linked from the open note, at its end. */
    fun linkTo(other: Note) {
        val title = NoteLinks.title(other).ifBlank { return }
        edit { it.copy(text = (it.text.trimEnd() + "\n\n[[$title]]").trim().take(NoteRules.MAX_TEXT)) }
        flush()
    }

    /** Whether a link by [other]'s title would go to it: it has one, and no other note is called the same. */
    fun canLinkTo(other: Note): Boolean = NoteLinks.title(other).isNotBlank() && index.value.resolve(NoteLinks.title(other))?.id == other.id

    fun addTag(tag: String) {
        edit { it.copy(text = (it.text.trimEnd() + (if (it.text.trimEnd().lines().last().startsWith("#") && !it.text.trimEnd().lines().last().startsWith("# ")) " " else "\n\n") + "#$tag").trim().take(NoteRules.MAX_TEXT)) }
        flush()
    }

    /** Shows the notes with [tag] (or under it), or all of them again when it's already shown. */
    fun pickTag(tag: String) = search(if (_query.value.trim() == "tag:$tag") "" else "tag:$tag")

    /** Shows a smart folder's notes, or all of them again when it's already shown. */
    fun pickSmartFolder(f: SmartFolder) = search(if (_query.value.trim() == f.query) "" else f.query)

    /** Keeps the search as a smart folder called [name]. */
    fun saveSmartFolder(name: String) {
        _message.value = if (store.saveSmartFolder(name, _query.value)) "Saved as “${name.trim().take(SmartFolder.MAX_NAME)}”."
        else "Couldn't keep it: there are ${SmartFolder.MAX_FOLDERS} smart folders already, or it has no name."
    }

    fun removeSmartFolder(f: SmartFolder) {
        store.removeSmartFolder(f.name)
        if (_query.value.trim() == f.query) search("")
    }

    /**
     * Follows a [[link]]: opens the note with that title, or starts one with the title as its
     * first line when there's none yet. That one is kept only once you write more than the title,
     * so a link tapped by mistake leaves nothing behind.
     */
    fun openLink(target: String) {
        flush()
        // Worked out from the notes as they are now: the index may be a save behind.
        val there = NoteLinks.Index(store.notes.value).resolve(target)
        if (there != null) return open(there.id)
        close()
        val now = System.currentTimeMillis()
        val n = Note(UUID.randomUUID().toString(), target.trim().take(NoteLinks.MAX_TITLE) + "\n", now, now)
        stub = n.id to n.text
        _editing.value = n
        saved[OPEN] = n.id
    }

    /** A note started from a link, and its words then: not kept until they change. */
    private var stub: Pair<String, String>? = null

    /** Makes the open note's title in [otherId]'s words into a link to it. */
    fun linkMention(otherId: String) {
        flush()
        val title = _editing.value?.let(NoteLinks::title)?.takeIf { it.isNotEmpty() } ?: return
        val other = store.get(otherId) ?: return
        val text = NoteLinks.linkMention(other.text, title)
        if (text != other.text) store.save(other.copy(text = text))
    }

    /** A note's title changed while other notes link to its old one: whether to move those links. */
    data class Renamed(val old: String, val new: String, val count: Int)

    private val _renamed = MutableStateFlow<Renamed?>(null)
    val renamed: StateFlow<Renamed?> = _renamed.asStateFlow()

    /** The open note's title when it was opened, to notice a rename when it's closed. */
    private var openedTitle: String = _editing.value?.let(NoteLinks::title).orEmpty()

    private fun noticeRename(n: Note?) {
        // (2.99) A locked note's title isn't written into the others.
        if (n != null && Locks.isLocked(Locks.Kind.NOTE, n.id)) { openedTitle = ""; return }
        val old = openedTitle
        openedTitle = ""
        val new = n?.let(NoteLinks::title).orEmpty()
        if (n == null || old.isEmpty() || new.isEmpty() || NoteLinks.key(old) == NoteLinks.key(new)) return
        val ix = NoteLinks.Index(store.notes.value)
        // Another note still has the old title: the links go there now, so they stay as they are.
        if (ix.resolve(old) != null) return
        val count = ix.linkCount(old, except = n.id)
        if (count > 0) _renamed.value = Renamed(old, new, count)
    }

    /** Points every link to the old title at the new one (Yes on the question). */
    fun moveLinks(r: Renamed) {
        _renamed.value = null
        // The note open now may be one of them: what's typed is saved first, then shown moved.
        flush()
        val open = _editing.value?.id
        var moved = 0
        for (other in store.notes.value) {
            val text = NoteLinks.retarget(other.text, r.old, r.new)
            val list = other.checklist.map { it.copy(text = NoteLinks.retarget(it.text, r.old, r.new)) }
            if (text != other.text || list != other.checklist) {
                store.save(other.copy(text = text, checklist = list))
                moved++
                if (other.id == open) _editing.value = store.get(other.id)
            }
        }
        _message.value = if (moved == 0) "No links to move." else "Links moved to “${r.new}”."
    }

    fun keepLinks() {
        _renamed.value = null
    }

    /** The note just deleted, as [NotesStore.putBack] knows it, for Undo. */
    private val _deleted = MutableStateFlow<String?>(null)
    val deleted: StateFlow<String?> = _deleted.asStateFlow()

    /** (2.81) The note last moved to a Write project, for the page's message and its Undo. */
    data class Moved(val project: String, val doc: String, val title: String)

    private val _moved = MutableStateFlow<Moved?>(null)
    val moved: StateFlow<Moved?> = _moved.asStateFlow()

    private var pendingSave: Job? = null

    /** A line to show once (an export's result). */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    fun pickNotebook(key: String) {
        _notebook.value = key
        saved[NOTEBOOK] = key
    }

    fun pickFilter(f: NoteFilter) {
        _filter.value = f
    }

    fun search(q: String) {
        _query.value = q.take(200)
    }

    /** For Home's quick note. */
    fun add(text: String) {
        if (text.isNotBlank()) store.add(text)
    }

    // --- (2.99) locked notes ---------------------------------------------------------------------

    /** Locks the open note, and closes it. Once it's been through your finger. */
    fun lockOpen() {
        flush()
        val n = _editing.value?.takeIf { !it.isEmpty && store.get(it.id) != null } ?: return
        letGo()
        pictures.evictAll()
        viewModelScope.launch {
            kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { store.lock(n.id) } }
                .onSuccess { Locks.close(); _message.value = "Locked" }
                .onFailure { _message.value = "It couldn't be locked: ${it.message}" }
        }
    }

    /** Takes the open note's lock off for good. */
    fun unlockOpen() {
        flush()
        val n = _editing.value ?: return
        viewModelScope.launch {
            kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { store.unlock(n.id) } }
                .onSuccess { _message.value = "An ordinary note again" }
                .onFailure { _message.value = "The lock couldn't be taken off: ${it.message}" }
        }
    }

    /** Saves the open note and puts everything locked away. */
    fun lockNow() {
        flush()
        Locks.close()
    }

    private fun letGo() {
        pendingSave?.cancel()
        pendingSave = null
        openedTitle = ""
        _editing.value = null
        saved[OPEN] = null
    }

    /** (3.0.4) The open note's id once it has been in the store: then, gone from there means removed somewhere else. */
    private var keptId: String? = null

    /** (3.0.4) The open note as the store has it now, if it changed there while you weren't typing in it. */
    private fun refreshOpen() {
        val n = _editing.value ?: return
        if (pendingSave != null || Locks.isLocked(Locks.Kind.NOTE, n.id)) return
        val now = store.get(n.id)
        when {
            now == null -> if (keptId == n.id) letGo()
            now.updatedAt != n.updatedAt -> _editing.value = now
        }
        if (now != null) keptId = now.id
    }

    private val pictures = LruCache<String, ImageBitmap>(24)

    init {
        viewModelScope.launch {
            Locks.status.map { it.open }.distinctUntilChanged().collect { open ->
                val n = _editing.value
                if (!open && n != null && Locks.isLocked(Locks.Kind.NOTE, n.id)) { flush(); letGo(); pictures.evictAll() }
            }
        }
        viewModelScope.launch { store.notes.collect { refreshOpen() } }
    }

    fun open(id: String) {
        if (_editing.value?.id == id) return
        close()
        _editing.value = store.get(id)
        keptId = _editing.value?.id
        saved[OPEN] = id
        openedTitle = _editing.value?.let(NoteLinks::title).orEmpty()
    }

    // --- (3.0.5) templates, and what's offered as you type ---

    /** What a new note can start from. */
    val templates: StateFlow<List<NoteTemplates.Template>> = store.notes.map(NoteTemplates::all)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun startFrom(t: NoteTemplates.Template) = edit { if (it.isEmpty) NoteTemplates.start(t, it, LocalDateTime.now()) else it }

    /** The open note becomes a template: tagged #template, which is all one is. */
    fun makeTemplate() {
        val n = _editing.value ?: return
        if (NoteTemplates.isTemplate(n)) return
        edit { it.copy(text = (it.text.trimEnd() + "\n\n#" + NoteTemplates.TAG).trim().take(NoteRules.MAX_TEXT)) }
        _message.value = "New notes can start from it now. One titled “${NoteTemplates.DAILY}” starts each day's note."
    }

    /** What could finish the link or tag being typed. */
    fun offers(t: NoteTyping.Typing): List<String> =
        if (t.isTag) NoteTyping.tags(notes.value, t.query) else NoteTyping.titles(notes.value, t.query, _editing.value?.id.orEmpty())

    /** The day's note before or after [day] that there is one of; today counts, written in or not. */
    fun dayBeside(day: LocalDate, later: Boolean, today: LocalDate = LocalDate.now()): LocalDate? {
        val days = notes.value.mapNotNull { DayNotes.dayOf(it.id) } + today
        return if (later) days.filter { it > day }.minOrNull() else days.filter { it < day }.maxOrNull()
    }

    /** (3.0.4) [day]'s note in the editor, or a blank one for it, kept once it has words. */
    fun openDay(day: LocalDate) {
        val id = DayNotes.id(day)
        if (store.get(id) != null) return open(id)
        close()
        // Locked, and the lock is closed: its card in the list opens it, with your finger.
        if (Locks.isLocked(Locks.Kind.NOTE, id)) return
        _editing.value = store.startOf(day)
        saved[OPEN] = id
    }

    /** A blank note in the editor, in the notebook you're looking at when it's a book's. */
    fun new() {
        close()
        val now = System.currentTimeMillis()
        val book = _notebook.value.takeIf { it.startsWith("book:") }
            ?.let { key -> notes.value.firstOrNull { NoteRules.notebookOf(it) == key }?.source?.copy(page = "") }
        _editing.value = Note(UUID.randomUUID().toString(), "", now, now, source = book)
        saved[OPEN] = _editing.value?.id
    }

    /**
     * (2.21) A new handwritten note in the editor. It isn't kept until something is written on it
     * ([keepHandwritten]), so a page opened and left blank leaves nothing behind.
     */
    fun newHandwritten() {
        close()
        val now = System.currentTimeMillis()
        _editing.value = Note(UUID.randomUUID().toString(), "", now, now, ink = UUID.randomUUID().toString())
        saved[OPEN] = _editing.value?.id
    }

    /** (2.21) The open handwritten note has writing on it now: keep it. */
    fun keepHandwritten() {
        val n = _editing.value?.takeIf { it.handwritten } ?: return
        if (store.get(n.id) != null) return
        store.save(n)
    }

    /** (2.21) A small picture of a handwritten note's first page, for the list; null if its pages aren't here. */
    suspend fun inkPicture(inkId: String): ImageBitmap? {
        val doc = ink.load(inkId) ?: return null
        val key = "$inkId@${doc.updatedAt}"
        pictures.get(key)?.let { return it }
        val picture = withContext(Dispatchers.Default) { runCatching { InkPainter.picture(doc, 0, LIST_PICTURE_WIDTH)?.asImageBitmap() }.getOrNull() }
        picture?.let { pictures.put(key, it) }
        return picture
    }

    // --- (2.73) a handwritten note to another device, as one file ---

    /** The note and its pages as a .slothnote file's bytes, or null when its pages aren't here. */
    private suspend fun noteFile(note: Note): ByteArray? {
        val doc = ink.load(note.ink) ?: return null
        return withContext(Dispatchers.Default) { InkShare.encode(note.text, doc) }
    }

    fun noteFileName(note: Note): String = InkShare.fileName(note.text)

    /**
     * A share sheet for the note as a file (Quick Share, Bluetooth, email…), or null with a
     * message. The file sits in the app's cache only while it's shared: older ones are cleared.
     */
    suspend fun shareIntent(note: Note): android.content.Intent? {
        val bytes = noteFile(note) ?: return null.also { _message.value = "This note's pages aren't on this device." }
        return runCatching {
            val file = withContext(Dispatchers.IO) {
                val dir = java.io.File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
                val hourAgo = System.currentTimeMillis() - 60 * 60 * 1000L
                dir.listFiles()?.filter { it.lastModified() < hourAgo }?.forEach { it.delete() }
                java.io.File(dir, noteFileName(note)).also { f -> app.localmind.assistant.data.files.Durable.write(f, bytes) }
            }
            val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType(InkShare.MIME)
                .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = android.content.ClipData.newRawUri(file.name, uri)
            android.content.Intent.createChooser(send, "Send the handwritten note")
        }.getOrElse { _message.value = "Couldn't make the file: ${it.message ?: it.javaClass.simpleName}"; null }
    }

    /** The note as a .slothnote file to where you picked; only that file is written. */
    fun saveNoteFile(note: Note, to: Uri) {
        viewModelScope.launch {
            val bytes = noteFile(note)
            _message.value = if (bytes == null) "This note's pages aren't on this device." else runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(to, "wt")?.use { it.write(bytes) } ?: error("couldn't open the file")
                }
                "Saved: open it in SlothLlama on your other device, under Notes › Import a handwritten note."
            }.getOrElse { "Couldn't save: ${it.message ?: it.javaClass.simpleName}" }
        }
    }

    /**
     * A .slothnote file you picked, as a new handwritten note here: read once (at most
     * [InkShare.MAX_BYTES]), checked in full, given ids of its own so it never replaces a note,
     * and its words marked as from outside. Opened when it's in.
     */
    fun importNote(uri: Uri) {
        viewModelScope.launch {
            val result = runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readAtMost(InkShare.MAX_BYTES) }
                } ?: error("it's too big, or couldn't be read")
                val inkId = UUID.randomUUID().toString()
                val shared = withContext(Dispatchers.Default) { InkShare.decode(bytes, inkId) } ?: error("it isn't a handwritten note from SlothLlama 2.73 or later")
                val now = System.currentTimeMillis()
                ink.save(shared.doc.copy(updatedAt = now))
                val note = Note(
                    UUID.randomUUID().toString(), shared.text, shared.createdAt.takeIf { it in 1..now } ?: now, now,
                    ink = inkId, outside = shared.text.isNotBlank()
                )
                store.save(note)
                note
            }
            result.onSuccess { note ->
                _message.value = "Handwritten note added."
                open(note.id)
            }.onFailure { _message.value = "Couldn't add it: ${it.message ?: it.javaClass.simpleName}" }
        }
    }

    /** Changes the open note; it's saved shortly after the last change. */
    fun edit(change: (Note) -> Note) {
        val n = _editing.value ?: return
        _editing.value = change(n)
        pendingSave?.cancel()
        pendingSave = viewModelScope.launch {
            delay(SAVE_AFTER_MS)
            flush()
        }
    }

    /**
     * Saves the open note now: an empty one is dropped (and, if it was saved before, removed). (3.0.4) Only when
     * you've changed it: an open note left alone is never written over what another device, or Today, did to it.
     */
    fun flush() {
        if (pendingSave == null) return
        pendingSave?.cancel()
        try {
            save()
        } finally {
            // After the save, so what the save itself changes isn't taken for someone else's change.
            pendingSave = null
        }
    }

    private fun save() {
        val n = _editing.value ?: return
        val stored = store.get(n.id)
        when {
            n.isEmpty -> if (stored != null) {
                keptId = null
                store.remove(n.id)
            }
            // (2.93) Started from a link and nothing written past its title yet.
            stored == null && stub?.let { it.first == n.id && it.second.trim() == n.text.trim() && n.checklist.isEmpty() && n.quote.isBlank() } == true -> Unit
            // (2.21) A handwritten note nothing has been written on yet isn't kept.
            n.handwritten && stored == null -> Unit
            stored == null || stored.copy(updatedAt = 0) != NoteRules.clean(n).copy(updatedAt = 0) -> {
                store.save(n)
                // The editor keeps what you typed (a trailing space, an empty list item); only the time moves.
                _editing.value = n.copy(updatedAt = store.get(n.id)?.updatedAt ?: n.updatedAt)
            }
        }
    }

    fun close() {
        flush()
        // (2.93) Renamed while other notes link to it: ask whether to move their links.
        _editing.value?.let { n -> store.get(n.id)?.let(::noticeRename) }
        openedTitle = ""
        _editing.value = null
        saved[OPEN] = null
    }

    fun togglePin() = edit { it.copy(pinned = !it.pinned) }

    fun delete() {
        val n = _editing.value ?: return
        _moved.value = null
        remove(n)
    }

    /** [n] out of Notes, with Undo; closed first if it's the one open. */
    private fun remove(n: Note) {
        if (_editing.value?.id == n.id) {
            pendingSave?.cancel()
            pendingSave = null
            _editing.value = null
            saved[OPEN] = null
        }
        // Deleting what was never saved needs no Undo.
        store.remove(n.id)?.let { _deleted.value = it }
    }

    fun undoDelete() {
        _deleted.value?.let(::putBackNow)
        _deleted.value = null
        _moved.value?.let { m -> viewModelScope.launch { runCatching { writeStore.unjot(m.project, m.doc) } } }
        _moved.value = null
    }

    fun clearDeleted() {
        _deleted.value = null
        _moved.value = null
    }

    init {
        // (2.21) Pages no note names any more go after a day. (3.0.7) One in Recently deleted still names its own.
        viewModelScope.launch { store.inkNamed()?.let { ink.sweep(it) } }
    }

    // --- (3.0.7) earlier copies, and Recently deleted ---

    /** The open note's earlier copies, the newest first; what's typed is saved first. Null when they can't be read now. */
    suspend fun copies(id: String): List<NoteCopy>? {
        flush()
        return withContext(Dispatchers.IO) { runCatching { store.copies(id) }.getOrNull() }
    }

    /** The open note with [copy]'s words again. */
    fun bringBack(copy: NoteCopy) {
        flush()
        val n = _editing.value ?: return
        store.bringBack(n.id, copy)
        store.get(n.id)?.let { _editing.value = it }
        _message.value = "Restored. What it was until now is in its history too."
    }

    val gone: StateFlow<List<GoneNote>> = store.deleted

    fun putBack(key: String) { if (putBackNow(key)) _message.value = "Put back" }

    private fun putBackNow(key: String): Boolean = runCatching { store.putBack(key) != null }.getOrElse {
        _message.value = if (it is Locks.LockedException) "It's locked: put it back from Recently deleted." else "It couldn't be put back: ${it.message ?: it.javaClass.simpleName}"
        false
    }

    /** For good: the note, its handwriting and its earlier copies. */
    fun forget(key: String) { store.forget(key)?.let(ink::delete) }

    fun forgetAll() {
        store.deleted.value.forEach { forget(it.note.id) }
        Locks.status.value.gone(Locks.Kind.NOTE).forEach { forget(it.id) }
    }

    /** A new chat with the note attached (as a document, so it's reference, not your message). */
    fun ask(prompt: String) {
        flush()
        val n = _editing.value ?: return
        if (n.isEmpty) return
        val title = n.source?.label?.takeIf { it.isNotBlank() } ?: "Note"
        // (2.58) Yours, unless some of its words came from outside.
        askInbox.post(LaunchRequest.Shared(prompt = prompt, document = attachments.textDocument("Note: $title", n.plain, own = !n.outside)))
    }

    /** (1.82) SlothLlama's own bubble, opening on a quick note. */
    fun floatNotes(colors: BadgeColors): BubbleOutcome {
        flush()
        return bubbles.floatToolkit(colors)
    }

    /** (1.85) What an export is called: the notebook you're looking at, or all notes, and today. */
    fun exportName(): String {
        val label = notebooks.value.firstOrNull { it.key == _notebook.value && it.key != NoteRules.ALL }?.label
        val safe = label?.replace(Regex("[^\\p{L}\\p{N} ._-]"), "")?.trim()?.take(60)?.ifBlank { null }
        return "${safe ?: "SlothLlama notes"} ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.md"
    }

    /**
     * (1.85) Writes the notebook you're looking at (every note in it, whatever the filter or
     * search) to the file you picked, as Markdown. Only to that file: nothing else leaves.
     */
    fun export(to: Uri) {
        flush()
        val key = _notebook.value
        val chosen = notes.value.filter { key == NoteRules.ALL || NoteRules.notebookOf(it) == key }
        val label = notebooks.value.firstOrNull { it.key == key }?.label
        val title = if (key == NoteRules.ALL || label == null) "SlothLlama notes" else "Notes: $label"
        val day = DateFormat.getDateInstance(DateFormat.MEDIUM)
        viewModelScope.launch {
            _message.value = runCatching {
                val text = NoteRules.markdown(chosen, title, day.format(Date())) { day.format(Date(it)) }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(to, "w")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        ?: error("couldn't open the file")
                }
                "Exported ${chosen.size} ${if (chosen.size == 1) "note" else "notes"}"
            }.getOrElse { "Couldn't export: ${it.message ?: it.javaClass.simpleName}" }
        }
    }

    private val _writing = MutableStateFlow<String?>(null)
    /** (1.88) While an audio file is being written down: what's happening, for the page's bar. */
    val writing: StateFlow<String?> = _writing.asStateFlow()
    private var writeJob: Job? = null

    /**
     * (1.88) Writes down an audio file you picked (up to ten minutes) on the device and keeps the
     * words as a new note, with the file's name as its source, then opens it so you can tidy it.
     * The file is read once through the picker's link; nothing of it is copied or kept.
     */
    fun writeDown(uri: Uri) {
        if (writeJob?.isActive == true) return
        if (!transcriber.isReadyFor(LANGUAGE)) {
            _message.value = "Writing down needs ${transcriber.modelNeededFor(LANGUAGE)} on this device (not the chat model): Models → Voice input → Import."
            return
        }
        val name = fileName(uri)
        writeJob = viewModelScope.launch {
            try {
                _writing.value = "Reading $name"
                val decoded = audio.decode(uri) { s -> _writing.value = "Reading $name · ${SpeechSegments.clock(s)}" }
                if (decoded.samples.size < VoiceTranscriber.SAMPLE_RATE / 2) {
                    _message.value = "There's nothing to hear in $name."
                    return@launch
                }
                val heard = transcriber.transcribeLong(decoded.samples, LANGUAGE) { i, n ->
                    _writing.value = if (n > 1) "Writing down $name · part $i of $n" else "Writing down $name"
                }.trim()
                if (heard.isEmpty()) {
                    _message.value = "No words were heard in $name."
                    return@launch
                }
                val note = store.add(text = heard.take(NoteRules.MAX_TEXT), source = NoteSource(SourceKind.OTHER, name))
                open(note.id)
                _message.value = if (decoded.cut) "Written down: the first ${SpeechSegments.MEMO_SECONDS / 60} minutes" else "Written down"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _message.value = "Couldn't write it down: ${e.message?.take(80) ?: e.javaClass.simpleName}"
            } finally {
                _writing.value = null
            }
        }
    }

    /** (1.88) Stops writing down an audio file; nothing is saved. */
    fun cancelWriting() {
        writeJob?.cancel()
        writeJob = null
        _writing.value = null
    }

    /** The picked file's name, cleaned, without its extension; "An audio file" when it has none. */
    private fun fileName(uri: Uri): String {
        val raw = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull().orEmpty()
        val clean = raw.substringBeforeLast('.').filter { !it.isISOControl() }.trim().take(NoteRules.MAX_TITLE)
        return clean.ifBlank { "An audio file" }
    }

    override fun onCleared() {
        flush()
        writeJob?.cancel()
    }

    companion object {
        const val SAVE_AFTER_MS = 600L
        const val READ_AFTER_MS = 8_000L
        const val SEARCH_AFTER_MS = 450L
        /** (2.73) cache/shared: a note file waits here while it's being sent (res/xml/shared_files.xml). */
        private const val SHARED_DIR = "shared"
        private const val LIST_PICTURE_WIDTH = 480
        private const val NOTEBOOK = "notebook"
        private const val OPEN = "open_note"
        const val FLASHCARDS = "Suggest flashcards from the attached note: the words and ideas in it worth remembering."
        /** The voice models guess the language. */
        private const val LANGUAGE = "auto"
    }
}
