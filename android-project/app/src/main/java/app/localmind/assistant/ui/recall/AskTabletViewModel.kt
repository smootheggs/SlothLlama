package app.localmind.assistant.ui.recall

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.ask.AskInbox
import app.localmind.assistant.data.ask.LaunchRequest
import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.yourPrefs
import app.localmind.assistant.data.meaning.ChatBusy
import app.localmind.assistant.data.meaning.MeaningModel
import app.localmind.assistant.data.meaning.MeaningModelState
import app.localmind.assistant.data.recall.RecallIndex
import app.localmind.assistant.data.recall.RecallState
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.attachments.Attachments
import app.localmind.assistant.domain.inference.GenerationEvent
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.assistant.domain.inference.LocalInferenceEngine
import app.localmind.assistant.domain.inference.PromptTurn
import app.localmind.assistant.domain.library.CitedLines
import app.localmind.assistant.domain.model.MessageRole
import app.localmind.assistant.domain.recall.Recall
import app.localmind.assistant.domain.recall.RecallPlace
import app.localmind.assistant.domain.recall.RecallRef
import app.localmind.assistant.domain.recall.Recalled
import app.localmind.assistant.domain.search.SearchRules
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One question, what was found for it, and the answer so far. */
data class AskedTurn(
    val question: String,
    val place: RecallPlace?,
    val step: Step = Step.LOOKING,
    val sources: List<Recalled> = emptyList(),
    val answer: String = "",
    /** The answer's cited lines held to their passages, once it's finished. */
    val checked: List<CitedLines.Checked> = emptyList(),
    val error: String? = null,
    val savedAs: String? = null
) {
    enum class Step { LOOKING, WRITING, DONE, NOTHING }
    val busy: Boolean get() = step == Step.LOOKING || step == Step.WRITING
}

/**
 * (3.0) Ask my tablet. A question is looked up first ([RecallIndex]), and what's found shows at once; then
 * the model answers from those passages alone, with no tools, and its cited lines are checked against
 * them. With nothing found the model isn't asked: it would only guess. Nothing here is kept unless you
 * save it as a note or carry it on in a chat.
 */
