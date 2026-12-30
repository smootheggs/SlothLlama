package app.localmind.assistant.ui.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.InkTools
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothField
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.domain.ink.PressureFeel
import app.localmind.assistant.domain.ink.Smoothing
import kotlin.math.roundToInt
import app.localmind.assistant.ui.theme.SlothPalette as P

/** The colour the pen draws now, as shown on this paper. */
internal fun penArgb(ui: NotepadUi): Int = if (ui.argb != 0) ui.argb else InkRules.inkArgb(ui.colour, InkRules.isDark(ui.paperArgb))

/**
 * (2.73) Colour and width: the six colours that suit any paper first (they flip with it), then
 * any colour (a saturation and brightness square, a hue bar, the hex), the last eight used, and
 * the pen's width and see-through. For the eraser: whole strokes or part, and its size.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ColourSheet(ui: NotepadUi, vm: NotepadViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (ui.tool == InkTool.ERASER) {
                Text("Eraser", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
                EraserOptions(ui, vm)
                return@Column
            }
            Text("Colour and width", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            SectionLabel("For any paper")
            Text("These flip to suit the paper: dark ink on light paper, light on dark.", color = P.Muted, style = SlothType.Small)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InkColour.entries.forEach { c ->
                    ColourDot(Color(InkRules.inkArgb(c, InkRules.isDark(ui.paperArgb))), "${c.label} ink", ui.argb == 0 && ui.colour == c) { vm.setColour(c) }
                }
            }
            SectionLabel("Any colour")
            AnyColour(ui, vm)
            // (2.76) The eyedropper: the sheet closes, and the next tap on the page picks its colour.
            SlothButton("⌖ Pick from the page") { vm.startPicking(); onDismiss() }
            if (ui.recent.isNotEmpty()) {
                SectionLabel("Recent")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ui.recent.forEach { argb -> ColourDot(Color(argb), InkTools.hex(argb), ui.argb == argb) { vm.setCustomColour(argb) } }
                }
            }
            SectionLabel("Width")
            LabelledSlider(
                "Width of the ${ui.tool.label.lowercase()}", ui.width, InkTools.MIN_WIDTH..InkTools.MAX_WIDTH,
                "×" + "%.1f".format(ui.width), vm::setWidth
            )
            SectionLabel("See-through")
            LabelledSlider("Opacity of the ${ui.tool.label.lowercase()}", ui.opacity, 0.1f..1f, "${(ui.opacity * 100).roundToInt()}%", vm::setPenOpacity)
            // (2.76) How the pen's pressure feels, for every tool; a finger has none.
            SectionLabel("Pressure")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PressureFeel.entries.forEach { f -> SlothChip(f.label, on = ui.pressure == f) { vm.setPressure(f) } }
            }
            Text(
                when (ui.pressure) {
                    PressureFeel.LIGHT -> "A light hand gives a full line."
                    PressureFeel.NORMAL -> "As the pen reports it."
                    PressureFeel.FIRM -> "Press firmer for a thicker line."
                } + " For a pen; a finger has no pressure.",
                color = P.Muted, style = SlothType.Small
            )
            // (2.89) Procreate's StreamLine: how much a line is steadied as you draw it.
            SectionLabel("Smoothing")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Smoothing.entries.forEach { m -> SlothChip(m.label, on = ui.smoothing == m) { vm.setSmoothing(m) } }
            }
            Text(
                when (ui.smoothing) {
                    Smoothing.OFF -> "Every wobble, as you drew it."
                    Smoothing.LIGHT -> "Takes out the shake, keeps your hand."
                    Smoothing.STEADY -> "Smooth curves, for lettering and neat lines."
                    Smoothing.STRONG -> "Very smooth: for slow, careful lines."
                } + " Quick strokes are hardly touched, and a line ends where you lift.",
                color = P.Muted, style = SlothType.Small
            )
            Preview(ui)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EraserOptions(ui: NotepadUi, vm: NotepadViewModel) {
    Text(
        if (ui.eraseMode == InkTools.EraseMode.WHOLE) "Takes away each stroke it touches." else "Rubs out only what it passes over, cutting a stroke in two.",
        color = P.Muted, style = SlothType.Small
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InkTools.EraseMode.entries.forEach { m -> SlothChip(m.label, on = ui.eraseMode == m) { vm.setEraseMode(m) } }
    }
    SectionLabel("Size")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InkTools.EraserSize.entries.forEach { z -> SlothChip(z.label, on = ui.eraserSize == z, spoken = "Eraser size ${z.label}") { vm.setEraserSize(z) } }
    }
}

/** A round colour to tap. */
@Composable
internal fun ColourDot(colour: Color, spoken: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { selected = on; contentDescription = spoken },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).border(if (on) 3.dp else 1.dp, if (on) P.Accent else P.Border, CircleShape)
                .padding(if (on) 5.dp else 0.dp).clip(CircleShape).background(colour)
        )
    }
}

