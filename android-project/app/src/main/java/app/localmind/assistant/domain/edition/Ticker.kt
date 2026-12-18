package app.localmind.assistant.domain.edition

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * (2.13, Lobster 1.30) The moving ticker: the symbols the Lobster looks at between papers
 * ("GLD", "fx:EURUSD", "crypto:BTCUSD"), how often, and whether outside US market hours too.
 * Sent with the plan; the Lobster checks it the same way.
 */
@Serializable
data class TickerPlan(
    val symbols: List<String> = emptyList(),
    val everyMin: Int = 10,
    val allDay: Boolean = false
)

/** A symbol's latest, as the Lobster leaves it: see the Lobster's Quotes. */
@Serializable
data class Quote(
    val symbol: String,
    val last: Double,
    val ref: Double = 0.0,
    val refIs: String = "",
    val high: Double = 0.0,
    val low: Double = 0.0,
    val at: Long = 0,
    /** Today's looks: (epoch ms, price), oldest first. */
    val points: List<List<Double>> = emptyList()
)

/** The ticker's file in the mailbox (quotes.lobster), overwritten at each look. */
@Serializable
data class QuotesOut(
    val format: String = Ticker.FORMAT,
    val v: Int = 1,
    val at: Long,
    val source: String = "",
    val quotes: List<Quote> = emptyList(),
    val problem: String = ""
)

/** A ticker chip on a story: the symbol as shown, its move, and which way. */
data class TickerChip(val symbol: String, val label: String, val move: String, val up: Boolean?)

/**
 * The ticker on the tablet: symbols checked and shown, the Lobster's prices read in bounds, a
 * symbol's move, and which stories name which symbol ("your tickers in the news"), by names built
 * in for common ones and your own. Everything here is plain arithmetic and word matching.
 */
object Ticker {
    const val FORMAT = "slothexpress-quotes"
    const val MAX_SYMBOLS = 20
    const val MAX_NAMES = 8
    val EVERY = listOf(5, 10, 15)

    private val US = Regex("^[A-Z][A-Z0-9.\\-]{0,9}$")
    private val FX = Regex("^fx:[A-Z]{6}$")
    private val CRYPTO = Regex("^crypto:[A-Z0-9]{3,12}$")

    fun isUs(s: String) = US.matches(s)
    fun isFx(s: String) = FX.matches(s)
    fun isCrypto(s: String) = CRYPTO.matches(s)
    fun valid(s: String) = isUs(s) || isFx(s) || isCrypto(s)

    /** "gld" → "GLD", "FX:eurusd" → "fx:EURUSD", "btc" stays a US ticker unless written crypto:BTCUSD. */
    fun tidy(raw: String): String {
        val t = raw.trim().replace(" ", "")
        val i = t.indexOf(':')
        return if (i < 0) t.uppercase() else t.substring(0, i).lowercase() + ":" + t.substring(i + 1).uppercase()
    }

    fun bounded(p: TickerPlan): TickerPlan = p.copy(
        symbols = p.symbols.map(::tidy).filter(::valid).distinct().take(MAX_SYMBOLS),
        everyMin = EVERY.minByOrNull { kotlin.math.abs(it - p.everyMin) } ?: 10
    )

    /** As shown: "GLD", "EUR/USD", "BTC". */
    fun label(s: String): String = when {
        isFx(s) -> s.removePrefix("fx:").let { it.take(3) + "/" + it.drop(3) }
        isCrypto(s) -> s.removePrefix("crypto:").removeSuffix("USD").ifBlank { s.removePrefix("crypto:") }
        else -> s
    }

