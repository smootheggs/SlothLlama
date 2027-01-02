package app.localmind.assistant.data.suggest

import android.content.Context
import android.util.Log
import app.localmind.assistant.data.books.BookShelf
import app.localmind.assistant.data.books.PaperMarkStore
import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.persona.PersonaRepository
import app.localmind.assistant.data.reading.HighlightStore
import app.localmind.assistant.data.recall.RecallIndex
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.study.StudyBook
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.data.study.WordCandidate
import app.localmind.assistant.data.study.WordCandidates
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.attachments.Attachments
import app.localmind.assistant.domain.books.PaperMarks
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.domain.notes.NoteNear
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.suggest.Filing
import app.localmind.assistant.domain.suggest.HowOften
import app.localmind.assistant.domain.suggest.Passage
import app.localmind.assistant.domain.suggest.Quiet
import app.localmind.assistant.domain.suggest.ReadingCards
import app.localmind.assistant.domain.suggest.Suggest
import app.localmind.assistant.domain.suggest.SuggestRoom
import app.localmind.assistant.domain.suggest.Suggestion
import app.localmind.assistant.domain.suggest.WordCards
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Something you let it do, with what it takes to undo it. */
@Serializable
data class DoneForYou(
    val id: String, val at: Long, val said: String,
    /** Book to shelf. */
    val filed: List<Pair<String, String>> = emptyList(),
    val tag: String = "", val notes: List<String> = emptyList(),
    val cards: List<String> = emptyList(), val passages: List<String> = emptyList()
)

@Serializable
data class SuggestState(
    val off: Set<SuggestRoom> = emptySet(),
    val often: HowOften = HowOften.DAILY,
    /** When the page was last open. */
    val opened: Long = 0,
    val quiet: Map<String, Quiet> = emptyMap(),
    /** Passages cards were made of. */
    val used: List<String> = emptyList(),
    val done: List<DoneForYou> = emptyList()
)

/** A card you looked at and kept. */
data class KeptCard(val language: StudyLanguage, val front: String, val reading: String, val back: String, val example: String)

/**
 * (3.1.1) What the assistant could do for you, worked out from your shelves, notes, highlights and language chats when
 * you open Today or the Suggestions page, and done only when you tap. Everything done is listed with what undoes it.
 * Kept in suggest/suggest.json, sealed like the rest. Locked notes and chats are never looked at.
 */
