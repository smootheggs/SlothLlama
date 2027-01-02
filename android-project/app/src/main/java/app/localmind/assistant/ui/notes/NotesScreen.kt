package app.localmind.assistant.ui.notes

import app.localmind.assistant.ui.common.rememberUnlocker
import app.localmind.assistant.ui.common.LockedCard
import app.localmind.assistant.ui.common.LockStrip
import app.localmind.assistant.ui.common.LockQuestion
import app.localmind.assistant.data.files.Locks
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.ui.draw.shadow
import app.localmind.assistant.ui.common.slidingRow
import android.content.ActivityNotFoundException
import android.content.Intent
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.bubble.BubbleRules
import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteFilter
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.ui.chat.components.rememberFloatAsBubble
import app.localmind.assistant.ui.common.EditDialog
import app.localmind.assistant.ui.common.FormField
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.Segments
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.Underlines
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.graphics.ImageBitmap
import app.localmind.assistant.ui.ink.InkIcons
import kotlinx.coroutines.launch
import app.localmind.assistant.ui.ink.MenuRow
import app.localmind.assistant.ui.ink.NotepadScreen
import app.localmind.assistant.ui.ink.NotepadViewModel
import java.time.LocalDate
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardHide
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.domain.notes.NoteTemplates
import app.localmind.assistant.domain.notes.NoteTyping
import app.localmind.assistant.domain.write.Markup
import app.localmind.assistant.ui.common.AppMessages
import app.localmind.assistant.ui.common.BarKey
import app.localmind.assistant.ui.common.MarkBar
import app.localmind.assistant.ui.common.MarkStyles
import app.localmind.assistant.ui.common.MarkdownState
import app.localmind.assistant.ui.common.MarkdownStyling
import app.localmind.assistant.ui.common.rememberMarkdownState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * (1.81) Notes: notebooks (one per book, then Web, Chats, Photos and Loose), filters and search
 * over a list, and the note open beside it on a wide screen or over it on a narrow one. The
 * editor keeps the quote apart from your words, where it came from, and a checklist; it saves
 * as you type.
 */
@Composable
fun NotesScreen(
    viewModel: NotesViewModel, onBack: () -> Unit, onRead: (String) -> Unit = {},
    /** (3.0.8) Ask your notes: the question, or "" to go and write one. */
    onAsk: (String) -> Unit = {},
    /** (3.1) The paper a note quotes, at its page. */
    onPaper: (NoteSource) -> Unit = {}
) {
    val editing by viewModel.editing.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(deleted) {
        if (deleted == null) return@LaunchedEffect
        // (2.81) A note sent to a Write project (without a copy) leaves here the same way.
        val moved = viewModel.moved.value
        val said = moved?.let { "Moved to “${it.title}”" } ?: "Note deleted. It waits in Recently deleted"
        val result = snackbar.showSnackbar(said, actionLabel = "Undo", duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete() else viewModel.clearDeleted()
    }
    val message by viewModel.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    // (1.85) Export: you pick where the file goes; only that file is written.
    val exportTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        uri?.let(viewModel::export)
    }
    val export: () -> Unit = {
        try {
            exportTo.launch(viewModel.exportName())
        } catch (e: ActivityNotFoundException) {
            // No file picker on the device: nothing to do.
        }
    }
    // (1.88) Write down an audio file: you pick it; it's read once and nothing of it is kept.
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::writeDown)
    }
    val writeDown: () -> Unit = {
        try {
            pickAudio.launch(arrayOf("audio/*", "application/ogg"))
        } catch (e: ActivityNotFoundException) {
            // No file picker on the device: nothing to do.
        }
    }
    // (2.73) A handwritten note from another device, as a .slothnote file you pick.
    val pickNoteFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importNote)
    }
    val importNote: () -> Unit = {
        try {
            pickNoteFile.launch(arrayOf("application/octet-stream", "*/*"))
        } catch (e: ActivityNotFoundException) {
            // No file picker on the device: nothing to do.
        }
    }
    val float = rememberFloatAsBubble(snackbar) { _, colors -> viewModel.floatNotes(colors) }
    val floatNotes: () -> Unit = { float(BubbleRules.TOOLKIT_ID) }
    // Leaving the app saves the open note at once, not a moment later.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.flush() }

    // (2.88) A handwritten note's full screen, for as long as that note is open: another note,
    // or none, starts without it. Kept through a turn of the device.
    var inkFull by rememberSaveable(editing?.id) { mutableStateOf(false) }
    // (3.0.7) The open note's earlier copies, and the deleted notes, each over the whole page.
    var history by rememberSaveable(editing?.id) { mutableStateOf(false) }
    var bin by rememberSaveable { mutableStateOf(false) }
    // (2.44) The long-recording screen.
    var recordingOpen by rememberSaveable { mutableStateOf(false) }
    if (recordingOpen) RecordingDialog(viewModel, onDismiss = { recordingOpen = false })

    // (2.93) After a renamed note closes: move the links to it?
    RenameQuestion(viewModel)

    BoxWithConstraints(Modifier.fillMaxSize().background(P.Canvas)) {
        val wide = room().wide
        // (2.93) Room for three panes: notebooks, smart folders and tags down the side.
        val sidebar = wide && maxWidth >= SIDEBAR_AT
        val open = editing
        // (2.87) On a phone, New note is a button under your thumb; the bar keeps the other ways in.
        val phone = room().phone && !wide
        val leave: () -> Unit = { viewModel.close(); onBack() }
        val read: (String) -> Unit = { id -> viewModel.flush(); onRead(id) }
        val ask: (String) -> Unit = { q -> viewModel.flush(); onAsk(q) }
        when {
            bin -> RecentlyDeletedPage(viewModel) { bin = false }
            history && open != null -> NoteHistoryPage(open, wide, viewModel) { history = false }
            wide && open != null && open.handwritten && inkFull -> key(open.id) {
                HandwrittenNote(open, wide = true, viewModel = viewModel, full = true, onFull = { inkFull = it })
            }
            wide -> Row(Modifier.fillMaxSize()) {
                if (sidebar) {
                    NotesSidebar(viewModel, onAsk = ask, onDeleted = { bin = true })
                    VerticalDivider(color = P.Border)
                }
                Column(Modifier.width(LIST_PANE).fillMaxHeight()) {
                    NotesBar(viewModel, onBack = leave, onFloat = floatNotes, onExport = export, onWriteDown = writeDown, onRecord = { recordingOpen = true }, onImport = importNote, onDeleted = { bin = true }, onAsk = ask, narrow = true)
                    WritingBar(viewModel)
                    RecordingBar(viewModel, onOpen = { recordingOpen = true })
                    NoteList(viewModel, selectedId = open?.id, onAsk = ask, chips = !sidebar)
                }
                VerticalDivider(color = P.Border)
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (open != null) {
                        key(open.id) {
                            if (open.handwritten) HandwrittenNote(open, wide = true, viewModel = viewModel, full = false, onFull = { inkFull = it })
                            else NoteEditor(open, wide = true, viewModel = viewModel, onRead = read, onHistory = { history = true }, onPaper = onPaper)
                        }
                    } else {
                        NothingOpen(Modifier.align(Alignment.Center))
                    }
                }
            }
            open != null -> {
                BackHandler { viewModel.close() }
                key(open.id) {
                    if (open.handwritten) HandwrittenNote(open, wide = false, viewModel = viewModel, full = inkFull, onFull = { inkFull = it })
                    else NoteEditor(open, wide = false, viewModel = viewModel, onRead = read, onHistory = { history = true }, onPaper = onPaper)
                }
            }
            else -> {
                Column(Modifier.fillMaxSize()) {
                    NotesBar(viewModel, onBack = leave, onFloat = floatNotes, onExport = export, onWriteDown = writeDown, onRecord = { recordingOpen = true }, onImport = importNote, onDeleted = { bin = true }, onAsk = ask, newNote = !phone)
                    WritingBar(viewModel)
                    RecordingBar(viewModel, onOpen = { recordingOpen = true })
                    NoteList(viewModel, selectedId = null, onAsk = ask)
                }
                if (phone) NewNoteButton(Modifier.align(Alignment.BottomEnd).padding(16.dp)) { viewModel.new() }
            }
        }
        // Undo sits above the button, not over it.
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).imePadding().padding(bottom = if (phone && open == null) 72.dp else 0.dp))
    }
}

