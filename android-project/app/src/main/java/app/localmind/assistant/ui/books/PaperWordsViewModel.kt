package app.localmind.assistant.ui.books

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.books.PaperMarkStore
import app.localmind.assistant.data.books.PaperText
import app.localmind.assistant.data.ocr.TextReader
import app.localmind.assistant.data.reading.HighlightStore
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.books.Book
import app.localmind.assistant.domain.books.MarkColour
import app.localmind.assistant.domain.books.PageWords
import app.localmind.assistant.domain.books.PaperMark
import app.localmind.assistant.domain.books.PaperMarks
import app.localmind.assistant.domain.books.Picked
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.reading.Highlights
import app.localmind.assistant.ui.common.AppMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** (3.1) The words of the paper that's open: picking some, and what becomes of them. */
@HiltViewModel
class PaperWordsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: PaperMarkStore,
    private val notes: NotesStore,
    /** What comes back in the morning paper, and what Ask my tablet finds: a highlight here is one there too. */
    private val highlights: HighlightStore,
    private val reader: TextReader
) : ViewModel() {
    private val _book = MutableStateFlow<Book?>(null)
    private var text: PaperText? = null

    private val _marks = MutableStateFlow<List<PaperMark>>(emptyList())
    val marks: StateFlow<List<PaperMark>> = _marks.asStateFlow()

    /** What you've quoted from this paper, the last first. */
    val quotes: StateFlow<List<Note>> = combine(notes.notes, _book) { all, b ->
        if (b == null) emptyList() else all.filter { it.source?.book == b.id }.sortedByDescending { it.createdAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun open(book: Book) {
        if (_book.value?.id == book.id && text != null) return
        leave()
        _book.value = book
        text = PaperText(context, Uri.parse(book.file), reader)
        viewModelScope.launch {
            val kept = runCatching { store.of(book.id) }.onFailure { Log.w(TAG, "Highlights couldn't be read", it) }.getOrDefault(emptyList())
            if (_book.value?.id == book.id) _marks.value = kept
        }
    }

    fun leave() {
        text?.close(); text = null
        _book.value = null
        _marks.value = emptyList()
    }

    /** Gone through ahead of a press, when you stay on a page. A scan isn't read until it's asked for. */
    suspend fun ready(page: Int) { text?.own(page) }

    suspend fun words(page: Int, picture: suspend () -> Bitmap?): PageWords? = text?.let { t ->
        try {
            t.words(page, picture)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "A page's words couldn't be read", e); null
        }
    }

    private fun edit(said: String? = null, change: (List<PaperMark>) -> List<PaperMark>) {
        val b = _book.value ?: return
        viewModelScope.launch {
            runCatching { store.change(b.id, change) }
                .onSuccess { if (_book.value?.id == b.id) _marks.value = it; said?.let { s -> AppMessages.show(s) } }
                .onFailure { AppMessages.show("The highlight couldn't be saved: ${it.message ?: it.javaClass.simpleName}") }
        }
    }

    fun highlight(page: Int, p: Picked, colour: MarkColour) {
        val b = _book.value ?: return
        if (p.boxes.isEmpty()) return
        edit { it + PaperMark(UUID.randomUUID().toString(), page, colour, p.text.take(PaperMarks.MAX_TEXT), p.boxes, System.currentTimeMillis()) }
        highlights.add(p.text, b.title, WHERE)
    }

    fun recolour(m: PaperMark, colour: MarkColour) = edit { all -> all.map { if (it.id == m.id) it.copy(colour = colour) else it } }

    fun remove(m: PaperMark) {
        edit { all -> all.filterNot { it.id == m.id } }
        forget(listOf(m))
    }

    fun clear() {
        forget(_marks.value)
        edit { emptyList() }
    }

    /** Out of what comes back too, as it went in. */
    private fun forget(gone: List<PaperMark>) {
        val title = _book.value?.title?.trim()?.take(160) ?: return
        val texts = gone.mapTo(HashSet()) { Highlights.clean(it.text) }
        highlights.all.value.filter { it.where == WHERE && it.title == title && it.text in texts }.forEach { highlights.remove(it.id) }
    }

    fun quote(page: Int, words: String) {
        val b = _book.value ?: return
        notes.add("", quote = words, source = NoteSource(SourceKind.BOOK, b.title, PaperMarks.pageLabel(page), book = b.id))
        AppMessages.show("Quoted to Notes, with its page")
    }

    override fun onCleared() = leave()

    private companion object {
        const val TAG = "PaperWords"
        const val WHERE = "SlothBooks"
    }
}
