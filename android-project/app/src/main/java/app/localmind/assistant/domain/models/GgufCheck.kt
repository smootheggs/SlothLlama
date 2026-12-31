package app.localmind.assistant.domain.models

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream

/**
 * (2.64) A GGUF file walked end to end before llama.cpp's native parser sees it: the header, every
 * metadata entry and every tensor's description, with caps on each count and length, and each
 * tensor's data inside the file. Malformed headers have been a crash and memory-safety surface
 * in GGUF readers, so a file that doesn't add up is refused here, in plain Kotlin, first.
 *
 * Sizes are checked exactly for the tensor types whose layout is fixed and well known (F32,
 * F16, BF16, the classic and K quants, the IQ quants, MXFP4); for any other type the data must
 * still start inside the file and in order. It also reads the chat template the file carries,
 * so a changed file whose template changed can say so.
 *
 * (2.95.4) Nothing is read or set aside past the file's end: each text and skip is measured
 * against what's left before it's read (a 32 MB text in a small file was allocated first), and
 * every bound is compared without adding two large numbers (an offset and a size near 2^62 each
 * could add up past Long's end, wrap negative and pass as inside the file).
 */
object GgufCheck {
    const val MAX_TENSORS = 100_000L
    const val MAX_KV = 10_000L
    /** Some files carry a whole tokenizer.json as one text (several MB): generous, not unbounded. */
    const val MAX_STRING = 32L shl 20
    /** A chat template longer than this isn't read (it's still skipped and checked). */
    const val MAX_TEMPLATE = 1L shl 20
    const val MAX_KEY = 1L shl 16
    /** Vocabularies run to ~260k tokens and merges to ~500k: ten times that is the cap. */
    const val MAX_ARRAY = 8_000_000L
    private const val MAX_NESTING = 2
    const val MAX_DIMS = 4

    /** What a walk found: a reason it's refused (null if not), its architecture and chat template. */
    data class Result(val problem: String?, val architecture: String? = null, val chatTemplate: String? = null, val tensors: Long = 0)

    /** ggml types: (elements per block, bytes per block). Only fixed, well-known layouts. */
    private val BLOCKS: Map<Int, Pair<Int, Int>> = mapOf(
        0 to (1 to 4), 1 to (1 to 2), 30 to (1 to 2), 28 to (1 to 8), 24 to (1 to 1), 25 to (1 to 2), 26 to (1 to 4), 27 to (1 to 8),
        2 to (32 to 18), 3 to (32 to 20), 6 to (32 to 22), 7 to (32 to 24), 8 to (32 to 34), 9 to (32 to 36),
        10 to (256 to 84), 11 to (256 to 110), 12 to (256 to 144), 13 to (256 to 176), 14 to (256 to 210), 15 to (256 to 292),
        16 to (256 to 66), 17 to (256 to 74), 18 to (256 to 98), 19 to (256 to 50), 20 to (32 to 18), 21 to (256 to 110),
        22 to (256 to 82), 23 to (256 to 136), 29 to (256 to 56), 39 to (32 to 17)
    )

    /** Any ggml type id llama.cpp has used; ids outside this are refused. */
    private const val MAX_TYPE = 64

    fun check(file: File): Result = runCatching {
        file.inputStream().use { check(it, file.length()) }
    }.getOrElse { Result("couldn't read the file (${it.message?.take(80)})") }

    fun check(input: InputStream, fileSize: Long): Result {
        val r = Reader(DataInputStream(BufferedInputStream(input, 1 shl 16)), fileSize)
        return try {
            walk(r, fileSize)
        } catch (e: EOFException) {
            Result("the file ends in the middle of its header")
        } catch (e: Bad) {
            Result(e.message)
        } catch (e: ArithmeticException) {
            // A size too large to work out (Math.multiplyExact): refused, with a reason.
            Result("a size in it is impossibly large")
        }
    }

    private class Bad(message: String) : Exception(message)

