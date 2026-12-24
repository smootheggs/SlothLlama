package app.localmind.assistant.ui.calc

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.calc.Graph
import app.localmind.assistant.domain.calc.GraphFn
import app.localmind.assistant.domain.calc.GraphSlider
import app.localmind.assistant.domain.calc.GraphView
import app.localmind.assistant.domain.calc.Plot
import app.localmind.assistant.domain.calc.Poi
import app.localmind.assistant.domain.calc.Window
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.ui.theme.LocalSlothColors
import app.localmind.assistant.ui.theme.SlothChart
import app.localmind.assistant.ui.theme.SlothFonts
import app.localmind.assistant.ui.theme.SlothPalette as P
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot

/**
 * (1.57) Graphing: the curves on a grid you drag and pinch, grey dots on the points worth knowing
 * (roots, highs and lows, where curves meet), a readout for the dot or the place you tap, slope and
 * area there, a table, and a slider for each letter that isn't x. Three panes on a very large
 * screen, two on a wide one, and one column on a phone.
 */
@Composable
fun GraphPane(vm: GraphViewModel, modifier: Modifier = Modifier, onAskTutor: ((String) -> Unit)? = null) {
    val graph by vm.graph.collectAsStateWithLifecycle()
    val plots by vm.plots.collectAsStateWithLifecycle()
    val pois by vm.pois.collectAsStateWithLifecycle()
    val tool by vm.tool.collectAsStateWithLifecycle()
    val picked by vm.picked.collectAsStateWithLifecycle()

    // The view moves with the fingers here and is saved a moment after they stop (kept here after,
    // so it doesn't jump back while the save goes through).
    var view by remember { mutableStateOf<GraphView?>(null) }
    val shown = view ?: graph.view
    LaunchedEffect(view) {
        val v = view ?: return@LaunchedEffect
        delay(350)
        vm.setView(v)
    }
    val colors = curveColors()
    val sound = remember { AudioTrace() }
    DisposableEffect(Unit) { onDispose { sound.stop() } }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val canvas = @Composable { m: Modifier ->
            GraphCanvas(plots, pois, shown, picked, tool, colors, onView = { view = it }, onPick = vm::pick, onAspect = vm::setAspect, sound = sound, modifier = m)
        }
        val readout = @Composable { m: Modifier -> Readout(plots, pois, picked, tool, shown, vm::setTool, onAskTutor, m) }
        val curves = @Composable { m: Modifier -> Curves(graph.functions, plots, graph.sliders, colors, vm, m) }
        when {
            maxWidth >= 1200.dp -> Row(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                curves(Modifier.width(340.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
                canvas(Modifier.weight(1f).fillMaxHeight())
                readout(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
            }
            maxWidth >= 840.dp -> Row(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.width(360.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    readout(Modifier.fillMaxWidth())
                    curves(Modifier.fillMaxWidth())
                }
                canvas(Modifier.weight(1f).fillMaxHeight())
            }
            else -> {
                val tall = minOf(maxWidth * 0.9f, maxHeight * 0.5f).coerceAtLeast(240.dp)
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    canvas(Modifier.fillMaxWidth().height(tall))
                    readout(Modifier.fillMaxWidth())
                    curves(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/**
 * The curves' colours, told apart by line style too (solid, dashed, dotted) for colour-blind eyes.
 * (1.70) The chart palette, then the text greys: never amber, red or the Lobster's coral, which mean something.
 */
@Composable
private fun curveColors(): List<Color> = SlothChart.series(LocalSlothColors.current.isDark) + listOf(P.Text, P.Muted, P.Faint)

private fun dashFor(i: Int): PathEffect? = when (i % 3) {
    1 -> PathEffect.dashPathEffect(floatArrayOf(22f, 12f))
    2 -> PathEffect.dashPathEffect(floatArrayOf(4f, 10f))
    else -> null
}

@Composable
private fun GraphCanvas(
    plots: List<Plot>,
    pois: List<Poi>,
    view: GraphView,
    picked: Picked?,
    tool: GraphTool,
    colors: List<Color>,
    onView: (GraphView) -> Unit,
    onPick: (Picked?) -> Unit,
    onAspect: (Double) -> Unit,
    sound: AudioTrace,
    modifier: Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize(0, 0)) }
    val aspect = if (canvasSize.width > 0) canvasSize.height.toDouble() / canvasSize.width else 0.75
    val w = Graph.window(view, aspect)
    // The gesture handlers outlive a composition: they read the view and the curves as they are now.
    val nowView by rememberUpdatedState(view)
    val nowWindow by rememberUpdatedState(w)
    val nowPlots by rememberUpdatedState(plots)
    val nowPois by rememberUpdatedState(pois)
    val measurer = rememberTextMeasurer(cacheSize = 200)
    val grid = P.Border
    val axis = P.Faint
    val labelInk = P.Faint
    val dot = P.Muted
    val ink = P.Text
    val back = P.Canvas
    val card = P.Elevated
    val shade = P.Accent.copy(alpha = 0.16f)
    val shape = SlothShapes.Card

    Box(
        modifier.clip(shape).background(back).border(1.dp, P.Border, shape)
            .semantics { contentDescription = Graph.describe(plots, pois) }
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it; if (it.width > 0) onAspect(it.height.toDouble() / it.width) }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val win = nowWindow
                        if (canvasSize.width == 0) return@detectTransformGestures
                        val ux = win.width / canvasSize.width
                        val uy = win.height / canvasSize.height
                        var v = Graph.pan(nowView, win, pan.x * ux, pan.y * uy)
                        if (zoom != 1f) {
                            val w2 = Graph.window(v, canvasSize.height.toDouble() / canvasSize.width)
                            val cx = w2.xMin + centroid.x * ux
                            val cy = w2.yMax - centroid.y * uy
                            v = Graph.zoom(v, w2, zoom.toDouble(), cx, cy)
                        }
                        onView(v)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { at ->
                        val win = nowWindow
                        if (canvasSize.width == 0) return@detectTapGestures
                        val ux = win.width / canvasSize.width
                        val uy = win.height / canvasSize.height
                        val reach = 28.dp.toPx()
                        fun px(x: Double) = ((x - win.xMin) / ux).toFloat()
                        fun py(y: Double) = ((win.yMax - y) / uy).toFloat()
                        val near = nowPois.minByOrNull { hypot((px(it.x) - at.x).toDouble(), (py(it.y) - at.y).toDouble()) }
                        if (near != null && hypot((px(near.x) - at.x).toDouble(), (py(near.y) - at.y).toDouble()) < reach) {
                            onPick(Picked(near.a, near.x, near))
                            return@detectTapGestures
                        }
                        val x = win.xMin + at.x * ux
                        val curve = nowPlots.filter { it.drawable }.mapNotNull { p ->
                            val y = p.curve!!(x)
                            if (y.isFinite()) p to abs(py(y) - at.y) else null
                        }.minByOrNull { it.second }
                        onPick(if (curve != null && curve.second < reach * 1.4f) Picked(curve.first.index, x) else null)
                    }
                }
        ) {
            if (this.size.width <= 0f) return@Canvas
            val ux = w.width / this.size.width
            val uy = w.height / this.size.height
            fun px(x: Double) = ((x - w.xMin) / ux).toFloat()
            fun py(y: Double) = ((w.yMax - y) / uy).toFloat()

            // Grid and axes, with round-number labels kept on screen when an axis is off it.
            val step = Graph.niceStep(w.width, (canvasSize.width / (90 * density)).toInt().coerceAtLeast(2))
            val xs = Graph.ticks(w.xMin, w.xMax, step)
            val ys = Graph.ticks(w.yMin, w.yMax, step)
            xs.forEach { x -> if (x != 0.0) drawLine(grid, Offset(px(x), 0f), Offset(px(x), this.size.height), 1f) }
            ys.forEach { y -> if (y != 0.0) drawLine(grid, Offset(0f, py(y)), Offset(this.size.width, py(y)), 1f) }
            val ax = py(0.0).coerceIn(0f, this.size.height)
            val ay = px(0.0).coerceIn(0f, this.size.width)
            if (w.yMin <= 0 && w.yMax >= 0) drawLine(axis, Offset(0f, ax), Offset(this.size.width, ax), 1.6f)
            if (w.xMin <= 0 && w.xMax >= 0) drawLine(axis, Offset(ay, 0f), Offset(ay, this.size.height), 1.6f)
            val style = TextStyle(color = labelInk, fontSize = 11.sp, fontFamily = SlothFonts.Mono)
            xs.forEach { x ->
                if (x == 0.0) return@forEach
                val t = measurer.measure(MathEngine.format(x, 6), style)
                val top = (ax + 4 * density).coerceAtMost(this.size.height - t.size.height - 2 * density)
                val left = px(x) - t.size.width / 2f
                // (1.60) A label that would be cut by the edge is left out: "−6" showed as "6".
                if (left < 2 * density || left + t.size.width > this.size.width - 2 * density) return@forEach
                drawText(t, topLeft = Offset(left, top))
            }
            ys.forEach { y ->
                if (y == 0.0) return@forEach
                val t = measurer.measure(MathEngine.format(y, 6), style)
                val left = (ay - t.size.width - 6 * density).coerceAtLeast(2 * density)
                val top = py(y) - t.size.height / 2f
                if (top < 2 * density || top + t.size.height > this.size.height - 2 * density) return@forEach
                drawText(t, topLeft = Offset(left, top))
            }

            // Area between curves, shaded under the lines.
            val area = if (tool == GraphTool.AREA && picked != null) areaFor(plots, picked, w) else null
            if (area != null) {
                val top = area.top
                val bottom = area.bottom
                val range = area.from to area.to
                val shadePath = Path()
                val n = 80
                for (i in 0..n) {
                    val x = range.first + (range.second - range.first) * i / n
                    if (i == 0) shadePath.moveTo(px(x), py(top(x))) else shadePath.lineTo(px(x), py(top(x)))
                }
                for (i in n downTo 0) {
                    val x = range.first + (range.second - range.first) * i / n
                    shadePath.lineTo(px(x), py(bottom?.invoke(x) ?: 0.0))
                }
                shadePath.close()
                drawPath(shadePath, shade)
            }

            // The curves.
            plots.filter { it.drawable }.forEach { p ->
                val color = colors[p.index % colors.size]
                Graph.sample(p.curve!!::invoke, w, (canvasSize.width / (3 * density)).toInt()).forEach { piece ->
                    val path = Path()
                    path.moveTo(px(piece[0]), py(piece[1]))
                    var i = 2
                    while (i < piece.size) { path.lineTo(px(piece[i]), py(piece[i + 1])); i += 2 }
                    drawPath(path, color, style = Stroke(width = 2.6f * density, pathEffect = dashFor(p.index)))
                }
            }

            // Points of interest: grey dots; crossings ringed.
            pois.forEach { poi ->
                val c = Offset(px(poi.x), py(poi.y))
                if (poi.kind == Poi.Kind.CROSSING) {
                    drawCircle(back, 5.5f * density, c)
                    drawCircle(ink, 5.5f * density, c, style = Stroke(2f * density))
                } else {
                    drawCircle(dot, 4.5f * density, c)
                    drawCircle(back, 4.5f * density, c, style = Stroke(1.5f * density))
                }
            }

            // What's picked: a ring, a tangent for Slope, and its numbers.
            if (picked != null) {
                val p = plots.getOrNull(picked.curve)?.takeIf { it.drawable }
                val y = picked.poi?.y ?: p?.curve?.invoke(picked.x)
                if (y != null && y.isFinite()) {
                    val c = Offset(px(picked.x), py(y))
                    drawLine(axis, Offset(c.x, 0f), Offset(c.x, this.size.height), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
                    if (tool == GraphTool.SLOPE && p != null) {
                        val s = Graph.slope(p.curve!!::invoke, picked.x)
                        if (s.isFinite()) {
                            val dx = w.width / 6
                            drawLine(ink, Offset(px(picked.x - dx), py(y - s * dx)), Offset(px(picked.x + dx), py(y + s * dx)), 1.6f * density)
                        }
                    }
                    drawCircle(ink, 6.5f * density, c, style = Stroke(2.4f * density))
                    label(measurer, "(${MathEngine.format(picked.x, 5)}, ${MathEngine.format(y, 5)})", c, card, ink)
                }
            }
        }
        // Zoom in, zoom out, fit, back to the standard view.
        Column(Modifier.align(Alignment.BottomEnd).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundButton("+", "Zoom in") { onView(Graph.zoom(view, w, 1.6, (w.xMin + w.xMax) / 2, (w.yMin + w.yMax) / 2)) }
            RoundButton("−", "Zoom out") { onView(Graph.zoom(view, w, 1 / 1.6, (w.xMin + w.xMax) / 2, (w.yMin + w.yMax) / 2)) }
            RoundButton("⤢", "Fit the view to the curves") { onView(Graph.fit(plots, w)) }
            RoundButton("⌂", "Back to the standard view") { onView(GraphView()) }
            // Audio trace: the picked curve (or the first), left to right, higher where it's higher.
            RoundButton("♪", "Audio trace: hear the ${plots.firstOrNull { it.index == picked?.curve && it.drawable }?.name ?: plots.firstOrNull { it.drawable }?.name ?: "curve"} curve") {
                val p = plots.firstOrNull { it.index == picked?.curve && it.drawable } ?: plots.firstOrNull { it.drawable }
                if (p != null) sound.play(DoubleArray(300) { i -> p.curve!!(w.xMin + w.width * i / 299) }, w.yMin, w.yMax)
            }
        }
    }
}

private fun DrawScope.label(measurer: TextMeasurer, text: String, at: Offset, card: Color, ink: Color) {
    val t = measurer.measure(text, TextStyle(color = ink, fontSize = 13.sp, fontFamily = SlothFonts.Mono))
    val pad = 8 * density
    val boxW = t.size.width + 2 * pad
    val boxH = t.size.height + 2 * pad
    val left = (at.x + 12 * density).let { if (it + boxW > size.width - 4 * density) at.x - 12 * density - boxW else it }.coerceAtLeast(4 * density)
    val top = (at.y - boxH - 12 * density).coerceAtLeast(4 * density)
    drawRoundRect(card, topLeft = Offset(left, top), size = androidx.compose.ui.geometry.Size(boxW, boxH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8 * density))
    drawText(t, topLeft = Offset(left + pad, top + pad))
}

/** The area tool's curves and range: the picked curve against the next one shown (or the x-axis). */
/** (1.60) The shaded area and the curves around it, by name: [lower] null means the x-axis. */
private class AreaPick(val upper: Plot, val lower: Plot?, val from: Double, val to: Double) {
    val top: (Double) -> Double = { x -> upper.curve!!(x) }
    val bottom: ((Double) -> Double)? = lower?.let { l -> { x: Double -> l.curve!!(x) } }
    val value: Double by lazy { abs(Graph.integral({ x -> top(x) - (bottom?.invoke(x) ?: 0.0) }, from, to)) }

    /** "between f = sin x and g = cos x", or "under f = sin x (down to the x-axis)". */
    fun between(): String = if (lower == null) "under ${label(upper)} (down to the x-axis)" else "between ${label(upper)} and ${label(lower)}"
}

private fun label(p: Plot) = "${p.name} = ${p.fn.text.substringAfter('=').trim()}"

private fun areaFor(plots: List<Plot>, picked: Picked, w: Window): AreaPick? {
    val shown = plots.filter { it.drawable }
    val a = shown.firstOrNull { it.index == picked.curve } ?: return null
    // (1.60) The other curve nearest the tap, not just the first in the list.
    val fax = a.curve!!(picked.x)
    val b = shown.filter { it.index != a.index }
        .map { it to abs(it.curve!!(picked.x) - fax) }
        .filter { it.second.isFinite() }
        .minByOrNull { it.second }?.first
    val fa: (Double) -> Double = a.curve::invoke
    val fb: ((Double) -> Double)? = b?.curve?.let { c -> { x: Double -> c(x) } }
    val found = Graph.areaAround(fa, fb, picked.x, w) ?: return null
    val mid = (found.first + found.second) / 2
    val aOnTop = fb == null || fa(mid) >= fb(mid)
    return if (b == null) AreaPick(a, null, found.first, found.second)
    else if (aOnTop) AreaPick(a, b, found.first, found.second) else AreaPick(b, a, found.first, found.second)
}

@Composable
private fun RoundButton(text: String, spoken: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(P.Elevated).border(1.dp, P.BorderStrong, RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = spoken; role = Role.Button },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = P.Text, lineHeight = 24.sp, fontSize = 20.sp)
    }
}

@Composable
private fun Readout(plots: List<Plot>, pois: List<Poi>, picked: Picked?, tool: GraphTool, view: GraphView, onTool: (GraphTool) -> Unit, onAsk: ((String) -> Unit)?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GraphTool.entries.forEach { t ->
                val on = t == tool
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp))
                        .background(if (on) P.Accent else Color.Transparent)
                        .border(1.dp, if (on) P.Accent else P.BorderStrong, RoundedCornerShape(22.dp))
                        .clickable(role = Role.Button) { onTool(t) }.semantics { role = Role.Tab },
                    contentAlignment = Alignment.Center
                ) { Text(t.label, color = if (on) P.OnAccent else P.Text, fontSize = 13.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        val shape = SlothShapes.Card
        Column(
            Modifier.fillMaxWidth().clip(shape).background(P.Card).border(1.dp, P.Border, shape).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val p = picked?.let { plots.getOrNull(it.curve) }
            when (tool) {
                GraphTool.POINTS -> {
                    val poi = picked?.poi
                    if (poi != null) {
                        val who = if (poi.kind == Poi.Kind.CROSSING) "${plots.getOrNull(poi.a)?.name} and ${plots.getOrNull(poi.b ?: -1)?.name} meet" else "${plots.getOrNull(poi.a)?.name} ${poi.kind.label}"
                        Text(who, color = P.Muted, fontSize = 12.sp)
                        Text("(${MathEngine.format(poi.x)}, ${MathEngine.format(poi.y)})", color = P.Text, lineHeight = 24.sp, fontSize = 17.sp, fontFamily = SlothFonts.Mono)
                    } else if (picked != null && p?.curve != null) {
                        Text("On ${p.name}", color = P.Muted, fontSize = 12.sp)
                        Text("(${MathEngine.format(picked.x)}, ${MathEngine.format(p.curve(picked.x))})", color = P.Text, lineHeight = 24.sp, fontSize = 17.sp, fontFamily = SlothFonts.Mono)
                    } else {
                        val meets = pois.count { it.kind == Poi.Kind.CROSSING }
                        Text(
                            if (pois.isEmpty()) "Grey dots mark roots, highs and lows and where curves meet, when there are some in view."
                            else "${pois.size} points in view${if (meets > 0) ", $meets where curves meet" else ""}. Tap a dot for its numbers, or a curve to trace it.",
                            color = P.Muted, fontSize = 13.sp
                        )
                    }
                }
                GraphTool.SLOPE -> {
                    val s = if (picked != null && p?.curve != null) Graph.slope(p.curve::invoke, picked.x) else null
                    when {
                        s == null -> Text("Tap a curve to see how steep it is there, with the tangent drawn.", color = P.Muted, fontSize = 13.sp)
                        s.isNaN() -> Text("${p!!.name} has no single slope at x = ${MathEngine.format(picked!!.x, 5)}: a corner or a gap.", color = P.Muted, fontSize = 13.sp)
                        else -> {
                            Text("Slope of ${p!!.name} at x = ${MathEngine.format(picked!!.x, 5)}", color = P.Muted, fontSize = 12.sp)
                            Text(MathEngine.format(s), color = P.Text, lineHeight = 24.sp, fontSize = 17.sp, fontFamily = SlothFonts.Mono)
                        }
                    }
                }
                GraphTool.AREA -> {
                    val w = Graph.window(view, 0.75)
                    val found = picked?.let { areaFor(plots, it, w) }
                    if (found == null) {
                        Text("Tap a curve between two places where it meets the next curve (or the x-axis): the area between is shaded.", color = P.Muted, fontSize = 13.sp)
                    } else {
                        // (1.60) Which curves, and exact forms where they show: the tutor misread an
                        // area between two curves as the area under each.
                        Text("Area ${found.between()}", color = P.Muted, fontSize = 12.sp)
                        Text("from x = ${Graph.withForm(found.from, 5)} to ${Graph.withForm(found.to, 5)}", color = P.Muted, fontSize = 12.sp)
                        Text("≈ " + MathEngine.format(found.value), color = P.Text, lineHeight = 24.sp, fontSize = 17.sp, fontFamily = SlothFonts.Mono)
                        Graph.closedForm(found.value)?.let { Text("looks like $it", color = P.Muted, fontSize = 12.sp) }
                    }
                }
                GraphTool.TABLE -> Table(plots, view)
            }
        }
        // (1.59) What's picked, as a question for the maths tutor: written into its chat box, so
        // you see it and send it yourself.
        val ask = if (onAsk != null && picked != null) tutorPrompt(plots, picked, tool, view) else null
        if (ask != null) {
            Box(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp))
                    .border(1.dp, P.Accent, RoundedCornerShape(22.dp))
                    .clickable(role = Role.Button) { onAsk?.invoke(ask) }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) { Text("Ask about this", color = P.Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
        }
    }
}

