package app.localmind.assistant

import app.localmind.assistant.domain.models.ModelOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (1.67) What a model order may carry to the Lobster, and what names may come back. */
class ModelOrderUnitTests {

    @Test
    fun repoAcceptsOwnerNameAndPastedLinks() {
        assertEquals("unsloth/Qwen3.5-4B-GGUF", ModelOrder.repo(" unsloth/Qwen3.5-4B-GGUF "))
        assertEquals("unsloth/Qwen3.5-4B-GGUF", ModelOrder.repo("https://huggingface.co/unsloth/Qwen3.5-4B-GGUF"))
        assertEquals("unsloth/Qwen3.5-4B-GGUF", ModelOrder.repo("huggingface.co/unsloth/Qwen3.5-4B-GGUF/tree/main"))
    }

    @Test
    fun repoRejectsOtherShapes() {
        listOf("", "qwen", "a/b/c", "../etc", "a/..", "-x/y", "https://evil.example/a/b", "a b/c", "owner/name?x=1")
            .forEach { assertNull(it, ModelOrder.repo(it)) }
    }

    @Test
    fun pathsStayInsideTheRepository() {
        assertEquals("", ModelOrder.path(""))
        assertEquals("Q4_K_M/model-Q4_K_M.gguf", ModelOrder.path("Q4_K_M/model-Q4_K_M.gguf"))
        listOf("../model.gguf", "a/../b.gguf", "./b.gguf", "/abs.gguf", "model.bin", "m.gguf?download=1", "a\\b.gguf", "big-00001-of-00003.gguf")
            .forEach { assertNull(it, ModelOrder.path(it)) }
    }

    @Test
    fun orderTextJoinsTheParts() {
        assertEquals("o/r", ModelOrder.text("o/r", "", ""))
        assertEquals("o/r m.gguf", ModelOrder.text("o/r", "m.gguf", " "))
        assertEquals("o/r m.gguf mmproj-F16.gguf", ModelOrder.text("o/r", "m.gguf", "mmproj-F16.gguf"))
        assertNull("a vision file needs its model", ModelOrder.text("o/r", "", "mmproj-F16.gguf"))
        assertNull(ModelOrder.text("o/r", "m.gguf", "../x.gguf"))
    }

    @Test
    fun namesAndHashesFromACatch() {
        assertTrue(ModelOrder.safeName("Qwen3.5-4B-Q4_K_M.gguf"))
        listOf("a/b.gguf", "..gguf", "x..y.gguf", "model.bin", "", "a b.gguf").forEach { assertFalse(it, ModelOrder.safeName(it)) }
        assertTrue(ModelOrder.isSha256("a".repeat(64)))
        assertFalse(ModelOrder.isSha256("A".repeat(64)))
        assertFalse(ModelOrder.isSha256("a".repeat(63)))
    }
}
