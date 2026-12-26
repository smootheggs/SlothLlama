package app.localmind.assistant.domain.econ

/**
 * (1.62) A table of data for the econometrics workspace: named columns of numbers (NaN where a
 * value is missing) or of text (for groups like region). Read from CSV as data only, within caps,
 * as everything from outside is.
 */
data class Column(val name: String, val numbers: DoubleArray?, val text: List<String>?) {
    val isNumber: Boolean get() = numbers != null
    val size: Int get() = numbers?.size ?: text!!.size

    /** The distinct text values, in first-seen order: a group's levels. */
    val levels: List<String> get() = text?.filter { it.isNotEmpty() }?.distinct() ?: emptyList()

    override fun equals(other: Any?): Boolean {
        if (other !is Column || other.name != name) return false
        return if (numbers != null) other.numbers != null && numbers.contentEquals(other.numbers) else text == other.text
    }
    override fun hashCode() = name.hashCode()
}

data class Dataset(val columns: List<Column>, val notes: List<String> = emptyList()) {
    val rows: Int get() = columns.firstOrNull()?.size ?: 0
    fun column(name: String): Column? = columns.firstOrNull { it.name == name }
}

class DataError(message: String) : Exception(message)

object EconData {

    const val MAX_BYTES = 16_000_000
    const val MAX_ROWS = 100_000
    const val MAX_COLUMNS = 60
    const val MAX_NAME = 40
    const val MAX_CELL = 200
    const val MAX_LEVELS = 60

    private val MISSING = setOf("", "na", "n/a", "nan", "null", ".", "#n/a", "-", "none", "missing")

    /**
     * Reads CSV (or semicolon- or tab-separated) text. The first row is the header when it has a
     * name that isn't a number. Quoted fields may hold separators and doubled quotes. A column is
     * numbers when every non-missing value reads as one (1,234.5 and, with semicolons, 1.234,5).
     */
    fun csv(input: String, limit: Int = MAX_BYTES): Dataset {
        if (input.length > limit) throw DataError("That file is too large (over ${limit / 1_000_000} MB of text)")
        val text = input.removePrefix("\uFEFF")
        val sep = separator(text)
        val records = records(text, sep)
        if (records.isEmpty()) throw DataError("There's no data in that")
        val width = records.maxOf { it.size }
        if (width > MAX_COLUMNS) throw DataError("Up to $MAX_COLUMNS columns (this has $width)")
        val first = records.first()
        val header = first.any { it.isNotBlank() && number(it, sep) == null && it.trim().lowercase() !in MISSING }
        val names = (0 until width).map { i ->
            val raw = if (header) first.getOrNull(i)?.trim().orEmpty() else ""
            clean(raw).ifEmpty { "x${i + 1}" }
        }.let(::unique)
        val body = if (header) records.drop(1) else records
        if (body.size > MAX_ROWS) throw DataError("Up to ${"%,d".format(MAX_ROWS)} rows (this has ${"%,d".format(body.size)})")
        val notes = mutableListOf<String>()
        val short = body.count { it.size < width }
        if (short > 0) notes += "$short ${if (short == 1) "row was" else "rows were"} short and filled with missing values."
        val columns = names.mapIndexed { i, name ->
            val cells = body.map { (it.getOrNull(i) ?: "").trim().take(MAX_CELL) }
            val parsed = cells.map { c -> if (c.lowercase() in MISSING) Double.NaN else number(c, sep) }
            if (parsed.all { it != null }) Column(name, parsed.map { it!! }.toDoubleArray(), null)
            else {
                val col = Column(name, null, cells.map { if (it.lowercase() in MISSING) "" else it })
                if (col.levels.size > MAX_LEVELS && looksLikeDates(cells)) {
                    notes += "$name looks like dates: kept as labels."
                }
                col
            }
        }
        return Dataset(columns, notes)
    }

    private fun looksLikeDates(cells: List<String>) = cells.count { Regex("""\d{4}-\d{2}(-\d{2})?""").matches(it) } > cells.size / 2

    private fun separator(text: String): Char {
        val head = text.lineSequence().take(5).joinToString("\n")
        return listOf(',', ';', '\t', '|').maxByOrNull { c -> head.count { it == c } } ?: ','
    }

    /** Fields per record, by RFC 4180: quotes around a field, "" for a quote inside one. */
    private fun records(text: String, sep: Char): List<List<String>> {
        val out = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        fun endField() { row += field.toString(); field.setLength(0) }
        fun endRow() {
            endField()
            if (row.any { it.isNotBlank() }) out += row
            row = mutableListOf()
            if (out.size > MAX_ROWS + 1) throw DataError("Up to ${"%,d".format(MAX_ROWS)} rows")
        }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { field.append('"'); i++ }
                c == '"' && (quoted || field.isBlank()) -> { quoted = !quoted; if (!quoted) Unit else field.setLength(0) }
                !quoted && c == sep -> endField()
                !quoted && (c == '\n' || c == '\r') -> { endRow(); if (c == '\r' && text.getOrNull(i + 1) == '\n') i++ }
                else -> if (field.length < MAX_CELL * 4) field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return out
    }

    /** A cell as a number: 1234.5, 1,234.5, (with ; as separator) 1.234,5, −3, 5%, $12; null if it isn't one. */
    fun number(cell: String, sep: Char = ','): Double? {
        var s = cell.trim().replace("−", "-").replace("$", "").replace("€", "").replace("£", "").replace(" ", "")
        if (s.isEmpty()) return null
        var scale = 1.0
        if (s.endsWith("%")) { scale = 0.01; s = s.dropLast(1) }
        if (s.startsWith("(") && s.endsWith(")")) s = "-" + s.substring(1, s.length - 1)
        s = if (sep == ';') s.replace(".", "").replace(',', '.') else s.replace(",", "")
        if (!Regex("""[-+]?(\d+\.?\d*|\.\d+)([eE][-+]?\d+)?""").matches(s)) return null
        return s.toDoubleOrNull()?.takeIf { it.isFinite() }?.times(scale)
    }

