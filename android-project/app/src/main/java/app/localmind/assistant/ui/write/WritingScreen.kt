package app.localmind.assistant.ui.write

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.BinderNode
import app.localmind.assistant.domain.write.Books
import app.localmind.assistant.domain.write.Compile
import app.localmind.assistant.domain.write.CompileSettings
import app.localmind.assistant.domain.write.Find
import app.localmind.assistant.domain.write.Jots
import app.localmind.assistant.domain.write.Pace
import app.localmind.assistant.domain.write.Project
import app.localmind.assistant.domain.write.Shape
import app.localmind.assistant.domain.write.Snapshots
import app.localmind.assistant.domain.write.WriteFont
import app.localmind.assistant.domain.write.WriteSize
import app.localmind.assistant.domain.write.WriteSpacing
import app.localmind.assistant.domain.write.WriteWidth
import app.localmind.assistant.domain.write.WritingPage
import app.localmind.assistant.ui.common.DateField
import app.localmind.assistant.ui.common.Immersive
import app.localmind.assistant.ui.common.LockQuestion
import app.localmind.assistant.ui.common.LockStrip
import app.localmind.assistant.ui.common.LockedCard
import app.localmind.assistant.ui.common.RailAside
import app.localmind.assistant.ui.common.Room
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothField
import app.localmind.assistant.ui.common.SlothPanel
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.Toggle
import app.localmind.assistant.ui.common.rememberUnlocker
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothFonts
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothTheme
import app.localmind.assistant.ui.theme.SlothType
import java.text.DateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * (2.74) Writing, under Know: projects of long writing (manifestos, essays, books), each a binder
 * of folders and documents. Kept on the tablet and in backups; private by default.
 */
@Composable
fun WritingScreen(viewModel: WritingViewModel, onBack: () -> Unit) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val project by viewModel.project.collectAsStateWithLifecycle()
    val doc by viewModel.doc.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.say(null) } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.flush() }

    Box(Modifier.fillMaxSize().background(P.Canvas)) {
        val p = project
        if (p == null) {
            Column(Modifier.fillMaxSize()) {
                var creating by rememberSaveable { mutableStateOf(false) }
                SlothTopBar(
                    title = "Write",
                    subtitle = "${projects.size} ${if (projects.size == 1) "project" else "projects"} · ${projects.sumOf { Binder.draftWords(it) }.grouped()} words",
                    onBack = onBack,
                    actions = { SlothButton("New project", primary = true, modifier = Modifier.padding(end = 8.dp)) { creating = true } }
                )
                ProjectList(projects, deleted, viewModel, onNew = { creating = true })
                if (creating) NewProjectDialog(onDone = { title, shape -> creating = false; if (title != null) viewModel.create(title, shape) })
            }
        } else {
            ProjectView(viewModel, p, doc)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}


private fun ago(t: Long): String = if (t <= 0) "" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(t))

// --- the projects ----------------------------------------------------------------------------------

@Composable
private fun ProjectList(projects: List<Project>, deleted: List<Project>, vm: WritingViewModel, onNew: () -> Unit) {
    var showDeleted by rememberSaveable { mutableStateOf(false) }
    val locks by Locks.status.collectAsStateWithLifecycle()
    val locked = locks.of(Locks.Kind.PROJECT)
    val unlocker = rememberUnlocker()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 900.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (projects.isEmpty() && locked.isEmpty()) {
                SlothPanel {
                    Text("Somewhere for long writing", style = SlothType.Heading, color = P.Text)
                    Text(
                        "A manifesto, an essay, a book: each project is a binder of folders and documents, written in plain Markdown and shown styled. It stays on this tablet and in your backups.",
                        style = SlothType.Body, color = P.Muted
                    )
                    SlothButton("Start a project", primary = true, onClick = onNew)
                }
            }
            projects.forEach { p -> ProjectCard(p) { vm.openProject(p.id) } }
            // (2.99) Opened with your fingerprint or PIN.
            locked.forEach { i -> LockedCard(i, locks) { unlocker.unlock("Open a locked project") { vm.openLocked(i.id) } } }
            if (deleted.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Row).clickable(role = Role.Button) { showDeleted = !showDeleted },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recently deleted · ${deleted.size}", style = SlothType.Body, color = P.Muted, modifier = Modifier.weight(1f))
                    Text(if (showDeleted) "Hide" else "Show", style = SlothType.Small, color = P.Accent)
                }
                if (showDeleted) deleted.forEach { p ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = SlothType.Body, color = P.Text)
                            val left = Binder.TRASH_DAYS - ((System.currentTimeMillis() - p.deletedAt) / DAY_MS).toInt()
                            Text("${left.coerceAtLeast(0)} days left · ${Binder.draftWords(p).grouped()} words", style = SlothType.Small, color = P.Faint)
                        }
                        SlothButton("Put back") { vm.undeleteProject(p.id) }
                    }
                }
            }
            Text(
                "Projects are kept on this tablet and in your backups. Deleted ones, and deleted documents, wait ${Binder.TRASH_DAYS} days before they go.",
                style = SlothType.Small, color = P.Faint, modifier = Modifier.padding(vertical = 12.dp)
            )
        }
    }
}

private const val DAY_MS = 24 * 60 * 60 * 1000L

