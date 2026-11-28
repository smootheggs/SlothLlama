package app.localmind.assistant.domain.econ

import app.localmind.assistant.domain.math.MathEngine
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * (1.62) Ordinary least squares, with what a statsmodels or Stata user expects beside the
 * coefficients: robust (HC0–HC3) and Newey–West standard errors, the F-test, information
 * criteria, and the usual diagnostics, each with a plain note when it matters.
 */
object Ols {

    enum class Errors(val label: String) {
        CLASSIC("Classic"),
        HC0("Robust HC0 (White)"),
        HC1("Robust HC1 (Stata's robust)"),
        HC2("Robust HC2"),
        HC3("Robust HC3 (best in small samples)"),
        HAC("Newey–West (HAC)"),
        CLUSTER("Clustered (CR1, as Stata's vce(cluster))")
    }

    data class Coefficient(
        val name: String, val estimate: Double, val se: Double, val t: Double, val p: Double,
        val low: Double, val high: Double, val vif: Double?
    )

    data class Test(val name: String, val statistic: Double, val df: String, val p: Double, val reading: String)

    /** Something worth saying about the fit, most important first, as JASP's footnotes do. */
    data class Note(val level: Level, val text: String) {
        enum class Level { WARN, INFO }
    }

    data class Fit(
        val design: Design,
        val errors: Errors,
        val hacLags: Int,
        val coefficients: List<Coefficient>,
        val n: Int, val k: Int, val dfResid: Int,
        /** The degrees of freedom for t and F: n − k, or the clusters less one when clustered. */
        val dfTest: Int,
        /** How many clusters, when clustered. */
        val clusters: Int?,
        val r2: Double, val adjR2: Double,
        val f: Double?, val fP: Double?, val fDf: Pair<Int, Int>?,
        val residualSe: Double, val ssr: Double,
        val logLik: Double, val aic: Double, val bic: Double,
        val conditionNumber: Double,
        val tests: List<Test>,
        val notes: List<Note>,
        val fitted: DoubleArray, val residuals: DoubleArray, val leverage: DoubleArray, val cooks: DoubleArray,
        /** The covariance used for the standard errors. */
        val cov: Array<DoubleArray>
    )

    /** Newey and West's (1994) rule of thumb for the lags: ⌊4(n/100)^(2/9)⌋. */
    fun defaultLags(n: Int) = floor(4 * (n / 100.0).pow(2.0 / 9)).toInt().coerceAtLeast(1)

