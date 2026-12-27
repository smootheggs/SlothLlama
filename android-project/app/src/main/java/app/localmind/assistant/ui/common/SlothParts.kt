package app.localmind.assistant.ui.common

import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.composed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType

/*
 * (1.70) The app's shared parts. Each has a 44 dp touch target built in, grows with the
 * system's font size instead of clipping, takes its colours from the theme (Control for the
 * outline of anything you can tap, hairline Border for card edges) and its text from SlothType.
 * Screens move over to these as they're touched; new screens use only these.
 */

/** A card: the surface, a hairline edge, 16 dp corners. */
@Composable
fun SlothCard(
    modifier: Modifier = Modifier,
    borderColor: Color = P.Border,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SlothShapes.Card)
            .background(P.Card)
            .border(1.dp, borderColor, SlothShapes.Card)
            .then(modifier)
            .padding(14.dp)
    ) {
        content()
    }
}

/** A card whose parts are spaced evenly, for stacks of rows and results. */
@Composable
fun SlothPanel(modifier: Modifier = Modifier, gap: Dp = 10.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(gap), content = content
    )
}

/** The small capitals over a section ("DOES IT WANDER?"), read as a heading by TalkBack. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = P.Muted) =
    // (2.4) Plain words in quiet grey ("Today"), as in SlothLobster, not spaced capitals.
    Text(text, color = color, style = SlothType.Section, modifier = modifier.semantics { heading() })

/** A choice: the chosen one in moss (a soft fill and outline), the rest outlined in Control. */
@Composable
fun SlothChip(
    text: String,
    on: Boolean = false,
    modifier: Modifier = Modifier,
    removable: Boolean = false,
    textStyle: TextStyle = SlothType.Small,
    spoken: String? = null,
    onClick: () -> Unit
) {
    Box(
        modifier.heightIn(min = 44.dp).clip(SlothShapes.Round).clickable(role = Role.Button, onClick = onClick)
            .semantics { role = Role.Button; selected = on; spoken?.let { contentDescription = it } },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.heightIn(min = 36.dp).clip(SlothShapes.Round).background(if (on) P.AccentSoft else Color.Transparent)
                .border(1.dp, if (on) P.Accent else P.Control, SlothShapes.Round).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text, color = if (on) P.Accent else P.Muted, style = textStyle, maxLines = 1)
            if (removable) Text("  ×", color = P.Faint, style = textStyle)
        }
    }
}

/** A button: [primary] is the one main action (moss), the rest are outlined. */
@Composable
fun SlothButton(text: String, primary: Boolean = false, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 44.dp).clip(SlothShapes.Round).background(if (primary && enabled) P.Accent else Color.Transparent)
            .then(if (primary) Modifier else Modifier.border(1.dp, P.Control, SlothShapes.Round))
            .clickable(role = Role.Button, enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, maxLines = 1,
            color = when { !enabled -> P.Faint; primary -> P.OnAccent; else -> P.Text },
            style = SlothType.Body.copy(fontSize = 14.sp, fontWeight = if (primary) FontWeight.Medium else FontWeight.Normal)
        )
    }
}

/** A quiet text action in moss, for a second row of actions. */
@Composable
fun SlothLink(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        // (2.85) At least 48 wide too: a short word ("Edit") was a 36 dp target.
        modifier.heightIn(min = 44.dp).widthIn(min = 48.dp).clip(SlothShapes.Row).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = P.Accent, style = SlothType.Small) }
}

/** A text field: Control outline, moss when focused, an optional [hint] under it. */
@Composable
fun SlothField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    hint: String? = null,
    textStyle: TextStyle = SlothType.Body,
    lines: Int = 1,
    max: Int = 600,
    keyboard: KeyboardOptions = KeyboardOptions.Default
) {
    Column(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it.take(max)) },
            label = { Text(label, style = SlothType.Small) },
            placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder, color = P.Faint, style = textStyle) }) else null,
            singleLine = lines == 1, minLines = lines, maxLines = if (lines == 1) 1 else lines + 4,
            textStyle = textStyle.copy(color = P.Text),
            shape = SlothShapes.Field,
            keyboardOptions = keyboard,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = P.Accent, unfocusedBorderColor = P.Control, focusedLabelColor = P.Accent,
                unfocusedLabelColor = P.Muted, cursorColor = P.Accent
            ),
            modifier = Modifier.fillMaxWidth()
        )
        if (hint != null) Text(hint, color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 4.dp))
    }
}

/** − n + with round 44 dp buttons and the value's [name] above, in serif italic when it's a term. */
@Composable
fun Stepper(name: String, value: Int, min: Int, max: Int, term: Boolean = true, onChange: (Int) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(name, color = P.Faint, style = if (term) SlothType.Term.copy(fontSize = 13.sp) else SlothType.Small)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StepButton("−", "Fewer $name", value > min) { onChange(value - 1) }
            Text("$value", color = P.Text, style = SlothType.Data.copy(fontSize = 18.sp), modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
            StepButton("+", "More $name", value < max) { onChange(value + 1) }
        }
    }
}

