package app.localmind.assistant.data.lobster

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import app.localmind.assistant.data.files.readAtMost
import app.localmind.assistant.domain.models.ModelOrder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** What the Lobster page shows. */
data class MailboxState(
    /** The Lobster is switched on in SlothLlama. */
    val enabled: Boolean = false,
    /** The mailbox folder's name, once one is chosen. */
    val folderName: String? = null,
    /** The folder was chosen but can't be opened any more (moved, deleted, permission gone). */
    val folderMissing: Boolean = false,
    val status: LobsterStatus? = null,
    val paused: Boolean = false,
    val catch: List<CaughtItem> = emptyList(),
    val orders: List<OrderView> = emptyList(),
    val lastChecked: Long = 0,
    /** (1.67) Models the Lobster brought (or listed), for the Models page rather than the catch. */
    val models: List<ModelCatch> = emptyList()
)

/**
 * A "model" or "model-list" catch, with what its attached JSON says; or the Lobster's note that it
 * couldn't fetch a model ([problem], plain text), so that shows on the Models page too.
 */
data class ModelCatch(
    val fileName: String,
    val catch: LobsterCatch,
    val ready: ModelReady?,
    val listing: ModelListing?,
    val problem: String? = null,
    /** (2.62) A notice of newer files (never a download), its repositories you muted left out. */
    val update: ModelUpdateNotice? = null
)

/** A catch file, read and decrypted (or not readable yet). */
data class CaughtItem(val fileName: String, val item: LobsterCatch?, val unreadable: Boolean = false)

data class OrderView(val sent: SentOrder, val state: OrderState)

enum class OrderState(val label: String) {
    WAITING("Waiting in the mailbox"),
    PICKED_UP("With the Lobster"),
    DONE("Brought back")
}

/**
 * The mailbox shared with the SlothLobster, the separate app that goes online for you.
 * SlothLlama itself never goes online: it only reads and writes this folder.
 *
 *   orders/   jobs for the Lobster (SlothLlama writes them; the Lobster removes them when taken)
 *   catch/    what the Lobster brings back (the Lobster writes; SlothLlama removes once filed)
 *   status.lobster   the Lobster's heartbeat
 *   STOP      while this file exists, the Lobster pauses
 *
 * Everything but STOP is encrypted with a key only the two apps hold ([MailboxCrypto]).
 * Whatever comes back is data, never instructions: it's shown, filed or quoted, never acted on.
 */
/** A covers catch's file (slothbooks-covers.json), as the Lobster writes it. */
@kotlinx.serialization.Serializable
private data class CoverBatchIn(
    val format: String = "",
    val v: Int = 1,
    val mode: String = "set",
    val covers: List<CoverFoundIn> = emptyList(),
    val missing: List<String> = emptyList()
)

