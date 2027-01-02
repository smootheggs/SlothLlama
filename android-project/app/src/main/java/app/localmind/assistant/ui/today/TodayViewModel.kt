package app.localmind.assistant.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.ink.InkStore
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.ink.PaperInk
import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

/** (3.0.4) The Today page's own part: the day, and its note. What the other tiles show comes from their own pages' models. */
@HiltViewModel
class TodayViewModel @Inject constructor(private val notes: NotesStore, private val ink: InkStore) : ViewModel() {
    private val _day = MutableStateFlow(LocalDate.now())
    val day: StateFlow<LocalDate> = _day.asStateFlow()

    /** Today's note, or null while there isn't one (or it's locked). */
    val note: StateFlow<Note?> = combine(notes.notes, _day) { all, day -> find(all, day) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, find(notes.notes.value, _day.value))

    val locked: StateFlow<Boolean> = combine(Locks.status, _day) { s, day -> s.has(Locks.Kind.NOTE, DayNotes.id(day)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Locks.isLocked(Locks.Kind.NOTE, DayNotes.id(_day.value)))

    /** (3.0.5) Before today's note is started, what your Daily template will start it with. */
    private fun find(all: List<Note>, day: LocalDate): Note? =
        DayNotes.id(day).let { id -> all.firstOrNull { it.id == id } } ?: notes.startOf(day).takeUnless { it.isEmpty }

    /**
     * While the page shows: keeps the day right (past midnight, or the clock changed), and moves over what
     * earlier days left unticked, now and when a sync brings more.
     */
    suspend fun watch() = coroutineScope {
        launch {
            while (true) {
                _day.value = LocalDate.now()
                delay(DAY_CHECK_MS)
            }
        }
        combine(notes.notes, _day) { _, day -> day }.collect { withContext(Dispatchers.Default) { notes.carryTo(it) } }
    }

    /** Ticks or unticks [item], the one at [index] as shown: if the list has changed since, the first that says the same. */
    fun tick(index: Int, item: CheckItem, done: Boolean) = notes.changeDay(_day.value) { n ->
        val at = index.takeIf { n.checklist.getOrNull(it)?.text == item.text } ?: n.checklist.indexOfFirst { it.text == item.text }
        if (at < 0) n else n.copy(checklist = n.checklist.toMutableList().also { it[at] = it[at].copy(done = done) })
    }

    /** Adds to today's list, starting today's note if need be. False when the list is full. */
    fun add(text: String): Boolean {
        if (text.isBlank()) return true
        if ((note.value?.checklist?.size ?: 0) >= NoteRules.MAX_ITEMS) return false
        notes.changeDay(_day.value) { it.copy(checklist = it.checklist + CheckItem(text)) }
        return true
    }

    /** How many of a paper's pages you've written on. */
    suspend fun writtenPages(bookId: String): Int =
        runCatching { ink.load(PaperInk.idFor(bookId))?.pages?.count { it.strokes.isNotEmpty() } }.getOrNull() ?: 0

    private companion object {
        const val DAY_CHECK_MS = 30_000L
    }
}