    /** The table as CSV again, quoting what needs it. See [writeCsv]. */
    fun toCsv(d: Dataset, spreadsheet: Boolean = false): String = buildString { writeCsv(d, this, spreadsheet) }

    /**
     * Writes the table as CSV, a row at a time (so a large table never becomes one string).
     * [spreadsheet]: for a file a spreadsheet will open, a text cell that would start a formula
     * (=, +, @, or - before a letter) gets a leading ' so it stays text (OWASP's advice on CSV
     * injection). Off for the app's own copy, which must read back exactly.
     */
    fun writeCsv(d: Dataset, out: Appendable, spreadsheet: Boolean = false) {
        fun cell(raw: String): String {
            val s = if (spreadsheet && formulaLike(raw)) "'$raw" else raw
            return if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        }
        out.append(d.columns.joinToString(",") { cell(it.name) }).append('\n')
        for (i in 0 until d.rows) {
            d.columns.forEachIndexed { j, c ->
                if (j > 0) out.append(',')
                val v = c.numbers?.get(i)
                out.append(if (c.numbers != null) (if (v!!.isNaN()) "" else v.toString()) else cell(c.text!![i]))
            }
            out.append('\n')
        }
    }

    private fun formulaLike(s: String): Boolean {
        val t = s.trimStart()
        if (t.isEmpty()) return false
        return t[0] == '=' || t[0] == '+' || t[0] == '@' || t[0] == '\t' || t[0] == '\r' ||
            (t[0] == '-' && t.length > 1 && !t[1].isDigit() && t[1] != '.')
    }

    /** Data that comes with the app, for learning and for checking the engine. */
    object Samples {
        /** NIST's Longley data (US employment 1947–62, public domain): hard for least squares to fit accurately. */
        const val LONGLEY = """employed,deflator,gnp,unemployed,armed,population,year
60323,83.0,234289,2356,1590,107608,1947
61122,88.5,259426,2325,1456,108632,1948
60171,88.2,258054,3682,1616,109773,1949
61187,89.5,284599,3351,1650,110929,1950
63221,96.2,328975,2099,3099,112075,1951
63639,98.1,346999,1932,3594,113270,1952
64989,99.0,365385,1870,3547,115094,1953
63761,100.0,363112,3578,3350,116219,1954
66019,101.2,397469,2904,3048,117388,1955
67857,104.6,419180,2822,2857,118734,1956
68169,108.4,442769,2936,2798,120445,1957
66513,110.8,444546,4681,2637,121950,1958
68655,112.6,482704,3813,2552,123366,1959
69564,114.2,502601,3931,2514,125368,1960
69331,115.7,518173,4806,2572,127852,1961
70551,116.9,554894,4007,2827,130081,1962
"""
        /**
         * (1.68) R's lh (Diggle 1990): luteinizing hormone in blood samples taken every 10 minutes
         * from one woman, 48 values. The usual first series for ARIMA.
         */
        val LH: String = "minute,lh\n0,2.4\n10,2.4\n20,2.4\n30,2.2\n40,2.1\n50,1.5\n60,2.3\n70,2.3\n80,2.5\n90,2.0\n100,1.9\n110,1.7\n120,2.2\n130,1.8\n140,3.2\n150,3.2\n160,2.7\n170,2.2\n180,2.2\n190,1.9\n200,1.9\n210,1.8\n220,2.7\n230,3.0\n240,2.3\n250,2.0\n260,2.0\n270,2.9\n280,2.9\n290,2.7\n300,2.7\n310,2.3\n320,2.6\n330,2.4\n340,1.8\n350,1.7\n360,1.5\n370,1.4\n380,2.1\n390,3.3\n400,3.5\n410,3.5\n420,3.1\n430,2.6\n440,2.1\n450,3.4\n460,3.0\n470,2.9\n"

        /**
         * (1.68) 1,500 days of returns, in percent, from a GARCH(1,1) with ω = 0.1, α = 0.1 and
         * β = 0.85 (a long-run volatility of about 1.4% a day): made here from a fixed seed, so
         * it's the same series every time.
         */
        val RETURNS: String by lazy {
            val rnd = java.util.Random(20261129L)
            val omega = 0.1; val alpha = 0.1; val beta = 0.85
            var v = omega / (1 - alpha - beta)
            buildString {
                append("day,ret\n")
                for (t in 1..1500) {
                    val r = kotlin.math.sqrt(v) * rnd.nextGaussian()
                    append(t).append(',').append("%.4f".format(java.util.Locale.ROOT, r)).append('\n')
                    v = omega + alpha * r * r + beta * v
                }
            }
        }

        val all: List<Pair<String, String>> get() = listOf(
            "Longley (NIST)" to LONGLEY,
            "lh (R)" to LH,
            "Simulated returns" to RETURNS
        )
    }

    /** A name usable in formulas: letters, digits and _, starting with a letter. */
    fun clean(raw: String): String {
        val s = raw.trim().replace(Regex("""[^A-Za-z0-9_]+"""), "_").trim('_').take(MAX_NAME)
        return if (s.isEmpty()) "" else if (s[0].isLetter()) s else "x_$s"
    }

    private fun unique(names: List<String>): List<String> {
        val seen = mutableMapOf<String, Int>()
        return names.map { n ->
            val k = seen.merge(n.lowercase(), 1, Int::plus)!!
            if (k == 1) n else "${n}_$k"
        }
    }
}
