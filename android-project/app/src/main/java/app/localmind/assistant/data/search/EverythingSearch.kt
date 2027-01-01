package app.localmind.assistant.data.search

import app.localmind.assistant.data.files.Locks
import android.util.Log
import app.localmind.assistant.data.atlas.AtlasRepository
import app.localmind.assistant.data.books.BookShelf
import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.data.dictionary.Pinyin
import app.localmind.assistant.data.library.LibraryStore
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.search.SearchHit
import app.localmind.assistant.domain.search.SearchKind
import app.localmind.assistant.domain.search.SearchRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (1.86) One search over what SlothLlama holds: notes, chats, SlothBooks, Library documents,
 * dictionary words, flashcards and Atlas places. Each place is searched at the same time and on
 * its own: one that fails or takes too long is left out, never the whole search. Reads only;
 * nothing is kept or sent anywhere.
 */
@Singleton
class EverythingSearch @Inject constructor(
    private val dao: LocalMindDao,
    private val notes: NotesStore,
    private val shelf: BookShelf,
    private val library: LibraryStore,
    private val dictionary: ChineseDictionary,
    private val cards: FlashcardRepository,
    private val atlas: AtlasRepository
) {
    suspend fun search(query: String, perKind: Int = PER_KIND): List<SearchHit> {
        val q = query.trim().take(SearchRules.MAX_QUERY)
        val words = SearchRules.words(q)
        if (words.isEmpty()) return emptyList()
        return coroutineScope {
            listOf(
                async { place("notes") { notes(q, words, perKind) } },
                async { place("chats") { chats(q, words, perKind) } },
                async { place("books") { books(q, words, perKind) } },
                async { place("library") { documents(q, words, perKind) } },
                async { place("words") { dictionaryWords(q, perKind) } },
                async { place("cards") { flashcards(q, words, perKind) } },
                async { place("places") { places(q, perKind) } }
            ).flatMap { it.await() }
        }
    }

    /** One place's search, kept to [TIMEOUT_MS] and to its own failures. */
    private suspend fun place(name: String, find: suspend () -> List<SearchHit>): List<SearchHit> = try {
        withTimeoutOrNull(TIMEOUT_MS) { find() } ?: emptyList<SearchHit>().also { Log.w(TAG, "Search in $name took too long") }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Search in $name failed", e)
        emptyList()
    }

    private fun notes(q: String, words: List<String>, limit: Int): List<SearchHit> =
        notes.notes.value.asSequence()
            .filter { SearchRules.matches(words, it.plain) }
            .map { n ->
                val title = n.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(80)
                    ?: n.source?.label?.takeIf { it.isNotBlank() } ?: "Note"
                SearchHit(
                    SearchKind.NOTE, n.id, title,
                    snippet = SearchRules.snippet(NoteRules.plain(n, withSource = false), words),
                    meta = n.source?.label.orEmpty(),
                    score = SearchRules.score(title, n.plain, q) + if (n.pinned) 5 else 0,
                    time = n.updatedAt
                )
            }
            .sortedByDescending { it.score }.take(limit).toList()

    private suspend fun chats(q: String, words: List<String>, limit: Int): List<SearchHit> = withContext(Dispatchers.IO) {
        // SQLite narrows by the longest word; every word is then checked here, accents ignored.
        val longest = words.maxBy { it.length }
        val pattern = longest.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val titled = dao.conversationsTitled(pattern, limit)
        val said = dao.messagesMatching(pattern, CHAT_CANDIDATES)
        (titled + said)
            .filter { SearchRules.matches(words, it.title, it.content) && !Locks.isLocked(Locks.Kind.CHAT, it.conversationId) }
            .distinctBy { it.conversationId }
            .map { m ->
                SearchHit(
                    SearchKind.CHAT, m.conversationId, m.title.ifBlank { "Chat" },
                    snippet = if (m.content.isBlank()) "" else SearchRules.snippet(m.content, words),
                    score = SearchRules.score(m.title, m.content, q),
                    time = m.createdAt
                )
            }
            .take(limit)
    }

    private suspend fun books(q: String, words: List<String>, limit: Int): List<SearchHit> {
        shelf.load()
        return shelf.books.value.asSequence()
            .mapNotNull { b ->
                val body = listOf(b.about, b.why, b.verdict, b.series, b.genre).plus(b.quotes).joinToString("\n")
                if (!SearchRules.matches(words, b.title, b.author, body)) return@mapNotNull null
                val quote = b.quotes.firstOrNull { SearchRules.matches(words, it) }
                SearchHit(
                    SearchKind.BOOK, b.id, b.title,
                    snippet = quote?.let { SearchRules.snippet(it, words) } ?: b.about.take(140),
                    meta = b.author,
                    score = SearchRules.score("${b.title} ${b.author}", body, q)
                )
            }
            .sortedByDescending { it.score }.take(limit).toList()
    }

    private suspend fun documents(q: String, words: List<String>, limit: Int): List<SearchHit> =
        library.findDocuments(q, limit).mapIndexed { i, d ->
            SearchHit(
                SearchKind.DOCUMENT, d.docId.toString(), d.name,
                snippet = SearchRules.snippet(d.text, words),
                meta = d.heading,
                // The Library ranks its own passages; keep that order inside the group.
                score = SearchRules.score(d.name, d.text, q) + (limit - i)
            )
        }

    private suspend fun dictionaryWords(q: String, limit: Int): List<SearchHit> {
        if (!dictionary.isAvailable) return emptyList()
        return dictionary.search(q, limit).mapIndexed { i, e ->
            val head = if (e.simplified == e.traditional) e.simplified else "${e.simplified} ${e.traditional}"
            SearchHit(
                SearchKind.WORD, e.simplified, head,
                snippet = e.definitions.take(3).joinToString("; "),
                meta = Pinyin.marked(e.pinyin),
                // The dictionary already ranks best first.
                score = SearchRules.score(head, e.definitions.joinToString(" "), q) + (limit - i)
            )
        }
    }

    private suspend fun flashcards(q: String, words: List<String>, limit: Int): List<SearchHit> =
        cards.cards.first().asSequence()
            .filter { SearchRules.matches(words, it.term, it.pronunciation, it.meaning, it.example) }
            .map { c ->
                SearchHit(
                    SearchKind.CARD, c.id, c.term,
                    snippet = c.meaning,
                    meta = listOf(c.language.label, c.pronunciation).filter { it.isNotBlank() }.joinToString(" · "),
                    score = SearchRules.score(c.term, "${c.pronunciation} ${c.meaning} ${c.example}", q)
                )
            }
            .sortedByDescending { it.score }.take(limit).toList()

    private suspend fun places(q: String, limit: Int): List<SearchHit> =
        atlas.find(q, limit).mapIndexed { i, p ->
            SearchHit(SearchKind.PLACE, p.a3, p.title, meta = p.detail, score = SearchRules.score(p.title, p.detail, q) + (limit - i))
        }

    companion object {
        private const val TAG = "EverythingSearch"
        const val PER_KIND = 30
        private const val CHAT_CANDIDATES = 200
        private const val TIMEOUT_MS = 4_000L
    }
}
