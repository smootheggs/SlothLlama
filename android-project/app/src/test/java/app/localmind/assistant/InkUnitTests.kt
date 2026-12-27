package app.localmind.assistant

import app.localmind.assistant.domain.ink.InkBox
import app.localmind.assistant.domain.ink.InkCodec
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkGeometry
import app.localmind.assistant.domain.ink.InkHistory
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkPoint
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.Paper
import app.localmind.assistant.domain.ink.ShapeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** (2.21) The handwriting notepad: its file, where strokes are, Undo, and paper and ink. */
class InkUnitTests {

    private fun line(x0: Float, y0: Float, x1: Float, y1: Float, tool: InkTool = InkTool.PEN, pressure: Float = 0.5f) =
        InkStroke(tool, InkColour.INK, 2.6f, (0..10).map { i ->
            val f = i / 10f
            InkPoint(x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, i * 8, pressure, 0.3f, 1.0f)
        })

    private fun doc(vararg strokes: InkStroke) =
        InkDoc("doc-1", listOf(InkPage("p1", strokes.toList())), Paper.CREAM, createdAt = 10, updatedAt = 20)

    // The file.

    @Test
    fun aDocComesBackFromItsFileAsItWent() {
        val d = doc(line(10f, 10f, 200f, 300f), line(50f, 60f, 70f, 80f, InkTool.HIGHLIGHTER)).let {
            it.copy(pages = it.pages + InkPage("p2", emptyList(), "lined"))
        }
        val back = InkCodec.decode(InkCodec.encode(d))
        assertNotNull(back)
        back!!
        assertEquals(d.id, back.id)
        assertEquals(Paper.CREAM, back.paper)
        assertEquals(listOf("p1", "p2"), back.pages.map { it.id })
        assertEquals("lined", back.pages[1].template)
        assertEquals(2, back.pages[0].strokes.size)
        val a = d.pages[0].strokes[0].points
        val b = back.pages[0].strokes[0].points
        assertEquals(a.size, b.size)
        for (i in a.indices) {
            assertTrue(abs(a[i].x - b[i].x) <= 0.05f && abs(a[i].y - b[i].y) <= 0.05f)
            assertEquals(a[i].t, b[i].t)
            assertTrue(abs(a[i].pressure - b[i].pressure) < 0.01f)
            assertTrue(abs(a[i].tilt - b[i].tilt) < 0.01f)
            assertTrue(abs(a[i].orientation - b[i].orientation) < 0.03f)
        }
        assertEquals(InkTool.HIGHLIGHTER, back.pages[0].strokes[1].tool)
    }

    @Test
    fun pointsWithoutPressureStayWithout() {
        val s = InkStroke(InkTool.PEN, InkColour.BLUE, 3f, listOf(InkPoint(1f, 2f, 0), InkPoint(3f, 4f, 8)))
        val back = InkCodec.decode(InkCodec.encode(doc(s)))!!.pages[0].strokes[0]
        assertTrue(back.points.all { it.pressure == InkRules.NONE && it.tilt == InkRules.NONE })
        assertEquals(InkColour.BLUE, back.colour)
    }

    @Test
    fun orientationStaysBelowAFullTurn() {
        val s = InkStroke(InkTool.PEN, InkColour.INK, 3f, listOf(InkPoint(1f, 2f, 0, 0.5f, 0.1f, (2 * Math.PI).toFloat() - 0.001f)))
        val back = InkCodec.decode(InkCodec.encode(doc(s)))!!.pages[0].strokes[0].points[0]
        assertTrue(back.orientation >= 0f && back.orientation < (2 * Math.PI).toFloat())
    }

    @Test
    fun brokenOrForeignFilesAreRefused() {
        val good = InkCodec.encode(doc(line(0f, 0f, 10f, 10f)))
        assertNull(InkCodec.decode(ByteArray(0)))
        assertNull(InkCodec.decode("not a notepad file at all".toByteArray()))
        assertNull(InkCodec.decode(good.copyOf(good.size - 3)))
        val wrongMagic = good.copyOf().also { it[0] = 'X'.code.toByte() }
        assertNull(InkCodec.decode(wrongMagic))
        val newer = good.copyOf().also { it[4] = 9 }
        assertNull(InkCodec.decode(newer))
    }

    @Test
    fun anIdThatCouldNameAnotherFileIsRefused() {
        val bad = doc(line(0f, 0f, 10f, 10f)).copy(id = "../notes")
        assertNull(InkCodec.decode(InkCodec.encode(bad)))
        assertNull(InkRules.validId("a/b"))
        assertNull(InkRules.validId("a.ink"))
        assertNull(InkRules.validId(""))
        assertEquals("draft", InkRules.validId("draft"))
    }

    @Test
    fun farOffPositionsAreClampedNotWrapped() {
        val s = InkStroke(InkTool.PEN, InkColour.INK, 3f, listOf(InkPoint(1e9f, -1e9f, 0), InkPoint(Float.NaN, 5f, 8)))
        val back = InkCodec.decode(InkCodec.encode(doc(s)))!!.pages[0].strokes[0].points
        assertEquals(InkCodec.MAX_XY, back[0].x, 0.01f)
        assertEquals(InkCodec.MIN_XY, back[0].y, 0.01f)
        assertEquals(0f, back[1].x, 0.01f)
    }

    @Test
    fun timeNeverRunsBackwards() {
        val s = InkStroke(InkTool.PEN, InkColour.INK, 3f, listOf(InkPoint(1f, 1f, 50), InkPoint(2f, 2f, 10), InkPoint(3f, 3f, 70)))
        val back = InkCodec.decode(InkCodec.encode(doc(s)))!!.pages[0].strokes[0].points
        assertTrue(back.zipWithNext().all { (a, b) -> b.t >= a.t })
    }