    /**
     * [groups] gives each of the design's rows its cluster, for [Errors.CLUSTER] (one label per
     * used row, in the design's order).
     */
    fun fit(d: Design, errors: Errors = Errors.CLASSIC, lags: Int? = null, level: Double = 0.95, groups: List<String>? = null): Fit {
        val n = d.n
        val k = d.k
        if (errors == Errors.CLUSTER) {
            if (groups == null || groups.size != n) throw DataError("Clustered errors need a column that says which group each row is in")
            if (groups.toSet().size < 2) throw DataError("Clustered errors need at least two groups")
        }
        val ls = try {
            Linalg.leastSquares(d.x, d.y)
        } catch (e: Linalg.Collinear) {
            throw DataError("${d.names[e.column]} is an exact combination of the columns before it (perfect collinearity): leave it out")
        }
        val b = ls.beta
        val xtxInv = ls.xtxInverse
        val fitted = DoubleArray(n) { i -> var s = 0.0; for (j in 0 until k) s += d.x[j][i] * b[j]; s }
        val e = DoubleArray(n) { d.y[it] - fitted[it] }
        val ssr = e.sumOf { it * it }
        val dfResid = n - k
        val s2 = ssr / dfResid
        val yMean = d.y.average()
        val tss = if (d.intercept) d.y.sumOf { (it - yMean) * (it - yMean) } else d.y.sumOf { it * it }
        val r2 = 1 - ssr / tss
        val dfModel = k - if (d.intercept) 1 else 0
        val adjR2 = 1 - (1 - r2) * (n - if (d.intercept) 1 else 0) / dfResid
        // Leverage h_i = x_i'(X'X)⁻¹x_i.
        val h = DoubleArray(n) { i ->
            var s = 0.0
            for (a in 0 until k) for (c in 0 until k) s += d.x[a][i] * xtxInv[a][c] * d.x[c][i]
            s
        }
        val hac = lags ?: defaultLags(n)
        val cov = covariance(d, e, h, xtxInv, s2, errors, hac, groups)
        val g = if (errors == Errors.CLUSTER) groups!!.toSet().size else null
        // Clustered: t and F on G − 1 degrees of freedom, as Stata does.
        val dfTest = g?.minus(1) ?: dfResid
        val tq = Dist.tQuantile(1 - (1 - level) / 2, dfTest.toDouble())
        val vifs = vif(d)
        val coefficients = (0 until k).map { j ->
            val se = sqrt(cov[j][j])
            val t = b[j] / se
            Coefficient(d.names[j], b[j], se, t, Dist.tTwoSided(t, dfTest.toDouble()), b[j] - tq * se, b[j] + tq * se, vifs[j])
        }
        // Overall F: all slopes 0, a Wald test with the chosen covariance (so robust when it is).
        val slopes = (0 until k).filter { !(d.intercept && it == 0) }
        val fStat = if (slopes.isEmpty()) null else wald(b, cov, slopes)
        val fP = fStat?.let { Dist.fUpper(it, slopes.size.toDouble(), dfTest.toDouble()) }
        val logLik = -n / 2.0 * (ln(2 * Math.PI) + ln(ssr / n) + 1)
        val cooks = DoubleArray(n) { i -> e[i] * e[i] * h[i] / (k * s2 * (1 - h[i]) * (1 - h[i])) }
        val cond = condition(d)
        val tests = diagnostics(d, e, fitted)
        val fit = Fit(
            d, errors, hac, coefficients, n, k, dfResid, dfTest, g, r2, adjR2,
            fStat, fP, if (fStat != null) slopes.size to dfTest else null,
            sqrt(s2), ssr, logLik, -2 * logLik + 2 * k, -2 * logLik + k * ln(n.toDouble()),
            cond, tests, emptyList(), fitted, e, h, cooks, cov
        )
        return fit.copy(notes = notes(fit))
    }

    private fun covariance(
        d: Design, e: DoubleArray, h: DoubleArray, xtxInv: Array<DoubleArray>, s2: Double, errors: Errors, lags: Int, groups: List<String>?
    ): Array<DoubleArray> {
        val n = d.n
        val k = d.k
        if (errors == Errors.CLASSIC) return Array(k) { a -> DoubleArray(k) { c -> s2 * xtxInv[a][c] } }
        if (errors == Errors.CLUSTER) {
            // Σ over clusters of (Σ x_i e_i)(Σ x_i e_i)', then Stata's G/(G−1) · (n−1)/(n−k).
            val sums = LinkedHashMap<String, DoubleArray>()
            for (i in 0 until n) {
                val u = sums.getOrPut(groups!![i]) { DoubleArray(k) }
                for (a in 0 until k) u[a] += d.x[a][i] * e[i]
            }
            val meat = Array(k) { DoubleArray(k) }
            for (u in sums.values) for (a in 0 until k) for (c in 0 until k) meat[a][c] += u[a] * u[c]
            val g = sums.size.toDouble()
            val scale = g / (g - 1) * (n - 1.0) / (n - k)
            val v = Linalg.multiply(Linalg.multiply(xtxInv, meat), xtxInv)
            return Array(k) { a -> DoubleArray(k) { c -> v[a][c] * scale } }
        }
        // The "meat": Σ w_i e_i² x_i x_i', plus Newey–West's weighted cross terms.
        val meat = Array(k) { DoubleArray(k) }
        for (i in 0 until n) {
            val w = when (errors) {
                Errors.HC2 -> e[i] * e[i] / (1 - h[i])
                Errors.HC3 -> e[i] * e[i] / ((1 - h[i]) * (1 - h[i]))
                else -> e[i] * e[i]
            }
            for (a in 0 until k) for (c in 0 until k) meat[a][c] += w * d.x[a][i] * d.x[c][i]
        }
        if (errors == Errors.HAC) {
            for (l in 1..minOf(lags, n - 1)) {
                val weight = 1 - l.toDouble() / (lags + 1)
                for (t in l until n) {
                    val ee = e[t] * e[t - l] * weight
                    for (a in 0 until k) for (c in 0 until k) meat[a][c] += ee * (d.x[a][t] * d.x[c][t - l] + d.x[a][t - l] * d.x[c][t])
                }
            }
        }
        val bread = Linalg.multiply(Linalg.multiply(xtxInv, meat), xtxInv)
        // HC1 and Newey–West carry Stata's small-sample factor n/(n − k).
        val scale = if (errors == Errors.HC1 || errors == Errors.HAC) n.toDouble() / (n - k) else 1.0
        return Array(k) { a -> DoubleArray(k) { c -> bread[a][c] * scale } }
    }

