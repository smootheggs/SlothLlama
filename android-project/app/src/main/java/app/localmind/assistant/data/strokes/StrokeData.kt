package app.localmind.assistant.data.strokes

import android.content.Context
import app.localmind.assistant.domain.strokes.CharStrokes
import app.localmind.assistant.domain.strokes.Strokes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * (1.93) Reads a character's strokes from the APK's assets/strokes (built at build time from Make
 * Me a Hanzi by scripts/fetch-strokes.sh; Arphic Public License, its text beside the data). Each
 * file holds one Unicode block's characters, so a lookup reads a few hundred kilobytes once; the
 * last few characters are kept. Nothing is copied out of the APK.
 */
class StrokeData private constructor(private val context: Context) {

    private val cache = object : LinkedHashMap<String, CharStrokes?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CharStrokes?>?) = size > 64
    }

    /** False in a build made without the stroke data (it's fetched by CI). */
    val isAvailable: Boolean by lazy { runCatching { context.assets.open("$DIR/ARPHICPL.TXT").close() }.isSuccess }

    /** (2.63) Whether this build has KanjiVG's Japanese strokes (assets/strokes-ja). */
    val hasJapanese: Boolean by lazy { runCatching { context.assets.open("$JA_DIR/COPYING").close() }.isSuccess }

    /**
     * [char]'s strokes. (2.63) Kana come from KanjiVG; for a kanji, [japanese] prefers KanjiVG's
     * Japanese form (stroke order differs for some), else Make Me a Hanzi's, each falling back to
     * the other.
     */
    suspend fun of(char: String, japanese: Boolean = false): CharStrokes? {
        val kana = Strokes.isKana(char)
        if (!kana && !Strokes.isHan(char)) return null
        val dirs = when {
            kana -> listOf(JA_DIR)
            japanese -> listOf(JA_DIR, DIR)
            else -> listOf(DIR, JA_DIR)
        }.filter { if (it == JA_DIR) hasJapanese else isAvailable }
        if (dirs.isEmpty()) return null
        val key = dirs.first() + ":" + char
        synchronized(cache) { if (cache.containsKey(key)) return cache[key] }
        val found = withContext(Dispatchers.IO) {
            val shard = Strokes.shardOf(char) ?: return@withContext null
            dirs.firstNotNullOfOrNull { dir ->
                runCatching {
                    context.assets.open("$dir/$shard.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                        lines.firstOrNull { it.startsWith(char + "\t") }?.let { Strokes.parseLine(it, char) }
                    }
                }.getOrNull()
            }
        }
        synchronized(cache) { cache[key] = found }
        return found
    }

    companion object {
        private const val DIR = "strokes"
        private const val JA_DIR = "strokes-ja"
        @Volatile private var instance: StrokeData? = null

        fun get(context: Context): StrokeData =
            instance ?: synchronized(this) { instance ?: StrokeData(context.applicationContext).also { instance = it } }
    }
}
