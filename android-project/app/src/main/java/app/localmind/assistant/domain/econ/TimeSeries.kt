package app.localmind.assistant.domain.econ

import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * (1.68) A column read as a series in row order, and the first questions about it: how it
 * follows itself (ACF, PACF, Ljung–Box), whether it wanders (ADF, KPSS) and whether its swings
 * cluster (ARCH LM). Checked against R and statsmodels on R's lh series.
 */
object TimeSeries {

    const val MAX_LENGTH = 20_000

    enum class Transform(val label: String) {
        LEVEL("Level"), LOG("Log"), CHANGE("Change"), LOG_RETURN("Log return")
    }

    /** A series: its values, what each row is called (a date, or the row number), and how it was made. */
    data class Series(val name: String, val values: DoubleArray, val labels: List<String>, val note: String?)

    /**
     * The column [name] as a series, after [transform], on the rows [filter] keeps. Missing values
     * at either end are dropped; one in the middle is refused (a model of a series needs every
     * step). The last [MAX_LENGTH] values are kept.
     */
    fun series(data: Dataset, name: String, transform: Transform, filter: String = ""): Series {
        val c = data.column(name) ?: throw DataError("There's no column called $name")
        val raw = c.numbers ?: throw DataError("$name is text: pick a column of numbers")
        val use = filter.takeIf { it.isNotBlank() }?.let { Formula.condition(data, it) }
        val rows = (0 until data.rows).filter { use == null || use[it] }
        val dates = data.columns.firstOrNull { it.name.lowercase() in DATE_NAMES && it.text != null }?.text
        var v = DoubleArray(rows.size) { raw[rows[it]] }
        var labels = rows.map { r -> dates?.get(r)?.takeIf { it.isNotEmpty() } ?: "${r + 1}" }
        if (transform == Transform.LOG || transform == Transform.LOG_RETURN) {
            if (v.any { it.isFinite() && it <= 0 }) throw DataError("$name has values of 0 or less, which have no log")
            v = DoubleArray(v.size) { ln(v[it]) }
        }
        if (transform == Transform.CHANGE || transform == Transform.LOG_RETURN) {
            v = DoubleArray(v.size) { if (it == 0) Double.NaN else v[it] - v[it - 1] }
        }
        val first = v.indexOfFirst { it.isFinite() }
        val last = v.indexOfLast { it.isFinite() }
        if (first < 0) throw DataError("$name has no values here")
        val inner = (first..last).filter { !v[it].isFinite() }
        if (inner.isNotEmpty()) throw DataError("$name has ${inner.size} missing ${if (inner.size == 1) "value" else "values"} inside (row ${labels[inner[0]]}): a series needs every step. Choose rows without gaps.")
        var from = first
        var note: String? = null
        if (last - first + 1 > MAX_LENGTH) { from = last - MAX_LENGTH + 1; note = "The last ${"%,d".format(MAX_LENGTH)} values" }
        val out = v.copyOfRange(from, last + 1)
        if (out.size < MIN_LENGTH) throw DataError("A series needs at least $MIN_LENGTH values (this has ${out.size})")
        val title = when (transform) {
            Transform.LEVEL -> name
            Transform.LOG -> "log($name)"
            Transform.CHANGE -> "Δ$name"
            Transform.LOG_RETURN -> "Δlog($name)"
        }
        return Series(title, out, labels.subList(from, last + 1), note)
    }

    const val MIN_LENGTH = 12
    private val DATE_NAMES = setOf("date", "time", "period", "day", "month", "quarter", "year_month")

    // --- how a series follows itself ---

    /** Autocorrelations at lags 1..[m], as R's acf (deviations from the mean, over the whole sum of squares). */
    fun acf(x: DoubleArray, m: Int): DoubleArray {
        val mean = x.average()
        val d = DoubleArray(x.size) { x[it] - mean }
        val c0 = d.sumOf { it * it }
        if (c0 == 0.0) return DoubleArray(m) { Double.NaN }
        return DoubleArray(m) { k0 -> val k = k0 + 1; var s = 0.0; for (t in 0 until x.size - k) s += d[t] * d[t + k]; s / c0 }
    }

    /** Partial autocorrelations by Durbin–Levinson on [acf], as R's pacf. */
    fun pacf(x: DoubleArray, m: Int): DoubleArray {
        val r = acf(x, m)
        val out = DoubleArray(m)
        var phi = DoubleArray(0)
        for (k in 1..m) {
            val a = if (k == 1) r[0] else {
                var num = r[k - 1]; var den = 1.0
                for (j in 0 until k - 1) { num -= phi[j] * r[k - 2 - j]; den -= phi[j] * r[j] }
                num / den
            }
            phi = DoubleArray(k) { j -> if (j == k - 1) a else phi[j] - a * phi[k - 2 - j] }
            out[k - 1] = a
        }
        return out
    }

    /** How many lags to show: R's 10·log10(n), within the series. */
    fun lagsToShow(n: Int) = (10 * kotlin.math.log10(n.toDouble())).toInt().coerceIn(1, n - 1).coerceAtMost(60)

