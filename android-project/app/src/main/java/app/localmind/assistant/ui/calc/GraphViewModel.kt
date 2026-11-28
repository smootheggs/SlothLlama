package app.localmind.assistant.ui.calc

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.calc.CalcStore
import app.localmind.assistant.domain.calc.Graph
import app.localmind.assistant.domain.calc.GraphFn
import app.localmind.assistant.domain.calc.GraphSaved
import app.localmind.assistant.domain.calc.GraphView
import app.localmind.assistant.domain.calc.Plot
import app.localmind.assistant.domain.calc.Poi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the readout under the graph is for. */
enum class GraphTool(val label: String) { POINTS("Points"), SLOPE("Slope"), AREA("Area"), TABLE("Table") }

/** A point picked on the graph: a dot, or a place on a curve being traced. */
data class Picked(val curve: Int, val x: Double, val poi: Poi? = null)

/**
 * (1.57) Graphing: up to eight curves, a slider for each letter that isn't x, the view, and the
 * points worth a dot. The curves are read and their points found off the main thread; the screen
 * only draws.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GraphViewModel @Inject constructor(private val store: CalcStore) : ViewModel() {

    /** Sliders moved while playing, not yet saved: kept here so a sweep doesn't write the file 25 times a second. */
    private val live = MutableStateFlow<Map<String, Double>>(emptyMap())

    val graph: StateFlow<GraphSaved> = combine(store.saved, live) { s, l ->
        if (l.isEmpty()) s.graph else s.graph.copy(sliders = s.graph.sliders.map { sl -> l[sl.name]?.let { sl.copy(value = it) } ?: sl })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GraphSaved())

    val plots: StateFlow<List<Plot>> = combine(graph, store.saved.map { it.degrees }.distinctUntilChanged()) { g, d -> Graph.plots(g, d) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The screen's height over its width, for the graph's shape. */
    private val aspect = MutableStateFlow(0.75)

    val pois: StateFlow<List<Poi>> = combine(plots, graph.map { it.view }.distinctUntilChanged(), aspect) { p, v, a -> Triple(p, v, a) }
        .mapLatest { (p, v, a) -> Graph.points(p, Graph.window(v, a)) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _tool = MutableStateFlow(GraphTool.POINTS)
    val tool: StateFlow<GraphTool> = _tool.asStateFlow()

    private val _picked = MutableStateFlow<Picked?>(null)
    val picked: StateFlow<Picked?> = _picked.asStateFlow()

    init {
        viewModelScope.launch { store.load() }
    }

    private fun edit(change: (GraphSaved) -> GraphSaved) = viewModelScope.launch {
        store.update { s ->
            val g = change(s.graph)
            // Sliders follow the letters the curves use.
            s.copy(graph = g.copy(sliders = Graph.sliders(g, Graph.plots(g, s.degrees))))
        }
    }

    fun setText(id: Int, text: String) {
        edit { g -> g.copy(functions = g.functions.map { if (it.id == id) it.copy(text = text.take(300)) else it }) }
    }

    fun add() = edit { g ->
        if (g.functions.size >= Graph.MAX_FUNCTIONS) g
        else g.copy(functions = g.functions + GraphFn((g.functions.maxOfOrNull { it.id } ?: 0) + 1, ""))
    }

    /** Curves from elsewhere (Solve's two sides), added after the ones there, as many as fit. */
    fun addCurves(texts: List<String>) = edit { g ->
        val kept = g.functions.filter { it.text.isNotBlank() }
        var next = (g.functions.maxOfOrNull { it.id } ?: 0) + 1
        val added = texts.filter { it.isNotBlank() }.map { GraphFn(next++, it.take(300)) }
        g.copy(functions = (kept + added).take(Graph.MAX_FUNCTIONS))
    }

    fun remove(id: Int) {
        _picked.value = null
        edit { g -> g.copy(functions = g.functions.filter { it.id != id }.ifEmpty { listOf(GraphFn(1, "")) }) }
    }

    fun toggle(id: Int) = edit { g -> g.copy(functions = g.functions.map { if (it.id == id) it.copy(shown = !it.shown) else it }) }

    /** A slider moved. [save]: false while it plays, so only the end is written. */
    fun setSlider(name: String, value: Double, save: Boolean = true) {
        if (!save) { live.value = live.value + (name to value); return }
        live.value = live.value - name
        edit { g -> g.copy(sliders = g.sliders.map { if (it.name == name) it.copy(value = value) else it }) }
    }

    fun setView(v: GraphView) = edit { g -> g.copy(view = v) }

    fun standardView() = setView(GraphView())

    fun fit() {
        val w = Graph.window(graph.value.view, aspect.value)
        setView(Graph.fit(plots.value, w))
    }

    fun setAspect(a: Double) {
        if (a.isFinite() && a > 0) aspect.value = a
    }

    fun setTool(t: GraphTool) { _tool.value = t }

    fun pick(p: Picked?) { _picked.value = p }
}
