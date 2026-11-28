package app.localmind.assistant.domain.calc

import app.localmind.assistant.domain.math.AngleUnit
import app.localmind.assistant.domain.math.MathContext
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.domain.math.MathError
import app.localmind.assistant.domain.math.MathSyntax
import app.localmind.assistant.domain.math.Node
import app.localmind.assistant.domain.math.Statement
import app.localmind.assistant.domain.math.UserFunction
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * (1.57) Graphing: the curves, where to draw them, the points worth a dot, slope, area and the
 * table. Plain arithmetic on the number engine, so it's checked off the tablet; the screen only
 * draws what this works out.
 */

/** A curve as typed: "sin x", "x²⁄4 − a", "g(x) = f(x) + 1". */
@Serializable
data class GraphFn(val id: Int, val text: String, val shown: Boolean = true)

/** A letter in a curve that isn't x: a value with a slider. */
@Serializable
data class GraphSlider(val name: String, val value: Double = 1.0, val min: Double = -5.0, val max: Double = 5.0)

/** The part of the plane in view. [yMin]/[yMax] null: as tall as the width, for the screen's shape. */
@Serializable
data class GraphView(val xMin: Double = -6.0, val xMax: Double = 6.0, val yMin: Double? = null, val yMax: Double? = null)

@Serializable
data class GraphSaved(
    val functions: List<GraphFn> = listOf(GraphFn(1, "sin x")),
    val sliders: List<GraphSlider> = emptyList(),
    val view: GraphView = GraphView()
)

/** A curve read and ready: its name ("f"), what to draw, or why it can't be drawn. */
class Plot(val fn: GraphFn, val index: Int, val name: String, val curve: MathEngine.Curve?, val error: String?, val letters: Set<String>) {
    val drawable: Boolean get() = curve != null && fn.shown
}

/** A dot worth showing. [b]: the second curve's index, for a crossing. */
data class Poi(val kind: Kind, val x: Double, val y: Double, val a: Int, val b: Int? = null) {
    enum class Kind(val label: String) { ROOT("crosses 0"), MAX("highest nearby"), MIN("lowest nearby"), Y_AXIS("meets the y-axis"), CROSSING("curves meet") }
}

/** The y range of a view on a screen of this shape. */
data class Window(val xMin: Double, val xMax: Double, val yMin: Double, val yMax: Double) {
    val width get() = xMax - xMin
    val height get() = yMax - yMin
}

object Graph {
    const val MAX_FUNCTIONS = 8
    const val MAX_SLIDERS = 8
    const val MAX_POIS = 60
    private val NAMES = listOf("f", "g", "h", "p", "q", "r", "u", "w")

    /**
     * (1.60) A recognisable exact form for [v], when it matches one to 9 digits: a multiple of π
     * (−3π/4), of √2, √3 or √5 (2√2, √3/2), or a small fraction (1/3). Null otherwise. Shown as
     * "looks like", since the number itself was found by sampling and stepping.
     */
    fun closedForm(v: Double): String? {
        if (!v.isFinite() || v == 0.0 || abs(v) > 1e4) return null
        fun close(c: Double) = abs(v - c) <= 1e-9 * maxOf(1.0, abs(v))
        fun ratio(p: Int, q: Int, unit: String): String {
            val sign = if (p < 0) "−" else ""
            val top = when {
                unit.isEmpty() -> "${abs(p)}"
                abs(p) == 1 -> unit
                else -> "${abs(p)}$unit"
            }
            return if (q == 1) sign + top else "$sign$top/$q"
        }
        fun gcd(a: Int, b: Int): Int = if (b == 0) abs(a) else gcd(b, a % b)
        val units = listOf(Math.PI to "π", kotlin.math.sqrt(2.0) to "√2", kotlin.math.sqrt(3.0) to "√3", kotlin.math.sqrt(5.0) to "√5")
        for ((u, name) in units) {
            for (q in 1..12) {
                val p = kotlin.math.round(v / u * q)
                if (p == 0.0 || abs(p) > 96 || gcd(p.toInt(), q) != 1) continue
                if (close(p * u / q)) return ratio(p.toInt(), q, name)
            }
        }
        if (v == kotlin.math.floor(v)) return null
        for (q in 2..12) {
            val p = kotlin.math.round(v * q)
            if (p != 0.0 && abs(p) <= 999 && gcd(p.toInt(), q) == 1 && close(p / q)) return ratio(p.toInt(), q, "")
        }
        return null
    }