/** The question "Ask the maths tutor" writes: what's on the graph and the numbers the app found. */
private fun tutorPrompt(plots: List<Plot>, picked: Picked, tool: GraphTool, view: GraphView): String? {
    val p = plots.getOrNull(picked.curve)?.takeIf { it.curve != null } ?: return null
    val curves = plots.filter { it.drawable }.joinToString("; ") { "${it.name} = ${it.fn.text.substringAfter('=').trim()}" }
    fun n(v: Double, d: Int = 6) = MathEngine.format(v, d)
    val found = when (tool) {
        GraphTool.POINTS -> {
            val poi = picked.poi
            if (poi != null) {
                val who = if (poi.kind == Poi.Kind.CROSSING) "${plots.getOrNull(poi.a)?.name} and ${plots.getOrNull(poi.b ?: -1)?.name} meet" else "${plots.getOrNull(poi.a)?.name} ${poi.kind.label}"
                "The app found that $who at (${Graph.withForm(poi.x)}, ${Graph.withForm(poi.y)})."
            } else "At x = ${Graph.withForm(picked.x, 5)}, ${p.name} is ${Graph.withForm(p.curve!!(picked.x))}."
        }
        GraphTool.SLOPE -> {
            val s = Graph.slope(p.curve!!::invoke, picked.x)
            if (s.isNaN()) "The app found no single slope of ${p.name} at x = ${n(picked.x, 5)}."
            else "The app found the slope of ${label(p)} at x = ${Graph.withForm(picked.x, 5)} is ${Graph.withForm(s)}. Help me find the derivative and check it against that."
        }
        GraphTool.AREA -> {
            val area = areaFor(plots, picked, Graph.window(view, 0.75)) ?: return null
            val lower = area.lower
            val integrand = if (lower == null) area.upper.fn.text.substringAfter('=').trim()
                else "(${area.upper.fn.text.substringAfter('=').trim()}) − (${lower.fn.text.substringAfter('=').trim()})"
            // (1.60) Everything the app knows, so a small model doesn't have to guess the set-up.
            "The shaded area is ${area.between()}, from x = ${Graph.withForm(area.from)} to x = ${Graph.withForm(area.to)}" +
                (if (lower == null) ", where the curve meets the x-axis or the edge of the graph. " else ", where they meet. ") +
                "On that range ${area.upper.name} is on top" + (if (lower == null) " of the x-axis" else "") +
                ", so the area is the integral of $integrand from ${Graph.closedForm(area.from) ?: n(area.from)} to ${Graph.closedForm(area.to) ?: n(area.to)}. " +
                "The app's number for it is ${Graph.withForm(area.value)}. Help me set up and work out that integral, and check my answer against the app's."
        }
        GraphTool.TABLE -> return null
    }
    return "I'm graphing $curves. $found Help me understand it: ask me questions as we go."
}

