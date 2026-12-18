package app.localmind.assistant.domain.edition

import kotlinx.serialization.Serializable
import java.util.Locale

/*
 * (2.8) The same story across languages, found by meaning. The Lobster groups a paper's stories by
 * their headlines' words, which misses the same event told in German, French or Chinese. On the
 * tablet, the embedding model behind search by meaning (EmbeddingGemma, offline, on the CPU) gives
 * each story a vector; stories whose vectors are close enough are one story, and the candidates
 * the Lobster found abroad by a story's names (EdStory.maybe) are confirmed or left out.
 *
 * The paper itself is never changed: what was joined is kept beside it ([Joins] in the saved
 * paper) and laid over it when it's shown ([apply]), so a stricter or looser setting can join it
 * again. Each join says why ("meaning 0.86 · Lagarde"), and the story's page shows it.
 */

/** One group: its lead story's key, the stories joined to it, the candidates confirmed, and why each joined. */
@Serializable
data class Join(
    val lead: String,
    val members: List<String> = emptyList(),
    val maybe: List<String> = emptyList(),
    val why: Map<String, String> = emptyMap()
)

/** A paper's joins: which model and setting made them, when, and the groups. */
@Serializable
data class Joins(
    val by: String = "",
    val level: String = Grouping.USUAL,
    val at: Long = 0,
    val groups: List<Join> = emptyList()
)

object Grouping {
    const val STRICT = "strict"
    const val USUAL = "usual"
    const val LOOSE = "loose"
    val LEVELS = listOf(STRICT, USUAL, LOOSE)

    /**
     * How close two stories' vectors must be (cosine similarity) to be one story. Unrelated news
     * scores well below these; the same event retold scores above. "Strict" joins only the
     * clearest, "loose" more (and risks joining two stories on one topic).
     */
    fun threshold(level: String): Float = when (level) {
        STRICT -> 0.86f
        LOOSE -> 0.74f
        else -> 0.80f
    }

    /**
     * Above the threshold by this much, a story joins on meaning alone; nearer it, the two must also
     * share a name or a number (Lagarde, 2027), so two stories on one topic don't become one. A story
     * in another script can only join on meaning alone.
     */
    const val MARGIN = 0.05f

    /** EmbeddingGemma's prompt for texts to be grouped. */
    const val PROMPT = "task: clustering | query: "

    /** What's given the model for a story: its headline, and the start of its summary. */
    fun text(st: EdStory): String =
        PROMPT + st.title.trim() + if (st.summary.isNotBlank()) ". " + st.summary.trim().take(200) else ""

    private val CALENDAR = setOf(
        "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"
    )

    /**
     * A headline's capitalised words, acronyms and numbers, folded, each with whether it counts on
     * its own: a word past the first, an acronym or a number does; a headline's first word only
     * counts when the other headline has it past its first (any headline starts with a capital).
     */
    private fun marks(title: String): Map<String, Boolean> {
        val tokens = title.split(Regex("[^\\p{L}\\p{N}'’.-]+"))
            .map { it.trim('\'', '’', '.', '-').removeSuffix("'s").removeSuffix("’s") }
            .filter { it.isNotEmpty() }
        val out = LinkedHashMap<String, Boolean>()
        tokens.forEachIndexed { i, t ->
            val caps = t.length >= 2 && t.all { it.isUpperCase() || it.isDigit() } && t.any { it.isLetter() }
            val number = t.length >= 2 && t.all { it.isDigit() }
            val name = t.first().isUpperCase() && t.length >= 3
            if ((name || caps || number) && t.lowercase() !in CALENDAR) {
                val k = Packs.fold(t)
                out[k] = (out[k] ?: false) || i > 0 || caps || number
            }
        }
        return out
    }

    /** A headline's names and numbers, folded: capitalised words but the first (unless an acronym), numbers of two digits or more. */
    fun names(title: String): Set<String> = marks(title).filterValues { it }.keys

    /** The names two headlines share: each counted where at least one of them has it past its first word. */
    fun shared(a: String, b: String): Set<String> {
        val ma = marks(a)
        val mb = marks(b)
        return ma.keys.filter { it in mb && (ma.getValue(it) || mb.getValue(it)) }.toSet()
    }

    /** Why [b] is the same story as [a] at similarity [sim], or null if it isn't. */
    fun why(sim: Float, a: EdStory, b: EdStory, threshold: Float): String? {
        val score = String.format(Locale.ROOT, "%.2f", sim)
        if (sim >= threshold + MARGIN) return "meaning $score"
        if (sim < threshold) return null
        val common = shared(a.title, b.title)
        return if (common.isEmpty()) null else "meaning $score · ${common.first()}"
    }

    /** Cosine similarity of two unit-length vectors. */
    fun similarity(a: FloatArray, b: FloatArray): Float {
        val n = minOf(a.size, b.size)
        var s = 0f
        for (i in 0 until n) s += a[i] * b[i]
        return s
    }

