package app.localmind.assistant.ui.today

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.lobster.MailboxState
import app.localmind.assistant.domain.edition.SavedEdition
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.BinderNode
import app.localmind.assistant.domain.write.Project
import app.localmind.assistant.ui.books.BooksViewModel
import app.localmind.assistant.ui.common.AppMessages
import app.localmind.assistant.ui.common.WhileShown
import app.localmind.assistant.ui.home.HomeViewModel
import app.localmind.assistant.ui.lobster.catchLook
import app.localmind.assistant.ui.notes.NotesViewModel
import app.localmind.assistant.ui.study.FlashcardsViewModel
import app.localmind.assistant.ui.write.WritingViewModel

/** (3.0.4) The Today page, fed from the same models as the pages its tiles open, so the two never disagree. */
@Composable
fun TodayRoute(
    notes: NotesViewModel,
    flashcards: FlashcardsViewModel,
    writing: WritingViewModel,
    books: BooksViewModel,
    /** The Lobster's mailbox, when it's switched on. */
    lobster: MailboxState?,
    /** The newest paper, while it's today's. */
    paper: SavedEdition?,
    onAsk: () -> Unit,
    onNotes: () -> Unit,
    onFlashcards: () -> Unit,
    onWrite: () -> Unit,
    onBooks: () -> Unit,
    onLater: (String) -> Unit,
    onLobster: () -> Unit,
    onPaper: () -> Unit,
    onSuggestions: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
    home: HomeViewModel = hiltViewModel()
) {
    WhileShown {
        // What was being typed in Notes a moment ago is saved before anything moves.
        notes.flush()
        viewModel.watch()
    }
    val day by viewModel.day.collectAsStateWithLifecycle()
    val note by viewModel.note.collectAsStateWithLifecycle()
    val locked by viewModel.locked.collectAsStateWithLifecycle()
    val cards by flashcards.uiState.collectAsStateWithLifecycle()
    val projects by writing.projects.collectAsStateWithLifecycle()
    val papers by books.continueReading.collectAsStateWithLifecycle()
    val later by home.laterItems.collectAsStateWithLifecycle()
    val suggested by viewModel.suggested.collectAsStateWithLifecycle()

    val last = lastWritten(projects)
    // Finished (on its last page) isn't part-read.
    val inPaper = papers.firstOrNull { (_, at) -> at.page < at.pages - 1 }
    val inLater = later.filter { !it.archived && it.progress > 0f && it.progress < 1f }.maxByOrNull { it.openedAt }
    val usePaper = inPaper != null && (inLater == null || inPaper.second.at >= inLater.openedAt)
    val written by produceState(0, inPaper?.first?.id, usePaper) { value = if (usePaper) viewModel.writtenPages(inPaper.first.id) else 0 }

    val languages = cards.cards.associate { it.id to it.language }
    val catch = lobster?.catch.orEmpty()
    val unread = paper?.let { it.stories.size - it.readCount }?.coerceAtLeast(0) ?: 0

    TodayPage(
        TodayState(
            day = day, note = note, noteLocked = locked, suggested = suggested,
            cards = TodayState.Cards(
                cards.dueCount, cards.plan.minutes,
                cards.plan.items.mapNotNull { languages[it.id]?.label }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second },
                any = cards.cards.isNotEmpty()
            ),
            writing = last?.let { (p, d) -> Binder.today(p, day.toEpochDay()).let { t -> TodayState.Writing(d.title, p.title, t.written, t.goal) } },
            reading = when {
                usePaper -> inPaper.let { (b, at) ->
                    TodayState.Reading(
                        b.title, "p. ${at.page + 1} of ${at.pages}",
                        when (written) { 0 -> ""; 1 -> "1 page with your notes"; else -> "$written pages with your notes" },
                        "Open at p. ${at.page + 1}", "Library"
                    )
                }
                else -> inLater?.let { TodayState.Reading(it.title, "${it.minutesLeft} min left", it.site, "Carry on reading", "Later") }
            },
            lobster = if (lobster == null && paper == null) null else TodayState.Lobster(
                catch.size, catch.take(TITLES).map { c -> c.item?.let { catchLook(it).title } ?: "Something that couldn't be read" }, unread,
                read = when { catch.isNotEmpty() -> "Read"; unread > 0 || lobster == null -> "Open The Sloth Express"; else -> "Open the Lobster" }
            )
        ),
        TodayActions(
            ask = onAsk, suggestions = onSuggestions,
            openNote = { if (!locked) notes.openDay(day); onNotes() },
            tick = viewModel::tick,
            add = { viewModel.add(it).also { ok -> if (!ok) AppMessages.show("Today's list is full, at ${NoteRules.MAX_ITEMS}.") } },
            cards = { if (cards.review == null && cards.dueCount > 0) flashcards.start(); onFlashcards() },
            write = { last?.let { (p, d) -> writing.openAt(p.id, d.id) }; onWrite() },
            read = { if (usePaper) { books.open(inPaper.first); onBooks() } else if (inLater != null) onLater(inLater.id) else onBooks() },
            lobster = { if (catch.isNotEmpty() || (unread == 0 && lobster != null)) onLobster() else onPaper() }
        )
    )
}

/** The document you wrote in last, in the project you changed last. */
internal fun lastWritten(projects: List<Project>): Pair<Project, BinderNode>? {
    val p = projects.filter { it.deletedAt == 0L }.maxByOrNull { it.updatedAt } ?: return null
    fun docs(n: BinderNode): List<BinderNode> = if (n.isDocument) listOf(n) else n.children.flatMap(::docs)
    val all = p.roots.flatMap(::docs)
    // One just made has no words, and none changed: then the first.
    return (all.filter { it.updatedAt > 0 }.maxByOrNull { it.updatedAt } ?: all.firstOrNull())?.let { p to it }
}

private const val TITLES = 3
