package app.localmind.assistant.domain.ink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * (2.73) The notepad's second set of tools, as plain rules: rubbing out part of a stroke, turning
 * and sizing a selection, a line held still that straightens, and colours by hue.
 */
object InkTools {
    // --- the eraser, part of a stroke ---------------------------------------------------------

    /** How the eraser works: whole strokes it touches (as before), or only the part under it. */
    enum class EraseMode(val label: String) { WHOLE("Whole strokes"), PART("Part") }

    /** The eraser's size, in screen dp (so it feels the same at any zoom). */
    enum class EraserSize(val label: String, val dp: Float) { SMALL("S", 6f), MEDIUM("M", 12f), LARGE("L", 24f) }

    /**
     * [s] with what's inside the circle at (x, y) of [radius] rubbed out: the pieces outside it, in
     * order. A piece needs two points or more; each piece's times start again from 0. [s] itself
     * comes back (the same object) when the circle doesn't touch it.
     */
    fun erasePart(s: InkStroke, x: Float, y: Float, radius: Float): List<InkStroke> {
        if (!InkGeometry.touches(s, x, y, radius)) return listOf(s)
        // (2.76) A filled shape rubbed inside but not on its line keeps its line, and loses its fill.
        val line = s.copy(filled = false)
        if (s.filled && !InkGeometry.touches(line, x, y, radius)) return listOf(line)
        val reach = radius + s.size / 2
        val pieces = ArrayList<InkStroke>()
        var run = ArrayList<InkPoint>()
        fun close() {
            if (run.size >= 2) {
                val t0 = run.first().t
                pieces += s.copy(points = run.map { it.copy(t = it.t - t0) }, filled = false)
            }
            run = ArrayList()
        }
        val pts = s.points
        for (i in pts.indices) {
            val p = pts[i]
            val inside = hypot(p.x - x, p.y - y) <= reach
            if (inside) {
                close()
                continue
            }
            // A segment that passes through the circle with both ends outside is cut too.
            if (run.isNotEmpty()) {
                val q = run.last()
                if (InkGeometry.distanceToSegment(x, y, q.x, q.y, p.x, p.y) <= reach) close()
            }
            run += p
        }
        close()
        return pieces
    }

    // --- turning and sizing a selection -------------------------------------------------------

    /** A selection's change about ([cx], [cy]): sized by [scale], turned by [radians], mirrored left to right when [flipX], top to bottom when [flipY]. */
    data class Turn(val cx: Float, val cy: Float, val scale: Float = 1f, val radians: Float = 0f, val flipX: Boolean = false, val flipY: Boolean = false) {
        val isNone: Boolean get() = scale == 1f && radians == 0f && !flipX && !flipY
    }

    const val MIN_SCALE = 0.1f
    const val MAX_SCALE = 10f

    fun turned(s: InkStroke, t: Turn): InkStroke {
        val k = t.scale.coerceIn(MIN_SCALE, MAX_SCALE)
        val c = cos(t.radians)
        val sn = sin(t.radians)
        val points = s.points.map { p ->
            var dx = (p.x - t.cx) * k
            var dy = (p.y - t.cy) * k
            if (t.flipX) dx = -dx
            if (t.flipY) dy = -dy
            val orientation = when {
                p.orientation < 0f -> p.orientation
                else -> {
                    var o = p.orientation + t.radians
                    if (t.flipX) o = (PI - o).toFloat()
                    if (t.flipY) o = (-o)
                    (((o % TWO_PI) + TWO_PI) % TWO_PI)
                }
            }
            p.copy(x = t.cx + dx * c - dy * sn, y = t.cy + dx * sn + dy * c, orientation = orientation)
        }
        return s.copy(points = points, size = (s.size * k).coerceIn(0.1f, InkCodec.MAX_SIZE))
    }

    private val TWO_PI = (2 * PI).toFloat()

    /** The scale a corner handle dragged from ([fromX], [fromY]) to ([toX], [toY]) gives, about the box's centre. */
    fun scaleFrom(cx: Float, cy: Float, fromX: Float, fromY: Float, toX: Float, toY: Float): Float {
        val before = hypot(fromX - cx, fromY - cy)
        if (before < 1f) return 1f
        return (hypot(toX - cx, toY - cy) / before).coerceIn(MIN_SCALE, MAX_SCALE)
    }

    /** The turn the top handle dragged from (fromX, fromY) to (toX, toY) gives, snapped to 15° when within 3° of it. */
    fun angleFrom(cx: Float, cy: Float, fromX: Float, fromY: Float, toX: Float, toY: Float): Float {
        val a = atan2(toY - cy, toX - cx) - atan2(fromY - cy, fromX - cx)
        val deg = Math.toDegrees(a.toDouble())
        val snapped = (deg / 15).roundToInt() * 15.0
        return Math.toRadians(if (abs(deg - snapped) <= 3) snapped else deg).toFloat()
    }