    /** Wald F for "these coefficients are all 0". */
    fun wald(b: DoubleArray, cov: Array<DoubleArray>, which: List<Int>): Double? {
        val sub = Array(which.size) { a -> DoubleArray(which.size) { c -> cov[which[a]][which[c]] } }
        val inv = Linalg.inverseSpd(sub) ?: return null
        var w = 0.0
        for (a in which.indices) for (c in which.indices) w += b[which[a]] * inv[a][c] * b[which[c]]
        return w / which.size
    }

    /** Variance inflation: 1/(1 − R²) of each regressor on the others (with an intercept). */
    private fun vif(d: Design): List<Double?> {
        val slopes = d.x.indices.filter { !(d.intercept && it == 0) }
        if (slopes.size < 2) return List(d.k) { null }
        return d.x.indices.map { j ->
            if (j !in slopes) return@map null
            val others = listOf(DoubleArray(d.n) { 1.0 }) + slopes.filter { it != j }.map { d.x[it] }
            val r2 = runCatching { rSquared(others, d.x[j]) }.getOrNull() ?: return@map Double.POSITIVE_INFINITY
            if (r2 >= 1) Double.POSITIVE_INFINITY else 1 / (1 - r2)
        }
    }

    private fun rSquared(x: List<DoubleArray>, y: DoubleArray): Double {
        val ls = Linalg.leastSquares(x, y)
        val mean = y.average()
        var ssr = 0.0
        var tss = 0.0
        for (i in y.indices) {
            var f = 0.0
            for (j in x.indices) f += x[j][i] * ls.beta[j]
            ssr += (y[i] - f) * (y[i] - f)
            tss += (y[i] - mean) * (y[i] - mean)
        }
        return 1 - ssr / tss
    }

    /** Belsley's condition number: of the regressors scaled to unit length. Above 30 is trouble. */
    private fun condition(d: Design): Double {
        val k = d.k
        val norms = d.x.map { c -> sqrt(c.sumOf { it * it }) }
        val m = Array(k) { a -> DoubleArray(k) { c -> var s = 0.0; for (i in 0 until d.n) s += d.x[a][i] * d.x[c][i]; s / (norms[a] * norms[c]) } }
        val ev = Linalg.eigenvalues(m)
        val lo = ev.minOrNull() ?: return Double.NaN
        val hi = ev.maxOrNull() ?: return Double.NaN
        return if (lo <= 0) Double.POSITIVE_INFINITY else sqrt(hi / lo)
    }

