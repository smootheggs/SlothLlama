package app.localmind.assistant

import app.localmind.assistant.domain.desk.ChartAxis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** (2.87) A chart's round lines and its months. */
class ChartAxisUnitTests {
    private fun labels(lo: Double, hi: Double): List<String> {
        val step = ChartAxis.step(lo, hi)
        return ChartAxis.lines(lo, hi, step).map { ChartAxis.label(it, step) }
    }

    private fun days(from: String, n: Int): List<String> =
        LocalDate.parse(from).let { d -> (0 until n).map { d.plusDays(it.toLong()).toString() } }

    @Test fun `yields rule at round values`() = assertEquals(listOf("3.5", "4.0", "4.5"), labels(3.42, 4.87))
    @Test fun `a narrow range keeps the decimals it needs`() = assertEquals(listOf("4.10", "4.15", "4.20", "4.25"), labels(4.08, 4.27))
    @Test fun `positions in thousands, across zero`() = assertEquals(listOf("−50k", "0", "50k", "100k", "150k"), labels(-62_000.0, 190_000.0))
    @Test fun `never more lines than asked, always at least one`() {
        for (hi in listOf(0.003, 0.7, 1.0, 9.99, 10.0, 123.0, 98_765.0)) for (lo in listOf(0.0, -hi, hi * 0.9)) {
            val n = ChartAxis.lines(lo, hi, ChartAxis.step(lo, hi)).size
            assertTrue("$lo..$hi: $n", n in 1..5)
        }
    }
    @Test fun `a flat line doesn't hang`() = assertEquals(1.0, ChartAxis.step(4.0, 4.0), 0.0)

    @Test fun `months, with January as its year`() = assertEquals(
        listOf(ChartAxis.Tick(12, "Nov"), ChartAxis.Tick(42, "Dec"), ChartAxis.Tick(73, "2027")),
        ChartAxis.months(days("2026-10-20", 90), most = 6)
    )
    @Test fun `three years on a phone, thinned from January`() {
        val t = ChartAxis.months(days("2024-01-02", 365 * 3), most = 6)
        assertEquals(listOf("2024", "Jul", "2025", "Jul", "2026", "Jul"), t.map { it.label })
        assertEquals(0, t.first().at)
    }
    @Test fun `many years keep to what fits`() {
        val t = ChartAxis.months((2000..2026).flatMap { y -> (1..12).map { "%d-%02d-01".format(y, it) } }, most = 5)
        assertTrue(t.size in 2..5)
        assertEquals("2000", t.first().label)
    }
    @Test fun `within a month there's nothing to mark`() = assertTrue(ChartAxis.months(days("2026-12-09", 12), 6).isEmpty())
}
