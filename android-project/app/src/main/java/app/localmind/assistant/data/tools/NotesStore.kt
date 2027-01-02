package app.localmind.assistant.data.tools

import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.yourPrefs
import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.Sealed
import android.content.Context
import android.util.AtomicFile
import android.util.Log
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.GoneNote
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteCopy
import app.localmind.assistant.domain.notes.NoteDraft
import app.localmind.assistant.domain.notes.NoteHistory
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.NoteTemplates
import app.localmind.assistant.domain.notes.NoteQuery
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SmartFolder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Notes, kept in one file on the tablet (files/notes/notes.json) and in backups. Until 1.80 they
 * were a list in app preferences; that list is moved into the file the first time the store opens
 * (and again after an older backup is restored), then cleared.
 *
 * Changes show at once; the file is written on a background thread, whole and atomically, so a
 * crash mid-write leaves the last good copy.
 */
@Singleton
class NotesStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.yourPrefs(PREFS)
    private val filesDir = context.filesDir
    private val file = AtomicFile(File(File(context.filesDir, "notes").apply { mkdirs() }, "notes.json"))
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val lock = Any()
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "notes-writer").apply { isDaemon = true } }
    /** (2.95.9) Whether the last write failed, so the file is behind what's shown. */
    @Volatile private var behind = false
    /** (3.0.7) The notes' file couldn't be read this time. */
    @Volatile private var unread = false

    private val _notes = MutableStateFlow(withLegacy(read()).filterNot { Locks.isLocked(Locks.Kind.NOTE, it.id) })
    /** Newest first. (2.99) Locked notes aren't among them, so nothing that reads notes meets one; they're [Locks]' (see [get]). */
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    /** (3.0.7) Earlier copies of each note, and the deleted ones. */
    private val keep = NoteKeep(file.baseFile.parentFile!!)
    val deleted: StateFlow<List<GoneNote>> = keep.deleted

    init {
        val now = System.currentTimeMillis()
        // Deleted as the app was stopped, before the notes' own file was written without it: it's still here.
        val here = _notes.value.associateBy { it.id }
        if (keep.deleted.value.any { NoteHistory.isOver(it.at, now) || here[it.note.id] == it.note } || Locks.status.value.gone(Locks.Kind.NOTE).any { NoteHistory.isOver(it.goneAt, now) }) writer.execute {
            synchronized(lock) {
                keep.deleted.value.filter { NoteHistory.isOver(it.at, now) }.forEach { forget(it) }
                keep.show(keep.deleted.value.filterNot { here[it.note.id] == it.note })
            }
            keep.saveDeleted()
            Locks.status.value.gone(Locks.Kind.NOTE).filter { NoteHistory.isOver(it.goneAt, now) }.forEach { runCatching { forgetLocked(it) } }
        }
    }

    private val _reading = MutableStateFlow(readPref(READING, NoteSource.serializer())?.let(NoteRules::cleanSource))
    /** (1.82) What you're reading: new notes in the bubble take it as their source until you change it. */
    val reading: StateFlow<NoteSource?> = _reading.asStateFlow()

    fun setReading(source: NoteSource?) {
        val s = source?.let(NoteRules::cleanSource)
        _reading.value = s
        prefs.edit().apply { if (s == null) remove(READING) else putString(READING, json.encodeToString(NoteSource.serializer(), s)) }.apply()
    }

    private val _smartFolders = MutableStateFlow(readSmartFolders())
    /**
     * (2.93) Saved searches with names. Kept in these preferences, so backups carry them (the
     * "notes" settings file); they stay on this tablet, like the rest of the page's settings.
     */
    val smartFolders: StateFlow<List<SmartFolder>> = _smartFolders.asStateFlow()

    /** Saves [query] as [name] (the same name is replaced). Returns false when it can't be kept. */
    fun saveSmartFolder(name: String, query: String): Boolean {
        val n = name.trim().take(SmartFolder.MAX_NAME)
        val q = query.trim().take(NoteQuery.MAX_QUERY)
        if (n.isEmpty() || q.isEmpty()) return false
        synchronized(lock) {
            val others = _smartFolders.value.filterNot { it.name.equals(n, ignoreCase = true) }
            if (others.size >= SmartFolder.MAX_FOLDERS) return false
            writeSmartFolders(others + SmartFolder(n, q))
        }
        return true
    }

    fun removeSmartFolder(name: String) = synchronized(lock) {
        writeSmartFolders(_smartFolders.value.filterNot { it.name == name })
    }

    private fun writeSmartFolders(list: List<SmartFolder>) {
        _smartFolders.value = list
        prefs.edit().apply {
            if (list.isEmpty()) remove(SMART) else putString(SMART, json.encodeToString(SMART_LIST, list))
        }.apply()
    }

    /** Read back with the same limits as when saved: a restored or edited file can't bring more. */
    private fun readSmartFolders(): List<SmartFolder> = (readPref(SMART, SMART_LIST) ?: emptyList())
        .map { SmartFolder(it.name.trim().take(SmartFolder.MAX_NAME), it.query.trim().take(NoteQuery.MAX_QUERY)) }
        .filter { it.name.isNotEmpty() && it.query.isNotEmpty() }
        .distinctBy { it.name.lowercase() }
        .take(SmartFolder.MAX_FOLDERS)

    /** (1.82) The bubble's unsaved note, kept until it's saved or cleared. */
    fun draft(): NoteDraft = readPref(DRAFT, NoteDraft.serializer()) ?: NoteDraft()

    fun saveDraft(draft: NoteDraft) {
        val d = draft.copy(text = draft.text.take(NoteRules.MAX_TEXT), quote = draft.quote.take(NoteRules.MAX_QUOTE))
        prefs.edit().apply { if (d.isEmpty) remove(DRAFT) else putString(DRAFT, json.encodeToString(NoteDraft.serializer(), d)) }.apply()
    }

    private fun <T> readPref(key: String, serializer: kotlinx.serialization.KSerializer<T>): T? =
        prefs.getString(key, null)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

    /** A new note. Blank parts are dropped; an empty note isn't kept. */
    /** (2.58) [outside]: its words came from outside text (see [Note.outside]). */
    fun add(text: String, quote: String = "", source: NoteSource? = null, outside: Boolean = false): Note {
        val now = System.currentTimeMillis()
        val note = NoteRules.clean(Note(UUID.randomUUID().toString(), text, now, now, quote = quote, source = source, outside = outside))
        if (!note.isEmpty) change { listOf(note) + it }
        return note
    }

    /** Saves an edited note (or a new one made elsewhere), marking when it changed. */
    fun save(note: Note) {
        val cleaned = NoteRules.clean(note.copy(updatedAt = System.currentTimeMillis()))
        // (2.99) Written straight into its locked file, whether the lock is open or has just closed.
        if (Locks.isLocked(Locks.Kind.NOTE, cleaned.id)) {
            val old = get(cleaned.id)
            putLocked(cleaned)
            if (old != null) writer.execute { keep.replaced(old, cleaned, cleaned.updatedAt) }
            return
        }
        change { list ->
            if (list.any { it.id == cleaned.id }) list.map { if (it.id == cleaned.id) NoteRules.sticky(cleaned, it) else it }
            else (listOf(cleaned) + list).sortedByDescending { it.createdAt }
        }
    }

    /** (3.0.5) What [day]'s note is before you've written in it: blank, or your Daily template's. */
    fun startOf(day: LocalDate): Note {
        val blank = DayNotes.blank(day, System.currentTimeMillis())
        val daily = NoteTemplates.daily(_notes.value) ?: return blank
        return NoteTemplates.start(daily, blank, day.atTime(LocalTime.now()))
    }

    /**
     * (3.0.4) What earlier days left unticked, moved to [day]'s note ([DayNotes.carry]). Nothing moves into a
     * locked note, and a locked note's items stay in it.
     */
    fun carryTo(day: LocalDate) = synchronized(lock) {
        if (Locks.isLocked(Locks.Kind.NOTE, DayNotes.id(day))) return
        val next = DayNotes.carry(_notes.value, day, System.currentTimeMillis(), startOf(day)) ?: return
        change { next }
    }

    /** (3.0.4) [edit] made to [day]'s note, started if there isn't one. Not to a locked one: that's for its own page. */
    fun changeDay(day: LocalDate, edit: (Note) -> Note) = synchronized(lock) {
        val id = DayNotes.id(day)
        if (Locks.isLocked(Locks.Kind.NOTE, id)) return
        val was = _notes.value.firstOrNull { it.id == id } ?: startOf(day)
        val now = NoteRules.clean(edit(was))
        if (now != was && !now.isEmpty) save(now)
    }

    fun update(id: String, text: String) {
        get(id)?.let { save(it.copy(text = text)) }
    }

    fun setPinned(id: String, on: Boolean) {
        get(id)?.let { save(it.copy(pinned = on)) }
    }

    /** (2.99) A locked note too, while the lock is open. */
    fun get(id: String): Note? = _notes.value.firstOrNull { it.id == id }
        ?: if (!Locks.isOpen || !Locks.isLocked(Locks.Kind.NOTE, id)) null
        else runCatching { json.decodeFromString(Note.serializer(), Locks.readBody(Locks.Kind.NOTE, id)) }.getOrNull()

    /**
     * (2.99) Locks the note [id]: its words go into a locked file, its handwriting is locked where it is,
     * and it leaves [notes], so it leaves your other devices too at the next sync.
     */
    fun lock(id: String) {
        val n = _notes.value.firstOrNull { it.id == id } ?: return
        putLocked(n)
        n.ink.takeIf { it.isNotEmpty() }?.let { Locks.move("ink/$it.ink", lock = true) }
        change { list -> list.filterNot { it.id == id } }
        ensureSaved()
        // (3.0.7) After what was still to be written of it.
        Locks.move(NoteKeep.path(id), lock = true)
    }

    /** (2.99) Takes the lock off for good. Needs it open. The note is in its ordinary file before the locked one goes. */
    fun unlock(id: String) {
        val n = get(id) ?: throw Locks.LockedException()
        change { list -> (list.filterNot { it.id == id } + n).sortedByDescending { it.createdAt } }
        ensureSaved()
        Locks.release(Locks.Kind.NOTE, id, listOfNotNull(n.ink.takeIf { it.isNotEmpty() }?.let { "ink/$it.ink" }, NoteKeep.path(id)))
        Locks.body(Locks.Kind.NOTE, id).delete()
    }

    /** Under the id [as]: a deleted one's is its own, so the note's id is free meanwhile (a day has only one). */
    private fun putLocked(n: Note, `as`: String = n.id, goneAt: Long = 0) {
        Locks.writeBody(Locks.Kind.NOTE, `as`, json.encodeToString(Note.serializer(), n))
        val title = NoteLinks.title(n).ifBlank { n.source?.label.orEmpty() }.ifBlank { if (n.handwritten) "Handwritten note" else "" }
        Locks.put(Locks.Item(Locks.Kind.NOTE, `as`, title, n.createdAt, n.pinned,
            listOfNotNull(Locks.bodyPath(Locks.Kind.NOTE, `as`), n.ink.takeIf { it.isNotEmpty() }?.let { "ink/$it.ink" }, NoteKeep.path(n.id)), goneAt))
    }

    private fun dropLocked(id: String) {
        Locks.drop(Locks.Kind.NOTE, id)
        Locks.body(Locks.Kind.NOTE, id).delete()
    }

    /**
     * (3.0.7) Deletes a note: it goes to Recently deleted, for [NoteHistory.DAYS] days. Hands back what [putBack] knows
     * it by, or null when there was none. With [keep] off it's gone at once: for one taken back as soon as it was made.
     */
    fun remove(id: String, keep: Boolean = true): String? = synchronized(lock) {
        val gone = get(id) ?: return null
        val now = System.currentTimeMillis()
        if (Locks.isLocked(Locks.Kind.NOTE, id)) {
            val own = UUID.randomUUID().toString()
            putLocked(gone, own, now)
            dropLocked(id)
            return own
        }
        if (keep) {
            // Cleared, written in again, and now deleted: one entry, and what it was the first time is in its history.
            val earlier = this.keep.deleted.value.firstOrNull { it.note.id == id }
            if (earlier != null) writer.execute { this.keep.replaced(earlier.note, gone, now, certain = true) }
            this.keep.show(listOf(GoneNote(gone, now)) + this.keep.deleted.value.filterNot { it.note.id == id })
            // Before the notes' own file: stopped between the two, it's in both rather than in neither.
            writer.execute { this.keep.saveDeleted() }
        } else writer.execute { this.keep.dropHistory(id) }
        change { list -> list.filterNot { it.id == id } }
        id
    }

    /**
     * (3.0.7) Puts a deleted note back where it was, as changed now, so your other devices take it back too. A locked
     * one needs the lock open, and is locked again. When its id is in use (a day's note, written anew since), it comes
     * back beside that one. Returns its id, or null when it isn't there any more.
     */
    fun putBack(key: String): String? = synchronized(lock) {
        val now = System.currentTimeMillis()
        fun free(id: String) = if (_notes.value.none { it.id == id } && !Locks.isLocked(Locks.Kind.NOTE, id)) id else UUID.randomUUID().toString()
        val item = Locks.status.value.gone(Locks.Kind.NOTE).firstOrNull { it.id == key }
        if (item != null) {
            val n = json.decodeFromString(Note.serializer(), Locks.readBody(Locks.Kind.NOTE, key))
            val id = free(n.id)
            if (id != n.id) keep.moveHistory(n.id, id)
            putLocked(n.copy(id = id, updatedAt = now))
            dropLocked(key)
            return id
        }
        val gone = keep.deleted.value.firstOrNull { it.note.id == key } ?: return null
        val id = free(gone.note.id)
        change { list -> (list + gone.note.copy(id = id, updatedAt = now)).sortedByDescending { it.createdAt } }
        keep.show(keep.deleted.value - gone)
        writer.execute { keep.saveDeleted() }
        id
    }

    /** (3.0.7) A deleted note for good, its history with it. Returns its handwriting's id, for the pages to go too. */
    fun forget(key: String): String? {
        Locks.status.value.gone(Locks.Kind.NOTE).firstOrNull { it.id == key }?.let { forgetLocked(it); return null }
        val gone = keep.deleted.value.firstOrNull { it.note.id == key } ?: return null
        synchronized(lock) { forget(gone) }
        writer.execute { keep.saveDeleted() }
        return gone.note.ink.takeIf { ink -> ink.isNotEmpty() && _notes.value.none { it.ink == ink } }
    }

    private fun forget(gone: GoneNote) {
        keep.show(keep.deleted.value - gone)
        val id = gone.note.id
        // Cleared and then written in again, a note has the same id as its deleted self: the history is its.
        if (_notes.value.none { it.id == id } && !Locks.isLocked(Locks.Kind.NOTE, id)) writer.execute { keep.dropHistory(id) }
    }

    private fun forgetLocked(item: Locks.Item) {
        Locks.drop(Locks.Kind.NOTE, item.id)
        // Not a file another locked note has: its day, written anew and locked too.
        val others = Locks.status.value.items.flatMapTo(HashSet()) { it.paths }
        val live = _notes.value.mapTo(HashSet()) { NoteKeep.path(it.id) }
        item.paths.filterNot { it in others || it in live }.forEach { File(filesDir, it).delete() }
    }

    /**
     * (3.0.7) The handwriting a note names, a deleted one too: other pages are left over. Null when that isn't known,
     * since a file couldn't be read: then none may be taken for left over.
     */
    fun inkNamed(): Set<String>? = if (unread || keep.unread) null
        else (_notes.value + keep.deleted.value.map { it.note }).mapNotNullTo(HashSet()) { it.ink.ifBlank { null } }

    /** (3.0.7) [id]'s earlier copies, the newest first. Reads its file, so not on the main thread. */
    fun copies(id: String): List<NoteCopy> = writer.submit(java.util.concurrent.Callable { keep.copies(id) }).let { f ->
        try { f.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
    }

    /** (3.0.7) [id] with [copy]'s words again. What it was until now is kept too, so this can be undone the same way. */
    fun bringBack(id: String, copy: NoteCopy) {
        val n = get(id) ?: return
        val next = NoteRules.clean(copy.into(n)).copy(updatedAt = System.currentTimeMillis())
        writer.execute { keep.replaced(n, next, next.updatedAt, "before an earlier copy was restored", certain = true) }
        save(next)
    }

    /** Notes with every word of [query] in them (case and accents ignored), newest first; failing that, any word. */
    fun search(query: String): List<Note> {
        val words = NoteRules.fold(query).split(Regex("\\W+")).filter { it.length >= 2 && it !in STOP }
        if (words.isEmpty()) return emptyList()
        val all = _notes.value
        val strict = all.filter { n -> val t = NoteRules.fold(n.plain); words.all { it in t } }
        return strict.ifEmpty { all.filter { n -> val t = NoteRules.fold(n.plain); words.any { it in t } } }
    }

    /** After a backup is restored: an older backup brings its notes as a list in preferences. */
    fun reload() {
        synchronized(lock) {
            _notes.value = withLegacy(_notes.value)
            // (2.93) A restored backup brings its own saved searches with the page's settings.
            _smartFolders.value = readSmartFolders()
        }
    }

    /** The notes for a backup. */
    fun backupText(): String = json.encodeToString(LIST, _notes.value)

    /** Adds a backup's notes; the same note keeps whichever copy was changed last. */
    fun mergeBackup(text: String) {
        val theirs = json.decodeFromString(LIST, text).map(NoteRules::clean).filterNot { Locks.isLocked(Locks.Kind.NOTE, it.id) }
        change("before a backup was restored", certain = true) { NoteRules.merge(it, theirs) }
    }

    /**
     * (1.89) Changes another device's notes brought, from [DeviceSync]: [upserts] added or put in
     * place, [removals] deleted. [seen] is each touched note's updatedAt when the merge began (null
     * if it wasn't here); a note changed here since is left alone, to be merged next time.
     */
    fun applySync(upserts: List<Note>, removals: Set<String>, seen: Map<String, Long?>) {
        // (3.0.7) One deleted on another device waits there, not here: a note you locked leaves the others the same way,
        // and mustn't stay readable on them. Nor do its copies.
        val was = _notes.value.mapTo(HashSet()) { it.id }
        change("before a change from another device") { list -> synced(list, upserts, removals, seen) }
        val gone = _notes.value.mapTo(HashSet()) { it.id }.let { now -> was.filter { it in removals && it !in now } }
        if (gone.isNotEmpty()) writer.execute { gone.forEach(keep::dropHistory) }
        ensureSaved()
    }

    /**
     * (2.95.9) Waits until the notes are in their file, trying again if the last write failed, and
     * throws if they still can't be saved. Syncing asks before and after: a synced change that's only
     * in memory would be lost with the app, and not sent again. Blocking.
     */
    fun ensureSaved() {
        val saved = writer.submit(java.util.concurrent.Callable { !behind || write(_notes.value) }).get()
        check(saved) { "The notes couldn't be saved." }
    }

    private fun synced(list: List<Note>, upserts: List<Note>, removals: Set<String>, seen: Map<String, Long?>): List<Note> {
        val byId = list.associateBy { it.id }
        fun untouched(id: String) = byId[id]?.updatedAt == seen[id]
        // (2.99) One locked here since isn't brought back as a plain one.
        val put = upserts.map(NoteRules::clean).filter { untouched(it.id) && !Locks.isLocked(Locks.Kind.NOTE, it.id) }.associateBy { it.id }
        val gone = removals.filter(::untouched).toSet()
        val kept = list.filter { it.id !in gone }.map { old -> put[old.id]?.let { NoteRules.sticky(it, old) } ?: old }
        val added = put.values.filter { it.id !in byId }
        return added.sortedByDescending { it.updatedAt } + kept
    }

    /** Writes are queued in the order the changes were made, so the file always ends with the latest. */
    private fun change(why: String = "", certain: Boolean = false, edit: (List<Note>) -> List<Note>) = synchronized(lock) {
        val before = _notes.value
        val snapshot = edit(before)
        _notes.value = snapshot
        val now = System.currentTimeMillis()
        // (3.0.7) What was there, whoever changed it, when it's worth keeping.
        val old = before.associateBy { it.id }
        val changed = snapshot.mapNotNull { n -> old[n.id]?.takeIf { it !== n && it != n }?.let { it to n } }
        writer.execute {
            changed.forEach { (a, b) -> keep.replaced(a, b, now, why, certain) }
            write(snapshot)
        }
    }

    /** (3.0.7) Earlier copies and deleted notes, for a backup; never a locked note's. */
    fun keptText(): String { ensureSaved(); return keep.backupText(_notes.value.map { it.id }) }

    fun mergeKept(text: String) {
        val known = _notes.value.mapTo(HashSet()) { it.id }
        writer.submit { keep.mergeBackup(text, known, System.currentTimeMillis()) }.get()
    }

    /** [stored] with any list still in preferences moved in; the old list is cleared once the file has it. */
    private fun withLegacy(stored: List<Note>): List<Note> {
        val legacy = prefs.getString(LEGACY_KEY, null) ?: return stored
        val old = runCatching { json.decodeFromString(LIST, legacy) }.getOrNull()
        if (old == null) {
            Log.w(TAG, "Couldn't read the old notes list; left in place")
            return stored
        }
        val merged = NoteRules.merge(stored, old.map(NoteRules::fromLegacy))
        writer.execute { if (write(merged)) prefs.edit().remove(LEGACY_KEY).apply() }
        return merged
    }

    private fun read(): List<Note> = runCatching {
        if (!file.baseFile.exists()) emptyList() else json.decodeFromString(LIST, String(Sealed.open(file.readFully()), Charsets.UTF_8))
    }.getOrElse {
        unread = true
        // Kept aside rather than overwritten by the next save, so nothing is lost for good.
        Log.e(TAG, "Couldn't read notes; keeping the file as notes.unreadable.json", it)
        runCatching { file.baseFile.copyTo(File(file.baseFile.parentFile, "notes.unreadable.json"), overwrite = true) }
        emptyList()
    }

    @Synchronized
    private fun write(list: List<Note>): Boolean {
        behind = true
        return try {
            Durable.writeText(file.baseFile, json.encodeToString(LIST, list), "notes")
            behind = false
            true
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't save notes", e)
            false
        }
    }

    companion object {
        /** Also listed in BackupManager's settings files, so older backups still bring their notes. */
        const val PREFS = "notes"
        private const val LEGACY_KEY = "items"
        private const val READING = "reading"
        private const val DRAFT = "draft"
        private const val SMART = "smart_folders"
        private val SMART_LIST = ListSerializer(SmartFolder.serializer())
        private const val TAG = "NotesStore"
        private val LIST = ListSerializer(Note.serializer())
        private val STOP = setOf("the", "a", "an", "my", "about", "for", "of", "to", "in", "on", "and", "or", "what", "did", "i")
    }
}
