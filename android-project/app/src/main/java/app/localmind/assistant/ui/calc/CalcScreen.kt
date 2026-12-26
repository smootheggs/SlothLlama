package app.localmind.assistant.ui.calc

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.calc.CalcEntry
import app.localmind.assistant.domain.calc.CalcLine
import app.localmind.assistant.domain.calc.CalcMode
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.home.WIDE
import app.localmind.assistant.ui.theme.SlothFonts
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.56) The calculator: Simple (big keys, % and ±, the answer as you type) and Scientific
 * (functions, powers, degrees or radians, exact fractions), with the history beside the keys on a
 * wide screen and above them on a phone; and (1.57) Graphing. Each device opens in the mode it last
 * used: the phone in Simple, a tablet in Graphing, the first time. A keyboard types into it too.
 */
@Composable
fun CalcScreen(
    viewModel: CalcViewModel,
    graphViewModel: GraphViewModel,
    onBack: () -> Unit,
    onAskTutor: ((String) -> Unit)? = null,
    onEconometrics: (() -> Unit)? = null,
    /** (1.62) Back from econometrics: open on the tools it was reached from. */
    toolsAtStart: Boolean = false
) {
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val entry by viewModel.entry.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val inverse by viewModel.inverse.collectAsStateWithLifecycle()
    val asDecimal by viewModel.asDecimal.collectAsStateWithLifecycle()

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // In Graphing the keyboard types into the curves' boxes, not the keypad.
    var keypadKeys by remember { mutableStateOf(true) }
    val keys = Modifier.focusRequester(focus).focusable().onPreviewKeyEvent { e ->
        if (!keypadKeys || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        // By the character typed, not the key: on most keyboards + is Shift and the = key.
        val c = e.utf16CodePoint.takeIf { it > 0 }?.toChar()
        when {
            e.key == Key.Enter || e.key == Key.NumPadEnter || c == '=' -> { viewModel.press("="); true }
            e.key == Key.Backspace -> { viewModel.press("⌫"); true }
            e.key == Key.Escape || e.key == Key.Delete -> { viewModel.press("C"); true }
            c != null -> viewModel.typed(c)
            else -> false
        }
    }

    // (1.58) The tools page, over whichever mode is open.
    var toolsOpen by rememberSaveable { mutableStateOf(toolsAtStart) }
    androidx.activity.compose.BackHandler(enabled = toolsOpen) { toolsOpen = false }

    BoxWithConstraints(keys.fillMaxSize().background(P.Canvas)) {
        val wide = maxWidth >= WIDE
        val phone = maxWidth < 600.dp
        val mode = saved.mode ?: if (phone) CalcMode.SIMPLE else CalcMode.GRAPHING
        SideEffect { keypadKeys = mode != CalcMode.GRAPHING && !toolsOpen }
        // (1.60) A phone on its side: too short for the keys under the display (Scientific needed about
        // 530 dp of the S25+'s 360), so the display sits beside four wide rows of keys.
        val short = maxHeight < SHORT
        val rows = when {
            short && mode == CalcMode.SIMPLE -> SIMPLE_WIDE
            short -> SCIENTIFIC_WIDE
            mode == CalcMode.SIMPLE -> SIMPLE
            else -> SCIENTIFIC
        }
        // The keys take what's left after the bar, the switch and the display, within reach sizes.
        val chrome = when {
            short -> 150.dp
            wide -> 250.dp
            else -> 330.dp
        }
        val gap = if (short) 6.dp else 8.dp
        val most = if (mode == CalcMode.SIMPLE) 76.dp else 58.dp
        val keyHeight = ((maxHeight - chrome) / rows.size - gap).coerceIn(if (short) 40.dp else 44.dp, most)
        val last = saved.history.lastOrNull()

        Column(Modifier.fillMaxSize()) {
            SlothTopBar(
                title = if (toolsOpen) "Tools" else "Calculator",
                subtitle = if (toolsOpen) "Solve, statistics, probability, finance, units, econometrics" else "On this device" + if (mode != CalcMode.SIMPLE) " · ${if (saved.degrees) "degrees" else "radians"}" else "",
                onBack = { if (toolsOpen) toolsOpen = false else onBack() }
            ) {
                if (mode != CalcMode.SIMPLE && !toolsOpen) {
                    Pill(if (saved.degrees) "DEG" else "RAD", "Angles in ${if (saved.degrees) "degrees" else "radians"}; tap to switch", onClick = viewModel::toggleDegrees)
                }
                if (!toolsOpen) Pill("Tools", "Tools: solve, statistics, probability, finance, units, econometrics", onClick = { toolsOpen = true })
            }
            if (toolsOpen) {
                ToolsPane(onGraph = { sides ->
                    graphViewModel.addCurves(sides)
                    viewModel.setMode(CalcMode.GRAPHING)
                    toolsOpen = false
                }, onAskTutor = onAskTutor, onEconometrics = onEconometrics)
                return@Column
            }
            ModeSwitch(mode, viewModel::setMode, Modifier.padding(horizontal = 12.dp, vertical = if (short) 4.dp else 10.dp))
            if (mode == CalcMode.GRAPHING) {
                GraphPane(graphViewModel, onAskTutor = onAskTutor)
                return@Column
            }
            val display = @Composable { m: Modifier ->
                Display(entry, preview, error, last, asDecimal, mode, viewModel::toggleDecimal, m)
            }
            // (2.44.2) The keypad sizes its keys to the room it's actually given (up to keyHeight),
            // so the last row is never cut off below a display that grew (an answer with Copy, a hint).
            val pad = @Composable { m: Modifier ->
                Keypad(rows, inverse, keyHeight, gap, viewModel::press, m)
            }
            if (short) {
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        History(saved.history, viewModel::use, viewModel::clearHistory, Modifier.weight(1f).fillMaxWidth(), compact = true)
                        display(Modifier.fillMaxWidth())
                    }
                    Box(Modifier.weight(if (mode == CalcMode.SIMPLE) 1.2f else 1.6f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                        pad(Modifier.fillMaxSize())
                    }
                }
            } else if (wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    History(saved.history, viewModel::use, viewModel::clearHistory, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width(if (mode == CalcMode.SIMPLE) 440.dp else 520.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom)) {
                        display(Modifier.fillMaxWidth())
                        // What's left under the display, measured, not guessed.
                        pad(Modifier.fillMaxWidth().weight(1f))
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    History(saved.history, viewModel::use, viewModel::clearHistory, Modifier.weight(1f).fillMaxWidth().widthIn(max = 600.dp), compact = true)
                    display(Modifier.fillMaxWidth().widthIn(max = 600.dp))
                    pad(Modifier.fillMaxWidth().widthIn(max = 600.dp))
                }
            }
        }
    }
}

