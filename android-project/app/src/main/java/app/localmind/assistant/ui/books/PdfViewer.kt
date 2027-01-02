package app.localmind.assistant.ui.books

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import app.localmind.assistant.domain.books.PaperCopyRules
import app.localmind.assistant.domain.books.PdfZoom
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.PaperInk
import app.localmind.assistant.ui.ink.InkPainter
import app.localmind.assistant.ui.ink.NotepadViewModel
import app.localmind.assistant.ui.ink.PaperWriting
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.ui.draw.clip
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.ui.common.FloatingPill
import app.localmind.assistant.ui.common.Immersive
import app.localmind.assistant.ui.common.PillDivider
import kotlinx.coroutines.delay
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.domain.books.Book
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** (3.1) What the viewer needs of a PDF. Tests draw their own, as Android's renderer isn't there for them. */
internal interface PaperPages : AutoCloseable {
    val count: Int
    /** Width over height of each page. */
    val ratios: List<Float>
    suspend fun page(index: Int, widthPx: Int): Bitmap?

    companion object { internal var sample: ((Context, Uri) -> PaperPages)? = null }
}

/**
 * The pages of a PDF on the tablet, drawn by Android's own PDF renderer: nothing is sent
 * anywhere and no other app is needed. Pages are drawn as you scroll and a few are kept.
 */
private class PdfPages(context: Context, uri: Uri) : PaperPages {
    private val fd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: error("Couldn't open the file.")
    private val renderer = PdfRenderer(fd)
    private val lock = Mutex()
    /** (2.94) Kept by size, not count: a page drawn for a zoom or for writing on is many times a small one. */
    private val cache = object : LruCache<Int, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }
    @Volatile private var closed = false

    override val count: Int = renderer.pageCount

    /** Width over height of each page, read once. */
    override val ratios: List<Float> = (0 until count).map { i ->
        renderer.openPage(i).use { p -> if (p.height > 0) p.width.toFloat() / p.height else 0.75f }
    }

    override suspend fun page(index: Int, widthPx: Int): Bitmap? = lock.withLock {
        if (closed || index !in 0 until count) return@withLock null
        val w = widthPx.coerceIn(200, 2400)
        cache.get(index)?.takeIf { it.width == w }?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            runCatching {
                renderer.openPage(index).use { p ->
                    val h = (w / ratios[index]).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(AndroidColor.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }.getOrNull()
        }?.also { cache.put(index, it) }
    }

    /**
     * (2.92) Closed once no page is being drawn: a page renders on IO under [lock], and closing the
     * renderer and its file under it (leaving the paper mid-render) could crash in native code.
     * Now, if a page is being drawn, the close waits for it, off the main thread.
     */
    override fun close() {
        closed = true
        if (lock.tryLock()) {
            try { shut() } finally { lock.unlock() }
        } else closer.launch { lock.withLock { shut() } }
    }

    private fun shut() {
        runCatching { renderer.close() }
        runCatching { fd.close() }
    }

    private companion object {
        val closer = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
        const val CACHE_BYTES = 80 * 1024 * 1024
    }
}

/**
 * A PDF's pages. (2.1) It opens at [startPage] (from 0), reports the page you're on through
 * [onPage] as you read, takes you to any page from the page number in its bar, and [onAsk]
 * opens the app's Ask about the paper.
 *
 * (2.90) Pinch to zoom (to 4 times), a double tap to zoom in or back, and full screen: the pages
 * edge to edge, with a pill for the page and the way out that fades after a moment of reading
 * (a tap brings it back). Full screen lasts while the paper is open, as on a handwritten note.
 *
 * (2.94) ✎ writes on the page you're at, with the notepad's tools ([PaperWriting]); Done comes
 * back to reading there. Your writing shows on its pages as you read, and a page you've written
 * on is marked. It's kept beside the paper ([PaperInk]); the PDF file is never changed.
 *
 * (3.1) Press and hold a word, and drag over the ones you want: highlight them in one of four colours, quote them to
 * Notes with the page, ask about them, or copy them. A tap on a highlight changes or removes it. They're kept beside the
 * paper too ([PaperMarks]), and listed with your quotes and written pages ([PaperNotesList]).
 */
