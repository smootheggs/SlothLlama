package app.localmind.llama

/**
 * Thin JNI binding to llama.cpp (see src/main/cpp/llama_jni.cpp).
 *
 * The native side holds ONE model, context and chat at a time and is not thread-safe:
 * every call must come from the same single thread (the app uses a single-threaded dispatcher).
 * The exceptions say so: [stop], and the embedding model's calls.
 */
object LlamaNative {
    /** (2.95.11) What reading a prompt or a chat answers when [stop] broke it off. */
    const val STOPPED = 6

    @Volatile
    private var initialized = false

    /**
     * Loads the native libraries and backends (CPU, and the GPU one when the tablet has a usable
     * OpenCL driver) once. [nativeLibDir] = applicationInfo.nativeLibraryDir; compiled GPU kernels
     * are cached in [kernelCacheDir].
     */
    @Synchronized
    fun ensureInitialized(nativeLibDir: String, kernelCacheDir: String) {
        if (initialized) return
        System.loadLibrary("llama-jni")
        init(nativeLibDir, kernelCacheDir)
        initialized = true
    }

    /**
     * (2.95.11) Breaks off a prompt that's being read ([loadConversation], [processUserPrompt] and
     * the photo one then answer [STOPPED]) and any read after it, until called with false. From any
     * thread. Between tokens the caller just stops asking. A CPU stops within a layer or so; a GPU
     * finishes the batch it's on (up to 512 tokens), and a photo is looked at whole.
     */
    fun stop(stopped: Boolean) {
        if (initialized) setStop(stopped)
    }

    private external fun setStop(stop: Boolean)

    private external fun init(nativeLibDir: String, kernelCacheDir: String)

    /** The usual (OpenCL) GPU llama.cpp can use (e.g. "QUALCOMM Adreno(TM) 750"), or "" when there is none. */
    external fun gpuName(): String

    /**
     * (2.38) Opens the Vulkan backend (the experiment; once) and names its GPU, or "" when this
     * build has none or the driver won't open. Guard the call: a driver can take the app down here.
     */
    external fun loadVulkan(nativeLibDir: String): String

    /**
     * (2.48) The Vulkan driver, as "vendor:device:driverVersion:apiVersion" for each GPU it
     * lists, or "" if it can't be read. Asks the system's Vulkan loader directly (not llama.cpp),
     * so a driver updated apart from Android is noticed. Call it only after [loadVulkan] found a
     * GPU, inside the same guard.
     */
    external fun vulkanDriver(): String

    /** (2.38) The GPU backend the next GPU load uses: "OpenCL" (the usual) or "Vulkan". */
    external fun setGpuBackend(name: String)

    /**
     * Returns 0 on success, non-zero if the file can't be loaded (unsupported architecture, damaged,
     * or not enough memory; 3 = no GPU of the chosen backend). [gpuLayers]: -1 = every layer on the
     * GPU, 0 = CPU only.
     */
    external fun load(modelPath: String, gpuLayers: Int): Int

    /**
     * Creates the context ([nCtx] tokens, capped at the model's trained size). With [warmup], runs
     * one tiny decode so a GPU sets itself up now rather than during the first reply.
     * 0 on success, 1 = no memory for the context, 2 = the warm-up failed.
     */
    external fun prepare(nCtx: Int, warmup: Boolean): Int

    /** The context size actually in use after [prepare]. */
    external fun contextSize(): Int

    external fun systemInfo(): String

    /**
     * CPU threads for the loaded model, for the benchmark; 0 = the usual choice (up to 4). Takes
     * effect at once. Returns the number now in use.
     */
    external fun setThreads(threads: Int): Int

    /** Sampling for the next reply; takes off any grammar from [setGrammar]. */
    external fun setSampling(temperature: Float, topP: Float, topK: Int)

    /**
     * A GBNF grammar for the next reply (call after [setSampling], before the prompt). With
     * [triggers] (regular expressions) it's lazy: the reply is free until one matches, and the
     * grammar starts at its first group. It never applies inside the model's reasoning.
     * 0 = it will be used, 1 = it doesn't parse (the reply stays free).
     */
    external fun setGrammar(grammar: String, triggers: Array<String>): Int

    /**
     * Writes [text] into the reply being generated (a tool's result after the model's call, 1.65),
     * read as plain text, and lets the model go on. 0 = ok, 1 = no room left, 2 = failed.
     */
    external fun appendToReply(text: String): Int

