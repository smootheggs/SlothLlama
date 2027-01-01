package app.localmind.assistant.data.ink

import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.LockBox
import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.Sealed
import android.content.Context
import android.util.AtomicFile
import android.util.Log
import app.localmind.assistant.domain.ink.InkCodec
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.PaperInk
import app.localmind.assistant.domain.ink.Paper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.21) Handwritten pages: one file per note in files/ink (`<id>.ink`, [InkCodec]), written
 * whole and atomically on a background thread, so a crash mid-write leaves the last good copy.
 * The doc last saved is kept in memory too, so a page reads back at once. In backups since 2.21;
 * not carried by Devices in step (a note written by hand shows its pages only where they were
 * written, until a backup is restored there).
 */
@Singleton
class InkStore @Inject constructor(@ApplicationContext context: Context) {
    private val dir = File(context.filesDir, "ink").apply { mkdirs() }
    private val docs = ConcurrentHashMap<String, InkDoc>()
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "ink-writer").apply { isDaemon = true } }
    /** (2.95.9) Docs whose last write failed: in memory only, for now. */
    private val unsaved: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val json = Json { ignoreUnknownKeys = true }
    /**
     * (2.72) Notes whose file is here but couldn't be read (made by a newer SlothLlama, or
     * damaged): never written over, so updating the app (or restoring a backup) can still open them.
     */
    private val unreadable = ConcurrentHashMap.newKeySet<String>()

    init {
        // (2.99) As it locks, what was opened of locked notes leaves the memory (one not saved yet stays until it is).
        Locks.onClose { docs.keys.filter { id -> id !in unsaved && file(id)?.let(Locks::holds) == true }.forEach(docs::remove) }
    }

    /** The path of a note's pages under files/, as [Locks] names it. */
    fun pathOf(id: String): String? = file(id)?.let { "ink/${it.name}" }

    /** Bumped after every save, so thumbnails know to draw again. */
    private val _changed = MutableStateFlow(0L)
    val changed: StateFlow<Long> = _changed.asStateFlow()

    private fun file(id: String): File? = InkRules.validId(id)?.let { File(dir, "$it.ink") }

    /** A new, blank doc (not saved until something is drawn, or [save] is called). */
    fun blank(id: String = UUID.randomUUID().toString(), paper: Paper = Paper.WHITE, template: String = InkRules.BLANK): InkDoc {
        val now = System.currentTimeMillis()
        return InkDoc(id, listOf(InkRules.newPage(newPageId(), template)), paper, createdAt = now, updatedAt = now)
    }

    fun newPageId(): String = UUID.randomUUID().toString().take(12)

    fun exists(id: String): Boolean = docs.containsKey(id) || file(id)?.exists() == true

    /** The doc, or null if there's no file for it here (or it's damaged). */
    suspend fun load(id: String): InkDoc? = withContext(Dispatchers.IO) { loadNow(id) }

    private fun loadNow(id: String): InkDoc? {
        docs[id]?.let { return it }
        val f = file(id) ?: return null
        if (!f.exists() || f.length() > InkCodec.MAX_BYTES + LockBox.OVERHEAD) return null
        val kept = runCatching { AtomicFile(f).readFully() }.getOrNull()
        // (2.99) Locked isn't damaged: it opens with the lock.
        if (!Locks.isOpen && kept != null && LockBox.isLocked(kept)) return null
        // (2.97) A sealed file that won't open is kept as a damaged one is.
        val doc = kept?.let { runCatching { Sealed.open(it) }.getOrNull() }?.let(InkCodec::decode)?.takeIf { it.id == id }
        if (doc == null) {
            if (kept != null) unreadable += id
            Log.w(TAG, "A handwritten note's file couldn't be read")
            return null
        }
        unreadable -= id
        docs[id] = doc
        return doc
    }

    /**
     * (2.72) Why the note [id] can't open here: [Unreadable.NEWER] when its file is from a newer
     * SlothLlama, [Unreadable.DAMAGED] when it's broken, or null when it opened (or isn't here).
     */
    suspend fun unreadable(id: String): Unreadable? = withContext(Dispatchers.IO) {
        if (id !in unreadable) return@withContext null
        val f = file(id) ?: return@withContext null
        if (isNewer(id)) Unreadable.NEWER else Unreadable.DAMAGED
    }

    enum class Unreadable { NEWER, DAMAGED }

    /** Keeps [doc]: in memory now, on disk a moment later. */
    fun save(doc: InkDoc) = save(doc, replaceDamaged = false)

    /** [replaceDamaged]: a whole copy (from a backup) may take the place of a broken file, never of a newer one. */
    private fun save(doc: InkDoc, replaceDamaged: Boolean) {
        val f = file(doc.id) ?: return
        if (doc.id in unreadable && !docs.containsKey(doc.id) && (!replaceDamaged || isNewer(doc.id))) {
            Log.w(TAG, "Kept a handwritten note's file this version can't read, instead of writing over it")
            return
        }
        unreadable -= doc.id
        docs[doc.id] = doc
        _changed.value = _changed.value + 1
        writer.execute { write(f, doc) }
    }

    private fun write(f: File, doc: InkDoc) {
        unsaved += doc.id
        try {
            Durable.write(f, InkCodec.encode(doc), "a handwritten note")
            unsaved -= doc.id
            // (2.99) The last save of a locked note as it closed: on the disk now, so out of the memory.
            if (!Locks.isOpen && Locks.holds(f)) docs.remove(doc.id, doc)
        } catch (e: Exception) {
            Log.w(TAG, "A handwritten note couldn't be written", e)
        }
    }

    /** True when the doc has no strokes, or isn't here at all. */
    suspend fun isBlank(id: String): Boolean = load(id)?.isBlank ?: true

    fun delete(id: String) {
        val f = file(id) ?: return
        docs.remove(id)
        unreadable -= id
        _changed.value = _changed.value + 1
        writer.execute { AtomicFile(f).delete() }
    }

    /** The bubble's draft kept under a new id, ready to be a note's; the draft is cleared. */
    suspend fun keepDraft(): InkDoc? = withContext(Dispatchers.IO) {
        val draft = loadNow(InkRules.DRAFT_ID)?.takeIf { !it.isBlank } ?: return@withContext null
        val kept = draft.copy(id = UUID.randomUUID().toString(), updatedAt = System.currentTimeMillis())
        save(kept)
        delete(InkRules.DRAFT_ID)
        kept
    }

    /**
     * Removes files no note names (left by a note deleted while the app was closing), once they're
     * a day old. The draft always stays, and (2.94) so does writing on a PDF, which no note names.
     */
    suspend fun sweep(named: Set<String>) = withContext(Dispatchers.IO) {
        val dayAgo = System.currentTimeMillis() - DAY_MS
        dir.listFiles()?.forEach { f ->
            val id = f.name.removeSuffix(".ink")
            if (!f.name.endsWith(".ink") || id == InkRules.DRAFT_ID || PaperInk.isPaperId(id) || id in named || docs.containsKey(id)) return@forEach
            // (2.99) A locked note isn't among the names; its pages are its own.
            if (Locks.holds(f)) return@forEach
            if (f.lastModified() < dayAgo) f.delete()
        }
    }

    @Serializable
    private data class Saved(val id: String, val data: String)

    /** (2.72) True when [id]'s file says it's a version newer than this app reads. */
    private fun isNewer(id: String): Boolean {
        val f = file(id)?.takeIf { it.isFile } ?: return false
        val head = runCatching { Sealed.readBytes(f).let { it.copyOf(minOf(8, it.size)) } }.getOrNull() ?: return false
        return (InkCodec.versionOf(head) ?: 0) > InkCodec.VERSION
    }

    /** (2.72) A file from a newer SlothLlama, as it is, so a backup carries it to where it can open. */
    private fun newerFile(id: String): ByteArray? {
        val f = file(id)?.takeIf { it.isFile && it.length() <= InkCodec.MAX_BYTES + LockBox.OVERHEAD } ?: return null
        val bytes = runCatching { Sealed.open(AtomicFile(f).readFully()) }.getOrNull() ?: return null
        return bytes.takeIf { (InkCodec.versionOf(it) ?: 0) > InkCodec.VERSION }
    }

    /** Every doc for a backup: its file's bytes in Base64. */
    suspend fun backupText(): String = withContext(Dispatchers.IO) {
        val ids = (dir.listFiles()?.mapNotNull { f -> f.name.takeIf { it.endsWith(".ink") }?.removeSuffix(".ink") }.orEmpty() + docs.keys).distinct()
            // (2.99) Locked pages go in a backup with their note, or not at all.
            .filterNot { id -> file(id)?.let(Locks::holds) == true }
        val saved = ids.mapNotNull { id ->
            loadNow(id)?.let { Saved(id, Base64.getEncoder().encodeToString(InkCodec.encode(it))) } ?: newerFile(id)?.let { Saved(id, Base64.getEncoder().encodeToString(it)) }
        }
        json.encodeToString(ListSerializer(Saved.serializer()), saved)
    }

    /**
     * Adds a backup's docs: each is read back in full first, and must carry the id it's filed
     * under; the copy changed last wins. Nothing here is deleted.
     */
    suspend fun mergeBackup(text: String) = withContext(Dispatchers.IO) { mergeSaved(text) { true } }

    /** Docs in a backup's (or another device's) form, each checked in full; the copy changed last wins. */
    private fun mergeSaved(text: String, wanted: (String) -> Boolean): Int {
        val saved = runCatching { json.decodeFromString(ListSerializer(Saved.serializer()), text) }.getOrNull() ?: return 0
        var taken = 0
        for (s in saved) {
            val id = InkRules.validId(s.id) ?: continue
            if (!wanted(id) || file(id)?.let(Locks::holds) == true) continue
            if (s.data.length > InkCodec.MAX_BYTES * 4 / 3 + 4) continue
            val bytes = runCatching { Base64.getDecoder().decode(s.data) }.getOrNull() ?: continue
            val doc = InkCodec.decode(bytes)?.takeIf { it.id == id } ?: continue
            val here = loadNow(id)
            if (here == null || doc.updatedAt > here.updatedAt) { save(doc, replaceDamaged = true); taken++ }
        }
        return taken
    }

    // --- (2.35) handwriting on your other devices ---

    /** What the files for [ids] are now (time and size each), to tell whether any changed. */
    fun syncStamp(ids: Collection<String>): String = ids.sorted().joinToString(",") { id ->
        val f = file(id)
        "$id@${f?.lastModified() ?: 0}:${f?.length() ?: 0}:${docs[id]?.updatedAt ?: 0}"
    }

    /**
     * The docs [ids] names (never the draft), newest change first, as Base64 bytes, up to [budget]
     * characters in all: a doc that doesn't fit stays here (the other devices never delete one
     * for being missing from this).
     */
    suspend fun syncText(ids: Collection<String>, budget: Int): String = withContext(Dispatchers.IO) {
        var left = budget
        val saved = ids.filter { it != InkRules.DRAFT_ID }.mapNotNull { loadNow(it) }
            .sortedByDescending { it.updatedAt }
            .mapNotNull { doc ->
                val data = Base64.getEncoder().encodeToString(InkCodec.encode(doc))
                if (data.length > left) null else { left -= data.length; Saved(doc.id, data) }
            }
        json.encodeToString(ListSerializer(Saved.serializer()), saved)
    }

    /** Docs from another of your devices: only those [wanted] names (a note here points to them). */
    suspend fun mergeSync(text: String, wanted: Set<String>): Int = withContext(Dispatchers.IO) {
        val taken = mergeSaved(text) { it != InkRules.DRAFT_ID && it in wanted }
        // (2.95.9) Waits for the files; if a page couldn't be written, the file it came in isn't
        // marked as taken, so it's read again.
        val saved = writer.submit(java.util.concurrent.Callable { unsaved.none { it in wanted } }).get()
        check(saved) { "Handwriting from another device couldn't be saved." }
        taken
    }

    companion object {
        private const val TAG = "InkStore"
        private const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
