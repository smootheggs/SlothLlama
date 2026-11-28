package app.localmind.assistant.ui.econ

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.desk.DeskStore
import app.localmind.assistant.data.econ.DeskPrices
import app.localmind.assistant.data.econ.EconSaved
import app.localmind.assistant.data.econ.EconStore
import app.localmind.assistant.data.econ.ModelSpec
import app.localmind.assistant.data.files.readAtMost
import app.localmind.assistant.domain.econ.DataError
import app.localmind.assistant.domain.econ.Dataset
import app.localmind.assistant.domain.econ.Describe
import app.localmind.assistant.domain.econ.EconData
import app.localmind.assistant.domain.econ.Formula
import app.localmind.assistant.domain.econ.Models
import app.localmind.assistant.domain.econ.Ols
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** (1.62) The data in the workspace, and where it came from. */
data class Loaded(val name: String, val data: Dataset, val fromDesk: Boolean = false)

/** A column's first look: a summary for numbers, the groups for text. */
data class ColumnInfo(val name: String, val summary: Describe.Summary?, val groups: Describe.Groups?)

sealed interface FitState {
    data object Empty : FitState
    data class Failed(val message: String) : FitState
    data class Ready(val fit: Ols.Fit, val flips: List<Models.Flip>) : FitState
}

/** The kept models side by side, the model on screen last when it isn't one of them. */
data class Compared(val comparison: Ols.Comparison, val specs: List<ModelSpec>, val nowShown: Boolean, val missing: Int)

/** A restriction tested: what was asked and what came back. */
data class Restriction(val text: String, val test: Ols.Test?, val error: String?)

/**
 * (1.62) The econometrics workspace: one dataset, the model being written, the models kept for
 * comparison, and a log of what was done. Fits run off the main thread a moment after the last
 * change, so results follow the typing (JASP's immediate feedback) without fitting every key.
 */
