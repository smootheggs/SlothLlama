package app.localmind.assistant.domain.calc

import app.localmind.assistant.domain.math.MathContext
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.domain.math.MathError
import app.localmind.assistant.domain.math.MathSyntax
import app.localmind.assistant.domain.math.Node
import app.localmind.assistant.domain.math.Statement
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * (1.58) The calculator's tools: Solve, Statistics, Probability, Finance (and Units, which the
 * offline tools already had). Each answer is worked out here, on the number engine; numbers typed
 * into the forms can be sums themselves (6/12 for a monthly rate).
 */
object Tools {

    /** A number from a form box: a plain number or a sum. Null when the box is empty or can't be read. */
    fun number(text: String, ctx: MathContext = MathContext()): Double? {
        if (text.isBlank()) return null
        return try { MathEngine.evaluate(text.replace(",", ""), ctx).value } catch (e: MathError) { null }
    }

    // --- Solve ---

    sealed class Solved {
        /** [complete] is false when a closer look found more: then there are at least [xs].size. */
        data class Roots(val xs: List<Double>, val from: Double, val to: Double, val complete: Boolean = true) : Solved()
        /** A system's one solution: each letter's value. */
        data class System(val values: Map<String, Double>) : Solved()
        data class Problem(val why: String) : Solved()
    }

    /**
     * Solves one equation in x ("x²⁄4 − 1 = sin x", or "x³ − 2" meaning = 0) between [from] and
     * [to], or a system of linear equations, one per line ("2x + 3y = 7" / "x − y = 1").
     */
    fun solve(text: String, from: Double = -10.0, to: Double = 10.0, ctx: MathContext = MathContext()): Solved {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return Solved.Problem("Type an equation, like x² − 2 = 0")
        if (lines.size > 1) return system(lines, ctx)
        if (!from.isFinite() || !to.isFinite()) return Solved.Problem("The range needs two numbers")
        if (from >= to) return Solved.Problem("The range needs its start below its end")
        val (left, right) = try { sides(lines[0]) } catch (e: MathError) { return Solved.Problem(e.message ?: "Can't read that") }
        val others = (Graph.letters(left, emptySet()) + Graph.letters(right, emptySet())) - ctx.values.keys
        if (others.isNotEmpty()) return Solved.Problem("Only x can be unknown here; ${others.sorted().joinToString()} need values, or a line each for a system")
        val l = MathEngine.curveOf(left, ctx)
        val r = MathEngine.curveOf(right, ctx)
        val f = { x: Double -> l(x) - r(x) }
        val w = Window(from, to, -1.0, 1.0)
        // (1.60) Roots closer together than the sampling step are missed (sin x = 0 over a million
        // either side had claimed 3,381 solutions of about 636,620). Two signs of that: the samples
        // turn up and down at many of the steps, or a closer look (at a step that doesn't divide
        // evenly into the first, so a wave can't line up with both) finds more.
        val xs = Graph.roots(f, w, SAMPLES)
        val closer = Graph.roots(f, w, SAMPLES * 4 + 1)
        val coarse = turns(f, w, SAMPLES) > SAMPLES / 8
        val best = if (closer.size > xs.size) closer else xs
        return Solved.Roots(best, from, to, complete = !coarse && closer.size <= xs.size)
    }

    private const val SAMPLES = 4_000

    /** How many times the sampled values turn from rising to falling or back. */
    private fun turns(f: (Double) -> Double, w: Window, samples: Int): Int {
        val ys = DoubleArray(samples + 1) { f(w.xMin + w.width * it / samples) }
        var count = 0
        for (i in 1 until samples) {
            val (a, b, c) = Triple(ys[i - 1], ys[i], ys[i + 1])
            if (a.isFinite() && b.isFinite() && c.isFinite() && (b - a) * (c - b) < 0) count++
        }
        return count
    }

    private fun sides(line: String): Pair<Node, Node> = when (val s = MathSyntax.read(line, setOf("x"))) {
        is Statement.Equation -> s.left to s.right
        is Statement.Expression -> s.node to Node.Num("0", 0.0)
        is Statement.Assign -> Node.Name(s.name) to s.node
        is Statement.Define -> throw MathError(MathError.Kind.SYNTAX, "That defines a function: write the equation, like ${s.name}(x) = 0 as its formula = 0")
    }

