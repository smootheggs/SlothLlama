package app.localmind.assistant.domain.calc

import kotlin.math.max
import kotlin.math.pow

/**
 * (2.62) A cash-flow worksheet, as on a BA II Plus's CF key: the net present value and internal
 * rate of return of uneven flows, and a nominal rate as an effective one. Rates are fractions
 * (0.10 for 10%). The even-payment N, I/Y, PV, PMT, FV solver is [Tools.tvm]; this sits beside it.
 */
object CashFlows {
    /** Net present value of [flows] (the first at period 0) at [rate]. */
    fun npv(rate: Double, flows: List<Double>): Double = flows.withIndex().sumOf { (i, c) -> c / (1 + rate).pow(i) }

    /** Internal rate of return of [flows] (the first at period 0); null without a sign change or a root in −99%…+1,000%. */
    fun irr(flows: List<Double>): Double? {
        if (flows.none { it > 0 } || flows.none { it < 0 }) return null
        return solve(-0.99, 10.0) { r -> npv(r, flows) }
    }

    /**
     * (2.64) Every internal rate of return of [flows] in −99%…+1,000%, lowest first. Flows that
     * change sign more than once can have several (an outlay, inflows, then a closing cost), and
     * then no single IRR is the answer: NPV at your own rate is. Scanned finely between −50% and
     * +100%, where close roots sit, and more coarsely outside, each crossing bisected.
     */
    fun irrs(flows: List<Double>): List<Double> {
        if (flows.none { it > 0 } || flows.none { it < 0 }) return emptyList()
        val f = { r: Double -> npv(r, flows) }
        val grid = buildList {
            var r = -0.99
            while (r < 10.0) { add(r); r += if (r < -0.5) 0.005 else if (r < 1.0) 0.001 else 0.01 }
            add(10.0)
        }
        val roots = ArrayList<Double>()
        var next = f(grid[0])
        for (i in 0 until grid.size - 1) {
            val a = grid[i]
            val b = grid[i + 1]
            val fa = next
            val fb = f(b)
            next = fb
            if (!fa.isFinite() || !fb.isFinite()) continue
            val root = when {
                fa == 0.0 -> a
                fa * fb < 0 -> bisect(a, b, fa, f)
                else -> null
            } ?: continue
            if (roots.none { kotlin.math.abs(it - root) < 1e-6 }) roots += root
        }
        return roots
    }

    private fun bisect(lo: Double, hi: Double, fLo: Double, f: (Double) -> Double): Double {
        var x = lo
        var y = hi
        var fx = fLo
        repeat(200) {
            val m = (x + y) / 2
            val fm = f(m)
            if (fx * fm <= 0) y = m else { x = m; fx = fm }
            if (y - x < 1e-12) return (x + y) / 2
        }
        return (x + y) / 2
    }

    /** (2.64) Payback with each flow discounted at [rate]: the first period whose discounted running total isn't negative. */
    fun discountedPayback(rate: Double, flows: List<Double>): Int? =
        payback(flows.withIndex().map { (i, c) -> c / (1 + rate).pow(i) })

    /** A root of [f] in [lo, hi], scanned in steps then bisected; null if [f] doesn't cross zero there. */
    private fun solve(lo: Double, hi: Double, f: (Double) -> Double): Double? {
        val steps = 400
        var a = lo
        var fa = f(a)
        for (i in 1..steps) {
            val b = lo + (hi - lo) * i / steps
            val fb = f(b)
            if (fa == 0.0) return a
            if (fa.isFinite() && fb.isFinite() && fa * fb <= 0) {
                var x = a
                var y = b
                var fx = fa
                repeat(200) {
                    val m = (x + y) / 2
                    val fm = f(m)
                    if (fx * fm <= 0) y = m else { x = m; fx = fm }
                    if (y - x < 1e-12) return (x + y) / 2
                }
                return (x + y) / 2
            }
            a = b
            fa = fb
        }
        return null
    }

    /** The first period by whose end the running total of [flows] is no longer negative; null if it never is. */
    fun payback(flows: List<Double>): Int? {
        var total = 0.0
        flows.forEachIndexed { i, c -> total += c; if (i > 0 && total >= 0 && flows.take(i).sum() < 0) return i }
        return null
    }

    /** How many times [flows] change sign (zeros skipped): more than one, and there may be more than one IRR. */
    fun signChanges(flows: List<Double>): Int =
        flows.filter { it != 0.0 }.zipWithNext().count { (a, b) -> (a < 0) != (b < 0) }

    /** A yearly rate as an effective one, compounded [perYear] times (12 for monthly). */
    fun effective(nominal: Double, perYear: Int): Double = (1 + nominal / max(1, perYear)).pow(max(1, perYear)) - 1
}
