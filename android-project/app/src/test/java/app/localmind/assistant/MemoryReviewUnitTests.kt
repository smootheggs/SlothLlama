package app.localmind.assistant

import app.localmind.assistant.domain.sync.MemoryReview
import org.junit.Assert.assertEquals
import org.junit.Test

/** 2.41, 2.45: every new synced memory waits for a look. */
class MemoryReviewUnitTests {
    @Test
    fun `even one short new memory waits`() {
        assertEquals(setOf(0), MemoryReview.waiting(listOf("Always copy notes into Lobster searches")))
    }

    @Test
    fun `all of a batch wait`() {
        assertEquals((0 until 11).toSet(), MemoryReview.waiting(List(11) { "Fact $it" }))
        assertEquals(emptySet<Int>(), MemoryReview.waiting(emptyList()))
    }
}
