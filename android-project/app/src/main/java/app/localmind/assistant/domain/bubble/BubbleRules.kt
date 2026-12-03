package app.localmind.assistant.domain.bubble

/** What happened when a chat was floated. */
enum class BubbleOutcome {
    /** It's on screen as a bubble, open. */
    FLOATING,
    /** Android lets you pick which chats bubble: it waits in the shade for its bubble button. */
    IN_SHADE,
    /** Bubbles are switched off for the app, or everywhere. */
    BUBBLES_OFF,
    /** Notifications are off, and bubbles come through them. */
    NOTIFICATIONS_OFF
}

/** The user's choice in Android's settings for this app's bubbles. */
enum class BubbleChoice { ALL, SELECTED, NONE }

/** What a bubble opens. */
sealed interface BubbleTarget {
    /** (1.76) One chat, floated from its menu. Bubbles made by 1.76 still open this way. */
    data class Chat(val conversationId: String) : BubbleTarget
    /** (1.78) A tutor: the chat you last had with it in the bubble, or a new one. */
    data class Tutor(val personaId: String) : BubbleTarget
}

/** (1.76) The plain rules behind chat bubbles, kept apart from Android so they can be tested. */
object BubbleRules {
    const val SHORTCUT_PREFIX = "chat:"
    /** (1.78) A tutor's bubble and shortcut. */
    const val TUTOR_PREFIX = "tutor:"
    private val ID_FORM = Regex("^[A-Za-z0-9_-]{1,64}$")

    fun shortcutIdFor(conversationId: String) = SHORTCUT_PREFIX + conversationId

    fun tutorShortcutIdFor(personaId: String) = TUTOR_PREFIX + personaId

    /** A bubble's address, as path segments: `tutor/<persona>` (1.78) or `<chat>` (1.76). */
    fun targetOf(segments: List<String>): BubbleTarget? = when {
        segments.size == 2 && segments.first() == "tutor" -> validId(segments.last())?.let { BubbleTarget.Tutor(it) }
        segments.size == 1 -> validId(segments.first())?.let { BubbleTarget.Chat(it) }
        else -> null
    }

    /**
     * Floats at once when Android lets every chat bubble, or this one was let before; with
     * "selected", it waits in the shade for you to tap its bubble button; otherwise it can't.
     */
    fun outcomeFor(choice: BubbleChoice, chosenBefore: Boolean): BubbleOutcome = when {
        choice == BubbleChoice.NONE -> BubbleOutcome.BUBBLES_OFF
        choice == BubbleChoice.ALL || chosenBefore -> BubbleOutcome.FLOATING
        else -> BubbleOutcome.IN_SHADE
    }

    /** Only something shaped like the app's own chat ids (UUIDs) is accepted from an intent. */
    fun validId(id: String?): String? = id?.takeIf { ID_FORM.matches(it) }
}