    /** Ljung–Box Q at [m] lags, its χ² on m − [fitted] degrees of freedom (fitted: a model's p + q). */
    fun ljungBox(x: DoubleArray, m: Int = defaultBoxLags(x.size), fitted: Int = 0): Ols.Test {
        val n = x.size
        val r = acf(x, m)
        var q = 0.0
        for (k in 1..m) q += r[k - 1] * r[k - 1] / (n - k)
        q *= n * (n + 2.0)
        val df = m - fitted
        val p = if (df > 0) Dist.chiUpper(q, df.toDouble()) else Double.NaN
        return Ols.Test("Ljung–Box", q, "χ²($df), $m lags", p,
            if (p < 0.05) "The values follow each other more than chance would: something is left to model." else "No sign of the values following each other beyond chance.")
    }

    fun defaultBoxLags(n: Int) = minOf(10, n / 5).coerceAtLeast(1)

    // --- does it wander? ---

    enum class Deterministic(val label: String) { NONE("None"), CONSTANT("Constant"), TREND("Constant and trend") }

    /** A unit-root or stationarity test: its statistic, lags, sample and critical values at 10%, 5% and 1%. */
    data class RootTest(
        val name: String, val statistic: Double, val lags: Int, val n: Int,
        val critical: List<Pair<String, Double>>, val rejected: Int, val reading: String
    )

    /**
     * Augmented Dickey–Fuller, as statsmodels' adfuller: Δy on y₋₁, [det] and lagged Δy, the lags
     * chosen by AIC up to 12(n/100)^¼ on a common sample, then refitted. Critical values by
     * MacKinnon's (2010) response surfaces. The null is a unit root.
     */
    fun adf(y: DoubleArray, det: Deterministic = Deterministic.CONSTANT, lags: Int? = null): RootTest {
        val nobs = y.size
        val ntrend = det.ordinal
        val maxlag = minOf(nobs / 2 - ntrend - 1, ceil(12 * (nobs / 100.0).pow(0.25)).toInt())
        if (maxlag < 0) throw DataError("Too few values for a unit-root test")
        val k = lags?.coerceIn(0, maxlag) ?: run {
            var best = Double.POSITIVE_INFINITY; var bestK = 0
            for (k in 0..maxlag) {
                val (x, yy) = adfDesign(y, maxlag, det, k)
                val aic = aicOf(x, yy) ?: continue
                if (aic < best) { best = aic; bestK = k }
            }
            bestK
        }
        val (x, yy) = adfDesign(y, k, det, k)
        val ls = runCatching { Linalg.leastSquares(x, yy) }.getOrElse { throw DataError("The series is constant here: there's nothing to test") }
        val n = yy.size; val kk = x.size
        val e = DoubleArray(n) { i -> yy[i] - (0 until kk).sumOf { x[it][i] * ls.beta[it] } }
        val s2 = e.sumOf { it * it } / (n - kk)
        val t = ls.beta[0] / sqrt(s2 * ls.xtxInverse[0][0])
        val crit = MACKINNON.getValue(det).map { (lvl, b) -> lvl to b[0] + b[1] / n + b[2] / (n.toDouble() * n) + b[3] / (n.toDouble() * n * n) }
        val rejected = crit.count { t < it.second }
        return RootTest("Augmented Dickey–Fuller", t, k, n, crit, rejected,
            if (crit[1].second > t) "Below the 5% value: no unit root, the series comes back to its ${if (det == Deterministic.TREND) "trend" else "mean"}."
            else "Not below the 5% value: it may wander (a unit root). Differences or returns are usually modelled instead.")
    }

    /** The common-sample design: columns y₋₁, lagged Δy (the first [use] of [maxlag]), constant, trend. */
    private fun adfDesign(y: DoubleArray, maxlag: Int, det: Deterministic, use: Int): Pair<List<DoubleArray>, DoubleArray> {
        val dy = DoubleArray(y.size - 1) { y[it + 1] - y[it] }
        val n = dy.size - maxlag
        if (n <= use + det.ordinal + 1) throw DataError("Too few values for a unit-root test")
        val yy = DoubleArray(n) { dy[maxlag + it] }
        val cols = mutableListOf(DoubleArray(n) { y[maxlag + it] })
        for (i in 1..use) cols += DoubleArray(n) { dy[maxlag + it - i] }
        if (det != Deterministic.NONE) cols += DoubleArray(n) { 1.0 }
        if (det == Deterministic.TREND) cols += DoubleArray(n) { (maxlag + 1 + it).toDouble() }
        return cols to yy
    }

    private fun aicOf(x: List<DoubleArray>, y: DoubleArray): Double? {
        val ls = runCatching { Linalg.leastSquares(x, y) }.getOrNull() ?: return null
        val n = y.size
        val ssr = (0 until n).sumOf { i -> val e = y[i] - x.indices.sumOf { x[it][i] * ls.beta[it] }; e * e }
        val llf = -n / 2.0 * (ln(2 * Math.PI) + ln(ssr / n) + 1)
        return -2 * llf + 2 * x.size
    }

