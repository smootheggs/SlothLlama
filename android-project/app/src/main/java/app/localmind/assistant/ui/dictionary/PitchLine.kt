package app.localmind.assistant.ui.dictionary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.japanese.Pitch
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (2.66) A word's pitch accent drawn the way textbooks draw it: a dot per mora, high or low, joined
 * by a line, and a hollow dot for the particle after it (が), so 箸 (1), 橋 (2) and 端 (0) look
 * different. Under it, the name and number ("Odaka · 2"). TalkBack reads it as words: "Pitch:
 * odaka, 2. は low, し high, the particle low."
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PitchLines(reading: String, accents: String, small: Boolean = false, modifier: Modifier = Modifier) {
    val patterns = Pitch.patterns(reading, accents)
    if (patterns.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        patterns.forEach { PitchLine(it, small) }
    }
}

@Composable
private fun PitchLine(p: Pitch.Pattern, small: Boolean) {
    val cell: Dp = if (small) 26.dp else 34.dp
    val count = p.morae.size + 1
    val line = P.Accent
    val spoken = "Pitch: ${p.name}, ${p.drop}" + (p.pos?.let { " as a $it" } ?: "") + ". " +
        p.morae.indices.joinToString(", ") { i -> p.morae[i] + if (p.high[i]) " high" else " low" } +
        ", the particle " + if (p.particleHigh) "high." else "low."
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Canvas(Modifier.width(cell * count).height(if (small) 26.dp else 34.dp)) {
            val step = size.width / count
            val r = (if (small) 3.5.dp else 4.5.dp).toPx()
            val hi = r + 2.dp.toPx()
            val lo = size.height - r - 2.dp.toPx()
            fun at(i: Int, high: Boolean) = Offset(step * i + step / 2, if (high) hi else lo)
            val points = p.morae.indices.map { at(it, p.high[it]) } + at(p.morae.size, p.particleHigh)
            for (i in 1 until points.size) drawLine(line, points[i - 1], points[i], 2.dp.toPx())
            points.dropLast(1).forEach { drawCircle(line, r, it) }
            drawCircle(line, r, points.last(), style = Stroke(2.dp.toPx()))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            p.morae.forEach { m -> Text(m, color = P.Text, style = if (small) SlothType.Small else SlothType.Body, textAlign = TextAlign.Center, modifier = Modifier.width(cell)) }
            Text("(が)", color = P.Faint, style = SlothType.Small, textAlign = TextAlign.Center, modifier = Modifier.width(cell))
        }
        Text(
            listOfNotNull(p.pos?.replaceFirstChar { it.uppercase() }, p.name.replaceFirstChar { it.uppercase() } + " · ${p.drop}").joinToString(" · "),
            color = P.Faint, style = SlothType.Small
        )
    }
}
