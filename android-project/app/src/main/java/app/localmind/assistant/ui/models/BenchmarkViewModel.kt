package app.localmind.assistant.ui.models

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.bench.BenchDevice
import app.localmind.assistant.data.bench.BenchStore
import app.localmind.assistant.data.inference.GpuSettings
import app.localmind.assistant.data.inference.RoutingInferenceEngine
import app.localmind.assistant.data.models.LocalModel
import app.localmind.assistant.data.models.ModelFormat
import app.localmind.assistant.data.models.ModelLibrary
import app.localmind.assistant.domain.bench.Bench
import app.localmind.assistant.domain.bench.BenchBackend
import app.localmind.assistant.domain.bench.BenchRun
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

data class BenchUiState(
    val device: BenchDevice? = null,
    /** The GPU llama.cpp found ("" none, null still checking). */
    val gpuName: String? = null,
    /** GGUF models only: the benchmark times llama.cpp. */
    val models: List<LocalModel> = emptyList(),
    /** LiteRT models on the device, which the benchmark doesn't time yet. */
    val liteRtCount: Int = 0,
    val selected: String? = null,
    val backend: BenchBackend = BenchBackend.GPU,
    val threadChoices: List<Int> = emptyList(),
    val threads: Int = 4,
    val usualThreads: Int = 4,
    /** What's happening now ("Run 2 of 3"), or null when idle. */
    val stage: String? = null,
    val runs: List<BenchRun> = emptyList(),
    val message: String? = null,
    /** (2.38) This build has the Vulkan experiment, and it hasn't taken the app down. */
    val vulkanBuilt: Boolean = false,
    val vulkanBroken: Boolean = false,
    /** Models that chats run on Vulkan (the benchmark measured them faster there). */
    val vulkanModels: Set<String> = emptySet(),
    /** (2.42) Models measured faster on Vulkan before an update: worth testing again. */
    val vulkanStale: Set<String> = emptySet()
) {
    val running: Boolean get() = stage != null
    val latest: BenchRun? get() = runs.firstOrNull()
    val hasGpu: Boolean get() = !gpuName.isNullOrEmpty()
    /** The choices "Runs on" offers: the Vulkan test only in a build that has it. */
    val choices: List<BenchBackend> get() = BenchBackend.entries.filter { b ->
        when (b) {
            BenchBackend.VULKAN -> vulkanBuilt && !vulkanBroken
            BenchBackend.GPU, BenchBackend.BOTH -> hasGpu
            BenchBackend.CPU -> true
        }
    }
    /** The selected model's file name. */
    val selectedFile: String? get() = models.firstOrNull { it.path == selected }?.file?.name
}

/**
 * The benchmark (1.52): times a GGUF model on this device, on the GPU, the CPU or both, and keeps
 * the results here. Nothing leaves the device; "Copy results" gives plain text to paste elsewhere.
 */
