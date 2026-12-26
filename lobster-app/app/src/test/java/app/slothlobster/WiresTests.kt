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
}