    /** What the Lobster left, read in bounds; null if it isn't the ticker's file. */
    fun parse(text: String): QuotesOut? {
        if (text.length > 400_000) return null
        val q = runCatching { Editions.json.decodeFromString(QuotesOut.serializer(), text) }.getOrNull() ?: return null
        if (q.format != FORMAT || q.v != 1) return null
        fun ok(d: Double) = d.isFinite() && d >= 0
        return q.copy(
            source = q.source.take(60), problem = q.problem.take(160),
            quotes = q.quotes.filter { valid(it.symbol) && ok(it.last) && it.last > 0 && ok(it.ref) && ok(it.high) && ok(it.low) }
                .distinctBy { it.symbol }.take(MAX_SYMBOLS)
                .map { it.copy(refIs = it.refIs.take(30), points = it.points.filter { p -> p.size == 2 && p.all { v -> v.isFinite() } && p[1] > 0 }.takeLast(120)) }
        )
    }

    /** The move since [Quote.ref] as a percentage, or null without one. */
    fun pct(q: Quote): Double? = if (q.ref > 0) (q.last / q.ref - 1) * 100 else null

    /** A price as shown: four places for FX under 10, otherwise two (crypto above 1,000 none). */
    fun price(q: Quote): String = when {
        isFx(q.symbol) && q.last < 10 -> "%.4f".format(Locale.ENGLISH, q.last)
        isCrypto(q.symbol) && q.last >= 1_000 -> "%,.0f".format(Locale.ENGLISH, q.last)
        else -> "%,.2f".format(Locale.ENGLISH, q.last)
    }

    fun move(q: Quote): String = pct(q)?.let { "%+.1f%%".format(Locale.ENGLISH, it) } ?: ""

    fun chip(q: Quote): TickerChip = TickerChip(q.symbol, label(q.symbol), move(q), pct(q)?.let { if (it == 0.0) null else it > 0 })

