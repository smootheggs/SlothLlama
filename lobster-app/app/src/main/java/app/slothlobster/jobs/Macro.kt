package app.slothlobster.jobs

import kotlinx.serialization.Serializable

/**
 * (1.43) Two public, keyless macro sources for SlothDesk, read strictly as numbers:
 *
 * - **US Treasury yields** (home.treasury.gov, the daily par yield curve and the par real yield
 *   curve, one CSV per year): each row a date and a rate per tenor.
 * - **CFTC Commitments of Traders** (cftc.gov, the yearly comma-delimited files): the
 *   disaggregated report for metals (producers, swap dealers, managed money, other) and Traders
 *   in Financial Futures for currencies (dealers, asset managers, leveraged funds, other), long
 *   and short by group, for the contracts named in [CONTRACTS].
 *
 * Columns are found by their header names, so a file that adds or moves columns still reads;
 * a cell that isn't a number in bounds is left out, never guessed. Nothing in either file is
 * text that travels on: only dates, tenors, codes and numbers do.
 */
object Macro {
    @Serializable
    data class YieldDay(val date: String, val rates: Map<String, Double>)

    @Serializable
    data class Groups(val long: Long, val short: Long)

    @Serializable
    data class PositionWeek(val code: String, val date: String, val openInterest: Long, val groups: Map<String, Groups>)

    /** The contracts asked for: code → (short name, which report). */
    val CONTRACTS: Map<String, Pair<String, Report>> = mapOf(
        "088691" to ("Gold" to Report.DISAGG), "084691" to ("Silver" to Report.DISAGG), "076651" to ("Platinum" to Report.DISAGG),
        "075651" to ("Palladium" to Report.DISAGG), "085692" to ("Copper" to Report.DISAGG),
        "099741" to ("EUR" to Report.TFF), "097741" to ("JPY" to Report.TFF), "096742" to ("GBP" to Report.TFF),
        "092741" to ("CHF" to Report.TFF), "090741" to ("CAD" to Report.TFF), "232741" to ("AUD" to Report.TFF),
        "095741" to ("MXN" to Report.TFF)
    )

    enum class Report(val groups: List<Pair<String, String>>) {
        /** Disaggregated: (group, column stem); CFTC spells two of the swap columns with a double underscore. */
        DISAGG(listOf("Producers" to "Prod_Merc", "Swap dealers" to "Swap", "Managed money" to "M_Money", "Other" to "Other_Rept")),
        TFF(listOf("Dealers" to "Dealer", "Asset managers" to "Asset_Mgr", "Leveraged funds" to "Lev_Money", "Other" to "Other_Rept"))
    }

    fun treasuryUrl(year: Int, real: Boolean): String =
        "https://home.treasury.gov/resource-center/data-chart-center/interest-rates/daily-treasury-rates.csv/$year/all" +
            "?type=${if (real) "daily_treasury_real_yield_curve" else "daily_treasury_yield_curve"}&field_tdr_date_value=$year"

    fun cftcUrl(year: Int, report: Report): String =
        "https://www.cftc.gov/files/dea/history/${if (report == Report.DISAGG) "fut_disagg_txt" else "fut_fin_txt"}_$year.zip"

    private const val MAX_ROWS = 20_000
    private val TENOR = Regex("^(\\d+(?:\\.\\d+)?)\\s*(mo|month|months|yr|year|years)$", RegexOption.IGNORE_CASE)

    /** "1 Mo" → "1M", "1.5 Month" → "1.5M", "10 Yr" / "10 YR" → "10Y"; null for anything else. */
    fun tenor(header: String): String? {
        val m = TENOR.find(header.trim().trim('"')) ?: return null
        val n = m.groupValues[1]
        return if (m.groupValues[2].lowercase().startsWith("mo")) "${n}M" else "${n}Y"
    }

