package app.localmind.assistant

import app.localmind.assistant.domain.bubble.BubbleChoice
import app.localmind.assistant.domain.bubble.BubbleOutcome
import app.localmind.assistant.domain.bubble.BubbleRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** (1.76) Chat bubbles: when a chat floats, and which ids a bubble will open. */
class BubbleUnitTests {

    @Test
    fun floatsAtOnceWhenEveryChatMayBubble() {
        assertEquals(BubbleOutcome.FLOATING, BubbleRules.outcomeFor(BubbleChoice.ALL, chosenBefore = false))
    }

    @Test
    fun withSelectedChatsItWaitsInTheShadeUnlessChosenBefore() {
        assertEquals(BubbleOutcome.IN_SHADE, BubbleRules.outcomeFor(BubbleChoice.SELECTED, chosenBefore = false))
        assertEquals(BubbleOutcome.FLOATING, BubbleRules.outcomeFor(BubbleChoice.SELECTED, chosenBefore = true))
    }

    @Test
    fun bubblesSwitchedOffWinOverAnEarlierChoice() {
        assertEquals(BubbleOutcome.BUBBLES_OFF, BubbleRules.outcomeFor(BubbleChoice.NONE, chosenBefore = true))
    }

    @Test
    fun onlyChatShapedIdsAreAccepted() {
        val id = "3f2a9c1e-7b4d-4e8a-9c0f-1a2b3c4d5e6f"
        assertEquals(id, BubbleRules.validId(id))
        assertNull(BubbleRules.validId(null))
        assertNull(BubbleRules.validId(""))
        assertNull(BubbleRules.validId("../databases/localmind.db"))
        assertNull(BubbleRules.validId("a b"))
        assertNull(BubbleRules.validId("x".repeat(65)))
    }

    @Test
    fun shortcutsAreNamedForTheirChat() {
        assertEquals("chat:abc", BubbleRules.shortcutIdFor("abc"))
        assertEquals(true, BubbleRules.shortcutIdFor("abc").startsWith(BubbleRules.SHORTCUT_PREFIX))
    }
}
