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
import app.localmind.assistant.domain.books.PdfZoom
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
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

/**
 * The pages of a PDF on the tablet, drawn by Android's own PDF renderer: nothing is sent
 * anywhere and no other app is needed. Pages are drawn as you scroll and a few are kept.
 */
private class PdfPages(context: Context, uri: Uri) : AutoCloseable {
    private val fd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: error("Couldn't open the file.")
    private val renderer = PdfRenderer(fd)
    private val lock = Mutex()
    private val cache = LruCache<Int, Bitmap>(6)
    @Volatile private var closed = false

    val count: Int = renderer.pageCount

    /** Width over height of each page, read once. */
    val ratios: List<Float> = (0 until count).map { i ->
        renderer.openPage(i).use { p -> if (p.height > 0) p.width.toFloat() / p.height else 0.75f }
    }

    suspend fun page(index: Int, widthPx: Int): Bitmap? = lock.withLock {
        if (closed) return@withLock null
        cache.get(index)?.takeIf { it.width == widthPx }?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            runCatching {
                renderer.openPage(index).use { p ->
                    val w = widthPx.coerceIn(200, 2400)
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
 */
@Composable
fun PdfViewer(
    book: Book,
    onClose: () -> Unit,
    onAsk: () -> Unit,
    startPage: Int = 0,
    onPage: (page: Int, pages: Int) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    BackHandler(onBack = onClose)
    var full by rememberSaveable(book.id) { mutableStateOf(false) }
    Immersive(full)
    // After the one above, so it's asked first: Back leaves full screen before the paper.
    BackHandler(enabled = full) { full = false }
    var zoom by rememberSaveable(book.id) { mutableFloatStateOf(PdfZoom.MIN) }
    var pill by remember { mutableStateOf(true) }
    LaunchedEffect(full, pill) {
        if (full && pill) {
            delay(PILL_MS)
            pill = false
        }
    }
    val pages: Result<PdfPages>? by produceState<Result<PdfPages>?>(null, book.file) {
        value = withContext(Dispatchers.IO) { runCatching { PdfPages(context, Uri.parse(book.file)) } }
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
    val current by remember { derivedStateOf { list.firstVisibleItemIndex } }
    var jumping by remember { mutableStateOf(false) }
    // (2.1) Where you are, kept as you go: the paper opens here next time.
    LaunchedEffect(opened) {
        val doc = opened ?: return@LaunchedEffect
        if (startPage >= doc.count) list.scrollToItem((doc.count - 1).coerceAtLeast(0))
        snapshotFlow { list.firstVisibleItemIndex }.distinctUntilChanged().collect { onPage(it, doc.count) }
    }
    Column(Modifier.fillMaxSize().background(P.Canvas)) {
        val doc = pages?.getOrNull()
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
                if (doc != null) IconButton(onClick = { full = true; pill = true }) {
                    Icon(Icons.Outlined.Fullscreen, contentDescription = "Full screen", tint = P.Muted)
                }
            }
        )
        when {
            pages == null -> Centered("Opening…")
            doc == null -> Centered("This PDF won't open here. It may be damaged or protected.")
            else -> BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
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
                                onTap = { if (full) pill = !pill },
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
                            PdfPage(doc, i, px)
                        }
                    }
                }
                if (full) FullScreenBar(
                    shown = pill, page = current, count = doc.count,
                    onPage = { to -> scope.launch { list.animateScrollToItem(to.coerceIn(0, doc.count - 1)) } },
                    onGoTo = { jumping = true },
                    onLeave = { full = false },
                    modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.displayCutout).padding(top = 12.dp)
                )
            }
        }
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
    shown: Boolean, page: Int, count: Int, onPage: (Int) -> Unit, onGoTo: () -> Unit, onLeave: () -> Unit, modifier: Modifier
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
            IconButton(onClick = onLeave) {
                Icon(Icons.Outlined.FullscreenExit, contentDescription = "Leave full screen", tint = P.Text)
            }
        }
    }
}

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
private fun PdfPage(doc: PdfPages, index: Int, widthPx: Int) {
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
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(doc.ratios[index].coerceIn(0.3f, 3f))
            .background(androidx.compose.ui.graphics.Color.White)
            .semantics { contentDescription = "Page ${index + 1}" }
    ) {
        bitmap?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxSize()) }
        if (failed) {
            Text(
                "Page ${index + 1} couldn't be drawn", color = androidx.compose.ui.graphics.Color(0xFF6E736C), fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
private fun Centered(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = P.Muted, fontSize = 15.sp)
    }
}