private val SIMPLE = listOf(
    listOf("C", "±", "%", "÷"),
    listOf("7", "8", "9", "×"),
    listOf("4", "5", "6", "−"),
    listOf("1", "2", "3", "+"),
    listOf("0", ".", "⌫", "=")
)

/** (1.60) The same keys in four rows, for a phone on its side. */
private val SIMPLE_WIDE = listOf(
    listOf("7", "8", "9", "÷", "C"),
    listOf("4", "5", "6", "×", "⌫"),
    listOf("1", "2", "3", "−", "%"),
    listOf("0", ".", "±", "+", "=")
)

/** Functions on the left, the number pad on the right, as phone calculators do on their side. */
private val SCIENTIFIC_WIDE = listOf(
    listOf("inv", "π", "e", "x²", "7", "8", "9", "÷", "⌫"),
    listOf("sin", "cos", "tan", "√", "4", "5", "6", "×", "C"),
    listOf("ln", "log", "^", "|x|", "1", "2", "3", "−", "("),
    listOf("n!", "×10ˣ", "ans", "%", "0", ".", ")", "+", "=")
)

/** Shorter than this, the calculator lays out sideways: a phone on its side. */
private val SHORT = 480.dp

private val SCIENTIFIC = listOf(
    listOf("inv", "π", "e", "x²", "√", "^"),
    listOf("sin", "cos", "tan", "ln", "log", "|x|"),
    listOf("7", "8", "9", "(", ")", "⌫"),
    listOf("4", "5", "6", "×", "÷", "n!"),
    listOf("1", "2", "3", "+", "−", "%"),
    listOf("0", ".", "×10ˣ", "ans", "C", "=")
)

