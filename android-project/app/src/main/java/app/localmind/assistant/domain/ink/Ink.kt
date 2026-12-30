package app.localmind.assistant.domain.ink

/**
 * (2.21) The handwriting notepad's plain parts, kept apart from Android so they can be tested.
 *
 * A handwritten note is an [InkDoc]: one paper colour and a list of [InkPage]s, each with its
 * strokes. A page is [InkRules.PAGE_W] × [InkRules.PAGE_H] units (A4's shape), whatever the screen;
 * the screen fits the page's width and zooms from there. Strokes keep the points the pen or finger
 * gave (position, time, pressure, tilt), so they can be drawn again with any brush.
 */

/** What the pen does. The first six put ink down; the eraser, Select and Shapes work on it. */
enum class InkTool(val label: String, val inks: Boolean) {
    PEN("Pen", true),
    PENCIL("Pencil", true),
    BRUSH("Brush", true),
    MARKER("Marker", true),
    HIGHLIGHTER("Highlight", true),
    /** Strokes made with Shapes keep this tool, so they're drawn with an even line. */
    SHAPES("Shapes", true),
    ERASER("Eraser", false),
    SELECT("Select", false);

    companion object {
        /** The tools in the order the toolbar shows them. */
        val shown: List<InkTool> = listOf(PEN, PENCIL, BRUSH, MARKER, HIGHLIGHTER, ERASER, SELECT, SHAPES)
    }
}

/** What Shapes draws: a straight line, an arrow, a box or an oval, from where you start to where you lift. */
enum class ShapeKind(val label: String) { LINE("Line"), ARROW("Arrow"), RECT("Box"), ELLIPSE("Oval") }

/** The paper. Ink that would vanish on it ([InkColour.INK]) flips: black on light paper, white on dark. */
enum class Paper(val label: String, val argb: Int) {
    WHITE("White", 0xFFFFFFFF.toInt()),
    CREAM("Cream", 0xFFFBF6EA.toInt()),
    GREY("Grey", 0xFF2A2A2A.toInt()),
    BLACK("Black", 0xFF0B0B0B.toInt()),
    /** One of [InkRules.MORE_PAPERS], kept in [InkDoc.paperArgb]. */
    MORE("More", 0)
}

/** Ink colours, each with a shade for light paper and one for dark, so every colour reads on both. */
enum class InkColour(val label: String, val onLight: Int, val onDark: Int) {
    INK("Ink", 0xFF1C1C1C.toInt(), 0xFFF2F2F0.toInt()),
    BLUE("Blue", 0xFF2F5DB3.toInt(), 0xFF8FB2F0.toInt()),
    RED("Red", 0xFFC24A3A.toInt(), 0xFFFF8F7A.toInt()),
    GREEN("Green", 0xFF3D7A3A.toInt(), 0xFF9CC98A.toInt()),
    YELLOW("Yellow", 0xFFE0B437.toInt(), 0xFFF2C94C.toInt()),
    PURPLE("Purple", 0xFF6B4BA8.toInt(), 0xFFC7A8F0.toInt())
}

/**
 * (2.76) A page's shape, in page units: A4 upright (as every page was before), A4 sideways,
 * square, or long: A4's width, growing down as you write, up to [InkRules.LONG_MAX].
 */
enum class PageSize(val label: String, val w: Float, val h: Float, val grows: Boolean = false) {
    A4("A4 upright", 1000f, 1414f),
    A4_SIDEWAYS("A4 sideways", 1414f, 1000f),
    SQUARE("Square", 1000f, 1000f),
    LONG("Long (grows)", 1000f, 1414f, grows = true);

    companion object {
        fun of(name: String?): PageSize = entries.firstOrNull { it.name == name } ?: A4
    }
}

/**
 * (2.76) A picture to trace over, kept in the note itself (so backups, your other devices and a
 * sent note carry it): JPEG, at most [InkRules.MAX_PHOTO_SIDE] on its longer side. A photo layer
 * ([InkLayer.photo]) shows it, fitted to the page.
 */
