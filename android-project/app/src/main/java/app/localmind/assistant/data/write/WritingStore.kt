package app.localmind.assistant.data.write

import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Sealed
import android.content.Context
import android.net.Uri
import android.util.Log
import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.readAtMost
import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.BinderNode
import app.localmind.assistant.domain.write.Project
import app.localmind.assistant.domain.write.Shape
import app.localmind.assistant.domain.write.Snap
import app.localmind.assistant.domain.write.Snapshots
import app.localmind.assistant.domain.write.Trashed
import app.localmind.assistant.domain.write.Words
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.74) Writing's projects on the tablet: files/writing/<project>/project.json (the binder,
 * [Binder.encode]) and docs/<document>.md (each document's Markdown), every file written whole
 * (Durable: written aside, synced, then renamed), so a crash leaves the last good copy. A deleted
 * project is kept, hidden, for [Binder.TRASH_DAYS]; so is a deleted item inside one. In backups.
 * (2.75) A document's snapshots: snaps/<document>/index.json and one .md each.
 */
@Singleton
class WritingStore @Inject constructor(@ApplicationContext context: Context) {
    private val root = File(context.filesDir, "writing")
    private val resolver = context.contentResolver
    /** (2.80) For Compile's PDF in one of Write's fonts. */
    private val resources = context.resources

    fun faces(f: app.localmind.assistant.domain.write.WriteFont?): BookPdf.Faces? = f?.let { FontFiles.faces(resources, it) }
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    /** Every project here, deleted ones included (they have [Project.deletedAt]). */
    private val _projects = MutableStateFlow<List<Project>>(emptyList())
    val projects: StateFlow<List<Project>> = _projects.asStateFlow()
    private var loaded = false

    private fun dirOf(id: String): File? = Binder.validId(id)?.let { File(root, it) }

    private fun docFile(project: String, doc: String): File? {
        val dir = dirOf(project) ?: return null
        val d = Binder.validId(doc) ?: return null
        return File(File(dir, DOCS), "$d.md")
    }

    private fun snapDir(project: String, doc: String): File? {
        val dir = dirOf(project) ?: return null
        val d = Binder.validId(doc) ?: return null
        return File(File(dir, SNAPS), d)
    }

    /** A document's file and its snapshots, gone with it. */
    private fun forget(project: String, doc: String) {
        docFile(project, doc)?.delete()
        snapDir(project, doc)?.deleteRecursively()
    }

    /** Reads the projects once; projects deleted long enough ago, and old trash, are cleared. */
    suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock {
            if (loaded) return@withLock
            val now = System.currentTimeMillis()
            val found = root.listFiles()?.filter { it.isDirectory && !Locks.isLocked(Locks.Kind.PROJECT, it.name) }.orEmpty().mapNotNull { dir ->
                val p = readProject(dir) ?: return@mapNotNull null.also { Log.w(TAG, "A writing project's file couldn't be read: kept as it is") }
                if (p.deletedAt > 0 && now - p.deletedAt > Binder.TRASH_DAYS * DAY_MS) {
                    dir.deleteRecursively()
                    return@mapNotNull null
                }
                val (kept, gone) = Binder.purge(p, now)
                if (gone.isNotEmpty()) {
                    gone.forEach { id -> forget(p.id, id) }
                    write(kept)
                }
                kept
            }
            _projects.value = found.sortedByDescending { it.updatedAt }
            loaded = true
        }
    }

    private fun readProject(dir: File): Project? {
        val f = File(dir, PROJECT)
        if (!f.isFile) return null
        val text = runCatching { Sealed.readAtMost(f, MAX_PROJECT) }.getOrNull()?.toString(Charsets.UTF_8) ?: return null
        return Binder.decode(text)?.takeIf { it.id == dir.name }
    }

    private fun write(p: Project) {
        val dir = dirOf(p.id) ?: return
        File(dir, DOCS).mkdirs()
        Durable.writeText(File(dir, PROJECT), Binder.encode(p))
        Locks.item(Locks.Kind.PROJECT, p.id)?.let { if (it.title != p.title || it.at != p.updatedAt) Locks.put(itemOf(p)) }
    }

    private fun put(p: Project) {
        _projects.value = (_projects.value.filter { it.id != p.id } + p).sortedByDescending { it.updatedAt }
    }

    fun get(id: String): Project? = _projects.value.firstOrNull { it.id == id }

    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

    private val closing = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // (2.99) As it locks, an opened project leaves the list once what was typed last is in its file.
        Locks.onClose { closing.launch { settle(); lock.withLock { if (!Locks.isOpen) _projects.value = _projects.value.filterNot { Locks.isLocked(Locks.Kind.PROJECT, it.id) } } } }
    }

    /** Waits for the saves already asked for ([saveLater], [updateLater]). Never from [scope] itself. */
    private suspend fun settle() = scope.coroutineContext.job.children.toList().forEach { it.join() }

    /** (2.99) Locks the project [id]: every file of it, where it is. It's out of [projects] until it's opened. */
    suspend fun lock(id: String) = withContext(Dispatchers.IO) {
        settle()
        lock.withLock {
            val p = get(id) ?: return@withLock
            Locks.put(itemOf(p))
            Locks.move("writing/$id", lock = true)
            _projects.value = _projects.value.filterNot { it.id == id }
        }
    }

    /** (2.99) A locked project among [projects], while the lock is open. */
    suspend fun bringOut(id: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (get(id) != null) return@withLock
            val p = dirOf(id)?.let(::readProject) ?: error("The project couldn't be read.")
            _projects.value = (_projects.value + p).sortedByDescending { it.updatedAt }
        }
    }

    /** (2.99) Takes the lock off for good. Needs it open. */
    suspend fun unlock(id: String) {
        bringOut(id)
        withContext(Dispatchers.IO) { lock.withLock { Locks.release(Locks.Kind.PROJECT, id, listOf("writing/$id")) } }
    }

    private fun itemOf(p: Project) = Locks.Item(Locks.Kind.PROJECT, p.id, p.title, p.updatedAt, paths = listOf("writing/${p.id}"))

    suspend fun create(title: String, shape: Shape): Project = withContext(Dispatchers.IO) {
        load()
        lock.withLock {
            val now = System.currentTimeMillis()
            val p = Binder.create(newId(), title, shape, now, ::newId)
            write(p)
            put(p)
            p
        }
    }

    /** [id] changed by [change] and written; null if it isn't here. */
    suspend fun update(id: String, change: (Project) -> Project): Project? = withContext(Dispatchers.IO) {
        lock.withLock {
            val p = get(id) ?: return@withLock null
            val next = change(p)
            if (next != p) {
                write(next)
                put(next)
            }
            next
        }
    }

    /** Saves on their way to [saveLater]'s file: [text] reads these first. */
    private val pending = ConcurrentHashMap<String, String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** [saveText], not tied to a screen: the last edit is kept when you leave. */
    fun saveLater(project: String, doc: String, text: String) {
        val key = "$project/$doc"
        pending[key] = text
        val turn = order.incrementAndGet()
        scope.launch {
            runCatching { saveText(project, doc, text, turn) }.onFailure { Log.w(TAG, "A document couldn't be saved", it) }
            pending.remove(key, text)
        }
    }

    /**
     * (2.95.1) [update], not tied to a screen, like [saveLater]: a change asked for as you leave
     * is still made. Changes run one at a time, under the store's lock.
     */
    fun updateLater(id: String, change: (Project) -> Project) {
        scope.launch { runCatching { update(id, change) }.onFailure { Log.w(TAG, "A project couldn't be saved", it) } }
    }

    /** A document's text ("" for a new one). */
    suspend fun text(project: String, doc: String): String = withContext(Dispatchers.IO) {
        pending["$project/$doc"]?.let { return@withContext it }
        val f = docFile(project, doc) ?: return@withContext ""
        if (!f.isFile) return@withContext ""
        Sealed.readAtMost(f, MAX_DOC_BYTES)?.toString(Charsets.UTF_8) ?: error("This document is too big to open here.")
    }

    /** (3.0) Changes when the document's text does; null when nothing's been written in it. */
    fun stampOf(project: String, doc: String): String? = docFile(project, doc)?.takeIf { it.isFile }?.let { "${it.lastModified()}:${it.length()}" }

    /** Each save's place in line, taken when it's asked for, so a slower older save can't land last. */
    private val order = AtomicLong()
    private val lastSaved = HashMap<String, Long>()

    /**
     * A document's text kept, and its word count and time in the binder (and today's session).
     * A document about to be emptied gets a snapshot of what it held first.
     */
    suspend fun saveText(project: String, doc: String, text: String): Project? = saveText(project, doc, text, order.incrementAndGet())

    private suspend fun saveText(project: String, doc: String, text: String, turn: Long): Project? {
        return withContext(Dispatchers.IO) {
            val bytes = text.toByteArray(Charsets.UTF_8)
            require(bytes.size <= MAX_DOC_BYTES) { "The document is over ${MAX_DOC_BYTES / 1024 / 1024} MB" }
            val f = docFile(project, doc) ?: return@withContext null
            lock.withLock {
                val key = "$project/$doc"
                if ((lastSaved[key] ?: 0) > turn) return@withLock get(project)
                lastSaved[key] = turn
                val p = get(project) ?: return@withLock null
                if (Binder.find(p, doc)?.isDocument != true) return@withLock null
                if (text.isBlank() && f.isFile) {
                    val was = runCatching { Sealed.readAtMost(f, MAX_DOC_BYTES)?.toString(Charsets.UTF_8) }.getOrNull()
                    if (!was.isNullOrBlank()) snapLocked(project, doc, was, "before it was emptied", auto = true)
                }
                f.parentFile?.mkdirs()
                Durable.write(f, bytes)
                val next = Binder.saved(p, doc, Words.count(text), System.currentTimeMillis(), LocalDate.now().toEpochDay())
                write(next)
                put(next)
                next
            }
        }
    }

    // --- jots (2.81) -----------------------------------------------------------------------------

    /**
     * [text] jotted into [project]: a new document at the top of its Notes folder, written whole
     * like any other. Returns the document's id, or null when the project isn't here (or is full).
     */
    suspend fun jot(project: String, title: String, text: String, from: String, outside: Boolean): String? {
        load()
        val bytes = text.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_DOC_BYTES) { "That's more than a document can hold." }
        return withContext(Dispatchers.IO) {
            lock.withLock {
                val p = get(project)?.takeIf { it.deletedAt == 0L } ?: return@withLock null
                val id = newId()
                val now = System.currentTimeMillis()
                val added = Binder.jot(p, id, title, now, from, outside) ?: return@withLock null
                val f = docFile(project, id) ?: return@withLock null
                f.parentFile?.mkdirs()
                Durable.write(f, bytes)
                val next = Binder.saved(added, id, Words.count(text), now, LocalDate.now().toEpochDay())
                write(next)
                put(next)
                id
            }
        }
    }

    /** A jot taken back (Undo): to the project's trash, where it's kept 30 days like anything else. */
    suspend fun unjot(project: String, id: String) = update(project) { Binder.trash(it, id, System.currentTimeMillis()) }

    /** The projects a jot can go to: not deleted, the last changed first. */
    suspend fun jotTargets(): List<Project> {
        load()
        return projects.value.filter { it.deletedAt == 0L }.sortedByDescending { it.updatedAt }
    }

    // --- snapshots ------------------------------------------------------------------------------

    private fun readSnaps(project: String, doc: String): List<Snap> {
        val f = snapDir(project, doc)?.let { File(it, INDEX) }?.takeIf { it.isFile } ?: return emptyList()
        val text = runCatching { Sealed.readAtMost(f, MAX_INDEX) }.getOrNull()?.toString(Charsets.UTF_8) ?: return emptyList()
        return Snapshots.decode(text)
    }

    /** Called with [lock] held: [text] kept as a snapshot of [doc], the oldest let go past the most. */
    private fun snapLocked(project: String, doc: String, text: String, name: String, auto: Boolean, at: Long = System.currentTimeMillis(), id: String = newId()): Snap? {
        val dir = snapDir(project, doc) ?: return null
        val sid = Binder.validId(id) ?: return null
        dir.mkdirs()
        val snap = Snap(sid, at, Snapshots.cleanName(name), Words.count(text), auto)
        Durable.writeText(File(dir, "$sid.md"), text)
        val (kept, dropped) = Snapshots.add(readSnaps(project, doc), snap)
        Durable.writeText(File(dir, INDEX), Snapshots.encode(kept))
        dropped.forEach { File(dir, "${it.id}.md").delete() }
        return snap
    }

    /** A document's snapshots, newest first. */
    suspend fun snapshots(project: String, doc: String): List<Snap> = withContext(Dispatchers.IO) { lock.withLock { readSnaps(project, doc) } }

    suspend fun snapshotText(project: String, doc: String, snap: String): String = withContext(Dispatchers.IO) {
        val dir = snapDir(project, doc) ?: error("No such document")
        val id = Binder.validId(snap) ?: error("No such snapshot")
        val f = File(dir, "$id.md")
        if (!f.isFile) error("That snapshot has gone.")
        Sealed.readAtMost(f, MAX_DOC_BYTES)?.toString(Charsets.UTF_8) ?: error("That snapshot is too big to open here.")
    }

    /** [doc]'s text as it is now (saved or waiting), kept as a snapshot named [name]. */
    suspend fun takeSnapshot(project: String, doc: String, name: String, auto: Boolean = false, text: String? = null): Snap? {
        val now = text ?: text(project, doc)
        return withContext(Dispatchers.IO) { lock.withLock { snapLocked(project, doc, now, name, auto) } }
    }

    /** [snap] put back: what's there now is kept as a snapshot first, so nothing is lost. */
    suspend fun restoreSnapshot(project: String, doc: String, snap: String, name: String): String {
        val back = snapshotText(project, doc, snap)
        val current = text(project, doc)
        if (current != back) {
            takeSnapshot(project, doc, "before “${name.ifBlank { "a snapshot" }}” was put back", auto = true, text = current)
            saveText(project, doc, back)
        }
        return back
    }

    suspend fun deleteSnapshot(project: String, doc: String, snap: String) = withContext(Dispatchers.IO) {
        lock.withLock {
            val dir = snapDir(project, doc) ?: return@withLock
            val kept = readSnaps(project, doc).filter { it.id != snap }
            Durable.writeText(File(dir, INDEX), Snapshots.encode(kept))
            Binder.validId(snap)?.let { File(dir, "$it.md").delete() }
        }
    }

    // --- export ---------------------------------------------------------------------------------

    /** [text] written to a file you picked (the system's file picker gave [uri]). */
    suspend fun exportTo(uri: Uri, text: String) = exportTo(uri) { it.write(text.toByteArray(Charsets.UTF_8)) }

    /** (2.78) A compiled file written to the one you picked: [write] gets its stream. */
    suspend fun exportTo(uri: Uri, write: (java.io.OutputStream) -> Unit) = withContext(Dispatchers.IO) {
        val out = resolver.openOutputStream(uri, "wt") ?: error("That file couldn't be opened.")
        out.use(write)
    }

    /** Hidden and kept for [Binder.TRASH_DAYS]: "Recently deleted" can bring it back. */
    suspend fun delete(id: String) = update(id) { it.copy(deletedAt = System.currentTimeMillis()) }

    suspend fun undelete(id: String) = update(id) { it.copy(deletedAt = 0, updatedAt = System.currentTimeMillis()) }

    /** Files of documents emptied out of a project's trash by hand. */
    suspend fun emptyTrash(id: String): Project? = withContext(Dispatchers.IO) {
        lock.withLock {
            val p = get(id) ?: return@withLock null
            p.trash.flatMap { Binder.documents(it.node) }.forEach { forget(id, it) }
            val next = p.copy(trash = emptyList(), updatedAt = System.currentTimeMillis())
            write(next)
            put(next)
            next
        }
    }

    // --- backups --------------------------------------------------------------------------------

    @Serializable
    private data class SavedSnap(val snap: Snap, val text: String)

    /** (2.75) [snaps]: each document's snapshots (older backups have none). */
    @Serializable
    private data class Saved(val project: String, val docs: Map<String, String> = emptyMap(), val snaps: Map<String, List<SavedSnap>> = emptyMap())

    /** Every project (deleted ones too, until they're cleared) with its documents' text. */
    suspend fun backupText(): String = withContext(Dispatchers.IO) {
        load()
        // (2.99) Locked ones go in a backup locked, or not at all ([Locks.backupText]).
        val saved = _projects.value.filterNot { Locks.isLocked(Locks.Kind.PROJECT, it.id) }.map { p ->
            val all = Binder.allDocuments(p)
            Saved(
                Binder.encode(p),
                all.associateWith { id -> runCatching { text(p.id, id) }.getOrDefault("") }.filterValues { it.isNotEmpty() },
                all.associateWith { id ->
                    lock.withLock { readSnaps(p.id, id) }.mapNotNull { s -> runCatching { SavedSnap(s, snapshotText(p.id, id, s.id)) }.getOrNull() }
                }.filterValues { it.isNotEmpty() }
            )
        }
        json.encodeToString(ListSerializer(Saved.serializer()), saved)
    }

    /**
     * A backup's projects added here, each checked in full. A project that's only in the backup
     * comes in whole. One that's in both keeps the copy changed last, and the other copy's
     * documents that the winner doesn't have go into its trash: nothing written is lost.
     */
    suspend fun mergeBackup(text: String): Int = withContext(Dispatchers.IO) {
        load()
        val saved = runCatching { json.decodeFromString(ListSerializer(Saved.serializer()), text) }.getOrNull() ?: return@withContext 0
        var taken = 0
        lock.withLock {
            for (s in saved) {
                val theirs = Binder.decode(s.project)?.takeUnless { Locks.isLocked(Locks.Kind.PROJECT, it.id) } ?: continue
                val docs = s.docs.filterKeys { Binder.validId(it) != null && it in Binder.allDocuments(theirs) }
                    .filterValues { it.toByteArray(Charsets.UTF_8).size <= MAX_DOC_BYTES }
                val mine = get(theirs.id)
                val now = System.currentTimeMillis()
                if (mine == null) {
                    write(theirs)
                    docs.forEach { (id, t) -> docFile(theirs.id, id)?.let { Durable.writeText(it, t) } }
                    put(theirs)
                    taken++
                    continue
                }
                if (theirs.updatedAt > mine.updatedAt) {
                    // Documents only this device had keep their files here; the trash points to them.
                    val merged = adopt(theirs, mine, now)
                    write(merged)
                    docs.forEach { (id, t) -> docFile(theirs.id, id)?.let { Durable.writeText(it, t) } }
                    put(merged)
                    taken++
                } else {
                    val extra = docs.filterKeys { it !in Binder.allDocuments(mine) }
                    if (extra.isEmpty()) continue
                    val merged = adopt(mine, theirs, now)
                    write(merged)
                    extra.forEach { (id, t) -> docFile(mine.id, id)?.let { Durable.writeText(it, t) } }
                    put(merged)
                }
            }
            // Snapshots join what's here: one already here (by its id) is left as it is.
            for (s in saved) {
                val pid = Binder.decode(s.project)?.id?.takeUnless { Locks.isLocked(Locks.Kind.PROJECT, it) } ?: continue
                val p = get(pid) ?: continue
                val docs = Binder.allDocuments(p)
                for ((doc, list) in s.snaps) {
                    if (doc !in docs) continue
                    val have = readSnaps(pid, doc).map { it.id }.toSet()
                    list.filter { it.snap.id !in have && it.text.toByteArray(Charsets.UTF_8).size <= MAX_DOC_BYTES }.take(Snapshots.MAX).forEach {
                        snapLocked(pid, doc, it.text, it.snap.name, it.snap.auto, it.snap.at, it.snap.id)
                    }
                }
            }
        }
        taken
    }

    /** [base] with each document only [other] has put in its trash (from Draft). */
    private fun adopt(base: Project, other: Project, now: Long): Project {
        val have = Binder.allDocuments(base)
        val extra = Binder.allDocuments(other).filter { it !in have }
        if (extra.isEmpty()) return base
        val nodes = extra.mapNotNull { id ->
            (Binder.find(other, id) ?: other.trash.firstNotNullOfOrNull { t -> findIn(t.node, id) })?.copy(children = emptyList())
        }
        return base.copy(trash = base.trash + nodes.map { Trashed(it, Binder.DRAFT, now) })
    }

    private fun findIn(n: BinderNode, id: String): BinderNode? = if (n.id == id) n else n.children.firstNotNullOfOrNull { findIn(it, id) }

    companion object {
        private const val TAG = "WritingStore"
        private const val PROJECT = "project.json"
        private const val DOCS = "docs"
        private const val SNAPS = "snaps"
        private const val INDEX = "index.json"
        private const val MAX_INDEX = 256 * 1024
        private const val MAX_PROJECT = 4 * 1024 * 1024
        /** A document's most: about 300,000 words. */
        const val MAX_DOC_BYTES = 2 * 1024 * 1024
        private const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
