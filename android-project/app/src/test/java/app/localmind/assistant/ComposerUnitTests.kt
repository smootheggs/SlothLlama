package app.localmind.assistant

import app.localmind.assistant.domain.chat.ContextMeter
import app.localmind.assistant.domain.chat.ReplyLength
import app.localmind.assistant.domain.chat.ReplyLengthRules
import app.localmind.assistant.domain.chat.SavedPrompt
import app.localmind.assistant.domain.chat.SlashPrompts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.24) The composer: saved prompts, reply length and the context meter. */
class ComposerUnitTests {

    private val prompts = listOf(
        SavedPrompt("summarize", "Summarize this.", "Five lines"),
        SavedPrompt("simply", "Explain simply."),
        SavedPrompt("resume", "Tidy my résumé.")
    )

    @Test
    fun suggestionsShowWhileANameIsTyped() {
        // Names starting with what's typed come first, then names containing it.
        assertEquals(listOf("summarize", "resume"), SlashPrompts.suggestions("/su", prompts).map { it.name })
        assertEquals(listOf("simply"), SlashPrompts.suggestions("/si", prompts).map { it.name })
        assertEquals(listOf("summarize", "simply", "resume"), SlashPrompts.suggestions("/", prompts).map { it.name })
        // "um" starts nothing but is inside "summarize" and "resume".
        assertEquals(listOf("summarize", "resume"), SlashPrompts.suggestions("/um", prompts).map { it.name })
        assertTrue(SlashPrompts.suggestions("/su more", prompts).isEmpty())
        assertTrue(SlashPrompts.suggestions("su", prompts).isEmpty())
    }

    @Test
    fun aKnownNameBecomesItsTextWithYourWordsBelow() {
        assertEquals("Summarize this.\n\nThe article text", SlashPrompts.expand("/summarize The article text", prompts))
        assertEquals("Summarize this.", SlashPrompts.expand("/summarize", prompts))
        assertEquals("Summarize this.\n\nline one\nline two", SlashPrompts.expand("/SUMMARIZE\nline one\nline two", prompts))
        assertEquals("/nope hello", SlashPrompts.expand("/nope hello", prompts))
        assertEquals("1/2 a cup", SlashPrompts.expand("1/2 a cup", prompts))
        assertNull(SlashPrompts.leading("/sum", prompts))
    }

    @Test
    fun namesAreCleanedOrRefused() {
        assertEquals("sum-up", SlashPrompts.cleanName(" /Sum Up! "))
        assertEquals("a", SlashPrompts.cleanName("a"))
        assertNull(SlashPrompts.cleanName("!!!"))
        assertNull(SlashPrompts.cleanName("中文"))
        assertEquals(SlashPrompts.MAX_NAME, SlashPrompts.cleanName("x".repeat(100))!!.length)
    }

    @Test
    fun aListKeepsTheFirstOfEachNameAndDropsEmptyOnes() {
        val list = listOf(SavedPrompt("a", "one"), SavedPrompt("A", "two"), SavedPrompt("b", "  "), SavedPrompt("c", "x".repeat(5000)))
        val clean = SlashPrompts.clean(list)
        assertEquals(listOf("a", "c"), clean.map { it.name })
        assertEquals("one", clean[0].text)
        assertEquals(SlashPrompts.MAX_TEXT, clean[1].text.length)
        assertEquals(SlashPrompts.MAX_PROMPTS, SlashPrompts.clean((0 until 80).map { SavedPrompt("p$it", "t") }).size)
    }

    @Test
    fun theUsualPromptsAreAlreadyClean() {
        assertEquals(SlashPrompts.DEFAULTS, SlashPrompts.clean(SlashPrompts.DEFAULTS))
    }

    @Test
    fun replyLengthTellsTheModelAndSetsTheLimit() {
        assertNull(ReplyLengthRules.instruction(ReplyLength.NORMAL))
        assertTrue(ReplyLengthRules.instruction(ReplyLength.SHORT)!!.contains("short"))
        assertEquals(400, ReplyLengthRules.maxTokens(ReplyLength.SHORT, 1024, 8192))
        assertEquals(1024, ReplyLengthRules.maxTokens(ReplyLength.NORMAL, 1024, 8192))
        assertEquals(2048, ReplyLengthRules.maxTokens(ReplyLength.DETAILED, 1024, 8192))
        // A small context keeps Detailed within a quarter of it (but never below the persona's own).
        assertEquals(1024, ReplyLengthRules.maxTokens(ReplyLength.DETAILED, 1024, 2048))
        assertEquals(ReplyLength.NORMAL, ReplyLength.of("huge"))
    }

    @Test
    fun theMeterReadsShortAndWarnsAsItFills() {
        assertEquals("2.3K of 6K", ContextMeter(2340, 6000).label)
        assertEquals("950 of 16K", ContextMeter(950, 16384).label)
        assertEquals(ContextMeter.Level.ROOMY, ContextMeter(1000, 6000).level)
        assertEquals(ContextMeter.Level.FILLING, ContextMeter(4600, 6000).level)
        assertEquals(ContextMeter.Level.FULL, ContextMeter(5900, 6000).level)
        assertEquals(0f, ContextMeter(10, 0).fraction)
        assertEquals(1f, ContextMeter(9000, 6000).fraction)
    }
}