@HiltViewModel
class AskTabletViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val index: RecallIndex,
    private val engine: LocalInferenceEngine,
    private val notes: NotesStore,
    private val attachments: AttachmentStore,
    private val askInbox: AskInbox,
    meaning: MeaningModel
) : ViewModel() {
    private val prefs = context.yourPrefs("recall")

    val held: StateFlow<RecallState> = index.state

    /** Whether it can find by meaning as well as by words. */
    val byMeaning: StateFlow<Boolean> = meaning.state.map { it is MeaningModelState.Ready }
        .stateIn(viewModelScope, SharingStarted.Eagerly, meaning.state.value is MeaningModelState.Ready)

    private val _turns = MutableStateFlow<List<AskedTurn>>(emptyList())
    val turns: StateFlow<List<AskedTurn>> = _turns.asStateFlow()

    private val _place = MutableStateFlow<RecallPlace?>(null)
    /** Where the next question looks; null is everywhere. */
    val place: StateFlow<RecallPlace?> = _place.asStateFlow()

    private val _recent = MutableStateFlow(prefs.getString(RECENT, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty())
    val recent: StateFlow<List<String>> = _recent.asStateFlow()

    private var job: Job? = null

    init {
        // An answer that drew on something you've locked since goes with it.
        viewModelScope.launch {
            Locks.status.map { s -> s.items.map { it.kind to it.id }.toSet() }.distinctUntilChanged().collect { locked ->
                _turns.update { all -> all.filterNot { t -> !t.busy && t.sources.any { it.ref.lockedIn(locked) } } }
            }
        }
    }

    private fun RecallRef.lockedIn(locked: Set<Pair<Locks.Kind, String>>) = when (this) {
        is RecallRef.OfNote -> (Locks.Kind.NOTE to id) in locked
        is RecallRef.OfChat -> (Locks.Kind.CHAT to id) in locked
        is RecallRef.OfDraft -> (Locks.Kind.PROJECT to project) in locked
        else -> false
    }

    /** The page is open: what changed since last time is read now, so the first question needn't wait for it. */
    fun opened() {
        viewModelScope.launch {
            runCatching { index.refresh() }.onFailure { if (it is CancellationException) throw it; Log.w(TAG, "The index couldn't be brought up to date", it) }
        }
    }

    fun look(place: RecallPlace?) { _place.value = place }

    fun setOn(place: RecallPlace, on: Boolean) {
        if (!on && _place.value == place) _place.value = null
        viewModelScope.launch { index.setOn(place, on) }
    }

    fun ask(text: String) {
        val q = text.trim().take(MAX_QUESTION)
        if (q.isEmpty() || _turns.value.lastOrNull()?.busy == true) return
        val before = _turns.value.lastOrNull { it.step == AskedTurn.Step.DONE }
        val history = _turns.value.filter { it.step == AskedTurn.Step.DONE && it.answer.isNotBlank() }.takeLast(HISTORY)
        val where = _place.value
        keepRecent(q)
        _turns.update { (it + AskedTurn(q, where)).takeLast(MAX_TURNS) }
        job = viewModelScope.launch {
            try {
                val found = index.find(Recall.lookFor(q, before?.question), where)
                if (found.isEmpty()) return@launch last { it.copy(step = AskedTurn.Step.NOTHING) }
                last { it.copy(step = AskedTurn.Step.WRITING, sources = found) }
                answer(q, found, history)
            } catch (e: CancellationException) {
                last { it.copy(step = if (it.sources.isEmpty()) AskedTurn.Step.NOTHING else AskedTurn.Step.DONE, error = "Stopped.") }
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "The question couldn't be answered", e)
                last { it.copy(step = AskedTurn.Step.DONE, error = e.message ?: "That didn't work.") }
            }
        }
    }

    private suspend fun answer(q: String, found: List<Recalled>, history: List<AskedTurn>) {
        val passages = Recall.passages(found)
        val request = GenerationRequest(
            conversationId = CONVERSATION,
            modelId = "",
            personaSystemInstruction = Recall.INSTRUCTION,
            conversationSummary = null,
            // An earlier answer's [1] isn't this one's: its numbers are left out.
            recentMessages = history.flatMap { listOf(PromptTurn(MessageRole.USER.name, it.question), PromptTurn(MessageRole.ASSISTANT.name, it.answer.replace(CITE, ""))) },
            retrievedPassages = emptyList(),
            userMemories = emptyList(),
            userPrompt = Attachments.compose(q, photo = null, document = null, library = passages),
            temperature = 0.2f,
            maxOutputTokens = MAX_ANSWER,
            outsideText = true
        )
        ChatBusy.begin()
        try {
            engine.generate(request).collect { e ->
                when (e) {
                    is GenerationEvent.TokenDelta -> last { it.copy(answer = it.answer + e.textDelta) }
                    is GenerationEvent.Completed -> last { it.copy(answer = e.fullText.ifBlank { it.answer }) }
                    is GenerationEvent.Error -> last { it.copy(error = e.userMessage) }
                    else -> Unit
                }
            }
        } finally {
            ChatBusy.end()
        }
        last { t -> t.copy(step = AskedTurn.Step.DONE, answer = t.answer.trim(), checked = CitedLines.check(t.answer.trim(), passages.map { it.text })) }
    }

    private fun last(change: (AskedTurn) -> AskedTurn) = _turns.update { if (it.isEmpty()) it else it.dropLast(1) + change(it.last()) }

    fun stop() {
        viewModelScope.launch { runCatching { engine.cancelGeneration() } }
        job?.cancel()
    }

    /** Starts over: the questions here are put away. */
    fun clear() {
        if (_turns.value.lastOrNull()?.busy == true) stop()
        _turns.value = emptyList()
    }

    /** The answer with what it came from, as a note of yours. One that drew on outside text stays marked so. */
    fun saveAsNote(turn: AskedTurn) {
        val n = notes.add(Recall.asNote(turn.question, turn.answer, turn.sources), outside = turn.sources.any { it.outside })
        _turns.update { all -> all.map { if (it === turn) it.copy(savedAs = n.id) else it } }
    }

    /** On to a chat, with the question, the answer and the passages attached. */
    fun carryOn(turn: AskedTurn) {
        val text = buildString {
            append(Recall.asNote(turn.question, turn.answer, emptyList())).append("\n\n")
            turn.sources.forEachIndexed { i, s -> append("[").append(i + 1).append("] ").append(s.title).append("\n").append(s.text).append("\n\n") }
        }
        askInbox.post(LaunchRequest.Shared(prompt = "", document = attachments.textDocument("What my tablet found", text, own = turn.sources.none { it.outside || it.reply })))
    }

    private fun keepRecent(q: String) {
        _recent.value = SearchRules.remember(_recent.value, q.replace('\n', ' '))
        prefs.edit().putString(RECENT, _recent.value.joinToString("\n")).apply()
    }

    fun clearRecent() {
        _recent.value = emptyList()
        prefs.edit().remove(RECENT).apply()
    }

    override fun onCleared() {
        if (_turns.value.lastOrNull()?.busy == true) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { runCatching { engine.cancelGeneration() } }
        super.onCleared()
    }

    private companion object {
        const val TAG = "AskTablet"
        const val CONVERSATION = "ask-tablet"
        const val RECENT = "recent"
        const val MAX_QUESTION = 1_000
        const val MAX_ANSWER = 700
        const val HISTORY = 1
        const val MAX_TURNS = 20
        val CITE = Regex("\\s?\\[\\d{1,2}]")
    }
}
