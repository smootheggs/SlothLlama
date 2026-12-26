package app.localmind.assistant.data.chat

import android.util.Log
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.local.MessageEntity
import app.localmind.assistant.data.meaning.ChatBusy
import app.localmind.assistant.domain.chat.Compaction
import app.localmind.assistant.domain.inference.EngineRuntimeState
import app.localmind.assistant.domain.inference.GenerationEvent
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.assistant.domain.inference.LocalInferenceEngine
import app.localmind.assistant.domain.model.MessageRole
import app.localmind.assistant.domain.model.MessageStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.33) Folds a long chat's oldest messages into its summary ([Compaction]) after a reply, while
 * the model is otherwise idle. It steps aside the moment a reply starts (that reply simply uses
 * the history as before) and tries again after the next one. Nothing leaves the device: it is the
 * same local model, run once more.
 */
@Singleton
class ChatCompactor @Inject constructor(
    private val dao: LocalMindDao,
    private val engine: LocalInferenceEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()

    /** Called when a reply in [conversationId] has finished, with the room the history had. */
    fun afterReply(conversationId: String, historyRoom: Int) {
        scope.launch {
            // A quick follow-up comes first.
            delay(SETTLE_MS)
            if (ChatBusy.replying.value) return@launch
            lock.withLock { runCatching { fold(conversationId, historyRoom) }.onFailure {
                if (it is CancellationException) throw it
                Log.w(TAG, "Couldn't fold the chat: ${it.message}")
            } }
        }
    }

    private suspend fun fold(conversationId: String, room: Int) {
        // (2.39) First, if there are as many parts as are kept, the two oldest become one,
        // written again from their messages; then the oldest messages past the summary are folded.
        mergeOldest(conversationId)
        val conversation = dao.getConversationById(conversationId) ?: return
        val stored = conversation.rollingSummary
        val turns = turnsOf(dao.getMessagesForConversation(conversationId))
        val split = Compaction.split(stored, turns)
        val summaryTokens = split.summary?.let { Compaction.estimate(it.text) } ?: 0
        val n = Compaction.dueCount(split.after, room, summaryTokens)
        if (n == 0) return
        val fold = split.after.take(n)
        val text = summarise(fold) ?: return
        // Written only if the chat still holds what was folded (nothing edited, deleted or
        // answered again in the meantime); else the next reply tries again.
        val now = turnsOf(dao.getMessagesForConversation(conversationId))
        if (!unchanged(conversationId, stored, now) || Compaction.split(stored, now).after.take(n) != fold) return
        val parts = split.summary?.parts.orEmpty() + Compaction.Part(fold.last().createdAt, text)
        dao.setRollingSummary(conversationId, Compaction.encode(Compaction.folded(parts, now, System.currentTimeMillis())))
    }

    /** (2.39) The two oldest parts as one, from the messages they cover (never from the parts). */
    private suspend fun mergeOldest(conversationId: String) {
        val stored = dao.getConversationById(conversationId)?.rollingSummary ?: return
        val turns = turnsOf(dao.getMessagesForConversation(conversationId))
        val f = Compaction.split(stored, turns).summary ?: return
        val raw = Compaction.mergeDue(f, turns) ?: return
        val text = summarise(raw) ?: return
        val now = turnsOf(dao.getMessagesForConversation(conversationId))
        if (!unchanged(conversationId, stored, now)) return
        val parts = listOf(Compaction.Part(f.parts[1].through, text)) + f.parts.drop(2)
        // The time it was first folded stays, so the chat doesn't announce it again.
        dao.setRollingSummary(conversationId, Compaction.encode(Compaction.folded(parts, now, f.made)))
    }

    /** True when the stored summary is still [stored] and still matches the messages. */
    private suspend fun unchanged(conversationId: String, stored: String?, now: List<Compaction.Turn>): Boolean {
        val again = dao.getConversationById(conversationId) ?: return false
        return again.rollingSummary == stored && (stored == null || Compaction.split(stored, now).summary != null)
    }

    /** The model's summary of [turns], cleaned, or null if it didn't come (or stepped aside). */
    private suspend fun summarise(turns: List<Compaction.Turn>): String? {
        val ready = engine.runtimeState.value as? EngineRuntimeState.Ready ?: return null
        val request = GenerationRequest(
            conversationId = SUMMARY_CONVERSATION,
            // The model already loaded, so the chat's model isn't swapped out.
            modelId = ready.modelName,
            personaSystemInstruction = Compaction.SYSTEM,
            conversationSummary = null,
            recentMessages = emptyList(),
            retrievedPassages = emptyList(),
            userMemories = emptyList(),
            userPrompt = Compaction.prompt(turns),
            temperature = 0.2f,
            maxOutputTokens = Compaction.OUTPUT_TOKENS,
            allowThinking = false
        )
        val (text, limited) = generate(request) ?: return null
        // Cut off at the length limit: keep it up to its last full sentence.
        val whole = if (limited) text.substring(0, (text.lastIndexOfAny(charArrayOf('.', '!', '?', '。')) + 1)) else text
        return Compaction.clean(whole).takeIf { it.length >= MIN_CHARS }
    }

    /** The summary's text and whether it hit the length limit, or null (failed, or a reply started: it steps aside). */
    private suspend fun generate(request: GenerationRequest): Pair<String, Boolean>? {
        val started = AtomicBoolean(false)
        var text: Pair<String, Boolean>? = null
        var yielded = false
        ChatBusy.beginTidy()
        try {
            coroutineScope {
                val gen = launch {
                    engine.generate(request).collect { ev ->
                        when (ev) {
                            is GenerationEvent.Started -> started.set(true)
                            is GenerationEvent.Completed -> text = ev.fullText to ev.stoppedAtLimit
                            else -> {}
                        }
                    }
                }
                val watch = launch {
                    ChatBusy.replying.first { it }
                    yielded = true
                    if (started.get() && gen.isActive) engine.cancelGeneration()
                    gen.cancel()
                }
                gen.join()
                watch.cancel()
            }
        } finally {
            ChatBusy.endTidy()
        }
        return if (yielded) null else text
    }

    private fun turnsOf(messages: List<MessageEntity>): List<Compaction.Turn> = messages
        .filter {
            it.status == MessageStatus.COMPLETE.name &&
                (it.role == MessageRole.USER.name || it.role == MessageRole.ASSISTANT.name)
        }
        .map { Compaction.Turn(it.role, it.content, it.createdAt, it.updatedAt, Compaction.estimate(it.content)) }

    companion object {
        private const val TAG = "ChatCompactor"
        private const val SETTLE_MS = 2_500L
        private const val MIN_CHARS = 40
        /** Not a real chat: keeps the summarizer's turns out of any chat's prompt cache. */
        const val SUMMARY_CONVERSATION = "slothllama-fold"
    }
}
