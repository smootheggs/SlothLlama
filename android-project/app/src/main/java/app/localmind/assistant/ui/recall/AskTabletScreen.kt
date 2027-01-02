package app.localmind.assistant.ui.recall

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.recall.RecallState
import app.localmind.assistant.domain.library.CitedLines
import app.localmind.assistant.domain.recall.Recall
import app.localmind.assistant.domain.recall.RecallPlace
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.domain.recall.RecallRef
import app.localmind.assistant.domain.recall.Recalled
import app.localmind.assistant.ui.chat.components.CitedNote
import app.localmind.assistant.ui.chat.components.MarkdownContent
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.SlothPanel
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.settings.ToggleRow
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.common.slidingRow
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import java.text.DateFormat
import java.util.Date
import app.localmind.assistant.ui.theme.SlothPalette as P

/** What the page can do, apart from how it's drawn. */
class AskTabletActions(
    val look: (RecallPlace?) -> Unit = {},
    val setOn: (RecallPlace, Boolean) -> Unit = { _, _ -> },
    val ask: (String) -> Unit = {},
    val stop: () -> Unit = {},
    val clear: () -> Unit = {},
    val clearRecent: () -> Unit = {},
    val saveAsNote: (AskedTurn) -> Unit = {},
    val openNote: (String) -> Unit = {},
    val carryOn: (AskedTurn) -> Unit = {},
    val open: (Recalled) -> Unit = {}
)

/** (3.0) One question across everything you keep, answered with its sources. */
@Composable
fun AskTabletScreen(viewModel: AskTabletViewModel, onBack: () -> Unit, onOpen: (Recalled) -> Unit) {
    val held by viewModel.held.collectAsStateWithLifecycle()
    val turns by viewModel.turns.collectAsStateWithLifecycle()
    val place by viewModel.place.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val byMeaning by viewModel.byMeaning.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.opened() }
    val actions = remember(viewModel, onOpen) {
        AskTabletActions(
            look = viewModel::look, setOn = viewModel::setOn, ask = viewModel::ask, stop = viewModel::stop, clear = viewModel::clear, clearRecent = viewModel::clearRecent,
            saveAsNote = viewModel::saveAsNote, carryOn = viewModel::carryOn, open = onOpen,
            openNote = { id -> onOpen(Recalled(RecallPlace.NOTES, RecallRef.OfNote(id), "", "", "", outside = false)) }
        )
    }
    AskTabletPage(held, turns, place, recent, byMeaning, actions, onBack)
}

@Composable
fun AskTabletPage(
    held: RecallState, turns: List<AskedTurn>, place: RecallPlace?, recent: List<String>, byMeaning: Boolean,
    actions: AskTabletActions, onBack: () -> Unit
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(P.Canvas)) {
        // (3.0.8) From Notes, or with Notes picked, it's your notes you're asking.
        val ofNotes = place == RecallPlace.NOTES
        SlothTopBar(title = if (ofNotes) "Ask your notes" else "Ask my tablet", subtitle = if (ofNotes) "Answers from your notes, on this tablet" else "Answers from what you keep, on this tablet", onBack = onBack) {
            if (turns.isNotEmpty()) SlothLink("Start over", onClick = actions.clear)
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreHoriz, contentDescription = "More", tint = P.Muted) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
                    DropdownMenuItem(text = { Text("Where it looks", color = P.Text) }, onClick = { menu = false; choosing = !choosing })
                }
            }
        }
        Places(held, place, actions.look)
        HorizontalDivider(color = P.Border)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val beside = room().wide && turns.lastOrNull()?.sources?.isNotEmpty() == true && !choosing
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    when {
                        choosing -> Choosing(held, byMeaning, actions, onDone = { choosing = false })
                        turns.isEmpty() -> Beginning(held, recent, byMeaning, place, actions)
                        else -> Turns(turns, held, sourcesBeside = beside, actions)
                    }
                }
                if (beside) {
                    val last = turns.last()
                    VerticalDivider(color = P.Border)
                    LazyColumn(Modifier.width(360.dp).fillMaxHeight(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { SectionLabel("Sources · ${last.sources.size}") }
                        itemsIndexed(last.sources) { i, s -> SourceCard(i + 1, s, cited(last, i + 1), actions.open) }
                    }
                }
            }
        }
        if (!choosing) Asking(turns, actions)
    }
}

