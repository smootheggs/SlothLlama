package app.localmind.assistant.ui.econ

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.domain.econ.Ols
import app.localmind.assistant.domain.econ.Ols.fmt
import app.localmind.assistant.domain.econ.Ols.fmtP
import app.localmind.assistant.ui.theme.SlothPalette as P
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

// (1.62) The workspace's pieces, drawn as the approved mockups: OLED cards, serif italic for
// variables (as they'd be written), monospace for numbers, quiet ●●○ marks for significance.

internal val Serif = TextStyle(fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic)
internal val Mono = FontFamily.Monospace

@Composable
internal fun EconCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(P.Card).border(1.dp, P.Border, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content
    )
}

@Composable
internal fun Label(text: String) =
    Text(text.uppercase(), color = P.Faint, fontSize = 12.sp, letterSpacing = 1.sp, modifier = Modifier.semantics { heading() })

@Composable
internal fun Small(text: String, color: Color = P.Muted) = Text(text, color = color, fontSize = 12.sp, lineHeight = 17.sp)

/** A chip: chosen ones in moss, the rest quiet. The touch area is 44 dp tall whatever the look. */
@Composable
internal fun Chip(text: String, on: Boolean = false, removable: Boolean = false, serif: Boolean = false, spoken: String? = null, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick)
            .semantics { role = Role.Button; selected = on; spoken?.let { contentDescription = it } },
        contentAlignment = Alignment.Center
    ) {
        val shape = RoundedCornerShape(18.dp)
        Row(
            Modifier.height(36.dp).clip(shape).background(if (on) P.Elevated else Color.Transparent)
                .border(1.dp, if (on) P.Accent else P.Control, shape).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text, color = if (on) P.Accent else P.Muted, fontSize = 13.sp, style = if (serif) Serif else TextStyle.Default, maxLines = 1)
            if (removable) Text("  ×", color = P.Faint, fontSize = 13.sp)
        }
    }
}

@Composable
internal fun Button(text: String, primary: Boolean = false, small: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val h = if (small) 40.dp else 44.dp
    val shape = RoundedCornerShape(h / 2)
    Box(
        modifier.heightIn(min = 44.dp).clip(shape).clickable(onClick = onClick).semantics { role = Role.Button },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.height(h).clip(shape).background(if (primary) P.Accent else Color.Transparent)
                .then(if (primary) Modifier else Modifier.border(1.dp, P.Control, shape)).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text, color = if (primary) P.OnAccent else P.Text, fontSize = 14.sp, fontWeight = if (primary) FontWeight.Medium else FontWeight.Normal, maxLines = 1)
        }
    }
}

/** A quiet text action, for the second row of actions. */
@Composable
internal fun Link(text: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).semantics { role = Role.Button }.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text(text, color = P.Accent, fontSize = 13.sp)
    }
}

@Composable
internal fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    hint: String = "", serif: Boolean = false, mono: Boolean = false, lines: Int = 1, max: Int = 600
) {
    OutlinedTextField(
        value = value, onValueChange = { onChange(it.take(max)) },
        label = { Text(label, fontSize = 12.sp) },
        placeholder = if (hint.isNotEmpty()) ({ Text(hint, color = P.Faint, fontSize = 14.sp) }) else null,
        singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else lines + 4,
        textStyle = when {
            serif -> Serif.copy(fontSize = 16.sp, color = P.Text)
            mono -> TextStyle(fontFamily = Mono, fontSize = 13.sp, color = P.Text)
            else -> TextStyle(fontSize = 15.sp, color = P.Text)
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = P.Accent, unfocusedBorderColor = P.Control, focusedLabelColor = P.Accent,
            unfocusedLabelColor = P.Muted, cursorColor = P.Accent
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/** ●●● below 0.001, ●●○ below 0.01, ●○○ below 0.05, ○○○ above: read aloud as words. */
@Composable
internal fun Gauge(p: Double) {
    val n = when { p.isNaN() -> 0; p < 0.001 -> 3; p < 0.01 -> 2; p < 0.05 -> 1; else -> 0 }
    val spoken = listOf("not significant at 5%", "significant at 5%", "significant at 1%", "significant at 0.1%")[n]
    val on = P.Accent
    val off = P.Border
    Text(
        buildAnnotatedString { repeat(3) { i -> withStyle(SpanStyle(color = if (i < n) on else off)) { append("●") } } },
        fontSize = 9.sp, letterSpacing = 1.sp, modifier = Modifier.semantics { contentDescription = spoken }
    )
}

// --- the results ---

@Composable
internal fun StatsRow(f: Ols.Fit, size: Int = 18) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat("R²", fmt(f.r2, 4), size)
        Stat("ADJ. R²", fmt(f.adjR2, 4), size)
        Stat(f.fDf?.let { "F(${it.first}, ${it.second})" } ?: "F", f.f?.let { fmt(it, 4) } ?: "–", size)
        Stat("ROWS", "%,d".format(f.n), size)
    }
}

@Composable
private fun RowScope.Stat(k: String, v: String, size: Int) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(k, color = P.Faint, fontSize = 11.sp, letterSpacing = 0.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(v, color = P.Text, fontSize = size.sp, fontFamily = Mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The coefficients. [full] adds t and the interval (tablets and wide screens). */
@Composable
internal fun CoefTable(f: Ols.Fit, full: Boolean, size: Int = 13) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Head("TERM", 1.3f, TextAlign.Start)
            Head("ESTIMATE", 1f)
            Head("SE", 1f)
            if (full) Head("t", 0.7f)
            Head("p", 1.15f)
            if (full) Head("95% INTERVAL", 1.9f)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.Border))
        f.coefficients.forEach { c ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(c.name, color = P.Text, fontSize = size.sp, style = Serif, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.3f))
                Num(fmt(c.estimate), 1f, size)
                Num(fmt(c.se), 1f, size)
                if (full) Num(fmt(c.t, 3), 0.7f, size)
                Row(Modifier.weight(1.15f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    Text(fmtP(c.p), color = P.Text, fontSize = size.sp, fontFamily = Mono, maxLines = 1)
                    Box(Modifier.width(6.dp))
                    Gauge(c.p)
                }
                if (full) Num("${fmt(c.low)} to ${fmt(c.high)}", 1.9f, size)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(P.Border.copy(alpha = 0.5f)))
        }
    }
}

