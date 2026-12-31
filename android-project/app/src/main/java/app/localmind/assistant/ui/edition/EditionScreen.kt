package app.localmind.assistant.ui.edition

import androidx.compose.runtime.mutableLongStateOf
import app.localmind.assistant.ui.common.WhileShown
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.TraderGold
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.common.windowRoom
import app.localmind.assistant.ui.reader.Reading
import app.localmind.assistant.ui.reader.ReaderDoc
import app.localmind.assistant.ui.reader.ReaderSource
import app.localmind.assistant.ui.reader.ReaderViewModel
import app.localmind.assistant.data.lobster.LobsterHandOff
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.VerticalDivider
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.border
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.Briefs
import app.localmind.assistant.domain.edition.Roundups
import app.localmind.assistant.domain.edition.Breaking
import app.localmind.assistant.domain.edition.Timing
import app.localmind.assistant.domain.edition.Ticker
import app.localmind.assistant.domain.edition.Spectrum
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.edition.EditionEntry
import app.localmind.assistant.domain.edition.CornerLanguage
import app.localmind.assistant.domain.edition.EdCorner
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.StoryRules
import app.localmind.assistant.domain.edition.MarketTile
import app.localmind.assistant.domain.edition.SavedEdition
import app.localmind.assistant.domain.persona.Persona
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.home.WIDE
import app.localmind.assistant.ui.reader.ReadAloud
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.FilledButton
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.trading.QuietButton
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class EditionPage { PAPER, ARCHIVE, SETTINGS }

/**
 * The Sloth Express: the edition the Lobster brought, laid out like a paper (two pages side by
 * side on a wide screen), with its markets strip, the desk, the language corners, the archive and
 * the settings that are sent to the Lobster.
 */
