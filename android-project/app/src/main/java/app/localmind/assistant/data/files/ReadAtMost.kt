package app.localmind.assistant.data.files

import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * (1.62) At most [limit] bytes of a picked file, or null when it holds more: the size is found by
 * reading, not by trusting what the file's provider says, and a huge file never fills memory.
 */
fun InputStream.readAtMost(limit: Int): ByteArray? {
    val out = ByteArrayOutputStream(minOf(limit, CHUNK))
    val buffer = ByteArray(CHUNK)
    var total = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        total += read
        if (total > limit) return null
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

private const val CHUNK = 64 * 1024
