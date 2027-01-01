package app.localmind.assistant.ui.search

import androidx.compose.ui.semantics.heading
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.search.SearchHit
import app.localmind.assistant.domain.search.SearchKind
import app.localmind.assistant.domain.search.SearchRules
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.86) Search everything: one box for notes, chats, books, Library documents, dictionary
 * words, flashcards and places. Every kind at once, a few of each, or one kind in full; each
 * result opens where it lives. [onSeeAll] opens a kind's own page with the query, where it has a
 * search of its own.
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onBack: () -> Unit,
    onOpen: (SearchHit) -> Unit,
    onSeeAll: (SearchKind, String) -> Unit,
    /** (2.83) Opens or does a command ([app.localmind.assistant.domain.search.Commands]); null: none shown. */
    onCommand: ((String) -> Unit)? = null,
    /** (3.0) Takes the words to Ask my tablet as a question; null: not offered. */
    onAsk: ((String) -> Unit)? = null
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val kind by viewModel.kind.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    // What's shown belongs to the query on screen: a stale result list never sits under new words.
    val current = state.takeIf { it.query.isNotBlank() && SearchRules.words(it.query).isNotEmpty() && query.isNotBlank() }
    val groups = current?.let { SearchRules.grouped(it.hits) }.orEmpty()
    val open: (SearchHit) -> Unit = { hit -> viewModel.keep(); onOpen(hit) }

    Column(Modifier.fillMaxSize().background(P.Canvas).imePadding()) {
        SlothTopBar(title = "Search", subtitle = "Everything on this tablet", onBack = onBack)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                SearchBox(query, viewModel::setQuery, onDone = viewModel::keep, modifier = Modifier.padding(horizontal = 16.dp).focusRequester(focus))
                if (groups.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 10.dp)
                    ) {
                        item { SlothChip("All  ${current?.hits?.size ?: 0}", on = kind == null) { viewModel.pickKind(null) } }
                        items(groups, key = { it.first.name }) { (k, hits) ->
                            SlothChip("${k.label}  ${hits.size}", on = kind == k, spoken = "${k.label}, ${hits.size} found") { viewModel.pickKind(k) }
                        }
                    }
                }
                // (3.0) The same words as a question, answered from what's found.
                if (onAsk != null && query.isNotBlank()) Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp).heightIn(min = 52.dp).clip(SlothShapes.Row).background(P.AccentSoft)
                        .clickable(role = Role.Button) { viewModel.keep(); onAsk(query.trim()) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = P.Accent, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Ask my tablet", color = P.Text, style = SlothType.Body)
                        Text("An answer from your things, with its sources", color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // (2.83) Go to and do: the places and actions the words name, above your things.
                val commands = remember(query) { if (onCommand == null) emptyList() else app.localmind.assistant.domain.search.Commands.match(query) }
                if (commands.isNotEmpty() && onCommand != null) CommandList(commands, onCommand)
                when {
                    current == null && commands.isNotEmpty() -> Unit
                    current == null -> Recent(recent, onPick = viewModel::setQuery, onClear = viewModel::clearRecent)
                    groups.isEmpty() && current.searching -> Note("Searching…")
                    groups.isEmpty() -> Note("Nothing found for \"${current.query.trim()}\". Try fewer words, or another spelling.")
                    else -> Results(groups, kind, current.query, onOpen = open, onKind = viewModel::pickKind, onSeeAll = onSeeAll)
                }
            }
        }
    }
}

/**
 * (2.83) The commands for the words typed: each a row with its icon, its name and where it lives
 * (so you learn the way), a tap to open or do it.
 */
