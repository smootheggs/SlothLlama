package app.localmind.assistant.data.chat

import android.content.Context
import app.localmind.assistant.domain.chat.ReplyLength
import app.localmind.assistant.domain.chat.SavedPrompt
import app.localmind.assistant.domain.chat.SlashPrompts
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.24) Your saved prompts ("/summarize"…), as one JSON list in app preferences (`prompts`), in
 * backups with the other settings. Nothing stored means the usual ones ([SlashPrompts.DEFAULTS]).
 */
@Singleton
class SavedPromptStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(SavedPrompt.serializer())

    private val _prompts = MutableStateFlow(read())
    val prompts: StateFlow<List<SavedPrompt>> = _prompts.asStateFlow()

    private fun read(): List<SavedPrompt> {
        val raw = prefs.getString(KEY, null) ?: return SlashPrompts.DEFAULTS
        return runCatching { SlashPrompts.clean(json.decodeFromString(serializer, raw)) }.getOrNull() ?: SlashPrompts.DEFAULTS
    }

    private fun write(list: List<SavedPrompt>) {
        val clean = SlashPrompts.clean(list)
        _prompts.value = clean
        prefs.edit().putString(KEY, json.encodeToString(serializer, clean)).apply()
    }

    /**
     * Adds [prompt], or replaces the one called [replacing] (its old name), keeping its place.
     * Returns false if the prompt can't be kept (no usable name or text, or the list is full).
     */
    fun save(prompt: SavedPrompt, replacing: String? = null): Boolean {
        val clean = SlashPrompts.clean(prompt) ?: return false
        val list = _prompts.value
        val at = list.indexOfFirst { it.name == (replacing ?: clean.name) }
        val next = when {
            at >= 0 -> list.toMutableList().apply { set(at, clean) }.filterIndexed { i, p -> i == at || p.name != clean.name }
            list.size >= SlashPrompts.MAX_PROMPTS -> return false
            else -> list.filter { it.name != clean.name } + clean
        }
        write(next)
        return true
    }

    fun delete(name: String) = write(_prompts.value.filter { it.name != name })

    fun reset() {
        _prompts.value = SlashPrompts.DEFAULTS
        prefs.edit().remove(KEY).apply()
    }

    companion object {
        const val FILE = "prompts"
        private const val KEY = "list"
    }
}

/**
 * (2.24) Each chat's reply length (Short, Normal, Detailed), by chat id in app preferences
 * (`reply_length`). A chat not started yet keeps its choice under [DRAFT] until it has an id.
 */
@Singleton
class ReplyLengthStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Bumped on every change, so screens read the chat's length again. */
    private val _changed = MutableStateFlow(0)
    val changed: StateFlow<Int> = _changed.asStateFlow()

    fun get(chatId: String?): ReplyLength = ReplyLength.of(prefs.getString(chatId ?: DRAFT, null))

    fun set(chatId: String?, length: ReplyLength) {
        val key = chatId ?: DRAFT
        prefs.edit().apply {
            if (length == ReplyLength.NORMAL) remove(key) else putString(key, length.id)
            // Old chats' choices are dropped once there are many; Normal is the default anyway.
            val all = prefs.all.keys
            if (all.size > MAX_KEPT) all.filter { it != DRAFT && it != key }.take(all.size - MAX_KEPT).forEach { remove(it) }
        }.apply()
        _changed.value = _changed.value + 1
    }

    /** A new chat takes the length chosen before it existed. */
    fun moveDraftTo(chatId: String) {
        val draft = prefs.getString(DRAFT, null) ?: return
        prefs.edit().putString(chatId, draft).remove(DRAFT).apply()
        _changed.value = _changed.value + 1
    }

    companion object {
        const val FILE = "reply_length"
        const val DRAFT = "draft"
        private const val MAX_KEPT = 300
    }
}

/** (2.25) A look-up asked of the Lobster from a chat, so its findings can come back to that chat. */
@kotlinx.serialization.Serializable
data class ChatLookUp(
    val orderId: String,
    val chatId: String,
    val question: String,
    val sentAt: Long,
    /** Answered with its findings, or put away. */
    val done: Boolean = false
)

/**
 * (2.25) Which chat each look-up came from: one JSON list in app preferences (`look_ups`), the
 * newest 100. Not backed up: the orders and catches it points to stay on this device.
 */
@Singleton
class LookUpStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(ChatLookUp.serializer())

    private val _items = MutableStateFlow(
        runCatching { json.decodeFromString(serializer, prefs.getString(KEY, null) ?: "[]") }.getOrDefault(emptyList())
    )
    val items: StateFlow<List<ChatLookUp>> = _items.asStateFlow()

    private fun write(list: List<ChatLookUp>) {
        val kept = list.sortedByDescending { it.sentAt }.take(MAX)
        _items.value = kept
        prefs.edit().putString(KEY, json.encodeToString(serializer, kept)).apply()
    }

    fun add(item: ChatLookUp) = write(_items.value.filter { it.orderId != item.orderId } + item)

    fun done(orderId: String) = write(_items.value.map { if (it.orderId == orderId) it.copy(done = true) else it })

    companion object {
        const val FILE = "look_ups"
        private const val KEY = "list"
        private const val MAX = 100
    }
}

/**
 * (2.30) Whether the chats list is showing beside the chat on a wide screen. Hidden, the chat
 * takes the whole window; the panel button at the top left brings the list back. Kept between
 * visits, like a desktop app's sidebar.
 */
@Singleton
class ChatsPaneStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("chats_pane", Context.MODE_PRIVATE)
    private val _shown = MutableStateFlow(prefs.getBoolean(KEY, true))
    val shown: StateFlow<Boolean> = _shown.asStateFlow()

    fun set(shown: Boolean) {
        prefs.edit().putBoolean(KEY, shown).apply()
        _shown.value = shown
    }

    private companion object {
        const val KEY = "shown"
    }
}
