package app.localmind.assistant.domain.suggest

import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.data.study.WordCandidate
import app.localmind.assistant.domain.books.Book
import app.localmind.assistant.domain.books.UserShelf
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.domain.notes.NoteNear
import kotlinx.serialization.Serializable
import kotlin.math.ln

/** What the assistant may suggest for. */
enum class SuggestRoom(val label: String, val about: String) {
    PAPERS("Papers", "Putting papers on your shelves"),
    STUDY("Study", "Making flashcards from your reading and your language chats"),
    NOTES("Notes", "Giving notes a tag you already use")
}

/** How soon after you've looked at the page Today mentions suggestions again. */
enum class HowOften(val label: String, val days: Int) { DAILY("Every day", 1), WEEKLY("Once a week", 7), NEVER("Never", 0) }

/**
 * (3.1.1) Something the assistant could do for you, offered and never done by itself. What's offered is worked out by
 * rules from what you have: your shelves, your tags, your highlights, your tutors' word lists. No model is run for it,
 * and no words of a paper or a page can ask for anything.
 */
sealed interface Suggestion {
    val id: String
    val room: SuggestRoom
    val title: String
    val why: String
    /** What "Not now" puts aside: each thing in it, so one that joins later can still be suggested. */
    val keys: List<String>
}

data class Filing(val book: String, val title: String, val shelf: String, val shelfName: String)

data class FilePapers(val papers: List<Filing>) : Suggestion {
    override val id = "file"
    override val room = SuggestRoom.PAPERS
    override val title = if (papers.size == 1) "Put 1 paper on a shelf" else "Put ${papers.size} papers on your shelves"
    override val why = papers.groupBy { it.shelfName }.entries.sortedByDescending { it.value.size }
        .joinToString(", ", if (papers.size == 1) "By its subject: " else "By their subjects: ", ".") { (name, on) -> if (papers.size == 1) name else "${on.size} to $name" }
    override val keys = papers.map { "file:${it.book}" }
}

data class NamedNote(val id: String, val title: String)

data class TagNotes(val tag: String, val notes: List<NamedNote>) : Suggestion {
    override val id = "tag:$tag"
    override val room = SuggestRoom.NOTES
    override val title = "Tag ${notes.size} ${if (notes.size == 1) "note" else "notes"} #$tag"
    override val why = "Other notes like ${if (notes.size == 1) "it" else "them"} have this tag."
    override val keys = notes.map { "tag:${it.id}" }
}

/** Something you marked while reading, and its [page] (from 0) in a paper. */
data class Passage(val text: String, val page: Int? = null) {
    val key: String get() = Suggest.fold(text).let { "${it.length}:${it.hashCode()}" }
}

data class ReadingCards(val source: String, val name: String, val passages: List<Passage>, val quotes: Int) : Suggestion {
    override val id = "cards:$source"
    override val room = SuggestRoom.STUDY
    override val title = "Make cards from $name"
    override val why = (passages.size - quotes).let { marks ->
        listOfNotNull(
            marks.takeIf { it > 0 }?.let { if (it == 1) "1 highlight" else "$it highlights" },
            quotes.takeIf { it > 0 }?.let { if (it == 1) "1 quote" else "$it quotes" }
        ).joinToString(" and ", "From ", ". You'll see each card first.")
    }
    override val keys = listOf(id)
}

data class WordCards(val language: StudyLanguage, val words: List<WordCandidate>) : Suggestion {
    override val id = "words:${language.code}"
    override val room = SuggestRoom.STUDY
    override val title = "Make ${words.size} cards from your ${language.label} chats"
    override val why = "Words you've met lately that aren't cards yet: " + words.take(SHOWN).joinToString(", ") { it.term } +
        if (words.size > SHOWN) " and ${words.size - SHOWN} more." else "."
    override val keys = words.map { Suggest.wordKey(language, it.term) }

    private companion object { const val SHOWN = 4 }
}

/** Something you said "Not now" to: put aside until [until]. The second time it's for good. */
@Serializable
data class Quiet(val until: Long, val times: Int) {
    fun holds(now: Long): Boolean = now < until

    companion object {
        private const val WEEK = 7 * 86_400_000L
        fun more(had: Quiet?, now: Long): Quiet = if (had == null) Quiet(now + WEEK, 1) else Quiet(Long.MAX_VALUE, had.times + 1)
    }
}

object Suggest {
    // --- papers ---