@Composable
fun EditionScreen(
    viewModel: EditionViewModel,
    /** The Express's own reader (not the Reader screen's): a story read clean. */
    reader: ReaderViewModel,
    onBack: () -> Unit,
    onPlace: (app.localmind.assistant.domain.atlas.PlaceHit) -> Unit = {},
    /** A new idea on SlothDesk from a story (1.49). */
    onNewIdea: ((app.localmind.assistant.domain.edition.EdStory) -> Unit)? = null,
    /** (1.99) A story's place on Wikipedia. */
    onWikipedia: ((String) -> Unit)? = null
) {
    val shown by viewModel.shown.collectAsStateWithLifecycle()
    val latest by viewModel.latest.collectAsStateWithLifecycle()
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    val lobsterNote by viewModel.lobsterNote.collectAsStateWithLifecycle()
    // The minute, so a late edition is noticed without opening the page again.
    var minute by remember { mutableLongStateOf(System.currentTimeMillis()) }
    WhileShown {
        while (true) {
            minute = System.currentTimeMillis()
            kotlinx.coroutines.delay(60_000 - minute % 60_000)
        }
    }
    val setup by viewModel.setup.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val tiles by viewModel.tiles.collectAsStateWithLifecycle()
    val story by viewModel.story.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val personas by viewModel.personas.collectAsStateWithLifecycle()
    val shelved by viewModel.shelved.collectAsStateWithLifecycle()
    val openAsk by viewModel.openAsk.collectAsStateWithLifecycle()
    val readerDoc by reader.doc.collectAsStateWithLifecycle()
    val readerMessage by reader.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var page by rememberSaveable { mutableStateOf(EditionPage.PAPER) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    LaunchedEffect(readerMessage) {
        readerMessage?.let {
            snackbar.showSnackbar(it)
            reader.clearMessage()
        }
    }
    LaunchedEffect(Unit) { viewModel.start() }

    val context = LocalContext.current

    // Reading a story: its page through the Lobster (SlothLlama never goes online), or its clean
    // text here. If the Lobster can't open it, the clean text is the way in when there is one.
    // (2.10) A passage to find and mark in the article opened: (its reader reference, the words).
    var findAt by remember { mutableStateOf<Pair<String, String>?>(null) }
    fun readCleanAt(st: EdStory, find: String) {
        val ref = viewModel.cleanRef(st)
        if (ref == null) {
            viewModel.say(st.pageOnly.ifBlank { "This one can only be read on its page" }.replaceFirstChar { it.uppercase() })
            return
        }
        viewModel.setRead(st, true)
        page = EditionPage.PAPER
        findAt = if (find.isNotBlank()) ref to find else null
        reader.open(ReaderSource.EXPRESS, ref)
    }
    fun readClean(st: EdStory) = readCleanAt(st, "")
    fun openPage(st: EdStory) {
        viewModel.setRead(st, true)
        val problem = LobsterHandOff.open(context, st.url, Editions.hasClean(st)) ?: return
        if (viewModel.cleanRef(st) != null) {
            readClean(st)
            viewModel.say("$problem. Here's its clean text.")
        } else {
            viewModel.say(problem)
        }
    }
    val askSheet = app.localmind.assistant.ui.ask.LocalAsk.current
    val actions = StoryActions(
        tap = { st -> if (Editions.tapsClean(setup, st)) readClean(st) else openPage(st) },
        openPage = ::openPage,
        readClean = ::readClean,
        later = viewModel::keepForLater,
        // (2.1) Answered beside the paper, with whoever you pick.
        ask = { st ->
            askSheet.open(
                app.localmind.assistant.ui.ask.AskSubject(
                    place = "express", about = "the story", hint = "Ask about the story…",
                    quick = listOf(app.localmind.assistant.ui.ask.QuickAsk("What's behind it", "What's it saying, and what's worth knowing behind it?")),
                    here = app.localmind.assistant.ui.ask.AskText("express:${Editions.storyKey(st)}", st.title) { viewModel.storyText(st) }
                )
            )
        },
        setRead = { st, r -> viewModel.setRead(st, r) },
        setTap = { st, clean -> viewModel.setTap(st, clean) },
        place = { st -> viewModel.places.value[Editions.storyKey(st)]?.let { onPlace(it) } },
        newIdea = onNewIdea,
        wikipedia = onWikipedia,
        readAt = ::readCleanAt,
        saveStory = viewModel::keepStoryForLater
    )

    // "Read it clean in SlothLlama" from the Lobster's Chrome tab; a story's "Read" on the Atlas,
    // which opens it as a tap here would.
    LaunchedEffect(openAsk) {
        val ask = openAsk ?: return@LaunchedEffect
        val url = ask.url
        viewModel.openAnswered()
        val st = if (ask.asTap) viewModel.storyFor(url) else null
        if (st != null && !Editions.tapsClean(setup, st)) {
            openPage(st)
            return@LaunchedEffect
        }
        val ref = viewModel.cleanRefFor(url)
        if (ref != null) {
            st?.let { viewModel.setRead(it, true) }
            page = EditionPage.PAPER
            reader.open(ReaderSource.EXPRESS, ref)
        } else {
            viewModel.say("That story isn't in a paper here any more")
        }
    }

    // The listen version: Android's own voices, offline, each corner in its language.
    var playing by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    // (2.9) Summaries are written while the Express is open, charging or not. (2.95.12) Open and in
    // sight: behind another app the model kept writing them, on the battery.
    WhileShown {
        viewModel.shown(true)
        try {
            kotlinx.coroutines.awaitCancellation()
        } finally {
            viewModel.shown(false)
        }
    }
    val voice = remember { arrayOfNulls<ReadAloud>(1) }
    DisposableEffect(Unit) {
        onDispose {
            voice[0]?.shutdown()
        }
    }
    val listen: () -> Unit = {
        val e = shown?.edition
        if (e != null) {
            val aloud = voice[0] ?: ReadAloud(context, onBlock = {}, onEnd = { playing = false; paused = false }).also { voice[0] = it }
            if (playing) {
                aloud.pause()
                playing = false
                paused = true
            } else if (paused) {
                aloud.resume()
                playing = true
                paused = false
            } else {
                val blocks = Editions.listen(e)
                aloud.play(
                    blocks.map { it.first }, 0,
                    blocks.map { (_, lang) -> CornerLanguage.of(lang)?.let { Locale.forLanguageTag(it.locale) } }
                )
                playing = true
            }
        }
    }

    story?.let { view ->
        CornerStoryScreen(view, viewModel, onBack = viewModel::closeStory)
        return
    }

    val clean = readerDoc?.takeIf { it.source == ReaderSource.EXPRESS && page == EditionPage.PAPER }
    when (page) {
        EditionPage.ARCHIVE -> BackHandler { page = EditionPage.PAPER }
        EditionPage.SETTINGS -> BackHandler { page = EditionPage.PAPER }
        EditionPage.PAPER -> BackHandler(enabled = clean != null) { reader.close() }
    }
    val cleanView: @Composable (ReaderDoc, Boolean) -> Unit = { doc, topOfScreen ->
        // (2.10) Opened at a passage: the find bar starts with it, marked; a new passage starts afresh.
        val find = findAt?.takeIf { it.first == doc.ref }?.second.orEmpty()
        androidx.compose.runtime.key(doc.key, find) {
            Reading(
                reader, doc, onBack = reader::close,
                onCatchToLibrary = {}, onCatchToNotes = {}, onCatchDismiss = {},
                onPlace = onPlace,
                onOpenPage = { url ->
                    val st = shown?.edition?.let { Editions.findNews(it, url) }
                    if (st != null) openPage(st) else LobsterHandOff.open(context, url, true)?.let(viewModel::say)
                },
                topOfScreen = topOfScreen,
                initialFind = find
            )
        }
    }
    // (2.7) The story whose own page is open, by key: kept here so it's still open when you come
    // back from reading one of its articles (upright, the article has the whole screen).
    var storyOpen by androidx.compose.runtime.saveable.rememberSaveable(shown?.edition?.id) { mutableStateOf<String?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize().background(P.Canvas)) {
        // Sideways on a wide screen the clean story sits beside the paper; upright it has the screen.
        // (Worked out here: the Row below hides this scope's maxWidth.)
        val beside = room().wide && maxWidth > maxHeight
        // A phone keeps one action in its top bar and the rest under ⋮ (1.53).
        val phone = maxWidth < PHONE_WIDTH
        // A very large screen sideways (1.54): the contents as a rail, the paper and the story side by side.
        val ultra = maxWidth >= ULTRA_WIDTH && maxWidth > maxHeight
        if (clean != null && !beside) {
            cleanView(clean, true)
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            return@BoxWithConstraints
        }
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(if (ultra && clean != null) 1.25f else 1f).fillMaxHeight()) {
                when (page) {
                    EditionPage.PAPER -> {
                        val e = shown
                        val older = e != null && latest != null && e.edition.id != latest?.edition?.id
                        SlothTopBar(
                            // The paper keeps its name here; Home calls it News (1.44).
                            title = "The Sloth Express",
                            subtitle = e?.let { Editions.label(it.edition.name) + " · " + received(it, older) } ?: "From the Lobster",
                            onBack = if (older) viewModel::showLatest else onBack,
                            actions = {
                                if (e != null) {
                                    IconButton(onClick = listen) {
                                        Icon(
                                            if (playing) Icons.Outlined.Pause else Icons.Outlined.Headphones,
                                            contentDescription = if (playing) "Pause" else "Listen to the edition", tint = P.Text
                                        )
                                    }
                                }
                                if (phone) {
                                    var menuOpen by remember { mutableStateOf(false) }
                                    Box {
                                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = P.Text) }
                                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.background(P.Elevated)) {
                                            DropdownMenuItem(
                                                text = { Text("Past editions", color = P.Text) },
                                                leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null, tint = P.Muted) },
                                                onClick = { menuOpen = false; page = EditionPage.ARCHIVE }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Edition settings", color = P.Text) },
                                                leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null, tint = P.Muted) },
                                                onClick = { menuOpen = false; page = EditionPage.SETTINGS }
                                            )
                                        }
                                    }
                                } else {
                                    IconButton(onClick = { page = EditionPage.ARCHIVE }) { Icon(Icons.Outlined.Archive, contentDescription = "Past editions", tint = P.Text) }
                                    IconButton(onClick = { page = EditionPage.SETTINGS }) { Icon(Icons.Outlined.Settings, contentDescription = "Edition settings", tint = P.Text) }
                                }
                            }
                        )
                        val late = if (older || !ready) null else Editions.late(
                            setup, Instant.ofEpochMilli(minute).atZone(ZoneId.systemDefault()), latest?.edition?.made ?: 0L
                        )
                        when {
                            // (1.54.2) Still reading the papers: not "no edition yet".
                            e == null && !ready -> Opening()
                            e == null -> NoEdition(setup, late, lobsterNote, onSend = { viewModel.send(now = true) }, onSettings = { page = EditionPage.SETTINGS })
                            else -> {
                                if (late != null) LateLine(late, if (viewModel.quiet(setup)) null else lobsterNote, viewModel.pressName(setup), onMake = { viewModel.send(now = true) })
                                Paper(
                                    e, tiles, setup, personas, viewModel, actions, shelved, onSettings = { page = EditionPage.SETTINGS }, onPlace = onPlace, rail = ultra,
                                    storyOpen = storyOpen, onStoryOpen = { storyOpen = it },
                                    reading = clean?.ref?.substringAfter('|', "")?.ifBlank { null }
                                )
                            }
                        }
                    }
                    EditionPage.ARCHIVE -> {
                        SlothTopBar(title = "Past editions", subtitle = "Kept 30 days", onBack = { page = EditionPage.PAPER })
                        Archive(entries, shown?.edition?.id, onOpen = { viewModel.openEdition(it); page = EditionPage.PAPER }, onDelete = viewModel::delete)
                    }
                    EditionPage.SETTINGS -> {
                        SlothTopBar(title = "Edition settings", subtitle = "Sent to the SlothLobster through the mailbox, sealed", onBack = { page = EditionPage.PAPER })
                        EditionSettings(setup, personas, viewModel)
                    }
                }
            }
            if (clean != null) {
                VerticalDivider(color = P.Border)
                Box(Modifier.weight(if (ultra) 1f else 1.1f).fillMaxHeight()) { cleanView(clean, false) }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

private fun received(s: SavedEdition, older: Boolean): String {
    val at = Instant.ofEpochMilli(s.edition.made).atZone(ZoneId.systemDefault())
    val time = at.format(DateTimeFormatter.ofPattern(if (older) "EEE d MMM · HH:mm" else "HH:mm", Locale.getDefault()))
    // (1.96) A paper another of your devices printed says which.
    val from = if (s.from.isNotBlank()) "from ${s.from}" else "from the Lobster"
    return if (older) "past · $time" else "$from · $time"
}

/** (1.54.2) The papers are being read from storage: the masthead, and a word that it's opening. */
@Composable
private fun Opening() {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Masthead("YOUR MORNING PAPER, MADE BY THE LOBSTER", compact = false)
        Text("Opening the paper…", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 24.dp))
    }
}

