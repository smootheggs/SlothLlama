package app.localmind.assistant.domain.econ

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * (1.62) Least squares the stable way: columns scaled to unit length, then Householder QR, never
 * the normal equations (which square the condition number and fail NIST's Longley data). A column
 * that's a combination of the ones before it is caught and named rather than solved through.
 */
object Linalg {

    /** β, (X'X)⁻¹ and the rank check, for X given as columns. */
    class LeastSquares(val beta: DoubleArray, val xtxInverse: Array<DoubleArray>)

    class Collinear(val column: Int) : Exception("Column $column is a combination of the others")

    /** Least squares of [y] on the columns [x] (each of length n). */
    fun leastSquares(x: List<DoubleArray>, y: DoubleArray): LeastSquares {
        val n = y.size
        val k = x.size
        require(k in 1..n) { "Need at least as many rows as columns" }
        val scale = DoubleArray(k) { j -> sqrt(x[j].sumOf { it * it }) }
        scale.forEachIndexed { j, s -> if (s == 0.0) throw Collinear(j) }
        val a = Array(k) { j -> DoubleArray(n) { i -> x[j][i] / scale[j] } }
        val qty = y.copyOf()
        val diag = DoubleArray(k)
        for (j in 0 until k) {
            var norm = 0.0
            for (i in j until n) norm += a[j][i] * a[j][i]
            norm = sqrt(norm)
            if (norm == 0.0) throw Collinear(j)
            val alpha = if (a[j][j] > 0) -norm else norm
            val v = DoubleArray(n - j) { i -> a[j][j + i] }
            v[0] -= alpha
            val vv = v.sumOf { it * it }
            if (vv == 0.0) throw Collinear(j)
            fun reflect(col: DoubleArray) {
                var dot = 0.0
                for (i in v.indices) dot += v[i] * col[j + i]
                val f = 2 * dot / vv
                for (i in v.indices) col[j + i] -= f * v[i]
            }
            for (c in j until k) reflect(a[c])
            reflect(qty)
            diag[j] = a[j][j]
        }
        // A tiny pivot (relative to the largest) means that column adds nothing new.
        val big = diag.maxOf { abs(it) }
        diag.forEachIndexed { j, d -> if (abs(d) <= 1e-10 * big) throw Collinear(j) }
        // R b = Q'y, by back substitution; then undo the scaling.
        val b = DoubleArray(k)
        for (j in k - 1 downTo 0) {
            var s = qty[j]
            for (c in j + 1 until k) s -= a[c][j] * b[c]
            b[j] = s / a[j][j]
        }
        // R⁻¹ (upper), then (X'X)⁻¹ = D⁻¹ R⁻¹ R⁻ᵀ D⁻¹.
        val rInv = Array(k) { DoubleArray(k) }
        for (j in 0 until k) {
            rInv[j][j] = 1 / a[j][j]
            for (i in j - 1 downTo 0) {
                var s = 0.0
                for (m in i + 1..j) s += a[m][i] * rInv[m][j]
                rInv[i][j] = -s / a[i][i]
            }
        }
        val inv = Array(k) { i -> DoubleArray(k) { c -> var s = 0.0; for (m in maxOf(i, c) until k) s += rInv[i][m] * rInv[c][m]; s / (scale[i] * scale[c]) } }
        return LeastSquares(DoubleArray(k) { b[it] / scale[it] }, inv)
    }

    fun multiply(a: Array<DoubleArray>, b: Array<DoubleArray>): Array<DoubleArray> =
        Array(a.size) { i -> DoubleArray(b[0].size) { j -> var s = 0.0; for (m in b.indices) s += a[i][m] * b[m][j]; s } }

    /** The inverse of a small symmetric positive-definite matrix, by Cholesky; null if it isn't one. */
    fun inverseSpd(m: Array<DoubleArray>): Array<DoubleArray>? {
        val n = m.size
        val l = Array(n) { DoubleArray(n) }
        for (i in 0 until n) for (j in 0..i) {
            var s = m[i][j]
            for (k in 0 until j) s -= l[i][k] * l[j][k]
            if (i == j) { if (s <= 0) return null; l[i][i] = sqrt(s) } else l[i][j] = s / l[j][j]
        }
        val inv = Array(n) { DoubleArray(n) }
        for (c in 0 until n) {
            val e = DoubleArray(n).also { it[c] = 1.0 }
            val z = DoubleArray(n)
            for (i in 0 until n) { var s = e[i]; for (k in 0 until i) s -= l[i][k] * z[k]; z[i] = s / l[i][i] }
            for (i in n - 1 downTo 0) { var s = z[i]; for (k in i + 1 until n) s -= l[k][i] * inv[k][c]; inv[i][c] = s / l[i][i] }
        }
        return inv
    }

    /** Eigenvalues of a small symmetric matrix, by Jacobi rotations. */
    fun eigenvalues(m: Array<DoubleArray>): DoubleArray {
        val n = m.size
        val a = Array(n) { m[it].copyOf() }
        repeat(100) {
            var off = 0.0
            for (i in 0 until n) for (j in i + 1 until n) off += a[i][j] * a[i][j]
            if (off < 1e-30) return DoubleArray(n) { a[it][it] }
            for (p in 0 until n) for (q in p + 1 until n) {
                if (abs(a[p][q]) < 1e-300) continue
                val theta = (a[q][q] - a[p][p]) / (2 * a[p][q])
                val t = (if (theta >= 0) 1.0 else -1.0) / (abs(theta) + sqrt(theta * theta + 1))
                val c = 1 / sqrt(t * t + 1)
                val s = t * c
                for (k in 0 until n) {
                    val akp = a[k][p]; val akq = a[k][q]
                    a[k][p] = c * akp - s * akq; a[k][q] = s * akp + c * akq
                }
                for (k in 0 until n) {
                    val apk = a[p][k]; val aqk = a[q][k]
                    a[p][k] = c * apk - s * aqk; a[q][k] = s * apk + c * aqk
                }
            }
        }
        return DoubleArray(n) { a[it][it] }
    }
}
