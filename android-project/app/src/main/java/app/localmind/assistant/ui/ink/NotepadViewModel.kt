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
import app.localmind.assistant.domain.ink.Guides
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkGeometry
import app.localmind.assistant.domain.ink.InkHistory
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.PaperInk
import app.localmind.assistant.domain.ink.InkSize
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkTemplate
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.InkTools
import app.localmind.assistant.domain.ink.InkSvg
import app.localmind.assistant.domain.ink.PageSize
import app.localmind.assistant.domain.ink.Paper
import app.localmind.assistant.domain.ink.PressureFeel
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
    /** (2.86.2) The size pages open at (1 fits the width). */
    val pageZoom: Float = 1f,
    /** (2.83) The pens on the big tablet's palette. */
    val presets: List<app.localmind.assistant.domain.ink.PenPreset> = emptyList(),
    val selection: Set<Int> = emptySet(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** Reading your writing: true while it's read, then the words (or "" if none were found). */
    val reading: Boolean = false,
    val readText: String? = null,
    /** A line to show once. */
    val message: String? = null,
    /** (2.95.12) The palette before a pen was taken off, while [message] offers it back. */
    val undoPens: List<app.localmind.assistant.domain.ink.PenPreset>? = null,
    /** (2.72) The layer chosen to draw on; see [activeLayer]. */
    val layer: String = InkRules.BASE_LAYER,
    /** (2.72) Why the note's file can't open here, when it can't. */
    val unreadable: InkStore.Unreadable? = null,
    /** (2.73) The tool's own colour (0: [colour] from the palette), width scale and see-through. */
    val argb: Int = 0,
    val width: Float = 1f,
    val opacity: Float = 1f,
    val recent: List<Int> = emptyList(),
    val eraseMode: InkTools.EraseMode = InkTools.EraseMode.WHOLE,
    val eraserSize: InkTools.EraserSize = InkTools.EraserSize.MEDIUM,
    /** (2.76) The size new pages take, the guides, the pressure feel, filled shapes, and the eyedropper waiting for a tap. */
    val pageSize: PageSize = PageSize.A4,
    val guides: Guides = Guides(),
    val pressure: PressureFeel = PressureFeel.NORMAL,
    /** (2.89) How much a line is steadied as it's drawn. */
    val smoothing: app.localmind.assistant.domain.ink.Smoothing = app.localmind.assistant.domain.ink.Smoothing.LIGHT,
    val fillShapes: Boolean = false,
    val picking: Boolean = false,
    /** (2.76) A photo is being read in. */
    val addingPhoto: Boolean = false,
    /** (2.79) Where the ruler lies, once it's been moved (null: its first place on the page). */
    val ruler: app.localmind.assistant.domain.ink.Ruler? = null,
    /**
     * (2.94) Writing on a PDF: each of its pages' width over height (null for a handwritten
     * note), and the PDF page drawn under the writing ([under], for page [underPage]).
     */
    val paperRatios: List<Float>? = null,
    val under: android.graphics.Bitmap? = null,
    val underPage: Int = -1
) {
    /** (2.94) True while the doc is writing on a PDF. */
    val onPaper: Boolean get() = paperRatios != null

    val current: InkPage? get() = doc?.pages?.getOrNull(page)

    /** The layer new strokes go on: the one chosen, if this page has it, else the page's top open one. */
    val activeLayer: String get() = current?.let { p -> layer.takeIf { id -> p.layers.any { it.id == id } } ?: InkRules.startLayer(p) } ?: InkRules.BASE_LAYER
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
            fingerDraws = prefs.fingerDraws, penSeen = prefs.penSeen,
            argb = prefs.argb(prefs.tool), width = prefs.width(prefs.tool), opacity = prefs.opacity(prefs.tool), recent = prefs.recent, presets = prefs.presets, pageZoom = prefs.pageZoom,
            eraseMode = prefs.eraseMode, eraserSize = prefs.eraserSize,
            pageSize = prefs.pageSize, guides = prefs.guides, pressure = prefs.pressure, smoothing = prefs.smoothing, fillShapes = prefs.fillShapes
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
        paperBeyond = emptyList()
        history.clear()
        _ui.update {
            it.copy(
                doc = null, page = 0, loading = true, missing = false, unreadable = null, selection = emptySet(), canUndo = false, canRedo = false, readText = null,
                paperRatios = null, under = null, underPage = -1
            )
        }
        viewModelScope.launch {
            val loaded = store.load(clean)
            // (2.72) A file that's here but can't be read is never replaced by a blank page.
            val why = if (loaded == null) store.unreadable(clean) else null
            val doc = loaded ?: if (create && why == null) store.blank(clean, prefs.paper, prefs.template) else null
            if (openId != clean) return@launch
            _ui.update { it.copy(doc = doc, loading = false, missing = doc == null && why == null, unreadable = why) }
        }
    }

    /** The bubble's handwriting, kept until it's saved as a note. */
    fun openDraft() = open(InkRules.DRAFT_ID, create = true)

    // --- (2.94) writing on a PDF ----------------------------------------------------------------

    /** Pages written on past the end of the paper's file (it was replaced by a shorter one): kept, not shown. */
    private var paperBeyond: List<InkPage> = emptyList()

    private val onPaper: Boolean get() = PaperInk.isPaperId(openId)

    /**
     * Opens your writing on the paper [bookId], whose pages have the shapes [ratios] (width over
     * height), at page [at]. Opening the one that's open only moves to [at].
     */
    fun openPaper(bookId: String, ratios: List<Float>, at: Int) {
        val id = PaperInk.idFor(bookId)
        if (id == openId && _ui.value.paperRatios?.size == ratios.size) {
            // Still being read: it opens at [at] when it's in.
            if (_ui.value.doc == null) _ui.update { it.copy(page = at.coerceIn(0, (ratios.size - 1).coerceAtLeast(0))) } else goToPage(at)
            return
        }
        flush()
        openId = id
        paperBeyond = emptyList()
        history.clear()
        val start = at.coerceIn(0, (ratios.size - 1).coerceAtLeast(0))
        _ui.update {
            it.copy(
                doc = null, page = start, loading = true, missing = false, unreadable = null, selection = emptySet(), canUndo = false, canRedo = false, readText = null,
                paperRatios = ratios, under = null, underPage = -1
            )
        }
        viewModelScope.launch {
            val saved = store.load(id)
            // A file that's here but can't be read (from a newer SlothLlama) is never written over.
            val why = if (saved == null) store.unreadable(id) else null
            if (openId != id) return@launch
            if (why != null) {
                _ui.update { it.copy(loading = false, unreadable = why) }
                return@launch
            }
            val opened = PaperInk.open(id, saved, ratios.size, System.currentTimeMillis())
            paperBeyond = opened.beyond
            _ui.update { it.copy(doc = opened.doc, loading = false) }
        }
    }

    /** The PDF page [page] to draw under the writing, once it's drawn (kept only while it's that page). */
    fun showUnder(page: Int, picture: android.graphics.Bitmap?) {
        _ui.update { if (it.page == page && it.onPaper) it.copy(under = picture, underPage = page) else it }
    }

    /** Every note on the paper [bookId] goes (asked first, on the screen). */
    fun clearPaper(bookId: String) {
        val id = PaperInk.idFor(bookId)
        if (openId == id) {
            pendingSave?.cancel()
            pendingSave = null
            dirty = false
            history.clear()
            paperBeyond = emptyList()
            _ui.update { s ->
                s.copy(
                    doc = s.doc?.let { d -> d.copy(pages = d.pages.map { p -> InkRules.newPage(p.id) }) },
                    selection = emptySet(), canUndo = false, canRedo = false, message = "Your notes on this paper are cleared."
                )
            }
        }
        store.delete(id)
    }

    // Strokes.

    /** The open page changed by [change] (its strokes and, from 2.72, its layers), as one Undo step. */
    private fun changePage(record: Boolean = true, change: (InkPage) -> InkPage) {
        val s = _ui.value
        val doc = s.doc ?: return
        val page = doc.pages.getOrNull(s.page) ?: return
        val after = change(page)
        if (after == page) return
        if (record) history.record(InkHistory.Step(page.id, page, after))
        setDoc(InkRules.changePage(doc, s.page, System.currentTimeMillis()) { after })
    }

    private fun changeStrokes(change: (List<InkStroke>) -> List<InkStroke>) = changePage { it.copy(strokes = change(it.strokes)) }

    /** Only strokes on layers that are shown and unlocked can be erased, selected or moved. */
    private fun editable(indices: Set<Int>): Set<Int> {
        val page = _ui.value.current ?: return emptySet()
        return indices intersect InkRules.editable(page)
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

    fun addStroke(stroke: InkStroke) {
        val page = _ui.value.current ?: return
        val doc = _ui.value.doc ?: return
        if (onPaper && PaperInk.full(doc, paperBeyond, _ui.value.page)) {
            _ui.update { it.copy(message = "You can write on up to ${PaperInk.MAX_WRITTEN} pages of a paper.") }
            return
        }
        if (!InkRules.canDrawOn(page, stroke.layer)) {
            layerBlocked()
            return
        }
        changeStrokes { it + stroke }
    }

    /** (2.72) A stroke was started on a layer that's hidden or locked. */
    fun layerBlocked() {
        val s = _ui.value
        val layer = s.current?.layers?.firstOrNull { it.id == s.activeLayer } ?: return
        _ui.update { it.copy(message = "“${layer.name}” is ${if (!layer.visible) "hidden" else "locked"}: show or unlock it, or pick another layer.") }
    }

    fun erase(indices: Set<Int>) {
        val ok = editable(indices)
        if (ok.isNotEmpty()) changeStrokes { list -> list.filterIndexed { i, _ -> i !in ok } }
    }

    fun select(indices: Set<Int>) = _ui.update { it.copy(selection = editable(indices)) }

    fun moveSelection(indices: Set<Int>, dx: Float, dy: Float) {
        val ok = editable(indices)
        changeStrokes { list -> list.mapIndexed { i, s -> if (i in ok) InkGeometry.moved(s, dx, dy) else s } }
        _ui.update { it.copy(selection = ok) }
    }

    /** (2.73) The eraser rubbed out parts of strokes: each touched stroke gives way to what's left of it. */
    fun erasePart(pieces: Map<Int, List<InkStroke>>) {
        val ok = editable(pieces.keys)
        if (ok.isEmpty()) return
        changeStrokes { list -> list.flatMapIndexed { i, s -> if (i in ok) pieces[i].orEmpty() else listOf(s) } }
    }

    /** (2.73) The selection turned, sized or flipped about its centre, and still selected. */
    fun turnSelection(indices: Set<Int>, turn: InkTools.Turn) {
        val ok = editable(indices)
        if (ok.isEmpty() || turn.isNone) return
        changeStrokes { list -> list.mapIndexed { i, s -> if (i in ok) InkTools.turned(s, turn) else s } }
        _ui.update { it.copy(selection = ok) }
    }

    fun flipSelection(sideways: Boolean) {
        val s = _ui.value
        val strokes = s.current?.strokes ?: return
        val box = InkGeometry.bounds(s.selection.mapNotNull { strokes.getOrNull(it) }) ?: return
        turnSelection(s.selection, InkTools.Turn((box.left + box.right) / 2, (box.top + box.bottom) / 2, flipX = sideways, flipY = !sideways))
    }

    /** (2.73) The selection onto another layer (it keeps its place in the drawing order of that layer). */
    fun selectionToLayer(layer: String) {
        val s = _ui.value
        val page = s.current ?: return
        if (!InkRules.canDrawOn(page, layer)) {
            _ui.update { it.copy(message = "That layer is hidden or locked.") }
            return
        }
        val ok = editable(s.selection)
        if (ok.isEmpty()) return
        changeStrokes { list -> list.mapIndexed { i, st -> if (i in ok) st.copy(layer = layer) else st } }
        _ui.update { it.copy(layer = layer, selection = ok) }
    }

    /**
     * (2.73) A stroke held still at its end became a straight line, box or oval: two steps, so
     * Undo gives back the stroke as you drew it.
     */
    fun straightened(drawn: InkStroke, shape: InkStroke, kind: ShapeKind) {
        val page = _ui.value.current ?: return
        if (!InkRules.canDrawOn(page, shape.layer)) {
            layerBlocked()
            return
        }
        changeStrokes { it + drawn }
        changeStrokes { list -> list.dropLast(1) + shape }
        _ui.update { it.copy(message = "Straightened into ${if (kind == ShapeKind.LINE) "a line" else if (kind == ShapeKind.RECT) "a box" else "an oval"}. Undo for the stroke as you drew it.") }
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
        changeStrokes { it + copies }
        _ui.update { it.copy(selection = (strokes.size until strokes.size + copies.size).toSet()) }
    }

    /** Clears the page, but (2.72) only layers that are shown and unlocked. */
    fun clearPage() {
        val page = _ui.value.current ?: return
        val keep = InkRules.editable(page)
        changeStrokes { list -> list.filterIndexed { i, _ -> i !in keep } }
    }

    fun undo() = history.undo()?.let { step(it.pageId, it.before) }

    fun redo() = history.redo()?.let { step(it.pageId, it.after) }

    private fun step(pageId: String, page: InkPage) {
        val doc = _ui.value.doc ?: return
        val index = doc.pages.indexOfFirst { it.id == pageId }
        if (index < 0) return
        _ui.update { it.copy(page = index) }
        setDoc(InkRules.changePage(doc, index, System.currentTimeMillis()) { page })
    }

    // (2.72) Layers.

    fun pickLayer(id: String) = _ui.update { it.copy(layer = id, selection = emptySet()) }

    fun addLayer() {
        val s = _ui.value
        val page = s.current ?: return
        if (page.layers.size >= InkRules.MAX_LAYERS) {
            _ui.update { it.copy(message = "A page holds up to ${InkRules.MAX_LAYERS} layers.") }
            return
        }
        val id = newLayerId()
        changePage { InkRules.addLayer(it, id, above = s.activeLayer) }
        pickLayer(id)
    }

    fun toggleVisible(id: String) = changePage { p -> InkRules.changeLayer(p, id) { it.copy(visible = !it.visible) } }

    fun toggleLocked(id: String) = changePage { p -> InkRules.changeLayer(p, id) { it.copy(locked = !it.locked) } }

    fun renameLayer(id: String, name: String) = changePage { p -> InkRules.changeLayer(p, id) { it.copy(name = name) } }

    /** While the slider moves the page shows it ([record] false); one Undo step when it's let go. */
    private var opacityBefore: InkPage? = null

    fun setOpacity(id: String, opacity: Float, done: Boolean) {
        val page = _ui.value.current ?: return
        if (opacityBefore == null) opacityBefore = page
        changePage(record = false) { p -> InkRules.changeLayer(p, id) { it.copy(opacity = opacity) } }
        if (done) {
            val before = opacityBefore
            opacityBefore = null
            val after = _ui.value.current
            if (before != null && after != null) {
                history.record(InkHistory.Step(after.id, before, after))
                _ui.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }
            }
        }
    }

    fun moveLayer(id: String, by: Int) = changePage { InkRules.moveLayer(it, id, by) }

    fun duplicateLayer(id: String) {
        val page = _ui.value.current ?: return
        if (page.layers.size >= InkRules.MAX_LAYERS) {
            _ui.update { it.copy(message = "A page holds up to ${InkRules.MAX_LAYERS} layers.") }
            return
        }
        val copy = newLayerId()
        changePage { InkRules.duplicateLayer(it, id, copy) }
        pickLayer(copy)
    }

    fun mergeDown(id: String) {
        val page = _ui.value.current ?: return
        val i = page.layers.indexOfFirst { it.id == id }
        if (i <= 0) return
        changePage { InkRules.mergeDown(it, id) }
        pickLayer(page.layers[i - 1].id)
    }

    /** The layer and its strokes go (Undo brings them back); the last layer is only emptied. */
    fun deleteLayer(id: String) {
        changePage { InkRules.removeLayer(it, id) }
        _ui.update { it.copy(selection = emptySet()) }
    }

    private fun newLayerId(): String = "L" + UUID.randomUUID().toString().replace("-", "").take(10)

    // The pen.

    fun setTool(tool: InkTool) {
        prefs.tool = tool
        _ui.update {
            it.copy(
                tool = tool, colour = prefs.colour(tool), size = prefs.size(tool), selection = if (tool == InkTool.SELECT) it.selection else emptySet(),
                argb = prefs.argb(tool), width = prefs.width(tool), opacity = prefs.opacity(tool)
            )
        }
    }

    /** One of the six colours that suit any paper (and the tool's own colour put aside). */
    fun setColour(colour: InkColour) {
        val tool = _ui.value.tool
        prefs.setColour(tool, colour)
        prefs.setArgb(tool, 0)
        _ui.update { it.copy(colour = colour, argb = 0) }
    }

    /** (2.73) Any colour, from the picker or a hex; [keep]: it joins the recent ones (not while a finger is still dragging). */
    fun setCustomColour(argb: Int, keep: Boolean = true) {
        val tool = _ui.value.tool
        val opaque = argb or OPAQUE
        prefs.setArgb(tool, opaque)
        val recent = if (keep) InkTools.remember(_ui.value.recent, opaque).also { prefs.recent = it } else _ui.value.recent
        _ui.update { it.copy(argb = opaque, recent = recent) }
    }

    /** (2.83) A preset from the palette: its tool, then its colour and width for that tool. */
    fun usePreset(p: app.localmind.assistant.domain.ink.PenPreset) {
        setTool(p.tool)
        if (p.argb != 0) setCustomColour(p.argb, keep = false) else setColour(p.colour)
        setWidth(p.width)
    }

    /** (2.83) The pen in hand kept on the palette (a drawing tool only). */
    fun keepPreset() {
        val u = _ui.value
        if (!u.tool.inks) return
        val next = app.localmind.assistant.domain.ink.PenPresets.add(u.presets, app.localmind.assistant.domain.ink.PenPreset(u.tool, u.colour, u.argb, u.width))
        prefs.presets = next
        _ui.update { it.copy(presets = next) }
    }

    /** (2.86.2) Pinched to [zoom]: a page smaller than the width is kept as the size to open at. */
    fun zoomed(zoom: Float) {
        // (2.94) Zooming a PDF's page doesn't change the size your notepad's pages open at.
        if (onPaper) return
        val keep = zoom.coerceIn(app.localmind.assistant.ui.ink.InkSurface.MIN_ZOOM, 1f)
        if (keep == _ui.value.pageZoom) return
        prefs.pageZoom = keep
        _ui.update { it.copy(pageZoom = keep) }
    }

    /** A pen off the palette; (2.95.12) the message that says so offers it back. */
    fun removePreset(index: Int) {
        val before = _ui.value.presets
        val next = app.localmind.assistant.domain.ink.PenPresets.remove(before, index)
        if (next == before) return
        prefs.presets = next
        _ui.update { it.copy(presets = next, message = "Pen taken off the palette", undoPens = before) }
    }

    /** (2.95.12) The palette as it was before the pen in the message went. */
    fun undoRemovePreset() {
        val before = _ui.value.undoPens ?: return
        prefs.presets = before
        _ui.update { it.copy(presets = before, undoPens = null) }
    }

    fun setSize(size: InkSize) {
        val tool = _ui.value.tool
        prefs.setSize(tool, size)
        prefs.setWidth(tool, size.scale)
        _ui.update { it.copy(size = size, width = size.scale) }
    }

    /** (2.73) The width slider: a scale on the tool's own width. */
    fun setWidth(width: Float) {
        val tool = _ui.value.tool
        prefs.setWidth(tool, width)
        _ui.update { it.copy(width = width.coerceIn(InkTools.MIN_WIDTH, InkTools.MAX_WIDTH)) }
    }

    fun setPenOpacity(opacity: Float) {
        val tool = _ui.value.tool
        prefs.setOpacity(tool, opacity)
        _ui.update { it.copy(opacity = opacity.coerceIn(NotepadPrefs.MIN_OPACITY, 1f)) }
    }

    fun setEraseMode(mode: InkTools.EraseMode) {
        prefs.eraseMode = mode
        _ui.update { it.copy(eraseMode = mode) }
    }

    fun setEraserSize(size: InkTools.EraserSize) {
        prefs.eraserSize = size
        _ui.update { it.copy(eraserSize = size) }
    }

    fun setShape(shape: ShapeKind) {
        prefs.shape = shape
        _ui.update { it.copy(shape = shape) }
        // (2.95.12) With the shapes' own colour, width and see-through: the last tool's stayed.
        setTool(InkTool.SHAPES)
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

    /** (2.88) The first full screen here says, once, how to leave it. */
    fun enteredFullScreen() {
        if (prefs.fullScreenSeen) return
        prefs.fullScreenSeen = true
        _ui.update { it.copy(message = "Full screen. Back, or the button at the top, brings everything back.") }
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
        val cards = runCatching { dao.getAllVocabulary() }.getOrDefault(emptyList()).filter { it.targetLanguage != app.localmind.assistant.data.study.StudyLanguage.IDEAS.code }.sortedBy { it.nextReviewAt }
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
        // (2.94) A paper's pages are its PDF's.
        if (onPaper) return
        val s = _ui.value
        val doc = s.doc ?: return
        if (doc.pages.size >= InkRules.MAX_PAGES) {
            _ui.update { it.copy(message = "A note holds up to ${InkRules.MAX_PAGES} pages.") }
            return
        }
        setDoc(InkRules.addPage(doc, s.page, store.newPageId(), System.currentTimeMillis(), s.pageSize))
        _ui.update { it.copy(page = s.page + 1) }
    }

    fun removePage() {
        if (onPaper) return
        val s = _ui.value
        val doc = s.doc ?: return
        val gone = doc.pages.getOrNull(s.page)?.id
        val next = InkRules.removePage(doc, s.page, System.currentTimeMillis())
        // A removed page can't come back with Undo, so its steps go too; (2.89) only its own.
        gone?.let(history::dropPage)
        _ui.update { it.copy(page = s.page.coerceAtMost(next.pages.lastIndex)) }
        setDoc(next)
    }

    fun clearMessage() = _ui.update { it.copy(message = null, undoPens = null) }

    // (2.76) Page sizes, guides, pressure, fills, the eyedropper and photos.

    /** New pages take [size]; so does this one while it's empty. */
    fun setPageSize(size: PageSize) {
        prefs.pageSize = size
        val s = _ui.value
        _ui.update { it.copy(pageSize = size) }
        val page = s.current ?: return
        when {
            page.trace != null -> _ui.update { it.copy(message = "A trace sheet stays A4. New pages will be ${size.label}.") }
            !InkRules.isEmpty(page) -> _ui.update { it.copy(message = "New pages will be ${size.label}. This one already has writing, so it keeps its size.") }
            else -> changePage { InkRules.resize(it, size) }
        }
    }

    fun setGuides(guides: Guides) {
        prefs.guides = guides
        _ui.update { it.copy(guides = guides) }
    }

    /** (2.79) The ruler on or off (it comes back where it lay). */
    fun setRuler(on: Boolean) = setGuides(_ui.value.guides.copy(ruler = on))

    /** (2.79) Where the ruler was moved or turned to. */
    fun rulerMoved(r: app.localmind.assistant.domain.ink.Ruler) = _ui.update { it.copy(ruler = r) }

    fun setPressure(feel: PressureFeel) {
        prefs.pressure = feel
        _ui.update { it.copy(pressure = feel) }
    }

    fun setSmoothing(s: app.localmind.assistant.domain.ink.Smoothing) {
        prefs.smoothing = s
        _ui.update { it.copy(smoothing = s) }
    }

    fun setFillShapes(on: Boolean) {
        prefs.fillShapes = on
        _ui.update { it.copy(fillShapes = on) }
    }

    /** The next tap on the page picks its colour. */
    fun startPicking() = _ui.update { it.copy(picking = true, message = "Tap the page where the colour is.") }

    fun stopPicking() = _ui.update { it.copy(picking = false) }

    /** The eyedropper's colour, as the pen's own (and among the recent ones). */
    fun picked(argb: Int) {
        _ui.update { it.copy(picking = false) }
        if (!_ui.value.tool.inks) setTool(InkTool.PEN)
        setCustomColour(argb)
        _ui.update { it.copy(message = "Picked #%06X.".format(argb and 0xFFFFFF)) }
    }

    /**
     * The picture at [uri] read in (turned upright, scaled, written again as JPEG, its file's
     * details left behind) and put on the open page as a locked photo layer at the bottom.
     */
    fun addPhoto(uri: Uri) {
        val s = _ui.value
        val doc = s.doc ?: return
        val page = s.current ?: return
        if (page.layers.size >= InkRules.MAX_LAYERS) {
            _ui.update { it.copy(message = "A page holds up to ${InkRules.MAX_LAYERS} layers.") }
            return
        }
        if (doc.photos.size >= InkRules.MAX_PHOTOS) {
            _ui.update { it.copy(message = "A note holds up to ${InkRules.MAX_PHOTOS} photos.") }
            return
        }
        _ui.update { it.copy(addingPhoto = true) }
        viewModelScope.launch {
            val photo = withContext(Dispatchers.IO) { runCatching { InkPhotos.fromPicker(context.contentResolver, uri) } }
            _ui.update { it.copy(addingPhoto = false) }
            photo.onFailure { e -> _ui.update { it.copy(message = (e as? InkPhotos.PhotoProblem)?.message ?: "That picture couldn't come in.") } }
            val ph = photo.getOrNull() ?: return@launch
            val cur = _ui.value
            val d = cur.doc ?: return@launch
            if (d.id != doc.id) return@launch
            if (!InkRules.roomForPhoto(d, ph.jpeg.size)) {
                _ui.update { it.copy(message = "There's no room for another photo in this note.") }
                return@launch
            }
            val before = d.pages.getOrNull(cur.page) ?: return@launch
            val layerId = newLayerId()
            val next = InkRules.addPhoto(d, cur.page, ph, layerId, System.currentTimeMillis())
            if (next === d) return@launch
            // The page's change can be undone (the photo's bytes stay in the note until it's saved without it).
            next.pages.getOrNull(cur.page)?.let { after -> history.record(InkHistory.Step(before.id, before, after)) }
            setDoc(next)
            _ui.update { it.copy(message = "Photo added under the ink: locked and half see-through, to trace over. Unlock it in Layers to move its opacity.") }
        }
    }

    // Saving.

    /** Writes the open doc now, if it changed. */
    fun flush() {
        pendingSave?.cancel()
        pendingSave = null
        if (!dirty) return
        dirty = false
        val doc = _ui.value.doc ?: return
        // (2.94) A paper keeps only the pages written on; with none left, its file goes.
        if (onPaper) {
            val kept = PaperInk.forSaving(doc, paperBeyond)
            if (kept == null) store.delete(doc.id) else store.save(kept)
            return
        }
        store.save(doc)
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

    /** Page [index] as a PNG, to the file you picked; (2.73) [clear]: no paper, see-through around the writing. */
    fun savePicture(uri: Uri, clear: Boolean = false) {
        val s = _ui.value
        val doc = s.doc ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = InkPainter.picture(doc, s.page, PICTURE_WIDTH, clear = clear) ?: return@runCatching false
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

    fun svgName(): String = "Handwritten note, page ${_ui.value.page + 1}.svg"

    fun pdfName(): String = "Handwritten note.pdf"

    /** (2.73) The open page as SVG (each shown layer a group), to the file you picked. */
    fun saveSvg(uri: Uri) {
        val s = _ui.value
        val doc = s.doc ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val svg = InkSvg.page(doc, s.page) ?: return@runCatching false
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(svg.toByteArray(Charsets.UTF_8)) } != null
                }.getOrDefault(false)
            }
            _ui.update { it.copy(message = if (ok) "Page saved as SVG." else "Couldn't save the SVG.") }
        }
    }

    /**
     * (2.73) Every page in one PDF, A4, each drawn as a picture at 150 dpi (what Ink's brushes
     * draw, pressure and all), to the file you picked. One page is in memory at a time.
     */
    fun savePdf(uri: Uri) {
        val doc = _ui.value.doc ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val pdf = android.graphics.pdf.PdfDocument()
                    try {
                        doc.pages.indices.forEach { i ->
                            // (2.76) Each page in its own shape: A4's width (or height, sideways), the other side to match.
                            val p = doc.pages[i]
                            val wide = InkRules.width(p) > InkRules.PAGE_W
                            val pw = if (wide) PDF_H else PDF_W
                            val ph = (pw * InkRules.height(p) / InkRules.width(p)).toInt().coerceAtLeast(1)
                            val page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
                            val bitmap = InkPainter.picture(doc, i, if (wide) PDF_PICTURE_WIDTH * PDF_H / PDF_W else PDF_PICTURE_WIDTH)
                            if (bitmap != null) {
                                try {
                                    val dst = android.graphics.Rect(0, 0, pw, ph)
                                    page.canvas.drawBitmap(bitmap, null, dst, android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                            pdf.finishPage(page)
                        }
                        context.contentResolver.openOutputStream(uri, "wt")?.use { pdf.writeTo(it) } != null
                    } finally {
                        pdf.close()
                    }
                }.getOrDefault(false)
            }
            _ui.update { it.copy(message = if (ok) "Saved as a PDF: ${doc.pages.size} ${if (doc.pages.size == 1) "page" else "pages"}." else "Couldn't save the PDF.") }
        }
    }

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
        private const val OPAQUE = -0x1000000
        /** A PDF page: A4 in points; each page drawn at 150 dpi. */
        private const val PDF_W = 595
        private const val PDF_H = 842
        private const val PDF_PICTURE_WIDTH = 1240
    }
}
