package app.localmind.assistant.ui.ask

import app.localmind.assistant.data.files.yourPrefs
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.ask.AskInbox
import app.localmind.assistant.data.ask.LaunchRequest
import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.persona.PersonaModelStore
import app.localmind.assistant.data.persona.PersonaRepository
import app.localmind.assistant.domain.ask.AskPeople
import app.localmind.assistant.domain.attachments.Attachments
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.inference.GenerationEvent
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.assistant.domain.inference.LocalInferenceEngine
import app.localmind.assistant.domain.inference.PromptTurn
import app.localmind.assistant.domain.model.MessageRole
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.domain.persona.Persona
import app.localmind.assistant.domain.reading.Passages
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One question asked in the sheet (or the pane beside a text), and its answer so far. */
data class AskTurn(val question: String, val answer: String, val badge: String, val name: String)

data class AskState(
    /** The persona who answers next. */
    val selected: String = BuiltInPersonas.GENERAL_ASSISTANT.id,
    /** The faces in the row, in order (More lists everyone). */
    val row: List<String> = emptyList(),
    /** Questions and answers about the text open on a reading screen. */
    val turns: List<AskTurn> = emptyList(),
    /** The text being read in (a reading screen's text can take a moment). */
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null
)

/**
 * (2.1) One Ask for the whole app. Every screen hands over what it would ask about (an
 * [AskSubject]); the sheet shows who can answer, remembers who you picked on that kind of screen,
 * and either answers here, beside the text on a reading screen, or opens a chat with the
 * question already sent.
 *
 * On a reading screen the text goes in as an attached document, marked as reference material
 * that's never to be obeyed (as in a chat), and only your question is an instruction. A long
 * text sends its opening and the passages that match the question ([Passages]), so a 40-page
 * paper isn't cut to its first pages. Nothing here is kept: "Continue in a chat" takes it to Chats.
 */
