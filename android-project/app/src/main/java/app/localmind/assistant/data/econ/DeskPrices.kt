package app.localmind.assistant.data.econ

import app.localmind.assistant.data.desk.PriceBundle
import app.localmind.assistant.domain.econ.Column
import app.localmind.assistant.domain.econ.DataError
import app.localmind.assistant.domain.econ.Dataset
import app.localmind.assistant.domain.econ.EconData
import kotlin.math.ln

/**
 * (1.62) SlothDesk's prices as a table for the econometrics workspace: the dates every chosen
 * series shares, each series' level, and its daily change (log returns for prices, differences for
 * rates and other series). Nothing leaves the device.
 */
object DeskPrices {

    fun names(bundle: PriceBundle?): List<String> = bundle?.series?.keys?.sorted().orEmpty()

    fun dataset(bundle: PriceBundle, chosen: List<String>): Dataset {
        val series = chosen.mapNotNull { n -> bundle.series[n]?.let { n to it } }
        if (series.isEmpty()) throw DataError("Pick at least one series")
        val levels = series.map { (n, s) ->
            val v = if (s.kind == "bars") s.closes else s.values
            n to s.dates.zip(v).toMap()
        }
        val dates = levels.map { it.second.keys }.reduce { a, b -> a intersect b }.sorted()
        if (dates.size < 3) throw DataError("Those series share fewer than 3 dates")
        val cols = mutableListOf(Column("date", null, dates))
        for ((i, pair) in levels.withIndex()) {
            val (name, byDate) = pair
            val clean = EconData.clean(name).ifEmpty { "s$i" }
            val level = DoubleArray(dates.size) { byDate[dates[it]] ?: Double.NaN }
            cols += Column(clean, level, null)
            val prices = series[i].second.kind == "bars" || series[i].second.kind == "vol"
            cols += if (prices) {
                Column("${clean}_ret", DoubleArray(dates.size) { t -> if (t == 0 || level[t] <= 0 || level[t - 1] <= 0) Double.NaN else ln(level[t] / level[t - 1]) }, null)
            } else {
                Column("${clean}_chg", DoubleArray(dates.size) { t -> if (t == 0) Double.NaN else level[t] - level[t - 1] }, null)
            }
        }
        return Dataset(cols.take(EconData.MAX_COLUMNS), listOf("From SlothDesk: ${dates.first()} to ${dates.last()}, the ${"%,d".format(dates.size)} dates the series share."))
    }
}
