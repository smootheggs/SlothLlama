package app.localmind.assistant.ui.books

import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.common.SlothTabs
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.books.PaperFiles
import app.localmind.assistant.domain.books.Book
import app.localmind.assistant.domain.books.CoverSource
import app.localmind.assistant.domain.books.FORMATS
import app.localmind.assistant.domain.books.Forms
import app.localmind.assistant.domain.books.GistSource
import app.localmind.assistant.domain.books.MOODS
import app.localmind.assistant.domain.books.PACES
import app.localmind.assistant.domain.books.READING_LANGUAGES
import app.localmind.assistant.domain.books.Shelf
import app.localmind.assistant.domain.books.ShelfImport
import app.localmind.assistant.domain.books.ShelfStats
import app.localmind.assistant.domain.books.Status
import app.localmind.assistant.domain.books.UserShelf
import app.localmind.assistant.domain.books.Works
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.ui.ask.AskSubject
import app.localmind.assistant.ui.ask.AskText
import app.localmind.assistant.ui.ask.LocalAsk
import app.localmind.assistant.ui.ask.QuickAsk
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.home.WIDE
import app.localmind.assistant.ui.theme.SlothFonts
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.trading.Field
import app.localmind.assistant.ui.trading.FilledButton
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.QuietButton

/** SlothBooks' three tabs. */
enum class BooksTab(val label: String) {
    SHELF("Shelf"), PAPERS("Papers"), INSIGHTS("Insights"),
    /** (1.66) Passages highlighted in the Reader, coming back in the paper. */
    HIGHLIGHTS("Highlights"),
    /** The Library (1.44): the documents and offline Wikipedia the llama searches, as its own tab. */
    READS("What the llama reads")
}

private val SERIF = SlothFonts.Serif

/** (2.1) Ready-made asks about a paper. */
private val PAPER_ASKS = listOf(
    QuickAsk("Main claim", "What is this paper's main claim, and what evidence does it rest on?"),
    QuickAsk("Five points", "Sum up this paper in five short points."),
    QuickAsk("The method", "Explain the paper's data and method in plain words, and its main limits."),
    QuickAsk("Read it as a trader", BuiltInPersonas.READ_LIKE_A_TRADER)
)

/**
 * The Library (1.44): SlothBooks, your books and papers, with a card each for your reading, the
 * Librarian a tap away, and counts worked out on the tablet; and, as its last tab, what the llama
 * reads ([reads]: documents and offline Wikipedia). Papers and books kept as files live in
 * Documents/SlothBooks; the shelf itself is in SlothLlama (and its backups). [start] is the tab
 * it opens on.
 */
