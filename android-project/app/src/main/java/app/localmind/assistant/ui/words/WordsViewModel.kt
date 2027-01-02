package app.localmind.assistant.ui.words

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.data.dictionary.DictionaryEntry
import app.localmind.assistant.data.japanese.JaEntry
import app.localmind.assistant.data.japanese.JapaneseDictionary
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.data.words.WordBooks
import app.localmind.assistant.data.words.WordPage
import app.localmind.assistant.data.words.WordPages
import app.localmind.assistant.domain.japanese.Deinflect
import app.localmind.assistant.domain.japanese.JaWords
import app.localmind.assistant.domain.persona.ChineseStyle
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.words.WordEntry
import app.localmind.assistant.domain.words.WordLanguage
import app.localmind.assistant.ui.common.AppMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One line of the Dictionary's results. */
data class WordHit(val language: WordLanguage, val word: String, val hint: String, val gloss: String)

/** (3.0.6) The Dictionary in all eight languages: its search and its word pages, and the Words panel in Write. */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class WordsViewModel @Inject constructor(
    private val books: WordBooks,
    private val words: WordPages,
    private val chinese: ChineseDictionary,
    private val japanese: JapaneseDictionary,
    private val flashcards: FlashcardRepository,
    styleStore: ChineseStyleStore,
    @ApplicationContext context: Context
) : ViewModel() {
    private val prefs = context.getSharedPreferences("words", Context.MODE_PRIVATE)
    private val finder get() = books.finder
    val style: StateFlow<ChineseStyle> = styleStore.style

    private val _available = MutableStateFlow<Boolean?>(null)
    /** Whether this build has the dictionaries; null until that's known. */
    val available: StateFlow<Boolean?> = _available.asStateFlow()

    private val _language = MutableStateFlow(WordLanguage.of(prefs.getString(LANGUAGE, null)))
    /** The language searched; null for all of them. */
    val language: StateFlow<WordLanguage?> = _language.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** The results, and the search they're for; [done] when every language has been looked in. */
    data class Results(val query: String, val language: WordLanguage?, val hits: List<WordHit>, val done: Boolean)

    val results: StateFlow<Results> = combine(_query, _language) { q, l -> q.trim() to l }.debounce(120)
        .transformLatest { (q, l) ->
            // Mandarin's dictionary is Cantonese's too: once is enough when it's all of them.
            val among = if (q.isEmpty()) emptyList() else l?.let(::listOf) ?: WordLanguage.entries.filter { it != WordLanguage.CANTONESE }
            var hits = emptyList<WordHit>()
            // Each as it comes: the first search of all unpacks the Chinese and Japanese ones, and the others needn't wait.
            among.forEachIndexed { i, one ->
                hits = hits + withContext(Dispatchers.IO) { runCatching { searchIn(one, q, if (l == null) FEW else MANY) }.getOrDefault(emptyList()) }
                if (hits.isNotEmpty() || i == among.lastIndex) emit(Results(q, l, hits, i == among.lastIndex))
            }
            if (among.isEmpty()) emit(Results(q, l, hits, true))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Results("", null, emptyList(), true))

    private val _pages = MutableStateFlow<List<WordPage>>(emptyList())
    /** The words opened one from another; the last is the one shown. */
    val pages: StateFlow<List<WordPage>> = _pages.asStateFlow()
    private var opening: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) { _available.value = books.isAvailable || chinese.isAvailable || japanese.isAvailable }
    }

    fun onQuery(q: String) { _query.value = q.take(MAX_QUERY) }

    fun pick(language: WordLanguage?) {
        _language.value = language
        prefs.edit().putString(LANGUAGE, language?.name).apply()
    }

    private suspend fun searchIn(language: WordLanguage, q: String, limit: Int): List<WordHit> = when (language) {
        WordLanguage.MANDARIN, WordLanguage.CANTONESE -> chinese.search(q, limit).map { e ->
            WordHit(language, e.headword(style.value.script, language.speech!!), e.reading(language.speech), e.definitions.take(3).joinToString("; "))
        }
        WordLanguage.JAPANESE -> searchJapanese(q, limit).map { e ->
            WordHit(language, e.headword, e.kana.firstOrNull().orEmpty().let { if (it == e.headword) JaWords.romaji(it) else it }, e.senses.take(2).joinToString("; ") { it.g.take(2).joinToString(", ") })
        }
        else -> finder.search(language, q, limit).map { e -> WordHit(language, e.w, e.kind, e.gloss) }
    }

    private suspend fun searchJapanese(q: String, limit: Int): List<JaEntry> {
        val out = LinkedHashMap<Long, JaEntry>()
        fun add(l: List<JaEntry>) = l.forEach { if (out.size < limit) out.putIfAbsent(it.id, it) }
        if (q.any(Deinflect::isJapanese)) {
            add(japanese.lookup(q)?.hits.orEmpty().map { it.entry })
            add(japanese.startingWith(q, limit))
        } else {
            // By what it means, then by how it's said.
            finder.translations(q)[WordLanguage.JAPANESE].orEmpty().flatMap { it.w }.distinctBy { it.w }.take(6).forEach { t -> add(japanese.lookup(t.w)?.hits.orEmpty().take(1).map { it.entry }) }
            JaWords.kana(q)?.let { kana ->
                add(japanese.lookup(kana)?.hits.orEmpty().map { it.entry })
                if (q.length >= 3) add(japanese.startingWith(kana, limit))
            }
        }
        return out.values.toList()
    }

    // --- a word, open ---

    fun open(hit: WordHit) = open(hit.language, hit.word.substringBefore(" / "))

    /** [word] on a page; over the one open when [onTop], so Back returns to it. */
    fun open(language: WordLanguage, word: String, onTop: Boolean = false) {
        opening?.cancel()
        opening = viewModelScope.launch {
            val page = runCatching { words.page(language, word) }.getOrNull()
            if (page != null) _pages.value = if (onTop) (_pages.value + page).takeLast(MAX_PAGES) else listOf(page)
            else if (onTop) AppMessages.show("“$word” isn't in the ${language.label} dictionary.")
            else _pages.value = emptyList()
        }
    }

    fun back() { opening?.cancel(); _pages.value = _pages.value.dropLast(1) }

    fun closeAll() { opening?.cancel(); _pages.value = emptyList() }

    // --- flashcards ---

    fun save(language: WordLanguage, e: WordEntry) {
        val study = language.speech?.let { StudyLanguage.from(it) } ?: return
        val article = if (language == WordLanguage.GERMAN) mapOf("m" to "der ", "f" to "die ", "n" to "das ")[e.g].orEmpty() else ""
        add(
            study, article + e.w,
            listOf(if (article.isEmpty()) WordEntry.GENDERS[e.g].orEmpty() else "", e.n.takeIf { it.isNotEmpty() }?.let { "plural $it" }.orEmpty(), e.i).filter { it.isNotEmpty() }.joinToString(" · "),
            e.s.take(3).joinToString("; ") { it.d }
        )
    }

    fun save(language: WordLanguage, e: DictionaryEntry) {
        val speech = if (language == WordLanguage.CANTONESE) SpeechLanguage.CANTONESE else SpeechLanguage.MANDARIN
        add(StudyLanguage.from(speech), e.headword(style.value.script, speech), e.reading(speech), e.definitions.take(3).joinToString("; "))
    }

    fun save(e: JaEntry) = add(StudyLanguage.JAPANESE, e.headword, e.kana.firstOrNull().orEmpty(), e.senses.flatMap { it.g }.take(3).joinToString("; "))

    private fun add(language: StudyLanguage, term: String, said: String, meaning: String) {
        viewModelScope.launch {
            AppMessages.show(if (flashcards.add(language, term, said, meaning, "")) "Added to flashcards" else "Already in your flashcards")
        }
    }

    private companion object {
        const val LANGUAGE = "language"
        const val MANY = 60
        const val FEW = 4
        const val MAX_QUERY = 100
        const val MAX_PAGES = 20
    }
}