@Composable
fun PdfViewer(
    book: Book,
    onClose: () -> Unit,
    onAsk: () -> Unit,
    startPage: Int = 0,
    onPage: (page: Int, pages: Int) -> Unit = { _, _ -> },
    /** (3.1) A quote of yours from this paper, to open in Notes. */
    onNote: (app.localmind.assistant.domain.notes.Note) -> Unit = {}
) {
    val context = LocalContext.current
    val picks = rememberPaperPicks(book)
    BackHandler(onBack = onClose)
    var full by rememberSaveable(book.id) { mutableStateOf(false) }
    Immersive(full)
    // After the one above, so it's asked first: Back leaves full screen before the paper.
    BackHandler(enabled = full) { full = false }
    var zoom by rememberSaveable(book.id) { mutableFloatStateOf(PdfZoom.MIN) }
    // (2.94) Writing on the pages, with the notepad's tools and its view model (one per screen).
    val notepad: NotepadViewModel = hiltViewModel()
    var writing by rememberSaveable(book.id) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    val inkId = remember(book.id) { PaperInk.idFor(book.id) }
    val inkUi by notepad.ui.collectAsStateWithLifecycle()
    val ink = inkUi.doc?.takeIf { it.id == inkId }
    val written = remember(ink) { ink?.let(PaperInk::written).orEmpty() }
    DisposableEffect(notepad) { onDispose { notepad.flush() } }
    // (2.95) A copy of the paper with your notes: how far it's got, and how it went.
    var copying by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var copyJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var copyNote by remember { mutableStateOf<String?>(null) }
    var pill by remember { mutableStateOf(true) }
    LaunchedEffect(full, pill) {
        if (full && pill) {
            delay(PILL_MS)
            pill = false
        }
    }
    val pages: Result<PaperPages>? by produceState<Result<PaperPages>?>(null, book.file) {
        value = withContext(Dispatchers.IO) { runCatching { PaperPages.sample?.invoke(context, Uri.parse(book.file)) ?: PdfPages(context, Uri.parse(book.file)) } }
    }
    // Close the PDF this effect was set up with, never whatever `pages` holds by then: reading
    // the state in onDispose closed the document the moment it finished opening, so every page
    // stayed blank.
    val opened = pages?.getOrNull()
    DisposableEffect(opened) {
        onDispose { opened?.close() }
    }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = startPage.coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    /** (2.95) Makes the copy with [work], one at a time; [done] is said after (none for a send, whose sheet shows). */
    val runCopy: (suspend (onPage: (Int, Int) -> Unit) -> Unit, String?) -> Unit = { work, done ->
        if (copyJob?.isActive != true) {
            copying = 0 to (pages?.getOrNull()?.count ?: 0)
            copyJob = scope.launch {
                val result = runCatching { work { d, of -> copying = d to of } }
                copying = null
                copyNote = result.fold(
                    onSuccess = { done },
                    onFailure = { e -> if (e is kotlinx.coroutines.CancellationException) null else "Couldn't make the copy: ${e.message ?: e.javaClass.simpleName}" }
                )
            }
        }
    }
    // Your writing as it is now (the latest, saved or not), for the copy.
    val inkForCopy = { notepad.ui.value.doc?.takeIf { it.id == inkId } }
    val saveCopy = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument(PaperCopy.MIME)
    ) { to ->
        if (to != null) {
            val from = inkForCopy()
            runCopy({ onPage -> PaperCopy.saveTo(context, Uri.parse(book.file), from, picks.vm.marks.value, book.title, to, onPage) }, "Saved: a copy of the paper with your notes in it. The paper itself is as it was.")
        }
    }
    val sendCopy = {
        val from = inkForCopy()
        runCopy({ onPage ->
            val sheet = PaperCopy.shareIntent(context, Uri.parse(book.file), from, picks.vm.marks.value, book.title, onPage)
            runCatching { context.startActivity(sheet) }.onFailure { error("no app here can take it") }
        }, null)
    }
    val current by remember { derivedStateOf { list.firstVisibleItemIndex } }
    var jumping by remember { mutableStateOf(false) }
    // (2.1) Where you are, kept as you go: the paper opens here next time.
    LaunchedEffect(opened) {
        val doc = opened ?: return@LaunchedEffect
        if (startPage >= doc.count) list.scrollToItem((doc.count - 1).coerceAtLeast(0))
        // (2.94) Your writing on this paper, ready to show and to add to.
        notepad.openPaper(book.id, doc.ratios, list.firstVisibleItemIndex)
        snapshotFlow { list.firstVisibleItemIndex }.distinctUntilChanged().collect { onPage(it, doc.count) }
    }
    picks.Follow(opened, current)
    val writingOn = pages?.getOrNull()
    if (writing && writingOn != null) {
        PaperWriting(
            vm = notepad, title = book.title, full = full, onFull = { full = it },
            picture = { i, w -> writingOn.page(i, w) },
            onDone = {
                writing = false
                val at = notepad.ui.value.page
                scope.launch { list.scrollToItem(at.coerceIn(0, writingOn.count - 1)) }
            }
        )
        return
    }
    Column(Modifier.fillMaxSize().background(P.Canvas)) {
        val doc = pages?.getOrNull()
        val write = {
            picks.clear()
            notepad.openPaper(book.id, doc?.ratios.orEmpty(), current)
            writing = true
        }
        if (!full) SlothTopBar(
            title = book.title,
            subtitle = if (doc == null) book.fileName else "on this tablet",
            onBack = onClose,
            actions = {
                if (doc != null && doc.count > 1) {
                    androidx.compose.material3.TextButton(
                        onClick = { jumping = true },
                        modifier = Modifier.semantics { contentDescription = "Page ${current + 1} of ${doc.count}. Go to a page" }
                    ) { Text("p. ${current + 1} / ${doc.count}", color = P.Text, style = SlothType.Body) }
                }
                app.localmind.assistant.ui.trading.QuietButton("Ask", onClick = onAsk)
                if (doc != null) IconButton(onClick = write) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Write on this page", tint = P.Muted)
                }
                if (doc != null) IconButton(onClick = { full = true; pill = true }) {
                    Icon(Icons.Outlined.Fullscreen, contentDescription = "Full screen", tint = P.Muted)
                }
                if (doc != null) Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = P.Muted) }
                    PaperMenu(
                        open = menu, written = written, kept = picks.marks.size + picks.quotes.size, onDismiss = { menu = false },
                        onList = { menu = false; picks.listed = true },
                        hasMarks = picks.marks.isNotEmpty(),
                        onGo = { p -> menu = false; scope.launch { list.scrollToItem(p.coerceIn(0, doc.count - 1)) } },
                        onSave = { menu = false; notepad.flush(); saveCopy.launch(PaperCopyRules.fileName(book.title)) },
                        onSend = { menu = false; notepad.flush(); sendCopy() },
                        onClear = { menu = false; clearing = true }
                    )
                }
            }
        )
        when {
            pages == null -> Centered("Opening…")
            doc == null -> Centered("This PDF won't open here. It may be damaged or protected.")
            else -> androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                // Fitted: the page's width (to 900 dp beside the bars; the whole screen in full
                // screen), then as wide as the zoom makes it, drawn again in half steps.
                val fitted = if (full) maxWidth else minOf(maxWidth, 900.dp)
                val width = fitted * zoom
                val basePx = with(LocalDensity.current) { fitted.roundToPx() }
                val px = PdfZoom.renderPx(basePx, zoom)
                val across = rememberScrollState()
                val zoomNow by rememberUpdatedState(zoom)
                Box(
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { picks.around = it }
                        // Two fingers zoom; one still scrolls (the list) and moves across (when zoomed).
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    if (ev.changes.count { it.pressed } >= 2) {
                                        val f = ev.calculateZoom()
                                        if (f != 1f) zoom = PdfZoom.pinched(zoomNow, f)
                                        ev.changes.forEach { it.consume() }
                                    }
                                } while (ev.changes.any { it.pressed })
                            }
                        }
                        .pointerInput(full) {
                            detectTapGestures(
                                onTap = { at -> if (!picks.tapped(at) && full) pill = !pill },
                                onDoubleTap = { zoom = PdfZoom.tapped(zoomNow) }
                            )
                        }
                        .then(if (zoom > PdfZoom.MIN) Modifier.horizontalScroll(across) else Modifier),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        state = list,
                        modifier = Modifier.width(width).fillMaxHeight(),
                        contentPadding = if (full) PaddingValues(vertical = 4.dp) else PaddingValues(vertical = 16.dp, horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (full) 4.dp else 12.dp)
                    ) {
                        items(doc.count) { i ->
                            PdfPage(doc, i, px, ink, picks)
                        }
                    }
                }
                if (full) FullScreenBar(
                    shown = pill, page = current, count = doc.count,
                    onPage = { to -> scope.launch { list.animateScrollToItem(to.coerceIn(0, doc.count - 1)) } },
                    onGoTo = { jumping = true },
                    onWrite = write,
                    onLeave = { full = false },
                    modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.displayCutout).padding(top = 12.dp)
                )
                if (picks.looking) Text(
                    "Reading the page's words…", color = P.Text, style = SlothType.Small,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).clip(app.localmind.assistant.ui.theme.SlothShapes.Round).background(P.Elevated).padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            if (picks.listed && !full) {
                val go: (Int) -> Unit = { p -> scope.launch { list.scrollToItem(p.coerceIn(0, doc.count - 1)) } }
                if (picks.wide) {
                    androidx.compose.material3.VerticalDivider(color = P.Border)
                    PaperNotesList(picks.marks, picks.quotes, written, Modifier.width(300.dp).fillMaxHeight(), onPage = go, onNote = onNote, onClose = { picks.listed = false })
                } else @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class) androidx.compose.material3.ModalBottomSheet(onDismissRequest = { picks.listed = false }, containerColor = P.Card) {
                    PaperNotesList(picks.marks, picks.quotes, written, Modifier.fillMaxWidth(), onPage = { picks.listed = false; go(it) }, onNote = onNote, onClose = { picks.listed = false })
                }
            }
            }
        }
    }
    copying?.let { (done, of) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            containerColor = P.Elevated,
            title = { Text("Making the copy", color = P.Text, style = SlothType.Heading) },
            text = {
                Column {
                    Text(if (of > 0) "Page $done of $of, with your notes drawn in" else "Opening the paper", color = P.Muted, style = SlothType.Body)
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { if (of > 0) done / of.toFloat() else 0f },
                        color = P.Accent, trackColor = P.Border,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                    )
                }
            },
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { copyJob?.cancel() }) { Text("Cancel", color = P.Muted) } }
        )
    }
    copyNote?.let { note ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { copyNote = null },
            containerColor = P.Elevated,
            text = { Text(note, color = P.Text, style = SlothType.Body) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { copyNote = null }) { Text("OK", color = P.Accent) } }
        )
    }
    if (clearing) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { clearing = false },
            containerColor = P.Elevated,
            title = { Text("Clear your notes on this paper?", color = P.Text, style = SlothType.Heading) },
            text = {
                Text(
                    listOfNotNull(
                        written.size.takeIf { it > 0 }?.let { "your writing on ${if (it == 1) "1 page" else "$it pages"}" },
                        picks.marks.size.takeIf { it > 0 }?.let { if (it == 1) "1 highlight" else "$it highlights" }
                    ).joinToString(" and ").replaceFirstChar { it.uppercase() } + " will go, and can't be brought back with Undo. The PDF stays as it is, and so do quotes you've sent to Notes.",
                    color = P.Muted, style = SlothType.Body
                )
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { clearing = false; if (written.isNotEmpty()) notepad.clearPaper(book.id); if (picks.marks.isNotEmpty()) picks.vm.clear() }) { Text("Clear", color = P.Danger) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { clearing = false }) { Text("Keep", color = P.Muted) } }
        )
    }
    val doc = pages?.getOrNull()
    if (jumping && doc != null) {
        GoToPage(current, doc.count, onDismiss = { jumping = false }) { page ->
            jumping = false
            scope.launch { list.scrollToItem(page) }
        }
    }
}

