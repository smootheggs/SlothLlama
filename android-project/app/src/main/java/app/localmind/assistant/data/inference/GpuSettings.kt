package app.localmind.assistant.data.inference

import android.content.Context
import app.localmind.assistant.domain.inference.VulkanStamp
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
     * (2.42, 2.48) What a Vulkan result was measured on ([VulkanStamp]): Android's build and the
     * app's llama.cpp libraries (each by CRC and size, from the installed APK's own index, so
     * nothing large is read), then the Vulkan driver's version once it opens, and the model file's
     * own bytes when it loads. A result taken on anything else no longer counts, and the
     * benchmark asks for the test again.
     */
    private val setupStamp: String = VulkanStamp.setup(android.os.Build.FINGERPRINT, nativeLibs(context))

    /** (2.48) The Vulkan driver ("vendor:device:version"), or null before Vulkan has opened. */
    @Volatile private var driverStamp: String? = null

    /** (2.48) Model files found, as they loaded, not to be the file their result was measured on. */
    private val badModels = MutableStateFlow<Set<String>>(emptySet())

    /** (2.48) Model stamps already worked out, by path, length and time: each file is read once. */
    private val modelStamps = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Each Vulkan result, as [VulkanStamp.Result.line]. */
    private val _vulkanResults = MutableStateFlow(prefs.getStringSet(KEY_VULKAN_MODELS, emptySet()).orEmpty().toSet())

    private val _vulkanModels = MutableStateFlow(current(_vulkanResults.value))
    /** Model files the benchmark measured faster on Vulkan, on this setup: chats run them there. */
    val vulkanModels: StateFlow<Set<String>> = _vulkanModels.asStateFlow()

    private val _vulkanStale = MutableStateFlow(stale(_vulkanResults.value))
    /** (2.42) Models measured faster on Vulkan before an update (Android, the driver, the app or the file): worth testing again. */
    val vulkanStale: StateFlow<Set<String>> = _vulkanStale.asStateFlow()

    private fun current(results: Set<String>) = VulkanStamp.current(results, setupStamp, driverStamp, badModels.value)
    private fun stale(results: Set<String>) = VulkanStamp.stale(results, setupStamp, driverStamp, badModels.value)

    private fun refreshVulkan() {
        val results = _vulkanResults.value
        _vulkanModels.value = current(results)
        _vulkanStale.value = stale(results)
    }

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
        // (2.96.1) Why the app went down, as Android recorded it. Any ending used to count as the GPU's
        // fault, so an update installed (or the app swiped away) while a model was loading put that
        // model on the CPU for good.
        prefs.getString(KEY_PENDING, null)?.let { model ->
            val ended = lastEnd(context)
            val doubts = prefs.getInt(KEY_DOUBTS + model, 0) + 1
            val edit = prefs.edit().remove(KEY_PENDING)
            when (GpuBlame.of(ended?.reason, doubts, ended?.status ?: 0)) {
                GpuBlame.Verdict.GPU -> {
                    val updated = _cpuOnlyModels.value + model
                    edit.putStringSet(KEY_CPU_ONLY, updated).remove(KEY_DOUBTS + model).commit()
                    _cpuOnlyModels.value = updated
                }
                GpuBlame.Verdict.DOUBT -> edit.putInt(KEY_DOUBTS + model, doubts).commit()
                GpuBlame.Verdict.NOT_THE_GPU -> edit.commit()
            }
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

    /** (2.48) [driver] is the driver's stamp from [app.localmind.llama.LlamaNative.vulkanDriver] ("" if it couldn't be read). */
    fun endVulkan(name: String, driver: String) {
        prefs.edit().remove(KEY_VULKAN_OPENING).commit()
        // A driver that can't be read can't be matched: no result counts, and none is kept.
        driverStamp = driver.ifEmpty { UNKNOWN_DRIVER }
        _vulkanName.value = name
        refreshVulkan()
    }

    /**
     * (2.48) Before [file] loads: if it has a Vulkan result, its bytes must still be the file that
     * was measured, or the result stops counting. Reads up to 8 MB once per file version, so it
     * runs on the engine's thread, never the main one.
     */
    fun checkVulkanModel(file: java.io.File) {
        val stored = VulkanStamp.modelStampOf(_vulkanResults.value, file.name) ?: return
        if (file.name !in _vulkanModels.value) return
        val now = runCatching { modelStamp(file) }.getOrNull()
        if (now != stored) {
            badModels.value = badModels.value + file.name
            refreshVulkan()
        }
    }

    /** (2.48) [file]'s [VulkanStamp.model], worked out once per version of the file. */
    fun modelStamp(file: java.io.File): String {
        val key = "${file.absolutePath}|${file.length()}|${file.lastModified()}"
        return modelStamps.getOrPut(key) {
            java.io.RandomAccessFile(file, "r").use { raf ->
                val length = raf.length()
                val n = minOf(VulkanStamp.MODEL_END_BYTES, length).toInt()
                val head = ByteArray(n).also { raf.seek(0); raf.readFully(it) }
                val tail = ByteArray(n).also { raf.seek(length - n); raf.readFully(it) }
                VulkanStamp.model(length, head, tail)
            }
        }
    }

    /**
     * [modelFile] runs on Vulkan from now on ([on]), or where it ran before. (2.48) [modelStamp]
     * is [modelStamp] of the file that was measured, worked out off the main thread. Returns
     * whether Vulkan is now kept for it: not when the driver couldn't be read.
     */
    fun setVulkan(modelFile: String, on: Boolean, modelStamp: String = ""): Boolean {
        val others = _vulkanResults.value.filterNot { VulkanStamp.fileOf(it) == modelFile }.toSet()
        val driver = driverStamp
        val keep = on && driver != null && driver != UNKNOWN_DRIVER && modelStamp.isNotEmpty()
        val updated = if (keep) {
            others + VulkanStamp.Result(modelFile, setupStamp, driver!!, modelStamp).line()
        } else others
        prefs.edit().putStringSet(KEY_VULKAN_MODELS, updated)
            // (2.42) A model new to Vulkan is guarded for its first replies.
            .putInt(KEY_VULKAN_GUARD + modelFile, if (keep) VULKAN_GUARDED_REPLIES else 0)
            .apply()
        _vulkanResults.value = updated
        badModels.value = badModels.value - modelFile
        refreshVulkan()
        return keep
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

    /** (2.96.1) [modelFile] wrote on the GPU: earlier endings that might have been its doing weren't. */
    fun worked(modelFile: String) {
        if (prefs.contains(KEY_DOUBTS + modelFile)) prefs.edit().remove(KEY_DOUBTS + modelFile).apply()
    }

    /** How the app's own process last ended, or null when Android doesn't say. */
    private fun lastEnd(context: Context): android.app.ApplicationExitInfo? = runCatching {
        context.getSystemService(android.app.ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 8)
            .firstOrNull { it.processName == context.packageName }
    }.getOrNull()

    /** Lets a model try the GPU again. */
    fun retry(modelFile: String) {
        val updated = _cpuOnlyModels.value - modelFile
        prefs.edit().putStringSet(KEY_CPU_ONLY, updated).remove(KEY_DOUBTS + modelFile).apply()
        _cpuOnlyModels.value = updated
    }

    companion object {
        /**
         * (2.48) Each llama.cpp library's name, CRC and size, from the installed APK's own index
         * (the zip's central directory: nothing is decompressed), plus any split APKs.
         */
        private fun nativeLibs(context: Context): List<Triple<String, Long, Long>> = runCatching {
            val info = context.applicationInfo
            (listOfNotNull(info.sourceDir) + info.splitSourceDirs.orEmpty()).flatMap { apk ->
                java.util.zip.ZipFile(apk).use { zip ->
                    zip.entries().asSequence()
                        .filter { it.name.startsWith("lib/") && VulkanStamp.isNativeLib(it.name.substringAfterLast('/')) }
                        .map { Triple(it.name, it.crc, it.size) }.toList()
                }
            }
        }.getOrDefault(emptyList())

        /** Added to a model's file name for its vision projector's entry in the CPU-only list. */
        const val VISION_SUFFIX = "#photos"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_CPU_ONLY = "cpu_only_models"
        private const val KEY_PENDING = "pending_attempt"
        private const val KEY_DOUBTS = "doubts:"
        private const val KEY_VULKAN_MODELS = "vulkan_models"
        private const val KEY_VULKAN_OPENING = "vulkan_opening"
        private const val KEY_VULKAN_BROKEN = "vulkan_broken"
        private const val KEY_VULKAN_GUARD = "vulkan_guard:"
        /** (2.48) The driver stamp when the driver's version couldn't be read. */
        private const val UNKNOWN_DRIVER = "unknown"
        /** (2.42) Replies guarded after a model moves to Vulkan. */
        const val VULKAN_GUARDED_REPLIES = 20
        /** Backend names, as llama.cpp gives them. */
        const val OPENCL = "OpenCL"
        const val VULKAN = "Vulkan"
    }
}