private val LIST_PANE = 400.dp

/** (2.87) A phone's New note, at the bottom right over the list (which leaves it room at its end). */
@Composable
private fun NewNoteButton(modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.shadow(6.dp, SlothShapes.Round).clip(SlothShapes.Round).background(P.Accent)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp).padding(start = 16.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Outlined.Add, contentDescription = null, tint = P.OnAccent, modifier = Modifier.size(20.dp))
        Text("New note", color = P.OnAccent, style = SlothType.Body)
    }
}

@Composable
private fun NotesBar(
    viewModel: NotesViewModel,
    onBack: () -> Unit,
    onFloat: () -> Unit,
    onExport: () -> Unit,
    onWriteDown: () -> Unit,
    onRecord: () -> Unit,
    onImport: () -> Unit,
    onDeleted: () -> Unit,
    onAsk: (String) -> Unit,
    /** Off on a phone, where it's the button at the bottom right. */
    newNote: Boolean = true,
    /** (2.95.10) Beside an open note: the bubble goes in the menu, so the count isn't cut short. */
    narrow: Boolean = false
) {
    var menu by remember { mutableStateOf(false) }
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val locks by Locks.status.collectAsStateWithLifecycle()
    SlothTopBar(
        title = "Notes",
        subtitle = (notes.size + locks.of(Locks.Kind.NOTE).size).let { "$it ${if (it == 1) "note" else "notes"}" } + if (narrow) "" else " · on this tablet",
        onBack = onBack,
        actions = {
            if (!narrow) IconButton(onClick = onFloat) {
                Icon(Icons.Outlined.PictureInPictureAlt, contentDescription = "Notes in a bubble, over any app", tint = P.Muted)
            }
            // (2.44) A long recording, written down as it goes.
            IconButton(onClick = onRecord) {
                Icon(Icons.Outlined.Mic, contentDescription = "Record a talk", tint = P.Muted)
            }
            // (2.21) A page to write or draw on.
            IconButton(onClick = viewModel::newHandwritten) {
                Icon(InkIcons.Pen, contentDescription = "Write by hand", tint = P.Muted)
            }
            if (newNote) SlothButton("New note", primary = true) { viewModel.new() }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = P.Muted) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
                    DropdownMenuItem(
                        text = { Text("Ask your notes", color = P.Text) },
                        leadingIcon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = P.Muted) },
                        onClick = { menu = false; onAsk("") }
                    )
                    if (narrow) DropdownMenuItem(
                        text = { Text("Notes in a bubble", color = P.Text) },
                        leadingIcon = { Icon(Icons.Outlined.PictureInPictureAlt, contentDescription = null, tint = P.Muted) },
                        onClick = { menu = false; onFloat() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (notes.isEmpty()) "Export (no notes yet)" else "Export as Markdown", color = P.Text) },
                        enabled = notes.isNotEmpty(),
                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null, tint = P.Muted) },
                        onClick = { menu = false; onExport() }
                    )
                    DropdownMenuItem(
                        text = { Text("Write down an audio file", color = P.Text) },
                        leadingIcon = { Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = P.Muted) },
                        onClick = { menu = false; onWriteDown() }
                    )
                    // (2.73) One sent from another device (a .slothnote file).
                    DropdownMenuItem(
                        text = { Text("Import a handwritten note", color = P.Text) },
                        leadingIcon = { Icon(InkIcons.Pen, contentDescription = null, tint = P.Muted) },
                        onClick = { menu = false; onImport() }
                    )
                    DropdownMenuItem(
                        text = { Text("Recently deleted", color = P.Text) },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = P.Muted) },
                        onClick = { menu = false; onDeleted() }
                    )
                }
            }
        }
    )
}

