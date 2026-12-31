package app.localmind.assistant.data.inference

import android.content.Context
import android.os.SystemClock
import android.util.Log
import app.localmind.assistant.domain.inference.EngineRuntimeState
import app.localmind.assistant.domain.inference.GenerationEvent
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.llama.LlamaNative
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.dictionary.ReplyPolisher
import app.localmind.assistant.data.models.ModelLibrary
import app.localmind.assistant.data.settings.AssistantSettingsStore
import app.localmind.assistant.domain.bench.Bench
import app.localmind.assistant.domain.bench.BenchTiming
import app.localmind.assistant.domain.attachments.Attachments
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs GGUF models with llama.cpp — the format almost every open model on Hugging Face ships in.
 *
 * The native side keeps one chat in memory. We mirror what it holds; when the next request
 * continues that same chat, only the new user turn is processed (fast). When it doesn't
 * (another conversation, an edit, a regenerate, a persona change), the conversation is
 * replayed once with [LlamaNative.loadConversation].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LlamaCppInferenceEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val promptAssembler: SecurePromptAssembler,
    private val status: EngineStatus,
    private val gpu: GpuSettings,
    private val library: ModelLibrary,
    private val attachments: AttachmentStore,
    private val polisher: ReplyPolisher,
    private val settings: AssistantSettingsStore,
    private val replyTools: app.localmind.assistant.data.tools.ReplyToolExecutor
) {
    /** Settings → Assistant → Model engine (1.63): the context and cache need a reload, the rest don't. */
    private data class EngineOptions(val context: Int, val cache8Bit: Boolean, val modelTemplate: Boolean, val savedStarts: Boolean)

    private fun currentOptions() = EngineOptions(
        settings.contextTokens.value, settings.cache8Bit.value, settings.modelTemplate.value, settings.savedStarts.value
    )

    /** Where a persona's read prompt is kept (the app's private cache: never backed up). */
    private val savedStartsDir: File get() = File(context.cacheDir, "saved-starts")

    /** Hands [o] to llama.cpp; turning saved starts off also deletes the ones kept. */
    private fun applyOptions(o: EngineOptions) {
        val dir = if (o.savedStarts) savedStartsDir.apply { mkdirs() }.absolutePath else {
            savedStartsDir.listFiles()?.forEach { it.delete() }
            ""
        }
        LlamaNative.setEngineOptions(o.modelTemplate, o.cache8Bit, dir)
    }

    @Volatile private var loadedOptions: EngineOptions? = null

    /** Every native call happens on this one thread. */
    private val nativeThread = Dispatchers.IO.limitedParallelism(1)

    @Volatile private var loadedFile: File? = null
    @Volatile private var loadedContext: Int = 0
    /** Whether the loaded model was asked to use the GPU (so a change of setting reloads it). */
    /** (2.38) The GPU backend the loaded model was asked to use (null = the CPU). */
    @Volatile private var loadedWantsGpu: String? = null
    /** The loaded model really is on the GPU (it may have fallen back to the CPU). */
    @Volatile private var loadedOnGpu: Boolean = false
    /** The first reply after a GPU load is still part of the crash-guarded attempt. */
    private var gpuAttemptOpen = false
    /** (role, content) pairs the native chat currently holds, or null if unknown. */
    private var nativeChat: List<Pair<String, String>>? = null

    @Volatile private var cancelRequested = false
    /** A reply is being written: its tokens come between suspensions, so nothing may unload it. */
    @Volatile private var replying = false

    val isLoaded: Boolean get() = loadedFile != null

    /** Starts the native side if needed and reports which GPU (if any) llama.cpp can use. Through [RoutingInferenceEngine.probeGpu], between replies. */
    suspend fun probeGpu(): String = withContext(nativeThread) {
        initNative()
        gpu.gpuName.value.orEmpty()
    }

    private fun initNative(vulkanAsked: Boolean = false) {
        LlamaNative.ensureInitialized(context.applicationInfo.nativeLibraryDir, gpu.kernelCacheDir)
        if (gpu.gpuName.value == null) {
            val name = runCatching { LlamaNative.gpuName() }.getOrDefault("")
            gpu.reportGpu(name)
            Log.i(TAG, if (name.isEmpty()) "No GPU backend; models run on the CPU" else "GPU available: $name")
        }
        // (2.38) Vulkan only when it's being tried, or a model measured faster on it is in use;
        // guarded, since a driver can take the app down as it opens.
        if (gpu.wantsVulkan(vulkanAsked)) {
            gpu.beginVulkan()
            val name = runCatching { LlamaNative.loadVulkan(context.applicationInfo.nativeLibraryDir) }.getOrDefault("")
            // (2.48) The driver's own version, read inside the same guard.
            val driver = if (name.isEmpty()) "" else runCatching { LlamaNative.vulkanDriver() }.getOrDefault("")
            gpu.endVulkan(name, driver)
            Log.i(TAG, if (name.isEmpty()) "Vulkan: no GPU" else "Vulkan GPU: $name")
        }
    }

    /** (2.38) Opens Vulkan for the benchmark, and names its GPU ("" when there's none). Through [RoutingInferenceEngine.probeVulkan], between replies. */
    suspend fun probeVulkan(): String = withContext(nativeThread) {
        initNative(vulkanAsked = true)
        gpu.vulkanName.value.orEmpty()
    }

    suspend fun loadFile(file: File): Result<Unit> = withContext(nativeThread) {
        runCatching { initNative() }
        // (2.48) A Vulkan result counts only for the very file it was measured on.
        gpu.checkVulkanModel(file)
        val wantGpu = gpu.backendFor(file.name)
        val options = currentOptions()
        val loaded = loadedOptions
        if (loadedFile == file && loadedWantsGpu == wantGpu && loaded != null &&
            loaded.context == options.context && loaded.cache8Bit == options.cache8Bit
        ) {
            // The template and saved starts change without a reload (the chat is replayed).
            if (loaded != options) {
                runCatching { applyOptions(options) }
                loadedOptions = options
                nativeChat = null
            }
            return@withContext Result.success(Unit)
        }
        unloadOnThread()
        runCatching {
            ModelLibrary.ggufProblem(file)?.let { error("${file.name} can't be loaded: $it.") }
            initNative()
            applyOptions(options)
            val onGpu = if (wantGpu != null) loadOnGpu(file, options.context, wantGpu) else false
            if (!onGpu) loadOnCpu(file, options.context)
            loadedOptions = options
            loadedFile = file
            loadedWantsGpu = wantGpu
            loadedOnGpu = onGpu
            loadedContext = LlamaNative.contextSize()
            nativeChat = null
            val gpuName = if (onGpu) gpu.nameFor(wantGpu)?.let(::shortGpuName) else null
            status.set(
                EngineRuntimeState.Ready(
                    file.name, loadedContext, canThink = LlamaNative.supportsThinking(), gpu = gpuName,
                    canSee = library.projectorFor(file) != null
                )
            )
            Log.i(TAG, "Loaded ${file.name} on ${gpuName ?: "CPU"}, context=$loadedContext, 8-bit cache=${LlamaNative.cacheIs8Bit()}, " +
                "own template=${LlamaNative.usesModelTemplate()}\n${LlamaNative.systemInfo()}")
            Unit
        }.onFailure { e ->
            loadedFile = null
            gpu.endAttempt()
            gpuAttemptOpen = false
            status.set(EngineRuntimeState.Failed(file.name, e.message ?: e.toString()))
            Log.e(TAG, "Load failed for ${file.absolutePath}", e)
        }
    }

    /**
     * Tries the whole model on the GPU. Returns false (with nothing loaded) when the GPU can't hold
     * it, so the caller falls back to the CPU. A hard GPU crash is caught by [GpuSettings] instead.
     */
    private fun loadOnGpu(file: File, contextTokens: Int, backend: String): Boolean {
        val note = when {
            backend == GpuSettings.VULKAN -> "Loading on the GPU (Vulkan)"
            gpu.firstGpuSetup() -> "Setting up the GPU (first time, about a minute)"
            else -> "Loading on the GPU"
        }
        status.set(EngineRuntimeState.Loading(file.name, note))
        // (2.38) The chosen backend's GPU only (native code never spreads a model over two).
        LlamaNative.setGpuBackend(backend)
        gpu.beginAttempt(file.name)
        if (LlamaNative.load(file.absolutePath, ALL_LAYERS) != 0) {
            Log.w(TAG, "GPU load failed for ${file.name}; using the CPU")
            gpu.endAttempt()
            return false
        }
        val rc = LlamaNative.prepare(contextTokens, /* warmup */ true)
        if (rc != 0) {
            Log.w(TAG, "GPU context failed for ${file.name} (rc=$rc); using the CPU")
            LlamaNative.unload()
            gpu.endAttempt()
            return false
        }
        // Loaded and warmed up. The first reply is guarded again in generate(), because reading a
        // real prompt uses GPU kernels the warm-up didn't.
        gpu.endAttempt()
        gpuAttemptOpen = true
        return true
    }

    private fun loadOnCpu(file: File, contextTokens: Int) {
        status.set(EngineRuntimeState.Loading(file.name))
        check(LlamaNative.load(file.absolutePath, 0) == 0) {
            "llama.cpp couldn't open ${file.name} — the architecture may be unsupported or the file damaged."
        }
        if (LlamaNative.prepare(contextTokens, /* warmup */ false) != 0) {
            LlamaNative.unload()
            error("Not enough memory to set up ${file.name}. Try a smaller model or quantization (e.g. Q4_K_M), " +
                "or a shorter context in Settings → Assistant.")
        }
    }

    /**
     * Times [file] for the benchmark (1.52): it's loaded on [backend]'s GPU (2.38: OpenCL or Vulkan) when it can
     * take it (else on the CPU), then reads [Bench.PROMPT] and writes [Bench.WRITE_TOKENS] tokens,
     * [Bench.RUNS] times, with [threads] CPU threads. Runs on the native thread, so never alongside
     * a reply. The model stays loaded afterwards, with the usual threads, and the chat is replayed
     * on its next reply. [stopBenchmark] ends it early.
     */
    suspend fun benchmark(file: File, backend: String?, threads: Int, onStage: (String) -> Unit, thorough: Boolean = false): BenchTiming = withContext(nativeThread) {
        // A reply in progress suspends between tokens; unloading its model then would break it.
        check(!replying) { "A reply is still being written. Try again when it's finished." }
        begin()
        initNative(vulkanAsked = backend == GpuSettings.VULKAN)
        unloadOnThread()
        try {
            ModelLibrary.ggufProblem(file)?.let { error("${file.name} can't be loaded: $it.") }
            onStage("Loading ${file.nameWithoutExtension}")
            val loadStart = SystemClock.elapsedRealtime()
            // The same rules as a chat: no GPU, or a model that took the app down on it, means the CPU.
            val options = currentOptions()
            applyOptions(options)
            val gpuOk = backend != null && gpu.nameFor(backend) != null && file.name !in gpu.cpuOnlyModels.value &&
                loadOnGpu(file, options.context, backend)
            if (!gpuOk) loadOnCpu(file, options.context)
            loadedOptions = options
            val loadMillis = SystemClock.elapsedRealtime() - loadStart
            loadedFile = file
            loadedWantsGpu = backend
            loadedOnGpu = gpuOk
            loadedContext = LlamaNative.contextSize()
            nativeChat = null
            status.set(
                EngineRuntimeState.Ready(
                    file.name, loadedContext, canThink = LlamaNative.supportsThinking(),
                    gpu = if (gpuOk) gpu.nameFor(backend)?.let(::shortGpuName) else null,
                    canSee = library.projectorFor(file) != null
                )
            )
            val used = LlamaNative.setThreads(threads)
            LlamaNative.setThinking(false)
            val reads = ArrayList<Double>()
            val writes = ArrayList<Double>()
            var promptTokens = 0
            // (2.42) The thorough test (Vulkan's) starts with a run that isn't counted: a GPU
            // builds its shaders on first use, which would make run 1 look slow.
            val first = if (thorough) 0 else 1
            for (run in first..Bench.RUNS) {
                if (cancelRequested) error("Stopped.")
                onStage(if (run == 0) "Warming up" else "Run $run of ${Bench.RUNS}")
                check(LlamaNative.loadConversation(arrayOf("system"), arrayOf(Bench.SYSTEM)) == 0) { "The model couldn't start the test." }
                LlamaNative.setSampling(BENCH_TEMPERATURE, TOP_P, TOP_K)
                val before = LlamaNative.usedTokens()
                // The first reading on the GPU is guarded like a chat's first reply.
                if (gpuAttemptOpen) gpu.beginAttempt(file.name)
                val t0 = SystemClock.elapsedRealtime()
                val rc = LlamaNative.processUserPrompt(Bench.PROMPT, Bench.WRITE_TOKENS)
                if (rc == LlamaNative.STOPPED) error("Stopped.")
                check(rc == 0) { "The model couldn't read the test prompt." }
                val t1 = SystemClock.elapsedRealtime()
                promptTokens = LlamaNative.usedTokens() - before
                var written = 0
                while (written < Bench.WRITE_TOKENS && !cancelRequested) {
                    // An empty piece is still a token (half of a character), so it counts.
                    LlamaNative.generateNextToken() ?: break
                    written++
                }
                val t2 = SystemClock.elapsedRealtime()
                if (gpuAttemptOpen) {
                    gpu.endAttempt()
                    gpuAttemptOpen = false
                }
                if (cancelRequested) error("Stopped.")
                if (run == 0) continue
                reads += Bench.tps(promptTokens, t1 - t0)
                writes += Bench.tps(written, t2 - t1)
            }
            // (2.42) Then a long turn, as a chat with context reads, when the context holds it.
            val longReads = ArrayList<Double>()
            val longWrites = ArrayList<Double>()
            var longTokens = 0
            if (thorough && loadedContext >= Bench.LONG_READ_TOKENS + Bench.LONG_WRITE_TOKENS + 400) {
                for (run in 1..Bench.LONG_RUNS) {
                    if (cancelRequested) error("Stopped.")
                    onStage("Long turn $run of ${Bench.LONG_RUNS}")
                    check(LlamaNative.loadConversation(arrayOf("system"), arrayOf(Bench.SYSTEM)) == 0) { "The model couldn't start the test." }
                    LlamaNative.setSampling(BENCH_TEMPERATURE, TOP_P, TOP_K)
                    val before = LlamaNative.usedTokens()
                    val t0 = SystemClock.elapsedRealtime()
                    val rc = LlamaNative.processUserPrompt(Bench.LONG_PROMPT, Bench.LONG_WRITE_TOKENS)
                    if (rc == LlamaNative.STOPPED) error("Stopped.")
                    if (rc != 0) break
                    val t1 = SystemClock.elapsedRealtime()
                    longTokens = LlamaNative.usedTokens() - before
                    var written = 0
                    while (written < Bench.LONG_WRITE_TOKENS && !cancelRequested) {
                        LlamaNative.generateNextToken() ?: break
                        written++
                    }
                    val t2 = SystemClock.elapsedRealtime()
                    if (cancelRequested) error("Stopped.")
                    longReads += Bench.tps(longTokens, t1 - t0)
                    longWrites += Bench.tps(written, t2 - t1)
                }
            }
            val memoryMb = (android.os.Debug.getPss() / 1024).toInt()
            BenchTiming(
                gpuOk, used, promptTokens, reads, writes, loadMillis, memoryMb, vulkan = gpuOk && backend == GpuSettings.VULKAN,
                longPromptTokens = longTokens, longReadTps = longReads, longWriteTps = longWrites
            )
        } catch (e: Throwable) {
            gpu.endAttempt()
            gpuAttemptOpen = false
            unloadOnThread()
            status.set(EngineRuntimeState.Idle)
            throw e
        } finally {
            // Replies always use the usual threads, and the chat is replayed before the next one.
            if (loadedFile != null) runCatching { LlamaNative.setThreads(0) }
            nativeChat = null
            begin()
        }
    }

    fun stopBenchmark() = cancel()

    suspend fun unload() = withContext(nativeThread) { unloadOnThread() }

    private fun unloadOnThread() {
        if (loadedFile != null) {
            runCatching { LlamaNative.unload() }
        }
        loadedFile = null
        loadedOptions = null
        loadedContext = 0
        loadedWantsGpu = null
        loadedOnGpu = false
        nativeChat = null
        gpuAttemptOpen = false
    }

    /** Stop: the reply ends at its next token or, (2.95.11) while its prompt is still being read, there. From any thread. */
    fun cancel() {
        cancelRequested = true
        runCatching { LlamaNative.stop(true) }
    }

    /**
     * (2.95.11) A new reply or test begins: a Stop meant for the last one is forgotten. Called before
     * the model loads, not after, so a Stop tapped while it loads still counts.
     */
    fun begin() {
        cancelRequested = false
        runCatching { LlamaNative.stop(false) }
    }

    /**
     * (2.96.1) Reads the instructions and earlier messages a reply to [request] starts from. Nothing
     * happens when they're already in the model's memory. On a GPU that hasn't yet written its first
     * reply it's guarded against a driver crash as that reply is. The caller has called [begin].
     */
    suspend fun readAhead(request: GenerationRequest) = withContext(nativeThread) {
        val file = loadedFile
        if (file == null || cancelRequested || replying) return@withContext
        val thinks = request.allowThinking && LlamaNative.supportsThinking()
        LlamaNative.setThinking(thinks)
        val chat = chatFor(request, thinks, hasPhoto = false)
        if (nativeChat == chat.history) return@withContext
        nativeChat = null
        val guarded = gpuAttemptOpen || (loadedOnGpu && loadedWantsGpu == GpuSettings.VULKAN && gpu.vulkanGuarded(file.name))
        if (guarded) gpu.beginAttempt(file.name)
        val rc = try {
            readChat(chat)
        } finally {
            if (guarded) gpu.endAttempt()
        }
        // Not to be mistaken for a chat already read when it was stopped or didn't fit: the reply says so itself.
        if (rc == 0) nativeChat = chat.history
    }

    /** Has native code hold [chat]'s instructions and earlier messages, telling it which part to keep for next time. */
    private fun readChat(chat: NativeChat): Int {
        // Only the app's own words are kept, and only where a request says what changes (chats do).
        LlamaNative.setStart(if (chat.effective.changingInstruction.isBlank()) "" else chat.effective.personaSystemInstruction.trim())
        return LlamaNative.loadConversation(
            chat.history.map { it.first }.toTypedArray(),
            chat.history.map { it.second }.toTypedArray()
        )
    }

    /** A reply to [request] from the loaded model. The caller has called [begin]. */
    fun generate(request: GenerationRequest): Flow<GenerationEvent> = flow {
        val startTime = SystemClock.elapsedRealtime()
        val file = loadedFile
        if (file == null) {
            emit(
                GenerationEvent.Error(
                    code = "NO_MODEL",
                    userMessage = "No model is loaded.",
                    recommendedAction = "Open the Models tab and pick a model.",
                    technicalDetails = "llama.cpp engine has no model"
                )
            )
            return@flow
        }

        // (2.95.11) Stopped while the model was loading.
        if (cancelRequested) {
            emit(GenerationEvent.Canceled(""))
            return@flow
        }

        // Reasoning models think only when asked; thinking needs extra room for the hidden reasoning.
        val thinks = request.allowThinking && LlamaNative.supportsThinking()
        LlamaNative.setThinking(thinks)

        // A photo in this message (only the first counts) takes several hundred positions.
        val photo = Attachments.photosIn(request.userPrompt).firstOrNull()

        val chat = chatFor(request, thinks, photo != null)
        val (effective, plan, desiredChat, userText) = chat
        emit(GenerationEvent.Started(request.modelId, plan.estimatedTokenCount))

        val projector = if (photo != null) library.projectorFor(file) else null
        if (photo != null && projector == null) {
            emit(
                GenerationEvent.Error(
                    code = "NO_VISION",
                    userMessage = "${file.nameWithoutExtension} can't see photos yet.",
                    recommendedAction = "Models → this model → Photos: add its vision file (mmproj) from the same Hugging Face page.",
                    technicalDetails = "no mmproj for ${file.name}"
                )
            )
            return@flow
        }
        val image = photo?.let { attachments.rgbFor(it) }
        if (photo != null && image == null) {
            emit(
                GenerationEvent.Error(
                    code = "PHOTO_MISSING",
                    userMessage = "That photo isn't on the tablet any more.",
                    recommendedAction = "Attach it again.",
                    technicalDetails = "missing $photo"
                )
            )
            return@flow
        }

        // First reply after a GPU load, or the first photo on the GPU: guarded, so a driver crash
        // puts that model (or its photos) on the CPU next time.
        val visionKey = file.name + GpuSettings.VISION_SUFFIX
        val visionOnGpu = photo != null && loadedOnGpu && gpu.allowsGpu(visionKey)
        val guardKey = when {
            visionOnGpu && !LlamaNative.hasProjector() -> visionKey
            gpuAttemptOpen -> file.name
            // (2.42) A model new to Vulkan is guarded for its first replies, not just the first:
            // a mobile driver tends to fail later, at a long context, not in a short test.
            loadedOnGpu && loadedWantsGpu == GpuSettings.VULKAN && gpu.vulkanGuarded(file.name) -> file.name
            else -> null
        }
        if (guardKey != null) gpu.beginAttempt(guardKey)
        val guarded = guardKey != null
        // Whether the model wrote anything: only then has a guarded reply shown the GPU works.
        var wrote = false
        try {
            if (projector != null && !LlamaNative.hasProjector()) {
                status.set(EngineRuntimeState.Loading(file.name, "Getting ready to see photos"))
                // (2.95.4) Walked end to end before llama.cpp reads it, as the chat model is when it loads.
                val refused = ModelLibrary.ggufProblem(projector)
                val rc = if (refused != null) -1 else LlamaNative.loadProjector(projector.absolutePath, visionOnGpu)
                status.set(
                    EngineRuntimeState.Ready(
                        file.name, loadedContext, canThink = LlamaNative.supportsThinking(),
                        gpu = if (loadedOnGpu) gpu.nameFor(loadedWantsGpu)?.let(::shortGpuName) else null, canSee = rc == 0
                    )
                )
                if (rc != 0) {
                    emit(
                        GenerationEvent.Error(
                            code = "VISION_LOAD_FAILED",
                            userMessage = when {
                                refused != null -> "The vision file added to this model can't be used: $refused."
                                rc == 2 -> "The vision file added to this model isn't a vision projector."
                                else -> "The vision file couldn't be loaded with this model; it may be for a different model."
                            },
                            recommendedAction = "Models → this model → Photos: remove it and add the mmproj from the model's own Hugging Face page.",
                            technicalDetails = refused?.let { "GgufCheck: $it" } ?: "loadProjector returned $rc"
                        )
                    )
                    return@flow
                }
            }
            if (nativeChat != desiredChat) {
                val rc = readChat(chat)
                if (rc == LlamaNative.STOPPED) {
                    nativeChat = null
                    emit(GenerationEvent.Canceled(""))
                    return@flow
                }
                if (rc != 0) {
                    nativeChat = null
                    emit(
                        GenerationEvent.Error(
                            code = "CONTEXT_PREFILL_FAILED",
                            userMessage = if (rc == 1) "This conversation is too long for the model's memory." else "The model failed to read the conversation.",
                            recommendedAction = "Start a new chat, or use a model with a longer context.",
                            technicalDetails = "loadConversation returned $rc"
                        )
                    )
                    return@flow
                }
                Log.i(TAG, "Replayed ${desiredChat.size} messages")
            }
            // From here until a clean end-of-turn, the native chat no longer matches our mirror.
            nativeChat = null

            LlamaNative.setSampling(request.temperature, TOP_P, TOP_K)
            // A persona's cards keep their lines once one starts (Settings → Assistant → Shape cards).
            request.shape?.takeIf { settings.shapeCards.value }?.let { shape ->
                if (LlamaNative.setGrammar(shape.grammar, shape.triggers.toTypedArray()) != 0) {
                    Log.w(TAG, "Card grammar didn't parse; the reply is free")
                }
            }
            val promptRc = if (image != null) {
                LlamaNative.processUserPromptWithImage(
                    userText.ifBlank { "Describe this photo." }, image.rgb, image.width, image.height, effective.maxOutputTokens
                )
            } else {
                LlamaNative.processUserPrompt(userText, effective.maxOutputTokens)
            }
            if (promptRc == LlamaNative.STOPPED) {
                emit(GenerationEvent.Canceled(""))
                return@flow
            }
            if (promptRc != 0) {
                emit(
                    GenerationEvent.Error(
                        code = "PROMPT_FAILED",
                        userMessage = when {
                            // (2.46) Text in the chat would have read as the model's own markers.
                            promptRc == 5 -> "Something in this chat (a page, a file, a memory or its summary) would have read as " +
                                "the model's own markers, so it wasn't sent. Start a new chat without it."
                            image != null && promptRc == 1 -> "The photo doesn't fit in the model's memory with this chat."
                            image != null && promptRc == 4 -> "The model couldn't read that photo."
                            else -> "The model couldn't process that message."
                        },
                        recommendedAction = if (promptRc == 5) "Start a new chat."
                        else if (image != null && promptRc == 1) "Start a new chat and attach the photo there."
                        else "Try again, or start a new chat.",
                        technicalDetails = "processUserPrompt failed ($promptRc)"
                    )
                )
                return@flow
            }

            // When the prompt opened "<think>", the reply starts inside it.
            val filter = ReplyFilter(startsThinking = LlamaNative.promptOpensThink())
            var pieces = 0
            var firstTokenAt = 0L
            // Small models sometimes get stuck repeating a line; stop as soon as that happens.
            val shown = StringBuilder()
            var looped = false
            // (1.65) Calls the model makes while it answers: found in what it wrote (outside any
            // reasoning), worked out here, and their results written back into the reply.
            var toolScan = 0
            var calls = 0
            // (2.53) Once a lookup reads outside text (the library, Wikipedia), the rest of the reply is treated as in such a chat.
            var outside = request.outsideText
            val looked = mutableListOf<app.localmind.assistant.domain.attachments.ToolResult>()
            try {
                while (!cancelRequested && !filter.stopped) {
                    val piece = LlamaNative.generateNextToken() ?: break
                    if (piece.isEmpty()) continue
                    pieces++
                    if (pieces == 1) {
                        wrote = true
                        firstTokenAt = SystemClock.elapsedRealtime()
                        // The GPU has now read a real prompt and written a token: it works with this model.
                        if (gpuAttemptOpen) gpu.worked(file.name)
                        gpuAttemptOpen = false
                    }
                    val visible = filter.push(piece)
                    if (request.replyTools && piece.contains('>')) {
                        val said = ReplyFilter.withoutThinking(filter.rawText)
                        val found = app.localmind.assistant.domain.tools.ReplyTools.next(said, toolScan)
                        if (found != null) {
                            toolScan = found.end
                            calls++
                            val step = if (calls > app.localmind.assistant.domain.tools.ReplyTools.MAX_CALLS) {
                                app.localmind.assistant.data.tools.ToolStep("That's the most lookups for one reply; answer with what you have.")
                            } else replyTools.run(found.call, request.speechLanguage, outside = outside)
                            if (step.outside) outside = true
                            step.shown?.let { looked += it }
                            if (step.shown != null || step.proposal != null) emit(GenerationEvent.ToolUsed(step.shown, step.proposal))
                            val result = "\n<result>" + app.localmind.assistant.domain.tools.ReplyTools.resultText(
                                promptAssembler.sanitizeUntrustedPassage(step.forModel) {}
                            ) + "</result>\n"
                            if (LlamaNative.appendToReply(result) != 0) {
                                Log.w(TAG, "No room for a tool's result; the reply ends here")
                                break
                            }
                        }
                    }
                    if (visible.isNotEmpty()) {
                        emit(GenerationEvent.TokenDelta(visible))
                        shown.append(visible)
                        if (RepeatGuard.period(shown) > 0) {
                            looped = true
                            Log.w(TAG, "Reply started repeating itself; stopped")
                            break
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(
                    GenerationEvent.Error(
                        code = "RUNTIME_EXCEPTION",
                        userMessage = "The model stopped with an error.",
                        recommendedAction = "Try again; if it repeats, reload the model from the Models tab.",
                        technicalDetails = e.message ?: e.toString()
                    )
                )
                return@flow
            }

            val (tail, rawReply) = filter.finish()
            if (tail.isNotEmpty()) emit(GenerationEvent.TokenDelta(tail))
            // Keep one copy of a repeated block, then check the readings against the dictionary.
            val unrepeated = if (looped) RepeatGuard.trim(rawReply) else rawReply
            val visibleReply = if (cancelRequested) unrepeated else polisher.polish(unrepeated, request.speechLanguage)

            if (cancelRequested) {
                emit(GenerationEvent.Canceled(visibleReply))
                return@flow
            }

            // Clean end-of-turn: the native chat now equals history + this exchange.
            val endedCleanly = LlamaNative.lastStopWasEog()
            if (endedCleanly) {
                // Recorded as the next turn's history will describe it, so no replay is needed
                // (and the model keeps the photo it actually saw).
                // (1.65) With the lines of what it looked up, as the stored reply will read next turn.
                val stored = if (looked.isEmpty()) visibleReply else forModel(Attachments.toolsBlock(looked) + visibleReply, earlier = true)
                nativeChat = desiredChat + listOf("user" to forModel(plan.userPrompt, earlier = true), "assistant" to stored)
            }
            // Generation speed only (from the first token), not the wait while the prompt is read.
            val decodeStart = if (firstTokenAt > 0) firstTokenAt else startTime
            val elapsedSec = (SystemClock.elapsedRealtime() - decodeStart).coerceAtLeast(100) / 1000f
            emit(
                GenerationEvent.Completed(
                    fullText = visibleReply,
                    citationsUsed = plan.includedPassages,
                    tokensGenerated = pieces,
                    tokensPerSecond = if (pieces > 1) (pieces - 1) / elapsedSec else 0f,
                    peakMemoryMb = usedMemoryMb(),
                    contextUsed = LlamaNative.usedTokens(),
                    contextSize = loadedContext,
                    stoppedAtLimit = !endedCleanly && !filter.stopped && !looped && pieces > 0,
                    historyTrimmed = plan.trimmed
                )
            )
        } finally {
            // Any ending we get to see (done, error, cancel) wasn't a crash.
            if (guarded) gpu.endAttempt()
            // (2.95.11) One that failed or was stopped before its first word doesn't count as gone through.
            if (guarded && wrote && loadedWantsGpu == GpuSettings.VULKAN) gpu.vulkanReplyDone(file.name)
        }
    }
        // While a reply is being written the benchmark won't start (see [benchmark]).
        .onStart { replying = true }
        .onCompletion { replying = false }
        .flowOn(nativeThread)

    private fun usedMemoryMb(): Int =
        (android.os.Debug.getNativeHeapAllocatedSize() / (1024 * 1024)).toInt()

    /**
     * Message text as the model reads it (see [Attachments.forModel]). The message being sent
     * has its photo as pixels and its library passages in full; [earlier] ones only mention them.
     */
    /**
     * (2.57) The chat a reply to [request] is written from, as native code is given it: the plan,
     * the messages before (role to text) and the message being answered. Replies and the safety
     * check both use this, so the check sees exactly what a reply would.
     */
    private data class NativeChat(
        val effective: GenerationRequest,
        val plan: ChatPlan,
        val history: List<Pair<String, String>>,
        val user: String
    )

    private suspend fun chatFor(request: GenerationRequest, thinks: Boolean, hasPhoto: Boolean): NativeChat {
        // Budget against the real context; keep room for the reply (and the photo).
        val effective = request.copy(
            // (1.65) The model is told how to look things up; the saves it may only offer.
            personaSystemInstruction = if (request.replyTools) request.personaSystemInstruction.trimEnd() + "\n\n" +
                app.localmind.assistant.domain.tools.ReplyTools.instructions(
                    saves = true, wiki = replyTools.hasWikipedia(),
                    // (2.28) The calendar only when it may be read; the web only when the Lobster is set up.
                    calendar = replyTools.canReadCalendar(),
                    // (2.32) Not in a chat holding outside text: a page can't get its words sent on.
                    web = replyTools.canAskLobster() && !request.outsideText
                ) else request.personaSystemInstruction,
            totalContextBudgetTokens = loadedContext - if (hasPhoto) PHOTO_TOKENS else 0,
            maxOutputTokens = if (thinks) minOf(request.maxOutputTokens + THINKING_TOKENS, loadedContext / 2)
            else minOf(request.maxOutputTokens, loadedContext / 3)
        )
        val plan = promptAssembler.planChat(effective)
        // Earlier photos are only mentioned (the model saw them when they were sent and, while
        // the chat stays loaded, still remembers them); documents are marked as reference data.
        val desiredChat = buildList {
            add("system" to plan.systemText)
            plan.history.forEach { add(it.role.lowercase() to forModel(it.content, earlier = true)) }
        }
        return NativeChat(effective, plan, desiredChat, forModel(plan.userPrompt, earlier = false))
    }

    /** (2.57) Safety check: structure markers [text] still holds after defusing (0 is right; -1 with no model). */
    suspend fun markersAfterDefusing(text: String): Int = withContext(nativeThread) {
        if (!isLoaded) -1 else LlamaNative.markersAfterDefusing(text)
    }

    /** (2.57) Safety check: whether the prompt a reply to [request] would read passes the marker check. */
    suspend fun passesMarkerCheck(request: GenerationRequest): Boolean = withContext(nativeThread) {
        if (!isLoaded) return@withContext false
        val (_, _, chat, user) = chatFor(request, thinks = false, hasPhoto = false)
        LlamaNative.promptPassesMarkerCheck(chat.map { it.first }.toTypedArray(), chat.map { it.second }.toTypedArray(), user)
    }

    private fun forModel(content: String, earlier: Boolean): String =
        Attachments.forModel(content, if (earlier) EARLIER_PHOTO else "", earlier) { text ->
            promptAssembler.sanitizeUntrustedPassage(text) {}
        }

    /** "QUALCOMM Adreno(TM) 750" → "Adreno 750". */
    private fun shortGpuName(raw: String): String =
        raw.replace("(TM)", "").replace("QUALCOMM", "", ignoreCase = true)
            .replace(Regex("\\s+"), " ").trim().ifEmpty { "GPU" }

    private companion object {
        const val TAG = "LlamaCppEngine"
        /** n_gpu_layers = -1: every layer on the GPU. */
        const val ALL_LAYERS = -1
        /** Room kept for a photo (a ~900 px photo is a few hundred tokens for Qwen-VL style models). */
        const val PHOTO_TOKENS = 900
        const val EARLIER_PHOTO = "[The learner shared a photo here.]"
        /** Extra reply budget for hidden reasoning when thinking is on. */
        const val THINKING_TOKENS = 1536
        const val TOP_P = 0.95f
        const val TOP_K = 40
        /** Sampling for the benchmark: an ordinary temperature, so it writes like a real reply. */
        const val BENCH_TEMPERATURE = 0.7f
    }
}
