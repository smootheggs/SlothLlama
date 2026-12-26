package app.localmind.assistant.ui.code

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.code.CardState
import app.localmind.assistant.data.code.CodeProgress
import app.localmind.assistant.data.code.LessonProgress
import app.localmind.assistant.data.meaning.ChatBusy
import app.localmind.assistant.data.study.Grade
import app.localmind.assistant.domain.code.CodeHints
import app.localmind.assistant.domain.code.CodeLessons
import app.localmind.assistant.domain.inference.EngineRuntimeState
import app.localmind.assistant.domain.inference.GenerationEvent
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.assistant.domain.inference.LocalInferenceEngine
import app.localmind.assistant.domain.inference.RetrievedPassage
import app.localmind.assistant.data.code.CodeRepository
import app.localmind.assistant.domain.code.CodePack
import app.localmind.assistant.domain.code.CodeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

enum class CodeTab(val label: String) { TASK("Task"), CODE("Code"), TESTS("Tests") }

/** (2.71) The hints shown so far for the open exercise, one per rung. */
data class HintState(val shown: List<CodeHints.Hint> = emptyList(), val busy: Boolean = false, val exemplarShown: Boolean = false)

/** An exercise as it's open: its task text, your file, the tests, and the last results for it. */
data class OpenExercise(
    val exercise: CodePack.Exercise,
    val task: String,
    val tests: String,
    val example: String,
    val code: String,
    /** (2.71) The starting file, so a hint isn't refused for repeating what it already says. */
    val stub: String = "",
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
class CodeViewModel @Inject constructor(
    private val repo: CodeRepository,
    private val engine: LocalInferenceEngine
) : ViewModel() {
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

    private val _lessons = MutableStateFlow<CodeLessons.Lessons?>(null)
    val lessons: StateFlow<CodeLessons.Lessons?> = _lessons.asStateFlow()

    val lessonProgress: StateFlow<Map<String, LessonProgress>> =
        repo.lessonProgress.map { it[track].orEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val cards: StateFlow<Map<String, CardState>> =
        repo.cards.map { it[track].orEmpty() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** The lesson open (by concept), or null. */
    private val _lesson = MutableStateFlow<String?>(null)
    val lesson: StateFlow<String?> = _lesson.asStateFlow()

    private val _reviewing = MutableStateFlow(false)
    val reviewing: StateFlow<Boolean> = _reviewing.asStateFlow()

    private val _hints = MutableStateFlow(HintState())
    val hints: StateFlow<HintState> = _hints.asStateFlow()
    private var hinting: Job? = null

    init {
        viewModelScope.launch {
            _pack.value = runCatching { repo.pack(track) }.onFailure { say("The Python exercises didn't load: ${it.message}") }.getOrNull()
            _lessons.value = runCatching { repo.lessons(track) }.onFailure { say("The Python lessons didn't load: ${it.message}") }.getOrNull()
            _folderName.value = repo.folderName()
        }
    }

    // --- lessons -------------------------------------------------------------------------------

    fun openLesson(concept: String) {
        if (_lessons.value?.of(concept) != null) _lesson.value = concept
    }

    fun closeLesson() {
        _lesson.value = null
    }

    /** A step of the open lesson is done; once all four are, its cards join your deck. */
    fun stepDone(step: String) {
        val concept = _lesson.value ?: return
        viewModelScope.launch {
            runCatching {
                repo.markStep(track, concept, step)
                // The repository's own state: it's current as soon as the step is saved.
                if (repo.lessonProgress.value[track]?.get(concept)?.done == true) addLessonCards(concept)
            }.onFailure { say("Couldn't save the lesson: ${it.message}") }
        }
    }

    /** A prediction you got wrong becomes a card, to see again. */
    fun predicted(index: Int, right: Boolean) {
        val l = _lessons.value?.of(_lesson.value ?: return) ?: return
        if (!right) viewModelScope.launch { runCatching { repo.addCards(track, listOf(l.predictionCard(index).id)) } }
    }

    /** "Prove it": every prediction and the bug right, so the lesson counts as done. */
    fun proven() {
        val concept = _lesson.value ?: return
        viewModelScope.launch {
            runCatching {
                repo.markProven(track, concept)
                addLessonCards(concept)
            }.onSuccess { say("Proven: the lesson's cards are in your deck.") }
                .onFailure { say("Couldn't save the lesson: ${it.message}") }
        }
    }

    private suspend fun addLessonCards(concept: String) {
        val l = _lessons.value?.of(concept) ?: return
        repo.addCards(track, l.cards.map { it.id })
    }

    // --- code cards ----------------------------------------------------------------------------

    fun review(open: Boolean) {
        _reviewing.value = open
    }

    fun grade(id: String, grade: Grade) {
        viewModelScope.launch { runCatching { repo.review(track, id, grade) }.onFailure { say("Couldn't save the review: ${it.message}") } }
    }

    // --- hints ---------------------------------------------------------------------------------

    /** The next rung of the ladder for the open exercise: from the model if one is loaded, else a general hint. */
    fun nextHint() {
        val o = _open.value ?: return
        val h = _hints.value
        if (h.busy) return
        val rung = h.shown.lastOrNull()?.rung?.next ?: if (h.shown.isEmpty()) CodeHints.Rung.NUDGE else return
        val idea = _lessons.value?.of(o.exercise.concept)?.idea
        _hints.value = h.copy(busy = true)
        hinting = viewModelScope.launch {
            val fromModel = runCatching { ask(rung, o) }.getOrNull()?.let { CodeHints.accept(rung, it, o.example, o.code, o.stub) }
            val hint = CodeHints.Hint(rung, fromModel ?: CodeHints.general(rung, o.result, idea), general = fromModel == null)
            _hints.value = _hints.value.let { it.copy(shown = it.shown + hint, busy = false) }
        }
    }

    /** One way to write it, asked for outright: shown, and the exercise remembers you looked. */
    fun showExemplar() {
        val o = _open.value ?: return
        _hints.value = _hints.value.copy(exemplarShown = true)
        viewModelScope.launch { runCatching { repo.markPeeked(track, o.exercise.slug) } }
    }

    private suspend fun ask(rung: CodeHints.Rung, o: OpenExercise): String? {
        val ready = engine.runtimeState.value as? EngineRuntimeState.Ready ?: return null
        if (ChatBusy.replying.value) return null
        val passages = CodeHints.data(o.task, o.code, o.result).mapIndexed { i, (title, text) ->
            RetrievedPassage("code-hint-$i", "learn-code", title, title, "Learn › Code", null, "", text, 1f)
        }
        val request = GenerationRequest(
            conversationId = HINT_CONVERSATION,
            modelId = ready.modelName,
            personaSystemInstruction = CodeHints.SYSTEM,
            conversationSummary = null,
            recentMessages = emptyList(),
            retrievedPassages = passages,
            userMemories = emptyList(),
            userPrompt = CodeHints.request(rung),
            temperature = 0.3f,
            maxOutputTokens = HINT_TOKENS,
            allowThinking = false,
            outsideText = true
        )
        var text: String? = null
        var finished = false
        ChatBusy.begin()
        try {
            withTimeoutOrNull(HINT_TIMEOUT_MS) {
                engine.generate(request).collect { ev -> if (ev is GenerationEvent.Completed) text = ev.fullText }
            }
            finished = true
        } finally {
            if (!finished) withContext(NonCancellable) { runCatching { engine.cancelGeneration() } }
            ChatBusy.end()
        }
        return text
    }

    private fun stopHints() {
        hinting?.cancel()
        _hints.value = HintState()
    }

    fun openExercise(slug: String) {
        val e = _pack.value?.exercise(slug) ?: return
        viewModelScope.launch {
            try {
                val docs = e.files.docs.mapNotNull { name -> runCatching { repo.file(track, e, name) }.getOrNull() }
                val code = repo.draft(track, e)
                stopHints()
                _open.value = OpenExercise(
                    stub = repo.file(track, e, e.files.solution),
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
        stopHints()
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
        const val HINT_TOKENS = 220
        const val HINT_TIMEOUT_MS = 90_000L
        /** Not a real chat: keeps hints out of every chat's prompt cache. */
        const val HINT_CONVERSATION = "slothllama-code-hint"
    }
}
