package app.localmind.assistant.ui.books

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import app.localmind.assistant.domain.books.MarkColour
import app.localmind.assistant.domain.books.PageBox
import app.localmind.assistant.domain.books.PageWords
import app.localmind.assistant.domain.books.PaperMark
import app.localmind.assistant.domain.books.PaperMarks
import app.localmind.assistant.domain.books.Picked
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlin.math.roundToInt

/** Words picked on a page: from the word [a] to the word [b], whichever comes first. [held]: a finger is still on it, so its menu waits. */
internal data class PageSelection(val page: Int, val words: PageWords, val a: Int, val b: Int, val held: Boolean = false) {
    val picked: Picked get() = words.pick(a, b)
    val first: Int get() = minOf(a, b)
    val last: Int get() = maxOf(a, b)
}

/** What can be done with picked words, or with a highlight that was tapped. */
internal class PickActions(
    val onColour: (MarkColour) -> Unit,
    val onQuote: () -> Unit,
    val onAsk: () -> Unit,
    val onCopy: () -> Unit,
    /** Only for a highlight. */
    val onRemove: (() -> Unit)? = null,
    val colour: MarkColour? = null
)

/** Boxes of colour the words show through, as a marker's ink on paper. */
@Composable
internal fun MarksOnPage(marks: List<PaperMark>, selection: Picked?) {
    if (marks.isEmpty() && selection == null) return
    val picked = Color(MarkColour.BLUE.argb).copy(alpha = 0.55f)
    Canvas(Modifier.fillMaxSize()) {
        fun fill(b: PageBox, c: Color) = drawRect(c, Offset(b.l * size.width, b.t * size.height), Size((b.r - b.l) * size.width, (b.b - b.t) * size.height), blendMode = BlendMode.Multiply)
        marks.forEach { m -> m.boxes.forEach { fill(it, Color(m.colour.argb)) } }
        selection?.boxes?.forEach { fill(it, picked) }
    }
}

/**
 * The two handles of a selection, and its menu over it (or under, where there's no room). [onMove] changes the selection
 * as it is, not as it was last drawn: a finger can lift before the page is drawn again.
 */
@Composable
internal fun BoxScope.SelectionOnPage(s: PageSelection, pageW: Int, pageH: Int, actions: PickActions, onMove: ((PageSelection) -> PageSelection) -> Unit) {
    val first = s.words.words[s.first].box; val last = s.words.words[s.last].box
    val now by rememberUpdatedState(s)
    for (start in listOf(true, false)) {
        val at = if (start) Offset(first.l * pageW, first.b * pageH) else Offset(last.r * pageW, last.b * pageH)
        // The end that isn't being moved: the one under the finger may pass it, and then they've changed places.
        val fixed = remember { intArrayOf(0) }
        Handle(
            at, if (start) "Start of the selection" else "End of the selection", start, with(LocalDensity.current) { ((if (start) first else last).let { it.b - it.t } * pageH / 2).toDp() },
            onTake = { fixed[0] = if (start) now.last else now.first },
            onMove = { to -> now.words.nearest(to.x / pageW, to.y / pageH)?.let { onMove { s -> s.copy(a = fixed[0], b = it, held = true) } } },
            onLet = { onMove { s -> s.copy(held = false) } }
        )
    }
    if (!s.held) PickMenu(s.picked.boxes, pageW, pageH, actions)
}