    /** A Treasury yield-curve CSV (nominal or real): each day's rates by tenor, oldest first. */
    fun parseYields(csv: String): List<YieldDay> {
        val lines = csv.lineSequence().filter { it.isNotBlank() }.take(MAX_ROWS + 1).toList()
        val head = lines.firstOrNull()?.let(::fields) ?: return emptyList()
        val dateCol = head.indexOfFirst { it.trim('"').equals("Date", ignoreCase = true) }
        if (dateCol < 0) return emptyList()
        val tenors = head.mapIndexedNotNull { i, h -> tenor(h)?.let { i to it } }
        return lines.drop(1).mapNotNull { line ->
            val f = fields(line)
            val date = isoDate(f.getOrNull(dateCol).orEmpty()) ?: return@mapNotNull null
            val rates = tenors.mapNotNull { (i, t) -> f.getOrNull(i)?.trim()?.toDoubleOrNull()?.takeIf { it in -5.0..25.0 }?.let { t to it } }.toMap()
            if (rates.isEmpty()) null else YieldDay(date, rates)
        }.sortedBy { it.date }.distinctBy { it.date }
    }

    /** A CFTC yearly file's rows for [codes], each week's open interest and long/short by group. */
    fun parsePositions(csv: String, report: Report, codes: Set<String> = CONTRACTS.filterValues { it.second == report }.keys): List<PositionWeek> {
        val lines = csv.lineSequence().filter { it.isNotBlank() }.take(MAX_ROWS * 5 + 1).toList()
        val head = lines.firstOrNull()?.let(::fields)?.map { it.trim().trim('"') } ?: return emptyList()
        fun col(vararg names: String) = names.firstNotNullOfOrNull { n -> head.indexOf(n).takeIf { it >= 0 } } ?: -1
        val codeCol = col("CFTC_Contract_Market_Code")
        val oiCol = col("Open_Interest_All")
        val dateCols = listOf(col("Report_Date_as_YYYY-MM-DD"), col("Report_Date_as_MM_DD_YYYY"), col("As_of_Date_In_Form_YYMMDD"))
        if (codeCol < 0 || oiCol < 0 || dateCols.all { it < 0 }) return emptyList()
        val groupCols = report.groups.map { (name, stem) ->
            Triple(name, col("${stem}_Positions_Long_All"), col("${stem}_Positions_Short_All", "${stem}__Positions_Short_All"))
        }.filter { it.second >= 0 && it.third >= 0 }
        return lines.drop(1).mapNotNull { line ->
            val f = fields(line)
            val code = f.getOrNull(codeCol)?.trim()?.trim('"')?.takeIf { it in codes } ?: return@mapNotNull null
            val date = dateCols.firstNotNullOfOrNull { c -> f.getOrNull(c)?.let(::isoDate) } ?: return@mapNotNull null
            val oi = count(f.getOrNull(oiCol)) ?: return@mapNotNull null
            val groups = groupCols.mapNotNull { (name, l, s) ->
                val long = count(f.getOrNull(l)) ?: return@mapNotNull null
                val short = count(f.getOrNull(s)) ?: return@mapNotNull null
                name to Groups(long, short)
            }.toMap()
            if (groups.isEmpty()) null else PositionWeek(code, date, oi, groups)
        }.sortedWith(compareBy({ it.code }, { it.date })).distinctBy { it.code + it.date }
    }

    private fun count(s: String?): Long? = s?.trim()?.trim('"')?.replace(",", "")?.toLongOrNull()?.takeIf { it in 0..100_000_000 }

    /** "12/24/2026", "2026-12-24" or "261224" → "2026-12-24"; null if it isn't a real date. */
    fun isoDate(raw: String): String? {
        val s = raw.trim().trim('"')
        val (y, m, d) = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(s)?.destructured?.let { (y, m, d) -> Triple(y.toInt(), m.toInt(), d.toInt()) }
            ?: Regex("^(\\d{1,2})/(\\d{1,2})/(\\d{4})$").find(s)?.destructured?.let { (m, d, y) -> Triple(y.toInt(), m.toInt(), d.toInt()) }
            ?: Regex("^(\\d{2})(\\d{2})(\\d{2})$").find(s)?.destructured?.let { (y, m, d) -> Triple(2000 + y.toInt(), m.toInt(), d.toInt()) }
            ?: return null
        if (y !in 1990..2100 || m !in 1..12 || d !in 1..31) return null
        return runCatching { java.time.LocalDate.of(y, m, d).toString() }.getOrNull()
    }

    /** One CSV line's fields: commas inside quotes stay, doubled quotes are one. */
    fun fields(line: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && quoted && i + 1 < line.length && line[i + 1] == '"' -> { cur.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> { out += cur.toString(); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out
    }
}