@Composable
private fun ProjectCard(p: Project, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card)
            .clickable(role = Role.Button, onClick = onOpen).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.title, style = SlothType.Heading, color = P.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p.private) Icon(Icons.Outlined.VisibilityOff, contentDescription = "Private", tint = P.Faint, modifier = Modifier.size(16.dp))
        }
        Text("${Binder.draftWords(p).grouped()} words", style = SlothType.Body, color = P.Muted)
        // (2.81) Jots from the bubble or Notes not opened yet.
        val fresh = Binder.freshJots(p)
        if (fresh > 0) Text("$fresh new ${if (fresh == 1) "jot" else "jots"}", style = SlothType.Small, color = P.Accent)
        Text("${Shape.of(p.shape).label} · edited ${ago(p.updatedAt)}", style = SlothType.Small, color = P.Faint)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewProjectDialog(onDone: (String?, Shape) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var shape by rememberSaveable { mutableStateOf(Shape.BLANK) }
    AlertDialog(
        onDismissRequest = { onDone(null, shape) },
        containerColor = P.Elevated,
        title = { Text("New project", style = SlothType.Heading, color = P.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SlothField(value = title, onChange = { title = it }, label = "Title", max = Binder.MAX_TITLE)
                SectionLabel("Start from")
                Shape.entries.forEach { s ->
                    val on = s == shape
                    Column(
                        Modifier.fillMaxWidth().clip(SlothShapes.Row).background(if (on) P.AccentSoft else P.Card)
                            .border(1.dp, if (on) P.Accent else P.Border, SlothShapes.Row)
                            .clickable(role = Role.Button) { shape = s }.semantics { selected = on }.padding(10.dp)
                    ) {
                        Text(s.label, style = SlothType.Body, color = if (on) P.Accent else P.Text)
                        Text(s.blurb, style = SlothType.Small, color = P.Muted)
                    }
                }
                Text("Only a starting point: rename or delete any of it.", style = SlothType.Small, color = P.Faint)
            }
        },
        confirmButton = { TextButton(onClick = { onDone(title, shape) }) { Text("Create", color = P.Accent) } },
        dismissButton = { TextButton(onClick = { onDone(null, shape) }) { Text("Cancel", color = P.Muted) } }
    )
}

// --- a project -----------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ProjectView(vm: WritingViewModel, p: Project, doc: OpenDoc?) {
    var settings by rememberSaveable { mutableStateOf(false) }
    var trashOpen by rememberSaveable { mutableStateOf(false) }
    var actionsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var movingFor by rememberSaveable { mutableStateOf<String?>(null) }
    var targets by rememberSaveable { mutableStateOf(false) }
    var snapshots by rememberSaveable { mutableStateOf(false) }
    var about by rememberSaveable { mutableStateOf(false) }
    var focus by rememberSaveable { mutableStateOf(false) }
    // (2.87) The binder button beside the arrow: on a wide page it folds the binder away, on a
    // narrow one it opens the binder over the document.
    var binderShown by rememberSaveable { mutableStateOf(true) }
    var binderSheet by rememberSaveable { mutableStateOf(false) }
    val typing = WindowInsets.isImeVisible
    // (3.0.6) Synonyms, meanings and translations of the word at the cursor.
    val words = rememberWordsBeside()
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(words.wanted) { if (words.wanted > 0) { keyboard?.hide(); vm.closeFind() } }
    val find by vm.find.collectAsStateWithLifecycle()
    val day = LocalDate.now().toEpochDay()
    val today = Binder.today(p, day)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val here = room()
        val wide = here.wide
        // (3.0.2) The rail stays, whichever way the tablet is held; full screen is what puts it away. Only a phone on
        // its side, with the keyboard up, has too little left for both.
        RailAside(typing && doc != null && here == Room.PHONE_SIDEWAYS)
        // Read here: inside a Row or the top bar's actions, the layout scopes hide maxWidth.
        val roomForInspector = maxWidth >= 1100.dp
        val tall = maxHeight >= 600.dp
        val half = maxHeight * 0.45f
        BackHandler(enabled = !wide && doc != null) { vm.closeDoc() }
        BackHandler(enabled = wide || doc == null) { vm.closeProject() }
        BackHandler(enabled = words.open && doc != null) { words.toggle() }
        BackHandler(enabled = find != null) { vm.closeFind() }
        // Declared last, so it's the one Back reaches first.
        BackHandler(enabled = focus && doc != null) { focus = false }
        // (2.77) Full screen: the app's places (the rail on the left, or the bar below) and the
        // system's bars go too, while the page is the only thing shown.
        Immersive(focus && doc != null)
        val node = doc?.let { Binder.find(p, it.id) }
        if (focus && doc != null) {
            DocumentPane(vm, p, doc, node, today, find, Modifier.fillMaxSize(), onLeaveFocus = { focus = false })
        } else Column(Modifier.fillMaxSize()) {
            val crumbs = doc?.let { d -> Binder.path(p, d.id).drop(1).joinToString(" › ") { it.title } }
            SlothTopBar(
                title = if (!wide && doc != null) node?.title ?: "Document" else p.title,
                subtitle = if (!wide && doc != null) "${doc.words.grouped()} words · ${if (doc.saved) "saved" else "saving…"}"
                else listOfNotNull("${Binder.draftWords(p).grouped()} words in Draft", todayLine(today), if (p.private) "private" else null, crumbs)
                    .joinToString(" · "),
                onBack = { if (!wide && doc != null) vm.closeDoc() else vm.closeProject() },
                // (2.87) Without a document the binder is the page itself, so there's nothing to open.
                beside = if (wide || doc != null) ({
                    IconButton(onClick = { if (wide) binderShown = !binderShown else binderSheet = true }) {
                        Icon(
                            Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = if (!wide) "Open the binder" else if (binderShown) "Hide the binder" else "Show the binder",
                            tint = if (wide && binderShown) P.Accent else P.Muted
                        )
                    }
                }) else null,
                actions = {
                    IconButton(onClick = { if (find == null) vm.openFind() else vm.closeFind() }) {
                        Icon(Icons.Outlined.Search, contentDescription = if (find == null) "Find and replace" else "Close find", tint = if (find == null) P.Muted else P.Accent)
                    }
                    if (doc != null) IconButton(onClick = { vm.closeFind(); focus = true }) {
                        Icon(Icons.Outlined.Fullscreen, contentDescription = "Full screen", tint = P.Muted)
                    }
                    ProjectMenu(
                        hasDoc = doc != null, phone = !roomForInspector,
                        onTargets = { targets = true }, onSnapshots = { vm.loadSnaps(); snapshots = true },
                        onAbout = { about = true }, onSettings = { settings = true }
                    )
                }
            )
            val locks by Locks.status.collectAsStateWithLifecycle()
            if (locks.has(Locks.Kind.PROJECT, p.id)) LockStrip(onLockNow = vm::lockNow)
            if (wide) {
                SideEffect { words.covered = find != null }
                Row(Modifier.fillMaxSize()) {
                    // With no document open the binder always shows: it's the only way to one.
                    if (binderShown || doc == null) {
                        BinderPane(vm, p, doc?.id, Modifier.width(260.dp).fillMaxHeight(), onActions = { actionsFor = it }, onTrash = { trashOpen = true })
                        VerticalDivider(color = P.Border)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        if (doc != null) DocumentPane(vm, p, doc, node, today, find, Modifier.fillMaxSize(), words)
                        else NoDocument(Modifier.fillMaxSize())
                    }
                    // Find, or the inspector when there's room for it beside a page of text.
                    val f = find
                    if (f != null) {
                        VerticalDivider(color = P.Border)
                        FindPanel(vm, f, doc, Modifier.width(300.dp).fillMaxHeight())
                    } else if (doc != null && words.open) {
                        VerticalDivider(color = P.Border)
                        WordsPanel(words, Modifier.width(if (roomForInspector) 320.dp else 300.dp).fillMaxHeight())
                    } else if (doc != null && node != null && roomForInspector) {
                        VerticalDivider(color = P.Border)
                        Inspector(vm, doc, node, Modifier.width(240.dp).fillMaxHeight(), onSnapshots = { vm.loadSnaps(); snapshots = true }, onMove = { movingFor = node.id })
                    }
                }
            } else {
                find?.let { f -> FindPanel(vm, f, doc, Modifier.fillMaxWidth().heightIn(max = 320.dp), compact = true) }
                if (doc != null) {
                    DocumentPane(vm, p, doc, node, today, find, Modifier.fillMaxWidth().weight(1f), words)
                    // With the keyboard up on a phone there's no room for both, unless it's the panel's own field being typed in.
                    val covered = typing && !words.typing && !tall
                    SideEffect { words.covered = covered || find != null }
                    if (words.open && find == null && !covered) {
                        HorizontalDivider(color = P.Border)
                        WordsPanel(words, Modifier.fillMaxWidth().height(if (words.typing && !tall) half * 1.5f else half))
                    }
                } else BinderPane(vm, p, null, Modifier.fillMaxSize(), onActions = { actionsFor = it }, onTrash = { trashOpen = true })
            }
        }
        // (2.87) The binder over the document, to go from one to another without leaving the page.
        if (binderSheet && !wide && doc != null) {
            ModalBottomSheet(onDismissRequest = { binderSheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Canvas) {
                BinderPane(
                    vm, p, doc.id, Modifier.fillMaxWidth().fillMaxHeight(0.8f).navigationBarsPadding(),
                    onActions = { binderSheet = false; actionsFor = it }, onTrash = { binderSheet = false; trashOpen = true },
                    onOpened = { binderSheet = false }
                )
            }
        }
    }
    // Each shows only while its item is still in the binder.
    actionsFor?.let { id ->
        Binder.find(p, id)?.let { n ->
            NodeActions(
                vm, p, n, onDismiss = { actionsFor = null },
                onRename = { actionsFor = null; renaming = id },
                onMove = { actionsFor = null; movingFor = id }
            )
        }
    }
    renaming?.let { id ->
        Binder.find(p, id)?.let { n -> RenameDialog(n.title, onDone = { t -> renaming = null; if (t != null) vm.rename(id, t) }) }
    }
    movingFor?.let { id -> MoveToSheet(p, id, onDismiss = { movingFor = null }, onPick = { folder -> movingFor = null; vm.moveInto(id, folder) }) }
    if (trashOpen) TrashSheet(vm, p, onDismiss = { trashOpen = false })
    if (settings) SettingsSheet(vm, p, doc, onDismiss = { settings = false })
    if (targets) TargetsSheet(vm, p, day, onDismiss = { targets = false })
    if (snapshots && doc != null) SnapshotsSheet(vm, p, doc, onDismiss = { snapshots = false; vm.readSnap(null) })
    if (about && doc != null) {
        Binder.find(p, doc.id)?.let { n -> AboutSheet(vm, doc, n, onDismiss = { about = false }, onSnapshots = { about = false; vm.loadSnaps(); snapshots = true }, onMove = { about = false; movingFor = n.id }) }
    }
}

