package app.localmind.assistant.data.sync

import app.localmind.assistant.data.books.BookShelf
import app.localmind.assistant.data.later.LaterItem
import app.localmind.assistant.data.later.ReadingList
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.local.VocabularyItemEntity
import app.localmind.assistant.data.study.CardMemory
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.domain.books.Book
import app.localmind.assistant.domain.books.Kinds
import app.localmind.assistant.domain.edition.OneExpress
import app.localmind.assistant.domain.sync.SyncRec
import app.localmind.assistant.domain.sync.SyncRules
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * (1.90) One kind of thing kept in step: how this device's copy becomes [SyncRec]s, and how a
 * merge's result is put back. Each kind keys its items by something two devices agree on
 * without having talked (a card by its language and word, a book by title, author and edition,
 * a saved page by its link), so the same thing added on two devices is one thing, not two.
 * Anything that only makes sense on one device (a file's address there, its cover file, its
 * own shelves) stays out and is kept as it is. What comes in is capped and checked.
 */
internal interface SyncKind {
    val name: String
    val keepCopies: Boolean get() = false
    suspend fun records(): List<SyncRec>
    /** Puts [upserts] in place and removes [removals] (ids as in [records]). */
    suspend fun apply(upserts: List<SyncRec>, removals: Set<String>)
    /** The losing version of an item changed on two devices, kept under [id] (kinds that keep copies). */
    fun copy(id: String, loser: SyncRec): SyncRec? = null
    /** (3.0.4) An item changed on two devices made into one, the later change first; null to choose between them. */
    fun together(winner: SyncRec, loser: SyncRec): SyncRec? = null
}

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

/** An id from a natural key: the key itself when short, else a hash of it. */
private fun keyId(prefix: String, key: String): String =
    "$prefix:$key".takeIf { it.length <= 100 } ?: "$prefix#${SyncRules.hash(key)}"

// --- flashcards ---

@Serializable
private data class CardOut(
    val lang: String,
    val term: String,
    val pron: String = "",
    val meaning: String = "",
    val example: String = "",
    val ease: Float = 2.5f,
    val interval: Int = 0,
    val due: Long = 0,
    val memory: String = ""
)

/** Flashcards, by language and word; the later review wins, so where you are is the latest. */
internal class CardsKind(private val dao: LocalMindDao) : SyncKind {
    override val name = "cards"

    override suspend fun records(): List<SyncRec> = dao.getAllVocabulary().map { e ->
        val out = CardOut(e.targetLanguage, e.term, e.transliteration.orEmpty(), e.translation, e.exampleSentence, e.easeFactor, e.intervalDays, e.nextReviewAt, e.cefrLevel)
        SyncRec(keyId(e.targetLanguage, e.term.trim()), CardMemory.decode(e.cefrLevel)?.lastReview ?: 0, json.encodeToString(CardOut.serializer(), out))
    }

    override suspend fun apply(upserts: List<SyncRec>, removals: Set<String>) {
        val mine = dao.getAllVocabulary().associateBy { keyId(it.targetLanguage, it.term.trim()) }
        for (r in upserts) {
            val c = runCatching { json.decodeFromString(CardOut.serializer(), r.body) }.getOrNull() ?: continue
            if (StudyLanguage.entries.none { it.code == c.lang }) continue
            val term = c.term.trim().take(200)
            if (term.isEmpty() || keyId(c.lang, term) != r.id) continue
            val memory = c.memory.takeIf { it.isEmpty() || CardMemory.decode(it) != null }.orEmpty()
            val existing = mine[r.id]
            dao.upsertVocabularyItem(
                VocabularyItemEntity(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    targetLanguage = c.lang,
                    term = term,
                    transliteration = c.pron.trim().take(200).ifEmpty { null },
                    translation = c.meaning.trim().take(2_000),
                    exampleSentence = c.example.trim().take(1_000),
                    cefrLevel = memory,
                    easeFactor = c.ease.takeIf { it.isFinite() }?.coerceIn(1.3f, 5f) ?: 2.5f,
                    intervalDays = c.interval.coerceIn(0, 36_500),
                    nextReviewAt = c.due.coerceAtLeast(0)
                )
            )
        }
        removals.forEach { id -> mine[id]?.let { dao.deleteVocabularyItem(it.id) } }
    }
}

// --- SlothBooks ---

/** SlothBooks, by title, author and edition; papers and each device's files stay put. */
internal class BooksKind(private val shelf: BookShelf) : SyncKind {
    override val name = "books"