    // --- hold still to straighten -------------------------------------------------------------

    /** What a held stroke became: [kind] from ([x0], [y0]) to ([x1], [y1]), as Shapes draws it. */
    data class Straight(val kind: ShapeKind, val x0: Float, val y0: Float, val x1: Float, val y1: Float)

    /**
     * A hand-drawn line, box or circle recognised from its points, or null when it's none of them
     * (then it stays as drawn). A line: no point strays more than 8 % of its length from the
     * straight line between its ends. A box or an oval: the stroke comes back near its start, and
     * the points sit closer to the one than to the other.
     */
    fun straighten(points: List<InkPoint>): Straight? {
        if (points.size < 3) return null
        val a = points.first()
        val b = points.last()
        val length = points.zipWithNext { p, q -> hypot(q.x - p.x, q.y - p.y) }.sum()
        if (length < 12f) return null
        val chord = hypot(b.x - a.x, b.y - a.y)
        if (chord >= length * 0.8f) {
            val worst = points.maxOf { InkGeometry.distanceToSegment(it.x, it.y, a.x, a.y, b.x, b.y) }
            return if (worst <= chord * 0.08f) Straight(ShapeKind.LINE, a.x, a.y, b.x, b.y) else null
        }
        if (chord > length * 0.2f) return null
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var bt = -Float.MAX_VALUE
        for (p in points) { l = min(l, p.x); t = min(t, p.y); r = max(r, p.x); bt = max(bt, p.y) }
        val w = r - l
        val h = bt - t
        if (w < 8f || h < 8f) return null
        val cx = (l + r) / 2
        val cy = (t + bt) / 2
        // Mean distance to the box's sides, and to the oval inside it (radially, as a fraction).
        val boxError = points.map { p -> min(min(abs(p.x - l), abs(p.x - r)), min(abs(p.y - t), abs(p.y - bt))) }.average()
        val ovalError = points.map { p ->
            val nx = (p.x - cx) / (w / 2)
            val ny = (p.y - cy) / (h / 2)
            abs(hypot(nx, ny) - 1f) * min(w, h) / 2
        }.average()
        val size = min(w, h)
        val best = min(boxError, ovalError)
        if (best > size * 0.12) return null
        return Straight(if (boxError < ovalError) ShapeKind.RECT else ShapeKind.ELLIPSE, l, t, r, bt)
    }

    // --- colours --------------------------------------------------------------------------------

    /** Hue (0 to 360), saturation and value (0 to 1) as an opaque ARGB colour. */
    fun hsv(h: Float, s: Float, v: Float): Int {
        val hh = ((h % 360f) + 360f) % 360f / 60f
        val c = v.coerceIn(0f, 1f) * s.coerceIn(0f, 1f)
        val x = c * (1 - abs(hh % 2 - 1))
        val m = v.coerceIn(0f, 1f) - c
        val (r, g, b) = when (hh.toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        fun ch(f: Float) = ((f + m) * 255).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    /** [argb] as hue, saturation and value. */
    fun toHsv(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        val h = when {
            d == 0f -> 0f
            mx == r -> 60f * (((g - b) / d) % 6f)
            mx == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return Triple(h, if (mx == 0f) 0f else d / mx, mx)
    }

    /** "#2F5DB3" for an opaque colour. */
    fun hex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

    /** An opaque colour from "#2F5DB3", "2f5db3" or "#25B" (alpha is set by opacity, not here), or null. */
    fun parseHex(text: String): Int? {
        val t = text.trim().removePrefix("#")
        val six = when {
            t.length == 3 && t.all { it.isHex() } -> t.map { "$it$it" }.joinToString("")
            t.length == 6 && t.all { it.isHex() } -> t
            else -> return null
        }
        return (0xFF shl 24) or six.toInt(16)
    }

    private fun Char.isHex() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

    /** The recent colours with [argb] first, each once, at most [MAX_RECENT]. */
    fun remember(recent: List<Int>, argb: Int): List<Int> = (listOf(argb or (0xFF shl 24)) + recent.filter { (it or (0xFF shl 24)) != (argb or (0xFF shl 24)) }).take(MAX_RECENT)

    const val MAX_RECENT = 8

    /** A stroke's width: its tool's at Medium, times [scale] (the width slider, 0.3 to 4). */
    fun width(tool: InkTool, scale: Float): Float = InkRules.baseSize(tool) * scale.coerceIn(MIN_WIDTH, MAX_WIDTH)

    const val MIN_WIDTH = 0.3f
    const val MAX_WIDTH = 4f
}