/** "today +312", or "412 of 500 today" with a goal; null before anything's written today without one. */
internal fun todayLine(t: Binder.Today): String? = when {
    t.goal > 0 -> "${t.written.coerceAtLeast(0).grouped()} of ${t.goal.grouped()} today"
    t.written != 0 -> "today ${if (t.written > 0) "+" else "−"}${kotlin.math.abs(t.written).grouped()}"
    else -> null
}

@Composable
private fun ProjectMenu(hasDoc: Boolean, phone: Boolean, onTargets: () -> Unit, onSnapshots: () -> Unit, onAbout: () -> Unit, onSettings: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = P.Muted) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
            if (hasDoc && phone) DropdownMenuItem(text = { Text("This document", color = P.Text) }, onClick = { menu = false; onAbout() })
            if (hasDoc) DropdownMenuItem(text = { Text("Snapshots", color = P.Text) }, onClick = { menu = false; onSnapshots() })
            DropdownMenuItem(text = { Text("Targets", color = P.Text) }, onClick = { menu = false; onTargets() })
            DropdownMenuItem(text = { Text("Export and settings", color = P.Text) }, onClick = { menu = false; onSettings() })
        }
    }
}

@Composable
private fun NoDocument(modifier: Modifier) {
    Box(modifier.padding(32.dp), contentAlignment = Alignment.Center) {
        Text("Pick a document in the binder, or add one.", style = SlothType.Body, color = P.Muted)
    }
}