/** What a screen reader says for keys that are symbols. */
private val SPOKEN = mapOf(
    "⌫" to "Delete", "±" to "Change sign", "C" to "Clear", "÷" to "Divide", "×" to "Times", "−" to "Minus",
    "+" to "Plus", "=" to "Equals", "%" to "Percent", "^" to "To the power", "√" to "Square root",
    "x²" to "Squared", "|x|" to "Absolute value", "n!" to "Factorial", "×10ˣ" to "Times ten to the power",
    "π" to "Pi", "inv" to "Inverse functions", "ans" to "Last answer", "(" to "Open bracket", ")" to "Close bracket",
    "." to "Point"
)

private val INVERSE_LABEL = mapOf("sin" to "sin⁻¹", "cos" to "cos⁻¹", "tan" to "tan⁻¹", "ln" to "eˣ", "log" to "10ˣ")

private enum class KeyKind { DIGIT, OP, EQUALS, FUNCTION, CLEAR }

private fun kindOf(k: String) = when {
    k.length == 1 && k[0].isDigit() || k == "." -> KeyKind.DIGIT
    k == "=" -> KeyKind.EQUALS
    k == "C" || k == "⌫" -> KeyKind.CLEAR
    k in setOf("+", "−", "×", "÷") -> KeyKind.OP
    else -> KeyKind.FUNCTION
}

@Composable
private fun ModeSwitch(mode: CalcMode, onPick: (CalcMode) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(P.Card).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        CalcMode.entries.forEach { m ->
            val on = m == mode
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (on) P.AccentSoft else Color.Transparent)
                    .border(1.dp, if (on) P.Accent.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button) { onPick(m) }
                    .semantics { role = Role.Tab },
                contentAlignment = Alignment.Center
            ) {
                Text(m.label, color = if (on) P.Accent else P.Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Pill(text: String, spoken: String, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 8.dp)
            .heightIn(min = 40.dp)
            .clip(SlothShapes.Round)
            .border(1.dp, P.BorderStrong, SlothShapes.Round)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken; role = Role.Button }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = P.Muted, fontSize = 12.sp, letterSpacing = 0.5.sp)
    }
}

@Composable
private fun Display(
    entry: CalcEntry,
    preview: MathEngine.Answer?,
    error: String?,
    last: CalcLine?,
    asDecimal: Boolean,
    mode: CalcMode,
    onToggleDecimal: () -> Unit,
    modifier: Modifier
) {
    val clipboard = LocalClipboardManager.current
    val showingAnswer = entry.fresh && last != null
    val top = if (showingAnswer) last!!.input else entry.text.ifEmpty { "0" }
    val big = if (showingAnswer) (if (asDecimal) last!!.decimal else last!!.text) else top
    val size = when {
        big.length > 22 -> 22.sp
        big.length > 14 -> 28.sp
        mode == CalcMode.SIMPLE -> 40.sp
        else -> 34.sp
    }
    Column(
        modifier.clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showingAnswer) {
            Text(top, color = P.Faint, fontSize = 15.sp, fontFamily = SlothFonts.Mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            big, color = P.Text, lineHeight = 24.sp, fontSize = size, fontFamily = SlothFonts.Mono, textAlign = TextAlign.End, maxLines = 3,
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
        )
        when {
            error != null -> Text(error, color = P.Warning, fontSize = 13.sp, textAlign = TextAlign.End)
            !showingAnswer && preview != null -> Text("= " + preview.text, color = P.Muted, lineHeight = 24.sp, fontSize = 18.sp, fontFamily = SlothFonts.Mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else -> Unit
        }
        preview?.hints?.firstOrNull()?.takeIf { !showingAnswer && error == null }?.let {
            Text(it, color = P.Faint, fontSize = 13.sp, textAlign = TextAlign.End)
        }
        if (showingAnswer) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!last!!.exact) Text("to 10 digits", color = P.Faint, fontSize = 13.sp)
                if (last.text != last.decimal) SmallAction(if (asDecimal) "As a fraction" else "As a decimal", onToggleDecimal)
                SmallAction("Copy") { clipboard.setText(AnnotatedString(if (asDecimal) last.decimal else last.text)) }
            }
        }
    }
}

