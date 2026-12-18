package app.slothlobster

import app.slothlobster.jobs.Editions
import app.slothlobster.jobs.Quote
import app.slothlobster.jobs.Quotes
import app.slothlobster.jobs.TickerPlan
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneId

/** 1.30: the moving ticker's prices. */
class QuotesTests {

    private fun ny(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("America/New_York")).toInstant().toEpochMilli()
    private fun arr(s: String) = Json.parseToJsonElement(s) as JsonArray

    @Test
    fun `symbols are written alike and checked, and the plan comes in bounds`() {
        assertEquals("GLD", Quotes.tidy(" gld "))
        assertEquals("fx:EURUSD", Quotes.tidy("FX:eurusd"))
        assertEquals("crypto:BTCUSD", Quotes.tidy("Crypto:btcusd"))
        val p = Quotes.bounded(TickerPlan(listOf("gld", "GLD", "fx:EUR", "../etc", "crypto:btcusd", "BRK.B") + List(30) { "T$it" }, everyMin = 7))
        assertEquals(listOf("GLD", "crypto:BTCUSD", "BRK.B"), p.symbols.take(3))
        assertEquals(Quotes.MAX_SYMBOLS, p.symbols.size)
        assertEquals(5, p.everyMin)
        // Parsed with the plan.
        val plan = Editions.parsePlan("""{"format":"slothexpress-plan","v":1,"ticker":{"symbols":["gld","fx:usdjpy"],"everyMin":15},"sections":[{"name":"World","sources":["https://example.org/feed.xml"]}]}""")
        assertEquals(listOf("GLD", "fx:USDJPY"), plan.ticker.symbols)
    }

    @Test
    fun `a look is due by the plan, US tickers in market hours, crypto always`() {
        val plan = TickerPlan(listOf("GLD", "fx:EURUSD", "crypto:BTCUSD"), everyMin = 10)
        val open = ny(2026, 12, 18, 10, 42)
        val night = ny(2026, 12, 18, 22, 0)
        val saturday = ny(2026, 12, 19, 11, 0)
        assertTrue(Quotes.marketOpen(open))
        assertFalse(Quotes.marketOpen(night))
        assertFalse(Quotes.marketOpen(saturday))
        assertFalse(Quotes.marketOpen(ny(2026, 12, 18, 9, 29)))
        assertEquals(plan.symbols, Quotes.due(plan, 0, open))
        assertEquals(listOf("crypto:BTCUSD"), Quotes.due(plan, 0, night))
        assertEquals(plan.symbols, Quotes.due(plan.copy(allDay = true), 0, night))
        assertTrue(Quotes.due(plan, open - 5 * 60_000, open).isEmpty())
        assertEquals(plan.symbols, Quotes.due(plan, open - 9 * 60_000 - 30_000, open))
        assertTrue(Quotes.due(TickerPlan(), 0, open).isEmpty())
        // One request for each kind; none for a kind not asked for.
        assertEquals("https://api.tiingo.com/iex/?tickers=gld", Quotes.iexUrl(plan.symbols))
        assertEquals("https://api.tiingo.com/tiingo/fx/top?tickers=eurusd", Quotes.fxUrl(plan.symbols))
        assertEquals("https://api.tiingo.com/tiingo/crypto/prices?tickers=btcusd&startDate=2026-12-18&resampleFreq=15min", Quotes.cryptoUrl(plan.symbols, open))
        assertNull(Quotes.iexUrl(listOf("crypto:BTCUSD")))
    }

    @Test
    fun `Tiingo's answers are read, and what isn't a price is left out`() {
        val iex = Quotes.parseIex(arr("""[
            {"ticker":"GLD","timestamp":"2026-12-18T15:42:00+00:00","last":null,"tngoLast":238.41,"prevClose":236.99,"open":237.1,"high":238.75,"low":236.9,"mid":238.4},
            {"ticker":"SPY","tngoLast":null,"last":null,"mid":null,"prevClose":603.0},
            {"ticker":"../X","tngoLast":1.0}
        ]"""))
        assertEquals(1, iex.size)
        val g = iex[0]
        assertEquals(238.41, g.last, 0.0)
        assertEquals(236.99, g.ref, 0.0)
        assertEquals("close", g.refIs)
        assertTrue(g.at > 0)
        val fx = Quotes.parseFx(arr("""[{"ticker":"eurusd","quoteTimestamp":"2026-12-18T15:42:00.123Z","bidPrice":1.0510,"askPrice":1.0514}]"""))
        assertEquals("fx:EURUSD", fx[0].symbol)
        assertEquals(1.0512, fx[0].last, 1e-9)
        val c = Quotes.parseCrypto(arr("""[{"ticker":"btcusd","priceData":[
            {"date":"2026-12-18T00:00:00+00:00","open":97000,"high":97500,"low":96800,"close":97200},
            {"date":"2026-12-18T00:15:00+00:00","open":97200,"high":98300,"low":97100,"close":98210}
        ]}]"""))
        assertEquals("crypto:BTCUSD", c[0].symbol)
        assertEquals(98210.0, c[0].last, 0.0)
        assertEquals(97000.0, c[0].ref, 0.0)
        assertEquals(2, c[0].points.size)
    }

    @Test
    fun `today's looks are kept, a new day starts afresh, and FX is measured from the first`() {
        val nine = ny(2026, 12, 18, 9, 40)
        val ten = ny(2026, 12, 18, 10, 40)
        val symbols = listOf("GLD", "fx:EURUSD", "SLV")
        val first = Quotes.merge(null, listOf(Quote("GLD", 237.0, 236.99, "close", at = nine), Quote("fx:EURUSD", 1.05, at = nine)), symbols, nine)
        val second = Quotes.merge(first, listOf(Quote("GLD", 238.4, 236.99, "close", at = ten), Quote("fx:EURUSD", 1.06, at = ten)), symbols, ten, "Couldn't read SLV")
        val g = second.quotes.first { it.symbol == "GLD" }
        assertEquals(2, g.points.size)
        val e = second.quotes.first { it.symbol == "fx:EURUSD" }
        assertEquals(1.05, e.ref, 0.0)
        assertEquals(1.06, e.high, 0.0)
        assertEquals(1.05, e.low, 0.0)
        assertEquals("Couldn't read SLV", second.problem)
        // SLV never answered: not shown. Next morning: GLD starts again with one point.
        assertFalse(second.quotes.any { it.symbol == "SLV" })
        val tomorrow = ny(2026, 12, 21, 9, 40)
        val next = Quotes.merge(second, listOf(Quote("GLD", 239.0, 238.4, "close", at = tomorrow)), symbols, tomorrow)
        assertEquals(1, next.quotes.first { it.symbol == "GLD" }.points.size)
        // A symbol that didn't answer keeps its last price.
        assertEquals(1.06, next.quotes.first { it.symbol == "fx:EURUSD" }.last, 0.0)
        // One taken off the list drops out.
        assertTrue(Quotes.merge(next, emptyList(), listOf("GLD"), tomorrow).quotes.map { it.symbol } == listOf("GLD"))
    }
}
