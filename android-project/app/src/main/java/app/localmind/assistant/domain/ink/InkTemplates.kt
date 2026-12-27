package app.localmind.assistant.domain.ink

/**
 * (2.22) How strongly a printed line shows: the painter picks the colour for light or dark paper.
 * ACCENT is the red of Chinese practice books, ALT the green of Japanese manuscript paper.
 */
enum class MarkWeight { FAINT, LINE, STRONG, ACCENT, ACCENT_FAINT, ALT, ALT_FAINT }

/** (2.22) One printed mark on a page, in page units. */
sealed interface TemplateMark {
    data class Line(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val weight: MarkWeight, val dashed: Boolean = false) : TemplateMark
    data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float, val weight: MarkWeight) : TemplateMark
    data class Dot(val x: Float, val y: Float, val radius: Float, val weight: MarkWeight) : TemplateMark
    data class Label(val x: Float, val y: Float, val text: String, val size: Float, val weight: MarkWeight) : TemplateMark
}

/** (2.22) Where a template is listed. */
enum class TemplateGroup(val label: String) { EVERYDAY("Everyday"), MUSIC("Music"), CJK("Chinese and Japanese") }

/**
 * (2.22) The lines printed on a page. [id] is what a page stores, so it never changes; a page with
 * an id this version doesn't know shows blank.
 */
enum class InkTemplate(val id: String, val label: String, val group: TemplateGroup) {
    BLANK("blank", "Blank", TemplateGroup.EVERYDAY),
    LINED("lined", "Lined", TemplateGroup.EVERYDAY),
    DOTTED("dotted", "Dotted", TemplateGroup.EVERYDAY),
    GRID("grid", "Grid", TemplateGroup.EVERYDAY),
    TODO("todo", "To-do", TemplateGroup.EVERYDAY),
    CORNELL("cornell", "Cornell", TemplateGroup.EVERYDAY),
    STORYBOARD("storyboard", "Storyboard", TemplateGroup.EVERYDAY),
    STAFF("staff", "Music staff", TemplateGroup.MUSIC),
    TAB("tab", "Guitar tab", TemplateGroup.MUSIC),
    CHORDS("chords", "Chord boxes", TemplateGroup.MUSIC),
    TIAN("tian", "田字格", TemplateGroup.CJK),
    MI("mi", "米字格", TemplateGroup.CJK),
    HUI("hui", "回宫格", TemplateGroup.CJK),
    JIU("jiu", "九宫格", TemplateGroup.CJK),
    PINYIN("pinyin", "Pinyin lines", TemplateGroup.CJK),
    GENKO("genko", "原稿用紙", TemplateGroup.CJK);

    /** What TalkBack says for the CJK names. */
    val spoken: String
        get() = when (this) {
            TIAN -> "Tian zi ge: squares with a cross"
            MI -> "Mi zi ge: squares with a cross and diagonals"
            HUI -> "Hui gong ge: squares with a square inside"
            JIU -> "Jiu gong ge: squares in thirds"
            GENKO -> "Genkō yōshi: Japanese manuscript squares"
            else -> label
        }

    companion object {
        fun of(id: String?): InkTemplate = entries.firstOrNull { it.id == id } ?: BLANK
    }
}

/** (2.22) The marks each template prints, laid out on the page. */
object InkTemplates {
    /** The edge every template keeps clear. */
    const val MARGIN = 60f
    /** The side of a practice square (8 to a row). */
    const val CELL = 110f

    /** [t]'s marks on an A4 upright page, or (2.76) on a page [w] × [h]. */
    fun marks(t: InkTemplate, w: Float = InkRules.PAGE_W, h: Float = InkRules.PAGE_H): List<TemplateMark> = Sheet(w, h).marks(t)

    /** Practice squares, 8 to a row from [top] on an A4 page: the outline in red, the guides faint and dashed. */
    fun squares(t: InkTemplate, top: Float, rows: Int = Int.MAX_VALUE, gap: Float = 16f): List<TemplateMark> =
        Sheet(InkRules.PAGE_W, InkRules.PAGE_H).squares(t, top, rows, gap)

    /** (2.76) The layouts, for a page [W] wide and [H] tall. */
    private class Sheet(private val W: Float, private val H: Float) {
    fun marks(t: InkTemplate): List<TemplateMark> = when (t) {
        InkTemplate.BLANK -> emptyList()
        InkTemplate.LINED -> lined()
        InkTemplate.DOTTED -> dotted()
        InkTemplate.GRID -> grid()
        InkTemplate.TODO -> todo()
        InkTemplate.CORNELL -> cornell()
        InkTemplate.STORYBOARD -> storyboard()
        InkTemplate.STAFF -> staves(lines = 5, gap = 11f, groupGap = 62f, label = null)
        InkTemplate.TAB -> staves(lines = 6, gap = 14f, groupGap = 58f, label = "TAB")
        InkTemplate.CHORDS -> chords()
        InkTemplate.TIAN, InkTemplate.MI, InkTemplate.HUI, InkTemplate.JIU -> squares(t, top = 120f)
        InkTemplate.PINYIN -> pinyin()
        InkTemplate.GENKO -> genko()
    }

