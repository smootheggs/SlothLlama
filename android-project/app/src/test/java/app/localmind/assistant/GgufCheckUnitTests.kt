package app.localmind.assistant

import app.localmind.assistant.domain.models.GgufCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 2.64: a GGUF walked end to end before llama.cpp reads it. */
class GgufCheckUnitTests {
    /** A tiny GGUF: metadata, then tensors of [type] and [dims], their data after, aligned to 32. */
    private fun gguf(
        dims: List<Long> = listOf(64), type: Int = 0, tensors: Int = 2, template: String = "{{ messages }}",
        dataBytes: Long? = null, offsetShift: Long = 0, kvTypeOverride: Int? = null, extraArray: Long = 3
    ): ByteArray {
        val b = ByteBuffer.allocate(1 shl 20).order(ByteOrder.LITTLE_ENDIAN)
        fun str(s: String) { val x = s.toByteArray(); b.putLong(x.size.toLong()); b.put(x) }
        b.put("GGUF".toByteArray()); b.putInt(3); b.putLong(tensors.toLong()); b.putLong(3)
        str("general.architecture"); b.putInt(8); str("llama")
        str("tokenizer.chat_template"); b.putInt(kvTypeOverride ?: 8); str(template)
        str("tokenizer.ggml.tokens"); b.putInt(9); b.putInt(8); b.putLong(extraArray); repeat(extraArray.toInt().coerceAtMost(10)) { str("t$it") }
        val elements = dims.reduce { a, c -> a * c }
        val per = when (type) { 0 -> 4L; 8 -> 34L / 32; else -> 4L }
        val tensorBytes = if (type == 8) elements / 32 * 34 else elements * per
        var off = 0L
        repeat(tensors) { i ->
            str("t.$i"); b.putInt(dims.size); dims.forEach { b.putLong(it) }; b.putInt(type); b.putLong(off + if (i == 1) offsetShift else 0)
            off += (tensorBytes + 31) / 32 * 32
        }
        val headerEnd = b.position()
        val dataStart = (headerEnd + 31) / 32 * 32
        val total = dataStart + (dataBytes ?: off)
        val out = ByteArrayOutputStream()
        out.write(b.array(), 0, headerEnd)
        out.write(ByteArray((total - headerEnd).toInt()))
        return out.toByteArray()
    }

    private fun check(bytes: ByteArray) = GgufCheck.check(bytes.inputStream(), bytes.size.toLong())

    @Test
    fun `a sound file passes and gives its template`() {
        val r = check(gguf())
        assertNull(r.problem)
        assertEquals("llama", r.architecture)
        assertEquals("{{ messages }}", r.chatTemplate)
        assertNull(check(gguf(dims = listOf(64, 2), type = 8)).problem)
    }

    @Test
    fun `a file that doesn't add up is refused`() {
        // Tensor data past the end.
        assertTrue(check(gguf(dataBytes = 100)).problem!!.contains("past the end"))
        // Overlapping tensors.
        assertTrue(check(gguf(offsetShift = -32)).problem!!.contains("overlap"))
        // Misaligned data.
        assertTrue(check(gguf(offsetShift = 4)).problem!!.contains("isn't where"))
        // A Q8_0 tensor whose size doesn't fit its blocks.
        assertTrue(check(gguf(dims = listOf(33), type = 8)).problem!!.contains("doesn't fit"))
        // An unknown metadata type, and a vocabulary claiming billions of entries.
        assertTrue(check(gguf(kvTypeOverride = 99)).problem!!.contains("unknown type"))
        assertTrue(check(gguf(extraArray = 50_000_000)).problem!!.contains("too long"))
        // Cut short, and not GGUF at all.
        val good = gguf()
        assertTrue(check(good.copyOf(60)).problem != null)
        assertEquals("not a GGUF file", check(ByteArray(64)).problem)
    }

    /** (2.95.4) A file of one tensor described as [dims] of [type] at [offset], with [data] bytes after the header. */
    private fun oneTensor(dims: List<Long>, type: Int, offset: Long, data: Int = 32): ByteArray {
        val b = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
        b.put("GGUF".toByteArray()); b.putInt(3); b.putLong(1); b.putLong(0)
        val name = "t".toByteArray(); b.putLong(name.size.toLong()); b.put(name)
        b.putInt(dims.size); dims.forEach { b.putLong(it) }; b.putInt(type); b.putLong(offset)
        val headerEnd = b.position()
        val total = (headerEnd + 31) / 32 * 32 + data
        return b.array().copyOf(total)
    }

    @Test
    fun `an offset and a size that add up past Long's end are refused`() {
        // 2^60 floats = 2^62 bytes, at offset 2^62: together 2^63, which wrapped negative and passed.
        val r = check(oneTensor(listOf(1L shl 40, 1L shl 20), type = 0, offset = 1L shl 62))
        assertTrue(r.problem, r.problem!!.contains("past the end"))
        // Each alone past the end too.
        assertTrue(check(oneTensor(listOf(64), type = 0, offset = 1L shl 62)).problem!!.contains("past the end"))
    }

    @Test
    fun `a size too large to work out is refused with a reason`() {
        val r = check(oneTensor(listOf(1L shl 40, 1L shl 40, 1L shl 40), type = 0, offset = 0))
        assertEquals("a size in it is impossibly large", r.problem)
    }

    @Test
    fun `a text longer than the file is refused before it's read`() {
        val b = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN)
        b.put("GGUF".toByteArray()); b.putInt(3); b.putLong(0); b.putLong(1)
        b.putLong(1); b.put('x'.code.toByte()); b.putInt(8); b.putLong(30_000_000)
        val bytes = b.array().copyOf(b.position() + 8)
        val r = check(bytes)
        assertTrue(r.problem, r.problem!!.contains("past the end"))
    }
}