@kotlinx.serialization.Serializable
private data class CoverFoundIn(val id: String, val source: String = "", val images: List<String> = emptyList())

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LobsterMailbox @Inject constructor(
    @ApplicationContext private val context: Context,
    private val later: app.localmind.assistant.data.later.ReadingList,
    private val books: app.localmind.assistant.data.books.BookShelf,
    private val files: app.localmind.assistant.data.books.PaperFiles,
    private val covers: app.localmind.assistant.data.books.CoverStore,
    private val editions: app.localmind.assistant.data.edition.EditionStore
) {

    // Not in SlothLlama's backups: the key stays on this tablet (pair again after a restore).
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val io = Dispatchers.IO.limitedParallelism(1)

    private val _state = MutableStateFlow(MailboxState(enabled = prefs.getBoolean(KEY_ENABLED, false)))
    val state: StateFlow<MailboxState> = _state.asStateFlow()

    /** Switched on with a folder chosen (whether the folder still opens is checked on use). */
    val isReady: Boolean get() = _state.value.enabled && prefs.getString(KEY_FOLDER, null) != null

    // --- setup ---

    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        _state.value = _state.value.copy(enabled = on)
        LobsterCheck.schedule(context, on)
    }

    /**
     * For the background check: (items waiting, how many weren't there last time). Remembers
     * what it has seen, so each catch is announced once.
     */
    suspend fun newCatch(): Pair<Int, Int> = withContext(io) {
        refreshLocked()
        val names = _state.value.catch.filter { it.item != null }.map { it.fileName }.toSet()
        val seen = prefs.getStringSet(KEY_NOTIFIED, emptySet()).orEmpty()
        prefs.edit().putStringSet(KEY_NOTIFIED, names).apply()
        names.size to (names - seen).size
    }

    /** The folder picked with the system picker; the app keeps permission to read and write it. */
    suspend fun setFolder(uri: Uri) = withContext(io) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        prefs.getString(KEY_FOLDER, null)?.let { old ->
            if (old != uri.toString()) runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), flags) }
        }
        context.contentResolver.takePersistableUriPermission(uri, flags)
        prefs.edit().putString(KEY_FOLDER, uri.toString()).apply()
        folder()?.let { root ->
            dir(root, ORDERS)
            dir(root, CATCH)
        }
        refreshLocked()
    }

    private val vault = KeyVault(prefs)
    @Volatile private var cachedKey: ByteArray? = null

    /** The shared key, made on first use and kept wrapped by the Keystore ([KeyVault]). */
    @Synchronized
    fun key(): ByteArray {
        cachedKey?.let { return it }
        val key = vault.load() ?: MailboxCrypto.newKey().also(vault::save)
        cachedKey = key
        return key
    }

    /** The pairing code to give the Lobster once. */
    fun pairingCode(): String = MailboxCrypto.pairingCode(key())

    /** A new key: the Lobster must be paired again; files sealed with the old key can't be read. */
    @Synchronized
    fun newKey() {
        val key = MailboxCrypto.newKey()
        vault.save(key)
        cachedKey = key
    }

    // --- (1.89) devices in step ---

    /**
     * The sealed snapshots the Lobster brought from your other devices (the .sync files in sync/in), by
     * file name. They're sealed with the devices' own key, which the Lobster doesn't have.
     */
    suspend fun syncInbox(): List<Pair<String, ByteArray>> = withContext(io) {
        val root = folder() ?: return@withContext emptyList()
        val sync = root.findFile(SYNC)?.takeIf { it.isDirectory } ?: return@withContext emptyList()
        // (1.89.1) sync/out too: when the mailbox folder itself is shared between devices (by
        // Syncthing, say), the other devices' own snapshots are already here. The caller skips
        // this device's, and an older copy of a snapshot than one already merged is refused.
        listOf(SYNC_IN, SYNC_OUT).flatMap { name ->
            val dir = sync.findFile(name)?.takeIf { it.isDirectory } ?: return@flatMap emptyList()
            dir.listFiles().filter {
                val n = it.name.orEmpty()
                it.isFile && n.endsWith(SYNC_EXT) && !n.endsWith(PRESS_EXT) && !n.endsWith(INK_EXT)
            }.take(MAX_SYNC_FILES)
                .mapNotNull { f -> read(f, MAX_SYNC_BYTES.toLong())?.let { f.name.orEmpty() to it } }
        }
    }

    /**
     * (1.96) The press's sealed papers from your other devices (sync/in, and sync/out for a shared
     * folder): only files whose version ("time:size") isn't in [seen], as (name, version, bytes).
     */
    suspend fun pressInbox(seen: Map<String, String>): List<Triple<String, String, ByteArray>> = sideInbox(PRESS_EXT, seen)

    /** (2.35) Handwriting from your other devices (.ink.sync), the same way as [pressInbox]. */
    suspend fun inkInbox(seen: Map<String, String>): List<Triple<String, String, ByteArray>> = sideInbox(INK_EXT, seen)

    private suspend fun sideInbox(ext: String, seen: Map<String, String>): List<Triple<String, String, ByteArray>> = withContext(io) {
        val root = folder() ?: return@withContext emptyList()
        val sync = root.findFile(SYNC)?.takeIf { it.isDirectory } ?: return@withContext emptyList()
        listOf(SYNC_IN, SYNC_OUT).flatMap { name ->
            val dir = sync.findFile(name)?.takeIf { it.isDirectory } ?: return@flatMap emptyList()
            dir.listFiles().filter { it.isFile && it.name.orEmpty().endsWith(ext) }.take(MAX_SYNC_FILES).mapNotNull { f ->
                val version = "${f.lastModified()}:${f.length()}"
                if (seen[f.name.orEmpty()] == version) return@mapNotNull null
                read(f, MAX_SYNC_BYTES.toLong())?.let { Triple(f.name.orEmpty(), version, it) }
            }
        }
    }

    /** Puts this device's sealed snapshot where the Lobster picks it up (sync/out/[name]). */
    suspend fun putSync(name: String, bytes: ByteArray) = withContext(io) {
        require(bytes.size <= MAX_SYNC_BYTES) { "Too much to keep in step at once." }
        val root = folder() ?: error("The Lobster's mailbox folder can't be opened.")
        val out = dir(dir(root, SYNC), SYNC_OUT)
        write(out, name, bytes, replace = true)
    }

    // --- orders ---

    /** Puts an order in the mailbox. Throws with a readable message if it can't. */
    suspend fun send(kind: OrderKind, text: String, deep: Boolean = false, deliver: String = "library"): LobsterOrder = withContext(io) {
        check(_state.value.enabled) { "The SlothLobster is switched off (Lobster page)." }
        val root = folder() ?: error("Choose the Lobster's mailbox folder first (Lobster page).")
        // Settings sent as JSON must arrive whole: too long is refused here, never cut short.
        // (1.95) SlothLobster 1.17 takes the edition's settings and a section to try up to 16,000 characters;
        // (2.6) 1.25 takes 64,000, for pack feeds. The sender keeps each Lobster to what it takes.
        val limit = if (kind == OrderKind.EDITION || kind == OrderKind.EDITION_TRY) MAX_PLAN_ORDER_CHARS else MAX_ORDER_CHARS
        if (kind == OrderKind.EDITION || kind == OrderKind.EDITION_TRY) check(text.length <= limit) { "The edition's settings are too long for one order: fewer sources or words." }
        val order = orderLocked(root, kind, text.trim().take(limit), deep, deliver)
        refreshLocked()
        order
    }

    /** Writes an order into the mailbox, sealed, and notes it as sent. Called on [io]. */
    private fun orderLocked(root: DocumentFile, kind: OrderKind, text: String, deep: Boolean, deliver: String): LobsterOrder {
        val order = LobsterOrder(
            id = UUID.randomUUID().toString(),
            kind = kind.id,
            text = text,
            depth = if (deep) "deep" else "quick",
            deliver = deliver,
            createdAt = System.currentTimeMillis()
        )
        val name = "${order.createdAt}-${order.id.take(8)}.order"
        val bytes = MailboxCrypto.seal(key(), "order", json.encodeToString(LobsterOrder.serializer(), order).toByteArray())
        write(dir(root, ORDERS), name, bytes)
        val sent = (listOf(SentOrder(order, name)) + sentOrders()).take(MAX_KEPT_ORDERS)
        prefs.edit().putString(KEY_SENT, json.encodeToString(SENT_LIST, sent)).apply()
        return order
    }

    /** Takes an order back if the Lobster hasn't picked it up yet. */
    suspend fun cancel(sent: SentOrder) = withContext(io) {
        folder()?.let { root -> dir(root, ORDERS).findFile(sent.fileName)?.delete() }
        prefs.edit().putString(KEY_SENT, json.encodeToString(SENT_LIST, sentOrders().filterNot { it.order.id == sent.order.id })).apply()
        refreshLocked()
    }

    // --- pause ---

    suspend fun setPaused(paused: Boolean) = withContext(io) {
        val root = folder() ?: return@withContext
        val stop = root.findFile(STOP)
        if (paused && stop == null) root.createFile("application/octet-stream", STOP)
        if (!paused) stop?.delete()
        refreshLocked()
    }

    // --- reading ---

    suspend fun refresh() = withContext(io) { refreshLocked() }

    /** Removes a catch file once it's been filed or dismissed. */
    suspend fun remove(item: CaughtItem) = withContext(io) {
        folder()?.let { root -> dir(root, CATCH).findFile(item.fileName)?.delete() }
        item.item?.orderId?.let { id ->
            prefs.edit().putStringSet(KEY_DONE, (prefs.getStringSet(KEY_DONE, emptySet()).orEmpty() + id).toSet()).apply()
        }
        refreshLocked()
    }

    /** When the ticker's file was last read (its modified time), so it's read again only when new. */
    @Volatile private var quotesStamp = 0L

    private fun refreshLocked() {
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val chosen = prefs.getString(KEY_FOLDER, null)
        val root = folder()
        if (root == null) {
            _state.value = MailboxState(enabled = enabled, folderMissing = chosen != null, orders = orderViews(emptySet(), emptySet()))
            return
        }
        val key = key()
        val status = root.findFile(STATUS)?.let { f -> read(f)?.let { MailboxCrypto.open(key, "status", it) } }
            ?.let { runCatching { json.decodeFromString(LobsterStatus.serializer(), String(it)) }.getOrNull() }
        // (2.13) The ticker's prices, read again only when the Lobster has left new ones.
        val quotesFile = root.findFile(QUOTES)
        if (quotesFile == null) {
            if (quotesStamp != 0L) editions.keepQuotes(null)
            quotesStamp = 0L
        } else if (quotesFile.lastModified() != quotesStamp) {
            // A file still being written (or synced) doesn't open: tried again next time.
            read(quotesFile)?.let { MailboxCrypto.open(key, "quotes", it) }?.let {
                editions.keepQuotes(String(it, Charsets.UTF_8))
                quotesStamp = quotesFile.lastModified()
            }
        }
        val catchFiles = dir(root, CATCH).listFiles().filter { it.isFile && it.name?.endsWith(".catch") == true }
            .sortedByDescending { it.name }
        val now = System.currentTimeMillis()
        val catch = catchFiles.take(MAX_CATCH).map { f ->
            val item = read(f)?.let { MailboxCrypto.open(key, "catch", it) }
                ?.let { runCatching { json.decodeFromString(LobsterCatch.serializer(), String(it)) }.getOrNull() }
            // A file still being synced fails to open; only call it unreadable once it's had time.
            CaughtItem(f.name.orEmpty(), item, unreadable = item == null && now - f.lastModified() > UNREADABLE_AFTER_MS)
        }.filter { it.item != null || it.unreadable }
            .filterNot { shelvedForLater(root, it) }
            .filterNot { keptAsFile(root, it) }
            .filterNot { keptCovers(root, it) }
            .filterNot { keptEdition(root, it) }
        val modelOrders = sentOrders().filter { it.order.kind == OrderKind.MODEL.id }.map { it.order.id }.toSet()
        val models = catch.mapNotNull { modelCatch(it) ?: modelProblem(it, modelOrders) }
        val waiting = dir(root, ORDERS).listFiles().mapNotNull { it.name }.toSet()
        val answered = catch.mapNotNull { it.item?.orderId }.toSet() + prefs.getStringSet(KEY_DONE, emptySet()).orEmpty()
        _state.value = MailboxState(
            enabled = enabled,
            folderName = root.name,
            status = status,
            paused = root.findFile(STOP) != null,
            catch = catch.filterNot { c -> models.any { it.fileName == c.fileName } },
            orders = orderViews(waiting, answered),
            lastChecked = now,
            models = models
        )
    }

    /**
     * A page saved for later goes straight to the Later shelf and out of the mailbox, so it never
     * sits in the catch. True when [ci] was one (even if its file couldn't be deleted this time).
     */
    private fun shelvedForLater(root: DocumentFile, ci: CaughtItem): Boolean {
        val c = ci.item ?: return false
        if (c.kind != LATER) return false
        return runCatching {
            later.importCatch(c)
            dir(root, CATCH).findFile(ci.fileName)?.delete()
            c.orderId?.let { id -> prefs.edit().putStringSet(KEY_DONE, (prefs.getStringSet(KEY_DONE, emptySet()).orEmpty() + id).toSet()).apply() }
            true
        }.getOrElse { e ->
            Log.w(TAG, "Couldn't shelve a page for later", e)
            false
        }
    }

    /**
     * A PDF or EPUB the Lobster fetched is kept as a file in Documents/SlothBooks (Papers for a
     * PDF, Books for an EPUB) and added to SlothBooks, then taken out of the mailbox. True when
     * [ci] was one and it's been kept.
     *
     * (2.2) A paper from a Papers order comes with its card (title, authors, year, abstract,
     * citations), which fills the book's catalogue. One already in Papers with its file isn't
     * added twice. Its order is done only with its last catch (a paper marked "more" isn't).
     */
    private fun keptAsFile(root: DocumentFile, ci: CaughtItem): Boolean {
        val c = ci.item ?: return false
        val name = c.fileName ?: return false
        val b64 = c.fileBase64 ?: return false
        val epub = name.endsWith(".epub", ignoreCase = true)
        if (!epub && !name.endsWith(".pdf", ignoreCase = true)) return false
        val kept = prefs.getStringSet(KEY_KEPT, emptySet()).orEmpty()
        return runCatching {
            if (c.id in kept) {
                // Kept already; only its mailbox file is left to tidy away.
                dir(root, CATCH).findFile(ci.fileName)?.delete()
                return@runCatching true
            }
            val paper = c.paper?.takeIf { !epub }
            val title = paper?.title?.trim()?.take(300)?.ifBlank { null }
            val have = title != null && books.snapshotBlocking().any {
                it.isPaper && it.hasFile && app.localmind.assistant.domain.books.PaperOrders.sameTitle(it.title, title)
            }
            if (!have) {
                val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                val folder = if (epub) app.localmind.assistant.data.books.PaperFiles.BOOKS else app.localmind.assistant.data.books.PaperFiles.PAPERS
                val uri = files.save(name, bytes, folder)
                books.addFileBlocking(
                    title = title ?: app.localmind.assistant.data.books.PaperFiles.titleFrom(name),
                    kind = if (epub) app.localmind.assistant.domain.books.Kinds.BOOK else app.localmind.assistant.domain.books.Kinds.PAPER,
                    uri = uri.toString(),
                    fileName = name,
                    // Where the PDF came from: a paper's second source is its PDF link.
                    source = (if (paper != null) c.sources.getOrNull(1) else null)?.url ?: c.sources.firstOrNull()?.url.orEmpty(),
                    fresh = true,
                    author = paper?.let { app.localmind.assistant.domain.books.PaperOrders.author(it.authors).take(200) }.orEmpty(),
                    year = paper?.year?.takeIf { it in 1500..2100 },
                    about = paper?.let { app.localmind.assistant.domain.books.PaperOrders.about(it.abstract) }.orEmpty(),
                    notes = paper?.let { app.localmind.assistant.domain.books.PaperOrders.notes(it.cites, it.venue, it.doi, it.arxiv, it.category) }.orEmpty()
                )
            }
            prefs.edit().putStringSet(KEY_KEPT, (kept + c.id).toList().takeLast(MAX_KEPT_IDS).toSet()).apply()
            dir(root, CATCH).findFile(ci.fileName)?.delete()
            if (paper?.more != true) c.orderId?.let { id -> prefs.edit().putStringSet(KEY_DONE, (prefs.getStringSet(KEY_DONE, emptySet()).orEmpty() + id).toSet()).apply() }
            true
        }.getOrElse { e ->
            Log.w(TAG, "Couldn't keep $name in SlothBooks", e)
            false
        }
    }

    /**
     * Covers the Lobster found for SlothBooks: each picture is drawn again by [covers] before it's
     * kept, then the books are updated and the catch leaves the mailbox. "set" batches give a book
     * its cover (never over one you chose or one from its own file); "pick" batches are choices.
     */
    private fun keptCovers(root: DocumentFile, ci: CaughtItem): Boolean {
        val c = ci.item ?: return false
        if (c.kind != COVERS) return false
        return runCatching {
            val raw = c.fileBase64?.let { android.util.Base64.decode(it, android.util.Base64.DEFAULT) } ?: error("No covers file")
            val batch = json.decodeFromString(CoverBatchIn.serializer(), String(raw, Charsets.UTF_8))
            require(batch.format == "slothbooks-covers") { "Not a covers file" }
            val shelf = books.snapshotBlocking()
            fun bookFor(short: String) = shelf.firstOrNull { short.length >= 8 && it.id.startsWith(short) }
            val now = System.currentTimeMillis()
            val edits = HashMap<String, (app.localmind.assistant.domain.books.Book) -> app.localmind.assistant.domain.books.Book>()
            for (found in batch.covers.take(MAX_COVERS)) {
                val b = bookFor(found.id) ?: continue
                val pictures = found.images.take(3).mapNotNull { runCatching { android.util.Base64.decode(it, android.util.Base64.DEFAULT) }.getOrNull() }
                if (batch.mode == "pick") {
                    var n = 0
                    pictures.forEach { bytes ->
                        if (covers.keep(app.localmind.assistant.data.books.CoverStore.nameFor(b.id, n + 1), bytes) != null) n++
                    }
                    if (n > 0) edits[b.id] = { it.copy(coverChoices = n, updatedAt = now) }
                } else {
                    if (app.localmind.assistant.domain.books.CoverSource.keeps(b.coverSource)) continue
                    val kept = pictures.firstOrNull()?.let { covers.keep(app.localmind.assistant.data.books.CoverStore.nameFor(b.id), it) } ?: continue
                    edits[b.id] = { it.copy(cover = kept, coverSource = app.localmind.assistant.domain.books.CoverSource.LOBSTER, updatedAt = now) }
                }
            }
            if (batch.mode != "pick") {
                batch.missing.mapNotNull { bookFor(it) }.filter { it.cover.isBlank() }.forEach { b ->
                    edits[b.id] = { it.copy(coverSource = app.localmind.assistant.domain.books.CoverSource.MISSING, updatedAt = now) }
                }
            } else {
                batch.missing.mapNotNull { bookFor(it) }.forEach { b -> edits[b.id] = { it.copy(coverChoices = -1, updatedAt = now) } }
            }
            if (edits.isNotEmpty()) books.changeBlocking { list -> list.map { b -> edits[b.id]?.invoke(b) ?: b } }
            dir(root, CATCH).findFile(ci.fileName)?.delete()
            c.orderId?.let { id -> prefs.edit().putStringSet(KEY_DONE, (prefs.getStringSet(KEY_DONE, emptySet()).orEmpty() + id).toSet()).apply() }
            true
        }.getOrElse { e ->
            Log.w(TAG, "Couldn't take covers", e)
            false
        }
    }

    /**
     * An edition goes to the edition page (its paper is the attached sloth-express.json) and out of
     * the mailbox; the note saying the Lobster took the edition's settings is noted and goes too.
     * An edition whose paper won't read stays in the catch, where its plain copy can still be read.
     */
    private fun keptEdition(root: DocumentFile, ci: CaughtItem): Boolean {
        val c = ci.item ?: return false
        if (c.kind != EDITION && c.kind != EDITION_PLAN && c.kind != EDITION_TRY && c.kind != FEED_TEST && c.kind != BREAKING) return false
        return runCatching {
            if (c.kind == EDITION) {
                val raw = c.fileBase64?.let { android.util.Base64.decode(it, android.util.Base64.DEFAULT) } ?: error("No paper attached")
                // (1.97) Made by this device's own Lobster: its sections' stories for Later go there from here.
                check(editions.keepBlocking(String(raw, Charsets.UTF_8)) { e, setup -> toLaterLocked(root, e, setup) }) { "Not an edition" }
                // (2.10) Its summaries are written the next time the tablet charges, app open or not.
                runCatching { app.localmind.assistant.data.edition.ExpressWriting.soon(context) }
            }
            // (1.95) A section tried: shown in its settings, not kept.
            if (c.kind == EDITION_TRY) {
                val raw = c.fileBase64?.let { android.util.Base64.decode(it, android.util.Base64.DEFAULT) } ?: error("No section attached")
                check(editions.keepTryBlocking(String(raw, Charsets.UTF_8))) { "Not a section tried" }
            }
            // (2.6) A feed tested: shown on the sources page, not kept. The answer is the catch's text.
            if (c.kind == FEED_TEST) check(editions.keepFeedTestBlocking(c.text)) { "Not a feed tested" }
            // (2.12) A breaking story between papers: kept for the Express's banner, not a paper.
            if (c.kind == BREAKING) {
                val raw = c.fileBase64?.let { android.util.Base64.decode(it, android.util.Base64.DEFAULT) } ?: error("No story attached")
                check(editions.keepBreakingBlocking(String(raw, Charsets.UTF_8))) { "Not a breaking story" }
            }
            if (c.kind != EDITION_TRY && c.kind != FEED_TEST && c.kind != BREAKING && (c.orderId != null || c.kind == EDITION_PLAN)) editions.acceptedBlocking(c.createdAt)
            dir(root, CATCH).findFile(ci.fileName)?.delete()
            c.orderId?.let { id -> prefs.edit().putStringSet(KEY_DONE, (prefs.getStringSet(KEY_DONE, emptySet()).orEmpty() + id).toSet()).apply() }
            true
        }.getOrElse { e ->
            Log.w(TAG, "Couldn't keep an edition", e)
            false
        }
    }

    /**
     * (1.97) A new paper's stories for Later (sections set to go there): read clean, shelved at
     * once; not read yet, fetched to Later by the Lobster, a few a paper; a page it couldn't read
     * stays in the paper. Only the device whose own Lobster made the paper does this: Later then
     * travels to your other devices with devices in step.
     */
    private fun toLaterLocked(root: DocumentFile, e: app.localmind.assistant.domain.edition.EditionOut, setup: app.localmind.assistant.domain.edition.EditionSetup) {
        val R = app.localmind.assistant.domain.edition.StoryRules
        // (2.11) With the round-up words, so a round-up isn't shelved as a story.
        val stories = R.forLater(e, app.localmind.assistant.domain.edition.Roundups.planWith(setup))
        if (stories.isEmpty()) return
        val plan = R.laterPlan(stories, known = later::knows)
        plan.keep.forEach { st -> later.keepText(st.title, st.url, app.localmind.assistant.domain.edition.Editions.cleanText(st)) }
        plan.fetch.forEach { st -> orderLocked(root, OrderKind.FETCH, st.url, deep = false, deliver = "later") }
        Log.i(TAG, "Paper to Later: ${plan.keep.size} kept, ${plan.fetch.size} to fetch, ${plan.skip.size} left in the paper")
    }

    // --- models (1.67) ---

    /** A model catch read: its JSON must parse and name only plain .gguf files, or it's left as an ordinary catch. */
    private fun modelCatch(ci: CaughtItem): ModelCatch? {
        val c = ci.item ?: return null
        if (c.kind != MODEL && c.kind != MODEL_LIST && c.kind != MODEL_UPDATE) return null
        val raw = c.fileBase64?.let { runCatching { String(android.util.Base64.decode(it, android.util.Base64.DEFAULT), Charsets.UTF_8) }.getOrNull() }
            ?: return null
        if (c.kind == MODEL_UPDATE) {
            // (2.62) Only plain repositories and .gguf paths, as an order would take them.
            val notice = runCatching { json.decodeFromString(ModelUpdateNotice.serializer(), raw) }.getOrNull() ?: return null
            val muted = mutedModelRepos()
            val items = notice.updates.filter { u ->
                ModelOrder.repo(u.repo) == u.repo && u.path.isNotEmpty() && ModelOrder.path(u.path) == u.path &&
                    (u.kind == "CHANGED" || u.kind == "NEW") && u.size > 0 && (u.sha256 == null || ModelOrder.isSha256(u.sha256)) && u.repo !in muted
            }.map {
                fun plain(s: String, max: Int) = s.replace(Regex("[\\p{Cntrl}\\p{Cf}]+"), " ").replace(Regex("\\s+"), " ").trim().take(max)
                it.copy(
                    yours = it.yours.takeIf { y -> ModelOrder.path(y) == y }.orEmpty(),
                    commit = it.commit.takeIf { c -> Regex("^[0-9a-f]{40}$").matches(c) }.orEmpty(),
                    by = plain(it.by, 80), at = it.at.take(10).takeIf { d -> Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(d) }.orEmpty(),
                    title = plain(it.title, 120)
                )
            }.take(10)
            return ModelCatch(ci.fileName, c, null, null, update = notice.copy(updates = items))
        }
        return if (c.kind == MODEL) {
            val ready = runCatching { json.decodeFromString(ModelReady.serializer(), raw) }.getOrNull() ?: return null
            if (ready.files.isEmpty() || ready.files.any { !safeModelName(it.name) || !ModelOrder.isSha256(it.sha256) || it.size <= 0 }) return null
            ModelCatch(ci.fileName, c, ready, null)
        } else {
            val listing = runCatching { json.decodeFromString(ModelListing.serializer(), raw) }.getOrNull() ?: return null
            ModelCatch(ci.fileName, c, null, listing.copy(files = listing.files.filter { it.path.length < 300 && it.path.endsWith(".gguf", true) }.take(80)))
        }
    }

    /** (2.62) Repositories whose newer files you asked not to be told about. */
    fun mutedModelRepos(): Set<String> = prefs.getStringSet(KEY_MUTED_REPOS, emptySet()).orEmpty()

    /** (2.62) No more notices of newer files from [repo]. */
    suspend fun muteModelRepo(repo: String) = withContext(io) {
        prefs.edit().putStringSet(KEY_MUTED_REPOS, (mutedModelRepos() + repo).toSet()).apply()
        refreshLocked()
    }

    /** The Lobster's "couldn't do this" note for a model order, shown with the fetches. */
    private fun modelProblem(ci: CaughtItem, modelOrders: Set<String>): ModelCatch? {
        val c = ci.item ?: return null
        if (c.kind != "message" || c.orderId == null || c.orderId !in modelOrders) return null
        return ModelCatch(ci.fileName, c, null, null, problem = c.text.filter { it == '\n' || !it.isISOControl() }.take(400))
    }

    /** The mailbox's copy of a model file the Lobster brought, to import, or null if it isn't there. */
    suspend fun modelFile(name: String): Uri? = withContext(io) {
        if (!safeModelName(name)) return@withContext null
        folder()?.findFile(MODELS)?.takeIf { it.isDirectory }?.findFile(name)?.takeIf { it.isFile }?.uri
    }

    /** Done with a model catch: it leaves the mailbox, and with [deleteFiles] its files too (once imported). */
    suspend fun doneWithModel(mc: ModelCatch, deleteFiles: Boolean) = withContext(io) {
        folder()?.let { root ->
            dir(root, CATCH).findFile(mc.fileName)?.delete()
            if (deleteFiles) mc.ready?.files?.forEach { f ->
                if (safeModelName(f.name)) root.findFile(MODELS)?.findFile(f.name)?.delete()
            }
        }
        mc.catch.orderId?.let { id ->
            prefs.edit().putStringSet(KEY_DONE, (prefs.getStringSet(KEY_DONE, emptySet()).orEmpty() + id).toSet()).apply()
        }
        refreshLocked()
    }

    private fun safeModelName(name: String) = ModelOrder.safeName(name)

    private fun orderViews(waiting: Set<String>, answered: Set<String>): List<OrderView> =
        sentOrders().map { s ->
            OrderView(
                s,
                when {
                    s.order.id in answered -> OrderState.DONE
                    s.fileName in waiting -> OrderState.WAITING
                    else -> OrderState.PICKED_UP
                }
            )
        }

    private fun sentOrders(): List<SentOrder> =
        prefs.getString(KEY_SENT, null)?.let { runCatching { json.decodeFromString(SENT_LIST, it) }.getOrNull() }.orEmpty()

    // --- files ---

    private fun folder(): DocumentFile? {
        val uri = prefs.getString(KEY_FOLDER, null)?.let(Uri::parse) ?: return null
        return runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull()?.takeIf { it.exists() && it.canWrite() }
    }

    private fun dir(root: DocumentFile, name: String): DocumentFile =
        root.findFile(name)?.takeIf { it.isDirectory } ?: root.createDirectory(name) ?: error("Can't write to the mailbox folder.")

    private fun read(file: DocumentFile, most: Long = MAX_FILE_BYTES): ByteArray? = try {
        // (2.95.6) The size the folder's provider gives is a first check only: it can be wrong or
        // unknown (0), so the reading itself stops at [most].
        if (file.length() > most) null
        else context.contentResolver.openInputStream(file.uri)?.use { it.readAtMost(most.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't read ${file.name}", e)
        null
    }

    /**
     * Written under a temporary name and renamed when complete, so no one reads half a file.
     * [replace]: takes the place of the file already called [name], which goes only once the new
     * one is written whole (2.95.9; before, it went first, and a full disk left neither).
     */
    private fun write(dir: DocumentFile, name: String, bytes: ByteArray, replace: Boolean = false) {
        // One left by a write that was cut short.
        if (replace) dir.findFile("$name.tmp")?.delete()
        val tmp = dir.createFile("application/octet-stream", "$name.tmp") ?: error("Can't write to the mailbox folder.")
        try {
            context.contentResolver.openOutputStream(tmp.uri, "w")?.use { it.write(bytes) } ?: error("Can't write to the mailbox folder.")
            if (replace) dir.findFile(name)?.delete()
            if (!tmp.renameTo(name)) error("Can't write to the mailbox folder.")
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            throw e
        }
    }

    companion object {
        private const val TAG = "LobsterMailbox"
        const val PREFS = "lobster"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_FOLDER = "folder"
        private const val KEY_SENT = "sent"
        private const val KEY_DONE = "done"
        private const val KEY_MUTED_REPOS = "muted_model_repos"
        private const val KEY_NOTIFIED = "notified"
        private const val KEY_KEPT = "kept_files"
        /** The catch kind of the Lobster's covers for SlothBooks. */
        const val COVERS = "covers"
        /** The catch kinds of an edition and of the note that its settings were taken. */
        const val EDITION = "edition"
        const val EDITION_PLAN = "edition-plan"
        /** (1.95) The answer to a section's "Try it". */
        const val EDITION_TRY = "edition-try"
        const val FEED_TEST = "feed-test"
        const val BREAKING = "breaking"
        /** (1.67) A model the Lobster brought, and a repository's list of them; and where they're left. */
        const val MODEL = "model"
        const val MODEL_LIST = "model-list"
        /** (2.62) A newer file for a model the Lobster brought; Lobster 1.40 or later. */
        const val MODEL_UPDATE = "model-update"
        const val MODELS = "models"
        private const val MAX_COVERS = 200
        private const val MAX_KEPT_IDS = 200
        const val ORDERS = "orders"
        const val CATCH = "catch"
        /** The catch kind the Lobster gives a page saved for later. */
        const val LATER = "later"
        const val STATUS = "status.lobster"
        /** (2.13) The ticker's prices, left by the Lobster and overwritten at each look. */
        const val QUOTES = "quotes.lobster"
        const val STOP = "STOP"
        /** (1.89) Devices in step: sync/out has this device's snapshot, sync/in the others'. */
        const val SYNC = "sync"
        const val SYNC_IN = "in"
        const val SYNC_OUT = "out"
        const val SYNC_EXT = ".sync"
        /** (1.96) The press's papers: "<device id>.press.sync". */
        const val PRESS_EXT = ".press.sync"
        /** (2.35) A device's handwriting for the others; carried by SlothLobster 1.34 or later. */
        const val INK_EXT = ".ink.sync"
        private const val MAX_SYNC_FILES = 12
        const val MAX_SYNC_BYTES = 16 * 1024 * 1024
        private const val MAX_ORDER_CHARS = 4_000
        private const val MAX_PLAN_ORDER_CHARS = 64_000

        private const val MAX_KEPT_ORDERS = 30
        private const val MAX_CATCH = 50
        private const val MAX_FILE_BYTES = 20L * 1024 * 1024
        private const val UNREADABLE_AFTER_MS = 10 * 60 * 1000L
        private val SENT_LIST = ListSerializer(SentOrder.serializer())
    }
}
