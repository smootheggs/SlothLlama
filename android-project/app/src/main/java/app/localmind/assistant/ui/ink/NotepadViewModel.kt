package app.localmind.assistant.ui.ink

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.data.ink.InkStore
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.ink.NotepadPrefs
import app.localmind.assistant.data.ocr.TextReader
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkGeometry
import app.localmind.assistant.domain.ink.InkHistory
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkSize
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkTemplate
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.Paper
import app.localmind.assistant.domain.ink.ShapeKind
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.ocr.OcrScript
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.ink.TraceReadings
import app.localmind.assistant.domain.ink.TraceRow
import app.localmind.assistant.domain.ink.TraceRules
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/** (2.21) What the notepad shows. */
data class NotepadUi(
    val doc: InkDoc? = null,
    /** The open page's index in [doc]. */
    val page: Int = 0,
    /** True while the doc is being read from the tablet. */
    val loading: Boolean = false,
    /** The note names handwriting that isn't on this device (it came from another one). */
    val missing: Boolean = false,
    val tool: InkTool = InkTool.PEN,
    val colour: InkColour = InkColour.INK,
    val size: InkSize = InkSize.MEDIUM,
    val shape: ShapeKind = ShapeKind.LINE,
    val fingerDraws: Boolean = true,
    val penSeen: Boolean = false,
    val selection: Set<Int> = emptySet(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** Reading your writing: true while it's read, then the words (or "" if none were found). */
    val reading: Boolean = false,
    val readText: String? = null,
    /** A line to show once. */
    val message: String? = null
) {
    val current: InkPage? get() = doc?.pages?.getOrNull(page)
    val paperArgb: Int get() = doc?.let(InkRules::paperArgb) ?: Paper.WHITE.argb
}

/**
 * (2.21) The notepad: one doc open at a time (a handwritten note, or the bubble's draft), the pen's
 * settings, Undo and Redo, pages, and reading or saving a page. Every change shows at once and is
 * saved a moment after the last one, and at once when the screen goes ([flush]).
 */
@HiltViewModel
class NotepadViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: InkStore,
    private val prefs: NotepadPrefs,
    private val notes: NotesStore,
    private val reader: TextReader,
    private val dictionary: ChineseDictionary,
    private val dao: LocalMindDao
) : ViewModel() {

    private val _ui = MutableStateFlow(
        NotepadUi(
            tool = prefs.tool, colour = prefs.colour(prefs.tool), size = prefs.size(prefs.tool), shape = prefs.shape,
            fingerDraws = prefs.fingerDraws, penSeen = prefs.penSeen
        )
    )
    val ui: StateFlow<NotepadUi> = _ui.asStateFlow()

    private val history = InkHistory()
    private var pendingSave: Job? = null
    private var dirty = false
    private var openId: String? = null

    /** Opens doc [id]; with [create], a blank one is made when there's none yet. */
    fun open(id: String, create: Boolean) {
        val clean = InkRules.validId(id) ?: return
        if (clean == openId) return
        flush()
        openId = clean
        history.clear()
        _ui.update { it.copy(doc = null, page = 0, loading = true, missing = false, selection = emptySet(), canUndo = false, canRedo = false, readText = null) }
        viewModelScope.launch {
            val doc = store.load(clean) ?: if (create) store.blank(clean, prefs.paper, prefs.template) else null
            if (openId != clean) return@launch
            _ui.update { it.copy(doc = doc, loading = false, missing = doc == null) }
        }
    }

    /** The bubble's handwriting, kept until it's saved as a note. */
    fun openDraft() = open(InkRules.DRAFT_ID, create = true)

    // Strokes.

    private fun changePage(record: Boolean = true, change: (List<InkStroke>) -> List<InkStroke>) {
        val s = _ui.value
        val doc = s.doc ?: return
        val page = doc.pages.getOrNull(s.page) ?: return
        val after = change(page.strokes)
        if (after == page.strokes) return
        if (record) history.record(InkHistory.Step(page.id, page.strokes, after))
        setDoc(InkRules.changePage(doc, s.page, System.currentTimeMillis()) { it.copy(strokes = after) })
    }

    private fun setDoc(doc: InkDoc, selection: Set<Int> = emptySet()) {
        _ui.update { it.copy(doc = doc, selection = selection, canUndo = history.canUndo, canRedo = history.canRedo) }
        dirty = true
        pendingSave?.cancel()
        pendingSave = viewModelScope.launch {
            delay(SAVE_AFTER_MS)
            flush()
        }
    }

    fun addStroke(stroke: InkStroke) = changePage { it + stroke }

    fun erase(indices: Set<Int>) = changePage { list -> list.filterIndexed { i, _ -> i !in indices } }

    fun select(indices: Set<Int>) = _ui.update { it.copy(selection = indices) }

    fun moveSelection(indices: Set<Int>, dx: Float, dy: Float) {
        changePage { list -> list.mapIndexed { i, s -> if (i in indices) InkGeometry.moved(s, dx, dy) else s } }
        _ui.update { it.copy(selection = indices) }
    }

    fun deleteSelection() {
        val sel = _ui.value.selection
        if (sel.isNotEmpty()) erase(sel)
    }

    /** A copy of the selection, a little down and right, and selected in its place. */
    fun duplicateSelection() {
        val sel = _ui.value.selection
        val strokes = _ui.value.current?.strokes ?: return
        if (sel.isEmpty()) return
        val copies = sel.sorted().mapNotNull { strokes.getOrNull(it) }.map { InkGeometry.moved(it, 24f, 24f) }
        changePage { it + copies }
        _ui.update { it.copy(selection = (strokes.size until strokes.size + copies.size).toSet()) }
    }

    fun clearPage() = changePage { emptyList() }

    fun undo() = history.undo()?.let { step(it.pageId, it.before) }

    fun redo() = history.redo()?.let { step(it.pageId, it.after) }

    private fun step(pageId: String, strokes: List<InkStroke>) {
        val doc = _ui.value.doc ?: return
        val index = doc.pages.indexOfFirst { it.id == pageId }
        if (index < 0) return
        _ui.update { it.copy(page = index) }
        setDoc(InkRules.changePage(doc, index, System.currentTimeMillis()) { it.copy(strokes = strokes) })
    }

    // The pen.

    fun setTool(tool: InkTool) {
        prefs.tool = tool
        _ui.update { it.copy(tool = tool, colour = prefs.colour(tool), size = prefs.size(tool), selection = if (tool == InkTool.SELECT) it.selection else emptySet()) }
    }

    fun setColour(colour: InkColour) {
        val tool = _ui.value.tool
        prefs.setColour(tool, colour)
        _ui.update { it.copy(colour = colour) }
    }

    fun setSize(size: InkSize) {
        val tool = _ui.value.tool
        prefs.setSize(tool, size)
        _ui.update { it.copy(size = size) }
    }

    fun setShape(shape: ShapeKind) {
        prefs.shape = shape
        prefs.tool = InkTool.SHAPES
        _ui.update { it.copy(shape = shape, tool = InkTool.SHAPES, colour = prefs.colour(InkTool.SHAPES), size = prefs.size(InkTool.SHAPES)) }
    }

    fun setFingerDraws(on: Boolean) {
        prefs.fingerDraws = on
        _ui.update { it.copy(fingerDraws = on) }
    }

    /** The first pen here: from now a finger moves the page instead of writing. */
    fun penSeen() {
        if (prefs.penSeen) return
        prefs.penSeen = true
        prefs.fingerDraws = false
        _ui.update { it.copy(penSeen = true, fingerDraws = false, message = "Pen found: your finger now moves and zooms the page. Change it under Size.") }
    }

    // Paper and pages.

    fun setPaper(paper: Paper, argb: Int = 0) {
        val doc = _ui.value.doc ?: return
        if (paper != Paper.MORE) prefs.paper = paper
        setDoc(doc.copy(paper = paper, paperArgb = argb, updatedAt = System.currentTimeMillis()), _ui.value.selection)
    }

    /** (2.22) The printed lines for this page, or [everyPage]; new notes start with them too. */
    fun setTemplate(template: InkTemplate, everyPage: Boolean) {
        val s = _ui.value
        val doc = s.doc ?: return
        prefs.template = template.id
        val now = System.currentTimeMillis()
        val next = if (everyPage) doc.copy(pages = doc.pages.map { it.copy(template = template.id) }, updatedAt = now)
        else InkRules.changePage(doc, s.page, now) { it.copy(template = template.id) }
        setDoc(next, s.selection)
    }

    // (2.23) Trace sheets.

    /** How the last trace sheet was made, for the builder to start from. */
    fun traceDefaults(): Triple<InkTemplate, Int, TraceReadings> = Triple(prefs.traceSquare, prefs.traceCount, prefs.traceReadings)

    /** Characters from your flashcards, the ones due soonest first. */
    suspend fun cardCharacters(): String = withContext(Dispatchers.IO) {
        val cards = runCatching { dao.getAllVocabulary() }.getOrDefault(emptyList()).sortedBy { it.nextReviewAt }
        TraceRules.chars(cards.joinToString("") { it.term }).take(CARD_CHARS).joinToString("")
    }

    /**
     * A trace sheet for the characters in [text]: a page for every few, with their Pinyin and
     * Jyutping from the dictionary on the device. It takes the open page's place if that's empty,
     * or goes after it.
     */
    fun makeTraceSheet(text: String, square: InkTemplate, traces: Int, readings: TraceReadings) {
        val chars = TraceRules.chars(text)
        if (chars.isEmpty()) {
            _ui.update { it.copy(message = "Type some Chinese characters first.") }
            return
        }
        prefs.traceSquare = square
        prefs.traceCount = traces
        prefs.traceReadings = readings
        viewModelScope.launch {
            val rows = chars.map { ch ->
                TraceRow(
                    ch,
                    pinyin = if (readings == TraceReadings.JYUTPING || readings == TraceReadings.NONE) "" else readingOf(ch, SpeechLanguage.MANDARIN),
                    jyutping = if (readings == TraceReadings.PINYIN || readings == TraceReadings.NONE) "" else readingOf(ch, SpeechLanguage.CANTONESE)
                )
            }
            val s = _ui.value
            val doc = s.doc ?: return@launch
            val sheets = TraceRules.pages(rows, square, traces, readings)
            val (next, at) = InkRules.placeSheets(doc, s.page, sheets, store::newPageId, System.currentTimeMillis())
            if (next === doc) {
                _ui.update { it.copy(message = "A note holds up to ${InkRules.MAX_PAGES} pages.") }
                return@launch
            }
            setDoc(next)
            _ui.update { it.copy(page = at, message = "Trace sheet ready: ${chars.size} ${if (chars.size == 1) "character" else "characters"}.") }
        }
    }

    /** One character's reading, or "" when the dictionary doesn't have it. */
    private suspend fun readingOf(ch: String, language: SpeechLanguage): String {
        val r = runCatching { dictionary.romanize(ch, language) }.getOrDefault("").trim()
        return if (r.isEmpty() || r == ch) "" else TraceRules.cleanReading(r)
    }

    fun goToPage(index: Int) {
        val doc = _ui.value.doc ?: return
        if (index !in doc.pages.indices) return
        _ui.update { it.copy(page = index, selection = emptySet()) }
    }

    fun addPage() {
        val s = _ui.value
        val doc = s.doc ?: return
        if (doc.pages.size >= InkRules.MAX_PAGES) {
            _ui.update { it.copy(message = "A note holds up to ${InkRules.MAX_PAGES} pages.") }
            return
        }
        setDoc(InkRules.addPage(doc, s.page, store.newPageId(), System.currentTimeMillis()))
        _ui.update { it.copy(page = s.page + 1) }
    }

    fun removePage() {
        val s = _ui.value
        val doc = s.doc ?: return
        val next = InkRules.removePage(doc, s.page, System.currentTimeMillis())
        // A removed page can't come back with Undo, so its steps go too.
        history.clear()
        _ui.update { it.copy(page = s.page.coerceAtMost(next.pages.lastIndex)) }
        setDoc(next)
    }

    fun clearMessage() = _ui.update { it.copy(message = null) }

    // Saving.

    /** Writes the open doc now, if it changed. */
    fun flush() {
        pendingSave?.cancel()
        pendingSave = null
        if (!dirty) return
        dirty = false
        _ui.value.doc?.let(store::save)
    }

    /**
     * (Bubble) The draft becomes a handwritten note, and a fresh page takes its place. [done] is
     * told the note's id, or null if nothing was written.
     */
    fun saveDraftAsNote(done: (String?) -> Unit) {
        flush()
        viewModelScope.launch {
            val kept = store.keepDraft()
            if (kept == null) {
                _ui.update { it.copy(message = "Write something first.") }
                done(null)
                return@launch
            }
            val now = System.currentTimeMillis()
            val note = Note(UUID.randomUUID().toString(), "", now, now, ink = kept.id)
            notes.save(note)
            openId = null
            history.clear()
            val fresh = store.blank(InkRules.DRAFT_ID, kept.paper, kept.pages.lastOrNull()?.template ?: InkRules.BLANK)
            openId = InkRules.DRAFT_ID
            _ui.update { it.copy(doc = fresh, page = 0, selection = emptySet(), canUndo = false, canRedo = false, message = "Saved to Notes.") }
            done(note.id)
        }
    }

    /** Page [index] as a PNG, to the file you picked. */
    fun savePicture(uri: Uri) {
        val s = _ui.value
        val doc = s.doc ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = InkPainter.picture(doc, s.page, PICTURE_WIDTH) ?: return@runCatching false
                    try {
                        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                        } ?: false
                    } finally {
                        bitmap.recycle()
                    }
                }.getOrDefault(false)
            }
            _ui.update { it.copy(message = if (ok) "Page saved as a picture." else "Couldn't save the picture.") }
        }
    }

    fun pictureName(): String = "Handwritten note, page ${_ui.value.page + 1}.png"

    /**
     * Reads the open page's writing with the photo reader (on the device, no download): neat
     * print reads best, joined-up writing less so.
     */
    fun readWriting() {
        val s = _ui.value
        val doc = s.doc ?: return
        if (s.current?.strokes.isNullOrEmpty()) {
            _ui.update { it.copy(message = "Nothing written on this page yet.") }
            return
        }
        _ui.update { it.copy(reading = true, readText = null) }
        viewModelScope.launch {
            val text = try {
                val bitmap = withContext(Dispatchers.Default) { InkPainter.picture(doc, s.page, READ_WIDTH, forReading = true) }
                if (bitmap == null) "" else try {
                    // The Chinese reader reads Latin letters too, so it decides the script.
                    val first = reader.read(bitmap, OcrScript.CHINESE).text
                    when (OcrScript.guess(first)) {
                        OcrScript.CHINESE -> first
                        OcrScript.JAPANESE -> reader.read(bitmap, OcrScript.JAPANESE).text
                        OcrScript.LATIN -> reader.read(bitmap, OcrScript.LATIN).text.ifBlank { first }
                    }
                } finally {
                    bitmap.recycle()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ""
            }
            _ui.update { it.copy(reading = false, readText = text.trim()) }
        }
    }

    fun closeReading() = _ui.update { it.copy(readText = null, reading = false) }

    override fun onCleared() {
        flush()
        super.onCleared()
    }

    companion object {
        private const val SAVE_AFTER_MS = 600L
        private const val PICTURE_WIDTH = 2000
        private const val READ_WIDTH = 1600
        private const val CARD_CHARS = 16
    }
}
