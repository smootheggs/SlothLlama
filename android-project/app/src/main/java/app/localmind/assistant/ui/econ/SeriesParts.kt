package app.localmind.assistant.ui.econ

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.econ.Arima
import app.localmind.assistant.domain.econ.Estimate
import app.localmind.assistant.domain.econ.Ols.fmt
import app.localmind.assistant.domain.econ.Ols.fmtP
import app.localmind.assistant.domain.econ.SeriesViews
import app.localmind.assistant.domain.econ.TimeSeries
import app.localmind.assistant.ui.theme.SlothPalette as P
import kotlin.math.abs
import kotlin.math.sqrt

/** (1.68) The Series tab's three views. */
internal enum class SeriesView(val label: String) { LOOK("Look"), ARIMA("ARIMA"), VOL("Volatility") }

/**
 * (1.68) The Series tab's cards, placed by each layout: the series and its first look (does it
 * wander, how it follows itself), an ARIMA model with its forecast, and how its swings change.
 * Each card reads its own state, so GARCH is only worked out while its cards are on screen.
 */
internal class SeriesSections(private val vm: EconViewModel, private val act: SeriesActs) {

    @Composable
    fun seriesCard(plotHeight: Int = 150) = EconCard {
        val spec by vm.seriesSpec.collectAsStateWithLifecycle()
        val columns by vm.seriesColumns.collectAsStateWithLifecycle()
        val look by vm.look.collectAsStateWithLifecycle()
        Label("Series")
        if (columns.isEmpty()) {
            Small("Open data with a column of numbers. Rows are read in order, top to bottom, as the steps of the series.")
            return@EconCard
        }
        Chips { columns.forEach { c -> Chip(c, on = c == spec.column, serif = true) { vm.setSeriesColumn(c) } } }
        Chips {
            TimeSeries.Transform.entries.forEach { t -> Chip(t.label, on = t.name == spec.transform) { vm.setTransform(t) } }
        }
        when (val l = look) {
            is Worked.Ready -> {
                val s = l.value.series
                LinePlot(
                    lines = listOf(PlotLine(s.values, P.Accent)), height = plotHeight,
                    spoken = "${s.name} over ${s.values.size} steps, from ${fmt(s.values.first(), 3)} to ${fmt(s.values.last(), 3)}"
                )
                Small("${s.name} in row order, ${"%,d".format(s.values.size)} values${s.note?.let { " · $it" } ?: ""} · ${s.labels.first()} to ${s.labels.last()}", P.Faint)
            }
            is Worked.Failed -> Small(l.message, P.Warning)
            Worked.Empty -> Unit
        }
    }

    @Composable
    fun wander() {
        val look by vm.look.collectAsStateWithLifecycle()
        val l = (look as? Worked.Ready)?.value ?: return
        EconCard {
            Label("Does it wander?")
            l.adf?.let { RootRow("Unit root (ADF)", it, "Augmented Dickey–Fuller, constant, ${it.lags} ${if (it.lags == 1) "lag" else "lags"} by AIC, ${it.n} values", lowIsRejection = true) }
            l.kpss?.let { RootRow("Stationary (KPSS)", it, "KPSS, around the mean, ${it.lags} lags", lowIsRejection = false) }
            l.verdict?.let { Text(it, color = P.Text, fontSize = 14.sp, lineHeight = 20.sp) }
            if (l.adf == null && l.kpss == null) Small("Too few values for the unit-root tests.")
        }
    }