    /** Papers on no shelf, each with the shelf whose books are about the same things. Null when there's none that's clear. */
    fun papers(books: List<Book>, shelves: List<UserShelf>, quiet: Set<String>): FilePapers? {
        if (shelves.isEmpty()) return null
        val known = shelves.mapTo(HashSet()) { it.id }
        val loose = books.filter { b -> b.isPaper && b.shelves.none { it in known } && "file:${b.id}" !in quiet }
        if (loose.isEmpty()) return null
        val of = books.associate { it.id to subjects(listOf(it.title, it.genre, it.subgenre, it.topic, it.about).joinToString(" ")) }
        val seen = of.values.flatten().groupingBy { it }.eachCount()
        val on = shelves.map { s ->
            val its = books.filter { s.id in it.shelves }.map { of.getValue(it.id) }
            Triple(s, subjects(s.name), its.flatten().groupingBy { it }.eachCount().mapValues { it.value.toDouble() / its.size })
        }
        val found = loose.mapNotNull { b ->
            val words = of.getValue(b.id)
            val scores = on.map { (s, name, usual) ->
                var score = 0.0; var shared = 0
                for (w in words) {
                    val here = (usual[w] ?: 0.0) + if (w in name) 1.0 else 0.0
                    if (here == 0.0) continue
                    val all = on.sumOf { (_, n, u) -> (u[w] ?: 0.0) + if (w in n) 1.0 else 0.0 }
                    score += ln(1.0 + books.size.toDouble() / (seen[w] ?: 1)) * here / all
                    shared += if (w in name) 2 else 1
                }
                Triple(s, score, shared)
            }.sortedByDescending { it.second }
            val (shelf, best, shared) = scores.first()
            val next = scores.getOrNull(1)?.second ?: 0.0
            if (shared < 2 || next >= best * CLEAR) null else Filing(b.id, b.title, shelf.id, shelf.name)
        }.take(MAX)
        return found.takeIf { it.isNotEmpty() }?.let(::FilePapers)
    }

    /** The words that say what something's about: folded, without the common ones and the ones every title has. */
    internal fun subjects(text: String): Set<String> = words(text).filterTo(LinkedHashSet()) { it !in COMMON }

    /** Words of four letters and up, singular; Chinese and Japanese two characters at a time. */
    internal fun words(text: String): Set<String> {
        val out = LinkedHashSet<String>()
        for (run in Regex("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]+|[\\p{L}&&[^\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]]+").findAll(fold(text)).map { it.value }) {
            if (run[0].code >= 0x3040) { if (run.length >= 2) run.windowed(2).forEach(out::add); continue }
            val w = when {
                run.endsWith("ies") && run.length > 5 -> run.dropLast(3) + "y"
                run.endsWith("s") && !run.endsWith("ss") && run.length > 4 -> run.dropLast(1)
                else -> run
            }
            if (w.length >= 4) out += w
        }
        return out
    }

