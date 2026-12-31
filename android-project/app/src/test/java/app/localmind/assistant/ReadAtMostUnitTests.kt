package app.localmind.assistant

import app.localmind.assistant.data.files.gunzipAtMost
import app.localmind.assistant.data.files.readAtMost
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/** (2.95.6) Reading and unpacking files you pick or are sent, within limits. */
class ReadAtMostUnitTests {
    private fun gzip(b: ByteArray) = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()

    @Test fun readsUpToTheLimitAndRefusesMore() {
        val ten = ByteArray(10) { it.toByte() }
        assertArrayEquals(ten, ten.inputStream().readAtMost(10))
        assertNull(ten.inputStream().readAtMost(9))
        assertArrayEquals(ByteArray(0), ByteArray(0).inputStream().readAtMost(0))
    }

    @Test fun aZipBombStopsAtTheLimit() {
        // 64 MB of zeros packs to about 64 KB; unpacking it stops at 1 MB.
        val bomb = gzip(ByteArray(64 * 1024 * 1024))
        assert(bomb.size < 200 * 1024) { "packed to ${bomb.size}" }
        assertNull(gunzipAtMost(bomb, 1024 * 1024))
    }

    @Test fun anOrdinaryPayloadUnpacksWhole() {
        val text = "{\"format\":1,\"notes\":[]}".repeat(1000).toByteArray()
        assertArrayEquals(text, gunzipAtMost(gzip(text), text.size))
        assertNull(gunzipAtMost(gzip(text), text.size - 1))
    }
}
