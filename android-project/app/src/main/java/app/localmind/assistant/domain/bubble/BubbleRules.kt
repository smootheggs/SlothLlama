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

/**
 * (1.82) A bubble's tabs. (1.87) Photo: take or pick a picture and read its words. (2.20) Which of
 * them show, and in what order, is yours to choose ([BubbleTabRules]). (2.21) Write: a page to
 * write or draw on with a pen or a finger.
 */
enum class BubbleTab(val label: String) { CHAT("Chat"), NOTE("Note"), LOOK_UP("Look up"), WRITE("Write"), TONES("Tones"), PHOTO("Photo") }

/**
 * (2.20) The tabs a bubble shows: up to [MAX], in your order. Chat always stays (a tutor's bubble
 * is its chat); the rest can be hidden and brought back.
 */
object BubbleTabRules {
    const val MAX = 5
    /** (2.21) Write takes Tones' place; Tones can be brought back. */
    val DEFAULT: List<BubbleTab> = listOf(BubbleTab.CHAT, BubbleTab.NOTE, BubbleTab.LOOK_UP, BubbleTab.WRITE, BubbleTab.PHOTO)

    /** No repeats, Chat kept (first, if it was missing), at most [MAX]. */
    fun clean(tabs: List<BubbleTab>): List<BubbleTab> {
        val distinct = tabs.distinct()
        val withChat = if (BubbleTab.CHAT in distinct) distinct else listOf(BubbleTab.CHAT) + distinct
        return withChat.take(MAX)
    }

    /** The stored form: names joined by commas. */
    fun encode(tabs: List<BubbleTab>): String = clean(tabs).joinToString(",") { it.name }

    /** Reads [encode]'s form; unknown names are skipped, and nothing usable gives [DEFAULT]. */
    fun decode(text: String?): List<BubbleTab> {
        if (text.isNullOrBlank()) return DEFAULT
        val byName = BubbleTab.entries.associateBy { it.name }
        val tabs = text.split(',').mapNotNull { byName[it.trim()] }
        return if (tabs.isEmpty()) DEFAULT else clean(tabs)
    }

    /** The tabs you could add: those not shown, in their usual order. */
    fun hidden(shown: List<BubbleTab>): List<BubbleTab> = BubbleTab.entries.filter { it !in shown }

    fun canHide(tab: BubbleTab): Boolean = tab != BubbleTab.CHAT

    /** [tab] moved one place earlier ([by] = -1) or later (+1); the ends stay put. */
    fun move(shown: List<BubbleTab>, tab: BubbleTab, by: Int): List<BubbleTab> {
        val i = shown.indexOf(tab)
        val j = i + by
        if (i < 0 || j !in shown.indices) return shown
        return shown.toMutableList().apply { add(j, removeAt(i)) }
    }

    fun hide(shown: List<BubbleTab>, tab: BubbleTab): List<BubbleTab> = if (canHide(tab)) shown - tab else shown

    /** [tab] added at the end, unless [MAX] are already shown. */
    fun show(shown: List<BubbleTab>, tab: BubbleTab): List<BubbleTab> =
        if (tab in shown || shown.size >= MAX) shown else shown + tab

    /**
     * The row to draw: [shown], plus [current] at the end while you're on a tab you've hidden
     * (Look up's tone link still opens Tones), so you can see where you are and step back.
     */
    fun row(shown: List<BubbleTab>, current: BubbleTab): List<BubbleTab> = if (current in shown) shown else shown + current
}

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

    /**
     * The tab a bubble opens on: a quick note in SlothLlama's own, the chat in a tutor's. (2.20)
     * If you've hidden Note, SlothLlama's opens on your first tab.
     */
    fun startTab(target: BubbleTarget, shown: List<BubbleTab> = BubbleTabRules.DEFAULT): BubbleTab = when {
        target != BubbleTarget.Toolkit -> BubbleTab.CHAT
        BubbleTab.NOTE in shown -> BubbleTab.NOTE
        else -> shown.firstOrNull() ?: BubbleTab.CHAT
    }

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
