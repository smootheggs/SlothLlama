package app.localmind.assistant.ui.write

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.write.WritingStore
import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.BinderNode
import app.localmind.assistant.domain.write.Project
import app.localmind.assistant.domain.write.Shape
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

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
class WritingViewModel @Inject constructor(private val store: WritingStore) : ViewModel() {
    /** Projects not deleted, last changed first. */
    val projects: StateFlow<List<Project>> =
        store.projects.map { all -> all.filter { it.deletedAt == 0L } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Deleted projects, still kept. */
    val deleted: StateFlow<List<Project>> =
        store.projects.map { all -> all.filter { it.deletedAt > 0L }.sortedByDescending { it.deletedAt } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _openId = MutableStateFlow<String?>(null)

    /** The open project, as the store has it now. */
    val project: StateFlow<Project?> =
        combine(store.projects, _openId) { all, id -> id?.let { i -> all.firstOrNull { it.id == i && it.deletedAt == 0L } } }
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

    init {
        viewModelScope.launch { runCatching { store.load() }.onFailure { say("Writing didn't load: ${it.message}") } }
    }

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
        _doc.value = null
        _open.value = setOf(Binder.DRAFT)
        _openId.value = id
    }

    fun closeProject() {
        flush()
        _doc.value = null
        _openId.value = null
    }

    fun renameProject(title: String) = change { p -> Binder.cleanTitle(title).takeIf { it.isNotEmpty() }?.let { p.copy(title = it, updatedAt = now()) } ?: p }

    fun setPrivate(on: Boolean) = change { it.copy(private = on, updatedAt = now()) }

    fun deleteProject(id: String) {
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

    /** A document's own notes, saved a moment after you stop typing. */
    fun setSynopsis(id: String, text: String) {
        val pid = _openId.value ?: return
        synopsisSave?.cancel()
        synopsisSave = viewModelScope.launch {
            delay(SAVE_AFTER_MS)
            store.update(pid) { Binder.setSynopsis(it, id, text, now()) }
        }
    }

    // --- the document ---------------------------------------------------------------------------

    fun openDoc(id: String) {
        val pid = _openId.value ?: return
        if (_doc.value?.id == id) return
        flush()
        viewModelScope.launch {
            runCatching { store.text(pid, id) }
                .onSuccess { text -> if (_openId.value == pid) _doc.value = OpenDoc(pid, id, text) }
                .onFailure { say(it.message ?: "Couldn't open it.") }
        }
    }

    fun closeDoc() {
        flush()
        _doc.value = null
    }

    /** The editor changed: shown now, saved a moment after the last key. */
    fun edit(text: String) {
        val d = _doc.value ?: return
        if (text == d.text) return
        if (text.toByteArray(Charsets.UTF_8).size > WritingStore.MAX_DOC_BYTES) {
            say("This document is as long as one can be: start another for what comes next.")
            return
        }
        _doc.value = d.copy(text = text, saved = false)
        saving?.cancel()
        saving = viewModelScope.launch {
            delay(SAVE_AFTER_MS)
            runCatching { store.saveText(d.project, d.id, text) }
                .onSuccess { _doc.value = _doc.value?.takeIf { it.id == d.id && it.text == text }?.copy(saved = true) ?: _doc.value }
                .onFailure { if (it !is CancellationException) say("Couldn't save: ${it.message}") }
        }
    }

    /** What's in the editor, saved now (off the screen's own life, so leaving can't lose it). */
    fun flush() {
        val d = _doc.value ?: return
        saving?.cancel()
        if (!d.saved) {
            store.saveLater(d.project, d.id, d.text)
            _doc.value = d.copy(saved = true)
        }
    }

    override fun onCleared() {
        flush()
    }

    companion object {
        const val SAVE_AFTER_MS = 800L
    }
}
