package app.localmind.assistant.data.suggest

import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.meaning.ChatBusy
import app.localmind.assistant.domain.attachments.Attachments
import app.localmind.assistant.domain.inference.GenerationEvent
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.assistant.domain.inference.LocalInferenceEngine
import app.localmind.assistant.domain.suggest.CardDraft
import app.localmind.assistant.domain.suggest.CardWriting
import app.localmind.assistant.domain.suggest.Passage
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (3.1.1) The model drafts cards from what you marked, when you ask to see them. The passages go in as an attached
 * document, which is never obeyed, with no tools, memories or chats beside them, and only lines in the shape of a card
 * are read from what it writes.
 */
@Singleton
class CardWriter @Inject constructor(private val engine: LocalInferenceEngine, private val attachments: AttachmentStore) {
    /** Writes cards of [passages], telling [onCards] of each as it's done. Throws with words for you when it can't. */
    suspend fun write(name: String, passages: List<Passage>, have: Set<String>, onCards: (List<CardDraft>) -> Unit) {
        fun read(text: String, done: Boolean) = onCards(CardWriting.read(text, have, done).map { CardWriting.place(it, passages, name) })
        sample?.let { return read(it(passages), true) }
        val request = GenerationRequest(
            conversationId = CONVERSATION, modelId = "", personaSystemInstruction = CardWriting.SYSTEM,
            conversationSummary = null, recentMessages = emptyList(), retrievedPassages = emptyList(), userMemories = emptyList(),
            userPrompt = Attachments.compose(CardWriting.ask(passages.size), photo = null, document = attachments.textDocument(name, CardWriting.material(passages))),
            temperature = 0.3f, maxOutputTokens = MAX_TOKENS, outsideText = true
        )
        val text = StringBuilder(); var error: String? = null
        ChatBusy.begin()
        try {
            engine.generate(request).collect { e ->
                when (e) {
                    is GenerationEvent.TokenDelta -> { text.append(e.textDelta); if ('\n' in e.textDelta) read(text.toString(), false) }
                    is GenerationEvent.Completed -> read(e.fullText.ifBlank { text.toString() }, !e.stoppedAtLimit)
                    is GenerationEvent.Error -> error = e.userMessage
                    else -> Unit
                }
            }
        } finally {
            ChatBusy.end()
        }
        error?.let { error(it) }
    }

    suspend fun stop() { runCatching { engine.cancelGeneration() } }

    companion object {
        private const val CONVERSATION = "suggest-cards"
        private const val MAX_TOKENS = 1_100
        /** Tests: what the model would write. */
        internal var sample: ((List<Passage>) -> String)? = null
    }
}