    /** "−2.35619 (−3π/4)": a number with its exact form when it has one. */
    fun withForm(v: Double, digits: Int = 6): String = MathEngine.format(v, digits) + (closedForm(v)?.let { " ($it)" } ?: "")

    /** (1.60) A view that can't be drawn (zero or negative width, ∞, NaN: a damaged save) is the standard one. */
    fun usable(v: GraphView): GraphView {
        val w = v.xMax - v.xMin
        val ok = v.xMin.isFinite() && v.xMax.isFinite() && w > MIN_WIDTH && w < MAX_WIDTH &&
            (v.yMin == null || v.yMax == null || (v.yMin.isFinite() && v.yMax.isFinite() && v.yMax - v.yMin > MIN_WIDTH))
        return if (ok) v else GraphView()
    }

    private const val MIN_WIDTH = 1e-9
    private const val MAX_WIDTH = 1e12

    fun window(view: GraphView, aspect: Double): Window {
        val v = usable(view)
        val w = v.xMax - v.xMin
        if (v.yMin != null && v.yMax != null && v.yMax > v.yMin) return Window(v.xMin, v.xMax, v.yMin, v.yMax)
        val half = w * aspect / 2
        return Window(v.xMin, v.xMax, -half, half)
    }

    /** Reads every curve. Curves can use each other by name (g(x) = f(x) + 1) and letters other than x become sliders. */
    fun plots(saved: GraphSaved, degrees: Boolean): List<Plot> {
        val read = saved.functions.mapIndexed { i, fn ->
            fn to runCatching { MathSyntax.read(fn.text) }
        }
        val defined = read.mapNotNull { (_, r) -> (r.getOrNull() as? Statement.Define)?.name }.toSet()
        // (1.61) A curve written without a name gets one (f, g, h…) and can be used by it, as in
        // Desmos: with sin x as f, f'(x) draws its slope.
        var auto = 0
        val autoNames = read.mapIndexedNotNull { i, (_, r) ->
            if (r.getOrNull() is Statement.Expression) i to NAMES.filter { it !in defined }.getOrElse(auto++) { "f$i" } else null
        }.toMap()
        // Read again now the names are known, so g(x) = f(x)·2 calls f rather than multiplying.
        val statements = read.map { (fn, _) -> fn to runCatching { MathSyntax.read(fn.text, defined + autoNames.values + "x") } }
        val functions = statements.mapIndexedNotNull { i, (_, r) ->
            when (val st = r.getOrNull()) {
                is Statement.Define -> st.takeIf { it.params == listOf("x") }?.let { it.name to UserFunction(it.name, it.params, it.body) }
                is Statement.Expression -> autoNames[i]?.let { it to UserFunction(it, listOf("x"), st.node) }
                else -> null
            }
        }.toMap()
        val ctx = MathContext(
            angle = if (degrees) AngleUnit.DEGREES else AngleUnit.RADIANS,
            values = saved.sliders.associate { it.name to it.value },
            functions = functions
        )
        var unnamed = 0
        return statements.mapIndexed { i, (fn, r) ->
            val s = r.getOrElse { e -> return@mapIndexed Plot(fn, i, NAMES.getOrElse(i) { "f$i" }, null, (e as? MathError)?.message ?: "Can't read that", emptySet()) }
            val (name, node) = when (s) {
                is Statement.Define -> if (s.params != listOf("x")) {
                    return@mapIndexed Plot(fn, i, s.name, null, "A curve is drawn against x: write ${s.name}(x) = …", emptySet())
                } else s.name to s.body
                is Statement.Assign -> if (s.name == "y") ("y" to s.node) else {
                    return@mapIndexed Plot(fn, i, s.name, null, "${s.name} = … sets a value; write it as a slider, or y = … for a curve", emptySet())
                }
                is Statement.Expression -> NAMES.filter { it !in defined }.getOrElse(unnamed++) { "f$i" } to s.node
                is Statement.Equation -> return@mapIndexed Plot(fn, i, "", null, "Curves like x² + y² = 4 come later: for now write y = …", emptySet())
            }
            val letters = letters(node, functions.keys)
            Plot(fn, i, name, MathEngine.curveOf(node, ctx), null, letters)
        }
    }

