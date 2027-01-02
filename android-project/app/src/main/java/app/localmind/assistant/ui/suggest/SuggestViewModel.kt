package app.localmind.assistant.ui.suggest

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.data.suggest.CardWriter
import app.localmind.assistant.data.suggest.DoneForYou
import app.localmind.assistant.data.suggest.KeptCard
import app.localmind.assistant.data.suggest.SuggestState
import app.localmind.assistant.data.suggest.Suggestions
import app.localmind.assistant.domain.suggest.CardWriting
import app.localmind.assistant.domain.suggest.Filing
import app.localmind.assistant.domain.suggest.HowOften
import app.localmind.assistant.domain.suggest.Passage
import app.localmind.assistant.domain.suggest.ReadingCards
import app.localmind.assistant.domain.suggest.SuggestRoom
import app.localmind.assistant.domain.suggest.Suggestion
import app.localmind.assistant.domain.suggest.WordCards
import app.localmind.assistant.data.books.BookShelf
import app.localmind.assistant.domain.books.UserShelf
import app.localmind.assistant.ui.common.AppMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A card being looked at: kept or not, and as you've changed it. */
data class DraftRow(val front: String, val reading: String, val back: String, val example: String, val keep: Boolean = true, val check: Boolean = false)

data class DraftPage(
    val name: String, val language: StudyLanguage, val rows: List<DraftRow> = emptyList(),
    /** The model is writing them now. */
    val writing: Boolean = false, val error: String? = null, val passages: List<Passage> = emptyList(), val adding: Boolean = false
) {
    val kept: Int get() = rows.count { it.keep && it.front.isNotBlank() && it.back.isNotBlank() }
}

/** (3.1.1) The Suggestions page. Nothing here happens without a tap. */
@HiltViewModel
class SuggestViewModel @Inject constructor(
    private val suggestions: Suggestions,
    private val writer: CardWriter,
    private val cards: FlashcardRepository,
    shelf: BookShelf
) : ViewModel() {
    val found: StateFlow<List<Suggestion>?> = suggestions.found
    val state: StateFlow<SuggestState> = suggestions.state
    val shelves: StateFlow<List<UserShelf>> = shelf.shelves

    private val _draft = MutableStateFlow<DraftPage?>(null)
    val draft: StateFlow<DraftPage?> = _draft.asStateFlow()
    private var job: Job? = null

    private fun doing(what: String, work: suspend () -> Unit) = viewModelScope.launch {
        try { work() } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Log.w(TAG, what, e)
            AppMessages.show("$what: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** The page is open: looked at afresh, and Today has nothing new to say of it for a while. */
    fun opened() = doing("Couldn't look for suggestions") { suggestions.look(); suggestions.opened() }

    fun file(chosen: List<Filing>) = doing("Couldn't put them on your shelves") { suggestions.file(chosen) }
    fun tag(tag: String, ids: List<String>) = doing("Couldn't tag them") { suggestions.tag(tag, ids) }
    fun notNow(s: Suggestion) = doing("Couldn't put it aside") {
        AppMessages.show(if (suggestions.notNow(s)) "It won't be suggested again." else "Not for a week, then.")
    }
    fun undo(d: DoneForYou) = doing("Couldn't undo it") { suggestions.undo(d.id) }
    suspend fun reviewed(d: DoneForYou): Int = suggestions.reviewed(d)
    fun setOn(room: SuggestRoom, on: Boolean) = doing("Couldn't change it") { suggestions.setOn(room, on) }
    fun setOften(often: HowOften) = doing("Couldn't change it") { suggestions.setOften(often) }

    // --- the cards, before any is made ---

    fun show(s: WordCards) {
        _draft.value = DraftPage("your ${s.language.label} chats", s.language, s.words.map { DraftRow(it.term, it.pronunciation, it.meaning, it.example) })
    }

    fun show(s: ReadingCards) {
        val passages = CardWriting.pick(s.passages)
        _draft.value = DraftPage(s.name, StudyLanguage.IDEAS, writing = true, passages = passages)
        write(s.name, passages)
    }

    fun again() { _draft.value?.let { d -> _draft.value = d.copy(rows = emptyList(), writing = true, error = null); write(d.name, d.passages) } }

    private fun write(name: String, passages: List<Passage>) {
        job = viewModelScope.launch {
            var error: String? = null
            try {
                val have = cards.cards.first().filter { it.language == StudyLanguage.IDEAS }.mapTo(HashSet()) { it.term }
                writer.write(name, passages, have) { all ->
                    // Those already there may have been changed by you: only new ones join.
                    _draft.update { d -> d?.copy(rows = d.rows + all.drop(d.rows.size).map { DraftRow(it.question, "", it.answer, it.from, keep = !it.check, check = it.check) }) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "The cards couldn't be written", e)
                error = e.message ?: "The model couldn't write them."
            }
            _draft.update { d -> d?.copy(writing = false, error = error ?: if (d.rows.isEmpty()) "The model wrote nothing that could be a card." else null) }
        }
    }

    fun change(index: Int, row: DraftRow) = _draft.update { d -> d?.copy(rows = d.rows.mapIndexed { i, r -> if (i == index) row else r }) }

    /** No more of them: those already written stay, to choose from. */
    fun stop() {
        if (_draft.value?.writing != true) return
        job?.cancel()
        _draft.update { it?.copy(writing = false) }
        viewModelScope.launch { writer.stop() }
    }

    fun close() { stop(); _draft.value = null }

    fun add() {
        val d = _draft.value?.takeIf { !it.writing && !it.adding && it.kept > 0 } ?: return
        _draft.value = d.copy(adding = true)
        doing("Couldn't add the cards") {
            try {
                val kept = d.rows.filter { it.keep && it.front.isNotBlank() && it.back.isNotBlank() }
                val n = suggestions.keep(kept.map { KeptCard(d.language, it.front.trim(), it.reading.trim(), it.back.trim(), it.example.trim()) }, d.name, d.passages)
                _draft.value = null
                AppMessages.show(when (n) { 0 -> "You have those cards already."; 1 -> "1 card added. It comes up in your next review."; else -> "$n cards added. They come up in your next reviews." })
            } finally {
                _draft.update { it?.copy(adding = false) }
            }
        }
    }

    override fun onCleared() {
        if (_draft.value?.writing == true) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { writer.stop() }
        super.onCleared()
    }

    private companion object { const val TAG = "Suggest" }
}