/**
 * (1.54.2) Today's edition is half an hour past its time: one quiet line over the paper, with
 * what the Lobster says about it when it has said, and the way to make one now.
 */
@Composable
private fun LateLine(time: app.localmind.assistant.domain.edition.EditionTime, note: String?, press: String?, onMake: () -> Unit) {
    // (1.96) When another device prints the paper, it's that device's paper that's late, and this one can make one.
    val elsewhere = press != null && press != "this device"
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            note ?: if (elsewhere) "The ${Editions.label(time.name).lowercase()} from $press hasn't come yet." else lateWords(time),
            color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f)
        )
        QuietButton(if (elsewhere) "Make one here" else "Make one now", onClick = onMake)
    }
}

private fun lateWords(t: app.localmind.assistant.domain.edition.EditionTime): String =
    Editions.label(t.name) + " (" + "%02d:%02d".format(t.h, t.m) + ") hasn't come yet. Is the Lobster awake?"

@Composable
private fun NoEdition(
    setup: EditionSetup,
    late: app.localmind.assistant.domain.edition.EditionTime?,
    lobsterNote: String?,
    onSend: () -> Unit,
    onSettings: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Masthead("YOUR MORNING PAPER, MADE BY THE LOBSTER", compact = false)
        Column(Modifier.widthIn(max = 560.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                when {
                    setup.sentAt == 0L -> "No edition yet. The Lobster makes one at the times you choose, from the sections and language corners in the settings."
                    late != null -> lobsterNote ?: lateWords(late)
                    else -> "The Lobster has your settings; the first edition comes at ${setup.plan.times.firstOrNull()?.let { "%02d:%02d".format(it.h, it.m) } ?: "the next time"}."
                },
                color = P.Muted, fontSize = 15.sp, lineHeight = 22.sp
            )
            Text("It needs SlothLobster 1.8 or newer. SlothLlama itself never goes online.", color = P.Faint, fontSize = 13.sp)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledButton("Send settings and make one now", onClick = onSend)
                QuietButton("Edition settings", muted = true, onClick = onSettings)
            }
        }
    }
}

/** (2.12) A breaking story's page is opened by its key with this in front. */
private const val BREAKING_PREFIX = "breaking:"

/** The round-up words, as a key for what's remembered (so changing them recounts the summaries). */
private fun roundupWordsAll(setup: EditionSetup): Int = setup.roundupAdded.hashCode() * 31 + setup.roundupOff.hashCode()

/** A part of the paper the contents bar can jump to, with what's unread in it. */
private data class PaperPart(val key: String, val label: String, val unread: Int)

/**
 * (2.15) One row of the lazy paper: its [key] (kept while the paper updates, so a row isn't rebuilt
 * when another changes), its [type] (rows of a type are reused as you scroll) and the [part] of the
 * paper it starts, for the contents.
 */
private class PaperEntry(val key: String, val type: String, val part: String? = null, val content: @Composable () -> Unit)

/** (2.15) What a story's row shows beyond the story itself, worked out once. */
private class RowFacts(
    val coverage: String?,
    val roundup: Boolean,
    val spread: app.localmind.assistant.domain.edition.Spread?,
    val tapsClean: Boolean,
    val mentions: List<String>
)

