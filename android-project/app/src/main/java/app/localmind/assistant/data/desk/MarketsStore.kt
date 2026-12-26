package app.localmind.assistant.data.desk

import android.content.Context
import app.localmind.assistant.domain.desk.Markets
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.67) SlothDesk's Markets data (yields and positioning) in desk/markets.json, beside the
 * prices: four years at most, merged as files come, written whole or not at all. What was asked
 * of the Lobster is kept in desk/markets-asked.json, so the history is asked for once.
 */
@Singleton
class MarketsStore @Inject constructor(@ApplicationContext context: Context) {
    private val dir = File(context.filesDir, "desk").apply { mkdirs() }
    private val file = File(dir, "markets.json")
    private val asked = File(dir, "markets-asked.json")
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    @Volatile private var loaded = false

    private val _data = MutableStateFlow<Markets.Data?>(null)
    val data: StateFlow<Markets.Data?> = _data.asStateFlow()

    /** What's been asked of the Lobster: the history once, then a daily order. */
    @kotlinx.serialization.Serializable
    data class Asked(val backfill: Boolean = false, val daily: Boolean = false, val at: Long = 0)

    private val _asked = MutableStateFlow(Asked())
    val askedState: StateFlow<Asked> = _asked.asStateFlow()

    suspend fun load() = lock.withLock {
        if (loaded) return@withLock
        withContext(Dispatchers.IO) {
            _data.value = runCatching { if (file.isFile) json.decodeFromString(Markets.Data.serializer(), file.readText()) else null }.getOrNull()
            _asked.value = runCatching { if (asked.isFile) json.decodeFromString(Asked.serializer(), asked.readText()) else null }.getOrNull() ?: Asked()
        }
        loaded = true
    }

    /** Takes in a "slothmacro" file's text (checked by [Markets.parse]); throws if it isn't one. */
    suspend fun take(text: String) {
        load()
        val f = withContext(Dispatchers.Default) { Markets.parse(text) }
        lock.withLock {
            val merged = withContext(Dispatchers.Default) { Markets.merge(_data.value, f, System.currentTimeMillis()) }
            withContext(Dispatchers.IO) { writeAtomic(file, json.encodeToString(Markets.Data.serializer(), merged)) }
            _data.value = merged
        }
    }

    suspend fun setAsked(a: Asked) {
        load()
        lock.withLock {
            withContext(Dispatchers.IO) { writeAtomic(asked, json.encodeToString(Asked.serializer(), a)) }
            _asked.value = a
        }
    }

    private fun writeAtomic(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.delete()
            check(tmp.renameTo(target)) { "Couldn't save ${target.name}" }
        }
    }
}
