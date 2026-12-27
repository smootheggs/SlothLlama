package app.localmind.assistant

import app.localmind.assistant.domain.ink.InkCodec
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkLayer
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkPoint
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkShare
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkSvg
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.InkTools
import app.localmind.assistant.domain.ink.Paper
import app.localmind.assistant.domain.ink.ShapeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** (2.73) The second set of notepad tools, and sending a note to another device. */
class InkToolsUnitTests {
    private fun line(x0: Float, y0: Float, x1: Float, y1: Float, n: Int = 20) =
        InkStroke(InkTool.PEN, InkColour.INK, 2f, (0..n).map { i -> InkPoint(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, i * 8, 0.5f) })

    @Test
    fun `rubbing out the middle of a line leaves two pieces`() {
        val s = line(0f, 0f, 200f, 0f)
        val pieces = InkTools.erasePart(s, 100f, 0f, 10f)
        assertEquals(2, pieces.size)
        assertTrue(pieces[0].points.all { it.x < 100f } && pieces[1].points.all { it.x > 100f })
        assertEquals(0, pieces[1].points.first().t)
        assertSame(s, InkTools.erasePart(s, 100f, 300f, 10f).single())
        assertTrue(InkTools.erasePart(s, 100f, 0f, 500f).isEmpty())
        // A segment that crosses the circle with both ends outside is cut there.
        val sparse = line(0f, 0f, 200f, 0f, n = 1)
        assertTrue(InkTools.erasePart(sparse, 100f, 0f, 5f).isEmpty())
    }

    @Test
    fun `a selection turns, sizes and flips about its centre`() {
        val s = line(90f, 100f, 110f, 100f)
        val quarter = InkTools.turned(s, InkTools.Turn(100f, 100f, radians = (PI / 2).toFloat()))
        assertEquals(100f, quarter.points.first().x, 0.01f)
        assertEquals(90f, quarter.points.first().y, 0.01f)
        val big = InkTools.turned(s, InkTools.Turn(100f, 100f, scale = 2f))
        assertEquals(80f, big.points.first().x, 0.01f)
        assertEquals(4f, big.size, 0.01f)
        val flipped = InkTools.turned(s, InkTools.Turn(100f, 100f, flipX = true))
        assertEquals(110f, flipped.points.first().x, 0.01f)
        assertEquals(2f, InkTools.scaleFrom(0f, 0f, 10f, 0f, 20f, 0f), 0.001f)
        // Within 3° of a 15° step, it snaps.
        val nearly = InkTools.angleFrom(0f, 0f, 10f, 0f, 10f * cos(Math.toRadians(44.0)).toFloat(), 10f * sin(Math.toRadians(44.0)).toFloat())
        assertEquals(Math.toRadians(45.0).toFloat(), nearly, 0.0001f)
    }

    private fun pts(vararg xy: Pair<Float, Float>) = xy.mapIndexed { i, (x, y) -> InkPoint(x, y, i * 8) }

    @Test
    fun `a held stroke straightens into a line, a box or an oval`() {
        val wobbly = (0..20).map { i -> InkPoint(i * 10f, if (i % 2 == 0) 1f else -1f, i * 8) }
        assertEquals(ShapeKind.LINE, InkTools.straighten(wobbly)!!.kind)
        val box = (0..40).map { i ->
            val f = i / 10f
            val (x, y) = when {
                f <= 1 -> f * 100 to 0f
                f <= 2 -> 100f to (f - 1) * 100
                f <= 3 -> (3 - f) * 100 to 100f
                else -> 0f to (4 - f) * 100
            }
            InkPoint(x, y, i * 8)
        }
        assertEquals(ShapeKind.RECT, InkTools.straighten(box)!!.kind)
        val oval = (0..48).map { i -> val a = 2 * PI * i / 48; InkPoint(50 + 50 * cos(a).toFloat(), 50 + 30 * sin(a).toFloat(), i * 8) }
        assertEquals(ShapeKind.ELLIPSE, InkTools.straighten(oval)!!.kind)
        assertNull(InkTools.straighten(pts(0f to 0f, 50f to 80f, 100f to 0f)))
        assertNull(InkTools.straighten(pts(0f to 0f, 1f to 1f)))
    }