/** Whether the answer cites source [n]; null while it isn't finished, or when it cites none. */
private fun cited(t: AskedTurn, n: Int): Boolean? {
    if (t.step != AskedTurn.Step.DONE) return null
    val all = t.checked.flatMap { it.cites }
    return if (all.isEmpty()) null else n in all
}

@Composable
private fun Places(held: RecallState, place: RecallPlace?, onLook: (RecallPlace?) -> Unit) {
    Row(Modifier.fillMaxWidth().slidingRow().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SlothChip("Everywhere", on = place == null) { onLook(null) }
        RecallPlace.entries.filter { (held.counts[it] ?: 0) > 0 || it == place }.forEach { p -> SlothChip(p.label, on = place == p) { onLook(p) } }
    }
}

@Composable
private fun Beginning(held: RecallState, recent: List<String>, byMeaning: Boolean, place: RecallPlace?, actions: AskTabletActions) {
    LazyColumn(Modifier.widthIn(max = PAGE).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SlothPanel {
                Text(
                    if (place == RecallPlace.NOTES) "Ask about anything you've written down: what you decided, what someone told you, when it was."
                    else "Ask about anything you've kept: what a paper said, what you decided, where you read something.", color = P.Text, style = SlothType.Body
                )
                Text(if (place == RecallPlace.NOTES) lookedIn(held) else holdings(held), color = P.Muted, style = SlothType.Small)
                Text("Each answer names its sources; a tap opens one where it lives. Nothing leaves the tablet.", color = P.Muted, style = SlothType.Small)
                Reading(held, byMeaning)
            }
        }
        if (recent.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Asked before", modifier = Modifier.weight(1f))
                    SlothLink("Clear", onClick = actions.clearRecent)
                }
            }
            itemsIndexed(recent) { _, q ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Row).clickable(role = Role.Button, onClickLabel = "Ask again") { actions.ask(q) }.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null, tint = P.Faint, modifier = Modifier.size(18.dp))
                    Text(q, color = P.Text, style = SlothType.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** "It looks in 214 notes. 2 locked notes aren't read.", or that it may not look in them. */
@Composable
internal fun lookedIn(held: RecallState, past: Boolean = false): String {
    if (RecallPlace.NOTES in held.off) return "Notes are switched off for it. To change that: ⋯, Where it looks."
    val locks by Locks.status.collectAsStateWithLifecycle()
    val n = held.counts[RecallPlace.NOTES] ?: 0; val locked = locks.of(Locks.Kind.NOTE).size
    val notes = "%,d %s".format(n, if (n == 1) "note" else "notes")
    return (if (past) "Looked in $notes." else "It looks in $notes.") + when (locked) {
        0 -> ""
        1 -> if (past) " One locked note wasn't read." else " One locked note isn't read."
        else -> if (past) " $locked locked notes weren't read." else " $locked locked notes aren't read."
    }
}

/** "312 notes, 14 papers, 6 books and 88 chats." */
internal fun holdings(held: RecallState): String {
    fun n(p: RecallPlace, one: String, many: String) = held.counts[p]?.takeIf { it > 0 }?.let { "%,d %s".format(it, if (it == 1) one else many) }
    val parts = listOfNotNull(
        n(RecallPlace.NOTES, "note", "notes"), n(RecallPlace.PAPERS, "paper", "papers"), n(RecallPlace.BOOKS, "book", "books"),
        n(RecallPlace.WRITE, "draft project", "draft projects"), n(RecallPlace.CHATS, "chat", "chats"), n(RecallPlace.SAVED, "saved page", "saved pages")
    )
    return when (parts.size) {
        0 -> "There's nothing to look in yet: it reads your notes, papers, books, drafts, chats and saved pages."
        1 -> "It looks in ${parts[0]}."
        else -> "It looks in ${parts.dropLast(1).joinToString(", ")} and ${parts.last()}."
    }
}

/** How well it can look: by meaning or by words alone, and how far it's got. */
@Composable
private fun Reading(held: RecallState, byMeaning: Boolean) {
    if (!byMeaning) Text("It finds by words alone for now. With a meaning model (Library → Search by meaning) it finds the same idea in other words too.", color = P.Faint, style = SlothType.Small)
    else if (held.toRead > held.read) Text("Read for meaning: %,d of %,d passages. The rest are found by their words meanwhile.".format(held.read, held.toRead), color = P.Faint, style = SlothType.Small)
}

@Composable
private fun Choosing(held: RecallState, byMeaning: Boolean, actions: AskTabletActions, onDone: () -> Unit) {
    LazyColumn(Modifier.widthIn(max = PAGE).fillMaxWidth(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Where it looks", modifier = Modifier.weight(1f))
                SlothLink("Done", onClick = onDone)
            }
        }
        itemsIndexed(RecallPlace.entries) { _, p ->
            ToggleRow(
                p.label,
                when (p) {
                    RecallPlace.NOTES -> "What you typed, quoted and listed"
                    RecallPlace.PAPERS -> "Papers in SlothBooks, and your cards about them"
                    RecallPlace.BOOKS -> "Library documents, your book cards and highlights"
                    RecallPlace.WRITE -> "Drafts that aren't marked private"
                    RecallPlace.CHATS -> "What you said and what the model answered"
                    RecallPlace.SAVED -> "Articles kept for later, always marked as outside"
                },
                p !in held.off
            ) { actions.setOn(p, it) }
        }
        item {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (held.privateProjects > 0) Text(
                    "${held.privateProjects} ${if (held.privateProjects == 1) "project in Write is" else "projects in Write are"} marked private, so ${if (held.privateProjects == 1) "it isn't" else "they aren't"} read. To change that, open one and switch Private off under Export and settings.",
                    color = P.Muted, style = SlothType.Small
                )
                Text("Anything you've locked is never read. What it's read is kept on this tablet, sealed if the rest is, and left out of backups.", color = P.Muted, style = SlothType.Small)
                Reading(held, byMeaning)
            }
        }
    }
}

