package app.localmind.assistant.ui.desk

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import app.localmind.assistant.domain.desk.ChartAxis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.desk.Markets
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.FilledButton
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.trading.QuietButton
import app.localmind.assistant.ui.theme.SlothPalette as P
import java.util.Locale
import kotlin.math.abs

/**
 * (2.67) SlothDesk › Markets: US Treasury yields (the curve, real yields, the breakeven, 2s10s)
 * and CFTC positioning (each contract's headline group, the week's change, where it sits in three
 * years). Upright one column; sideways the list beside the detail. Every number is worked out on
 * the tablet from what the Lobster brought; Ask sends them to the Trader as they are.
 */
@Composable
internal fun MarketsTab(vm: MarketsViewModel, wide: Boolean, snackbar: SnackbarHostState, onAsk: (String, String) -> Unit) {
    val yields by vm.yields.collectAsStateWithLifecycle()
    val positions by vm.positions.collectAsStateWithLifecycle()
    val asked by vm.asked.collectAsStateWithLifecycle()
    val overnight by vm.overnight.collectAsStateWithLifecycle()
    val ratios by vm.ratios.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var part by rememberSaveable { mutableStateOf("yields") }
    LaunchedEffect(Unit) { vm.refresh() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }
    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Pill("Yields", selected = part == "yields", quiet = true, small = true) { part = "yields" }
        Pill("Positions", selected = part == "positions", quiet = true, small = true) { part = "positions" }
        Spacer(Modifier.weight(1f))
        if (asked.backfill) QuietButton("Ask the Lobster", lobster = true) { vm.askLobster() }
    }
    if (yields == null && positions.isEmpty()) {
        Text(
            "Yields from the US Treasury and positioning from the CFTC, brought by the Lobster: three years the first time, then every morning.",
            color = P.Muted, style = SlothType.Body, modifier = Modifier.padding(top = 16.dp)
        )
        Row(Modifier.padding(top = 12.dp)) {
            if (asked.backfill) Text("Asked; it arrives when the Lobster has run (it needs SlothLobster 1.44).", color = P.Faint, style = SlothType.Small)
            else FilledButton("Ask the Lobster for them") { vm.askLobster() }
        }
        return
    }
    when (part) {
        "positions" -> PositionsPart(positions, wide, onAsk)
        else -> YieldsPart(yields, overnight, ratios, asked.backfill && !asked.rates, wide, onAsk)
    }
}

// --- yields ---

@Composable
private fun YieldsPart(
    y: Markets.Yields?,
    overnight: List<Markets.Overnight>,
    ratios: List<Markets.Ratio>,
    ratesNotAsked: Boolean,
    wide: Boolean,
    onAsk: (String, String) -> Unit
) {
    if (y == null) {
        Text("No yields yet: they come with the next run.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 16.dp))
        return
    }
    // (2.69) Overnight rates (from the Lobster's Markets order) and gold's ratios (from SlothDesk's spot prices).
    val rateRows = overnight.map { o -> Row3(o.label, pct(o.rate), o.changeBp?.takeIf { it != 0.0 }?.let(::bp)) }
    val ratioRows = ratios.map { r ->
        Row3(r.name, "%.1f".format(Locale.US, r.value), r.percentile?.let { "${ordinal(it)} pct, 3y" })
    }

    val rows = buildList {
        listOf("2Y", "10Y", "30Y").forEach { t -> y.nominal[t]?.let { add(Row3("$t yield", pct(it), y.changeBp(t)?.let(::bp))) } }
        y.real["10Y"]?.let { add(Row3("10Y real (TIPS)", pct(it), null)) }
        y.breakeven10?.let { add(Row3("10Y breakeven", pct(it), null)) }
        y.s2s10?.let { add(Row3("2s10s", "%+.0f bp".format(Locale.US, it).replace('-', '−'), null)) }
    }
    val summary = buildString {
        appendLine("US Treasury par yields on ${y.date} (worked out by SlothLlama from the Treasury's daily curves):")
        rows.forEach { appendLine("- ${it.label}: ${it.value}${it.change?.let { c -> " ($c on the day)" } ?: ""}") }
        y.monthAgo?.let { m -> appendLine("A month before (${m.date}): " + Markets.TENORS.mapNotNull { t -> m.rates[t]?.let { "$t ${pct(it)}" } }.joinToString(", ")) }
        overnight.forEach { o -> appendLine("${o.label} on ${o.date}: ${pct(o.rate)}${o.changeBp?.let { " (${bp(it)} on the day)" } ?: ""}") }
        ratios.forEach { r -> appendLine("${r.name} on ${r.date}: ${"%.2f".format(Locale.US, r.value)}${r.percentile?.let { ", at the ${ordinal(it)} percentile of three years" } ?: ""} (from spot closes)") }
    }.trimEnd()
    if (wide) {
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.width(320.dp)) {
                YieldRows(y.date, rows)
                RatesAndRatios(overnight, rateRows, ratios, ratioRows, ratesNotAsked)
            }
            Column(Modifier.weight(1f)) {
                Curve(y)
                History(y)
                Asks(summary, "US yields", onAsk)
            }
        }
    } else {
        // (2.87) On a phone the curve is a card of its own, right under the yields it draws.
        YieldRows(y.date, rows)
        Curve(y, card = true)
        RatesAndRatios(overnight, rateRows, ratios, ratioRows, ratesNotAsked)
        History(y, card = true)
        Asks(summary, "US yields", onAsk)
    }
}