@Composable
private fun RowScope.Head(t: String, w: Float, align: TextAlign = TextAlign.End) =
    Text(t, color = P.Faint, fontSize = 11.sp, letterSpacing = 0.5.sp, textAlign = align, maxLines = 1, modifier = Modifier.weight(w))

@Composable
private fun RowScope.Num(t: String, w: Float, size: Int) =
    Text(t, color = P.Text, fontSize = size.sp, fontFamily = Mono, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(w).padding(start = 4.dp))

/** JASP's footnotes: what's worth knowing about the fit, warnings first. */
@Composable
internal fun NotesList(notes: List<Ols.Note>, limit: Int? = null, onMore: (() -> Unit)? = null) {
    val shown = if (limit != null) notes.take(limit) else notes
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { n ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val warn = n.level == Ols.Note.Level.WARN
                Box(
                    Modifier.padding(top = 2.dp).width(16.dp).height(16.dp).clip(RoundedCornerShape(8.dp))
                        .border(1.dp, if (warn) P.Warning else P.Muted, RoundedCornerShape(8.dp))
                        .semantics { contentDescription = if (warn) "Warning" else "Note" },
                    contentAlignment = Alignment.Center
                ) { Text(if (warn) "!" else "i", color = if (warn) P.Warning else P.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                Text(n.text, color = P.Text, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        if (limit != null && notes.size > limit && onMore != null) Link("and ${notes.size - limit} more", onMore)
    }
}

@Composable
internal fun TestsList(tests: List<Ols.Test>) {
    Column {
        tests.forEach { t ->
            Column(Modifier.fillMaxWidth().padding(vertical = 9.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.name, color = P.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(if (t.p.isNaN()) fmt(t.statistic, 4) else "p ${fmtP(t.p)}", color = P.Muted, fontSize = 13.sp, fontFamily = Mono)
                }
                if (!t.p.isNaN()) Small("${fmt(t.statistic, 4)}${if (t.df.isNotEmpty()) " ${t.df}" else ""}", P.Faint)
                Small(t.reading)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(P.Border.copy(alpha = 0.5f)))
        }
    }
}

/** Variance inflation, with the condition number (Belsley): 10 and 30 are the usual warnings. */
@Composable
internal fun VifList(f: Ols.Fit) {
    val rows = f.coefficients.filter { it.vif != null }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.name, color = P.Text, fontSize = 13.sp, style = Serif, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(fmt(c.vif!!, 3), color = if (c.vif > 10) P.Warning else P.Muted, fontSize = 13.sp, fontFamily = Mono)
            }
        }
        Small("Condition number ${fmt(f.conditionNumber, 3)}${if (f.conditionNumber > 30) ": the columns lean on each other" else ""}. VIF above 10 is the usual warning.", P.Faint)
    }
}

// --- side by side ---