// --- the binder ------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun BinderPane(vm: WritingViewModel, p: Project, openDoc: String?, modifier: Modifier, onActions: (String) -> Unit, onTrash: () -> Unit, onOpened: () -> Unit = {}) {
    val open by vm.openFolders.collectAsStateWithLifecycle()
    val rows = remember(p, open) { Binder.rows(p, open) }
    Column(modifier) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            items(rows, key = { it.node.id }) { row ->
                val n = row.node
                val on = n.id == openDoc
                val root = Binder.isRoot(n.id)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Row).background(if (on) P.AccentSoft else P.Canvas)
                        .combinedClickable(
                            role = Role.Button,
                            onClick = { if (n.isFolder) vm.toggleFolder(n.id) else { vm.openDoc(n.id); onOpened() } },
                            onLongClick = { onActions(n.id) },
                            onLongClickLabel = "Actions for ${n.title}"
                        )
                        .semantics { selected = on; contentDescription = (if (n.isFolder) "Folder " else if (n.fresh) "New jot " else "Document ") + n.title }
                        .padding(start = (8 + row.depth * 16).dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        when { n.isDocument -> Icons.Outlined.Description; row.open -> Icons.Outlined.FolderOpen; else -> Icons.Outlined.Folder },
                        contentDescription = null, tint = if (on) P.Accent else P.Muted, modifier = Modifier.size(18.dp)
                    )
                    Text(
                        n.title, style = if (root) SlothType.Heading else SlothType.Body, color = if (on) P.Accent else P.Text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    // (2.81) A jot not opened yet.
                    if (n.fresh) Text("new", style = SlothType.Small, color = P.Accent)
                    val words = Binder.words(n)
                    Text(
                        when {
                            (n.id == Binder.NOTES || n.id == Binder.RESEARCH) && p.targets.draftOnly -> "not counted"
                            n.target > 0 -> "${words.grouped()}/${n.target.grouped()}"
                            words > 0 -> words.grouped()
                            else -> ""
                        },
                        style = SlothType.Small, color = P.Faint
                    )
                    // (2.86) ⋯ on the open row only: a column of them down every row was noise. Any row's
                    // actions are a long press away (labelled for TalkBack). (2.95.12) An open folder is
                    // an open row too: a folder could never be the open document, so it never had its ⋯.
                    if (on || (n.isFolder && row.open)) IconButton(onClick = { onActions(n.id) }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Actions for ${n.title}", tint = P.Faint) }
                    else Spacer(Modifier.width(8.dp))
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Row).clickable(role = Role.Button, onClick = onTrash).padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Trash" + if (p.trash.isNotEmpty()) " · ${p.trash.size}" else "", style = SlothType.Body, color = P.Muted)
                }
            }
        }
        HorizontalDivider(color = P.Border)
        FlowRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val near = openDoc ?: Binder.DRAFT
            SlothButton("+ Document") { vm.add(near, folder = false); onOpened() }
            SlothButton("+ Folder") { vm.add(near, folder = true) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NodeActions(vm: WritingViewModel, p: Project, n: BinderNode, onDismiss: () -> Unit, onRename: () -> Unit, onMove: () -> Unit) {
    val root = Binder.isRoot(n.id)
    val parent = Binder.parentOf(p, n.id)
    val index = parent?.children?.indexOfFirst { it.id == n.id } ?: -1
    val canIndent = parent != null && index > 0 && parent.children[index - 1].isFolder
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(n.title, style = SlothType.Title, color = P.Text, modifier = Modifier.semantics { heading() })
            Text(
                if (root) "One of the project's three folders: it stays." else "${Binder.words(n).grouped()} words" + if (n.isFolder) " in ${Binder.documents(n).size} documents" else "",
                style = SlothType.Small, color = P.Muted
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SlothButton("New document here") { onDismiss(); vm.add(n.id, folder = false) }
                SlothButton("New folder here") { onDismiss(); vm.add(n.id, folder = true) }
                if (!root) {
                    SlothButton("Rename", onClick = onRename)
                    if (index > 0) SlothButton("Up") { vm.move(n.id, -1) }
                    if (parent != null && index < parent.children.lastIndex) SlothButton("Down") { vm.move(n.id, 1) }
                    if (canIndent) SlothButton("Into the folder above") { vm.indent(n.id) }
                    if (parent != null && !Binder.isRoot(parent.id)) SlothButton("Out of “${parent.title}”") { vm.outdent(n.id) }
                    SlothButton("Move to…", onClick = onMove)
                    SlothButton("Trash") { onDismiss(); vm.trash(n.id) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoveToSheet(p: Project, id: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val rows = remember(p, id) { Binder.foldersFor(p, id) }
    val current = Binder.parentOf(p, id)?.id
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
            Text("Move to", style = SlothType.Title, color = P.Text, modifier = Modifier.semantics { heading() }.padding(bottom = 8.dp))
            rows.forEach { r ->
                val here = r.node.id == current
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Row)
                        .clickable(enabled = !here, role = Role.Button) { onPick(r.node.id) }
                        .padding(start = (r.depth * 16).dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Folder, contentDescription = null, tint = P.Muted, modifier = Modifier.size(18.dp))
                    Text(r.node.title + if (here) " (it's here)" else "", style = SlothType.Body, color = if (here) P.Faint else P.Text)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrashSheet(vm: WritingViewModel, p: Project, onDismiss: () -> Unit) {
    var emptying by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Trash", style = SlothType.Title, color = P.Text, modifier = Modifier.semantics { heading() })
            if (p.trash.isEmpty()) Text("Nothing in the trash.", style = SlothType.Body, color = P.Muted)
            p.trash.sortedByDescending { it.at }.forEach { t ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.node.title, style = SlothType.Body, color = P.Text)
                        val left = Binder.TRASH_DAYS - ((System.currentTimeMillis() - t.at) / DAY_MS).toInt()
                        Text("${left.coerceAtLeast(0)} days left · ${Binder.words(t.node).grouped()} words", style = SlothType.Small, color = P.Faint)
                    }
                    SlothButton("Put back") { vm.restore(t.node.id) }
                }
            }
            if (p.trash.isNotEmpty()) {
                if (emptying) {
                    Text("Everything in the trash goes for good.", style = SlothType.Small, color = P.Warning)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SlothButton("Empty it") { emptying = false; vm.emptyTrash() }
                        SlothButton("Keep") { emptying = false }
                    }
                } else SlothButton("Empty the trash") { emptying = true }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsSheet(vm: WritingViewModel, p: Project, doc: OpenDoc?, onDismiss: () -> Unit) {
    val locks by Locks.status.collectAsStateWithLifecycle()
    val locked = locks.has(Locks.Kind.PROJECT, p.id)
    var locking by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var whole by rememberSaveable { mutableStateOf(true) }
    var plain by rememberSaveable { mutableStateOf(false) }
    // (2.78) Compile: null for Markdown or plain text, else Word, EPUB or PDF.
    var book by rememberSaveable { mutableStateOf<WritingViewModel.BookFormat?>(null) }
    var headings by rememberSaveable { mutableStateOf(true) }
    var separator by rememberSaveable { mutableStateOf(true) }
    var strip by rememberSaveable { mutableStateOf(false) }
    val all = whole || doc == null
    val options = Compile.Options(plain = plain, headings = headings, separator = separator && all, stripMarks = plain && strip)
    val markdown = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri -> uri?.let { vm.export(it, all, options) } }
    val text = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri -> uri?.let { vm.export(it, all, options) } }
    val docx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(WritingViewModel.BookFormat.DOCX.mime)) { uri -> uri?.let { vm.compile(it, all, WritingViewModel.BookFormat.DOCX) } }
    val epub = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(WritingViewModel.BookFormat.EPUB.mime)) { uri -> uri?.let { vm.compile(it, all, WritingViewModel.BookFormat.EPUB) } }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(WritingViewModel.BookFormat.PDF.mime)) { uri -> uri?.let { vm.compile(it, all, WritingViewModel.BookFormat.PDF) } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(p.title, style = SlothType.Title, color = P.Text, modifier = Modifier.semantics { heading() })
            Text("${Binder.draftWords(p).grouped()} words in Draft · started ${ago(p.createdAt)}", style = SlothType.Small, color = P.Muted)

            SectionLabel("Export")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SlothChip("The Draft", on = all) { whole = true }
                if (doc != null) SlothChip("This document", on = !all) { whole = false }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SlothChip("Markdown (.md)", on = book == null && !plain) { book = null; plain = false }
                SlothChip("Plain text (.txt)", on = book == null && plain) { book = null; plain = true }
                WritingViewModel.BookFormat.entries.forEach { f -> SlothChip(f.label, on = book == f) { book = f } }
            }
            val words = if (all) Binder.draftWords(p) else doc?.words ?: 0
            val chosen = book
            if (chosen == null) {
                Toggle("Folder and document titles as headings", headings) { headings = it }
                if (all) Toggle("A blank line and ${Compile.SEPARATOR} between documents", separator) { separator = it }
                if (plain) Toggle("Leave out the marks (# > * and the like)", strip) { strip = it }
                SlothButton("Export ${words.grouped()} words", primary = true) {
                    val title = if (all) p.title else doc?.let { d -> Binder.find(p, d.id)?.title } ?: p.title
                    val name = Compile.fileName(title, plain)
                    if (plain) text.launch(name) else markdown.launch(name)
                }
                Text("To a file you pick. Only the Draft goes in, not Notes or Research.", style = SlothType.Small, color = P.Faint)
            } else {
                CompileOptions(vm, p, chosen, all)
                SlothButton("Compile ${words.grouped()} words", primary = true) {
                    val name = vm.compileName(all, chosen)
                    when (chosen) {
                        WritingViewModel.BookFormat.DOCX -> docx.launch(name)
                        WritingViewModel.BookFormat.EPUB -> epub.launch(name)
                        WritingViewModel.BookFormat.PDF -> pdf.launch(name)
                    }
                }
                Text(
                    "Made on this device, to a file you pick. Only the Draft goes in, not Notes or Research. Headings, quotes, lists, bold and italic carry over.",
                    style = SlothType.Small, color = P.Faint
                )
            }

            // (2.77) The page's colour, on this device, for every project.
            SectionLabel("The page")
            val pageColour by vm.page.collectAsStateWithLifecycle()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WritingPage.entries.forEach { c -> SlothChip(c.label, on = pageColour == c) { vm.setPage(c) } }
            }
            Text("For every project on this device. Full screen (⛶) is just the page, with the app's places and the phone's bars hidden too.", style = SlothType.Small, color = P.Faint)
            LookOptions(vm)

            SectionLabel("Private")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Keep it out of answers", style = SlothType.Body, color = P.Text)
                    Text(
                        "On, neither Ask my tablet nor a chat can read this project. Off, they can when you ask about your writing; what a chat quotes stays in that chat.",
                        style = SlothType.Small, color = P.Muted
                    )
                }
                Switch(checked = p.private, onCheckedChange = vm::setPrivate, colors = SwitchDefaults.colors(checkedTrackColor = P.Accent, checkedThumbColor = P.OnAccent))
            }
            Text("In backups: always (encrypted when your backup has a password), snapshots too.", style = SlothType.Small, color = P.Faint)

            // (2.99) Opens only with your fingerprint or PIN.
            SectionLabel("The project")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SlothButton("Rename the project") { renaming = true }
                SlothButton(if (locked) "Remove the lock" else "Lock the project") { if (locked) { onDismiss(); vm.unlockProject() } else locking = true }
            }
            if (locked) Text("To delete it, remove its lock first.", style = SlothType.Small, color = P.Muted)
            else if (deleting) {
                Text("It's kept for ${Binder.TRASH_DAYS} days under Recently deleted, then it goes.", style = SlothType.Small, color = P.Warning)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SlothButton("Delete the project") { deleting = false; onDismiss(); vm.deleteProject(p.id) }
                    SlothButton("Keep it") { deleting = false }
                }
            } else SlothButton("Delete the project") { deleting = true }
        }
    }
    if (renaming) RenameDialog(p.title, onDone = { t -> renaming = false; if (t != null) vm.renameProject(t) })
    if (locking) LockQuestion("project", onDismiss = { locking = false }, onLock = { onDismiss(); vm.lockProject() })
}