@Composable
private fun SmallAction(label: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 40.dp).clip(SlothShapes.Round).border(1.dp, P.BorderStrong, SlothShapes.Round)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = P.Text, fontSize = 13.sp)
    }
}

/**
 * The keys, [keyHeight] tall at most. (2.44.2) When the room it's given is less than that, the
 * keys get shorter to fit, down to [MIN_KEY]; below that (a very short window) the keys scroll
 * instead of being cut off. Sits at the bottom of its room.
 */
@Composable
private fun Keypad(rows: List<List<String>>, inverse: Boolean, keyHeight: Dp, gap: Dp, onKey: (String) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.BottomCenter) {
        val fit = if (constraints.hasBoundedHeight) (maxHeight - gap * (rows.size - 1)) / rows.size else keyHeight
        val height = app.localmind.assistant.domain.calc.Calc.keyHeight(fit.value, keyHeight.value, MIN_KEY.value).dp
        val scrolls = fit < MIN_KEY
        Column(
            Modifier.fillMaxWidth().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { k ->
                        val label = if (inverse) INVERSE_LABEL[k] ?: k else k
                        CalcKey(label, kindOf(k), on = k == "inv" && inverse, height = height, spoken = SPOKEN[k], modifier = Modifier.weight(1f)) { onKey(k) }
                    }
                }
            }
        }
    }
}

/** (2.44.2) Shorter keys than this would be hard to hit; the keypad scrolls instead. */
private val MIN_KEY = 36.dp

@Composable
private fun CalcKey(label: String, kind: KeyKind, on: Boolean, height: Dp, spoken: String?, modifier: Modifier, onClick: () -> Unit) {
    val (bg, fg) = when {
        on -> P.Accent to P.OnAccent
        kind == KeyKind.EQUALS -> P.Accent to P.OnAccent
        kind == KeyKind.DIGIT -> P.Elevated to P.Text
        kind == KeyKind.OP -> P.AccentSoft to P.Accent
        kind == KeyKind.CLEAR -> P.Card to P.Muted
        else -> P.Card to P.Text
    }
    val italic = label in setOf("π", "e")
    val size = when {
        label.length > 3 -> 14.sp
        kind == KeyKind.FUNCTION -> 17.sp
        height >= 64.dp -> 26.sp
        else -> 21.sp
    }
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(if (height >= 64.dp) 22.dp else 12.dp))
            .background(bg)
            .border(1.dp, P.Border, RoundedCornerShape(if (height >= 64.dp) 22.dp else 12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                role = Role.Button
                if (spoken != null) contentDescription = spoken
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = fg, lineHeight = 24.sp, fontSize = size,
            fontWeight = if (kind == KeyKind.EQUALS) FontWeight.SemiBold else FontWeight.Normal,
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
            fontFamily = if (italic) SlothFonts.Serif else FontFamily.Default
        )
    }
}

@Composable
private fun History(lines: List<CalcLine>, onUse: (CalcLine) -> Unit, onClear: () -> Unit, modifier: Modifier, compact: Boolean = false) {
    val scroll = rememberScrollState()
    // Newest at the bottom, beside the keys, and in view.
    LaunchedEffect(lines.size) { scroll.scrollTo(scroll.maxValue) }
    Column(modifier) {
        if (lines.isNotEmpty() && !compact) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("History", color = P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Section, modifier = Modifier.weight(1f))
                SmallAction("Clear", onClear)
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.Bottom)
        ) {
            if (lines.isEmpty() && !compact) {
                Text("Sums you work out stay here, on this device. Tap one to use its answer.", color = P.Faint, fontSize = 13.sp)
            }
            lines.forEach { line ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clip(SlothShapes.Field)
                        .clickable(role = Role.Button) { onUse(line) }
                        .semantics { contentDescription = "${line.input} equals ${line.text}. Tap to use it." }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(line.input, color = P.Faint, fontSize = 15.sp, fontFamily = SlothFonts.Mono, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("= " + line.text, color = P.Muted, fontSize = 15.sp, fontFamily = SlothFonts.Mono, maxLines = 1)
                }
            }
        }
        if (lines.isNotEmpty() && compact) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { SmallAction("Clear history", onClear) }
        }
    }
}