    /** Linear equations, one per line, in up to four letters; solved by elimination. */
    private fun system(lines: List<String>, ctx: MathContext): Solved {
        if (lines.size > 4) return Solved.Problem("Up to four equations at a time")
        val parsed = try { lines.map { sides(it) } } catch (e: MathError) { return Solved.Problem(e.message ?: "Can't read that") }
        val letters = parsed.flatMap { (a, b) -> Graph.letters(a, emptySet()) + Graph.letters(b, emptySet()) + if (uses(a, "x") || uses(b, "x")) setOf("x") else emptySet() }
            .toSortedSet().toList()
        if (letters.size != lines.size) return Solved.Problem("${lines.size} equations need ${lines.size} unknowns; these have ${letters.size} (${letters.joinToString()})")
        // Each line as a·x + b·y + … = c: read off by trying the letters one at a time.
        fun value(n: Node, at: Map<String, Double>): Double =
            app.localmind.assistant.domain.math.Evaluator(ctx.copy(values = ctx.values + at), strict = false).eval(n)
        val rows = parsed.map { (a, b) ->
            val g = { at: Map<String, Double> -> value(a, at) - value(b, at) }
            val zero = letters.associateWith { 0.0 }
            val c0 = g(zero)
            val coef = letters.map { v -> g(zero + (v to 1.0)) - c0 }
            // Linear? Check at another point.
            val probe = letters.mapIndexed { i, v -> v to (1.7 + i * 0.9) }.toMap()
            val predicted = c0 + letters.indices.sumOf { coef[it] * probe.getValue(letters[it]) }
            if (!c0.isFinite() || abs(g(probe) - predicted) > 1e-9 * (1 + abs(predicted))) {
                return Solved.Problem("Only straight-line (linear) equations can be solved together for now")
            }
            (coef + (-c0)).toDoubleArray()
        }
        val solution = eliminate(rows.toTypedArray()) ?: return Solved.Problem("These equations don't have exactly one solution (they're parallel or the same)")
        return Solved.System(letters.zip(solution.toList()).toMap())
    }

    private fun uses(n: Node, name: String): Boolean = when (n) {
        is Node.Name -> n.name == name
        is Node.Neg -> uses(n.x, name)
        is Node.Bin -> uses(n.a, name) || uses(n.b, name)
        is Node.Percent -> uses(n.x, name)
        is Node.Factorial -> uses(n.x, name)
        is Node.Degrees -> uses(n.x, name)
        is Node.Call -> n.args.any { uses(it, name) }
        is Node.Num -> false
    }

    /** Gaussian elimination with partial pivoting on an augmented matrix; null when singular. */
    fun eliminate(m: Array<DoubleArray>): DoubleArray? {
        val n = m.size
        val a = Array(n) { m[it].copyOf() }
        for (col in 0 until n) {
            val pivot = (col until n).maxByOrNull { abs(a[it][col]) }!!
            if (abs(a[pivot][col]) < 1e-12) return null
            val t = a[col]; a[col] = a[pivot]; a[pivot] = t
            for (r in 0 until n) if (r != col) {
                val k = a[r][col] / a[col][col]
                for (c in col..n) a[r][c] -= k * a[col][c]
            }
        }
        return DoubleArray(n) { a[it][n] / a[it][it] }.map { if (abs(it) < 1e-12) 0.0 else it }.toDoubleArray()
    }

    // --- Statistics ---

    data class Summary(
        val n: Int, val sum: Double, val mean: Double, val median: Double, val min: Double, val max: Double,
        val q1: Double, val q3: Double, val sampleSd: Double?, val populationSd: Double
    )

    data class Fit(val n: Int, val intercept: Double, val slope: Double, val r: Double) {
        val r2: Double get() = r * r
    }

    /** Numbers from a box: separated by commas, spaces, semicolons or new lines. Each may be a sum. */
    fun numbers(text: String): List<Double>? {
        val parts = text.split(Regex("[,;\\s]+")).filter { it.isNotBlank() }
        if (parts.size > 10_000) return null
        return parts.map { number(it) ?: return null }
    }