/** Saturation and brightness in a square, hue in a bar, and the hex. Dragging shows the colour; letting go keeps it in Recent. */
@Composable
private fun AnyColour(ui: NotepadUi, vm: NotepadViewModel) {
    val start = remember { InkTools.toHsv(penArgb(ui)) }
    var hue by remember { mutableFloatStateOf(start.first) }
    var sat by remember { mutableFloatStateOf(start.second) }
    var value by remember { mutableFloatStateOf(start.third) }
    var hex by remember { mutableStateOf(InkTools.hex(penArgb(ui))) }
    fun show(keep: Boolean) {
        val argb = InkTools.hsv(hue, sat, value)
        hex = InkTools.hex(argb)
        vm.setCustomColour(argb, keep)
    }
    val pure = Color.hsv(hue, 1f, 1f)
    Box(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1.6f).clip(SlothShapes.Field)
            .background(Brush.horizontalGradient(listOf(Color.White, pure)))
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            .semantics { contentDescription = "Saturation and brightness: ${(sat * 100).roundToInt()}% and ${(value * 100).roundToInt()}%" }
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    sat = (o.x / size.width).coerceIn(0f, 1f)
                    value = 1f - (o.y / size.height).coerceIn(0f, 1f)
                    show(keep = true)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(onDragEnd = { show(keep = true) }) { change, _ ->
                    sat = (change.position.x / size.width).coerceIn(0f, 1f)
                    value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                    show(keep = false)
                }
            }
    ) {
        Canvas(Modifier.matchParentSize()) {
            val at = Offset(sat * size.width, (1f - value) * size.height)
            drawCircle(Color.Black, radius = 11.dp.toPx(), center = at, style = Stroke(width = 3.dp.toPx()))
            drawCircle(Color.White, radius = 9.dp.toPx(), center = at, style = Stroke(width = 2.dp.toPx()))
        }
    }
    val hues = remember { (0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) } }
    Box(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().height(36.dp).clip(SlothShapes.Round).background(Brush.horizontalGradient(hues))
            .semantics { contentDescription = "Hue: ${hue.roundToInt()} degrees" }
            .pointerInput(Unit) {
                detectTapGestures { o -> hue = (o.x / size.width).coerceIn(0f, 1f) * 359.9f; show(keep = true) }
            }
            .pointerInput(Unit) {
                detectDragGestures(onDragEnd = { show(keep = true) }) { change, _ ->
                    hue = (change.position.x / size.width).coerceIn(0f, 1f) * 359.9f
                    show(keep = false)
                }
            }
    ) {
        Canvas(Modifier.matchParentSize()) {
            val x = hue / 360f * size.width
            drawCircle(Color.White, radius = size.height / 2 - 2.dp.toPx(), center = Offset(x, size.height / 2), style = Stroke(width = 3.dp.toPx()))
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color(penArgb(ui))).border(1.dp, P.Border, CircleShape))
        SlothField(
            value = hex,
            onChange = { t ->
                hex = t
                InkTools.parseHex(t)?.let { argb ->
                    val (h, s, v) = InkTools.toHsv(argb)
                    hue = h; sat = s; value = v
                    vm.setCustomColour(argb, true)
                }
            },
            label = "Hex",
            max = 7,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
            modifier = Modifier.widthIn(max = 200.dp)
        )
    }
}

@Composable
private fun LabelledSlider(spoken: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = P.Accent, activeTrackColor = P.Accent),
            modifier = Modifier.weight(1f).semantics { contentDescription = spoken }
        )
        Text(shown, color = P.Text, style = SlothType.Small, modifier = Modifier.padding(start = 10.dp).widthIn(min = 44.dp))
    }
}

/** A short line as the pen will draw it: colour, width and see-through. */
@Composable
private fun Preview(ui: NotepadUi) {
    val colour = Color(penArgb(ui)).copy(alpha = ui.opacity)
    val paper = Color(ui.paperArgb)
    Box(Modifier.fillMaxWidth().height(56.dp).clip(SlothShapes.Field).background(paper).border(1.dp, P.Border, SlothShapes.Field)) {
        Canvas(Modifier.matchParentSize()) {
            val w = (InkTools.width(ui.tool, ui.width) * 1.2f).dp.toPx().coerceIn(1f, size.height * 0.8f)
            drawLine(colour, Offset(size.width * 0.08f, size.height * 0.65f), Offset(size.width * 0.92f, size.height * 0.35f), strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}
