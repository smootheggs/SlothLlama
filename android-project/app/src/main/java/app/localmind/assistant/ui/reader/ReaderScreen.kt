package app.localmind.assistant.ui.reader

import app.localmind.assistant.domain.reader.QuietBar
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.AnimatedVisibility
import app.localmind.assistant.ui.common.slidingRow
import app.localmind.assistant.ui.theme.SlothType
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.derivedStateOf
import androidx.compose.material.icons.outlined.Check
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.ui.ask.AskPane
import app.localmind.assistant.ui.ask.AskSubject
import app.localmind.assistant.ui.ask.AskText
import app.localmind.assistant.ui.ask.LocalAsk
import app.localmind.assistant.ui.ask.QuickAsk
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothChart
import app.localmind.assistant.ui.theme.SlothFonts
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import app.localmind.assistant.ui.theme.LocalSlothColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.library.LibraryKind
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.home.WIDE
import app.localmind.assistant.ui.theme.SlothPalette as P
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * The reader. On a wide screen the shelf (the Lobster's catch, the library, notes) sits on the
 * left and the text on the right; in portrait it's one or the other. Tap a link to have the
 * Lobster fetch it; press and hold a paragraph to save it or ask the chat about it.
 *
 * [onCatchToLibrary], [onCatchToNotes] and [onCatchDismiss] file a catch the way the Lobster
 * page does (and take it out of the catch), given its file name.
 */
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit,
    onCatchToLibrary: (String) -> Unit,
    onCatchToNotes: (String) -> Unit,
    onCatchDismiss: (String) -> Unit,
    /** A place the text names, opened in the Atlas (by its country). */
    onPlace: (app.localmind.assistant.domain.atlas.PlaceHit) -> Unit = {}
) {
    val doc by viewModel.doc.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val page by viewModel.page.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    // Opened from the shelf (not from the Lobster page or the library): Back returns to the shelf.
    var viaShelf by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    ReaderPage(page, statusBar = true) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = room().wide
            // A very large screen lying sideways (1.54) asks about the text beside it. (Worked
            // out here: the Column below can't see this scope's size.)
            val ultra = maxWidth >= ULTRA_PANE && maxWidth > maxHeight
            val current = doc
            BackHandler(enabled = current != null && viaShelf && !wide) {
                viewModel.close()
                viaShelf = false
            }
            val openFromShelf: (ReaderSource, String) -> Unit = { s, r ->
                viaShelf = true
                viewModel.open(s, r)
            }
            val leave: () -> Unit = {
                if (current != null && viaShelf && !wide) {
                    viewModel.close()
                    viaShelf = false
                } else {
                    viewModel.close()
                    onBack()
                }
            }
            val filed: (String) -> Unit = {
                viewModel.close()
                if (!viaShelf && !wide) onBack()
            }
            Column(Modifier.fillMaxSize()) {
                if (current == null) {
                    SlothTopBar(title = "Reader", subtitle = "Later, catch, library and notes · offline", onBack = leave)
                }
                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        Column(Modifier.width(if (ultra) 300.dp else 340.dp).fillMaxHeight()) {
                            if (current != null) {
                                SlothTopBar(title = "Reader", subtitle = "Catch, library and notes", onBack = leave)
                            }
                            Shelf(viewModel, selectedKey = current?.key, onOpen = openFromShelf)
                        }
                        VerticalDivider(color = P.Border)
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            if (current != null) {
                                key(current.key) {
                                    Reading(
                                        viewModel, current, onBack = { viewModel.close() },
                                        onCatchToLibrary = { onCatchToLibrary(it); filed(it) },
                                        onCatchToNotes = { onCatchToNotes(it); filed(it) },
                                        onCatchDismiss = { onCatchDismiss(it); filed(it) },
                                        onPlace = onPlace
                                    )
                                }
                            } else {
                                Empty(if (loading) null else "Pick something on the left to read it here.")
                            }
                        }
                        if (ultra && current != null) {
                            VerticalDivider(color = P.Border)
                            AskPane(askAbout(current, viewModel), Modifier.width(380.dp).fillMaxHeight())
                        }
                    }
                } else if (current != null) {
                    key(current.key) {
                        Reading(
                            viewModel, current, onBack = leave,
                            onCatchToLibrary = { onCatchToLibrary(it); filed(it) },
                            onCatchToNotes = { onCatchToNotes(it); filed(it) },
                            onCatchDismiss = { onCatchDismiss(it); filed(it) },
                            onPlace = onPlace
                        )
                    }
                } else if (loading) {
                    Empty(null)
                } else {
                    Shelf(viewModel, selectedKey = null, onOpen = openFromShelf)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * A reading page on white when that's chosen, on the app's own colours otherwise. With [statusBar]
 * the page has the screen's top edge, so the status bar's icons turn dark to stay readable; a page
 * beside the Express leaves the status bar to the paper.
 */
@Composable
internal fun ReaderPage(page: app.localmind.assistant.ui.common.PageTone, statusBar: Boolean, content: @Composable BoxScope.() -> Unit) {
    val colors = page.colors() ?: LocalSlothColors.current
    // (2.82) Where the page is under the status bar; beside the rail the icons stay the app's.
    app.localmind.assistant.ui.common.PageStatusBar(pageIsLight = !colors.isDark, enabled = statusBar)
    CompositionLocalProvider(LocalSlothColors provides colors) {
        Box(Modifier.fillMaxSize().background(P.Canvas), content = content)
    }
}


// --- the shelf ---

private enum class ShelfTab(val label: String) { LATER("Later"), CATCH("Catch"), LIBRARY("Library"), NOTES("Notes") }

private data class ShelfRow(
    val source: ReaderSource,
    val ref: String,
    val key: String,
    val title: String,
    val detail: String,
    /** How far it's been read (Later only); null hides the bar. */
    val progress: Float? = null
)

@Composable
private fun Shelf(viewModel: ReaderViewModel, selectedKey: String?, onOpen: (ReaderSource, String) -> Unit) {
    val mailbox by viewModel.mailboxState.collectAsStateWithLifecycle()
    val library by viewModel.libraryItems.collectAsStateWithLifecycle()
    val notes by viewModel.noteList.collectAsStateWithLifecycle()
    val later by viewModel.laterItems.collectAsStateWithLifecycle()
    val toRead = later.filter { !it.archived }
    var tabName by rememberSaveable {
        mutableStateOf(
            when {
                toRead.isNotEmpty() -> ShelfTab.LATER.name
                mailbox.enabled && mailbox.catch.isNotEmpty() -> ShelfTab.CATCH.name
                else -> ShelfTab.LIBRARY.name
            }
        )
    }
    val tab = ShelfTab.valueOf(tabName)
    var filter by rememberSaveable { mutableStateOf("") }
    var archive by rememberSaveable { mutableStateOf(false) }

    val rows = when (tab) {
        ShelfTab.LATER -> later.filter { it.archived == archive }.map { item ->
            ShelfRow(
                ReaderSource.LATER, item.id, "later:${item.id}",
                (if (item.favourite) "★ " else "") + item.title,
                listOfNotNull(
                    item.site.takeIf { it.isNotBlank() },
                    if (!item.readable) "no readable copy" else if (item.progress > 0f && !item.archived) "${item.minutesLeft} min left" else "${item.minutes} min"
                ).joinToString(" · "),
                progress = item.progress.takeIf { !item.archived && it > 0f }
            )
        }
        ShelfTab.CATCH -> mailbox.catch.mapNotNull { ci ->
            ci.item?.takeIf { it.kind != "prices" && it.kind != "sports" && it.kind != "world" && it.kind != "markets" }?.let { c -> ShelfRow(ReaderSource.CATCH, ci.fileName, "catch:${c.id}", c.title, c.kind.replaceFirstChar { it.uppercase() }) }
        }
        ShelfTab.LIBRARY -> library.orEmpty().filter { it.kind == LibraryKind.DOCUMENT }.map {
            ShelfRow(ReaderSource.LIBRARY, it.id.toString(), "lib:${it.id}", it.name, it.detail)
        }
        ShelfTab.NOTES -> notes.map { n ->
            val (title, body) = app.localmind.assistant.domain.notes.NoteRules.forReader(n)
            ShelfRow(ReaderSource.NOTE, n.id, "note:${n.id}", title, body.replace('\n', ' ').take(90))
        }
    }.filter { filter.isBlank() || it.title.contains(filter.trim(), true) || it.detail.contains(filter.trim(), true) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // (2.85) The shelf's four parts are its tabs (plain words, the moss underline), not chips:
        // the chips below (To read, Archive) are a filter within one.
        val counts = ShelfTab.entries.map { t ->
                when (t) {
                    ShelfTab.LATER -> toRead.size
                    ShelfTab.CATCH -> mailbox.catch.count { it.item != null && it.item.kind != "prices" && it.item.kind != "sports" && it.item.kind != "world" && it.item.kind != "markets" }
                    ShelfTab.LIBRARY -> library.orEmpty().count { it.kind == LibraryKind.DOCUMENT }
                    ShelfTab.NOTES -> notes.size
                }
        }
        app.localmind.assistant.ui.common.SlothTabs(
            items = ShelfTab.entries.mapIndexed { i, t -> if (counts[i] > 0) "${t.label} · ${counts[i]}" else t.label },
            chosen = tab.ordinal, modifier = Modifier.padding(top = 10.dp)
        ) { i -> tabName = ShelfTab.entries[i].name; archive = false }
        if (tab == ShelfTab.LATER) {
            val archived = later.count { it.archived }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip(if (toRead.isEmpty()) "To read" else "To read · ${toRead.size} · ${toRead.sumOf { it.minutesLeft }} min", !archive) { archive = false }
                Chip(if (archived > 0) "Archive · $archived" else "Archive", archive) { archive = true }
            }
        }
        Field(
            value = filter, onChange = { filter = it }, hint = "Filter by title",
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
        )
        if (rows.isEmpty()) {
            Text(
                when {
                    filter.isNotBlank() -> "Nothing matches."
                    tab == ShelfTab.LATER && archive -> "Nothing archived yet. Finish an article and it lands here."
                    tab == ShelfTab.LATER -> "Nothing saved yet. In any app, share a link and pick \"Save for later\": " +
                        "the Lobster brings back a clean copy to read here, offline."
                    tab == ShelfTab.CATCH && !mailbox.enabled -> "The Lobster is off. Turn it on from its page to have it fetch things for you."
                    tab == ShelfTab.CATCH -> "Nothing brought back yet. Briefs and fetched pages land here."
                    tab == ShelfTab.LIBRARY -> "No documents yet. Add them on the Library page."
                    else -> "No notes yet."
                },
                color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 16.dp)
            )
        }
        LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp)) {
            itemsIndexed(rows, key = { _, r -> r.key }) { _, r ->
                val selected = r.key == selectedKey
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(SlothShapes.Field)
                        .background(if (selected) P.AccentSoft else Color.Transparent)
                        .clickable(role = Role.Button) { onOpen(r.source, r.ref) }
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Text(r.title, color = P.Text, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (r.detail.isNotBlank()) {
                        Text(r.detail, color = P.Faint, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    r.progress?.let { p -> ProgressLine(p, Modifier.padding(top = 6.dp)) }
                }
            }
        }
    }
}

