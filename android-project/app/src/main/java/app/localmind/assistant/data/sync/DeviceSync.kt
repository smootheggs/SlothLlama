package app.localmind.assistant.data.sync

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.AtomicFile
import app.localmind.assistant.BuildConfig
import app.localmind.assistant.data.lobster.KeyVault
import app.localmind.assistant.data.lobster.LobsterMailbox
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.notes.Note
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
    val notes: Boolean = true,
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
    private val notes: NotesStore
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
            notes.notes.drop(1).debounce(AFTER_CHANGE_MS).collect { syncSoon() }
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
        prefs.edit().remove(KeyVault.KEY_WRAPPED).commit()
        resetMemory()
    }

    fun setNotes(on: Boolean) {
        prefs.edit().putBoolean(KEY_NOTES, on).apply()
        refreshView(readState())
        if (on) syncSoon()
    }

    private fun resetMemory() {
        stateFile.delete()
        prefs.edit().remove(KEY_LAST).apply()
        refreshView(SyncState())
    }

    // --- syncing ---

    /** Syncs in the background (on opening the app, after a change); quietly does nothing unpaired. */
    fun syncSoon() {
        if (secret() == null || !mailbox.isReady) return
        scope.launch { runCatching { syncNow() } }
    }

    /** Reads what the Lobster brought, merges it, and leaves this device's snapshot for it. */
    suspend fun syncNow(): Unit = lock.withLock {
        val secret = secret() ?: return
        if (!mailbox.isReady) {
            _state.value = _state.value.copy(problem = "Set up the Lobster first: it carries the sealed files.")
            return
        }
        _state.value = _state.value.copy(syncing = true, problem = null)
        try {
            withContext(Dispatchers.IO) { syncLocked(keyFrom(secret)) }
            prefs.edit().putLong(KEY_LAST, System.currentTimeMillis()).apply()
            refreshView(readState())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _state.value = _state.value.copy(problem = "Couldn't sync: ${e.message?.take(80) ?: e.javaClass.simpleName}")
        } finally {
            _state.value = _state.value.copy(syncing = false)
        }
    }

    private suspend fun syncLocked(key: ByteArray) {
        val self = deviceId
        val now = System.currentTimeMillis()
        var memory = readState()
        val notesOn = prefs.getBoolean(KEY_NOTES, true)

        // This device's notes as they are now, and its deletions since it last published.
        val startNotes = notes.notes.value
        val seen: Map<String, Long?> = startNotes.associate { it.id to it.updatedAt }
        var items = startNotes.map(::recOf)
        var tombs = SyncRules.localTombs(memory.published[NOTES].orEmpty(), items.map { it.id }.toSet(), memory.tombs[NOTES].orEmpty(), now)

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
            val theirNotes = snap.kinds[NOTES]
            if (notesOn && theirNotes != null) {
                val m = SyncRules.mergeKind(items, tombs, theirNotes, known?.remote?.get(NOTES), known?.result?.get(NOTES), keepCopies = true)
                items = m.items + m.copies.mapNotNull { (id, loser) -> copyOf(id, loser) }
                tombs = m.tombs
                mem = mem.copy(
                    remote = mem.remote + (NOTES to m.remoteHashes),
                    result = mem.result + (NOTES to items.associate { it.id to SyncRules.hash(it.body) })
                )
            }
            memory = memory.copy(peers = memory.peers + (peer to mem))
        }

        // What changed here: put in place, added, or deleted.
        val before = startNotes.associateBy { it.id }
        val after = items.mapNotNull { r -> noteOf(r)?.let { r.id to it } }.toMap()
        val upserts = after.values.filter { n -> before[n.id] != n }
        val removals = before.keys - after.keys
        if (upserts.isNotEmpty() || removals.isNotEmpty()) notes.applySync(upserts, removals, seen)

        // Publish this device's snapshot (the notes as they now are here).
        val published = notes.notes.value.map(::recOf)
        tombs = SyncRules.localTombs(memory.published[NOTES].orEmpty(), published.map { it.id }.toSet(), tombs, now)
        val seq = maxOf(memory.seq + 1, now)
        val kinds = if (notesOn) mapOf(NOTES to SyncSet(published, tombs)) else emptyMap()
        val snap = SyncSnapshot(device = self, name = deviceName(), app = BuildConfig.VERSION_NAME, seq = seq, at = now, kinds = kinds)
        val bytes = seal(key, self, json.encodeToString(SyncSnapshot.serializer(), snap).toByteArray(Charsets.UTF_8))
        mailbox.putSync(self + LobsterMailbox.SYNC_EXT, bytes)
        memory = memory.copy(
            seq = seq,
            published = memory.published + (NOTES to published.map { it.id }.toSet()),
            tombs = memory.tombs + (NOTES to tombs)
        )
        writeState(memory)
    }

    private fun recOf(n: Note) = SyncRec(n.id, n.updatedAt, json.encodeToString(Note.serializer(), n))

    private fun noteOf(r: SyncRec): Note? = runCatching { json.decodeFromString(Note.serializer(), r.body) }.getOrNull()
        ?.takeIf { it.id == r.id }

    /** The losing version of a note changed on two devices, kept under [id]. */
    private fun copyOf(id: String, loser: SyncRec): SyncRec? = noteOf(loser)?.copy(id = id)?.let(::recOf)

    // --- sealing: AES-256-GCM, the key from the pairing secret (HKDF-SHA256) ---

    private fun keyFrom(secret: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(SALT, "HmacSHA256"))
        val prk = mac.doFinal(secret)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        return mac.doFinal(INFO + byteArrayOf(1))
    }

    /** "SLS1", a 12-byte nonce, the ciphertext and tag; the device id is bound in, so files can't be swapped. */
    private fun seal(key: ByteArray, device: String, plain: ByteArray): ByteArray {
        val nonce = ByteArray(NONCE).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(aad(device))
        return MAGIC + nonce + cipher.doFinal(plain)
    }

    private fun open(key: ByteArray, device: String, sealed: ByteArray): ByteArray? {
        if (sealed.size < MAGIC.size + NONCE + 16 || !sealed.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, sealed, MAGIC.size, NONCE))
            cipher.updateAAD(aad(device))
            cipher.doFinal(sealed, MAGIC.size + NONCE, sealed.size - MAGIC.size - NONCE)
        }.getOrNull()
    }

    private fun aad(device: String) = "slothllama-sync-v1:$device".toByteArray()

    // --- memory ---

    private fun readState(): SyncState = runCatching {
        json.decodeFromString(SyncState.serializer(), stateFile.readFully().toString(Charsets.UTF_8))
    }.getOrDefault(SyncState())

    private fun writeState(s: SyncState) {
        val out = stateFile.startWrite()
        try {
            out.write(json.encodeToString(SyncState.serializer(), s).toByteArray(Charsets.UTF_8))
            stateFile.finishWrite(out)
        } catch (e: Throwable) {
            stateFile.failWrite(out)
            throw e
        }
    }

    private fun refreshView(memory: SyncState) {
        _state.value = _state.value.copy(
            paired = secret() != null,
            deviceId = deviceId,
            name = deviceName(),
            notes = prefs.getBoolean(KEY_NOTES, true),
            peers = memory.peers.map { (id, p) -> PeerView(id, p.name.ifBlank { "Another device" }, p.app, p.seen) }
                .sortedByDescending { it.seen },
            lastSync = prefs.getLong(KEY_LAST, 0)
        )
    }

    private companion object {
        const val PREFS = "sync"
        const val KEY_ALIAS = "slothllama-sync"
        const val KEY_DEVICE = "device"
        const val KEY_NOTES = "notes"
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