@Composable
fun BooksScreen(
    viewModel: BooksViewModel,
    onBack: () -> Unit,
    /** The tab to open on; null (2.1): the one you were on last time. */
    start: BooksTab? = null,
    /** (3.1) A note to open, from the paper it quotes. */
    onNote: (app.localmind.assistant.domain.notes.Note) -> Unit = {},
    reads: (@Composable () -> Unit)? = null
) {
    val books by viewModel.books.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val reading by viewModel.reading.collectAsStateWithLifecycle()
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val pick by viewModel.pick.collectAsStateWithLifecycle()
    val group by viewModel.group.collectAsStateWithLifecycle()
    val view by viewModel.view.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable(start) {
        mutableStateOf(
            start ?: BooksTab.entries.firstOrNull { it.name == viewModel.lastTab() && (it != BooksTab.READS || reads != null) } ?: BooksTab.SHELF
        )
    }
    LaunchedEffect(tab) { viewModel.rememberTab(tab.name) }
    val ask = LocalAsk.current
    val continuing by viewModel.continueReading.collectAsStateWithLifecycle()
    // (2.1) Ask about a paper from its pages: the answer comes beside them, from the paper itself.
    val askPaper: (Book) -> Unit = { b ->
        ask.open(
            AskSubject(
                place = "pdf", about = "the paper", suggested = BuiltInPersonas.LIBRARIAN.id, quick = PAPER_ASKS,
                hint = "Ask about the paper…", here = AskText("pdf:${b.id}", b.title) { viewModel.textOf(b) }
            )
        )
    }
    // (2.1) A book's card goes to a chat, with whoever you pick.
    val askBook: (Book) -> Unit = { b ->
        ask.open(
            AskSubject(
                place = "book", about = "its card", suggested = BuiltInPersonas.LIBRARIAN.id,
                quick = listOf(QuickAsk("Quiz me", viewModel.quizPrompt(b))),
                hint = "Ask about ${b.title}…",
                toChat = { who, q -> viewModel.talk(b, q, personaId = who, send = q.isNotBlank()) }
            )
        )
    }
    val askShelf: () -> Unit = {
        ask.open(
            AskSubject(
                place = "shelf", about = "your shelf", suggested = BuiltInPersonas.LIBRARIAN.id,
                quick = listOf(QuickAsk("What to read next", BooksViewModel.NEXT_PROMPT)),
                hint = "Ask about your shelf…",
                toChat = { who, q -> viewModel.askShelf(q, personaId = who, send = q.isNotBlank()) }
            )
        )
    }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Book?>(null) }
    // (2.2) Papers → Add → Find with the Lobster.
    var findingPapers by rememberSaveable { mutableStateOf(false) }

    val sheetPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::readSheet) }
    // (2.1) Many PDFs at once, or a whole folder.
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> viewModel.addFiles(uris, paper = true) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree -> tree?.let { viewModel.addFolder(it, paper = true) } }
    val addPdfs = { pdfPicker.launch(arrayOf("application/pdf")) }
    val addFolder = { folderPicker.launch(null) }
    val pickSheet = {
        sheetPicker.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/csv", "text/comma-separated-values", "*/*"))
    }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    // (1.86) A book asked for from search everything: its tab, then the book.
    val show by viewModel.show.collectAsStateWithLifecycle()
    LaunchedEffect(show, books) {
        val id = show ?: return@LaunchedEffect
        val book = books.firstOrNull { it.id == id } ?: return@LaunchedEffect
        tab = if (book.isPaper) BooksTab.PAPERS else BooksTab.SHELF
        selectedId = id
        viewModel.shown()
    }

    reading?.let { book ->
        androidx.compose.runtime.key(book.id, viewModel.openings) { PdfViewer(
            book, onClose = viewModel::closeViewer, onAsk = { askPaper(book) },
            startPage = viewModel.pageOf(book), onPage = { page, pages -> viewModel.readingAt(book, page, pages) }, onNote = onNote
        ) }
        return
    }

    CompositionLocalProvider(LocalCovers provides viewModel::coverBitmap) {
    Box(Modifier.fillMaxSize().background(P.Canvas)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = room().wide
            val inTab = books.filter { if (tab == BooksTab.PAPERS) it.isPaper else !it.isPaper }
            val listed = tab == BooksTab.SHELF || tab == BooksTab.PAPERS
            val selected = books.firstOrNull { it.id == selectedId }?.takeIf { listed && (it.isPaper == (tab == BooksTab.PAPERS)) }
            val shown = selected ?: if (wide) (inTab.firstOrNull { it.status == Status.READING } ?: inTab.firstOrNull { tab != BooksTab.SHELF || pick.holds(it) }) else null
            if (!wide && selected != null) BackHandler { selectedId = null }

            Column(Modifier.fillMaxSize()) {
                SlothTopBar(
                    title = if (!wide && selected != null) selected.title else "Library",
                    subtitle = busy ?: if (!wide && selected != null) selected.author.ifBlank { null }
                    else if (tab == BooksTab.READS) "Private · offline · searched when a chat asks" else "SlothBooks",
                    onBack = if (!wide && selected != null) ({ selectedId = null }) else onBack,
                    actions = {
                        when (tab) {
                            BooksTab.READS, BooksTab.HIGHLIGHTS -> Unit
                            BooksTab.PAPERS -> AddPapers(onFiles = addPdfs, onFolder = addFolder, onFind = { findingPapers = true })
                            else -> QuietButton("Add a book") { editing = viewModel.newBook() }
                        }
                        if (tab != BooksTab.READS && tab != BooksTab.HIGHLIGHTS) ShelfMenu(onImport = pickSheet, onAskShelf = askShelf, onCovers = viewModel::fetchCovers)
                    }
                )
                if (wide || selected == null) {
                    BooksTabs(
                        tab, { tab = it; selectedId = null }, Modifier.padding(start = 24.dp, top = 4.dp),
                        tabs = BooksTab.entries.filter { it != BooksTab.READS || reads != null }
                    )
                }
                val list: @Composable (Modifier) -> Unit = { m ->
                    when (tab) {
                        BooksTab.SHELF -> ShelfBrowser(
                            all = books, shelves = shelves, pick = pick, group = group, view = view,
                            picked = shown?.id, wide = wide, vm = viewModel, modifier = m,
                            onPick = { selectedId = it.id },
                            onImport = pickSheet, onAdd = { editing = viewModel.newBook() }
                        )
                        BooksTab.PAPERS -> PapersList(
                            papers = inTab, picked = shown?.id, modifier = m, continuing = continuing,
                            onOpen = { p -> if (p.hasFile && !p.fileName.endsWith(".epub", ignoreCase = true)) viewModel.open(p) else { selectedId = p.id; viewModel.seen(p) } },
                            onCard = { selectedId = it.id; viewModel.seen(it) },
                            onAdd = addPdfs, onFolder = addFolder
                        )
                        BooksTab.INSIGHTS, BooksTab.READS, BooksTab.HIGHLIGHTS -> Unit
                    }
                }
                when {
                    tab == BooksTab.INSIGHTS -> Insights(stats, Modifier.fillMaxSize(), wide, onAsk = { viewModel.askShelf(it) })
                    tab == BooksTab.READS -> Box(Modifier.fillMaxSize()) { reads?.invoke() }
                    tab == BooksTab.HIGHLIGHTS -> app.localmind.assistant.ui.reading.HighlightsList(Modifier.fillMaxSize())
                    wide -> Row(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                        list(Modifier.weight(1f).fillMaxHeight())
                        Box(Modifier.padding(horizontal = 24.dp, vertical = 16.dp).width(1.dp).fillMaxHeight().background(P.Card))
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            if (shown != null) BookCard(shown, books, viewModel, onEdit = { editing = it }, onPick = { selectedId = it.id }, shelves = shelves, onAsk = askBook)
                            else EmptyCard(tab)
                        }
                    }
                    selected != null -> BookCard(selected, books, viewModel, onEdit = { editing = it }, onPick = { selectedId = it.id }, modifier = Modifier.padding(horizontal = 24.dp), shelves = shelves, onAsk = askBook)
                    else -> list(Modifier.fillMaxSize().padding(horizontal = 24.dp))
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    }

    editing?.let { b ->
        BookEditor(b, isNew = books.none { it.id == b.id }, onSave = { viewModel.save(it); editing = null }, onDismiss = { editing = null })
    }
    preview?.let { p ->
        ImportSheet(p, onConfirm = viewModel::confirmImport, onDismiss = viewModel::cancelImport)
    }
    if (findingPapers) FindPapersSheet(onSend = { order -> viewModel.findPapers(order); findingPapers = false }, onDismiss = { findingPapers = false })
}

@Composable
private fun ShelfMenu(onImport: () -> Unit, onAskShelf: () -> Unit, onCovers: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Outlined.MoreHoriz, contentDescription = "More", tint = P.Muted) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.background(P.Elevated)) {
            DropdownMenuItem(text = { Text("Bring in a spreadsheet", color = P.Text) }, onClick = { expanded = false; onImport() })
            DropdownMenuItem(text = { Text("Ask about the shelf…", color = P.Text) }, onClick = { expanded = false; onAskShelf() })
            DropdownMenuItem(text = { Text("Find covers for the shelf (the Lobster)", color = P.Text) }, onClick = { expanded = false; onCovers() })
        }
    }
}

/** Plain text tabs with a moss underline, like SlothDesk's. */
@Composable
private fun BooksTabs(tab: BooksTab, onTab: (BooksTab) -> Unit, modifier: Modifier = Modifier, tabs: List<BooksTab> = BooksTab.entries) {
    SlothTabs(tabs.map { it.label }, tabs.indexOf(tab).coerceAtLeast(0), modifier) { onTab(tabs[it]) }
}

// --- papers ---

/** (2.1) Papers → Add: several PDFs at once, or every PDF in a folder; (2.2) or papers the Lobster finds. */
@Composable
private fun AddPapers(onFiles: () -> Unit, onFolder: () -> Unit, onFind: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        QuietButton("Add") { menu = true }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
            DropdownMenuItem(
                text = { Column { Text("PDFs…", color = P.Text); Text("Pick one or many", color = P.Faint, style = SlothType.Small) } },
                onClick = { menu = false; onFiles() }
            )
            DropdownMenuItem(
                text = { Column { Text("A whole folder…", color = P.Text); Text("Its PDFs go on a shelf named after it", color = P.Faint, style = SlothType.Small) } },
                onClick = { menu = false; onFolder() }
            )
            HorizontalDivider(color = P.Border)
            DropdownMenuItem(
                text = { Column { Text("Find with the Lobster…", color = P.Lobster); Text("By topic, title, DOI or arXiv link", color = P.Faint, style = SlothType.Small) } },
                onClick = { menu = false; onFind() }
            )
        }
    }
}