/**
 * The paper: the masthead and the markets, then the top stories and the sections, the desk and
 * the language corners. A contents bar stays under the top bar: each part with what's unread in
 * it, the part you're in picked, a tap to jump there. Wide: news on the left, the desk and the
 * corners on the right.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun Paper(
    s: SavedEdition,
    tiles: List<MarketTile>,
    setup: EditionSetup,
    personas: List<Persona>,
    vm: EditionViewModel,
    actions: StoryActions,
    shelved: Set<String>,
    onSettings: () -> Unit,
    onPlace: (app.localmind.assistant.domain.atlas.PlaceHit) -> Unit,
    /** A very large screen lying sideways (1.54): the contents as a rail down the left. */
    rail: Boolean = false,
    /** (2.7) The story whose own page is open, by key (kept by the screen, see there). */
    storyOpen: String? = null,
    onStoryOpen: (String?) -> Unit = {},
    /** (2.10) The story open in the reader beside the paper, by key. */
    reading: String? = null
) {
    val places by vm.places.collectAsStateWithLifecycle()
    // The long-press menu: a popover beside the row on a wide screen lying on its side, else a sheet.
    val config = LocalConfiguration.current
    val sideMenu = windowRoom().wide && config.screenWidthDp > config.screenHeightDp
    var menuKey by remember(s.edition.id) { mutableStateOf<String?>(null) }
    // (2.8) The paper with its stories joined across languages, when the meaning model has done so.
    val e = remember(s.edition.id, s.joins) { s.shown }
    val now = remember(e.id) { System.currentTimeMillis() }
    val read = remember(s.read) { s.read.toSet() }
    val line = remember(e) { Editions.masthead(e, ZoneId.systemDefault(), Editions.listenMinutes(e)) }
    val shortLine = remember(e) { Editions.masthead(e, ZoneId.systemDefault(), 0, short = true) }
    // (2.15) The paper is a lazy list: only the rows on screen are built, each kept by its own key,
    // so a long paper scrolls as lightly as a short one. Where you were is kept for each paper.
    val list = rememberSaveable(e.id, saver = LazyListState.Saver) { LazyListState() }
    // Sideways, the desk and the corners are a page of their own beside the news, scrolled on its own.
    val side = rememberScrollState()
    val scope = rememberCoroutineScope()
    // Where the desk and the corners start on that page, measured as it's laid out.
    val marks = remember(e.id) { mutableStateMapOf<String, Float>() }
    var content by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun anchor(key: String): Modifier = Modifier.onGloballyPositioned { c ->
        val root = content
        if (root != null && root.isAttached && c.isAttached) {
            val y = root.localPositionOf(c, Offset.Zero).y
            if (marks[key] != y) marks[key] = y
        }
    }
    fun unread(stories: List<EdStory>) = stories.count { Editions.storyKey(it) !in read }
    // (1.97) Your rules as they are now: a story a rule made since the paper was printed folds away.
    // (2.11) With the round-up words when round-ups are left out, so a paper from an older Lobster
    // folds them away too.
    val plan = remember(setup) { Roundups.planWith(setup) }
    // Kept, a round-up is marked (by the words, whatever the choice).
    val roundupWords = remember(setup) { if (setup.roundups == Roundups.KEEP) Roundups.words(setup) else emptyList() }
    val byName = remember(plan) { plan.sections.associateBy { it.name } }
    val view = remember(e.id, plan, s.joins) { foldAway(e, plan) }
    val top = view.top
    // (1.95) A section that found nothing still shows, when it can say why.
    val sections = view.sections.filter { it.stories.isNotEmpty() || it.left.isNotEmpty() || (it.wanted > 0 && it.looked == 0) || (view.folded[it.name] ?: 0) > 0 }
    fun laterOnly(name: String) = byName[name]?.to == StoryRules.TO_LATER
    // The section each story came in, for its menu ("Not for Markets…").
    val sectionOf = remember(e.id, s.joins) { e.sections.flatMap { sec -> sec.stories.map { Editions.storyKey(it) to sec.name } }.toMap() }
    var notFor by remember(e.id) { mutableStateOf<Pair<String, String?>?>(null) }
    val hasCorners = e.corners.any { it.stories.isNotEmpty() }
    // (2.12) The newest breaking story between papers, until you dismiss it.
    val breakingList by vm.breaking.collectAsStateWithLifecycle()
    val banner = remember(breakingList) { Breaking.banner(breakingList, System.currentTimeMillis()) }
    // (2.12) When it was ready, how long it took, and how far its summaries have got.
    val took by vm.took.collectAsStateWithLifecycle()
    // (2.87) Kept behind the dateline: a tap opens it.
    val details = remember(e, s.briefs, took, setup.summaries, roundupWordsAll(setup)) {
        val targets = Briefs.targets(e, setup.summaries, Roundups.words(setup))
        val written = targets.count { s.brief(Editions.storyKey(it)) != null }
        Timing.details(e, Timing.usualMinutes(took), written, targets.size, s.briefs.maxOfOrNull { it.at } ?: 0, Editions.listenMinutes(e), ZoneId.systemDefault())
    }
    // (2.14) How each story's outlets lean, and which are seen mostly from one side.
    val ratingsFile by vm.fileRatings.collectAsStateWithLifecycle()
    val spreads = remember(e.id, s.joins, setup.outlets, setup.spectrum, ratingsFile) {
        if (!setup.spectrum.on) emptyMap()
        else Editions.news(e).associate { st -> Editions.storyKey(st) to Spectrum.spread(st, setup, ratingsFile, vm.builtInRatings) }
    }
    val oneSidedList = remember(spreads, view) {
        (view.top + view.sections.flatMap { it.stories }).distinctBy { Editions.storyKey(it) }.mapNotNull { st ->
            val sp = spreads[Editions.storyKey(st)] ?: return@mapNotNull null
            Spectrum.oneSided(sp, setup)?.let { Triple(st, it, sp) }
        }
    }
    fun creditFor(sp: app.localmind.assistant.domain.edition.Spread) = Spectrum.credit(sp, ratingsFile.ratings, vm.builtInRatings.ratings)
    // (2.13) The ticker's prices, the symbol whose sheet is open, and your tickers in the news.
    val quotes by vm.quotes.collectAsStateWithLifecycle()
    var symbolOpen by rememberSaveable(e.id) { mutableStateOf<String?>(null) }
    val quoteOf = remember(quotes) { quotes?.quotes.orEmpty().associateBy { it.symbol } }
    val tickerNews = remember(e.id, s.joins, setup.plan.ticker, setup.tickerNames, view) {
        if (setup.plan.ticker.symbols.isEmpty()) emptyList() else Ticker.inNews(view.top + view.sections.flatMap { it.stories }, setup)
    }
    // (2.15) What each row shows beyond its own story (the coverage line and its marks, a round-up's
    // note, the leanings, the symbols it names), worked out once for the rows that are shown and kept
    // until what it depends on changes, rather than again for every story whenever anything moved.
    val factsKept = remember(e.id, s.joins, setup, s.briefs, spreads, roundupWords) { HashMap<String, RowFacts>() }
    fun facts(st: EdStory): RowFacts = factsKept.getOrPut(Editions.storyKey(st)) {
        val k = Editions.storyKey(st)
        val cov = app.localmind.assistant.domain.edition.Coverages.of(st, setup)
        val mark = Briefs.mark(s.brief(k), st, cov, setup.corroboratedAt, e.made)
        val roundup = Roundups.find(st.title, roundupWords) != null
        val spread = spreads[k]
        val oneSide = spread?.let { Spectrum.oneSided(it, setup) }?.let(Spectrum::oneSidedMark)
        RowFacts(
            coverage = if (st.articles.isEmpty() || roundup) null else cov.line.ifBlank { null }?.let { l -> listOfNotNull(l, mark, oneSide).joinToString(" \u00b7 ") },
            roundup = roundup,
            spread = spread,
            tapsClean = Editions.tapsClean(setup, st),
            mentions = if (!setup.tickerChips || setup.plan.ticker.symbols.isEmpty()) emptyList() else Ticker.mentions(st, setup)
        )
    }
    fun chipsFor(f: RowFacts): List<app.localmind.assistant.domain.edition.TickerChip> =
        f.mentions.map { sym -> quoteOf[sym]?.let(Ticker::chip) ?: app.localmind.assistant.domain.edition.TickerChip(sym, Ticker.label(sym), "", null) }
    val symbolSheet: @Composable (String) -> Unit = { sym ->
        SymbolSheet(
            sym, quoteOf[sym], remember(sym, quotes) { vm.month(sym) },
            tickerNews.filter { it.first == sym }.map { it.second }, Ticker.names(setup, sym),
            onStory = { st -> symbolOpen = null; actions.tap(st) },
            onFollow = { vm.followSymbol(sym) },
            onNamesChange = { names -> vm.setTickerNames(sym, names) },
            onRemove = { vm.removeSymbol(sym); symbolOpen = null }
        )
    }
    val parts = buildList {
        if (banner != null) add(PaperPart("flash", "Breaking", 0))
        if (top.isNotEmpty()) add(PaperPart("top", "Top stories", unread(top)))
        if (setup.tickerPart && tickerNews.isNotEmpty()) add(PaperPart("tickers", "Tickers", 0))
        if (setup.spectrum.on && setup.spectrum.part && oneSidedList.isNotEmpty()) add(PaperPart("sides", "One side", 0))
        sections.forEach { add(PaperPart("s:" + it.name, it.name, if (laterOnly(it.name)) 0 else unread(it.stories))) }
        add(PaperPart("desk", "The desk", 0))
        if (hasCorners) add(PaperPart("corners", "Corners", 0))
    }
    // (1.97) The Later-only sections whose stories you've asked to see in the paper too.
    var laterShown by rememberSaveable(e.id) { mutableStateOf(emptyList<String>()) }

    /** A run of stories under its head: the head (unread count, "Mark read"), then a row each. */
    fun MutableList<PaperEntry>.block(key: String, name: String, stories: List<EdStory>, lead: Boolean) {
        val left = unread(stories)
        add(PaperEntry("head:$key", "head", key) {
            SectionHead(name) {
                if (left == 0) {
                    Text("All read", color = P.Faint, fontSize = 13.sp)
                } else {
                    Text("$left unread", color = P.Faint, fontSize = 13.sp)
                    Text(
                        "Mark read", color = P.Accent, fontSize = 13.sp,
                        modifier = Modifier.padding(start = 4.dp).clip(SlothShapes.Row)
                            .clickable(role = Role.Button, onClickLabel = "Mark $name read") { vm.setReadAll(stories, true) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                    )
                }
            }
        })
        val seen = HashSet<String>()
        stories.forEachIndexed { i, st ->
            val k = Editions.storyKey(st)
            val rowKey = "story:$key:$k".let { if (seen.add(it)) it else "$it:$i" }
            add(PaperEntry(rowKey, if (lead && i == 0) "lead" else "story") {
                Column {
                    if (i > 0) HorizontalDivider(color = P.Border)
                    val f = facts(st)
                    val at = places[k]
                    StoryRow(
                        st, big = lead && i == 0, read = k in read, now = now,
                        onOpen = { actions.tap(st) }, onMenu = { menuKey = k }, onLater = { actions.later(st) },
                        shelved = st.url in shelved, tapsClean = f.tapsClean,
                        place = at?.named, onPlace = { at?.let { onPlace(it) } },
                        popoverOpen = sideMenu && menuKey == k,
                        onPopoverDismiss = { menuKey = null },
                        // (2.7) A story told by other outlets too opens its own page from its coverage line.
                        coverage = f.coverage, onCoverage = { onStoryOpen(k) },
                        // (2.11) A round-up kept is marked, and has no coverage of its own to open.
                        note = if (f.roundup) "Round-up of several stories" else null,
                        tickers = chipsFor(f), onTicker = { symbolOpen = it },
                        spectrum = f.spread
                    ) {
                        StoryMenu(
                            st, k in read, st.url in shelved, setup, at?.named, now, actions, onDismiss = { menuKey = null },
                            section = sectionOf[k], onFollow = { vm.follow(st, sectionOf[k]) }, onNotFor = { notFor = k to sectionOf[k] }
                        )
                    }
                }
            })
        }
    }

    // (2.12) A breaking story's own page: its outlets, to read or save.
    storyOpen?.takeIf { it.startsWith(BREAKING_PREFIX) }?.let { k ->
        breakingList.firstOrNull { Editions.storyKey(it.out.story) == k.removePrefix(BREAKING_PREFIX) }?.out?.story
    }?.let { st ->
        StoryPage(
            st, kicker = "Breaking", setup = setup, shelved = shelved, now = now, actions = actions, onClose = { onStoryOpen(null) },
            reading = reading, storySaved = st.url.isNotBlank() && Briefs.storyLink(st) in shelved
        )
        return
    }
    storyOpen?.let { k -> Editions.news(e).firstOrNull { Editions.storyKey(it) == k } }?.let { st ->
        val k = Editions.storyKey(st)
        val writing by vm.writerState.collectAsStateWithLifecycle()
        StoryPage(
            st, kicker = if (top.any { Editions.storyKey(it) == k }) "Top story" else sectionOf[k],
            setup = setup, shelved = shelved, now = now, actions = actions, onClose = { onStoryOpen(null) },
            brief = s.brief(k), made = e.made, writing = writing,
            reading = reading, storySaved = st.url.isNotBlank() && Briefs.storyLink(st) in shelved,
            spread = spreads[k], oneSided = spreads[k]?.let { Spectrum.oneSided(it, setup) }, credit = spreads[k]?.let(::creditFor).orEmpty()
        )
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = (if (rail) maxWidth - RAIL_WIDTH else maxWidth) >= WIDE
        val pad = if (wide) 40.dp else 20.dp
        val deskPersona = setup.desk.firstNotNullOfOrNull { id -> personas.firstOrNull { it.id == id } }
        // A tap on a part in the contents goes there: a row in the list, or a place on the page beside.
        val shownRows = remember { ArrayList<PaperEntry>() }
        fun jumpTo(key: String) {
            val i = shownRows.indexOfFirst { it.part == key }
            if (i >= 0) scope.launch { list.animateScrollToItem(i) }
            else marks[key]?.let { y -> scope.launch { side.animateScrollTo(y.toInt()) } }
        }
        // The paper's rows, top to bottom. Sideways, the desk and the corners are on the page beside.
        val entries = buildList<PaperEntry> {
            banner?.let { b ->
                add(PaperEntry("flash", "flash", "flash") {
                    val st = b.out.story
                    BreakingBanner(
                        b,
                        onRead = if (Editions.hasClean(st)) ({ actions.readClean(st) }) else null,
                        onCoverage = { onStoryOpen(BREAKING_PREFIX + Editions.storyKey(st)) },
                        onDismiss = { vm.dismissBreaking(b.out.id) }
                    )
                })
            }
            add(PaperEntry("masthead", "masthead") {
                Masthead(if (wide) line else shortLine, compact = !wide, details = details)
            })
            // (2.13) The moving ticker, when it has symbols.
            if (setup.plan.ticker.symbols.isNotEmpty()) add(PaperEntry("ticker", "ticker") { TickerBand(quotes, setup) { symbolOpen = it } })
            // (2.8) While this paper's stories are being joined across languages.
            add(PaperEntry("grouping", "grouping") {
                val grouping by vm.groupingState.collectAsStateWithLifecycle()
                (grouping as? app.localmind.assistant.data.edition.GroupingState.Working)?.takeIf { it.paperId == e.id }?.let { w ->
                    Text(
                        "Joining the same stories across languages\u2026 ${w.done} of ${w.total}",
                        color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp)
                    )
                }
            })
            // (2.6) A strip you've emptied in the settings isn't shown.
            add(PaperEntry("strip", "strip") {
                Column {
                    Spacer(Modifier.height(10.dp))
                    if (setup.strip.isNotEmpty()) MarketStrip(tiles)
                }
            })
            if (!wide) {
                // Upright, the desk sits after the news: a line near the top says it's there (1.53).
                if (deskPersona != null) add(PaperEntry("deskjump", "deskjump") {
                    DeskJump(deskPersona, has = s.desk.any { it.personaId == deskPersona.id }, modifier = Modifier.padding(top = 8.dp)) { jumpTo("desk") }
                })
                add(PaperEntry("reading", "reading") { app.localmind.assistant.ui.reading.FromYourReading(Modifier.padding(top = 10.dp)) })
            }
            if (top.isNotEmpty()) block("top", "Top stories", top, true)
            if (setup.tickerPart) add(PaperEntry("tickers", "tickers", "tickers") { TickersInNews(tickerNews, onStory = { actions.tap(it) }) })
            if (setup.spectrum.on && setup.spectrum.part) add(PaperEntry("sides", "sides", "sides") {
                OneSidedPart(oneSidedList, onStory = { onStoryOpen(Editions.storyKey(it)) })
            })
            sections.forEach { sec ->
                val key = "s:" + sec.name
                if (laterOnly(sec.name)) {
                    // (1.97) Its stories went to Later: one line here, the stories a tap away.
                    val showing = sec.name in laterShown
                    if (showing) block(key, sec.name, sec.stories, false)
                    else add(PaperEntry("head:$key", "head", key) { SectionHead(sec.name) { Text("Later only", color = P.Faint, style = SlothType.Small) } })
                    if (sec.stories.isNotEmpty()) add(PaperEntry("later:$key", "laterline") {
                        LaterOnlyLine(sec, shelved, showing) { laterShown = if (showing) laterShown - sec.name else laterShown + sec.name }
                    })
                } else {
                    block(key, sec.name, sec.stories, false)
                }
                add(PaperEntry("foot:$key", "foot") { SectionFoot(sec, view.folded[sec.name] ?: 0, onLookBack = { vm.lookBack(sec.name) }) })
            }
            if (e.notes.isNotEmpty()) add(PaperEntry("notes", "notes") { Notes(e.notes) })
            if (!wide) {
                add(PaperEntry("desk", "desk", "desk") { Desk(s, setup, personas, vm, onSettings) })
                add(PaperEntry("corners", "corners", "corners") { Corners(e.corners, vm, now, places, onPlace) })
            }
        }
        // Where each part starts in the list, and the part you're in: the last whose head is at the top or above.
        val starts by rememberUpdatedState(entries.mapIndexedNotNull { i, en -> en.part?.let { it to i } })
        val current by remember(e.id, wide) {
            derivedStateOf {
                val i = list.firstVisibleItemIndex
                starts.lastOrNull { it.second <= i }?.first ?: starts.firstOrNull()?.first
            }
        }
        shownRows.clear()
        shownRows.addAll(entries)
        val rows: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            items(entries, key = { it.key }, contentType = { it.type }) { it.content() }
        }
        Row(Modifier.fillMaxSize()) {
        if (rail) {
            PartsRail(parts, current) { jumpTo(it) }
            VerticalDivider(color = P.Border)
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            // Contents: always in view, so a long paper never feels like one endless list.
            if (!rail) Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = pad, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                parts.forEach { part ->
                    Pill(
                        if (part.unread > 0) "${part.label} \u00b7 ${part.unread}" else part.label,
                        selected = part.key == current, quiet = true, small = true
                    ) { jumpTo(part.key) }
                }
            }
            if (!rail) HorizontalDivider(color = P.Border)
            if (wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = pad)) {
                    LazyColumn(
                        Modifier.weight(1.4f).fillMaxHeight(), state = list,
                        contentPadding = PaddingValues(top = 12.dp, bottom = 48.dp), content = rows
                    )
                    Box(Modifier.padding(horizontal = 28.dp, vertical = 24.dp).width(1.dp).fillMaxHeight().background(P.Card))
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(side).onGloballyPositioned { content = it }
                            .padding(top = 12.dp, bottom = 48.dp)
                    ) {
                        app.localmind.assistant.ui.reading.FromYourReading(Modifier.padding(top = 18.dp))
                        Desk(s, setup, personas, vm, onSettings, anchor("desk"))
                        Corners(e.corners, vm, now, places, onPlace, anchor("corners"))
                    }
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(), state = list,
                    contentPadding = PaddingValues(start = pad, end = pad, top = 12.dp, bottom = 48.dp), content = rows
                )
            }
        }
        }
        // (2.13) A symbol's sheet: sideways, beside the paper.
        if (sideMenu) symbolOpen?.let { sym ->
            Column(
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(380.dp).background(P.Card)
                    .border(1.dp, P.Border).verticalScroll(rememberScrollState())
            ) {
                BackHandler { symbolOpen = null }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = { symbolOpen = null }) { Icon(Icons.Outlined.Close, contentDescription = "Close", tint = P.Text) }
                }
                symbolSheet(sym)
            }
        }
    }
    // (2.13) Upright, a symbol's sheet comes up from the bottom.
    if (!sideMenu) symbolOpen?.let { sym ->
        ModalBottomSheet(onDismissRequest = { symbolOpen = null }, containerColor = P.Card) {
            Column(Modifier.verticalScroll(rememberScrollState())) { symbolSheet(sym) }
        }
    }
    if (!sideMenu) {
        val key = menuKey
        val st = key?.let { k -> Editions.findByKey(e, k) }
        if (st != null) {
            val k = Editions.storyKey(st)
            StorySheet(
                st, read = k in read, shelved = st.url in shelved, setup = setup,
                place = places[k]?.named, now = now,
                actions = actions, onDismiss = { menuKey = null },
                section = sectionOf[k], onFollow = { vm.follow(st, sectionOf[k]) }, onNotFor = { notFor = k to sectionOf[k] }
            )
        }
    }
    val asked = notFor
    val askedStory = asked?.let { a -> Editions.findByKey(e, a.first) }
    if (asked != null && askedStory != null) {
        val name = asked.second
        val st = askedStory
        val press = vm.pressName(setup)
        NotForSheet(
            st, name, vm.sectionNamed(name),
            pressNote = if (press == null || press == "this device") "your Lobster" else "the $press\u2019s Lobster",
            onDismiss = { notFor = null },
            onLeave = { words, outlet, everywhere -> vm.leaveOut(name, words, outlet, everywhere) }
        )
    }
}

