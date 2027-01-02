package app.localmind.assistant.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteCopy
import app.localmind.assistant.domain.notes.NoteHistory
import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.domain.notes.TextDiff
import app.localmind.assistant.ui.common.ConfirmDialog
import app.localmind.assistant.ui.common.LockStrip
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.rememberUnlocker
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date

/** What a note is called in a list: its day, its first line, where it's from, or that it's by hand. */
internal fun nameOf(n: Note): String = DayNotes.dayOf(n.id)?.let(DayNotes::title) ?: NoteLinks.title(n).ifBlank { n.source?.label.orEmpty() }
    .ifBlank { if (n.handwritten) "Handwritten note" else n.quote.ifBlank { n.checklist.firstOrNull()?.text.orEmpty() } }.take(120).ifBlank { "A note" }

/**
 * (3.0.7) The open note's earlier copies. Pick one to see it against the note as it is now, and bring it back. Side by
 * side on a wide page; otherwise the list, then the copy.
 */
@Composable
internal fun NoteHistoryPage(note: Note, wide: Boolean, viewModel: NotesViewModel, onClose: () -> Unit) {
    val copies by produceState<List<NoteCopy>?>(null, note.id, note.updatedAt) { value = viewModel.copies(note.id).orEmpty() }
    var pickedAt by rememberSaveable { mutableStateOf<Long?>(null) }
    val all = copies
    val picked = all?.firstOrNull { it.at == pickedAt } ?: if (wide) all?.firstOrNull() else null
    val back: () -> Unit = { if (!wide && picked != null) pickedAt = null else onClose() }
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize()) {
        SlothTopBar(title = "History", subtitle = nameOf(note), onBack = back) {
            if (picked != null) SlothButton("Restore this copy", primary = true) { viewModel.bringBack(picked); onClose() }
        }
        if (Locks.isLocked(Locks.Kind.NOTE, note.id)) LockStrip(onLockNow = viewModel::lockNow)
        when {
            all == null -> Unit
            all.isEmpty() -> Text(
                "No earlier copies yet. One is kept when you change a note you'd left alone, every ten minutes or so while you write, and before a lot of it goes.",
                color = P.Muted, style = SlothType.Body, modifier = Modifier.padding(20.dp).widthIn(max = 560.dp)
            )
            wide -> Row(Modifier.fillMaxSize()) {
                CopyList(all, picked, Modifier.width(280.dp).fillMaxHeight()) { pickedAt = it.at }
                VerticalDivider(color = P.Border)
                picked?.let { key(it.at) { CopyText(it, note, Modifier.weight(1f).fillMaxHeight()) } }
            }
            picked != null -> CopyText(picked, note, Modifier.fillMaxSize())
            else -> CopyList(all, null, Modifier.fillMaxSize()) { pickedAt = it.at }
        }
    }
}

@Composable
private fun CopyList(copies: List<NoteCopy>, picked: NoteCopy?, modifier: Modifier, onPick: (NoteCopy) -> Unit) {
    val date = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val time = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    fun day(at: Long) = when (daysAgo(at)) { 0L -> "Today"; 1L -> "Yesterday"; else -> date.format(Date(at)) }
    val said by produceState(emptyList<String>(), copies) { value = withContext(Dispatchers.Default) { copies.mapIndexed { i, c -> NoteHistory.summary(c, copies.getOrNull(i + 1)) } } }
    LazyColumn(modifier, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 24.dp)) {
        itemsIndexed(copies, key = { _, c -> c.at }) { i, c ->
            if (i == 0 || day(copies[i - 1].at) != day(c.at)) SectionLabel(day(c.at), Modifier.padding(start = 12.dp, top = 14.dp, bottom = 4.dp))
            val on = c === picked
            Column(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(SlothShapes.Row).background(if (on) P.AccentSoft else P.Canvas)
                    .clickable(role = Role.Button) { onPick(c) }.semantics(mergeDescendants = true) { selected = on }.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(time.format(Date(c.at)), color = P.Text, style = SlothType.Body)
                Text(listOf(said.getOrNull(i).orEmpty(), c.why).filter { it.isNotEmpty() }.joinToString(" · "), color = P.Faint, style = SlothType.Small)
            }
        }
        item { Text("${copies.size} kept, of ${NoteHistory.MAX_COPIES} at most", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(start = 12.dp, top = 14.dp)) }
    }
}