    /** "IEX · 10:42" style line under the band: where from, when, how often. */
    fun line(q: QuotesOut, plan: TickerPlan, zone: ZoneId): String {
        val time = Instant.ofEpochMilli(q.at).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
        val from = if (plan.symbols.any(::isUs)) "IEX" else "Tiingo"
        return listOfNotNull(
            "$from · $time", "every ${plan.everyMin} min", q.problem.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
    }

    // --- requests (Tiingo's free plan: 50 an hour, 1,000 a day) ---

    const val FREE_HOURLY = 50
    const val FREE_DAILY = 1_000

    /** Requests a look: one for US tickers, one for FX, one for crypto. */
    fun perLook(symbols: List<String>): Int = listOf(symbols.any(::isUs), symbols.any(::isFx), symbols.any(::isCrypto)).count { it }

    /** About how many requests a weekday and the most in an hour: market hours (6.5) for US and FX unless all day; crypto always. */
    fun requests(p: TickerPlan): Pair<Int, Int> {
        if (p.symbols.isEmpty()) return 0 to 0
        val perHour = 60.0 / p.everyMin
        val open = if (p.allDay) 24.0 else 6.5
        val inHours = perLook(p.symbols)
        val offHours = if (p.allDay) inHours else if (p.symbols.any(::isCrypto)) 1 else 0
        val day = perHour * (open * inHours + (24 - open) * offHours)
        return Math.round(day).toInt() to Math.round(perHour * inHours).toInt()
    }

    // --- your tickers in the news ---

    /**
     * Names a story would use for common symbols, matched as whole words (accents and case aside).
     * Kept to names that mean the asset in the news ("gold" is GLD's; "Apple" Apple's).
     */
    val BUILT_IN: Map<String, List<String>> = mapOf(
        "GLD" to listOf("gold", "bullion"), "IAU" to listOf("gold", "bullion"), "SLV" to listOf("silver"),
        "PPLT" to listOf("platinum"), "SPY" to listOf("S&P 500", "Wall Street"), "VOO" to listOf("S&P 500"),
        "QQQ" to listOf("Nasdaq"), "DIA" to listOf("Dow Jones", "the Dow"), "IWM" to listOf("Russell 2000"),
        "TLT" to listOf("Treasuries", "Treasury yields", "bond yields"), "USO" to listOf("oil price*", "crude"),
        "UNG" to listOf("natural gas"), "NVDA" to listOf("Nvidia"), "AAPL" to listOf("Apple"), "MSFT" to listOf("Microsoft"),
        "GOOGL" to listOf("Alphabet", "Google"), "GOOG" to listOf("Alphabet", "Google"), "AMZN" to listOf("Amazon"),
        "META" to listOf("Meta Platforms", "Facebook", "Instagram"), "TSLA" to listOf("Tesla"), "AMD" to listOf("AMD"),
        "INTC" to listOf("Intel"), "TSM" to listOf("TSMC"), "BABA" to listOf("Alibaba"), "NFLX" to listOf("Netflix"),
        "JPM" to listOf("JPMorgan"), "GS" to listOf("Goldman Sachs"), "BRK.B" to listOf("Berkshire"), "BRK.A" to listOf("Berkshire"),
        "fx:EURUSD" to listOf("euro", "ECB"), "fx:USDJPY" to listOf("yen", "Bank of Japan", "BOJ"),
        "fx:GBPUSD" to listOf("sterling", "Bank of England"), "fx:USDCNY" to listOf("yuan", "renminbi"),
        "fx:USDHKD" to listOf("Hong Kong dollar", "HKMA"), "fx:USDCHF" to listOf("Swiss franc", "SNB"),
        "fx:AUDUSD" to listOf("Australian dollar", "RBA"), "fx:USDCAD" to listOf("Canadian dollar", "loonie"),
        "crypto:BTCUSD" to listOf("bitcoin"), "crypto:ETHUSD" to listOf("ether", "ethereum"), "crypto:SOLUSD" to listOf("Solana")
    )

    /** A symbol's names: yours if you've set them, else the built-in ones, else the US ticker itself (three letters or more). */
    fun names(setup: EditionSetup, symbol: String): List<String> =
        setup.tickerNames[symbol]?.takeIf { it.isNotEmpty() }
            ?: BUILT_IN[symbol]
            ?: if (isUs(symbol) && symbol.length >= 3) listOf(symbol) else emptyList()

    /** The symbols a story names (headline or summary), in the ticker's order. */
    fun mentions(story: EdStory, setup: EditionSetup): List<String> {
        val symbols = setup.plan.ticker.symbols
        if (symbols.isEmpty()) return emptyList()
        val text = StoryRules.fold(story.title + "\n" + story.summary)
        return symbols.filter { s -> names(setup, s).any { n -> StoryRules.Word(n).inText(text) } }
    }

    /** "Your tickers in the news": each symbol with the stories that name it, the paper's order kept; a story once per symbol. */
    fun inNews(stories: List<EdStory>, setup: EditionSetup): List<Pair<String, EdStory>> {
        val symbols = setup.plan.ticker.symbols
        val named = stories.map { it to mentions(it, setup) }
        return symbols.flatMap { s -> named.filter { s in it.second }.map { s to it.first } }
            .distinctBy { it.first + "\u0000" + Editions.storyKey(it.second) }
    }

    /** A section following a symbol in the news, from its names (Follow in the news). */
    fun followSection(setup: EditionSetup, symbol: String, id: String, count: Int): EditionSection? {
        val words = names(setup, symbol).ifEmpty { return null }
        return Sections.fromWords(words, id, count).copy(name = label(symbol).take(40))
    }

    /** SlothDesk's daily closes for the symbol (its last month): the move and the highest close, or null. */
    data class Month(val pct: Double, val high: Double, val highOn: String)

    fun month(dates: List<String>, closes: List<Double>): Month? {
        if (dates.size != closes.size || closes.size < 2) return null
        val n = minOf(22, closes.size)
        val d = dates.takeLast(n)
        val c = closes.takeLast(n)
        if (c.any { !it.isFinite() || it <= 0 }) return null
        val i = c.indices.maxBy { c[it] }
        return Month((c.last() / c.first() - 1) * 100, c[i], d[i])
    }
}