/** (1.97) The paper as your rules have it now: what each section still shows, and how many folded away. */
private class PaperView(val top: List<EdStory>, val sections: List<app.localmind.assistant.domain.edition.EdSection>, val folded: Map<String, Int>)

private fun foldAway(e: app.localmind.assistant.domain.edition.EditionOut, plan: app.localmind.assistant.domain.edition.EditionPlan): PaperView {
    val byName = plan.sections.associateBy { it.name }
    val folded = HashMap<String, Int>()
    val sections = e.sections.map { sec ->
        val keep = sec.stories.filter { StoryRules.leftOut(it, byName[sec.name], plan) == null }
        if (keep.size < sec.stories.size) folded[sec.name] = sec.stories.size - keep.size
        sec.copy(stories = keep)
    }
    return PaperView(e.top.filter { StoryRules.leftOut(it, null, plan) == null }, sections, folded)
}

/**
 * (1.97) A section whose stories go to Later only: how many are on the shelf (and how many stayed in
 * the paper because they couldn't be read), and the stories themselves on asking.
 */
@Composable
private fun LaterOnlyLine(
    sec: app.localmind.assistant.domain.edition.EdSection,
    shelved: Set<String>,
    showing: Boolean,
    onToggle: () -> Unit
) {
    val on = sec.stories.count { it.url in shelved }
    val rest = sec.stories.size - on
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildString {
                append(if (on == 1) "1 story on your Later shelf" else "$on stories on your Later shelf")
                if (rest > 0) append(" \u00b7 $rest on the way or in the paper only")
            },
            color = P.Muted, style = SlothType.Small, modifier = Modifier.weight(1f)
        )
        QuietButton(if (showing) "Hide them" else "Show them", muted = showing, onClick = onToggle)
    }
}

