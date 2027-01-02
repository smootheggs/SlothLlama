package app.localmind.assistant.domain.notes

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * (3.0.5) Templates: what a new note can start from. Three come with the app; any note of yours tagged
 * #template is one too, called by its title, and takes the place of one of the three with the same name.
 * One titled "Daily" isn't offered: each day's note starts from it.
 *
 * {{date}}, {{day}} and {{time}} are filled in when it's used. Nothing else in braces is touched.
 */
object NoteTemplates {
    const val TAG = "template"
    const val DAILY = "Daily"
    private const val MAX_OWN = 30
    private val DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
    private val DAY = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
    private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val TAG_TEXT = Regex("""(?<![^\s(])#template(?![\p{L}\p{N}_/-])""", RegexOption.IGNORE_CASE)

    data class Template(
        val name: String,
        val text: String,
        val checklist: List<CheckItem> = emptyList(),
        val quote: String = "",
        val source: NoteSource? = null,
        /** From one of your notes that holds words from outside: what starts from it does too. */
        val outside: Boolean = false
    )

    private val OURS = listOf(
        Template("Reading", "# \n\n**In short:** \n\n**What I think:** \n\n#reading", source = NoteSource(SourceKind.BOOK)),
        Template("Meeting", "# Meeting, {{date}}\n\n**With:** \n\n## Notes\n- \n\n## Decided\n- ", listOf(CheckItem(""))),
        Template("Trade", "# Trade, {{date}}\n\n**Setup:** \n**Entry:** \n**Stop:** \n**Size:** \n**Exit:** \n**Lesson:** \n\n#trading")
    )

    fun isTemplate(n: Note): Boolean = !n.handwritten && !DayNotes.isDay(n) && TAG in NoteLinks.tags(n)

    /** What a new note can start from: yours by name, then ours. */
    fun all(notes: List<Note>): List<Template> {
        val own = own(notes).filterNot { same(it.name, DAILY) }
        return own + OURS.filterNot { o -> own.any { same(it.name, o.name) } }
    }

    /** The one each day's note starts from, if you've made one. */
    fun daily(notes: List<Note>): Template? = own(notes).firstOrNull { same(it.name, DAILY) }

    private fun own(notes: List<Note>): List<Template> = notes.asSequence().filter(::isTemplate)
        .sortedByDescending { it.updatedAt }.map(::of).filter { it.name.isNotEmpty() }
        .distinctBy { NoteLinks.key(it.name) }.take(MAX_OWN).sortedBy { NoteLinks.key(it.name) }.toList()

    private fun of(n: Note): Template {
        val text = untag(n.text)
        val name = nameOf(text)
        return Template(
            name,
            // "Daily" names the template; a day's note has its date for a title.
            if (same(name, DAILY)) text.lineSequence().dropWhile { it.isBlank() }.drop(1).joinToString("\n").trim('\n') else text,
            n.checklist.map { CheckItem(untag(it.text)) }, n.quote, n.source, n.outside
        )
    }

    /** Only the lines with the tag change: "**With:** " keeps the space its words go after. */
    private fun untag(text: String) = text.lineSequence().joinToString("\n") { l ->
        if (TAG_TEXT.containsMatchIn(l)) TAG_TEXT.replace(l, "").trimEnd() else l
    }.trim('\n')

    /** "Meeting, {{date}}" is called Meeting. */
    private fun nameOf(text: String) = NoteLinks.titleOf(text).replace(FILLED, " ").trim(' ', ',', ':', '-', '–', '·').replace(SPACES, " ")
    private val FILLED = Regex("""\{\{(?:date|day|time)\}\}""")
    private val SPACES = Regex(" {2,}")

    private fun same(a: String, b: String) = NoteLinks.key(a) == NoteLinks.key(b)

    /** [blank] started from [t]. What it already has, such as the book it's from, stays. */
    fun start(t: Template, blank: Note, now: LocalDateTime): Note = blank.copy(
        text = fill(t.text, now).take(NoteRules.MAX_TEXT),
        checklist = t.checklist.map { it.copy(text = fill(it.text, now), done = false, from = "") },
        quote = t.quote, source = blank.source ?: t.source, outside = blank.outside || t.outside
    )

    fun fill(text: String, now: LocalDateTime): String =
        text.replace("{{date}}", DATE.format(now)).replace("{{day}}", DAY.format(now)).replace("{{time}}", TIME.format(now))

    /** Where to start writing: the end of the first line, where a heading or a field waits for its words. */
    fun cursor(text: String): Int = text.indexOf('\n').let { if (it < 0) text.length else it }
}
