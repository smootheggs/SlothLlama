package app.localmind.assistant.domain.write

import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.NoteSource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * (2.81) A jot: words caught for a Write project from the bubble or the Notes page. It becomes a
 * document at the top of the project's Notes folder, named for when it was written, marked new
 * until it's opened, and marked as outside words when some of them weren't yours (a quote, or
 * a note that was already marked so), so it's treated as outside text if Write ever feeds the model.
 */
object Jots {
    const val FROM_BUBBLE = "bubble"
    const val FROM_NOTES = "notes"
    val FROMS = setOf("", FROM_BUBBLE, FROM_NOTES)

    private val TIME = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH)

    /** "Jot · 26 Dec, 21:40". */
    fun title(now: Long, zone: ZoneId = ZoneId.systemDefault()): String = "Jot · " + TIME.format(Instant.ofEpochMilli(now).atZone(zone))

    /** The jot's Markdown: the quote (each line marked "> "), the words, and where it came from. */
    fun text(words: String, quote: String = "", source: String = "", url: String = ""): String {
        val parts = ArrayList<String>()
        val q = quote.replace("\r\n", "\n").trim()
        if (q.isNotEmpty()) parts += q.lines().joinToString("\n") { "> " + it.trimStart('>', ' ') }
        val w = words.replace("\r\n", "\n").trim()
        if (w.isNotEmpty()) parts += w
        // One line: a title with line breaks in it can't push words into the jot's body.
        val from = listOf(source, url.takeIf { it.trim().startsWith("https://") }.orEmpty())
            .map { it.replace(SPACES, " ").trim() }.filter { it.isNotEmpty() }
        if (from.isNotEmpty()) parts += "From: " + from.joinToString(" · ")
        return parts.joinToString("\n\n")
    }

    private val SPACES = Regex("\\s+")

    /** True when a jot holds words that aren't yours; (2.95.10) a web page's own title counts, as in a note. */
    fun outside(quote: String, markedOutside: Boolean, source: NoteSource?): Boolean = NoteRules.isOutside(quote, source, markedOutside)
}
