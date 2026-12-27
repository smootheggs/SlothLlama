package app.localmind.assistant.domain.ink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * (2.79) The ruler: a straightedge lying on the page, [length] long and [WIDTH] wide, centred on
 * ([cx], [cy]) and turned by [angle] (radians, clockwise on screen). A finger moves it and two
 * turn it; a pen that starts close to one of its two long edges draws a straight line along that
 * edge. It's a guide: never saved in the drawing, never in its pictures.
 */
data class Ruler(val cx: Float, val cy: Float, val angle: Float = 0f, val length: Float = 800f) {
    private val dx: Float get() = cos(angle)
    private val dy: Float get() = sin(angle)

    /** The ruler's position along itself and across it for (x, y): along from its centre, across from its middle line. */
    fun local(x: Float, y: Float): Pair<Float, Float> {
        val rx = x - cx
        val ry = y - cy
        return (rx * dx + ry * dy) to (-rx * dy + ry * dx)
    }

    /** The page point at [along], [across] in the ruler's own terms. */
    fun point(along: Float, across: Float): Pair<Float, Float> = (cx + along * dx - across * dy) to (cy + along * dy + across * dx)

    /** True when (x, y) is on the ruler itself (where a finger picks it up). */
    fun holds(x: Float, y: Float, pad: Float = 0f): Boolean {
        val (a, c) = local(x, y)
        return abs(a) <= length / 2 + pad && abs(c) <= WIDTH / 2 + pad
    }

    /**
     * The edge (-1 the upper, 1 the lower, as the ruler lies unturned) a pen at (x, y) is drawing
     * along: within [reach] of it, outside the ruler or just inside it, and along its length.
     * Null when it's not near either.
     */
    fun edgeNear(x: Float, y: Float, reach: Float): Int? {
        val (a, c) = local(x, y)
        if (abs(a) > length / 2 + reach) return null
        val half = WIDTH / 2
        return when {
            abs(c + half) <= reach -> -1
            abs(c - half) <= reach -> 1
            else -> null
        }
    }

    /** (x, y) moved onto [edge], kept within the ruler's length. */
    fun onEdge(edge: Int, x: Float, y: Float): Pair<Float, Float> {
        val (a, _) = local(x, y)
        return point(a.coerceIn(-length / 2, length / 2), edge * WIDTH / 2)
    }

    fun moved(dx: Float, dy: Float) = copy(cx = cx + dx, cy = cy + dy)

    /** Turned to [to], landing on a 15° step when it's within [SNAP] of one. */
    fun turnedTo(to: Float): Ruler = copy(angle = InkRulers.snap(to))

    /** The angle in whole degrees, -180 to 180, for the label while it turns. */
    val degrees: Int get() = Math.toDegrees(InkRulers.normal(angle).toDouble()).roundToInt()

    companion object {
        const val WIDTH = 64f
        /** A tick every 10 units, a longer one every 50. */
        const val TICK = 10f
    }
}

object InkRulers {
    private const val STEP = (PI / 12).toFloat()
    /** Within 2.5° of a 15° step, the ruler settles on it. */
    val SNAP = Math.toRadians(2.5).toFloat()

    /** Where the ruler first lies on a page [w] × [h]: across it, a third of the way down, flat. */
    fun start(w: Float, h: Float) = Ruler(w / 2, h / 3, 0f, w * 0.8f)

    /** [a] between -π and π. */
    fun normal(a: Float): Float {
        var v = a % (2 * PI).toFloat()
        if (v > PI) v -= (2 * PI).toFloat()
        if (v < -PI) v += (2 * PI).toFloat()
        return v
    }

    fun snap(a: Float): Float {
        val n = normal(a)
        val step = (n / STEP).roundToInt() * STEP
        return if (abs(n - step) <= SNAP) step else n
    }

    /** The angle of the line from (x0, y0) to (x1, y1). */
    fun angleOf(x0: Float, y0: Float, x1: Float, y1: Float): Float = atan2(y1 - y0, x1 - x0)

    /** The ruler kept where it can still be reached: its centre on the page [w] × [h]. */
    fun keep(r: Ruler, w: Float, h: Float): Ruler = r.copy(cx = r.cx.coerceIn(0f, w), cy = r.cy.coerceIn(0f, h))

    /** The points of a straight stroke from [a] to [b] along an edge, a point every few units, timed like a steady hand. */
    fun line(a: Pair<Float, Float>, b: Pair<Float, Float>): List<InkPoint> {
        val len = hypot(b.first - a.first, b.second - a.second)
        val n = (len / 6f).toInt().coerceIn(1, 2000)
        return (0..n).map { i ->
            val t = i / n.toFloat()
            InkPoint(a.first + (b.first - a.first) * t, a.second + (b.second - a.second) * t, i * 8)
        }
    }
}