@Composable
private fun RatesAndRatios(overnight: List<Markets.Overnight>, rateRows: List<Row3>, ratios: List<Markets.Ratio>, ratioRows: List<Row3>, ratesNotAsked: Boolean) {
    if (rateRows.isNotEmpty()) RowsCard("Overnight, ${overnight.maxOf { it.date }}", rateRows)
    else if (ratesNotAsked) Text(
        "Overnight rates (SOFR, fed funds, €STR, SONIA): tap Ask the Lobster to add them to the order (SlothLobster 1.45).",
        color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 12.dp)
    )
    if (ratioRows.isNotEmpty()) RowsCard("Gold ratios, ${ratios.maxOf { it.date }}", ratioRows)
}

private class Row3(val label: String, val value: String, val change: String?)

@Composable
private fun YieldRows(date: String, rows: List<Row3>) = RowsCard("US Treasury, $date", rows)

@Composable
private fun RowsCard(title: String, rows: List<Row3>) {
    Heading(title)
    // (2.87) The moves in a column of their own, kept on the rows without one, so the values line up
    // whatever moved. Wide enough for the card's longest, measured, so it grows with the font size.
    val measurer = rememberTextMeasurer()
    val moves = rows.mapNotNull { it.change }.maxOfOrNull { measurer.measure(it, SlothType.Small).size.width } ?: 0
    val column = with(LocalDensity.current) { moves.toDp() } + 12.dp
    Column(Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).padding(horizontal = 14.dp, vertical = 6.dp)) {
        rows.forEach { r ->
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(r.label, color = P.Muted, style = SlothType.Body, modifier = Modifier.weight(1f))
                Text(r.value, color = P.Text, style = SlothType.Data)
                if (moves > 0) Text(r.change.orEmpty(), color = P.Faint, style = SlothType.Small, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(column))
            }
        }
    }
}

@Composable
private fun Curve(y: Markets.Yields, card: Boolean = false) {
    val tenors = Markets.TENORS.filter { it in y.nominal }
    if (tenors.size < 3) return
    Heading("The curve: ${y.date}${y.monthAgo?.let { " against ${it.date}" } ?: ""}")
    val now = Line(tenors.map { y.nominal[it] }, P.Accent, dashed = false, name = y.date)
    val then = y.monthAgo?.let { m -> Line(tenors.map { m.rates[it] }, P.Muted, dashed = true, name = m.date) }
    val spoken = "Yield curve on ${y.date}: " + tenors.joinToString(", ") { t -> "$t ${y.nominal[t]?.let(::pct)}" } +
        (y.monthAgo?.let { m -> ". A month before: " + tenors.joinToString(", ") { t -> "$t ${m.rates[t]?.let(::pct) ?: "none"}" } } ?: "")
    ChartBox(card) { Lines(listOfNotNull(now, then), tenors, spoken) }
}

