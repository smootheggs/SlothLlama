package app.localmind.assistant

import app.localmind.assistant.domain.reader.QuietBar
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.87) The Reader's bar steps aside as you read on, and comes back when you turn. */
class QuietBarUnitTests {
    private val bar = QuietBar(slop = 60f)

    @Test fun `shown to start`() = assertFalse(bar.hidden)
    @Test fun `a wobble keeps it`() {
        assertFalse(bar.moved(-40f)); assertFalse(bar.moved(30f)); assertFalse(bar.moved(-40f))
    }
    @Test fun `reading on hides it, in small steps too`() {
        repeat(5) { assertFalse(bar.moved(-10f)) }
        assertTrue(bar.moved(-10f))
    }
    @Test fun `a small turn doesn't bring it back, a real one does`() {
        assertTrue(bar.moved(-200f))
        assertTrue(bar.moved(20f))
        assertTrue(bar.moved(-5f))
        assertTrue(bar.moved(59f))
        assertFalse(bar.moved(1f))
    }
    @Test fun `standing still changes nothing`() {
        assertTrue(bar.moved(-200f)); assertTrue(bar.moved(0f))
    }
}