/**
 * (1.95) Under a section: what it did ("4 kept · 9 left out · 1 folded in"), the titles it left out
 * with why (folded until asked for), and when it came up short, how short and the offer to look
 * back a week.
 */
@Composable
private fun SectionFoot(sec: app.localmind.assistant.domain.edition.EdSection, folded: Int, onLookBack: () -> Unit) {
    val tally = app.localmind.assistant.domain.edition.Sections.tally(sec)
    val health = app.localmind.assistant.domain.edition.Sections.health(sec)
    // (1.97) Stories a rule made since the paper came: gone from here, and from the next paper.
    val gone = if (folded > 0) "$folded folded away by your rules" else null
    if (tally == null && health == null && gone == null) return
    var listed by rememberSaveable(sec.name) { mutableStateOf(false) }
    // (2.18) The list of what was left out opens and closes smoothly rather than jumping.
    Column(Modifier.fillMaxWidth().animateContentSize().padding(top = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                listOfNotNull(health?.text, tally, gone).joinToString(" · "),
                color = P.Faint, style = SlothType.Small, modifier = Modifier.weight(1f)
            )
            if (health?.lookBack == true) QuietButton("Look back a week", onClick = onLookBack)
            if (sec.left.isNotEmpty()) QuietButton(if (listed) "Hide" else "Left out", muted = !listed) { listed = !listed }
        }
        if (listed) {
            Text("Titles only, kept with the paper. A wrong call? Change the section's words in the settings.", color = P.Faint, style = SlothType.Small)
            sec.left.forEach { l ->
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(l.title, color = P.Muted, fontFamily = SERIF, style = SlothType.Body)
                    Text(listOf(l.outlet, l.why).filter { it.isNotBlank() }.joinToString(" · "), color = P.Faint, style = SlothType.Small)
                }
            }
        }
    }
}