/** (2.90) How long full screen's pill stays before it fades, while you read. */
private const val PILL_MS = 3000L

/** (2.90) Full screen's pill: ‹ the page (tap it to go to any) ›, and the way out. */
@Composable
private fun FullScreenBar(
    shown: Boolean, page: Int, count: Int, onPage: (Int) -> Unit, onGoTo: () -> Unit, onWrite: () -> Unit, onLeave: () -> Unit, modifier: Modifier
) {
    AnimatedVisibility(visible = shown, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        FloatingPill {
            IconButton(onClick = { onPage(page - 1) }, enabled = page > 0) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous page", tint = if (page > 0) P.Text else P.Border)
            }
            androidx.compose.material3.TextButton(
                onClick = onGoTo,
                modifier = Modifier.semantics { contentDescription = "Page ${page + 1} of $count. Go to a page" }
            ) { Text("p. ${page + 1} / $count", color = P.Text, style = SlothType.Small) }
            IconButton(onClick = { onPage(page + 1) }, enabled = page < count - 1) {
                Icon(Icons.Outlined.ChevronRight, contentDescription = "Next page", tint = if (page < count - 1) P.Text else P.Border)
            }
            PillDivider()
            // (2.94) Write on this page, staying in full screen.
            IconButton(onClick = onWrite) {
                Icon(Icons.Outlined.Edit, contentDescription = "Write on this page", tint = P.Text)
            }
            IconButton(onClick = onLeave) {
                Icon(Icons.Outlined.FullscreenExit, contentDescription = "Leave full screen", tint = P.Text)
            }
        }
    }
}

