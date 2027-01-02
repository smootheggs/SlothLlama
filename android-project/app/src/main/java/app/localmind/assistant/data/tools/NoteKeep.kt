package app.localmind.assistant.data.tools

import android.util.Log
import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.domain.notes.GoneNote
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteCopy
import app.localmind.assistant.domain.notes.NoteHistory
import app.localmind.assistant.domain.notes.NoteRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * (3.0.7) What's kept beside the notes ([folder], files/notes): each note's earlier copies, in a file of its own
 * (history/<id>.json), and the deleted notes (deleted.json), which wait [NoteHistory.DAYS] days. Neither is in
 * [NotesStore.notes], so no search, chat or sync meets them. A locked note's copies are locked with it
 * ([Locks.Item.paths]). Files are written on [NotesStore]'s own thread, one change after another.
 */
class NoteKeep(private val folder: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val history = File(folder, HISTORY)
    private val deletedFile = File(folder, "deleted.json")
    /** When each note's last copy was kept, so its file isn't read at every save; after a start, when it's from. */
    private val lastKept = ConcurrentHashMap<String, Long>()

    /** The deleted notes couldn't be read this time, so nothing should be cleared away for not being named. Above what reads them. */
    @Volatile var unread = false
        private set

    private val _deleted = MutableStateFlow(readDeleted())
    /** The last deleted first. Locked ones are with [Locks] ([Locks.Status.gone]). */
    val deleted: StateFlow<List<GoneNote>> = _deleted.asStateFlow()

    private fun file(id: String) = File(history, NoteHistory.fileName(id))

    /** [id]'s copies, the newest first. A locked note's need the lock open ([Locks.LockedException]). */
    fun copies(id: String): List<NoteCopy> {
        val f = file(id)
        if (!f.exists()) return emptyList()
        val text = Sealed.readText(f)
        return runCatching { json.decodeFromString(COPIES, text) }.getOrElse {
            Log.e(TAG, "A note's history couldn't be read; kept aside", it)
            runCatching { f.copyTo(File(history, f.name + ".unreadable"), overwrite = true) }
            emptyList()
        }
    }

    /** [old] is about to be, or has just been, replaced by [new]: kept if it's worth it, or whatever it is when [certain]. */
    fun replaced(old: Note, new: Note, now: Long, why: String = "", certain: Boolean = false) {
        try {
            val last = lastKept[old.id] ?: copies(old.id).firstOrNull()?.at
            last?.let { lastKept[old.id] = it }
            val copy = NoteHistory.copyOf(old, why)
            if (!certain && !NoteHistory.keeps(old, new, last, now)) return
            if (old.handwritten || old.isEmpty || copy.sameAs(NoteHistory.copyOf(new))) return
            write(old.id, NoteHistory.add(copies(old.id), copy))
            lastKept[old.id] = now
        } catch (e: Locks.LockedException) {
            // The lock closed before this was written: nothing is written over what's there.
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't keep a note's earlier copy", e)
        }
    }

    private fun write(id: String, list: List<NoteCopy>) {
        history.mkdirs()
        Durable.writeText(file(id), json.encodeToString(COPIES, list), "a note's history")
    }

    fun dropHistory(id: String) { lastKept.remove(id); file(id).delete() }

    /** The same file under another id: for a note put back beside one that has its id. */
    fun moveHistory(from: String, to: String) { lastKept.remove(from); file(from).takeIf { it.exists() }?.renameTo(file(to)) }

    // --- deleted ---

    fun show(list: List<GoneNote>) { _deleted.value = list.sortedByDescending { it.at }.take(MAX_DELETED) }

    fun saveDeleted() {
        try {
            val list = _deleted.value
            if (list.isEmpty()) deletedFile.delete() else Durable.writeText(deletedFile, json.encodeToString(GONE, list), "the deleted notes")
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't save the deleted notes", e)
        }
    }

    private fun readDeleted(): List<GoneNote> = if (!deletedFile.exists()) emptyList() else runCatching {
        json.decodeFromString(GONE, Sealed.readText(deletedFile)).sortedByDescending { it.at }.distinctBy { it.note.id }
    }.getOrElse {
        unread = true
        Log.e(TAG, "The deleted notes couldn't be read; kept aside", it)
        runCatching { deletedFile.copyTo(File(folder, "deleted.unreadable.json"), overwrite = true) }
        emptyList()
    }

    // --- backups ---

    @Serializable
    private data class Kept(val history: Map<String, List<NoteCopy>> = emptyMap(), val deleted: List<GoneNote> = emptyList())

    /** The copies of the notes named in [ids], and the deleted ones. Never a locked note's: those go with the lock, or not at all. */
    fun backupText(ids: Collection<String>): String {
        val mine = (ids + _deleted.value.map { it.note.id }).distinct().filterNot { Locks.holds(file(it)) }
        // Never so much that the backup itself grows too big to restore.
        var left = MAX_BACKUP_CHARS
        val some = LinkedHashMap<String, List<NoteCopy>>()
        for (id in mine) {
            val c = runCatching { copies(id) }.getOrDefault(emptyList())
            left -= c.sumOf { it.text.length + it.quote.length }
            if (left < 0) break
            if (c.isNotEmpty()) some[id] = c
        }
        return json.encodeToString(Kept.serializer(), Kept(some, _deleted.value))
    }

    /** A backup's copies, for the notes here ([known]), and its deleted ones that aren't; those out of time stay away. */
    fun mergeBackup(text: String, known: Set<String>, now: Long) {
        val theirs = json.decodeFromString(Kept.serializer(), text)
        val here = _deleted.value.mapTo(HashSet()) { it.note.id }
        val more = theirs.deleted.map { it.copy(note = NoteRules.clean(it.note), at = minOf(it.at, now)) }
            .filter { it.note.id !in known && it.note.id !in here && !NoteHistory.isOver(it.at, now) && !it.note.isEmpty && !Locks.isLocked(Locks.Kind.NOTE, it.note.id) }.distinctBy { it.note.id }
        if (more.isNotEmpty()) { show(_deleted.value + more); saveDeleted() }
        val all = known + _deleted.value.map { it.note.id }
        theirs.history.forEach { (id, list) ->
            if (id !in all || Locks.holds(file(id))) return@forEach
            val clean = list.map { c -> NoteHistory.copyOf(NoteRules.clean(c.into(Note(id, "", c.at, c.at))), c.why.take(80)) }
            runCatching { write(id, NoteHistory.merge(copies(id), clean)) }.onFailure { Log.e(TAG, "Couldn't bring back a note's history", it) }
        }
    }

    companion object {
        private const val TAG = "NoteKeep"
        private const val HISTORY = "history"
        private const val MAX_DELETED = 500
        private const val MAX_BACKUP_CHARS = 30_000_000
        private val COPIES = ListSerializer(NoteCopy.serializer())
        private val GONE = ListSerializer(GoneNote.serializer())

        /** A note's history under files/, to be locked with it. */
        fun path(id: String) = "notes/$HISTORY/${NoteHistory.fileName(id)}"
    }
}
