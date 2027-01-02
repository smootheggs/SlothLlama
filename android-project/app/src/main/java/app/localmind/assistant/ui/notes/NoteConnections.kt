package app.localmind.assistant.ui.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.domain.notes.NoteNear
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.SmartFolder
import app.localmind.assistant.ui.common.EditDialog
import app.localmind.assistant.ui.common.FormField
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (2.93) Tags, smart folders and links on the Notes page: a sidebar on a screen wide enough for
 * three panes, chips over the list otherwise, the "Linked here" part of a note, and the question
 * after a rename.
 */

/**
 * How wide the page must be for the sidebar beside the list and the note. (2.95.2) 1,000 dp, not
 * 1,100: a tablet on its side gives the Notes page about 1,060 dp beside the rail, which left the
 * sidebar out. At this width the note still has 400 dp.
 */
internal val SIDEBAR_AT: Dp = 1000.dp
internal val SIDEBAR_WIDTH: Dp = 200.dp

/** How many tags the chips over the list show (the sidebar shows them all). */
private const val TAG_CHIPS = 12

/** Notebooks, smart folders and tags, down the side of a wide page. */
@Composable
internal fun NotesSidebar(viewModel: NotesViewModel, onAsk: (String) -> Unit, onDeleted: () -> Unit) {
    val gone by viewModel.gone.collectAsStateWithLifecycle()
    val locks by app.localmind.assistant.data.files.Locks.status.collectAsStateWithLifecycle()
    val notebooks by viewModel.notebooks.collectAsStateWithLifecycle()
    val notebook by viewModel.notebook.collectAsStateWithLifecycle()
    val folders by viewModel.smartFolders.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val q = query.trim()
    LazyColumn(
        Modifier.width(SIDEBAR_WIDTH).fillMaxHeight().background(P.Card),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
    ) {
        item { SideRow("✦ Ask your notes", "", on = false) { onAsk("") } }
        item { SideHeading("Notebooks") }
        items(notebooks, key = { "b:" + it.key }) { b ->
            SideRow(b.label, b.count.toString(), on = b.key == notebook) { viewModel.pickNotebook(b.key) }
        }
        item { SideHeading("Smart folders") }
        if (folders.isEmpty()) item {
            Text(
                "Search, then Save, to keep a search here.",
                color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        items(folders, key = { "s:" + it.name }) { f ->
            SideRow("◎ " + f.name, "", on = q == f.query) { viewModel.pickSmartFolder(f) }
        }
        item { SideHeading("Tags") }
        // (2.95.2) Said, not hidden, until there are some: the sidebar shows where tags will go.
        if (tags.isEmpty()) item {
            Text(
                "Write #idea anywhere in a note to tag it.",
                color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        items(tags, key = { "t:" + it.first }) { (tag, count) ->
            val depth = tag.count { it == '/' }
            SideRow("#" + tag.substringAfterLast('/'), count.toString(), on = q == "tag:$tag", indent = (depth * 14).dp) { viewModel.pickTag(tag) }
        }
        // (3.0.7) Last, as a bin is.
        item { SideHeading("Deleted") }
        item { SideRow("Recently deleted", (gone.size + locks.gone(app.localmind.assistant.data.files.Locks.Kind.NOTE).size).toString(), on = false, onClick = onDeleted) }
    }
}

@Composable
private fun SideHeading(text: String) {
    Text(
        text.uppercase(), color = P.Faint, style = SlothType.Label,
        modifier = Modifier.padding(start = 10.dp, top = 14.dp, bottom = 4.dp).semantics { heading() }
    )
}

@Composable
private fun SideRow(label: String, count: String, on: Boolean, indent: Dp = 0.dp, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(SlothShapes.Round)
            .background(if (on) P.AccentSoft else P.Card)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = on }
            .padding(start = 10.dp + indent, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (on) P.Accent else P.Text, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (count.isNotEmpty()) Text(count, color = P.Faint, style = SlothType.Small)
    }
}

/** Smart folders, then the most used tags, as chips over the list (when there's no sidebar). */
@Composable
internal fun TagChips(viewModel: NotesViewModel) {
    val folders by viewModel.smartFolders.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val q = query.trim()
    // Top-level tags only: their nested ones are a tap away in the search.
    val shown = tags.filter { '/' !in it.first }.take(TAG_CHIPS)
    if (folders.isEmpty() && shown.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    ) {
        items(folders, key = { "s:" + it.name }) { f ->
            SlothChip("◎ " + f.name, on = q == f.query, spoken = "Smart folder ${f.name}") { viewModel.pickSmartFolder(f) }
        }
        items(shown, key = { "t:" + it.first }) { (tag, count) ->
            SlothChip("#$tag  $count", on = q == "tag:$tag", spoken = "Tag $tag, $count notes") { viewModel.pickTag(tag) }
        }
    }
}

/** Under the search: keep it as a smart folder, or remove the one it is. */
@Composable
internal fun SearchActions(viewModel: NotesViewModel, onAsk: (String) -> Unit) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val folders by viewModel.smartFolders.collectAsStateWithLifecycle()
    val q = query.trim()
    if (q.isEmpty()) return
    val current: SmartFolder? = folders.firstOrNull { it.query == q }
    var naming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
        // (3.0.8) The same words as a question, answered from the notes.
        NoteNear.about(q).takeIf { it.isNotEmpty() }?.let { words -> SlothLink("Ask your notes") { onAsk(if (':' in q || '#' in q) words else q) }; Spacer(Modifier.weight(1f)) }
        if (current == null) SlothLink("Save as smart folder") { naming = true }
        else SlothLink("Remove “${current.name}”") { removing = true }
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        EditDialog(
            title = "Save as smart folder",
            onDismiss = { naming = false },
            onSave = { viewModel.saveSmartFolder(name); naming = false },
            canSave = name.isNotBlank()
        ) {
            Text("It keeps this search, so it shows new notes that match too: $q", color = P.Muted, style = SlothType.Small)
            FormField("Name", name, { name = it.take(SmartFolder.MAX_NAME) }, hint = "Open lists")
        }
    }
    if (removing && current != null) {
        EditDialog(
            title = "Remove “${current.name}”?",
            onDismiss = { removing = false },
            onSave = { viewModel.removeSmartFolder(current); removing = false },
            saveLabel = "Remove"
        ) {
            Text("Only the saved search goes. The notes in it stay.", color = P.Muted, style = SlothType.Small)
        }
    }
}

/**
 * Under a note: the notes it links to, the notes that link to it, and where its title comes up
 * without a link (one tap links it). Open to start with; a tap on its counts folds it.
 */
@Composable
internal fun LinkedSection(viewModel: NotesViewModel) {
    val linked by viewModel.linked.collectAsStateWithLifecycle()
    val l = linked ?: return
    if (l.out.isEmpty() && l.back.isEmpty() && l.mentions.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(true) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = P.Border)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Round).clickable(role = Role.Button, onClickLabel = if (open) "Fold" else "Open") { open = !open },
            verticalAlignment = Alignment.CenterVertically
        ) {
            val parts = listOfNotNull(
                l.back.size.takeIf { it > 0 }?.let { "Linked here · $it" },
                l.mentions.size.takeIf { it > 0 }?.let { "Mentioned · $it" },
                l.out.size.takeIf { it > 0 }?.let { "Links · $it" }
            )
            Text(parts.joinToString("   "), color = P.Muted, style = SlothType.Section, modifier = Modifier.weight(1f).semantics { heading() })
            Text(if (open) "⌃" else "⌄", color = P.Faint, style = SlothType.Body)
        }
        if (!open) return@Column
        if (l.back.isNotEmpty()) {
            Text("LINKED HERE", color = P.Faint, style = SlothType.Label)
            l.back.forEach { b -> LinkRow(NoteLinks.title(b.from).ifEmpty { "Note" }, b.context) { viewModel.open(b.from.id) } }
        }
        if (l.mentions.isNotEmpty()) {
            Text("MENTIONED, NOT LINKED", color = P.Faint, style = SlothType.Label)
            l.mentions.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { LinkRow(NoteLinks.title(m.from).ifEmpty { "Note" }, m.context) { viewModel.open(m.from.id) } }
                    SlothLink("Link") { viewModel.linkMention(m.from.id) }
                }
            }
        }
        if (l.out.isNotEmpty()) {
            Text("LINKS FROM HERE", color = P.Faint, style = SlothType.Label)
            l.out.forEach { (link, there) ->
                LinkRow(link.shown, if (there == null) "No note yet: tap to start it" else NoteRules.plain(there).take(90).replace('\n', ' ')) { viewModel.openLink(link.target) }
            }
        }
    }
}

