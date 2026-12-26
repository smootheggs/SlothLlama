package app.localmind.assistant.ui.strokes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.localmind.assistant.data.strokes.StrokeData
import app.localmind.assistant.domain.strokes.CharStrokes
import app.localmind.assistant.domain.strokes.Seg
import app.localmind.assistant.domain.strokes.Strokes
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlinx.coroutines.delay
import app.localmind.assistant.ui.theme.SlothPalette as P

/** A stroke's outline as a path, through [at] (the data's coordinates to the canvas's). */
private fun outlinePath(outline: List<Seg>, at: (Float, Float) -> Offset): Path {
    val path = Path()
    outline.forEach { seg ->
        when (seg) {
            is Seg.Move -> at(seg.x, seg.y).let { path.moveTo(it.x, it.y) }
            is Seg.Line -> at(seg.x, seg.y).let { path.lineTo(it.x, it.y) }
            is Seg.Quad -> {
                val c = at(seg.x1, seg.y1)
                val e = at(seg.x, seg.y)
                path.quadraticBezierTo(c.x, c.y, e.x, e.y)
            }
            is Seg.Cubic -> {
                val c1 = at(seg.x1, seg.y1)
                val c2 = at(seg.x2, seg.y2)
                val e = at(seg.x, seg.y)
                path.cubicTo(c1.x, c1.y, c2.x, c2.y, e.x, e.y)
            }
            Seg.Close -> path.close()
        }
    }
    return path
}

/** The practice grid: a cross and both diagonals, dashed. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.practiceGrid(color: androidx.compose.ui.graphics.Color) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
    val w = size.width
    val h = size.height
    drawLine(color, Offset(w / 2, 0f), Offset(w / 2, h), 1f, pathEffect = dash)
    drawLine(color, Offset(0f, h / 2), Offset(w, h / 2), 1f, pathEffect = dash)
    drawLine(color, Offset(0f, 0f), Offset(w, h), 1f, pathEffect = dash)
    drawLine(color, Offset(w, 0f), Offset(0f, h), 1f, pathEffect = dash)
}

/**
 * (1.93) How [text]'s characters are written: pick one, and its strokes are drawn in order on a
 * practice grid, each one following the brush's line. Replay draws it again.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun StrokeOrder(text: String, modifier: Modifier = Modifier, size: Dp = 200.dp, japanese: Boolean = false) {
    val context = LocalContext.current
    val data = remember { StrokeData.get(context) }
    val chars = remember(text) {
        // (2.62) In Japanese, kana too, and kanji in their Japanese form.
        text.codePoints().toArray().map { String(Character.toChars(it)) }
            .filter { Strokes.isHan(it) || (japanese && Strokes.isKana(it)) }.distinct().take(8)
    }
    if (chars.isEmpty()) return
    if (!data.isAvailable && !(japanese && data.hasJapanese)) {
        Text("Stroke order isn't in this build: it comes with the next one made by CI.", style = SlothType.Small, color = P.Faint, modifier = modifier)
        return
    }
    var chosen by remember(text) { mutableStateOf(chars.first()) }
    var writing by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (chars.size > 1) chars.forEach { c -> SlothChip(c, on = c == chosen, textStyle = SlothType.Heading) { chosen = c } }
            // (1.94) Watch it written, or write it yourself.
            SlothChip("Watch", on = !writing) { writing = false }
            SlothChip("Write", on = writing) { writing = true }
        }
        if (writing) WriteCanvas(chosen, data, size, japanese) else StrokeCanvas(chosen, data, size, japanese)
    }
}

@Composable
private fun StrokeCanvas(char: String, data: StrokeData, size: Dp, japanese: Boolean) {
    var strokes by remember(char) { mutableStateOf<CharStrokes?>(null) }
    var missing by remember(char) { mutableStateOf(false) }
    var replay by remember(char) { mutableIntStateOf(0) }
    val progress = remember(char) { Animatable(0f) }
    LaunchedEffect(char) {
        strokes = data.of(char, japanese)
        missing = strokes == null
    }
    LaunchedEffect(strokes, replay) {
        val s = strokes ?: return@LaunchedEffect
        progress.snapTo(0f)
        delay(250)
        s.medians.forEachIndexed { i, m ->
            val ms = (250 + Strokes.length(m) * 0.6f).toInt().coerceIn(250, 1_100)
            progress.animateTo(i + 1f, tween(ms, easing = LinearEasing))
            delay(120)
        }
    }
    if (missing) {
        Text("No stroke order for $char yet.", style = SlothType.Small, color = P.Faint)
        return
    }
    val ink = P.Text
    val faint = P.Control
    val accent = P.Accent
    val grid = P.Border
    val s = strokes
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(size).clip(SlothShapes.Field).background(P.Card)) {
            Canvas(Modifier.size(size).semantics { contentDescription = s?.let { "How to write $char: ${it.count} strokes" } ?: "Loading $char" }) {
                val scale = this.size.minDimension / Strokes.SIZE
                practiceGrid(grid)
                if (s == null) return@Canvas
                fun at(x: Float, y: Float) = Offset(x * scale, (Strokes.TOP - y) * scale)
                val p = progress.value
                s.outlines.forEachIndexed { i, outline ->
                    val path = outlinePath(outline, ::at)
                    val done = p >= i + 1
                    val current = !done && p > i
                    drawPath(path, if (done) ink else faint)
                    if (current) {
                        // The brush so far: the median up to this stroke's share of the progress, clipped to the stroke.
                        val median = s.medians[i]
                        val goal = Strokes.length(median) * (p - i)
                        val brush = Path()
                        var walked = 0f
                        median.firstOrNull()?.let { (x, y) -> at(x.toFloat(), y.toFloat()).let { brush.moveTo(it.x, it.y) } }
                        for ((a, b) in median.zipWithNext()) {
                            val dx = (b.first - a.first).toFloat()
                            val dy = (b.second - a.second).toFloat()
                            val len = kotlin.math.sqrt(dx * dx + dy * dy)
                            if (walked + len >= goal) {
                                val t = if (len > 0f) (goal - walked) / len else 0f
                                at(a.first + dx * t, a.second + dy * t).let { brush.lineTo(it.x, it.y) }
                                break
                            }
                            at(b.first.toFloat(), b.second.toFloat()).let { brush.lineTo(it.x, it.y) }
                            walked += len
                        }
                        clipPath(path) {
                            drawPath(brush, accent, style = Stroke(width = 180f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (s != null) {
                val shown = progress.value.toInt().coerceIn(0, s.count)
                Text("$char · ${s.count} strokes", style = SlothType.Heading, color = P.Text)
                Text(if (shown < s.count) "Stroke ${shown + 1} of ${s.count}" else "Done", style = SlothType.Small, color = P.Muted)
                SlothLink("Replay") { replay++ }
            }
            Text(
                if (Strokes.isKana(char)) "Stroke data: KanjiVG (CC BY-SA 3.0)"
                else if (japanese) "Stroke data: KanjiVG (CC BY-SA 3.0), or Make Me a Hanzi where it has no Japanese form"
                else "Stroke data: Make Me a Hanzi, from Arphic's fonts (Arphic Public License)",
                style = SlothType.Small, color = P.Faint
            )
        }
    }
}

/**
 * (1.94) Write it yourself: draw each stroke in order with a finger. A stroke in the right place,
 * the right way round, joins the character in ink; a miss shows where that stroke goes. The
 * check is forgiving on purpose ([Strokes.matches]): it's about order and direction.
 */
