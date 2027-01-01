package app.localmind.assistant.data.memory

import app.localmind.assistant.data.files.yourPrefs
import android.content.Context
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.local.UserMemoryEntity
import app.localmind.assistant.domain.sync.MemoryReview
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** (2.41) A memory from another device, waiting for a look before it goes into chats. */
@Serializable
data class WaitingMemory(val id: String, val text: String, val at: Long, val arrived: Long)

/**
 * (2.41) Memories from your other devices that wait for a look ([MemoryReview]): kept here, apart
 * from the memories chats use, until you keep or decline them in Settings → Memory. Declined ones
 * are remembered by id, so the next sync doesn't ask again.
 */
@Singleton
class MemoryInbox @Inject constructor(
    @ApplicationContext context: Context,
    private val dao: LocalMindDao
) {
    private val prefs = context.yourPrefs("memory_inbox")
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    private val _waiting = MutableStateFlow(readWaiting())
    val waiting: StateFlow<List<WaitingMemory>> = _waiting.asStateFlow()

    fun isDeclined(id: String): Boolean = id in readDeclined()

    /** Adds [items] (by id, the newest copy kept); returns how many weren't waiting already. */
    fun hold(items: List<WaitingMemory>): Int = synchronized(lock) {
        val now = System.currentTimeMillis()
        val keep = _waiting.value.filter { now - it.arrived < MemoryReview.KEEP_DAYS * DAY_MS }.associateBy { it.id }.toMutableMap()
        var added = 0
        for (m in items) {
            val had = keep[m.id]
            keep[m.id] = had?.copy(text = m.text, at = m.at) ?: m.also { added++ }
        }
        write(keep.values.sortedBy { it.arrived })
        added
    }

    /** Keeps [ids] as memories chats use. */
    suspend fun keep(ids: Set<String>) {
        val chosen = _waiting.value.filter { it.id in ids }
        for (m in chosen) {
            val exists = dao.getAllMemories().any { it.factText.equals(m.text, ignoreCase = true) }
            if (!exists) dao.upsertMemory(
                UserMemoryEntity(
                    id = UUID.randomUUID().toString(), factText = m.text, scope = "GLOBAL", personaId = null,
                    isApprovedByUser = true, createdAt = m.at, updatedAt = m.at
                )
            )
        }
        synchronized(lock) { write(_waiting.value.filter { it.id !in ids }) }
    }

    /** Declines [ids]: they leave the list and aren't asked about again. */
    fun decline(ids: Set<String>) = synchronized(lock) {
        val declined = (readDeclined() + ids).toList().takeLast(MemoryReview.MAX_DECLINED).toSet()
        prefs.edit().putString(KEY_DECLINED, json.encodeToString(SetSerializer(String.serializer()), declined)).apply()
        write(_waiting.value.filter { it.id !in ids })
    }

    private fun write(list: List<WaitingMemory>) {
        prefs.edit().putString(KEY_WAITING, json.encodeToString(ListSerializer(WaitingMemory.serializer()), list)).apply()
        _waiting.value = list
    }

    private fun readWaiting(): List<WaitingMemory> =
        runCatching { json.decodeFromString(ListSerializer(WaitingMemory.serializer()), prefs.getString(KEY_WAITING, "[]")!!) }.getOrDefault(emptyList())

    private fun readDeclined(): Set<String> =
        runCatching { json.decodeFromString(SetSerializer(String.serializer()), prefs.getString(KEY_DECLINED, "[]")!!) }.getOrDefault(emptySet())

    private companion object {
        const val KEY_WAITING = "waiting"
        const val KEY_DECLINED = "declined"
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
