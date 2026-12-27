package app.localmind.assistant.domain.ink

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A box in page units. */
data class InkBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun contains(x: Float, y: Float, pad: Float = 0f): Boolean =
        x >= left - pad && x <= right + pad && y >= top - pad && y <= bottom + pad

    fun moved(dx: Float, dy: Float) = InkBox(left + dx, top + dy, right + dx, bottom + dy)
}

/**
 * (2.21) Where strokes are, worked out on their points: what the eraser touches, what a lasso
 * holds, moving a selection, and the points of a drawn shape.
 */
object InkGeometry {

    fun bounds(s: InkStroke): InkBox {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (p in s.points) {
            l = min(l, p.x); t = min(t, p.y); r = max(r, p.x); b = max(b, p.y)
        }
        val half = s.size / 2
        return InkBox(l - half, t - half, r + half, b + half)
    }

    fun bounds(strokes: List<InkStroke>): InkBox? {
        if (strokes.isEmpty()) return null
        return strokes.map(::bounds).reduce { a, b -> InkBox(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom)) }
    }

    /** Distance from (px, py) to the segment (ax, ay)–(bx, by). */
    fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        if (len2 == 0f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }

    /** True if a circle of [radius] at (x, y) touches the stroke's line. */
    fun touches(s: InkStroke, x: Float, y: Float, radius: Float): Boolean {
        val reach = radius + s.size / 2
        if (!bounds(s).contains(x, y, radius)) return false
        val pts = s.points
        if (pts.size == 1) return hypot(x - pts[0].x, y - pts[0].y) <= reach
        // (2.76) A filled shape is touched anywhere inside it, not only on its line.
        if (s.filled && inside(x, y, outline(s))) return true
        for (i in 1 until pts.size) {
            if (distanceToSegment(x, y, pts[i - 1].x, pts[i - 1].y, pts[i].x, pts[i].y) <= reach) return true
        }
        return false
    }

    /** The indices of [strokes] the eraser at (x, y) touches. */
    fun touched(strokes: List<InkStroke>, x: Float, y: Float, radius: Float): Set<Int> =
        strokes.indices.filterTo(HashSet()) { touches(strokes[it], x, y, radius) }

    /** (2.76) A stroke's points as a polygon (x0, y0, x1, y1…), for a filled shape's inside. */
    fun outline(s: InkStroke): FloatArray {
        val out = FloatArray(s.points.size * 2)
        s.points.forEachIndexed { i, p -> out[2 * i] = p.x; out[2 * i + 1] = p.y }
        return out
    }

    /** Even-odd rule; [polygon] is x0, y0, x1, y1… */
    fun inside(x: Float, y: Float, polygon: FloatArray): Boolean {
        val n = polygon.size / 2
        if (n < 3) return false
        var inside = false
        var j = n - 1
        for (i in 0 until n) {
            val xi = polygon[2 * i]; val yi = polygon[2 * i + 1]
            val xj = polygon[2 * j]; val yj = polygon[2 * j + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    /** The strokes a lasso holds: most of their points (60 %) inside it. */
    fun lassoed(strokes: List<InkStroke>, polygon: FloatArray): Set<Int> {
        if (polygon.size < 6) return emptySet()
        return strokes.indices.filterTo(HashSet()) { i ->
            val pts = strokes[i].points
            val inCount = pts.count { inside(it.x, it.y, polygon) }
            inCount * 10 >= pts.size * 6
        }
    }

    fun moved(s: InkStroke, dx: Float, dy: Float): InkStroke =
        s.copy(points = s.points.map { it.copy(x = it.x + dx, y = it.y + dy) })

    /** [dx], [dy] cut down so the selection's box stays on the page ((2.76) [pageW] × [pageH]). */
    fun keepOnPage(box: InkBox, dx: Float, dy: Float, pageW: Float = InkRules.PAGE_W, pageH: Float = InkRules.PAGE_H): Pair<Float, Float> {
        // A box bigger than the page (or already off it) moves freely rather than jumping.
        val x = if (box.left >= 0f && box.right <= pageW) dx.coerceIn(-box.left, pageW - box.right) else dx
        val y = if (box.top >= 0f && box.bottom <= pageH) dy.coerceIn(-box.top, pageH - box.bottom) else dy
        return x to y
    }

    /**
     * A shape from (x0, y0) to (x1, y1) as a stroke's points, one every 8 ms so it draws like a
     * steady hand. An arrow's head goes out and back along each side.
     */
    fun shapePoints(kind: ShapeKind, x0: Float, y0: Float, x1: Float, y1: Float): List<InkPoint> {
        val corners: List<Pair<Float, Float>> = when (kind) {
            ShapeKind.LINE -> listOf(x0 to y0, x1 to y1)
            ShapeKind.ARROW -> {
                val len = hypot(x1 - x0, y1 - y0)
                val head = min(36f, len * 0.3f)
                val angle = atan2(y1 - y0, x1 - x0)
                val a1 = angle + PI.toFloat() * 5 / 6
                val a2 = angle - PI.toFloat() * 5 / 6
                listOf(
                    x0 to y0, x1 to y1,
                    (x1 + head * cos(a1)) to (y1 + head * sin(a1)), x1 to y1,
                    (x1 + head * cos(a2)) to (y1 + head * sin(a2))
                )
            }
            ShapeKind.RECT -> listOf(x0 to y0, x1 to y0, x1 to y1, x0 to y1, x0 to y0)
            ShapeKind.ELLIPSE -> {
                val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
                val rx = (x1 - x0) / 2; val ry = (y1 - y0) / 2
                (0..64).map { i ->
                    val a = 2 * PI * i / 64 - PI / 2
                    (cx + rx * cos(a).toFloat()) to (cy + ry * sin(a).toFloat())
                }
            }
        }
        // Straight sides are filled in every few units so the stroke's shape follows them evenly.
        val out = ArrayList<InkPoint>()
        var t = 0
        for (i in corners.indices) {
            val (bx, by) = corners[i]
            if (i == 0) {
                out += InkPoint(bx, by, t)
                continue
            }
            val (ax, ay) = corners[i - 1]
            val steps = (hypot(bx - ax, by - ay) / 6f).toInt().coerceIn(1, 200)
            for (k in 1..steps) {
                t += 8
                val f = k.toFloat() / steps
                out += InkPoint(ax + (bx - ax) * f, ay + (by - ay) * f, t)
            }
        }
        return out
    }
}
