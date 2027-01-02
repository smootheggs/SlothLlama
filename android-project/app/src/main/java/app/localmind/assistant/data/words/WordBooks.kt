package app.localmind.assistant.data.words

import android.content.Context
import android.util.Log
import app.localmind.assistant.domain.words.WordFinder
import app.localmind.assistant.domain.words.WordsFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** (3.0.6) The .words files (assets/words, built by scripts/fetch-words.sh), each opened the first time it's asked for. */
@Singleton
class WordBooks @Inject constructor(@ApplicationContext private val context: Context) {
    private val open = ConcurrentHashMap<String, WordsFile>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    /** Whether this build has them: a build made without running the script doesn't. */
    val isAvailable: Boolean get() = file("en") != null

    val finder = WordFinder(::file)

    private fun file(code: String): WordsFile? {
        open[code]?.let { return it }
        if (code in missing) return null
        return synchronized(this) {
            open[code] ?: runCatching { (sample ?: ::fromApk)(code) }.onFailure { Log.w(TAG, "No words for $code: ${it.message}") }.getOrNull()?.also { open[code] = it } ?: run { missing += code; null }
        }
    }

    /** Uncompressed in the APK (noCompress in build.gradle.kts), so it's read there, wherever in it a block is. */
    private fun fromApk(code: String): WordsFile {
        val fd = context.assets.openFd("words/$code.words")
        val channel = FileInputStream(fd.fileDescriptor).channel
        return try {
            WordsFile(object : WordsFile.Bytes {
                override val size = fd.length
                override fun read(into: ByteBuffer, at: Long) = channel.read(into, fd.startOffset + at)
                override fun close() { channel.close(); fd.close() }
            })
        } catch (e: Exception) {
            channel.close(); fd.close()
            throw e
        }
    }

    companion object {
        private const val TAG = "WordBooks"

        /** A small stand-in for the files, for tests that open whole pages. */
        internal var sample: ((String) -> WordsFile?)? = null

        /** What they're made from, and the licences, shown in Settings. */
        fun licenseText(context: Context): String? =
            runCatching { context.assets.open("words/LICENCES.txt").bufferedReader().use { it.readText() } }.getOrNull()
    }
}
