package app.localmind.assistant.ui.search

import app.localmind.assistant.data.files.yourPrefs
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.search.EverythingSearch
import app.localmind.assistant.domain.search.SearchHit
import app.localmind.assistant.domain.search.SearchKind
import app.localmind.assistant.domain.search.SearchRules
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the search page shows: the query it's for, whether it's still looking, and what it found. */
data class SearchState(val query: String = "", val searching: Boolean = false, val hits: List<SearchHit> = emptyList())

/**
 * (1.86) Search everything: the query, searched a moment after you stop typing (a new letter
 * cancels the search before it), the kind you're looking at, and your recent searches.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val engine: EverythingSearch
) : ViewModel() {
    private val prefs = context.yourPrefs("search")

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Null: every kind, a few of each. */
    private val _kind = MutableStateFlow<SearchKind?>(null)
    val kind: StateFlow<SearchKind?> = _kind.asStateFlow()

    private val _state = MutableStateFlow(SearchState())
    val state: StateFlow<SearchState> = _state.asStateFlow()

    private val _recent = MutableStateFlow(readRecent())
    val recent: StateFlow<List<String>> = _recent.asStateFlow()

    init {
        viewModelScope.launch {
            _query.debounce(DEBOUNCE_MS).distinctUntilChanged().collectLatest { q ->
                if (SearchRules.words(q).isEmpty()) {
                    _state.value = SearchState()
                    return@collectLatest
                }
                // What was found stays on screen while the next search runs.
                _state.value = _state.value.copy(query = q, searching = true)
                _state.value = SearchState(q, searching = false, hits = engine.search(q))
            }
        }
    }

    fun setQuery(q: String) {
        _query.value = q.take(SearchRules.MAX_QUERY)
        if (q.isBlank()) _kind.value = null
    }

    fun pickKind(k: SearchKind?) {
        _kind.value = k
    }

    /** Keeps the query among recent searches: when you open a result or press search. */
    fun keep() {
        val list = SearchRules.remember(_recent.value, _query.value)
        if (list == _recent.value) return
        _recent.value = list
        prefs.edit().putString(RECENT, list.joinToString(SEPARATOR)).apply()
    }

    fun clearRecent() {
        _recent.value = emptyList()
        prefs.edit().remove(RECENT).apply()
    }

    private fun readRecent(): List<String> =
        prefs.getString(RECENT, null)?.split(SEPARATOR)?.filter { it.isNotBlank() }.orEmpty()

    companion object {
        private const val DEBOUNCE_MS = 220L
        private const val RECENT = "recent"
        private const val SEPARATOR = "\n"
    }
}