/** [copy]'s words, with what the note has now and it didn't struck through. */
@Composable
private fun CopyText(copy: NoteCopy, note: Note, modifier: Modifier) {
    val pieces by produceState<List<TextDiff.Piece>?>(null, copy, note) { value = withContext(Dispatchers.Default) { TextDiff.of(copy.plain, NoteHistory.copyOf(note).plain) } }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val all = pieces ?: return@Column
            SelectionContainer {
                Text(
                    buildAnnotatedString {
                        all.forEach { p ->
                            when (p.of) {
                                TextDiff.In.BOTH -> append(p.text)
                                TextDiff.In.FIRST -> withStyle(SpanStyle(background = P.AccentSoft, textDecoration = TextDecoration.Underline)) { append(p.text) }
                                TextDiff.In.SECOND -> withStyle(SpanStyle(color = P.Danger, background = P.DangerSoft, textDecoration = TextDecoration.LineThrough)) { append(p.text) }
                            }
                        }
                    },
                    color = P.Text, style = SlothType.Body.copy(lineHeight = SlothType.Heading.lineHeight)
                )
            }
            Text(
                if (all.all { it.of == TextDiff.In.BOTH }) "The same words as the note has now."
                else "Underlined: in this copy, not in the note now. Struck through: in the note now, not in this copy.",
                color = P.Faint, style = SlothType.Small
            )
        }
    }
}

/** (3.0.7) Deleted notes, for thirty days. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecentlyDeletedPage(viewModel: NotesViewModel, onClose: () -> Unit) {
    val gone by viewModel.gone.collectAsStateWithLifecycle()
    val locks by Locks.status.collectAsStateWithLifecycle()
    val locked = locks.gone(Locks.Kind.NOTE)
    val inkChanged by viewModel.inkChanged.collectAsStateWithLifecycle()
    val unlocker = rememberUnlocker()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf<String?>(null) }
    val now = System.currentTimeMillis()
    val date = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    fun whenGone(at: Long): String {
        val left = NoteHistory.daysLeft(at, now)
        return (if (daysAgo(at) == 0L) "deleted today" else "deleted ${date.format(Date(at))}") + " · $left ${if (left == 1) "day" else "days"} left"
    }
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize()) {
        SlothTopBar(title = "Recently deleted", subtitle = (gone.size + locked.size).let { "$it ${if (it == 1) "note" else "notes"}" }, onBack = onClose) {
            if (gone.isNotEmpty() || locked.isNotEmpty()) IconButton(onClick = { asking = ALL }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete them all now", tint = P.Muted) }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = 760.dp).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text(
                        if (gone.isEmpty() && locked.isEmpty()) "Nothing here. A note you delete waits here for ${NoteHistory.DAYS} days."
                        else "Kept for ${NoteHistory.DAYS} days, then gone for good. Not searched, and no chat reads them. Put back, a note returns to your other devices too.",
                        color = P.Muted, style = SlothType.Small
                    )
                }
                items(locked, key = { it.id }) { item ->
                    GoneCard(locks.titleOf(item), "Locked · " + whenGone(item.goneAt), locked = true, open = open == item.id, onOpen = { open = if (open == item.id) null else item.id }, body = {}) {
                        SlothButton("Put back", primary = true) { unlocker.unlock("Put back a locked note") { viewModel.putBack(item.id) } }
                        SlothButton("Delete now") { asking = item.id }
                    }
                }
                items(gone, key = { it.note.id }) { g ->
                    GoneCard(nameOf(g.note), whenGone(g.at), locked = false, open = open == g.note.id, onOpen = { open = if (open == g.note.id) null else g.note.id }, body = {
                        if (g.note.handwritten) HandwritingPreview(g.note, viewModel::inkPicture, inkChanged)
                        if (!g.note.handwritten || g.note.text.isNotBlank()) Text(g.note.plain.take(PREVIEW), color = P.Text, style = SlothType.Body, maxLines = 14, overflow = TextOverflow.Ellipsis)
                    }) {
                        SlothButton("Put back", primary = true) { viewModel.putBack(g.note.id) }
                        SlothButton("Delete now") { asking = g.note.id }
                    }
                }
            }
        }
    }
    asking?.let { key ->
        ConfirmDialog(
            title = if (key == ALL) "Delete them all now?" else "Delete it now?",
            text = "This can't be undone. Handwriting and earlier copies go too.", confirm = "Delete", onDismiss = { asking = null }
        ) { asking = null; if (key == ALL) viewModel.forgetAll() else viewModel.forget(key) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoneCard(title: String, about: String, locked: Boolean, open: Boolean, onOpen: () -> Unit, body: @Composable () -> Unit, actions: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card)
            .clickable(role = Role.Button, onClickLabel = if (open) "Close" else "Show it", onClick = onOpen).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (locked) Icon(Icons.Outlined.Lock, contentDescription = null, tint = P.Warning, modifier = Modifier.size(16.dp))
            Text(title, color = P.Text, style = SlothType.Heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(about, color = P.Faint, style = SlothType.Small)
        if (open) {
            body()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}

private fun daysAgo(at: Long): Long = ChronoUnit.DAYS.between(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate(), LocalDate.now())

private const val ALL = "*"
private const val PREVIEW = 1_500