class InkPhoto(val id: String, val width: Int, val height: Int, val jpeg: ByteArray) {
    override fun equals(other: Any?) = other is InkPhoto && other.id == id && other.width == width && other.height == height && other.jpeg.contentEquals(jpeg)
    override fun hashCode() = 31 * id.hashCode() + jpeg.size
}

/** How thick the line is, against each tool's own width. */
enum class InkSize(val label: String, val scale: Float) { FINE("Fine", 0.6f), MEDIUM("Medium", 1f), BOLD("Bold", 1.8f) }

/** One sample from the pen: where (page units), when (ms since the stroke began) and how. */
data class InkPoint(
    val x: Float,
    val y: Float,
    val t: Int,
    /** 0 to 1, or [InkRules.NONE] when the device didn't say. */
    val pressure: Float = InkRules.NONE,
    /** Radians from upright, 0 to π/2, or [InkRules.NONE]. */
    val tilt: Float = InkRules.NONE,
    /** Radians, 0 to 2π, or [InkRules.NONE]. */
    val orientation: Float = InkRules.NONE
)

/**
 * A stroke: the tool and colour it was made with, its width in page units, and its points.
 * (2.72) Which layer it's on ([layer], an [InkLayer.id] of its page), how see-through it is
 * ([opacity], 0 to 1, on top of its tool's own), and [argb]: a colour of its own, or 0 for
 * [colour], which flips to suit the paper.
 */
data class InkStroke(
    val tool: InkTool,
    val colour: InkColour,
    val size: Float,
    val points: List<InkPoint>,
    val layer: String = InkRules.BASE_LAYER,
    val opacity: Float = 1f,
    val argb: Int = 0,
    /** (2.76) A closed shape (a box or an oval) filled with its colour, not only outlined. */
    val filled: Boolean = false
)

/**
 * (2.72) A layer of a page: drawn in the page's order (first at the bottom), hidden when not
 * [visible], kept from the eraser and Select when [locked], and see-through by [opacity].
 */
data class InkLayer(
    val id: String,
    val name: String,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    /** (2.76) The [InkPhoto.id] this layer shows under its strokes, or null. */
    val photo: String? = null
)

/**
 * A page: its strokes, and the lines printed on it ([template], "blank" for none). (2.23) A trace
 * sheet's page also carries its characters ([trace]), printed under the writing.
 */
data class InkPage(
    val id: String,
    val strokes: List<InkStroke> = emptyList(),
    val template: String = InkRules.BLANK,
    val trace: TraceSheet? = null,
    /** (2.72) Bottom first. Never empty: a page made before layers has the one [InkRules.BASE_LAYER]. */
    val layers: List<InkLayer> = listOf(InkRules.baseLayer()),
    /** (2.76) Its shape; every page before 2.76 is A4 upright. */
    val size: PageSize = PageSize.A4
)

/** A handwritten note's pages. */
data class InkDoc(
    val id: String,
    val pages: List<InkPage>,
    val paper: Paper = Paper.WHITE,
    /** The colour when [paper] is [Paper.MORE]. */
    val paperArgb: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = createdAt,
    /** (2.76) The pictures its photo layers show. */
    val photos: List<InkPhoto> = emptyList()
) {
    val isBlank: Boolean get() = pages.all { p -> p.strokes.isEmpty() && p.layers.none { it.photo != null } }
}

object InkRules {
    const val PAGE_W = 1000f
    const val PAGE_H = 1414f
    const val NONE = -1f
    const val BLANK = "blank"
    /** The bubble's handwriting before it's saved as a note. */
    const val DRAFT_ID = "draft"
    const val MAX_PAGES = 100
    /** (2.72) The layer every page starts with, and every stroke made before layers is on. */
    const val BASE_LAYER = "ink"
    const val MAX_LAYERS = 12
    const val MAX_LAYER_NAME = 40

    fun baseLayer() = InkLayer(BASE_LAYER, "Ink")

    private val ID_FORM = Regex("^[A-Za-z0-9_-]{1,64}$")

