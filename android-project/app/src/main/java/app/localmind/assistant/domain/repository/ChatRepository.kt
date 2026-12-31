package app.localmind.assistant.domain.repository

import app.localmind.assistant.domain.inference.EngineRuntimeState
import app.localmind.assistant.domain.model.ChatMessage
import app.localmind.assistant.domain.model.Conversation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface ChatRepository {
    /** Live state of the on-device model (loading, ready, missing, failed). */
    val engineState: StateFlow<EngineRuntimeState>

    /** Loads the default model in the background so the first reply doesn't wait for it. */
    suspend fun warmUpModel()

    /** Loads the model [personaId] runs on (its own, or the default) ahead of the first message. */
    suspend fun warmUpForPersona(personaId: String)

    /**
     * (2.96.1) Has the model read what the next reply in this chat starts from (the persona's
     * instructions, and the messages so far) before you send, so the reply starts sooner. Costs
     * nothing when it's been read already. [conversationId] null: a new chat with [personaId].
     */
    suspend fun readAhead(conversationId: String?, personaId: String)

    /** Ids of chats whose title or messages contain [query] (case-insensitive for Latin text). */
    suspend fun searchConversationIds(query: String): Set<String>

    fun observeConversations(): Flow<List<Conversation>>
    fun observeArchivedConversations(): Flow<List<Conversation>>
    fun observeMessages(conversationId: String): Flow<List<ChatMessage>>
    suspend fun getConversation(conversationId: String): Conversation?
    suspend fun createConversation(title: String, personaId: String, modelId: String): Conversation
    suspend fun renameConversation(conversationId: String, newTitle: String)
    suspend fun archiveConversation(conversationId: String, isArchived: Boolean)
    suspend fun deleteConversation(conversationId: String)
    suspend fun deleteAllConversations()
    fun sendMessage(conversationId: String, content: String): Flow<ChatMessage>
    suspend fun stopGeneration()
    fun regenerateLastResponse(conversationId: String): Flow<ChatMessage>
    /** (2.25) Shows this version of a reply, keeping the other as a version. */
    suspend fun showVersion(messageId: String)
    fun editAndResend(conversationId: String, messageId: String, newContent: String): Flow<ChatMessage>
    suspend fun deleteMessage(messageId: String)
    /** (2.33) The summary a long chat's oldest messages were folded into, if it is still in use. */
    suspend fun foldedSummary(conversationId: String): String?
    /** (2.33) Set that summary aside: the chat goes back to its full history (as far as it fits). */
    suspend fun forgetFoldedSummary(conversationId: String)
}