/** The contents rail on a very large screen. */
private val RAIL_WIDTH = 220.dp

/** At least this wide, and lying sideways, is a very large screen (a Tab S11 Ultra is about 1,390 dp; a Y700 1,280). */
internal val ULTRA_WIDTH = 1360.dp

/** The paper's parts down the left on a very large screen: a tap goes to that part. */
@Composable
private fun PartsRail(parts: List<PaperPart>, current: String?, onJump: (String) -> Unit) {
    Column(
        Modifier.width(RAIL_WIDTH).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        parts.forEach { part ->
            val on = part.key == current
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Round)
                    .background(if (on) P.AccentSoft else Color.Transparent)
                    .clickable(role = Role.Button) { onJump(part.key) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(part.label, color = if (on) P.Text else P.Muted, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (part.unread > 0) Text("${part.unread}", color = P.Faint, fontSize = 13.sp)
            }
        }
    }
}

/** Narrower than this is a phone. */
private val PHONE_WIDTH = 600.dp

/** On a narrow screen: one line near the top that takes you down to the desk. */
@Composable
private fun DeskJump(persona: Persona, has: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Card).background(P.Card)
            .clickable(role = Role.Button, onClickLabel = "Go to the desk", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Badge(persona.badge, 30.dp, if (persona.id == Editions.TRADER_ID) TraderGold else null)
        Text(
            if (has) "The desk · ${persona.name}'s notes on today" else "The desk · what ${persona.name.lowercase()}'s desk would watch today",
            color = P.Text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp)
        )
        Text("›", color = P.Accent, lineHeight = 24.sp, fontSize = 20.sp)
    }
}

@Composable
private fun Notes(notes: List<String>) {
    var shown by remember { mutableStateOf(false) }
    Text(
        if (shown) notes.joinToString("\n") else "${notes.size} thing${if (notes.size == 1) "" else "s"} didn't come through · show",
        color = P.Faint, fontSize = 13.sp, lineHeight = 18.sp,
        modifier = Modifier.padding(top = 16.dp).animateContentSize().clip(SlothShapes.Row).clickable(role = Role.Button) { shown = !shown }.padding(vertical = 6.dp)
    )
}