/** (1.88) An audio file being written down: what's happening, and Cancel. */
@Composable
private fun WritingBar(viewModel: NotesViewModel) {
    val writing by viewModel.writing.collectAsStateWithLifecycle()
    val now = writing ?: return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(now, color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            SlothLink("Cancel", onClick = viewModel::cancelWriting)
        }
        LinearProgressIndicator(color = P.Accent, trackColor = P.Control, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun NoteList(viewModel: NotesViewModel, selectedId: String?, onAsk: (String) -> Unit, chips: Boolean = true) {
    val about by viewModel.about.collectAsStateWithLifecycle()
    val all by viewModel.notes.collectAsStateWithLifecycle()
    val shown by viewModel.shown.collectAsStateWithLifecycle()
    val notebooks by viewModel.notebooks.collectAsStateWithLifecycle()
    val notebook by viewModel.notebook.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val inkChanged by viewModel.inkChanged.collectAsStateWithLifecycle()
    // (2.99) Locked notes, in their places by date: only in the whole list, since nothing else may look at them.
    val locks by Locks.status.collectAsStateWithLifecycle()
    val locked = if (query.isBlank() && filter == NoteFilter.ALL && notebook == NoteRules.ALL) locks.of(Locks.Kind.NOTE) else emptyList()
    val unlocker = rememberUnlocker()

    Column(Modifier.fillMaxSize()) {
        SearchField(query, viewModel::search, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        // (2.93) Keep the search as a smart folder (or remove the one it is).
        SearchActions(viewModel, onAsk)
        // (2.85) The kinds of note are the list's tabs, so they come first; the notebooks below them
        // are a narrower filter, as chips.
        Underlines(
            NoteFilter.entries.map { it.label }, filter.ordinal,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) { viewModel.pickFilter(NoteFilter.entries[it]) }
        // Notebooks only when there's more than one to choose between (and no sidebar showing them).
        if (chips && notebooks.size > 2) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                items(notebooks, key = { it.key }) { b ->
                    val label = if (b.label.length > 28) b.label.take(27).trimEnd() + "…" else b.label
                    SlothChip("$label  ${b.count}", on = b.key == notebook, spoken = "${b.label}, ${b.count} notes") {
                        viewModel.pickNotebook(b.key)
                    }
                }
            }
        }
        // (2.93) Smart folders and the most used tags.
        if (chips) TagChips(viewModel)
        when {
            locked.isNotEmpty() -> Unit
            all.isEmpty() -> Text(
                "No notes yet. Tap New note, or save a passage from the Reader, a photo's text, a shared page " +
                    "or a chat reply. In a chat you can also say \"take a note: the wifi code is on the fridge\".",
                color = P.Muted, style = SlothType.Body, modifier = Modifier.padding(16.dp)
            )
            shown.isEmpty() -> Text(
                if (query.isNotBlank()) (if (about.isEmpty()) "No notes match \"${query.trim()}\" here." else "No notes have those words here.") else "No notes here yet.",
                color = P.Muted, style = SlothType.Body, modifier = Modifier.padding(16.dp)
            )
        }
        LazyColumn(
            // (3.0.8) Another search or notebook starts at its top: the list held on to the note it was at, wherever that had gone.
            state = key(query, notebook, filter) { rememberLazyListState() },
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(withLocked(shown, locked), key = { it.key }) { row ->
                val n = row.note
                if (n == null) LockedCard(row.locked!!, locks, selected = row.key == selectedId) { unlocker.unlock("Open a locked note") { viewModel.open(row.key) } }
                else NoteCard(
                    n, isSelected = n.id == selectedId,
                    picture = viewModel::inkPicture,
                    pictureKey = inkChanged
                ) { viewModel.open(n.id) }
            }
            // (3.0.8) Then the ones that say it in other words.
            if (about.isNotEmpty()) {
                item(key = "about") { SectionLabel("Close in meaning", Modifier.padding(top = 8.dp)) }
                items(about, key = { "about:" + it.note.id }) { a ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NoteCard(a.note, isSelected = a.note.id == selectedId, picture = viewModel::inkPicture, pictureKey = inkChanged) { viewModel.open(a.note.id) }
                        Row(Modifier.padding(start = 14.dp)) { Closeness(a.close) }
                    }
                }
            }
        }
    }
}

/** A row of the list: a note, or a locked one's entry. */
internal class NoteRow(val note: Note?, val locked: Locks.Item?) {
    val key: String get() = note?.id ?: locked!!.id
    val pinned: Boolean get() = note?.pinned ?: locked!!.pinned
    val at: Long get() = note?.createdAt ?: locked!!.at
}