@Singleton
class Suggestions @Inject constructor(
    @ApplicationContext context: Context,
    private val shelf: BookShelf,
    private val marks: PaperMarkStore,
    private val notes: NotesStore,
    private val highlights: HighlightStore,
    private val cards: FlashcardRepository,
    private val study: StudyBook,
    private val dao: LocalMindDao,
    private val recall: dagger.Lazy<RecallIndex>,
    private val personas: PersonaRepository
) {
    private val dir = File(context.filesDir, "suggest")
    private val file = File(dir, "suggest.json")
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val lock = Mutex()
    private val looking = Mutex()
    private var loaded = false

    private val _state = MutableStateFlow(SuggestState())
    val state: StateFlow<SuggestState> = _state.asStateFlow()

    private val _found = MutableStateFlow<List<Suggestion>?>(null)
    /** Null until the first look. */
    val found: StateFlow<List<Suggestion>?> = _found.asStateFlow()

    private fun load() {
        if (loaded) return
        if (file.exists()) {
            val text = Sealed.readText(file)
            _state.value = runCatching { json.decodeFromString(SuggestState.serializer(), text) }.getOrElse {
                Log.e(TAG, "What was suggested couldn't be read; set aside", it)
                runCatching { file.copyTo(File(dir, "suggest.unreadable.json"), overwrite = true) }
                SuggestState()
            }
        }
        loaded = true
    }

    private suspend fun change(edit: (SuggestState) -> SuggestState) = withContext(Dispatchers.IO) {
        lock.withLock {
            load()
            val now = System.currentTimeMillis()
            val next = edit(_state.value).let { s ->
                s.copy(quiet = s.quiet.filterValues { it.holds(now) || now - it.until < FORGET_MS }, used = s.used.takeLast(MAX_USED), done = s.done.take(MAX_DONE).filter { now - it.at < FORGET_MS })
            }
            if (next == _state.value) return@withLock
            dir.mkdirs()
            Durable.writeText(file, json.encodeToString(SuggestState.serializer(), next), "the suggestions")
            _state.value = next
        }
    }

    suspend fun setOn(room: SuggestRoom, on: Boolean) { change { it.copy(off = if (on) it.off - room else it.off + room) }; look() }
    suspend fun setOften(often: HowOften) = change { it.copy(often = often) }
    suspend fun opened() = change { it.copy(opened = System.currentTimeMillis()) }

    /** Whether Today has something new to mention. */
    fun mentions(now: Long = System.currentTimeMillis()): Boolean = _state.value.let { Suggest.mention(it.often, it.opened, now) }

    // --- looking ---

    /** Looks again at what there is. */
    suspend fun look() = withContext(Dispatchers.Default) {
        looking.withLock {
            withContext(Dispatchers.IO) { lock.withLock { load() } }
            val s = _state.value; val now = System.currentTimeMillis()
            val quiet = s.quiet.filterValues { it.holds(now) }.keys
            // One room that can't be read leaves the others.
            suspend fun room(r: SuggestRoom, find: suspend () -> List<Suggestion>): List<Suggestion> =
                if (r in s.off) emptyList() else try { find() } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w(TAG, "Nothing suggested for ${r.label}", e); emptyList() }
            _found.value = room(SuggestRoom.PAPERS) { shelf.load(); listOfNotNull(Suggest.papers(shelf.books.value, shelf.shelves.value, quiet)) } +
                room(SuggestRoom.STUDY) { fromReading(s, quiet) + fromChats(quiet, now) } +
                room(SuggestRoom.NOTES) { toTag(quiet, now) }
        }
    }

    private suspend fun toTag(quiet: Set<String>, now: Long): List<Suggestion> {
        val all = notes.notes.value; val here = all.associateBy { it.id }
        val near = HashMap<String, List<Note>>()
        if (recall.get().notesByMeaning) for (n in all.filter { Suggest.taggable(it, quiet, now) }.sortedByDescending { it.updatedAt }.take(MAX_LOOKED_AT)) {
            near[n.id] = NoteNear.standOut(recall.get().notesLike(n.id).filter { it.first in here }).map { here.getValue(it.first) }
        }
        return Suggest.tags(all, near, quiet, now)
    }

    private suspend fun fromReading(s: SuggestState, quiet: Set<String>): List<Suggestion> {
        shelf.load()
        val used = s.used.toHashSet(); val quoted = notes.notes.value.filter { it.source?.kind == SourceKind.BOOK && it.quote.isNotBlank() }
        val papers = shelf.books.value.filter { it.hasFile }
        val out = ArrayList<ReadingCards?>()
        for (b in papers) {
            val quotes = quoted.filter { it.source!!.book == b.id }.map { Passage(it.quote, PaperMarks.pageOf(it.source!!.page)) }
            val marked = marks.of(b.id).map { Passage(it.text, it.page) }
            if (quotes.isEmpty() && marked.isEmpty()) continue
            out += reading(b.id, b.title, quotes, marked, used, quiet)
        }
        // What you highlighted in the Reader and in books, by title. A paper's are its own, above.
        val named = papers.mapTo(HashSet()) { Suggest.fold(it.title).take(TITLE) }
        highlights.all.value.groupBy { Suggest.fold(it.title).take(TITLE) }.filterKeys { it.isNotEmpty() && it !in named }.forEach { (key, its) ->
            val quotes = quoted.filter { it.source!!.book.isEmpty() && Suggest.fold(it.source.title).take(TITLE) == key }.map { Passage(it.quote, PaperMarks.pageOf(it.source!!.page)) }
            out += reading("title:$key", its.first().title, quotes, its.map { Passage(it.text) }, used, quiet)
        }
        return out.filterNotNull().sortedByDescending { it.passages.size }.take(MAX_READING)
    }

    private fun reading(id: String, name: String, quotes: List<Passage>, marked: List<Passage>, used: Set<String>, quiet: Set<String>): ReadingCards? {
        // A word or a name on its own is no passage.
        val q = quotes.filter { says(it.text) }.distinctBy { it.key }; val keys = q.mapTo(HashSet()) { it.key }
        return Suggest.reading(id, name, q + marked.filter { says(it.text) && it.key !in keys }, q.count { it.key !in used }, used, quiet)
    }

    private fun says(text: String): Boolean = text.trim().let { t -> t.length >= 20 || t.count { it.code in 0x3040..0x9fff } >= 8 }

    private suspend fun fromChats(quiet: Set<String>, now: Long): List<Suggestion> {
        val since = now - Suggest.WORDS_DAYS * DAY_MS
        val met = LinkedHashMap<StudyLanguage, ArrayList<WordCandidate>>()
        for (c in dao.getAllConversations().filter { it.updatedAt >= since }.sortedByDescending { it.updatedAt }) {
            if (Locks.isLocked(Locks.Kind.CHAT, c.id)) continue
            val speech = personas.byId(c.personaId).speech ?: continue
            val language = StudyLanguage.entries.firstOrNull { it.speech == speech } ?: continue
            for (m in dao.getMessagesForConversation(c.id)) {
                if (m.role != "ASSISTANT" || m.status != "COMPLETE" || m.createdAt < since) continue
                met.getOrPut(language) { ArrayList() } += WordCandidates.from(Attachments.parse(m.content).text, chinese = speech.isChinese)
            }
        }
        if (met.isEmpty()) return emptyList()
        val have = cards.cards.first().groupBy({ it.language }, { it.term })
        return met.mapNotNull { (language, words) -> Suggest.words(language, words, have[language].orEmpty().toSet(), quiet) }
    }

    // --- yes, no, and never mind ---

    suspend fun notNow(s: Suggestion): Boolean {
        val now = System.currentTimeMillis(); var forGood = false
        change { st -> st.copy(quiet = st.quiet + s.keys.associateWith { k -> Quiet.more(st.quiet[k], now).also { if (it.until == Long.MAX_VALUE) forGood = true } }) }
        look()
        return forGood
    }

    private suspend fun done(d: DoneForYou, used: List<String> = emptyList()) {
        change { it.copy(done = listOf(d) + it.done, used = (it.used + used).distinct()) }
        look()
    }

    private fun new(said: String) = DoneForYou(UUID.randomUUID().toString(), System.currentTimeMillis(), said)

    /** Puts [chosen] on their shelves. */
    suspend fun file(chosen: List<Filing>) {
        shelf.load()
        val books = shelf.books.value.associateBy { it.id }; val there = shelf.shelves.value.associateBy { it.id }
        val put = chosen.filter { f -> f.shelf in there && books[f.book]?.let { f.shelf !in it.shelves } == true }
        if (put.isEmpty()) return look()
        put.forEach { shelf.setOnShelf(it.book, it.shelf, true) }
        val where = put.map { there.getValue(it.shelf).name }.distinct()
        done(new("Put ${if (put.size == 1) "“${put[0].title.take(60)}”" else "${put.size} papers"} on ${where.joinToString(" and ")}").copy(filed = put.map { it.book to it.shelf }))
    }

    /** Gives the notes [ids] the tag [tag]. */
    suspend fun tag(tag: String, ids: List<String>) {
        val on = ids.mapNotNull(notes::get).filter { tag !in NoteLinks.tags(it) && it.text.length + tag.length + 3 <= NoteRules.MAX_TEXT }
        if (on.isEmpty()) return look()
        on.forEach { notes.save(it.copy(text = Suggest.withTag(it.text, tag))) }
        done(new("Tagged ${if (on.size == 1) "1 note" else "${on.size} notes"} #$tag").copy(tag = tag, notes = on.map { it.id }))
    }

    /** Keeps [kept] as flashcards: how many were new. [passages]: what they were made of, which isn't suggested again. */
    suspend fun keep(kept: List<KeptCard>, name: String, passages: List<Passage>): Int {
        val ids = kept.mapNotNull { cards.addNew(it.language, it.front, it.reading, it.back, it.example) }
        if (ids.isEmpty()) { look(); return 0 }
        // Chosen languages to review, and the new cards' isn't one: then they'd never come up.
        study.load()
        val codes = kept.map { it.language.code }.distinct()
        study.settings { s -> if (s.languages.isEmpty()) s else s.copy(languages = (s.languages + codes).distinct()) }
        val keys = passages.map { it.key }
        done(new("Made ${if (ids.size == 1) "1 card" else "${ids.size} cards"} from $name").copy(cards = ids, passages = keys), keys)
        return ids.size
    }

    /** Takes back what [id] did, as far as it still stands: what you've changed since stays changed. */
    suspend fun undo(id: String) {
        val d = _state.value.done.firstOrNull { it.id == id } ?: return
        d.filed.forEach { (book, on) -> shelf.setOnShelf(book, on, false) }
        d.notes.mapNotNull(notes::get).forEach { n -> Suggest.withoutTag(n.text, d.tag).let { t -> if (t != n.text) notes.save(n.copy(text = t)) } }
        d.cards.forEach { cards.delete(it) }
        // What you've taken back isn't offered again the next moment.
        val now = System.currentTimeMillis(); val not = d.filed.map { "file:${it.first}" } + d.notes.map { "tag:$it" }
        change { s -> s.copy(done = s.done.filterNot { it.id == id }, used = s.used - d.passages.toSet(), quiet = s.quiet + not.associateWith { Quiet.more(s.quiet[it], now) }) }
        look()
    }

    /** How many of [d]'s cards you've reviewed since: their progress goes with them. */
    suspend fun reviewed(d: DoneForYou): Int = d.cards.toSet().let { ids -> if (ids.isEmpty()) 0 else cards.cards.first().count { it.id in ids && it.memory.isNotBlank() } }

    private companion object {
        const val TAG = "Suggestions"
        const val DAY_MS = 86_400_000L
        const val FORGET_MS = 30 * DAY_MS
        const val MAX_DONE = 30
        const val MAX_USED = 3_000
        const val MAX_LOOKED_AT = 200
        const val MAX_READING = 3
        /** As long as a highlight's title is kept. */
        const val TITLE = 160
    }
}
