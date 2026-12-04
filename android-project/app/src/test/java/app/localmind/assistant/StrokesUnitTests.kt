package app.localmind.assistant

import app.localmind.assistant.domain.strokes.Seg
import app.localmind.assistant.domain.strokes.Strokes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (1.93) Stroke order: the data's lines and paths read safely. */
class StrokesUnitTests {

    private val line = "十\t[\"M 100 400 L 900 400 L 900 380 L 100 380 Z\",\"M 490 800 Q 500 300 510 -100 C 520 -100 530 -100 520 800 Z\"]\t[[[110,390],[890,390]],[[500,790],[505,-90]]]"

    @Test
    fun readsALineOfStrokeData() {
        val s = Strokes.parseLine(line, "十")!!
        assertEquals(2, s.count)
        assertEquals(Seg.Move(100f, 400f), s.outlines[0].first())
        assertEquals(Seg.Close, s.outlines[0].last())
        assertTrue(s.outlines[1].any { it is Seg.Quad } && s.outlines[1].any { it is Seg.Cubic })
        assertEquals(listOf(110 to 390, 890 to 390), s.medians[0])
        assertEquals(780f, Strokes.length(s.medians[0]))
    }

    @Test
    fun anythingElseIsRefused() {
        assertNull(Strokes.parseLine(line, "一"))
        assertNull(Strokes.parseLine("十\tnot json\t[]", "十"))
        // Strokes and medians must pair up.
        assertNull(Strokes.parseLine("十\t[\"M 1 2 L 3 4 Z\"]\t[]", "十"))
        assertNull(Strokes.parsePath("M 1 2 A 3 4 5 6 7"))
        assertNull(Strokes.parsePath("L 1 2"))
        assertNull(Strokes.parsePath("M 1"))
    }

    @Test
    fun findsTheRightFile() {
        assertEquals("59", Strokes.shardOf("好"))
        assertEquals("4e", Strokes.shardOf("中"))
        assertTrue(Strokes.isHan("好"))
        assertTrue(!Strokes.isHan("a"))
    }

    @Test
    fun aDrawnStrokeIsCheckedForPlaceDirectionAndLength() {
        val across = listOf(110 to 390, 890 to 390)
        val good = (0..10).map { 120f + it * 76f to 400f + (it % 2) * 20f }
        assertTrue(Strokes.matches(good, across))
        // Drawn the wrong way round.
        assertTrue(!Strokes.matches(good.reversed(), across))
        // In the wrong place.
        assertTrue(!Strokes.matches(good.map { it.first to it.second - 400f }, across))
        // Far too short.
        assertTrue(!Strokes.matches(listOf(110f to 390f, 200f to 390f), across))
        assertEquals(16, Strokes.resample(good, 16).size)
    }
}