/** (2.99) [locked] put among [notes]: pinned ones first, then by date, as the notes are already. */
internal fun withLocked(notes: List<Note>, locked: List<Locks.Item>): List<NoteRow> {
    if (locked.isEmpty()) return notes.map { NoteRow(it, null) }
    // While one is being locked (or its lock taken off) it's in both for a moment: shown once, or the list fails.
    val ids = locked.mapTo(HashSet()) { it.id }
    return (notes.filterNot { it.id in ids }.map { NoteRow(it, null) } + locked.map { NoteRow(null, it) }).sortedWith(compareByDescending<NoteRow> { it.pinned }.thenByDescending { it.at })
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Round).background(P.Card)
            .border(1.dp, P.Border, SlothShapes.Round).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = P.Faint, modifier = Modifier.size(18.dp))
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = SlothType.Body.copy(color = P.Text),
            cursorBrush = SolidColor(P.Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp).semantics { contentDescription = "Search notes and quotes" },
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) Text("Search, or tag:, has:list, before:2026-12-01…", color = P.Faint, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            }
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onChange("") }) {
                Icon(Icons.Outlined.Close, contentDescription = "Clear the search", tint = P.Muted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * A note in a list. (2.21) A handwritten one shows its first page, drawn by [picture] from its id (redrawn
 * when [pictureKey] changes); without it, or when the pages aren't on this device, it says so.
 */
@Composable
internal fun NoteCard(
    n: Note,
    isSelected: Boolean,
    picture: (suspend (String) -> ImageBitmap?)? = null,
    pictureKey: Long = 0L,
    onClick: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().clip(SlothShapes.Card).background(if (isSelected) P.AccentSoft else P.Card)
            .border(1.dp, if (isSelected) P.Accent else P.Border, SlothShapes.Card)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = isSelected }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DayNotes.dayOf(n.id)?.let { Text(DayNotes.title(it), color = P.Text, style = SlothType.Section, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (n.handwritten) HandwritingPreview(n, picture, pictureKey)
        if (n.quote.isNotBlank()) QuoteText(n.quote, maxLines = 2)
        if (n.text.isNotBlank()) {
            // (3.0.5) Without the marks that style it: a card is for reading.
            Text(remember(n.text) { Markup.plain(n.text.take(CARD_TEXT)) }, color = P.Text, style = SlothType.Body, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (n.checklist.isNotEmpty()) {
            val done = n.checklist.count { it.done }
            val next = n.checklist.firstOrNull { !it.done }?.text
            Text(
                listOfNotNull("$done of ${n.checklist.size} done", next).joinToString(" · "),
                color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (n.pinned) Icon(Icons.Filled.PushPin, contentDescription = "Pinned", tint = P.Accent, modifier = Modifier.size(14.dp))
            Text(
                listOfNotNull(n.source?.label?.takeIf { it.isNotBlank() }, ago(n.createdAt)).joinToString(" · "),
                color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun QuoteText(quote: String, maxLines: Int = Int.MAX_VALUE) {
    Row(Modifier.height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().clip(SlothShapes.Tag).background(P.AccentSoft))
        Text(
            quote, color = P.Muted, style = SlothType.Body.copy(fontStyle = FontStyle.Italic),
            maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp)
        )
    }
}

/** More than three lines of a card ever need. */
private const val CARD_TEXT = 600

/** (2.21) The top of a handwritten note's first page, in a card. */
@Composable
internal fun HandwritingPreview(n: Note, picture: (suspend (String) -> ImageBitmap?)?, pictureKey: Long) {
    val drawn by produceState<ImageBitmap?>(null, n.ink, pictureKey) { value = picture?.invoke(n.ink) }
    val shown = drawn
    if (shown != null) {
        Image(
            shown, contentDescription = "Handwritten note",
            contentScale = ContentScale.Crop, alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxWidth().height(120.dp).clip(SlothShapes.Row).border(1.dp, P.Border, SlothShapes.Row)
        )
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(InkIcons.Pen, contentDescription = null, tint = P.Muted, modifier = Modifier.size(16.dp))
            Text("Handwritten note", color = P.Muted, style = SlothType.Body)
        }
    }
}

/** (2.21) A handwritten note open: the notepad, with Pin and Delete in its menu. */
@Composable
private fun HandwrittenNote(note: Note, wide: Boolean, viewModel: NotesViewModel, full: Boolean, onFull: ((Boolean) -> Unit)?) {
    val notepad: NotepadViewModel = hiltViewModel()
    val stored by viewModel.notes.collectAsStateWithLifecycle()
    val locks by Locks.status.collectAsStateWithLifecycle()
    val locked = locks.has(Locks.Kind.NOTE, note.id)
    val saved = locked || stored.any { it.id == note.id }
    var locking by remember { mutableStateOf(false) }
    if (locking) LockQuestion("note", onDismiss = { locking = false }, onLock = { notepad.flush(); viewModel.lockOpen() })
    // (2.73) The note to another device: the share sheet, or a file you pick.
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val saveTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(app.localmind.assistant.domain.ink.InkShare.MIME)) { uri ->
        uri?.let { viewModel.saveNoteFile(note, it) }
    }
    NotepadScreen(
        vm = notepad,
        inkId = note.ink,
        title = note.source?.label?.takeIf { it.isNotBlank() } ?: "Handwritten note",
        onClose = { viewModel.close() },
        closeIsBack = !wide,
        create = !saved,
        full = full,
        onFull = onFull,
        onUseText = { text -> viewModel.edit { it.copy(text = listOf(it.text.trim(), text.trim()).filter(String::isNotEmpty).joinToString("\n\n")) } },
        onInked = viewModel::keepHandwritten,
        extraMenu = { dismiss ->
            if (saved) {
                MenuRow(Icons.Outlined.Share, "Send to another device") {
                    dismiss()
                    notepad.flush()
                    scope.launch {
                        viewModel.shareIntent(note)?.let { intent ->
                            try {
                                context.startActivity(intent)
                            } catch (e: ActivityNotFoundException) {
                                // Nothing on the device can take a file.
                            }
                        }
                    }
                }
                MenuRow(Icons.Outlined.SaveAlt, "Save as a .slothnote file") {
                    dismiss()
                    notepad.flush()
                    try {
                        saveTo.launch(viewModel.noteFileName(note))
                    } catch (e: ActivityNotFoundException) {
                        // No file picker on the device: nothing to do.
                    }
                }
                // (2.99) Opens only with your fingerprint or PIN.
                if (locked) MenuRow(Icons.Outlined.Lock, "Lock now") { dismiss(); notepad.flush(); viewModel.lockNow() }
                MenuRow(if (locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock, if (locked) "Remove the lock" else "Lock this note") {
                    dismiss()
                    notepad.flush()
                    if (locked) viewModel.unlockOpen() else locking = true
                }
                MenuRow(Icons.Outlined.PushPin, if (note.pinned) "Unpin" else "Pin to the top") { dismiss(); viewModel.togglePin() }
                MenuRow(Icons.Outlined.DeleteOutline, "Delete the note") { dismiss(); viewModel.delete() }
            }
        }
    )
}

@Composable
private fun NothingOpen(modifier: Modifier) {
    Column(modifier.padding(32.dp).widthIn(max = 360.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.StickyNote2, contentDescription = null, tint = P.Faint, modifier = Modifier.size(32.dp))
        Text("Pick a note to read or change it, or start a new one.", color = P.Muted, style = SlothType.Body)
    }
}

/**
 * (2.81) The open note sent to one of Write's projects. It moves (Undo brings it back), unless
 * "Keep a copy in Notes" is on: the same switch the bubble uses, off unless you turn it on.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SendToWriteSheet(viewModel: NotesViewModel, onDismiss: () -> Unit) {
    val projects by viewModel.writeProjects.collectAsStateWithLifecycle()
    val keep by viewModel.keepCopy.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<String?>(null) }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = P.Card
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Send to Write", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            Text("It goes into the project's Notes folder, marked new.", color = P.Muted, style = SlothType.Small)
            projects.forEach { p ->
                val on = chosen == p.id
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Row).background(if (on) P.AccentSoft else P.Card)
                        .clickable(role = Role.Button) { chosen = p.id }.semantics { selected = on }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(p.title, color = if (on) P.Accent else P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
            if (projects.isEmpty()) Text("No Write projects yet: make one under Know › Your own › Write.", color = P.Muted, style = SlothType.Small)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Keep a copy in Notes too", color = P.Text, style = SlothType.Body)
                    Text(if (keep) "The note stays here as well." else "Off: the note moves to the project.", color = P.Muted, style = SlothType.Small)
                }
                androidx.compose.material3.Switch(
                    checked = keep, onCheckedChange = viewModel::setKeepCopy,
                    colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = P.Accent, checkedThumbColor = P.OnAccent)
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                SlothButton("Cancel", onClick = onDismiss)
                SlothButton(if (keep) "Send" else "Move", primary = true, enabled = chosen != null) {
                    chosen?.let { viewModel.sendToWrite(it, keep) }
                    onDismiss()
                }
            }
        }
    }
}

/** The open note: where it's from, the quote, your words, a checklist, and what to do with it. */
@Composable
private fun NoteEditor(note: Note, wide: Boolean, viewModel: NotesViewModel, onRead: (String) -> Unit, onHistory: () -> Unit, onPaper: (NoteSource) -> Unit) {
    val context = LocalContext.current
    val stored by viewModel.notes.collectAsStateWithLifecycle()
    val locks by Locks.status.collectAsStateWithLifecycle()
    val locked = locks.has(Locks.Kind.NOTE, note.id)
    val saved = locked || stored.any { it.id == note.id }
    var locking by remember { mutableStateOf(false) }
    if (locking) LockQuestion("note", onDismiss = { locking = false }, onLock = viewModel::lockOpen)
    var menu by remember { mutableStateOf(false) }
    var editSource by remember { mutableStateOf(false) }
    var sendToWrite by remember { mutableStateOf(false) }
    var quoteOpen by remember { mutableStateOf(note.quote.isNotEmpty()) }
    val thoughtFocus = remember { FocusRequester() }
    val day = DayNotes.dayOf(note.id)
    val focusManager = LocalFocusManager.current
    // (3.0.5) The note's own words, styled as Write styles them; the bar of marks shows while you're in them.
    var writing by remember { mutableStateOf(false) }
    var itemsAdded by rememberSaveable { mutableIntStateOf(0) }
    val words = rememberMarkdownState(
        note.text,
        // Started from a template: at the end of its first line, where the first words go.
        cursor = { t, was -> if (was == 0) NoteTemplates.cursor(t) else minOf(was, t.length) }
    ) { t ->
        if (t.length > NoteRules.MAX_TEXT) {
            AppMessages.show("A note holds up to %,d characters. Write has room for more.".format(NoteRules.MAX_TEXT))
            false
        } else {
            viewModel.edit { it.copy(text = t) }
            true
        }
    }

    // A brand-new note opens ready to type.
    LaunchedEffect(Unit) { if (note.isEmpty && !saved) runCatching { thoughtFocus.requestFocus() } }

    Column(Modifier.fillMaxSize().imePadding()) {
        // (2.82) Its own bar, not SlothTopBar's, so it keeps clear of the status bar itself: on a
        // phone the back arrow, pin and ⋯ sat under the clock. In the sheet beside the rail the
        // frame has already taken the status bar, so this adds nothing there.
        Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewModel.close() }) {
                if (wide) Icon(Icons.Outlined.Close, contentDescription = "Close the note", tint = P.Text)
                else Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to notes", tint = P.Text)
            }
            Text(
                // (3.0.4) A day's note is called by its date.
                day?.let { if (wide) DayNotes.title(it) else DayNotes.short(it) } ?: note.source?.label?.takeIf { it.isNotBlank() } ?: "Note",
                color = P.Muted, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading(); if (day != null) contentDescription = DayNotes.title(day) }
            )
            // (3.0.5) From day to day, over the days with no note.
            if (day != null) {
                val before = remember(day, stored) { viewModel.dayBeside(day, later = false) }
                val after = remember(day, stored) { viewModel.dayBeside(day, later = true) }
                IconButton(onClick = { before?.let(viewModel::openDay) }, enabled = before != null) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = before?.let { "Back to ${DayNotes.title(it)}" } ?: "No earlier day", tint = if (before != null) P.Muted else P.Control)
                }
                IconButton(onClick = { after?.let(viewModel::openDay) }, enabled = after != null) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = after?.let { "On to ${DayNotes.title(it)}" } ?: "No later day", tint = if (after != null) P.Muted else P.Control)
                }
            }
            IconButton(onClick = viewModel::togglePin) {
                Icon(
                    if (note.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (note.pinned) "Unpin" else "Pin to the top",
                    tint = if (note.pinned) P.Accent else P.Muted
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = P.Muted) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
                    if (saved && !locked) {
                        DropdownMenuItem(
                            text = { Text("Read in the Reader", color = P.Text) },
                            leadingIcon = { Icon(Icons.Outlined.AutoStories, contentDescription = null, tint = P.Muted) },
                            onClick = { menu = false; onRead(note.id) }
                        )
                    }
                    if (saved) DropdownMenuItem(
                        text = { Text("History", color = P.Text) },
                        leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null, tint = P.Muted) },
                        onClick = { menu = false; viewModel.flush(); onHistory() }
                    )
                    // (2.99) Opens only with your fingerprint or PIN.
                    if (saved && !note.isEmpty) DropdownMenuItem(
                        text = { Text(if (locked) "Remove the lock" else "Lock this note", color = P.Text) },
                        leadingIcon = { Icon(if (locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock, contentDescription = null, tint = P.Muted) },
                        onClick = { menu = false; if (locked) viewModel.unlockOpen() else locking = true }
                    )
                    if (day == null && !locked && !note.isEmpty && !NoteTemplates.isTemplate(note)) DropdownMenuItem(
                        text = { Text("Make it a template", color = P.Text) },
                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = P.Muted) },
                        onClick = { menu = false; viewModel.makeTemplate() }
                    )
                    // (2.81) Into one of Write's projects, as a jot in its Notes folder.
                    DropdownMenuItem(
                        text = { Text("Send to Write…", color = P.Text) },
                        enabled = !note.isEmpty && !note.handwritten,
                        leadingIcon = { Icon(Icons.Outlined.EditNote, contentDescription = null, tint = P.Muted) },
                        onClick = { menu = false; sendToWrite = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Share as text", color = P.Text) },
                        enabled = !note.isEmpty,
                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null, tint = P.Muted) },
                        onClick = {
                            menu = false
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, note.plain)
                            try {
                                context.startActivity(Intent.createChooser(send, "Share note"))
                            } catch (e: ActivityNotFoundException) {
                                // Nothing on the tablet takes text: nothing to do.
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (saved) "Delete" else "Discard", color = P.Danger) },
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = P.Danger) },
                        onClick = { menu = false; viewModel.delete() }
                    )
                }
            }
        }
        HorizontalDivider(color = P.Border)
        if (locked) LockStrip(onLockNow = viewModel::lockNow)
        if (sendToWrite) SendToWriteSheet(viewModel, onDismiss = { sendToWrite = false })

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f, fill = false)) { SourceChip(note.source) { editSource = true } }
                    // (3.1) Quoted from a paper on the shelf: back to where it stands there.
                    note.source?.takeIf { it.book.isNotEmpty() }?.let { s ->
                        SlothLink("Open the paper" + s.page.let { if (it.isBlank()) "" else " at $it" }) { viewModel.flush(); onPaper(s) }
                    }
                }
                if (quoteOpen || note.quote.isNotEmpty()) {
                    QuoteField(note.quote, onChange = { q -> viewModel.edit { it.copy(quote = q.take(NoteRules.MAX_QUOTE)) } }) {
                        viewModel.edit { it.copy(quote = "") }
                        quoteOpen = false
                    }
                }
                WordsField(
                    words, placeholder = if (note.quote.isNotBlank()) "Your thoughts on it" else "Write a note",
                    modifier = Modifier.focusRequester(thoughtFocus).onFocusChanged { writing = it.isFocused }
                )
                if (note.isEmpty && !saved && day == null) TemplateChips(viewModel) { runCatching { thoughtFocus.requestFocus() } }
                Checklist(note.checklist, day ?: LocalDate.now(), itemsAdded) { items -> viewModel.edit { it.copy(checklist = items) } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!quoteOpen && note.quote.isEmpty()) SmallAction(Icons.Outlined.FormatQuote, "Add a quote") { quoteOpen = true }
                    if (note.checklist.isEmpty()) {
                        SmallAction(Icons.Outlined.Checklist, "Add a list") { viewModel.edit { it.copy(checklist = listOf(CheckItem(""))) } }
                    }
                }
                note.source?.url?.takeIf { it.isNotBlank() }?.let { url ->
                    // Shown to copy, never opened: SlothLlama doesn't go online.
                    SelectionContainer { Text(url, color = P.Faint, style = SlothType.Small) }
                }
                Text(
                    if (saved) "Saved as you type · ${ago(note.updatedAt)}" else if (note.isEmpty) "Kept once you write something" else "Saving…",
                    color = P.Faint, style = SlothType.Small
                )
                // (2.93) What links here, where it's mentioned, and its own links.
                LinkedSection(viewModel)
                if (!locked) RelatedSection(note, viewModel)
            }
        }
        HorizontalDivider(color = P.Border)
        if (writing) {
            NoteBar(
                words, viewModel,
                onItem = {
                    if (note.checklist.size < NoteRules.MAX_ITEMS) {
                        // An empty one waiting at the end is the one to write in.
                        if (note.checklist.lastOrNull()?.text?.isBlank() != true) viewModel.edit { it.copy(checklist = it.checklist + CheckItem("")) }
                        itemsAdded++
                    }
                },
                onDone = { focusManager.clearFocus() }
            )
        }
        // (2.99) Not for a locked note: each would write its words into an ordinary chat.
        else if (!locked) Row(
            Modifier.fillMaxWidth().slidingRow().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // (2.1) Answered beside the note, with whoever you pick.
            val ask = app.localmind.assistant.ui.ask.LocalAsk.current
            SlothButton("Ask about this note", enabled = !note.isEmpty) {
                val title = note.source?.label?.takeIf { it.isNotBlank() } ?: "Note"
                ask.open(
                    app.localmind.assistant.ui.ask.AskSubject(
                        place = "note", about = "this note", hint = "Ask about the note…",
                        here = app.localmind.assistant.ui.ask.AskText("note:${note.id}:${note.updatedAt}", "Note: $title") { note.plain }
                    )
                )
            }
            SlothButton("Make flashcards", enabled = !note.isEmpty) { viewModel.ask(NotesViewModel.FLASHCARDS) }
        }
    }

    if (editSource) {
        SourceDialog(
            initial = note.source,
            onDismiss = { editSource = false },
            onSave = { s -> viewModel.edit { it.copy(source = s) }; editSource = false }
        )
    }
}