    @Composable
    fun follows(stacked: Boolean = true) {
        val look by vm.look.collectAsStateWithLifecycle()
        val l = (look as? Worked.Ready)?.value ?: return
        EconCard {
            Label("How it follows itself")
            if (stacked) {
                Correlogram(l.acf, l.band, "Autocorrelation (ACF)")
                Correlogram(l.pacf, l.band, "Partial autocorrelation (PACF)")
            } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Correlogram(l.acf, l.band, "ACF") }
                Box(Modifier.weight(1f)) { Correlogram(l.pacf, l.band, "PACF") }
            }
            Small(l.reading)
        }
    }

    // --- ARIMA ---

    @Composable
    fun modelCard() = EconCard {
        val spec by vm.seriesSpec.collectAsStateWithLifecycle()
        val search by vm.search.collectAsStateWithLifecycle()
        Label("Model")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            Stepper("p", spec.p, 0, Arima.MAX_ORDER) { vm.setOrder(p = it) }
            Stepper("d", spec.d, 0, Arima.MAX_D) { vm.setOrder(d = it) }
            Stepper("q", spec.q, 0, Arima.MAX_ORDER) { vm.setOrder(q = it) }
        }
        Chips {
            if (spec.d < 2) Chip(if (spec.d == 0) "With a mean" else "With a drift", on = spec.constant) { vm.setConstant(!spec.constant) }
            Chip("Keep for comparison", onClick = vm::keepOrder)
        }
        Button("Find the best by AICc", modifier = Modifier.fillMaxWidth(), onClick = vm::findBest)
        search?.let { found ->
            Column {
                Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                    Text("${found.size} TRIED, BEST FIRST", color = P.Faint, fontSize = 11.sp, letterSpacing = 0.5.sp, modifier = Modifier.weight(1f))
                    Text("AICc", color = P.Faint, fontSize = 11.sp, letterSpacing = 0.5.sp)
                }
                found.take(4).forEach { f ->
                    val on = f.order.p == spec.p && f.order.q == spec.q && f.order.d == spec.d
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp))
                            .clickable { vm.setOrder(f.order.p, f.order.d, f.order.q) }.semantics { role = Role.Button },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(f.order.toString(), color = if (on) P.Accent else P.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(fmt(f.aicc, 4), color = if (on) P.Accent else P.Muted, fontSize = 13.sp, fontFamily = Mono)
                    }
                }
            }
        }
    }

    @Composable
    fun arimaResults() {
        val arima by vm.arima.collectAsStateWithLifecycle()
        when (val a = arima) {
            is Worked.Failed -> EconCard { Label("ARIMA"); Small(a.message, P.Warning) }
            Worked.Empty -> Unit
            is Worked.Ready -> {
                val f = a.value.fit
                EconCard {
                    Label("${f.order} · exact likelihood")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Figure("σ²", fmt(f.sigma2, 4))
                        Figure("Log lik.", fmt(f.logLik, 4))
                        Figure("AIC", fmt(f.aic, 4))
                        Figure("AICc", fmt(f.aicc, 4))
                    }
                    EstimateTable(f.estimates, "Estimates")
                    if (a.value.errors.isNotEmpty()) Small(a.value.errors)
                    f.notes.forEach { Small(it, P.Warning) }
                }
            }
        }
    }

    @Composable
    fun forecast(plotHeight: Int = 170) {
        val arima by vm.arima.collectAsStateWithLifecycle()
        val look by vm.look.collectAsStateWithLifecycle()
        val v = (arima as? Worked.Ready)?.value ?: return
        val s = (look as? Worked.Ready)?.value?.series ?: return
        EconCard {
            Label("Forecast · ${v.forecast.mean.size} steps, ${(v.forecast.level * 100).toInt()}% band")
            val history = s.values.takeLast(HISTORY).toDoubleArray()
            LinePlot(
                lines = listOf(PlotLine(history, P.Accent), PlotLine(v.forecast.mean, P.Warning, from = history.size - 1, joinFrom = history.last())),
                band = PlotBand(v.forecast.low, v.forecast.high, from = history.size),
                height = plotHeight,
                spoken = "${s.name} and the next ${v.forecast.mean.size} values: ${v.reading}"
            )
            Small(v.reading)
            Chips {
                act.tutor?.let { Link("Ask the maths tutor", it) }
                Link("Copy report", act.copyReport)
                Link("Copy the forecast", act.copyForecast)
            }
        }
    }

    @Composable
    fun kept() {
        val kept by vm.keptOrders.collectAsStateWithLifecycle()
        if (kept.isEmpty()) return
        EconCard {
            Label("Kept, side by side")
            Row(Modifier.fillMaxWidth()) {
                Text("MODEL", color = P.Faint, fontSize = 11.sp, modifier = Modifier.weight(1.6f))
                Text("AICc", color = P.Faint, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                Text("σ²", color = P.Faint, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                Text("LB p", color = P.Faint, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            }
            val best = kept.mapNotNull { it.fit?.aicc?.takeIf { a -> a.isFinite() } }.minOrNull()
            kept.forEach { k ->
                val o = k.order
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp))
                        .clickable { vm.setOrder(o.p, o.d, o.q); vm.setConstant(o.constant) }.semantics { role = Role.Button },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val on = k.fit != null && k.fit.aicc == best
                    val c = if (on) P.Accent else P.Text
                    Text("(${o.p}, ${o.d}, ${o.q})${if (!o.constant && o.d < 2) " no ${if (o.d == 0) "mean" else "drift"}" else ""}", color = c, fontSize = 13.sp, modifier = Modifier.weight(1.6f))
                    if (k.fit == null) Text("doesn't fit", color = P.Faint, fontSize = 12.sp, modifier = Modifier.weight(3f), textAlign = TextAlign.End)
                    else {
                        Text(fmt(k.fit.aicc, 4), color = c, fontSize = 13.sp, fontFamily = Mono, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                        Text(fmt(k.fit.sigma2, 3), color = P.Muted, fontSize = 13.sp, fontFamily = Mono, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                        Text(fmtP(k.fit.tests.firstOrNull()?.p ?: Double.NaN), color = P.Muted, fontSize = 13.sp, fontFamily = Mono, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable { vm.unkeepOrder(o) }.semantics { role = Role.Button; contentDescription = "Take it away" },
                        contentAlignment = Alignment.Center
                    ) { Text("×", color = P.Faint, fontSize = 16.sp) }
                }
            }
            Small("Smallest AICc in moss. Tap one to use it. Models with a different d use different data, so compare those by their checks, not AICc.", P.Faint)
        }
    }

    // --- volatility ---

    @Composable
    fun volCluster(plotHeight: Int = 160) {
        val vol by vm.vol.collectAsStateWithLifecycle()
        when (val v0 = vol) {
            is Worked.Failed -> EconCard { Label("Do the swings cluster?"); Small(v0.message, P.Warning) }
            Worked.Empty -> Unit
            is Worked.Ready -> {
                val v = v0.value
                EconCard {
                    Label("Do the swings cluster?")
                    v.caution?.let { Small(it, P.Warning) }
                    TestRow("ARCH LM, 4 lags", fmt(v.arch.statistic, 4), v.arch.p, "Engle's test on the squared values · ${v.arch.df} · p ${SeriesViews.pText(v.arch.p)}")
                    Text(v.arch.reading, color = P.Text, fontSize = 14.sp, lineHeight = 20.sp)
                    val g = v.garch
                    val ew = DoubleArray(v.ewma.size) { sqrt(v.ewma[it]) }
                    LinePlot(
                        lines = listOfNotNull(g?.let { PlotLine(DoubleArray(it.variance.size) { i -> sqrt(it.variance[i]) }, P.Accent) }, PlotLine(ew, P.Warning)),
                        height = plotHeight,
                        spoken = "Volatility over ${ew.size} steps${if (g != null) ", GARCH and EWMA" else ", EWMA"}"
                    )
                    Small(if (g != null) "Volatility each step: GARCH (moss) and EWMA, λ 0.94 (amber)." else "Volatility each step, EWMA with λ 0.94 (amber).", P.Faint)
                    if (v.scaled) Small("Log returns are read in percent (× 100), as the arch package advises.", P.Faint)
                }
            }
        }
    }

    @Composable
    fun volToday() {
        val vol by vm.vol.collectAsStateWithLifecycle()
        val v = (vol as? Worked.Ready)?.value ?: return
        val u = if (v.scaled) "%" else ""
        EconCard {
            Label("Today's volatility")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                v.garch?.let { Figure("GARCH", fmt(sqrt(it.next), 3) + u) }
                Figure("EWMA 0.94", fmt(sqrt(v.ewmaNext), 3) + u)
                v.garch?.longRun?.takeIf { it.isFinite() }?.let { Figure("Long run", fmt(sqrt(it), 3) + u) }
            }
            val year = listOfNotNull(v.garch?.let { sqrt(it.next) }, sqrt(v.ewmaNext), v.garch?.longRun?.takeIf { it.isFinite() }?.let { sqrt(it) })
                .joinToString(", ") { fmt(it * sqrt(252.0), 3) + u }
            Small("A step; if the steps are trading days, × √252 gives a year: $year.")
            v.var99?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("1-step VaR, 99%, under a normal", color = P.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(fmt(it, 3) + u, color = P.Text, fontSize = 18.sp, fontFamily = Mono)
                }
            }
            v.garchProblem?.let { Small("GARCH: $it. EWMA needs no fitting, so it's shown alone.", P.Warning) }
        }
    }

    @Composable
    fun garch(plotHeight: Int = 140) {
        val vol by vm.vol.collectAsStateWithLifecycle()
        val v = (vol as? Worked.Ready)?.value ?: return
        val g = v.garch ?: return
        EconCard {
            Label("GARCH(1,1) · normal errors")
            EstimateTable(g.estimates.map { it.copy(name = GREEK[it.name] ?: it.name) }, "Estimates")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Figure("α + β", fmt(g.persistence, 3))
                Figure("Half-life", if (g.halfLife.isFinite()) fmt(g.halfLife, 3) else "∞")
                Figure("Log lik.", fmt(g.logLik, 5))
            }
            val left = g.tests.joinToString(", ") { "${it.name.substringBefore(" on")} p ${SeriesViews.pText(it.p)}" }
            Small("${v.reading} Left over in the scaled errors: $left.")
            g.notes.forEach { Small(it, P.Warning) }
            v.ahead?.let { ahead ->
                Label("Volatility ahead · ${ahead.size} steps")
                val lr = g.longRun.takeIf { it.isFinite() }?.let { sqrt(it) }
                LinePlot(
                    lines = listOf(PlotLine(ahead, P.Accent)), level = lr, height = plotHeight,
                    spoken = "GARCH volatility over the next ${ahead.size} steps, from ${fmt(ahead.first(), 3)} to ${fmt(ahead.last(), 3)}"
                )
            }
        }
    }

    private companion object {
        const val HISTORY = 60
        val GREEK = mapOf("mu" to "μ", "omega" to "ω", "alpha" to "α", "beta" to "β")
    }
}

