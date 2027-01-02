package app.localmind.assistant.domain.words

import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.text.Normalizer
import java.util.zip.Inflater
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int

/**
 * (3.0.6) One language's words, as scripts/build_words.py writes them (the form is described there): tables of
 * sorted lines in compressed blocks. It's read where it lies inside the APK, a block at a time, so the tablet
 * never holds a second copy. The file comes with the app, but it's still read as if it could be wrong: every
 * size is checked before anything is taken on trust.
 */
class WordsFile(private val bytes: Bytes) : Closeable {
    /** Somewhere to read from: [read] fills [into] from [at], and says how much it got. */
    interface Bytes : Closeable {
        val size: Long
        fun read(into: ByteBuffer, at: Long): Int
    }

    @Serializable
    private data class Head(val lang: String, val tables: Map<String, Table>)

    /** Blocks are [first key, bytes, bytes unpacked]. */
    @Serializable
    private data class Table(val at: Long, val blocks: List<JsonArray>)

    private class Index(val keys: Array<ByteArray>, val at: LongArray, val packed: IntArray, val raw: IntArray)

    val lang: String
    private val tables: Map<String, Index>

    /** The blocks used last, unpacked: a word's own few are asked for again and again. */
    private val recent = object : LinkedHashMap<Pair<String, Int>, ByteArray>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Pair<String, Int>, ByteArray>) = size > KEPT
    }

    init {
        val start = get(0, 12)
        if (String(start, 0, 8, Charsets.US_ASCII) != MAGIC) throw IOException("Not a words file")
        val n = ByteBuffer.wrap(start, 8, 4).int
        if (n !in 1..MAX_HEAD) throw IOException("A words file's start is $n bytes")
        val head = JSON.decodeFromString(Head.serializer(), String(unpack(get(12, n), MAX_HEAD_RAW, exact = false), Charsets.UTF_8))
        val body = 12L + n
        lang = head.lang
        tables = head.tables.mapValues { (name, t) ->
            val count = t.blocks.size
            val at = LongArray(count); val packed = IntArray(count); val raw = IntArray(count)
            var next = body + t.at
            if (t.at < 0) throw IOException("Table $name starts before the file")
            val keys = Array(count) { i ->
                val b = t.blocks[i]
                at[i] = next
                packed[i] = (b[1] as JsonPrimitive).int
                raw[i] = (b[2] as JsonPrimitive).int
                if (packed[i] !in 1..MAX_BLOCK || raw[i] !in 1..MAX_BLOCK) throw IOException("A block of $name is ${raw[i]} bytes")
                next += packed[i]
                (b[0] as JsonPrimitive).content.toByteArray()
            }
            if (next > bytes.size) throw IOException("Table $name runs past the file's end")
            Index(keys, at, packed, raw)
        }
    }

    fun has(table: String) = table in tables

    /** Every value [key] has in [table], in the file's order. */
    fun get(table: String, key: String): List<String> {
        val out = ArrayList<String>()
        scan(table, key.toByteArray()) { k, v -> if (compare(k, key.toByteArray()) != 0) false else { out += v(); true } }
        return out
    }

    /** The lines whose key starts with [prefix], in order, until [each] says stop. */
    fun startingWith(table: String, prefix: String, each: (key: String, value: () -> String) -> Boolean) {
        val p = prefix.toByteArray()
        if (p.isEmpty()) return
        scan(table, p) { k, v ->
            if (k.length < p.size || !p.indices.all { k.bytes[k.from + it] == p[it] }) false
            else each(String(k.bytes, k.from, k.length, Charsets.UTF_8), v)
        }
    }

    /** Part of a block, without copying it. */
    private class Slice(val bytes: ByteArray, val from: Int, val length: Int)

    /** From the first line with a key of [from] or later, until [each] says stop. */
    private fun scan(table: String, from: ByteArray, each: (Slice, () -> String) -> Boolean) {
        val index = tables[table] ?: return
        // The last block that starts at or before the key. Its lines are never split, so none is in the one before.
        var lo = 0; var hi = index.keys.size - 1; var at = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val k = index.keys[mid]
            if (compare(Slice(k, 0, k.size), from) <= 0) { at = mid; lo = mid + 1 } else hi = mid - 1
        }
        while (at < index.keys.size) {
            val b = block(table, index, at++)
            var i = 0
            while (i < b.size) {
                var tab = i
                while (tab < b.size && b[tab] != TAB) tab++
                var end = tab
                while (end < b.size && b[end] != NEWLINE) end++
                val k = Slice(b, i, tab - i)
                if (compare(k, from) >= 0) {
                    val v = minOf(tab + 1, end)
                    if (!each(k) { String(b, v, end - v, Charsets.UTF_8) }) return
                }
                i = end + 1
            }
        }
    }

    private fun block(table: String, index: Index, i: Int): ByteArray {
        synchronized(recent) { recent[table to i] }?.let { return it }
        val b = unpack(get(index.at[i], index.packed[i]), index.raw[i], exact = true)
        synchronized(recent) { recent[table to i] = b }
        return b
    }

    private fun get(at: Long, n: Int): ByteArray {
        if (at < 0 || at + n > bytes.size) throw IOException("Past the end of a words file")
        val b = ByteBuffer.allocate(n)
        while (b.hasRemaining()) if (bytes.read(b, at + b.position()) <= 0) throw IOException("A words file ended early")
        return b.array()
    }

    private fun unpack(packed: ByteArray, size: Int, exact: Boolean): ByteArray {
        val z = Inflater()
        try {
            z.setInput(packed)
            val out = ByteArray(size)
            var n = 0
            while (n < size && !z.finished()) {
                val got = z.inflate(out, n, size - n)
                if (got == 0 && (z.needsInput() || z.needsDictionary())) break
                n += got
            }
            if (exact && n != size || !exact && !z.finished()) throw IOException("A block isn't the size it says")
            return if (n == size) out else out.copyOf(n)
        } catch (e: java.util.zip.DataFormatException) {
            throw IOException("A block can't be unpacked", e)
        } finally {
            z.end()
        }
    }

    override fun close() = bytes.close()

    companion object {
        const val MAGIC = "SLWORDS1"
        private const val MAX_HEAD = 4 * 1024 * 1024
        private const val MAX_HEAD_RAW = 16 * 1024 * 1024
        private const val MAX_BLOCK = 8 * 1024 * 1024
        private const val KEPT = 24
        private const val TAB = '\t'.code.toByte()
        private const val NEWLINE = '\n'.code.toByte()
        private val JSON = Json { ignoreUnknownKeys = true }

        private fun compare(a: Slice, b: ByteArray): Int {
            val n = minOf(a.length, b.size)
            for (i in 0 until n) {
                val d = (a.bytes[a.from + i].toInt() and 0xff) - (b[i].toInt() and 0xff)
                if (d != 0) return d
            }
            return a.length - b.size
        }

        private val LETTERS = mapOf('ß' to "ss", 'œ' to "oe", 'æ' to "ae", 'ø' to "o", 'ł' to "l", 'đ' to "d", '’' to "'", 'ʼ' to "'")

        /** A word as the tables know it: lower case, without accents. The same as fold in build_words.py. */
        fun fold(text: String): String {
            val sb = StringBuilder(text.length)
            for (c in Normalizer.normalize(text.lowercase(java.util.Locale.ROOT), Normalizer.Form.NFD)) {
                if (Character.getType(c) == Character.NON_SPACING_MARK.toInt()) continue
                sb.append(LETTERS[c] ?: c)
            }
            return sb.split(SPACE).filter { it.isNotEmpty() }.joinToString(" ")
        }

        private val SPACE = Regex("\\s+")
    }
}
