package app.localmind.assistant.domain.strokes

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * (1.93) Stroke order. Each character's strokes come from Make Me a Hanzi (built from Arphic's
 * free fonts, Arphic Public License): each stroke an outline (an SVG path) and a median, the line
 * a brush follows, in stroke order. Coordinates are on a 1024 square with y pointing up and the
 * top at 900. Plain Kotlin, so it's tested on the computer; drawing is the app's.
 */

/** One drawing step of an outline, in the data's coordinates. */
sealed interface Seg {
    data class Move(val x: Float, val y: Float) : Seg
    data class Line(val x: Float, val y: Float) : Seg
    data class Quad(val x1: Float, val y1: Float, val x: Float, val y: Float) : Seg
    data class Cubic(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val x: Float, val y: Float) : Seg
    data object Close : Seg
}

/** A character's strokes, in order: each [outlines] entry with its [medians] line. */
data class CharStrokes(val char: String, val outlines: List<List<Seg>>, val medians: List<List<Pair<Int, Int>>>) {
    val count: Int get() = outlines.size
}

object Strokes {
    /** The data's square, and where its top sits (y runs up from -124 to 900). */
    const val SIZE = 1024f
    const val TOP = 900f
    private const val MAX_POINTS = 2_000

    private val json = Json { ignoreUnknownKeys = true }
    private val PATHS = ListSerializer(String.serializer())
    private val MEDIANS = ListSerializer(ListSerializer(ListSerializer(Int.serializer())))

    /** The data file a character is in: its code point's block ("59" for 好). */
    fun shardOf(c: String): String? {
        val cp = c.codePointAtOrNull() ?: return null
        return "%02x".format(cp shr 8)
    }

    private fun String.codePointAtOrNull(): Int? = if (isEmpty()) null else codePointAt(0)

    /** Whether [c] is a character that could have strokes (a CJK ideograph). */
    /** (2.63) Hiragana or katakana: their strokes come from KanjiVG (assets/strokes-ja). */
    fun isKana(c: String): Boolean {
        val cp = c.codePointAtOrNull() ?: return false
        return cp in 0x3041..0x30FA
    }

    fun isHan(c: String): Boolean {
        val cp = c.codePointAtOrNull() ?: return false
        return Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN
    }

    /** A data line ("好\t[paths]\t[medians]") for [char], or null if the line isn't one. */
    fun parseLine(line: String, char: String): CharStrokes? {
        if (!line.startsWith(char + "\t")) return null
        val parts = line.split('\t')
        if (parts.size != 3) return null
        return runCatching {
            val paths = json.decodeFromString(PATHS, parts[1])
            val medians = json.decodeFromString(MEDIANS, parts[2])
            if (paths.isEmpty() || paths.size != medians.size) return null
            val outlines = paths.map { parsePath(it) ?: return null }
            CharStrokes(char, outlines, medians.map { m -> m.mapNotNull { pt -> if (pt.size == 2) pt[0] to pt[1] else null } })
        }.getOrNull()
    }

    /** An SVG path of M, L, Q, C and Z with absolute numbers, as segments; null if it's anything else. */
    fun parsePath(d: String): List<Seg>? {
        val tokens = d.trim().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
        val out = ArrayList<Seg>()
        var i = 0
        fun num(): Float = tokens.getOrNull(i++)?.toFloatOrNull() ?: throw IllegalArgumentException()
        return try {
            var cmd = ' '
            while (i < tokens.size) {
                val t = tokens[i]
                if (t.length == 1 && t[0].isLetter()) {
                    cmd = t[0]
                    i++
                }
                when (cmd) {
                    'M' -> out += Seg.Move(num(), num())
                    'L' -> out += Seg.Line(num(), num())
                    'Q' -> out += Seg.Quad(num(), num(), num(), num())
                    'C' -> out += Seg.Cubic(num(), num(), num(), num(), num(), num())
                    'Z' -> {
                        out += Seg.Close
                        cmd = ' '
                    }
                    else -> return null
                }
                if (out.size > MAX_POINTS) return null
            }
            out.takeIf { it.isNotEmpty() && it.first() is Seg.Move }
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /**
     * (1.94) Whether a stroke you drew ([drawn], in the data's coordinates) is this stroke: it
     * starts at the right end, follows the median closely on average, and is about as long.
     * Forgiving on purpose: it checks the order and direction, not your handwriting.
     */
    fun matches(drawn: List<Pair<Float, Float>>, median: List<Pair<Int, Int>>, tolerance: Float = 150f): Boolean {
        if (drawn.size < 2 || median.size < 2) return false
        val m = median.map { it.first.toFloat() to it.second.toFloat() }
        val lenDrawn = pathLength(drawn)
        val lenMedian = pathLength(m)
        // A dot-like stroke (a short dab) is judged by where it is, not its length.
        if (lenMedian > 120f && (lenDrawn < lenMedian * 0.4f || lenDrawn > lenMedian * 2.5f)) return false
        if (dist(drawn.first(), m.first()) > dist(drawn.first(), m.last()) + 40f) return false
        val a = resample(drawn, 16)
        val b = resample(m, 16)
        val average = a.zip(b).map { (p, q) -> dist(p, q) }.average().toFloat()
        return average <= tolerance
    }

    private fun dist(a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        val dx = a.first - b.first
        val dy = a.second - b.second
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun pathLength(p: List<Pair<Float, Float>>): Float = p.zipWithNext().sumOf { (a, b) -> dist(a, b).toDouble() }.toFloat()

    /** [n] points evenly spaced along [p]. */
    fun resample(p: List<Pair<Float, Float>>, n: Int): List<Pair<Float, Float>> {
        val total = pathLength(p)
        if (total == 0f) return List(n) { p.first() }
        val out = ArrayList<Pair<Float, Float>>(n)
        val step = total / (n - 1)
        var walked = 0f
        var i = 0
        for (k in 0 until n) {
            val goal = step * k
            while (i < p.size - 2 && walked + dist(p[i], p[i + 1]) < goal) {
                walked += dist(p[i], p[i + 1])
                i++
            }
            val seg = dist(p[i], p[i + 1])
            val t = if (seg > 0f) ((goal - walked) / seg).coerceIn(0f, 1f) else 0f
            out += (p[i].first + (p[i + 1].first - p[i].first) * t) to (p[i].second + (p[i + 1].second - p[i].second) * t)
        }
        return out
    }

    /** The length of a median line, for timing a stroke's drawing by its length. */
    fun length(median: List<Pair<Int, Int>>): Float = median.zipWithNext().sumOf { (a, b) ->
        val dx = (b.first - a.first).toDouble()
        val dy = (b.second - a.second).toDouble()
        kotlin.math.sqrt(dx * dx + dy * dy)
    }.toFloat()
}