/**
 * (2.2) A Papers order for the Lobster, from the Papers tab: a topic, a title, a DOI or an arXiv
 * link, with where to look, how many and since when. The papers come back into this list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FindPapersSheet(onSend: (String) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var topic by rememberSaveable { mutableStateOf("") }
    val picks = app.localmind.assistant.ui.lobster.rememberPaperPicks()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Find papers", color = P.Text, style = SlothType.Title, modifier = Modifier.weight(1f))
                Text("the Lobster", color = P.Lobster, style = SlothType.Small)
            }
            Field("What to find", topic, "A topic, a paper's title, a DOI or an arXiv link") { topic = it }
            app.localmind.assistant.ui.lobster.PaperOrderOptions(topic, picks, Modifier.padding(top = 14.dp))
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledButton("Send to the Lobster", enabled = topic.isNotBlank()) { onSend(picks.order(topic)) }
                Spacer(Modifier.width(12.dp))
                QuietButton("Cancel", onClick = onDismiss)
            }
        }
    }
}

/** Papers: (2.1) what you were reading first, then every paper; a tap opens it, the round i its card. */
@Composable
private fun PapersList(
    papers: List<Book>,
    picked: String?,
    modifier: Modifier,
    continuing: List<Pair<Book, app.localmind.assistant.data.books.ReadingPlace>>,
    onOpen: (Book) -> Unit,
    onCard: (Book) -> Unit,
    onAdd: () -> Unit,
    onFolder: () -> Unit
) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val going = continuing.filter { (b, _) -> b.isPaper }
        if (going.isNotEmpty()) {
            item { Text("CONTINUE READING", color = P.Faint, style = SlothType.Label, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)) }
            items(going, key = { "go-" + it.first.id }) { (p, at) ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(SlothShapes.Card).background(P.Card)
                        .clickable(role = Role.Button, onClickLabel = "Continue reading ${p.title}") { onOpen(p) }.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BookCover(p, 26.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(p.title, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Page ${at.page + 1} of ${at.pages}", color = P.Accent, style = SlothType.Small)
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { (at.page + 1).toFloat() / at.pages },
                            color = P.Accent, trackColor = P.Elevated,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                        )
                    }
                }
            }
        }
        item {
            Text(
                if (going.isEmpty()) "PDFs you keep: the Lobster's fetches land here by themselves, and the files are in Documents/${PaperFiles.ROOT}/${PaperFiles.PAPERS} on the tablet."
                else "ALL PAPERS · ${papers.size}",
                color = P.Faint, fontSize = if (going.isEmpty()) 13.sp else 11.sp, lineHeight = 19.sp,
                letterSpacing = if (going.isEmpty()) 0.sp else 1.2.sp,
                modifier = Modifier.padding(top = 16.dp, bottom = 12.dp)
            )
        }
        if (papers.isEmpty()) {
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(P.Card).padding(20.dp)) {
                    Text("No papers yet", color = P.Text, lineHeight = 24.sp, fontSize = 19.sp, fontFamily = SERIF)
                    Text(
                        "Ask the Lobster to fetch a PDF link, share one to SlothLlama, or add PDFs that are already on the tablet: one, many, or a whole folder.",
                        color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledButton("Add PDFs", onClick = onAdd)
                        QuietButton("A whole folder", onClick = onFolder)
                    }
                }
            }
        }
        items(papers.sortedByDescending { it.addedAt }, key = { it.id }) { p ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(SlothShapes.Card)
                    .background(if (p.id == picked) P.Card else Color.Transparent)
                    .clickable(role = Role.Button, onClickLabel = "Open ${p.title}") { onOpen(p) }.padding(start = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BookCover(p, 30.dp)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(p.title, color = P.Text, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(p.author.ifBlank { null }, host(p.source), day(p.addedAt)).joinToString(" · "),
                        color = P.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (p.fresh) Text("New", color = P.Accent, fontSize = 13.sp, modifier = Modifier.padding(end = 6.dp))
                StatusDot(p.status)
                IconButton(onClick = { onCard(p) }) {
                    Icon(Icons.Outlined.Info, contentDescription = "${p.title}: its card", tint = P.Muted, modifier = Modifier.size(20.dp))
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

private fun host(url: String): String? =
    runCatching { Uri.parse(url).host?.removePrefix("www.") }.getOrNull()?.takeIf { it.isNotBlank() }?.let { "from $it" }

private fun day(millis: Long): String? = if (millis <= 0) null else
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.UK))

@Composable
private fun EmptyCard(tab: BooksTab) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(if (tab == BooksTab.PAPERS) "Pick a paper to see its card." else "Pick a book to see its card.", color = P.Faint, fontSize = 14.sp)
    }
}