    /** The letters in [n] that aren't x, a constant or a function: these get sliders. */
    fun letters(n: Node, functions: Set<String>): Set<String> {
        val out = mutableSetOf<String>()
        fun walk(m: Node, bound: Set<String>) {
            when (m) {
                is Node.Name -> if (m.name != "x" && m.name !in MathSyntax.CONSTANTS && m.name !in functions && m.name !in bound) out += m.name
                is Node.Neg -> walk(m.x, bound)
                is Node.Bin -> { walk(m.a, bound); walk(m.b, bound) }
                is Node.Percent -> walk(m.x, bound)
                is Node.Factorial -> walk(m.x, bound)
                is Node.Degrees -> walk(m.x, bound)
                // (1.61) The letter a slope or an area works in is its own, not a slider:
                // integral(t², t, 0, x) needs no t.
                is Node.Call -> {
                    val letter = when {
                        m.name == "deriv" && m.args.size >= 2 -> (m.args[1] as? Node.Name)?.name
                        m.name == "integral" && m.args.size == 4 -> (m.args[1] as? Node.Name)?.name
                        else -> null
                    }
                    if (letter == null) m.args.forEach { walk(it, bound) }
                    else m.args.forEachIndexed { i, a -> if (i == 0) walk(a, bound + letter) else if (i != 1) walk(a, bound) }
                }
                is Node.Num -> Unit
            }
        }
        walk(n, emptySet())
        return out
    }

    /** The sliders the curves need: the ones kept, plus a new one (at 1) for each new letter. */
    fun sliders(saved: GraphSaved, plots: List<Plot>): List<GraphSlider> {
        val needed = plots.flatMap { it.letters }.distinct().take(MAX_SLIDERS)
        return needed.map { n -> saved.sliders.firstOrNull { it.name == n } ?: GraphSlider(n) }
    }

    // --- drawing ---

    /**
     * The curve as pieces of line, broken where it has no value (√ of a negative) and where it
     * jumps (tan x, 1⁄(x − 1)): steep parts are sampled finer, and a jump that stays a jump however
     * fine the sampling is a break, not a near-vertical line.
     */
    fun sample(f: (Double) -> Double, w: Window, samples: Int): List<DoubleArray> {
        val pieces = mutableListOf<DoubleArray>()
        val cur = ArrayList<Double>()
        fun flush() {
            if (cur.size >= 4) pieces += cur.toDoubleArray()
            cur.clear()
        }
        fun push(x: Double, y: Double) {
            // Far outside the view, a value only needs to point the right way.
            val lim = w.height * 50
            cur += x; cur += y.coerceIn(w.yMin - lim, w.yMax + lim)
        }
        val tol = w.height / 60
        fun between(xa: Double, ya: Double, xb: Double, yb: Double, depth: Int) {
            if (abs(yb - ya) <= tol || depth == 0) {
                if (depth == 0 && abs(yb - ya) > w.height) { flush(); push(xb, yb); return }
                push(xb, yb); return
            }
            val xm = (xa + xb) / 2
            val ym = f(xm)
            if (!ym.isFinite()) {
                // A gap inside the step: end the piece at a, start again at b.
                flush(); push(xb, yb); return
            }
            between(xa, ya, xm, ym, depth - 1)
            between(xm, ym, xb, yb, depth - 1)
        }
        val n = samples.coerceIn(16, 4_000)
        var px = Double.NaN
        var py = Double.NaN
        for (i in 0..n) {
            val x = w.xMin + w.width * i / n
            val y = f(x)
            if (!y.isFinite()) { flush(); px = Double.NaN; continue }
            if (px.isNaN()) push(x, y) else between(px, py, x, y, 7)
            px = x; py = y
        }
        flush()
        return pieces
    }