@HiltViewModel
class AskViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val engine: LocalInferenceEngine,
    private val personaModels: PersonaModelStore,
    private val personaRepository: PersonaRepository,
    private val attachments: AttachmentStore,
    private val askInbox: AskInbox
) : ViewModel() {

    private val prefs = context.yourPrefs(PREFS)

    /** Everyone who can answer: the built-in personas and your own. */
    val personas: StateFlow<List<Persona>> = personaRepository.personas
        .stateIn(viewModelScope, SharingStarted.Eagerly, BuiltInPersonas.all)

    private val _state = MutableStateFlow(AskState())
    val state: StateFlow<AskState> = _state.asStateFlow()

    private var subject: AskSubject? = null
    private var textKey: String? = null
    private var title = ""
    private var text = ""
    private var job: Job? = null
    private var loadJob: Job? = null

    /** The sheet (or pane) is showing [s]: who's offered, who's selected, and the text to read. */
    fun open(s: AskSubject) {
        subject = s
        val known = personas.value.map { it.id }.toSet()
        val general = BuiltInPersonas.GENERAL_ASSISTANT.id
        val last = prefs.getString(LAST + s.place, null)
        _state.update {
            it.copy(
                selected = AskPeople.selected(s.suggested, last, general, known),
                row = AskPeople.row(s.suggested, last, recent(), general, known),
                error = null
            )
        }
        val here = s.here ?: return
        if (here.key == textKey) return
        // A different text: start afresh, and stop an answer about the last one.
        stop()
        textKey = here.key
        title = here.title
        text = ""
        _state.update { it.copy(turns = emptyList(), loading = true) }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val loaded = runCatching { here.load() }
                .onFailure { if (it is CancellationException) throw it }
                .getOrDefault("")
            // The page's folded lines (links, dates, captions) aren't part of what's asked about.
            text = Editions.withoutAsides(loaded).trim()
            _state.update {
                it.copy(loading = false, error = if (text.isBlank()) "There's no text to ask about here yet." else null)
            }
        }
    }

    /** [id] answers from now on, here and next time on this kind of screen. */
    fun pick(id: String) {
        val s = subject ?: return
        _state.update { it.copy(selected = id, row = if (id in it.row) it.row else (it.row + id).takeLast(AskPeople.SHOWN + 1)) }
        remember(s, id)
    }

    /**
     * Asks [question] ([label]: a quick ask's name, shown instead of its long prompt). On a reading
     * screen the answer comes here; elsewhere a chat opens with the question sent. Returns true
     * when the sheet should close.
     */
    fun ask(question: String, label: String? = null): Boolean {
        val s = subject ?: return false
        val q = question.trim().take(MAX_QUESTION)
        val chosen = _state.value.selected
        remember(s, chosen)
        if (s.here == null) {
            s.toChat?.invoke(chosen, q)
            return true
        }
        val st = _state.value
        if (q.isEmpty() || st.busy || st.loading || text.isBlank()) return false
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch { answerHere(q, label ?: q, chosen) }
        return false
    }

    private suspend fun answerHere(q: String, shown: String, personaId: String) {
        val persona = personaRepository.byId(personaId)
        // Earlier questions and answers about this text; the text itself goes with each question.
        val history = _state.value.turns.takeLast(HISTORY_TURNS).filter { it.answer.isNotBlank() }.flatMap {
            listOf(PromptTurn(MessageRole.USER.name, it.question), PromptTurn(MessageRole.ASSISTANT.name, it.answer))
        }
        val document = attachments.textDocument(title, Passages.pick(text, q, TEXT_TOKENS))
        val request = GenerationRequest(
            conversationId = CONVERSATION,
            modelId = personaModels.fileFor(persona.id).orEmpty(),
            personaSystemInstruction = persona.systemInstruction,
            conversationSummary = null,
            recentMessages = history,
            retrievedPassages = emptyList(),
            userMemories = emptyList(),
            userPrompt = Attachments.compose(q, photo = null, document = document),
            temperature = persona.temperature,
            maxOutputTokens = persona.maxOutputTokens
        )
        _state.update { it.copy(turns = it.turns + AskTurn(shown, "", persona.badge, persona.name)) }
        job = viewModelScope.launch {
            try {
                engine.generate(request).collect { event ->
                    when (event) {
                        is GenerationEvent.TokenDelta -> answer { it + event.textDelta }
                        is GenerationEvent.Completed -> answer { event.fullText.ifBlank { it } }
                        is GenerationEvent.Error -> _state.update { it.copy(error = event.userMessage) }
                        else -> Unit
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(error = e.message ?: "The model couldn't answer.") }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun answer(change: (String) -> String) = _state.update { s ->
        val last = s.turns.lastOrNull() ?: return@update s
        s.copy(turns = s.turns.dropLast(1) + last.copy(answer = change(last.answer)))
    }

    fun stop() {
        if (job?.isActive == true) {
            viewModelScope.launch { engine.cancelGeneration() }
        }
    }

    /** Opens a chat with the text attached and the last question in the box, to carry on there. */
    fun continueInChat() {
        if (text.isBlank()) return
        val s = _state.value
        val last = s.turns.lastOrNull()?.question.orEmpty()
        askInbox.post(
            LaunchRequest.Shared(
                prompt = last,
                document = attachments.textDocument(title, Passages.pick(text, last, TEXT_TOKENS)),
                personaId = s.selected
            )
        )
    }

    private fun remember(s: AskSubject, id: String) {
        prefs.edit()
            .putString(LAST + s.place, id)
            .putString(RECENT_KEY, AskPeople.picked(recent(), id).joinToString(","))
            .apply()
    }

    private fun recent(): List<String> =
        prefs.getString(RECENT_KEY, "").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    override fun onCleared() {
        stop()
        super.onCleared()
    }

    private companion object {
        const val PREFS = "ask"
        const val LAST = "last:"
        const val RECENT_KEY = "recent"
        const val CONVERSATION = "ask-sheet"
        const val MAX_QUESTION = 2_000
        /** Earlier questions carried along: enough to follow up, little enough to leave the text room. */
        const val HISTORY_TURNS = 2
        /** The text sent with a question: under the attachment's own limit, so nothing is cut blindly. */
        const val TEXT_TOKENS = 2_400
    }
}
