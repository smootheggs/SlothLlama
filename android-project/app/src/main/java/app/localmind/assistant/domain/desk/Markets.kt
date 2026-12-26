package app.localmind.assistant.domain.desk

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * (2.67) SlothDesk's Markets page: US Treasury par yields (nominal and real) and CFTC
 * Commitments of Traders positioning, as the Lobster brings them in a "slothmacro" file
 * (SlothLobster 1.44). The file is outside data: every date, tenor, code, group and number is
 * checked here, and anything out of bounds is dropped, never guessed or shown. Kept for four
 * years, merged by date.
 */
object Markets {
    const val FORMAT = "slothmacro"

    @Serializable
    data class YieldDay(val date: String, val rates: Map<String, Double>)

    @Serializable
    data class Groups(val long: Long, val short: Long) {
        val net: Long get() = long - short
    }

    @Serializable
    data class PositionWeek(val code: String, val date: String, val openInterest: Long, val groups: Map<String, Groups>)

    /** (2.69) One overnight rate's days, percent, oldest first. */
    @Serializable
    data class RateSeries(val name: String, val dates: List<String>, val values: List<Double>)

    @Serializable
    data class MacroFile(
        val format: String,
        val v: Int = 1,
        @SerialName("made_at") val madeAt: String = "",
        @SerialName("made_by") val madeBy: String = "",
        val yields: List<YieldDay> = emptyList(),
        val real: List<YieldDay> = emptyList(),
        val positions: List<PositionWeek> = emptyList(),
        val overnight: List<RateSeries> = emptyList()
    )

    /** What SlothDesk keeps. */
    @Serializable
    data class Data(
        val yields: List<YieldDay> = emptyList(),
        val real: List<YieldDay> = emptyList(),
        val positions: List<PositionWeek> = emptyList(),
        val updated: Long = 0,
        val overnight: List<RateSeries> = emptyList()
    )

    /** (2.69) The overnight rates the Lobster brings (SlothLobster 1.45), by the file's name, with how the page says them. */
    val OVERNIGHT: Map<String, String> = linkedMapOf("SOFR" to "SOFR", "EFFR" to "Fed funds (EFFR)", "ESTR" to "€STR", "SONIA" to "SONIA")

    enum class Kind { METAL, FX }

    /** A contract by its CFTC code: its name, and the group whose net position is its headline. */
    data class Contract(val code: String, val name: String, val kind: Kind) {
        val headline: String get() = if (kind == Kind.METAL) "Managed money" else "Leveraged funds"
    }

    val CONTRACTS: List<Contract> = listOf(
        Contract("088691", "Gold", Kind.METAL), Contract("084691", "Silver", Kind.METAL), Contract("076651", "Platinum", Kind.METAL),
        Contract("075651", "Palladium", Kind.METAL), Contract("085692", "Copper", Kind.METAL),
        Contract("099741", "EUR", Kind.FX), Contract("097741", "JPY", Kind.FX), Contract("096742", "GBP", Kind.FX),
        Contract("092741", "CHF", Kind.FX), Contract("090741", "CAD", Kind.FX), Contract("232741", "AUD", Kind.FX),
        Contract("095741", "MXN", Kind.FX)
    )
    private val BY_CODE = CONTRACTS.associateBy { it.code }

    val GROUPS = setOf("Producers", "Swap dealers", "Managed money", "Other", "Dealers", "Asset managers", "Leveraged funds")

    /** The tenors the Treasury publishes, shortest first. */
    val TENORS = listOf("1M", "1.5M", "2M", "3M", "4M", "6M", "1Y", "2Y", "3Y", "5Y", "7Y", "10Y", "20Y", "30Y")
    private val TENOR_SET = TENORS.toSet()

    private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private const val MAX_TEXT = 8 * 1024 * 1024
    private const val MAX_DAYS = 1200
    private const val MAX_WEEKS = 12 * 260
    private const val KEEP_DAYS = 4 * 366L

    private val json = Json { ignoreUnknownKeys = true }

    /** The Lobster's file, checked: wrong format, too big or unreadable throws; bad rows are dropped. */
    fun parse(text: String): MacroFile {
        require(text.length <= MAX_TEXT) { "The markets file is too big" }
        val f = json.decodeFromString(MacroFile.serializer(), text)
        require(f.format == FORMAT) { "Not a markets file" }
        return MacroFile(
            format = FORMAT, v = f.v, madeAt = f.madeAt.take(40), madeBy = f.madeBy.take(60),
            yields = cleanDays(f.yields), real = cleanDays(f.real),
            positions = f.positions.asSequence().take(MAX_WEEKS).mapNotNull(::cleanWeek).toList(),
            overnight = f.overnight.asSequence().filter { it.name in OVERNIGHT }.distinctBy { it.name }.mapNotNull(::cleanRates).toList()
        )
    }

