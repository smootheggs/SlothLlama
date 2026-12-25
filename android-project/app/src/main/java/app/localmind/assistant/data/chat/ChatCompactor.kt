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
        val conversation = dao.getConversationById(conversationId) ?: return
        val turns = turnsOf(dao.getMessagesForConversation(conversationId))
        val split = Compaction.split(conversation.rollingSummary, turns)
        val summaryTokens = split.summary?.let { Compaction.estimate(it.text) } ?: 0
        val n = Compaction.dueCount(split.after, room, summaryTokens)
        if (n == 0) return
        val fold = split.after.take(n)
        val ready = engine.runtimeState.value as? EngineRuntimeState.Ready ?: return
        val request = GenerationRequest(
            conversationId = SUMMARY_CONVERSATION,
            // The model already loaded, so the chat's model isn't swapped out.
            modelId = ready.modelName,
            personaSystemInstruction = Compaction.SYSTEM,
            conversationSummary = null,
            recentMessages = emptyList(),
            retrievedPassages = emptyList(),
            userMemories = emptyList(),
            userPrompt = Compaction.prompt(split.summary?.text, fold),
            temperature = 0.2f,
            maxOutputTokens = Compaction.OUTPUT_TOKENS,
            allowThinking = false
        )
        val (text, limited) = generate(request) ?: return
        // Cut off at the length limit: keep it up to its last full sentence.
        val whole = if (limited) text.substring(0, (text.lastIndexOfAny(charArrayOf('.', '!', '?', '。')) + 1)) else text
        val clean = Compaction.clean(whole)
        if (clean.length < MIN_CHARS) return

        // Written only if the chat still holds what was folded (nothing edited, deleted or
        // answered again in the meantime); else the next reply tries again.
        val now = turnsOf(dao.getMessagesForConversation(conversationId))
        val again = Compaction.split((dao.getConversationById(conversationId) ?: return).rollingSummary, now)
        if (again.summary?.through != split.summary?.through || again.after.take(n) != fold) return
        val covered = now.filter { it.createdAt <= fold.last().createdAt }
        dao.setRollingSummary(
            conversationId,
            Compaction.encode(
                Compaction.Folded(
                    through = fold.last().createdAt,
                    count = covered.size,
                    stamp = covered.maxOf { it.updatedAt },
                    made = System.currentTimeMillis(),
                    text = clean
                )
            )
        )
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
