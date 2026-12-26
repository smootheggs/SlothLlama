package app.localmind.assistant.ui.code

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.code.CodeProgress
import app.localmind.assistant.data.code.CodeRepository
import app.localmind.assistant.domain.code.CodePack
import app.localmind.assistant.domain.code.CodeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CodeTab(val label: String) { TASK("Task"), CODE("Code"), TESTS("Tests") }

/** An exercise as it's open: its task text, your file, the tests, and the last results for it. */
data class OpenExercise(
    val exercise: CodePack.Exercise,
    val task: String,
    val tests: String,
    val example: String,
    val code: String,
    val result: CodeResult.Result? = null,
    /** The result is for another version of your file than the one in the editor. */
    val resultIsOlder: Boolean = false,
    val command: String? = null
)

/**
 * (2.70) Learn › Code: the Python track's exercises, your file for each, and sending it to Termux
 * to be tested. SlothLlama shows and keeps; Termux (slothcode) runs.
 */
@HiltViewModel
class CodeViewModel @Inject constructor(private val repo: CodeRepository) : ViewModel() {
    val track = "python"

    private val _pack = MutableStateFlow<CodePack.Pack?>(null)
    val pack: StateFlow<CodePack.Pack?> = _pack.asStateFlow()

    private val _open = MutableStateFlow<OpenExercise?>(null)
    val open: StateFlow<OpenExercise?> = _open.asStateFlow()

    private val _tab = MutableStateFlow(CodeTab.TASK)
    val tab: StateFlow<CodeTab> = _tab.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _folderName = MutableStateFlow<String?>(null)
    val folderName: StateFlow<String?> = _folderName.asStateFlow()

    val folder: StateFlow<Uri?> = repo.folder

    val progress: StateFlow<Map<String, CodeProgress>> =
        repo.progress.map { it[track].orEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private var saving: Job? = null

    init {
        viewModelScope.launch {
            _pack.value = runCatching { repo.pack(track) }.onFailure { say("The Python exercises didn't load: ${it.message}") }.getOrNull()
            _folderName.value = repo.folderName()
        }
    }

    fun openExercise(slug: String) {
        val e = _pack.value?.exercise(slug) ?: return
        viewModelScope.launch {
            try {
                val docs = e.files.docs.mapNotNull { name -> runCatching { repo.file(track, e, name) }.getOrNull() }
                val code = repo.draft(track, e)
                _open.value = OpenExercise(
                    exercise = e,
                    task = docs.joinToString("\n\n"),
                    tests = repo.file(track, e, e.files.test),
                    example = repo.file(track, e, e.files.example),
                    code = code
                )
                // A new exercise opens on its task; one you've started, on your code.
                _tab.value = if (progress.value[slug]?.started == true) CodeTab.CODE else CodeTab.TASK
                refresh()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                say("Couldn't open ${e.slug}: ${t.message}")
            }
        }
    }

    fun close() {
        flush()
        _open.value = null
    }

    fun pick(tab: CodeTab) {
        _tab.value = tab
        if (tab == CodeTab.TESTS) refresh()
    }

    /** The editor changed: kept in memory now, saved a moment after you stop typing. */
    fun edit(text: String) {
        val o = _open.value ?: return
        if (text == o.code) return
        _open.value = o.copy(code = text, resultIsOlder = o.result?.let { isOlder(it, text) } ?: false)
        saving?.cancel()
        saving = viewModelScope.launch {
            delay(SAVE_AFTER_MS)
            save(o.exercise, text)
        }
    }

    private fun flush() {
        val o = _open.value ?: return
        saving?.cancel()
        repo.saveLater(track, o.exercise, o.code)
    }

    private suspend fun save(e: CodePack.Exercise, text: String) {
        runCatching { repo.saveDraft(track, e, text) }.onFailure { if (it !is CancellationException) say("Couldn't save: ${it.message}") }
    }

    fun reset() {
        val o = _open.value ?: return
        saving?.cancel()
        viewModelScope.launch {
            runCatching { repo.reset(track, o.exercise) }
                .onSuccess { _open.value = o.copy(code = it, resultIsOlder = o.result?.let { r -> isOlder(r, it) } ?: false, command = null) }
                .onFailure { say("Couldn't reset: ${it.message}") }
        }
    }

    fun setFolder(uri: Uri) {
        runCatching { repo.setFolder(uri) }.onFailure { say("Couldn't use that folder: ${it.message}"); return }
        viewModelScope.launch {
            val name = repo.folderName()
            _folderName.value = name
            if (name != "SlothCode") say("slothcode looks in Documents/SlothCode. This folder is \"$name\", so Termux won't find your files there.")
        }
    }

    /** Your file into the shared folder, and the command that tests it (for the clipboard). */
    fun send(onCommand: (String) -> Unit) {
        val o = _open.value ?: return
        saving?.cancel()
        viewModelScope.launch {
            runCatching { repo.send(track, o.exercise, o.code) }
                .onSuccess { cmd -> _open.value = _open.value?.copy(command = cmd); onCommand(cmd) }
                .onFailure { if (it !is CancellationException) say(it.message ?: "Couldn't send the file.") }
        }
    }

    /** Read the results again (on opening the Tests tab and on coming back from Termux). */
    fun refresh() {
        val o = _open.value ?: return
        viewModelScope.launch {
            val r = repo.result(track, o.exercise)
            _open.value = _open.value?.takeIf { it.exercise.slug == o.exercise.slug }?.let { cur ->
                cur.copy(result = r, resultIsOlder = r?.let { isOlder(it, cur.code) } ?: false)
            }
        }
    }

    private fun isOlder(r: CodeResult.Result, code: String) = r.sha256 != CodePack.sha256(code.toByteArray(Charsets.UTF_8))

    fun say(text: String?) {
        _message.value = text
    }

    override fun onCleared() {
        flush()
    }

    companion object {
        const val SAVE_AFTER_MS = 800L
    }
}
