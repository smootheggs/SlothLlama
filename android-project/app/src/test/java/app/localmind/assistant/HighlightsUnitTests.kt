package app.localmind.assistant

import app.localmind.assistant.domain.reading.Highlights
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.66: highlights come back on a widening ladder, a few a morning. */
class HighlightsUnitTests {

    private val day = 20_000L

    @Test
    fun `a new highlight first comes back after three days`() {
        val h = Highlights.new("a", "Risk comes from not knowing what you're doing.", "Buffett", "SlothBooks", day)
        assertEquals(day + 3, h.dueOn)
        assertTrue(Highlights.due(listOf(h), day + 2).isEmpty())
        assertEquals(listOf(h), Highlights.due(listOf(h), day + 3))
        assertEquals("first look back, 3 days after you saved it", Highlights.seen(h, day + 3))
    }

    @Test
    fun `remembering widens the gap, and again soon starts over tomorrow`() {
        var h = Highlights.new("a", "x y", "t", "w", day)
        h = Highlights.remembered(h, day + 3)
        assertEquals(day + 3 + 7, h.dueOn)
        assertEquals("back after a week", Highlights.seen(h, h.dueOn))
        h = Highlights.remembered(h, h.dueOn)
        assertEquals("back after a month", Highlights.seen(h, h.dueOn))
        repeat(10) { h = Highlights.remembered(h, h.dueOn) }
        assertEquals(Highlights.STEPS.size - 1, h.step)
        val again = Highlights.again(h, day + 500)
        assertEquals(day + 501, again.dueOn)
        assertEquals(0, again.step)
        assertEquals("back again, as you asked", Highlights.seen(again, day + 501))
    }

    @Test
    fun `at most three a morning, the longest waiting first`() {
        val list = (0 until 6).map { i -> Highlights.new("$i", "passage $i", "t", "w", day - i) }
        val due = Highlights.due(list, day + 10)
        assertEquals(Highlights.PER_DAY, due.size)
        assertEquals(listOf("5", "4", "3"), due.map { it.id })
    }

    @Test
    fun `a passage is kept clean and capped`() {
        val h = Highlights.new("a", "  one\u0007   two\n\n\n\nthree " + "z".repeat(2_000), "t", "w", day)
        assertTrue(h.text.startsWith("one two\n\nthree"))
        assertTrue(h.text.length <= Highlights.MAX_CHARS)
        assertFalse(h.text.contains('\u0007'))
    }

    @Test
    fun `Chinese passages can make a card`() {
        assertTrue(Highlights.isChinese("金价在避险需求推动下创下新高。"))
        assertFalse(Highlights.isChinese("All models are wrong, but some are useful."))
        assertEquals("back in a week", Highlights.next(Highlights.new("a", "x", "t", "w", day).copy(dueOn = day + 7), day))
    }
}