    // Where strokes are.

    @Test
    fun theEraserTouchesOnlyStrokesUnderIt() {
        val strokes = listOf(line(0f, 0f, 100f, 0f), line(0f, 200f, 100f, 200f))
        assertEquals(setOf(0), InkGeometry.touched(strokes, 50f, 4f, 3f))
        assertEquals(emptySet<Int>(), InkGeometry.touched(strokes, 50f, 100f, 10f))
        assertEquals(setOf(1), InkGeometry.touched(strokes, 100f, 205f, 5f))
    }

    @Test
    fun aLassoHoldsStrokesMostlyInsideIt() {
        val strokes = listOf(line(10f, 10f, 40f, 40f), line(10f, 10f, 400f, 400f))
        val square = floatArrayOf(0f, 0f, 100f, 0f, 100f, 100f, 0f, 100f)
        assertEquals(setOf(0), InkGeometry.lassoed(strokes, square))
        assertEquals(emptySet<Int>(), InkGeometry.lassoed(strokes, floatArrayOf(0f, 0f, 1f, 1f)))
    }

    @Test
    fun aMovedSelectionStaysOnThePage() {
        val box = InkBox(900f, 10f, 980f, 50f)
        val (dx, dy) = InkGeometry.keepOnPage(box, 100f, -100f)
        assertEquals(20f, dx, 0.001f)
        assertEquals(-10f, dy, 0.001f)
    }

    @Test
    fun shapesStartAndEndWhereYouDrew() {
        for (kind in ShapeKind.entries) {
            val pts = InkGeometry.shapePoints(kind, 100f, 100f, 300f, 200f)
            assertTrue("$kind", pts.size >= 2)
            assertTrue("$kind time runs on", pts.zipWithNext().all { (a, b) -> b.t > a.t })
        }
        val box = InkGeometry.shapePoints(ShapeKind.RECT, 100f, 100f, 300f, 200f)
        assertEquals(box.first().x, box.last().x, 0.001f)
        assertEquals(box.first().y, box.last().y, 0.001f)
        val line = InkGeometry.shapePoints(ShapeKind.LINE, 0f, 0f, 60f, 0f)
        assertEquals(60f, line.last().x, 0.001f)
    }

    // Undo.

    @Test
    fun undoAndRedoWalkTheSteps() {
        val h = InkHistory(max = 2)
        val none = InkPage("p")
        val a = InkPage("p", listOf(line(0f, 0f, 1f, 1f)))
        val b = a.copy(strokes = a.strokes + line(2f, 2f, 3f, 3f))
        val c = b.copy(strokes = b.strokes + line(4f, 4f, 5f, 5f))
        h.record(InkHistory.Step("p", none, a))
        h.record(InkHistory.Step("p", a, b))
        h.record(InkHistory.Step("p", b, c))
        assertEquals(b, h.undo()!!.before)
        assertEquals(a, h.undo()!!.before)
        assertNull(h.undo())
        assertEquals(b, h.redo()!!.after)
        h.record(InkHistory.Step("p", b, none))
        assertFalse(h.canRedo)
    }

    @Test
    fun aStepThatChangesNothingIsntKept() {
        val h = InkHistory()
        h.record(InkHistory.Step("p", InkPage("p"), InkPage("p")))
        assertFalse(h.canUndo)
    }

    // Paper and ink.

    @Test
    fun inkFlipsOnDarkPaper() {
        assertTrue(InkRules.isDark(Paper.BLACK.argb))
        assertTrue(InkRules.isDark(Paper.GREY.argb))
        assertFalse(InkRules.isDark(Paper.WHITE.argb))
        assertFalse(InkRules.isDark(Paper.CREAM.argb))
        assertEquals(InkColour.INK.onDark, InkRules.inkArgb(InkColour.INK, darkPaper = true))
        assertEquals(InkColour.INK.onLight, InkRules.inkArgb(InkColour.INK, darkPaper = false))
    }

    @Test
    fun morePapersAreOpaqueAndSplitLightAndDark() {
        val d = doc().copy(paper = Paper.MORE, paperArgb = 0x00123456)
        assertEquals(0xFF123456.toInt(), InkRules.paperArgb(d))
        assertTrue(InkRules.MORE_PAPERS.any { InkRules.isDark(it) })
        assertTrue(InkRules.MORE_PAPERS.any { !InkRules.isDark(it) })
    }

    @Test
    fun pagesAreAddedAfterTheOneYoureOnAndTheLastIsEmptiedNotRemoved() {
        val d = doc(line(0f, 0f, 1f, 1f))
        val two = InkRules.addPage(d, 0, "p2", now = 30)
        assertEquals(listOf("p1", "p2"), two.pages.map { it.id })
        assertEquals(30, two.updatedAt)
        val one = InkRules.removePage(two, 1, now = 40)
        assertEquals(listOf("p1"), one.pages.map { it.id })
        val emptied = InkRules.removePage(one, 0, now = 50)
        assertEquals(1, emptied.pages.size)
        assertTrue(emptied.isBlank)
    }

    @Test
    fun theHighlighterStartsYellowAndWiderThanThePen() {
        assertEquals(InkColour.YELLOW, InkRules.defaultColour(InkTool.HIGHLIGHTER))
        assertEquals(InkColour.INK, InkRules.defaultColour(InkTool.PEN))
        assertTrue(InkRules.baseSize(InkTool.HIGHLIGHTER) > InkRules.baseSize(InkTool.PEN))
    }
}
