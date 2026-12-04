package app.localmind.assistant

import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.OneExpress
import app.localmind.assistant.domain.edition.PressFile
import app.localmind.assistant.domain.edition.PressPaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.96: one Express on every device. */
class OneExpressUnitTests {

    private val phone = "0123456789abcdef"
    private val tablet = "fedcba9876543210"

    @Test
    fun `the press prints, the others stay quiet, and no press means each its own`() {
        val s = EditionSetup(press = phone)
        assertTrue(OneExpress.pressing(s, phone))
        assertFalse(OneExpress.quiet(s, phone))
        assertTrue(OneExpress.quiet(s, tablet))
        assertFalse(OneExpress.pressing(s, tablet))
        assertFalse(OneExpress.quiet(EditionSetup(), tablet))
        val text = Editions.planOrder(s, now = false, at = 1, quiet = true)!!
        assertTrue("\"quiet\":true" in text)
        assertFalse("\"quiet\"" in Editions.planOrder(s, now = false, at = 1)!!)
        assertFalse("\"press\"" in text)
    }

    @Test
    fun `settings travel without what's this device's own`() {
        val mine = EditionSetup(sentAt = 50, acceptedAt = 60, changedAt = 40, tapPage = listOf("bbc"), length = "quick")
        val theirs = EditionSetup(changedAt = 100, length = "long", press = phone, sentAt = 999, tapPage = listOf("ft"))
        val travels = OneExpress.parseSetup(OneExpress.encodeSetup(theirs))!!
        assertEquals(0, travels.sentAt)
        assertTrue(travels.tapPage.isEmpty())
        assertEquals("long", travels.length)
        val here = OneExpress.applyShared(mine, travels)
        assertEquals("long", here.length)
        assertEquals(phone, here.press)
        assertEquals(listOf("bbc"), here.tapPage)
        assertEquals(60, here.acceptedAt)
        // Different from what this Lobster was sent: it counts as not sent, so it goes.
        assertTrue(here.unsent)
        assertEquals(50, here.sentAt)
        // Sent here after the other device's change: still sent again, as it differs.
        val later = OneExpress.applyShared(mine.copy(sentAt = 500), travels)
        assertTrue(later.unsent)
        // The same settings coming back change nothing.
        val same = OneExpress.applyShared(here.copy(sentAt = 500), OneExpress.parseSetup(OneExpress.encodeSetup(here))!!)
        assertFalse(same.unsent)
    }

    @Test
    fun `read marks and desk notes have ids two devices agree on`() {
        val a = OneExpress.readId("e-123", "https://example.org/story")
        assertEquals(a, OneExpress.readId("e-123", "https://example.org/story"))
        assertNotEquals(a, OneExpress.readId("e-124", "https://example.org/story"))
        assertTrue(a.startsWith("r:e-123:"))
        assertEquals("r:e123:", OneExpress.readId("e/1<2>3", "x").substring(0, 7))
        assertTrue(OneExpress.deskId("e-1", "persona-trader").startsWith("d:e-1:"))
    }

    @Test
    fun `the press sends its newest papers within bounds`() {
        val big = "x".repeat(5 * 1024 * 1024)
        val papers = listOf(
            PressPaper("p1", 1, "{}"), PressPaper("p2", 2, big), PressPaper("p3", 3, big),
            PressPaper("p4", 4, "{}"), PressPaper("p5", 5, "{}"), PressPaper("huge", 6, "x".repeat(7 * 1024 * 1024))
        )
        val f = OneExpress.pressFile(phone, papers)
        assertEquals(listOf("p5", "p4", "p3", "p2"), f.papers.map { it.id })
        val text = OneExpress.encodePress(PressFile(device = phone, papers = listOf(PressPaper("p1", 1, "{\"format\":\"slothexpress-edition\"}"))))
        assertTrue(text.startsWith("{\"format\":\"slothexpress-press\",\"v\":1,"))
        val back = OneExpress.parsePress(text, phone)!!
        assertEquals("p1", back.papers.single().id)
        // Another device's file under this one's name, or a paper with an odd id, isn't taken.
        assertNull(OneExpress.parsePress(text, tablet))
        val odd = OneExpress.encodePress(PressFile(device = phone, papers = listOf(PressPaper("../x", 1, "{}"))))
        assertTrue(OneExpress.parsePress(odd, phone)!!.papers.isEmpty())
        assertNull(OneExpress.parsePress("{\"format\":\"slothexpress-plan\",\"v\":1,\"device\":\"$phone\"}", phone))
    }
}