@Composable
private fun WriteCanvas(char: String, data: StrokeData, size: Dp, japanese: Boolean) {
    var strokes by remember(char) { mutableStateOf<CharStrokes?>(null) }
    var next by remember(char) { mutableIntStateOf(0) }
    var misses by remember(char) { mutableIntStateOf(0) }
    var hint by remember(char) { mutableStateOf(false) }
    val drawn = remember(char) { androidx.compose.runtime.mutableStateListOf<Offset>() }
    LaunchedEffect(char) { strokes = data.of(char, japanese) }
    LaunchedEffect(hint) {
        if (hint) {
            delay(1_200)
            hint = false
        }
    }
    val s = strokes ?: return
    val ink = P.Text
    val faint = P.Control
    val accent = P.Accent
    val grid = P.Border
    val density = androidx.compose.ui.platform.LocalDensity.current
    val px = with(density) { size.toPx() }
    val scale = px / Strokes.SIZE
    fun toData(o: Offset) = (o.x / scale) to (Strokes.TOP - o.y / scale)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(size).clip(SlothShapes.Field).background(P.Card)) {
            Canvas(
                Modifier.size(size)
                    .semantics { contentDescription = "Write $char here: stroke ${minOf(next + 1, s.count)} of ${s.count}" }
                    .pointerInput(char) {
                        detectDragGestures(
                            onDragStart = { o -> drawn.clear(); drawn.add(o) },
                            onDrag = { change, _ -> drawn.add(change.position) },
                            onDragEnd = {
                                val i = next
                                if (i < s.count) {
                                    if (Strokes.matches(drawn.map(::toData), s.medians[i])) next = i + 1
                                    else {
                                        misses++
                                        hint = true
                                    }
                                }
                                drawn.clear()
                            },
                            onDragCancel = { drawn.clear() }
                        )
                    }
            ) {
                practiceGrid(grid)
                fun at(x: Float, y: Float) = Offset(x * scale, (Strokes.TOP - y) * scale)
                s.outlines.forEachIndexed { i, outline ->
                    val path = outlinePath(outline, ::at)
                    when {
                        i < next -> drawPath(path, ink)
                        i == next && hint -> drawPath(path, accent.copy(alpha = 0.45f))
                        else -> drawPath(path, faint.copy(alpha = 0.35f))
                    }
                }
                if (drawn.size > 1) {
                    val line = Path().apply {
                        moveTo(drawn[0].x, drawn[0].y)
                        drawn.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(line, accent, style = Stroke(width = 90f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (next >= s.count) {
                Text("Written!", style = SlothType.Heading, color = P.Accent)
                Text(if (misses == 0) "Every stroke in order" else "$misses ${if (misses == 1) "stroke" else "strokes"} to look at again", style = SlothType.Small, color = P.Muted)
            } else {
                Text("Stroke ${next + 1} of ${s.count}", style = SlothType.Heading, color = P.Text)
                Text(if (hint) "That one goes here" else "Draw it with your finger", style = SlothType.Small, color = P.Muted)
                SlothLink("Show me") { hint = true }
            }
            SlothLink("Start again") {
                next = 0
                misses = 0
            }
        }
    }
}
