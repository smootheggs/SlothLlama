package app.localmind.assistant

import app.localmind.assistant.domain.inference.VulkanStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.48: a Vulkan result counts only on the setup, driver and model file it was measured on. */
class VulkanStampUnitTests {

    private val libs = listOf(Triple("lib/arm64-v8a/libllama.so", 11L, 100L), Triple("lib/arm64-v8a/libsloth-vk.so", 22L, 200L))
    private val setup = VulkanStamp.setup("build/1", libs)
    private fun line(file: String, driver: String = "5143:43050a01:80000000:403000", model: String = "m1", s: String = setup) =
        VulkanStamp.Result(file, s, driver, model).line()

    @Test
    fun `the setup stamp follows the build and each library's bytes, not their order`() {
        assertEquals(setup, VulkanStamp.setup("build/1", libs.reversed()))
        assertNotEquals(setup, VulkanStamp.setup("build/2", libs))
        // Same size, different code: the CRC tells them apart.
        assertNotEquals(setup, VulkanStamp.setup("build/1", listOf(Triple("lib/arm64-v8a/libllama.so", 12L, 100L), libs[1])))
    }

    @Test
    fun `only llama_cpp's own libraries count`() {
        assertTrue(VulkanStamp.isNativeLib("libggml-base.so"))
        assertTrue(VulkanStamp.isNativeLib("libllama-jni.so"))
        assertTrue(VulkanStamp.isNativeLib("libsloth-vk.so"))
        assertTrue(!VulkanStamp.isNativeLib("libkiwix.so"))
        assertTrue(!VulkanStamp.isNativeLib("libllama.so.txt"))
    }

    @Test
    fun `the model stamp follows the length and both ends`() {
        val head = ByteArray(16) { 1 }
        val tail = ByteArray(16) { 2 }
        val base = VulkanStamp.model(1000, head, tail)
        assertEquals(base, VulkanStamp.model(1000, head.copyOf(), tail.copyOf()))
        assertNotEquals(base, VulkanStamp.model(1001, head, tail))
        assertNotEquals(base, VulkanStamp.model(1000, head, ByteArray(16) { 3 }))
        // The head and tail can't trade places unnoticed.
        assertNotEquals(base, VulkanStamp.model(1000, tail, head))
    }

    @Test
    fun `before the driver is known, a result counts on its setup alone`() {
        val lines = setOf(line("a.gguf"), line("b.gguf", s = "old"))
        assertEquals(setOf("a.gguf"), VulkanStamp.current(lines, setup, null, emptySet()))
        assertEquals(setOf("b.gguf"), VulkanStamp.stale(lines, setup, null, emptySet()))
    }

    @Test
    fun `a new driver, or a file that changed, makes the result stale`() {
        val lines = setOf(line("a.gguf"), line("b.gguf", driver = "5143:43050a01:7fffffff:403000"))
        val driver = "5143:43050a01:80000000:403000"
        assertEquals(setOf("a.gguf"), VulkanStamp.current(lines, setup, driver, emptySet()))
        assertEquals(setOf("b.gguf"), VulkanStamp.stale(lines, setup, driver, emptySet()))
        assertEquals(emptySet<String>(), VulkanStamp.current(lines, setup, driver, setOf("a.gguf")))
        assertEquals(setOf("a.gguf", "b.gguf"), VulkanStamp.stale(lines, setup, driver, setOf("a.gguf")))
    }

    @Test
    fun `results in 2_42's shape, or unreadable, never count`() {
        val lines = setOf("a.gguf\tabc", "b.gguf\t\t\t", line("c.gguf"))
        assertEquals(setOf("c.gguf"), VulkanStamp.current(lines, setup, null, emptySet()))
        assertEquals(setOf("a.gguf", "b.gguf"), VulkanStamp.stale(lines, setup, null, emptySet()))
        assertNull(VulkanStamp.modelStampOf(lines, "a.gguf"))
        assertEquals("m1", VulkanStamp.modelStampOf(lines, "c.gguf"))
    }

    @Test
    fun `a line round-trips`() {
        val r = VulkanStamp.Result("a.gguf", "s", "d", "m")
        assertEquals(r, VulkanStamp.parse(r.line()))
    }
}