/** What the Series cards' buttons do. */
internal class SeriesActs(val tutor: (() -> Unit)?, val copyReport: () -> Unit, val copyForecast: () -> Unit)

// --- pieces ---

/** A unit-root or stationarity test: its statistic, dots for how many of 10%, 5%, 1% it passes, the critical values. */
@Composable
private fun RootRow(title: String, t: TimeSeries.RootTest, detail: String, lowIsRejection: Boolean) {
    val crit = t.critical.joinToString(" · ") { "${it.first} ${fmt(it.second, 3)}" }
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = P.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(fmt(t.statistic, 3), color = P.Text, fontSize = 16.sp, fontFamily = Mono)
            Box(Modifier.width(8.dp))
            Dots(t.rejected, (if (lowIsRejection) "below " else "above ") + "${t.rejected} of the 3 critical values")
        }
        Small("$detail · $crit", P.Faint)
        Small(t.reading)
    }
}

@Composable
private fun TestRow(title: String, value: String, p: Double, detail: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = P.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(value, color = P.Text, fontSize = 16.sp, fontFamily = Mono)
            Box(Modifier.width(8.dp))
            Gauge(p)
        }
        Small(detail, P.Faint)
    }
}

/** ●●● for three of three, read aloud as [spoken]. */
@Composable
private fun Dots(n: Int, spoken: String) {
    Text(
        buildAnnotatedString { repeat(3) { i -> withStyle(SpanStyle(color = if (i < n) P.Accent else P.Border)) { append("●") } } },
        fontSize = 9.sp, letterSpacing = 1.sp, modifier = Modifier.semantics { contentDescription = spoken }
    )
}

