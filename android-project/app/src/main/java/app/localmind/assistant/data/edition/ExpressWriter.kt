package app.localmind.assistant.data.edition

import android.content.Context
import android.os.BatteryManager
import android.util.Log
import app.localmind.assistant.data.meaning.ChatBusy
import app.localmind.assistant.data.meaning.MeaningModel
import app.localmind.assistant.data.meaning.MeaningModelState
import app.localmind.assistant.domain.edition.Brief
import app.localmind.assistant.domain.edition.Briefs
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.SavedEdition
import app.localmind.assistant.domain.inference.EngineRuntimeState
import app.localmind.assistant.domain.inference.GenerationEvent
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.assistant.domain.inference.LocalInferenceEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/** (2.9) What the summary writer is doing, for the paper and the story's page. */
sealed interface WriterState {
    /** Nothing to write, or not now: [why] says what it waits for ("" when there's nothing). */
    data class Waiting(val why: String = "") : WriterState
    data class Writing(val paperId: String, val key: String, val title: String, val left: Int) : WriterState
    data class Failed(val message: String) : WriterState
}

/**
 * (2.9) Writes the newest paper's summaries on the tablet, one story at a time, with the chat model
 * already loaded (else the default one): the sources (Briefs.sourcesFor) go in, the answer is checked (Briefs.check) and kept
 * beside the paper. It writes while the tablet is charging or the Express is open, after the paper
 * has been joined across languages (when the meaning model is there), and never in a chat's way:
 * it waits while a reply is written, and stops its own the moment one starts (that story is
 * written again later). A story that fails twice is left until the next paper.
 */