    private fun walk(r: Reader, fileSize: Long): Result {
        if (fileSize < 24) return Result("file is too small to be a GGUF model")
        val magic = String(r.bytes(4), Charsets.US_ASCII)
        if (magic != "GGUF") return Result("not a GGUF file")
        val version = r.u32()
        if (version !in 2L..3L) return Result("unsupported GGUF version $version")
        val tensors = r.u64()
        val kvs = r.u64()
        if (tensors < 0 || tensors > MAX_TENSORS) return Result("implausible tensor count ($tensors)")
        if (kvs < 0 || kvs > MAX_KV) return Result("implausible metadata count ($kvs)")
        var alignment = 32L
        var architecture: String? = null
        var template: String? = null
        repeat(kvs.toInt()) {
            val key = r.string(MAX_KEY)
            val type = r.u32().toInt()
            when (key) {
                "general.alignment" -> alignment = (r.scalar(type) as? Long) ?: throw Bad("general.alignment isn't a number")
                "general.architecture" -> architecture = (r.value(type) as? String)?.take(64)
                "tokenizer.chat_template" -> template = (r.value(type) as? String)?.takeIf { it.length <= MAX_TEMPLATE }
                else -> r.skipValue(type)
            }
            if (r.read > fileSize) throw Bad("its metadata runs past the end of the file")
        }
        if (alignment <= 0 || alignment > 1 shl 16 || alignment and (alignment - 1) != 0L) return Result("implausible alignment ($alignment)")
        data class T(val offset: Long, val bytes: Long?)
        val list = ArrayList<T>(tensors.toInt())
        repeat(tensors.toInt()) {
            r.string(MAX_KEY)
            val dims = r.u32()
            if (dims < 1 || dims > MAX_DIMS) throw Bad("a tensor has $dims dimensions")
            var elements = 1L
            repeat(dims.toInt()) {
                val d = r.u64()
                if (d <= 0 || d > (1L shl 40)) throw Bad("a tensor has an impossible size")
                elements = Math.multiplyExact(elements, d)
            }
            val type = r.u32().toInt()
            if (type < 0 || type > MAX_TYPE) throw Bad("a tensor has an unknown type ($type)")
            val offset = r.u64()
            if (offset < 0 || offset % alignment != 0L) throw Bad("a tensor's data isn't where GGUF puts it")
            val bytes = BLOCKS[type]?.let { (per, size) ->
                if (elements % per != 0L) throw Bad("a tensor's size doesn't fit its type")
                Math.multiplyExact(elements / per, size.toLong())
            }
            list += T(offset, bytes)
            if (r.read > fileSize) throw Bad("its tensor list runs past the end of the file")
        }
        val dataStart = (r.read + alignment - 1) / alignment * alignment
        val room = fileSize - dataStart
        if (room < 0) throw Bad("the file ends before its tensor data")
        var end = 0L
        for (t in list.sortedBy { it.offset }) {
            if (t.offset < end) throw Bad("two tensors' data overlap")
            val bytes = t.bytes ?: 1L
            // offset + bytes > room, without the sum (both are at least 0 and room fits): it can't wrap.
            if (t.offset > room || bytes > room - t.offset) throw Bad("a tensor's data runs past the end of the file")
            end = t.offset + (t.bytes ?: 0L)
        }
        return Result(null, architecture, template, tensors)
    }

    /** Reads little-endian values, counting how far it has read, and never past [size]. */
    private class Reader(private val input: DataInputStream, private val size: Long) {
        var read = 0L
        private val word = ByteArray(8)

        /** True when [n] more bytes would go past the file's end. */
        private fun past(n: Long) = n < 0 || n > size - read

        fun bytes(n: Int): ByteArray {
            if (past(n.toLong())) throw Bad("its metadata runs past the end of the file")
            return ByteArray(n).also { input.readFully(it); read += n }
        }
        fun u8(): Int { val b = input.readUnsignedByte(); read += 1; return b }
        fun u16(): Long { input.readFully(word, 0, 2); read += 2; return ((word[0].toLong() and 0xFF) or ((word[1].toLong() and 0xFF) shl 8)) }
        fun u32(): Long { input.readFully(word, 0, 4); read += 4; return le(4) }
        fun u64(): Long { input.readFully(word, 0, 8); read += 8; return le(8) }
        private fun le(n: Int): Long { var v = 0L; for (i in n - 1 downTo 0) v = (v shl 8) or (word[i].toLong() and 0xFF); return v }

        fun string(max: Long): String {
            val len = u64()
            if (len < 0 || len > max) throw Bad("a text in its metadata is too long ($len bytes)")
            return String(bytes(len.toInt()), Charsets.UTF_8)
        }

        fun skip(n: Long) {
            if (past(n)) throw Bad("its metadata runs past the end of the file")
            var left = n
            while (left > 0) {
                val s = input.skip(left)
                if (s > 0) left -= s else { if (input.read() < 0) throw EOFException(); left-- }
            }
            read += n
        }

        /** A number or bool value, for the few keys read. */
        fun scalar(type: Int): Any? = when (type) {
            0, 1 -> u8().toLong()
            2, 3 -> u16()
            4, 5 -> u32()
            10, 11 -> u64()
            6 -> { u32(); null }
            12 -> { u64(); null }
            7 -> u8() != 0
            else -> { skipValue(type); null }
        }

        fun value(type: Int): Any? = if (type == 8) string(MAX_STRING) else scalar(type)

        fun skipValue(type: Int, depth: Int = 0) {
            when (type) {
                0, 1, 7 -> skip(1)
                2, 3 -> skip(2)
                4, 5, 6 -> skip(4)
                10, 11, 12 -> skip(8)
                8 -> { val len = u64(); if (len < 0 || len > MAX_STRING) throw Bad("a text in its metadata is too long ($len bytes)"); skip(len) }
                9 -> {
                    val inner = u32().toInt()
                    val count = u64()
                    if (count < 0 || count > MAX_ARRAY) throw Bad("a list in its metadata is too long ($count)")
                    if (inner == 9 && depth >= MAX_NESTING) throw Bad("a list in its metadata is nested too deep")
                    val fixed = when (inner) { 0, 1, 7 -> 1L; 2, 3 -> 2L; 4, 5, 6 -> 4L; 10, 11, 12 -> 8L; else -> -1L }
                    if (fixed > 0) skip(Math.multiplyExact(fixed, count))
                    else if (inner == 8 || inner == 9) { var i = 0L; while (i < count) { skipValue(inner, depth + 1); i++ } }
                    else throw Bad("a list in its metadata has an unknown type ($inner)")
                }
                else -> throw Bad("its metadata has an unknown type ($type)")
            }
        }
    }
}