@Composable
private fun Turns(turns: List<AskedTurn>, held: RecallState, sourcesBeside: Boolean, actions: AskTabletActions) {
    val list = rememberLazyListState()
    LaunchedEffect(turns.size) { list.animateScrollToItem(turns.lastIndex.coerceAtLeast(0)) }
    LazyColumn(Modifier.widthIn(max = PAGE).fillMaxWidth(), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        itemsIndexed(turns) { i, t -> Turn(t, held, showSources = !(sourcesBeside && i == turns.lastIndex), actions) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Turn(t: AskedTurn, held: RecallState, showSources: Boolean, actions: AskTabletActions) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            t.question, color = P.Text, style = SlothType.Body,
            modifier = Modifier.align(Alignment.End).widthIn(max = 520.dp).clip(SlothShapes.Card).background(P.AccentSoft).padding(horizontal = 14.dp, vertical = 10.dp)
        )
        when (t.step) {
            AskedTurn.Step.LOOKING -> Text("Looking through ${t.place?.label?.lowercase() ?: "what you keep"}…", color = P.Muted, style = SlothType.Body)
            AskedTurn.Step.NOTHING -> Text(
                t.error ?: ("Nothing ${if (t.place == null) "on the tablet" else "in ${t.place.label.lowercase()}"} seems to be about that, so the model wasn't asked: it would only have guessed. Try other words" + (if (t.place == null) "." else ", or look everywhere.")),
                color = P.Muted, style = SlothType.Body
            ).also { if (t.place == RecallPlace.NOTES) Text(lookedIn(held, past = true), color = P.Faint, style = SlothType.Small) }
            else -> {
                if (t.answer.isNotBlank()) {
                    val marked = remember(t.checked) { t.checked.filter { it.holds == false }.map(CitedLines.Checked::text) }
                    MarkdownContent(content = t.answer, marked = marked)
                } else if (t.step == AskedTurn.Step.WRITING) Text("Found ${t.sources.size}. Reading them…", color = P.Muted, style = SlothType.Body)
                t.error?.let { Text(if (t.answer.isBlank()) "$it What was found is ${if (showSources) "below" else "beside this"}." else it, color = P.Warning, style = SlothType.Small) }
                if (t.step == AskedTurn.Step.DONE && t.answer.isNotBlank()) {
                    val passages = remember(t.sources) { Recall.passages(t.sources) }
                    if (t.checked.any { it.holds != null }) CitedNote(t.checked, passages, t.question)
                    else Text("The answer names no source, so check it against what was found.", color = P.Warning, style = SlothType.Small)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (t.savedAs == null) SlothButton("Save as a note") { actions.saveAsNote(t) }
                        else SlothButton("Open the note") { actions.openNote(t.savedAs) }
                        SlothButton("Carry on in a chat") { actions.carryOn(t) }
                    }
                    // (3.0.8) Said of the whole answer, not only on the card it came from.
                    if (t.sources.withIndex().any { (i, s) -> s.outside && cited(t, i + 1) != false }) Text("Some of this is from outside (a page, a quote), so it stays marked so if you save it.", color = P.Warning, style = SlothType.Small)
                    if (t.place == RecallPlace.NOTES) Text(lookedIn(held, past = true), color = P.Faint, style = SlothType.Small)
                }
                if (showSources && t.sources.isNotEmpty()) {
                    SectionLabel("Sources · ${t.sources.size}", modifier = Modifier.padding(top = 4.dp))
                    t.sources.forEachIndexed { i, s -> SourceCard(i + 1, s, cited(t, i + 1), actions.open) }
                }
            }
        }
    }
}