    private fun diagnostics(d: Design, e: DoubleArray, fitted: DoubleArray): List<Test> {
        val n = d.n
        val out = mutableListOf<Test>()
        // Breusch–Pagan (Koenker's studentised form): e² on the regressors.
        val slopes = d.x.indices.filter { !(d.intercept && it == 0) }
        if (slopes.isNotEmpty()) {
            val e2 = DoubleArray(n) { e[it] * e[it] }
            val aux = listOf(DoubleArray(n) { 1.0 }) + slopes.map { d.x[it] }
            runCatching { rSquared(aux, e2) }.getOrNull()?.let { r2 ->
                val lm = n * r2
                val p = Dist.chiUpper(lm, slopes.size.toDouble())
                out += Test("Breusch–Pagan", lm, "χ²(${slopes.size})", p,
                    if (p < 0.05) "The spread of the residuals changes with the regressors: use robust errors." else "No sign the residuals' spread changes with the regressors.")
            }
        }
        // Durbin–Watson: near 2 is no first-order autocorrelation (meaningful when rows are in time order).
        var num = 0.0
        for (i in 1 until n) num += (e[i] - e[i - 1]) * (e[i] - e[i - 1])
        val dw = num / e.sumOf { it * it }
        out += Test("Durbin–Watson", dw, "", Double.NaN,
            when {
                dw < 1.5 -> "Below 1.5: residuals next to each other move together (if rows are in time order, use Newey–West)."
                dw > 2.5 -> "Above 2.5: residuals next to each other alternate."
                else -> "Close to 2: no sign of residuals following each other."
            })
        // Jarque–Bera: skewness and kurtosis of the residuals against a normal's.
        val m2 = e.sumOf { it * it } / n
        val m3 = e.sumOf { it * it * it } / n
        val m4 = e.sumOf { it * it * it * it } / n
        val skew = m3 / m2.pow(1.5)
        val kurt = m4 / (m2 * m2)
        val jb = n / 6.0 * (skew * skew + (kurt - 3) * (kurt - 3) / 4)
        val jbP = Dist.chiUpper(jb, 2.0)
        out += Test("Jarque–Bera", jb, "χ²(2)", jbP,
            "Skew ${fmt(skew, 3)}, kurtosis ${fmt(kurt, 3)}. " + if (jbP < 0.05) "The residuals aren't normal: with few rows, treat p-values with care." else "No sign the residuals aren't normal.")
        // Ramsey RESET: do the fitted values squared and cubed add anything?
        if (n > d.k + 3) {
            // Powers of the standardised fit: the same test (the intercept and the fit are already
            // in the model), without cubing numbers in the tens of thousands.
            val mean = fitted.average()
            val sd = sqrt(fitted.sumOf { (it - mean) * (it - mean) } / n).takeIf { it > 0 } ?: 1.0
            val z = DoubleArray(n) { (fitted[it] - mean) / sd }
            val yhat2 = DoubleArray(n) { z[it] * z[it] }
            val yhat3 = DoubleArray(n) { z[it] * z[it] * z[it] }
            runCatching {
                val big = Linalg.leastSquares(d.x + listOf(yhat2, yhat3), d.y)
                var ssrBig = 0.0
                for (i in 0 until n) {
                    var f = 0.0
                    for (j in 0 until d.k + 2) f += (if (j < d.k) d.x[j][i] else if (j == d.k) yhat2[i] else yhat3[i]) * big.beta[j]
                    ssrBig += (d.y[i] - f) * (d.y[i] - f)
                }
                val ssr = e.sumOf { it * it }
                val df2 = n - d.k - 2
                val f = ((ssr - ssrBig) / 2) / (ssrBig / df2)
                val p = Dist.fUpper(f, 2.0, df2.toDouble())
                out += Test("RESET", f, "F(2, $df2)", p,
                    if (p < 0.05) "Powers of the fit add something: a log, a square or an interaction may be missing." else "No sign the model's shape is wrong.")
            }
        }
        return out
    }

