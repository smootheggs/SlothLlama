package app.localmind.assistant

import app.localmind.assistant.domain.chat.Pastes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 2.40: a long paste is noticed, and can be taken out of the box as outside text. */
class PasteUnitTests {
    private val page = "Gold rallied on Tuesday as the dollar slipped. ".repeat(6)

    @Test
    fun `a long paste is what was put in, wherever it went`() {
        assertEquals(page, Pastes.inserted("", page))
        assertEquals(page, Pastes.inserted("Summarise this: ", "Summarise this: $page"))
        assertEquals(page, Pastes.inserted("Read  please", "Read $page please"))
    }

    @Test
    fun `typing, deleting and short pastes aren't`() {
        assertNull(Pastes.inserted("Hello", "Hello!"))
        assertNull(Pastes.inserted(page, ""))
        assertNull(Pastes.inserted("", "A short quote from a page."))
        assertNull(Pastes.inserted("", " ".repeat(300)))
    }

    @Test
    fun `taking it out leaves your own words`() {
        assertEquals("Summarise this:", Pastes.without("Summarise this: $page", page))
        assertEquals("Read please", Pastes.without("Read $page please", page))
        assertNull(Pastes.without("It was edited away", page))
    }
}