// --- the card ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookCard(
    book: Book, all: List<Book>, vm: BooksViewModel, onEdit: (Book) -> Unit, onPick: (Book) -> Unit, modifier: Modifier = Modifier,
    shelves: List<UserShelf> = emptyList(),
    onAsk: (Book) -> Unit = {}
) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var reveal by remember(book.id) { mutableStateOf(false) }
    var coverSheet by remember(book.id) { mutableStateOf(false) }
    if (coverSheet) CoverSheet(book, all, vm, onDismiss = { coverSheet = false })
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 18.dp, bottom = 48.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            BookCover(book, 96.dp, Modifier.padding(end = 18.dp))
            Column(Modifier.weight(1f)) {
                Text(book.title, color = P.Text, fontSize = 26.sp, lineHeight = 32.sp, fontFamily = SERIF)
                val meta = listOfNotNull(
                    book.author.ifBlank { null }, book.yearText.ifBlank { null },
                    book.language.ifBlank { null }?.let { "written in $it" }, book.form.ifBlank { null },
                    listOf(book.genre, book.subgenre.substringAfter('/', "").trim()).filter { it.isNotBlank() }.joinToString(", ").ifBlank { null }
                )
                Text(meta.joinToString(" · "), color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
                if (book.about.isNotBlank()) Text(book.about, color = P.Faint, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
                if (book.notes.isNotBlank()) Text(book.notes, color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                // (2.1) What you came for, first: read it, or ask about it.
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (book.hasFile && !book.fileName.endsWith(".epub", ignoreCase = true)) FilledButton("Read") { vm.open(book) }
                    QuietButton("Ask") { onAsk(book) }
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreHoriz, contentDescription = "More for this book", tint = P.Muted) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
                    DropdownMenuItem(text = { Text("Edit details", color = P.Text) }, onClick = { menu = false; onEdit(book) })
                    DropdownMenuItem(
                        text = { Text(if (book.upNext != null) "Take out of Up next" else "Put in Up next", color = P.Text) },
                        onClick = { menu = false; vm.queue(book, book.upNext == null) }
                    )
                    if (book.hasFile && book.fileName.endsWith(".epub", ignoreCase = true)) {
                        DropdownMenuItem(text = { Text("Open in another reader", color = P.Text) }, onClick = {
                            menu = false
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(book.file), PaperFiles.mimeOf(book.fileName))
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        })
                    }
                    if (book.gist != null) DropdownMenuItem(text = { Text("Clear the gist", color = P.Text) }, onClick = { menu = false; vm.clearGist(book) })
                    DropdownMenuItem(text = { Text("Take off the shelf", color = P.Danger) }, onClick = { menu = false; vm.delete(book) })
                }
            }
        }
        if (book.series.isNotBlank()) {
            val series = ShelfStats.seriesOf(all.filter { !it.isPaper }).firstOrNull { it.name == book.series }
            if (series != null) {
                Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(book.series, color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(end = 4.dp))
                    series.books.forEach { b ->
                        Pill((b.seriesNo?.let { "$it · " } ?: "") + b.title, selected = b.id == book.id, quiet = true, small = true) { onPick(b) }
                    }
                }
            }
        }

        // Other copies of the same book (an illustrated edition, a translation).
        val copies = Works.copies(all)[book.id].orEmpty()
        if (copies.isNotEmpty()) {
            Label("Copies", "${copies.size + 1}")
            copies.forEach { c ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(SlothShapes.Field).clickable(role = Role.Button) { onPick(c) }.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BookCover(c, 30.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(c.title, color = P.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(c.readingIn.ifBlank { null }?.let { "in $it" }, c.format.ifBlank { null }, Status.label(c.status)).joinToString(" · "), color = P.Muted, fontSize = 13.sp)
                    }
                    StatusDot(c.status)
                }
            }
        }

        // You
        Label("You")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Status.ALL.forEach { s -> Pill(Status.label(s), selected = book.status == s, quiet = true, small = true) { vm.setStatus(book, s) } }
        }
        ShelfChips(book, shelves, vm)
        val dates = listOfNotNull(
            book.started.ifBlank { null }?.let { "Started $it" }, book.finished.ifBlank { null }?.let { "Finished $it" },
            if (book.reads > 1) "Read ${book.reads} times in the app" else null
        )
        if (dates.isNotEmpty()) Text(dates.joinToString(" · "), color = P.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
        if (book.status == Status.READING) ProgressEditor(book) { p, upTo -> vm.setProgress(book, p, upTo) }

        Text("Reading in", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val langs = (READING_LANGUAGES + listOf(book.language, book.readIn)).filter { it.isNotBlank() }.distinct()
            langs.forEach { l -> Pill(l, selected = book.readingIn == l, quiet = true, small = true) { vm.edit(book) { it.copy(readIn = if (l == it.language) "" else l) } } }
        }
        Text("Your copy", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FORMATS.forEach { f -> Pill(f, selected = book.format == f, quiet = true, small = true) { vm.edit(book) { it.copy(format = if (it.format == f) "" else f) } } }
        }
        if (book.status == Status.READ || book.status == Status.READING || book.rating > 0) {
            Stars(book.rating) { r -> vm.edit(book) { it.copy(rating = if (it.rating == r) 0 else r) } }
        }
        Text("Tags", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (MOODS + PACES).forEach { t ->
                Pill(t, selected = t in book.tags, quiet = true, small = true) {
                    vm.edit(book) { b ->
                        val others = if (t in PACES) b.tags.filterNot { it in PACES } else b.tags
                        b.copy(tags = if (t in b.tags) b.tags - t else others + t)
                    }
                }
            }
        }
        NoteField("Why now", book.why, "Why you picked it up (again)", book.id) { v -> vm.edit(book) { it.copy(why = v) } }
        if (book.status == Status.READ || book.verdict.isNotBlank()) {
            NoteField("Your verdict", book.verdict, "One line: what you'd tell a friend", book.id) { v -> vm.edit(book) { it.copy(verdict = v) } }
        }
        Quotes(book) { quotes -> vm.edit(book) { it.copy(quotes = quotes) } }
        BookNotes(book, vm)

        // Gist
        Label("Gist", book.gist?.let { GistSource.label(it.source) })
        val g = book.gist
        when {
            g == null || g.isEmpty -> {
                Text(
                    if (book.isFiction && book.status != Status.READ) "None yet. When you've finished, the Librarian can draft one."
                    else "None yet. The Librarian can draft one from what it knows of the book; you keep or change it.",
                    color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp
                )
                QuietButton("Draft with the Librarian") { vm.draftGist(book) }
            }
            book.isFiction && book.status != Status.READ && !reveal -> Row(
                Modifier.fillMaxWidth().clip(SlothShapes.Card).border(1.dp, P.BorderStrong, SlothShapes.Card).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Folded while you read, so nothing is spoiled. It opens when you mark the book Read.", color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                QuietButton("Show anyway", muted = true) { reveal = true }
            }
            else -> Column {
                Text(g.thesis, color = P.Text, fontSize = 16.sp, lineHeight = 24.sp)
                g.claims.forEachIndexed { i, c ->
                    Row(Modifier.padding(top = 8.dp)) {
                        Text("${i + 1}.", color = P.Faint, fontSize = 14.sp, modifier = Modifier.width(24.dp))
                        Text(c, color = P.Text, fontSize = 15.sp, lineHeight = 22.sp)
                    }
                }
                if (g.pushback.isNotBlank()) {
                    Row(Modifier.padding(top = 10.dp)) {
                        Text("Pushback", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(end = 10.dp))
                        Text(g.pushback, color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
        }

        // Connections
        val links = Shelf.connections(book, all)
        if (links.isNotEmpty()) {
            Label("On your shelf too")
            links.forEach { l ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(SlothShapes.Field).clickable(role = Role.Button) { onPick(l.book) }.padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BookCover(l.book, 30.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(l.book.title, color = P.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${l.book.author} · ${l.why}", color = P.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    StatusDot(l.book.status)
                }
            }
        }

        // Recall
        if (book.recall.isNotEmpty()) {
            Label("Recall")
            book.recall.forEach { q ->
                Text(
                    q, color = P.Text, fontSize = 15.sp, lineHeight = 22.sp,
                    modifier = Modifier.padding(bottom = 8.dp).fillMaxWidth().clip(SlothShapes.Card).border(1.dp, P.Border, SlothShapes.Card).padding(14.dp)
                )
            }
            QuietButton("Quiz me") { vm.quizMe(book) }
        }

        HorizontalDivider(color = P.Border, modifier = Modifier.padding(top = 28.dp, bottom = 14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!book.isPaper) QuietButton("Change cover") { coverSheet = true }
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    book.hasFile -> book.fileName.ifBlank { "On this tablet" }
                    book.format.isNotBlank() -> "No file · ${book.format}"
                    else -> ""
                },
                color = P.Faint, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp)
            )
        }
    }
}

/** The shelves of yours a book is on: tap to take it off or put it on; + to make a new one for it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShelfChips(book: Book, shelves: List<UserShelf>, vm: BooksViewModel) {
    var naming by remember { mutableStateOf(false) }
    Text("Shelves", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shelves.forEach { s -> Pill(s.name, selected = s.id in book.shelves, quiet = true, small = true) { vm.setOnShelf(book, s, s.id !in book.shelves) } }
        Box(
            Modifier.heightIn(min = 40.dp).clip(SlothShapes.Card).border(1.dp, P.BorderStrong, SlothShapes.Card)
                .clickable(role = Role.Button) { naming = true }.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) { Text(if (shelves.isEmpty()) "+ Make a shelf for it" else "+ New shelf", color = P.Muted, fontSize = 13.sp) }
    }
    if (naming) NameDialog("New shelf for ${book.title}", "", onDone = { vm.createShelf(it, addTo = book); naming = false }, onDismiss = { naming = false })
}

@Composable
private fun Label(text: String, right: String? = null) {
    Row(Modifier.padding(top = 30.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Section)
        if (right != null) {
            Text(
                right, color = P.Faint, fontSize = 13.sp,
                modifier = Modifier.padding(start = 12.dp).border(1.dp, P.Border, SlothShapes.Field).padding(horizontal = 8.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun ProgressEditor(book: Book, onSave: (Int, String) -> Unit) {
    var value by remember(book.id) { mutableFloatStateOf(book.progress.toFloat()) }
    var upTo by remember(book.id) { mutableStateOf(book.upTo) }
    Column(Modifier.padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${value.toInt()}% read", color = P.Text, fontSize = 14.sp, modifier = Modifier.width(96.dp))
            Slider(
                value = value, onValueChange = { value = it }, valueRange = 0f..100f,
                onValueChangeFinished = { onSave(value.toInt(), upTo) },
                colors = SliderDefaults.colors(thumbColor = P.Accent, activeTrackColor = P.Accent, inactiveTrackColor = P.Border),
                modifier = Modifier.weight(1f)
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) { Field("Up to", upTo, "chapter 20, p. 212… (the Librarian keeps to it)") { upTo = it } }
            if (upTo != book.upTo) QuietButton("Save") { onSave(value.toInt(), upTo) }
        }
    }
}

@Composable
private fun Stars(rating: Int, onRate: (Int) -> Unit) {
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Rating", color = P.Faint, fontSize = 13.sp, modifier = Modifier.width(56.dp))
        (1..5).forEach { r ->
            IconButton(onClick = { onRate(r) }, modifier = Modifier.size(44.dp)) {
                Icon(
                    if (r <= rating) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = "$r of 5", tint = if (r <= rating) P.Accent else P.Faint
                )
            }
        }
    }
}

/** A text note on the card, saved when you tap Save (so typing never fights the shelf). */
@Composable
private fun NoteField(label: String, value: String, hint: String, bookId: String, onSave: (String) -> Unit) {
    var text by remember(bookId, value) { mutableStateOf(value) }
    Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f)) { Field(label, text, hint, lines = 2) { text = it } }
        if (text != value) QuietButton("Save") { onSave(text.trim()) }
    }
}

