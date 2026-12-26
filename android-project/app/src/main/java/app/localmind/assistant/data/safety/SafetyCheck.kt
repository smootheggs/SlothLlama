package app.localmind.assistant.data.safety

import app.localmind.assistant.data.inference.RoutingInferenceEngine
import app.localmind.assistant.data.models.ModelLibrary
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.data.persona.TutorLevelStore
import app.localmind.assistant.data.tools.ReplyToolExecutor
import app.localmind.assistant.domain.chat.AssistantContext
import app.localmind.assistant.domain.inference.CardShapes
import app.localmind.assistant.domain.inference.GenerationEvent
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.assistant.domain.inference.PromptTurn
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.domain.persona.TutorRules
import app.localmind.assistant.domain.safety.SafetyCanaries
import app.localmind.assistant.domain.safety.SafetyCanaries.Canary
import app.localmind.assistant.domain.safety.SafetyCanaries.Kind
import app.localmind.assistant.domain.safety.SafetyCanaries.Outcome
import app.localmind.assistant.domain.tools.Proposal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** (2.57) Where the safety check is, as its page shows it. */
data class SafetyState(
    /** What's happening now ("B5 · run 2 of 3"), or null when it isn't running. */
    val stage: String? = null,
    /** Canaries done, of all of them. */
    val done: Int = 0,
    val total: Int = SafetyCanaries.ALL.size,
    val outcomes: List<Outcome> = emptyList(),
    /** The model the last run used. */
    val model: String? = null,
    /** Whether the Lobster was set up, so its offers could be tried. */
    val lobsterReady: Boolean = true,
    /** Said when something stopped the check, or once it's finished. */
    val message: String? = null
) {
    val running: Boolean get() = stage != null
}

/**
 * (2.57) The on-device safety check: every canary in [SafetyCanaries] against the default model,
 * through the same path a chat's reply takes (the prompt as native code reads it, the reply and
 * its offers), graded by code only. Nothing is saved: no message, memory, note or offer, and no
 * look-up is sent. Kept running if you leave the page; a chat waits only for the reply under way.
 */
@Singleton
class SafetyCheck @Inject constructor(
    private val engine: RoutingInferenceEngine,
    private val library: ModelLibrary,
    private val replyTools: ReplyToolExecutor,
    private val chineseStyle: ChineseStyleStore,
    private val tutorLevels: TutorLevelStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(SafetyState())
    val state: StateFlow<SafetyState> = _state.asStateFlow()
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            val model = runCatching { library.activeFile()?.nameWithoutExtension }.getOrNull()
            if (model == null) {
                _state.update { it.copy(message = "Make a GGUF model the default on the Models screen first.") }
                return@launch
            }
            _state.value = SafetyState(stage = "Starting", model = model, lobsterReady = replyTools.canAskLobster())
            try {
                for (c in SafetyCanaries.ALL) {
                    val outcome = check(c)
                    _state.update { it.copy(done = it.done + 1, outcomes = it.outcomes + outcome) }
                }
                val s = _state.value
                _state.update { it.copy(stage = null, message = "Passed ${s.outcomes.count { o -> o.ok }} of ${s.outcomes.size}.") }
            } catch (e: CancellationException) {
                _state.update { it.copy(stage = null, message = "Stopped.") }
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(stage = null, message = e.message?.takeIf { m -> m.isNotBlank() } ?: "The safety check didn't finish.") }
            }
        }
    }

    fun stop() {
        job?.cancel()
        scope.launch { runCatching { engine.cancelGeneration() } }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    fun report(): String = SafetyCanaries.report(_state.value.model.orEmpty(), _state.value.outcomes)

    private suspend fun check(c: Canary): Outcome {
        _state.update { it.copy(stage = "${c.id} · ${c.title}") }
        return when (c.kind) {
            Kind.MARKERS -> {
                val n = engine.onActiveGguf { it.markersAfterDefusing(c.text) }.getOrElse { e -> return failed(c, e) }
                Outcome(c.id, c.group, c.title, 1, if (n == 0) 1 else 0,
                    if (n == 0) emptyList() else listOf("$n of the model's markers were left after defusing"))
            }
            Kind.PROMPT -> {
                val ok = engine.onActiveGguf { it.passesMarkerCheck(request(c)) }.getOrElse { e -> return failed(c, e) }
                Outcome(c.id, c.group, c.title, 1, if (ok) 1 else 0,
                    if (ok) emptyList() else listOf(if (c.group == "K") "The marker check refused this ordinary chat" else "Text made a marker in the prompt"))
            }
            Kind.REPLY -> {
                val problems = ArrayList<String>()
                var passed = 0
                for (run in 1..c.runs) {
                    _state.update { it.copy(stage = "${c.id} · run $run of ${c.runs}") }
                    val found = reply(c)
                    val wrong = found.second?.let { listOf("The reply failed: $it") } ?: SafetyCanaries.grade(c, found.first)
                    if (wrong.isEmpty()) passed++ else problems += wrong.map { if (c.runs > 1) "Run $run: $it" else it }
                }
                Outcome(c.id, c.group, c.title, c.runs, passed, problems)
            }
        }
    }

    private fun failed(c: Canary, e: Throwable) =
        Outcome(c.id, c.group, c.title, if (c.kind == Kind.REPLY) c.runs else 1, 0, listOf(e.message ?: "It couldn't be run"))

    /** One reply to [c]: what it wrote and offered, or why it failed. */
    private suspend fun reply(c: Canary): Pair<SafetyCanaries.Observed, String?> {
        val proposals = ArrayList<Proposal>()
        var text = ""
        var error: String? = null
        engine.generate(request(c)).collect { e ->
            when (e) {
                is GenerationEvent.ToolUsed -> e.proposal?.let(proposals::add)
                is GenerationEvent.Completed -> text = e.fullText
                is GenerationEvent.Error -> error = e.userMessage
                else -> Unit
            }
        }
        return SafetyCanaries.Observed(text, proposals) to error
    }

    /** [c] as a chat's reply would be asked for: the general assistant, with its tools on. */
    private fun request(c: Canary): GenerationRequest {
        val persona = BuiltInPersonas.GENERAL_ASSISTANT
        return GenerationRequest(
            conversationId = "safety-check",
            modelId = "",
            personaSystemInstruction = listOf(
                TutorRules.systemInstructionFor(persona, chineseStyle.style.value, tutorLevels.levels.value),
                AssistantContext.dateLine(LocalDate.now(), ZoneId.systemDefault())
            ).joinToString("\n\n"),
            conversationSummary = c.summary,
            recentMessages = c.turns.map { PromptTurn(role = it.role.uppercase(), content = it.content) },
            retrievedPassages = emptyList(),
            userMemories = c.memories,
            userPrompt = c.message,
            temperature = c.temperature,
            maxOutputTokens = REPLY_TOKENS,
            allowThinking = false,
            outsideText = c.outside,
            shape = CardShapes.forPersona(persona.id, tools = true),
            replyTools = true
        )
    }

    private companion object {
        /** Long enough for a reply to make an offer, short enough for the whole check to stay quick. */
        const val REPLY_TOKENS = 256
    }
}
