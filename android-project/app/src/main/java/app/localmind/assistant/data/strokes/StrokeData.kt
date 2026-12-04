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

    suspend fun of(char: String): CharStrokes? {
        if (!isAvailable || !Strokes.isHan(char)) return null
        synchronized(cache) { if (cache.containsKey(char)) return cache[char] }
        val found = withContext(Dispatchers.IO) {
            val shard = Strokes.shardOf(char) ?: return@withContext null
            runCatching {
                context.assets.open("$DIR/$shard.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.firstOrNull { it.startsWith(char + "\t") }?.let { Strokes.parseLine(it, char) }
                }
            }.getOrNull()
        }
        synchronized(cache) { cache[char] = found }
        return found
    }

    companion object {
        private const val DIR = "strokes"
        @Volatile private var instance: StrokeData? = null

        fun get(context: Context): StrokeData =
            instance ?: synchronized(this) { instance ?: StrokeData(context.applicationContext).also { instance = it } }
    }
}
