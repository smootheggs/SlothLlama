package app.localmind.assistant.domain.econ

import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.sqrt

/** (1.62) A first look at the data: each column's summary, and how the numeric columns move together. */
object Describe {

    data class Summary(
        val name: String, val n: Int, val missing: Int, val mean: Double, val sd: Double,
        val min: Double, val median: Double, val max: Double, val skew: Double, val kurtosis: Double
    )

    data class Groups(val name: String, val n: Int, val missing: Int, val levels: List<Pair<String, Int>>)

    fun summary(c: Column): Summary? {
        val all = c.numbers ?: return null
        val xs = all.filter { !it.isNaN() }.sorted()
        val n = xs.size
        if (n == 0) return Summary(c.name, 0, all.size, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        var mean = 0.0
        xs.forEachIndexed { i, x -> mean += (x - mean) / (i + 1) }
        val m2 = xs.sumOf { (it - mean) * (it - mean) } / n
        val m3 = xs.sumOf { (it - mean) * (it - mean) * (it - mean) } / n
        val m4 = xs.sumOf { val d = it - mean; d * d * d * d } / n
        val median = if (n % 2 == 1) xs[n / 2] else (xs[n / 2 - 1] + xs[n / 2]) / 2
        return Summary(
            c.name, n, all.size - n, mean, if (n > 1) sqrt(m2 * n / (n - 1)) else Double.NaN,
            xs.first(), median, xs.last(),
            if (m2 > 0) m3 / Math.pow(m2, 1.5) else Double.NaN,
            if (m2 > 0) m4 / (m2 * m2) else Double.NaN
        )
    }

    fun groups(c: Column): Groups? {
        val t = c.text ?: return null
        val counts = t.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }
        return Groups(c.name, t.count { it.isNotEmpty() }, t.count { it.isEmpty() }, counts)
    }

    /** Pearson correlations of the numeric columns, each pair over the rows where both have values. */
    fun correlations(data: Dataset): Pair<List<String>, Array<DoubleArray>> {
        val cols = data.columns.filter { it.isNumber }
        val m = Array(cols.size) { DoubleArray(cols.size) }
        for (a in cols.indices) for (b in a until cols.size) {
            val r = if (a == b) 1.0 else pearson(cols[a].numbers!!, cols[b].numbers!!)
            m[a][b] = r; m[b][a] = r
        }
        return cols.map { it.name } to m
    }

    fun pearson(x: DoubleArray, y: DoubleArray): Double {
        val idx = x.indices.filter { !x[it].isNaN() && !y[it].isNaN() }
        if (idx.size < 3) return Double.NaN
        val mx = idx.sumOf { x[it] } / idx.size
        val my = idx.sumOf { y[it] } / idx.size
        var sxy = 0.0; var sxx = 0.0; var syy = 0.0
        for (i in idx) { val dx = x[i] - mx; val dy = y[i] - my; sxy += dx * dy; sxx += dx * dx; syy += dy * dy }
        return if (sxx == 0.0 || syy == 0.0) Double.NaN else sxy / sqrt(sxx * syy)
    }

    // --- for the plots ---

    /** A histogram: [start] and [width] of the first bin, and each bin's count. */
    data class Histogram(val start: Double, val width: Double, val counts: IntArray)

    /** Sturges' bins (as R's hist), between 5 and 30. */
    fun histogram(values: DoubleArray): Histogram? {
        val xs = values.filter { it.isFinite() }
        if (xs.size < 2) return null
        val lo = xs.min(); val hi = xs.max()
        if (hi <= lo) return Histogram(lo - 0.5, 1.0, intArrayOf(xs.size))
        val bins = (ceil(ln(xs.size.toDouble()) / ln(2.0)) + 1).toInt().coerceIn(5, 30)
        val width = (hi - lo) / bins
        val counts = IntArray(bins)
        for (x in xs) counts[((x - lo) / width).toInt().coerceAtMost(bins - 1)]++
        return Histogram(lo, width, counts)
    }

    /**
     * A normal Q-Q plot's points: the normal quantiles at R's ppoints against the sorted values
     * scaled by [scale] (the residual SE), as R's qqnorm.
     */
    fun qq(values: DoubleArray, scale: Double): List<Pair<Double, Double>> {
        val xs = values.filter { it.isFinite() }.sorted()
        val n = xs.size
        if (n == 0 || !(scale > 0)) return emptyList()
        val a = if (n <= 10) 3.0 / 8 else 0.5
        return xs.mapIndexed { i, x -> Dist.normalQuantile((i + 1 - a) / (n + 1 - 2 * a)) to x / scale }
    }

    /** At most [max] row numbers, evenly spread, so a plot of 100,000 rows still draws quickly. */
    fun thin(n: Int, max: Int = 3_000): IntArray =
        if (n <= max) IntArray(n) { it } else IntArray(max) { (it.toLong() * (n - 1) / (max - 1)).toInt() }
}