    /** MacKinnon (2010), Table 2: β∞, β1, β2, β3 for 10%, 5% and 1%, one series. */
    private val MACKINNON = mapOf(
        Deterministic.NONE to listOf("10%" to doubleArrayOf(-1.61682, 0.2656, -2.714, 25.364), "5%" to doubleArrayOf(-1.94100, -0.2686, -3.365, 31.223), "1%" to doubleArrayOf(-2.56574, -2.2358, -3.627, 0.0)),
        Deterministic.CONSTANT to listOf("10%" to doubleArrayOf(-2.56677, -1.5384, -2.809, 0.0), "5%" to doubleArrayOf(-2.86154, -2.8903, -4.234, -40.040), "1%" to doubleArrayOf(-3.43035, -6.5393, -16.786, -79.433)),
        Deterministic.TREND to listOf("10%" to doubleArrayOf(-3.12705, -2.5856, -3.925, -22.380), "5%" to doubleArrayOf(-3.41049, -4.3904, -9.036, -45.374), "1%" to doubleArrayOf(-3.95877, -9.0531, -28.428, -134.155))
    )

    /**
     * KPSS (Kwiatkowski, Phillips, Schmidt and Shin 1992): the null is that the series is
     * stationary around its mean (or trend). Newey–West spread with ⌈12(n/100)^¼⌉ lags, as
     * statsmodels' "legacy" choice; the paper's critical values.
     */
    fun kpss(y: DoubleArray, det: Deterministic = Deterministic.CONSTANT): RootTest {
        val n = y.size
        val trend = det == Deterministic.TREND
        val e = if (!trend) { val m = y.average(); DoubleArray(n) { y[it] - m } } else {
            val ls = Linalg.leastSquares(listOf(DoubleArray(n) { 1.0 }, DoubleArray(n) { it + 1.0 }), y)
            DoubleArray(n) { y[it] - ls.beta[0] - ls.beta[1] * (it + 1) }
        }
        val lags = minOf(ceil(12 * (n / 100.0).pow(0.25)).toInt(), n - 1)
        var s = 0.0; var eta = 0.0
        for (v in e) { s += v; eta += s * s }
        eta /= n.toDouble() * n
        var s2 = e.sumOf { it * it }
        for (k in 1..lags) { var c = 0.0; for (t in k until n) c += e[t] * e[t - k]; s2 += 2 * (1 - k / (lags + 1.0)) * c }
        s2 /= n
        val stat = if (s2 > 0) eta / s2 else Double.NaN
        val crit = if (trend) listOf("10%" to 0.119, "5%" to 0.146, "1%" to 0.216) else listOf("10%" to 0.347, "5%" to 0.463, "1%" to 0.739)
        val rejected = crit.count { stat > it.second }
        return RootTest("KPSS", stat, lags, n, crit, rejected,
            if (stat > crit[1].second) "Above the 5% value: not stationary around its ${if (trend) "trend" else "mean"}."
            else "Not above the 5% value: consistent with a series that stays around its ${if (trend) "trend" else "mean"}.")
    }

    /** The two tests read together, as the usual advice goes: ADF's null is a unit root, KPSS's its absence. */
    fun verdict(adf: RootTest, kpss: RootTest): String {
        val a = adf.statistic < adf.critical[1].second
        val k = kpss.statistic > kpss.critical[1].second
        return when {
            a && !k -> "Both point the same way: stationary. It can be modelled as it is."
            !a && k -> "Both point the same way: it wanders. Model its changes (or returns) instead."
            a && k -> "They disagree: perhaps stationary but with a break or a slow drift. Look at the plot before choosing."
            else -> "Neither is sure: with this many values the tests can't tell. Differences are the cautious choice."
        }
    }

    // --- do its swings cluster? ---

    /** Engle's ARCH LM test: squared deviations on their own [q] lags, n·R² against χ²(q). */
    fun archLm(e: DoubleArray, q: Int = 4): Ols.Test {
        val mean = e.average()
        val e2 = DoubleArray(e.size) { (e[it] - mean).let { d -> d * d } }
        val n = e2.size - q
        if (n <= q + 2) throw DataError("Too few values for the ARCH test")
        val y = DoubleArray(n) { e2[q + it] }
        val x = listOf(DoubleArray(n) { 1.0 }) + (1..q).map { lag -> DoubleArray(n) { e2[q + it - lag] } }
        val ls = runCatching { Linalg.leastSquares(x, y) }.getOrNull()
        val lm = if (ls == null) 0.0 else {
            val my = y.average()
            var ssr = 0.0; var sst = 0.0
            for (i in 0 until n) { val f = x.indices.sumOf { x[it][i] * ls.beta[it] }; ssr += (y[i] - f) * (y[i] - f); sst += (y[i] - my) * (y[i] - my) }
            if (sst > 0) n * (1 - ssr / sst) else 0.0
        }
        val p = Dist.chiUpper(lm, q.toDouble())
        return Ols.Test("ARCH LM", lm, "χ²($q)", p,
            if (p < 0.05) "Big moves bunch together: the swings cluster, which a GARCH model describes." else "No sign of the swings bunching together.")
    }
}
