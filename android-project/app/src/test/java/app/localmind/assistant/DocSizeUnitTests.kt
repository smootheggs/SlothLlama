package app.localmind.assistant

import app.localmind.assistant.domain.write.DocSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** (2.95.1) The Writer's size check gives the same answer as counting the saved bytes, without making them. */
class DocSizeUnitTests {
    private fun bytes(s: String) = s.toByteArray(Charsets.UTF_8).size

    @Test fun agreesWithTheSavedBytesForEveryKindOfText() {
        val pieces = listOf("a", "é", "—", "日", "😀", "\n", "𝄞", "ß", "ש")
        val r = Random(7)
        repeat(2000) {
            val s = buildString { repeat(r.nextInt(0, 60)) { append(pieces[r.nextInt(pieces.size)]) } }
            for (max in listOf(0, 1, 10, 30, 60, 100, 200)) {
                assertEquals("“$s” in $max", bytes(s) <= max, DocSize.fits(s, max))
            }
        }
    }

    @Test fun rightAtTheEdge() {
        val max = 2 * 1024 * 1024
        val ascii = "a".repeat(max)
        assertTrue(DocSize.fits(ascii, max))
        assertFalse(DocSize.fits(ascii + "b", max))
        val emoji = "😀".repeat(max / 4)
        assertTrue(DocSize.fits(emoji, max))
        assertFalse(DocSize.fits(emoji + "a", max))
        val cjk = "日".repeat(max / 3)
        assertEquals(bytes(cjk) <= max, DocSize.fits(cjk, max))
        assertFalse(DocSize.fits(cjk + "日", max))
    }

    @Test fun aLoneHalfOfAPairErrsSafe() {
        // Java saves it as "?" (1 byte); counted as 3, never as fewer than it takes.
        val s = "\uD83D"
        assertTrue(DocSize.fits(s, 3))
        assertFalse(DocSize.fits("abc$s", 4))
    }
}