    // --- points of interest ---

    /** Roots, highs and lows, where a curve meets the y-axis, and where two curves meet, in view. */
    fun points(plots: List<Plot>, w: Window, samples: Int = 400): List<Poi> {
        val out = mutableListOf<Poi>()
        val shown = plots.filter { it.drawable }
        for (p in shown) {
            val f = p.curve!!
            roots(f::invoke, w, samples).forEach { out += Poi(Poi.Kind.ROOT, it, 0.0, p.index) }
            extremes(f::invoke, w, samples).forEach { (x, max) -> out += Poi(if (max) Poi.Kind.MAX else Poi.Kind.MIN, x, f(x), p.index) }
            if (w.xMin < 0 && w.xMax > 0) f(0.0).takeIf { it.isFinite() && abs(it) > 1e-12 }?.let { out += Poi(Poi.Kind.Y_AXIS, 0.0, it, p.index) }
        }
        for (i in shown.indices) for (j in i + 1 until shown.size) {
            val a = shown[i].curve!!
            val b = shown[j].curve!!
            roots({ x -> a(x) - b(x) }, w, samples).forEach { x -> out += Poi(Poi.Kind.CROSSING, x, a(x), shown[i].index, shown[j].index) }
        }
        return out.filter { it.y.isFinite() && it.y in w.yMin - w.height..w.yMax + w.height }.take(MAX_POIS)
    }

    /** Where [f] crosses or touches 0 in view, to about 12 digits; not the jumps of an asymptote. */
    fun roots(f: (Double) -> Double, w: Window, samples: Int): List<Double> {
        val out = mutableListOf<Double>()
        val xs = DoubleArray(samples + 1) { w.xMin + w.width * it / samples }
        val ys = DoubleArray(samples + 1) { f(xs[it]) }
        val scale = w.height
        for (i in 1..samples) {
            val (ya, yb) = ys[i - 1] to ys[i]
            if (!ya.isFinite() || !yb.isFinite()) continue
            if (ya == 0.0) { out += xs[i - 1]; continue }
            if (ya * yb < 0) {
                val r = bisect(f, xs[i - 1], xs[i], ya)
                // A sign change across an asymptote isn't a root: the value there is huge, not 0.
                if (abs(f(r)) < 1e-7 * (1 + scale)) out += r
            }
        }
        if (ys.last() == 0.0) out += xs.last()
        // Touching 0 without crossing (x²): a low point of |f| at about 0.
        for (i in 1..samples - 1) {
            val (a, b, c) = Triple(abs(ys[i - 1]), abs(ys[i]), abs(ys[i + 1]))
            if (!(a.isFinite() && b.isFinite() && c.isFinite())) continue
            if (b <= a && b <= c && b < scale * 0.02 && ys[i - 1] * ys[i + 1] > 0) {
                val x = golden({ x -> abs(f(x)) }, xs[i - 1], xs[i + 1], max = false)
                if (abs(f(x)) < 1e-9 * (1 + scale) && out.none { abs(it - x) < w.width * 1e-6 }) out += x
            }
        }
        return out.distinctBy { (it / (w.width * 1e-6)).toLong() }.sorted()
    }

    /** Highs and lows in view: true for a high. */
    fun extremes(f: (Double) -> Double, w: Window, samples: Int): List<Pair<Double, Boolean>> {
        val out = mutableListOf<Pair<Double, Boolean>>()
        val xs = DoubleArray(samples + 1) { w.xMin + w.width * it / samples }
        val ys = DoubleArray(samples + 1) { f(xs[it]) }
        for (i in 1 until samples) {
            val (a, b, c) = Triple(ys[i - 1], ys[i], ys[i + 1])
            if (!(a.isFinite() && b.isFinite() && c.isFinite())) continue
            // Flat stretches (a constant) aren't highs or lows.
            if (abs(c - a) < 1e-12 * (1 + abs(b)) && abs(b - a) < 1e-12 * (1 + abs(b))) continue
            val max = b >= a && b > c || b > a && b >= c
            val min = b <= a && b < c || b < a && b <= c
            if (!max && !min) continue
            // Near a jump, a "high" is the top of an asymptote: skip.
            if (abs(b - a) > w.height || abs(c - b) > w.height) continue
            val x = golden(f, xs[i - 1], xs[i + 1], max)
            if (out.none { abs(it.first - x) < w.width * 1e-6 }) out += x to max
        }
        return out
    }