@Composable
private fun Handle(at: Offset, label: String, start: Boolean, lift: androidx.compose.ui.unit.Dp, onTake: () -> Unit, onMove: (Offset) -> Unit, onLet: () -> Unit) {
    val touch = with(LocalDensity.current) { HANDLE_TOUCH.toPx() }
    val place by rememberUpdatedState(at); val half by rememberUpdatedState(lift)
    val take by rememberUpdatedState(onTake); val move by rememberUpdatedState(onMove); val let by rememberUpdatedState(onLet)
    Box(
        Modifier.offset { IntOffset((at.x - if (start) touch * 0.7f else touch * 0.3f).roundToInt(), (at.y - touch * 0.1f).roundToInt()) }.size(HANDLE_TOUCH)
            .semantics { contentDescription = label }
            .pointerInput(Unit) {
                var finger = Offset.Zero
                // From under the word to the middle of its line.
                var up = 0f
                detectDragGestures(
                    onDragStart = { finger = place; up = half.toPx(); take() }, onDragEnd = { let() }, onDragCancel = { let() }
                ) { change, by -> change.consume(); finger += by; move(finger.copy(y = finger.y - up)) }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        Box(Modifier.padding(top = 4.dp).size(20.dp).clip(SlothShapes.Round).background(Color(MarkColour.BLUE.ink.onLight)).border(2.dp, Color.White, SlothShapes.Round))
    }
}

/** What to do with the words, close to them and never over them if it can be helped. */
@Composable
internal fun BoxScope.PickMenu(boxes: List<PageBox>, pageW: Int, pageH: Int, actions: PickActions) {
    val all = boxes.reduceOrNull(PageBox::plus) ?: return
    val d = LocalDensity.current
    val gap = with(d) { 10.dp.roundToPx() }; val under = with(d) { 40.dp.roundToPx() }
    Box(
        Modifier.align(Alignment.TopStart).offset { IntOffset((all.l * pageW).roundToInt(), (all.t * pageH).roundToInt()) }
            .size(with(d) { ((all.r - all.l) * pageW).toDp() }, with(d) { ((all.b - all.t) * pageH).toDp() })
    ) {
        Popup(popupPositionProvider = remember(gap, under) { Beside(gap, under) }) { PickMenuBody(actions) }
    }
}

private class Beside(private val gap: Int, private val under: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(gap, maxOf(gap, windowSize.width - popupContentSize.width - gap))
        val over = anchorBounds.top - popupContentSize.height - gap
        val below = anchorBounds.bottom + under
        val y = when {
            over >= gap * 6 -> over
            below + popupContentSize.height <= windowSize.height - gap -> below
            // Picked from top to bottom of the screen: in the middle of it.
            else -> (windowSize.height - popupContentSize.height) / 2
        }
        return IntOffset(x, y)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickMenuBody(a: PickActions) {
    FlowRow(
        Modifier.widthIn(max = 460.dp).shadow(8.dp, SlothShapes.Card).clip(SlothShapes.Card).background(P.Elevated).border(1.dp, P.Border, SlothShapes.Card).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp), itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MarkColour.entries.forEach { c ->
                Box(
                    Modifier.size(44.dp).clip(SlothShapes.Round).clickable(role = Role.Button) { a.onColour(c) }
                        .semantics { contentDescription = if (a.colour == null) "Highlight in ${c.label.lowercase()}" else if (a.colour == c) "${c.label}, its colour now" else "Make it ${c.label.lowercase()}" },
                    contentAlignment = Alignment.Center
                ) { Box(Modifier.size(24.dp).clip(SlothShapes.Round).background(Color(c.argb)).then(if (a.colour == c) Modifier.border(2.dp, P.Text, SlothShapes.Round) else Modifier)) }
            }
        }
        SlothLink("Quote to Notes", onClick = a.onQuote)
        SlothLink("Ask", onClick = a.onAsk)
        SlothLink("Copy", onClick = a.onCopy)
        a.onRemove?.let { SlothLink("Remove", onClick = it) }
    }
}

/** (3.1) Everything of yours on the paper, by page: highlights, what you've quoted to Notes, and the pages you've written on. */
@Composable
internal fun PaperNotesList(
    marks: List<PaperMark>, quotes: List<Note>, written: List<Int>, modifier: Modifier,
    onPage: (Int) -> Unit, onNote: (Note) -> Unit, onClose: () -> Unit
) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("On this paper", color = P.Text, style = SlothType.Heading, modifier = Modifier.weight(1f).semantics { heading() })
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = "Close the list", tint = P.Muted) }
        }
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 24.dp)) {
            if (marks.isEmpty() && quotes.isEmpty() && written.isEmpty()) item {
                Text("Press and hold a word, and drag over the ones you want: highlight them, quote them to Notes, ask about them, or copy them.", color = P.Muted, style = SlothType.Body, modifier = Modifier.padding(8.dp))
            }
            if (marks.isNotEmpty()) item { SectionLabel("Highlights · ${marks.size}", Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp)) }
            items(marks, key = { it.id }) { m -> Passage(m.text, PaperMarks.pageLabel(m.page), Color(m.colour.argb), "Go to it") { onPage(m.page) } }
            if (quotes.isNotEmpty()) item { SectionLabel("Quoted to Notes · ${quotes.size}", Modifier.padding(start = 8.dp, top = 14.dp, bottom = 4.dp)) }
            items(quotes, key = { "n:" + it.id }) { n -> Passage(n.quote.ifBlank { n.text }, n.source?.page.orEmpty(), P.Control, "Open the note") { onNote(n) } }
            if (written.isNotEmpty()) item { SectionLabel("Written on", Modifier.padding(start = 8.dp, top = 14.dp, bottom = 4.dp)) }
            items(written, key = { "w:$it" }) { p ->
                Text("Page ${p + 1}", color = P.Text, style = SlothType.Body, modifier = Modifier.fillMaxWidth().clip(SlothShapes.Row).clickable(role = Role.Button) { onPage(p) }.padding(horizontal = 8.dp, vertical = 12.dp))
            }
        }
    }
}

@Composable
private fun Passage(words: String, page: String, colour: Color, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Row).clickable(role = Role.Button, onClickLabel = action, onClick = onClick).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.padding(top = 3.dp).width(4.dp).height(34.dp).clip(SlothShapes.Round).background(colour))
        Column(Modifier.weight(1f)) {
            Text(words, color = P.Text, style = SlothType.Small.copy(fontStyle = FontStyle.Italic), maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (page.isNotEmpty()) Text(page, color = P.Faint, style = SlothType.Small)
        }
    }
}

private val HANDLE_TOUCH = 44.dp
