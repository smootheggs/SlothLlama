package app.localmind.assistant.domain.math

import kotlin.math.abs
import kotlin.math.max

/**
 * (1.61) Derivatives and integrals by number, the way graphing calculators do (TI's nDeriv and
 * fnInt, Desmos's d/dx and ∫): Ridders' extrapolated central differences for slopes, and adaptive
 * Gauss–Kronrod (7–15 points, as in QUADPACK's QAG) for areas, with ±∞ bounds by substitution.
 * Both give an error estimate, and refuse rather than guess when there's no single answer.
 */
object Calculus {

    /** A value with its estimated error; [ok] false means there's no trustworthy answer. */
    data class Estimate(val value: Double, val error: Double, val ok: Boolean, val why: String = "")

    // --- slopes ---

    private const val CON = 1.4
    private const val CON2 = CON * CON
    private const val TABLE = 10
    private const val SAFE = 2.0

    /**
     * The slope of [f] at [x]. A corner (|x| at 0) or a jump (floor at 1) has no single slope:
     * the one-sided slopes differ, and the gap doesn't shrink as the step does.
     */
    fun derivative(f: (Double) -> Double, x: Double): Estimate {
        val fx = f(x)
        if (!fx.isFinite()) return Estimate(Double.NaN, Double.NaN, false, "isn't defined there")
        val scale = max(1.0, abs(x))
        // Corners and jumps first.
        val h1 = 1e-4 * scale
        val h2 = h1 / 10
        val gap1 = (f(x + h1) - fx) / h1 - (fx - f(x - h1)) / h1
        val gap2 = (f(x + h2) - fx) / h2 - (fx - f(x - h2)) / h2
        if (!gap1.isFinite() || !gap2.isFinite()) return Estimate(Double.NaN, Double.NaN, false, "isn't defined on both sides")
        val oneSided = abs((fx - f(x - h2)) / h2) + abs((f(x + h2) - fx) / h2)
        if (abs(gap2) > 0.5 * abs(gap1) && abs(gap2) > 1e-6 * (1 + oneSided)) {
            return Estimate(Double.NaN, Double.NaN, false, "has no single value there (a corner or a jump)")
        }
        // Ridders: central differences at shrinking steps, extrapolated to step 0.
        val a = Array(TABLE) { DoubleArray(TABLE) }
        var h = 0.1 * scale
        a[0][0] = (f(x + h) - f(x - h)) / (2 * h)
        var best = a[0][0]
        var err = Double.MAX_VALUE
        for (i in 1 until TABLE) {
            h /= CON
            a[0][i] = (f(x + h) - f(x - h)) / (2 * h)
            var fac = CON2
            for (j in 1..i) {
                a[j][i] = (a[j - 1][i] * fac - a[j - 1][i - 1]) / (fac - 1)
                fac *= CON2
                val e = max(abs(a[j][i] - a[j - 1][i]), abs(a[j][i] - a[j - 1][i - 1]))
                if (e <= err) { err = e; best = a[j][i] }
            }
            if (abs(a[i][i] - a[i - 1][i - 1]) >= SAFE * err) break
        }
        if (!best.isFinite()) return Estimate(Double.NaN, Double.NaN, false, "isn't defined around there")
        val ok = err <= 1e-6 * (1 + abs(best))
        return Estimate(best, err, ok, if (ok) "" else "doesn't settle to one value there")
    }

    // --- areas ---

    private val XGK = doubleArrayOf(
        0.991455371120812639206854697526329, 0.949107912342758524526189684047851,
        0.864864423359769072789712788640926, 0.741531185599394439863864773280788,
        0.586087235467691130294144845693013, 0.405845151377397166906606412076961,
        0.207784955007898467600689403773245, 0.0
    )
    private val WGK = doubleArrayOf(
        0.022935322010529224963732008058970, 0.063092092629978553290700663189204,
        0.104790010322250183839876322541518, 0.140653259715525918745189590510238,
        0.169004726639267902826583426598550, 0.190350578064785409913256402421014,
        0.204432940075298892414161999234649, 0.209482141084727828012999174891714
    )
    /** The 7-point Gauss weights, for the Kronrod nodes 1, 3, 5 and 7 (the middle). */
    private val WG = doubleArrayOf(
        0.129484966168869693270611432679082, 0.279705391489276667901467771423780,
        0.381830050505118944950369775488975, 0.417959183673469387755102040816327
    )