    private fun bisect(f: (Double) -> Double, a0: Double, b0: Double, fa0: Double): Double {
        var a = a0; var b = b0; var fa = fa0
        repeat(80) {
            val m = (a + b) / 2
            val fm = f(m)
            if (fm == 0.0 || !fm.isFinite()) return m
            if (fa * fm < 0) b = m else { a = m; fa = fm }
        }
        return (a + b) / 2
    }

    private val PHI = (sqrt(5.0) - 1) / 2

    /** The x of the high ([max]) or low of [f] between [a0] and [b0]. */
    private fun golden(f: (Double) -> Double, a0: Double, b0: Double, max: Boolean): Double {
        val g = if (max) { x: Double -> -f(x) } else f
        var a = a0; var b = b0
        var c = b - PHI * (b - a); var d = a + PHI * (b - a)
        var fc = g(c); var fd = g(d)
        repeat(100) {
            if (fc < fd) { b = d; d = c; fd = fc; c = b - PHI * (b - a); fc = g(c) }
            else { a = c; c = d; fc = fd; d = a + PHI * (b - a); fd = g(d) }
        }
        return (a + b) / 2
    }

    // --- slope, area, table ---

    /** The slope of [f] at [x], or NaN where it has none (a corner, a gap). */
    fun slope(f: (Double) -> Double, x: Double): Double {
        val h = 1e-5 * (1 + abs(x))
        val (l, c, r) = Triple(f(x - h), f(x), f(x + h))
        if (!l.isFinite() || !c.isFinite() || !r.isFinite()) return Double.NaN
        // From the left and from the right: at a corner (|x| at 0) they disagree, and there's no slope.
        val left = (c - l) / h
        val right = (r - c) / h
        if (abs(left - right) > 1e-3 * (1 + abs(left) + abs(right))) return Double.NaN
        return (r - l) / (2 * h)
    }

    /** ∫ of [f] from [a] to [b] by adaptive Simpson, or NaN if it has a gap or blows up on the way. */
    fun integral(f: (Double) -> Double, a: Double, b: Double): Double {
        if (a == b) return 0.0
        val fa = f(a); val fb = f(b); val m = (a + b) / 2; val fm = f(m)
        if (!fa.isFinite() || !fb.isFinite() || !fm.isFinite()) return Double.NaN
        var calls = 0
        fun simpson(a: Double, b: Double, fa: Double, fm: Double, fb: Double) = (b - a) / 6 * (fa + 4 * fm + fb)
        fun go(a: Double, b: Double, fa: Double, fm: Double, fb: Double, whole: Double, eps: Double, depth: Int): Double {
            if (++calls > 20_000) return Double.NaN
            val m = (a + b) / 2
            val lm = (a + m) / 2; val rm = (m + b) / 2
            val flm = f(lm); val frm = f(rm)
            if (!flm.isFinite() || !frm.isFinite()) return Double.NaN
            val left = simpson(a, m, fa, flm, fm)
            val right = simpson(m, b, fm, frm, fb)
            if (depth <= 0 || abs(left + right - whole) <= 15 * eps) return left + right + (left + right - whole) / 15
            return go(a, m, fa, flm, fm, left, eps / 2, depth - 1) + go(m, b, fm, frm, fb, right, eps / 2, depth - 1)
        }
        return go(a, b, fa, fm, fb, simpson(a, b, fa, fm, fb), 1e-10, 40)
    }