// --- reading ---

/**
 * One text open for reading. Also the Express's clean view (1.43): [onOpenPage] opens an Express
 * story's page through the Lobster.
 */
@OptIn(FlowPreview::class)
@Composable
internal fun Reading(
    viewModel: ReaderViewModel,
    doc: ReaderDoc,
    onBack: () -> Unit,
    onCatchToLibrary: (String) -> Unit,
    onCatchToNotes: (String) -> Unit,
    onCatchDismiss: (String) -> Unit,
    onPlace: (app.localmind.assistant.domain.atlas.PlaceHit) -> Unit,
    onOpenPage: ((String) -> Unit)? = null,
    /** Whether this page has the screen's top edge (so the status bar follows a white page). */
    topOfScreen: Boolean = false,
    /** (1.99) A `wiki:` link tapped in a Wikipedia article (its preview); other links keep their menu. */
    onWikiLink: ((String) -> Unit)? = null,
    /** (1.99) More under a Wikipedia article's title: the same title in your other files. */
    wikiTop: (@Composable () -> Unit)? = null,
    /** (1.99) Words to find as the text opens (an article found by searching inside articles). */
    initialFind: String = ""
) {
    // The page's own colours, wherever it's shown: on the Reader screen and in the Express alike.
    val page by viewModel.page.collectAsStateWithLifecycle()
    ReaderPage(page, statusBar = topOfScreen) {
        ReadingPage(viewModel, doc, onBack, onCatchToLibrary, onCatchToNotes, onCatchDismiss, onPlace, onOpenPage, onWikiLink, wikiTop, initialFind)
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun ReadingPage(
    viewModel: ReaderViewModel,
    doc: ReaderDoc,
    onBack: () -> Unit,
    onCatchToLibrary: (String) -> Unit,
    onCatchToNotes: (String) -> Unit,
    onCatchDismiss: (String) -> Unit,
    onPlace: (app.localmind.assistant.domain.atlas.PlaceHit) -> Unit,
    onOpenPage: ((String) -> Unit)?,
    onWikiLink: ((String) -> Unit)?,
    wikiTop: (@Composable () -> Unit)?,
    initialFind: String
) {
    val context = LocalContext.current
    val ask = LocalAsk.current
    val wiki = doc.source == ReaderSource.WIKI
    val scale by viewModel.scale.collectAsStateWithLifecycle()
    val places by viewModel.places.collectAsStateWithLifecycle()
    val picked by viewModel.picked.collectAsStateWithLifecycle()
    val mailbox by viewModel.mailboxState.collectAsStateWithLifecycle()
    val lobsterOn = mailbox.enabled && mailbox.folderName != null
    val blocks = doc.blocks
    val start = remember(doc.key) { viewModel.position(doc.key).coerceIn(0, blocks.size) }
    // Item 0 is the title; block i is item i + 1.
    val list = rememberLazyListState(initialFirstVisibleItemIndex = start)
    val scope = rememberCoroutineScope()

    var finding by rememberSaveable(doc.key) { mutableStateOf(initialFind.isNotBlank()) }
    var query by rememberSaveable(doc.key) { mutableStateOf(initialFind.trim()) }
    // (1.99) The text's headings, for its contents.
    val heads = remember(blocks) { contents(blocks) }
    var showContents by remember { mutableStateOf(false) }
    fun goTo(block: Int) {
        scope.launch { list.animateScrollToItem(block + 1) }
    }
    var hit by rememberSaveable { mutableStateOf(0) }
    val matches = remember(blocks, query) { findMatches(blocks, query) }
    var linkMenu by remember { mutableStateOf<String?>(null) }
    var passageMenu by remember { mutableStateOf<String?>(null) }
    val extraSources = remember(doc) { doc.sources.filter { s -> s.url.isNotBlank() && !doc.text.contains(s.url) } }
    val laterItems by viewModel.laterItems.collectAsStateWithLifecycle()
    val laterItem = if (doc.source == ReaderSource.LATER) laterItems.firstOrNull { it.id == doc.ref } else null
    val express = doc.source == ReaderSource.EXPRESS
    val onShelf = express && laterItems.any { it.url == doc.url && !it.archived }

    // Read aloud: the page follows the paragraph being read.
    var listening by remember(doc.key) { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var spokenBlock by remember { mutableStateOf(-1) }
    var rateIndex by rememberSaveable { mutableStateOf(1) }
    // The speech engine starts only when you first ask to listen.
    val voiceHolder = remember(doc.key) { arrayOfNulls<ReadAloud>(1) }
    fun voice(): ReadAloud = voiceHolder[0]
        ?: ReadAloud(context, onBlock = { spokenBlock = it }, onEnd = { playing = false; spokenBlock = -1 }).also { voiceHolder[0] = it }
    DisposableEffect(doc.key) { onDispose { voiceHolder[0]?.shutdown() } }
    LaunchedEffect(spokenBlock) {
        if (spokenBlock >= 0) {
            val visible = list.layoutInfo.visibleItemsInfo.map { it.index }
            if (spokenBlock + 1 !in visible.drop(1).dropLast(1)) list.animateScrollToItem(spokenBlock + 1)
        }
    }

    // Remembers where reading stopped, a moment after scrolling settles and on leaving. A Later
    // article also keeps how far through it you are.
    LaunchedEffect(doc.key) {
        snapshotFlow { list.firstVisibleItemIndex to list.canScrollForward }.debounce(800).collect { (first, more) ->
            viewModel.savePosition(doc.key, first)
            if (doc.source == ReaderSource.LATER && blocks.isNotEmpty()) {
                viewModel.laterProgress(doc.ref, if (!more) 1f else first.toFloat() / blocks.size)
            }
        }
    }
    DisposableEffect(doc.key) {
        onDispose { viewModel.savePosition(doc.key, list.firstVisibleItemIndex) }
    }
    // A new search goes to its first match.
    LaunchedEffect(matches) {
        if (matches.isNotEmpty()) list.animateScrollToItem(matches[0] + 1)
    }
    fun jump(to: Int) {
        if (matches.isEmpty()) return
        hit = ((to % matches.size) + matches.size) % matches.size
        scope.launch { list.animateScrollToItem(matches[hit] + 1) }
    }

    val shareMarkdown: () -> Unit = {
        viewModel.markdown()?.let { md ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, doc.title)
                putExtra(Intent.EXTRA_TEXT, md.take(MAX_SHARE_CHARS))
            }
            context.startActivity(Intent.createChooser(send, "Share as Markdown"))
        }
    }
    // A phone-wide page (1.53) keeps three marks in its top bar (the page and its size under Aa)
    // and four actions under the text, the rest under More.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val phone = maxWidth < PHONE_PANE
    // (1.99) Wide enough for a Wikipedia article's contents beside it (read here: the Column below can't see this scope).
    val roomForRail = maxWidth >= RAIL_PANE
    // (2.87) The bar steps aside as you read on and comes back when you scroll up a little (or
    // reach the top, or look for something). Only your own scrolling moves it: reading aloud and
    // jumps to a heading leave it be. The progress line stays, below the status bar.
    val slop = with(LocalDensity.current) { 24.dp.toPx() }
    var barAside by remember(doc.key) { mutableStateOf(false) }
    val watchScroll = remember(doc.key) {
        val bar = QuietBar(slop)
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                barAside = bar.moved(consumed.y)
                return Offset.Zero
            }
        }
    }
    val atTop by remember(list) { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < slop } }
    Column(Modifier.fillMaxSize().statusBarsPadding().nestedScroll(watchScroll)) {
        AnimatedVisibility(visible = !barAside || atTop || finding) {
        SlothTopBar(
            title = if (express) "Read clean" else if (wiki) "Wikipedia" else "Reader",
            subtitle = doc.meta,
            onBack = onBack,
            actions = {
                IconButton(onClick = {
                    if (listening) {
                        voiceHolder[0]?.pause(); playing = false; listening = false; spokenBlock = -1
                    } else {
                        listening = true; playing = true
                        voice().apply { setRate(ReadAloud.RATES[rateIndex]) }.play(blocks.map { it.text }, (list.firstVisibleItemIndex - 1).coerceAtLeast(0))
                    }
                }) {
                    Icon(Icons.Outlined.Headphones, contentDescription = if (listening) "Stop reading aloud" else "Read aloud", tint = if (listening) P.Accent else P.Muted)
                }
                val page by viewModel.page.collectAsStateWithLifecycle()
                val width by viewModel.width.collectAsStateWithLifecycle()
                // (2.82) The page's colour, width and (2.87, on a tablet too) text size in one menu.
                PageMenu(
                    page = page, width = width,
                    canSmaller = scale > ReaderViewModel.MIN_SCALE, canBigger = scale < ReaderViewModel.MAX_SCALE,
                    onPage = viewModel::setPage, onWidth = viewModel::setWidth, onSmaller = viewModel::smaller, onBigger = viewModel::bigger
                )
                if (heads.size >= 3) {
                    IconButton(onClick = { showContents = true }) {
                        Icon(Icons.AutoMirrored.Outlined.ViewList, contentDescription = "Contents", tint = P.Muted)
                    }
                }
                IconButton(onClick = { finding = !finding }) {
                    Icon(Icons.Outlined.Search, contentDescription = "Find in text", tint = if (finding) P.Accent else P.Muted)
                }
            }
        )
        }
        if (finding) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Field(value = query, onChange = { query = it; hit = 0 }, hint = "Find in text", modifier = Modifier.weight(1f))
                Text(
                    when {
                        query.isBlank() -> ""
                        matches.isEmpty() -> "none"
                        else -> "${hit + 1} of ${matches.size}"
                    },
                    color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp)
                )
                IconButton(onClick = { jump(hit - 1) }, enabled = matches.isNotEmpty()) {
                    Icon(Icons.Outlined.ExpandLess, contentDescription = "Previous", tint = P.Muted)
                }
                IconButton(onClick = { jump(hit + 1) }, enabled = matches.isNotEmpty()) {
                    Icon(Icons.Outlined.ExpandMore, contentDescription = "Next", tint = P.Muted)
                }
                IconButton(onClick = { finding = false; query = "" }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close find", tint = P.Muted)
                }
            }
        }
        // (2.82) The line under the bar fills with moss as you read: how far through you are.
        ReadingProgress(list)

        // (1.99) A Wikipedia article on a wide page keeps its contents beside it.
        val rail = wiki && roomForRail && heads.size >= 3
        Row(Modifier.weight(1f).fillMaxWidth()) {
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            // (2.82) The measure you chose, grown with the text so a line holds as many words.
            val measure by viewModel.width.collectAsStateWithLifecycle()
            LazyColumn(
                state = list,
                modifier = Modifier.widthIn(max = (measure.dp * scale).dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy((12 * scale).dp)
            ) {
                item(key = "title") {
                    Column {
                        // (2.86) The title in the body's serif too.
                        Text(doc.title, color = P.Text, fontSize = (24 * scale).sp, lineHeight = (31 * scale).sp, fontWeight = FontWeight.SemiBold, fontFamily = SlothFonts.Serif)
                        Text("${doc.meta} · about ${readingMinutes(Editions.withoutAsides(doc.text))} min", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                        if (express) {
                            ExpressActions(doc, onShelf, onOpenPage, onSave = viewModel::keepClean)
                            doc.picture?.let { StoryPicture(viewModel, it) }
                        }
                        wikiTop?.invoke()
                        if (places.isNotEmpty()) {
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Places", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(end = 4.dp))
                                places.forEach { hit ->
                                    Text(
                                        hit.named + " ›", color = P.Accent, fontSize = 13.sp,
                                        modifier = Modifier.clip(SlothShapes.Row).clickable(role = Role.Button, onClickLabel = "Show ${hit.named} in the Atlas") { onPlace(hit) }
                                            .padding(horizontal = 6.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        if (blocks.isEmpty()) {
                            Text("This one has no text to show.", color = P.Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp))
                        }
                    }
                }
                itemsIndexed(blocks) { i, b ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(SlothShapes.Row)
                            .background(if (listening && spokenBlock == i) P.AccentSoft else Color.Transparent)
                    ) {
                        BlockView(
                            block = b,
                            scale = scale,
                            query = if (finding) query else "",
                            current = finding && matches.getOrNull(hit) == i,
                            picked = picked,
                            onLink = { if (isWeb(it)) linkMenu = it else onWikiLink?.invoke(it) },
                            onPick = viewModel::togglePick,
                            onHold = { passageMenu = b.text }
                        )
                    }
                }
                if (laterItem != null && blocks.isNotEmpty()) {
                    item(key = "finished") {
                        Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            HorizontalDivider(color = P.Border, modifier = Modifier.padding(bottom = 20.dp))
                            if (laterItem.archived) {
                                Text("In your archive", color = P.Faint, fontSize = 13.sp)
                                Action("Put it back on the list", muted = true) { viewModel.restoreLater(laterItem.id) }
                            } else {
                                Text("The end", color = P.Faint, fontSize = 13.sp)
                                Action("Finished · archive it") { viewModel.finishLater(laterItem.id) }
                            }
                        }
                    }
                }
                if (express && blocks.isNotEmpty()) {
                    item(key = "express-end") {
                        Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            HorizontalDivider(color = P.Border, modifier = Modifier.padding(bottom = 20.dp))
                            Text("The end of the clean text", color = P.Faint, fontSize = 13.sp)
                            ExpressActions(doc, onShelf, onOpenPage, onSave = viewModel::keepClean)
                        }
                    }
                }
                if (extraSources.isNotEmpty() && !express) {
                    item(key = "sources") {
                        Column(Modifier.padding(top = 8.dp)) {
                            Text("Sources", color = P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Section)
                            extraSources.forEachIndexed { n, s ->
                                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${n + 1}. ${s.title.ifBlank { s.url }}",
                                        color = P.Accent, lineHeight = 24.sp, fontSize = (14 * scale).sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).clickable(role = Role.Button) { linkMenu = s.url }
                                    )
                                    PickMark(s.url in picked) { viewModel.togglePick(s.url) }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (rail) {
            VerticalDivider(color = P.Border)
            val first = list.firstVisibleItemIndex - 1
            val here = heads.lastOrNull { it.first <= first }?.first
            ContentsRail(heads, here, onGo = ::goTo, modifier = Modifier.width(220.dp).fillMaxHeight())
        }
        }

        HorizontalDivider(color = P.Border)
        if (listening) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    if (playing) { voiceHolder[0]?.pause(); playing = false } else { voice().resume(); playing = true }
                }) {
                    Icon(
                        if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play", tint = P.Accent
                    )
                }
                Text(
                    if (spokenBlock >= 0) "Reading aloud · ${spokenBlock + 1} of ${blocks.size}" else if (playing) "Starting…" else "Paused",
                    color = P.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
                Action("${ReadAloud.RATES[rateIndex].let { if (it % 1f == 0f) it.toInt().toString() else it.toString() }}×", muted = true) {
                    rateIndex = (rateIndex + 1) % ReadAloud.RATES.size
                    voice().setRate(ReadAloud.RATES[rateIndex])
                }
                IconButton(onClick = { voiceHolder[0]?.pause(); playing = false; listening = false; spokenBlock = -1 }) {
                    Icon(Icons.Outlined.Close, contentDescription = "Stop reading aloud", tint = P.Muted)
                }
            }
        } else if (picked.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${picked.size} link${if (picked.size == 1) "" else "s"} picked",
                    color = P.Text, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 8.dp)
                )
                Action("Clear", muted = true) { viewModel.clearPicks() }
                if (lobsterOn) Action("Fetch picked") { viewModel.fetchPicked() }
                else Text("Turn on the Lobster to fetch", color = P.Faint, fontSize = 13.sp)
            }
        } else if (phone) {
            val main = buildList<Pair<String, () -> Unit>> {
                add("Ask" to { ask.open(askAbout(doc, viewModel)) })
                if (wiki) add("Save" to { viewModel.saveWiki() })
                if (laterItem != null && !laterItem.archived) add("Done" to { viewModel.finishLater(laterItem.id) })
                if (doc.source == ReaderSource.CATCH) add("Library" to { onCatchToLibrary(doc.ref) })
            }
            val more = buildList<Pair<String, () -> Unit>> {
                if (laterItem != null) {
                    add((if (laterItem.favourite) "★ Favourite" else "☆ Favourite") to { viewModel.favouriteLater(laterItem.id, !laterItem.favourite) })
                    add("To Library" to { viewModel.laterToLibrary(laterItem.id) })
                }
                if (doc.source == ReaderSource.CATCH) add("Notes" to { onCatchToNotes(doc.ref) })
                add("Share as Markdown" to shareMarkdown)
                if (laterItem != null) add("Delete" to { viewModel.removeLater(laterItem.id) })
                if (doc.source == ReaderSource.CATCH) add("Dismiss" to { onCatchDismiss(doc.ref) })
            }
            PhoneActions(main, more)
        } else {
            Row(
                Modifier.fillMaxWidth().slidingRow().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Action("Ask") { ask.open(askAbout(doc, viewModel)) }
                if (wiki) Action("Save for later") { viewModel.saveWiki() }
                if (laterItem != null) {
                    if (!laterItem.archived) Action("Done") { viewModel.finishLater(laterItem.id) }
                    Action(if (laterItem.favourite) "★ Favourite" else "☆ Favourite", muted = !laterItem.favourite) {
                        viewModel.favouriteLater(laterItem.id, !laterItem.favourite)
                    }
                    Action("To Library", muted = true) { viewModel.laterToLibrary(laterItem.id) }
                    Spacer(Modifier.width(12.dp))
                    Action("Delete", muted = true) { viewModel.removeLater(laterItem.id) }
                }
                if (doc.source == ReaderSource.CATCH) {
                    Action("Library") { onCatchToLibrary(doc.ref) }
                    Action("Notes") { onCatchToNotes(doc.ref) }
                    Spacer(Modifier.width(12.dp))
                    Action("Dismiss", muted = true) { onCatchDismiss(doc.ref) }
                }
                // (2.87) Down from the top bar, which had seven icons on a tablet.
                Action("Share", muted = true) { shareMarkdown() }
            }
        }
    }
    }

    linkMenu?.let { url ->
        Menu(
            title = url.substringAfter("://").take(80),
            onDismiss = { linkMenu = null },
            hint = if (lobsterOn) "SlothLlama stays offline: the Lobster fetches the page and brings it back to your catch."
            else "SlothLlama stays offline. Turn on the Lobster (its page) to have it fetch links for you.",
            options = buildList<Pair<String, () -> Unit>> {
                if (lobsterOn) add("Fetch with the Lobster" to { viewModel.fetch(url) })
                if (lobsterOn) add("Save for later" to { viewModel.saveForLater(url) })
                add((if (url in picked) "Unpick" else "Pick, to fetch with others") to { viewModel.togglePick(url) })
                add("Copy link" to { copy(context, "Link", url) })
            }
        )
    }
    if (showContents) {
        Menu(
            title = "Contents",
            onDismiss = { showContents = false },
            hint = doc.title,
            options = heads.map { (i, level, text) -> ((if (level >= 3) "   " else "") + text) to { goTo(i) } }
        )
    }
    passageMenu?.let { passage ->
        Menu(
            title = passage.take(140) + if (passage.length > 140) "…" else "",
            onDismiss = { passageMenu = null },
            hint = "Ask answers about this passage beside the text, with whoever you pick.",
            options = buildList<Pair<String, () -> Unit>> {
                add("Highlight" to { viewModel.highlight(passage) })
                add("Save to Notes" to { viewModel.highlightToNotes(passage) })
                add("Ask…" to { ask.open(askAboutPassage(doc, passage)) })
                add("Copy" to { copy(context, "Passage", passage) })
            }
        )
    }
}