/** (3.0.5) The note's words: Markdown, shown styled, its marks greyed, its links and tags in the accent colour. */
@Composable
private fun WordsField(state: MarkdownState, placeholder: String, modifier: Modifier) {
    val styles = MarkStyles(P.Faint, P.Muted, P.CodeText, P.AccentSoft, P.Accent, link = P.Accent)
    val style = SlothType.Body.copy(lineHeight = SlothType.Heading.lineHeight)
    BasicTextField(
        value = state.value,
        onValueChange = state::typed,
        textStyle = style.copy(color = P.Text),
        cursorBrush = SolidColor(P.Accent),
        visualTransformation = remember(styles) { MarkdownStyling(styles) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp).semantics { contentDescription = placeholder }.onPreviewKeyEvent(state::key),
        decorationBox = { inner ->
            Box {
                if (state.value.text.isEmpty()) Text(placeholder, color = P.Faint, style = style)
                inner()
            }
        }
    )
}

/** (3.0.5) What an empty new note can start from. Typing anything puts them away. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateChips(viewModel: NotesViewModel, onPicked: () -> Unit) {
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    Column {
        Text("Or start from", color = P.Faint, style = SlothType.Small)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            templates.forEach { t -> SlothChip(t.name, spoken = "Start from ${t.name}") { viewModel.startFrom(t); onPicked() } }
        }
    }
}

/** (3.0.5) Over the keyboard: what finishes the link or tag you're typing, then the marks. */
@Composable
private fun NoteBar(words: MarkdownState, viewModel: NotesViewModel, onItem: () -> Unit, onDone: () -> Unit) {
    val v = words.value
    val typing = remember(v) { if (v.selection.collapsed) NoteTyping.at(v.text, v.selection.start) else null }
    val offers by produceState(emptyList<String>(), typing) { value = typing?.let { withContext(Dispatchers.Default) { viewModel.offers(it) } }.orEmpty() }
    Column {
        if (typing != null && (offers.isNotEmpty() || (!typing.isTag && typing.query.isNotBlank()))) Row(
            Modifier.fillMaxWidth().background(P.Elevated).horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            offers.forEach { o -> SlothChip(if (typing.isTag) "#$o" else o) { words.put(NoteTyping.picked(typing, o), typing.start, v.selection.start) } }
            // A link to a note there isn't yet: tapping the link later starts it.
            val q = typing.query.trim()
            if (!typing.isTag && q.isNotEmpty() && offers.none { NoteLinks.key(it) == NoteLinks.key(q) }) {
                SlothChip("+ New note “$q”", spoken = "Link to a new note, $q") { words.put(NoteTyping.picked(typing, q), typing.start, v.selection.start) }
            }
        }
        // What puts the keyboard away is always in sight, however narrow the page.
        Row(Modifier.background(P.Elevated), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { MarkBar {
            BarKey("H", "Heading") { words.prefix("## ") }
            BarKey("B", "Bold") { words.wrap("**") }
            BarKey("I", "Italic") { words.wrap("*") }
            BarKey("•", "List") { words.prefix("- ") }
            BarKey("☐", "Add an item to tick", onClick = onItem)
            BarKey("[[ ]]", "Link to a note") { words.put("[[") }
            BarKey("#", "Tag") { words.put("#") }
            BarKey("❝", "Quote") { words.prefix("> ") }
            BarKey("↶", "Undo", enabled = words.canUndo, onClick = words::undo)
            BarKey("↷", "Redo", enabled = words.canRedo, onClick = words::redo)
        } }
        IconButton(onClick = onDone) { Icon(Icons.Outlined.KeyboardHide, contentDescription = "Put the keyboard away", tint = P.Text, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun SourceChip(source: NoteSource?, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 44.dp).clip(SlothShapes.Round).clickable(role = Role.Button, onClickLabel = "Change where it's from", onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.heightIn(min = 36.dp).clip(SlothShapes.Round).border(1.dp, P.Control, SlothShapes.Round).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(source?.kind?.let(::kindIcon) ?: Icons.Outlined.Add, contentDescription = null, tint = P.Muted, modifier = Modifier.size(16.dp))
            Text(
                source?.label?.takeIf { it.isNotBlank() } ?: source?.url?.takeIf { it.isNotBlank() } ?: "Where it's from",
                color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun kindIcon(kind: SourceKind): ImageVector = when (kind) {
    SourceKind.BOOK -> Icons.Outlined.AutoStories
    SourceKind.WEB -> Icons.Outlined.Public
    SourceKind.CHAT -> Icons.Outlined.ChatBubbleOutline
    SourceKind.PHOTO -> Icons.Outlined.PhotoCamera
    SourceKind.OTHER -> Icons.Outlined.StickyNote2
}

@Composable
internal fun QuoteField(quote: String, onChange: (String) -> Unit, onRemove: () -> Unit) {
    Row(Modifier.height(IntrinsicSize.Min).fillMaxWidth()) {
        Box(Modifier.width(3.dp).fillMaxHeight().clip(SlothShapes.Tag).background(P.AccentSoft))
        NoteField(
            value = quote, onChange = onChange, placeholder = "The words you're quoting",
            style = SlothType.Body.copy(fontStyle = FontStyle.Italic), color = P.Muted,
            modifier = Modifier.weight(1f).padding(start = 12.dp, top = 4.dp, bottom = 4.dp)
        )
        IconButton(onClick = onRemove) { Icon(Icons.Outlined.Close, contentDescription = "Remove the quote", tint = P.Faint, modifier = Modifier.size(18.dp)) }
    }
}

@Composable
internal fun NoteField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    style: TextStyle = SlothType.Body,
    color: androidx.compose.ui.graphics.Color = P.Text
) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        textStyle = style.copy(color = color),
        cursorBrush = SolidColor(P.Accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp).semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, color = P.Faint, style = style)
                inner()
            }
        }
    )
}

/** Tick, write and remove items; Next on the keyboard starts the next item. */
@Composable
private fun Checklist(
    items: List<CheckItem>,
    today: LocalDate,
    /** (3.0.5) Goes up by one when an item was added from outside the list: the cursor goes to the last one. */
    added: Int = 0,
    onChange: (List<CheckItem>) -> Unit
) {
    if (items.isEmpty()) return
    var focusAt by remember { mutableIntStateOf(-1) }
    var seen by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(added, items.size) { if (added > seen) { seen = added; focusAt = items.lastIndex } }
    val requesters = remember { mutableMapOf<Int, FocusRequester>() }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEachIndexed { i, item ->
            val requester = requesters.getOrPut(i) { FocusRequester() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = item.done,
                    onCheckedChange = { on -> onChange(items.toMutableList().also { it[i] = item.copy(done = on) }) },
                    colors = CheckboxDefaults.colors(checkedColor = P.Accent, uncheckedColor = P.Control, checkmarkColor = P.OnAccent)
                )
                BasicTextField(
                    value = item.text,
                    onValueChange = { t -> onChange(items.toMutableList().also { it[i] = item.copy(text = t.replace('\n', ' ').take(NoteRules.MAX_ITEM)) }) },
                    singleLine = true,
                    textStyle = SlothType.Body.copy(
                        color = if (item.done) P.Muted else P.Text,
                        textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    cursorBrush = SolidColor(P.Accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next, keyboardType = KeyboardType.Text),
                    keyboardActions = KeyboardActions(onNext = {
                        if (items.size < NoteRules.MAX_ITEMS) {
                            onChange(items.toMutableList().also { it.add(i + 1, CheckItem("")) })
                            focusAt = i + 1
                        }
                    }),
                    modifier = Modifier.weight(1f).focusRequester(requester).semantics { contentDescription = "List item ${i + 1}" },
                    decorationBox = { inner ->
                        Box {
                            if (item.text.isEmpty()) Text("List item", color = P.Faint, style = SlothType.Body)
                            inner()
                        }
                    }
                )
                // (3.0.4) Moved here from an earlier day's note.
                DayNotes.since(item.from, today)?.let { Text("from $it", color = P.Faint, style = SlothType.Small, maxLines = 1, modifier = Modifier.padding(start = 8.dp)) }
                IconButton(onClick = { onChange(items.toMutableList().also { it.removeAt(i) }) }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Remove item ${i + 1}", tint = P.Faint, modifier = Modifier.size(18.dp))
                }
            }
        }
        if (items.size < NoteRules.MAX_ITEMS) {
            SmallAction(Icons.Outlined.Add, "List item") {
                onChange(items + CheckItem(""))
                focusAt = items.size
            }
        }
    }
    LaunchedEffect(focusAt, items.size) {
        if (focusAt in items.indices) {
            runCatching { requesters[focusAt]?.requestFocus() }
            focusAt = -1
        }
    }
}