@Composable
private fun Table(plots: List<Plot>, view: GraphView) {
    val shown = plots.filter { it.drawable }
    if (shown.isEmpty()) {
        Text("Nothing drawn yet.", color = P.Muted, fontSize = 13.sp)
        return
    }
    val xs = Graph.tableXs(Graph.window(view, 0.75))
    Row(Modifier.fillMaxWidth()) {
        Text("x", color = P.Muted, fontSize = 12.sp, fontStyle = FontStyle.Italic, fontFamily = SlothFonts.Serif, modifier = Modifier.weight(1f))
        shown.take(3).forEach { Text(it.name, color = P.Muted, fontSize = 12.sp, fontStyle = FontStyle.Italic, fontFamily = SlothFonts.Serif, modifier = Modifier.weight(1f)) }
    }
    xs.forEach { x ->
        Row(Modifier.fillMaxWidth()) {
            Text(MathEngine.format(x, 5), color = P.Faint, fontSize = 13.sp, fontFamily = SlothFonts.Mono, modifier = Modifier.weight(1f))
            shown.take(3).forEach { p ->
                val y = p.curve!!(x)
                Text(if (y.isFinite()) MathEngine.format(y, 5) else "—", color = P.Text, fontSize = 13.sp, fontFamily = SlothFonts.Mono, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Curves(functions: List<GraphFn>, plots: List<Plot>, sliders: List<GraphSlider>, colors: List<Color>, vm: GraphViewModel, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        functions.forEachIndexed { i, fn ->
            val plot = plots.getOrNull(i)
            CurveRow(fn, plot, colors[i % colors.size], i, vm)
        }
        if (functions.size < Graph.MAX_FUNCTIONS) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Field).border(1.dp, P.BorderStrong, SlothShapes.Field)
                    .clickable(role = Role.Button) { vm.add() },
                contentAlignment = Alignment.Center
            ) { Text("+ Add a curve", color = P.Muted, fontSize = 14.sp) }
        }
        sliders.forEach { SliderRow(it, vm) }
        Text("Write y = 2x + 1, f(x) = sin x, or just x² − 1. Another letter (a, b, k) gets a slider. g(x) = f(x) + 1 uses f.", color = P.Faint, fontSize = 12.sp)
    }
}

@Composable
private fun CurveRow(fn: GraphFn, plot: Plot?, color: Color, index: Int, vm: GraphViewModel) {
    // The text is kept here while typing, so the cursor doesn't jump while it's saved.
    var text by remember(fn.id) { mutableStateOf(fn.text) }
    val name = plot?.name?.takeIf { it.isNotEmpty() } ?: "f"
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button) { vm.toggle(fn.id) }
                    .semantics { contentDescription = if (fn.shown) "Hide $name" else "Show $name"; role = Role.Switch },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(width = 24.dp, height = 10.dp)) {
                    drawLine(
                        if (fn.shown) color else color.copy(alpha = 0.3f),
                        Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3 * density,
                        pathEffect = dashFor(index)
                    )
                }
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(300); vm.setText(fn.id, text) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = TextStyle(color = P.Text, fontSize = 17.sp, fontFamily = SlothFonts.Serif),
                placeholder = { Text("e.g. x² − 1", color = P.Faint) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = P.Text, unfocusedTextColor = P.Text,
                    focusedBorderColor = P.Accent, unfocusedBorderColor = P.Control, cursorColor = P.Accent
                )
            )
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button) { vm.remove(fn.id) }
                    .semantics { contentDescription = "Remove $name"; role = Role.Button },
                contentAlignment = Alignment.Center
            ) { Text("✕", color = P.Faint, fontSize = 16.sp) }
        }
        val error = plot?.error?.takeIf { fn.text.isNotBlank() }
        if (error != null) Text(error, color = P.Warning, fontSize = 12.sp, modifier = Modifier.padding(start = 50.dp))
    }
}

