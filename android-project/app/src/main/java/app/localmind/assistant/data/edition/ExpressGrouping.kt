package app.localmind.assistant.data.edition

import android.util.Log
import app.localmind.assistant.data.meaning.ChatBusy
import app.localmind.assistant.data.meaning.MeaningModel
import app.localmind.assistant.data.meaning.MeaningModelState
import app.localmind.assistant.domain.edition.Grouping
import app.localmind.assistant.domain.edition.SavedEdition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** (2.8) Where grouping the newest paper by meaning stands, for the paper and the settings. */
sealed interface GroupingState {
    data object Idle : GroupingState
    data class Working(val paperId: String, val done: Int, val total: Int) : GroupingState
    data class Done(val paperId: String, val joined: Int) : GroupingState
    data class Failed(val message: String) : GroupingState
}

/**
 * (2.8) Groups the newest paper's stories across languages, on the tablet: each story (and each
 * candidate the Lobster found abroad) is given to the meaning model, and the joins (Grouping) are
 * kept beside the paper. It runs when the paper, the model or the setting changes and the paper's
 * joins aren't for this model and setting; it waits while a chat reply is being written, and keeps
 * the vectors it made, so a paper changed meanwhile (a story read) is grouped again at once.
 */
@Singleton
class ExpressGrouping @Inject constructor(
    private val store: EditionStore,
    private val meaning: MeaningModel
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<GroupingState>(GroupingState.Idle)
    val state: StateFlow<GroupingState> = _state.asStateFlow()
    private var job: Job? = null

    /** Vectors already made, by model and text; let go when they grow past [MAX_CACHED]. */
    private val cache = HashMap<String, FloatArray>()

    /** Starts watching (once; calling again does nothing). */
    @Synchronized
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            combine(store.latest, meaning.state, store.setup.map { it.group }.distinctUntilChanged()) { paper, model, level ->
                Triple(paper, model, level)
            }.collectLatest { (paper, model, level) ->
                val ready = model as? MeaningModelState.Ready ?: return@collectLatest
                val p = paper ?: return@collectLatest
                val j = p.joins
                if (j != null && j.by == ready.id && j.level == level) return@collectLatest
                group(p, ready.id, level)
            }
        }
    }

    private suspend fun group(p: SavedEdition, modelId: String, level: String) {
        val texts = Grouping.toEmbed(p.edition, app.localmind.assistant.domain.edition.Roundups.words(store.setup.value))
        if (texts.size < 2) return
        val id = p.edition.id
        val vectors = HashMap<String, FloatArray>()
        try {
            var done = 0
            _state.value = GroupingState.Working(id, 0, texts.size)
            for ((key, text) in texts) {
                // A reply being written comes first: the paper can wait.
                ChatBusy.busy.first { !it }
                val cacheKey = modelId + "\u0000" + text
                val v = synchronized(cache) { cache[cacheKey] } ?: meaning.embedForGrouping(text)?.also { v ->
                    synchronized(cache) {
                        if (cache.size >= MAX_CACHED) cache.clear()
                        cache[cacheKey] = v
                    }
                }
                if (v == null) {
                    _state.value = GroupingState.Failed("The meaning model didn't answer, so the paper isn't grouped across languages.")
                    return
                }
                vectors[key] = v
                done++
                if (done % 8 == 0 || done == texts.size) _state.value = GroupingState.Working(id, done, texts.size)
            }
            val joins = Grouping.plan(p.edition, vectors, level, modelId, System.currentTimeMillis())
            store.setJoins(id, joins)
            _state.value = GroupingState.Done(id, joins.groups.sumOf { it.members.size + it.maybe.size })
            Log.i(TAG, "Grouped ${texts.size} stories: ${joins.groups.size} groups")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't group the paper", e)
            _state.value = GroupingState.Failed("Couldn't group the paper across languages (${e.message ?: "an error"}).")
        }
    }

    private companion object {
        const val TAG = "ExpressGrouping"
        const val MAX_CACHED = 2_000
    }
}
