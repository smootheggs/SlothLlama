package app.localmind.assistant.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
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
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.code.CodeText
import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.domain.write.Markup
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlin.math.abs
import app.localmind.assistant.ui.theme.SlothPalette as P

/*
 * (3.0.5) Editing plain Markdown, shown styled: what Write's editor does (2.74), now shared with Notes. The
 * text itself is never changed by how it's shown.
 */

/** The colours for the marks and the matches, from the app's palette; [link] when [[links]] and #tags are shown as such. */
data class MarkStyles(val mark: Color, val muted: Color, val code: Color, val found: Color, val current: Color, val scale: Float = 1f, val link: Color? = null)

/**
 * Styles Markdown as it's shown, without changing the text (every offset maps to itself), and
 * (2.75) shows find's matches: all of them softly, the one you're on more strongly.
 */
class MarkdownStyling(private val s: MarkStyles, private val found: List<IntRange> = emptyList(), private val current: IntRange? = null) : VisualTransformation {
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
        s.link?.let { c -> for (r in NoteLinks.marked(text.text)) b.addStyle(SpanStyle(color = c), r.first, r.last + 1) }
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
 * A Markdown field's text, cursor and undo. [onChange] says whether the change was taken: one that isn't (too
 * long) leaves the field as it was, so what's shown is always what's kept (2.95.1).
 */
class MarkdownState internal constructor(initial: String, private val kept: () -> String, private val onChange: (String) -> Boolean) {
    var value by mutableStateOf(TextFieldValue(initial))
    private val history = CodeText.History()
    private var tick by mutableIntStateOf(0)

    val canUndo get() = tick >= 0 && history.canUndo
    val canRedo get() = tick >= 0 && history.canRedo

    /** What's been handed over and not yet seen to come back: [came] tells it from a change made somewhere else. */
    private val sent = ArrayDeque<Int>()

    private fun take(text: String) = text == kept() || send(text)

    private fun send(text: String): Boolean {
        if (!onChange(text)) return false
        sent.addLast(text.hashCode())
        if (sent.size > SENT) sent.removeFirst()
        return true
    }

    /** The kept text is [text] now. Typing fast, what was typed a moment ago comes back after the next letter: that isn't put over it. */
    internal fun came(text: String, cursor: (String, Int) -> Int) {
        if (text == value.text) return sent.clear()
        if (text.hashCode() in sent) return
        sent.clear()
        value = TextFieldValue(text, TextRange(cursor(text, value.selection.start).coerceIn(0, text.length)))
    }

    /** A change made by a button rather than the keyboard. */
    fun change(next: Markup.Edit) {
        // Refused: nothing moves, not even the history.
        if (!take(next.text)) return
        if (next.text != value.text) history.record(value.history(), typing = false)
        value = next.value()
        tick++
    }

    // Every step in the history was taken once, so it fits; if one's still refused, the field stays as it is.
    fun undo() { history.undo(value.history())?.let { if (take(it.text)) { value = it.value(); tick++ } } }
    fun redo() { history.redo(value.history())?.let { if (take(it.text)) { value = it.value(); tick++ } } }

    fun prefix(mark: String) = change(Markup.linePrefix(value.edit(), mark))
    fun wrap(mark: String) = change(Markup.wrap(value.edit(), mark))

    /** [text] in place of what's from [from] until [to], the cursor after it. */
    fun put(text: String, from: Int = value.selection.min, to: Int = value.selection.max) {
        val a = from.coerceIn(0, value.text.length)
        val z = to.coerceIn(a, value.text.length)
        change(Markup.Edit(value.text.substring(0, a) + text + value.text.substring(z), a + text.length))
    }

    /** What the keyboard made of it. Enter carries a list on. */
    fun typed(next: TextFieldValue) {
        val before = value
        val enter = next.selection.collapsed && next.selection.start > 0 && next.text.getOrNull(next.selection.start - 1) == '\n' &&
            next.text.length == before.text.length - (before.selection.max - before.selection.min) + 1 &&
            next.text.removeRange(next.selection.start - 1, next.selection.start) == before.text.removeRange(before.selection.min, before.selection.max)
        val list = if (enter) Markup.newline(before.edit()) else null
        when {
            list != null -> change(list)
            next.text == before.text -> value = next
            // Typed through the keyboard: kept as it came, so the keyboard's word isn't reset.
            send(next.text) -> {
                history.record(before.history(), typing = abs(next.text.length - before.text.length) <= 1)
                value = next
                tick++
            }
            // (2.95.1) Refused: the value isn't changed, so the field shows the kept text
            // and the keyboard is told so (Compose's way to filter input).
            else -> Unit
        }
    }

    /** Ctrl+Z, Y, B and I on a keyboard. */
    fun key(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown || !e.isCtrlPressed) return false
        when {
            e.key == Key.Z && !e.isShiftPressed -> undo()
            e.key == Key.Y || (e.key == Key.Z && e.isShiftPressed) -> redo()
            e.key == Key.B -> wrap("**")
            e.key == Key.I -> wrap("*")
            else -> return false
        }
        return true
    }

    private companion object {
        const val SENT = 64
    }
}

/** [text] as it's kept; when that changes from outside the field (an import, a template), the field follows, the cursor at [cursor]. */
@Composable
fun rememberMarkdownState(text: String, cursor: (String, Int) -> Int = { t, was -> minOf(was, t.length) }, onChange: (String) -> Boolean): MarkdownState {
    val kept by rememberUpdatedState(text)
    val change by rememberUpdatedState(onChange)
    val state = remember { MarkdownState(text, { kept }, { change(it) }) }
    LaunchedEffect(text) { state.came(text, cursor) }
    return state
}

/** The row of marks over the keyboard. */
@Composable
fun MarkBar(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(P.Elevated).horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, content = content
    )
}

@Composable
fun BarKey(text: String, spoken: String, enabled: Boolean = true, on: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).clip(SlothShapes.Tag).background(if (on) P.AccentSoft else P.Elevated)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = spoken }
            .padding(horizontal = if (text.length > 3) 8.dp else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = SlothType.Body, color = if (on) P.Accent else if (enabled) P.Text else P.Faint)
    }
}
