package app.localmind.assistant.data.words

import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.data.dictionary.DictionaryEntry
import app.localmind.assistant.data.dictionary.WordLookup
import app.localmind.assistant.data.japanese.JaLookup
import app.localmind.assistant.data.japanese.JaWord
import app.localmind.assistant.data.japanese.JapaneseDictionary
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.words.WordEntry
import app.localmind.assistant.domain.words.WordFinder
import app.localmind.assistant.domain.words.WordFound
import app.localmind.assistant.domain.words.WordGroup
import app.localmind.assistant.domain.words.WordLanguage
import app.localmind.assistant.domain.words.WordSense
import app.localmind.assistant.domain.words.WordTranslations
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** A word, open: what its dictionary has, its synonyms, and where there are any, its translations. */
sealed interface WordPage {
    val language: WordLanguage
    val word: String
    val groups: List<WordGroup>
    /** The English its meanings give, to go through to the other languages by. */
    val english: List<String>
    val translations: Map<WordLanguage, List<WordTranslations>>

    data class Own(
        override val language: WordLanguage, val found: WordFound, override val groups: List<WordGroup>,
        override val english: List<String>, override val translations: Map<WordLanguage, List<WordTranslations>>
    ) : WordPage { override val word get() = found.head }

    data class Chinese(
        override val language: WordLanguage, val lookup: WordLookup, override val groups: List<WordGroup>,
        override val english: List<String>, override val translations: Map<WordLanguage, List<WordTranslations>>
    ) : WordPage { override val word get() = lookup.word }

    data class Japanese(
        val found: JaWord, override val groups: List<WordGroup>,
        override val english: List<String>, override val translations: Map<WordLanguage, List<WordTranslations>>
    ) : WordPage { override val language get() = WordLanguage.JAPANESE; override val word get() = found.lookup.hits.first().entry.headword }
}

/** (3.0.6) Words' pages, from whichever dictionary has the language: for the Dictionary and the panel in Write. */
@Singleton
class WordPages @Inject constructor(
    private val books: WordBooks,
    private val chinese: ChineseDictionary,
    private val japanese: JapaneseDictionary,
    private val styleStore: ChineseStyleStore
) {
    private val finder get() = books.finder

    /** [word]'s page; null when its dictionary doesn't have it. */
    suspend fun page(language: WordLanguage, word: String): WordPage? = withContext(Dispatchers.IO) {
        when (language) {
            WordLanguage.MANDARIN, WordLanguage.CANTONESE -> {
                val l = chinese.lookup(word) ?: chinese.lookupAt(word, 0) ?: return@withContext null
                val e = l.entries.firstOrNull()
                // The Cantonese thesaurus is in traditional characters, the Mandarin one in simplified.
                val head = e?.let { if (language == WordLanguage.CANTONESE) it.traditional else it.simplified } ?: l.word
                val groups = finder.synonyms(language, head).let { g ->
                    if (language == WordLanguage.MANDARIN && styleStore.style.value.script == ChineseScript.TRADITIONAL) g.map { it.copy(w = it.w.map { w -> chinese.lookup(w)?.entries?.firstOrNull()?.traditional ?: w }.distinct()) } else g
                }
                val english = l.entries.flatMap { plain(it) }.distinct()
                WordPage.Chinese(language, l, groups, english, through(english, language))
            }
            WordLanguage.JAPANESE -> {
                val found = japaneseWord(word) ?: return@withContext null
                val e = found.lookup.hits.first().entry
                val english = e.senses.flatMap { s -> WordFinder.plainMeanings(WordEntry("", s = listOf(WordSense(s.g.joinToString("; "))))) }.distinct()
                val groups = (e.kanji + e.kana).firstNotNullOfOrNull { w -> finder.synonyms(language, w).takeIf { it.isNotEmpty() } }.orEmpty()
                WordPage.Japanese(found, groups, english, through(english, language))
            }
            else -> {
                val found = finder.find(language, word) ?: return@withContext null
                val english = if (language == WordLanguage.ENGLISH) emptyList() else found.entries.filter { it.w == found.head }.flatMap(WordFinder::plainMeanings).distinct()
                WordPage.Own(language, found, finder.synonyms(language, found.head), english, if (language == WordLanguage.ENGLISH) finder.translations(found.head) else through(english, language))
            }
        }
    }

    private fun plain(e: DictionaryEntry) = WordFinder.plainMeanings(WordEntry("", s = e.definitions.filterNot { it.startsWith("CL:") }.map { WordSense(it) }))

    /** The other languages' words, by the first English word that has any. */
    private fun through(english: List<String>, except: WordLanguage) =
        english.firstNotNullOfOrNull { e -> finder.translations(e).filterKeys { it != except }.takeIf { it.isNotEmpty() } }.orEmpty()

    /** The whole word asked for, with its kanji and pitch: [JapaneseDictionary.wordAt] takes the longest that starts there. */
    private suspend fun japaneseWord(word: String): JaWord? {
        val at = japanese.wordAt(word, 0)
        if (at != null && at.lookup.hits.any { word in it.entry.kanji || word in it.entry.kana }) {
            // The entry written just so comes first.
            val hits = at.lookup.hits.sortedByDescending { it.entry.headword == word }
            return at.copy(lookup = JaLookup(at.lookup.met, hits))
        }
        return at
    }

    /** Where the word at the cursor is in [text], in a language written without spaces. */
    suspend fun rangeWithoutSpaces(text: String, at: Int, language: WordLanguage): IntRange? = withContext(Dispatchers.IO) {
        val from = (at - 1).coerceAtLeast(0)
        if (text.isEmpty()) return@withContext null
        // The longest word that has the character before the cursor in it.
        (maxOf(0, from - 3)..from).mapNotNull { s ->
            val n = when (language) {
                WordLanguage.JAPANESE -> japanese.lookupAt(text, s)?.met?.length
                else -> chinese.lookupAt(text, s)?.word?.length
            } ?: 0
            if (n > 0 && s + n > from) s until s + n else null
        }.maxByOrNull { it.last - it.first }
    }
}
