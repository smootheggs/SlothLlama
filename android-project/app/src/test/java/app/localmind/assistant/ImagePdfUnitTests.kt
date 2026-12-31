package app.localmind.assistant

import app.localmind.assistant.domain.books.ImagePdf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream

/** (2.95) The copy of a paper with your notes: a PDF of page pictures, written as it goes. */
class ImagePdfUnitTests {
    /** The smallest JPEG start; the writer only checks the marker, and readers aren't asked to decode it here. */
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 0xFF.toByte(), 0xD9.toByte())

    private fun pdf(pages: Int, title: String = "A paper"): ByteArray {
        val bytes = ByteArrayOutputStream()
        ImagePdf(bytes).use { w ->
            repeat(pages) { w.page(595.28f, 841.89f, jpeg, 1240, 1754) }
            w.finish(title)
        }
        return bytes.toByteArray()
    }

    @Test fun everyObjectIsWhereTheTableSays() {
        val b = pdf(3)
        val s = String(b, Charsets.ISO_8859_1)
        assertTrue(s.startsWith("%PDF-1.4\n"))
        assertTrue(s.endsWith("%%EOF\n"))
        val start = s.substringAfterLast("startxref\n").substringBefore('\n').toInt()
        assertTrue(s.startsWith("xref\n", start))
        val lines = s.substring(start).lines()
        val size = lines[1].removePrefix("0 ").toInt()
        assertEquals(1 + 2 + 3 * 3 + 1, size) // the free entry, catalogue, pages, 3 objects a page, info
        for (n in 1 until size) {
            val entry = lines[2 + n]
            assertEquals(19, entry.length) // 20 bytes with its newline
            val at = entry.substring(0, 10).toInt()
            assertTrue("object $n at $at", s.startsWith("$n 0 obj\n", at))
        }
        assertTrue(s.contains("/Count 3"))
        assertTrue(s.contains("/MediaBox [0 0 595.28 841.89]"))
    }

    @Test fun titlesAreSafeWhateverTheyHold() {
        val s = String(pdf(1, "Gibbs (1873) ) /Evil <x> 日本"), Charsets.ISO_8859_1)
        val title = s.substringAfter("/Title ").substringBefore(" /Producer")
        assertTrue(title.matches(Regex("<FEFF[0-9A-F]*>")))
        assertEquals("<FEFF0041>", ImagePdf.text("A"))
    }

    @Test fun numbersArePlain() {
        assertEquals("595.28", ImagePdf.num(595.28f))
        assertEquals("612", ImagePdf.num(612f))
        assertEquals("0", ImagePdf.num(-0.001f))
        assertEquals("14400", ImagePdf.num(14400f))
    }

    @Test fun badPagesAreRefused() {
        val w = ImagePdf(ByteArrayOutputStream())
        for (bad in listOf<() -> Unit>(
            { w.page(0f, 100f, jpeg, 10, 10) },
            { w.page(Float.NaN, 100f, jpeg, 10, 10) },
            { w.page(100f, 20_000f, jpeg, 10, 10) },
            { w.page(100f, 100f, jpeg, 0, 10) },
            { w.page(100f, 100f, byteArrayOf(1, 2, 3, 4), 10, 10) }
        )) {
            try { bad(); fail("taken") } catch (_: IllegalArgumentException) { }
        }
        try { w.finish("x"); fail("finished with no pages") } catch (_: IllegalStateException) { }
    }
}