    private fun shared(b: Book) = b.copy(
        id = "", file = "", fileName = "", libraryId = null, cover = "", coverSource = "", coverChoices = 0,
        fresh = false, shelves = emptyList(), upNext = null, outside = b.fromOutside
    )

    private fun keyOf(b: Book): String? = b.key.takeIf { it.replace("|", "").isNotBlank() }?.let { keyId("book", it) }

    override suspend fun records(): List<SyncRec> = shelf.snapshotBlocking().filter { !it.isPaper }.mapNotNull { b ->
        keyOf(b)?.let { SyncRec(it, b.updatedAt, json.encodeToString(Book.serializer(), shared(b))) }
    }

    override suspend fun apply(upserts: List<SyncRec>, removals: Set<String>) {
        val incoming = upserts.mapNotNull { r ->
            runCatching { json.decodeFromString(Book.serializer(), r.body) }.getOrNull()
                ?.takeIf { it.kind == Kinds.BOOK && it.title.isNotBlank() && keyOf(it) == r.id }
                ?.let { r.id to capped(it) }
        }.toMap()
        if (incoming.isEmpty() && removals.isEmpty()) return
        shelf.changeBlocking { list ->
            val byKey = list.filter { !it.isPaper }.associateBy { keyOf(it) }
            val kept = list.filter { it.isPaper || keyOf(it) !in removals }.map { b ->
                val k = keyOf(b)
                val t = if (b.isPaper) null else incoming[k]
                // Their reading, your file, cover and shelves.
                t?.copy(id = b.id, file = b.file, fileName = b.fileName, libraryId = b.libraryId, cover = b.cover,
                    coverSource = b.coverSource, coverChoices = b.coverChoices, fresh = b.fresh, shelves = b.shelves, upNext = b.upNext) ?: b
            }
            kept + incoming.filterKeys { it !in byKey }.values.map { it.copy(id = shelf.newId()) }
        }
    }

    /** A book from another device, its text fields kept to sane sizes. */
    private fun capped(b: Book): Book = b.copy(
        title = b.title.take(300), author = b.author.take(200), about = b.about.take(2_000), notes = b.notes.take(2_000),
        why = b.why.take(4_000), verdict = b.verdict.take(8_000), upTo = b.upTo.take(200),
        quotes = b.quotes.take(500).map { it.take(4_000) }, recall = b.recall.take(50).map { it.take(500) },
        tags = b.tags.take(30).map { it.take(60) }, progress = b.progress.coerceIn(0, 100), rating = b.rating.coerceIn(0, 5)
    )
}

// --- the reading list ---

@Serializable
private data class LaterOut(val item: LaterItem, val text: String? = null)

/**
 * Pages saved for later, by link, with how far you got. The text travels for pages still to read
 * (up to [TEXT_BUDGET] in all, newest first), so they can be read on the other device too.
 */
internal class LaterKind(private val list: ReadingList) : SyncKind {
    override val name = "later"

    private fun keyOf(i: LaterItem): String =
        if (i.url.isNotBlank()) "url#${SyncRules.hash(i.url)}" else "id:${i.id.take(80)}"

    override suspend fun records(): List<SyncRec> {
        var budget = TEXT_BUDGET
        return list.items.value.map { i ->
            val text = if (i.archived) null else list.text(i.id)?.takeIf { it.length <= MAX_TEXT && it.length <= budget }?.also { budget -= it.length }
            val at = maxOf(i.savedAt, i.openedAt, i.archivedAt)
            SyncRec(keyOf(i), at, json.encodeToString(LaterOut.serializer(), LaterOut(i.copy(id = ""), text)))
        }
    }

    override suspend fun apply(upserts: List<SyncRec>, removals: Set<String>) {
        val mine = list.items.value.associateBy { keyOf(it) }
        for (r in upserts) {
            val o = runCatching { json.decodeFromString(LaterOut.serializer(), r.body) }.getOrNull() ?: continue
            val url = o.item.url.trim().takeIf { it.isEmpty() || (it.startsWith("https://") && it.length <= 2_000) } ?: continue
            val item = o.item.copy(
                id = mine[r.id]?.id ?: UUID.randomUUID().toString(),
                title = o.item.title.take(200), url = url, site = ReadingList.siteOf(url),
                progress = o.item.progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            )
            if (keyOf(item) != r.id && url.isNotEmpty()) continue
            list.putFromSync(item, o.text?.take(MAX_TEXT))
        }
        removals.forEach { id -> mine[id]?.let { list.remove(it.id) } }
    }

