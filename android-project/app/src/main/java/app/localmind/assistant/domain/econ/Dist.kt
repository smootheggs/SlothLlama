package app.localmind.assistant.domain.econ

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/**
 * (1.62) The distributions tests need: normal, Student's t, F and chi-square, with their tails and
 * quantiles. Built on the regularised incomplete beta and gamma functions (continued fractions by
 * Lentz's method and series, as in Numerical Recipes and Cephes), with a Lanczos log-gamma.
 * Checked against SciPy to 1e-10.
 */
object Dist {

    private const val EPS = 1e-15
    private const val TINY = 1e-300
    private const val MAX_ITER = 500

    private val LANCZOS = doubleArrayOf(
        0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313,
        -176.61502916214059, 12.507343278686905, -0.13857109526572012, 9.9843695780195716e-6,
        1.5056327351493116e-7
    )

    /** ln Γ(x), x > 0. */
    fun lnGamma(x: Double): Double {
        require(x > 0) { "lnGamma needs x > 0" }
        if (x < 0.5) return ln(Math.PI / kotlin.math.sin(Math.PI * x)) - lnGamma(1 - x)
        val z = x - 1
        var a = LANCZOS[0]
        val t = z + 7.5
        for (i in 1 until 9) a += LANCZOS[i] / (z + i)
        return 0.5 * ln(2 * Math.PI) + (z + 0.5) * ln(t) - t + ln(a)
    }

    /** Regularised incomplete beta I_x(a, b). */
    fun betaI(a: Double, b: Double, x: Double): Double {
        if (x <= 0) return 0.0
        if (x >= 1) return 1.0
        val front = exp(lnGamma(a + b) - lnGamma(a) - lnGamma(b) + a * ln(x) + b * ln(1 - x))
        return if (x < (a + 1) / (a + b + 2)) front * betaFraction(a, b, x) / a
        else 1 - front * betaFraction(b, a, 1 - x) / b
    }

    private fun betaFraction(a: Double, b: Double, x: Double): Double {
        val qab = a + b
        val qap = a + 1
        val qam = a - 1
        var c = 1.0
        var d = 1 - qab * x / qap
        if (abs(d) < TINY) d = TINY
        d = 1 / d
        var h = d
        for (m in 1..MAX_ITER) {
            val m2 = 2 * m
            var aa = m * (b - m) * x / ((qam + m2) * (a + m2))
            d = 1 + aa * d; if (abs(d) < TINY) d = TINY
            c = 1 + aa / c; if (abs(c) < TINY) c = TINY
            d = 1 / d
            h *= d * c
            aa = -(a + m) * (qab + m) * x / ((a + m2) * (qap + m2))
            d = 1 + aa * d; if (abs(d) < TINY) d = TINY
            c = 1 + aa / c; if (abs(c) < TINY) c = TINY
            d = 1 / d
            val del = d * c
            h *= del
            if (abs(del - 1) < EPS) break
        }
        return h
    }

    /** Regularised lower incomplete gamma P(a, x) and its complement Q. */
    fun gammaP(a: Double, x: Double): Double = if (x <= 0) 0.0 else if (x < a + 1) gammaSeries(a, x) else 1 - gammaFraction(a, x)
    fun gammaQ(a: Double, x: Double): Double = if (x <= 0) 1.0 else if (x < a + 1) 1 - gammaSeries(a, x) else gammaFraction(a, x)

    private fun gammaSeries(a: Double, x: Double): Double {
        var ap = a
        var del = 1 / a
        var sum = del
        for (n in 1..MAX_ITER) {
            ap += 1
            del *= x / ap
            sum += del
            if (abs(del) < abs(sum) * EPS) break
        }
        return sum * exp(-x + a * ln(x) - lnGamma(a))
    }

    private fun gammaFraction(a: Double, x: Double): Double {
        var b = x + 1 - a
        var c = 1 / TINY
        var d = 1 / b
        var h = d
        for (i in 1..MAX_ITER) {
            val an = -i * (i - a)
            b += 2
            d = an * d + b; if (abs(d) < TINY) d = TINY
            c = b + an / c; if (abs(c) < TINY) c = TINY
            d = 1 / d
            val del = d * c
            h *= del
            if (abs(del - 1) < EPS) break
        }
        return exp(-x + a * ln(x) - lnGamma(a)) * h
    }

    // --- normal ---

    /** Φ(z), accurate in both tails (through erfc as an incomplete gamma). */
    fun normalCdf(z: Double): Double = when {
        z.isNaN() -> Double.NaN
        z < 0 -> 0.5 * gammaQ(0.5, z * z / 2)
        else -> 1 - 0.5 * gammaQ(0.5, z * z / 2)
    }

    fun normalUpper(z: Double): Double = normalCdf(-z)

    fun normalQuantile(p: Double): Double = quantile(p, -40.0, 40.0, ::normalCdf)

    // --- t ---

    /** P(T ≤ t) with [df] degrees of freedom. */
    fun tCdf(t: Double, df: Double): Double {
        if (t.isNaN() || df <= 0) return Double.NaN
        if (t.isInfinite()) return if (t > 0) 1.0 else 0.0
        val tail = 0.5 * betaI(df / 2, 0.5, df / (df + t * t))
        return if (t > 0) 1 - tail else tail
    }

    /** P(|T| ≥ |t|): a two-sided p-value. */
    fun tTwoSided(t: Double, df: Double): Double = if (t.isNaN() || df <= 0) Double.NaN else betaI(df / 2, 0.5, df / (df + t * t))

    fun tQuantile(p: Double, df: Double): Double = quantile(p, -1e4, 1e4) { tCdf(it, df) }

    // --- F and chi-square ---

    /** P(F ≥ f): the upper tail, computed directly so small p-values keep their digits. */
    fun fUpper(f: Double, d1: Double, d2: Double): Double {
        if (f.isNaN() || d1 <= 0 || d2 <= 0) return Double.NaN
        if (f <= 0) return 1.0
        return betaI(d2 / 2, d1 / 2, d2 / (d2 + d1 * f))
    }

    fun fQuantile(p: Double, d1: Double, d2: Double): Double = quantile(p, 0.0, 1e6) { 1 - fUpper(it, d1, d2) }

    fun chiUpper(x: Double, df: Double): Double = if (x.isNaN() || df <= 0) Double.NaN else if (x <= 0) 1.0 else gammaQ(df / 2, x / 2)

    fun chiQuantile(p: Double, df: Double): Double = quantile(p, 0.0, 1e6) { 1 - chiUpper(it, df) }

    /** The x where [cdf] reaches [p], by bisection: slow but sure, and these are called rarely. */
    private fun quantile(p: Double, lo0: Double, hi0: Double, cdf: (Double) -> Double): Double {
        if (p.isNaN() || p <= 0 || p >= 1) return Double.NaN
        var lo = lo0
        var hi = hi0
        repeat(200) {
            val m = (lo + hi) / 2
            if (cdf(m) < p) lo = m else hi = m
            if (hi - lo <= 1e-14 * max(1.0, abs(m))) return (lo + hi) / 2
        }
        return (lo + hi) / 2
    }

    /** Moments-based helpers. */
    fun sq(x: Double) = x * x
    fun root(x: Double) = sqrt(x)
}
