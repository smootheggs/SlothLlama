package app.localmind.assistant.data.chat

import android.util.Log
import androidx.room.withTransaction
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.local.ConversationEntity
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.local.LocalMindDatabase
import app.localmind.assistant.data.local.MessageEntity
import app.localmind.assistant.data.meaning.ChatBusy
import app.localmind.assistant.domain.attachments.Attachments
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.99) Locked chats. Locked, a chat is one locked file and nothing of it is in the database. Open, it's laid
 * out in the database as any chat is, so it can go on, and it's put away again (the file written first, then
 * the rows taken out) as the lock closes, or at the next start if the app was killed with it open.
 */
@Singleton
class ChatLocks @Inject constructor(private val database: LocalMindDatabase, private val dao: LocalMindDao) {
    @Serializable
    private data class Kept(val conversation: ConversationEntity, val messages: List<MessageEntity>)

    private val json = Json { ignoreUnknownKeys = true }
    private val one = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        Locks.onClose { scope.launch { putAway() } }
    }

    /** Locks the chat [id]: from here it's in [Locks], and out of every list and search. */
    suspend fun lock(id: String) = one.withLock { store(id, adding = true) }

    /** Lays a locked chat out so it can be read and go on. Needs the lock open. */
    suspend fun bringOut(id: String) = one.withLock {
        // Still laid out from before (a reply was being finished): what's there is newer than the file.
        if (dao.getConversationById(id) != null) return@withLock
        val kept = json.decodeFromString(Kept.serializer(), Locks.readBody(Locks.Kind.CHAT, id))
        database.withTransaction {
            dao.upsertConversation(kept.conversation)
            kept.messages.forEach { dao.insertMessage(it) }
        }
    }

    /** Takes the lock off for good: an ordinary chat again. Needs the lock open. */
    suspend fun unlock(id: String) {
        bringOut(id)
        one.withLock {
            Locks.release(Locks.Kind.CHAT, id, Locks.item(Locks.Kind.CHAT, id)?.paths.orEmpty().filter { it.startsWith(Locks.PHOTOS) })
            Locks.body(Locks.Kind.CHAT, id).delete()
        }
    }

    /** A locked chat deleted: its file and entry go with its rows. */
    suspend fun forget(id: String) = one.withLock {
        if (!Locks.isLocked(Locks.Kind.CHAT, id)) return@withLock
        Locks.drop(Locks.Kind.CHAT, id)
        Locks.body(Locks.Kind.CHAT, id).delete()
    }

    /** Puts away every locked chat still laid out. Needs no finger. A reply being written is let finish first. */
    suspend fun putAway() {
        if (Locks.status.value.of(Locks.Kind.CHAT).none { dao.getConversationById(it.id) != null }) return
        ChatBusy.replying.first { !it }
        one.withLock {
            // Opened again meanwhile: it stays out.
            if (Locks.isOpen) return@withLock
            Locks.status.value.of(Locks.Kind.CHAT).forEach { i ->
                runCatching { store(i.id, adding = false) }.onFailure { Log.e(TAG, "A locked chat couldn't be put away yet", it) }
            }
        }
    }

    private suspend fun store(id: String, adding: Boolean) {
        val conversation = dao.getConversationById(id) ?: return
        if (!adding && !Locks.isLocked(Locks.Kind.CHAT, id)) return
        val messages = dao.getMessagesForConversation(id)
        // Only names the app gives its photos: a message's text can say anything.
        val photos = messages.flatMap { Attachments.photosIn(it.content) }.filter { it.matches(Attachments.PHOTO_FILE) }.distinct().map { Locks.PHOTOS + it }
        Locks.writeBody(Locks.Kind.CHAT, id, json.encodeToString(Kept.serializer(), Kept(conversation, messages)))
        Locks.put(Locks.Item(Locks.Kind.CHAT, id, conversation.title, conversation.updatedAt, paths = listOf(Locks.bodyPath(Locks.Kind.CHAT, id)) + photos))
        photos.forEach { Locks.move(it, lock = true) }
        // The file is on the disk; now the rows, overwritten with zeros and not only marked free.
        database.openHelper.writableDatabase.query("PRAGMA secure_delete = ON").use { it.moveToFirst() }
        dao.deleteConversation(id)
    }

    private companion object { const val TAG = "ChatLocks" }
}
