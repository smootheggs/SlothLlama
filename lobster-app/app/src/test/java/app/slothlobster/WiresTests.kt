package app.slothlobster

import app.slothlobster.jobs.Editions
import app.slothlobster.jobs.Wires
import app.slothlobster.jobs.Wires.Piece
import app.slothlobster.web.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.39: an agency's dispatch and its pickups count as one report on the front page. */
class WiresTests {
    @Test
    fun `agencies are found by name, dateline or byline`() {
        assertEquals("Reuters", Wires.agencyOf(Piece("Reuters", "Gold rises", "")))
        assertEquals("Reuters", Wires.agencyOf(Piece("Yahoo Finance", "Gold rises", "LONDON (Reuters) - Gold rose on Tuesday")))
        assertEquals("AFP", Wires.agencyOf(Piece("France 24", "x", "PARIS, Dec 3 (AFP) — Talks resumed")))
        assertEquals("AP", Wires.agencyOf(Piece("ABC News", "x", "By The Associated Press. WASHINGTON — The Senate voted")))
        assertNull(Wires.agencyOf(Piece("Pittsburgh Post", "x", "PITTSBURGH, PA - A bridge closed")))
        assertNull(Wires.agencyOf(Piece("FT", "x", "Our own reporting from Zurich on the vaults.")))
    }

    @Test
    fun `pickups of one dispatch are one report`() {
        val pieces = listOf(
            Piece("Reuters", "Gold hits record as dollar slips", "LONDON (Reuters) - Gold hit a record"),
            Piece("Yahoo", "Gold hits record as dollar slips on Fed bets", "LONDON (Reuters) - Gold hit a record"),
            Piece("MarketScreener", "Gold hits record as dollar slips on Fed bets", ""),
            Piece("Financial Times", "Bullion's surge tests central banks", "Central banks have been buying"),
            Piece("SCMP", "Hong Kong gold dealers see queues", "Queues formed in Central")
        )
        assertEquals(3, Wires.independent(pieces))
        assertEquals(listOf("Reuters"), Wires.agencies(pieces))
    }

    @Test
    fun `a story carried only by one agency's pickups doesn't make the front page`() {
        val t = "Gold hits record high as dollar slips on Fed bets"
        val wireOnly = listOf("Reuters", "Yahoo", "MarketScreener", "Investing.com").map { o -> o to FeedItem(t, "https://example.org/$o", "LONDON (Reuters) - Gold hit a record", 1) }
        assertTrue(Editions.topStories(wireOnly, 3).isEmpty())
        val two = wireOnly + ("Financial Times" to FeedItem("Gold hits record high on Fed rate-cut bets", "https://example.org/ft", "Our reporters", 2))
        assertEquals(1, Editions.topStories(two, 3).size)
    }

    @Test
    fun `a pickup with its own top and headline but the same body is one report (2_64)`() {
        val a = Piece("Local Times", "Record central-bank gold buying", "A local paper's own top. Central banks bought a record amount of bullion in the third quarter as reserve managers diversified away from the dollar, the World Gold Council said on Tuesday, citing purchases by Poland, Turkey and India that together made up more than half of the total. Demand from exchange-traded funds also rose for a second straight quarter as investors sought a hedge against slowing growth and a softer dollar, while jewellery demand fell sharply on high prices in China and India.")
        val b = Piece("Metals Daily", "Reserve managers pile into bullion", "Wire copy rewritten. Central banks bought a record amount of bullion in the third quarter as reserve managers diversified away from the dollar, the World Gold Council said on Tuesday, citing purchases by Poland, Turkey and India that together made up more than half of the total. Demand from exchange-traded funds also rose for a second straight quarter as investors sought a hedge against slowing growth and a softer dollar, while jewellery demand fell sharply on high prices in China and India.")
        val c = Piece("Silver News", "Silver at a twelve-year high", "Silver prices jumped to a twelve-year high on Thursday after solar panel makers in China raised orders, traders said, while platinum slipped on weaker car sales in Europe and analysts at several banks cut their forecasts for the rest of the year, citing a surplus that has grown for three quarters in a row and a slowdown in demand from carmakers.")
        assertEquals(2, Wires.independent(listOf(a, b, c)))
        // A short summary isn't compared this way.
        assertEquals(2, Wires.independent(listOf(Piece("A", "x", "Gold rose."), Piece("B", "y", "Gold rose."))))
    }
}
