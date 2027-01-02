package app.localmind.assistant.data.recall

import android.content.Context
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import app.localmind.assistant.data.books.BookShelf
import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.yourPrefs
import app.localmind.assistant.data.later.ReadingList
import app.localmind.assistant.data.library.Bm25
import app.localmind.assistant.data.library.Chunker
import app.localmind.assistant.data.library.LibraryStore
import app.localmind.assistant.data.library.SearchTokens
import app.localmind.assistant.data.library.rawQuery
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.meaning.ChatBusy
import app.localmind.assistant.data.meaning.MeaningModel
import app.localmind.assistant.data.meaning.Meanings
import app.localmind.assistant.data.meaning.SourceVectors
import app.localmind.assistant.data.meaning.VectorTable
import app.localmind.assistant.data.meaning.Vectors
import app.localmind.assistant.data.reading.HighlightStore
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.data.write.WritingStore
import app.localmind.assistant.domain.attachments.Attachments
import app.localmind.assistant.domain.inference.UntrustedText
import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.recall.Recall
import app.localmind.assistant.domain.recall.RecallPlace
import app.localmind.assistant.domain.recall.RecallRef
import app.localmind.assistant.domain.recall.Recalled
import app.localmind.assistant.domain.write.Binder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil

/** What Ask my tablet has to look in: how many things each place holds, what's kept out, and how far it's been read for meaning. */
data class RecallState(
    val counts: Map<RecallPlace, Int> = emptyMap(),
    val off: Set<RecallPlace> = emptySet(),
    /** Write projects marked private: never read. */
    val privateProjects: Int = 0,
    val read: Int = 0,
    val toRead: Int = 0,
    val reading: Boolean = false
)

/**
 * (3.0) Ask my tablet: one question over what you keep. Library documents have their own index
 * ([LibraryStore]); everything else of yours (notes, drafts, chats, pages saved with the Lobster, book cards,
 * highlights) is indexed here, by words and by meaning, and the two are ranked together.
 *
 * What's locked, marked private or in a place you switched off is never in it: locking takes a thing out at
 * once, and a thing that's gone leaves before the next question. Nothing leaves the tablet.
 */
