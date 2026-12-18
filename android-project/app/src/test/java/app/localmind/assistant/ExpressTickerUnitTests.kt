package app.localmind.assistant

import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionPlan
import app.localmind.assistant.domain.edition.EditionSection
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.Quote
import app.localmind.assistant.domain.edition.QuotesOut
import app.localmind.assistant.domain.edition.Ticker
import app.localmind.assistant.domain.edition.TickerPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** 2.13: the moving ticker, and your tickers in the news. */
class ExpressTickerUnitTests {

    private val plan = TickerPlan(listOf("GLD", "NVDA", "fx:EURUSD", "crypto:BTCUSD"), everyMin = 10)
    private val setup = EditionSetup(plan = EditionPlan(ticker = plan, sections = listOf(EditionSection(name = "World", sources = listOf("top")))))

    @Test
    fun `symbols are checked and shown plainly`() {
        assertEquals("fx:EURUSD", Ticker.tidy(" FX:eurusd "))
        assertTrue(Ticker.valid("BRK.B") && Ticker.valid("crypto:BTCUSD") && !Ticker.valid("fx:EUR") && !Ticker.valid("../x"))
        assertEquals("EUR/USD", Ticker.label("fx:EURUSD"))
        assertEquals("BTC", Ticker.label("crypto:BTCUSD"))
        assertEquals("GLD", Ticker.label("GLD"))
        val b = Ticker.bounded(TickerPlan(listOf("gld", "GLD", "nope!") + List(30) { "T$it" }, everyMin = 12))
        assertEquals("GLD", b.symbols.first())
        assertEquals(Ticker.MAX_SYMBOLS, b.symbols.size)
        assertEquals(10, b.everyMin)
        assertEquals(Ticker.MAX_SYMBOLS, Editions.bounded(EditionSetup(plan = EditionPlan(ticker = TickerPlan(List(40) { "T$it" })))).plan.ticker.symbols.size)
        // Sent with the plan only when there are symbols.
        assertTrue("\"ticker\":{\"symbols\":[\"GLD\"" in Editions.planOrder(setup, now = false, at = 1)!!)
        assertFalse("ticker" in Editions.planOrder(setup.copy(plan = setup.plan.copy(ticker = TickerPlan())), now = false, at = 1)!!)
    }

    @Test
    fun `the Lobster's prices are read in bounds, and moves worked out`() {
        val text = Editions.json.encodeToString(
            QuotesOut.serializer(),
            QuotesOut(
                at = 1_797_604_920_000, source = "Tiingo",
                quotes = listOf(
                    Quote("GLD", 238.41, 236.99, "close", 238.75, 236.9, 1_797_604_920_000, listOf(listOf(1.0, 237.0), listOf(2.0, 238.41), listOf(3.0, -1.0))),
                    Quote("fx:EURUSD", 1.0512, 1.0501, "first look today"),
                    Quote("crypto:BTCUSD", 98_210.0, 97_000.0),
                    Quote("../X", 1.0), Quote("SPY", -5.0), Quote("NVDA", 0.0)
                )
            )
        )
        val q = Ticker.parse(text)!!
        assertEquals(listOf("GLD", "fx:EURUSD", "crypto:BTCUSD"), q.quotes.map { it.symbol })
        val g = q.quotes[0]
        assertEquals(2, g.points.size)
        assertEquals("+0.6%", Ticker.move(g))
        assertEquals("238.41", Ticker.price(g))
        assertEquals("1.0512", Ticker.price(q.quotes[1]))
        assertEquals("98,210", Ticker.price(q.quotes[2]))
        assertEquals(true, Ticker.chip(g).up)
        assertNull(Ticker.pct(Quote("GLD", 1.0)))
        assertEquals("IEX · 14:42 · every 10 min", Ticker.line(q, plan, ZoneId.of("UTC")))
        assertNull(Ticker.parse("""{"format":"slothexpress-plan","v":1,"at":1}"""))
    }

    @Test
    fun `what it costs of Tiingo's free plan`() {
        // Three kinds: three requests a look; six looks an hour in market hours; crypto's one overnight.
        val (day, hour) = Ticker.requests(plan)
        assertEquals(18, hour)
        assertEquals(Math.round(6.0 * (6.5 * 3 + 17.5 * 1)).toInt(), day)
        assertTrue(day < Ticker.FREE_DAILY && hour < Ticker.FREE_HOURLY)
        val (dayAll, hourAll) = Ticker.requests(plan.copy(everyMin = 5, allDay = true))
        assertEquals(36, hourAll)
        assertEquals(864, dayAll)
        assertEquals(0 to 0, Ticker.requests(TickerPlan()))
    }

    private fun st(title: String, summary: String = "") = EdStory(title, "https://x.example/" + title.hashCode(), "Reuters", summary = summary)

    @Test
    fun `stories that name your symbols, by built-in names or yours`() {
        val gold = st("Gold steadies near its record as traders weigh a Fed cut")
        val nvidia = st("Nvidia's China sales slow as export rules bite")
        val ecb = st("Rates on hold in Frankfurt", "The ECB left its deposit rate at 2%, and the euro barely moved.")
        val golden = st("Golden State edge the Lakers in overtime")
        val btc = st("Bitcoin ETFs see a week of inflows")
        assertEquals(listOf("GLD"), Ticker.mentions(gold, setup))
        assertEquals(listOf("NVDA"), Ticker.mentions(nvidia, setup))
        assertEquals(listOf("fx:EURUSD"), Ticker.mentions(ecb, setup))
        assertTrue(Ticker.mentions(golden, setup).isEmpty())
        assertEquals(listOf("crypto:BTCUSD"), Ticker.mentions(btc, setup))
        val news = Ticker.inNews(listOf(gold, nvidia, ecb, golden, btc, gold), setup)
        assertEquals(listOf("GLD", "NVDA", "fx:EURUSD", "crypto:BTCUSD"), news.map { it.first })
        // Your names replace the built-in ones; an unknown US ticker goes by itself.
        val mine = setup.copy(tickerNames = mapOf("GLD" to listOf("bullion")))
        assertTrue(Ticker.mentions(gold, mine).isEmpty())
        assertEquals(listOf("XYZW"), Ticker.names(setup, "XYZW"))
        assertTrue(Ticker.names(setup, "GS").contains("Goldman Sachs"))
        // Following one makes a section from its names.
        val sec = Ticker.followSection(setup, "fx:EURUSD", "s-1", 4)!!
        assertEquals("EUR/USD", sec.name)
        assertEquals(listOf("euro", "ECB"), sec.match)
    }

    @Test
    fun `the last month from SlothDesk's closes`() {
        val dates = (1..30).map { "2026-11-%02d".format(it) }
        val closes = (1..30).map { 200.0 + it }
        val m = Ticker.month(dates, closes)!!
        assertEquals((230.0 / 209.0 - 1) * 100, m.pct, 1e-9)
        assertEquals(230.0, m.high, 0.0)
        assertEquals("2026-11-30", m.highOn)
        assertNull(Ticker.month(listOf("a"), listOf(1.0)))
        assertNull(Ticker.month(listOf("a", "b"), listOf(1.0, -1.0)))
    }
}