    private const val MAX_PIECES = 400
    private const val REL = 1e-10
    private const val ABS = 1e-12

    /** [size]: the area of |f| over the piece, to tell a true 0 from rounding. */
    private class Piece(val a: Double, val b: Double, val value: Double, val error: Double, val size: Double)

    private fun kronrod(f: (Double) -> Double, a: Double, b: Double): Piece {
        val c = (a + b) / 2
        val h = (b - a) / 2
        val fc = f(c)
        var k = fc * WGK[7]
        var g = fc * WG[3]
        var size = abs(fc) * WGK[7]
        for (j in 0 until 7) {
            val dx = h * XGK[j]
            val (left, right) = f(c - dx) to f(c + dx)
            val s = left + right
            k += WGK[j] * s
            size += WGK[j] * (abs(left) + abs(right))
            if (j % 2 == 1) g += WG[j / 2] * s
        }
        return Piece(a, b, k * h, abs((k - g) * h), abs(size * h))
    }

    /** ∫ f from [a] to [b]; either may be ±∞. */
    fun integral(f: (Double) -> Double, a: Double, b: Double): Estimate {
        if (a.isNaN() || b.isNaN()) return Estimate(Double.NaN, Double.NaN, false, "needs numbers for its limits")
        if (a == b) return Estimate(0.0, 0.0, true)
        if (a > b) return integral(f, b, a).let { it.copy(value = -it.value) }
        val (g, lo, hi) = when {
            a.isInfinite() && b.isInfinite() -> Triple({ t: Double -> val x = t / (1 - t * t); f(x) * (1 + t * t) / ((1 - t * t) * (1 - t * t)) }, -1.0, 1.0)
            b.isInfinite() -> Triple({ t: Double -> f(a + t / (1 - t)) / ((1 - t) * (1 - t)) }, 0.0, 1.0)
            a.isInfinite() -> Triple({ t: Double -> f(b - (1 - t) / t) / (t * t) }, 0.0, 1.0)
            else -> Triple(f, a, b)
        }
        val pieces = mutableListOf(kronrod(g, lo, hi))
        while (true) {
            val total = pieces.sumOf { it.value }
            val error = pieces.sumOf { it.error }
            if (!total.isFinite() || !error.isFinite()) {
                // Out towards ∞ a value too large (e^x) or an angle too large (sin x) is no answer.
                return Estimate(Double.NaN, Double.NaN, false, if (a.isInfinite() || b.isInfinite()) "doesn't settle (it may be infinite)" else "isn't defined everywhere in that range")
            }
            // A total that's rounding next to the size of what was added up is 0, not 8 × 10⁻¹⁵.
            val size = pieces.sumOf { it.size }
            if (error <= max(ABS, REL * abs(total))) return Estimate(if (abs(total) <= max(error, 1e-11 * size)) 0.0 else total, error, true)
            if (pieces.size >= MAX_PIECES) {
                val ok = error <= 1e-6 * max(1.0, abs(total))
                return Estimate(total, error, ok, if (ok) "" else "doesn't settle (it may be infinite)")
            }
            // Split the worst piece in two.
            val worst = pieces.maxByOrNull { it.error }!!
            pieces.remove(worst)
            val m = (worst.a + worst.b) / 2
            if (m <= worst.a || m >= worst.b) return Estimate(total, error, false, "doesn't settle (it may be infinite)")
            pieces += kronrod(g, worst.a, m)
            pieces += kronrod(g, m, worst.b)
        }
    }
}