    private fun lined(): List<TemplateMark> = buildList {
        add(TemplateMark.Line(96f, 0f, 96f, H, MarkWeight.ACCENT_FAINT))
        var y = 150f
        while (y < H - MARGIN) {
            add(TemplateMark.Line(0f, y, W, y, MarkWeight.LINE))
            y += 44f
        }
    }

    private fun dotted(): List<TemplateMark> = buildList {
        var y = 40f
        while (y < H) {
            var x = 40f
            while (x < W) {
                add(TemplateMark.Dot(x, y, 1.6f, MarkWeight.STRONG))
                x += 40f
            }
            y += 40f
        }
    }

    private fun grid(): List<TemplateMark> = buildList {
        var x = 40f
        var i = 1
        while (x < W) {
            add(TemplateMark.Line(x, 0f, x, H, if (i % 5 == 0) MarkWeight.LINE else MarkWeight.FAINT))
            x += 40f
            i++
        }
        var y = 40f
        i = 1
        while (y < H) {
            add(TemplateMark.Line(0f, y, W, y, if (i % 5 == 0) MarkWeight.LINE else MarkWeight.FAINT))
            y += 40f
            i++
        }
    }

    private fun todo(): List<TemplateMark> = buildList {
        add(TemplateMark.Line(MARGIN, 110f, W - MARGIN, 110f, MarkWeight.STRONG))
        var y = 170f
        while (y + 30f < H - MARGIN) {
            add(TemplateMark.Rect(MARGIN + 6f, y, MARGIN + 34f, y + 28f, MarkWeight.STRONG))
            add(TemplateMark.Line(MARGIN + 54f, y + 30f, W - MARGIN, y + 30f, MarkWeight.LINE))
            y += 64f
        }
    }

    private fun cornell(): List<TemplateMark> = buildList {
        val summary = H - 260f
        add(TemplateMark.Line(MARGIN, 130f, W - MARGIN, 130f, MarkWeight.STRONG))
        add(TemplateMark.Line(300f, 130f, 300f, summary, MarkWeight.ACCENT))
        add(TemplateMark.Line(MARGIN, summary, W - MARGIN, summary, MarkWeight.ACCENT))
        var y = 174f
        while (y < summary - 10f) {
            add(TemplateMark.Line(316f, y, W - MARGIN, y, MarkWeight.FAINT))
            y += 44f
        }
        add(TemplateMark.Label(MARGIN, 120f, "Notes", 22f, MarkWeight.LINE))
        add(TemplateMark.Label(MARGIN, summary + 34f, "Summary", 22f, MarkWeight.LINE))
    }

    private fun storyboard(): List<TemplateMark> = buildList {
        val gap = 40f
        val boxW = (W - 2 * MARGIN - gap) / 2
        val boxH = boxW * 9 / 16
        var top = 90f
        while (top + boxH + 90f < H - MARGIN) {
            for (col in 0..1) {
                val left = MARGIN + col * (boxW + gap)
                add(TemplateMark.Rect(left, top, left + boxW, top + boxH, MarkWeight.STRONG))
                add(TemplateMark.Line(left, top + boxH + 38f, left + boxW, top + boxH + 38f, MarkWeight.LINE))
                add(TemplateMark.Line(left, top + boxH + 74f, left + boxW, top + boxH + 74f, MarkWeight.LINE))
            }
            top += boxH + 110f
        }
    }

    /** Staves of [lines] lines [gap] apart, [groupGap] between staves; tab carries its label. */
    private fun staves(lines: Int, gap: Float, groupGap: Float, label: String?): List<TemplateMark> = buildList {
        val height = (lines - 1) * gap
        var top = 110f
        while (top + height < H - MARGIN) {
            for (k in 0 until lines) add(TemplateMark.Line(MARGIN, top + k * gap, W - MARGIN, top + k * gap, MarkWeight.STRONG))
            add(TemplateMark.Line(MARGIN, top, MARGIN, top + height, MarkWeight.STRONG))
            add(TemplateMark.Line(W - MARGIN, top, W - MARGIN, top + height, MarkWeight.STRONG))
            if (label != null) {
                val size = height / 3.6f
                label.forEachIndexed { i, c ->
                    add(TemplateMark.Label(MARGIN + 10f, top + size * (i + 1) + 4f, c.toString(), size, MarkWeight.STRONG))
                }
            }
            top += height + groupGap
        }
    }