@Composable
private fun RowScope.Figure(k: String, v: String) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(k.uppercase(), color = P.Faint, fontSize = 11.sp, letterSpacing = 0.5.sp, maxLines = 1)
        Text(v, color = P.Text, fontSize = 16.sp, fontFamily = Mono, maxLines = 1)
    }
}

@Composable
private fun EstimateTable(est: List<Estimate>, title: String) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = false) { contentDescription = title }) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("TERM", color = P.Faint, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("ESTIMATE", color = P.Faint, fontSize = 11.sp, modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
            Text("SE", color = P.Faint, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            Text("p", color = P.Faint, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
            Box(Modifier.width(34.dp))
        }
        est.forEach { e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(e.name, color = P.Text, fontSize = 13.sp, style = Serif, modifier = Modifier.weight(1f))
                Text(fmt(e.estimate, 4), color = P.Text, fontSize = 13.sp, fontFamily = Mono, modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
                Text(fmt(e.se, 4), color = P.Muted, fontSize = 13.sp, fontFamily = Mono, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                Text(fmtP(e.p), color = P.Muted, fontSize = 13.sp, fontFamily = Mono, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                Box(Modifier.width(34.dp), contentAlignment = Alignment.CenterEnd) { Gauge(e.p) }
            }
        }
    }
}

/** − n + with 44 dp buttons, its name in serif above. */
@Composable
private fun Stepper(name: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(name, color = P.Faint, fontSize = 12.sp, style = Serif)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Round("−", "Fewer $name", value > min) { onChange(value - 1) }
            Text("$value", color = P.Text, fontSize = 18.sp, fontFamily = Mono, modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
            Round("+", "More $name", value < max) { onChange(value + 1) }
        }
    }
}

@Composable
private fun Round(text: String, spoken: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).border(1.dp, P.Control, CircleShape)
            .clickable(enabled = enabled, onClick = onClick).semantics { role = Role.Button; contentDescription = spoken },
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) P.Text else P.Faint, fontSize = 18.sp, fontWeight = FontWeight.Normal) }
}