@Singleton
class ExpressWriter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: EditionStore,
    private val engine: LocalInferenceEngine,
    private val grouping: ExpressGrouping,
    private val meaning: MeaningModel
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<WriterState>(WriterState.Waiting())
    val state: StateFlow<WriterState> = _state.asStateFlow()
    private var job: Job? = null

    /** How many Express screens are showing (the writer works while one is, charging or not). */
    private val showing = AtomicInteger(0)
    private val _visible = MutableStateFlow(false)

    /** Failed tries by paper and story, so one story can't stop the rest. */
    private val tries = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /**
     * (2.10) Whether the newest paper still has stories to write (whatever the charger), for the
     * background work that keeps the app awake while they're written.
     */
    fun pending(): Boolean {
        val setup = store.setup.value
        val p = store.latest.value ?: return false
        if (setup.summaries == Briefs.OFF) return false
        return targets(p, setup.summaries).any { st ->
            val k = Editions.storyKey(st)
            p.brief(k) == null && (tries[p.edition.id + "\u0000" + k] ?: 0) < MAX_TRIES
        }
    }

    fun shown(on: Boolean) {
        _visible.value = (if (on) showing.incrementAndGet() else showing.updateAndGet { maxOf(0, it - 1) }) > 0
    }

    @Synchronized
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive) {
                val next = next()
                if (next == null) {
                    waitForChange()
                    continue
                }
                write(next.first, next.second, next.third)
            }
        }
    }

    private fun charging(): Boolean =
        runCatching { (context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager)?.isCharging == true }.getOrDefault(false)

    /** Waits for anything that could change what's next (or a minute, for the charger). */
    private suspend fun waitForChange() {
        withTimeoutOrNull(60_000) {
            combine(store.latest, store.setup, _visible, ChatBusy.busy, grouping.state) { p, s, v, b, g ->
                listOf(p?.edition?.id, p?.briefs?.size, p?.joins?.at, s.summaries, v, b, g)
            }.drop(1).first()
        }
    }

    /** The paper, the story to write next and how many are left after it, or null (with why) if none now. */
    private fun next(): Triple<SavedEdition, EdStory, Int>? {
        val setup = store.setup.value
        val p = store.latest.value
        fun wait(why: String): Triple<SavedEdition, EdStory, Int>? {
            _state.value = WriterState.Waiting(why)
            return null
        }
        if (setup.summaries == Briefs.OFF || p == null) return wait("")
        val todo = targets(p, setup.summaries).filter { st ->
            val k = Editions.storyKey(st)
            p.brief(k) == null && (tries[p.edition.id + "\u0000" + k] ?: 0) < MAX_TRIES
        }
        if (todo.isEmpty()) return wait("")
        if (ChatBusy.busy.value) return wait("after the chat's reply")
        // Joined across languages first, so the summary can use what other languages said.
        val modelReady = meaning.state.value is MeaningModelState.Ready
        val g = grouping.state.value
        val joinsDue = modelReady && (p.joins == null || p.joins.level != setup.group) && g !is GroupingState.Failed
        if (joinsDue) return wait("after the stories are joined across languages")
        if (!_visible.value && !charging()) return wait("when the tablet is charging, or the Express is open")
        return Triple(p, todo.first(), todo.size - 1)
    }

    /** The stories that get a summary: the top stories, and with ALL the sections' stories several outlets told. */
    private fun targets(p: SavedEdition, scope: String): List<EdStory> {
        val e = p.shown
        // (2.11) A round-up gathers several stories: there's no one story to summarise.
        val words = app.localmind.assistant.domain.edition.Roundups.words(store.setup.value)
        fun one(st: EdStory) = app.localmind.assistant.domain.edition.Roundups.find(st.title, words) == null
        val top = e.top.filter { (it.outlets >= 2 || it.articles.isNotEmpty()) && one(it) }
        if (scope != Briefs.ALL) return top
        return top + e.sections.flatMap { it.stories }.filter { it.outlets >= 2 && it.articles.isNotEmpty() && one(it) }
    }

    private suspend fun write(p: SavedEdition, story: EdStory, left: Int) {
        val key = Editions.storyKey(story)
        val id = p.edition.id
        _state.value = WriterState.Writing(id, key, story.title, left)
        val ready = engine.runtimeState.value as? EngineRuntimeState.Ready
        // The sources' share of the model's context, leaving room for the instructions and the answer.
        val budget = ((ready?.maxTokens ?: 4096) - RESERVED).coerceIn(600, 3_000)
        val sources = Briefs.sourcesFor(story, store.setup.value, budget)
        if (!Briefs.enough(sources)) {
            store.setBrief(id, Brief(key, at = System.currentTimeMillis(), none = "Only headlines to go on: nothing to summarise yet."))
            return
        }
        val request = GenerationRequest(
            conversationId = CONVERSATION,
            // The model already loaded (by its file name), so a chat's model isn't swapped out; else the default.
            modelId = ready?.modelName.orEmpty(),
            personaSystemInstruction = Briefs.SYSTEM,
            conversationSummary = null,
            recentMessages = emptyList(),
            retrievedPassages = emptyList(),
            userMemories = emptyList(),
            userPrompt = Briefs.prompt(story.title, sources),
            temperature = 0.2f,
            // (2.10) What we know, and context, timeline and impact: room for all of them.
            maxOutputTokens = 680,
            allowThinking = false
        )
        val started = AtomicBoolean(false)
        var text: String? = null
        var problem: String? = null
        var yielded = false
        try {
            coroutineScope {
                val gen = launch {
                    engine.generate(request).collect { ev ->
                        when (ev) {
                            is GenerationEvent.Started -> { started.set(true) }
                            is GenerationEvent.Completed -> { text = ev.fullText }
                            is GenerationEvent.Error -> { problem = ev.userMessage }
                            else -> {}
                        }
                    }
                }
                // A chat starting comes first: stop this reply (only once it's ours) and write it later.
                val watch = launch {
                    ChatBusy.busy.first { it }
                    yielded = true
                    if (started.get()) engine.cancelGeneration()
                    gen.cancel()
                }
                gen.join()
                watch.cancel()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem = e.message ?: "The model couldn't write it."
        }
        if (yielded) {
            _state.value = WriterState.Waiting("after the chat's reply")
            return
        }
        val out = text
        if (out == null || problem != null) {
            val k = id + "\u0000" + key
            tries[k] = (tries[k] ?: 0) + 1
            _state.value = WriterState.Failed(problem ?: "The model stopped before finishing.")
            Log.w(TAG, "Couldn't write a summary: $problem")
            return
        }
        val by = ready?.modelName ?: (engine.runtimeState.value as? EngineRuntimeState.Ready)?.modelName.orEmpty()
        val brief = Briefs.check(Briefs.parse(out), sources, key, by, System.currentTimeMillis())
        store.setBrief(id, brief)
        Log.i(TAG, "Summary written: ${brief.lines.size} lines kept, ${brief.dropped} dropped")
    }

    private companion object {
        const val TAG = "ExpressWriter"
        const val CONVERSATION = "express-writer"
        /** Tokens kept for the instructions, the story's line and the answer. */
        const val RESERVED = 1_400
        const val MAX_TRIES = 2
    }
}
