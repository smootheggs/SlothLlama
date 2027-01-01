package app.localmind.assistant.data.repository

import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.local.ConversationEntity
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.local.MessageEntity
import app.localmind.assistant.data.meaning.ChatBusy
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.data.persona.PersonaModelStore
import app.localmind.assistant.data.persona.PersonaRepository
import app.localmind.assistant.data.persona.TutorLevelStore
import app.localmind.assistant.domain.persona.TutorRules
import app.localmind.assistant.data.settings.AssistantSettingsStore
import app.localmind.assistant.domain.inference.CardShapes
import app.localmind.assistant.domain.inference.EngineRuntimeState
import app.localmind.assistant.domain.inference.GenerationEvent
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.assistant.domain.inference.LocalInferenceEngine
import app.localmind.assistant.domain.inference.PromptTurn
import app.localmind.assistant.domain.model.ChatMessage
import app.localmind.assistant.domain.model.MessageNotes
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.domain.persona.ChineseRules
import app.localmind.assistant.domain.model.Conversation
import app.localmind.assistant.domain.model.MessageRole
import app.localmind.assistant.domain.model.MessageStatus
import app.localmind.assistant.domain.repository.ChatRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.FlowCollector
import app.localmind.assistant.domain.chat.AnswerVersions
import app.localmind.assistant.domain.chat.Compaction
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ChatRepositoryImpl @Inject constructor(
    private val dao: LocalMindDao,
    private val engine: LocalInferenceEngine,
    private val personaRepository: PersonaRepository,
    private val chineseStyle: ChineseStyleStore,
    private val assistantSettings: AssistantSettingsStore,
    private val personaModels: PersonaModelStore,
    private val tutorLevels: TutorLevelStore,
    private val memory: app.localmind.assistant.data.memory.MemoryStore,
    private val toolRunner: app.localmind.assistant.data.tools.ToolRunner,
    /** (1.76) A floated chat's bubble goes when the chat is deleted or archived. */
    private val bubbles: app.localmind.assistant.data.bubble.ChatBubbles,
    /** (1.91) A tutor's corrections go into the mistake log. */
    private val mistakes: app.localmind.assistant.data.tutor.MistakeLog,
    /** (2.24) Each chat's reply length. */
    private val replyLengths: app.localmind.assistant.data.chat.ReplyLengthStore,
    // (2.33) Folds a long chat's oldest messages into a summary after a reply.
    private val compactor: app.localmind.assistant.data.chat.ChatCompactor,
    private val personaThinking: app.localmind.assistant.data.persona.PersonaThinkingStore,
    private val chatLocks: app.localmind.assistant.data.chat.ChatLocks
) : ChatRepository {

    override val engineState: StateFlow<EngineRuntimeState>
        get() = engine.runtimeState

    override suspend fun warmUpModel() {
        val modelId = withContext(Dispatchers.IO) {
            dao.getMostRecentConversationModelId()
        } ?: DEFAULT_MODEL_ID
        engine.loadModel(modelId)
    }

    override suspend fun searchConversationIds(query: String): Set<String> {
        val q = query.trim()
        if (q.isEmpty()) return emptySet()
        val pattern = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        // (2.99) A locked chat isn't found by its words, even while it's open.
        return dao.conversationIdsMatching(pattern).filterNot { Locks.isLocked(Locks.Kind.CHAT, it) }.toSet()
    }

    override suspend fun warmUpForPersona(personaId: String) {
        engine.loadModel(personaModels.fileFor(personaId) ?: DEFAULT_MODEL_ID)
    }

    override suspend fun readAhead(conversationId: String?, personaId: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        // A chat that isn't in the list yet reads as an empty one with this persona.
        val conversation = conversationId?.let { dao.getConversationById(it) } ?: ConversationEntity(
            id = "", title = "", personaId = personaId, modelId = DEFAULT_MODEL_ID, rollingSummary = null,
            parentConversationId = null, isArchived = false, createdAt = now, updatedAt = now
        )
        if (ChatBusy.replying.value) return@withContext
        val request = requestFor(conversation, content = "", before = emptySet()).first
        // Work in the background steps aside for this as it does for a reply.
        ChatBusy.beginTidy()
        try {
            engine.readAhead(request)
        } finally {
            ChatBusy.endTidy()
        }
    }

    override fun observeConversations(): Flow<List<Conversation>> =
        dao.observeActiveConversations().combine(Locks.status) { list, locks ->
            // (2.99) A locked chat is here only while the lock is open.
            list.filter { locks.open || !locks.has(Locks.Kind.CHAT, it.id) }.map { it.toDomain() }
        }.distinctUntilChanged().flowOn(Dispatchers.IO)

    override fun observeArchivedConversations(): Flow<List<Conversation>> =
        dao.observeArchivedConversations().combine(Locks.status) { list, locks ->
            list.filter { locks.open || !locks.has(Locks.Kind.CHAT, it.id) }.map { it.toDomain() }
        }.distinctUntilChanged().flowOn(Dispatchers.IO)

    override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { list ->
            list.map { it.toDomain() }
        }.flowOn(Dispatchers.IO)

    override suspend fun getConversation(conversationId: String): Conversation? =
        withContext(Dispatchers.IO) {
            dao.getConversationById(conversationId)?.toDomain()
        }

    override suspend fun createConversation(
        title: String,
        personaId: String,
        modelId: String
    ): Conversation = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val conv = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "New Conversation" },
            personaId = personaId.ifBlank { BuiltInPersonas.default.id },
            modelId = modelId.ifBlank { DEFAULT_MODEL_ID },
            rollingSummary = null,
            parentConversationId = null,
            isArchived = false,
            createdAt = now,
            updatedAt = now
        )
        dao.upsertConversation(conv)
        conv.toDomain()
    }

    override suspend fun renameConversation(conversationId: String, newTitle: String) =
        withContext(Dispatchers.IO) {
            dao.updateConversationTitle(conversationId, newTitle.trim(), System.currentTimeMillis())
        }

    override suspend fun archiveConversation(conversationId: String, isArchived: Boolean) =
        withContext(Dispatchers.IO) {
            dao.setConversationArchived(conversationId, isArchived, System.currentTimeMillis())
            if (isArchived) bubbles.remove(listOf(conversationId))
        }

    override suspend fun deleteConversation(conversationId: String) =
        withContext(Dispatchers.IO) {
            dao.deleteConversation(conversationId)
            chatLocks.forget(conversationId)
            bubbles.remove(listOf(conversationId))
        }

    override suspend fun deleteAllConversations() = withContext(Dispatchers.IO) {
        // (2.99) Locked chats stay: each is deleted on its own, opened.
        chatLocks.putAway()
        dao.deleteAllConversations()
        bubbles.removeAll()
    }

    override suspend fun deleteMessage(messageId: String) = withContext(Dispatchers.IO) {
        dao.deleteMessage(messageId)
    }

    override suspend fun foldedSummary(conversationId: String): String? = withContext(Dispatchers.IO) {
        val conversation = dao.getConversationById(conversationId) ?: return@withContext null
        val turns = dao.getMessagesForConversation(conversationId)
            .filter {
                it.status == MessageStatus.COMPLETE.name &&
                    (it.role == MessageRole.USER.name || it.role == MessageRole.ASSISTANT.name)
            }
            .map { Compaction.Turn(it.role, it.content, it.createdAt, it.updatedAt, 0) }
        Compaction.split(conversation.rollingSummary, turns).summary?.text
    }

    override suspend fun forgetFoldedSummary(conversationId: String) = withContext(Dispatchers.IO) {
        dao.setRollingSummary(conversationId, null)
    }

    override suspend fun stopGeneration() {
        engine.cancelGeneration()
    }

    override fun sendMessage(conversationId: String, content: String): Flow<ChatMessage> = flow {
        val now = System.currentTimeMillis()
        val conversation = dao.getConversationById(conversationId)
            ?: createConversation("New Conversation", BuiltInPersonas.default.id, DEFAULT_MODEL_ID).let {
                dao.getConversationById(it.id)!!
            }

        // 1. Auto-title if it's the first message and still has default title
        if (conversation.title == "New Conversation" || conversation.title.isBlank()) {
            val autoTitle = deriveAutoTitle(content)
            dao.updateConversationTitle(conversation.id, autoTitle, now)
        } else {
            dao.upsertConversation(conversation.copy(updatedAt = now))
        }

        // 2. Insert User Message
        val userMsgId = UUID.randomUUID().toString()
        val userEntity = MessageEntity(
            id = userMsgId,
            conversationId = conversation.id,
            role = MessageRole.USER.name,
            content = content.trim(),
            status = MessageStatus.COMPLETE.name,
            errorCode = null,
            parentMessageId = null,
            modelIdUsed = conversation.modelId,
            personaIdUsed = conversation.personaId,
            isCloudResponse = false,
            promptTokens = 0,
            completionTokens = 0,
            generationSpeedTps = null,
            createdAt = now,
            updatedAt = now
        )
        dao.insertMessage(userEntity)
        emit(userEntity.toDomain())

        reply(conversation, userEntity)
    }.flowOn(Dispatchers.IO)

    /**
     * What the model reads for a reply to [content] in [conversation], and whether older messages were
     * folded into a summary since the last one. [before]: this exchange's own messages, not history.
     */
    private suspend fun requestFor(conversation: ConversationEntity, content: String, before: Set<String>): Pair<GenerationRequest, Boolean> {
        val completed = dao.getMessagesForConversation(conversation.id)
            // The new user message goes in <user_request>, so leave it out of the history.
            .filter { it.id !in before && it.status == MessageStatus.COMPLETE.name }
        val existingMessages = completed.map { PromptTurn(role = it.role, content = it.content) }
        // (2.33) A long chat's oldest messages may be folded into a summary: the reply gets the
        // summary and the messages after it. A summary whose messages have since changed is left out.
        val folded = Compaction.split(
            conversation.rollingSummary,
            completed.filter { it.role == MessageRole.USER.name || it.role == MessageRole.ASSISTANT.name }
                .map { Compaction.Turn(it.role, it.content, it.createdAt, it.updatedAt, 0) }
        ).summary
        val historyForReply = if (folded == null) existingMessages
            else completed.filter { it.createdAt > folded.through }.map { PromptTurn(role = it.role, content = it.content) }
        // The first reply after a fold says so, once.
        val newlyFolded = folded != null &&
            completed.none { it.role == MessageRole.ASSISTANT.name && it.createdAt > folded.made }

        val persona = personaRepository.byId(conversation.personaId)
        val replyTools = assistantSettings.replyTools.value && toolRunner.enabledFor(persona)
        // (2.24) Short, Normal or Detailed, chosen for this chat.
        val length = replyLengths.get(conversation.id)
        return GenerationRequest(
            conversationId = conversation.id,
            // The persona's own model if it has one, otherwise the default model.
            modelId = personaModels.fileFor(persona.id) ?: conversation.modelId,
            // Chinese tutors get their character / romanization rules from Settings → Chinese.
            // Tutors get the learner's level, a reply format for it, and (Chinese) the character rules.
            personaSystemInstruction = TutorRules.systemInstructionFor(persona, chineseStyle.style.value, tutorLevels.levels.value),
            // (2.96.1) After all that stays the same, so what's been read of that is kept from day to day.
            changingInstruction = listOfNotNull(
                app.localmind.assistant.domain.chat.ReplyLengthRules.instruction(length),
                // (2.25) Every persona knows what day it is.
                app.localmind.assistant.domain.chat.AssistantContext.dateLine(java.time.LocalDate.now(), java.time.ZoneId.systemDefault())
            ).joinToString("\n\n"),
            conversationSummary = folded?.text,
            recentMessages = historyForReply,
            retrievedPassages = emptyList(),
            // What the user asked SlothLlama to remember (Settings → Memory), when memory is on.
            userMemories = runCatching { memory.forPrompt(content.trim()) }.getOrDefault(emptyList()),
            userPrompt = content.trim(),
            temperature = persona.temperature,
            // The engine keeps it within a third of the loaded context.
            maxOutputTokens = app.localmind.assistant.domain.chat.ReplyLengthRules.maxTokens(length, persona.maxOutputTokens, 0),
            // (2.34) The persona's own choice, else Settings → Thinking.
            allowThinking = personaThinking.thinks(persona.id, assistantSettings.thinking.value),
            // (2.32) Any document in the chat, this message included, that isn't the user's own.
            outsideText = app.localmind.assistant.domain.attachments.Attachments.hasOutsideText(content) ||
                existingMessages.any { app.localmind.assistant.domain.attachments.Attachments.hasOutsideText(it.content) },
            speechLanguage = persona.speech,
            // The Trader's and the Librarian's cards keep their lines (1.63), and (1.65) the
            // model may look things up as it answers where the tools are on for this persona.
            shape = CardShapes.forPersona(persona.id, tools = replyTools),
            replyTools = replyTools
        ) to newlyFolded
    }

    /**
     * (2.25) Writes a reply to [userEntity] (already in the chat): a new message, streamed. Used by
     * Send and by Try again, which keeps the earlier reply as a version.
     */
    private suspend fun FlowCollector<ChatMessage>.reply(conversation: ConversationEntity, userEntity: MessageEntity) {
        val now = System.currentTimeMillis()
        val content = userEntity.content
        val userMsgId = userEntity.id

        // 3. Create Assistant Message placeholder with PENDING
        val assistantMsgId = UUID.randomUUID().toString()
        val assistantPlaceholder = MessageEntity(
            id = assistantMsgId,
            conversationId = conversation.id,
            role = MessageRole.ASSISTANT.name,
            content = "",
            status = MessageStatus.PENDING.name,
            errorCode = null,
            parentMessageId = userMsgId,
            modelIdUsed = conversation.modelId,
            personaIdUsed = conversation.personaId,
            isCloudResponse = false,
            promptTokens = 0,
            completionTokens = 0,
            generationSpeedTps = null,
            createdAt = now + 1,
            updatedAt = now + 1
        )
        dao.insertMessage(assistantPlaceholder)
        emit(assistantPlaceholder.toDomain())

        // 4. What the model reads: the instructions, the chat so far and this message
        val (request, newlyFolded) = requestFor(conversation, content, before = setOf(assistantMsgId, userMsgId))

        // 5. Update assistant status to STREAMING
        dao.updateMessageContentAndStatus(
            id = assistantMsgId,
            content = "",
            status = MessageStatus.STREAMING.name,
            updatedAt = System.currentTimeMillis()
        )

        val textAccumulator = StringBuilder()
        // (1.65) What the model looked up and offered to save, kept above and under the reply.
        val looked = mutableListOf<app.localmind.assistant.domain.attachments.ToolResult>()
        val offered = mutableListOf<app.localmind.assistant.domain.tools.Proposal>()
        fun withTools(text: String): String = buildString {
            if (looked.isNotEmpty()) append(app.localmind.assistant.domain.attachments.Attachments.toolsBlock(looked))
            if (offered.isNotEmpty()) append(app.localmind.assistant.domain.attachments.Attachments.proposalsBlock(offered))
            append(text)
        }
        var lastDbFlushTime = System.currentTimeMillis()
        var lastTokenCount = 0

        // Background reading for meaning waits while a reply is written.
        ChatBusy.begin()
        try {
        engine.generate(request).collect { event ->
            when (event) {
                is GenerationEvent.Started -> {
                    emit(
                        assistantPlaceholder.copy(
                            status = MessageStatus.STREAMING.name,
                            promptTokens = event.promptTokensUsed
                        ).toDomain()
                    )
                }

                is GenerationEvent.TokenDelta -> {
                    if (textAccumulator.isEmpty()) {
                        app.localmind.assistant.domain.chat.ReplyTimes.firstWord(assistantMsgId, System.currentTimeMillis() - now)
                    }
                    textAccumulator.append(event.textDelta)
                    lastTokenCount++
                    val currentText = withTools(textAccumulator.toString())
                    val currentTime = System.currentTimeMillis()

                    // Throttle SQLite disk writes to every 150ms or every 10 tokens to avoid I/O thrashing
                    if (currentTime - lastDbFlushTime > 150 || lastTokenCount % 10 == 0) {
                        dao.updateMessageContentAndStatus(
                            id = assistantMsgId,
                            content = currentText,
                            status = MessageStatus.STREAMING.name,
                            updatedAt = currentTime
                        )
                        lastDbFlushTime = currentTime
                    }

                    emit(
                        assistantPlaceholder.copy(
                            content = currentText,
                            status = MessageStatus.STREAMING.name,
                            updatedAt = currentTime
                        ).toDomain()
                    )
                }

                is GenerationEvent.Completed -> {
                    val finalContent = withTools(if (event.fullText.isNotBlank()) event.fullText else textAccumulator.toString())
                    val completionTime = System.currentTimeMillis()
                    // A finished reply carries notes in errorCode (no schema change needed):
                    // LENGTH = stopped at the length limit (offer Continue), TRIMMED = older
                    // messages no longer fit the context. promptTokens holds the context in use.
                    val notes = listOfNotNull(
                        MessageNotes.LENGTH.takeIf { event.stoppedAtLimit },
                        MessageNotes.TRIMMED.takeIf { event.historyTrimmed },
                        MessageNotes.FOLDED.takeIf { newlyFolded },
                        // (3.0.2) The model's word that it looked isn't taken: the app knows whether it did.
                        MessageNotes.UNSOURCED.takeIf {
                            looked.isEmpty() && app.localmind.assistant.domain.chat.Unsourced.claims(
                                app.localmind.assistant.domain.attachments.Attachments.parse(finalContent).text,
                                listOf(content) + request.recentMessages.map { it.content }
                            )
                        }
                    ).joinToString(",").ifEmpty { null }
                    // (1.91) A language tutor's "✏️" correction joins the mistake log, with what you wrote.
                    runCatching {
                        if ("✏" in finalContent) {
                            val persona = personaRepository.byId(conversation.personaId)
                            persona.speech?.let { speech ->
                                mistakes.noteFrom(
                                    reply = finalContent,
                                    said = app.localmind.assistant.domain.attachments.Attachments.summary(content),
                                    language = app.localmind.assistant.data.study.StudyLanguage.from(speech).code,
                                    personaId = persona.id,
                                    conversationId = conversation.id
                                )
                            }
                        }
                    }
                    dao.updateMessageContentAndStatus(
                        id = assistantMsgId,
                        content = finalContent,
                        status = MessageStatus.COMPLETE.name,
                        errorCode = notes,
                        promptTokens = event.contextUsed,
                        updatedAt = completionTime,
                        completionTokens = event.tokensGenerated,
                        speedTps = event.tokensPerSecond
                    )
                    emit(
                        assistantPlaceholder.copy(
                            content = finalContent,
                            status = MessageStatus.COMPLETE.name,
                            errorCode = notes,
                            promptTokens = event.contextUsed,
                            completionTokens = event.tokensGenerated,
                            generationSpeedTps = event.tokensPerSecond,
                            updatedAt = completionTime
                        ).toDomain()
                    )
                }

                is GenerationEvent.Canceled -> {
                    val partial = withTools(if (event.partialText.isNotBlank()) event.partialText else textAccumulator.toString())
                    val cancelTime = System.currentTimeMillis()
                    dao.updateMessageContentAndStatus(
                        id = assistantMsgId,
                        content = partial,
                        status = MessageStatus.CANCELLED.name,
                        updatedAt = cancelTime
                    )
                    emit(
                        assistantPlaceholder.copy(
                            content = partial,
                            status = MessageStatus.CANCELLED.name,
                            updatedAt = cancelTime
                        ).toDomain()
                    )
                }

                is GenerationEvent.Error -> {
                    val errTime = System.currentTimeMillis()
                    val errorContent = if (textAccumulator.isNotEmpty()) textAccumulator.toString() else event.userMessage
                    dao.updateMessageContentAndStatus(
                        id = assistantMsgId,
                        content = errorContent,
                        status = MessageStatus.FAILED.name,
                        errorCode = event.code,
                        updatedAt = errTime
                    )
                    emit(
                        assistantPlaceholder.copy(
                            content = errorContent,
                            status = MessageStatus.FAILED.name,
                            errorCode = event.code,
                            updatedAt = errTime
                        ).toDomain()
                    )
                }

                is GenerationEvent.ToolInvoked -> {
                    // Phase 1 preserves tool invocation event without interrupting stream
                }

                is GenerationEvent.ToolUsed -> {
                    event.shown?.let { looked += it }
                    event.proposal?.let { offered += it }
                    emit(
                        assistantPlaceholder.copy(
                            content = withTools(textAccumulator.toString()),
                            status = MessageStatus.STREAMING.name,
                            updatedAt = System.currentTimeMillis()
                        ).toDomain()
                    )
                }
            }
        }
        } finally {
            ChatBusy.end()
        }
        // (2.33) Once the reply is in, fold the oldest messages if the history is getting full.
        (engine.runtimeState.value as? app.localmind.assistant.domain.inference.EngineRuntimeState.Ready)?.let { ready ->
            val room = ready.maxTokens * 2 / 3 - Compaction.estimate(request.personaSystemInstruction + request.changingInstruction) - TOOLS_AND_MEMORY_TOKENS
            compactor.afterReply(conversation.id, room)
        }
    }

    /**
     * (2.25) Try again: the last question is asked again and its answer written anew. A finished
     * earlier answer is kept as a version ([MessageStatus.ALTERNATE], hidden from the chat and the
     * model) so you can step back to it; up to [AnswerVersions.MAX] are kept. Anything else after
     * the question (a failed or empty reply) goes.
     */
    override fun regenerateLastResponse(conversationId: String): Flow<ChatMessage> = flow {
        val messages = dao.getMessagesForConversation(conversationId)
        val lastUser = messages.lastOrNull { it.role == MessageRole.USER.name } ?: return@flow
        val conversation = dao.getConversationById(conversationId) ?: return@flow
        val kept = mutableListOf<MessageEntity>()
        messages.filter { it.createdAt > lastUser.createdAt }.forEach { m ->
            val version = m.role == MessageRole.ASSISTANT.name && m.parentMessageId == lastUser.id && m.content.isNotBlank() &&
                m.status in VERSION_STATUSES
            if (version) {
                kept += m
                if (m.status != MessageStatus.ALTERNATE.name) dao.updateMessageStatus(m.id, MessageStatus.ALTERNATE.name)
            } else {
                dao.deleteMessage(m.id)
            }
        }
        // With the new one, no more than MAX: the oldest go.
        kept.sortedBy { it.createdAt }.dropLast(AnswerVersions.MAX - 1).forEach { dao.deleteMessage(it.id) }
        reply(conversation, lastUser)
    }.flowOn(Dispatchers.IO)

    /** (2.25) Shows [messageId]'s version of its reply; the one shown before becomes a version. */
    override suspend fun showVersion(messageId: String) = withContext(Dispatchers.IO) {
        val target = dao.getMessageById(messageId) ?: return@withContext
        val parent = target.parentMessageId ?: return@withContext
        dao.getMessagesForConversation(target.conversationId)
            .filter { it.role == MessageRole.ASSISTANT.name && it.parentMessageId == parent && it.status in VERSION_STATUSES }
            .forEach { m ->
                val wanted = if (m.id == messageId) MessageStatus.COMPLETE.name else MessageStatus.ALTERNATE.name
                if (m.status != wanted) dao.updateMessageStatus(m.id, wanted)
            }
    }

    override fun editAndResend(
        conversationId: String,
        messageId: String,
        newContent: String
    ): Flow<ChatMessage> = flow {
        val targetMessage = dao.getMessageById(messageId) ?: return@flow
        // Remove target message and all subsequent messages to branch cleanly
        dao.deleteMessagesFromTimestamp(conversationId, targetMessage.createdAt)
        sendMessage(conversationId, newContent).collect {
            emit(it)
        }
    }.flowOn(Dispatchers.IO)

    private fun deriveAutoTitle(prompt: String): String {
        // Photos and documents are carried in the text; the title uses what was typed, or (2.86) the
        // attachment's name when the words only point at it ("From this card only: …").
        val parsed = app.localmind.assistant.domain.attachments.Attachments.parse(prompt)
        return app.localmind.assistant.domain.chat.titleFor(parsed.text, parsed.documents.firstOrNull()?.name)
    }

    private fun ConversationEntity.toDomain(): Conversation = Conversation(
        id = id,
        title = title,
        personaId = personaId,
        modelId = modelId,
        rollingSummary = rollingSummary,
        parentConversationId = parentConversationId,
        isArchived = isArchived,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun MessageEntity.toDomain(): ChatMessage = ChatMessage(
        id = id,
        conversationId = conversationId,
        role = MessageRole.fromString(role),
        content = content,
        status = MessageStatus.fromString(status),
        errorCode = errorCode,
        parentMessageId = parentMessageId,
        modelIdUsed = modelIdUsed,
        personaIdUsed = personaIdUsed,
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        generationSpeedTps = generationSpeedTps,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

const val DEFAULT_MODEL_ID = "gemma-2-2b-it-litert-int4"

/** (2.33) Room kept, when judging how full a chat is, for the tool instructions and memory lines. */
private const val TOOLS_AND_MEMORY_TOKENS = 600

/** (2.25) The statuses a reply kept as a version may have. */
private val VERSION_STATUSES = setOf(MessageStatus.COMPLETE.name, MessageStatus.CANCELLED.name, MessageStatus.ALTERNATE.name)