    /**
     * The area between curves [top] and [bottom] (the second may be null: the x-axis) around [x]:
     * between the crossings on either side of it, found in [w]. Null if there aren't two.
     */
    fun areaAround(top: (Double) -> Double, bottom: ((Double) -> Double)?, x: Double, w: Window): Triple<Double, Double, Double>? {
        val d: (Double) -> Double = if (bottom == null) top else { t -> top(t) - bottom(t) }
        val rs = roots(d, w, 400)
        val left = rs.lastOrNull { it < x } ?: return null
        val right = rs.firstOrNull { it > x } ?: return null
        val area = integral(d, left, right)
        return if (area.isFinite()) Triple(left, right, abs(area)) else null
    }

    /** A step for grid lines and the table: 1, 2 or 5 × a power of ten, about [count] across. */
    fun niceStep(span: Double, count: Int): Double {
        val raw = span / count.coerceAtLeast(1)
        if (raw <= 0 || !raw.isFinite()) return 1.0
        val p = 10.0.pow(floor(log10(raw)))
        val m = raw / p
        return p * when { m < 1.5 -> 1.0; m < 3.5 -> 2.0; m < 7.5 -> 5.0; else -> 10.0 }
    }

    /** Grid positions from [lo] to [hi] at [step]. */
    fun ticks(lo: Double, hi: Double, step: Double): List<Double> {
        if (!(step > 0) || !step.isFinite() || !lo.isFinite() || !hi.isFinite()) return emptyList()
        val first = ceil(lo / step)
        val last = floor(hi / step)
        if (last - first > 400) return emptyList()
        return (first.toLong()..last.toLong()).map { it * step }.map { if (abs(it) < step * 1e-9) 0.0 else it }
    }

    /** About a dozen x values across the view, for the table. */
    fun tableXs(w: Window): List<Double> {
        val step = niceStep(w.width, 10)
        return ticks(w.xMin, w.xMax, step).take(13)
    }

    // --- moving the view ---

    fun pan(v: GraphView, w: Window, dxUnits: Double, dyUnits: Double): GraphView =
        GraphView(v.xMin - dxUnits, v.xMax - dxUnits, w.yMin + dyUnits, w.yMax + dyUnits)

    /** Zooms by [factor] (above 1 closer) around ([cx], [cy]); kept within sane sizes. */
    fun zoom(v: GraphView, w: Window, factor: Double, cx: Double, cy: Double): GraphView {
        if (!(w.width > 0) || !(w.height > 0) || !w.width.isFinite() || !w.height.isFinite()) return GraphView()
        val f = factor.coerceIn(0.2, 5.0)
        val newWidth = (w.width / f).coerceIn(1e-6, 1e8)
        val k = newWidth / w.width
        return GraphView(cx - (cx - w.xMin) * k, cx + (w.xMax - cx) * k, cy - (cy - w.yMin) * k, cy + (w.yMax - cy) * k)
    }

    /** Keeps x, and sets y to where the curves are (the middle 90% of their values, so an asymptote doesn't flatten them). */
    fun fit(plots: List<Plot>, w: Window): GraphView {
        val ys = plots.filter { it.drawable }.flatMap { p -> (0..200).map { p.curve!!(w.xMin + w.width * it / 200) } }.filter { it.isFinite() }.sorted()
        if (ys.size < 4) return GraphView(w.xMin, w.xMax, w.yMin, w.yMax)
        var lo = ys[(ys.size * 0.05).toInt()]
        var hi = ys[(ys.size * 0.95).toInt().coerceAtMost(ys.size - 1)]
        if (hi - lo < 1e-9) { lo -= 1; hi += 1 }
        val pad = (hi - lo) * 0.12
        return GraphView(w.xMin, w.xMax, lo - pad, hi + pad)
    }

    /** A plain description of what's drawn, for TalkBack. */
    fun describe(plots: List<Plot>, pois: List<Poi>): String {
        val shown = plots.filter { it.drawable }
        if (shown.isEmpty()) return "Graph, nothing drawn yet"
        val curves = shown.joinToString("; ") { "${it.name} equals ${it.fn.text}" }
        val meets = pois.filter { it.kind == Poi.Kind.CROSSING }.take(4).joinToString(", ") { "x ${MathEngine.format(it.x, 4)}" }
        return "Graph of $curves." + if (meets.isNotEmpty()) " They meet at $meets." else ""
    }
}
