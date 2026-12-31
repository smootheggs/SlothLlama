package app.localmind.assistant.ui.write

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.code.CodeText
import app.localmind.assistant.domain.write.Markup
import app.localmind.assistant.domain.write.WriteLook
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlin.math.abs
import app.localmind.assistant.ui.theme.SlothPalette as P

/** The editor's colours for the marks it styles and the matches it shows, from the app's palette. */
private data class MarkStyles(val mark: Color, val muted: Color, val code: Color, val found: Color, val current: Color, val scale: Float = 1f)

/**
 * Styles Markdown as it's shown, without changing the text (every offset maps to itself), and
 * (2.75) shows find's matches: all of them softly, the one you're on more strongly.
 */
private class MarkdownStyling(private val s: MarkStyles, private val found: List<IntRange>, private val current: IntRange?) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val b = AnnotatedString.Builder(text.text)
        val n = text.text.length
        for (r in found) if (r.last < n) b.addStyle(SpanStyle(background = if (r == current) s.current else s.found), r.first, r.last + 1)
        for (span in Markup.spans(text.text)) {
            val style = when (span.kind) {
                Markup.Kind.H1 -> SpanStyle(fontSize = SlothType.Title.fontSize * (1.25f * s.scale), fontWeight = FontWeight.SemiBold)
                Markup.Kind.H2 -> SpanStyle(fontSize = SlothType.Title.fontSize * s.scale, fontWeight = FontWeight.SemiBold)
                Markup.Kind.H3 -> SpanStyle(fontWeight = FontWeight.SemiBold)
                Markup.Kind.QUOTE -> SpanStyle(color = s.muted, fontStyle = FontStyle.Italic)
                Markup.Kind.LIST -> SpanStyle(color = s.muted)
                Markup.Kind.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                Markup.Kind.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                Markup.Kind.CODE -> SpanStyle(fontFamily = FontFamily.Monospace, color = s.code)
                Markup.Kind.MARK -> SpanStyle(color = s.mark)
            }
            b.addStyle(style, span.start, span.end)
        }
        return TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }

    override fun equals(other: Any?) = other is MarkdownStyling && other.s == s && other.found == found && other.current == current
    override fun hashCode() = 31 * (31 * s.hashCode() + found.hashCode()) + (current?.hashCode() ?: 0)
}

private fun TextFieldValue.edit() = Markup.Edit(text, selection.start, selection.end)
private fun Markup.Edit.value() = TextFieldValue(text, TextRange(start, end))
private fun TextFieldValue.history() = CodeText.Edit(text, selection.start, selection.end)
private fun CodeText.Edit.value() = TextFieldValue(text, TextRange(start, end))

/**
 * (2.74) Writing's editor: plain Markdown, shown styled (headings, quotes, lists, bold, italics),
 * its marks greyed; Enter carries a list on; undo and redo; a bar for the marks the keyboard hides.
 * [focus]: just the text, wider margins, no bar, and the line you're on kept near the middle
 * (typewriter scrolling). Otherwise the line you're on is kept in view. (2.75) [found]: find's
 * matches to show; [current]: the one you're on, selected and scrolled to.
 *
 * (2.95.1) [onChange] says whether the change was taken. One that isn't (the document would be
 * longer than one can be) leaves the field as it was, so what's shown is always what's kept.
 */
