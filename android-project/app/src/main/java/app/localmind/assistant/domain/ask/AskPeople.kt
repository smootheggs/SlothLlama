package app.localmind.assistant.domain.ask

/**
 * (2.1) Who an Ask offers, and who it starts on. One Ask button on every screen; the person who
 * answers is chosen in its sheet. The row keeps a steady order, so a face doesn't jump about
 * between visits: the screen's suggestion first, then the one you picked here last time, then
 * the people you've asked lately anywhere, then SlothLlama. The one you picked here last time
 * is selected when you come back; the first time, the screen's suggestion is.
 */
object AskPeople {

    /** Faces shown in the row before More. */
    const val SHOWN = 4

    /** Recent picks kept across the app. */
    const val RECENT = 6

    /**
     * The row, at most [max] long: [suggested], [last], the [recent] picks, then [general]; only
     * ids in [known] (a persona deleted since is left out), each once.
     */
    fun row(suggested: String?, last: String?, recent: List<String>, general: String, known: Set<String>, max: Int = SHOWN): List<String> =
        (listOfNotNull(suggested, last) + recent + general)
            .filter { it in known }
            .distinct()
            .take(max)

    /** Who's selected: last time's pick here, else the suggestion, else [general]. */
    fun selected(suggested: String?, last: String?, general: String, known: Set<String>): String =
        listOfNotNull(last, suggested).firstOrNull { it in known } ?: general

    /** [recent] with [picked] moved to the front, at most [RECENT]. */
    fun picked(recent: List<String>, picked: String): List<String> = (listOf(picked) + recent.filter { it != picked }).take(RECENT)
}