@Composable
internal fun CompareTable(c: Compared, onColumn: (Int) -> Unit) {
    val n = c.comparison.fits.size
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(120.dp))
            repeat(n) { i ->
                val now = c.nowShown && i == n - 1
                Box(
                    Modifier.width(104.dp).heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).clickable { onColumn(i) }
                        .semantics { role = Role.Button; contentDescription = if (now) "The model on screen" else "Model ${i + 1}: use or take away" },
                    contentAlignment = Alignment.CenterEnd
                ) { Text(if (now) "now" else "(${i + 1})", color = if (now) P.Accent else P.Muted, fontSize = 13.sp, fontFamily = Mono) }
            }
        }
        Box(Modifier.width(120.dp + 104.dp * n).height(1.dp).background(P.Border))
        c.comparison.terms.forEach { term ->
            Row(Modifier.padding(vertical = 6.dp)) {
                Text(term, color = P.Text, fontSize = 13.sp, style = Serif, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(120.dp))
                c.comparison.cells.forEach { cells ->
                    val cell = cells[term]
                    Column(Modifier.width(104.dp), horizontalAlignment = Alignment.End) {
                        Text(cell?.let { fmt(it.estimate) + Ols.stars(it.p) } ?: "", color = P.Text, fontSize = 13.sp, fontFamily = Mono, maxLines = 1)
                        Text(cell?.let { "(${fmt(it.se)})" } ?: "", color = P.Faint, fontSize = 11.sp, fontFamily = Mono, maxLines = 1)
                    }
                }
            }
        }
        Box(Modifier.width(120.dp + 104.dp * n).height(1.dp).background(P.Border))
        listOf<Pair<String, (Ols.Fit) -> String>>(
            "Rows" to { f -> "%,d".format(f.n) }, "R²" to { f -> fmt(f.r2, 4) }, "Errors" to { f -> f.errors.label.substringBefore(" (") }
        ).forEach { (k, get) ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text(k, color = P.Muted, fontSize = 12.sp, modifier = Modifier.width(120.dp))
                c.comparison.fits.forEach { f -> Text(get(f), color = P.Muted, fontSize = 12.sp, fontFamily = Mono, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(104.dp)) }
            }
        }
        Small("Standard errors in brackets; * p < 0.05, ** p < 0.01, *** p < 0.001", P.Faint)
    }
}

// --- plots ---

/** What a plot draws: points (or a line through them in order), or bars. */
internal sealed interface Shape {
    data class Points(val xs: DoubleArray, val ys: DoubleArray, val joined: Boolean = false, val highlight: Int? = null, val zero: Boolean = false, val diagonal: Boolean = false, val level: Double? = null) : Shape
    data class Bars(val start: Double, val width: Double, val counts: IntArray, val threshold: Double? = null, val highlight: Int? = null) : Shape
}

/**
 * A small plot drawn on a canvas, with a few round ticks on each axis. [spoken] says what it
 * shows to TalkBack, since a picture of points can't be read.
 */