// --- the series' plots ---

/** A line through [values], drawn from step [from] (joined to the step before at [joinFrom]). */
internal class PlotLine(val values: DoubleArray, val color: Color, val from: Int = 0, val joinFrom: Double? = null)

/** A shaded band from step [from]. */
internal class PlotBand(val low: DoubleArray, val high: DoubleArray, val from: Int)

/**
 * Lines over steps, with a shaded band and a dashed [level] if given. Long series are drawn at
 * most two points a pixel (the highest and lowest), so 20,000 values cost what 1,000 do.
 */
@Composable
internal fun LinePlot(lines: List<PlotLine>, spoken: String, band: PlotBand? = null, level: Double? = null, height: Int = 150) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val faint = P.Faint
    val grid = P.Border
    val muted = P.Muted
    val tick = TextStyle(fontSize = 10.sp, color = faint, fontFamily = Mono)
    Canvas(Modifier.fillMaxWidth().height(height.dp).semantics { contentDescription = spoken }) {
        val left = 40.dp.toPx(); val bottom = 6.dp.toPx(); val top = 6.dp.toPx(); val right = 6.dp.toPx()
        val w = size.width - left - right
        val h = size.height - top - bottom
        if (w <= 0 || h <= 0) return@Canvas
        val steps = maxOf(lines.maxOf { it.from + it.values.size }, band?.let { it.from + it.low.size } ?: 0).coerceAtLeast(2)
        var lo = Double.POSITIVE_INFINITY; var hi = Double.NEGATIVE_INFINITY
        fun take(v: Double) { if (v.isFinite()) { if (v < lo) lo = v; if (v > hi) hi = v } }
        lines.forEach { l -> l.values.forEach(::take); l.joinFrom?.let(::take) }
        band?.let { b -> b.low.forEach(::take); b.high.forEach(::take) }
        level?.let(::take)
        if (!lo.isFinite()) return@Canvas
        if (hi <= lo) { lo -= 1; hi += 1 }
        val pad = (hi - lo) * 0.06; lo -= pad; hi += pad
        fun px(i: Double) = left + (i / (steps - 1) * w).toFloat()
        fun py(v: Double) = top + h - ((v - lo) / (hi - lo) * h).toFloat()
        for (t in ticks(lo, hi)) {
            val y = py(t)
            drawLine(grid.copy(alpha = 0.4f), Offset(left, y), Offset(left + w, y), 1f)
            val text = measurer.measure(fmt(t, 3), tick)
            if (y - text.size.height / 2 > 0 && y + text.size.height / 2 < size.height) drawText(text, topLeft = Offset(left - text.size.width - 4.dp.toPx(), y - text.size.height / 2))
        }
        band?.let { b ->
            val path = Path()
            b.high.indices.forEach { i -> val x = px((b.from + i).toDouble()); if (i == 0) path.moveTo(x, py(b.high[i])) else path.lineTo(x, py(b.high[i])) }
            b.low.indices.reversed().forEach { i -> path.lineTo(px((b.from + i).toDouble()), py(b.low[i])) }
            path.close()
            drawPath(path, lines.getOrNull(1)?.color?.copy(alpha = 0.18f) ?: muted.copy(alpha = 0.18f))
        }
        level?.let { drawLine(muted, Offset(left, py(it)), Offset(left + w, py(it)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))) }
        val stroke = 1.5.dp.toPx()
        lines.forEach { l ->
            val n = l.values.size
            val path = Path()
            var started = false
            l.joinFrom?.let { path.moveTo(px(l.from.toDouble()), py(it)); started = true }
            val first = if (l.joinFrom != null) 1 else 0
            val per = (n / w).toInt()
            if (per >= 3) {
                // One pixel column at a time: its lowest and highest value.
                var i = 0
                while (i < n) {
                    val end = minOf(n, i + per)
                    var a = Double.POSITIVE_INFINITY; var b = Double.NEGATIVE_INFINITY
                    for (j in i until end) { val v = l.values[j]; if (v.isFinite()) { if (v < a) a = v; if (v > b) b = v } }
                    if (a.isFinite()) {
                        val x = px((l.from + first + i).toDouble())
                        if (!started) { path.moveTo(x, py(a)); started = true } else path.lineTo(x, py(a))
                        path.lineTo(x, py(b))
                    }
                    i = end
                }
            } else for (i in 0 until n) {
                val v = l.values[i]
                if (!v.isFinite()) continue
                val x = px((l.from + first + i).toDouble())
                if (!started) { path.moveTo(x, py(v)); started = true } else path.lineTo(x, py(v))
            }
            drawPath(path, l.color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke))
        }
    }
}