@Singleton
class RecallIndex @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: LocalMindDao,
    private val notes: NotesStore,
    private val writing: WritingStore,
    private val later: ReadingList,
    private val highlights: HighlightStore,
    private val shelf: BookShelf,
    private val library: LibraryStore,
    private val dictionary: ChineseDictionary,
    model: MeaningModel
) {
    /** Stood in for by tests: the model is native code. */
    internal var meaning: Meanings = model
    private val db by lazy { RecallDb(context) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** One at a time writes: bringing it up to date, and taking a locked thing out. */
    private val lock = Mutex()
    private val prefs by lazy { context.yourPrefs("recall") }

    private val _state = MutableStateFlow(RecallState())
    val state: StateFlow<RecallState> = _state.asStateFlow()

    @Volatile private var vectors: VectorTable? = null
    /** (3.0.8) The notes' own, by note. */
    @Volatile private var ofNotes: SourceVectors? = null
    private var reader: Job? = null
    private var watching: Job? = null

    /** A passage before it's kept. */
    private class Piece(val where: String, val text: String, val outside: Boolean, val reply: Boolean = false)

    /** One thing of yours as it stands: [stamp] changes when it does, and only then is it [load]ed again. */
    private class Thing(val place: RecallPlace, val ref: String, val stamp: String, val title: String, val at: Long, val load: suspend () -> List<Piece>)

    /** What's locked or deleted leaves as it happens, not at the next question. Called as the app starts. */
    @OptIn(FlowPreview::class)
    @Synchronized
    fun watch() {
        if (watching != null) return
        watching = scope.launch {
            launch {
                combine(
                    notes.notes.map { l -> l.mapTo(HashSet()) { it.id } }, dao.observeConversations().map { l -> l.mapTo(HashSet()) { it.id } },
                    later.items.map { l -> l.mapTo(HashSet()) { it.id } }
                ) { n, c, s -> Triple(n, c, s) }
                    .distinctUntilChanged().debounce(SOON_MS)
                    // Only a sign to look: what there is now is read inside the lock, or a note made meanwhile would go too.
                    .collect { runCatching { takeOut { gone() } }.onFailure { Log.w(TAG, "Something deleted couldn't be taken out yet", it) } }
            }
            Locks.status.map { s -> s.items.map { it.kind to it.id }.toSet() }.distinctUntilChanged().collect { locked ->
                if (locked.isNotEmpty()) runCatching { takeOut { { place, ref -> isLocked(place, ref, locked) } } }.onFailure { Log.w(TAG, "A locked thing couldn't be taken out yet", it) }
            }
        }
    }

    /** Whether a note, chat or saved page isn't there any more. */
    private suspend fun gone(): (RecallPlace, String) -> Boolean {
        val kept = mapOf(
            RecallPlace.NOTES to notes.notes.value.mapTo(HashSet()) { it.id },
            RecallPlace.CHATS to dao.getAllConversations().mapTo(HashSet()) { it.id },
            RecallPlace.SAVED to later.items.value.mapTo(HashSet()) { it.id }
        )
        return { place, ref -> kept[place]?.let { ref !in it } == true }
    }

    private suspend fun takeOut(choose: suspend () -> (RecallPlace, String) -> Boolean) = lock.withLock {
        if (!context.getDatabasePath(app.localmind.assistant.data.files.SealedDb.RECALL).exists()) return@withLock
        val w = db.writable
        val which = choose()
        val gone = w.rawQuery("SELECT id, place, ref FROM sources", null).use { c ->
            buildList { while (c.moveToNext()) if (which(RecallPlace.valueOf(c.getString(1)), c.getString(2))) add(c.getLong(0)) }
        }
        if (gone.isNotEmpty()) inOne(w) { gone.forEach { drop(w, it) } }
        if (gone.isNotEmpty() || prefs.getBoolean(LEFT, false)) forgetWords(w)
    }

    /**
     * SQLite's word index only notes that a row was deleted: its words stay in the file until the index's
     * parts are merged. Merged here, and what's freed is overwritten (secure_delete).
     */
    private fun forgetWords(w: SupportSQLiteDatabase) {
        w.execSQL("INSERT INTO pieces_fts (pieces_fts) VALUES ('optimize')")
        prefs.edit().putBoolean(LEFT, false).apply()
    }

    private fun isLocked(place: RecallPlace, ref: String, locked: Set<Pair<Locks.Kind, String>>) = when (place) {
        RecallPlace.NOTES -> (Locks.Kind.NOTE to ref) in locked
        RecallPlace.CHATS -> (Locks.Kind.CHAT to ref) in locked
        RecallPlace.WRITE -> (Locks.Kind.PROJECT to ref.substringBefore('/')) in locked
        else -> false
    }

    /** Whether Ask looks in [place]. Switched off, what was read of it is taken out. */
    suspend fun setOn(place: RecallPlace, on: Boolean) {
        val off = off().let { if (on) it - place else it + place }
        prefs.edit().putString(OFF, off.joinToString(",") { it.name }).apply()
        refresh()
    }

    private fun off(): Set<RecallPlace> =
        prefs.getString(OFF, "").orEmpty().split(',').mapNotNullTo(HashSet()) { n -> RecallPlace.entries.firstOrNull { it.name == n } }

    /**
     * Brings the index up to date (only what changed is read), then reads for meaning in the background. (3.0.8) Only
     * the notes with [notesOnly]: the Notes page asks often, and the rest needn't be gone through each time.
     */
    suspend fun refresh(notesOnly: Boolean = false) = withContext(Dispatchers.IO) {
        lock.withLock {
            val off = off()
            val now = things(notesOnly).filter { it.place !in off }
            val w = db.writable
            val had = w.rawQuery("SELECT id, place, ref, stamp FROM sources" + if (notesOnly) " WHERE place = '${RecallPlace.NOTES.name}'" else "", null).use { c ->
                buildMap { while (c.moveToNext()) put(c.getString(1) + "|" + c.getString(2), c.getLong(0) to c.getString(3)) }
            }
            val keys = now.mapTo(HashSet()) { it.place.name + "|" + it.ref }
            val gone = had.filterKeys { it !in keys }.values.map { it.first }
            var dropped = gone.isNotEmpty()
            if (dropped) inOne(w) { gone.forEach { drop(w, it) } }
            for (t in now) {
                val old = had[t.place.name + "|" + t.ref]
                if (old?.second == t.stamp) continue
                if (old != null) dropped = true
                val pieces = try {
                    t.load()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // One that can't be read is left as it was, and tried again next time.
                    Log.w(TAG, "Something in ${t.place} couldn't be read", e)
                    continue
                }
                // Worked out before the transaction, which mustn't wait on anything.
                val titled = SearchTokens.forIndex(dictionary.toSimplified(t.title))
                val rows = pieces.take(MAX_PIECES).map { p -> p to (titled + SearchTokens.forIndex(dictionary.toSimplified(p.where + "\n" + p.text))).joinToString(" ") }
                inOne(w) {
                    old?.let { drop(w, it.first) }
                    // Locked while this was being read: it stays out.
                    if (!isLocked(t.place, t.ref, Locks.status.value.items.mapTo(HashSet()) { it.kind to it.id })) keep(w, t, rows)
                }
            }
            tell(w)
            if (dropped) forgetSoon()
        }
        readForMeaning()
    }

    private var forgetting: Job? = null

    /** The old words of what changed are merged away a little later, so a question asked now needn't wait for it. Kept in mind if the app is closed first. */
    private fun forgetSoon() {
        prefs.edit().putBoolean(LEFT, true).apply()
        forgetting?.cancel()
        forgetting = scope.launch {
            delay(SOON_MS)
            ChatBusy.busy.first { !it }
            lock.withLock { runCatching { forgetWords(db.writable) }.onFailure { Log.w(TAG, "Old words couldn't be merged away yet", it) } }
        }
    }

    private fun tell(w: SupportSQLiteDatabase) {
        val off = off()
        val counts = HashMap<RecallPlace, Int>()
        w.rawQuery("SELECT place, count(*) FROM sources WHERE ref NOT LIKE 'card:%' AND ref NOT LIKE 'highlight:%' GROUP BY place", null)
            .use { c -> while (c.moveToNext()) counts[RecallPlace.valueOf(c.getString(0))] = c.getInt(1) }
        // Drafts are kept by document; you count projects.
        w.rawQuery("SELECT count(DISTINCT substr(ref, 1, instr(ref, '/') - 1)) FROM sources WHERE place = ?", arrayOf(RecallPlace.WRITE.name))
            .use { c -> if (c.moveToFirst() && c.getInt(0) > 0) counts[RecallPlace.WRITE] = c.getInt(0) }
        val papers = papers()
        library.items.value.orEmpty().filter { it.enabled && it.kind == app.localmind.assistant.data.library.LibraryKind.DOCUMENT }.forEach { d ->
            val place = if (d.id in papers) RecallPlace.PAPERS else RecallPlace.BOOKS
            if (place !in off) counts[place] = (counts[place] ?: 0) + 1
        }
        val (read, all) = progress(w)
        val private = writing.projects.value.count { it.private && it.deletedAt == 0L && !Locks.isLocked(Locks.Kind.PROJECT, it.id) }
        _state.update { it.copy(counts = counts.filterValues { n -> n > 0 }, off = off, read = read, toRead = all, privateProjects = private) }
    }

    private fun progress(w: SupportSQLiteDatabase): Pair<Int, Int> {
        fun one(sql: String) = w.rawQuery(sql, null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        // Only the model in use counts: another's numbers go as it starts reading.
        val read = w.rawQuery("SELECT count(*) FROM vectors WHERE model = ?", arrayOf(meaning.readyId.orEmpty())).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        return read to one("SELECT count(*) FROM pieces")
    }

    private fun papers(): Set<Long> = shelf.books.value.filter { it.isPaper }.mapNotNullTo(HashSet()) { it.libraryId }

    // --- what there is ---

    private suspend fun things(notesOnly: Boolean): List<Thing> = buildList {
        for (n in notes.notes.value) {
            val outside = NoteRules.isOutside(n.quote, n.source, n.outside)
            // The note's own first line is its title; one with none goes by what it's from.
            val title = NoteLinks.title(n).ifBlank { n.source?.label.orEmpty() }.ifBlank { "Your note" }
            add(Thing(RecallPlace.NOTES, n.id, "${n.updatedAt}:$outside", title, n.createdAt) { cut(n.source?.label.orEmpty(), n.plain, outside) })
        }
        if (notesOnly) return@buildList
        writing.load()
        for (p in writing.projects.value) {
            if (p.private || p.deletedAt != 0L || Locks.isLocked(Locks.Kind.PROJECT, p.id)) continue
            for (id in p.roots.flatMap(Binder::documents)) {
                val node = Binder.find(p, id) ?: continue
                val stamp = writing.stampOf(p.id, id) ?: continue
                add(Thing(RecallPlace.WRITE, "${p.id}/$id", "$stamp:${node.title}:${p.title}", p.title, p.updatedAt) { cut(node.title, writing.text(p.id, id), false) })
            }
        }
        // A message deleted or written again shows in its chat's count or latest time.
        val written = dao.messageStamps().associateBy { it.conversationId }
        for (c in dao.getAllConversations()) {
            if (Locks.isLocked(Locks.Kind.CHAT, c.id)) continue
            val m = written[c.id] ?: continue
            add(Thing(RecallPlace.CHATS, c.id, "${m.messages}:${m.latest}:${c.title}", c.title.ifBlank { "Chat" }, c.updatedAt) { said(c.id) })
        }
        for (i in later.items.value) {
            if (!i.readable) continue
            add(Thing(RecallPlace.SAVED, i.id, "${i.savedAt}", i.title, i.savedAt) { cut(i.site, later.text(i.id).orEmpty(), true) })
        }
        shelf.load()
        for (b in shelf.books.value) {
            val yours = listOf(b.why.takeIf { it.isNotBlank() }?.let { "Why: $it" }, b.verdict.takeIf { it.isNotBlank() }?.let { "Verdict: $it" }).mapNotNull { it }.joinToString("\n\n")
            val quotes = b.quotes.filter { it.isNotBlank() }.joinToString("\n\n")
            val gist = b.gist?.let { g -> (listOf(g.thesis) + g.claims + g.pushback).filter { it.isNotBlank() }.joinToString("\n") }.orEmpty()
            if (yours.isBlank() && quotes.isBlank() && gist.isBlank()) continue
            add(Thing(if (b.isPaper) RecallPlace.PAPERS else RecallPlace.BOOKS, "card:${b.id}", (yours to quotes to gist).hashCode().toString(), b.title, 0) {
                // Yours is yours; a quote is its author's; a gist is the model's reading of the book.
                cut("Your card", yours, false) + cut("A quote you kept", quotes, true) +
                    Chunker.chunks(UntrustedText.clean(gist)).map { Piece("Its gist", it.text, outside = true, reply = true) }
            })
        }
        for (h in highlights.all.value) {
            add(Thing(RecallPlace.BOOKS, "highlight:${h.id}", "1", h.title, h.savedOn * DAY_MS) { listOf(Piece("Your highlight", h.text, outside = true)) })
        }
    }

    private fun cut(where: String, text: String, outside: Boolean): List<Piece> =
        Chunker.chunks(UntrustedText.clean(text)).map { c -> Piece(listOf(where, c.heading).filter { it.isNotBlank() }.distinct().joinToString(" · "), c.text, outside) }

    /** A chat's words without what was attached to them, yours and the model's told apart. */
    private suspend fun said(id: String): List<Piece> {
        val messages = dao.getMessagesForConversation(id)
        val outside = messages.any { Attachments.hasOutsideText(it.content) }
        return messages.filter { it.status == "COMPLETE" }.flatMap { m ->
            val text = Attachments.parse(m.content).text
            val reply = m.role != "USER"
            if (text.length < SHORTEST_SAID) emptyList()
            else Chunker.chunks(UntrustedText.clean(text)).map { Piece(if (reply) "SlothLlama's reply" else "You", it.text, outside, reply) }
        }
    }

    // --- keeping ---

    private inline fun inOne(w: SupportSQLiteDatabase, work: () -> Unit) {
        w.beginTransaction()
        try {
            work()
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        vectors = null
        ofNotes = null
    }

    private fun drop(w: SupportSQLiteDatabase, source: Long) {
        val of = "(SELECT id FROM pieces WHERE source_id = $source)"
        w.execSQL("DELETE FROM pieces_fts WHERE docid IN $of")
        w.execSQL("DELETE FROM vectors WHERE piece_id IN $of")
        w.execSQL("DELETE FROM pieces WHERE source_id = $source")
        w.execSQL("DELETE FROM sources WHERE id = $source")
    }

    private fun keep(w: SupportSQLiteDatabase, t: Thing, rows: List<Pair<Piece, String>>) {
        val id = w.compileStatement("INSERT INTO sources (place, ref, stamp, title, at) VALUES (?, ?, ?, ?, ?)").use { s ->
            s.bindString(1, t.place.name); s.bindString(2, t.ref); s.bindString(3, t.stamp); s.bindString(4, t.title.take(MAX_TITLE)); s.bindLong(5, t.at)
            s.executeInsert()
        }
        if (rows.isEmpty()) return
        w.compileStatement("INSERT INTO pieces (source_id, place_in, text, outside, reply) VALUES (?, ?, ?, ?, ?)").use { piece ->
            w.compileStatement("INSERT INTO pieces_fts (docid, tokens) VALUES (?, ?)").use { words ->
                for ((p, tokens) in rows) {
                    piece.clearBindings()
                    piece.bindLong(1, id); piece.bindString(2, p.where.take(MAX_TITLE)); piece.bindString(3, p.text)
                    piece.bindLong(4, if (p.outside) 1 else 0); piece.bindLong(5, if (p.reply) 1 else 0)
                    val at = piece.executeInsert()
                    words.clearBindings()
                    words.bindLong(1, at)
                    words.bindString(2, tokens)
                    words.executeInsert()
                }
            }
        }
    }

    // --- meaning ---

    /** Gives every passage its meaning, a few at a time, pausing while a reply is being written. */
    @Synchronized
    private fun readForMeaning() {
        if (reader?.isActive == true || meaning.readyId == null) return
        // Said before it starts, or for a moment it would look as if there were nothing left to read.
        _state.update { it.copy(reading = true) }
        reader = scope.launch {
            try {
                readAll()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Reading for meaning stopped", e)
            } finally {
                _state.update { it.copy(reading = false) }
            }
        }
    }

    private suspend fun readAll() {
        while (true) {
            val model = meaning.readyId ?: return
            ChatBusy.busy.first { !it }
            val batch = lock.withLock {
                // Another model's numbers mean nothing beside this one's.
                db.writable.execSQL("DELETE FROM vectors WHERE model != ?", arrayOf<Any?>(model))
                // What you wrote first, then the chats, which are many.
                db.readable.rawQuery(
                    "SELECT p.id, s.title, p.place_in, p.text FROM pieces p JOIN sources s ON s.id = p.source_id " +
                        "WHERE NOT EXISTS (SELECT 1 FROM vectors v WHERE v.piece_id = p.id) ORDER BY s.place = '${RecallPlace.CHATS.name}', p.id DESC LIMIT $BATCH", null
                ).use { c -> buildList { while (c.moveToNext()) add(Triple(c.getLong(0), c.getString(1), c.getString(2) + "\n" + c.getString(3))) } }
            }
            if (batch.isEmpty()) return
            val made = batch.mapNotNull { (id, title, text) -> meaning.embedDocument(title, text)?.let { id to it } }
            if (made.isEmpty()) return
            lock.withLock {
                val w = db.writable
                inOne(w) {
                    // Only for a passage that's still there: one locked meanwhile leaves nothing behind.
                    w.compileStatement("INSERT OR REPLACE INTO vectors (piece_id, model, vec) SELECT ?, ?, ? WHERE EXISTS (SELECT 1 FROM pieces WHERE id = ?)").use { s ->
                        made.forEach { (id, v) ->
                            s.clearBindings()
                            s.bindLong(1, id); s.bindString(2, model); s.bindBlob(3, Vectors.toBytes(v)); s.bindLong(4, id)
                            s.executeInsert()
                        }
                    }
                }
                val (read, all) = progress(w)
                _state.update { it.copy(read = read, toRead = all) }
            }
        }
    }

    // --- asking ---

    /**
     * What answers [question], best first, in [only] (everywhere when null). Brought up to date first, so
     * what you wrote a moment ago counts and what you deleted doesn't.
     */
    suspend fun find(question: String, only: RecallPlace? = null): List<Recalled> = find(question, only?.let(::setOf) ?: RecallPlace.entries.toSet())

    /** The same in several places (3.0.2), at most [max] passages of [tokens], without what [skip] says to leave out. */
    suspend fun find(
        question: String, within: Set<RecallPlace>, max: Int = Recall.MAX_PASSAGES, tokens: Int = Recall.MAX_TOKENS, skip: (Recalled) -> Boolean = { false }
    ): List<Recalled> = withContext(Dispatchers.IO) {
        val asked = question.trim()
        if (asked.isEmpty()) return@withContext emptyList()
        runCatching { library.refresh() }
        refresh()
        val off = off()
        val places = within - off
        val q = runCatching { meaning.embedQuery(asked) }.onFailure { if (it is CancellationException) throw it }.getOrNull()

        val (words, near) = lock.withLock { byWords(asked, places) to q?.let { nearest(it, places) }.orEmpty() }
        val papers = papers()
        val docs = if (RecallPlace.PAPERS !in places && RecallPlace.BOOKS !in places) LibraryStore.Candidates(emptyList(), emptyList())
        else library.candidates(asked, q) { (if (it in papers) RecallPlace.PAPERS else RecallPlace.BOOKS) in places }

        // One ranking of both: a library passage goes by minus its number, so the two never meet.
        val ranked = Vectors.fuse(
            Recall.takeTurns(words, docs.byWords.map { -it }),
            (near + docs.byMeaning.map { -it.first to it.second }).sortedByDescending { it.second }.take(CANDIDATES),
            FLOOR
        )
        val found = ranked.take(CANDIDATES).mapNotNull { id ->
            if (id >= 0) passageOf(id)
            else library.passageOf(-id)?.let { p ->
                val book = shelf.books.value.firstOrNull { it.libraryId == p.doc }
                Recalled(
                    if (p.doc in papers) RecallPlace.PAPERS else RecallPlace.BOOKS, RecallRef.OfDocument(p.doc, -id),
                    book?.title ?: p.name.substringBeforeLast('.'), p.heading, p.text, outside = true, at = p.addedAt
                )
            }
        }
        Recall.choose(found.filterNot(skip), max, tokens)
    }

    /** (3.0.8) Whether notes can be found by meaning: there's a model, and Ask hasn't been told to leave notes alone. */
    val notesByMeaning: Boolean get() = meaning.readyId != null && RecallPlace.NOTES !in off()

    /** (3.0.8) The notes near [text] in meaning, the closest first, with their likeness. Empty without a meaning model. */
    suspend fun notesAbout(text: String): List<Pair<String, Float>> = withContext(Dispatchers.IO) {
        if (!notesByMeaning || text.isBlank()) return@withContext emptyList()
        refresh(notesOnly = true)
        val q = meaning.embedQuery(text) ?: return@withContext emptyList()
        lock.withLock { noteVectors()?.likeness(q) }.orEmpty().filter { it.second >= FLOOR }.sortedByDescending { it.second }.take(NOTES_FOUND)
    }

    /** (3.0.8) Every other note's likeness to the note [id] as it was last read for meaning; empty until it has been. */
    suspend fun notesLike(id: String): List<Pair<String, Float>> = withContext(Dispatchers.IO) {
        if (!notesByMeaning) return@withContext emptyList()
        lock.withLock { noteVectors()?.let { v -> v.middle(id)?.let { v.likeness(it, except = id) } } }.orEmpty()
    }

    private fun noteVectors(): SourceVectors? {
        val model = meaning.readyId ?: return null
        return ofNotes?.takeIf { it.model == model } ?: SourceVectors.read(
            model,
            db.readable.rawQuery(
                "SELECT s.ref, v.vec FROM vectors v JOIN pieces p ON p.id = v.piece_id JOIN sources s ON s.id = p.source_id WHERE v.model = ? AND s.place = ?",
                arrayOf(model, RecallPlace.NOTES.name)
            )
        ).also { ofNotes = it }
    }

    private suspend fun byWords(question: String, places: Set<RecallPlace>): List<Long> {
        val terms = SearchTokens.forQuery(dictionary.toSimplified(question)).take(MAX_TERMS)
        if (terms.isEmpty() || places.isEmpty()) return emptyList()
        val needed = maxOf(1, ceil(terms.size * MIN_SHARE).toInt())
        val scored = ArrayList<Pair<Long, Double>>()
        db.readable.rawQuery(
            "SELECT pieces_fts.docid, matchinfo(pieces_fts, 'pcnalx') FROM pieces_fts JOIN pieces p ON p.id = pieces_fts.docid " +
                "JOIN sources s ON s.id = p.source_id WHERE pieces_fts MATCH ? AND s.place IN (${names(places)}) LIMIT $MOST_ROWS",
            arrayOf(terms.joinToString(" OR ") { "\"$it\"" })
        ).use { c ->
            while (c.moveToNext()) {
                val (score, matched) = Bm25.score(c.getBlob(1))
                if (matched >= needed) scored += c.getLong(0) to score
            }
        }
        return scored.sortedByDescending { it.second }.take(CANDIDATES).map { it.first }
    }

    private fun nearest(q: FloatArray, places: Set<RecallPlace>): List<Pair<Long, Float>> {
        val model = meaning.readyId ?: return emptyList()
        // What a vector is of: its place's number.
        val table = vectors?.takeIf { it.model == model } ?: VectorTable.read(
            model,
            db.readable.rawQuery(
                "SELECT v.piece_id, CASE s.place ${RecallPlace.entries.joinToString(" ") { "WHEN '${it.name}' THEN ${it.ordinal}" }} END, v.vec " +
                    "FROM vectors v JOIN pieces p ON p.id = v.piece_id JOIN sources s ON s.id = p.source_id WHERE v.model = ?",
                arrayOf(model)
            )
        ).also { vectors = it } ?: return emptyList()
        val wanted = places.mapTo(HashSet()) { it.ordinal.toLong() }
        return table.nearest(q, CANDIDATES) { it in wanted }
    }

    private fun names(places: Set<RecallPlace>) = places.joinToString(",") { "'${it.name}'" }

    private fun passageOf(piece: Long): Recalled? = db.readable.rawQuery(
        "SELECT s.place, s.ref, s.title, s.at, p.place_in, p.text, p.outside, p.reply FROM pieces p JOIN sources s ON s.id = p.source_id WHERE p.id = ?",
        arrayOf(piece.toString())
    ).use { c ->
        if (!c.moveToFirst()) return null
        val place = RecallPlace.valueOf(c.getString(0))
        val ref = c.getString(1)
        Recalled(
            place,
            when {
                ref.startsWith("card:") -> RecallRef.OfCard(ref.removePrefix("card:"))
                ref.startsWith("highlight:") -> RecallRef.OfHighlight(ref.removePrefix("highlight:"))
                place == RecallPlace.NOTES -> RecallRef.OfNote(ref)
                place == RecallPlace.WRITE -> RecallRef.OfDraft(ref.substringBefore('/'), ref.substringAfter('/'))
                place == RecallPlace.CHATS -> RecallRef.OfChat(ref)
                else -> RecallRef.OfPage(ref)
            },
            c.getString(2), c.getString(4), c.getString(5), outside = c.getInt(6) == 1, at = c.getLong(3), reply = c.getInt(7) == 1
        )
    }

    private companion object {
        const val TAG = "RecallIndex"
        const val OFF = "off"
        /** Old words are still to be merged away. */
        const val LEFT = "left"
        const val SOON_MS = 1_000L
        const val DAY_MS = 86_400_000L
        const val MAX_TITLE = 200
        /** A chat or page longer than this many passages is read up to here. */
        const val MAX_PIECES = 2_000
        /** "Thanks!" and "yes" answer nothing. */
        const val SHORTEST_SAID = 25
        const val BATCH = 16
        const val CANDIDATES = 60
        const val NOTES_FOUND = 12
        const val MOST_ROWS = 4_000
        const val MAX_TERMS = 24
        // As the library's: see LibraryStore.
        const val MIN_SHARE = 0.4
        const val FLOOR = 0.42f
    }
}
