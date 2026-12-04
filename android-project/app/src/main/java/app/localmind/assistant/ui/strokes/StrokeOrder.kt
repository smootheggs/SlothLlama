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

/**
 * (1.93) How [text]'s characters are written: pick one, and its strokes are drawn in order on a
 * practice grid, each one following the brush's line. Replay draws it again.
 */
@Composable
fun StrokeOrder(text: String, modifier: Modifier = Modifier, size: Dp = 200.dp) {
    val context = LocalContext.current
    val data = remember { StrokeData.get(context) }
    val chars = remember(text) {
        text.codePoints().toArray().map { String(Character.toChars(it)) }.filter(Strokes::isHan).distinct().take(8)
    }
    if (chars.isEmpty()) return
    if (!data.isAvailable) {
        Text("Stroke order isn't in this build: it comes with the next one made by CI.", style = SlothType.Small, color = P.Faint, modifier = modifier)
        return
    }
    var chosen by remember(text) { mutableStateOf(chars.first()) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (chars.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            chars.forEach { c -> SlothChip(c, on = c == chosen, textStyle = SlothType.Heading) { chosen = c } }
        }
        StrokeCanvas(chosen, data, size)
    }
}

@Composable
private fun StrokeCanvas(char: String, data: StrokeData, size: Dp) {
    var strokes by remember(char) { mutableStateOf<CharStrokes?>(null) }
    var missing by remember(char) { mutableStateOf(false) }
    var replay by remember(char) { mutableIntStateOf(0) }
    val progress = remember(char) { Animatable(0f) }
    LaunchedEffect(char) {
        strokes = data.of(char)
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
                // The practice grid: a cross and both diagonals, dashed.
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                val w = this.size.width
                val h = this.size.height
                drawLine(grid, Offset(w / 2, 0f), Offset(w / 2, h), 1f, pathEffect = dash)
                drawLine(grid, Offset(0f, h / 2), Offset(w, h / 2), 1f, pathEffect = dash)
                drawLine(grid, Offset(0f, 0f), Offset(w, h), 1f, pathEffect = dash)
                drawLine(grid, Offset(w, 0f), Offset(0f, h), 1f, pathEffect = dash)
                if (s == null) return@Canvas
                fun at(x: Float, y: Float) = Offset(x * scale, (Strokes.TOP - y) * scale)
                val p = progress.value
                s.outlines.forEachIndexed { i, outline ->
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
            Text("Stroke data: Make Me a Hanzi, from Arphic's fonts (Arphic Public License)", style = SlothType.Small, color = P.Faint)
        }
    }
}
