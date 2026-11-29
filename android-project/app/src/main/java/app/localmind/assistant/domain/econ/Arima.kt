package app.localmind.assistant.domain.econ

import kotlin.math.abs
import kotlin.math.atanh
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tanh

/** (1.68) An estimate from a maximum-likelihood fit, with a z test against 0. */
data class Estimate(val name: String, val estimate: Double, val se: Double) {
    val z: Double get() = estimate / se
    val p: Double get() = if (se.isFinite() && se > 0) 2 * Dist.normalUpper(abs(z)) else Double.NaN
}

/**
 * (1.68) ARIMA(p, d, q) by exact maximum likelihood, as R's arima(method = "ML"): the series is
 * differenced d times, the ARMA part's likelihood comes from a Kalman filter started at the
 * stationary spread (Gardner, Harvey and Phillips), σ² is concentrated out, and the AR and MA
 * parts are kept stationary and invertible by optimising their partial autocorrelations (Jones
 * 1980). Checked against R's own output for lh: AR(1), AR(3), ARMA(1,1) and their forecasts.
 */
object Arima {

    const val MAX_ORDER = 5
    const val MAX_D = 2

    data class Order(val p: Int, val d: Int, val q: Int) {
        override fun toString() = "ARIMA($p, $d, $q)"
    }

    class Fit(
        val order: Order,
        /** A mean (d = 0) or drift (d = 1) is estimated. */
        val constant: Boolean,
        val estimates: List<Estimate>,
        val sigma2: Double,
        val logLik: Double, val aic: Double, val aicc: Double, val bic: Double,
        /** Values the likelihood used (after differencing). */
        val n: Int,
        /** One-step errors, scaled as R's residuals(arima). */
        val residuals: DoubleArray,
        val tests: List<Ols.Test>,
        val notes: List<String>,
        internal val series: DoubleArray,
        internal val phi: DoubleArray, internal val theta: DoubleArray, internal val mu: Double
    )