/** A chart as it is beside the figures, or (a phone) in a card like theirs. */
@Composable
private fun ChartBox(card: Boolean, content: @Composable () -> Unit) {
    if (card) Box(Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).padding(start = 4.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)) { content() }
    else content()
}

@Composable
private fun History(y: Markets.Yields, card: Boolean = false) {
    if (y.history10.size < 10) return
    Heading("10-year, nominal and real, ${y.history10.first().first} to ${y.history10.last().first}")
    val dates = y.history10.map { it.first }
    val real = y.historyReal10.toMap()
    val spoken = "10-year yield from ${pct(y.history10.first().second)} to ${pct(y.history10.last().second)}" +
        (real[dates.last()]?.let { "; real from ${real[dates.first()]?.let(::pct) ?: "none"} to ${pct(it)}" } ?: "")
    ChartBox(card) {
        Lines(
            listOf(
                Line(y.history10.map { it.second }, P.Accent, dashed = false, name = "10Y"),
                Line(dates.map { real[it] }, P.Warning, dashed = true, name = "10Y real")
            ),
            emptyList(), spoken, dates = dates
        )
    }
}

// --- positions ---

@Composable
private fun PositionsPart(list: List<Markets.Position>, wide: Boolean, onAsk: (String, String) -> Unit) {
    if (list.isEmpty()) {
        Text("No positions yet: the CFTC's files come with the first run, then each weekend.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 16.dp))
        return
    }
    var pick by rememberSaveable { mutableStateOf(list.first().contract.code) }
    val shown = list.firstOrNull { it.contract.code == pick } ?: list.first()
    val note = "CFTC Commitments of Traders, futures only, as of Tuesday; published on Friday."
    if (wide) {
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.width(320.dp)) {
                list.forEach { p -> PositionRow(p, selected = p.contract.code == shown.contract.code, compact = true) { pick = p.contract.code } }
                Text(note, color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 8.dp))
            }
            Column(Modifier.weight(1f)) { PositionDetail(shown, onAsk) }
        }
    } else {
        list.forEach { p ->
            PositionRow(p, selected = p.contract.code == shown.contract.code, compact = false) { pick = p.contract.code }
            if (p.contract.code == shown.contract.code) PositionDetail(p, onAsk)
        }
        Text(note, color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun PositionRow(p: Markets.Position, selected: Boolean, compact: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.padding(top = 6.dp).fillMaxWidth().clip(SlothShapes.Row).background(if (selected) P.Elevated else P.Card)
            .clickable(role = Role.Button, onClickLabel = "Show ${p.contract.name}", onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${p.contract.name} · ${p.contract.headline.lowercase()}", color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
            Text(contracts(p.net), color = P.Text, style = SlothType.Data)
        }
        if (!compact) {
            val bits = listOfNotNull(
                p.change?.let { "${contracts(it)} this week" },
                if (p.net >= 0) "net long" else "net short",
                p.shareOfOi?.let { "${percentOf(it)} of open interest" },
                p.percentile?.let { "${ordinal(it)} percentile of three years" }
            )
            Text(bits.joinToString(" · "), color = P.Faint, style = SlothType.Small)
            p.percentile?.let { Gauge(it) }
        }
    }
}

private fun percentOf(share: Double): String = "%.0f%%".format(Locale.US, share).replace('-', '−')

/** Where this week's net (as a share of open interest) sits among three years' weeks: a mark on a bar, shortest to longest. */
@Composable
private fun Gauge(percentile: Int) {
    val accent = P.Accent
    val track = P.BorderStrong
    Canvas(
        Modifier.padding(top = 6.dp).fillMaxWidth().height(12.dp)
            .semantics { contentDescription = "${ordinal(percentile)} percentile: 0 is the shortest of three years, 100 the longest" }
    ) {
        val y = size.height / 2
        drawLine(track, Offset(0f, y), Offset(size.width, y), 6.dp.toPx())
        val x = size.width * percentile.coerceIn(0, 100) / 100f
        drawLine(accent, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
    }
}

@Composable
private fun PositionDetail(p: Markets.Position, onAsk: (String, String) -> Unit) {
    Heading("${p.contract.name} · by group · ${p.date}")
    val groups = p.history.keys.sortedBy { if (it == p.contract.headline) 0 else 1 }.take(4)
    val dates = p.history[p.contract.headline].orEmpty().map { it.first }
    if (dates.size >= 4) {
        val colors = listOf(P.Accent, P.Danger, P.Muted, P.Warning)
        val lines = groups.mapIndexed { i, g ->
            val by = p.history[g].orEmpty().toMap()
            Line(dates.map { d -> by[d]?.toDouble() }, colors[i], dashed = i >= 2, name = g.lowercase())
        }
        val spoken = "${p.contract.name} net positions by group, ${dates.first()} to ${dates.last()}: " +
            groups.joinToString("; ") { g -> "$g ${p.history[g]?.lastOrNull()?.second?.let(::contracts) ?: "none"}" }
        Lines(lines, emptyList(), spoken, dates = dates)
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(SlothShapes.Card).background(P.Card).padding(horizontal = 14.dp, vertical = 6.dp)) {
        listOfNotNull(
            "${p.contract.headline} long / short" to "${contracts(p.long, signed = false)} / ${contracts(p.short, signed = false)}",
            "Net" to contracts(p.net),
            p.change?.let { "This week" to contracts(it) },
            "Net as a share of open interest" to (p.shareOfOi?.let(::percentOf) ?: "none"),
            p.percentile?.let { "Three-year percentile, by share" to ordinal(it) },
            "Open interest" to contracts(p.openInterest, signed = false)
        ).forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(k, color = P.Muted, style = SlothType.Small, modifier = Modifier.weight(1f))
                Text(v, color = P.Text, style = SlothType.Data)
            }
        }
    }
    val text = buildString {
        appendLine("CFTC Commitments of Traders, futures only, ${p.contract.name}, as of ${p.date} (worked out by SlothLlama):")
        appendLine("- ${p.contract.headline}: long ${p.long}, short ${p.short}, net ${p.net}${p.change?.let { ", ${if (it >= 0) "+" else ""}$it on the week" } ?: ""}")
        p.shareOfOi?.let { appendLine("- Net is ${"%.1f".format(Locale.US, it)}% of open interest") }
        p.percentile?.let { appendLine("- Net as a share of open interest at the ${ordinal(it)} percentile of the last three years' weeks") }
        appendLine("- Open interest ${p.openInterest}")
        p.history.keys.filter { it != p.contract.headline }.forEach { g -> p.history[g]?.lastOrNull()?.let { appendLine("- $g net ${it.second}") } }
    }.trimEnd()
    Asks(text, "${p.contract.name} positioning", onAsk)
}

