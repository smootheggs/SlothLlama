package app.localmind.assistant.ui.write

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.code.CodeText
import app.localmind.assistant.domain.write.WriteLook
import app.localmind.assistant.ui.common.BarKey
import app.localmind.assistant.ui.common.MarkBar
import app.localmind.assistant.ui.common.MarkStyles
import app.localmind.assistant.ui.common.MarkdownStyling
import app.localmind.assistant.ui.common.rememberMarkdownState
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType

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
    look: WriteLook = WriteLook(),
    /** (3.0.6) For the Words panel beside it. */
    words: WordsBeside? = null
) {
    val state = rememberMarkdownState(text, onChange = onChange)
    val value = state.value
    DisposableEffect(state, words) {
        words?.editor = state
        onDispose { if (words?.editor === state) words.editor = null }
    }
    // The word the panel is about, unless find has its matches to show.
    val about = words?.word?.takeIf { words.open && found.isEmpty() && it.last < value.text.length }
    val marked = remember(found, about) { if (about != null) listOf(about) else found }
    LaunchedEffect(current) {
        val r = current ?: return@LaunchedEffect
        if (r.last < state.value.text.length) state.value = state.value.copy(selection = TextRange(r.first, r.last + 1))
    }

    val styles = MarkStyles(P.Faint, P.Muted, P.CodeText, P.AccentSoft, P.Accent.copy(alpha = 0.4f), look.size.scale)
    val styling = remember(styles, marked, current) { MarkdownStyling(styles, marked, current) }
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
                onValueChange = state::typed,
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
                    .onPreviewKeyEvent(state::key)
            )
            }
        }
        if (!focus) MarkBar {
            BarKey("H1", "Heading") { state.prefix("# ") }
            BarKey("H2", "Smaller heading") { state.prefix("## ") }
            BarKey("B", "Bold") { state.wrap("**") }
            BarKey("I", "Italic") { state.wrap("*") }
            BarKey("❝", "Quote") { state.prefix("> ") }
            if (words != null) BarKey("Words", if (words.open && !words.covered) "Close Words" else "Words: synonyms, meanings and translations", on = words.open && !words.covered) { words.press() }
            BarKey("•", "List") { state.prefix("- ") }
            BarKey("1.", "Numbered list") { state.prefix("1. ") }
            BarKey("—", "Dash") { state.put("—") }
            BarKey("…", "Ellipsis") { state.put("…") }
            BarKey("↶", "Undo", enabled = state.canUndo, onClick = state::undo)
            BarKey("↷", "Redo", enabled = state.canRedo, onClick = state::redo)
        }
    }
}