    private fun validDate(d: String) = DATE.matches(d) && runCatching { java.time.LocalDate.parse(d) }.isSuccess

    private fun cleanDays(days: List<YieldDay>): List<YieldDay> = days.asSequence().take(MAX_DAYS).mapNotNull { d ->
        if (!validDate(d.date)) return@mapNotNull null
        val rates = d.rates.filter { (t, r) -> t in TENOR_SET && r.isFinite() && r in -5.0..25.0 }
        if (rates.isEmpty()) null else YieldDay(d.date, rates)
    }.toList()

    private fun cleanRates(r: RateSeries): RateSeries? {
        if (r.dates.size != r.values.size) return null
        val by = java.util.TreeMap<String, Double>()
        for (i in r.dates.indices.take(MAX_DAYS)) {
            val v = r.values[i]
            if (validDate(r.dates[i]) && v.isFinite() && v in -5.0..25.0) by[r.dates[i]] = v
        }
        return if (by.isEmpty()) null else RateSeries(r.name, by.keys.toList(), by.values.toList())
    }

    private fun cleanWeek(w: PositionWeek): PositionWeek? {
        if (w.code !in BY_CODE || !validDate(w.date) || w.openInterest !in 0..100_000_000) return null
        val groups = w.groups.filter { (g, v) -> g in GROUPS && v.long in 0..100_000_000 && v.short in 0..100_000_000 }
        // (2.68) A group's longs or shorts can't be more than the whole open interest: a week where
        // one is has been read out of line, and is dropped rather than shown.
        if (groups.values.any { it.long > w.openInterest || it.short > w.openInterest }) return null
        return if (groups.isEmpty()) null else PositionWeek(w.code, w.date, w.openInterest, groups)
    }

    /** [old] with [f] added: newer rows replace older ones of the same date (and code); four years kept. */
    fun merge(old: Data?, f: MacroFile, now: Long): Data {
        fun days(a: List<YieldDay>, b: List<YieldDay>): List<YieldDay> {
            val by = LinkedHashMap<String, YieldDay>()
            (a + b).forEach { by[it.date] = it }
            val sorted = by.values.sortedBy { it.date }
            val cut = sorted.lastOrNull()?.let { java.time.LocalDate.parse(it.date).minusDays(KEEP_DAYS).toString() } ?: return sorted
            return sorted.filter { it.date >= cut }
        }
        val weeks = LinkedHashMap<String, PositionWeek>()
        (old?.positions.orEmpty() + f.positions).forEach { weeks[it.code + it.date] = it }
        val latest = weeks.values.maxOfOrNull { it.date }
        val cut = latest?.let { java.time.LocalDate.parse(it).minusDays(KEEP_DAYS).toString() }
        // (2.69) Each overnight rate merged by date, newer days replacing older, four years kept.
        val names = (old?.overnight.orEmpty() + f.overnight).map { it.name }.distinct()
        val overnight = names.mapNotNull { n ->
            val by = java.util.TreeMap<String, Double>()
            (old?.overnight.orEmpty().filter { it.name == n } + f.overnight.filter { it.name == n }).forEach { r -> r.dates.indices.forEach { i -> by[r.dates[i]] = r.values[i] } }
            if (by.isEmpty()) return@mapNotNull null
            val last = by.lastKey()
            val keep = by.tailMap(java.time.LocalDate.parse(last).minusDays(KEEP_DAYS).toString(), true)
            RateSeries(n, keep.keys.toList(), keep.values.toList())
        }
        return Data(
            yields = days(old?.yields.orEmpty(), f.yields),
            real = days(old?.real.orEmpty(), f.real),
            positions = weeks.values.filter { cut == null || it.date >= cut }.sortedWith(compareBy({ it.code }, { it.date })),
            updated = now,
            overnight = overnight
        )
    }

    // --- What the page shows ---

    /** The latest curve and what's read from it; changes are in basis points from the day before. */
    data class Yields(
        val date: String,
        val nominal: Map<String, Double>,
        val real: Map<String, Double>,
        val previous: Map<String, Double>,
        val monthAgo: YieldDay?,
        /** 10-year nominal minus 10-year real: the market's inflation over ten years. */
        val breakeven10: Double?,
        /** 10-year minus 2-year, in basis points. */
        val s2s10: Double?,
        val history10: List<Pair<String, Double>>,
        val historyReal10: List<Pair<String, Double>>
    ) {
        fun changeBp(tenor: String): Double? {
            val now = nominal[tenor] ?: return null
            val then = previous[tenor] ?: return null
            return (now - then) * 100
        }
    }

