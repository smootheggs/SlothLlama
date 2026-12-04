package app.localmind.assistant

import app.localmind.assistant.data.library.ZimHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 1.97.1: a Kiwix file says why it can't be read. */
class ZimHeaderUnitTests {

    private fun header(major: Int = 6, minor: Int = 3, checksumAt: Long = 14_386_799_048L, magic: Int = 72_173_914): ByteArray =
        ByteBuffer.allocate(ZimHeader.SIZE).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0, magic); putShort(4, major.toShort()); putShort(6, minor.toShort()); putLong(72, checksumAt)
        }.array()

    @Test
    fun `a whole file passes, with its length taken from the header`() {
        // The September 2026 English mini: 14,386,799,064 bytes.
        assertEquals("ZIM\u0004", String(header().copyOf(4), Charsets.ISO_8859_1))
        assertEquals(14_386_799_064L, ZimHeader.read(header())!!.expectedSize)
        assertNull(ZimHeader.problem(header(), 14_386_799_064L))
        assertNull(ZimHeader.problem(header(), -1)) // size unknown: left to Kiwix
    }

    @Test
    fun `each cause gets its own words`() {
        assertTrue(ZimHeader.problem(header(), 9_100_000_000L)!!.startsWith("Only 9.1 GB of 14.4 GB arrived"))
        assertTrue(ZimHeader.problem(header(magic = 0x3C68746D), 2_000)!!.contains("doesn't start like"))
        assertTrue(ZimHeader.problem(header(major = 7, minor = 0), 14_386_799_064L)!!.contains("version 7.0"))
        assertTrue(ZimHeader.problem(ByteArray(10), 10)!!.contains("only 10 bytes"))
    }
}