    private companion object {
        const val MAX_TEXT = 150_000
        const val TEXT_BUDGET = 6_000_000
    }
}

// --- the Sloth Express (1.96) ---

@Serializable
private data class ReadOut(val p: String, val k: String)

@Serializable
private data class DeskOut(val p: String, val n: app.localmind.assistant.domain.edition.DeskNote)

/** (2.61) A story's summary as the press wrote it, with its paper. */
@Serializable
private data class BriefOut(val p: String, val b: app.localmind.assistant.domain.edition.Brief)

/**
 * The Sloth Express's settings (the later change wins, so every device has the same sections and
 * the same press), what you've read in each paper (one record a story, so reading on two devices
 * at once loses nothing; marking it unread again takes it away), and the desk's notes. The papers
 * themselves travel in the press's own file (DeviceSync), not here.
 */
internal class ExpressKind(private val store: app.localmind.assistant.data.edition.EditionStore) : SyncKind {
    override val name = "express"

    private companion object {
        /** (2.61) A summary is a few lines: anything much bigger isn't one. */
        const val MAX_BRIEF_CHARS = 24_000
    }

    /** The read marks and desk notes as last listed, so a removal (an id only) can be found again. */
    private var reads: Map<String, Pair<String, String>> = emptyMap()
    private var notes: Map<String, Pair<String, String>> = emptyMap()

    override suspend fun records(): List<SyncRec> {
        val setup = store.setup.value
        val out = ArrayList<SyncRec>()
        out += SyncRec(OneExpress.SETUP_ID, setup.changedAt, OneExpress.encodeSetup(setup))
        val marks = store.readMarksBlocking()
        reads = marks.associate { (p, k, _) -> OneExpress.readId(p, k) to (p to k) }
        marks.forEach { (p, k, at) -> out += SyncRec(OneExpress.readId(p, k), at, json.encodeToString(ReadOut.serializer(), ReadOut(p, k))) }
        val desk = store.deskNotesBlocking()
        notes = desk.associate { (p, n) -> OneExpress.deskId(p, n.personaId) to (p to n.personaId) }
        desk.forEach { (p, n) -> out += SyncRec(OneExpress.deskId(p, n.personaId), n.at, json.encodeToString(DeskOut.serializer(), DeskOut(p, n))) }
        // (2.61) Summaries written here, for the newest papers: each device then needn't write its own.
        store.briefsBlocking().forEach { (p, b) -> out += SyncRec(briefId(p, b.key), b.at, json.encodeToString(BriefOut.serializer(), BriefOut(p, b))) }
        return out.distinctBy { it.id }
    }

    override suspend fun apply(upserts: List<SyncRec>, removals: Set<String>) {
        upserts.firstOrNull { it.id == OneExpress.SETUP_ID }?.let { r ->
            OneExpress.parseSetup(r.body)?.let { remote -> store.applySetupBlocking(sane(remote)) }
        }
        val readUps = upserts.filter { it.id.startsWith("r:") }.mapNotNull { r ->
            val o = runCatching { json.decodeFromString(ReadOut.serializer(), r.body) }.getOrNull() ?: return@mapNotNull null
            if (o.k.length > 300 || OneExpress.readId(o.p, o.k) != r.id) return@mapNotNull null
            Triple(o.p, o.k, r.at)
        }
        val deskUps = upserts.filter { it.id.startsWith("d:") }.mapNotNull { r ->
            val o = runCatching { json.decodeFromString(DeskOut.serializer(), r.body) }.getOrNull() ?: return@mapNotNull null
            if (OneExpress.deskId(o.p, o.n.personaId) != r.id) return@mapNotNull null
            o.p to o.n.copy(text = o.n.text.take(2_000), personaId = o.n.personaId.take(80))
        }
        val briefUps = upserts.filter { it.id.startsWith("b:") }.mapNotNull { r ->
            if (r.body.length > MAX_BRIEF_CHARS) return@mapNotNull null
            val o = runCatching { json.decodeFromString(BriefOut.serializer(), r.body) }.getOrNull() ?: return@mapNotNull null
            if (briefId(o.p, o.b.key) != r.id) return@mapNotNull null
            o.p to o.b
        }
        store.applyBriefsBlocking(briefUps)
        val unreads = removals.mapNotNull { reads[it] }
        val dropped = removals.mapNotNull { notes[it] }
        if (readUps.isNotEmpty() || deskUps.isNotEmpty() || unreads.isNotEmpty() || dropped.isNotEmpty()) {
            store.applyMarksBlocking(readUps, unreads, deskUps, dropped)
        }
    }