/** One block: tap a link for its menu, press and hold anywhere for the passage menu. */
@Composable
private fun BlockView(
    block: ReaderBlock,
    scale: Float,
    query: String,
    current: Boolean,
    picked: Set<String>,
    onLink: (String) -> Unit,
    onPick: (String) -> Unit,
    onHold: () -> Unit
) {
    val accent = P.Accent
    // (1.70) The line being read aloud in the chart sky, not amber (which means a problem).
    val mark = if (current) SlothChart.series(LocalSlothColors.current.isDark)[1].copy(alpha = 0.35f) else P.AccentSoft
    val text = remember(block, query, accent, mark) { styled(block.body, query, accent, mark) }
    val serif = SlothFonts.Serif
    val body = (17 * scale).sp
    when (block) {
        is ReaderBlock.Heading -> {
            val size = when (block.level) { 1 -> 22; 2 -> 20; else -> 17 }
            Tappable(
                // (2.86) Headings in the body's serif, so the page reads as one piece of print.
                text, block.links, P.Text, (size * scale).sp, (size * 1.35f * scale).sp, FontWeight.SemiBold, serif,
                Modifier.padding(top = (8 * scale).dp), onLink, onHold
            )
        }
        is ReaderBlock.Paragraph -> Tappable(text, block.links, P.Text, body, body * 1.55f, null, serif, Modifier, onLink, onHold)
        is ReaderBlock.Quote -> Row {
            Box(Modifier.width(3.dp).height((22 * scale).dp).background(P.BorderStrong))
            Spacer(Modifier.width(12.dp))
            Tappable(text, block.links, P.Muted, body, body * 1.55f, null, serif, Modifier.weight(1f), onLink, onHold)
        }
        is ReaderBlock.Bullet, is ReaderBlock.Numbered -> Row(verticalAlignment = Alignment.Top) {
            Text(
                if (block is ReaderBlock.Numbered) "${block.number}." else "•",
                color = P.Muted, fontSize = body, lineHeight = body * 1.55f, modifier = Modifier.width((22 * scale).dp)
            )
            Tappable(text, block.links, P.Text, body, body * 1.55f, null, serif, Modifier.weight(1f), onLink, onHold)
            // Headlines in a brief: pick several, then fetch them together.
            block.links.firstOrNull { isWeb(it.url) }?.let { l -> PickMark(l.url in picked) { onPick(l.url) } }
        }
        is ReaderBlock.Code -> Text(
            block.text, color = P.CodeText, lineHeight = 24.sp, fontSize = (14 * scale).sp, fontFamily = SlothFonts.Mono,
            modifier = Modifier.fillMaxWidth().clip(SlothShapes.Field).background(P.CodeBackground)
                .horizontalScroll(rememberScrollState()).padding(12.dp)
                .pointerInput(block) { detectTapGestures(onLongPress = { onHold() }) }
        )
        is ReaderBlock.Aside -> AsideView(block, scale, picked, onLink, onPick)
    }
}