/**
 * (3.0.8) Under a note's links: the notes nearest it in meaning, each with how near, a link to it a tap away; and a tag
 * they share. Found on the tablet, when there's a meaning model.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RelatedSection(note: Note, viewModel: NotesViewModel) {
    val related by viewModel.related.collectAsStateWithLifecycle()
    val r = related?.takeIf { it.of == note.id } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = P.Border)
        if (r.near.isNotEmpty()) {
            Text("Related by meaning", color = P.Muted, style = SlothType.Section, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
            r.near.forEach { n ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Closeness(n.close)
                    Column(Modifier.weight(1f)) { LinkRow(nameOf(n.note), firstWords(n.note)) { viewModel.open(n.note.id) } }
                    if (viewModel.canLinkTo(n.note)) SlothLink("Link") { viewModel.linkTo(n.note) }
                }
            }
        }
        if (r.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Text("They share", color = P.Faint, style = SlothType.Small)
            r.tags.forEach { t -> SlothChip("+ #$t", spoken = "Add the tag $t") { viewModel.addTag(t) } }
        }
    }
}

/** What comes after its first line, which is already its name. */
private fun firstWords(n: Note): String = n.text.trim().substringAfter('\n', "").ifBlank { n.quote }.trim().take(160).replace(Regex("\\s+"), " ")

/** How near in meaning: a short bar, fuller the nearer. */
@Composable
internal fun Closeness(close: Float) {
    Box(Modifier.width(28.dp).height(4.dp).clip(SlothShapes.Round).background(P.Control).semantics { contentDescription = NoteNear.said(close) }) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(close.coerceIn(0.12f, 1f)).background(P.Accent))
    }
}

@Composable
private fun LinkRow(title: String, context: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Tag).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, color = P.Accent, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (context.isNotBlank()) Text(context, color = P.Muted, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** After a renamed note is closed: move the links that pointed at its old title? */
@Composable
internal fun RenameQuestion(viewModel: NotesViewModel) {
    val renamed by viewModel.renamed.collectAsStateWithLifecycle()
    val r = renamed ?: return
    EditDialog(
        title = "Update the links?",
        onDismiss = viewModel::keepLinks,
        onSave = { viewModel.moveLinks(r) },
        saveLabel = if (r.count == 1) "Update 1 link" else "Update ${r.count} links"
    ) {
        Text(
            "“${r.old}” is now “${r.new}”. ${if (r.count == 1) "1 note links" else "${r.count} notes link"} to the old title. " +
                "Point ${if (r.count == 1) "that link" else "those links"} at the new one?",
            color = P.Muted, style = SlothType.Body
        )
    }
}