    /** True when the last prompt ended inside an open <think> block, so the reply starts mid-reasoning. */
    external fun promptOpensThink(): Boolean

    /**
     * Engine options (1.63), set before [prepare]: the model's own chat template ([modelTemplate]),
     * an 8-bit cache ([cache8Bit]), and the folder for saved starts ([savedStartsDir], "" = off).
     * The template choice also applies at once to a loaded model (its chat is reset).
     */
    external fun setEngineOptions(modelTemplate: Boolean, cache8Bit: Boolean, savedStartsDir: String)

    /** True when the loaded model got an 8-bit cache (it may not, on a device without flash attention). */
    external fun cacheIs8Bit(): Boolean

    /** True when the loaded model's own chat template is in use. */
    external fun usesModelTemplate(): Boolean

    /**
     * (2.96.1) The beginning of the next chats' system prompt that stays the same from chat to chat
     * and day to day ("" when that isn't known). It's kept as a saved start the first time
     * [loadConversation] reads it, so nothing in it may be private: no memories, no messages.
     */
    external fun setStart(start: String)

    /**
     * Sets the chat to [roles]/[contents] ("system" | "user" | "assistant"), keeping what the cache
     * already holds of it. 0 = ok, 1 = too long for the context, 2 = decode failed, [STOPPED].
     */
    external fun loadConversation(roles: Array<String>, contents: Array<String>): Int

    /**
     * Adds the user turn and prepares generation of up to [predictLength] tokens. 0 on success;
     * (2.46) 5 = refused: text in the chat would have made markers of the model's own; [STOPPED].
     */
    external fun processUserPrompt(userPrompt: String, predictLength: Int): Int

    /**
     * (2.46) For the safety check: how many of the loaded model's structure markers [text] still
     * holds after defusing (0 is right), and whether a chat of [roles]/[contents] plus [prompt]
     * would pass the prompt's marker check.
     */
    external fun markersAfterDefusing(text: String): Int
    external fun promptPassesMarkerCheck(roles: Array<String>, contents: Array<String>, prompt: String): Boolean

    /**
     * Loads the vision projector (mmproj) for the loaded model so it can see photos.
     * 0 = ready, 1 = couldn't load it (wrong file or made for another model), 2 = not a vision projector.
     */
    external fun loadProjector(path: String, useGpu: Boolean): Int

    /** True once [loadProjector] has succeeded for the current model. */
    external fun hasProjector(): Boolean

    /**
     * [processUserPrompt] with one photo before the text. [rgb] = [width] x [height] pixels,
     * 3 bytes each. 0 = ok, 1 = too long for the context, 2 = decode failed, 3 = no projector,
     * 4 = the photo couldn't be prepared, 5 and [STOPPED] as there.
     */
    external fun processUserPromptWithImage(userPrompt: String, rgb: ByteArray, width: Int, height: Int, predictLength: Int): Int

    /** Next piece of text; "" while a multi-byte character is incomplete; null when generation ends. */
    external fun generateNextToken(): String?

    /** Tokens currently held in the model's context (prompt + history + reply so far). */
    external fun usedTokens(): Int

    /** True if the loaded model is a reasoning model that thinks in <think> blocks. */
    external fun supportsThinking(): Boolean

    /**
     * For reasoning models: let the next reply think first, or skip thinking (the template's own
     * switch when it has one, else an empty think block). See [promptOpensThink].
     */
    external fun setThinking(enabled: Boolean)

    /** True if the last generation ended on the model's own end-of-turn token (chat history is in sync). */
    external fun lastStopWasEog(): Boolean

    external fun unload()

    // --- Search by meaning: a separate embedding model, always on the CPU ---------------------
    // Its calls are locked on the native side, so they may run on another thread than the chat.

    /** 0 = ready, 1 = couldn't load the file, 2 = not an embedding model, 3 = no memory for it. */
    external fun embedLoad(path: String): Int

    /** Length of the vectors [embed] returns (0 when no embedding model is loaded). */
    external fun embedDimensions(): Int

    /** [text]'s vector, unit length, or null when no embedding model is loaded or it failed. */
    external fun embed(text: String): FloatArray?

    external fun embedUnload()

    external fun shutdown()
}
