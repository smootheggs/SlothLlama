package app.localmind.assistant.domain.desk

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/** (2.87) A chart's axes: round values to rule lines at, and months to mark along the foot. */
object ChartAxis {

    /**
     * How far apart the lines go: 1, 2, 2.5 or 5 times a power of ten, the smallest that needs no
     * more than [most] lines between [lo] and [hi].
     */
    fun step(lo: Double, hi: Double, most: Int = 5): Double {
        val span = hi - lo
        if (!span.isFinite() || span <= 0) return 1.0
        var power = 10.0.pow(floor(log10(span)) - 1)
        while (true) {
            for (m in listOf(1.0, 2.0, 2.5, 5.0)) if (count(lo, hi, m * power) <= most) return m * power
            power *= 10
        }
    }

    /** The multiples of [step] from [lo] to [hi]. */
    fun lines(lo: Double, hi: Double, step: Double): List<Double> {
        val from = ceil(lo / step - EPS).roundToLong()
        val to = floor(hi / step + EPS).roundToLong()
        return (from..to).map { it * step }
    }

    private fun count(lo: Double, hi: Double, step: Double) = (floor(hi / step + EPS) - ceil(lo / step - EPS)).toInt() + 1

    /** A value on the axis, with just the decimals its [step] needs; thousands as "150k". */
    fun label(v: Double, step: Double): String {
        val k = step >= 1000
        val shown = if (k) v / 1000 else v
        val text = "%.${decimals(if (k) step / 1000 else step)}f".format(Locale.US, shown)
        // −0 is 0.
        val zero = text.all { it == '-' || it == '0' || it == '.' }
        return (if (zero) text.removePrefix("-") else text).replace('-', '−') + if (k && !zero) "k" else ""
    }

    private fun decimals(step: Double): Int {
        var d = 0
        var x = step
        while (d < 4 && kotlin.math.abs(x - x.roundToLong()) > 1e-6) { x *= 10; d++ }
        return d
    }

    /** A mark along the foot: which point it's at, and what it says. */
    data class Tick(val at: Int, val label: String)

    /**
     * Where months begin among [dates] ("2026-12-24", oldest first), no more than [most] of them:
     * every month, or every second, third, sixth or twelfth, counted from January. January says its
     * year, the rest their name. The first point isn't a month's start unless it's in its first days.
     */
    fun months(dates: List<String>, most: Int): List<Tick> {
        val starts = ArrayList<Triple<Int, Int, Int>>() // point, year, month
        var before = ""
        dates.forEachIndexed { i, d ->
            val month = d.take(7)
            if (month != before) {
                val y = d.take(4).toIntOrNull()
                val m = d.drop(5).take(2).toIntOrNull()
                val day = d.drop(8).take(2).toIntOrNull() ?: 1
                if (y != null && m != null && m in 1..12 && (i > 0 || day <= 7)) starts += Triple(i, y, m)
                before = month
            }
        }
        for (every in listOf(1, 2, 3, 6, 12)) {
            val kept = starts.filter { (it.third - 1) % every == 0 }
            if (kept.size <= most.coerceAtLeast(1)) return kept.map { (i, y, m) -> Tick(i, if (m == 1) y.toString() else MONTHS[m - 1]) }
        }
        // More years than fit: every so many of the Januaries.
        val years = starts.filter { it.third == 1 }
        val skip = ceil(years.size / most.coerceAtLeast(1).toDouble()).toInt()
        return years.filterIndexed { k, _ -> k % skip == 0 }.map { Tick(it.first, it.second.toString()) }
    }

    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private const val EPS = 1e-9
}
