package app.localmind.assistant

import app.localmind.assistant.domain.ocr.Box
import app.localmind.assistant.domain.ocr.OcrHit
import app.localmind.assistant.domain.ocr.OcrLine
import app.localmind.assistant.domain.ocr.OcrPage
import app.localmind.assistant.domain.ocr.OcrScript
import app.localmind.assistant.domain.ocr.OcrSymbol
import app.localmind.assistant.domain.ocr.OcrText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Read a photo (1.64): taps land on the right character, lines read in order, text is made safe. */
class OcrUnitTests {

    /** A line of [text] at [top], one 20-px box per character from x = 10. */
    private fun line(text: String, top: Float, left: Float = 10f): OcrLine {
        val symbols = text.indices.filter { !text[it].isWhitespace() }.map { i ->
            OcrSymbol(i, i + 1, Box(left + i * 20f, top, left + i * 20f + 18f, top + 24f))
        }
        return OcrLine(text, Box(left, top, left + text.length * 20f, top + 24f), symbols)
    }

    private val menu = OcrPage(400, 300, listOf(line("咖啡 COFFEE", 20f), line("美式咖啡 28", 64f), line("拿铁 32", 100f)))

    @Test
    fun `a tap lands on the character under it`() {
        assertEquals(OcrHit(2, 0), menu.hit(15f, 110f))   // 拿
        assertEquals(OcrHit(2, 1), menu.hit(38f, 110f))   // 铁
        assertEquals(OcrHit(1, 2), menu.hit(55f, 70f))    // 咖 in 美式咖啡
    }

    @Test
    fun `a tap just off a line still finds it, and one far away finds nothing`() {
        assertEquals(2, menu.hit(30f, 128f)?.line)        // a few pixels below 拿铁
        assertNull(menu.hit(30f, 260f))
        assertNull(menu.hit(380f, 110f))
    }

    @Test
    fun `picked characters give their boxes`() {
        val boxes = menu.boxesOf(2, 0, 2)
        assertEquals(2, boxes.size)
        assertEquals(10.0, boxes[0].left.toDouble(), 0.01)
        assertTrue(menu.boxesOf(9, 0, 2).isEmpty())
    }

    @Test
    fun `symbols are matched to the line's text, spaces and all`() {
        val r = OcrText.offsets("Café au lait", listOf("C", "a", "f", "é", "a", "u", "l", "a", "i", "t"))
        assertEquals(0..0, r[0])
        assertEquals(5..5, r[4])   // the "a" of "au", after the space
        assertEquals(11..11, r[9])
        // A symbol the line doesn't have is dropped, and the rest still line up.
        val s = OcrText.offsets("拿铁", listOf("拿", "X", "铁"))
        assertEquals(0..0, s[0]); assertNull(s[1]); assertEquals(1..1, s[2])
    }

    @Test
    fun `lines read top to bottom, and left to right in a row`() {
        val right = line("32", 100f, left = 300f)
        val left = line("拿铁", 102f, left = 10f)
        val top = line("咖啡", 20f)
        val order = OcrText.readingOrder(listOf(right, top, left)).map { it.text }
        assertEquals(listOf("咖啡", "拿铁", "32"), order)
    }

    @Test
    fun `the script is guessed from the text`() {
        assertEquals(OcrScript.CHINESE, OcrScript.guess("美式咖啡 28 拿铁 32"))
        assertEquals(OcrScript.JAPANESE, OcrScript.guess("ラーメン 醤油 800円"))
        assertEquals(OcrScript.LATIN, OcrScript.guess("Croissant au beurre 2,40 €"))
        assertEquals(OcrScript.LATIN, OcrScript.guess("Menu 菜"))   // one stray character isn't Chinese
    }

    @Test
    fun `text from a photo can't carry control or direction characters`() {
        assertEquals("abc def", OcrText.clean("a\u0000b‮c​ def\u0007"))
        assertTrue(OcrText.clean("x".repeat(50_000)).length <= OcrText.MAX_CHARS)
    }

    @Test
    fun `a Latin tap picks the whole word`() {
        val t = "Croissant au beurre"
        assertEquals(13..18, OcrText.wordAt(t, 15))
        assertEquals(0..8, OcrText.wordAt(t, 0))
        assertNull(OcrText.wordAt(t, 9))
    }

    @Test
    fun `a line's gloss takes each word's first sense`() {
        val g = OcrText.gloss(listOf("拿铁" to "latte (loanword); coffee with milk", " " to null, "32" to null))
        assertEquals("latte 32", g)
    }
}