/**
 * The page's own lines around the article, folded to one faint row: nothing of the page is thrown
 * away, so a line the Lobster took for a link list or a date is one tap from coming back.
 */
@Composable
private fun AsideView(
    block: ReaderBlock.Aside,
    scale: Float,
    picked: Set<String>,
    onLink: (String) -> Unit,
    onPick: (String) -> Unit
) {
    var unfolded by remember(block) { mutableStateOf(false) }
    val accent = P.Accent
    val n = block.lines.size
    Column(Modifier.fillMaxWidth()) {
        Text(
            (if (unfolded) "Fold the page's lines" else "$n ${if (n == 1) "line" else "lines"} from the page · links, dates, captions") + (if (unfolded) " ˄" else " ˅"),
            color = P.Faint, lineHeight = 24.sp, fontSize = (13 * scale).sp,
            modifier = Modifier.clip(SlothShapes.Row)
                .clickable(role = Role.Button, onClickLabel = if (unfolded) "Fold" else "Show") { unfolded = !unfolded }
                .padding(vertical = 6.dp)
        )
        if (unfolded) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                Box(Modifier.width(2.dp).height((18 * scale).dp).background(P.Border))
                Column(Modifier.weight(1f).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    block.lines.forEach { line ->
                        Row(verticalAlignment = Alignment.Top) {
                            val text = remember(line, accent) { styled(line, "", accent, accent) }
                            Tappable(text, line.links, P.Muted, (14 * scale).sp, (20 * scale).sp, null, null, Modifier.weight(1f), onLink) {}
                            line.links.firstOrNull { isWeb(it.url) }?.let { l -> PickMark(l.url in picked) { onPick(l.url) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tappable(
    text: AnnotatedString,
    links: List<LinkSpan>,
    color: Color,
    size: TextUnit,
    lineHeight: TextUnit,
    weight: FontWeight?,
    family: FontFamily?,
    modifier: Modifier,
    onLink: (String) -> Unit,
    onHold: () -> Unit
) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        color = color,
        fontSize = size,
        lineHeight = lineHeight,
        fontWeight = weight,
        fontFamily = family,
        onTextLayout = { layout = it },
        modifier = modifier.pointerInput(text, links) {
            detectTapGestures(
                onTap = { pos ->
                    val l = layout ?: return@detectTapGestures
                    val at = l.getOffsetForPosition(pos)
                    links.firstOrNull { at >= it.start && at < it.end || at - 1 >= it.start && at - 1 < it.end }?.let { onLink(it.url) }
                },
                onLongPress = { onHold() }
            )
        }
    )
}

/** Bold runs, links in the accent colour, and matches for "find" marked. */
private fun styled(body: Inline, query: String, accent: Color, mark: Color): AnnotatedString = buildAnnotatedString {
    append(body.text)
    body.bold.forEach { addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), it.start, it.end) }
    body.links.forEach { addStyle(SpanStyle(color = accent, textDecoration = TextDecoration.Underline), it.start, it.end) }
    val q = query.trim()
    if (q.isNotEmpty()) {
        var from = body.text.indexOf(q, ignoreCase = true)
        while (from >= 0) {
            addStyle(SpanStyle(background = mark), from, from + q.length)
            from = body.text.indexOf(q, from + q.length, ignoreCase = true)
        }
    }
}

// --- small pieces ---

@Composable
private fun Menu(title: String, hint: String, options: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Elevated,
        title = { Text(title, color = P.Text, fontSize = 15.sp, lineHeight = 21.sp, maxLines = 4, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                options.forEach { (label, run) ->
                    Text(
                        label, color = P.Accent, fontSize = 16.sp,
                        modifier = Modifier.fillMaxWidth().clip(SlothShapes.Row)
                            .clickable(role = Role.Button) { onDismiss(); run() }
                            .padding(horizontal = 8.dp, vertical = 12.dp)
                    )
                }
                Text(hint, color = P.Faint, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp, start = 8.dp))
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = P.Muted) } }
    )
}

