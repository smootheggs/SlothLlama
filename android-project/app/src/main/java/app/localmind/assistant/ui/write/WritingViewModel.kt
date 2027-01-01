package app.localmind.assistant.ui.write

import app.localmind.assistant.data.files.Locks
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.write.WritingStore
import app.localmind.assistant.domain.write.DocSize
import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.BinderNode
import app.localmind.assistant.domain.write.Compile
import app.localmind.assistant.domain.write.Find
import app.localmind.assistant.domain.write.Project
import app.localmind.assistant.domain.write.Shape
import app.localmind.assistant.domain.write.Snap
import app.localmind.assistant.domain.write.Targets
import app.localmind.assistant.domain.write.Words
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** (2.75) A document with matches: where it is in the binder, and where in its text. */
data class FindHit(val doc: String, val title: String, val where: String, val count: Int)

/**
 * (2.75) Find and replace as it stands: the words, the scope ([wholeProject] or the open
 * document), the options, the documents with matches, and the match you're on ([doc], [index]).
 */
data class FindUi(
    val query: String = "",
    val with: String = "",
    val wholeProject: Boolean = true,
    val options: Find.Options = Find.Options(),
    val hits: List<FindHit> = emptyList(),
    val searching: Boolean = false,
    val doc: String? = null,
    val index: Int = -1
) {
    val total: Int get() = hits.sumOf { it.count }
}

/** 12,345. */
internal fun Int.grouped(): String = "%,d".format(this)

/** (2.75) A snapshot opened to read: its text. */
data class SnapView(val snap: Snap, val text: String)

/** The document open in the editor: its text as it is now, and whether that's on the tablet yet. */
data class OpenDoc(val project: String, val id: String, val text: String, val saved: Boolean = true) {
    // Counted once a version, not on every read.
    val words: Int = Words.count(text)
}

/**
 * (2.74) Writing: the projects, the one open (its binder and which folders are open), and the
 * document in the editor, saved a moment after you stop typing and at once when you leave it.
 */