    private fun briefId(paper: String, key: String) = "b:" + SyncRules.hash(paper + "\u0000" + key)

    /** Settings from another device within the same bounds as this device's own. */
    private fun sane(s: app.localmind.assistant.domain.edition.EditionSetup) =
        app.localmind.assistant.domain.edition.Editions.bounded(s).copy(press = s.press.takeIf(SyncRules::isDeviceId).orEmpty())
}

// --- memory (2.35) ---

@Serializable
private data class MemoryOut(val text: String)

/**
 * What you asked SlothLlama to remember, by the words themselves (case aside), so the same fact
 * kept on two devices is one. An edit is the old words gone and the new ones added. These go into
 * every chat as your own words, so what comes in is cleaned like anything from outside and kept
 * to memory's own length, and at most [MAX] are kept.
 */
internal class MemoryKind(
    private val dao: LocalMindDao,
    /** (2.41) Where arrivals that need a look wait ([app.localmind.assistant.domain.sync.MemoryReview]). */
    private val inbox: app.localmind.assistant.data.memory.MemoryInbox,
    /** Told how many began waiting, so the app can say so. */
    private val onWaiting: (Int) -> Unit = {}
) : SyncKind {
    override val name = "memory"

    private fun idOf(text: String) = "mem#" + SyncRules.hash(text.lowercase())

    private suspend fun mine() = dao.getAllMemories().filter { it.isApprovedByUser }

    override suspend fun records(): List<SyncRec> = mine().map { m ->
        SyncRec(idOf(m.factText), m.updatedAt, json.encodeToString(MemoryOut.serializer(), MemoryOut(m.factText)))
    }.distinctBy { it.id }

    override suspend fun apply(upserts: List<SyncRec>, removals: Set<String>) {
        val here = mine()
        val byId = here.groupBy { idOf(it.factText) }
        var count = here.size
        val now = System.currentTimeMillis()
        // Checked and cleaned first, so the review sees exactly what would be kept.
        val incoming = upserts.mapNotNull { r ->
            val o = runCatching { json.decodeFromString(MemoryOut.serializer(), r.body) }.getOrNull() ?: return@mapNotNull null
            val text = app.localmind.assistant.data.memory.MemoryRules.clean(app.localmind.assistant.domain.inference.UntrustedText.clean(o.text))
            if (text.isEmpty() || idOf(text) != r.id || inbox.isDeclined(r.id)) null else Triple(r.id, text, r.at.coerceIn(0, now))
        }
        // (2.41) New ones that need a look wait in the inbox instead of going into chats.
        // Ones already waiting keep waiting, and don't count toward this sync's batch.
        val waitingIds = inbox.waiting.value.map { it.id }.toSet()
        val fresh = incoming.filter { byId[it.first] == null && it.first !in waitingIds }
        val held = app.localmind.assistant.domain.sync.MemoryReview.waiting(fresh.map { it.second }).map { fresh[it] } +
            incoming.filter { it.first in waitingIds }
        if (held.isNotEmpty()) {
            val began = inbox.hold(held.map { (id, text, at) -> app.localmind.assistant.data.memory.WaitingMemory(id, text, at, now) })
            if (began > 0) onWaiting(began)
        }
        val heldIds = held.map { it.first }.toSet()
        for ((id, text, at) in incoming) {
            if (id in heldIds) continue
            val existing = byId[id]?.firstOrNull()
            if (existing == null && count >= MAX) continue
            dao.upsertMemory(
                existing?.copy(factText = text, updatedAt = maxOf(existing.updatedAt, at)) ?: app.localmind.assistant.data.local.UserMemoryEntity(
                    id = UUID.randomUUID().toString(),
                    factText = text,
                    scope = "GLOBAL",
                    personaId = null,
                    isApprovedByUser = true,
                    createdAt = at,
                    updatedAt = at
                )
            )
            if (existing == null) count++
        }
        removals.forEach { id -> byId[id]?.forEach { dao.deleteMemory(it.id) } }
    }

    private companion object {
        const val MAX = 500
    }
}
