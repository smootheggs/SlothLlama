package app.localmind.assistant.ui.suggest

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.suggest.DoneForYou
import app.localmind.assistant.domain.books.UserShelf
import app.localmind.assistant.domain.suggest.FilePapers
import app.localmind.assistant.domain.suggest.HowOften
import app.localmind.assistant.domain.suggest.ReadingCards
import app.localmind.assistant.domain.suggest.SuggestRoom
import app.localmind.assistant.domain.suggest.Suggestion
import app.localmind.assistant.domain.suggest.TagNotes
import app.localmind.assistant.domain.suggest.WordCards
import app.localmind.assistant.ui.common.ConfirmDialog
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.Segments
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.Toggle
import app.localmind.assistant.ui.common.WhileShown
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType

/**
 * (3.1.1) Suggestions: what the assistant could do for you, each waiting for your tap, and what it has done, each with
 * Undo. Wide, the two stand side by side; narrow, one above the other. Cards are shown before any is made ([DraftCards]).
 */
@Composable
fun SuggestScreen(viewModel: SuggestViewModel, onBack: () -> Unit) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    draft?.let { return DraftCards(it, viewModel) }
    WhileShown { viewModel.opened() }
    val found by viewModel.found.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    var settings by rememberSaveable { mutableStateOf(false) }
    var only by rememberSaveable { mutableStateOf<SuggestRoom?>(null) }
    var undoing by remember { mutableStateOf<Pair<DoneForYou, Int>?>(null) }

    val all = found.orEmpty()
    val rooms = SuggestRoom.entries.filter { r -> all.any { it.room == r } }
    val shown = all.filter { only == null || only !in rooms || it.room == only }

    Column(Modifier.fillMaxSize().background(P.Canvas)) {
        SlothTopBar("Suggestions", onBack, subtitle = "Nothing happens until you tap") {
            IconButton(onClick = { settings = true }) { Icon(Icons.Outlined.Settings, contentDescription = "What may be suggested", tint = P.Muted) }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = room().wide
            val side = if (wide) 24.dp else 16.dp
            fun LazyListScope.offers() {
                if (rooms.size > 1) item(key = "rooms") { Rooms(all, rooms, only) { only = it } }
                if (found != null && shown.isEmpty()) item(key = "none") { Nothing(state.off.size == SuggestRoom.entries.size) }
                items(shown, key = { it.id }, contentType = { it.room }) { s -> Offer(s, shelves, viewModel, Modifier.animateItem()) }
            }
            fun LazyListScope.done() {
                item(key = "done") { SectionLabel("Done for you", Modifier.widthIn(max = WIDEST).fillMaxWidth().padding(top = if (wide) 0.dp else 12.dp).semantics { heading() }) }
                if (state.done.isEmpty()) item(key = "none done") { Text("What you say yes to is listed here, with Undo.", color = P.Faint, style = SlothType.Small, modifier = Modifier.widthIn(max = WIDEST).fillMaxWidth()) }
                items(state.done, key = { it.id }) { d -> Done(d, viewModel, Modifier.animateItem()) { n -> if (n > 0) undoing = d to n else viewModel.undo(d) } }
            }
            if (wide) Row(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(side), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { offers() }
                VerticalDivider(color = P.Border)
                LazyColumn(Modifier.width(320.dp).fillMaxHeight(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { done() }
            } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(side), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { offers(); done() }
        }
    }

    if (settings) AlertDialog(
        onDismissRequest = { settings = false }, containerColor = P.Elevated,
        title = { Text("What may be suggested", color = P.Text, style = SlothType.Title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SuggestRoom.entries.forEach { r -> Toggle("${r.label}: ${r.about.replaceFirstChar { it.lowercase() }}", r !in state.off) { viewModel.setOn(r, it) } }
                SectionLabel("Mention new ones on Today", Modifier.padding(top = 12.dp, bottom = 4.dp))
                Segments(HowOften.entries.map { it.label }, state.often.ordinal, Modifier.fillMaxWidth()) { viewModel.setOften(HowOften.entries[it]) }
                Text("Worked out on this tablet from your own shelves, tags, highlights and chats. Locked notes and chats are never looked at.", color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(top = 12.dp))
            }
        },
        confirmButton = { SlothLink("Done") { settings = false } }
    )
    undoing?.let { (d, n) ->
        ConfirmDialog(
            "Undo this?", "You've reviewed ${if (n == 1) "1 of these cards" else "$n of these cards"} since. Undo deletes the cards and what you've learned of them.", "Delete the cards",
            onDismiss = { undoing = null }
        ) { undoing = null; viewModel.undo(d) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Rooms(all: List<Suggestion>, rooms: List<SuggestRoom>, only: SuggestRoom?, onPick: (SuggestRoom?) -> Unit) {
    FlowRow(Modifier.widthIn(max = WIDEST).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SlothChip("All ${all.size}", on = only == null || only !in rooms) { onPick(null) }
        rooms.forEach { r -> SlothChip("${r.label} ${all.count { it.room == r }}", on = only == r) { onPick(r) } }
    }
}

@Composable
private fun Nothing(off: Boolean) {
    Column(Modifier.widthIn(max = WIDEST).fillMaxWidth().padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (off) "Suggestions are off" else "Nothing to suggest now", color = P.Text, style = SlothType.Title)
        Text(
            if (off) "The gear above turns them on, one room at a time."
            else "They come from what you do: three passages highlighted or quoted from one paper or page, new words from a tutor, papers on no shelf once your shelves have a few, and notes without the tag their neighbours have.",
            color = P.Muted, style = SlothType.Body
        )
    }
}

/** One suggestion: what, why, and your answer. Change opens what's in it, to leave some out or to choose another shelf. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Offer(s: Suggestion, shelves: List<UserShelf>, vm: SuggestViewModel, modifier: Modifier) {
    var open by rememberSaveable(s.id) { mutableStateOf(false) }
    // What's in it may change while the page is open: yours are kept by name.
    var without by rememberSaveable(s.id) { mutableStateOf(listOf<String>()) }
    var moved by rememberSaveable(s.id) { mutableStateOf(mapOf<String, String>()) }
    Column(
        modifier.widthIn(max = WIDEST).fillMaxWidth().clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(s.title, color = P.Text, style = SlothType.Heading, modifier = Modifier.weight(1f).semantics { heading() })
            Text(s.room.label, color = P.Faint, style = SlothType.Small)
        }
        Text(s.why, color = P.Muted, style = SlothType.Body)
        val filed = (s as? FilePapers)?.papers.orEmpty().map { f -> shelves.firstOrNull { it.id == moved[f.book] }?.let { f.copy(shelf = it.id, shelfName = it.name) } ?: f }
        if (open) when (s) {
            is FilePapers -> filed.forEach { f ->
                Included(f.title, f.book !in without, { on -> without = if (on) without - f.book else without + f.book }) { ShelfPicker(f.shelfName, f.title, shelves) { moved = moved + (f.book to it.id) } }
            }
            is TagNotes -> s.notes.forEach { n -> Included(n.title, n.id !in without, { on -> without = if (on) without - n.id else without + n.id }) }
            else -> Unit
        }
        // What you left out is offered again on its own, and afresh.
        fun afresh() { open = false; without = emptyList(); moved = emptyMap() }
        FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (s) {
                is FilePapers -> SlothButton("Do it", primary = true, enabled = filed.any { it.book !in without }) { vm.file(filed.filter { it.book !in without }); afresh() }
                is TagNotes -> SlothButton("Do it", primary = true, enabled = s.notes.any { it.id !in without }) { vm.tag(s.tag, s.notes.map { it.id }.filter { it !in without }); afresh() }
                is ReadingCards -> SlothButton("Show me the cards", primary = true) { vm.show(s) }
                is WordCards -> SlothButton("Show me the cards", primary = true) { vm.show(s) }
            }
            if (s is FilePapers || s is TagNotes) SlothButton(if (open) "Close" else "Change") { open = !open }
            SlothButton("Not now") { vm.notNow(s) }
        }
    }
}

@Composable
private fun Included(name: String, on: Boolean, onChange: (Boolean) -> Unit, beside: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).clip(SlothShapes.Row).toggleable(on, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Tick(on)
            Text(name, color = if (on) P.Text else P.Muted, style = SlothType.Body, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        beside()
    }
}

@Composable
internal fun Tick(on: Boolean) = Checkbox(
    checked = on, onCheckedChange = null, modifier = Modifier.size(24.dp),
    colors = CheckboxDefaults.colors(checkedColor = P.Accent, uncheckedColor = P.Control, checkmarkColor = P.OnAccent)
)

@Composable
private fun ShelfPicker(name: String, paper: String, shelves: List<UserShelf>, onPick: (UserShelf) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            "$name ▾", color = P.Accent, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 160.dp).clip(SlothShapes.Row).clickable(role = Role.Button, onClickLabel = "Choose another shelf for $paper") { open = true }.padding(horizontal = 10.dp, vertical = 14.dp)
        )
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = P.Elevated) {
            shelves.forEach { s -> DropdownMenuItem(text = { Text(s.name, color = if (s.name == name) P.Accent else P.Text, style = SlothType.Body) }, onClick = { open = false; onPick(s) }) }
        }
    }
}

@Composable
private fun Done(d: DoneForYou, vm: SuggestViewModel, modifier: Modifier, onUndo: (Int) -> Unit) {
    val reviewed by produceState(0, d.id) { value = vm.reviewed(d) }
    Row(modifier.widthIn(max = WIDEST).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(d.said, color = P.Text, style = SlothType.Body)
            Text(ago(d.at), color = P.Faint, style = SlothType.Small)
        }
        SlothLink("Undo") { onUndo(reviewed) }
    }
}

private fun ago(at: Long): String = System.currentTimeMillis().let { now ->
    if (now - at < android.text.format.DateUtils.MINUTE_IN_MILLIS) "just now"
    else android.text.format.DateUtils.getRelativeTimeSpanString(at, now, android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()
}

private val WIDEST = 720.dp
