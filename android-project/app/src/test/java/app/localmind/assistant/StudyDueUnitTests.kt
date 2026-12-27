package app.localmind.assistant

import app.localmind.assistant.data.study.Flashcard
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.domain.study.Study
import app.localmind.assistant.domain.study.StudySettings
import app.localmind.assistant.domain.study.StudyState
import org.junit.Assert.assertEquals
import org.junit.Test

/** (2.82) One meaning of "due" everywhere: today's queue, not every card past its date. */
class StudyDueUnitTests {
    private val now = 1_800_000_000_000L
    private val today = "2027-01-15"

    private fun card(id: String, language: StudyLanguage, reviewed: Boolean) = Flashcard(
        id = id, language = language, term = "t$id", pronunciation = "", meaning = "m$id", example = "",
        ease = 2.5f, intervalDays = if (reviewed) 3 else 0, dueAt = now - 60_000L, memory = if (reviewed) "x" else ""
    )

    private val french = StudyLanguage.entries.first()
    private val other = StudyLanguage.entries.last()
    // 30 new cards and 3 reviews due: every one is past its date.
    private val cards = (1..30).map { card("n$it", french, reviewed = false) } + (1..3).map { card("r$it", french, reviewed = true) }
    private val wordOnly = StudyState(settings = StudySettings(askWith = "WORD"))

    @Test fun `new cards count only up to the day's limit`() {
        assertEquals(33, cards.count { it.isDue(now) })
        assertEquals(23, Study.dueToday(cards, wordOnly, now, today).items.size)
    }

    @Test fun `new cards already shown today come off the limit`() {
        val shown = wordOnly.copy(newDay = today, newCount = 18)
        assertEquals(5, Study.dueToday(cards, shown, now, today).items.size)
    }

    @Test fun `a tutor counts its own language only`() {
        val mixed = cards + card("x1", other, reviewed = true)
        assertEquals(1, Study.dueToday(mixed, wordOnly, now, today, other.code).items.size)
        assertEquals(24, Study.dueToday(mixed, wordOnly, now, today).items.size)
    }

    @Test fun `it is the plan Flashcards shows`() {
        assertEquals(Study.plan(cards, wordOnly, now, today).items, Study.dueToday(cards, wordOnly, now, today).items)
    }
}
