package app.localmind.assistant

import app.localmind.assistant.domain.ink.FingerTap
import app.localmind.assistant.domain.ink.FingerTaps
import app.localmind.assistant.domain.ink.InkHistory
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.PalmRules
import app.localmind.assistant.domain.ink.Smoothing
import app.localmind.assistant.domain.ink.StreamLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class InkHandUnitTests {

    private fun run(s: Smoothing, points: List<Triple<Float, Float, Long>>): List<Pair<Float, Float>> {
        val line = StreamLine(s)
        val out = FloatArray(2)
        return points.map { (x, y, t) -> line.next(x, y, t, out); out[0] to out[1] }
    }

    /** A slow, shaky stroke along y = 100: up and down by 3 dp every 8 ms. */
    private val shaky = (0 until 120).map { i -> Triple(i * 1f, 100f + if (i % 2 == 0) 3f else -3f, i * 8L) }

    private fun wobble(ys: List<Float>): Float {
        val mean = ys.average().toFloat()
        return sqrt(ys.map { (it - mean) * (it - mean) }.average().toFloat())
    }

    @Test fun offPassesEveryPointAsItIs() {
        val got = run(Smoothing.OFF, shaky)
        assertEquals(shaky.map { it.first to it.second }, got)
    }

    @Test fun theFirstPointIsWhereThePenIs() {
        Smoothing.entries.forEach { s -> assertEquals(5f to 7f, run(s, listOf(Triple(5f, 7f, 0L))).first()) }
    }

    @Test fun eachStepSmoothsAShakyLineMore() {
        val raw = wobble(shaky.drop(20).map { it.second })
        val light = wobble(run(Smoothing.LIGHT, shaky).drop(20).map { it.second })
        val steady = wobble(run(Smoothing.STEADY, shaky).drop(20).map { it.second })
        val strong = wobble(run(Smoothing.STRONG, shaky).drop(20).map { it.second })
        assertTrue("light $light < raw $raw", light < raw)
        assertTrue("steady $steady < light $light", steady < light)
        assertTrue("strong $strong < steady $steady", strong < steady)
    }

    @Test fun aQuickLineHardlyTrails() {
        // 2000 dp a second, straight: the line keeps up with the pen to within a few dp.
        val quick = (0 until 60).map { i -> Triple(i * 16f, 50f, i * 8L) }
        val got = run(Smoothing.STEADY, quick)
        val lag = quick.last().first - got.last().first
        assertTrue("lag $lag", lag in 0f..12f)
        assertTrue(abs(got.last().second - 50f) < 0.01f)
    }

    @Test fun pointsAtOneMomentHoldTheLine() {
        val got = run(Smoothing.STEADY, listOf(Triple(0f, 0f, 0L), Triple(10f, 0f, 8L), Triple(50f, 0f, 8L)))
        assertEquals(got[1], got[2])
    }

    @Test fun aPalmNearThePenIsAPalm() {
        assertTrue(PalmRules.isPalm(penDown = true, penHovering = false, sinceNearMs = 9999, widthMm = 8f))
        assertTrue(PalmRules.isPalm(penDown = false, penHovering = true, sinceNearMs = 9999, widthMm = 8f))
        assertTrue(PalmRules.isPalm(penDown = false, penHovering = false, sinceNearMs = 120, widthMm = 8f))
        assertTrue(PalmRules.isPalm(penDown = false, penHovering = false, sinceNearMs = 9999, widthMm = 26f))
    }

    @Test fun aFingerAwayFromThePenIsAFinger() {
        assertFalse(PalmRules.isPalm(penDown = false, penHovering = false, sinceNearMs = 2000, widthMm = 9f))
        // Before any pen (the time since is then very large), and a pen long gone.
        assertFalse(PalmRules.isPalm(penDown = false, penHovering = false, sinceNearMs = Long.MAX_VALUE, widthMm = 11f))
    }

    @Test fun twoFingersUndoAndThreeRedo() {
        assertEquals(FingerTap.UNDO, FingerTaps.of(2, 120, 4f, 12f, spoiled = false))
        assertEquals(FingerTap.REDO, FingerTaps.of(3, 200, 0f, 12f, spoiled = false))
    }

    @Test fun anythingElseIsNoTap() {
        assertNull(FingerTaps.of(1, 100, 0f, 12f, spoiled = false))
        assertNull(FingerTaps.of(4, 100, 0f, 12f, spoiled = false))
        assertNull(FingerTaps.of(2, 600, 0f, 12f, spoiled = false))
        assertNull(FingerTaps.of(2, 100, 40f, 12f, spoiled = false))
        assertNull(FingerTaps.of(2, 100, 0f, 12f, spoiled = true))
    }

    @Test fun removingAPageKeepsTheOtherPagesUndo() {
        val h = InkHistory()
        val a0 = InkPage("a"); val a1 = a0.copy(template = "lines")
        val b0 = InkPage("b"); val b1 = b0.copy(template = "grid")
        h.record(InkHistory.Step("a", a0, a1))
        h.record(InkHistory.Step("b", b0, b1))
        h.record(InkHistory.Step("a", a1, a1.copy(template = "dots")))
        h.dropPage("b")
        assertEquals("a", h.undo()?.pageId)
        assertEquals("a", h.undo()?.pageId)
        assertNull(h.undo())
    }
}