/** A source: its number in the answer, what and where it is, the passage's start, and whether it's from outside. */
@Composable
private fun SourceCard(n: Int, s: Recalled, cited: Boolean?, onOpen: (Recalled) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card)
            .clickable(role = Role.Button, onClickLabel = "Open it") { onOpen(s) }.padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(26.dp).clip(SlothShapes.Round).background(if (cited == false) P.Elevated else P.AccentSoft), contentAlignment = Alignment.Center) {
            Text("$n", color = if (cited == false) P.Faint else P.Accent, style = SlothType.Small)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(s.title.ifBlank { s.place.one }, color = P.Text, style = SlothType.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(s.place.one, s.where, if (s.at > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(s.at)) else "").filter { it.isNotBlank() }.joinToString(" · "),
                color = P.Muted, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(Recall.quote(s.text), color = P.Faint, style = SlothType.Small, maxLines = 3, overflow = TextOverflow.Ellipsis)
            val mark = listOfNotNull(if (s.reply) "The model's own words" else null, if (s.outside) "From outside" else null, if (cited == false) "not used in the answer" else null)
            if (mark.isNotEmpty()) Text(mark.joinToString(" · "), color = if (s.outside || s.reply) P.Warning else P.Faint, style = SlothType.Small)
        }
    }
}

@Composable
private fun Asking(turns: List<AskedTurn>, actions: AskTabletActions) {
    var question by rememberSaveable { mutableStateOf("") }
    val busy = turns.lastOrNull()?.busy == true
    val send = { if (question.isNotBlank() && !busy) { actions.ask(question); question = "" } }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = PAGE).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(SlothShapes.Round).background(P.Elevated).padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = question, onValueChange = { question = it }, textStyle = SlothType.Body.copy(color = P.Text), cursorBrush = SolidColor(P.Accent), maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Your question" },
                    decorationBox = { inner ->
                        Box {
                            if (question.isEmpty()) Text(if (turns.isEmpty()) "What did I…" else "Ask more…", color = P.Faint, style = SlothType.Body, maxLines = 1)
                            inner()
                        }
                    }
                )
            }
            if (busy) SlothButton("Stop", onClick = actions.stop) else SlothButton("Ask", primary = true, enabled = question.isNotBlank()) { send() }
        }
    }
}

private val PAGE = 760.dp