    fun yields(d: Data?, historyDays: Int = 130): Yields? {
        val last = d?.yields?.lastOrNull() ?: return null
        val prev = d.yields.getOrNull(d.yields.size - 2)
        val real = d.real.lastOrNull { it.date <= last.date }
        val month = java.time.LocalDate.parse(last.date).minusDays(30).toString()
        val monthAgo = d.yields.lastOrNull { it.date <= month }
        val n10 = last.rates["10Y"]
        val r10 = real?.rates?.get("10Y")
        val n2 = last.rates["2Y"]
        return Yields(
            last.date, last.rates, real?.rates.orEmpty(), prev?.rates.orEmpty(), monthAgo,
            if (n10 != null && r10 != null) n10 - r10 else null,
            if (n10 != null && n2 != null) (n10 - n2) * 100 else null,
            d.yields.takeLast(historyDays).mapNotNull { y -> y.rates["10Y"]?.let { y.date to it } },
            d.real.takeLast(historyDays).mapNotNull { y -> y.rates["10Y"]?.let { y.date to it } }
        )
    }

    /** (2.69) An overnight rate's latest day: its value, the change from the day before in basis points, and its last half-year. */
    data class Overnight(val name: String, val label: String, val date: String, val rate: Double, val changeBp: Double?, val history: List<Pair<String, Double>>)

    fun overnight(d: Data?, historyDays: Int = 130): List<Overnight> = OVERNIGHT.mapNotNull { (name, label) ->
        val r = d?.overnight?.firstOrNull { it.name == name } ?: return@mapNotNull null
        val n = r.dates.size
        if (n == 0) return@mapNotNull null
        Overnight(
            name, label, r.dates[n - 1], r.values[n - 1],
            if (n >= 2) (r.values[n - 1] - r.values[n - 2]) * 100 else null,
            r.dates.takeLast(historyDays).zip(r.values.takeLast(historyDays))
        )
    }

    /**
     * (2.69) A metals ratio from spot closes ([top] and [bottom]: date → price, e.g. XAUUSD and
     * XAGUSD from SlothDesk's prices): the latest day both have, the change from the day before
     * both had, and where it sits among the last three years' days (at least half a year of them).
     */
    data class Ratio(val name: String, val date: String, val value: Double, val change: Double?, val percentile: Int?)

    fun ratio(name: String, top: Map<String, Double>, bottom: Map<String, Double>): Ratio? {
        val days = top.keys.filter { d -> d in bottom }.sorted()
        val values = days.mapNotNull { d -> val a = top.getValue(d); val b = bottom.getValue(d); if (a > 0 && b > 0 && a.isFinite() && b.isFinite()) d to a / b else null }
        val (date, v) = values.lastOrNull() ?: return null
        val window = values.takeLast(RATIO_WINDOW).map { it.second }
        val pct = if (window.size >= RATIO_MIN) window.count { it <= v } * 100 / window.size else null
        return Ratio(name, date, v, values.getOrNull(values.size - 2)?.let { v - it.second }, pct)
    }

    private const val RATIO_WINDOW = 3 * 252
    private const val RATIO_MIN = 126

    /** One contract's latest positioning: its headline group's net, the week's change, where it sits in three years. */
    data class Position(
        val contract: Contract,
        val date: String,
        val net: Long,
        val change: Long?,
        /**
         * Share of the last three years' weeks (at least half a year of them) whose net, as a share
         * of that week's open interest, is at or below this week's, 0–100. (2.68) Measured against
         * open interest so a market that has grown or shrunk is compared with itself fairly.
         */
        val percentile: Int?,
        /** This week's net as a percentage of open interest; null when open interest is nil. */
        val shareOfOi: Double?,
        val long: Long,
        val short: Long,
        val openInterest: Long,
        /** Each group's net by week, oldest first. */
        val history: Map<String, List<Pair<String, Long>>>
    )

    private fun share(net: Long, openInterest: Long): Double? = if (openInterest > 0) net * 100.0 / openInterest else null

    fun positions(d: Data?): List<Position> {
        val all = d?.positions ?: return emptyList()
        return CONTRACTS.mapNotNull { c ->
            val weeks = all.filter { it.code == c.code }.sortedBy { it.date }
            val last = weeks.lastOrNull() ?: return@mapNotNull null
            val head = last.groups[c.headline] ?: return@mapNotNull null
            val share = share(head.net, last.openInterest)
            val window = weeks.mapNotNull { w -> w.groups[c.headline]?.let { g -> share(g.net, w.openInterest) } }.takeLast(156)
            val pct = if (share != null && window.size >= 26) (window.count { it <= share } * 100 / window.size) else null
            val before = weeks.getOrNull(weeks.size - 2)?.groups?.get(c.headline)?.net
            val groups = weeks.flatMap { it.groups.keys }.toSortedSet()
            Position(
                c, last.date, head.net, before?.let { head.net - it }, pct, share, head.long, head.short, last.openInterest,
                groups.associateWith { g -> weeks.mapNotNull { w -> w.groups[g]?.let { w.date to it.net } } }
            )
        }
    }
}
