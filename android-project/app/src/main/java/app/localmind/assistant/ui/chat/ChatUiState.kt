package app.localmind.assistant.ui.chat

import app.localmind.assistant.domain.model.ChatMessage
import app.localmind.assistant.domain.model.Conversation
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.domain.persona.Persona

enum class VoiceInputState { IDLE, LISTENING, TRANSCRIBING }

/** A photo and/or document waiting to be sent with the next message. [busy]: one is being read. */
data class PendingAttachments(
    val photo: String? = null,
    val document: app.localmind.assistant.domain.attachments.DocumentText? = null,
    val busy: Boolean = false
) {
    val isEmpty: Boolean get() = photo == null && document == null
}

/** Hands-free conversation: the app listens, sends, reads the reply aloud, and listens again. */
enum class HandsFreeState { OFF, LISTENING, TRANSCRIBING, THINKING, SPEAKING }

enum class ModelRuntimeStatus {
    READY,
    GENERATING,
    NO_MODEL_LOADED,
    /** (1.76) In a bubble, nothing loaded yet on purpose: the model wakes when you send. */
    RESTING,
    ERROR
}

/** (1.76) The saved-state key a bubble puts its chat under (see BubbleActivity). */
const val BUBBLE_CONVERSATION = "app.localmind.assistant.BUBBLE_CONVERSATION"

/** (1.78) The saved-state key a tutor's bubble puts the tutor under. */
const val BUBBLE_TUTOR = "app.localmind.assistant.BUBBLE_TUTOR"

data class ChatUiState(
    val conversations: List<Conversation> = emptyList(),
    val archivedConversations: List<Conversation> = emptyList(),
    val activeConversationId: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val isGenerating: Boolean = false,
    val streamingMessageId: String? = null,
    val activeModelName: String = "Starting…",
    val modelStatus: ModelRuntimeStatus = ModelRuntimeStatus.NO_MODEL_LOADED,
    val editingMessage: ChatMessage? = null,
    val errorMessage: String? = null,
    val renameTarget: Conversation? = null,
    val deleteTarget: Conversation? = null,
    val isClearAllConfirmOpen: Boolean = false,
    val isDrawerOpen: Boolean = false,
    val personas: List<Persona> = BuiltInPersonas.all,
    /** The loaded model's context size in tokens (0 until a model is ready). */
    val contextSize: Int = 0,
    /** The loaded model has a vision file (null while no model is loaded). */
    val canSeePhotos: Boolean? = null,
    /** The active conversation's persona, or the one new chats will use. */
    val activePersona: Persona = BuiltInPersonas.default,
    /** (2.25) The latest reply's id and its versions, when Try again has made more than one. */
    val latestVersions: Pair<String, app.localmind.assistant.domain.chat.Versions>? = null
) {
    val activeConversation: Conversation?
        get() = conversations.find { it.id == activeConversationId }
            ?: archivedConversations.find { it.id == activeConversationId }
}

/** (2.25) A look-up from this chat: how far the order has got, and the Lobster's findings once they're back. */
data class LookUpView(
    val item: app.localmind.assistant.data.chat.ChatLookUp,
    val state: app.localmind.assistant.data.lobster.OrderState?,
    val found: app.localmind.assistant.data.lobster.LobsterCatch?
)
