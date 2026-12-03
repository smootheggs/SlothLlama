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

/** (1.76) The plain rules behind chat bubbles, kept apart from Android so they can be tested. */
object BubbleRules {
    const val SHORTCUT_PREFIX = "chat:"
    private val ID_FORM = Regex("^[A-Za-z0-9_-]{1,64}$")

    fun shortcutIdFor(conversationId: String) = SHORTCUT_PREFIX + conversationId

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