@Composable
internal fun SmallAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 44.dp).clip(SlothShapes.Round).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = P.Accent, modifier = Modifier.size(18.dp))
        Text(label, color = P.Accent, style = SlothType.Small)
    }
}

/** Where a note's words came from: a book (and page), a web page (and link) or anything else with a name. */
@Composable
internal fun SourceDialog(initial: NoteSource?, onDismiss: () -> Unit, onSave: (NoteSource?) -> Unit) {
    val kinds = buildList {
        add(SourceKind.BOOK); add(SourceKind.WEB); add(SourceKind.OTHER)
        initial?.kind?.takeIf { it !in this }?.let(::add)
    }
    var kind by remember { mutableStateOf(initial?.kind ?: SourceKind.BOOK) }
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var page by remember { mutableStateOf(initial?.page.orEmpty()) }
    var url by remember { mutableStateOf(initial?.url.orEmpty()) }
    val linkOk = url.isBlank() || NoteRules.safeUrl(url.trim())
    val filled = title.isNotBlank() || (kind == SourceKind.WEB && url.isNotBlank())
    EditDialog(
        title = "Where it's from",
        onDismiss = onDismiss,
        onSave = {
            // Still the same paper, whatever page you say: its link stays.
            val same = initial?.book.orEmpty().takeIf { kind == SourceKind.BOOK && title.trim() == initial?.title }.orEmpty()
            onSave(NoteRules.cleanSource(NoteSource(kind, title, if (kind == SourceKind.BOOK) page else "", if (kind == SourceKind.WEB) url else "", same)))
        },
        canSave = linkOk && filled,
        onDelete = if (initial != null) ({ onSave(null) }) else null
    ) {
        Segments(kinds.map(::kindName), kinds.indexOf(kind)) { kind = kinds[it] }
        FormField(if (kind == SourceKind.BOOK) "Book or document" else "Title", title, { title = it.take(NoteRules.MAX_TITLE) })
        if (kind == SourceKind.BOOK) FormField("Page or chapter", page, { page = it.take(NoteRules.MAX_PAGE) }, hint = "p. 27")
        if (kind == SourceKind.WEB) {
            FormField("Link", url, { url = it.take(NoteRules.MAX_URL) }, hint = "https://…")
            if (!linkOk) Text("Only web links (https://…) are kept with a note.", color = P.Warning, style = SlothType.Small)
        }
    }
}

private fun kindName(kind: SourceKind) = when (kind) {
    SourceKind.BOOK -> "Book"
    SourceKind.WEB -> "Web"
    SourceKind.CHAT -> "Chat"
    SourceKind.PHOTO -> "Photo"
    SourceKind.OTHER -> "Other"
}

internal fun ago(time: Long): String =
    DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