@HiltViewModel
class WritingViewModel @Inject constructor(
    private val store: WritingStore,
    private val prefs: app.localmind.assistant.data.write.WritingPrefs
) : ViewModel() {
    /** (2.77) The page's colour, on this device. */
    val page: StateFlow<app.localmind.assistant.domain.write.WritingPage> = prefs.page

    fun setPage(page: app.localmind.assistant.domain.write.WritingPage) = prefs.setPage(page)

    /** (2.80) The page's font, size, spacing and width, on this device. */
    val look: StateFlow<app.localmind.assistant.domain.write.WriteLook> = prefs.look

    fun setLook(look: app.localmind.assistant.domain.write.WriteLook) = prefs.setLook(look)

    /** Projects not deleted, last changed first. */
    val projects: StateFlow<List<Project>> =
        store.projects.map { all -> all.filter { it.deletedAt == 0L && !Locks.isLocked(Locks.Kind.PROJECT, it.id) } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Deleted projects, still kept. */
    val deleted: StateFlow<List<Project>> =
        store.projects.map { all -> all.filter { it.deletedAt > 0L }.sortedByDescending { it.deletedAt } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _openId = MutableStateFlow<String?>(null)

    /** The open project, as the store has it now. */
    val project: StateFlow<Project?> =
        combine(store.projects, _openId, Locks.status) { all, id, locks ->
            // (2.99) A locked one only while the lock is open.
            id?.takeIf { locks.open || !locks.has(Locks.Kind.PROJECT, it) }?.let { i -> all.firstOrNull { it.id == i && it.deletedAt == 0L } }
        }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _doc = MutableStateFlow<OpenDoc?>(null)
    val doc: StateFlow<OpenDoc?> = _doc.asStateFlow()

    /** Folders shown open in the binder (Draft from the start). */
    private val _open = MutableStateFlow(setOf(Binder.DRAFT))
    val openFolders: StateFlow<Set<String>> = _open.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var saving: Job? = null
    private var synopsisSave: Job? = null

    /**
     * (2.95.1) Each document's notes as last typed, until they're kept, by project and document.
     * Every save writes the newest, so an older save can't land last, and notes typed in one
     * document no longer cancel another's that hadn't been kept yet.
     */
    private val synopses = java.util.concurrent.ConcurrentHashMap<Pair<String, String>, String>()

    /** (2.75) The open document's snapshots, newest first, and the one being read. */
    private val _snaps = MutableStateFlow<List<Snap>>(emptyList())
    val snaps: StateFlow<List<Snap>> = _snaps.asStateFlow()
    private val _snapView = MutableStateFlow<SnapView?>(null)
    val snapView: StateFlow<SnapView?> = _snapView.asStateFlow()

    /** (2.75) Find and replace, while it's open. */
    private val _find = MutableStateFlow<FindUi?>(null)
    val find: StateFlow<FindUi?> = _find.asStateFlow()
    private var searching: Job? = null

    /** Today's goal reached, as last seen for each project, so the note comes once and only when it happens. */
    private val reached = HashMap<String, Long>()

    init {
        viewModelScope.launch { runCatching { store.load() }.onFailure { say("Write didn't load: ${it.message}") } }
        viewModelScope.launch {
            project.collect { p ->
                val s = p?.session ?: return@collect
                val was = reached[p.id]
                if (s.reached) reached[p.id] = s.day
                if (s.reached && was != null && was != s.day && p.targets.note) say("That's today's ${s.goal.grouped()} words.")
                if (!s.reached && was == null) reached[p.id] = -1
            }
        }
    }

    private fun today() = LocalDate.now().toEpochDay()

    fun say(text: String?) {
        _message.value = text
    }

    // --- projects -------------------------------------------------------------------------------

    fun create(title: String, shape: Shape) {
        viewModelScope.launch {
            runCatching { store.create(title, shape) }
                .onSuccess { p ->
                    _open.value = setOf(Binder.DRAFT) + p.draft.children.filter { it.isFolder }.map { it.id }
                    _openId.value = p.id
                    p.draft.children.firstOrNull { it.isDocument }?.let { openDoc(it.id) }
                }
                .onFailure { say("Couldn't make the project: ${it.message}") }
        }
    }

    fun openProject(id: String) {
        flush()
        _find.value = null
        _doc.value = null
        _open.value = setOf(Binder.DRAFT)
        _openId.value = id
    }

    /** (3.0) Straight to a document, from Ask my tablet. */
    fun openAt(project: String, doc: String) {
        viewModelScope.launch {
            store.load()
            openProject(project)
            openDoc(doc)
        }
    }

    // --- (2.99) locked projects ------------------------------------------------------------------

    fun openLocked(id: String) {
        viewModelScope.launch { runCatching { store.bringOut(id) }.onSuccess { openProject(id) }.onFailure { say("It didn't open: ${it.message}") } }
    }

    fun lockProject() {
        val id = _openId.value ?: return
        closeProject()
        viewModelScope.launch { runCatching { store.lock(id) }.onSuccess { Locks.close(); say("Locked") }.onFailure { say("It couldn't be locked: ${it.message}") } }
    }

    fun unlockProject() {
        val id = _openId.value ?: return
        flush()
        viewModelScope.launch { runCatching { store.unlock(id) }.onSuccess { say("An ordinary project again") }.onFailure { say("The lock couldn't be taken off: ${it.message}") } }
    }

    fun lockNow() {
        closeProject()
        Locks.close()
    }

    /** What's typed reaches the store before it locks: after, the project can't be changed. */
    private val beforeClose = Locks.beforeClose { if (_openId.value?.let { Locks.isLocked(Locks.Kind.PROJECT, it) } == true) flush() }

    init {
        viewModelScope.launch {
            Locks.status.map { it.open }.distinctUntilChanged().collect { open ->
                if (!open && _openId.value?.let { Locks.isLocked(Locks.Kind.PROJECT, it) } == true) closeProject()
            }
        }
    }

    fun closeProject() {
        flush()
        _find.value = null
        _doc.value = null
        _openId.value = null
    }

    fun renameProject(title: String) = change { p -> Binder.cleanTitle(title).takeIf { it.isNotEmpty() }?.let { p.copy(title = it, updatedAt = now()) } ?: p }

    fun setPrivate(on: Boolean) = change { it.copy(private = on, updatedAt = now()) }

    fun deleteProject(id: String) {
        if (Locks.isLocked(Locks.Kind.PROJECT, id)) return say("Take the lock off first, then delete it.")
        if (_openId.value == id) closeProject()
        viewModelScope.launch { store.delete(id); say("Project deleted. It's kept for ${Binder.TRASH_DAYS} days under Recently deleted.") }
    }

    fun undeleteProject(id: String) {
        viewModelScope.launch { store.undelete(id) }
    }

    // --- the binder -----------------------------------------------------------------------------

    private fun now() = System.currentTimeMillis()

    private fun change(edit: (Project) -> Project) {
        val id = _openId.value ?: return
        viewModelScope.launch {
            runCatching { store.update(id, edit) }.onFailure { if (it !is CancellationException) say("Couldn't save the binder: ${it.message}") }
        }
    }

    fun toggleFolder(id: String) {
        _open.value = if (id in _open.value) _open.value - id else _open.value + id
    }

    /** A new document or folder beside (or inside) [near], opened when it's a document. */
    fun add(near: String, folder: Boolean) {
        val p = project.value ?: return
        val id = store.newId()
        val next = Binder.add(p, near, if (folder) BinderNode.FOLDER else BinderNode.DOC, id, "", now())
        if (next == null) {
            say("That can't go there: the binder is full, or it would be nested too deeply.")
            return
        }
        Binder.find(p, near)?.takeIf { it.isFolder }?.let { _open.value = _open.value + it.id }
        if (folder) _open.value = _open.value + id
        change { cur -> Binder.add(cur, near, if (folder) BinderNode.FOLDER else BinderNode.DOC, id, "", now()) ?: cur }
        if (!folder) openDoc(id)
    }

    fun rename(id: String, title: String) = change { Binder.rename(it, id, title, now()) }

    fun move(id: String, by: Int) = change { Binder.move(it, id, by, now()) }

    fun indent(id: String) = change { Binder.indent(it, id, now()) }

    fun outdent(id: String) = change { Binder.outdent(it, id, now()) }

    fun moveInto(id: String, folder: String) {
        _open.value = _open.value + folder
        change { Binder.moveInto(it, id, folder, now()) ?: it }
    }

    /** To the trash, with what's inside it; the editor closes it if it's open there. */
    fun trash(id: String) {
        val p = project.value ?: return
        val node = Binder.find(p, id) ?: return
        val open = _doc.value
        if (open != null && open.id in Binder.documents(node)) {
            flush()
            _doc.value = null
        }
        change { Binder.trash(it, id, now()) }
        say("“${node.title}” is in the trash for ${Binder.TRASH_DAYS} days.")
    }

    fun restore(id: String) = change { Binder.restore(it, id, now()) }

    fun emptyTrash() {
        val id = _openId.value ?: return
        viewModelScope.launch { store.emptyTrash(id) }
    }

    /**
     * A document's own notes, saved a moment after you stop typing, and (2.95.1) at once when
     * you leave ([flush]): leaving within that moment lost them.
     */
    fun setSynopsis(id: String, text: String) {
        val pid = _openId.value ?: return
        synopses[pid to id] = text
        synopsisSave?.cancel()
        synopsisSave = viewModelScope.launch {
            delay(SAVE_AFTER_MS)
            saveSynopses()
        }
    }

    /** Every document's notes not kept yet, written off the screen's own life. */
    private fun saveSynopses() {
        for (key in synopses.keys.toList()) {
            val (pid, id) = key
            store.updateLater(pid) { p ->
                // The newest as it's written; nothing when a later save has kept it already.
                val text = synopses[key] ?: return@updateLater p
                synopses.remove(key, text)
                Binder.setSynopsis(p, id, text, now())
            }
        }
    }

    // --- the document ---------------------------------------------------------------------------

    fun openDoc(id: String, then: (() -> Unit)? = null) {
        val pid = _openId.value ?: return
        if (_doc.value?.id == id) { then?.invoke(); return }
        flush()
        _snaps.value = emptyList()
        _snapView.value = null
        viewModelScope.launch {
            runCatching { store.text(pid, id) }
                .onSuccess { text ->
                    if (_openId.value == pid) {
                        _doc.value = OpenDoc(pid, id, text)
                        // (2.81) A jot opened isn't new any more.
                        change { Binder.seen(it, id) }
                        then?.invoke()
                    }
                }
                .onFailure { say(it.message ?: "Couldn't open it.") }
        }
    }

    fun closeDoc() {
        flush()
        _doc.value = null
    }

    /**
     * The editor changed: shown now, saved a moment after the last key. (2.95.1) False when the
     * change is refused (it would make the document longer than one can be), so the editor keeps
     * what it had: it showed the refused text, and every key after it was refused too, unsaved.
     */
    fun edit(text: String): Boolean {
        val d = _doc.value ?: return false
        if (text == d.text) return true
        // (2.95.1) Counted without copying the whole text into bytes on every key.
        if (!DocSize.fits(text, WritingStore.MAX_DOC_BYTES)) {
            say("This document is as long as one can be: start another for what comes next.")
            return false
        }
        _doc.value = d.copy(text = text, saved = false)
        if (_find.value?.query?.isNotEmpty() == true) research()
        saving?.cancel()
        saving = viewModelScope.launch {
            delay(SAVE_AFTER_MS)
            runCatching { store.saveText(d.project, d.id, text) }
                .onSuccess { _doc.value = _doc.value?.takeIf { it.id == d.id && it.text == text }?.copy(saved = true) ?: _doc.value }
                .onFailure { if (it !is CancellationException) say("Couldn't save: ${it.message}") }
        }
        return true
    }

    /** What's in the editor and (2.95.1) the documents' notes, saved now (off the screen's own life, so leaving can't lose them). */
    fun flush() {
        synopsisSave?.cancel()
        saveSynopses()
        val d = _doc.value ?: return
        saving?.cancel()
        if (!d.saved) {
            store.saveLater(d.project, d.id, d.text)
            _doc.value = d.copy(saved = true)
        }
    }

    // --- targets (2.75) --------------------------------------------------------------------------

    fun setTargets(t: Targets) = change { Binder.setTargets(it, t, now()) }

    fun setDocTarget(id: String, words: Int) = change { Binder.setTarget(it, id, words, now()) }

    // --- snapshots (2.75) ------------------------------------------------------------------------

    fun loadSnaps() {
        val d = _doc.value ?: return
        viewModelScope.launch {
            runCatching { store.snapshots(d.project, d.id) }.onSuccess { if (_doc.value?.id == d.id) _snaps.value = it }
        }
    }

    fun takeSnapshot(name: String) {
        val d = _doc.value ?: return
        viewModelScope.launch {
            runCatching { store.takeSnapshot(d.project, d.id, name, text = d.text) }
                .onSuccess { say("Snapshot taken."); loadSnaps() }
                .onFailure { say("Couldn't take a snapshot: ${it.message}") }
        }
    }

    fun readSnap(snap: Snap?) {
        val d = _doc.value ?: return
        if (snap == null) { _snapView.value = null; return }
        viewModelScope.launch {
            runCatching { store.snapshotText(d.project, d.id, snap.id) }
                .onSuccess { _snapView.value = SnapView(snap, it) }
                .onFailure { say(it.message ?: "Couldn't open it.") }
        }
    }

    /** [snap]'s text back in the document; what was there is kept as a snapshot first. */
    fun putBack(snap: Snap) {
        val d = _doc.value ?: return
        flush()
        viewModelScope.launch {
            runCatching { store.restoreSnapshot(d.project, d.id, snap.id, snap.name.ifBlank { when0(snap.at) }) }
                .onSuccess { back ->
                    if (_doc.value?.id == d.id) _doc.value = OpenDoc(d.project, d.id, back)
                    _snapView.value = null
                    say("Put back. What was there is a snapshot too.")
                    loadSnaps()
                }
                .onFailure { say("Couldn't put it back: ${it.message}") }
        }
    }

    fun deleteSnap(snap: Snap) {
        val d = _doc.value ?: return
        viewModelScope.launch {
            store.deleteSnapshot(d.project, d.id, snap.id)
            if (_snapView.value?.snap?.id == snap.id) _snapView.value = null
            loadSnaps()
        }
    }

    private fun when0(at: Long): String = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(at))

    // --- find and replace (2.75) -----------------------------------------------------------------

    fun openFind() {
        if (_find.value == null) _find.value = FindUi()
    }

    fun closeFind() {
        searching?.cancel()
        _find.value = null
    }

    /** New words or options: the search runs again a moment after you stop typing. */
    fun setFind(change: (FindUi) -> FindUi) {
        val f = _find.value ?: return
        val next = change(f).let { it.copy(query = it.query.take(Find.MAX_QUERY), with = it.with.take(Find.MAX_QUERY)) }
        val again = next.query != f.query || next.options != f.options || next.wholeProject != f.wholeProject
        _find.value = if (again) next.copy(doc = null, index = -1) else next
        if (again) research()
    }

    private fun research() {
        searching?.cancel()
        searching = viewModelScope.launch {
            delay(SEARCH_AFTER_MS)
            val f = _find.value ?: return@launch
            val p = project.value ?: return@launch
            if (f.query.isEmpty()) { _find.value = f.copy(hits = emptyList(), searching = false); return@launch }
            _find.value = f.copy(searching = true)
            val hits = search(p, f)
            _find.value = _find.value?.let { cur -> if (cur.query == f.query && cur.options == f.options && cur.wholeProject == f.wholeProject) cur.copy(hits = hits, searching = false) else cur }
        }
    }

    /** The documents in scope, in the binder's order (the open one as it is in the editor). */
    private fun scope(p: Project, f: FindUi): List<String> =
        if (f.wholeProject) p.roots.flatMap(Binder::documents) else listOfNotNull(_doc.value?.id)

    private suspend fun textOf(p: Project, id: String): String {
        val open = _doc.value
        return if (open != null && open.id == id && open.project == p.id) open.text else runCatching { store.text(p.id, id) }.getOrDefault("")
    }

    private suspend fun search(p: Project, f: FindUi): List<FindHit> {
        val out = ArrayList<FindHit>()
        var total = 0
        for (id in scope(p, f)) {
            if (total >= Find.MAX_MATCHES) break
            val n = Find.matches(textOf(p, id), f.query, f.options, Find.MAX_MATCHES - total).size
            if (n == 0) continue
            total += n
            val path = Binder.path(p, id)
            out += FindHit(id, path.lastOrNull()?.title ?: "Untitled", path.drop(1).dropLast(1).joinToString(" › ") { it.title }, n)
        }
        return out
    }

    /** The open document's matches, as its text is now. */
    fun liveMatches(): List<IntRange> {
        val f = _find.value ?: return emptyList()
        val d = _doc.value ?: return emptyList()
        return Find.matches(d.text, f.query, f.options)
    }

    /** The next match: in this document, then the next document with any (around to the first). */
    fun findNext() {
        val f = _find.value ?: return
        val d = _doc.value
        val here = liveMatches()
        if (d != null && f.doc == d.id && f.index + 1 < here.size) { _find.value = f.copy(index = f.index + 1); return }
        if (d != null && f.doc != d.id && here.isNotEmpty()) { _find.value = f.copy(doc = d.id, index = 0); return }
        val order = f.hits.map { it.doc }
        if (order.isEmpty()) return
        val after = d?.let { order.indexOf(it.id) } ?: -1
        val next = order[(after + 1) % order.size]
        goTo(next)
    }

    /** [doc] opened at its first match. */
    fun goTo(doc: String) {
        openDoc(doc) { _find.value = _find.value?.copy(doc = doc, index = 0) }
    }

    /** The match you're on replaced; the one after it becomes the one you're on. */
    fun replaceOne() {
        val f = _find.value ?: return
        val d = _doc.value ?: return
        val here = liveMatches()
        if (f.doc != d.id || f.index !in here.indices) { findNext(); return }
        edit(Find.replaceAt(d.text, here[f.index], f.with))
        val left = liveMatches().size
        _find.value = _find.value?.copy(index = if (left == 0) -1 else f.index.coerceAtMost(left - 1))
    }

    /** Every match in scope replaced, each changed document given a snapshot first. */
    fun replaceAll() {
        val f = _find.value ?: return
        val p = project.value ?: return
        if (f.query.isEmpty()) return
        flush()
        viewModelScope.launch {
            var count = 0
            var docs = 0
            runCatching {
                for (id in scope(p, f)) {
                    val old = textOf(p, id)
                    val (new, n) = Find.replaceAll(old, f.query, f.with, f.options)
                    if (n == 0) continue
                    if (!DocSize.fits(new, WritingStore.MAX_DOC_BYTES)) continue
                    store.takeSnapshot(p.id, id, "before Replace all (“${f.query.take(40)}”)", auto = true, text = old)
                    store.saveText(p.id, id, new)
                    if (_doc.value?.id == id) _doc.value = OpenDoc(p.id, id, new)
                    count += n
                    docs++
                }
            }.onFailure { say("Replace all stopped: ${it.message}") }
            if (count > 0) say("Replaced $count in $docs ${if (docs == 1) "document" else "documents"}. Each has a snapshot from before.")
            _find.value = _find.value?.copy(doc = null, index = -1)
            research()
            loadSnaps()
        }
    }

    // --- compile (2.78) --------------------------------------------------------------------------

    /** What Compile makes. */
    enum class BookFormat(val label: String, val mime: String, val extension: String) {
        DOCX("Word (.docx)", app.localmind.assistant.domain.write.Docx.MIME, "docx"),
        EPUB("EPUB", app.localmind.assistant.domain.write.Epub.MIME, "epub"),
        PDF("PDF", app.localmind.assistant.data.write.BookPdf.MIME, "pdf")
    }

    fun setCompile(s: app.localmind.assistant.domain.write.CompileSettings) = change { Binder.setCompile(it, s, now()) }

    /** The Draft ([whole]) or the open document, compiled as [format] into the file at [uri]. */
    fun compile(uri: Uri, whole: Boolean, format: BookFormat) {
        val p = project.value ?: return
        val d = _doc.value
        flush()
        viewModelScope.launch {
            runCatching {
                val book = if (whole) {
                    val ids = Binder.documents(p.draft)
                    val texts = ids.associateWith { textOf(p, it) }
                    app.localmind.assistant.domain.write.Books.fromDraft(p, p.compile) { texts[it].orEmpty() }
                } else {
                    val open = d ?: error("No document is open.")
                    val node = Binder.find(p, open.id) ?: error("That document has gone.")
                    app.localmind.assistant.domain.write.Books.fromDocument(node.title, open.text, p.compile)
                }
                val now = System.currentTimeMillis()
                when (format) {
                    BookFormat.DOCX -> { val bytes = app.localmind.assistant.domain.write.Docx.write(book, now); store.exportTo(uri) { it.write(bytes) } }
                    BookFormat.EPUB -> { val bytes = app.localmind.assistant.domain.write.Epub.write(book, p.id, now); store.exportTo(uri) { it.write(bytes) } }
                    BookFormat.PDF -> {
                        val faces = store.faces(book.face)
                        store.exportTo(uri) { app.localmind.assistant.data.write.BookPdf.write(book, it, faces) }
                    }
                }
                book.words
            }.onSuccess { say("Compiled ${it.grouped()} words as ${format.label}.") }.onFailure { say("Couldn't compile: ${it.message}") }
        }
    }

    /** A file name for [format] from the book's title. */
    fun compileName(whole: Boolean, format: BookFormat): String {
        val p = project.value ?: return "Write.${format.extension}"
        val title = p.compile.title.ifBlank { if (whole) p.title else _doc.value?.let { d -> Binder.find(p, d.id)?.title } ?: p.title }
        return Compile.fileName(title, plain = false).removeSuffix(".md") + "." + format.extension
    }

    // --- export (2.75) ---------------------------------------------------------------------------

    /** The Draft ([whole]) or the open document, written to the file at [uri]. */
    fun export(uri: Uri, whole: Boolean, o: Compile.Options) {
        val p = project.value ?: return
        val d = _doc.value
        flush()
        viewModelScope.launch {
            runCatching {
                val text = if (whole) {
                    val ids = Binder.documents(p.draft)
                    val texts = ids.associateWith { textOf(p, it) }
                    Compile.draft(p, o) { texts[it].orEmpty() }
                } else {
                    val open = d ?: error("No document is open.")
                    val node = Binder.find(p, open.id) ?: error("That document has gone.")
                    Compile.document(node.title, open.text, o)
                }
                store.exportTo(uri, text)
                Words.count(text)
            }.onSuccess { say("Exported ${it.grouped()} words.") }.onFailure { say("Couldn't export: ${it.message}") }
        }
    }

    override fun onCleared() {
        flush()
        beforeClose()
    }

    companion object {
        const val SAVE_AFTER_MS = 800L
        const val SEARCH_AFTER_MS = 250L
    }
}
