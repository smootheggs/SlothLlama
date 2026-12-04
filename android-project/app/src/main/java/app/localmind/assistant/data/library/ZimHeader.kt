package app.localmind.assistant.data.library

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * (1.97.1) A Kiwix file's first 80 bytes, read here before Kiwix opens it, so a file that can't be
 * opened says why in plain words: not a ZIM file, a newer format, or a download that stopped
 * short (the header records where the file's last 16 bytes, its checksum, begin).
 */
object ZimHeader {
    const val SIZE = 80
    private const val MAGIC = 72_173_914 // "ZIM\u0004", little-endian

    /** The header's major and minor version and the length the file should have. */
    data class Info(val major: Int, val minor: Int, val expectedSize: Long)

    /** The header, or null when [bytes] don't start a ZIM file. */
    fun read(bytes: ByteArray): Info? {
        if (bytes.size < SIZE) return null
        val b = ByteBuffer.wrap(bytes, 0, SIZE).order(ByteOrder.LITTLE_ENDIAN)
        if (b.getInt(0) != MAGIC) return null
        val major = b.getShort(4).toInt() and 0xFFFF
        val minor = b.getShort(6).toInt() and 0xFFFF
        val checksumAt = b.getLong(72)
        return Info(major, minor, if (checksumAt > 0) checksumAt + 16 else -1)
    }

    /** What's wrong with a file of [size] bytes starting with [bytes], in plain words; null when nothing is. */
    fun problem(bytes: ByteArray, size: Long): String? {
        if (size in 0 until SIZE) return "The file is only $size bytes: it isn't a Kiwix .zim file."
        val h = read(bytes) ?: return "The file doesn't start like a Kiwix .zim file (perhaps a web page saved under that name)."
        if (h.major !in 5..6) return "It's a newer Kiwix format (version ${h.major}.${h.minor}) than this version of SlothLlama reads."
        if (h.expectedSize > 0 && size >= 0 && size < h.expectedSize) {
            return "Only ${gb(size)} of ${gb(h.expectedSize)} arrived: the download stopped part-way."
        }
        return null
    }

    private fun gb(n: Long) = "%.1f GB".format(n / 1e9)
}
