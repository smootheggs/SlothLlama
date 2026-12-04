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
    /** (1.82) SlothLlama's own bubble: it opens on a quick note; its Chat is the general assistant's. */
    data object Toolkit : BubbleTarget
}

/** (1.82) The tabs along the top of every bubble. */
/** (1.82) A bubble's tabs, in order. (1.87) Photo: take or pick a picture and read its words. */
enum class BubbleTab(val label: String) { CHAT("Chat"), NOTE("Note"), LOOK_UP("Look up"), TONES("Tones"), PHOTO("Photo") }

/** (1.76) The plain rules behind chat bubbles, kept apart from Android so they can be tested. */
object BubbleRules {
    const val SHORTCUT_PREFIX = "chat:"
    /** (1.78) A tutor's bubble and shortcut. */
    const val TUTOR_PREFIX = "tutor:"
    /** (1.82) SlothLlama's own bubble and shortcut. */
    const val TOOLKIT_ID = "sloth:notes"
    /** (1.82) Opens the Notes page; "note:<id>" opens one note on it. */
    const val NOTES_TARGET = "notes"
    const val NOTE_PREFIX = "note:"
    private val ID_FORM = Regex("^[A-Za-z0-9_-]{1,64}$")
    val TOOLKIT_SEGMENTS = listOf("sloth", "notes")

    /** The tab a bubble opens on: a quick note in SlothLlama's own, the chat in a tutor's. */
    fun startTab(target: BubbleTarget): BubbleTab = if (target == BubbleTarget.Toolkit) BubbleTab.NOTE else BubbleTab.CHAT

    fun shortcutIdFor(conversationId: String) = SHORTCUT_PREFIX + conversationId

    /** A shortcut some bubble stands on, which the app's own shortcut list must keep. */
    fun isBubbleShortcut(id: String): Boolean = id.startsWith(SHORTCUT_PREFIX) || id.startsWith(TUTOR_PREFIX) || id == TOOLKIT_ID

    fun tutorShortcutIdFor(personaId: String) = TUTOR_PREFIX + personaId

    /** A bubble's address, as path segments: `sloth/notes` (1.82), `tutor/<persona>` (1.78) or `<chat>` (1.76). */
    fun targetOf(segments: List<String>): BubbleTarget? = when {
        segments == TOOLKIT_SEGMENTS -> BubbleTarget.Toolkit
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
