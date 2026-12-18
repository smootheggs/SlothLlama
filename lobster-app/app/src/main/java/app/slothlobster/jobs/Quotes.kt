package app.slothlobster.jobs

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (1.30) The Express's moving ticker, as SlothLlama asks for it: which symbols ("GLD", "fx:EURUSD",
 * "crypto:BTCUSD"), how often to look, and whether outside US market hours too (crypto is looked
 * at around the clock either way).
 */
@Serializable
data class TickerPlan(
    val symbols: List<String> = emptyList(),
    val everyMin: Int = 10,
    val allDay: Boolean = false
)

/** One symbol's latest: its price, what it's measured against, today's range and today's looks. */
@Serializable
data class Quote(
    val symbol: String,
    val last: Double,
    /** Yesterday's close (US tickers), or the first price seen today (FX, crypto): see [refIs]. */
    val ref: Double = 0.0,
    val refIs: String = "",
    val high: Double = 0.0,
    val low: Double = 0.0,
    /** When the price is from (epoch ms). */
    val at: Long = 0,
    /** Today's looks: (epoch ms, price), oldest first. */
    val points: List<List<Double>> = emptyList()
)

/** What the Lobster leaves in the mailbox (quotes.lobster), overwritten at each look. */
@Serializable
data class QuotesOut(
    val format: String = Quotes.FORMAT,
    val v: Int = 1,
    val at: Long,
    /** "IEX" for US tickers: Tiingo's IEX feed. */
    val source: String = "Tiingo",
    val quotes: List<Quote> = emptyList(),
    /** What went wrong on the last look ("needs a Tiingo key"). */
    val problem: String = ""
)

/**
 * The ticker's working out: which symbols are which, when a look is due, Tiingo's answers read,
 * and today's looks kept. Plain arithmetic and parsing, checked without a phone. Three requests a
 * look at most: one for every US ticker (IEX), one for FX, one for crypto.
 */
object Quotes {
    const val FORMAT = "slothexpress-quotes"
    const val MAX_SYMBOLS = 20
    const val MAX_POINTS = 120
    val EVERY = listOf(5, 10, 15)

    private val US = Regex("^[A-Z][A-Z0-9.\\-]{0,9}$")
    private val FX = Regex("^fx:[A-Z]{6}$")
    private val CRYPTO = Regex("^crypto:[A-Z0-9]{3,12}$")
    private val NEW_YORK: ZoneId = ZoneId.of("America/New_York")

    fun isUs(s: String) = US.matches(s)
    fun isFx(s: String) = FX.matches(s)
    fun isCrypto(s: String) = CRYPTO.matches(s)

    /** The plan as it arrives: symbols written alike and checked, at most twenty; a known interval. */
    fun bounded(p: TickerPlan): TickerPlan = p.copy(
        symbols = p.symbols.map(::tidy).filter { isUs(it) || isFx(it) || isCrypto(it) }.distinct().take(MAX_SYMBOLS),
        everyMin = EVERY.minByOrNull { kotlin.math.abs(it - p.everyMin) } ?: 10
    )

    /** "gld" → "GLD", "FX:eurusd" → "fx:EURUSD". */
    fun tidy(raw: String): String {
        val t = raw.trim()
        val i = t.indexOf(':')
        return if (i < 0) t.uppercase() else t.substring(0, i).lowercase() + ":" + t.substring(i + 1).uppercase()
    }