    private fun notes(f: Fit): List<Note> {
        val out = mutableListOf<Note>()
        val d = f.design
        if (d.dropped > 0) out += Note(Note.Level.INFO, "${d.dropped} ${if (d.dropped == 1) "row was" else "rows were"} left out for a missing value.")
        if (f.n < 30) out += Note(Note.Level.WARN, "Only ${f.n} rows: estimates are rough, and the tests have little power.")
        val bp = f.tests.firstOrNull { it.name == "Breusch–Pagan" }
        if (bp != null && bp.p < 0.05 && f.errors == Errors.CLASSIC) out += Note(Note.Level.WARN, "The residuals' spread isn't constant (Breusch–Pagan p = ${fmtP(bp.p)}): switch to robust errors (HC3).")
        val dw = f.tests.firstOrNull { it.name == "Durbin–Watson" }
        if (dw != null && dw.statistic < 1.5 && f.errors != Errors.HAC) out += Note(Note.Level.WARN, "Durbin–Watson is ${fmt(dw.statistic, 3)}: if the rows are in time order, the errors are autocorrelated; use Newey–West.")
        val highVif = f.coefficients.filter { (it.vif ?: 0.0) > 10 }
        if (highVif.isNotEmpty()) out += Note(Note.Level.WARN, "${highVif.joinToString(", ") { it.name }} ${if (highVif.size == 1) "has" else "have"} a VIF above 10: they overlap with other regressors, so their own effects are hard to tell apart.")
        if (f.conditionNumber > 30) out += Note(Note.Level.WARN, "Condition number ${fmt(f.conditionNumber, 3)} (above 30): the regressors are close to collinear, so small changes in the data can swing the coefficients.")
        // Cook's distance: above 1 always matters; above 4/n is worth a look in a small sample
        // (in a large one, about 5% of rows pass it by chance).
        val worst = f.cooks.indices.maxByOrNull { f.cooks[it] }
        val strong = f.cooks.count { it > 1.0 }
        val loose = f.cooks.count { it > 4.0 / f.n }
        when {
            worst == null -> Unit
            strong > 0 -> out += Note(Note.Level.WARN, "$strong ${if (strong == 1) "row pulls" else "rows pull"} the fit hard (Cook's distance above 1); the most is row ${d.rows[worst] + 1}. Check ${if (strong == 1) "it isn't" else "they aren't"} an error.")
            loose > 0 && f.n <= 200 -> out += Note(Note.Level.INFO, "$loose ${if (loose == 1) "row has" else "rows have"} a large pull on the fit (Cook's distance above 4/n); the most is row ${d.rows[worst] + 1}.")
        }
        val reset = f.tests.firstOrNull { it.name == "RESET" }
        if (reset != null && reset.p < 0.05) out += Note(Note.Level.WARN, "RESET p = ${fmtP(reset.p)}: the model's shape may be wrong (a log, square or interaction missing).")
        return out.sortedBy { it.level.ordinal }
    }

    // --- tests of the user's own ---

