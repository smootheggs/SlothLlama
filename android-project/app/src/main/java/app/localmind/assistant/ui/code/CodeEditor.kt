package app.localmind.assistant.ui.code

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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.localmind.assistant.data.code.CodeLimits
import kotlin.math.abs
import app.localmind.assistant.domain.code.CodeText
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType

/** The colours of Python's tokens, from the app's palette. */
private class CodeColours(
    val keyword: Color, val builtin: Color, val string: Color, val comment: Color, val number: Color, val name: Color
)

/** Colours the text it's shown, without changing it (so every offset maps to itself). */
private class PythonColours(private val c: CodeColours) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val styled = AnnotatedString.Builder(text.text)
        for (s in CodeText.python(text.text)) {
            val style = when (s.kind) {
                CodeText.Kind.KEYWORD -> SpanStyle(color = c.keyword, fontWeight = FontWeight.Medium)
                CodeText.Kind.BUILTIN, CodeText.Kind.DECORATOR -> SpanStyle(color = c.builtin)
                CodeText.Kind.STRING -> SpanStyle(color = c.string)
                CodeText.Kind.COMMENT -> SpanStyle(color = c.comment, fontStyle = FontStyle.Italic)
                CodeText.Kind.NUMBER -> SpanStyle(color = c.number)
                CodeText.Kind.NAME -> SpanStyle(color = c.name, fontWeight = FontWeight.SemiBold)
            }
            styled.addStyle(style, s.start, s.end)
        }
        return TransformedText(styled.toAnnotatedString(), OffsetMapping.Identity)
    }

    override fun equals(other: Any?) = other is PythonColours && other.c === c
    override fun hashCode() = c.hashCode()
}

private fun TextFieldValue.edit() = CodeText.Edit(text, selection.start, selection.end)
private fun CodeText.Edit.value() = TextFieldValue(text, TextRange(start, end))

/**
 * (2.70) A small code editor: Python coloured, line numbers, lines that don't wrap (scroll
 * sideways), Tab as four spaces, Enter keeping the indent (deeper after ':'), undo and redo, and a
 * row of the symbols a tablet keyboard hides. Plain text in, plain text out; nothing runs.
 */
@Composable
fun CodeEditor(code: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, name: String = "Code") {
    var value by remember { mutableStateOf(TextFieldValue(code)) }
    // A new file from outside (reset, another exercise) replaces what's shown.
    LaunchedEffect(code) { if (code != value.text) value = TextFieldValue(code, TextRange(minOf(value.selection.start, code.length))) }
    val history = remember { CodeText.History() }
    var tick by remember { mutableIntStateOf(0) }

    fun change(next: CodeText.Edit, typing: Boolean) {
        if (next.text.toByteArray(Charsets.UTF_8).size > CodeLimits.SOLUTION_MAX) return
        if (next.text != value.text) history.record(value.edit(), typing)
        value = next.value()
        tick++
        if (next.text != code) onChange(next.text)
    }

    fun undo() { history.undo(value.edit())?.let { value = it.value(); tick++; onChange(it.text) } }
    fun redo() { history.redo(value.edit())?.let { value = it.value(); tick++; onChange(it.text) } }

    val colours = CodeColours(P.Accent, P.Lobster, P.Success, P.Faint, P.Warning, P.Text)
    val transformation = remember(colours.keyword, colours.string, colours.comment) { PythonColours(colours) }

    Column(modifier.clip(SlothShapes.Card).background(P.CodeBackground)) {
        val vertical = rememberScrollState()
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val view = maxWidth
            Row(Modifier.fillMaxSize().verticalScroll(vertical).padding(vertical = 10.dp)) {
                val lines = value.text.count { it == '\n' } + 1
                Text(
                    (1..lines).joinToString("\n"), style = SlothType.Data, color = P.Faint,
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp).semantics { contentDescription = "$lines lines" }
                )
                Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    BasicTextField(
                        value = value,
                        onValueChange = { next ->
                            val before = value
                            val enter = next.text.length == before.text.length - (before.selection.max - before.selection.min) + 1 &&
                                next.selection.collapsed && next.selection.start > 0 && next.text[next.selection.start - 1] == '\n' &&
                                next.text.removeRange(next.selection.start - 1, next.selection.start) ==
                                before.text.removeRange(before.selection.min, before.selection.max)
                            when {
                                enter -> change(CodeText.newline(before.edit()), typing = false)
                                next.text == before.text -> value = next  // the cursor moved, or the keyboard's composing word
                                next.text.toByteArray(Charsets.UTF_8).size > CodeLimits.SOLUTION_MAX -> Unit
                                else -> {
                                    // Typed through the keyboard: kept as it came (with the word it's composing), so the keyboard isn't reset.
                                    history.record(before.edit(), typing = abs(next.text.length - before.text.length) <= 1)
                                    value = next
                                    tick++
                                    onChange(next.text)
                                }
                            }
                        },
                        textStyle = SlothType.Data.copy(color = P.CodeText),
                        cursorBrush = SolidColor(P.Accent),
                        visualTransformation = transformation,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii
                        ),
                        modifier = Modifier.widthIn(min = (view - 48.dp).coerceAtLeast(0.dp)).padding(end = 16.dp)
                            .semantics { contentDescription = name }
                            .onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when {
                                    e.key == Key.Tab -> { change(CodeText.indent(value.edit(), out = e.isShiftPressed), typing = false); true }
                                    e.isCtrlPressed && e.key == Key.Z && !e.isShiftPressed -> { undo(); true }
                                    e.isCtrlPressed && (e.key == Key.Y || (e.key == Key.Z && e.isShiftPressed)) -> { redo(); true }
                                    else -> false
                                }
                            }
                    )
                }
            }
        }
        SymbolRow(
            canUndo = tick >= 0 && history.canUndo,
            canRedo = tick >= 0 && history.canRedo,
            onTab = { change(CodeText.indent(value.edit()), typing = false) },
            onInsert = { change(CodeText.insert(value.edit(), it), typing = false) },
            onPair = { o, c -> change(CodeText.pair(value.edit(), o, c), typing = false) },
            onUndo = ::undo,
            onRedo = ::redo
        )
    }
}

@Composable
private fun SymbolRow(
    canUndo: Boolean,
    canRedo: Boolean,
    onTab: () -> Unit,
    onInsert: (String) -> Unit,
    onPair: (String, String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().background(P.Elevated).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        SymbolKey("⇥", "Indent", onClick = onTab)
        SymbolKey(":", "Colon") { onInsert(":") }
        SymbolKey("( )", "Brackets") { onPair("(", ")") }
        SymbolKey("[ ]", "Square brackets") { onPair("[", "]") }
        SymbolKey("{ }", "Braces") { onPair("{", "}") }
        SymbolKey("\"", "Quotes") { onPair("\"", "\"") }
        SymbolKey("=", "Equals") { onInsert("=") }
        SymbolKey("%", "Percent") { onInsert("%") }
        SymbolKey("#", "Comment sign") { onInsert("#") }
        SymbolKey("_", "Underscore") { onInsert("_") }
        SymbolKey("↶", "Undo", enabled = canUndo, onClick = onUndo)
        SymbolKey("↷", "Redo", enabled = canRedo, onClick = onRedo)
    }
}

@Composable
private fun SymbolKey(text: String, spoken: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).clip(SlothShapes.Tag)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = SlothType.Data, color = if (enabled) P.Text else P.Faint)
    }
}
