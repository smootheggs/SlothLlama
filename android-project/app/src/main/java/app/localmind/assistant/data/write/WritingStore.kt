package app.localmind.assistant.data.write

import android.content.Context
import android.util.Log
import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.readAtMost
import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.BinderNode
import app.localmind.assistant.domain.write.Project
import app.localmind.assistant.domain.write.Shape
import app.localmind.assistant.domain.write.Trashed
import app.localmind.assistant.domain.write.Words
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.74) Writing's projects on the tablet: files/writing/<project>/project.json (the binder,
 * [Binder.encode]) and docs/<document>.md (each document's Markdown), every file written whole
 * (Durable: written aside, synced, then renamed), so a crash leaves the last good copy. A deleted
 * project is kept, hidden, for [Binder.TRASH_DAYS]; so is a deleted item inside one. In backups.
 */
@Singleton
class WritingStore @Inject constructor(@ApplicationContext context: Context) {
    private val root = File(context.filesDir, "writing")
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

    /** Reads the projects once; projects deleted long enough ago, and old trash, are cleared. */
    suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock {
            if (loaded) return@withLock
            val now = System.currentTimeMillis()
            val found = root.listFiles()?.filter { it.isDirectory }.orEmpty().mapNotNull { dir ->
                val p = readProject(dir) ?: return@mapNotNull null.also { Log.w(TAG, "A writing project's file couldn't be read: kept as it is") }
                if (p.deletedAt > 0 && now - p.deletedAt > Binder.TRASH_DAYS * DAY_MS) {
                    dir.deleteRecursively()
                    return@mapNotNull null
                }
                val (kept, gone) = Binder.purge(p, now)
                if (gone.isNotEmpty()) {
                    gone.forEach { id -> docFile(p.id, id)?.delete() }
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
        val text = runCatching { f.inputStream().use { it.readAtMost(MAX_PROJECT) } }.getOrNull()?.toString(Charsets.UTF_8) ?: return null
        return Binder.decode(text)?.takeIf { it.id == dir.name }
    }

    private fun write(p: Project) {
        val dir = dirOf(p.id) ?: return
        File(dir, DOCS).mkdirs()
        Durable.writeText(File(dir, PROJECT), Binder.encode(p))
    }

    private fun put(p: Project) {
        _projects.value = (_projects.value.filter { it.id != p.id } + p).sortedByDescending { it.updatedAt }
    }

    fun get(id: String): Project? = _projects.value.firstOrNull { it.id == id }

    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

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
        scope.launch {
            runCatching { saveText(project, doc, text) }.onFailure { Log.w(TAG, "A document couldn't be saved", it) }
            pending.remove(key, text)
        }
    }

    /** A document's text ("" for a new one). */
    suspend fun text(project: String, doc: String): String = withContext(Dispatchers.IO) {
        pending["$project/$doc"]?.let { return@withContext it }
        val f = docFile(project, doc) ?: return@withContext ""
        if (!f.isFile) return@withContext ""
        f.inputStream().use { it.readAtMost(MAX_DOC_BYTES) }?.toString(Charsets.UTF_8) ?: error("This document is too big to open here.")
    }

    /** A document's text kept, and its word count and time in the binder. */
    suspend fun saveText(project: String, doc: String, text: String): Project? = withContext(Dispatchers.IO) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_DOC_BYTES) { "The document is over ${MAX_DOC_BYTES / 1024 / 1024} MB" }
        val f = docFile(project, doc) ?: return@withContext null
        lock.withLock {
            val p = get(project) ?: return@withLock null
            if (Binder.find(p, doc)?.isDocument != true) return@withLock null
            f.parentFile?.mkdirs()
            Durable.write(f, bytes)
            val next = Binder.saved(p, doc, Words.count(text), System.currentTimeMillis())
            write(next)
            put(next)
            next
        }
    }

    /** Hidden and kept for [Binder.TRASH_DAYS]: "Recently deleted" can bring it back. */
    suspend fun delete(id: String) = update(id) { it.copy(deletedAt = System.currentTimeMillis()) }

    suspend fun undelete(id: String) = update(id) { it.copy(deletedAt = 0, updatedAt = System.currentTimeMillis()) }

    /** Files of documents emptied out of a project's trash by hand. */
    suspend fun emptyTrash(id: String): Project? = withContext(Dispatchers.IO) {
        lock.withLock {
            val p = get(id) ?: return@withLock null
            p.trash.flatMap { Binder.documents(it.node) }.forEach { docFile(id, it)?.delete() }
            val next = p.copy(trash = emptyList(), updatedAt = System.currentTimeMillis())
            write(next)
            put(next)
            next
        }
    }

    // --- backups --------------------------------------------------------------------------------

    @Serializable
    private data class Saved(val project: String, val docs: Map<String, String> = emptyMap())

    /** Every project (deleted ones too, until they're cleared) with its documents' text. */
    suspend fun backupText(): String = withContext(Dispatchers.IO) {
        load()
        val saved = _projects.value.map { p ->
            Saved(Binder.encode(p), Binder.allDocuments(p).associateWith { id -> runCatching { text(p.id, id) }.getOrDefault("") }.filterValues { it.isNotEmpty() })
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
                val theirs = Binder.decode(s.project) ?: continue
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
        private const val MAX_PROJECT = 4 * 1024 * 1024
        /** A document's most: about 300,000 words. */
        const val MAX_DOC_BYTES = 2 * 1024 * 1024
        private const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
