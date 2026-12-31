package app.localmind.assistant.data.inference

import app.localmind.assistant.data.models.ModelFormat
import app.localmind.assistant.data.models.ModelLibrary
import app.localmind.assistant.domain.inference.EngineCapabilities
import app.localmind.assistant.domain.inference.EngineRuntimeState
import app.localmind.assistant.domain.inference.GenerationEvent
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.assistant.domain.inference.HardwareAccelerator
import app.localmind.assistant.domain.inference.LocalInferenceEngine
import app.localmind.assistant.domain.inference.ModelCompatibilityReport
import app.localmind.assistant.domain.inference.ModelSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The app's single inference engine. Loads whatever model is active in the [ModelLibrary]
 * and hands it to the runtime that understands its format:
 *   .gguf             -> llama.cpp
 *   .task / .litertlm -> MediaPipe (Google AI Edge)
 * Only one model is in memory at a time.
 */
@Singleton
class RoutingInferenceEngine @Inject constructor(
    private val mediaPipe: LiteRtLmInferenceEngine,
    private val llama: LlamaCppInferenceEngine,
    private val library: ModelLibrary,
    private val locator: ModelFileLocator,
    private val status: EngineStatus
) : LocalInferenceEngine {

    /**
     * Held while a model loads or unloads and, (1.76) for the whole of a reply. A chat bubble and
     * the app (or Ask beside) share one model, and the native runtime can't write two replies at
     * once or swap models under one: a second reply, a switch or an unload waits its turn.
     */
    private val switchMutex = Mutex()

    override val runtimeState: StateFlow<EngineRuntimeState> get() = status.state

    override suspend fun inspectModel(source: ModelSource): ModelCompatibilityReport =
        mediaPipe.inspectModel(source)

    /**
     * [modelId] is a model file name when a persona has its own model; anything else (or a file
     * that's gone) falls back to the default model chosen on the Models screen.
     */
    override suspend fun loadModel(modelId: String): Result<Unit> = switchMutex.withLock { loadLocked(modelId) }

    /** [loadModel]'s work; the caller holds [switchMutex]. */
    private suspend fun loadLocked(modelId: String): Result<Unit> {
        val file = library.fileNamed(modelId) ?: library.activeFile()
        return if (file == null) {
            if (mediaPipe.isLoaded) mediaPipe.unloadModel()
            if (llama.isLoaded) llama.unload()
            status.set(EngineRuntimeState.NoModelFound(locator.sideloadDir.absolutePath))
            Result.failure<Unit>(IllegalStateException("No model yet. Open the Models tab to import one."))
        } else when (ModelFormat.of(file)) {
            ModelFormat.GGUF -> {
                if (mediaPipe.isLoaded) mediaPipe.unloadModel()
                llama.loadFile(file)
            }
            ModelFormat.LITERT -> {
                if (llama.isLoaded) llama.unload()
                mediaPipe.loadFile(file)
            }
            null -> Result.failure<Unit>(IllegalStateException("Unsupported model file: ${file.name}"))
        }
    }

    /**
     * Times a GGUF model for the benchmark (1.52). Waits for any reply to finish, and frees a
     * LiteRT model first, so only one model is ever in memory.
     */
    suspend fun benchmark(file: java.io.File, backend: String?, threads: Int, thorough: Boolean = false, onStage: (String) -> Unit): app.localmind.assistant.domain.bench.BenchTiming =
        switchMutex.withLock {
        if (mediaPipe.isLoaded) mediaPipe.unloadModel()
        llama.benchmark(file, backend, threads, onStage, thorough)
        }

    /**
     * (2.57) For the safety check: loads the default model (a GGUF one) between replies and runs
     * [block] on llama.cpp, holding the same lock a reply does.
     */
    suspend fun <T> onActiveGguf(block: suspend (LlamaCppInferenceEngine) -> T): Result<T> = switchMutex.withLock {
        val loaded = loadLocked("")
        when {
            loaded.isFailure -> Result.failure(loaded.exceptionOrNull() ?: IllegalStateException("No model is loaded."))
            !llama.isLoaded -> Result.failure(IllegalStateException("The safety check needs a GGUF model: make one the default on the Models screen."))
            else -> Result.success(block(llama))
        }
    }

    /**
     * (2.38) Opens Vulkan (the experiment) and names its GPU, "" when there's none. (2.95.11) Between
     * replies, like everything that touches a GPU driver: opened in the middle of a reply's guarded
     * first try, a driver that crashed here would have been held against that reply's model.
     */
    suspend fun probeVulkan(): String = switchMutex.withLock { llama.probeVulkan() }

    /** (2.95.11) Starts llama.cpp if needed and names the GPU it can use; between replies, as [probeVulkan]. */
    suspend fun probeGpu(): String = switchMutex.withLock { llama.probeGpu() }

    fun stopBenchmark() = llama.stopBenchmark()

    override suspend fun unloadModel() {
        switchMutex.withLock {
        if (mediaPipe.isLoaded) mediaPipe.unloadModel()
        if (llama.isLoaded) llama.unload()
        status.set(EngineRuntimeState.Idle)
        }
    }

    /** (2.96.1) What is being read ahead right now, or null. Guarded by [aheadLock], so a stop meant for it can't reach a reply that begins just after. */
    private var ahead: GenerationRequest? = null
    private val aheadLock = Any()

    /** Stops what is being read ahead unless it's what [request] needs. What was read by then is kept. */
    private fun stopReadingFor(request: GenerationRequest) = synchronized(aheadLock) {
        if (ahead?.leadsTo(request) == false) llama.cancel()
    }

    private fun GenerationRequest.leadsTo(next: GenerationRequest): Boolean =
        modelId == next.modelId && personaSystemInstruction == next.personaSystemInstruction &&
            (recentMessages.isEmpty() || conversationId == next.conversationId)

    override suspend fun readAhead(request: GenerationRequest) {
        stopReadingFor(request)
        switchMutex.withLock {
            llama.begin()
            synchronized(aheadLock) { ahead = request }
            try {
                if (loadLocked(request.modelId).isSuccess && llama.isLoaded) llama.readAhead(request)
            } finally {
                synchronized(aheadLock) { ahead = null }
            }
        }
    }

    override fun generate(request: GenerationRequest): Flow<GenerationEvent> = flow {
        stopReadingFor(request)
        switchMutex.withLock {
            llama.begin()
            val loaded = loadLocked(request.modelId)
            if (loaded.isFailure) {
                emit(
                    GenerationEvent.Error(
                        code = "NO_MODEL",
                        userMessage = loaded.exceptionOrNull()?.message ?: "No model is loaded.",
                        recommendedAction = "Open the Models tab and pick or import a model.",
                        technicalDetails = loaded.exceptionOrNull()?.toString() ?: "load failed"
                    )
                )
            } else {
                // (2.95.11) A reply nobody waits for any more (its page closed, its job cancelled)
                // stops the native side too: a call into it can't be interrupted, only told, and a
                // long prompt would otherwise be read to its end with every other reply waiting.
                emitAll(if (llama.isLoaded) llama.generate(request).whenAbandoned { llama.cancel() } else mediaPipe.generate(request))
            }
        }
    }

    override suspend fun cancelGeneration() {
        llama.cancel()
        mediaPipe.cancelGeneration()
    }

    override fun capabilities(): EngineCapabilities = EngineCapabilities(
        engineId = "slothllama-router",
        engineName = "llama.cpp + Google AI Edge",
        supportedFormats = setOf("gguf", "litertlm", "task"),
        supportedQuantizations = setOf("Q2_K", "Q3_K", "Q4_K_M", "Q5_K_M", "Q6_K", "Q8_0", "F16", "INT4", "INT8"),
        maxContextWindow = 32768,
        availableAccelerators = setOf(HardwareAccelerator.CPU, HardwareAccelerator.GPU),
        supportsStreaming = true
    )
}
