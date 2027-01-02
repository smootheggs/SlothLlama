package app.localmind.assistant.ui.books

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.books.Book
import app.localmind.assistant.domain.books.PaperMark
import app.localmind.assistant.domain.books.PaperMarks
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.ui.ask.AskLauncher
import app.localmind.assistant.ui.ask.AskSubject
import app.localmind.assistant.ui.ask.AskText
import app.localmind.assistant.ui.ask.LocalAsk
import app.localmind.assistant.ui.ask.QuickAsk
import app.localmind.assistant.ui.common.AppMessages
import app.localmind.assistant.ui.common.windowRoom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlin.math.hypot

/** (3.1) Picking words in the PDF viewer: what's pressed, what's picked, and what was tapped. */
@Stable
internal class PaperPicks(
    val vm: PaperWordsViewModel, private val book: Book, private val scope: CoroutineScope, private val ask: AskLauncher,
    private val clipboard: ClipboardManager, private val haptic: HapticFeedback, listed: Boolean, private val onListed: (Boolean) -> Unit
) {
    var marks by mutableStateOf<List<PaperMark>>(emptyList())
    var quotes by mutableStateOf<List<Note>>(emptyList())
    var wide by mutableStateOf(false)
    /** The page's words are being read from its picture. */
    var looking by mutableStateOf(false)
        private set
    private var shownList by mutableStateOf(listed)
    var listed: Boolean
        get() = shownList
        set(v) { shownList = v; onListed(v) }

    var picked by mutableStateOf<PageSelection?>(null)
        private set
    /** The highlight that was tapped. */
    var open by mutableStateOf<PaperMark?>(null)
        private set
    /** Where the pages are, and what they're in: for a tap, which comes to the whole viewer. */
    val places = HashMap<Int, LayoutCoordinates>()
    var around: LayoutCoordinates? = null

    private var pages: PaperPages? = null

    /** A press that became a drag: where it began and is now, as shares of the page. */
    private data class Press(val page: Int, val from: Offset, val to: Offset, val held: Boolean = true, val whole: Boolean = false)
    private var press by mutableStateOf<Press?>(null)
    private var presses by mutableIntStateOf(0)

    fun clear() { picked = null; open = null; press = null }

    /** Takes a tap when there's something for it to do here. */
    fun tapped(at: Offset): Boolean {
        if (picked != null || open != null) { clear(); return true }
        val from = around?.takeIf { it.isAttached } ?: return false
        for ((page, place) in places) {
            if (!place.isAttached) continue
            val p = place.localPositionOf(from, at)
            val x = p.x / place.size.width; val y = p.y / place.size.height
            if (x !in 0f..1f || y !in 0f..1f) continue
            open = PaperMarks.at(marks, page, x, y)
            return open != null
        }
        return false
    }

    suspend fun PointerInputScope.pressesOn(page: Int) {
        fun share(o: Offset) = Offset(o.x / size.width, o.y / size.height)
        detectDragGesturesAfterLongPress(
            onDragStart = { at ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                clear()
                press = Press(page, share(at), share(at)); presses++
            },
            onDrag = { change, _ -> change.consume(); press = press?.copy(to = share(change.position)) },
            onDragEnd = { press = press?.copy(held = false) },
            onDragCancel = { press = press?.copy(held = false) }
        )
    }

    fun whole(page: Int) { clear(); press = Press(page, Offset.Zero, Offset(1f, 1f), held = false, whole = true); presses++ }

    /** Follows the page you're on and your finger. Called where the viewer's own state is. */
    @Composable
    fun Follow(pages: PaperPages?, current: Int) {
        this.pages = pages
        val m by vm.marks.collectAsStateWithLifecycle()
        val q by vm.quotes.collectAsStateWithLifecycle()
        marks = m; quotes = q; wide = windowRoom().wide
        DisposableEffect(book.id) { vm.open(book); onDispose { vm.leave() } }
        BackHandler(enabled = picked != null || open != null) { clear() }
        // Stayed on a page: its words are ready before they're pressed.
        LaunchedEffect(pages, current) { if (pages != null) { delay(SETTLED_MS); vm.ready(current) } }
        LaunchedEffect(presses) { if (presses > 0) follow() }
    }

    private suspend fun follow() {
        val first = press ?: return
        val slow = scope.launch { delay(SLOW_MS); looking = true }
        val words = try {
            vm.words(first.page) { pages?.page(first.page, READ_PX) }
        } finally {
            slow.cancel(); looking = false
        }
        if (words == null || words.isEmpty) { press = null; return AppMessages.show("No words can be read on this page.") }
        if (first.whole) { picked = PageSelection(first.page, words, 0, words.words.lastIndex); return }
        // On a margin or a picture: nothing's meant.
        val anchor = words.at(first.from.x, first.from.y) ?: run { press = null; return }
        snapshotFlow { press }.filterNotNull().transformWhile { emit(it); it.held }.collect { p ->
            val moved = hypot(p.to.x - p.from.x, p.to.y - p.from.y) > STILL
            picked = PageSelection(p.page, words, anchor, if (moved) words.nearest(p.to.x, p.to.y) ?: anchor else anchor, held = p.held)
        }
    }

    private fun askAbout(words: String) = ask.open(
        AskSubject(
            place = "passage", about = "the passage", hint = "Ask about the passage…",
            quick = listOf(QuickAsk("Explain", "Explain the attached passage plainly."), QuickAsk("Simplify", "Say the attached passage in simpler words."), QuickAsk("Translate", "Translate the attached passage into English, or into Spanish if it's in English.")),
            here = AskText("passage:pdf:${book.id}:${words.hashCode()}", "Passage from ${book.title}") { words.take(MAX_ASKED) }
        )
    )

    private fun copy(words: String) { clipboard.setText(AnnotatedString(words)); AppMessages.show("Copied") }

    private fun quote(page: Int, words: String) {
        vm.quote(page, words)
        // Beside the page, where there's room, you see it land.
        if (wide) listed = true
    }

    /** On page [index]: the colours [under] your writing, or the handles and the menu over it. */
    @Composable
    fun OnPage(index: Int, under: Boolean) {
        val mine = picked?.takeIf { it.page == index }
        if (under) {
            MarksOnPage(remember(marks, index) { marks.filter { it.page == index } }, remember(mine?.a, mine?.b, mine?.words) { mine?.picked })
            return
        }
        val tapped = open?.takeIf { it.page == index }
        if (mine == null && tapped == null) return
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth; val h = constraints.maxHeight
            Box(Modifier.fillMaxSize()) {
                if (mine != null) {
                    SelectionOnPage(mine, w, h, PickActions(
                        onColour = { c -> vm.highlight(index, mine.picked, c); clear() },
                        onQuote = { quote(index, mine.picked.text); clear() },
                        onAsk = { askAbout(mine.picked.text); clear() },
                        onCopy = { copy(mine.picked.text); clear() }
                    )) { change -> picked = picked?.let(change) }
                } else if (tapped != null) PickMenu(tapped.boxes, w, h, PickActions(
                    onColour = { c -> vm.recolour(tapped, c); clear() },
                    onQuote = { quote(index, tapped.text); clear() },
                    onAsk = { askAbout(tapped.text); clear() },
                    onCopy = { copy(tapped.text); clear() },
                    onRemove = { vm.remove(tapped); clear() }, colour = tapped.colour
                ))
            }
        }
    }

    private companion object {
        const val SETTLED_MS = 1_200L
        const val SLOW_MS = 350L
        /** A page is read from a picture this wide. */
        const val READ_PX = 1_800
        /** A finger that moved less than this, in page widths, hasn't moved. */
        const val STILL = 0.012f
        const val MAX_ASKED = 6_000
    }
}

@Composable
internal fun rememberPaperPicks(book: Book): PaperPicks {
    val vm: PaperWordsViewModel = hiltViewModel()
    val scope = rememberCoroutineScope()
    val ask = LocalAsk.current
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    var listed by rememberSaveable(book.id) { mutableStateOf(false) }
    return remember(book.id, vm) { PaperPicks(vm, book, scope, ask, clipboard, haptic, listed) { listed = it } }
}
