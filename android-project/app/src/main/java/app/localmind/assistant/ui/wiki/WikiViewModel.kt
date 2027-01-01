package app.localmind.assistant.ui.wiki

import app.localmind.assistant.data.files.yourPrefs
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.library.WikiFile
import app.localmind.assistant.data.library.WikiFound
import app.localmind.assistant.data.library.WikiShelf
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** (1.99) An article read lately: where it is ("<file id>|<path>"), its title and its file's language. */
data class WikiRecent(val ref: String, val title: String, val lang: String)

/** (1.99) Where the Wikipedia screen's search looks: titles as you type, or the words inside articles. */
enum class WikiMode { TITLES, INSIDE }

/** (1.99) An article to open, and the words to find in it (from a search inside articles). */
data class WikiOpen(val ref: String, val find: String = "")

/**
 * (1.99) The Wikipedia screen: search across your Kiwix files (titles as you type, words inside
 * articles), what you read lately, a random article, and look-ups from the rest of the app (an
 * Atlas place, a story's place, a word selected in another app, a chat's source). Opening an
 * article is the reader's: this asks it to, through [open].
 */
@HiltViewModel
class WikiViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val shelf: WikiShelf,
    library: app.localmind.assistant.data.library.LibraryStore
) : ViewModel() {

    private val prefs = context.yourPrefs("wiki")

    private val _files = MutableStateFlow<List<WikiFile>?>(null)
    /** Your Kiwix files (null until read). */
    val files: StateFlow<List<WikiFile>?> = _files.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _mode = MutableStateFlow(WikiMode.TITLES)
    val mode: StateFlow<WikiMode> = _mode.asStateFlow()

    private val _only = MutableStateFlow<Long?>(null)
    /** One file to search, or all (null). */
    val only: StateFlow<Long?> = _only.asStateFlow()

    private val _results = MutableStateFlow<List<WikiFound>>(emptyList())
    val results: StateFlow<List<WikiFound>> = _results.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val _recent = MutableStateFlow(readRecent())
    val recent: StateFlow<List<WikiRecent>> = _recent.asStateFlow()

    private val _open = MutableStateFlow<WikiOpen?>(null)
    /** An article to open now; the screen hands it to the reader and calls [opened]. */
    val open: StateFlow<WikiOpen?> = _open.asStateFlow()

    private val _others = MutableStateFlow<List<WikiFound>>(emptyList())
    /** The article being read, in your other files. */
    val others: StateFlow<List<WikiFound>> = _others.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var searchJob: Job? = null

    init {
        // The files follow the Library: one added, switched or removed there shows here.
        viewModelScope.launch { library.items.collect { refresh() } }
    }

    fun refresh() {
        viewModelScope.launch { _files.value = runCatching { shelf.files() }.getOrDefault(emptyList()) }
    }

    /** Typing: titles follow a moment after you stop. */
    fun setQuery(text: String) {
        _query.value = text.take(MAX_QUERY)
        search(delayMs = if (_mode.value == WikiMode.TITLES) TYPING_PAUSE else 0L, run = _mode.value == WikiMode.TITLES)
    }

    fun setMode(mode: WikiMode) {
        _mode.value = mode
        search(delayMs = 0, run = true)
    }

    fun setOnly(id: Long?) {
        _only.value = id
        search(delayMs = 0, run = true)
    }

    /** Searches inside articles for what's typed (the keyboard's search key, or the row under the titles). */
    fun searchInside() = setMode(WikiMode.INSIDE)

    private fun search(delayMs: Long, run: Boolean) {
        searchJob?.cancel()
        val q = _query.value.trim()
        if (q.isEmpty()) {
            _results.value = emptyList(); _searching.value = false
            return
        }
        if (!run) {
            _results.value = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            if (delayMs > 0) delay(delayMs)
            _searching.value = true
            try {
                _results.value = when (_mode.value) {
                    WikiMode.TITLES -> shelf.titles(q, _only.value)
                    WikiMode.INSIDE -> shelf.inside(q, _only.value)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _message.value = e.message ?: "The search didn't work."
            } finally {
                _searching.value = false
            }
        }
    }

    /** Opens a hit; from a search inside articles, the searched words are found in it. */
    fun pick(found: WikiFound) {
        val find = if (_mode.value == WikiMode.INSIDE) _query.value.trim() else ""
        openRef("${found.file.id}|${found.hit.path}", find)
    }

    fun pickRecent(r: WikiRecent) = openRef(r.ref)

    fun random() {
        viewModelScope.launch {
            val f = runCatching { shelf.random(_only.value) }.getOrNull()
            if (f == null) _message.value = "No Wikipedia file to pick from." else openRef("${f.file.id}|${f.hit.path}")
        }
    }

    /**
     * An article for [text] from elsewhere in the app (a place, a word you selected): opened when
     * one is found; else the search is filled in, inside articles, so you can choose.
     */
    fun lookUp(text: String, lang: String? = null) {
        val t = text.trim().take(MAX_QUERY)
        if (t.isEmpty()) return
        viewModelScope.launch {
            refresh()
            val f = runCatching { shelf.lookUp(t, lang) }.getOrNull()
            if (f != null) {
                openRef("${f.file.id}|${f.hit.path}")
            } else {
                _query.value = t
                _mode.value = WikiMode.INSIDE
                search(0, true)
                _message.value = if (_files.value.isNullOrEmpty()) "Add a Wikipedia file in the Library first." else "No article is called “$t”: here's where it's mentioned."
            }
        }
    }

    private fun openRef(ref: String, find: String = "") {
        _open.value = WikiOpen(ref, find)
    }

    /** The screen has handed the article to the reader. */
    fun opened() {
        _open.value = null
    }

    /** The reader opened [ref] titled [title]: kept among what you read lately, and looked for in your other files. */
    fun reading(ref: String, title: String) {
        val id = ref.substringBefore('|').toLongOrNull()
        val lang = _files.value.orEmpty().firstOrNull { it.id == id }?.lang.orEmpty()
        val list = (listOf(WikiRecent(ref, title, lang)) + _recent.value.filter { it.ref != ref && it.title != title }).take(MAX_RECENT)
        _recent.value = list
        prefs.edit().putString(KEY_RECENT, list.joinToString("\n") { listOf(it.ref, it.title, it.lang).joinToString("\t") { s -> s.replace('\t', ' ').replace('\n', ' ') } }).apply()
        _others.value = emptyList()
        if (id != null && (_files.value?.size ?: 0) > 1) {
            viewModelScope.launch { _others.value = runCatching { shelf.elsewhere(title, id) }.getOrDefault(emptyList()) }
        }
    }

    fun clearRecent() {
        _recent.value = emptyList()
        prefs.edit().remove(KEY_RECENT).apply()
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun readRecent(): List<WikiRecent> =
        prefs.getString(KEY_RECENT, null).orEmpty().lineSequence().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size >= 2 && p[0].contains('|')) WikiRecent(p[0], p[1], p.getOrElse(2) { "" }) else null
        }.take(MAX_RECENT).toList()

    private companion object {
        const val KEY_RECENT = "recent"
        const val MAX_RECENT = 30
        const val MAX_QUERY = 200
        const val TYPING_PAUSE = 180L
    }
}