/** The desk: each desk persona's notes on this edition, or the way to ask for them. */
@Composable
private fun Desk(s: SavedEdition, setup: EditionSetup, personas: List<Persona>, vm: EditionViewModel, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val seated = setup.desk.mapNotNull { id -> personas.firstOrNull { it.id == id } }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val persona = seated.firstOrNull { it.id == chosen } ?: seated.firstOrNull()
    SectionHead("The desk", modifier = modifier) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            seated.forEach { p -> Pill("${p.badge} · ${p.name}", selected = p.id == persona?.id, quiet = true, small = true) { chosen = p.id } }
            Pill("+ Add a desk", selected = false, small = true, onClick = onSettings)
        }
    }
    if (persona == null) {
        Text("No one sits on the desk. Add the Trader, or a persona of your own, in the settings.", color = P.Faint, fontSize = 13.sp)
        return
    }
    val note = s.desk.firstOrNull { it.personaId == persona.id }
    Column(
        Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Badge(persona.badge, 30.dp, if (persona.id == Editions.TRADER_ID) TraderGold else null)
            Text(
                "What ${persona.name.lowercase()}'s desk would watch today", color = P.Text, fontSize = 14.sp,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (note != null) Text("model-written · not advice", color = P.Faint, fontSize = 11.sp)
        }
        if (note != null) {
            Text(note.text, color = P.Text, fontSize = 15.sp, lineHeight = 22.sp)
            Row {
                QuietButton("Ask ${persona.badge} again") { vm.askDesk(persona) }
                QuietButton("Take it off", muted = true) { vm.dropDesk(persona.id) }
            }
        } else {
            val count = Editions.deskStories(s.edition).size
            Text(
                "A card with today's $count headlines and the prices above goes to ${persona.name} in a chat. Keep the reply here with " +
                    "\"Keep on today's desk\" under it.",
                color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp
            )
            Row { FilledButton("Ask ${persona.badge} for the desk notes") { vm.askDesk(persona) } }
        }
    }
}

/** The language corners: one tab per language, the day's biggest stories in it. */
@Composable
private fun Corners(
    corners: List<EdCorner>,
    vm: EditionViewModel,
    now: Long,
    places: Map<String, app.localmind.assistant.domain.atlas.PlaceHit>,
    onPlace: (app.localmind.assistant.domain.atlas.PlaceHit) -> Unit,
    modifier: Modifier = Modifier
) {
    val filled = corners.filter { it.stories.isNotEmpty() }
    if (filled.isEmpty()) return
    var pick by rememberSaveable { mutableStateOf(filled.first().lang) }
    val corner = filled.firstOrNull { it.lang == pick } ?: filled.first()
    val lang = CornerLanguage.of(corner.lang)
    val heads by vm.heads.collectAsStateWithLifecycle()
    val readings by vm.readings.collectAsStateWithLifecycle()
    val traditional by vm.traditional.collectAsStateWithLifecycle()
    // (2.66) How much of each story you know, measured in the background for the corner shown.
    val known by vm.coverage.collectAsStateWithLifecycle()
    val countGrammar by vm.countGrammar.collectAsStateWithLifecycle()
    LaunchedEffect(corner.lang, corner.stories.size) { vm.measureCorner(corner) }
    SectionHead("Language corners", "the day's biggest stories in each", modifier = modifier)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        filled.forEach { c ->
            val l = CornerLanguage.of(c.lang)
            Pill(listOfNotNull(l?.badge, l?.label ?: c.name).distinct().joinToString(" "), selected = c.lang == corner.lang, quiet = true, small = true) { pick = c.lang }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        lang?.let { Badge(it.badge, 26.dp) }
        Text(
            listOf(corner.source, "${corner.stories.size} ${if (corner.stories.size == 1) "story" else "stories"}").filter { it.isNotBlank() }.joinToString(" · "),
            color = P.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (lang?.isChinese == true) {
            Text(
                (if (readings) "${if (lang == CornerLanguage.MANDARIN) "Pinyin" else "Jyutping"} on" else "Readings off") + " · " + if (traditional) "繁" else "简",
                color = P.Faint, fontSize = 13.sp
            )
        }
    }
    corner.stories.forEachIndexed { i, st ->
        if (i > 0) HorizontalDivider(color = P.Border)
        Column(
            Modifier.fillMaxWidth().clip(SlothShapes.Field).clickable(role = Role.Button, onClickLabel = "Read the story") { vm.openStory(corner, st) }
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val segs = heads[Editions.storyKey(st)]
            if (lang?.isChinese == true && segs != null) RubyText(segs, readings, traditional, 24.sp)
            else Text(st.title, color = P.Text, fontSize = 18.sp, lineHeight = 24.sp, fontFamily = SERIF)
            if (app.localmind.assistant.domain.edition.Summaries.worthShowing(st.title, st.summary)) Text(st.summary, color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val share = known[Editions.storyKey(st)]?.let { c -> "${knownPercent(c.share(countGrammar))} known · ${c.newWords.size} new" }
            val small = listOfNotNull(Editions.smallPrint(st, now), share, if (st.paras.isNotEmpty()) "read it here ›" else "headline only").filter { it.isNotBlank() }.joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(small, color = P.Faint, fontSize = 13.sp)
                places[Editions.storyKey(st)]?.let { hit -> PlaceLink(hit.named) { onPlace(hit) } }
            }
        }
    }
}

@Composable
private fun Archive(entries: List<EditionEntry>, shownId: String?, onOpen: (EditionEntry) -> Unit, onDelete: (EditionEntry) -> Unit) {
    if (entries.isEmpty()) {
        Text("No editions yet.", color = P.Faint, fontSize = 14.sp, modifier = Modifier.padding(24.dp))
        return
    }
    val day = DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", Locale.getDefault())
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        items(entries, key = { it.file }) { en ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(SlothShapes.Field).clickable(role = Role.Button) { onOpen(en) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        Editions.label(en.name) + " · " + Instant.ofEpochMilli(en.made).atZone(ZoneId.systemDefault()).format(day),
                        color = if (en.id == shownId) P.Accent else P.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium
                    )
                    Text("${en.read} of ${en.stories} read", color = P.Faint, fontSize = 13.sp)
                    en.headlines.take(2).forEach { h -> Text(h, color = P.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                QuietButton("Delete", muted = true) { onDelete(en) }
            }
            HorizontalDivider(color = P.Border)
        }
    }
}
