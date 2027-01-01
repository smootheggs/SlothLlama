package app.localmind.assistant.data.sync

import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.Sealed
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.util.AtomicFile
import app.localmind.assistant.BuildConfig
import app.localmind.assistant.data.lobster.KeyVault
import app.localmind.assistant.data.lobster.LobsterMailbox
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.edition.OneExpress
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.sync.PeerMemory
import app.localmind.assistant.domain.sync.SyncRec
import app.localmind.assistant.domain.sync.SyncRules
import app.localmind.assistant.domain.sync.SyncSet
import app.localmind.assistant.domain.sync.SyncSnapshot
import app.localmind.assistant.domain.sync.SyncState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/** A paired device as the Devices page shows it. */
data class PeerView(val id: String, val name: String, val app: String, val seen: Long)

/** What the Devices page shows. */
data class DevicesState(
    val paired: Boolean = false,
    val deviceId: String = "",
    val name: String = "",
    /** (1.90) What travels: "notes", "cards", "books", "later" (and later "express", "memory", "ink"). */
    val travels: Map<String, Boolean> = emptyMap(),
    val peers: List<PeerView> = emptyList(),
    val lastSync: Long = 0,
    val syncing: Boolean = false,
    val problem: String? = null
)

/**
 * (1.89) Keeps your devices in step: this device's snapshot is sealed here and left in the
 * Lobster's mailbox; the Lobster carries it to your Google Drive and brings back the others'.
 * The sealing key comes from a pairing secret that moves only screen to camera (or typed), is
 * kept wrapped by the Keystore ([KeyVault]), and never goes to the Lobster: the Lobster and
 * Google only ever hold sealed files. Merging is [SyncRules]'s; what comes in is checked and
 * cleaned like anything else from outside (`NoteRules.clean`), and is data, never instructions.
 */
