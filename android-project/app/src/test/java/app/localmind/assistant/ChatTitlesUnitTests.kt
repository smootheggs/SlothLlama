package app.localmind.assistant

import app.localmind.assistant.domain.chat.titleFor
import org.junit.Assert.assertEquals
import org.junit.Test

/** (2.86) A chat's first title: the words, or the attachment when the words only point at it. */
class ChatTitlesUnitTests {
    @Test fun `a card prompt takes the card's name`() = assertEquals(
        "Desk card · Extra edition",
        titleFor("From this card only: in three short numbered lines, what would your desk watch today?", "Desk card · Extra edition")
    )
    @Test fun `using the attached document`() = assertEquals("Q3 report.pdf", titleFor("Using the attached document, list the risks", "Q3 report.pdf"))
    @Test fun `plain words keep their own title`() = assertEquals("What's the gold price story?", titleFor("What's the gold price story?", "Desk card"))
    @Test fun `no attachment keeps the words`() = assertEquals("From this card only: hi", titleFor("From this card only: hi", null))
    @Test fun `only an attachment`() = assertEquals("notes.txt", titleFor("", "notes.txt"))
    @Test fun `nothing at all`() = assertEquals("New Chat", titleFor("  ", null))
}