/**
 * (2.94) The paper's ⋯: the pages you've written on (a tap goes to one), and clearing your notes
 * (asked first). (2.95) A copy of the paper with your notes in it, saved where you pick or sent.
 * The PDF itself is never changed.
 */
@Composable
private fun PaperMenu(
    open: Boolean, written: List<Int>, kept: Int, hasMarks: Boolean, onList: () -> Unit, onDismiss: () -> Unit, onGo: (Int) -> Unit, onSave: () -> Unit, onSend: () -> Unit, onClear: () -> Unit
) {
    androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = onDismiss, modifier = Modifier.background(P.Elevated)) {
        // (3.1) Highlights, quotes and written pages together.
        androidx.compose.material3.DropdownMenuItem(
            text = { Text(if (kept > 0) "Highlights and quotes · $kept" else "Highlights and quotes", color = P.Text, style = SlothType.Body) },
            onClick = onList
        )
        if (written.isEmpty() && !hasMarks) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Nothing on this paper yet. ✎ writes on a page; press and hold its words to pick some.", color = P.Muted, style = SlothType.Small) },
                onClick = onDismiss, enabled = false
            )
            return@DropdownMenu
        }
        if (written.isNotEmpty()) androidx.compose.material3.DropdownMenuItem(
            text = { Text("Pages I've written on", color = P.Faint, style = SlothType.Label) },
            onClick = {}, enabled = false
        )
        written.take(MENU_PAGES).forEach { p ->
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("Page ${p + 1}", color = P.Text, style = SlothType.Body) },
                onClick = { onGo(p) }
            )
        }
        if (written.size > MENU_PAGES) androidx.compose.material3.DropdownMenuItem(
            text = { Text("and ${written.size - MENU_PAGES} more", color = P.Muted, style = SlothType.Small) },
            onClick = {}, enabled = false
        )
        androidx.compose.material3.HorizontalDivider(color = P.Border)
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("Save a copy with my notes", color = P.Text, style = SlothType.Body) },
            onClick = onSave
        )
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("Send with my notes", color = P.Text, style = SlothType.Body) },
            onClick = onSend
        )
        androidx.compose.material3.HorizontalDivider(color = P.Border)
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("Clear my notes on this paper", color = P.Danger, style = SlothType.Body) },
            onClick = onClear
        )
    }
}

