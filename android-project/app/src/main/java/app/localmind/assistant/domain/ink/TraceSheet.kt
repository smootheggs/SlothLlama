package app.localmind.assistant.domain.ink

import kotlinx.serialization.Serializable

/** (2.23) One character to practise, with its readings (looked up when the sheet was made). */
@Serializable
data class TraceRow(val char: String, val pinyin: String = "", val jyutping: String = "")

/** (2.23) Which readings a trace sheet prints beside each character. */
enum class TraceReadings(val id: String, val label: String) {
    BOTH("both", "Jyutping + Pinyin"), PINYIN("pinyin", "Pinyin"), JYUTPING("jyutping", "Jyutping"), NONE("none", "None");

    companion object {
        fun of(id: String?): TraceReadings = entries.firstOrNull { it.id == id } ?: BOTH
    }
}

/**
 * (2.23) A trace sheet's page: a row per character, each row one solid character, [traces] grey
 * ones to write over, then empty squares, all in practice squares of kind [square].
 */
@Serializable
data class TraceSheet(
    val rows: List<TraceRow>,
    val square: String = InkTemplate.MI.id,
    val traces: Int = 2,
    val readings: String = TraceReadings.BOTH.id
)

/** (2.23) A cell on a trace sheet: where it is and what's printed in it. */
data class TraceCell(val row: Int, val left: Float, val top: Float, val size: Float, val kind: Kind) {
    enum class Kind { SOLID, TRACE, EMPTY }
}

/** (2.23) The rules and layout for trace sheets, kept apart from Android so they can be tested. */
object TraceRules {
    const val MAX_CHARS = 40
    const val MAX_TRACES = 4
    const val COLS = 6
    const val CELL = 120f
    const val ROW_GAP = 22f
    const val LABEL_W = 112f
    const val TOP = 120f
    private const val MAX_READING = 24

    /** The squares a sheet can use. */
    val SQUARES: List<InkTemplate> = listOf(InkTemplate.MI, InkTemplate.TIAN, InkTemplate.HUI, InkTemplate.JIU)

    /** Rows that fit on one page. */
    val ROWS_PER_PAGE: Int = ((InkRules.PAGE_H - TOP - InkTemplates.MARGIN + ROW_GAP) / (CELL + ROW_GAP)).toInt()

    /** True for a Chinese character (the unified blocks, and their extensions beyond the BMP). */
    fun isHan(cp: Int): Boolean =
        cp in 0x4E00..0x9FFF || cp in 0x3400..0x4DBF || cp in 0xF900..0xFAFF || cp in 0x20000..0x3134F

    /** The Chinese characters in [text], each once, in order, at most [MAX_CHARS]. */
    fun chars(text: String): List<String> {
        val out = LinkedHashSet<String>()
        var i = 0
        while (i < text.length && out.size < MAX_CHARS) {
            val cp = text.codePointAt(i)
            if (isHan(cp)) out += String(Character.toChars(cp))
            i += Character.charCount(cp)
        }
        return out.toList()
    }

    /** A reading as printed: letters, digits, tone marks and spaces only, short. */
    fun cleanReading(s: String): String =
        s.lowercase().filter { it.isLetterOrDigit() || it == ' ' || it == 'ü' }.trim().take(MAX_READING)

    /** A sheet read from a file: unknown squares become 米字格, counts and lengths are capped. */
    fun clean(sheet: TraceSheet): TraceSheet? {
        val rows = sheet.rows.take(MAX_CHARS).mapNotNull { r ->
            val ch = chars(r.char).firstOrNull() ?: return@mapNotNull null
            TraceRow(ch, cleanReading(r.pinyin), cleanReading(r.jyutping))
        }
        if (rows.isEmpty()) return null
        val square = SQUARES.firstOrNull { it.id == sheet.square } ?: InkTemplate.MI
        return TraceSheet(rows, square.id, sheet.traces.coerceIn(0, MAX_TRACES), TraceReadings.of(sheet.readings).id)
    }

    /** [rows] split into pages' worth, each a sheet with the same settings. */
    fun pages(rows: List<TraceRow>, square: InkTemplate, traces: Int, readings: TraceReadings): List<TraceSheet> =
        rows.take(MAX_CHARS).chunked(ROWS_PER_PAGE).map {
            TraceSheet(it, (SQUARES.firstOrNull { s -> s == square } ?: InkTemplate.MI).id, traces.coerceIn(0, MAX_TRACES), readings.id)
        }

    /** Where each square of [sheet] goes on its page. */
    fun cells(sheet: TraceSheet): List<TraceCell> {
        val width = LABEL_W + COLS * CELL
        val left0 = (InkRules.PAGE_W - width) / 2 + LABEL_W
        val traces = sheet.traces.coerceIn(0, MAX_TRACES)
        return sheet.rows.indices.flatMap { r ->
            val top = TOP + r * (CELL + ROW_GAP)
            (0 until COLS).map { c ->
                val kind = when {
                    c == 0 -> TraceCell.Kind.SOLID
                    c <= traces -> TraceCell.Kind.TRACE
                    else -> TraceCell.Kind.EMPTY
                }
                TraceCell(r, left0 + c * CELL, top, CELL, kind)
            }
        }
    }

    /** Where row [row]'s readings are printed: the left edge and the square's middle. */
    fun labelAt(row: Int): Pair<Float, Float> {
        val width = LABEL_W + COLS * CELL
        val left = (InkRules.PAGE_W - width) / 2
        return left to TOP + row * (CELL + ROW_GAP) + CELL / 2
    }
}