    fun fit(y: DoubleArray, p: Int, d: Int, q: Int, constant: Boolean = d == 0): Fit {
        if (p !in 0..MAX_ORDER || q !in 0..MAX_ORDER) throw DataError("p and q go from 0 to $MAX_ORDER")
        if (d !in 0..MAX_D) throw DataError("d goes from 0 to $MAX_D")
        if (constant && d > 1) throw DataError("A constant with d = 2 would be a trend in the slope: leave it out")
        var w = y
        repeat(d) { w = DoubleArray(w.size - 1) { i -> w[i + 1] - w[i] } }
        val k = p + q + (if (constant) 1 else 0)
        if (w.size < k + 8) throw DataError("Too few values for ${Order(p, d, q)} (${w.size} after differencing)")
        if (w.all { it == w[0] }) throw DataError("The series doesn't change here: there's nothing to model")
        val off = if (constant) 1 else 0
        val (phi0, theta0) = start(w, p, q, constant)
        val muStart = if (constant) w.average() else 0.0
        val u0 = DoubleArray(k).also { u ->
            if (constant) u[0] = muStart
            unpack(phi0)?.copyInto(u, off) ; unpack(theta0.map { -it }.toDoubleArray())?.copyInto(u, off + p)
        }
        fun natural(u: DoubleArray): Triple<Double, DoubleArray, DoubleArray> {
            val mu = if (constant) u[0] else 0.0
            val phi = pack(u.copyOfRange(off, off + p))
            val theta = pack(u.copyOfRange(off + p, off + p + q)).map { -it }.toDoubleArray()
            return Triple(mu, phi, theta)
        }
        val best = Optimize.minimize({ u -> val (mu, phi, th) = natural(u); -(filter(w, mu, phi, th)?.logLik ?: Double.NaN) }, u0)
        if (!best.converged) throw DataError("${Order(p, d, q)} couldn't be fitted to this series")
        val (mu, phi, theta) = natural(best.x)
        val f = filter(w, mu, phi, theta) ?: throw DataError("${Order(p, d, q)} couldn't be fitted to this series")
        // Standard errors from the likelihood's curvature in the coefficients themselves.
        val x = DoubleArray(k).also { v -> if (constant) v[0] = mu; phi.copyInto(v, off); theta.copyInto(v, off + p) }
        val negLl: (DoubleArray) -> Double = { v ->
            val ph = v.copyOfRange(off, off + p); val th = v.copyOfRange(off + p, off + p + q)
            if ((p > 0 && unpack(ph) == null) || (q > 0 && unpack(th.map { -it }.toDoubleArray()) == null)) Double.NaN
            else -(filter(w, if (constant) v[0] else 0.0, ph, th)?.logLik ?: Double.NaN)
        }
        val se = Optimize.standardErrors(if (k > 0) Optimize.hessian(negLl, x) else null, k)
        val names = (if (constant) listOf(if (d == 0) "mean" else "drift") else emptyList()) + (1..p).map { "ar$it" } + (1..q).map { "ma$it" }
        val estimates = names.mapIndexed { i, nm -> Estimate(nm, x[i], se[i]) }
        val npar = k + 1
        val nUsed = w.size
        val aic = -2 * f.logLik + 2 * npar
        val aicc = if (nUsed - npar - 1 > 0) aic + 2.0 * npar * (npar + 1) / (nUsed - npar - 1) else Double.NaN
        val bic = aic + (ln(nUsed.toDouble()) - 2) * npar
        val boxLags = maxOf(TimeSeries.defaultBoxLags(nUsed), p + q + 1).coerceAtMost(nUsed - 1)
        val tests = listOfNotNull(
            TimeSeries.ljungBox(f.residuals, boxLags, p + q),
            runCatching { TimeSeries.archLm(f.residuals) }.getOrNull()
        )
        val notes = buildList {
            if (tests[0].p < 0.05) add("The errors still follow each other (Ljung–Box p ${Ols.fmtP(tests[0].p)}): try more AR or MA terms.")
            if (p > 0 && largestRoot(phi) > 0.97) add("The AR part is close to a unit root: differencing once (d = 1) may suit it better.")
            if (q > 0 && largestRoot(theta.map { -it }.toDoubleArray()) > 0.97) add("The MA part is close to the edge of invertibility: the series may have been differenced once too often.")
            if (se.any { it.isNaN() }) add("Some standard errors can't be worked out: the estimate is at an edge, so try a smaller model.")
            tests.getOrNull(1)?.takeIf { it.p < 0.05 }?.let { add("The errors' swings cluster (ARCH p ${Ols.fmtP(it.p)}): intervals are too narrow in calm spells and too wide in rough ones. A GARCH model of the errors describes this.") }
        }
        return Fit(Order(p, d, q), constant, estimates, f.sigma2, f.logLik, aic, aicc, bic, nUsed, f.residuals, tests, notes, y, phi, theta, mu)
    }

    /** Every model up to [maxP] and [maxQ] at this [d], best (smallest AICc) first. */
    fun search(y: DoubleArray, d: Int, constant: Boolean = d == 0, maxP: Int = 3, maxQ: Int = 3): List<Fit> {
        val out = mutableListOf<Fit>()
        for (p in 0..maxP) for (q in 0..maxQ) runCatching { fit(y, p, d, q, constant) }.onSuccess { out += it }
        if (out.isEmpty()) throw DataError("No model up to ARIMA($maxP, $d, $maxQ) could be fitted")
        return out.sortedBy { if (it.aicc.isNaN()) it.aic else it.aicc }
    }

    data class Forecast(val mean: DoubleArray, val se: DoubleArray, val low: DoubleArray, val high: DoubleArray, val level: Double)