    /**
     * Everything to give the model for a paper, by key: its news stories and their candidates.
     * (2.11) Round-ups (by [roundups], the words) are left out: a story with no vector stays as it
     * is, so a round-up never leads a group or joins one.
     */
    fun toEmbed(e: EditionOut, roundups: List<String> = emptyList()): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (st in Editions.news(e)) {
            if (Roundups.find(st.title, roundups) != null) continue
            out.getOrPut(Editions.storyKey(st)) { text(st) }
            st.maybe.forEach { m -> if (Roundups.find(m.title, roundups) == null) out.getOrPut(Editions.storyKey(m)) { text(m) } }
        }
        return out
    }

    /**
     * The joins for a paper. Its news stories in paper order (top stories first, then the sections):
     * each joins the first group whose lead it matches, else leads a group of its own, so a group
     * never drifts away from its lead. Then each group's candidates (its lead's and its members')
     * are confirmed against the lead, from outlets the group doesn't have yet. Stories without a
     * vector stay as they are. Only groups that changed something are kept.
     */
    fun plan(e: EditionOut, vectors: Map<String, FloatArray>, level: String, by: String, at: Long): Joins {
        val t = threshold(level)
        class Group(val lead: EdStory, val v: FloatArray) {
            val members = ArrayList<EdStory>()
            val why = LinkedHashMap<String, String>()
        }
        val groups = ArrayList<Group>()
        for (st in Editions.news(e)) {
            val v = vectors[Editions.storyKey(st)] ?: continue
            var joined = false
            for (g in groups) {
                if (g.lead.outlet.isNotBlank() && g.lead.outlet.equals(st.outlet, ignoreCase = true)) continue
                val w = why(similarity(g.v, v), g.lead, st, t) ?: continue
                g.members += st
                g.why[Editions.storyKey(st)] = w
                joined = true
                break
            }
            if (!joined) groups += Group(st, v)
        }
        val out = groups.mapNotNull { g ->
            val have = (listOf(g.lead) + g.members).flatMap { s -> listOf(s.outlet) + s.also + s.articles.map { it.outlet } }
                .map { it.lowercase() }.toHashSet()
            val confirmed = ArrayList<String>()
            for (m in (listOf(g.lead) + g.members).flatMap { it.maybe }) {
                val k = Editions.storyKey(m)
                if (m.outlet.lowercase() in have || k in g.why) continue
                val v = vectors[k] ?: continue
                val w = why(similarity(g.v, v), g.lead, m, t) ?: continue
                have += m.outlet.lowercase()
                confirmed += k
                g.why[k] = w
            }
            if (g.members.isEmpty() && confirmed.isEmpty()) null
            else Join(Editions.storyKey(g.lead), g.members.map(Editions::storyKey), confirmed, g.why.toMap())
        }
        return Joins(by = by, level = level, at = at, groups = out)
    }

    /**
     * The paper as it's shown, with [joins] laid over it: each group's members and confirmed
     * candidates become its lead's articles (marked with why), the members leave their sections, and
     * the top stories are ordered by how many outlets carried them. Without joins, the paper as it is.
     */
    fun apply(e: EditionOut, joins: Joins?): EditionOut {
        if (joins == null || joins.groups.isEmpty()) return e
        val byLead = joins.groups.associateBy { it.lead }
        val gone = joins.groups.flatMap { it.members }.toHashSet()
        val all = Editions.news(e).associateBy(Editions::storyKey)
        fun merged(st: EdStory): EdStory {
            val j = byLead[Editions.storyKey(st)] ?: return st
            val members = j.members.mapNotNull { all[it] }
            val candidates = (listOf(st) + members).flatMap { it.maybe }.associateBy(Editions::storyKey)
            val added = members.flatMap { m ->
                listOf(m.copy(articles = emptyList(), maybe = emptyList(), joined = j.why[Editions.storyKey(m)].orEmpty())) + m.articles
            } + j.maybe.mapNotNull { k -> candidates[k]?.copy(joined = j.why[k].orEmpty()) }
            val articles = (st.articles + added)
                .filterNot { it.outlet.equals(st.outlet, ignoreCase = true) && st.outlet.isNotBlank() }
                .distinctBy { it.outlet.lowercase().ifBlank { Editions.storyKey(it) } }
                .take(Editions.MAX_ARTICLES)
            val also = (st.also + articles.map { it.outlet } + members.flatMap { it.also })
                .filter { it.isNotBlank() && !it.equals(st.outlet, ignoreCase = true) }
                .distinctBy { it.lowercase() }
            return st.copy(articles = articles, also = also, outlets = maxOf(st.outlets, 1 + also.size))
        }
        return e.copy(
            top = e.top.filterNot { Editions.storyKey(it) in gone }.map(::merged).sortedByDescending { it.outlets },
            sections = e.sections.map { sec -> sec.copy(stories = sec.stories.filterNot { Editions.storyKey(it) in gone }.map(::merged)) }
        )
    }
}