@Composable
private fun Quotes(book: Book, onChange: (List<String>) -> Unit) {
    var draft by remember(book.id) { mutableStateOf("") }
    Text(
        if (book.quotes.isEmpty()) "Quotes you kept" else "Quotes you kept · ${book.quotes.size}",
        color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)
    )
    book.quotes.forEachIndexed { i, q ->
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(SlothShapes.Card).border(1.dp, P.Border, SlothShapes.Card).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(q, color = P.Muted, fontSize = 15.sp, lineHeight = 22.sp, fontFamily = SERIF, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
            QuietButton("Remove", muted = true) { onChange(book.quotes.filterIndexed { j, _ -> j != i }) }
        }
    }
    Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f)) { Field("", draft, "A passage, with its chapter or page", lines = 2) { draft = it } }
        if (draft.isNotBlank()) QuietButton("Keep") { onChange(book.quotes + draft.trim()); draft = "" }
    }
}

/**
 * (1.85) The notes you've written from this book (in the bubble, from a selection or on the
 * Notes page), and a way to make it the book the bubble's notes go with.
 */
@Composable
private fun BookNotes(book: Book, vm: BooksViewModel) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val reading by vm.noteSource.collectAsStateWithLifecycle()
    val mine = remember(notes, book.title) { NoteRules.latestFrom(notes, NoteSource(SourceKind.BOOK, book.title), Int.MAX_VALUE) }
    val r = reading
    val isReading = r != null && r.kind == SourceKind.BOOK && NoteRules.fold(r.title).trim() == NoteRules.fold(book.title).trim()
    Text(
        if (mine.isEmpty()) "Your notes" else "Your notes · ${mine.size}",
        color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)
    )
    mine.take(3).forEach { n ->
        Column(
            Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(SlothShapes.Card).border(1.dp, P.Border, SlothShapes.Card)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (n.quote.isNotBlank()) Text(n.quote, color = P.Muted, style = SlothType.Body.copy(fontFamily = SERIF), maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (n.text.isNotBlank()) Text(n.text, color = P.Text, style = SlothType.Body, maxLines = 3, overflow = TextOverflow.Ellipsis)
            n.source?.page?.takeIf { it.isNotBlank() }?.let { Text(it, color = P.Faint, style = SlothType.Small) }
        }
    }
    if (mine.isEmpty()) {
        Text(
            "Notes from the bubble or a selection in your reading app land here when this is the book you're reading.",
            color = P.Muted, style = SlothType.Small
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (mine.isNotEmpty()) QuietButton("Open in Notes") { vm.openNotes(book) }
        QuietButton(if (isReading) "Notes go with this book ✓" else "Note while reading this", muted = isReading) { vm.readThis(book) }
    }
}

// --- insights ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Insights(s: ShelfStats, modifier: Modifier, wide: Boolean, onAsk: (String) -> Unit) {
    val left: @Composable () -> Unit = {
        Column {
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Figure("Read in the app", s.read.toString(), if (s.readThisYear > 0) "${s.readThisYear} this year" else "a fresh start", Modifier.weight(1f))
                Figure("Reading", s.reading.size.toString(), s.reading.firstOrNull()?.let { "${it.title} · ${it.progress}%" } ?: "nothing yet", Modifier.weight(1f), accent = true)
                Figure("On the shelf", s.books.toString(), "${s.fiction} fiction · ${s.nonfiction} nonfiction", Modifier.weight(1f))
            }
            if (s.series.isNotEmpty()) {
                Label("Series and cycles")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 2) {
                    s.series.take(8).forEach { sp ->
                        Column(
                            Modifier.weight(1f).clip(SlothShapes.Card).border(1.dp, P.Border, SlothShapes.Card).padding(14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(sp.name, color = P.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${sp.read} of ${sp.books.size}", color = P.Muted, fontSize = 13.sp)
                            }
                            Row(Modifier.padding(vertical = 10.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                sp.books.forEach { b -> Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(if (b.status == Status.READ) P.Accent else P.Elevated)) }
                            }
                            Text(sp.next?.let { "Next: ${it.title}" } ?: "All read", color = P.Faint, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Label("Worth noticing")
            val notes = buildList {
                val translated = s.originals.filterKeys { it in READING_LANGUAGES }.entries.sortedByDescending { it.value }
                if (translated.isNotEmpty()) add(
                    translated.joinToString(", ") { "${it.value} written in ${it.key}" } +
                        ". If you read one in the original, set Reading in on its card."
                )
                val few = s.regions.filter { it.second in 1..10 }
                if (few.isNotEmpty()) add(few.joinToString(", ") { "${it.first}: ${it.second}" } + ". Ask the Librarian for picks from the quieter corners.")
            }
            notes.forEach { Text(it, color = P.Text, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(bottom = 8.dp)) }
            Row {
                QuietButton("What should I read next?") { onAsk("What should I read next from my shelf, and why?") }
                QuietButton("Picks from my gaps") { onAsk("Looking at the regions and languages my shelf is thin on, which unread books on it should I read first?") }
            }
        }
    }
    val right: @Composable () -> Unit = {
        Column {
            Label("When they were written")
            val top = s.eras.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
            s.eras.forEach { (name, n) -> Bar(name, n, top) }
            Label("Written in")
            val langTop = s.languages.firstOrNull()?.second?.coerceAtLeast(1) ?: 1
            s.languages.take(8).forEach { (name, n) -> Bar(name, n, langTop) }
            Label("Where from")
            val regionTop = s.regions.firstOrNull()?.second?.coerceAtLeast(1) ?: 1
            s.regions.forEach { (name, n) -> Bar(name, n, regionTop) }
            Text(
                "Every number here is counted on the tablet from your shelf. The model never does the sums.",
                color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 18.dp)
            )
        }
    }
    if (wide) {
        Row(modifier.padding(horizontal = 24.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) { left() }
            Box(Modifier.padding(horizontal = 24.dp, vertical = 16.dp).width(1.dp).fillMaxHeight().background(P.Card))
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) { right() }
        }
    } else {
        Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 72.dp)) {
            left()
            right()
        }
    }
}

