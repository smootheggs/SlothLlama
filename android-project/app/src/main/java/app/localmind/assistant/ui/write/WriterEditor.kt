package app.localmind.assistant.ui.write

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import app.localmind.assistant.ui.theme.SlothFonts
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlin.math.abs
import app.localmind.assistant.ui.theme.SlothPalette as P

/** The editor's colours and sizes for the marks it styles, from the app's palette and type. */
private class MarkStyles(val mark: Color, val muted: Color, val code: Color)

/** Styles Markdown as it's shown, without changing the text (every offset maps to itself). */
private class MarkdownStyling(private val s: MarkStyles) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val b = AnnotatedString.Builder(text.text)
        for (span in Markup.spans(text.text)) {
            val style = when (span.kind) {
                Markup.Kind.H1 -> SpanStyle(fontSize = SlothType.Title.fontSize * 1.25f, fontWeight = FontWeight.SemiBold)
                Markup.Kind.H2 -> SpanStyle(fontSize = SlothType.Title.fontSize, fontWeight = FontWeight.SemiBold)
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

    override fun equals(other: Any?) = other is MarkdownStyling && other.s === s
    override fun hashCode() = s.hashCode()
}

private fun TextFieldValue.edit() = Markup.Edit(text, selection.start, selection.end)
private fun Markup.Edit.value() = TextFieldValue(text, TextRange(start, end))
private fun TextFieldValue.history() = CodeText.Edit(text, selection.start, selection.end)
private fun CodeText.Edit.value() = TextFieldValue(text, TextRange(start, end))

/**
 * (2.74) Writing's editor: plain Markdown, shown styled (headings, quotes, lists, bold, italics),
 * its marks greyed; Enter carries a list on; undo and redo; a bar for the marks the keyboard hides.
 * [focus]: just the text, wider margins, no bar.
 */
@Composable
fun WriterEditor(text: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, focus: Boolean = false, title: String = "Document") {
    var value by remember { mutableStateOf(TextFieldValue(text)) }
    LaunchedEffect(text) { if (text != value.text) value = TextFieldValue(text, TextRange(minOf(value.selection.start, text.length))) }
    val history = remember { CodeText.History() }
    var tick by remember { mutableIntStateOf(0) }

    fun change(next: Markup.Edit) {
        if (next.text != value.text) history.record(value.history(), typing = false)
        value = next.value()
        tick++
        if (next.text != text) onChange(next.text)
    }

    fun undo() { history.undo(value.history())?.let { value = it.value(); tick++; onChange(it.text) } }
    fun redo() { history.redo(value.history())?.let { value = it.value(); tick++; onChange(it.text) } }

    val styles = MarkStyles(P.Faint, P.Muted, P.CodeText)
    val styling = remember(styles.mark, styles.muted, styles.code) { MarkdownStyling(styles) }
    Column(modifier) {
        // The field scrolls itself, so it keeps the cursor in view as you type.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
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
                        else -> {
                            // Typed through the keyboard: kept as it came, so the keyboard's word isn't reset.
                            history.record(before.history(), typing = abs(next.text.length - before.text.length) <= 1)
                            value = next
                            tick++
                            onChange(next.text)
                        }
                    }
                },
                textStyle = SlothType.Writing.copy(fontFamily = SlothFonts.Serif, color = P.Text),
                cursorBrush = SolidColor(P.Accent),
                visualTransformation = styling,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.widthIn(max = if (focus) 680.dp else 760.dp).fillMaxWidth().fillMaxHeight()
                    .padding(horizontal = if (focus) 28.dp else 20.dp, vertical = if (focus) 48.dp else 12.dp)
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
