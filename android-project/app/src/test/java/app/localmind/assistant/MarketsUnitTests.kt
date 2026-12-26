package app.localmind.assistant

import app.localmind.assistant.domain.desk.Markets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.67: SlothDesk's Markets page, from the Lobster's "slothmacro" file. */
class MarketsUnitTests {
    private fun file(yields: String, positions: String = "[]", real: String = "[]") =
        """{"format":"slothmacro","v":1,"made_at":"2026-12-26T07:10:00Z","made_by":"SlothLobster 1.44.0","yields":$yields,"real":$real,"positions":$positions}"""

    @Test
    fun `the file is checked row by row and anything out of bounds is dropped`() {
        val f = Markets.parse(file(
            """[{"date":"2026-12-24","rates":{"2Y":3.80,"10Y":4.21,"99Y":1.0,"30Y":99}},{"date":"2026-13-01","rates":{"10Y":4}},{"date":"2026-12-23","rates":{}}]""",
            """[{"code":"088691","date":"2026-12-22","openInterest":520000,"groups":{"Managed money":{"long":210000,"short":20000},"Ghosts":{"long":1,"short":1}}},
                {"code":"999999","date":"2026-12-22","openInterest":1,"groups":{"Managed money":{"long":1,"short":1}}}]"""
        ))
        assertEquals(1, f.yields.size)
        assertEquals(setOf("2Y", "10Y"), f.yields[0].rates.keys)
        assertEquals(1, f.positions.size)
        assertEquals(setOf("Managed money"), f.positions[0].groups.keys)
        assertTrue(runCatching { Markets.parse("""{"format":"slothsports"}""") }.isFailure)
    }

    @Test
    fun `yields read the breakeven, 2s10s and the day's change`() {
        val f = Markets.parse(file(
            """[{"date":"2026-12-23","rates":{"2Y":3.79,"10Y":4.18}},{"date":"2026-12-24","rates":{"2Y":3.80,"10Y":4.21}}]""",
            real = """[{"date":"2026-12-24","rates":{"10Y":1.85}}]"""
        ))
        val y = Markets.yields(Markets.merge(null, f, 1))!!
        assertEquals("2026-12-24", y.date)
        assertEquals(2.36, y.breakeven10!!, 1e-9)
        assertEquals(41.0, y.s2s10!!, 1e-9)
        assertEquals(3.0, y.changeBp("10Y")!!, 1e-9)
        assertNull(y.monthAgo)
    }

    @Test
    fun `positions give the headline net, the week's change and a three-year percentile`() {
        val weeks = (0 until 40).joinToString(",") { i ->
            val d = java.time.LocalDate.of(2026, 1, 6).plusWeeks(i.toLong())
            """{"code":"088691","date":"$d","openInterest":500000,"groups":{"Managed money":{"long":${100000 + i * 1000},"short":20000}}}"""
        }
        val data = Markets.merge(null, Markets.parse(file("[]", "[$weeks]")), 1)
        val p = Markets.positions(data).single()
        assertEquals("Gold", p.contract.name)
        assertEquals(119000L, p.net)
        assertEquals(1000L, p.change)
        assertEquals(100, p.percentile)
        // Merging the same week again replaces it, never doubles it.
        val again = Markets.merge(data, Markets.parse(file("[]", "[$weeks]")), 2)
        assertEquals(40, again.positions.size)
    }

    @Test
    fun `the percentile is of net as a share of open interest, and out-of-line weeks are dropped`() {
        // Net grows every week, but open interest grows faster: as a share, this week is the smallest.
        val weeks = (0 until 30).joinToString(",") { i ->
            val d = java.time.LocalDate.of(2026, 1, 6).plusWeeks(i.toLong())
            val oi = if (i == 29) 2_000_000 else 400_000
            """{"code":"088691","date":"$d","openInterest":$oi,"groups":{"Managed money":{"long":${100000 + i * 1000},"short":20000}}}"""
        }
        val shifted = """{"code":"088691","date":"2026-12-29","openInterest":50000,"groups":{"Managed money":{"long":210000,"short":20000}}}"""
        val f = Markets.parse(file("[]", "[$weeks,$shifted]"))
        assertEquals(30, f.positions.size)
        val p = Markets.positions(Markets.merge(null, f, 1)).single()
        assertEquals(109000L, p.net)
        assertEquals(5.45, p.shareOfOi!!, 1e-9)
        assertEquals(3, p.percentile)
    }
}
