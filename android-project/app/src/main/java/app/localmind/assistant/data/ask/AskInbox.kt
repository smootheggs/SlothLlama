package app.localmind.assistant.data.ask

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Something the app was opened to do: from "Ask SlothLlama" or a home-screen shortcut. */
sealed interface LaunchRequest {
    /** Text selected in another app, to be explained in a new chat. */
    data class Ask(val text: String) : LaunchRequest
    /** Start a new chat with this persona. */
    data class StartChat(val personaId: String) : LaunchRequest
    /** Open the flashcards. */
    data object Flashcards : LaunchRequest
    /**
     * Shared from another app ("Share to SlothLlama"): a new chat with the text, photo or
     * document attached and [prompt] waiting in the box. Nothing is sent until you tap send.
     */
    data class Shared(
        val prompt: String,
        val photo: String? = null,
        val document: app.localmind.assistant.domain.attachments.DocumentText? = null,
        /** Who answers; null keeps the open persona (or the general assistant over a tutor). */
        val personaId: String? = null,
        /**
         * (2.1) Sent at once: a question you typed or picked in the app's Ask sheet. Something
         * shared from another app is never sent by itself.
         */
        val send: Boolean = false
    ) : LaunchRequest
    /** Open the SlothLobster page. */
    data object Lobster : LaunchRequest
    /** (2.12) Open the Express: from the Lobster's breaking-headline notice. */
    data object Express : LaunchRequest
    /** (1.76) Open this chat full size: from its bubble, notification or shortcut. */
    data class OpenChat(val conversationId: String) : LaunchRequest
    /** (1.78) A tutor's bubble chat full size (or a new chat with it): from its notification or shortcut. */
    data class OpenTutor(val personaId: String) : LaunchRequest
    /**
     * (1.82) The Notes page, at one note when [noteId] is given: from a bubble or its shortcut.
     * (1.85) Or showing one [notebook]: a book's notes, from SlothBooks.
     */
    data class OpenNotes(val noteId: String?, val notebook: String? = null) : LaunchRequest
    /** (1.99) Look this up in Wikipedia: a word selected in another app ("Look up in Wikipedia"). */
    data class Wikipedia(val text: String) : LaunchRequest
    /**
     * (2.27) Debug builds only: open one page by its name, for the screen check (CI opens every
     * page on the JVM and fails if one crashes). Release builds never post it.
     */
    data class OpenScreen(val name: String) : LaunchRequest
}

/** Holds the latest launch request until the main screen picks it up. */
@Singleton
class AskInbox @Inject constructor() {
    private val _pending = MutableStateFlow<LaunchRequest?>(null)
    val pending: StateFlow<LaunchRequest?> = _pending.asStateFlow()

    fun post(request: LaunchRequest) {
        _pending.value = request
    }

    /** Hands the request over once. */
    fun take(): LaunchRequest? = _pending.value.also { _pending.value = null }
}
