package app.localmind.assistant.domain.econ

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * (1.68) Minimising a smooth function of a few numbers, for maximum likelihood: Nelder–Mead to
 * get close without derivatives, then BFGS (numerical gradients, backtracking line search) to
 * finish, as R's arima and most packages do one way or another. A value that isn't finite counts
 * as a wall, so a function can refuse points outside its domain.
 */
object Optimize {

    class Result(val x: DoubleArray, val value: Double, val evaluations: Int, val converged: Boolean)

    fun minimize(f: (DoubleArray) -> Double, start: DoubleArray, maxEvaluations: Int = 20_000): Result {
        var evals = 0
        val g: (DoubleArray) -> Double = { x -> evals++; f(x).let { if (it.isFinite()) it else Double.MAX_VALUE } }
        val nm = nelderMead(g, start, maxEvaluations / 2) { evals }
        val polished = bfgs(g, nm.first, maxEvaluations) { evals }
        val best = if (polished.second <= nm.second) polished else nm
        return Result(best.first, best.second, evals, best.second < Double.MAX_VALUE)
    }

    private fun nelderMead(f: (DoubleArray) -> Double, start: DoubleArray, budget: Int, evals: () -> Int): Pair<DoubleArray, Double> {
        val n = start.size
        if (n == 0) return start to f(start)
        val pts = Array(n + 1) { i -> start.copyOf().also { if (i > 0) it[i - 1] += if (it[i - 1] != 0.0) 0.1 * it[i - 1] else 0.1 } }
        val vals = DoubleArray(n + 1) { f(pts[it]) }
        while (evals() < budget) {
            val order = (0..n).sortedBy { vals[it] }
            val p = order.map { pts[it] }; val v = order.map { vals[it] }
            for (i in 0..n) { pts[i] = p[i]; vals[i] = v[i] }
            val spread = abs(vals[n] - vals[0])
            var size = 0.0
            for (i in 1..n) for (j in 0 until n) size = max(size, abs(pts[i][j] - pts[0][j]))
            if (spread <= 1e-9 * (abs(vals[0]) + 1e-9) && size <= 1e-6) break
            val c = DoubleArray(n) { j -> (0 until n).sumOf { pts[it][j] } / n }
            fun along(t: Double) = DoubleArray(n) { j -> c[j] + t * (pts[n][j] - c[j]) }
            val r = along(-1.0); val fr = f(r)
            when {
                fr < vals[0] -> { val e = along(-2.0); val fe = f(e); if (fe < fr) { pts[n] = e; vals[n] = fe } else { pts[n] = r; vals[n] = fr } }
                fr < vals[n - 1] -> { pts[n] = r; vals[n] = fr }
                else -> {
                    val k = if (fr < vals[n]) along(-0.5) else along(0.5)
                    val fk = f(k)
                    if (fk < minOf(fr, vals[n])) { pts[n] = k; vals[n] = fk } else {
                        for (i in 1..n) { pts[i] = DoubleArray(n) { j -> pts[0][j] + 0.5 * (pts[i][j] - pts[0][j]) }; vals[i] = f(pts[i]) }
                    }
                }
            }
        }
        val b = (0..n).minByOrNull { vals[it] }!!
        return pts[b] to vals[b]
    }

    /** A central-difference gradient, the step scaled to each number. */
    fun gradient(f: (DoubleArray) -> Double, x: DoubleArray): DoubleArray = DoubleArray(x.size) { i ->
        val h = 1e-6 * max(1.0, abs(x[i]))
        val a = x.copyOf().also { it[i] += h }; val b = x.copyOf().also { it[i] -= h }
        (f(a) - f(b)) / (2 * h)
    }

    private fun bfgs(f: (DoubleArray) -> Double, start: DoubleArray, budget: Int, evals: () -> Int): Pair<DoubleArray, Double> {
        val n = start.size
        if (n == 0) return start to f(start)
        var x = start.copyOf(); var fx = f(x); var g = gradient(f, x)
        var h = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }
        for (iter in 0 until 500) {
            if (evals() >= budget || g.all { abs(it) < 1e-9 }) break
            val d = DoubleArray(n) { i -> -(0 until n).sumOf { h[i][it] * g[it] } }
            var slope = (0 until n).sumOf { d[it] * g[it] }
            if (slope >= 0) { h = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }; for (i in 0 until n) d[i] = -g[i]; slope = -(0 until n).sumOf { g[it] * g[it] } }
            var t = 1.0; var xn: DoubleArray; var fn: Double
            while (true) {
                xn = DoubleArray(n) { x[it] + t * d[it] }; fn = f(xn)
                if (fn <= fx + 1e-4 * t * slope || t < 1e-12) break
                t *= 0.5
            }
            if (fn >= fx) break
            val gn = gradient(f, xn)
            val s = DoubleArray(n) { xn[it] - x[it] }; val y = DoubleArray(n) { gn[it] - g[it] }
            val sy = (0 until n).sumOf { s[it] * y[it] }
            if (sy > 1e-14) {
                val hy = DoubleArray(n) { i -> (0 until n).sumOf { h[i][it] * y[it] } }
                val yhy = (0 until n).sumOf { y[it] * hy[it] }
                h = Array(n) { i -> DoubleArray(n) { j -> h[i][j] + (sy + yhy) * s[i] * s[j] / (sy * sy) - (hy[i] * s[j] + s[i] * hy[j]) / sy } }
            }
            val small = abs(fx - fn) <= 1e-14 * (abs(fx) + 1e-14)
            x = xn; fx = fn; g = gn
            if (small) break
        }
        return x to fx
    }

    /**
     * The matrix of second derivatives at [x] by central differences, for standard errors. Null
     * when a step leaves the function's domain (the estimate is at an edge).
     */
    fun hessian(f: (DoubleArray) -> Double, x: DoubleArray, rel: Double = 1e-4): Array<DoubleArray>? {
        val k = x.size
        val h = DoubleArray(k) { rel * max(1e-2, abs(x[it])) }
        val m = Array(k) { DoubleArray(k) }
        for (i in 0 until k) for (j in i until k) {
            fun at(si: Int, sj: Int) = f(x.copyOf().also { it[i] += si * h[i]; it[j] += sj * h[j] })
            val v = (at(1, 1) - at(1, -1) - at(-1, 1) + at(-1, -1)) / (4 * h[i] * h[j])
            if (!v.isFinite()) return null
            m[i][j] = v; m[j][i] = v
        }
        return m
    }

    /** Standard errors from a Hessian of a negative log-likelihood; NaN where it isn't invertible. */
    fun standardErrors(hessian: Array<DoubleArray>?, k: Int): DoubleArray {
        val inv = hessian?.let { Linalg.inverseSpd(it) } ?: return DoubleArray(k) { Double.NaN }
        return DoubleArray(k) { val v = inv[it][it]; if (v > 0) sqrt(v) else Double.NaN }
    }
}
