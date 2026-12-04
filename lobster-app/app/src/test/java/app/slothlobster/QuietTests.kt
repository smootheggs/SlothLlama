package app.slothlobster

import app.slothlobster.jobs.EditionClock
import app.slothlobster.jobs.EditionPlan
import app.slothlobster.jobs.EditionTime
import app.slothlobster.jobs.Editions
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** 1.18: when another device prints the paper, this Lobster keeps the plan and stays quiet. */
class QuietTests {

    private fun at(h: Int, m: Int): Calendar = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 4, h, m, 0)
        set(Calendar.MILLISECOND, 0)
    }

    @Test
    fun `a quiet plan makes no edition at its times and sets no alarm`() {
        val plan = EditionPlan(times = listOf(EditionTime("Morning", 7, 0)))
        assertNotNull(Editions.due(plan, at(7, 30), emptyList()))
        assertNotNull(EditionClock.nextAt(plan, at(6, 0)))
        val quiet = plan.copy(quiet = true)
        assertNull(Editions.due(quiet, at(7, 30), emptyList()))
        assertNull(EditionClock.nextAt(quiet, at(6, 0)))
    }

    @Test
    fun `quiet travels in the plan`() {
        val p = Editions.parsePlan("""{"format":"slothexpress-plan","v":1,"quiet":true,"sections":[{"name":"World","sources":["https://example.org/feed.xml"]}]}""")
        assertTrue(p.quiet)
    }
}
