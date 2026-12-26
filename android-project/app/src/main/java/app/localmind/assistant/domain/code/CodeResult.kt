package app.localmind.assistant.domain.code

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * (2.70) What slothcode wrote back after a test run (results/<track>-<slug>.json in the shared
 * folder). Outside data: another app could have written it, so it's read with caps, and only the
 * fields shown below are kept. Nothing in it is ever run or followed as an instruction.
 */
object CodeResult {
    const val FORMAT = "slothcode-result"
    const val MAX_BYTES = 1024 * 1024

    enum class Status(val wire: String, val label: String) {
        PASSED("passed", "Passed"),
        FAILED("failed", "Some tests failed"),
        ERROR("error", "Didn't run"),
        TIMEOUT("timeout", "Stopped: too slow"),
        MEMORY("memory", "Stopped: too much memory"),
        CRASHED("crashed", "Stopped without results");

        companion object {
            fun of(s: String) = entries.firstOrNull { it.wire == s }
        }
    }

    enum class TestStatus { PASS, FAIL, ERROR, SKIP }

    data class Test(val name: String, val status: TestStatus, val message: String)

    data class Result(
        val track: String,
        val slug: String,
        val sha256: String,
        val at: String,
        val status: Status,
        val tests: List<Test>,
        val output: String,
        val warnings: List<String>,
        val python: String
    ) {
        val passed: Int get() = tests.count { it.status == TestStatus.PASS }
        val total: Int get() = tests.size
    }

    @Serializable
    private data class Wire(
        val format: String = "",
        val v: Int = 0,
        val track: String = "",
        val slug: String = "",
        val sha256: String = "",
        val at: String = "",
        val status: String = "",
        val tests: List<WireTest> = emptyList(),
        val output: String = "",
        val warnings: List<String> = emptyList(),
        val python: String = ""
    )

    @Serializable
    private data class WireTest(val name: String = "", val status: String = "", val message: String = "")

    private val json = Json { ignoreUnknownKeys = true }
    private val HEX = Regex("^[0-9a-f]{64}$")
    private val AT = Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$")

    /** The result for [track]/[slug], or null if the text isn't one (wrong format, another exercise, too big). */
    fun parse(bytes: ByteArray, track: String, slug: String): Result? {
        if (bytes.size > MAX_BYTES) return null
        val w = runCatching { json.decodeFromString(Wire.serializer(), String(bytes, Charsets.UTF_8)) }.getOrNull() ?: return null
        if (w.format != FORMAT || w.track != track || w.slug != slug || !HEX.matches(w.sha256)) return null
        val status = Status.of(w.status) ?: return null
        val tests = w.tests.take(200).mapNotNull { t ->
            val s = when (t.status) { "pass" -> TestStatus.PASS; "fail" -> TestStatus.FAIL; "error" -> TestStatus.ERROR; "skip" -> TestStatus.SKIP; else -> null }
            s?.let { Test(clean(t.name, 200), it, clean(t.message, 2000)) }
        }
        return Result(
            track, slug, w.sha256, if (AT.matches(w.at)) w.at else "", status, tests,
            clean(w.output, 16 * 1024), w.warnings.take(8).map { clean(it, 200) }, clean(w.python, 20)
        )
    }

    /**
     * Text as text: control characters (but new lines and tabs) and the bidirectional overrides
     * that can make text read in a different order from how it's stored dropped; length capped.
     */
    private fun clean(s: String, max: Int): String =
        s.take(max).filter { (it == '\n' || it == '\t' || !it.isISOControl()) && it !in '\u202A'..'\u202E' && it !in '\u2066'..'\u2069' }
}
