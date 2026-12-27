package app.localmind.assistant.domain.chat

/** (1.72.1) The longest title a new chat is given from its first line. */
const val AUTO_TITLE_MAX = 60

/**
 * The title a new chat gets from the first line typed: the whole line when it fits, otherwise cut
 * at the last word that fits in [AUTO_TITLE_MAX] characters, with "…". Before 1.72.1 it was cut
 * at 30 characters mid-word ("Help me read this regression o…"), shorter than the two lines the
 * Continue card and the chat list have room for.
 */
fun autoTitle(line: String, max: Int = AUTO_TITLE_MAX): String {
    val clean = line.trim().replace(Regex("\\s+"), " ")
    if (clean.length <= max) return clean
    val cut = clean.take(max - 1)
    val space = cut.lastIndexOf(' ')
    // A single long word (a URL, a pasted token): cut it where it stands rather than leave one word.
    val body = if (space >= max / 2) cut.substring(0, space) else cut
    return body.trimEnd(' ', ',', ';', ':', '-', '–', '—') + "…"
}

/**
 * (2.86) The title for a chat's first message: when it opens by pointing at what's attached ("From
 * this card only: …", "Using the attached document, …") and something is, the attachment's name
 * ("Desk card · Extra edition"), rather than the instruction. Otherwise [autoTitle] of the words.
 */
fun titleFor(words: String, attachmentName: String?): String {
    val first = words.trim().lines().firstOrNull { it.isNotBlank() }.orEmpty()
    val name = attachmentName?.trim().orEmpty()
    if (name.isNotEmpty() && (first.isEmpty() || pointsAtAttached(first))) return autoTitle(name)
    return autoTitle(first.ifEmpty { "New Chat" })
}

/** (2.87) Whether the words open by pointing at what's attached, as a card's own prompt does. */
fun pointsAtAttached(words: String): Boolean =
    words.trim().lines().firstOrNull { it.isNotBlank() }?.let { POINTS_AT_ATTACHED.containsMatchIn(it) } == true

private val POINTS_AT_ATTACHED = Regex(
    "^(from|using|with|based on|according to)\\s+(only\\s+)?(this|these|the|the attached)\\s+(card|cards|document|documents|page|text|file|notes?|headlines)\\b",
    RegexOption.IGNORE_CASE
)