@HiltViewModel
class BenchmarkViewModel @Inject constructor(
    private val engine: RoutingInferenceEngine,
    private val library: ModelLibrary,
    private val gpu: GpuSettings,
    private val store: BenchStore,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context
) : ViewModel() {

    private val _state = MutableStateFlow(BenchUiState())
    val state: StateFlow<BenchUiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        val device = store.device()
        val usual = Bench.usualThreads(device.cores)
        _state.update {
            it.copy(
                device = device, threadChoices = Bench.threadChoices(device.cores),
                threads = usual, usualThreads = usual, runs = store.runs.value
            )
        }
        viewModelScope.launch {
            val all = runCatching { library.refresh() }.getOrDefault(emptyList())
            val gguf = all.filter { it.format == ModelFormat.GGUF }
            val active = library.activePath.value
            _state.update { s ->
                s.copy(
                    models = gguf,
                    liteRtCount = all.count { it.format == ModelFormat.LITERT },
                    selected = s.selected ?: gguf.firstOrNull { it.path == active }?.path ?: gguf.firstOrNull()?.path
                )
            }
        }
        viewModelScope.launch { gpu.gpuName.collect { name -> _state.update { it.copy(gpuName = name) } } }
        viewModelScope.launch { store.runs.collect { runs -> _state.update { it.copy(runs = runs) } } }
        _state.update { it.copy(vulkanBuilt = gpu.vulkanBuilt) }
        viewModelScope.launch { gpu.vulkanModels.collect { m -> _state.update { it.copy(vulkanModels = m) } } }
        viewModelScope.launch { gpu.vulkanBroken.collect { b -> _state.update { it.copy(vulkanBroken = b) } } }
        viewModelScope.launch { gpu.vulkanStale.collect { m -> _state.update { it.copy(vulkanStale = m) } } }
    }

    /** (2.38) Chats with the selected model stop using Vulkan. */
    fun stopVulkan() {
        val file = _state.value.selectedFile ?: return
        gpu.setVulkan(file, false)
        _state.update { it.copy(message = "Chats with this model go back to where they ran before.") }
    }

    /** (2.38) Lets the Vulkan test be tried again after it took the app down. */
    fun retryVulkan() = gpu.retryVulkan()

    fun select(path: String) = _state.update { it.copy(selected = path) }
    fun setBackend(b: BenchBackend) = _state.update { it.copy(backend = b) }
    fun setThreads(n: Int) = _state.update { it.copy(threads = n) }
    fun clearMessage() = _state.update { it.copy(message = null) }

    fun start() {
        val s = _state.value
        if (s.running) return
        val model = s.models.firstOrNull { it.path == s.selected }
        if (model == null) {
            _state.update { it.copy(message = "Add a GGUF model on the Models screen first.") }
            return
        }
        val device = s.device ?: return
        // Without a GPU llama.cpp can use, "GPU" and "Both" would only time the CPU again.
        // (2.38) The Vulkan test times where the model runs now (the usual GPU, or the CPU), then Vulkan.
        val plan = when {
            s.backend == BenchBackend.VULKAN && s.vulkanBuilt -> listOf(if (s.hasGpu) BenchBackend.GPU else BenchBackend.CPU, BenchBackend.VULKAN)
            !s.hasGpu -> listOf(BenchBackend.CPU)
            s.backend == BenchBackend.BOTH -> listOf(BenchBackend.GPU, BenchBackend.CPU)
            else -> listOf(s.backend)
        }
        // (2.42) A warm tablet runs slower, and would make the test say the wrong thing.
        val vulkanTest = s.backend == BenchBackend.VULKAN && s.vulkanBuilt
        if (vulkanTest && thermal() >= android.os.PowerManager.THERMAL_STATUS_MODERATE) {
            _state.update { it.copy(message = "The tablet is warm, which would skew the test. Try again once it has cooled down.") }
            return
        }
        _state.update { it.copy(stage = "Starting") }
        job = viewModelScope.launch {
            try {
                val done = ArrayList<BenchRun>()
                for ((i, backend) in plan.withIndex()) {
                    val label = if (plan.size > 1) "${backend.label}: " else ""
                    // (2.42) Between the two halves of the Vulkan test, a few minutes to cool, if needed.
                    if (vulkanTest && i > 0) coolDown { left -> _state.update { it.copy(stage = "Letting the tablet cool (${left}s)") } }
                    if (backend == BenchBackend.VULKAN) {
                        _state.update { it.copy(stage = label + "Opening Vulkan") }
                        if (engine.probeVulkan().isEmpty()) {
                            _state.update { it.copy(message = "Vulkan found no GPU it can use here, so there's nothing to compare.") }
                            break
                        }
                    }
                    val asked = when (backend) {
                        BenchBackend.VULKAN -> GpuSettings.VULKAN
                        BenchBackend.GPU -> GpuSettings.OPENCL
                        else -> null
                    }
                    val timing = engine.benchmark(model.file, asked, s.threads, thorough = vulkanTest) { stage ->
                        _state.update { it.copy(stage = label + stage) }
                    }
                    val run = Bench.run(
                        id = UUID.randomUUID().toString(), at = System.currentTimeMillis(),
                        model = model.file.name, modelName = model.displayName, asked = backend,
                        timing = timing, device = device.name
                    )
                    store.add(run)
                    done += run
                }
                // (2.38) Chats use Vulkan for this model only if it was clearly quicker.
                if (s.backend == BenchBackend.VULKAN && done.size == 2) {
                    val (now, vk) = done
                    val wins = Bench.vulkanWins(now, vk)
                    // (2.48) The result remembers the exact file measured (read off the main thread).
                    val stamp = if (wins) withContext(Dispatchers.IO) { runCatching { gpu.modelStamp(model.file) }.getOrDefault("") } else ""
                    val kept = gpu.setVulkan(model.file.name, wins, stamp)
                    val where = if (now.backend == "CPU") "CPU" else "usual GPU"
                    val times = "short turn %.1f s on Vulkan vs %.1f s on the %s; long turn %.1f s vs %.1f s".format(
                        java.util.Locale.ROOT, Bench.turnSeconds(vk), Bench.turnSeconds(now), where, Bench.longTurnSeconds(vk), Bench.longTurnSeconds(now)
                    )
                    _state.update {
                        it.copy(
                            message = when {
                                vk.fellBack -> "It couldn't run on Vulkan (the model may not fit), so nothing changes."
                                vk.longReadTps <= 0.0 || now.longReadTps <= 0.0 -> "The long turn didn't fit this model's context, so nothing changes."
                                wins && kept -> "Vulkan was quicker ($times). Chats with this model now use it."
                                wins -> "Vulkan was quicker ($times), but its driver's version couldn't be read, so chats stay as they are."
                                else -> "Vulkan wasn't clearly quicker ($times), so chats stay as they are."
                            }
                        )
                    }
                }
                if (!s.hasGpu && s.backend != BenchBackend.CPU && s.backend != BenchBackend.VULKAN) {
                    _state.update { it.copy(message = "No GPU llama.cpp can use here, so it ran on the CPU.") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(message = e.message?.takeIf { m -> m.isNotBlank() } ?: "The benchmark didn't finish.") }
            } finally {
                _state.update { it.copy(stage = null) }
            }
        }
    }

    private fun thermal(): Int = runCatching {
        (context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager).currentThermalStatus
    }.getOrDefault(android.os.PowerManager.THERMAL_STATUS_NONE)

    /** Waits (up to three minutes) while the tablet is warmer than "light". */
    private suspend fun coolDown(onWait: (Int) -> Unit) {
        var left = COOL_SECONDS
        while (left > 0 && thermal() >= android.os.PowerManager.THERMAL_STATUS_LIGHT) {
            onWait(left)
            kotlinx.coroutines.delay(5_000)
            left -= 5
        }
    }

    private companion object {
        const val COOL_SECONDS = 180
    }

    fun stop() {
        engine.stopBenchmark()
    }

    fun clearResults() {
        viewModelScope.launch { store.clear() }
    }

    /** The results as plain text, for the clipboard. */
    fun resultsText(): String {
        val s = _state.value
        val name = listOfNotNull(s.device?.name, s.device?.chip?.takeIf { it.isNotBlank() }).joinToString(" · ")
        val fmt = SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault())
        return Bench.asText(s.runs, name) { fmt.format(Date(it)) }
    }

    override fun onCleared() {
        // Leaving the screen ends a run; the model stays loaded for the next reply.
        if (job?.isActive == true) engine.stopBenchmark()
        super.onCleared()
    }
}