    @Test
    fun `colours go to and from hue, and hex is read with care`() {
        assertEquals(0xFFFF0000.toInt(), InkTools.hsv(0f, 1f, 1f))
        assertEquals(0xFF00FF00.toInt(), InkTools.hsv(120f, 1f, 1f))
        val (h, s, v) = InkTools.toHsv(0xFF2F5DB3.toInt())
        assertEquals(0xFF2F5DB3.toInt(), InkTools.hsv(h, s, v))
        assertEquals("#2F5DB3", InkTools.hex(0xFF2F5DB3.toInt()))
        assertEquals(0xFF2F5DB3.toInt(), InkTools.parseHex("2f5db3"))
        assertEquals(0xFF2255BB.toInt(), InkTools.parseHex("#25B"))
        assertNull(InkTools.parseHex("#12345G"))
        assertNull(InkTools.parseHex("#1234"))
        val recent = (1..10).fold(emptyList<Int>()) { r, c -> InkTools.remember(r, c) }
        assertEquals(InkTools.MAX_RECENT, recent.size)
        assertEquals(0xFF00000A.toInt(), recent.first())
        assertEquals(2, InkTools.remember(listOf(1, 2), 2).let { it.size })
    }

    private val doc = InkDoc(
        "mine", listOf(InkPage("p1", listOf(line(0f, 0f, 10f, 10f), line(5f, 5f, 9f, 9f).copy(layer = "top", opacity = 0.6f)),
            layers = listOf(InkRules.baseLayer(), InkLayer("top", "Top", opacity = 0.8f)))),
        Paper.CREAM, createdAt = 5, updatedAt = 6
    )

    @Test
    fun `a note file carries the words and pages, under a new id`() {
        val bytes = InkShare.encode("Shopping\nmilk", doc)
        val back = InkShare.decode(bytes, "fresh-id")!!
        assertEquals("Shopping\nmilk", back.text)
        assertEquals("fresh-id", back.doc.id)
        assertEquals(doc.pages, back.doc.pages)
        assertEquals("Shopping.slothnote", InkShare.fileName("Shopping\nmilk"))
        assertEquals("Handwritten note.slothnote", InkShare.fileName("  /../  "))
    }

    @Test
    fun `a broken or strange note file is refused`() {
        val good = InkShare.encode("hi", doc)
        assertNull(InkShare.decode(good, "../x"))
        assertNull(InkShare.decode(good.copyOf(good.size - 1), "ok"))
        assertNull(InkShare.decode(good + byteArrayOf(0), "ok"))
        assertNull(InkShare.decode(good.copyOf().also { it[0] = 'X'.code.toByte() }, "ok"))
        assertNull(InkShare.decode(InkCodec.encode(doc), "ok"))
        assertNull(InkShare.decode(ByteArray(3), "ok"))
        val control = InkShare.decode(InkShare.encode("a\u0007b\u202Ec", doc), "ok")!!
        assertFalse(control.text.contains('\u0007'))
    }

    @Test
    fun `a page as SVG keeps its layers and paper`() {
        val svg = InkSvg.page(doc, 0)!!
        assertTrue(svg.startsWith("<?xml"))
        assertTrue(svg.contains("<rect width=\"1000\" height=\"1414\" fill=\"#FBF6EA\"/>"))
        assertEquals(2, Regex("<g ").findAll(svg).count())
        assertTrue(svg.contains("opacity=\"0.8\""))
        assertTrue(svg.contains("stroke-opacity=\"0.6\""))
        assertFalse(InkSvg.page(doc, 0, clear = true)!!.contains("<rect"))
        assertNull(InkSvg.page(doc, 3))
        assertNotNull(InkSvg.page(doc.copy(pages = listOf(InkPage("e"))), 0))
    }
}
