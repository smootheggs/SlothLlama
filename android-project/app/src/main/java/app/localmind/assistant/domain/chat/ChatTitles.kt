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