@Composable
private fun CommandList(commands: List<app.localmind.assistant.domain.search.Command>, onCommand: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp)) {
        Text("Go to and do", color = P.Muted, style = SlothType.Section, modifier = Modifier.padding(bottom = 4.dp).semantics { heading() })
        commands.forEach { c ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(SlothShapes.Row)
                    .clickable(role = Role.Button) { onCommand(c.id) }.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    if (c.kind == app.localmind.assistant.domain.search.Command.Kind.DO) Icons.Outlined.Bolt else Icons.Outlined.ArrowOutward,
                    contentDescription = null, tint = P.Muted, modifier = Modifier.size(20.dp)
                )
                Column(Modifier.weight(1f)) {
                    Text(c.title, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(c.where, color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        HorizontalDivider(color = P.Border, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun SearchBox(query: String, onChange: (String) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 52.dp).clip(SlothShapes.Round).background(P.Card)
            .border(1.dp, P.Accent, SlothShapes.Round).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = P.Muted, modifier = Modifier.size(20.dp))
        BasicTextField(
            value = query,
            onValueChange = { onChange(it.replace('\n', ' ')) },
            singleLine = true,
            textStyle = SlothType.Body.copy(color = P.Text),
            cursorBrush = SolidColor(P.Accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onDone() }),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp).semantics { contentDescription = "Search everything" },
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) Text("Notes, chats, books, places, things to do…", color = P.Faint, style = SlothType.Body, maxLines = 1)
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

@Composable
private fun Recent(recent: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "One search for your notes, chats, SlothBooks, the Library, dictionary words, flashcards and places. Nothing leaves the tablet.",
            color = P.Muted, style = SlothType.Small
        )
        if (recent.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Recent", modifier = Modifier.weight(1f))
                SlothLink("Clear") { onClear() }
            }
            recent.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Row).clickable(role = Role.Button) { onPick(r) }.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.History, contentDescription = null, tint = P.Faint, modifier = Modifier.size(18.dp))
                    Text(r, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, color = P.Muted, style = SlothType.Body, modifier = Modifier.padding(16.dp))
}

@Composable
private fun Results(
    groups: List<Pair<SearchKind, List<SearchHit>>>,
    kind: SearchKind?,
    query: String,
    onOpen: (SearchHit) -> Unit,
    onKind: (SearchKind) -> Unit,
    onSeeAll: (SearchKind, String) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp)) {
        groups.filter { kind == null || it.first == kind }.forEach { (k, hits) ->
            item(key = "head-${k.name}") {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("${k.label} · ${hits.size}", modifier = Modifier.weight(1f))
                    when {
                        kind == null && hits.size > PREVIEW -> SlothLink("All ${hits.size}") { onKind(k) }
                        kind != null && k in OWN_SEARCH -> SlothLink(ownPage(k)) { onSeeAll(k, query) }
                    }
                }
            }
            items(if (kind == null) hits.take(PREVIEW) else hits, key = { "${k.name}-${it.id}" }) { hit -> HitRow(hit, onOpen) }
        }
    }
}

@Composable
private fun HitRow(hit: SearchHit, onOpen: (SearchHit) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(SlothShapes.Row).clickable(role = Role.Button) { onOpen(hit) }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(iconOf(hit.kind), contentDescription = null, tint = P.Muted, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(hit.title, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (hit.snippet.isNotBlank()) {
                Text(hit.snippet, color = P.Muted, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (hit.meta.isNotBlank()) {
                Text(hit.meta, color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private const val PREVIEW = 4

/** Kinds whose own page searches too, so "see them there" carries the query over. */
private val OWN_SEARCH = setOf(SearchKind.NOTE, SearchKind.WORD, SearchKind.PLACE)

private fun ownPage(k: SearchKind) = when (k) {
    SearchKind.NOTE -> "Open in Notes"
    SearchKind.WORD -> "Open in the Dictionary"
    SearchKind.PLACE -> "Open in the Atlas"
    else -> ""
}

private fun iconOf(k: SearchKind): ImageVector = when (k) {
    SearchKind.NOTE -> Icons.Outlined.StickyNote2
    SearchKind.CHAT -> Icons.Outlined.ChatBubbleOutline
    SearchKind.BOOK -> Icons.Outlined.AutoStories
    SearchKind.DOCUMENT -> Icons.Outlined.Description
    SearchKind.WORD -> Icons.Outlined.Translate
    SearchKind.CARD -> Icons.Outlined.Style
    SearchKind.PLACE -> Icons.Outlined.Public
}
