package app.localmind.assistant

import app.localmind.assistant.domain.bubble.BubbleChoice
import app.localmind.assistant.domain.bubble.BubbleOutcome
import app.localmind.assistant.domain.bubble.BubbleRules
import app.localmind.assistant.domain.bubble.BubbleTab
import app.localmind.assistant.domain.bubble.BubbleTabRules
import app.localmind.assistant.domain.bubble.BubbleTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun aBubbleOpensATutorOrAnOlderChat() {
        assertEquals(BubbleTarget.Tutor("persona-cantonese-partner"), BubbleRules.targetOf(listOf("tutor", "persona-cantonese-partner")))
        assertEquals(BubbleTarget.Chat("abc-123"), BubbleRules.targetOf(listOf("abc-123")))
        assertNull(BubbleRules.targetOf(emptyList()))
        assertNull(BubbleRules.targetOf(listOf("tutor", "..")))
        assertNull(BubbleRules.targetOf(listOf("other", "x")))
        assertNull(BubbleRules.targetOf(listOf("a", "b", "c")))
        assertEquals("tutor:persona-trader", BubbleRules.tutorShortcutIdFor("persona-trader"))
    }

    @Test
    fun slothLlamasOwnBubbleOpensOnANote() {
        assertEquals(BubbleTarget.Toolkit, BubbleRules.targetOf(listOf("sloth", "notes")))
        assertNull(BubbleRules.targetOf(listOf("sloth", "chat")))
        // "notes" alone is still read as a 1.76 chat id, never as the toolkit.
        assertEquals(BubbleTarget.Chat("notes"), BubbleRules.targetOf(listOf("notes")))
        assertEquals(BubbleTab.NOTE, BubbleRules.startTab(BubbleTarget.Toolkit))
        assertEquals(BubbleTab.CHAT, BubbleRules.startTab(BubbleTarget.Tutor("persona-trader")))
        assertEquals(BubbleTab.CHAT, BubbleRules.startTab(BubbleTarget.Chat("abc")))
        // (1.87) Photo is the fifth tab, after the four a bubble already had.
        assertEquals(listOf("Chat", "Note", "Look up", "Write", "Tones", "Photo"), BubbleTab.entries.map { it.label })
    }

    @Test
    fun theAppsShortcutListKeepsEveryBubblesShortcut() {
        assertTrue(BubbleRules.isBubbleShortcut("chat:abc"))
        assertTrue(BubbleRules.isBubbleShortcut("tutor:persona-trader"))
        assertTrue(BubbleRules.isBubbleShortcut(BubbleRules.TOOLKIT_ID))
        assertFalse(BubbleRules.isBubbleShortcut("mandarin"))
        assertFalse(BubbleRules.isBubbleShortcut("flashcards"))
    }

    // (2.20) Choosing the bubble's tabs.

    @Test
    fun theUsualTabsComeBackWhenNothingIsStored() {
        assertEquals(BubbleTabRules.DEFAULT, BubbleTabRules.decode(null))
        assertEquals(BubbleTabRules.DEFAULT, BubbleTabRules.decode(""))
        assertEquals(BubbleTabRules.DEFAULT, BubbleTabRules.decode("NOPE,ALSO_NOPE"))
    }

    @Test
    fun storedTabsReadBackInTheirOrder() {
        val tabs = listOf(BubbleTab.NOTE, BubbleTab.CHAT, BubbleTab.PHOTO)
        assertEquals(tabs, BubbleTabRules.decode(BubbleTabRules.encode(tabs)))
    }

    @Test
    fun chatAlwaysStaysAndThereAreNeverMoreThanFive() {
        assertEquals(listOf(BubbleTab.CHAT, BubbleTab.NOTE), BubbleTabRules.clean(listOf(BubbleTab.NOTE, BubbleTab.NOTE)))
        assertEquals(BubbleTabRules.MAX, BubbleTabRules.clean(BubbleTab.entries + BubbleTab.entries).size)
        val shown = BubbleTabRules.DEFAULT
        assertEquals(shown, BubbleTabRules.hide(shown, BubbleTab.CHAT))
        assertFalse(BubbleTab.PHOTO in BubbleTabRules.hide(shown, BubbleTab.PHOTO))
    }

    @Test
    fun aTabCanBeAddedOnlyWhileThereIsRoom() {
        val four = BubbleTabRules.hide(BubbleTabRules.DEFAULT, BubbleTab.PHOTO)
        assertEquals(listOf(BubbleTab.TONES, BubbleTab.PHOTO), BubbleTabRules.hidden(four))
        assertEquals(four + BubbleTab.TONES, BubbleTabRules.show(four, BubbleTab.TONES))
        assertEquals(BubbleTabRules.DEFAULT, BubbleTabRules.show(BubbleTabRules.DEFAULT, BubbleTab.TONES))
    }

    @Test
    fun movingStopsAtTheEnds() {
        val shown = listOf(BubbleTab.CHAT, BubbleTab.NOTE, BubbleTab.PHOTO)
        assertEquals(listOf(BubbleTab.NOTE, BubbleTab.CHAT, BubbleTab.PHOTO), BubbleTabRules.move(shown, BubbleTab.NOTE, -1))
        assertEquals(shown, BubbleTabRules.move(shown, BubbleTab.CHAT, -1))
        assertEquals(shown, BubbleTabRules.move(shown, BubbleTab.PHOTO, 1))
    }

    @Test
    fun slothLlamasBubbleOpensOnNoteOrYourFirstTab() {
        val noNote = listOf(BubbleTab.PHOTO, BubbleTab.CHAT)
        assertEquals(BubbleTab.PHOTO, BubbleRules.startTab(BubbleTarget.Toolkit, noNote))
        assertEquals(BubbleTab.CHAT, BubbleRules.startTab(BubbleTarget.Tutor("persona-trader"), noNote))
    }

    @Test
    fun aHiddenTabYouOpenedShowsAtTheEndOfTheRow() {
        val shown = BubbleTabRules.DEFAULT
        assertEquals(shown + BubbleTab.TONES, BubbleTabRules.row(shown, BubbleTab.TONES))
        assertEquals(shown, BubbleTabRules.row(shown, BubbleTab.NOTE))
    }

    @Test
    fun writeTakesTonesPlaceByDefault() {
        assertTrue(BubbleTab.WRITE in BubbleTabRules.DEFAULT)
        assertFalse(BubbleTab.TONES in BubbleTabRules.DEFAULT)
        assertEquals(listOf(BubbleTab.TONES), BubbleTabRules.hidden(BubbleTabRules.DEFAULT))
    }
}
