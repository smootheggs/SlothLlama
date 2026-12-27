package app.localmind.assistant

import app.localmind.assistant.domain.chat.pointsAtAttached
import app.localmind.assistant.domain.chat.shortModelName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.87) A model's short name on a phone, and the prompts that fold to a card. */
class ModelNamesUnitTests {
    @Test fun `family, version and size`() {
        assertEquals("Qwen2.5 3B", shortModelName("Qwen2.5-3B-Instruct"))
        assertEquals("Qwen3.5 4B", shortModelName("Qwen3.5-4B"))
        assertEquals("gemma 4 E4B", shortModelName("gemma-4-E4B-it"))
        assertEquals("gemma 3 4b", shortModelName("gemma-3-4b-it"))
        assertEquals("CantoneseLLMChat v1.0 7B", shortModelName("CantoneseLLMChat-v1.0-preview-7B"))
    }
    @Test fun `without a size, its first words`() {
        assertEquals("Phi 4 mini", shortModelName("Phi-4-mini-instruct"))
        assertEquals("Mistral", shortModelName("Mistral"))
        assertEquals("", shortModelName(""))
    }
    @Test fun `a card's prompt points at the card`() {
        assertTrue(pointsAtAttached("From this card only: in three short numbered lines, what would your desk watch today?"))
        assertTrue(pointsAtAttached("\n  Using the attached document, list the risks"))
        assertFalse(pointsAtAttached("What moved gold today?"))
        assertFalse(pointsAtAttached(""))
    }
}
