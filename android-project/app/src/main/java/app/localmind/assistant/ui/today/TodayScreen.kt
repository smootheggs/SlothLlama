package app.localmind.assistant.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.write.Markup
import app.localmind.assistant.ui.common.Place
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import java.time.LocalDate

/** What the Today page shows, gathered by [TodayRoute] and drawn by [TodayPage]. */
data class TodayState(
    val day: LocalDate,
    val note: Note? = null,
    /** Today's note is locked: it's said, never shown. */
    val noteLocked: Boolean = false,
    val cards: Cards = Cards(),
    /** The document you last wrote in; null with nothing in Write. */
    val writing: Writing? = null,
    /** What you last had open to read; null with nothing part-read. */
    val reading: Reading? = null,
    /** Null when there's no Lobster and no paper. */
    val lobster: Lobster? = null,
    /** (3.1.1) What the assistant could do for you, by name. */
    val suggested: List<String> = emptyList()
) {
    data class Cards(val due: Int = 0, val minutes: Int = 0, val byLanguage: List<Pair<String, Int>> = emptyList(), val any: Boolean = false)
    data class Writing(val title: String, val project: String, val written: Int, val goal: Int)
    data class Reading(val title: String, val where: String, val detail: String, val open: String, val kind: String)
    /** [titles] came from outside: shown as titles, nothing more. */
    data class Lobster(val count: Int, val titles: List<String>, val unread: Int, val read: String)
}

/** What can be done on the Today page. */
class TodayActions(
    val ask: () -> Unit = {},
    val suggestions: () -> Unit = {},
    val openNote: () -> Unit = {},
    val tick: (Int, CheckItem, Boolean) -> Unit = { _, _, _ -> },
    /** False when the list is full, so what was typed stays in the box. */
    val add: (String) -> Boolean = { true },
    val cards: () -> Unit = {},
    val write: () -> Unit = {},
    val read: () -> Unit = {},
    val lobster: () -> Unit = {}
)

/**
 * (3.0.4) Today: what's waiting, on one page. Your note for the day, with what earlier days left unticked; the
 * cards due; the writing goal; where you are in your reading; and what the Lobster brought. Each tile opens its
 * own page where you left it. On a wide page the note stands beside the rest, on a narrower one above it, and on
 * a phone everything is in one column.
 */
@Composable
fun TodayPage(s: TodayState, a: TodayActions) {
    BoxWithConstraints(Modifier.fillMaxSize().background(P.Canvas).statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        val r = room()
        val side = when {
            r.wide -> 40.dp
            r.phone -> 16.dp
            else -> 24.dp
        }
        val page = maxHeight
        Column(
            Modifier.widthIn(max = PAGE_MAX).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = side, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Place.TODAY.label, color = P.Text, style = SlothType.Display, maxLines = 1, modifier = Modifier.semantics { heading() })
                    Text(DayNotes.title(s.day), color = P.Muted, style = SlothType.Small)
                }
                SlothLink("Ask my tablet", onClick = a.ask)
            }
            if (s.suggested.isNotEmpty()) SuggestedStrip(s.suggested, a.suggestions)
            val tiles: List<@Composable (Modifier) -> Unit> = listOfNotNull(
                { m -> CardsTile(s.cards, m, a.cards) },
                { m -> WritingTile(s.writing, m, a.write) },
                { m -> ReadingTile(s.reading, m, a.read) },
                s.lobster?.let { l -> { m -> LobsterTile(l, m, a.lobster) } }
            )
            when {
                r.wide -> Row(
                    // As tall as the page has room for, or as its words need.
                    Modifier.fillMaxWidth().heightIn(min = (page - HEADER).coerceIn(0.dp, TALLEST)).height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NoteTile(s, a, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.weight(1.3f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        tiles.chunked(2).forEach { PairOf(it, Modifier.weight(1f)) }
                    }
                }
                r == app.localmind.assistant.ui.common.Room.PHONE -> {
                    NoteTile(s, a, Modifier.fillMaxWidth())
                    tiles.forEach { it(Modifier.fillMaxWidth()) }
                }
                else -> {
                    NoteTile(s, a, Modifier.fillMaxWidth())
                    tiles.chunked(2).forEach { PairOf(it, Modifier.height(IntrinsicSize.Min).heightIn(min = TILE_MIN)) }
                }
            }
            // Nothing new to mention: the page is still here to go to.
            if (s.suggested.isEmpty()) SlothLink("Suggestions", onClick = a.suggestions)
        }
    }
}