@Composable
private fun SliderRow(s: GraphSlider, vm: GraphViewModel) {
    var playing by remember(s.name) { mutableStateOf(false) }
    var value by remember(s.name) { mutableStateOf(s.value) }
    LaunchedEffect(s.value) { if (!playing) value = s.value }
    // Play sweeps the value to and fro; only where it stops is saved.
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var dir = 1.0
        try {
            while (true) {
                delay(40)
                value += dir * (s.max - s.min) / 120
                if (value >= s.max) { value = s.max; dir = -1.0 }
                if (value <= s.min) { value = s.min; dir = 1.0 }
                vm.setSlider(s.name, value, save = false)
            }
        } finally {
            vm.setSlider(s.name, value)
        }
    }
    val shape = SlothShapes.Field
    Row(
        Modifier.fillMaxWidth().clip(shape).background(P.Card).border(1.dp, P.Border, shape).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(s.name, color = P.Lobster, lineHeight = 24.sp, fontSize = 17.sp, fontStyle = FontStyle.Italic, fontFamily = SlothFonts.Serif)
        Text("= " + MathEngine.format(value, 3), color = P.Text, fontSize = 15.sp, fontFamily = SlothFonts.Mono, modifier = Modifier.width(72.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { playing = false; value = (Math.round(it * 10) / 10.0); vm.setSlider(s.name, value, save = false) },
            onValueChangeFinished = { vm.setSlider(s.name, value) },
            valueRange = s.min.toFloat()..s.max.toFloat(),
            modifier = Modifier.weight(1f).semantics { contentDescription = "${s.name}, from ${MathEngine.format(s.min)} to ${MathEngine.format(s.max)}" },
            colors = SliderDefaults.colors(thumbColor = P.Lobster, activeTrackColor = P.Lobster, inactiveTrackColor = P.Border)
        )
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button) { playing = !playing }
                .semantics { contentDescription = if (playing) "Stop ${s.name}" else "Play ${s.name}: sweep it from end to end"; role = Role.Button },
            contentAlignment = Alignment.Center
        ) { Text(if (playing) "❚❚" else "▶", color = P.Text, fontSize = 14.sp) }
    }
}