/** (2.80) The page's font (each shown in itself), the text's size, line spacing and column width. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookOptions(vm: WritingViewModel) {
    val look by vm.look.collectAsStateWithLifecycle()
    SectionLabel("Font")
    WriteFont.entries.forEach { f ->
        val on = look.font == f
        Row(
            Modifier.fillMaxWidth().clip(SlothShapes.Card).background(if (on) P.AccentSoft else P.Card)
                .border(1.dp, if (on) P.Accent else P.Border, SlothShapes.Card)
                .clickable(role = Role.Button) { vm.setLook(look.copy(font = f)) }
                .semantics { selected = on }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(f.label, style = SlothType.Heading.copy(fontFamily = WriteFonts.family(f)), color = if (on) P.Accent else P.Text)
                Text(f.blurb, style = SlothType.Small.copy(fontFamily = WriteFonts.family(f)), color = P.Muted)
            }
        }
    }
    Text("Chinese, Japanese and Korean show in the device's own font inside any of these.", style = SlothType.Small, color = P.Faint)
    SectionLabel("Size")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WriteSize.entries.forEach { s -> SlothChip(s.label, on = look.size == s, spoken = "Text size ${s.label}") { vm.setLook(look.copy(size = s)) } }
    }
    SectionLabel("Line spacing")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WriteSpacing.entries.forEach { s -> SlothChip(s.label, on = look.spacing == s) { vm.setLook(look.copy(spacing = s)) } }
    }
    SectionLabel("Width")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WriteWidth.entries.forEach { w -> SlothChip(w.label, on = look.width == w, spoken = "Column width ${w.label}") { vm.setLook(look.copy(width = w)) } }
    }
}

/** (2.78) How the project compiles: kept with it, so next time it's the same. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompileOptions(vm: WritingViewModel, p: Project, format: WritingViewModel.BookFormat, whole: Boolean) {
    val c = p.compile
    var title by rememberSaveable(p.id) { mutableStateOf(c.title) }
    var author by rememberSaveable(p.id) { mutableStateOf(c.author) }
    Toggle("A title page", c.titlePage) { vm.setCompile(p.compile.copy(titlePage = it)) }
    if (c.titlePage) {
        SlothField(value = title, onChange = { t -> title = t; vm.setCompile(p.compile.copy(title = t)) }, label = "Title", placeholder = p.title, max = Binder.MAX_TITLE)
        SlothField(value = author, onChange = { a -> author = a; vm.setCompile(p.compile.copy(author = a)) }, label = "By (if you like)", max = CompileSettings.MAX_NAME)
    }
    SectionLabel("Font")
    val look by vm.look.collectAsStateWithLifecycle()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SlothChip("Serif", on = c.font == CompileSettings.SERIF) { vm.setCompile(p.compile.copy(font = CompileSettings.SERIF)) }
        SlothChip("Sans", on = c.font == CompileSettings.SANS) { vm.setCompile(p.compile.copy(font = CompileSettings.SANS)) }
        // (2.80) The font you write in.
        SlothChip(look.font.label, on = c.font == look.font.name) { vm.setCompile(p.compile.copy(font = look.font.name)) }
    }
    if (format != WritingViewModel.BookFormat.PDF && WriteFont.entries.any { it.name == c.font }) {
        Text("A PDF carries the font itself. Word and EPUB name it: they show it where it's installed, and a close one where it isn't.", style = SlothType.Small, color = P.Faint)
    }
    if (format != WritingViewModel.BookFormat.EPUB) {
        SectionLabel("Page")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Books.PAGES.forEach { size -> SlothChip(if (size == "LETTER") "Letter" else size, on = c.page == size) { vm.setCompile(p.compile.copy(page = size)) } }
        }
    } else {
        Text("An EPUB fits the reader's screen; each new page below starts a chapter.", style = SlothType.Small, color = P.Faint)
    }
    Toggle("Folder and document titles as headings", c.headings) { vm.setCompile(p.compile.copy(headings = it)) }
    if (whole) {
        Toggle("Each folder at the top of the Draft on a new page", c.newPagePerFolder) { vm.setCompile(p.compile.copy(newPagePerFolder = it)) }
        Toggle("${Compile.SEPARATOR} between documents", c.separator) { vm.setCompile(p.compile.copy(separator = it)) }
    }
}

@Composable
private fun RenameDialog(current: String, onDone: (String?) -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        containerColor = P.Elevated,
        title = { Text("Rename", style = SlothType.Heading, color = P.Text) },
        text = { SlothField(value = name, onChange = { name = it }, label = "Title", max = Binder.MAX_TITLE) },
        confirmButton = { TextButton(onClick = { onDone(name) }, enabled = name.isNotBlank()) { Text("Rename", color = P.Accent) } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel", color = P.Muted) } }
    )
}

// --- a document ------------------------------------------------------------------------------------

@Composable
private fun DocumentPane(vm: WritingViewModel, p: Project, doc: OpenDoc, node: BinderNode?, today: Binder.Today, find: FindUi?, modifier: Modifier, beside: WordsBeside? = null, onLeaveFocus: (() -> Unit)? = null) {
    val focus = onLeaveFocus != null
    val query = find?.query.orEmpty()
    val options = find?.options
    val found = remember(doc.text, query, options) { if (options == null || query.isEmpty()) emptyList() else Find.matches(doc.text, query, options) }
    val current = if (find != null && find.doc == doc.id) found.getOrNull(find.index) else null
    val target = node?.target ?: 0
    val words = if (target > 0) "${doc.words.grouped()} of ${target.grouped()} words" else "${doc.words.grouped()} words"
    val line = listOfNotNull(words, if (p.targets.draftOnly && node != null && Binder.rootOf(p, node.id) != Binder.DRAFT) null else todayLine(today)).joinToString(" · ")
    val pageColour by vm.page.collectAsStateWithLifecycle()
    val look by vm.look.collectAsStateWithLifecycle()
    PageColours(pageColour) {
    Column(modifier.background(P.Canvas)) {
        // (2.95.12) The way out, in sight and in a row of its own. It was a strip over the top of the
        // page that nothing showed, and a tap on a line scrolled up under it left full screen.
        if (onLeaveFocus != null) Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout), horizontalArrangement = Arrangement.End
        ) {
            IconButton(onClick = onLeaveFocus) { Icon(Icons.Outlined.FullscreenExit, contentDescription = "Leave full screen", tint = P.Faint) }
        }
        androidx.compose.runtime.key(doc.id) {
            WriterEditor(
                doc.text, vm::edit, Modifier.weight(1f).fillMaxWidth(), focus = focus, title = node?.title ?: "Document",
                found = found, current = current, look = look, words = beside
            )
        }
        if (focus) {
            Text(line, style = SlothType.Small, color = P.Faint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        } else {
            Row(Modifier.fillMaxWidth().background(P.Canvas).padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(line, style = SlothType.Small, color = P.Faint, modifier = Modifier.weight(1f))
                Text(if (doc.saved) "saved" else "saving…", style = SlothType.Small, color = P.Faint)
            }
        }
    }
    }
}

/**
 * (2.77) The page in the colour you chose: the app's own (dark or light, as set), or white,
 * cream or black whatever the app is; the editor, its bar and its foot follow.
 */
