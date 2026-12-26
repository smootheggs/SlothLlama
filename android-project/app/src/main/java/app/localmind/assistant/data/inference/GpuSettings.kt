package app.localmind.assistant.data.inference

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether models run on the GPU, and a guard so a GPU problem can never lock the app up.
 *
 * GPU drivers abort the whole process when something goes wrong, so it can't be caught like an
 * exception. Instead, a marker is written (synchronously) before the GPU is first used for a
 * model and removed once that model has loaded and written its first reply. If the app starts
 * and finds the marker, the last GPU attempt took the app down: that model goes on the CPU-only
 * list and the Models screen says so, with a way to try again.
 *
 * Kept in its own preferences file because it describes this tablet, so it isn't part of backups.
 */
@Singleton
class GpuSettings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("gpu", Context.MODE_PRIVATE)

    /**
     * (2.38) The Vulkan experiment. This build has the Vulkan backend (libsloth-vk.so) only when
     * it was made with the experiment on; it's opened only when you try it in the benchmark, or
     * when a model you measured faster on it is loaded. A model goes on Vulkan only when the
     * benchmark showed it faster there than where it runs now ([vulkanModels]).
     */
    val vulkanBuilt: Boolean = java.io.File(context.applicationInfo.nativeLibraryDir, "libsloth-vk.so").isFile

    private val _vulkanName = MutableStateFlow<String?>(null)
    /** Vulkan's GPU ("" = none or it won't open), or null before it's been opened. */
    val vulkanName: StateFlow<String?> = _vulkanName.asStateFlow()

    /**
     * (2.42) What a Vulkan result was measured on: Android's build (an OTA brings new GPU
     * drivers) and the app's native code (llama.cpp's own libraries, by size). A result taken on
     * anything else no longer counts, and the benchmark asks for the test again.
     */
    private val setupStamp: String = buildString {
        append(android.os.Build.FINGERPRINT)
        listOf("libllama.so", "libggml-base.so", "libsloth-vk.so").forEach { name ->
            append('|').append(java.io.File(context.applicationInfo.nativeLibraryDir ?: "", name).length())
        }
    }.let { app.localmind.assistant.domain.sync.SyncRules.hash(it) }

    /** Each Vulkan result as "model file<TAB>setup stamp". */
    private val _vulkanResults = MutableStateFlow(prefs.getStringSet(KEY_VULKAN_MODELS, emptySet()).orEmpty().toSet())

    private val _vulkanModels = MutableStateFlow(current(_vulkanResults.value))
    /** Model files the benchmark measured faster on Vulkan, on this setup: chats run them there. */
    val vulkanModels: StateFlow<Set<String>> = _vulkanModels.asStateFlow()

    private val _vulkanStale = MutableStateFlow(stale(_vulkanResults.value))
    /** (2.42) Models measured faster on Vulkan before an Android or app update: worth testing again. */
    val vulkanStale: StateFlow<Set<String>> = _vulkanStale.asStateFlow()

    private fun current(results: Set<String>) = results.mapNotNull { r -> r.split('\t').takeIf { it.size == 2 && it[1] == setupStamp }?.get(0) }.toSet()
    private fun stale(results: Set<String>) = results.mapNotNull { r -> r.split('\t').takeIf { it.size != 2 || it[1] != setupStamp }?.get(0) }.toSet() - current(results)

    private val _vulkanBroken = MutableStateFlow(prefs.getBoolean(KEY_VULKAN_BROKEN, false))
    /** Opening Vulkan took the app down once: it isn't opened again unless you retry it. */
    val vulkanBroken: StateFlow<Boolean> = _vulkanBroken.asStateFlow()

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, true))
    /** The user's switch: use the GPU when this tablet has one llama.cpp supports. */
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _cpuOnlyModels = MutableStateFlow(prefs.getStringSet(KEY_CPU_ONLY, emptySet()).orEmpty().toSet())
    /** Model files that took the app down on the GPU; they run on the CPU until retried. */
    val cpuOnlyModels: StateFlow<Set<String>> = _cpuOnlyModels.asStateFlow()

    private val _gpuName = MutableStateFlow<String?>(null)
    /** The GPU found by llama.cpp ("" = none), or null before the native side has been started. */
    val gpuName: StateFlow<String?> = _gpuName.asStateFlow()

    init {
        // (2.38) The app went down while opening Vulkan: don't open it again, and no model uses it.
        if (prefs.getBoolean(KEY_VULKAN_OPENING, false)) {
            prefs.edit().remove(KEY_VULKAN_OPENING).putBoolean(KEY_VULKAN_BROKEN, true).remove(KEY_VULKAN_MODELS).commit()
            _vulkanBroken.value = true
            _vulkanResults.value = emptySet()
            _vulkanModels.value = emptySet()
            _vulkanStale.value = emptySet()
        }
        prefs.getString(KEY_PENDING, null)?.let { crashed ->
            val updated = _cpuOnlyModels.value + crashed
            prefs.edit().remove(KEY_PENDING).putStringSet(KEY_CPU_ONLY, updated).commit()
            _cpuOnlyModels.value = updated
        }
    }

    /** The folder for compiled GPU kernels. Android clears the code cache when the app is updated. */
    val kernelCacheDir: String = context.codeCacheDir.resolve("cl-cache").absolutePath

    /** True until the GPU has compiled its kernels once on this tablet (that first load is slow). */
    fun firstGpuSetup(): Boolean = java.io.File(kernelCacheDir).list().isNullOrEmpty()

    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        _enabled.value = on
    }

    fun reportGpu(name: String) {
        _gpuName.value = name
    }

    /**
     * (2.38) Where [modelFile] runs: [VULKAN] when the benchmark measured it faster there (and
     * Vulkan is open), else [OPENCL] when this device has the usual GPU, else null (the CPU).
     */
    fun backendFor(modelFile: String): String? = when {
        !_enabled.value || modelFile in _cpuOnlyModels.value -> null
        modelFile in _vulkanModels.value && !_vulkanName.value.isNullOrEmpty() -> VULKAN
        !_gpuName.value.isNullOrEmpty() -> OPENCL
        else -> null
    }

    fun shouldUseGpu(modelFile: String): Boolean = backendFor(modelFile) != null

    /** The GPU's name for [backend]. */
    fun nameFor(backend: String?): String? = when (backend) {
        VULKAN -> _vulkanName.value
        OPENCL -> _gpuName.value
        else -> null
    }?.takeIf { it.isNotEmpty() }

    /** Whether a model already on the GPU may put its photos there too (not after a crash). */
    fun allowsGpu(key: String): Boolean = _enabled.value && key !in _cpuOnlyModels.value

    /** Whether Vulkan should be opened now: built, not broken, and wanted ([asked], or a model uses it). */
    fun wantsVulkan(asked: Boolean): Boolean =
        vulkanBuilt && !_vulkanBroken.value && _vulkanName.value == null && (asked || _vulkanModels.value.isNotEmpty())

    /** Around opening Vulkan: written with commit() so a crash inside is remembered. */
    fun beginVulkan() { prefs.edit().putBoolean(KEY_VULKAN_OPENING, true).commit() }

    fun endVulkan(name: String) {
        prefs.edit().remove(KEY_VULKAN_OPENING).commit()
        _vulkanName.value = name
    }

    /** [modelFile] runs on Vulkan from now on ([on]), or where it ran before. */
    fun setVulkan(modelFile: String, on: Boolean) {
        val others = _vulkanResults.value.filterNot { it.substringBefore('\t') == modelFile }.toSet()
        val updated = if (on) others + "$modelFile\t$setupStamp" else others
        prefs.edit().putStringSet(KEY_VULKAN_MODELS, updated)
            // (2.42) A model new to Vulkan is guarded for its first replies.
            .putInt(KEY_VULKAN_GUARD + modelFile, if (on) VULKAN_GUARDED_REPLIES else 0)
            .apply()
        _vulkanResults.value = updated
        _vulkanModels.value = current(updated)
        _vulkanStale.value = stale(updated)
    }

    /** (2.42) [modelFile]'s replies on Vulkan are still being guarded. */
    fun vulkanGuarded(modelFile: String): Boolean = prefs.getInt(KEY_VULKAN_GUARD + modelFile, 0) > 0

    /** (2.42) One more guarded reply on Vulkan went through. */
    fun vulkanReplyDone(modelFile: String) {
        val left = prefs.getInt(KEY_VULKAN_GUARD + modelFile, 0)
        if (left > 0) prefs.edit().putInt(KEY_VULKAN_GUARD + modelFile, left - 1).apply()
    }

    /** Lets Vulkan be opened again after it took the app down (the next app start). */
    fun retryVulkan() {
        prefs.edit().remove(KEY_VULKAN_BROKEN).apply()
        _vulkanBroken.value = false
    }

    /** Called just before [modelFile] first touches the GPU. Written with commit() so it survives a crash. */
    fun beginAttempt(modelFile: String) {
        prefs.edit().putString(KEY_PENDING, modelFile).commit()
    }

    /** The attempt finished (successfully, or with an ordinary error that was handled). */
    fun endAttempt() {
        if (prefs.contains(KEY_PENDING)) prefs.edit().remove(KEY_PENDING).commit()
    }

    /** Lets a model try the GPU again. */
    fun retry(modelFile: String) {
        val updated = _cpuOnlyModels.value - modelFile
        prefs.edit().putStringSet(KEY_CPU_ONLY, updated).apply()
        _cpuOnlyModels.value = updated
    }

    companion object {
        /** Added to a model's file name for its vision projector's entry in the CPU-only list. */
        const val VISION_SUFFIX = "#photos"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_CPU_ONLY = "cpu_only_models"
        private const val KEY_PENDING = "pending_attempt"
        private const val KEY_VULKAN_MODELS = "vulkan_models"
        private const val KEY_VULKAN_OPENING = "vulkan_opening"
        private const val KEY_VULKAN_BROKEN = "vulkan_broken"
        private const val KEY_VULKAN_GUARD = "vulkan_guard:"
        /** (2.42) Replies guarded after a model moves to Vulkan. */
        const val VULKAN_GUARDED_REPLIES = 20
        /** Backend names, as llama.cpp gives them. */
        const val OPENCL = "OpenCL"
        const val VULKAN = "Vulkan"
    }
}