    /** Chord boxes, four to a row: six strings, five frets, the nut heavier, a line for the name above. */
    private fun chords(): List<TemplateMark> = buildList {
        val cols = 4
        val boxW = 140f
        val fret = 34f
        val frets = 5
        val boxH = fret * frets
        val colGap = (W - 2 * MARGIN - cols * boxW) / (cols - 1)
        var top = 140f
        while (top + boxH < H - MARGIN) {
            for (c in 0 until cols) {
                val left = MARGIN + c * (boxW + colGap)
                add(TemplateMark.Line(left + 10f, top - 50f, left + boxW - 10f, top - 50f, MarkWeight.FAINT))
                for (s in 0 until 6) {
                    val x = left + s * boxW / 5
                    add(TemplateMark.Line(x, top, x, top + boxH, MarkWeight.STRONG))
                }
                for (f in 0..frets) {
                    add(TemplateMark.Line(left, top + f * fret, left + boxW, top + f * fret, if (f == 0) MarkWeight.ACCENT else MarkWeight.STRONG))
                }
            }
            top += boxH + 110f
        }
    }

    fun squares(t: InkTemplate, top: Float, rows: Int = Int.MAX_VALUE, gap: Float = 16f): List<TemplateMark> = buildList {
        val cols = ((W - 2 * MARGIN) / CELL).toInt()
        val left0 = (W - cols * CELL) / 2
        var y = top
        var row = 0
        while (y + CELL <= H - MARGIN && row < rows) {
            for (c in 0 until cols) addAll(square(t, left0 + c * CELL, y, CELL))
            y += CELL + gap
            row++
        }
    }

    /** Four-line groups for pinyin or jyutping: the middle band where most letters sit. */
    private fun pinyin(): List<TemplateMark> = buildList {
        val band = 18f
        var top = 120f
        while (top + 3 * band < H - MARGIN) {
            add(TemplateMark.Line(MARGIN, top, W - MARGIN, top, MarkWeight.LINE))
            add(TemplateMark.Line(MARGIN, top + band, W - MARGIN, top + band, MarkWeight.FAINT, dashed = true))
            add(TemplateMark.Line(MARGIN, top + 2 * band, W - MARGIN, top + 2 * band, MarkWeight.FAINT, dashed = true))
            add(TemplateMark.Line(MARGIN, top + 3 * band, W - MARGIN, top + 3 * band, MarkWeight.LINE))
            top += 3 * band + 44f
        }
    }

    /** Genkō yōshi: columns of squares read top to bottom, a narrow gap between columns, in green. */
    private fun genko(): List<TemplateMark> = buildList {
        val cell = 44f
        val gutter = 10f
        val rows = ((H - 2 * MARGIN - 40f) / cell).toInt().coerceAtMost(20)
        val cols = ((W - 2 * MARGIN + gutter) / (cell + gutter)).toInt()
        val width = cols * (cell + gutter) - gutter
        val left0 = (W - width) / 2
        val top = (H - rows * cell) / 2
        for (c in 0 until cols) {
            val left = left0 + c * (cell + gutter)
            add(TemplateMark.Rect(left, top, left + cell, top + rows * cell, MarkWeight.ALT))
            for (r in 1 until rows) add(TemplateMark.Line(left, top + r * cell, left + cell, top + r * cell, MarkWeight.ALT_FAINT))
        }
    }
    }

    /** One practice square at ([left], [top]), [size] wide, with [t]'s guides. */
    fun square(t: InkTemplate, left: Float, top: Float, size: Float): List<TemplateMark> = buildList {
        val r = left + size
        val b = top + size
        val cx = left + size / 2
        val cy = top + size / 2
        add(TemplateMark.Rect(left, top, r, b, MarkWeight.ACCENT))
        when (t) {
            InkTemplate.TIAN, InkTemplate.MI, InkTemplate.HUI -> {
                add(TemplateMark.Line(cx, top, cx, b, MarkWeight.ACCENT_FAINT, dashed = true))
                add(TemplateMark.Line(left, cy, r, cy, MarkWeight.ACCENT_FAINT, dashed = true))
            }
            else -> Unit
        }
        when (t) {
            InkTemplate.MI -> {
                add(TemplateMark.Line(left, top, r, b, MarkWeight.ACCENT_FAINT, dashed = true))
                add(TemplateMark.Line(r, top, left, b, MarkWeight.ACCENT_FAINT, dashed = true))
            }
            InkTemplate.HUI -> {
                val inset = size * 0.2f
                add(TemplateMark.Rect(left + inset, top + inset, r - inset, b - inset, MarkWeight.ACCENT_FAINT))
            }
            InkTemplate.JIU -> {
                for (k in 1..2) {
                    add(TemplateMark.Line(left + size * k / 3, top, left + size * k / 3, b, MarkWeight.ACCENT_FAINT, dashed = true))
                    add(TemplateMark.Line(left, top + size * k / 3, r, top + size * k / 3, MarkWeight.ACCENT_FAINT, dashed = true))
                }
            }
            else -> Unit
        }
    }
}