@Composable
internal fun Plot(shape: Shape, xLabel: String, yLabel: String, spoken: String, modifier: Modifier = Modifier, height: Int = 170) {
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val faint = P.Faint
    val line = P.Border
    val accent = P.Accent
    val warn = P.Warning
    val muted = P.Muted
    val tick = TextStyle(fontSize = 10.sp, color = faint, fontFamily = Mono)
    val axisStyle = Serif.copy(fontSize = 11.sp, color = muted)
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Canvas(Modifier.fillMaxWidth().height(height.dp)) {
            val left = 44.dp.toPx(); val bottom = 22.dp.toPx(); val top = 6.dp.toPx(); val right = 8.dp.toPx()
            val w = size.width - left - right
            val h = size.height - top - bottom
            if (w <= 0 || h <= 0) return@Canvas
            val (xr, yr) = when (shape) {
                is Shape.Points -> range(shape.xs, false, if (shape.diagonal) shape.ys else null) to
                    range(shape.ys + (shape.level?.let { doubleArrayOf(it) } ?: DoubleArray(0)), shape.zero, if (shape.diagonal) shape.xs else null)
                is Shape.Bars -> (shape.start to shape.start + shape.width * shape.counts.size) to (0.0 to (maxOf(shape.counts.maxOrNull()?.toDouble() ?: 1.0, shape.threshold ?: 0.0) * 1.08).coerceAtLeast(1.0))
            }
            fun px(x: Double) = left + ((x - xr.first) / (xr.second - xr.first) * w).toFloat()
            fun py(y: Double) = top + h - ((y - yr.first) / (yr.second - yr.first) * h).toFloat()
            // Axes and ticks.
            drawLine(line, Offset(left, top + h), Offset(left + w, top + h), 1f)
            drawLine(line, Offset(left, top), Offset(left, top + h), 1f)
            for (t in ticks(yr.first, yr.second)) {
                val y = py(t)
                if (y < top - 1 || y > top + h + 1) continue
                drawLine(line.copy(alpha = 0.4f), Offset(left, y), Offset(left + w, y), 1f)
                val text = measurer.measure(fmt(t, 3), tick)
                if (y - text.size.height / 2 > 0 && y + text.size.height / 2 < size.height) drawText(text, topLeft = Offset(left - text.size.width - 4.dp.toPx(), y - text.size.height / 2))
            }
            for (t in ticks(xr.first, xr.second)) {
                val x = px(t)
                if (x < left - 1 || x > left + w + 1) continue
                val text = measurer.measure(fmt(t, 3), tick)
                val tx = x - text.size.width / 2
                if (tx > left - 8.dp.toPx() && tx + text.size.width < size.width) drawText(text, topLeft = Offset(tx, top + h + 4.dp.toPx()))
            }
            when (shape) {
                is Shape.Points -> {
                    if (shape.zero && yr.first < 0 && yr.second > 0) drawLine(muted, Offset(left, py(0.0)), Offset(left + w, py(0.0)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    if (shape.diagonal) {
                        val lo = maxOf(xr.first, yr.first); val hi = minOf(xr.second, yr.second)
                        if (hi > lo) drawLine(muted, Offset(px(lo), py(lo)), Offset(px(hi), py(hi)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                    }
                    shape.level?.let { t -> if (t in yr.first..yr.second) drawLine(warn, Offset(left, py(t)), Offset(left + w, py(t)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))) }
                    val r = if (shape.xs.size > 500) 1.6.dp.toPx() else 3.dp.toPx()
                    if (shape.joined) for (i in 1 until shape.xs.size) {
                        if (shape.xs[i].isFinite() && shape.ys[i].isFinite() && shape.xs[i - 1].isFinite() && shape.ys[i - 1].isFinite())
                            drawLine(accent, Offset(px(shape.xs[i - 1]), py(shape.ys[i - 1])), Offset(px(shape.xs[i]), py(shape.ys[i])), 1.5.dp.toPx())
                    } else shape.xs.indices.forEach { i ->
                        if (shape.xs[i].isFinite() && shape.ys[i].isFinite() && i != shape.highlight) drawCircle(accent.copy(alpha = 0.85f), r, Offset(px(shape.xs[i]), py(shape.ys[i])))
                    }
                    shape.highlight?.let { i -> if (i in shape.xs.indices && shape.xs[i].isFinite() && shape.ys[i].isFinite()) drawCircle(warn, r * 1.5f, Offset(px(shape.xs[i]), py(shape.ys[i]))) }
                }
                is Shape.Bars -> {
                    val bw = w / shape.counts.size
                    shape.counts.forEachIndexed { i, c ->
                        if (c <= 0) return@forEachIndexed
                        val color = if (i == shape.highlight) warn else accent.copy(alpha = 0.8f)
                        drawRect(color, Offset(left + i * bw + bw * 0.12f, py(c.toDouble())), Size(bw * 0.76f, top + h - py(c.toDouble())))
                    }
                    shape.threshold?.let { t -> drawLine(warn, Offset(left, py(t)), Offset(left + w, py(t)), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 44.dp)) {
            Text(yLabel, style = axisStyle, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(xLabel, style = axisStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
        }
    }
}

/** A range with a little room, widened to take in [other] (for a Q-Q plot's square) or zero. */
private fun range(v: DoubleArray, wide: Boolean, other: DoubleArray?): Pair<Double, Double> {
    var lo = Double.POSITIVE_INFINITY; var hi = Double.NEGATIVE_INFINITY
    for (x in v) if (x.isFinite()) { if (x < lo) lo = x; if (x > hi) hi = x }
    if (other != null) for (x in other) if (x.isFinite()) { if (x < lo) lo = x; if (x > hi) hi = x }
    if (wide && other == null) { lo = minOf(lo, 0.0); hi = maxOf(hi, 0.0) }
    if (!lo.isFinite() || !hi.isFinite()) return 0.0 to 1.0
    if (hi <= lo) return (lo - 1) to (hi + 1)
    val pad = (hi - lo) * 0.06
    return (lo - pad) to (hi + pad)
}

/** About four round ticks between [lo] and [hi]. */
internal fun ticks(lo: Double, hi: Double): List<Double> {
    val span = hi - lo
    if (!(span > 0) || !span.isFinite()) return emptyList()
    val raw = span / 4
    val mag = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.first { it >= raw }
    val first = kotlin.math.ceil(lo / step) * step
    return generateSequence(first) { it + step }.takeWhile { it <= hi + step * 1e-9 }.take(12)
        .map { if (abs(it) < step * 1e-9) 0.0 else it }.toList()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Chips(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) { content() }