    internal fun fold(s: String): String =
        java.text.Normalizer.normalize(s.lowercase().trim(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace(Regex("\\s+"), " ")

    // --- notes ---

    /**
     * Notes without a tag, and one of your own tags for each: the one two or more of the notes [near] it in meaning have,
     * or, without a meaning model, two or more of the notes on the same book.
     */
    fun tags(notes: List<Note>, near: Map<String, List<Note>>, quiet: Set<String>, now: Long): List<TagNotes> {
        val onBook = notes.filter { it.source?.title?.isNotBlank() == true }.groupBy { fold(it.source!!.title) }
        return notes.filter { taggable(it, quiet, now) }.mapNotNull { n ->
            val tag = NoteNear.tags(n, near[n.id].orEmpty(), 1).firstOrNull()
                ?: n.source?.title?.takeIf { it.isNotBlank() }?.let { NoteNear.tags(n, onBook[fold(it)].orEmpty() - n, 1).firstOrNull() }
            tag?.let { it to NamedNote(n.id, NoteLinks.title(n).ifBlank { n.source?.label.orEmpty() }.ifBlank { "Your note" }) }
        }.groupBy({ it.first }, { it.second }).entries.sortedByDescending { it.value.size }.take(MAX_TAGS).map { (t, its) -> TagNotes(t, its.take(MAX)) }
    }

    /** A note long enough to be about something, that isn't a day's, isn't being written, and has no tag. */
    fun taggable(n: Note, quiet: Set<String>, now: Long): Boolean =
        !DayNotes.isDay(n) && now - n.updatedAt > SETTLED_MS && n.plain.length >= LONG_ENOUGH && NoteLinks.tags(n).isEmpty() && "tag:${n.id}" !in quiet

    /** [text] with #[tag] at its end: on the line of tags it ends in, or on a line of its own. */
    fun withTag(text: String, tag: String): String {
        val t = text.trimEnd(); val last = t.lines().last()
        return (t + (if (last.startsWith("#") && !last.startsWith("# ")) " " else "\n\n") + "#$tag").trim()
    }

    /** [text] without the last #[tag] in it. */
    fun withoutTag(text: String, tag: String): String {
        val m = Regex("(^|\\s+)#${Regex.escape(tag)}(?![\\p{L}\\p{N}_/-])", RegexOption.IGNORE_CASE).findAll(text).lastOrNull() ?: return text
        return text.removeRange(m.range)
    }

    // --- cards ---

    /** What you marked in [source] that no card was made of yet, when there's enough of it for some. */
    fun reading(source: String, name: String, passages: List<Passage>, quotes: Int, used: Set<String>, quiet: Set<String>): ReadingCards? {
        if ("cards:$source" in quiet) return null
        val once = passages.filter { it.text.isNotBlank() }.distinctBy { it.key }
        val fresh = once.filter { it.key !in used }
        if (fresh.size < ENOUGH) return null
        return ReadingCards(source, name, fresh, quotes.coerceAtMost(fresh.size))
    }

    /** The words [found] in a tutor's word lists that aren't cards you [have], when there are enough to be worth asking. */
    fun words(language: StudyLanguage, found: List<WordCandidate>, have: Set<String>, quiet: Set<String>): WordCards? {
        val mine = have.flatMapTo(HashSet(), ::forms)
        val met = HashSet<String>()
        val new = found.filter { w ->
            w.meaning.isNotBlank() && wordKey(language, w.term) !in quiet && forms(w.term).let { f -> f.isNotEmpty() && f.none { it in mine } && f.none { it in met }.also { met += f } }
        }.take(MAX_WORDS)
        return new.takeIf { it.size >= ENOUGH }?.let { WordCards(language, it) }
    }

    /** "时间 / 時間" is two ways to write one word. */
    private fun forms(term: String): List<String> = term.split('/', '／').map(::fold).filter { it.isNotEmpty() }

    fun wordKey(language: StudyLanguage, term: String): String = "word:${language.code}:${forms(term).firstOrNull().orEmpty()}"

    // --- when ---

    /** Whether Today mentions them, when the page was last [opened] then (0: never). */
    fun mention(often: HowOften, opened: Long, now: Long): Boolean =
        often != HowOften.NEVER && (opened == 0L || now - opened >= often.days * 86_400_000L)

    const val ENOUGH = 3
    /** How far back a tutor's words are looked for. */
    const val WORDS_DAYS = 14
    private const val MAX = 12
    private const val MAX_TAGS = 3
    private const val MAX_WORDS = 20
    private const val LONG_ENOUGH = 40
    private const val SETTLED_MS = 3_600_000L
    /** The next shelf has to have less than this much of the best one's score. */
    private const val CLEAR = 0.5

    /** Words that say nothing of a subject, or that any paper's title has. */
    private val COMMON = setOf(
        "about", "after", "also", "among", "analysis", "approach", "based", "been", "before", "being", "between", "beyond", "both", "case", "century",
        "chapter", "data", "does", "edition", "effect", "essay", "evidence", "first", "from", "general", "have", "history", "into", "introduction", "issue", "journal",
        "large", "make", "many", "method", "model", "more", "most", "much", "need", "note", "number", "only", "other", "over", "paper", "part", "problem",
        "process", "research", "result", "review", "second", "selected", "several", "some", "study", "such", "survey", "system", "than", "that", "their", "them",
        "then", "theory", "there", "these", "they", "this", "through", "time", "toward", "under", "upon", "used", "using", "very", "volume", "were", "what",
        "when", "where", "which", "while", "with", "within", "without", "work", "world", "your",
        // The same in the other languages a shelf may be in.
        "como", "desde", "entre", "esta", "este", "para", "pour", "dans", "avec", "sont", "sobre", "della", "delle", "come", "nach", "oder", "sich", "über", "uber", "eine", "einer", "zwischen"
    )
}