@OptIn(FlowPreview::class)
@Singleton
class DeviceSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mailbox: LobsterMailbox,
    private val notes: NotesStore,
    private val dao: app.localmind.assistant.data.local.LocalMindDao,
    private val shelf: app.localmind.assistant.data.books.BookShelf,
    private val later: app.localmind.assistant.data.later.ReadingList,
    private val editions: app.localmind.assistant.data.edition.EditionStore,
    // (2.35) Handwritten notes' pages travel in a file of their own, like the press's papers.
    private val ink: app.localmind.assistant.data.ink.InkStore,
    // (2.41) Synced memories that wait for a look.
    private val memoryInbox: app.localmind.assistant.data.memory.MemoryInbox
) {
    // Not in SlothLlama's backups: pair again after a restore.
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val vault = KeyVault(prefs, alias = KEY_ALIAS)
    private val stateFile = AtomicFile(File(File(context.filesDir, "sync").apply { mkdirs() }, "state.json"))
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(DevicesState())
    val state: StateFlow<DevicesState> = _state.asStateFlow()

    init {
        refreshView(readState())
        // A change to the notes is passed on a little after you stop changing them.
        scope.launch {
            kotlinx.coroutines.flow.merge(
                notes.notes.drop(1), shelf.books.drop(1), later.items.drop(1), dao.observeVocabularyQueue().drop(1),
                // (1.96) The Express: its settings, and a new paper (the press sends it on) or a story read.
                editions.setup.drop(1), editions.entries.drop(1),
                // (2.35) Handwriting and memory.
                ink.changed.drop(1), dao.observeMemories().drop(1)
            ).debounce(AFTER_CHANGE_MS).collect { syncSoon() }
        }
    }

    // --- pairing ---

    private val deviceId: String
        get() = prefs.getString(KEY_DEVICE, null)?.takeIf(SyncRules::isDeviceId)
            ?: SyncRules.newDeviceId().also { prefs.edit().putString(KEY_DEVICE, it).apply() }

    /** The device's name as you set it in Android, else its model. */
    private fun deviceName(): String =
        runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            ?.trim()?.take(40)?.ifBlank { null } ?: Build.MODEL.take(40)

    @Volatile private var cached: ByteArray? = null

    private fun secret(): ByteArray? = cached ?: vault.load()?.takeIf { it.size == SyncRules.SECRET_BYTES }?.also { cached = it }

    /** The code another device types or scans to join, while paired. */
    fun code(): String? = secret()?.let(SyncRules::code)

    /** Starts devices in step on this device, with a new secret to share. */
    fun startNew() {
        cached = null
        vault.save(SyncRules.newSecret(SecureRandom()))
        resetMemory()
        syncSoon()
    }

    /** Joins your other devices with their code (typed or scanned). False if it isn't a code. */
    fun join(code: String): Boolean {
        val secret = SyncRules.secretOf(code) ?: return false
        cached = null
        vault.save(secret)
        resetMemory()
        syncSoon()
        return true
    }

    /** Stops keeping this device in step and forgets the key. Its notes stay as they are. */
    fun leave() {
        cached = null
        vault.clear()
        resetMemory()
    }

    /** (1.90) Whether [kind] ("notes", "cards", "books", "later") travels. */
    fun setKind(kind: String, on: Boolean) {
        if (kind !in KINDS) return
        prefs.edit().putBoolean(kind, on).apply()
        refreshView(readState())
        if (on) syncSoon()
    }

    private fun resetMemory() {
        stateFile.delete()
        prefs.edit().remove(KEY_LAST).remove(KEY_PUBLISHED).remove(KEY_PRESS).remove(KEY_PRESS_SEEN)
            .remove(KEY_INK).remove(KEY_INK_SEEN).apply()
        refreshView(SyncState())
    }

    // --- syncing ---

    /** Syncs in the background (on opening the app, after a change); quietly does nothing unpaired. */
    fun syncSoon() {
        if (secret() == null || !mailbox.isReady) return
        scope.launch { runCatching { syncNow() } }
    }

    /** Reads what the Lobster brought, merges it, and leaves this device's snapshot for it. */
    /** [force]: publish this device's snapshot even if nothing changed (Sync now). */
    suspend fun syncNow(force: Boolean = false): Unit = lock.withLock {
        val secret = secret() ?: return
        if (!mailbox.isReady) {
            _state.value = _state.value.copy(problem = "Set up the Lobster first: it carries the sealed files.")
            return
        }
        _state.value = _state.value.copy(syncing = true, problem = null)
        try {
            val unsaved = withContext(Dispatchers.IO) { syncLocked(keyFrom(secret), force) }
            prefs.edit().putLong(KEY_LAST, System.currentTimeMillis()).apply()
            refreshView(readState())
            // (2.95.9) Said, not hidden: they're read again at the next sync.
            if (unsaved.isNotEmpty()) {
                _state.value = _state.value.copy(problem = "Some changes from your other devices couldn't be saved here (${unsaved.sorted().joinToString()}). They'll be tried again at the next sync.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _state.value = _state.value.copy(problem = "Couldn't sync: ${e.message?.take(80) ?: e.javaClass.simpleName}")
        } finally {
            _state.value = _state.value.copy(syncing = false)
        }
    }

    /** (1.90) Notes, the one kind that keeps a copy when both sides changed. */
    private inner class NotesKind : SyncKind {
        override val name = NOTES
        override val keepCopies = true
        /** Each note's updatedAt when its records were taken, so an edit made meanwhile is kept. */
        private var seen: Map<String, Long?> = emptyMap()

        override suspend fun records(): List<SyncRec> {
            notes.ensureSaved()
            val now = notes.notes.value
            seen = now.associate { it.id to it.updatedAt }
            return now.map(::recOf)
        }

        override suspend fun apply(upserts: List<SyncRec>, removals: Set<String>) {
            notes.applySync(upserts.mapNotNull(::noteOf), removals, seen)
        }

        override fun copy(id: String, loser: SyncRec): SyncRec? = noteOf(loser)?.copy(id = id)?.let(::recOf)

        /** (3.0.4) Two devices' notes for the same day become one. */
        override fun together(winner: SyncRec, loser: SyncRec): SyncRec? {
            val a = noteOf(winner) ?: return null
            val one = DayNotes.together(a, noteOf(loser) ?: return null) ?: return null
            return if (one == a) winner else recOf(NoteRules.clean(one))
        }
    }

    private val kinds: List<SyncKind> by lazy {
        listOf(NotesKind(), CardsKind(dao), BooksKind(shelf), LaterKind(later), ExpressKind(editions),
            MemoryKind(dao, memoryInbox) { n ->
                app.localmind.assistant.ui.common.AppMessages.show(
                    if (n == 1) "A memory from another device waits for a look: Settings → Memory." else "$n memories from another device wait for a look: Settings → Memory.",
                    long = true
                )
            })
    }

    private fun isOn(kind: String) = prefs.getBoolean(kind, true)

    /** Returns the kinds whose changes couldn't be saved here (none, when all is well). */
    private suspend fun syncLocked(key: ByteArray, force: Boolean): Set<String> {
        val self = deviceId
        val now = System.currentTimeMillis()
        var memory = readState()
        val before = memory
        val on = kinds.filter { isOn(it.name) }

        // Each kind as it is here now, and its deletions since this device last published.
        val start = on.associate { it.name to it.records() }
        val items = start.toMutableMap()
        val tombs = on.associate { k ->
            k.name to SyncRules.localTombs(memory.published[k.name].orEmpty(), start.getValue(k.name).map { it.id }.toSet(), memory.tombs[k.name].orEmpty(), now)
        }.toMutableMap()

        // (1.96) The press's papers first, so read marks that come with the snapshots find their papers.
        if (isOn(EXPRESS)) runCatching { pressIn(key, self, memory) }

        // Newest first within each device, so an older copy of the same snapshot is refused.
        val inbox = mailbox.syncInbox().mapNotNull { (name, sealed) ->
            val peer = name.removeSuffix(LobsterMailbox.SYNC_EXT)
            if (!SyncRules.isDeviceId(peer) || peer == self) return@mapNotNull null
            val plain = open(key, peer, sealed) ?: return@mapNotNull null
            runCatching { json.decodeFromString(SyncSnapshot.serializer(), plain.toString(Charsets.UTF_8)) }.getOrNull()
                ?.takeIf { it.device == peer }
        }.sortedByDescending { it.seq }
        for (snap in inbox) {
            val peer = snap.device
            val known = memory.peers[peer]
            if (!SyncRules.accept(snap, self, known)) continue
            var mem = (known ?: PeerMemory()).copy(seq = snap.seq, seen = snap.at, name = snap.name.take(40), app = snap.app.take(20))
            for (k in on) {
                val theirs = snap.kinds[k.name] ?: continue
                val m = SyncRules.mergeKind(items.getValue(k.name), tombs.getValue(k.name), theirs, known?.remote?.get(k.name), known?.result?.get(k.name), k.keepCopies, now, k::together)
                val merged = m.items + m.copies.mapNotNull { (id, loser) -> k.copy(id, loser) }
                items[k.name] = merged
                tombs[k.name] = m.tombs
                mem = mem.copy(
                    remote = mem.remote + (k.name to m.remoteHashes),
                    result = mem.result + (k.name to merged.associate { it.id to SyncRules.hash(it.body) })
                )
            }
            memory = memory.copy(peers = memory.peers + (peer to mem))
        }

        // What changed here, kind by kind: put in place, added, or deleted.
        val failed = HashSet<String>()
        for (k in on) {
            val had = start.getValue(k.name).associateBy { it.id }
            val after = items.getValue(k.name).associateBy { it.id }
            val upserts = after.values.filter { had[it.id]?.body != it.body }
            val removals = had.keys - after.keys
            if (upserts.isEmpty() && removals.isEmpty()) continue
            try {
                k.apply(upserts, removals)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't save synced ${k.name}", e)
                failed += k.name
            }
        }
        // (2.95.9) What couldn't be saved isn't remembered as taken: this device would have kept its
        // old copy for good, since the other's change would no longer have looked like one.
        memory = SyncRules.hold(before, memory, failed)
        // (2.35) Handwriting, once the notes are in, so a note just arrived finds its pages.
        if (isOn(INK) && isOn(NOTES)) runCatching { inkIn(key, self) }

        // Publish this device's snapshot: each kind as it now is here.
        val published = HashMap<String, SyncSet>()
        var allPublished = memory.published
        var allTombs = memory.tombs
        for (k in on) {
            val recs = k.records()
            val ids = recs.map { it.id }.toSet()
            val t = SyncRules.localTombs(memory.published[k.name].orEmpty(), ids, tombs.getValue(k.name), now)
            published[k.name] = SyncSet(recs, t)
            allPublished = allPublished + (k.name to ids)
            allTombs = allTombs + (k.name to t)
        }
        // (1.96) This device prints the paper: its newest papers go to the others in a file of their own.
        if (isOn(EXPRESS)) runCatching { pressOut(key, self, force) }
        if (isOn(INK) && isOn(NOTES)) runCatching { inkOut(key, self, force) }

        // Nothing new since the last snapshot: leave it, so the Lobster has nothing to send again.
        val content = SyncRules.hash(json.encodeToString(SyncSnapshot.serializer(), SyncSnapshot(device = self, name = deviceName(), seq = 0, at = 0, kinds = published)))
        if (!force && content == prefs.getString(KEY_PUBLISHED, null)) {
            writeState(memory.copy(published = allPublished, tombs = allTombs))
            return failed
        }
        val seq = maxOf(memory.seq + 1, now)
        val snap = SyncSnapshot(device = self, name = deviceName(), app = BuildConfig.VERSION_NAME, seq = seq, at = now, kinds = published)
        val bytes = seal(key, self, json.encodeToString(SyncSnapshot.serializer(), snap).toByteArray(Charsets.UTF_8))
        mailbox.putSync(self + LobsterMailbox.SYNC_EXT, bytes)
        writeState(memory.copy(seq = seq, published = allPublished, tombs = allTombs))
        prefs.edit().putString(KEY_PUBLISHED, content).apply()
        return failed
    }

    // --- one Express on every device (1.96) ---

    /**
     * When this device prints the paper: its own Lobster's newest papers, sealed, left in the
     * mailbox for the Lobster to carry. Written again only when the papers change.
     */
    private suspend fun pressOut(key: ByteArray, self: String, force: Boolean) {
        val setup = editions.setup.value
        if (!OneExpress.pressing(setup, self)) return
        val ids = editions.ownPaperIds(OneExpress.MAX_PAPERS)
        if (ids.isEmpty()) return
        val stamp = ids.joinToString(",")
        if (!force && stamp == prefs.getString(KEY_PRESS, null)) return
        val file = OneExpress.pressFile(self, editions.ownPapersBlocking(OneExpress.MAX_PAPERS))
        val bytes = seal(key, pressAad(self), OneExpress.encodePress(file).toByteArray(Charsets.UTF_8))
        if (bytes.size > LobsterMailbox.MAX_SYNC_BYTES) return
        mailbox.putSync(self + LobsterMailbox.PRESS_EXT, bytes)
        prefs.edit().putString(KEY_PRESS, stamp).apply()
    }

    /**
     * Papers another of your devices printed: each opened with the pairing key (a file that doesn't
     * open, or isn't that device's, is left), checked like a paper from the Lobster, and kept if it
     * isn't here yet, marked with who printed it. A file already taken isn't read again.
     */
    private suspend fun pressIn(key: ByteArray, self: String, memory: SyncState) {
        val seen = runCatching { json.decodeFromString(SEEN, prefs.getString(KEY_PRESS_SEEN, "{}")!!) }.getOrDefault(emptyMap())
        val files = mailbox.pressInbox(seen)
        if (files.isEmpty()) return
        val next = seen.toMutableMap()
        for ((name, version, sealed) in files) {
            next[name] = version
            val peer = name.removeSuffix(LobsterMailbox.PRESS_EXT)
            if (!SyncRules.isDeviceId(peer) || peer == self) continue
            val plain = open(key, pressAad(peer), sealed) ?: continue
            val file = OneExpress.parsePress(plain.toString(Charsets.UTF_8), peer) ?: continue
            val from = memory.peers[peer]?.name?.ifBlank { null } ?: "another device"
            for (paper in file.papers) editions.keepBlocking(paper.text, from = from)
        }
        prefs.edit().putString(KEY_PRESS_SEEN, json.encodeToString(SEEN, next.entries.toList().takeLast(40).associate { it.key to it.value })).apply()
    }

    // --- handwriting on every device (2.35) ---

    /** The pages your notes here point to. */
    private fun inkIds(): Set<String> = notes.notes.value.mapNotNull { n -> n.ink.takeIf { it.isNotEmpty() } }.toSet()

    /**
     * This device's handwritten pages, sealed, for the Lobster to carry: every page a note here
     * points to, newest first, as many as fit. Written again only when one of them changed.
     * (2.95.12) With none left, one last file with nothing in it: the pages of the last handwritten
     * note you deleted stayed in the mailbox (sealed) until you wrote another.
     */
    private suspend fun inkOut(key: ByteArray, self: String, force: Boolean) {
        val ids = inkIds()
        val stamp = SyncRules.hash(ink.syncStamp(ids))
        if (ids.isEmpty() && prefs.getString(KEY_INK, null).let { it == null || it == stamp }) return
        if (!force && stamp == prefs.getString(KEY_INK, null)) return
        val bytes = seal(key, inkAad(self), ink.syncText(ids, INK_BUDGET).toByteArray(Charsets.UTF_8))
        if (bytes.size > LobsterMailbox.MAX_SYNC_BYTES) return
        mailbox.putSync(self + LobsterMailbox.INK_EXT, bytes)
        prefs.edit().putString(KEY_INK, stamp).apply()
    }

    /**
     * Pages another of your devices wrote: each file opened with the pairing key (and bound to the
     * device it's named for), each page read back in full and kept only if a note here points to
     * it and it's newer than the copy here. Nothing is deleted from a file; a page goes when its
     * note does. A file already taken isn't read again until it changes, or until notes here point
     * to other pages (a note can arrive after its pages did).
     */
    private suspend fun inkIn(key: ByteArray, self: String) {
        val wanted = inkIds()
        val mark = "|" + SyncRules.hash(wanted.sorted().joinToString(","))
        val seen = runCatching { json.decodeFromString(SEEN, prefs.getString(KEY_INK_SEEN, "{}")!!) }.getOrDefault(emptyMap())
        val files = mailbox.inkInbox(seen.filterValues { it.endsWith(mark) }.mapValues { it.value.removeSuffix(mark) })
        if (files.isEmpty()) return
        val next = seen.toMutableMap()
        for ((name, version, sealed) in files) {
            next[name] = version + mark
            val peer = name.removeSuffix(LobsterMailbox.INK_EXT)
            if (!SyncRules.isDeviceId(peer) || peer == self) continue
            val plain = open(key, inkAad(peer), sealed) ?: continue
            ink.mergeSync(plain.toString(Charsets.UTF_8), wanted)
        }
        prefs.edit().putString(KEY_INK_SEEN, json.encodeToString(SEEN, next.entries.toList().takeLast(40).associate { it.key to it.value })).apply()
    }

    private fun recOf(n: Note) = SyncRec(n.id, n.updatedAt, json.encodeToString(Note.serializer(), n))

    private fun noteOf(r: SyncRec): Note? = runCatching { json.decodeFromString(Note.serializer(), r.body) }.getOrNull()
        ?.takeIf { it.id == r.id }

    // --- sealing: AES-256-GCM, the key from the pairing secret (HKDF-SHA256) ---

    private fun keyFrom(secret: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(SALT, "HmacSHA256"))
        val prk = mac.doFinal(secret)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        return mac.doFinal(INFO + byteArrayOf(1))
    }

    /**
     * "SLS1", a 12-byte nonce, the ciphertext and tag; the device id is bound in (and, 1.96, what the
     * file is: a snapshot or the press's papers), so files can't be swapped for one another.
     */
    private fun seal(key: ByteArray, device: String, plain: ByteArray): ByteArray = seal(key, aad(device), plain)

    private fun seal(key: ByteArray, aad: ByteArray, plain: ByteArray): ByteArray {
        val nonce = ByteArray(NONCE).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(aad)
        return MAGIC + nonce + cipher.doFinal(plain)
    }

    private fun open(key: ByteArray, device: String, sealed: ByteArray): ByteArray? = open(key, aad(device), sealed)

    private fun open(key: ByteArray, aad: ByteArray, sealed: ByteArray): ByteArray? {
        if (sealed.size < MAGIC.size + NONCE + 16 || !sealed.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, sealed, MAGIC.size, NONCE))
            cipher.updateAAD(aad)
            cipher.doFinal(sealed, MAGIC.size + NONCE, sealed.size - MAGIC.size - NONCE)
        }.getOrNull()
    }

    private fun aad(device: String) = "slothllama-sync-v1:$device".toByteArray()

    private fun pressAad(device: String) = "slothllama-press-v1:$device".toByteArray()

    private fun inkAad(device: String) = "slothllama-ink-v1:$device".toByteArray()

    // --- memory ---

    private fun readState(): SyncState = runCatching {
        json.decodeFromString(SyncState.serializer(), Sealed.open(stateFile.readFully()).toString(Charsets.UTF_8))
    }.getOrDefault(SyncState())

    private fun writeState(s: SyncState) =
        Durable.writeText(stateFile.baseFile, json.encodeToString(SyncState.serializer(), s), "what's in step")

    private fun refreshView(memory: SyncState) {
        _state.value = _state.value.copy(
            paired = secret() != null,
            deviceId = deviceId,
            name = deviceName(),
            travels = KINDS.associateWith { prefs.getBoolean(it, true) },
            peers = memory.peers.map { (id, p) -> PeerView(id, p.name.ifBlank { "Another device" }, p.app, p.seen) }
                .sortedByDescending { it.seen },
            lastSync = prefs.getLong(KEY_LAST, 0)
        )
    }

    private companion object {
        const val TAG = "DeviceSync"
        const val PREFS = "sync"
        const val KEY_ALIAS = "slothllama-sync"
        const val KEY_DEVICE = "device"
        val KINDS = listOf("notes", "cards", "books", "later", "express", "memory", "ink")
        /** (2.35) Handwritten notes' pages (with notes on); and the stamp of what was last sent, and files taken. */
        const val INK = "ink"
        const val KEY_INK = "ink_sent"
        const val KEY_INK_SEEN = "ink_seen"
        /** Base64 characters of pages in one file (the sealed file stays under the 16 MB a file may be). */
        const val INK_BUDGET = 11 * 1024 * 1024
        const val EXPRESS = "express"
        const val KEY_PRESS = "press"
        const val KEY_PRESS_SEEN = "press_seen"
        val SEEN = MapSerializer(String.serializer(), String.serializer())
        const val KEY_PUBLISHED = "published"
        const val KEY_LAST = "last"
        const val NOTES = "notes"
        const val AFTER_CHANGE_MS = 15_000L
        val MAGIC = "SLS1".toByteArray()
        const val NONCE = 12
        const val TAG_BITS = 128
        val SALT = "slothllama-sync-salt-v1".toByteArray()
        val INFO = "slothllama-sync-key-v1".toByteArray()
    }
}
