package app.localmind.assistant.ui.chat.components

import androidx.compose.runtime.compositionLocalOf

/**
 * What the reply UI can ask the chat to do, provided once by the chat screen instead of being
 * threaded through every list item.
 */
data class ChatActions(
    /** The loaded model's context size in tokens, for the "used / total" gauge (0 = unknown). */
    val contextSize: Int = 0,
    /** Continue a reply that stopped at the length limit. */
    val onContinue: (() -> Unit)? = null,
    /** Repeat-after-me with a sentence from this reply (tutors only). */
    val onPractise: ((String) -> Unit)? = null,
    /** Save the idea card in this reply to the idea book (the Trader only). */
    val onSaveIdea: ((String) -> Unit)? = null,
    /** Take the rule card in this reply to SlothDesk, as an idea's draft (the Trader only, 1.49). */
    val onSaveRule: ((String) -> Unit)? = null,
    /** Save the gist card in this reply to the book's card in SlothBooks (the Librarian only). */
    val onSaveGist: ((String) -> Unit)? = null,
    /** Keep this reply as the desk's notes on today's edition (the desk persona the edition asked). */
    val onKeepOnDesk: ((String) -> Unit)? = null,
    /** (1.65) Save it / Not now on something a reply offered: (message id, proposal id, save). */
    val onProposal: ((String, String, Boolean) -> Unit)? = null,
    /** (2.25) The latest reply's id and its versions after Try again, and stepping between them. */
    val versions: Pair<String, app.localmind.assistant.domain.chat.Versions>? = null,
    val onShowVersion: ((String) -> Unit)? = null,
    /** (2.25) Ask the Lobster to look up the question a reply answered (by the reply's id); null when it isn't set up. */
    val onLookItUp: ((String) -> Unit)? = null,
    /** (2.33) See the summary the chat's oldest messages were folded into. */
    val onShowFolded: (() -> Unit)? = null,
    /** (3.0.2) Put the question a reply answered (by the reply's id) to Ask my tablet. */
    val onAskTablet: ((String) -> Unit)? = null
)

val LocalChatActions = compositionLocalOf { ChatActions() }