    /** Pairs, one per line ("1.5 3.2", "1.5, 3.2"), for a regression. */
    fun pairs(text: String): List<Pair<Double, Double>>? {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty() || lines.size > 10_000) return null
        return lines.map { line ->
            val p = line.trim().split(Regex("[,;\\s]+")).filter { it.isNotBlank() }
            if (p.size != 2) return null
            (number(p[0]) ?: return null) to (number(p[1]) ?: return null)
        }
    }

    fun summary(xs: List<Double>): Summary? {
        if (xs.isEmpty()) return null
        val s = xs.sorted()
        val n = s.size
        // (1.60) A running mean, so numbers near 10³⁰⁸ don't overflow the sum.
        var mean = 0.0
        s.forEachIndexed { i, x -> mean += (x - mean) / (i + 1) }
        val ss = s.sumOf { (it - mean) * (it - mean) }
        return Summary(
            n, s.sum(), mean, quantile(s, 0.5), s.first(), s.last(), quantile(s, 0.25), quantile(s, 0.75),
            if (n > 1) sqrt(ss / (n - 1)) else null, sqrt(ss / n)
        )
    }

    /** The [p] quantile by linear interpolation between order statistics (the default of most tools). */
    fun quantile(sorted: List<Double>, p: Double): Double {
        if (sorted.size == 1) return sorted[0]
        val h = (sorted.size - 1) * p
        val lo = floor(h).toInt()
        val hi = minOf(lo + 1, sorted.lastIndex)
        return sorted[lo] + (h - lo) * (sorted[hi] - sorted[lo])
    }

    /** Least-squares line y = a + b·x, with the correlation r; null for under two points or a vertical spread. */
    fun linear(pts: List<Pair<Double, Double>>): Fit? {
        if (pts.size < 2) return null
        val n = pts.size
        val mx = pts.sumOf { it.first } / n
        val my = pts.sumOf { it.second } / n
        val sxx = pts.sumOf { (it.first - mx) * (it.first - mx) }
        val syy = pts.sumOf { (it.second - my) * (it.second - my) }
        val sxy = pts.sumOf { (it.first - mx) * (it.second - my) }
        if (sxx == 0.0) return null
        val b = sxy / sxx
        val r = if (syy == 0.0) 1.0 else sxy / sqrt(sxx * syy)
        return Fit(n, my - b * mx, b, r)
    }

    // --- Probability ---

    /** Φ(x), the standard normal CDF, by Marsaglia's series (about 15 digits for |x| < 8). */
    fun phi(x: Double): Double {
        if (x < -8.5) return 0.0
        if (x > 8.5) return 1.0
        var s = x
        var t = 0.0
        var b = x
        val q = x * x
        var i = 1.0
        while (s != t) {
            t = s
            i += 2
            b *= q / i
            s = t + b
        }
        return 0.5 + s * exp(-0.5 * q - 0.91893853320467274178)
    }

    fun normalPdf(x: Double, mu: Double = 0.0, sigma: Double = 1.0): Double {
        val z = (x - mu) / sigma
        return exp(-0.5 * z * z - 0.91893853320467274178) / sigma
    }

    fun normalCdf(x: Double, mu: Double = 0.0, sigma: Double = 1.0): Double = phi((x - mu) / sigma)

    /** The x with P(X ≤ x) = [p], by bisection then Newton on Φ. */
    fun normalInverse(p: Double, mu: Double = 0.0, sigma: Double = 1.0): Double? {
        if (!(p > 0 && p < 1)) return null
        var lo = -9.0; var hi = 9.0
        repeat(60) {
            val m = (lo + hi) / 2
            if (phi(m) < p) lo = m else hi = m
        }
        var z = (lo + hi) / 2
        repeat(3) {
            val d = normalPdf(z)
            if (d > 1e-300) z -= (phi(z) - p) / d
        }
        return mu + sigma * z
    }

    /** P(X = k) for every k, binomial (n trials, chance p), summed in logs so large n doesn't underflow. */
    fun binomial(n: Int, p: Double): DoubleArray? {
        if (n < 0 || n > 100_000 || p < 0 || p > 1) return null
        if (p == 0.0) return DoubleArray(n + 1).also { it[0] = 1.0 }
        if (p == 1.0) return DoubleArray(n + 1).also { it[n] = 1.0 }
        val out = DoubleArray(n + 1)
        var lp = n * ln(1 - p)
        val ratio = ln(p / (1 - p))
        for (k in 0..n) {
            out[k] = exp(lp)
            if (k < n) lp += ln((n - k).toDouble() / (k + 1)) + ratio
        }
        return out
    }

    /** P(X = k) for k up to [upTo], Poisson with mean [lambda]. */
    fun poisson(lambda: Double, upTo: Int): DoubleArray? {
        if (lambda <= 0 || upTo < 0 || upTo > 100_000) return null
        val out = DoubleArray(upTo + 1)
        var lp = -lambda
        for (k in 0..upTo) {
            out[k] = exp(lp)
            lp += ln(lambda) - ln((k + 1).toDouble())
        }
        return out
    }

    // --- Finance: time value of money ---

    enum class Tvm(val label: String) { N("N"), RATE("I/Y %"), PV("PV"), PMT("PMT"), FV("FV") }

    /**
     * Time value of money, as on a BA II Plus: money in is positive, out is negative, so
     * PV·(1+i)^N + PMT·(1 + i·begin)·((1+i)^N − 1)/i + FV = 0. [rate] is percent per period.
     * Give four, get the fifth.
     */
    /** (1.60) Null rather than ∞ or NaN when the inputs leave no finite answer (a 1E300 future value). */
    fun tvm(find: Tvm, n: Double?, rate: Double?, pv: Double?, pmt: Double?, fv: Double?, begin: Boolean = false): Double? =
        solveTvm(find, n, rate, pv, pmt, fv, begin)?.takeIf { it.isFinite() }

    private fun solveTvm(find: Tvm, n: Double?, rate: Double?, pv: Double?, pmt: Double?, fv: Double?, begin: Boolean): Double? {
        fun balance(n: Double, ratePct: Double, pv: Double, pmt: Double, fv: Double): Double {
            val i = ratePct / 100
            if (abs(i) < 1e-14) return pv + pmt * n + fv
            val g = (1 + i).pow(n)
            return pv * g + pmt * (1 + i * if (begin) 1 else 0) * (g - 1) / i + fv
        }
        return when (find) {
            Tvm.FV -> if (n == null || rate == null || pv == null || pmt == null) null else -balance(n, rate, pv, pmt, 0.0)
            Tvm.PV -> {
                if (n == null || rate == null || pmt == null || fv == null) return null
                val i = rate / 100
                val g = if (abs(i) < 1e-14) 1.0 else (1 + i).pow(n)
                -balance(n, rate, 0.0, pmt, fv) / g
            }
            Tvm.PMT -> {
                if (n == null || rate == null || pv == null || fv == null) return null
                val perPayment = balance(n, rate, 0.0, 1.0, 0.0)
                if (perPayment == 0.0) null else -balance(n, rate, pv, 0.0, fv) / perPayment
            }
            Tvm.N -> {
                if (rate == null || pv == null || pmt == null || fv == null) return null
                val i = rate / 100
                if (abs(i) < 1e-14) return if (pmt == 0.0) null else -(pv + fv) / pmt
                val k = pmt * (1 + i * if (begin) 1 else 0) / i
                val num = k - fv
                val den = k + pv
                if (den == 0.0 || num / den <= 0) null else ln(num / den) / ln(1 + i)
            }
            Tvm.RATE -> {
                if (n == null || pv == null || pmt == null || fv == null || n <= 0) return null
                val f = { r: Double -> balance(n, r, pv, pmt, fv) }
                // Look for a sign change from just above −100% up, then bisect it.
                val grid = (0..400).map { -99.0 + it * 0.5 } + (1..200).map { 101.0 + it * 5.0 }
                var prev = grid.first()
                var fp = f(prev)
                for (r in grid.drop(1)) {
                    val fr = f(r)
                    if (fp.isFinite() && fr.isFinite() && fp * fr <= 0) {
                        var lo = prev; var hi = r; var flo = fp
                        repeat(100) {
                            val m = (lo + hi) / 2
                            val fm = f(m)
                            if (flo * fm <= 0) hi = m else { lo = m; flo = fm }
                        }
                        return (lo + hi) / 2
                    }
                    prev = r; fp = fr
                }
                null
            }
        }?.takeIf { it.isFinite() }
    }

    // --- Constants ---

    /** Physical constants (the exact ones exact by SI definition since 2019; G and g as standard). */
    val CONSTANTS = listOf(
        Triple("Speed of light, c", "299,792,458", "m/s (exact)"),
        Triple("Planck constant, h", "6.62607015 × 10⁻³⁴", "J·s (exact)"),
        Triple("Elementary charge, e", "1.602176634 × 10⁻¹⁹", "C (exact)"),
        Triple("Boltzmann constant, k", "1.380649 × 10⁻²³", "J/K (exact)"),
        Triple("Avogadro constant, Nₐ", "6.02214076 × 10²³", "per mol (exact)"),
        Triple("Gravitational constant, G", "6.67430 × 10⁻¹¹", "m³/(kg·s²)"),
        Triple("Standard gravity, g", "9.80665", "m/s² (exact, by convention)"),
        Triple("Troy ounce", "31.1034768", "g (exact)")
    )
}