@Composable
private fun StepButton(text: String, spoken: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).border(1.dp, if (enabled) P.Control else P.Border, CircleShape)
            .clickable(role = Role.Button, enabled = enabled, onClick = onClick).semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (enabled) P.Text else P.Faint, lineHeight = 24.sp, fontSize = 18.sp) }
}

/**
 * The section switch: a track with the chosen one lifted and outlined in moss. [compact] sits in
 * a top bar. A second level of choices under it uses [Underlines], so the two never look alike.
 */
@Composable
fun Segments(items: List<String>, chosen: Int, modifier: Modifier = Modifier, compact: Boolean = false, onPick: (Int) -> Unit) {
    Row(
        modifier.then(if (compact) Modifier.padding(end = 4.dp) else Modifier.fillMaxWidth())
            .clip(SlothShapes.Round).background(if (compact) P.Canvas else P.Card).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEachIndexed { i, t ->
            val on = i == chosen
            Box(
                (if (compact) Modifier else Modifier.weight(1f)).heightIn(min = 44.dp).clip(SlothShapes.Round)
                    .clickable(role = Role.Button) { onPick(i) }.semantics { role = Role.Tab; selected = on },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.heightIn(min = if (compact) 36.dp else 40.dp).then(if (compact) Modifier else Modifier.fillMaxWidth())
                        .clip(SlothShapes.Round)
                        .background(if (on) P.AccentSoft else Color.Transparent)
                        .then(if (on) Modifier.border(1.dp, P.Accent, SlothShapes.Round) else Modifier).padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(t, color = if (on) P.Accent else P.Muted, style = SlothType.Small.copy(fontSize = if (compact) 13.sp else 14.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                }
            }
        }
    }
}

/** A second level of choices under [Segments]: plain words, the chosen one underlined in moss. */
@Composable
fun Underlines(items: List<String>, chosen: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    Column(modifier.fillMaxWidth()) {
        // (1.72) Scrolls sideways instead of wrapping when the names don't fit a phone.
        val scroll = rememberScrollState()
        Row(Modifier.fillMaxWidth().fadeEdges(scroll).horizontalScroll(scroll).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            items.forEachIndexed { i, t ->
                val on = i == chosen
                Column(
                    Modifier.width(IntrinsicSize.Max).heightIn(min = 44.dp).clickable(role = Role.Button) { onPick(i) }.semantics { role = Role.Tab; selected = on },
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        t, color = if (on) P.Text else P.Muted, maxLines = 1, softWrap = false,
                        style = SlothType.Small.copy(fontSize = 14.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal),
                        modifier = Modifier.padding(top = 12.dp, bottom = 10.dp)
                    )
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (on) P.Accent else Color.Transparent))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.Border))
    }
}

/**
 * (1.72) A screen's own tabs (SlothDesk, SlothBooks): plain words with a short moss underline,
 * quieter than any button. One line each, always; when the names don't fit (a phone, a large
 * system font) the row scrolls sideways instead of breaking a word over two lines.
 */
@Composable
fun SlothTabs(items: List<String>, chosen: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val scroll = rememberScrollState()
    Row(
        modifier.fillMaxWidth().fadeEdges(scroll).horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        items.forEachIndexed { i, t ->
            val on = i == chosen
            Column(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(SlothShapes.Row)
                    .clickable(role = Role.Button) { onPick(i) }
                    .semantics { role = Role.Tab; selected = on },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    t, color = if (on) P.Text else P.Muted, maxLines = 1, softWrap = false,
                    style = SlothType.Body.copy(fontWeight = if (on) FontWeight.Medium else FontWeight.Normal),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Box(Modifier.width(28.dp).height(2.dp).clip(CircleShape).background(if (on) P.Accent else Color.Transparent))
            }
        }
    }
}

/**
 * (2.85) A row of chips that slides sideways, faded at an edge where there's more ([fadeEdges]),
 * so a chip is never cut off hard by the margin. For rows of choices, not code (a faded edge could
 * hide a character).
 */
fun Modifier.slidingRow(): Modifier = composed {
    val state = androidx.compose.foundation.rememberScrollState()
    this.fadeEdges(state).horizontalScroll(state)
}

/**
 * (1.72.1) Fades a sideways-scrolling row's edge where there's more to see, so it reads as a row
 * to swipe rather than an item cut off by the margin. Put it before `horizontalScroll`, so it
 * fades the visible part; an edge with nothing beyond it stays sharp.
 */
fun Modifier.fadeEdges(state: ScrollState, width: Dp = 28.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = width.toPx().coerceAtMost(size.width / 3)
        if (state.value < state.maxValue) drawRect(
            Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = size.width - w, endX = size.width),
            topLeft = Offset(size.width - w, 0f), size = Size(w, size.height), blendMode = BlendMode.DstOut
        )
        if (state.value > 0) drawRect(
            Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = 0f, endX = w),
            size = Size(w, size.height), blendMode = BlendMode.DstOut
        )
    }