/** Correlations at lags 1…m as thin bars, with the dashed ±[band]. */
@Composable
internal fun Correlogram(r: DoubleArray, band: Double, title: String, height: Int = 120) {
    val accent = P.Accent
    val warn = P.Warning
    val muted = P.Muted
    val grid = P.Border
    val outside = r.indices.filter { abs(r[it]) > band }.map { it + 1 }
    val spoken = "$title, ${r.size} lags. Outside the band: ${if (outside.isEmpty()) "none" else outside.joinToString(", ")}"
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = P.Muted, fontSize = 12.sp, style = Serif)
        Canvas(Modifier.fillMaxWidth().height(height.dp).semantics { contentDescription = spoken }) {
            val top = 4.dp.toPx(); val bottom = 4.dp.toPx()
            val h = size.height - top - bottom
            val mid = top + h / 2
            // Scaled to the largest bar or the band, whichever is taller, so small correlations still show.
            val reach = maxOf(band, r.filter { it.isFinite() }.maxOfOrNull { abs(it) } ?: 0.0) * 1.15
            val scale = (h / 2 / reach.coerceAtLeast(1e-9)).toFloat()
            drawLine(grid, Offset(0f, mid), Offset(size.width, mid), 1f)
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            drawLine(muted, Offset(0f, mid - (band * scale).toFloat()), Offset(size.width, mid - (band * scale).toFloat()), 1f, pathEffect = dash)
            drawLine(muted, Offset(0f, mid + (band * scale).toFloat()), Offset(size.width, mid + (band * scale).toFloat()), 1f, pathEffect = dash)
            val step = size.width / (r.size + 1)
            val bw = (step * 0.35f).coerceIn(1.5f, 6.dp.toPx())
            r.forEachIndexed { i, v ->
                if (!v.isFinite()) return@forEachIndexed
                val x = step * (i + 1)
                val y = mid - (v * scale).toFloat()
                drawLine(if (abs(v) > band) warn else accent, Offset(x, mid), Offset(x, y), bw)
            }
        }
    }
}