    /**
     * A test of linear restrictions, written in the coefficients' names or as b0, b1, …:
     * "mkt = 1", "b2 = b3", "x2 = 0, x3 = 0". Wald F with the fit's covariance.
     */
    fun hypothesis(f: Fit, text: String): Test {
        val parts = text.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty() || parts.size > f.k) throw DataError("Write a restriction like b1 = 0, or mkt = 1")
        val names = f.coefficients.map { it.name }
        // Each restriction as r'β = q: read by trying unit coefficients, as the solver does.
        val rows = parts.map { restriction(it, names) }
        val q = rows.size
        val rb = DoubleArray(q) { i -> rows[i].first.indices.sumOf { j -> rows[i].first[j] * f.coefficients[j].estimate } - rows[i].second }
        val rvr = Array(q) { a -> DoubleArray(q) { c ->
            var s = 0.0
            for (i in 0 until f.k) for (j in 0 until f.k) s += rows[a].first[i] * f.cov[i][j] * rows[c].first[j]
            s
        } }
        val inv = Linalg.inverseSpd(rvr) ?: throw DataError("Those restrictions repeat each other")
        var w = 0.0
        for (a in 0 until q) for (c in 0 until q) w += rb[a] * inv[a][c] * rb[c]
        val stat = w / q
        val p = Dist.fUpper(stat, q.toDouble(), f.dfTest.toDouble())
        return Test("Wald: $text", stat, "F($q, ${f.dfTest})", p,
            if (p < 0.05) "Rejected at 5%: the data don't fit ${if (q == 1) "this restriction" else "these restrictions"}." else "Not rejected at 5%: the data are consistent with it.")
    }

    private fun restriction(text: String, names: List<String>): Pair<DoubleArray, Double> {
        val sides = text.split('=')
        if (sides.size != 2) throw DataError("Each restriction needs one =: $text")
        val expr = "(${sides[0]}) - (${sides[1]})"
        val k = names.size
        // Stand-ins for the coefficients: by name (longest first) or by b0, b1, ….
        var t = expr
        val stands = (0 until k).map { "qqc" + ('a' + it / 26) + ('a' + it % 26) }
        names.withIndex().sortedByDescending { it.value.length }.forEach { (i, name) ->
            t = t.replace(Regex("""(?<![A-Za-z0-9_:])${Regex.escape(name)}(?![A-Za-z0-9_:(])"""), stands[i])
        }
        t = Regex("""\bb(\d{1,2})\b""").replace(t) { m -> m.groupValues[1].toInt().let { if (it < k) stands[it] else throw DataError("There's no b$it: the coefficients go up to b${k - 1}") } }
        val node = try {
            (app.localmind.assistant.domain.math.MathSyntax.read(t, stands.toSet()) as? app.localmind.assistant.domain.math.Statement.Expression)?.node
        } catch (e: app.localmind.assistant.domain.math.MathError) { null } ?: throw DataError("Can't read $text")
        fun at(values: DoubleArray) = runCatching {
            app.localmind.assistant.domain.math.Evaluator(app.localmind.assistant.domain.math.MathContext(values = stands.zip(values.toList()).toMap())).eval(node)
        }.getOrElse { throw DataError("Can't use $text: ${it.message}") }
        val zero = DoubleArray(k)
        val c0 = at(zero)
        val r = DoubleArray(k) { j -> at(DoubleArray(k).also { it[j] = 1.0 }) - c0 }
        // Linear? Check at another point.
        val probe = DoubleArray(k) { 1.3 + 0.7 * it }
        val predicted = c0 + r.indices.sumOf { r[it] * probe[it] }
        if (abs(at(probe) - predicted) > 1e-9 * (1 + abs(predicted))) throw DataError("Only straight-line restrictions can be tested: $text")
        if (r.all { it == 0.0 }) throw DataError("$text doesn't involve any coefficient")
        return r to -c0
    }

    /** The prediction at [values] (one per regressor but the intercept), with intervals. */
    data class Prediction(val value: Double, val meanLow: Double, val meanHigh: Double, val low: Double, val high: Double)

    fun predict(f: Fit, row: DoubleArray, level: Double = 0.95): Prediction {
        require(row.size == f.k)
        val y = row.indices.sumOf { row[it] * f.coefficients[it].estimate }
        var v = 0.0
        for (a in 0 until f.k) for (c in 0 until f.k) v += row[a] * f.cov[a][c] * row[c]
        val tq = Dist.tQuantile(1 - (1 - level) / 2, f.dfTest.toDouble())
        val seMean = sqrt(v)
        val seObs = sqrt(v + f.residualSe * f.residualSe)
        return Prediction(y, y - tq * seMean, y + tq * seMean, y - tq * seObs, y + tq * seObs)
    }

    // --- models side by side, as esttab, stargazer and EViews' tables show them ---

    data class Cell(val estimate: Double, val se: Double, val p: Double)

    data class Comparison(val terms: List<String>, val cells: List<Map<String, Cell>>, val fits: List<Fit>)

    fun compare(fits: List<Fit>): Comparison {
        val terms = fits.flatMap { f -> f.coefficients.map { it.name } }.distinct()
        return Comparison(terms, fits.map { f -> f.coefficients.associate { it.name to Cell(it.estimate, it.se, it.p) } }, fits)
    }

    /** The comparison as plain text, a column per model. */
    fun compareReport(c: Comparison): String = buildString {
        append("Term | " + c.fits.indices.joinToString(" | ") { "(${it + 1})" } + "\n")
        for (t in c.terms) {
            append(t + " | " + c.cells.joinToString(" | ") { m -> m[t]?.let { "${fmt(it.estimate)} (${fmt(it.se)})${stars(it.p)}" } ?: "" } + "\n")
        }
        append("Rows | " + c.fits.joinToString(" | ") { "${it.n}" } + "\n")
        append("R² | " + c.fits.joinToString(" | ") { fmt(it.r2) } + "\n")
        append("Adjusted R² | " + c.fits.joinToString(" | ") { fmt(it.adjR2) } + "\n")
        append("AIC | " + c.fits.joinToString(" | ") { fmt(it.aic, 6) } + "\n")
        append("Errors | " + c.fits.joinToString(" | ") { it.errors.label } + "\n")
        append("Standard errors in brackets; * p < 0.05, ** p < 0.01, *** p < 0.001.")
    }

    fun stars(p: Double) = when { p < 0.001 -> "***"; p < 0.01 -> "**"; p < 0.05 -> "*"; else -> "" }

    // --- words ---

    fun fmt(v: Double, digits: Int = 4): String = if (v.isNaN()) "–" else if (v.isInfinite()) "∞" else MathEngine.format(v, digits)

    /** p-values as journals write them: < 0.001 below that. */
    fun fmtP(p: Double): String = when {
        p.isNaN() -> "–"
        p < 0.001 -> "< 0.001"
        else -> MathEngine.format(p, 3)
    }

    /** The fit as plain text, for the tutor and for copying: a statsmodels-style summary. */
    fun report(f: Fit): String = buildString {
        val d = f.design
        append("Model: ${d.formula}\n")
        append("Ordinary least squares, ${f.n} rows${if (d.dropped > 0) " (${d.dropped} left out for missing values)" else ""}; standard errors: ${f.errors.label}${if (f.errors == Errors.HAC) ", ${f.hacLags} lags" else ""}${f.clusters?.let { ", $it clusters" } ?: ""}.\n")
        append("R² ${fmt(f.r2)}, adjusted R² ${fmt(f.adjR2)}")
        if (f.f != null) append(", F(${f.fDf!!.first}, ${f.fDf.second}) = ${fmt(f.f)}, p ${fmtP(f.fP!!).let { if (it.startsWith("<")) it else "= $it" }}")
        append(". Residual SE ${fmt(f.residualSe)}. AIC ${fmt(f.aic, 6)}, BIC ${fmt(f.bic, 6)}.\n\n")
        append("Coefficient | Estimate | SE | t | p | 95% interval\n")
        f.coefficients.forEach { c ->
            append("${c.name} | ${fmt(c.estimate)} | ${fmt(c.se)} | ${fmt(c.t, 3)} | ${fmtP(c.p)} | ${fmt(c.low)} to ${fmt(c.high)}\n")
        }
        append("\nDiagnostics:\n")
        f.tests.forEach { t -> append("${t.name}: ${fmt(t.statistic)}${if (t.df.isNotEmpty()) " ${t.df}" else ""}${if (!t.p.isNaN()) ", p ${fmtP(t.p).let { if (it.startsWith("<")) it else "= $it" }}" else ""}. ${t.reading}\n") }
        if (f.notes.isNotEmpty()) {
            append("\nNotes:\n")
            f.notes.forEach { append("- ${it.text}\n") }
        }
    }.trim()
}