@Composable
private fun PageColours(choice: WritingPage, content: @Composable () -> Unit) {
    // (2.82) The same four as the Reader's page.
    val colours = (app.localmind.assistant.ui.common.PageTone.of(choice.name) ?: app.localmind.assistant.ui.common.PageTone.APP).colors()
    if (colours == null) content() else SlothTheme(colours, content)
}

@Composable
private fun Inspector(vm: WritingViewModel, doc: OpenDoc, node: BinderNode, modifier: Modifier, onSnapshots: () -> Unit, onMove: () -> Unit) {
    var notes by rememberSaveable(node.id) { mutableStateOf(node.synopsis) }
    var target by rememberSaveable(node.id) { mutableStateOf(if (node.target > 0) node.target.toString() else "") }
    Column(modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // (2.81) Where a jot came from, and the way into the draft.
        if (node.jotted > 0) {
            SectionLabel("This jot")
            Text(
                "From " + (if (node.from == Jots.FROM_NOTES) "Notes" else "the bubble") + ", ${ago(node.jotted)}",
                style = SlothType.Body, color = P.Text
            )
            if (node.outside) Text("Has words from outside (a quote or a page): asking about it counts as outside text.", style = SlothType.Small, color = P.Muted)
            SlothButton("Move into Draft…", onClick = onMove)
        }
        SectionLabel("This document")
        Text("${doc.words.grouped()} words", style = SlothType.Body, color = P.Text)
        Text("edited ${ago(node.updatedAt)}", style = SlothType.Small, color = P.Faint)
        SlothField(
            value = target, label = "Its target in words", max = 8,
            onChange = { t -> target = t.filter(Char::isDigit); vm.setDocTarget(node.id, target.toIntOrNull() ?: 0) },
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        if (node.target > 0) {
            LinearProgressIndicator(
                progress = { (doc.words.toFloat() / node.target).coerceIn(0f, 1f) },
                color = P.Accent, trackColor = P.Border, modifier = Modifier.fillMaxWidth()
            )
            val left = node.target - doc.words
            Text(if (left > 0) "${left.grouped()} to go" else "Reached", style = SlothType.Small, color = P.Muted)
        }
        SectionLabel("Its notes")
        SlothField(
            value = notes, onChange = { notes = it; vm.setSynopsis(node.id, it) }, label = "What it's for, what to check",
            lines = 4, max = Binder.MAX_SYNOPSIS
        )
        SectionLabel("Snapshots")
        Text("Its text kept as it was, to look back at or put back.", style = SlothType.Small, color = P.Muted)
        SlothButton("Snapshots", onClick = onSnapshots)
    }
}

/** On a phone, the inspector in a sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutSheet(vm: WritingViewModel, doc: OpenDoc, node: BinderNode, onDismiss: () -> Unit, onSnapshots: () -> Unit, onMove: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Text(node.title, style = SlothType.Title, color = P.Text, modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() })
        Inspector(vm, doc, node, Modifier.fillMaxWidth().padding(horizontal = 8.dp).navigationBarsPadding(), onSnapshots, onMove)
    }
}

// --- find and replace (2.75) -------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FindPanel(vm: WritingViewModel, f: FindUi, doc: OpenDoc?, modifier: Modifier, compact: Boolean = false) {
    Column(
        modifier.background(P.Canvas).verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!compact) Text("Find and replace", style = SlothType.Heading, color = P.Text, modifier = Modifier.semantics { heading() })
        SlothField(value = f.query, onChange = { q -> vm.setFind { it.copy(query = q) } }, label = "Find", max = Find.MAX_QUERY)
        SlothField(value = f.with, onChange = { w -> vm.setFind { it.copy(with = w) } }, label = "Replace with", max = Find.MAX_QUERY)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SlothChip("Whole project", on = f.wholeProject) { vm.setFind { it.copy(wholeProject = true) } }
            SlothChip("This document", on = !f.wholeProject) { vm.setFind { it.copy(wholeProject = false) } }
            SlothChip("Match case", on = f.options.matchCase) { vm.setFind { it.copy(options = it.options.copy(matchCase = !it.options.matchCase)) } }
            SlothChip("Whole words", on = f.options.wholeWords) { vm.setFind { it.copy(options = it.options.copy(wholeWords = !it.options.wholeWords)) } }
        }
        val docs = f.hits.size
        Text(
            when {
                f.query.isEmpty() -> "Type what to look for."
                f.searching -> "Looking…"
                f.total == 0 -> if (!f.wholeProject && doc == null) "Open a document to look in it." else "Not found."
                else -> "${if (f.total >= Find.MAX_MATCHES) "At least " else ""}${f.total.grouped()} found in $docs ${if (docs == 1) "document" else "documents"}"
            },
            style = SlothType.Small, color = P.Muted
        )
        f.hits.forEach { h ->
            val here = doc?.id == h.doc
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Row).background(if (here) P.AccentSoft else P.Canvas)
                    .clickable(role = Role.Button) { vm.goTo(h.doc) }.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(h.title, style = SlothType.Body, color = if (here) P.Accent else P.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (h.where.isNotEmpty()) Text(h.where, style = SlothType.Small, color = P.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(h.count.grouped(), style = SlothType.Small, color = P.Muted)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SlothButton("Replace", enabled = f.total > 0 && doc != null, onClick = vm::replaceOne)
            SlothButton("Next", enabled = f.total > 0, onClick = vm::findNext)
            SlothButton("Replace all", primary = true, enabled = f.total > 0, onClick = vm::replaceAll)
            SlothButton("Close", onClick = vm::closeFind)
        }
        Text("Replace all takes a snapshot of each document first.", style = SlothType.Small, color = P.Faint)
    }
}

// --- targets (2.75) ----------------------------------------------------------------------------------

private val DAY_NAMES = listOf("Mon" to "Monday", "Tue" to "Tuesday", "Wed" to "Wednesday", "Thu" to "Thursday", "Fri" to "Friday", "Sat" to "Saturday", "Sun" to "Sunday")
private val LONG_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TargetsSheet(vm: WritingViewModel, p: Project, day: Long, onDismiss: () -> Unit) {
    val t = p.targets
    var words by rememberSaveable { mutableStateOf(if (t.words > 0) t.words.toString() else "") }
    var own by rememberSaveable { mutableStateOf(if (t.session > 0) t.session.toString() else "") }
    val counted = Binder.counted(p)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Targets", style = SlothType.Title, color = P.Text, modifier = Modifier.semantics { heading() })
            Text("${counted.grouped()} words so far${if (t.draftOnly) " in Draft" else ""}.", style = SlothType.Small, color = P.Muted)

            SectionLabel("The project")
            SlothField(
                value = words, label = "Words", max = 8, placeholder = "None",
                onChange = { w -> words = w.filter(Char::isDigit); vm.setTargets(p.targets.copy(words = words.toIntOrNull() ?: 0)) },
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            DateField(
                "By (if you like)", if (t.by > 0) LocalDate.ofEpochDay(t.by).toString() else "",
                onChange = { s -> vm.setTargets(p.targets.copy(by = runCatching { LocalDate.parse(s).toEpochDay() }.getOrDefault(0L))) }
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DAY_NAMES.forEachIndexed { i, (short, long) ->
                    val bit = 1 shl i
                    SlothChip(short, on = t.days and bit != 0, spoken = long) {
                        val next = t.days xor bit
                        if (next != 0) vm.setTargets(p.targets.copy(days = next))
                    }
                }
            }
            Text("The days you write: the pace counts only these.", style = SlothType.Small, color = P.Faint)
            Pace.describe(t, counted, day) { LocalDate.ofEpochDay(it).format(LONG_DATE) }?.let { Text(it, style = SlothType.Body, color = P.Accent) }

            SectionLabel("Today's session")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SlothChip("Use the pace", on = t.usePace) { vm.setTargets(p.targets.copy(usePace = true)) }
                SlothChip("My own number", on = !t.usePace) { vm.setTargets(p.targets.copy(usePace = false)) }
            }
            if (t.usePace) {
                val pace = Pace.daily(t, counted, day)
                Text(
                    when {
                        pace == null -> "Give the project words and a date, and today's goal is the pace."
                        !Pace.writes(t.days, day) -> "Today isn't one of your writing days: no goal."
                        else -> "Today: ${pace.grouped()} words."
                    },
                    style = SlothType.Small, color = P.Muted
                )
            } else {
                SlothField(
                    value = own, label = "Words a session", max = 8, placeholder = "None",
                    onChange = { w -> own = w.filter(Char::isDigit); vm.setTargets(p.targets.copy(session = own.toIntOrNull() ?: 0)) },
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
            Text(
                "A session is a day, midnight to midnight. ${todayLine(Binder.today(p, day))?.let { "So far: $it." } ?: "Nothing written yet today."}",
                style = SlothType.Small, color = P.Faint
            )

            SectionLabel("Each document")
            Text("Set in its inspector (This document, on a phone), or none. The binder shows how close each is.", style = SlothType.Small, color = P.Muted)

            SectionLabel("Counting")
            Toggle("Draft only (not Notes or Research)", t.draftOnly) { vm.setTargets(p.targets.copy(draftOnly = it)) }
            Toggle("A quiet note when you reach today's goal", t.note) { vm.setTargets(p.targets.copy(note = it)) }
        }
    }
}

// --- snapshots (2.75) --------------------------------------------------------------------------------

/** Copied, and marked sensitive when the project is private: kept out of the clipboard's preview and suggestions. */
private fun copyText(context: Context, text: String, sensitive: Boolean) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Write", text)
    if (sensitive) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    clipboard.setPrimaryClip(clip)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SnapshotsSheet(vm: WritingViewModel, p: Project, doc: OpenDoc, onDismiss: () -> Unit) {
    val snaps by vm.snaps.collectAsStateWithLifecycle()
    val view by vm.snapView.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val title = Binder.find(p, doc.id)?.title ?: "Document"
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Snapshots · $title", style = SlothType.Title, color = P.Text, modifier = Modifier.semantics { heading() })
            SlothField(value = name, onChange = { name = it }, label = "A name (if you like)", placeholder = "before the cut", max = Snapshots.MAX_NAME)
            SlothButton("Take a snapshot now", primary = true) { vm.takeSnapshot(name); name = "" }
            if (snaps.isEmpty()) {
                Text("None yet. One is taken for you before Replace all and before a document is emptied.", style = SlothType.Body, color = P.Muted)
            }
            snaps.forEach { s ->
                val open = view?.snap?.id == s.id
                Column(
                    Modifier.fillMaxWidth().clip(SlothShapes.Card).background(if (open) P.Elevated else P.Card).border(1.dp, P.Border, SlothShapes.Card)
                        .clickable(role = Role.Button) { vm.readSnap(if (open) null else s) }.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ago(s.at), style = SlothType.Body, color = P.Text, modifier = Modifier.weight(1f))
                        Text("${s.words.grouped()} words", style = SlothType.Small, color = P.Faint)
                    }
                    if (s.name.isNotEmpty()) Text(s.name, style = SlothType.Small, color = if (s.auto) P.Faint else P.Muted)
                    val v = view
                    if (open && v != null) {
                        Text(
                            v.text.take(PREVIEW) + if (v.text.length > PREVIEW) "…" else "",
                            style = SlothType.Body.copy(fontFamily = SlothFonts.Serif), color = P.Muted
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SlothButton("Copy text") { copyText(context, v.text, p.private); vm.say("Copied.") }
                            SlothButton("Put it back") { vm.putBack(s) }
                            if (deleting == s.id) {
                                SlothButton("Delete it for good") { deleting = null; vm.deleteSnap(s) }
                                SlothButton("Keep it") { deleting = null }
                            } else SlothButton("Delete") { deleting = s.id }
                        }
                    }
                }
            }
            Text("Put it back keeps the text you have now as a snapshot too. Up to ${Snapshots.MAX} a document: past that, the oldest taken for you go first.", style = SlothType.Small, color = P.Faint)
        }
    }
}

private const val PREVIEW = 1_200
