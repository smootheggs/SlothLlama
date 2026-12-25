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

/** A stroke: the tool and colour it was made with, its width in page units, and its points. */
data class InkStroke(
    val tool: InkTool,
    val colour: InkColour,
    val size: Float,
    val points: List<InkPoint>
)

/**
 * A page: its strokes, and the lines printed on it ([template], "blank" for none). (2.23) A trace
 * sheet's page also carries its characters ([trace]), printed under the writing.
 */
data class InkPage(
    val id: String,
    val strokes: List<InkStroke> = emptyList(),
    val template: String = InkRules.BLANK,
    val trace: TraceSheet? = null
)

/** A handwritten note's pages. */
data class InkDoc(
    val id: String,
    val pages: List<InkPage>,
    val paper: Paper = Paper.WHITE,
    /** The colour when [paper] is [Paper.MORE]. */
    val paperArgb: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = createdAt
) {
    val isBlank: Boolean get() = pages.all { it.strokes.isEmpty() }
}

object InkRules {
    const val PAGE_W = 1000f
    const val PAGE_H = 1414f
    const val NONE = -1f
    const val BLANK = "blank"
    /** The bubble's handwriting before it's saved as a note. */
    const val DRAFT_ID = "draft"
    const val MAX_PAGES = 100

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

    fun newPage(id: String, template: String = BLANK) = InkPage(id, emptyList(), template)

    /** The doc with page [index] replaced by [change]'s result and the time moved on. */
    fun changePage(doc: InkDoc, index: Int, now: Long, change: (InkPage) -> InkPage): InkDoc {
        if (index !in doc.pages.indices) return doc
        return doc.copy(pages = doc.pages.mapIndexed { i, p -> if (i == index) change(p) else p }, updatedAt = now)
    }

    /** A blank page added after [after], or at the end; none past [MAX_PAGES]. */
    fun addPage(doc: InkDoc, after: Int, pageId: String, now: Long): InkDoc {
        if (doc.pages.size >= MAX_PAGES) return doc
        val at = (after + 1).coerceIn(0, doc.pages.size)
        val template = doc.pages.getOrNull(after)?.template ?: BLANK
        return doc.copy(pages = doc.pages.toMutableList().apply { add(at, newPage(pageId, template)) }, updatedAt = now)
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
 * Undo and Redo for one doc: each step is a page's strokes before and after. Steps past [max] are
 * forgotten from the oldest end.
 */
class InkHistory(private val max: Int = 100) {
    data class Step(val pageId: String, val before: List<InkStroke>, val after: List<InkStroke>)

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
}