    /**
     * [h] steps ahead, with intervals from the exact forecast-error covariance of the ARMA part
     * (as R's predict.Arima), summed over the differencing for d > 0.
     */
    fun forecast(f: Fit, h: Int, level: Double = 0.95): Forecast {
        require(h in 1..500)
        val (p, d, q) = f.order
        var w = f.series
        val lasts = mutableListOf<Double>()
        repeat(d) { lasts += w.last(); w = DoubleArray(w.size - 1) { i -> w[i + 1] - w[i] } }
        val r = max(p, q + 1)
        val t = transition(f.phi, r)
        val rr = DoubleArray(r).also { it[0] = 1.0; for (i in 0 until q) it[i + 1] = f.theta[i] }
        val end = filter(w, f.mu, f.phi, f.theta, keepState = true) ?: throw DataError("That model can't forecast this series")
        var a = end.a!!; var pm = end.p!!
        val aList = ArrayList<DoubleArray>(h); val pList = ArrayList<Array<DoubleArray>>(h)
        for (s in 0 until h) {
            aList += a; pList += pm
            a = mulVec(t, a)
            pm = addOuter(mulTt(t, pm), rr)
        }
        val wf = DoubleArray(h) { aList[it][0] + f.mu }
        // Cov of the w forecast errors: C[i][j] = Z P_i (T')^(j−i) Z', for j ≥ i.
        val c = Array(h) { DoubleArray(h) }
        for (i in 0 until h) {
            var m = pList[i]
            for (j in i until h) {
                c[i][j] = m[0][0] * f.sigma2; c[j][i] = c[i][j]
                m = mulTransposed(m, t)
            }
        }
        // Back to levels: integrate d times; the error of step s is Σ_k C(s−k+d−1, d−1) e_k.
        var path = wf
        for (lev in lasts.indices.reversed()) {
            var acc = lasts[lev]
            val step = path
            path = DoubleArray(h) { acc += step[it]; acc }
        }
        val se = DoubleArray(h) { s ->
            val wts = DoubleArray(s + 1) { k -> if (d == 0) (if (k == s) 1.0 else 0.0) else choose(s - k + d - 1, d - 1) }
            var v = 0.0
            for (i in 0..s) for (j in 0..s) v += wts[i] * c[i][j] * wts[j]
            sqrt(max(v, 0.0))
        }
        val z = Dist.normalQuantile(1 - (1 - level) / 2)
        return Forecast(path, se, DoubleArray(h) { path[it] - z * se[it] }, DoubleArray(h) { path[it] + z * se[it] }, level)
    }

    private fun choose(n: Int, k: Int): Double {
        if (k < 0 || n < k) return 0.0
        var r = 1.0
        for (i in 1..k) r = r * (n - k + i) / i
        return r
    }

    // --- the Kalman filter ---

    internal class Filtered(val logLik: Double, val sigma2: Double, val residuals: DoubleArray, val a: DoubleArray?, val p: Array<DoubleArray>?)

    /**
     * The exact likelihood of w − [mu] as ARMA([phi], [theta]), σ² concentrated out. Once the
     * spread stops changing the gain is held, which is exact to rounding and makes long series quick.
     * Null outside the stationary region.
     */
    internal fun filter(w: DoubleArray, mu: Double, phi: DoubleArray, theta: DoubleArray, keepState: Boolean = false): Filtered? {
        val p = phi.size; val q = theta.size
        val r = max(p, q + 1)
        val t = transition(phi, r)
        val rr = DoubleArray(r).also { it[0] = 1.0; for (i in 0 until q) it[i + 1] = theta[i] }
        var pm = stationary(t, rr) ?: return null
        var a = DoubleArray(r)
        val n = w.size
        val res = DoubleArray(n)
        var ssq = 0.0; var sumLogF = 0.0
        var steady = false
        var k = DoubleArray(r); var fv = 0.0
        for (i in 0 until n) {
            val v = (w[i] - mu) - a[0]
            if (!steady) {
                fv = pm[0][0]
                if (!(fv > 0) || !fv.isFinite()) return null
                val tp0 = DoubleArray(r) { row -> (0 until r).sumOf { t[row][it] * pm[it][0] } }
                k = DoubleArray(r) { tp0[it] / fv }
                val next = addOuter(mulTt(t, pm), rr)
                for (x in 0 until r) for (y in 0 until r) next[x][y] -= k[x] * k[y] * fv
                var change = 0.0
                for (x in 0 until r) for (y in 0 until r) change = max(change, abs(next[x][y] - pm[x][y]))
                pm = next
                if (i > r && change < 1e-13) steady = true
            }
            ssq += v * v / fv
            sumLogF += ln(fv)
            res[i] = v / sqrt(fv)
            val ta = mulVec(t, a)
            a = DoubleArray(r) { ta[it] + k[it] * v }
        }
        val s2 = ssq / n
        if (!(s2 > 0)) return null
        val ll = -0.5 * (n * ln(2 * Math.PI * s2) + sumLogF + n)
        return Filtered(ll, s2, res, if (keepState) a else null, if (keepState) pm else null)
    }