@Composable
private fun PickMark(on: Boolean, onClick: () -> Unit) {
    val shape = SlothShapes.Field
    Text(
        if (on) "✓" else "+",
        color = if (on) P.OnAccent else P.Muted,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .padding(start = 8.dp)
            .size(26.dp)
            .clip(shape)
            .background(if (on) P.Accent else P.Canvas)
            .border(1.dp, if (on) P.Accent else P.Border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(top = 3.dp),
        textAlign = TextAlign.Center
    )
}

/** At least this wide, lying sideways, the reader asks beside the text (a Tab S11 Ultra; not a Y700). */
private val ULTRA_PANE = 1360.dp

/**
 * Ask about this, beside the text (1.54): questions answered by the local model, which reads the
 * text as reference material only. "Continue in a chat" carries it over to Chats.
 */
/**
 * (2.1) Ask about the open text: the answer comes beside it, with whoever you pick (it was
 * "Ask about this" and "Ask the trader").
 */
private fun askAbout(doc: ReaderDoc, vm: ReaderViewModel) = AskSubject(
    place = "reader", about = "this text", quick = READER_ASKS, hint = "Ask about the text…",
    here = AskText(doc.key, doc.title) { vm.textForAsking(doc) }
)

/** (2.1) Ask about one passage (press and hold a paragraph): Explain, Simplify… are its quick asks. */
private fun askAboutPassage(doc: ReaderDoc, passage: String) = AskSubject(
    place = "passage", about = "the passage", hint = "Ask about the passage…",
    quick = ParagraphAsk.entries.map { QuickAsk(it.label, it.prompt + ".") },
    here = AskText("passage:${doc.key}:${passage.hashCode()}", "Passage from ${doc.title}") { passage.take(MAX_PASSAGE) }
)

/** (2.1) Ready-made asks about a text. */
private val READER_ASKS = listOf(
    QuickAsk("Five points", "Sum up the attached text in five short bullet points."),
    QuickAsk("What's new here", "What does the attached text say that's new or surprising, and what does it leave out?"),
    QuickAsk("Read it as a trader", BuiltInPersonas.READ_LIKE_A_TRADER)
)

/** (2.1) The longest passage asked about (a paragraph is far shorter). */
private const val MAX_PASSAGE = 4_000

/** A reading pane narrower than this is a phone's. */
private val PHONE_PANE = 600.dp
/** (1.99) A reading page this wide keeps a Wikipedia article's contents beside it. */
private val RAIL_PANE = 860.dp

/** (1.99) An article's contents beside it: the section being read is marked; a tap goes there. */
@Composable
private fun ContentsRail(heads: List<Triple<Int, Int, String>>, here: Int?, onGo: (Int) -> Unit, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 16.dp)) {
        Text("Contents", color = P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Section, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
        heads.forEach { (i, level, text) ->
            val on = i == here
            Text(
                text, color = if (on) P.Text else P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Body, maxLines = 2, overflow = TextOverflow.Ellipsis,
                fontWeight = if (on) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier.fillMaxWidth().clip(SlothShapes.Row)
                    .background(if (on) P.AccentSoft else Color.Transparent)
                    .clickable(role = Role.Button) { onGo(i) }
                    .padding(start = if (level >= 3) 20.dp else 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
            )
        }
    }
}

/** Aa: the page's colour, its width and the text size, in one menu. */
@Composable
private fun PageMenu(
    page: app.localmind.assistant.ui.common.PageTone, width: app.localmind.assistant.domain.write.WriteWidth,
    canSmaller: Boolean, canBigger: Boolean,
    onPage: (app.localmind.assistant.ui.common.PageTone) -> Unit, onWidth: (app.localmind.assistant.domain.write.WriteWidth) -> Unit,
    onSmaller: () -> Unit, onBigger: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Text(
            "Aa", color = P.Muted, lineHeight = 24.sp, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.size(48.dp).clip(SlothShapes.Round)
                .clickable(role = Role.Button, onClickLabel = "Page and text size") { menuOpen = true }
                .wrapContentSize(Alignment.Center)
                .semantics { contentDescription = "Page and text size" }
        )
        // Choices keep the menu open, so you see the page change and can try another.
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.background(P.Elevated)) {
            Text("Page", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            app.localmind.assistant.ui.common.PageTone.entries.forEach { t ->
                MenuChoice(t.label, on = t == page) { onPage(t) }
            }
            HorizontalDivider(color = P.Border)
            Text("Width", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            app.localmind.assistant.domain.write.WriteWidth.entries.forEach { w ->
                MenuChoice(w.label, on = w == width) { onWidth(w) }
            }
            HorizontalDivider(color = P.Border)
            DropdownMenuItem(text = { Text("Smaller text", color = if (canSmaller) P.Text else P.Faint) }, enabled = canSmaller, onClick = onSmaller)
            DropdownMenuItem(text = { Text("Larger text", color = if (canBigger) P.Text else P.Faint) }, enabled = canBigger, onClick = onBigger)
        }
    }
}

/** (2.82) One choice in the page menu, ticked when it's the one in use. */
@Composable
private fun MenuChoice(label: String, on: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, color = P.Text) },
        trailingIcon = { if (on) Icon(Icons.Outlined.Check, contentDescription = null, tint = P.Accent) },
        modifier = Modifier.semantics { selected = on },
        onClick = onClick
    )
}

