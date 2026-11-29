package app.localmind.assistant.domain.econ

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/**
 * (1.68) How a return's swings change: RiskMetrics' EWMA, and GARCH(1,1) by maximum likelihood
 * with normal errors, as Python's arch package fits it (a constant or zero mean, the first
 * variance from its exponentially weighted backcast). The FRM curriculum's two models.
 */
object Garch {

    class Fit(
        val estimates: List<Estimate>,
        val mu: Double, val omega: Double, val alpha: Double, val beta: Double,
        val logLik: Double, val aic: Double, val bic: Double, val n: Int,
        /** Each day's variance, as the model saw it before the day. */
        val variance: DoubleArray,
        /** Tomorrow's variance. */
        val next: Double,
        val tests: List<Ols.Test>,
        val notes: List<String>
    ) {
        val persistence: Double get() = alpha + beta
        /** Where the variance settles: ω / (1 − α − β). */
        val longRun: Double get() = if (persistence < 1) omega / (1 - persistence) else Double.NaN
        /** Days for a shock to the variance to halve: ln ½ / ln(α + β). */
        val halfLife: Double get() = if (persistence in 0.0..0.999999) ln(0.5) / ln(persistence) else Double.POSITIVE_INFINITY

        /** The variance [h] days ahead (h = 1 is tomorrow), drifting to [longRun]. */
        fun forecast(h: Int): DoubleArray = DoubleArray(h) { s -> longRun + Math.pow(persistence, s.toDouble()) * (next - longRun) }
    }

    /** arch's backcast: the first 75 squared errors, weighted 0.94^i. */
    fun backcast(e: DoubleArray): Double {
        val tau = minOf(75, e.size)
        var w = 1.0; var sw = 0.0; var s = 0.0
        for (i in 0 until tau) { s += w * e[i] * e[i]; sw += w; w *= 0.94 }
        return s / sw
    }

    private fun variances(e: DoubleArray, omega: Double, alpha: Double, beta: Double): DoubleArray {
        val bc = backcast(e)
        val out = DoubleArray(e.size)
        var prevE2 = bc; var prevS2 = bc
        for (t in e.indices) {
            val s2 = omega + alpha * prevE2 + beta * prevS2
            out[t] = s2; prevE2 = e[t] * e[t]; prevS2 = s2
        }
        return out
    }

    private fun logLik(r: DoubleArray, mu: Double, omega: Double, alpha: Double, beta: Double): Double {
        if (!(omega > 0) || alpha < 0 || beta < 0 || alpha + beta >= 1) return Double.NaN
        val e = DoubleArray(r.size) { r[it] - mu }
        val s2 = variances(e, omega, alpha, beta)
        var ll = 0.0
        for (t in e.indices) ll += ln(2 * Math.PI) + ln(s2[t]) + e[t] * e[t] / s2[t]
        return -0.5 * ll
    }

    /** GARCH(1,1) on returns [r]; [constant]: a mean is estimated (else it's 0). */
    fun fit(r: DoubleArray, constant: Boolean = true): Fit {
        val n = r.size
        if (n < 100) throw DataError("GARCH needs at least 100 returns (this has $n)")
        val mean = if (constant) r.average() else 0.0
        val v = r.sumOf { (it - mean) * (it - mean) } / n
        if (!(v > 0)) throw DataError("The returns don't move here")
        val sd = sqrt(v)
        // Optimised in unconstrained terms: ω = v·e^u₀, α + β = logistic(u₁), α = (α + β)·logistic(u₂).
        fun natural(u: DoubleArray): DoubleArray {
            val off = if (constant) 1 else 0
            val mu = if (constant) mean + sd * u[0] else 0.0
            val omega = v * exp(u[off])
            val s = 0.999999 / (1 + exp(-u[off + 1]))
            val alpha = s / (1 + exp(-u[off + 2]))
            return doubleArrayOf(mu, omega, alpha, s - alpha)
        }
        // From α = 0.05, β = 0.90, the usual first guess.
        val start = (if (constant) doubleArrayOf(0.0) else DoubleArray(0)) + doubleArrayOf(ln(0.05), logit(0.95 / 0.999999), logit(0.05 / 0.95))
        val best = Optimize.minimize({ u -> val x = natural(u); -logLik(r, x[0], x[1], x[2], x[3]) }, start)
        if (!best.converged) throw DataError("GARCH(1,1) couldn't be fitted to these returns")
        val x = natural(best.x)
        val k = if (constant) 4 else 3
        val nat = if (constant) x else x.copyOfRange(1, 4)
        val negLl: (DoubleArray) -> Double = { q -> val y = if (constant) q else doubleArrayOf(0.0) + q; -logLik(r, y[0], y[1], y[2], y[3]) }
        val se = Optimize.standardErrors(Optimize.hessian(negLl, nat), k)
        val names = (if (constant) listOf("mu") else emptyList()) + listOf("omega", "alpha", "beta")
        val estimates = names.mapIndexed { i, nm -> Estimate(nm, nat[i], se[i]) }
        val e = DoubleArray(n) { r[it] - x[0] }
        val s2 = variances(e, x[1], x[2], x[3])
        val next = x[1] + x[2] * e.last() * e.last() + x[3] * s2.last()
        val ll = -best.value
        val z = DoubleArray(n) { e[it] / sqrt(s2[it]) }
        val tests = listOfNotNull(
            runCatching { TimeSeries.archLm(z) }.getOrNull()?.let { it.copy(name = "ARCH LM on the scaled errors", reading = if (it.p < 0.05) "Clustering is left over: the model misses some of it." else "No clustering left over: the model accounts for it.") },
            TimeSeries.ljungBox(z).let { it.copy(name = "Ljung–Box on the scaled errors") }
        )
        val notes = buildList {
            if (x[2] + x[3] > 0.995) add("α + β is close to 1 (${Ols.fmt(x[2] + x[3], 4)}): shocks barely fade, close to an integrated GARCH; the long-run level is uncertain.")
            if (x[2] < 1e-4) add("α is close to 0: yesterday's surprise hardly moves today's variance; a constant variance may do.")
            if (se.any { it.isNaN() }) add("Some standard errors can't be worked out: an estimate is at an edge.")
        }
        return Fit(estimates, x[0], x[1], x[2], x[3], ll, -2 * ll + 2 * k, -2 * ll + ln(n.toDouble()) * k, n, s2, next, tests, notes)
    }

    private fun logit(p: Double) = ln(p / (1 - p))

    /**
     * RiskMetrics' EWMA: σ²ₜ = λσ²ₜ₋₁ + (1 − λ)r²ₜ₋₁, on the returns themselves (no mean), started
     * at the average square of the first 30. Returns each day's variance before the day, and tomorrow's.
     */
    fun ewma(r: DoubleArray, lambda: Double = 0.94): Pair<DoubleArray, Double> {
        require(lambda > 0 && lambda < 1)
        if (r.isEmpty()) throw DataError("No returns")
        var v = r.take(30).let { f -> f.sumOf { it * it } / f.size }
        val out = DoubleArray(r.size)
        for (t in r.indices) { out[t] = v; v = lambda * v + (1 - lambda) * r[t] * r[t] }
        return out to max(v, 0.0)
    }
}