    private fun transition(phi: DoubleArray, r: Int) = Array(r) { i -> DoubleArray(r) { j -> (if (j == 0 && i < phi.size) phi[i] else 0.0) + (if (j == i + 1) 1.0 else 0.0) } }

    /** P = T P T' + R R', solved directly (r is at most 6, so r² unknowns). */
    private fun stationary(t: Array<DoubleArray>, rr: DoubleArray): Array<DoubleArray>? {
        val r = rr.size
        val m = r * r
        val a = Array(m) { DoubleArray(m) }
        val b = DoubleArray(m)
        for (i in 0 until r) for (j in 0 until r) {
            val row = i * r + j
            b[row] = rr[i] * rr[j]
            a[row][row] += 1.0
            for (k in 0 until r) for (l in 0 until r) a[row][k * r + l] -= t[i][k] * t[j][l]
        }
        val x = solve(a, b) ?: return null
        return Array(r) { i -> DoubleArray(r) { j -> x[i * r + j] } }
    }

    private fun solve(a0: Array<DoubleArray>, b0: DoubleArray): DoubleArray? {
        val n = b0.size
        val a = Array(n) { a0[it].copyOf() }; val b = b0.copyOf()
        for (c in 0 until n) {
            val piv = (c until n).maxByOrNull { abs(a[it][c]) }!!
            if (abs(a[piv][c]) < 1e-14) return null
            val tr = a[c]; a[c] = a[piv]; a[piv] = tr
            val tb = b[c]; b[c] = b[piv]; b[piv] = tb
            for (r in c + 1 until n) {
                val f = a[r][c] / a[c][c]
                if (f == 0.0) continue
                for (k in c until n) a[r][k] -= f * a[c][k]
                b[r] -= f * b[c]
            }
        }
        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) { var s = b[r]; for (k in r + 1 until n) s -= a[r][k] * x[k]; x[r] = s / a[r][r] }
        return x
    }

    private fun mulVec(m: Array<DoubleArray>, v: DoubleArray) = DoubleArray(v.size) { i -> var s = 0.0; for (j in v.indices) s += m[i][j] * v[j]; s }
    /** T P T'. */
    private fun mulTt(t: Array<DoubleArray>, p: Array<DoubleArray>): Array<DoubleArray> {
        val r = p.size
        val tp = Array(r) { i -> DoubleArray(r) { j -> var s = 0.0; for (k in 0 until r) s += t[i][k] * p[k][j]; s } }
        return Array(r) { i -> DoubleArray(r) { j -> var s = 0.0; for (k in 0 until r) s += tp[i][k] * t[j][k]; s } }
    }
    /** M T'. */
    private fun mulTransposed(m: Array<DoubleArray>, t: Array<DoubleArray>): Array<DoubleArray> {
        val r = m.size
        return Array(r) { i -> DoubleArray(r) { j -> var s = 0.0; for (k in 0 until r) s += m[i][k] * t[j][k]; s } }
    }
    private fun addOuter(m: Array<DoubleArray>, v: DoubleArray): Array<DoubleArray> {
        for (i in v.indices) for (j in v.indices) m[i][j] += v[i] * v[j]
        return m
    }

    // --- keeping the AR part stationary and the MA part invertible ---

    /** Unconstrained numbers to stationary AR coefficients, through partial autocorrelations in (−1, 1). */
    internal fun pack(u: DoubleArray): DoubleArray {
        val n = u.size
        var phi = DoubleArray(0)
        for (k in 1..n) {
            val r = tanh(u[k - 1])
            phi = DoubleArray(k) { j -> if (j == k - 1) r else phi[j] - r * phi[k - 2 - j] }
        }
        return phi
    }

    /** Back again; null when [phi] isn't stationary. */
    internal fun unpack(phi: DoubleArray): DoubleArray? {
        var cur = phi.copyOf()
        val u = DoubleArray(phi.size)
        for (k in phi.size downTo 1) {
            val r = cur[k - 1]
            if (abs(r) >= 0.99999) return null
            u[k - 1] = atanh(r)
            cur = DoubleArray(k - 1) { j -> (cur[j] + r * cur[k - 2 - j]) / (1 - r * r) }
        }
        return u
    }

    /**
     * The largest inverse root's size (1 at a unit root): the companion matrix's spectral radius,
     * as ‖C^16384‖^(1/16384) by repeated squaring (complex roots included).
     */
    internal fun largestRoot(phi: DoubleArray): Double {
        if (phi.isEmpty()) return 0.0
        val r = phi.size
        var m = transition(phi, r)
        var logScale = 0.0
        repeat(14) {
            m = Array(r) { i -> DoubleArray(r) { j -> var s = 0.0; for (k in 0 until r) s += m[i][k] * m[k][j]; s } }
            logScale *= 2
            val norm = sqrt(m.sumOf { row -> row.sumOf { it * it } })
            if (norm == 0.0) return 0.0
            for (row in m) for (j in row.indices) row[j] /= norm
            logScale += ln(norm)
        }
        return kotlin.math.exp(logScale / 16384)
    }

    /**
     * Starting values by Hannan–Rissanen: a long autoregression's errors stand in for the MA part,
     * then least squares on lags of both. Shrunk toward 0 until stationary and invertible.
     */
    private fun start(w: DoubleArray, p: Int, q: Int, constant: Boolean): Pair<DoubleArray, DoubleArray> {
        if (p == 0 && q == 0) return DoubleArray(0) to DoubleArray(0)
        val mean = if (constant) w.average() else 0.0
        val x = DoubleArray(w.size) { w[it] - mean }
        val n = x.size
        val e = if (q == 0) DoubleArray(n) else {
            val m = minOf(n / 3, max(p + q + 2, (10 * kotlin.math.log10(n.toDouble())).toInt())).coerceAtLeast(1)
            val cols = (1..m).map { lag -> DoubleArray(n - m) { x[m + it - lag] } }
            val ls = runCatching { Linalg.leastSquares(cols, DoubleArray(n - m) { x[m + it] }) }.getOrNull()
            DoubleArray(n) { t -> if (ls == null || t < m) 0.0 else x[t] - (1..m).sumOf { ls.beta[it - 1] * x[t - it] } }
        }
        val s = max(p, q) + (if (q > 0) minOf(n / 3, max(p + q + 2, (10 * kotlin.math.log10(n.toDouble())).toInt())) else 0)
        var phi = DoubleArray(p); var theta = DoubleArray(q)
        if (n - s > p + q + 2) {
            val cols = (1..p).map { lag -> DoubleArray(n - s) { x[s + it - lag] } } + (1..q).map { lag -> DoubleArray(n - s) { e[s + it - lag] } }
            runCatching { Linalg.leastSquares(cols, DoubleArray(n - s) { x[s + it] }) }.getOrNull()?.let { ls ->
                phi = DoubleArray(p) { ls.beta[it] }; theta = DoubleArray(q) { ls.beta[p + it] }
            }
        }
        repeat(12) {
            val ok = (p == 0 || unpack(phi) != null) && (q == 0 || unpack(DoubleArray(q) { -theta[it] }) != null)
            if (ok) return phi to theta
            phi = DoubleArray(p) { phi[it] * 0.5 }; theta = DoubleArray(q) { theta[it] * 0.5 }
        }
        return DoubleArray(p) to DoubleArray(q)
    }
}
