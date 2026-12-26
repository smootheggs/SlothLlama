package app.slothlobster.jobs

import app.slothlobster.web.Web
import app.slothlobster.web.WebException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.Reader
import java.io.StringReader
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.zip.ZipInputStream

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

    /**
     * (1.45) Overnight rates, from FRED (no key): the file's name for each → FRED's series. SOFR
     * and the effective fed funds rate (New York Fed), €STR (ECB) and SONIA (Bank of England).
     */
    val OVERNIGHT: Map<String, String> = linkedMapOf(
        "SOFR" to "SOFR", "EFFR" to "EFFR", "ESTR" to "ECBESTRVOLWGTTRMDMNRT", "SONIA" to "IUDSOIA"
    )

    fun fredUrl(id: String, since: LocalDate): String = "https://fred.stlouisfed.org/graph/fredgraph.csv?id=$id&cosd=$since"

    /** (1.45) One overnight rate's days, percent. */
    @Serializable
    data class RateSeries(val name: String, val dates: List<String>, val values: List<Double>)

    /** (1.45) A FRED CSV (observation_date, value): days from [since], each a real date and a rate in bounds; "." (no data) left out. */
    fun parseFred(csv: String, name: String, since: LocalDate): RateSeries {
        val rows = java.util.TreeMap<String, Double>()
        csv.lineSequence().drop(1).take(MAX_ROWS).forEach { line ->
            val f = line.split(',')
            if (f.size < 2) return@forEach
            val date = isoDate(f[0]) ?: return@forEach
            val v = f[1].trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in -5.0..25.0 } ?: return@forEach
            if (date >= since.toString()) rows[date] = v
        }
        return RateSeries(name, rows.keys.toList(), rows.values.toList())
    }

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
    fun parsePositions(csv: String, report: Report, codes: Set<String> = CONTRACTS.filterValues { it.second == report }.keys): List<PositionWeek> =
        parsePositionLines(boundedLines(StringReader(csv)), report, codes)

    /** A CFTC row is some 2 KB, its header about 6; a line longer than this isn't one of theirs. */
    const val MAX_LINE_CHARS = 16 * 1024

    /**
     * (1.44.1) The lines of [reader], each at most [max] characters: a longer line is passed over
     * whole as it streams by, never held in memory, so one enormous line can't take the phone's.
     */
    fun boundedLines(reader: Reader, max: Int = MAX_LINE_CHARS): Sequence<String> = sequence {
        val line = StringBuilder()
        var over = false
        val buf = CharArray(8 * 1024)
        while (true) {
            val n = reader.read(buf)
            if (n < 0) break
            for (i in 0 until n) {
                val c = buf[i]
                when {
                    c == '\n' -> {
                        if (!over) yield(line.toString().removeSuffix("\r"))
                        line.setLength(0)
                        over = false
                    }
                    over -> {}
                    line.length >= max -> { over = true; line.setLength(0) }
                    else -> line.append(c)
                }
            }
        }
        if (!over && line.isNotEmpty()) yield(line.toString().removeSuffix("\r"))
    }

    /**
     * (1.44) The same from lines read one at a time (a yearly file runs to some 20,000 rows of
     * nearly 200 columns): only the rows for [codes] are kept, at most [MAX_ROWS] * 5 lines read.
     * (1.44.1) A row whose group is longer or shorter than the whole open interest is dropped.
     */
    fun parsePositionLines(lines: Sequence<String>, report: Report, codes: Set<String> = CONTRACTS.filterValues { it.second == report }.keys): List<PositionWeek> {
        val rows = lines.filter { it.isNotBlank() }.take(MAX_ROWS * 5 + 1).iterator()
        if (!rows.hasNext()) return emptyList()
        val head = fields(rows.next()).map { h -> h.trim().trim('"') }
        fun col(vararg names: String) = names.firstNotNullOfOrNull { n -> head.indexOf(n).takeIf { i -> i >= 0 } } ?: -1
        val codeCol = col("CFTC_Contract_Market_Code")
        val oiCol = col("Open_Interest_All")
        val dateCols = listOf(col("Report_Date_as_YYYY-MM-DD"), col("Report_Date_as_MM_DD_YYYY"), col("As_of_Date_In_Form_YYMMDD"))
        if (codeCol < 0 || oiCol < 0 || dateCols.all { c -> c < 0 }) return emptyList()
        val groupCols = report.groups.map { (name, stem) ->
            Triple(name, col("${stem}_Positions_Long_All"), col("${stem}_Positions_Short_All", "${stem}__Positions_Short_All"))
        }.filter { g -> g.second >= 0 && g.third >= 0 }
        val out = ArrayList<PositionWeek>()
        while (rows.hasNext()) {
            val line = rows.next()
            // Cheap first: the code must be somewhere on the line before it's split.
            if (codes.none { c -> line.contains(c) }) continue
            val f = fields(line)
            val code = f.getOrNull(codeCol)?.trim()?.trim('"')?.takeIf { c -> c in codes } ?: continue
            val date = dateCols.firstNotNullOfOrNull { c -> f.getOrNull(c)?.let(::isoDate) } ?: continue
            val oi = count(f.getOrNull(oiCol)) ?: continue
            val groups = groupCols.mapNotNull { (name, l, sh) ->
                val long = count(f.getOrNull(l)) ?: return@mapNotNull null
                val short = count(f.getOrNull(sh)) ?: return@mapNotNull null
                name to Groups(long, short)
            }.toMap()
            // (1.44.1) Every group's longs and shorts are part of the open interest: a row where one
            // is bigger has been read out of line, and is left out rather than shown.
            if (groups.values.any { g -> g.long > oi || g.short > oi }) continue
            if (groups.isNotEmpty()) out += PositionWeek(code, date, oi, groups)
        }
        return out.sortedWith(compareBy({ w -> w.code }, { w -> w.date })).distinctBy { w -> w.code + w.date }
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

    // --- (1.44) The order and the file it brings back ---

    /** What SlothDesk's Markets page gets: a "slothmacro" file (android-project/docs/LOBSTER_MAILBOX.md). */
    @Serializable
    data class MacroBundle(
        val format: String = "slothmacro",
        val v: Int = 1,
        @SerialName("made_at") val madeAt: String,
        @SerialName("made_by") val madeBy: String,
        /** Par yields by tenor ("1M" … "30Y"), percent. */
        val yields: List<YieldDay> = emptyList(),
        /** Par real (TIPS) yields by tenor ("5Y" … "30Y"), percent. */
        val real: List<YieldDay> = emptyList(),
        /** Commitments of Traders, futures only, by contract code and report date. */
        val positions: List<PositionWeek> = emptyList(),
        /** (1.45) Overnight rates by name ([OVERNIGHT]), percent. */
        val overnight: List<RateSeries> = emptyList()
    )

    /** "Markets for SlothDesk: yields positions rates from 2023-01-01": which parts, and from when. */
    data class Ask(val yields: Boolean, val positions: Boolean, val since: LocalDate, val backfill: Boolean, val rates: Boolean = false)

    private val FROM = Regex("\\bfrom\\s+(\\d{4})-(\\d{2})-(\\d{2})\\b", RegexOption.IGNORE_CASE)

    /** At most this many years back, so a backfill stays a few files. */
    const val MAX_YEARS = 4

    fun request(text: String, today: LocalDate = LocalDate.now()): Ask? {
        val lower = text.lowercase()
        val yields = "yields" in lower
        val positions = "positions" in lower
        val rates = Regex("\\brates\\b").containsMatchIn(lower)
        if (!yields && !positions && !rates) return null
        val from = FROM.find(text)?.destructured?.let { (y, m, d) -> runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()) }.getOrNull() }
        val earliest = LocalDate.of(today.year - MAX_YEARS + 1, 1, 1)
        val since = (from ?: LocalDate.of(today.year, 1, 1)).let { if (it.isBefore(earliest)) earliest else it }
        return Ask(yields, positions, since, backfill = from != null, rates = rates)
    }

    /**
     * CFTC publishes on Friday afternoons (Eastern), for the Tuesday before: a daily order fetches
     * the yearly files from Saturday to Monday only, or whenever it's a backfill.
     */
    fun positionsDue(ask: Ask, today: LocalDate): Boolean =
        ask.positions && (ask.backfill || today.dayOfWeek in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY))

    /** A yearly CFTC zip is a few MB; its one text file some tens of MB. */
    const val MAX_ZIP_BYTES = 12L * 1024 * 1024
    const val MAX_TEXT_BYTES = 96L * 1024 * 1024
    private const val MAX_ENTRIES = 4

    /**
     * The positions in a CFTC yearly zip, read as data: the first entry that is a plain .txt or
     * .csv name (no folders), streamed line by line and never written anywhere, its uncompressed
     * size capped at [MAX_TEXT_BYTES]; at most [MAX_ENTRIES] entries looked at.
     */
    fun positionsFromZip(bytes: ByteArray, report: Report): List<PositionWeek> {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var seen = 0
            while (true) {
                val e = zip.nextEntry ?: break
                if (++seen > MAX_ENTRIES) break
                val name = e.name
                val plain = !e.isDirectory && '/' !in name && '\\' !in name && ".." !in name &&
                    (name.endsWith(".txt", ignoreCase = true) || name.endsWith(".csv", ignoreCase = true))
                if (!plain) continue
                return parsePositionLines(boundedLines(Capped(zip, MAX_TEXT_BYTES).reader(Charsets.ISO_8859_1)), report)
            }
        }
        throw WebException("The CFTC file had no text table in it")
    }

    /** Reads [inner] until [max] bytes, then fails: a zip that inflates too far is refused, not read. */
    private class Capped(private val inner: InputStream, private val max: Long) : InputStream() {
        private var count = 0L
        override fun read(): Int {
            val b = inner.read()
            if (b >= 0 && ++count > max) throw WebException("The CFTC file is bigger than expected")
            return b
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = inner.read(b, off, len)
            if (n > 0) { count += n; if (count > max) throw WebException("The CFTC file is bigger than expected") }
            return n
        }
        // The zip stream is closed by its own use; closing this one closes only the entry.
        override fun close() {}
    }

    class Gathered(val bundle: MacroBundle, val fetched: List<String>, val failed: List<Pair<String, String>>)

    /** Fetches what [ask] needs, a second apart, each file on its own: one that fails is noted and the rest still come. */
    suspend fun gather(ask: Ask, version: String, today: LocalDate = LocalDate.now(), log: (String, String) -> Unit): Gathered {
        val fetched = ArrayList<String>()
        val failed = ArrayList<Pair<String, String>>()
        val yields = ArrayList<YieldDay>()
        val real = ArrayList<YieldDay>()
        val positions = ArrayList<PositionWeek>()
        val overnight = ArrayList<RateSeries>()
        val years = (ask.since.year..today.year).toList().takeLast(MAX_YEARS)
        suspend fun step(label: String, block: suspend () -> Unit) {
            try {
                block()
                fetched += label
                log(label, "done")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                failed += label to (e.message ?: "unknown problem")
                log(label, "failed: ${e.message}")
            }
            delay(1_000)
        }
        if (ask.yields) for (y in years) {
            step("Treasury yields $y") { yields += parseYields(text(Web.get(treasuryUrl(y, real = false), maxBytes = 2L * 1024 * 1024).bytes)) }
            step("Treasury real yields $y") { real += parseYields(text(Web.get(treasuryUrl(y, real = true), maxBytes = 2L * 1024 * 1024).bytes)) }
        }
        if (positionsDue(ask, today)) for (y in years) for (r in Report.entries) {
            step("CFTC ${if (r == Report.DISAGG) "metals" else "currencies"} $y") {
                positions += positionsFromZip(Web.get(cftcUrl(y, r), maxBytes = MAX_ZIP_BYTES).bytes, r)
            }
        }
        if (ask.rates) for ((name, id) in OVERNIGHT) {
            step("FRED $name") {
                // The Lobster's own name, not a browser's, as for its other FRED fetches.
                overnight += parseFred(text(Web.get(fredUrl(id, ask.since), asBrowser = false, maxBytes = 2L * 1024 * 1024).bytes), name, ask.since)
            }
        }
        val since = ask.since.toString()
        val bundle = MacroBundle(
            madeAt = java.time.Instant.now().toString(), madeBy = "SlothLobster $version",
            yields = yields.filter { it.date >= since }.sortedBy { it.date }.distinctBy { it.date },
            real = real.filter { it.date >= since }.sortedBy { it.date }.distinctBy { it.date },
            positions = positions.filter { it.date >= since }.sortedWith(compareBy({ it.code }, { it.date })).distinctBy { it.code + it.date },
            overnight = overnight.filter { it.dates.isNotEmpty() }
        )
        return Gathered(bundle, fetched, failed)
    }

    private fun text(bytes: ByteArray) = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")

    private val json = Json { encodeDefaults = true }

    fun encode(b: MacroBundle): String = json.encodeToString(MacroBundle.serializer(), b)

    fun summary(g: Gathered): String = buildString {
        append("Markets for SlothDesk. Open SlothDesk › Markets in SlothLlama and it takes them in.\n\n")
        if (g.bundle.yields.isNotEmpty()) append("Yields: ${g.bundle.yields.size} days, the latest ${g.bundle.yields.last().date}\n")
        if (g.bundle.real.isNotEmpty()) append("Real yields: ${g.bundle.real.size} days\n")
        if (g.bundle.overnight.isNotEmpty()) append("Overnight rates: ${g.bundle.overnight.joinToString(", ") { it.name }}, the latest ${g.bundle.overnight.maxOf { it.dates.last() }}\n")
        if (g.bundle.positions.isNotEmpty()) append("Positions: ${g.bundle.positions.map { it.code }.distinct().size} contracts, the latest ${g.bundle.positions.maxOf { it.date }}\n")
        if (g.failed.isNotEmpty()) {
            append("\nNot fetched:\n")
            g.failed.forEach { (what, why) -> append("- $what: $why\n") }
        }
    }.trimEnd()
}