/** (3.1.1) One line: how many suggestions wait, and the first of them. */
@Composable
private fun SuggestedStrip(titles: List<String>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card)
            .clickable(role = Role.Button, onClickLabel = "See them", onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(if (titles.size == 1) "1 suggestion" else "${titles.size} suggestions", color = P.Accent, style = SlothType.Section, maxLines = 1)
        Text(titles.joinToString(" · "), color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

/** Two tiles side by side, as tall as each other; one on its own takes the row. */
@Composable
private fun PairOf(pair: List<@Composable (Modifier) -> Unit>, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        pair.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
    }
}

/** A tile: its name, what it's from, its words, and where a tap goes, at the foot. */
@Composable
private fun Tile(title: String, from: String, go: String, modifier: Modifier, onClick: () -> Unit, fromColor: Color = P.Faint, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card)
            .clickable(role = Role.Button, onClickLabel = go, onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = P.Muted, style = SlothType.Section, maxLines = 1, modifier = Modifier.weight(1f))
            Text(from, color = fromColor, style = SlothType.Small, maxLines = 1)
        }
        content()
        Spacer(Modifier.weight(1f))
        Text(go, color = P.Accent, style = SlothType.Small, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Line(text: String, color: Color = P.Text, max: Int = 2) =
    Text(text, color = color, style = SlothType.Body, maxLines = max, overflow = TextOverflow.Ellipsis)

@Composable
private fun Quiet(text: String, max: Int = 2) = Text(text, color = P.Muted, style = SlothType.Small, maxLines = max, overflow = TextOverflow.Ellipsis)

@Composable
private fun CardsTile(c: TodayState.Cards, modifier: Modifier, onClick: () -> Unit) {
    val go = when {
        c.due > 0 -> "Start · about ${c.minutes} min"
        c.any -> "Open Flashcards"
        else -> "Make your first card"
    }
    Tile("Cards due", "Flashcards", go, modifier, onClick) {
        if (c.due > 0) {
            Text("${c.due}", color = P.Text, style = SlothType.Display)
            if (c.byLanguage.size > 1) Quiet(c.byLanguage.joinToString(" · ") { (name, n) -> "$name $n" })
            else c.byLanguage.firstOrNull()?.let { Quiet(it.first) }
        } else Line(if (c.any) "None left today" else "No cards yet", P.Muted)
    }
}

@Composable
private fun WritingTile(w: TodayState.Writing?, modifier: Modifier, onClick: () -> Unit) {
    Tile("Writing", "Write", if (w == null) "Open Write" else "Carry on where you stopped", modifier, onClick) {
        if (w == null) return@Tile Line("Nothing started", P.Muted)
        Line(w.title)
        if (w.project != w.title) Quiet(w.project, 1)
        if (w.goal > 0) {
            Quiet("%,d of %,d words today".format(w.written.coerceAtLeast(0), w.goal))
            val part = (w.written.toFloat() / w.goal).coerceIn(0f, 1f)
            LinearProgressIndicator(progress = { part }, color = P.Accent, trackColor = P.Control, gapSize = 0.dp, drawStopIndicator = {}, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
        } else Quiet(if (w.written > 0) "%,d words today".format(w.written) else "No words yet today")
    }
}

@Composable
private fun ReadingTile(r: TodayState.Reading?, modifier: Modifier, onClick: () -> Unit) {
    Tile("Reading", r?.kind ?: "Library", r?.open ?: "Open the Library", modifier, onClick) {
        if (r == null) return@Tile Line("Nothing part-read", P.Muted)
        Line(r.title)
        Quiet(r.where)
        if (r.detail.isNotEmpty()) Quiet(r.detail)
    }
}

@Composable
private fun LobsterTile(l: TodayState.Lobster, modifier: Modifier, onClick: () -> Unit) {
    val new = l.count + l.unread
    Tile("From the Lobster", if (new > 0) "$new new" else "", l.read, modifier, onClick, fromColor = P.Lobster) {
        l.titles.forEach { Line(it, max = 1) }
        if (l.count > l.titles.size) Quiet("and ${l.count - l.titles.size} more")
        if (l.unread > 0) Quiet("The Sloth Express · ${if (l.unread == 1) "1 story" else "${l.unread} stories"} unread")
        if (new == 0) Line("Nothing new", P.Muted)
    }
}

/** Today's note: its list, to tick and add to here, and the first of its words. */
@Composable
private fun NoteTile(s: TodayState, a: TodayActions, modifier: Modifier) {
    Column(
        modifier.clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card).padding(top = 16.dp, bottom = 4.dp)
    ) {
        val items = s.note?.checklist.orEmpty()
        val left = items.count { !it.done }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Today's note", color = P.Muted, style = SlothType.Section, maxLines = 1, modifier = Modifier.weight(1f))
            if (items.isNotEmpty()) Text(if (left == 0) "All done" else "$left to do", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(end = 6.dp))
        }
        if (s.noteLocked) {
            Text("It's locked. Open Notes to unlock it.", color = P.Muted, style = SlothType.Body, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            Spacer(Modifier.weight(1f))
            SlothLink("Open Notes", Modifier.padding(start = 10.dp), a.openNote)
            return@Column
        }
        items.take(SHOWN).forEachIndexed { i, item -> Item(item, s.day) { on -> a.tick(i, item, on) } }
        if (items.size > SHOWN) Text("and ${items.size - SHOWN} more in the note", color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        AddBox(a.add)
        s.note?.text?.takeIf { it.isNotBlank() }?.let {
            Text(Markup.plain(it.trim()), color = P.Muted, style = SlothType.Body, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
        Spacer(Modifier.weight(1f))
        SlothLink("Open today's note", Modifier.padding(start = 10.dp), a.openNote)
    }
}

@Composable
private fun Item(item: CheckItem, day: LocalDate, onTick: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).toggleable(item.done, role = Role.Checkbox, onValueChange = onTick).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Checkbox(
            checked = item.done, onCheckedChange = null, modifier = Modifier.size(24.dp),
            colors = CheckboxDefaults.colors(checkedColor = P.Accent, uncheckedColor = P.Control, checkmarkColor = P.OnAccent)
        )
        Text(
            item.text, color = if (item.done) P.Muted else P.Text, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            style = SlothType.Body.copy(textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None)
        )
        DayNotes.since(item.from, day)?.let { Text("from $it", color = P.Faint, style = SlothType.Small, maxLines = 1) }
    }
}

/** A line to add to today's list; Done on the keyboard adds it and leaves you there for the next. */
@Composable
private fun AddBox(onAdd: (String) -> Boolean) {
    var text by rememberSaveable { mutableStateOf("") }
    val add = { if (onAdd(text)) text = "" }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.Add, contentDescription = null, tint = P.Faint, modifier = Modifier.size(24.dp))
        BasicTextField(
            value = text, onValueChange = { text = it.replace('\n', ' ').take(NoteRules.MAX_ITEM) },
            singleLine = true, textStyle = SlothType.Body.copy(color = P.Text), cursorBrush = SolidColor(P.Accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add() }),
            modifier = Modifier.weight(1f).semantics { contentDescription = ADD },
            decorationBox = { inner ->
                Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text(ADD, color = P.Faint, style = SlothType.Body)
                    inner()
                }
            }
        )
        if (text.isNotBlank()) SlothLink("Add", onClick = add) else Spacer(Modifier.width(48.dp))
    }
}

private const val ADD = "Add to today's list"

/** As many of the list as the page shows; the rest are in the note. */
private const val SHOWN = 12

/** What the title and the page's margins take. */
private val HEADER = 112.dp
private val TALLEST = 720.dp
private val TILE_MIN = 168.dp
private val PAGE_MAX = 1280.dp