// --- shared pieces ---

@Composable
private fun Heading(text: String) {
    Text(text, color = P.Muted, style = SlothType.Section, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() })
}

@Composable
private fun Asks(text: String, title: String, onAsk: (String, String) -> Unit) {
    Row(Modifier.padding(top = 10.dp)) { QuietButton("Ask the Trader") { onAsk(title, text) } }
}

private class Line(val values: List<Double?>, val color: Color, val dashed: Boolean, val name: String)

/**
 * A few lines over the same x positions, with [labels] under them (one per point), or (2.87) with
 * [dates] the months they cross, each ruled. Lines across at round values, and a legend that shows
 * each line as it's drawn. [spoken] says what they show to TalkBack.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Lines(lines: List<Line>, labels: List<String>, spoken: String, dates: List<String>? = null) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val grid = P.Border
    val zero = P.BorderStrong
    val tick = SlothType.Small.copy(color = P.Faint)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            val left = 44.dp.toPx(); val right = 8.dp.toPx(); val top = 6.dp.toPx(); val bottom = 22.dp.toPx()
            val w = size.width - left - right
            val h = size.height - top - bottom
            if (w <= 0 || h <= 0) return@Canvas
            val all = lines.flatMap { it.values.filterNotNull() }.filter { it.isFinite() }
            if (all.isEmpty()) return@Canvas
            var lo = all.min(); var hi = all.max()
            if (hi <= lo) { lo -= 1; hi += 1 }
            val pad = (hi - lo) * 0.08
            lo -= pad; hi += pad
            val n = lines.maxOf { it.values.size }.coerceAtLeast(2)
            fun px(i: Int) = left + w * i / (n - 1)
            fun py(v: Double) = top + h - ((v - lo) / (hi - lo) * h).toFloat()
            val step = ChartAxis.step(lo, hi)
            for (t in ChartAxis.lines(lo, hi, step)) {
                drawLine(grid, Offset(left, py(t)), Offset(left + w, py(t)), 1f)
                val text = measurer.measure(ChartAxis.label(t, step), tick)
                drawText(text, topLeft = Offset(left - text.size.width - 4.dp.toPx(), py(t) - text.size.height / 2))
            }
            if (lo < 0 && hi > 0) drawLine(zero, Offset(left, py(0.0)), Offset(left + w, py(0.0)), 1f)
            // Under a month of dates has no month to mark: its ends, then.
            val marks = if (dates == null) labels.mapIndexed { i, l -> ChartAxis.Tick(i, l) }
            else ChartAxis.months(dates, (w / 56.dp.toPx()).toInt()).ifEmpty { listOf(ChartAxis.Tick(0, dates.first()), ChartAxis.Tick(dates.lastIndex, dates.last())) }
            if (dates != null) marks.forEach { m -> drawLine(grid.copy(alpha = 0.6f), Offset(px(m.at), top), Offset(px(m.at), top + h + 3.dp.toPx()), 1f) }
            lines.forEach { l ->
                val effect = if (l.dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null
                for (i in 1 until l.values.size) {
                    val a = l.values[i - 1] ?: continue
                    val b = l.values[i] ?: continue
                    drawLine(l.color, Offset(px(i - 1), py(a)), Offset(px(i), py(b)), 2.dp.toPx(), pathEffect = effect)
                }
            }
            marks.forEach { m ->
                val text = measurer.measure(m.label, tick)
                val x = (px(m.at) - text.size.width / 2).coerceIn(left - 8.dp.toPx(), size.width - text.size.width)
                drawText(text, topLeft = Offset(x, top + h + 4.dp.toPx()))
            }
        }
        if (lines.size > 1) {
            FlowRow(Modifier.padding(start = 44.dp, top = 2.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                lines.forEach { l ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // (2.87) The line itself, dashes and all, not a dot.
                        Canvas(Modifier.size(width = 22.dp, height = 10.dp)) {
                            val y = size.height / 2
                            drawLine(
                                l.color, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(),
                                pathEffect = if (l.dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null
                            )
                        }
                        Text(l.name, color = P.Faint, style = SlothType.Small)
                    }
                }
            }
        }
    }
}

private fun pct(v: Double) = "%.2f%%".format(Locale.US, v).replace('-', '−')
private fun bp(v: Double) = "%+.0f bp".format(Locale.US, v).replace('-', '−')

/** 190000 → "+190k", −50300 → "−50.3k"; [signed] false for counts that can't be negative. */
private fun contracts(v: Long, signed: Boolean = true): String {
    val a = abs(v)
    val body = when {
        a >= 100_000 -> "%.0fk".format(Locale.US, a / 1000.0)
        a >= 1_000 -> "%.1fk".format(Locale.US, a / 1000.0)
        else -> a.toString()
    }
    return when {
        !signed -> body
        v > 0 -> "+$body"
        v < 0 -> "−$body"
        else -> "0"
    }
}

private fun ordinal(n: Int): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}