    /** Whether US markets are open at [now]: weekdays 09:30 to 16:00 in New York (holidays aren't known). */
    fun marketOpen(now: Long): Boolean {
        val t = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), NEW_YORK)
        if (t.dayOfWeek == DayOfWeek.SATURDAY || t.dayOfWeek == DayOfWeek.SUNDAY) return false
        val m = t.hour * 60 + t.minute
        return m in (9 * 60 + 30) until (16 * 60)
    }

    /**
     * The symbols to look at now, or none when a look isn't due: every [TickerPlan.everyMin] (a
     * round may come a little early); US tickers and FX in market hours unless [TickerPlan.allDay];
     * crypto always.
     */
    fun due(plan: TickerPlan?, lastLook: Long, now: Long): List<String> {
        if (plan == null || plan.symbols.isEmpty()) return emptyList()
        if (now - lastLook < plan.everyMin * 60_000L - GRACE_MS) return emptyList()
        val open = plan.allDay || marketOpen(now)
        return plan.symbols.filter { open || isCrypto(it) }
    }

    private const val GRACE_MS = 60_000L

    // --- requests ---

    fun iexUrl(symbols: List<String>): String? = symbols.filter(::isUs).takeIf { it.isNotEmpty() }
        ?.joinToString(",") { it.lowercase() }?.let { "https://api.tiingo.com/iex/?tickers=$it" }

    fun fxUrl(symbols: List<String>): String? = symbols.filter(::isFx).takeIf { it.isNotEmpty() }
        ?.joinToString(",") { it.removePrefix("fx:").lowercase() }?.let { "https://api.tiingo.com/tiingo/fx/top?tickers=$it" }

    /** Crypto's top of book is retired at Tiingo: today's 15-minute bars instead, which also draw today's line. */
    fun cryptoUrl(symbols: List<String>, now: Long): String? = symbols.filter(::isCrypto).takeIf { it.isNotEmpty() }
        ?.joinToString(",") { it.removePrefix("crypto:").lowercase() }
        ?.let { "https://api.tiingo.com/tiingo/crypto/prices?tickers=$it&startDate=${Instant.ofEpochMilli(now).atZone(ZoneId.of("UTC")).toLocalDate()}&resampleFreq=15min" }

    // --- answers ---

    private fun JsonObject.num(k: String): Double? = (this[k] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() && it > 0 }
    private fun JsonObject.text(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun time(s: String?): Long = s?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() ?: runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0

    /** IEX: Tiingo's last ("tngoLast": the last trade, or the mid when that's the better guide), yesterday's close, today's range. */
    fun parseIex(rows: JsonArray): List<Quote> = rows.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val t = o.text("ticker")?.uppercase()?.takeIf(::isUs) ?: return@mapNotNull null
        val last = o.num("tngoLast") ?: o.num("last") ?: o.num("mid") ?: return@mapNotNull null
        Quote(t, last, o.num("prevClose") ?: 0.0, "close", o.num("high") ?: 0.0, o.num("low") ?: 0.0, time(o.text("timestamp")))
    }

    /** FX: the mid of the best bid and ask. */
    fun parseFx(rows: JsonArray): List<Quote> = rows.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val t = o.text("ticker")?.uppercase()?.takeIf { it.length == 6 && it.all(Char::isLetter) } ?: return@mapNotNull null
        val mid = o.num("midPrice") ?: run {
            val b = o.num("bidPrice")
            val a = o.num("askPrice")
            if (b != null && a != null) (a + b) / 2 else null
        } ?: return@mapNotNull null
        Quote("fx:$t", mid, at = time(o.text("quoteTimestamp")))
    }

    /** Crypto: today's bars; the last close is the price, the first open what it's measured against. */
    fun parseCrypto(rows: JsonArray): List<Quote> = rows.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val t = o.text("ticker")?.uppercase()?.takeIf { it.all(Char::isLetterOrDigit) && it.length in 3..12 } ?: return@mapNotNull null
        val bars = (o["priceData"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .mapNotNull { b -> b.num("close")?.let { c -> Triple(time(b.text("date")), b.num("open") ?: c, c) } }
            .filter { it.first > 0 }.sortedBy { it.first }
        if (bars.isEmpty()) return@mapNotNull null
        Quote(
            "crypto:$t", bars.last().third, bars.first().second, "midnight UTC",
            bars.maxOf { it.third }, bars.minOf { it.third }, bars.last().first,
            points = bars.takeLast(MAX_POINTS).map { listOf(it.first.toDouble(), it.third) }
        )
    }

    /**
     * The new looks laid over what was kept: each symbol's points for its day (a new day in New
     * York starts afresh), the latest added; FX measured against the first price seen today, and its
     * range kept by its own looks. Symbols no longer asked for drop out; one that didn't answer keeps
     * its last quote.
     */
    fun merge(prev: QuotesOut?, fresh: List<Quote>, symbols: List<String>, now: Long, problem: String = ""): QuotesOut {
        val today = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), NEW_YORK).toLocalDate()
        fun sameDay(ms: Long) = ms > 0 && ZonedDateTime.ofInstant(Instant.ofEpochMilli(ms), NEW_YORK).toLocalDate() == today
        val old = prev?.quotes.orEmpty().associateBy { it.symbol }
        val out = symbols.mapNotNull { s ->
            val n = fresh.firstOrNull { it.symbol == s }
            val o = old[s]
            if (n == null) return@mapNotNull o
            if (isCrypto(s)) return@mapNotNull n
            val kept = o?.points.orEmpty().filter { it.size == 2 && sameDay(it[0].toLong()) }
            val at = if (n.at > 0) n.at else now
            val points = (kept + listOf(listOf(at.toDouble(), n.last))).distinctBy { it[0] }.takeLast(MAX_POINTS)
            if (isFx(s)) {
                val prices = points.map { it[1] }
                n.copy(ref = prices.first(), refIs = "first look today", high = prices.max(), low = prices.min(), points = points)
            } else {
                n.copy(points = points)
            }
        }
        return QuotesOut(at = now, source = "Tiingo (US tickers from IEX)", quotes = out, problem = problem.take(160))
    }
}