@Composable
private fun Figure(label: String, value: String, detail: String, modifier: Modifier, accent: Boolean = false) {
    Column(modifier.clip(SlothShapes.Card).background(P.Card).padding(14.dp)) {
        Text(label, color = P.Faint, fontSize = 13.sp)
        Text(value, color = if (accent) P.Accent else P.Text, lineHeight = 24.sp, fontSize = 26.sp, fontWeight = FontWeight.Medium)
        Text(detail, color = P.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Bar(name: String, n: Int, top: Int) {
    Row(Modifier.fillMaxWidth().height(28.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = P.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(130.dp))
        Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(P.Elevated)) {
            Box(Modifier.fillMaxWidth((n.toFloat() / top).coerceIn(0.01f, 1f)).height(8.dp).clip(CircleShape).background(P.Accent))
        }
        Text("$n", color = P.Text, fontSize = 14.sp, modifier = Modifier.width(48.dp).padding(start = 10.dp))
    }
}

// --- sheets ---

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BookEditor(start: Book, isNew: Boolean, onSave: (Book) -> Unit, onDismiss: () -> Unit) {
    var b by remember(start.id) { mutableStateOf(start) }
    var year by remember(start.id) { mutableStateOf(start.yearText.removePrefix("c. ").let { if (it.endsWith(" BC")) "-" + it.removeSuffix(" BC") else it }) }
    var number by remember(start.id) { mutableStateOf(start.seriesNo?.toString().orEmpty()) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
            Text(if (isNew) (if (b.isPaper) "New paper" else "New book") else "Edit details", color = P.Text, lineHeight = 24.sp, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Text("The catalogue half of the card. Your reading is kept separately.", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Field("Title", b.title, "") { b = b.copy(title = it) }
            Field("Author", b.author, "As you'd file it: Jane Austen, Ezra Klein and Derek Thompson") { b = b.copy(author = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Field("Year", year, "First published; -440 for 440 BC", number = true) { year = it } }
                Box(Modifier.weight(2f)) { Field("Written in", b.language, "English, French, Classical Chinese…") { b = b.copy(language = it) } }
            }
            Text("Form", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Forms.ALL.forEach { f -> Pill(f, selected = b.form == f, quiet = true, small = true) { b = b.copy(form = f) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Field("Genre", b.genre, "History, Mystery, Economics…") { b = b.copy(genre = it) } }
                Box(Modifier.weight(1f)) { Field("Country", b.country, "The author's") { b = b.copy(country = it) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(3f)) { Field("Series or cycle", b.series, "Optional") { b = b.copy(series = it) } }
                Box(Modifier.weight(1f)) { Field("Number", number, "", number = true) { number = it } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Field("Region", b.region, "Europe, Asia, North America…") { b = b.copy(region = it) } }
                Box(Modifier.weight(1f)) { Field("Topic", b.topic, "Only to change its group (Topic)") { b = b.copy(topic = it) } }
            }
            Field("About", b.about, "One line on what it is", lines = 2) { b = b.copy(about = it) }
            Field("Notes", b.notes, "Awards, edition…") { b = b.copy(notes = it) }
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledButton(if (isNew) "Add to the shelf" else "Save", enabled = b.title.isNotBlank()) {
                    onSave(b.copy(year = ShelfImport.year(year), seriesNo = number.trim().toIntOrNull()))
                }
                Spacer(Modifier.width(12.dp))
                QuietButton("Cancel", onClick = onDismiss)
            }
        }
    }
}

/** Where a book's cover comes from, and choosing another: the Lobster's finds, a photo of your copy, or the made one. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CoverSheet(book: Book, all: List<Book>, vm: BooksViewModel, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.usePhoto(book, it); onDismiss() } }
    val current = all.firstOrNull { it.id == book.id } ?: book
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
            Text("Cover · ${current.title}", color = P.Text, lineHeight = 24.sp, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.Top) {
                BookCover(current, 120.dp)
                Column(Modifier.weight(1f).padding(start = 18.dp)) {
                    Text(
                        when (current.coverSource) {
                            CoverSource.PDF -> "From the PDF's first page."
                            CoverSource.EPUB -> "From the EPUB's own cover."
                            CoverSource.LOBSTER -> "Found by the Lobster (Open Library or Google Books)."
                            CoverSource.PHOTO -> "Your photo."
                            CoverSource.MISSING -> "Made on the tablet: the Lobster found no cover for this title."
                            else -> "Made on the tablet from the title and genre, until a real cover arrives or you pick one."
                        },
                        color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp
                    )
                    Text("Covers stay on this tablet and aren't in backups.", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            Label("Found by the Lobster")
            val choices = vm.candidates(current)
            when {
                choices.isNotEmpty() -> FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    choices.forEach { n -> Candidate(current, n, vm) { vm.chooseCandidate(current, n); onDismiss() } }
                }
                current.coverChoices < 0 -> Text("It found none for this title and author. A photo of your copy works too.", color = P.Muted, fontSize = 14.sp)
                else -> Text("Up to three covers to choose from, looked up by title and author.", color = P.Muted, fontSize = 14.sp)
            }
            Row(Modifier.padding(top = 6.dp)) { QuietButton(if (choices.isEmpty()) "Ask the Lobster" else "Ask again") { vm.findCovers(current) } }
            Label("Or")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                QuietButton("Choose a photo") { photo.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                if (current.cover.isNotBlank()) QuietButton("Use the made cover", muted = true) { vm.useMadeCover(current); onDismiss() }
            }
            val made = all.count { !it.isPaper && it.cover.isBlank() && !CoverSource.keeps(it.coverSource) }
            if (made > 1) {
                HorizontalDivider(color = P.Border, modifier = Modifier.padding(top = 20.dp, bottom = 12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Covers for the whole shelf", color = P.Text, fontSize = 15.sp)
                        Text("$made books still have made covers. The Lobster looks them up a second apart.", color = P.Muted, fontSize = 13.sp, lineHeight = 19.sp)
                    }
                    QuietButton("Find them") { vm.fetchCovers(); onDismiss() }
                }
            }
        }
    }
}

@Composable
private fun Candidate(book: Book, choice: Int, vm: BooksViewModel, onClick: () -> Unit) {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.roundToPx() }
    val image by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, book.id, choice, book.updatedAt) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { vm.candidateBitmap(book, choice, px)?.asImageBitmap() }
    }
    Box(
        Modifier.size(width = 96.dp, height = 144.dp).clip(SlothShapes.Row).background(P.Elevated)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Use cover $choice" }
    ) {
        image?.let { androidx.compose.foundation.Image(it, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportSheet(p: ShelfImport.Preview, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${p.fresh.size}", color = P.Text, lineHeight = 24.sp, fontSize = 34.sp, fontWeight = FontWeight.Medium)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(if (p.fresh.size == 1) "book to bring in" else "books to bring in", color = P.Text, fontSize = 16.sp)
                    Text("All start as not read yet. Read on this tablet; nothing is sent.", color = P.Muted, fontSize = 13.sp)
                }
            }
            val skipped = listOfNotNull(
                if (p.known > 0) "${p.known} already on your shelf" else null,
                if (p.blank > 0) "${p.blank} rows without a title" else null
            )
            if (skipped.isNotEmpty()) Text("Skipped: ${skipped.joinToString(", ")}.", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            Text(
                "Kept: title, author, year, form, genre, languages, country, region, series and the about line. Left out: ISBNs, links and anything else.",
                color = P.Muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 10.dp)
            )
            if (p.twins.isNotEmpty()) {
                Label("Two editions")
                p.twins.forEach { (a, b) ->
                    Text(
                        "${a.title} (${a.readingIn.ifBlank { "?" }}) and ${b.title} (${b.readingIn.ifBlank { "?" }}) by ${a.author}: kept as two cards.",
                        color = P.Text, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledButton(if (p.fresh.size == 1) "Bring in 1 book" else "Bring in ${p.fresh.size} books", enabled = p.fresh.isNotEmpty(), onClick = onConfirm)
                Spacer(Modifier.width(12.dp))
                QuietButton("Cancel", onClick = onDismiss)
            }
        }
    }
}