/**
 * (2.82) The hairline under the reader's bar, filling with moss from the left as you read: how
 * far through the text the top of the screen is, full at the end. A line rather than a number.
 */
@Composable
private fun ReadingProgress(list: androidx.compose.foundation.lazy.LazyListState) {
    val through by remember(list) {
        derivedStateOf {
            val info = list.layoutInfo
            val total = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()
            when {
                total <= 1 || last == null -> 0f
                last.index == total - 1 && last.offset + last.size <= info.viewportEndOffset -> 1f
                else -> (list.firstVisibleItemIndex.toFloat() / (total - 1)).coerceIn(0f, 1f)
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(2.dp).background(P.Border).semantics { contentDescription = "${(through * 100).toInt()}% read" }) {
        if (through > 0f) Box(Modifier.fillMaxWidth(through).fillMaxHeight().background(P.Accent))
    }
}

/** Under the text on a phone: up to four actions across, and More for the rest. */
@Composable
private fun PhoneActions(main: List<Pair<String, () -> Unit>>, more: List<Pair<String, () -> Unit>>) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        main.take(3).forEachIndexed { i, (label, go) ->
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(SlothShapes.Field).clickable(role = Role.Button, onClick = go), contentAlignment = Alignment.Center) {
                Text(label, color = if (i == 1) P.Text else P.Accent, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
        val rest = main.drop(3) + more
        if (rest.isNotEmpty()) {
            Box(Modifier.weight(1f)) {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Field).clickable(role = Role.Button) { menuOpen = true },
                    contentAlignment = Alignment.Center
                ) { Text("More", color = P.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.background(P.Elevated)) {
                    rest.forEach { (label, go) ->
                        DropdownMenuItem(text = { Text(label, color = P.Text) }, onClick = { menuOpen = false; go() })
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier) {
    Box(modifier.clip(SlothShapes.Field).background(P.Elevated).padding(horizontal = 12.dp, vertical = 10.dp)) {
        if (value.isEmpty()) Text(hint, color = P.Faint, fontSize = 15.sp)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(fontFamily = SlothFonts.Sans, color = P.Text, fontSize = 15.sp),
            cursorBrush = SolidColor(P.Accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = SlothShapes.Card
    Text(
        label,
        color = if (selected) P.Accent else P.Muted,
        fontSize = 13.sp,
        modifier = Modifier
            .clip(shape)
            .background(if (selected) P.AccentSoft else P.Canvas)
            .border(1.dp, if (selected) P.Accent else P.Control, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

/** An Express story's two ways on: its page (through the Lobster), or the Later shelf. */
@Composable
private fun ExpressActions(doc: ReaderDoc, onShelf: Boolean, onOpenPage: ((String) -> Unit)?, onSave: () -> Unit) {
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onOpenPage != null && doc.url.isNotBlank()) Action("Open the page") { onOpenPage(doc.url) }
        if (onShelf) Text("On your Later shelf", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
        else Action("Save for later", onClick = onSave)
    }
}

/** A story's lead picture, kept beside its paper, decoded off the main thread at the width it's shown. */
@Composable
private fun StoryPicture(viewModel: ReaderViewModel, name: String) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        val px = with(LocalDensity.current) { maxWidth.toPx() }.toInt().coerceIn(200, 1_440)
        val bmp by produceState<android.graphics.Bitmap?>(null, name, px) {
            value = withContext(Dispatchers.IO) { runCatching { viewModel.pictures.load(name, px) }.getOrNull() }
        }
        bmp?.let { b ->
            Image(
                b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().clip(SlothShapes.Field)
            )
        }
    }
}

@Composable
private fun Action(label: String, muted: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        color = if (muted) P.Muted else P.Accent,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(SlothShapes.Row)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    )
}

/** A thin bar: how far through an article you are. */
@Composable
private fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).clip(SlothShapes.Tag).background(P.Border)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0.02f, 1f)).height(3.dp).background(P.Accent))
    }
}

@Composable
private fun Empty(text: String?) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        if (text == null) CircularProgressIndicator(Modifier.size(24.dp), color = P.Accent, strokeWidth = 2.dp)
        else Text(text, color = P.Muted, fontSize = 15.sp)
    }
}

private fun copy(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

/** Share intents carry text in a Binder transaction, which fails past about 1 MB. */
private const val MAX_SHARE_CHARS = 200_000