@Composable
fun WriterEditor(
    text: String,
    onChange: (String) -> Boolean,
    modifier: Modifier = Modifier,
    focus: Boolean = false,
    title: String = "Document",
    found: List<IntRange> = emptyList(),
    current: IntRange? = null,
    /** (2.80) The font, size, line spacing and column width chosen for Write. */
    look: WriteLook = WriteLook()
) {
    var value by remember { mutableStateOf(TextFieldValue(text)) }
    LaunchedEffect(text) { if (text != value.text) value = TextFieldValue(text, TextRange(minOf(value.selection.start, text.length))) }
    LaunchedEffect(current) {
        val r = current ?: return@LaunchedEffect
        if (r.last < value.text.length) value = value.copy(selection = TextRange(r.first, r.last + 1))
    }
    val history = remember { CodeText.History() }
    var tick by remember { mutableIntStateOf(0) }

    fun change(next: Markup.Edit) {
        // Refused: nothing moves, not even the history.
        if (next.text != text && !onChange(next.text)) return
        if (next.text != value.text) history.record(value.history(), typing = false)
        value = next.value()
        tick++
    }

    // Every step in the history was taken once, so it fits; if one's still refused, the field stays as it is.
    fun undo() { history.undo(value.history())?.let { if (it.text == text || onChange(it.text)) { value = it.value(); tick++ } } }
    fun redo() { history.redo(value.history())?.let { if (it.text == text || onChange(it.text)) { value = it.value(); tick++ } } }

    val styles = MarkStyles(P.Faint, P.Muted, P.CodeText, P.AccentSoft, P.Accent.copy(alpha = 0.4f), look.size.scale)
    val styling = remember(styles, found, current) { MarkdownStyling(styles, found, current) }
    val scroll = rememberScrollState()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val density = LocalDensity.current

    Column(modifier) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val viewport = constraints.maxHeight
            // Read here: inside the Box below, its scope hides maxHeight.
            val pageHeight = maxHeight
            // (2.95.12) In focus mode the row with the way out is above it.
            val padTop = if (focus) 8.dp else 12.dp
            // In focus mode the last line can still come up to the middle.
            val padBottom = if (focus) maxHeight / 2 else 24.dp
            // The page follows the cursor: kept in view, or near the middle in focus mode.
            LaunchedEffect(value.selection.end, layout, viewport, focus) {
                val l = layout ?: return@LaunchedEffect
                val at = value.selection.end.coerceIn(0, l.layoutInput.text.length)
                val r = l.getCursorRect(at)
                val top = with(density) { padTop.toPx() } + r.top
                val bottom = top + r.height
                val margin = with(density) { 48.dp.toPx() }
                val to = when {
                    focus -> top + r.height / 2 - viewport / 2f
                    top < scroll.value + margin -> top - margin
                    bottom > scroll.value + viewport - margin -> bottom - viewport + margin
                    else -> return@LaunchedEffect
                }
                scroll.animateScrollTo(to.toInt().coerceIn(0, scroll.maxValue))
            }
            Box(Modifier.fillMaxSize().verticalScroll(scroll), contentAlignment = Alignment.TopCenter) {
            BasicTextField(
                value = value,
                onValueChange = { next ->
                    val before = value
                    val enter = next.selection.collapsed && next.selection.start > 0 && next.text.getOrNull(next.selection.start - 1) == '\n' &&
                        next.text.length == before.text.length - (before.selection.max - before.selection.min) + 1 &&
                        next.text.removeRange(next.selection.start - 1, next.selection.start) == before.text.removeRange(before.selection.min, before.selection.max)
                    val list = if (enter) Markup.newline(before.edit()) else null
                    when {
                        list != null -> change(list)
                        next.text == before.text -> value = next
                        // Typed through the keyboard: kept as it came, so the keyboard's word isn't reset.
                        onChange(next.text) -> {
                            history.record(before.history(), typing = abs(next.text.length - before.text.length) <= 1)
                            value = next
                            tick++
                        }
                        // (2.95.1) Refused: the value isn't changed, so the field shows the kept text
                        // and the keyboard is told so (Compose's way to filter input).
                        else -> Unit
                    }
                },
                textStyle = SlothType.Writing.copy(
                    fontFamily = WriteFonts.family(look.font), color = P.Text,
                    fontSize = SlothType.Writing.fontSize * look.size.scale,
                    lineHeight = SlothType.Writing.fontSize * (look.size.scale * look.spacing.lineHeight)
                ),
                cursorBrush = SolidColor(P.Accent),
                visualTransformation = styling,
                onTextLayout = { layout = it },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.widthIn(max = look.width.dp.dp).fillMaxWidth().heightIn(min = pageHeight)
                    .padding(start = if (focus) 28.dp else 20.dp, end = if (focus) 28.dp else 20.dp, top = padTop, bottom = padBottom)
                    .semantics { contentDescription = title }
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown || !e.isCtrlPressed) return@onPreviewKeyEvent false
                        when {
                            e.key == Key.Z && !e.isShiftPressed -> { undo(); true }
                            e.key == Key.Y || (e.key == Key.Z && e.isShiftPressed) -> { redo(); true }
                            e.key == Key.B -> { change(Markup.wrap(value.edit(), "**")); true }
                            e.key == Key.I -> { change(Markup.wrap(value.edit(), "*")); true }
                            else -> false
                        }
                    }
            )
            }
        }
        if (!focus) {
            MarkBar(
                canUndo = tick >= 0 && history.canUndo,
                canRedo = tick >= 0 && history.canRedo,
                onPrefix = { change(Markup.linePrefix(value.edit(), it)) },
                onWrap = { change(Markup.wrap(value.edit(), it)) },
                onInsert = { s ->
                    val e = value.edit()
                    val a = minOf(e.start, e.end)
                    val z = maxOf(e.start, e.end)
                    change(Markup.Edit(e.text.substring(0, a) + s + e.text.substring(z), a + s.length))
                },
                onUndo = ::undo,
                onRedo = ::redo
            )
        }
    }
}

@Composable
private fun MarkBar(
    canUndo: Boolean,
    canRedo: Boolean,
    onPrefix: (String) -> Unit,
    onWrap: (String) -> Unit,
    onInsert: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().background(P.Elevated).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        BarKey("H1", "Heading") { onPrefix("# ") }
        BarKey("H2", "Smaller heading") { onPrefix("## ") }
        BarKey("B", "Bold") { onWrap("**") }
        BarKey("I", "Italic") { onWrap("*") }
        BarKey("❝", "Quote") { onPrefix("> ") }
        BarKey("•", "List") { onPrefix("- ") }
        BarKey("1.", "Numbered list") { onPrefix("1. ") }
        BarKey("—", "Dash") { onInsert("—") }
        BarKey("…", "Ellipsis") { onInsert("…") }
        BarKey("↶", "Undo", enabled = canUndo, onClick = onUndo)
        BarKey("↷", "Redo", enabled = canRedo, onClick = onRedo)
    }
}

@Composable
private fun BarKey(text: String, spoken: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).clip(SlothShapes.Tag)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = SlothType.Body, color = if (enabled) P.Text else P.Faint)
    }
}
