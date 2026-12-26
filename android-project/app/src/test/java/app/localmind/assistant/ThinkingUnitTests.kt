package app.localmind.assistant

import app.localmind.assistant.data.inference.ReplyFilter
import org.junit.Assert.assertEquals
import org.junit.Test

/** 2.34: Gemma 4's thought channel is hidden like <think> blocks, piece by piece too. */
class ThinkingUnitTests {

    private fun streamed(vararg pieces: String): String {
        val f = ReplyFilter()
        val shown = StringBuilder()
        for (p in pieces) shown.append(f.push(p))
        shown.append(f.finish().first)
        return shown.toString()
    }

    @Test
    fun `the thought channel is hidden as it streams`() {
        assertEquals(
            "Water is H₂O.",
            streamed("<|channel>", "thought\n", "The user asks about water.", "<channel|>", "Water is H₂O.")
        )
    }

    @Test
    fun `a half-written channel token is held back, not shown`() {
        val f = ReplyFilter()
        assertEquals("Hi ", f.push("Hi <|chan"))
        assertEquals("there.", f.push("nel>thought\nhmm<channel|>there."))
    }

    @Test
    fun `while it is still thinking nothing shows`() {
        assertEquals("", ReplyFilter.visibleText("<|channel>thought\nStill working it out"))
    }

    @Test
    fun `an empty ghost channel and a stray closing token go, the answer stays`() {
        assertEquals("Hola, ¿qué tal?", ReplyFilter.visibleText("Hola, ¿qué tal?<|channel>thought\n<channel|>"))
        assertEquals("Hola, ¿qué tal?", ReplyFilter.visibleText("Hola, ¿qué tal?<channel|>"))
        assertEquals("Answer", ReplyFilter.visibleText("<|channel>thought\n<channel|>Answer"))
    }

    @Test
    fun `think blocks still behave as before`() {
        assertEquals("4", ReplyFilter.visibleText("<think>2+2</think>4"))
        assertEquals("4", ReplyFilter.visibleText("2+2</think>4"))
        // A tool call inside the channel isn't seen either.
        assertEquals("", ReplyFilter.withoutThinking("<|channel>thought\n<tool>{}</tool>"))
    }
}