/** (2.94) The written pages the ⋯ menu lists by name; past this it says how many more. */
private const val MENU_PAGES = 12

/** (2.94) Your writing over a page as you read is drawn at most this wide (it's scaled up when zoomed). */
private const val INK_MAX_PX = 1600

/** (2.1) A slider and a number: any page in two moves. [current] and the result count from 0. */
@Composable
private fun GoToPage(current: Int, count: Int, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var page by remember { mutableFloatStateOf((current + 1).toFloat()) }
    var typed by remember { mutableStateOf((current + 1).toString()) }
    val go = { onGo((typed.toIntOrNull() ?: page.roundToInt()).coerceIn(1, count) - 1) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Elevated,
        title = { Text("Go to page", color = P.Text) },
        text = {
            Column {
                androidx.compose.material3.Slider(
                    value = page,
                    onValueChange = { page = it; typed = it.roundToInt().toString() },
                    valueRange = 1f..count.toFloat(),
                    colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = P.Accent, activeTrackColor = P.Accent, inactiveTrackColor = P.Border),
                    modifier = Modifier.semantics { contentDescription = "Page" }
                )
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = typed,
                        onValueChange = { v -> typed = v.filter(Char::isDigit).take(6); typed.toIntOrNull()?.let { page = it.coerceIn(1, count).toFloat() } },
                        singleLine = true,
                        textStyle = SlothType.Title.copy(color = P.Text),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(P.Accent),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Go
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { go() }),
                        modifier = Modifier.width(80.dp).background(P.Card).padding(horizontal = 12.dp, vertical = 10.dp)
                            .semantics { contentDescription = "Page number" }
                    )
                    Text("of $count", color = P.Muted, style = SlothType.Body, modifier = Modifier.padding(start = 12.dp))
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = go) { Text("Go", color = P.Accent) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel", color = P.Muted) } }
    )
}

