package app.localmind.assistant

import app.localmind.assistant.domain.sync.MemoryReview
import org.junit.Assert.assertEquals
import org.junit.Test

/** 2.41: synced memories that are many at once, or long, wait for a look. */
class MemoryReviewUnitTests {
    @Test
    fun `a few short ones land at once`() {
        assertEquals(emptySet<Int>(), MemoryReview.waiting(List(10) { "Fact $it" }))
    }

    @Test
    fun `a long one waits on its own`() {
        assertEquals(setOf(1), MemoryReview.waiting(listOf("I'm vegetarian", "x".repeat(201), "I live in SF")))
    }

    @Test
    fun `more than ten at once all wait`() {
        assertEquals((0 until 11).toSet(), MemoryReview.waiting(List(11) { "Fact $it" }))
    }
}