@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class EconViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: EconStore,
    private val desk: DeskStore
) : ViewModel() {

    private val _loaded = MutableStateFlow<Loaded?>(null)
    val loaded: StateFlow<Loaded?> = _loaded.asStateFlow()

    private val _spec = MutableStateFlow(ModelSpec(""))
    val spec: StateFlow<ModelSpec> = _spec.asStateFlow()

    private val _kept = MutableStateFlow<List<ModelSpec>>(emptyList())
    val kept: StateFlow<List<ModelSpec>> = _kept.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _ready = MutableStateFlow(false)
    /** False until the saved workspace has been read. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _restriction = MutableStateFlow<Restriction?>(null)
    val restriction: StateFlow<Restriction?> = _restriction.asStateFlow()

    /** SlothDesk's series, for the Data tab's source (empty when the Desk has no prices). */
    val deskSeries: StateFlow<List<String>> = desk.prices.map { DeskPrices.names(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val columns: StateFlow<List<ColumnInfo>> = _loaded.map { l ->
        l?.data?.columns?.map { c -> ColumnInfo(c.name, Describe.summary(c), Describe.groups(c)) }.orEmpty()
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val fit: StateFlow<FitState> = combine(_loaded, _spec) { l, s -> l to s }
        .debounce(250)
        .mapLatest { (l, s) -> if (l == null || s.formula.isBlank()) FitState.Empty else fitState(l.data, s) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, FitState.Empty)

    val compared: StateFlow<Compared?> = combine(_loaded, _kept, _spec) { l, k, s -> Triple(l, k, s) }
        .debounce(400)
        .mapLatest { (l, k, s) -> if (l == null || k.isEmpty()) null else compare(l.data, k, s) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var logJob: Job? = null
    /** The data last written to the device, so it's written again only when it changes. */
    private var keptData: Dataset? = null

    init {
        viewModelScope.launch {
            runCatching { desk.load() }.onFailure { Log.w(TAG, "Desk prices unavailable", it) }
        }
        viewModelScope.launch {
            val saved = runCatching { store.load() }.getOrElse { EconSaved() }
            val data = runCatching { store.loadData() }.getOrNull()
            if (data != null) _loaded.value = Loaded(saved.dataName.ifBlank { "Data" }, data, saved.dataName == DESK_NAME)
            keptData = data
            _spec.value = saved.model
            _kept.value = saved.kept.take(MAX_KEPT)
            _log.value = saved.log.takeLast(EconStore.MAX_LOG)
            _ready.value = true
            // Saved a moment after the last change; the data is written again only when it changed.
            combine(_loaded, _spec, _kept, _log) { l, s, k, g -> EconParts(l, s, k, g) }
                .drop(1).debounce(800).collect { save(it) }
        }
        // A model that has fitted for a couple of seconds goes in the log, as a command would.
        viewModelScope.launch {
            fit.collect { state ->
                logJob?.cancel()
                if (state is FitState.Ready) logJob = launch {
                    delay(2_000)
                    note(command(_spec.value, state.fit))
                }
            }
        }
    }

    // --- data in ---

    fun openFile(uri: Uri) = work {
        val name = displayName(uri) ?: "Opened file"
        val bytes = withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri) ?: throw DataError("Couldn't open that file")
            input.use { it.readAtMost(EconData.MAX_BYTES) }
                ?: throw DataError("That file is too large (over ${EconData.MAX_BYTES / 1_000_000} MB)")
        }
        if (bytes.any { it == 0.toByte() }) throw DataError("That isn't a text file: save it as CSV first")
        val data = withContext(Dispatchers.Default) { EconData.csv(String(bytes, Charsets.UTF_8)) }
        take(Loaded(name, data), "use \"$name\"")
        "Opened $name: ${"%,d".format(data.rows)} rows, ${data.columns.size} columns"
    }

    fun paste(text: String) = work {
        val data = withContext(Dispatchers.Default) { EconData.csv(text) }
        take(Loaded(PASTED_NAME, data), "use pasted data")
        "${"%,d".format(data.rows)} rows, ${data.columns.size} columns"
    }

    fun sample(index: Int) = work {
        val (name, text) = EconData.Samples.all.getOrNull(index) ?: throw DataError("No such sample")
        take(Loaded(name, EconData.csv(text)), "sysuse \"$name\"")
        "Opened $name"
    }

    fun fromDesk(chosen: List<String>) = work {
        val bundle = desk.prices.value ?: throw DataError("SlothDesk has no prices yet")
        val data = withContext(Dispatchers.Default) { DeskPrices.dataset(bundle, chosen) }
        take(Loaded(DESK_NAME, data, fromDesk = true), "use SlothDesk prices: ${chosen.joinToString(" ")}")
        "${"%,d".format(data.rows)} shared dates"
    }

    /** New data: a model that no longer fits it gives way to a first model for it. */
    private fun take(l: Loaded, command: String) {
        _loaded.value = l
        val s = _spec.value
        if (s.formula.isBlank() || !Models.usable(l.data, s.formula)) {
            _spec.value = ModelSpec(Models.starter(l.data))
        } else if (s.cluster.isNotEmpty() && l.data.column(s.cluster) == null) {
            _spec.value = s.copy(errors = Ols.Errors.CLASSIC.name, cluster = "")
        }
        note(command)
    }

    // --- the data, changed ---

    /** A new or replaced column, as Stata's generate and EViews' genr. */
    fun generate(text: String) = work {
        val l = _loaded.value ?: throw DataError("Open some data first")
        val (data, said) = withContext(Dispatchers.Default) { Formula.generate(l.data, text) }
        _loaded.value = l.copy(data = data)
        note("generate ${text.trim()}")
        said
    }

    /** The fit's fitted values and residuals as columns, as Stata's predict. */
    fun savePredictions() = work {
        val l = _loaded.value ?: throw DataError("Open some data first")
        val f = (fit.value as? FitState.Ready)?.fit ?: throw DataError("Fit a model first")
        val (data, said) = Models.withPredictions(l.data, f)
        _loaded.value = l.copy(data = data)
        note("predict yhat; predict resid, residuals")
        said
    }

    // --- the model ---

    fun setFormula(text: String) { _spec.value = _spec.value.copy(formula = text.take(Formula.MAX_LENGTH)) }
    fun setFilter(text: String) { _spec.value = _spec.value.copy(filter = text.take(Formula.MAX_LENGTH)) }
    fun setErrors(e: Ols.Errors) { _spec.value = _spec.value.copy(errors = e.name) }
    fun setLags(n: Int?) { _spec.value = _spec.value.copy(lags = n?.coerceIn(0, MAX_LAGS)) }
    fun setCluster(column: String) { _spec.value = _spec.value.copy(cluster = column, errors = Ols.Errors.CLUSTER.name) }
    fun addTerm(term: String) = setFormula(Models.withTerm(_spec.value.formula, term))
    fun removeTerm(term: String) = setFormula(Models.withoutTerm(_spec.value.formula, term))
    fun explain(column: String) = setFormula(Models.explaining(_spec.value.formula, column))

    fun use(spec: ModelSpec) { _spec.value = spec }

    /** The model on screen, kept for the side-by-side table (as esttab's eststo). */
    fun keep() {
        val s = _spec.value
        if (s.formula.isBlank()) return
        if (s in _kept.value) { _message.value = "That model is already kept"; return }
        if (_kept.value.size >= MAX_KEPT) { _message.value = "Up to $MAX_KEPT models side by side: take one away first"; return }
        _kept.value = _kept.value + s
        note("estimates store m${_kept.value.size}")
        _message.value = "Kept as (${_kept.value.size})"
    }

    fun unkeep(spec: ModelSpec) { _kept.value = _kept.value - spec }
    fun clearKept() { _kept.value = emptyList() }

    fun test(text: String) {
        val f = (fit.value as? FitState.Ready)?.fit ?: return
        val t = text.trim().take(Formula.MAX_LENGTH)
        if (t.isEmpty()) return
        viewModelScope.launch {
            _restriction.value = withContext(Dispatchers.Default) {
                try {
                    Restriction(t, Ols.hypothesis(f, t), null)
                } catch (e: DataError) {
                    Restriction(t, null, e.message)
                }
            }
            if (_restriction.value?.test != null) note("test $t")
        }
    }

    fun clearRestriction() { _restriction.value = null }

    // --- out ---

    fun report(): String? = (fit.value as? FitState.Ready)?.fit?.let(Ols::report)
    fun compareReport(): String? = compared.value?.comparison?.let(Ols::compareReport)
    fun tutorPrompt(): String? = (fit.value as? FitState.Ready)?.fit?.let { Models.tutorPrompt(it, _loaded.value?.name.orEmpty()) }
    fun deskLine(): String? = (fit.value as? FitState.Ready)?.fit?.let { Models.deskLine(it, _loaded.value?.name.orEmpty()) }

    /** The data as CSV into a file you chose (nothing else is written). */
    fun saveCsv(uri: Uri) = work {
        val l = _loaded.value ?: throw DataError("There's no data to save")
        // Written a row at a time; text that a spreadsheet would read as a formula stays text.
        withContext(Dispatchers.IO) {
            val out = context.contentResolver.openOutputStream(uri) ?: throw DataError("Couldn't write that file")
            out.bufferedWriter(Charsets.UTF_8).use { EconData.writeCsv(l.data, it, spreadsheet = true) }
        }
        note("export delimited")
        "Saved ${"%,d".format(l.data.rows)} rows"
    }

    fun startOver() {
        _loaded.value = null
        _spec.value = ModelSpec("")
        _kept.value = emptyList()
        _log.value = emptyList()
        _restriction.value = null
    }

    fun clearMessage() { _message.value = null }
    fun say(text: String) { _message.value = text }

    // --- inside ---

    private fun fitState(data: Dataset, s: ModelSpec): FitState = try {
        val errors = errorsOf(s)
        val f = Models.fit(data, s.formula, errors, s.lags, s.cluster, s.filter)
        val flips = if (errors == Ols.Errors.CLASSIC) emptyList()
        else Models.flips(f, Models.fit(data, s.formula, Ols.Errors.CLASSIC, null, "", s.filter))
        FitState.Ready(f, flips)
    } catch (e: CancellationException) {
        throw e
    } catch (e: DataError) {
        FitState.Failed(e.message ?: "That model can't be fitted")
    } catch (e: Exception) {
        Log.w(TAG, "Fit failed", e)
        FitState.Failed("That model can't be fitted here")
    }

    private fun compare(data: Dataset, kept: List<ModelSpec>, now: ModelSpec): Compared? {
        val shownNow = now.formula.isNotBlank() && now !in kept
        val specs = if (shownNow) kept + now else kept
        val fits = specs.map { s -> runCatching { Models.fit(data, s.formula, errorsOf(s), s.lags, s.cluster, s.filter) }.getOrNull() }
        val good = specs.zip(fits).filter { it.second != null }
        if (good.isEmpty()) return null
        return Compared(Ols.compare(good.map { it.second!! }), good.map { it.first }, shownNow && fits.last() != null, fits.count { it == null })
    }

    private fun errorsOf(s: ModelSpec) = Ols.Errors.entries.firstOrNull { it.name == s.errors } ?: Ols.Errors.CLASSIC

    /** The model as a command, roughly as Stata would write it. */
    private fun command(s: ModelSpec, f: Ols.Fit): String = buildString {
        append("regress ${s.formula.trim()}")
        if (s.filter.isNotBlank()) append(" if ${s.filter.trim()}")
        when (f.errors) {
            Ols.Errors.CLASSIC -> Unit
            Ols.Errors.HAC -> append(", vce(hac nwest ${f.hacLags})")
            Ols.Errors.CLUSTER -> append(", vce(cluster ${s.cluster})")
            else -> append(", vce(${f.errors.name.lowercase()})")
        }
    }

    private fun note(line: String) {
        if (_log.value.lastOrNull() == line) return
        _log.value = (_log.value + line.take(400)).takeLast(EconStore.MAX_LOG)
    }

    private fun work(block: suspend () -> String) {
        viewModelScope.launch {
            _busy.value = true
            try {
                _message.value = block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataError) {
                _message.value = e.message
            } catch (e: Exception) {
                Log.w(TAG, "Econometrics", e)
                _message.value = "That didn't work: ${e.message?.take(120) ?: "unknown problem"}"
            } finally {
                _busy.value = false
            }
        }
    }

    private suspend fun save(p: EconParts) {
        val data = p.loaded?.data
        runCatching {
            if (data !== keptData) {
                if (!store.saveData(data)) _message.value = "This data is too large to keep between visits: open the file again next time"
                keptData = data
            }
            store.save(EconSaved(dataName = p.loaded?.name.orEmpty(), model = p.spec, kept = p.kept, log = p.log))
        }.onFailure { Log.w(TAG, "Couldn't save the workspace", it) }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()?.filter { !it.isISOControl() }?.trim()?.take(60)?.takeIf { it.isNotEmpty() }

    private data class EconParts(val loaded: Loaded?, val spec: ModelSpec, val kept: List<ModelSpec>, val log: List<String>)

    companion object {
        private const val TAG = "Econ"
        const val MAX_KEPT = 6
        const val MAX_LAGS = 400
        const val DESK_NAME = "SlothDesk prices"
        const val PASTED_NAME = "Pasted data"
    }
}