@Composable
private fun PdfPage(doc: PaperPages, index: Int, widthPx: Int, ink: InkDoc?, picks: PaperPicks) {
    // (2.92) Kept per page, not per width: zooming draws the page again, sharper, and the old
    // picture stays (scaled) until the new one is ready. Keyed on the width too, the page went
    // white at every step of a zoom.
    var bitmap by remember(index) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(index) { mutableStateOf(false) }
    LaunchedEffect(index, widthPx) {
        val drawn = doc.page(index, widthPx)
        if (drawn != null) bitmap = drawn
        failed = drawn == null && bitmap == null
    }
    // (2.94) Your writing on this page, drawn see-through over it (again only when it changes).
    val inkPage = ink?.pages?.getOrNull(index)?.takeIf(PaperInk::hasInk)
    var inkPicture by remember(index) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val inkKey = inkPage?.let { System.identityHashCode(it) }
    LaunchedEffect(inkKey, widthPx) {
        val from = ink
        inkPicture = if (inkPage == null || from == null) null else withContext(Dispatchers.Default) {
            runCatching {
                InkPainter.picture(from, index, widthPx.coerceAtMost(INK_MAX_PX), clear = true, height = PaperInk.heightOf(doc.ratios[index]))?.asImageBitmap()
            }.getOrNull()
        }
    }
    DisposableEffect(index) { onDispose { picks.places.remove(index) } }
    Box(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { picks.places[index] = it }
            .pointerInput(index) { with(picks) { pressesOn(index) } }
            // (2.94) The shape the writing is kept in, so it sits on the words it was written over.
            .aspectRatio(PaperInk.ratio(doc.ratios[index]))
            .background(androidx.compose.ui.graphics.Color.White)
            .semantics {
                contentDescription = if (inkPage != null) "Page ${index + 1}, with your notes" else "Page ${index + 1}"
                // Without a finger to drag: the whole page, whose ends can then be moved.
                customActions = listOf(androidx.compose.ui.semantics.CustomAccessibilityAction("Pick this page's words") { picks.whole(index); true })
            }
    ) {
        bitmap?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) }
        picks.OnPage(index, under = true)
        inkPicture?.let { Image(it, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) }
        if (inkPage != null) Text(
            "✎ your notes", color = P.Accent, style = SlothType.Label,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                .clip(app.localmind.assistant.ui.theme.SlothShapes.Round).background(P.AccentSoft)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )
        if (failed) {
            Text(
                "Page ${index + 1} couldn't be drawn", color = androidx.compose.ui.graphics.Color(0xFF6E736C), fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        picks.OnPage(index, under = false)
    }
}

@Composable
private fun Centered(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = P.Muted, fontSize = 15.sp)
    }
}
