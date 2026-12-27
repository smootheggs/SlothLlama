package app.localmind.assistant.ui.write

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.BinderNode
import app.localmind.assistant.domain.write.Project
import app.localmind.assistant.domain.write.Shape
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothField
import app.localmind.assistant.ui.common.SlothPanel
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import java.text.DateFormat
import java.util.Date
import app.localmind.assistant.ui.theme.SlothPalette as P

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
                    title = "Writing",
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

internal fun Int.grouped(): String = "%,d".format(this)

private fun ago(t: Long): String = if (t <= 0) "" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(t))

// --- the projects ----------------------------------------------------------------------------------

@Composable
private fun ProjectList(projects: List<Project>, deleted: List<Project>, vm: WritingViewModel, onNew: () -> Unit) {
    var showDeleted by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 900.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (projects.isEmpty()) {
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
            if (p.private) Icon(Icons.Outlined.Lock, contentDescription = "Private", tint = P.Faint, modifier = Modifier.size(16.dp))
        }
        Text("${Binder.draftWords(p).grouped()} words", style = SlothType.Body, color = P.Muted)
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

@Composable
private fun ProjectView(vm: WritingViewModel, p: Project, doc: OpenDoc?) {
    var settings by rememberSaveable { mutableStateOf(false) }
    var trashOpen by rememberSaveable { mutableStateOf(false) }
    var actionsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var movingFor by rememberSaveable { mutableStateOf<String?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = room().wide
        BackHandler(enabled = !wide && doc != null) { vm.closeDoc() }
        BackHandler(enabled = wide || doc == null) { vm.closeProject() }
        val node = doc?.let { Binder.find(p, it.id) }
        Column(Modifier.fillMaxSize()) {
            val crumbs = doc?.let { d -> Binder.path(p, d.id).drop(1).joinToString(" › ") { it.title } }
            SlothTopBar(
                title = if (!wide && doc != null) node?.title ?: "Document" else p.title,
                subtitle = if (!wide && doc != null) "${doc.words.grouped()} words · ${if (doc.saved) "saved" else "saving…"}"
                else listOfNotNull("${Binder.draftWords(p).grouped()} words in Draft", if (p.private) "private" else null, crumbs).joinToString(" · "),
                onBack = { if (!wide && doc != null) vm.closeDoc() else vm.closeProject() },
                actions = { ProjectMenu(onSettings = { settings = true }) }
            )
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    BinderPane(vm, p, doc?.id, Modifier.width(260.dp).fillMaxHeight(), onActions = { actionsFor = it }, onTrash = { trashOpen = true })
                    VerticalDivider(color = P.Border)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        if (doc != null) DocumentPane(vm, doc, node, Modifier.fillMaxSize())
                        else NoDocument(Modifier.fillMaxSize())
                    }
                    // The inspector, when there's room for it beside a page of text.
                    if (doc != null && node != null && maxWidth >= 1100.dp) {
                        VerticalDivider(color = P.Border)
                        Inspector(vm, doc, node, Modifier.width(240.dp).fillMaxHeight())
                    }
                }
            } else if (doc != null) {
                DocumentPane(vm, doc, node, Modifier.fillMaxSize())
            } else {
                BinderPane(vm, p, null, Modifier.fillMaxSize(), onActions = { actionsFor = it }, onTrash = { trashOpen = true })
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
    if (settings) SettingsSheet(vm, p, onDismiss = { settings = false })
}

@Composable
private fun ProjectMenu(onSettings: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = P.Muted) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
            DropdownMenuItem(text = { Text("Project settings", color = P.Text) }, onClick = { menu = false; onSettings() })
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
private fun BinderPane(vm: WritingViewModel, p: Project, openDoc: String?, modifier: Modifier, onActions: (String) -> Unit, onTrash: () -> Unit) {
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
                            onClick = { if (n.isFolder) vm.toggleFolder(n.id) else vm.openDoc(n.id) },
                            onLongClick = { onActions(n.id) }
                        )
                        .semantics { selected = on; contentDescription = (if (n.isFolder) "Folder " else "Document ") + n.title }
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
                    val words = Binder.words(n)
                    Text(
                        when {
                            n.id == Binder.NOTES || n.id == Binder.RESEARCH -> "not counted"
                            words > 0 -> words.grouped()
                            else -> ""
                        },
                        style = SlothType.Small, color = P.Faint
                    )
                    IconButton(onClick = { onActions(n.id) }) { Icon(Icons.Outlined.MoreVert, contentDescription = "Actions for ${n.title}", tint = P.Faint) }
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
            SlothButton("+ Document") { vm.add(near, folder = false) }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSheet(vm: WritingViewModel, p: Project, onDismiss: () -> Unit) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(p.title, style = SlothType.Title, color = P.Text, modifier = Modifier.semantics { heading() })
            Text("${Binder.draftWords(p).grouped()} words in Draft · started ${ago(p.createdAt)}", style = SlothType.Small, color = P.Muted)
            SlothButton("Rename the project") { renaming = true }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Keep it out of the model and the library", style = SlothType.Body, color = P.Text)
                    Text(
                        "Nothing in Writing reaches them yet either way. When it can (asking about a project in a chat), only projects with this off will.",
                        style = SlothType.Small, color = P.Muted
                    )
                }
                Switch(checked = p.private, onCheckedChange = vm::setPrivate, colors = SwitchDefaults.colors(checkedTrackColor = P.Accent, checkedThumbColor = P.OnAccent))
            }
            Text("In backups: always (encrypted when your backup has a password).", style = SlothType.Small, color = P.Faint)
            if (deleting) {
                Text("It's kept for ${Binder.TRASH_DAYS} days under Recently deleted, then it goes.", style = SlothType.Small, color = P.Warning)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SlothButton("Delete the project") { deleting = false; onDismiss(); vm.deleteProject(p.id) }
                    SlothButton("Keep it") { deleting = false }
                }
            } else SlothButton("Delete the project") { deleting = true }
        }
    }
    if (renaming) RenameDialog(p.title, onDone = { t -> renaming = false; if (t != null) vm.renameProject(t) })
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
private fun DocumentPane(vm: WritingViewModel, doc: OpenDoc, node: BinderNode?, modifier: Modifier) {
    Column(modifier) {
        androidx.compose.runtime.key(doc.id) {
            WriterEditor(doc.text, vm::edit, Modifier.weight(1f).fillMaxWidth(), title = node?.title ?: "Document")
        }
        Row(Modifier.fillMaxWidth().background(P.Canvas).padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${doc.words.grouped()} words", style = SlothType.Small, color = P.Faint, modifier = Modifier.weight(1f))
            Text(if (doc.saved) "saved" else "saving…", style = SlothType.Small, color = P.Faint)
        }
    }
}

@Composable
private fun Inspector(vm: WritingViewModel, doc: OpenDoc, node: BinderNode, modifier: Modifier) {
    var notes by rememberSaveable(node.id) { mutableStateOf(node.synopsis) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("This document")
        Text("${doc.words.grouped()} words", style = SlothType.Body, color = P.Text)
        Text("edited ${ago(node.updatedAt)}", style = SlothType.Small, color = P.Faint)
        SectionLabel("Its notes")
        SlothField(
            value = notes, onChange = { notes = it; vm.setSynopsis(node.id, it) }, label = "What it's for, what to check",
            lines = 4, max = Binder.MAX_SYNOPSIS
        )
        Text("Targets, snapshots and find and replace come in the next build.", style = SlothType.Small, color = P.Faint)
    }
}
