package app.localmind.assistant

import app.localmind.assistant.domain.ink.Guides
import app.localmind.assistant.domain.ink.InkRulers
import app.localmind.assistant.domain.ink.Ruler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot

/** 2.79: the ruler: where it lies, its edges, a line along one, and turning in 15° steps. */
class InkRulerUnitTests {
    private val flat = Ruler(500f, 400f, 0f, 800f)

    @Test
    fun `it starts across the page, a third of the way down`() {
        val r = InkRulers.start(1000f, 1414f)
        assertEquals(500f, r.cx, 0.01f)
        assertEquals(1414f / 3, r.cy, 0.01f)
        assertEquals(800f, r.length, 0.01f)
        assertFalse(Guides().ruler)
    }

    @Test
    fun `a finger on it picks it up, off it doesn't`() {
        assertTrue(flat.holds(500f, 400f))
        assertTrue(flat.holds(880f, 420f))
        assertFalse(flat.holds(500f, 470f))
        assertFalse(flat.holds(950f, 400f))
        assertTrue(flat.holds(905f, 400f, pad = 8f))
    }

    @Test
    fun `a pen near a long edge draws along it, kept to its length`() {
        val top = 400f - Ruler.WIDTH / 2
        val bottom = 400f + Ruler.WIDTH / 2
        assertEquals(-1, flat.edgeNear(300f, top - 6f, 10f))
        assertEquals(1, flat.edgeNear(300f, bottom + 3f, 10f))
        assertNull(flat.edgeNear(300f, 400f, 10f))
        assertNull(flat.edgeNear(300f, top - 40f, 10f))
        assertNull(flat.edgeNear(990f, top, 10f))
        val (x, y) = flat.onEdge(-1, 1200f, top - 7f)
        assertEquals(900f, x, 0.01f)
        assertEquals(top, y, 0.01f)
        // Turned a quarter, its edges run up and down.
        val upright = flat.copy(angle = (PI / 2).toFloat())
        val (ux, uy) = upright.onEdge(1, 480f, 300f)
        assertEquals(500f - Ruler.WIDTH / 2, ux, 0.01f)
        assertEquals(300f, uy, 0.01f)
    }

    @Test
    fun `turning settles on 15 degree steps when it's close`() {
        assertEquals(15, flat.turnedTo(Math.toRadians(16.5).toFloat()).degrees)
        assertEquals(19, flat.turnedTo(Math.toRadians(19.0).toFloat()).degrees)
        assertEquals(-90, flat.turnedTo(Math.toRadians(-91.0).toFloat()).degrees)
        assertEquals(180, kotlin.math.abs(flat.turnedTo((PI + 0.02).toFloat()).degrees))
        assertEquals(0f, InkRulers.normal((4 * PI).toFloat()), 1e-4f)
    }

    @Test
    fun `a line along it is straight and kept where it can be reached`() {
        val pts = InkRulers.line(100f to 100f, 400f to 500f)
        assertEquals(100f, pts.first().x, 0f)
        assertEquals(500f, pts.last().y, 0.01f)
        val len = hypot(300f, 400f)
        assertTrue(pts.size in 2..(len / 6f).toInt() + 2)
        // Every point on the line between its ends.
        assertTrue(pts.all { kotlin.math.abs((it.y - 100f) * 300f - (it.x - 100f) * 400f) < 1f })
        assertEquals(1000f, InkRulers.keep(flat.copy(cx = 1400f, cy = -50f), 1000f, 1414f).cx, 0f)
        assertEquals(0f, InkRulers.keep(flat.copy(cx = 1400f, cy = -50f), 1000f, 1414f).cy, 0f)
    }
}
