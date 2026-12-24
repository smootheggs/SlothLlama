package app.localmind.assistant.ui.wiki

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.ui.semantics.Role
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.library.WikiFile
import app.localmind.assistant.data.library.WikiFound
import app.localmind.assistant.domain.wiki.WikiHtml
import app.localmind.assistant.domain.wiki.WikiNames
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.reader.Reading
import app.localmind.assistant.ui.reader.ReaderSource
import app.localmind.assistant.ui.reader.ReaderViewModel
import app.localmind.assistant.ui.theme.SlothFonts
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.FilledButton
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.trading.QuietButton

/**
 * (1.99) Wikipedia, offline, from the Kiwix files in the Library: titles as you type (every file
 * at once, or one), words inside articles with Kiwix's snippets, what you read lately and a
 * random article; an article opens in the reader, where a link shows its preview first and Back
 * goes through the articles you followed. Sideways, the search stays beside the article.
 */
@Composable
fun WikiScreen(
    wiki: WikiViewModel,
    reader: ReaderViewModel,
    onBack: () -> Unit,
    onLibrary: () -> Unit,
    onPlace: (app.localmind.assistant.domain.atlas.PlaceHit) -> Unit
) {
    val doc by reader.doc.collectAsStateWithLifecycle()
    val toOpen by wiki.open.collectAsStateWithLifecycle()
    val wikiMessage by wiki.message.collectAsStateWithLifecycle()
    val readerMessage by reader.message.collectAsStateWithLifecycle()
    val preview by reader.wikiPreview.collectAsStateWithLifecycle()
    val others by wiki.others.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    // Words to find in the article opened from a search inside articles.
    var find by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(toOpen) {
        toOpen?.let {
            find = it.find
            reader.openWiki(it.ref, fresh = true)
            wiki.opened()
        }
    }
    val current = doc?.takeIf { it.source == ReaderSource.WIKI }
    LaunchedEffect(current?.key) {
        current?.let { wiki.reading(it.ref, it.title) }
    }
    LaunchedEffect(wikiMessage) {
        wikiMessage?.let { snackbar.showSnackbar(it); wiki.clearMessage() }
    }
    LaunchedEffect(readerMessage) {
        readerMessage?.let { snackbar.showSnackbar(it); reader.clearMessage() }
    }
    val back: () -> Unit = {
        if (!reader.wikiBack()) {
            reader.close()
            find = ""
        }
    }

    Box(Modifier.fillMaxSize().background(P.Canvas)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = room().wide
            BackHandler(enabled = current != null) { back() }
            val article: @Composable () -> Unit = {
                current?.let { d ->
                    androidx.compose.runtime.key(d.key) {
                        Reading(
                            reader, d, onBack = back,
                            onCatchToLibrary = {}, onCatchToNotes = {}, onCatchDismiss = {},
                            onPlace = onPlace,
                            topOfScreen = !wide,
                            onWikiLink = reader::previewWiki,
                            wikiTop = if (others.isEmpty()) null else {
                                { AlsoIn(others) { f -> reader.openWiki("${f.file.id}|${f.hit.path}") } }
                            },
                            initialFind = find
                        )
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    SearchPane(wiki, onBack = onBack, onLibrary = onLibrary, modifier = Modifier.width(380.dp).fillMaxHeight())
                    VerticalDivider(color = P.Border)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        if (current != null) article()
                        else Text(
                            "Pick an article on the left, or look one up.",
                            color = P.Faint, style = SlothType.Body, modifier = Modifier.align(Alignment.Center).padding(32.dp)
                        )
                    }
                }
            } else if (current != null) {
                article()
            } else {
                SearchPane(wiki, onBack = onBack, onLibrary = onLibrary, modifier = Modifier.fillMaxSize())
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    val ask = app.localmind.assistant.ui.ask.LocalAsk.current
    preview?.let { p ->
        LinkPreview(
            title = p.title, lead = p.lead,
            onOpen = reader::openPreview,
            // (2.1) Answered beside the article you're in, with whoever you pick.
            onAsk = {
                reader.askPreview()?.let { (title, load) ->
                    ask.open(
                        app.localmind.assistant.ui.ask.AskSubject(
                            place = "reader", about = title, hint = "Ask about $title…",
                            here = app.localmind.assistant.ui.ask.AskText("wiki:${p.ref}", title, load)
                        )
                    )
                }
            },
            onSave = reader::savePreview,
            onDismiss = reader::closeWikiPreview
        )
    }
}

/** The search: a field, which files, titles or inside articles, and the hits (or what you read lately). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchPane(wiki: WikiViewModel, onBack: () -> Unit, onLibrary: () -> Unit, modifier: Modifier) {
    val files by wiki.files.collectAsStateWithLifecycle()
    val query by wiki.query.collectAsStateWithLifecycle()
    val mode by wiki.mode.collectAsStateWithLifecycle()
    val only by wiki.only.collectAsStateWithLifecycle()
    val results by wiki.results.collectAsStateWithLifecycle()
    val searching by wiki.searching.collectAsStateWithLifecycle()
    val recent by wiki.recent.collectAsStateWithLifecycle()
    val list = files.orEmpty()
    Column(modifier) {
        SlothTopBar(
            title = "Wikipedia",
            subtitle = when {
                files == null -> "Offline"
                list.isEmpty() -> "Offline · no files yet"
                list.size == 1 -> "Offline · ${fileLabel(list[0])}"
                else -> "Offline · ${list.size} files"
            },
            onBack = onBack,
            actions = {
                if (list.isNotEmpty()) {
                    IconButton(onClick = wiki::random) {
                        Icon(Icons.Outlined.Shuffle, contentDescription = "A random article", tint = P.Accent)
                    }
                }
            }
        )
        if (files != null && list.isEmpty()) {
            Column(Modifier.padding(24.dp).widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("No Wikipedia yet", color = P.Text, style = SlothType.Title)
                Text(
                    "Download a Kiwix file of Wikipedia (library.kiwix.org) and move it into SlothLlama's Wikipedia " +
                        "folder: the Library's Wikipedia button shows where, and finds it there.",
                    color = P.Muted, style = SlothType.Body
                )
                FilledButton("Open the Library", onClick = onLibrary)
            }
            return@Column
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SearchField(query, onChange = wiki::setQuery, onSearch = wiki::searchInside, onClear = { wiki.setQuery("") })
            if (list.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("All files", selected = only == null, quiet = true, small = true) { wiki.setOnly(null) }
                    list.forEach { f -> Pill(fileLabel(f), selected = only == f.id, quiet = true, small = true) { wiki.setOnly(f.id) } }
                }
            }
            if (query.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Titles", selected = mode == WikiMode.TITLES, quiet = true, small = true) { wiki.setMode(WikiMode.TITLES) }
                    Pill("Inside articles", selected = mode == WikiMode.INSIDE, quiet = true, small = true) { wiki.setMode(WikiMode.INSIDE) }
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp)
        ) {
            if (query.isBlank()) {
                if (recent.isNotEmpty()) {
                    item(key = "recent-head") {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recently read", color = P.Muted, style = SlothType.Section, modifier = Modifier.weight(1f))
                            QuietButton("Clear", muted = true, onClick = wiki::clearRecent)
                        }
                    }
                    items(recent, key = { "r:" + it.ref }) { r ->
                        HitRow(title = r.title, badge = r.lang.uppercase().takeIf { list.size > 1 && it.isNotEmpty() }, snippet = null) { wiki.pickRecent(r) }
                    }
                }
                item(key = "tip") {
                    Text(
                        "Type a title, or switch to Inside articles for any words. In a chat, the book button sends " +
                            "the best Wikipedia passages with each question; “according to Wikipedia…” looks up once.",
                        color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 18.dp)
                    )
                }
            } else {
                if (searching && results.isEmpty()) {
                    item(key = "busy") {
                        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = P.Accent, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(if (mode == WikiMode.INSIDE) "Searching inside articles…" else "Looking…", color = P.Muted, style = SlothType.Small)
                        }
                    }
                } else if (results.isEmpty()) {
                    item(key = "none") {
                        Text(
                            if (mode == WikiMode.TITLES) "No title starts like that." else "No article holds those words.",
                            color = P.Muted, style = SlothType.Body, modifier = Modifier.padding(top = 16.dp)
                        )
                    }
                }
                items(results, key = { "h:${it.file.id}|${it.hit.path}" }) { f ->
                    HitRow(
                        title = f.hit.title,
                        badge = f.file.lang?.uppercase()?.takeIf { list.size > 1 },
                        snippet = f.hit.snippet.takeIf { it.isNotBlank() }
                    ) { wiki.pick(f) }
                }
                if (mode == WikiMode.TITLES) {
                    item(key = "inside") {
                        Text(
                            "Search inside articles for “${query.trim()}”",
                            color = P.Accent, style = SlothType.Body,
                            modifier = Modifier.fillMaxWidth().clip(SlothShapes.Row).clickable(role = Role.Button, onClick = wiki::searchInside).padding(vertical = 14.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun fileLabel(f: WikiFile): String =
    f.lang?.let { l -> listOfNotNull(WikiNames.label(l), WikiNames.edition(f.fileName)).joinToString(" · ") } ?: f.title

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, onSearch: () -> Unit, onClear: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(shape).background(P.Elevated).border(1.dp, if (value.isBlank()) P.Control else P.Accent, shape).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = P.Muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Look up", color = P.Faint, style = SlothType.Body)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = SlothType.Body.copy(color = P.Text),
                cursorBrush = SolidColor(P.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = P.Muted) }
        }
    }
}

/** One hit: its title, its file's language when there are several, and a search's snippet with the matches in bold. */
@Composable
private fun HitRow(title: String, badge: String?, snippet: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(SlothShapes.Row).clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title, color = P.Text, fontFamily = SlothFonts.Serif, style = SlothType.Heading,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            badge?.let {
                Text(
                    it, color = P.Faint, style = SlothType.Label,
                    modifier = Modifier.padding(start = 8.dp).border(1.dp, P.BorderStrong, SlothShapes.Row).padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        snippet?.let { html ->
            val (text, bold) = remember(html) { WikiHtml.snippet(html) }
            Text(
                buildAnnotatedString {
                    append(text)
                    bold.forEach { r -> addStyle(SpanStyle(color = P.Text, fontWeight = FontWeight.Medium), r.first, r.last + 1) }
                },
                color = P.Muted, style = SlothType.Small, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
    HorizontalDivider(color = P.Border)
}

/** The same article in your other files: one chip each. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlsoIn(others: List<WikiFound>, onOpen: (WikiFound) -> Unit) {
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        others.forEach { f ->
            Pill("Also in " + (f.file.lang?.let(WikiNames::label) ?: f.file.title), selected = false, quiet = true, small = true) { onOpen(f) }
        }
    }
}

/** A link's preview: the article's opening, and open it, ask about it or save it, without losing your place. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LinkPreview(title: String, lead: String, onOpen: () -> Unit, onAsk: () -> Unit, onSave: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = P.Card, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Language, contentDescription = null, tint = P.Faint, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text("Preview · Wikipedia", color = P.Muted, style = SlothType.Section)
            }
            Text(title, color = P.Text, fontFamily = SlothFonts.Serif, style = SlothType.Display)
            Text(
                lead.ifBlank { "This article has no opening paragraph to show." },
                color = P.Text, fontFamily = SlothFonts.Serif, style = SlothType.Body, maxLines = 9, overflow = TextOverflow.Ellipsis
            )
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledButton("Open it", onClick = onOpen)
                QuietButton("Ask about it", onClick = onAsk)
                QuietButton("Save for later", onClick = onSave)
            }
            Text("Back returns to the article you were reading, where you left it.", color = P.Faint, style = SlothType.Small)
        }
    }
}
