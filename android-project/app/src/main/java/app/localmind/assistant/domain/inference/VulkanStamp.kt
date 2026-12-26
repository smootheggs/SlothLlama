package app.localmind.assistant.domain.inference

import java.security.MessageDigest

/**
 * (2.48) What a Vulkan benchmark result was measured on, so it stops counting the moment any of
 * it changes and the benchmark asks for the test again. Three parts, kept apart because they are
 * known at different times:
 *
 * - **setup**: Android's build (an OTA brings new drivers) and the app's own native code, by the
 *   CRC and size of each llama.cpp library inside the installed APK. Known when the app starts.
 * - **driver**: the Vulkan driver's own version, vendor and device, read from the driver when
 *   Vulkan opens. GPU drivers can be updated apart from Android (through the Play Store on some
 *   Snapdragon tablets), and the build fingerprint doesn't change when they are.
 * - **model**: the model file itself, by its length and the SHA-256 of its first and last 4 MB
 *   (a GGUF's header, its tensor layout and its last tensors). A different file under the same
 *   name — a re-download in another quantisation, say — no longer counts. Checked when the model
 *   loads, since reading 8 MB has no place on the main thread.
 *
 * Each result is stored as one line: `file<TAB>setup<TAB>driver<TAB>model`. A line in any other
 * shape (2.42's `file<TAB>stamp`) is stale.
 */
object VulkanStamp {
    /** Bytes read from each end of a model file. */
    const val MODEL_END_BYTES = 4L * 1024 * 1024

    /** The llama.cpp libraries whose code a Vulkan result depends on. */
    fun isNativeLib(name: String): Boolean =
        name.endsWith(".so") && (name.startsWith("libggml") || name.startsWith("libllama") || name == "libsloth-vk.so")

    /** The setup stamp, from Android's build fingerprint and each native lib's (name, crc, size). */
    fun setup(fingerprint: String, libs: List<Triple<String, Long, Long>>): String =
        hash(buildString {
            append(fingerprint)
            libs.sortedBy { it.first }.forEach { (name, crc, size) -> append('|').append(name).append(':').append(crc).append(':').append(size) }
        })

    /** The model stamp, from its length and the bytes at each end. */
    fun model(length: Long, head: ByteArray, tail: ByteArray): String {
        val d = MessageDigest.getInstance("SHA-256")
        d.update(length.toString().toByteArray())
        d.update(0)
        d.update(head)
        d.update(0)
        d.update(tail)
        return d.digest().joinToString("") { "%02x".format(it) }.take(32)
    }

    data class Result(val file: String, val setup: String, val driver: String, val model: String) {
        fun line(): String = listOf(file, setup, driver, model).joinToString("\t")
    }

    fun parse(line: String): Result? =
        line.split('\t').takeIf { it.size == 4 && it.none(String::isEmpty) }?.let { Result(it[0], it[1], it[2], it[3]) }

    fun fileOf(line: String): String = line.substringBefore('\t')

    /**
     * Models whose result still counts, given what is known now. [driver] is null before Vulkan
     * has opened: a result then counts on its setup alone, which is enough to decide to open
     * Vulkan; once the driver is known, it must match too. [badModels] are files whose bytes were
     * found not to match their result.
     */
    fun current(lines: Set<String>, setup: String, driver: String?, badModels: Set<String>): Set<String> =
        lines.mapNotNull(::parse)
            .filter { it.setup == setup && (driver == null || it.driver == driver) && it.file !in badModels }
            .map { it.file }.toSet()

    /** Models with a result that no longer counts: worth testing again. */
    fun stale(lines: Set<String>, setup: String, driver: String?, badModels: Set<String>): Set<String> =
        lines.map(::fileOf).toSet() - current(lines, setup, driver, badModels)

    /** The stored model stamp of [file], or null when it has no result in the current shape. */
    fun modelStampOf(lines: Set<String>, file: String): String? =
        lines.firstNotNullOfOrNull { l -> parse(l)?.takeIf { it.file == file }?.model }

    private fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
}