    /** Ids name files, so only plain letters, digits, - and _ pass (no dots, no slashes). */
    fun validId(id: String?): String? = id?.takeIf { ID_FORM.matches(it) }

    /** More paper colours, behind Paper → More. */
    val MORE_PAPERS: List<Int> = listOf(
        0xFFEAF2E3.toInt(), 0xFFE6EEF7.toInt(), 0xFFF7E8E6.toInt(), 0xFFF2E6C9.toInt(),
        0xFF1E2A1C.toInt(), 0xFF1B2433.toInt(), 0xFF2E1F1D.toInt(), 0xFF3A3326.toInt()
    )

    fun paperArgb(doc: InkDoc): Int =
        if (doc.paper == Paper.MORE) (doc.paperArgb or 0xFF000000.toInt()) else doc.paper.argb

    /** True for paper dark enough that ink should be light (relative luminance under 0.35). */
    fun isDark(argb: Int): Boolean {
        fun channel(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        val l = 0.2126 * channel((argb shr 16) and 0xFF) + 0.7152 * channel((argb shr 8) and 0xFF) + 0.0722 * channel(argb and 0xFF)
        return l < 0.35
    }

    fun inkArgb(colour: InkColour, darkPaper: Boolean): Int = if (darkPaper) colour.onDark else colour.onLight

    /** Each tool's width at Medium, in page units (a page is 1,000 wide). */
    fun baseSize(tool: InkTool): Float = when (tool) {
        InkTool.PEN -> 2.6f
        InkTool.PENCIL -> 2.0f
        InkTool.BRUSH -> 7.5f
        InkTool.MARKER -> 4.5f
        InkTool.HIGHLIGHTER -> 18f
        InkTool.SHAPES -> 3.0f
        InkTool.ERASER -> 14f
        InkTool.SELECT -> 2f
    }

    fun strokeSize(tool: InkTool, size: InkSize): Float = baseSize(tool) * size.scale

    /** The colour a tool starts with: yellow for the highlighter, ink for the rest. */
    fun defaultColour(tool: InkTool): InkColour = if (tool == InkTool.HIGHLIGHTER) InkColour.YELLOW else InkColour.INK

    fun newPage(id: String, template: String = BLANK, size: PageSize = PageSize.A4) = InkPage(id, emptyList(), template, size = size)

    // --- (2.76) page sizes ------------------------------------------------------------------------

    /** A long page's most: positions past this aren't kept in the file. */
    const val LONG_MAX = 3000f
    /** Room a long page keeps below the lowest writing, and the steps it grows in. */
    const val LONG_ROOM = 500f
    private const val LONG_STEP = 100f

    fun width(page: InkPage): Float = page.size.w

    /** A long page is as tall as its writing needs (with room below), never shorter than A4. */
    fun height(page: InkPage): Float {
        if (!page.size.grows) return page.size.h
        val lowest = page.strokes.maxOfOrNull { s -> s.points.maxOfOrNull { it.y } ?: 0f } ?: 0f
        val need = kotlin.math.ceil((lowest + LONG_ROOM) / LONG_STEP) * LONG_STEP
        return need.coerceIn(page.size.h, LONG_MAX)
    }

    /** True when a page holds nothing yet, so its size can still change. */
    fun isEmpty(page: InkPage): Boolean = page.strokes.isEmpty() && page.layers.none { it.photo != null }

    /** [page] in [size], when it's empty and not a trace sheet (which is laid out for A4). */
    fun resize(page: InkPage, size: PageSize): InkPage = if (isEmpty(page) && page.trace == null) page.copy(size = size) else page

    // --- (2.76) photos ----------------------------------------------------------------------------

    const val MAX_PHOTOS = 12
    const val MAX_PHOTO_SIDE = 2048
    const val MAX_PHOTO_BYTES = 3 * 1024 * 1024
    /** All of a note's photos together: room left in its file for the writing. */
    const val MAX_PHOTOS_TOTAL = 10 * 1024 * 1024

    /** Where a photo goes on a page: as large as fits, kept in shape, centred. Left, top, right, bottom. */
    fun photoBox(photo: InkPhoto, pageW: Float, pageH: Float): FloatArray {
        if (photo.width <= 0 || photo.height <= 0) return floatArrayOf(0f, 0f, pageW, pageH)
        val k = minOf(pageW / photo.width, pageH / photo.height)
        val w = photo.width * k
        val h = photo.height * k
        val l = (pageW - w) / 2
        val t = (pageH - h) / 2
        return floatArrayOf(l, t, l + w, t + h)
    }

    /** True when [doc] has room for another photo of [bytes]. */
    fun roomForPhoto(doc: InkDoc, bytes: Int): Boolean =
        doc.photos.size < MAX_PHOTOS && bytes <= MAX_PHOTO_BYTES && doc.photos.sumOf { it.jpeg.size } + bytes <= MAX_PHOTOS_TOTAL

    /**
     * [photo] added to [doc] and shown on page [index] as a new photo layer at the bottom, locked
     * and half see-through, so it's there to trace over. Unchanged when there's no room.
     */
    fun addPhoto(doc: InkDoc, index: Int, photo: InkPhoto, layerId: String, now: Long): InkDoc {
        val page = doc.pages.getOrNull(index) ?: return doc
        if (page.layers.size >= MAX_LAYERS || !roomForPhoto(doc, photo.jpeg.size) || validId(photo.id) == null || validId(layerId) == null) return doc
        if (doc.photos.any { it.id == photo.id } || page.layers.any { it.id == layerId }) return doc
        val layer = InkLayer(layerId, "Photo", visible = true, locked = true, opacity = 0.5f, photo = photo.id)
        val withLayer = changePage(doc, index, now) { it.copy(layers = listOf(layer) + it.layers) }
        return withLayer.copy(photos = doc.photos + photo)
    }

    /** Only the photos some layer still shows. */
    fun usedPhotos(doc: InkDoc): List<InkPhoto> {
        val used = doc.pages.flatMapTo(HashSet()) { p -> p.layers.mapNotNull { it.photo } }
        return doc.photos.filter { it.id in used }
    }

    /** (2.76) True when the note needs version 3 of the file: a page not A4 upright, a photo, or a filled shape. */
    fun usesV3(doc: InkDoc): Boolean = doc.pages.any { p ->
        p.size != PageSize.A4 || p.layers.any { it.photo != null } || p.strokes.any { it.filled }
    }

    // --- (2.72) layers ---------------------------------------------------------------------------

    /** The layer [s] is drawn on: its own, or the bottom one when its page doesn't have that layer. */
    fun layerOf(page: InkPage, s: InkStroke): InkLayer = page.layers.firstOrNull { it.id == s.layer } ?: page.layers.first()

    /** The visible layers bottom to top, each with its strokes' indices in [InkPage.strokes]. */
    fun layered(page: InkPage): List<Pair<InkLayer, List<Int>>> {
        val byLayer = HashMap<String, MutableList<Int>>()
        val first = page.layers.first().id
        val known = page.layers.mapTo(HashSet()) { it.id }
        page.strokes.forEachIndexed { i, s -> byLayer.getOrPut(if (s.layer in known) s.layer else first) { ArrayList() } += i }
        return page.layers.filter { it.visible }.map { it to byLayer[it.id].orEmpty() }
    }

    /** The strokes the eraser and Select may touch: those on layers that are shown and not locked. */
    fun editable(page: InkPage): Set<Int> {
        val open = page.layers.filter { it.visible && !it.locked }.mapTo(HashSet()) { it.id }
        val first = page.layers.first()
        return page.strokes.indices.filterTo(HashSet()) { i ->
            val id = page.strokes[i].layer
            id in open || (page.layers.none { it.id == id } && first.visible && !first.locked)
        }
    }

    /** True when a stroke can be drawn on layer [id] (it's there, shown and unlocked). */
    fun canDrawOn(page: InkPage, id: String): Boolean = page.layers.any { it.id == id && it.visible && !it.locked }

    /** True when the doc needs layers to be kept (more than the plain one, or a stroke's own colour or see-through). */
    fun usesLayers(doc: InkDoc): Boolean = doc.pages.any { p ->
        p.layers.size != 1 || p.layers[0] != baseLayer() ||
            p.strokes.any { it.layer != BASE_LAYER || it.opacity != 1f || it.argb != 0 }
    }

    /** A name for a new layer: "Layer 2", "Layer 3"…, one the page doesn't have yet. */
    fun nextLayerName(page: InkPage): String =
        generateSequence(page.layers.size + 1) { it + 1 }.map { "Layer $it" }.first { n -> page.layers.none { it.name == n } }

    /** A new layer just above [above] (or on top); none past [MAX_LAYERS]. */
    fun addLayer(page: InkPage, id: String, above: String?): InkPage {
        if (page.layers.size >= MAX_LAYERS || page.layers.any { it.id == id }) return page
        val at = page.layers.indexOfFirst { it.id == above }.let { if (it < 0) page.layers.size else it + 1 }
        return page.copy(layers = page.layers.toMutableList().apply { add(at, InkLayer(id, nextLayerName(page))) })
    }

    /** Layer [id] and its strokes gone; the last layer can't be (its strokes are cleared instead). */
    fun removeLayer(page: InkPage, id: String): InkPage {
        val layer = page.layers.firstOrNull { it.id == id } ?: return page
        val strokes = page.strokes.filter { layerOf(page, it).id != layer.id }
        return if (page.layers.size == 1) page.copy(strokes = strokes) else page.copy(strokes = strokes, layers = page.layers.filter { it.id != layer.id })
    }

    /** Layer [id] moved [by] places (up is +1: nearer the top). */
    fun moveLayer(page: InkPage, id: String, by: Int): InkPage {
        val from = page.layers.indexOfFirst { it.id == id }
        val to = (from + by).coerceIn(0, page.layers.lastIndex)
        if (from < 0 || from == to) return page
        return page.copy(layers = page.layers.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun changeLayer(page: InkPage, id: String, change: (InkLayer) -> InkLayer): InkPage =
        page.copy(layers = page.layers.map { if (it.id == id) clean(change(it)) else it })

    private fun clean(l: InkLayer) = l.copy(name = l.name.trim().take(MAX_LAYER_NAME).ifEmpty { "Layer" }, opacity = l.opacity.coerceIn(0f, 1f))

    /** A copy of layer [id] and its strokes, just above it, as [newId]. */
    fun duplicateLayer(page: InkPage, id: String, newId: String): InkPage {
        if (page.layers.size >= MAX_LAYERS || page.layers.any { it.id == newId }) return page
        val i = page.layers.indexOfFirst { it.id == id }
        if (i < 0) return page
        val layer = page.layers[i]
        val copy = clean(layer.copy(id = newId, name = layer.name + " copy"))
        val copies = page.strokes.filter { layerOf(page, it).id == layer.id }.map { it.copy(layer = newId) }
        return page.copy(strokes = page.strokes + copies, layers = page.layers.toMutableList().apply { add(i + 1, copy) })
    }

    /**
     * Layer [id] merged into the one below it: its strokes move down, above that layer's own, each
     * keeping its look as nearly as it can (its see-through scaled by the two layers' opacities).
     */
    fun mergeDown(page: InkPage, id: String): InkPage {
        val i = page.layers.indexOfFirst { it.id == id }
        if (i <= 0) return page
        val upper = page.layers[i]
        // (2.76) A photo can't be merged into another layer's strokes: it would be lost.
        if (upper.photo != null) return page
        val lower = page.layers[i - 1]
        val ratio = if (lower.opacity <= 0f) 1f else upper.opacity / lower.opacity
        // Strokes moved down go after the lower layer's own, so they're still drawn above them.
        val (moved, rest) = page.strokes.partition { layerOf(page, it).id == upper.id }
        val down = moved.map { it.copy(layer = lower.id, opacity = (it.opacity * ratio).coerceIn(0f, 1f)) }
        return page.copy(strokes = rest + down, layers = page.layers.filter { it.id != upper.id })
    }

    /** The layer to draw on when a page opens: the top one that's shown and unlocked, else the top one. */
    fun startLayer(page: InkPage): String = (page.layers.lastOrNull { it.visible && !it.locked } ?: page.layers.last()).id

    /** The doc with page [index] replaced by [change]'s result and the time moved on. */
    fun changePage(doc: InkDoc, index: Int, now: Long, change: (InkPage) -> InkPage): InkDoc {
        if (index !in doc.pages.indices) return doc
        return doc.copy(pages = doc.pages.mapIndexed { i, p -> if (i == index) change(p) else p }, updatedAt = now)
    }

    /** A blank page added after [after], or at the end; none past [MAX_PAGES]. */
    fun addPage(doc: InkDoc, after: Int, pageId: String, now: Long, size: PageSize? = null): InkDoc {
        if (doc.pages.size >= MAX_PAGES) return doc
        val at = (after + 1).coerceIn(0, doc.pages.size)
        val template = doc.pages.getOrNull(after)?.template ?: BLANK
        // (2.76) In the size you chose last, or the page's before it.
        val shape = size ?: doc.pages.getOrNull(after)?.takeIf { it.trace == null }?.size ?: PageSize.A4
        return doc.copy(pages = doc.pages.toMutableList().apply { add(at, newPage(pageId, template, shape)) }, updatedAt = now)
    }

    /**
     * (2.23) Trace sheets put in after page [at] (or in its place, if it's empty and plain), up to
     * [MAX_PAGES]; [ids] gives each new page its id. Returns the doc and the first sheet's index.
     */
    fun placeSheets(doc: InkDoc, at: Int, sheets: List<TraceSheet>, ids: () -> String, now: Long): Pair<InkDoc, Int> {
        if (sheets.isEmpty()) return doc to at
        val here = doc.pages.getOrNull(at)
        val replace = here != null && here.strokes.isEmpty() && here.trace == null
        val start = if (replace) at else (at + 1).coerceIn(0, doc.pages.size)
        val room = MAX_PAGES - doc.pages.size + (if (replace) 1 else 0)
        val made = sheets.take(room.coerceAtLeast(0)).map { InkPage(ids(), emptyList(), BLANK, it) }
        if (made.isEmpty()) return doc to at
        val pages = doc.pages.toMutableList()
        if (replace) pages.removeAt(at)
        pages.addAll(start, made)
        return doc.copy(pages = pages, updatedAt = now) to start
    }

    /** Page [index] removed; the last page can't be (it's emptied instead). */
    fun removePage(doc: InkDoc, index: Int, now: Long): InkDoc = when {
        index !in doc.pages.indices -> doc
        doc.pages.size == 1 -> changePage(doc, 0, now) { it.copy(strokes = emptyList()) }
        else -> doc.copy(pages = doc.pages.filterIndexed { i, _ -> i != index }, updatedAt = now)
    }
}

/**
 * Undo and Redo for one doc: each step is a page before and after (its strokes and, from 2.72,
 * its layers). Steps past [max] are forgotten from the oldest end.
 */
class InkHistory(private val max: Int = 100) {
    data class Step(val pageId: String, val before: InkPage, val after: InkPage)

    private val undo = ArrayDeque<Step>()
    private val redo = ArrayDeque<Step>()

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    fun record(step: Step) {
        if (step.before == step.after) return
        undo.addLast(step)
        while (undo.size > max) undo.removeFirst()
        redo.clear()
    }

    /** The step to take back, its page to be set to [Step.before]. */
    fun undo(): Step? = undo.removeLastOrNull()?.also { redo.addLast(it) }

    /** The step to do again, its page to be set to [Step.after]. */
    fun redo(): Step? = redo.removeLastOrNull()?.also { undo.addLast(it) }

    fun clear() {
        undo.clear()
        redo.clear()
    }

    /**
     * (2.89) A page was taken out: its steps go (they can't be undone without it), and every other
     * page's stay. It cleared the whole history before, so a removed page cost all the undos.
     */
    fun dropPage(pageId: String) {
        undo.removeAll { it.pageId == pageId }
        redo.removeAll { it.pageId == pageId }
    }
}
