package app.localmind.assistant.domain.code

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * (2.71) A track's lessons (learn-code/<track>/LESSONS.json, from tools/slothcode/build_lessons.py,
 * which ran every snippet to prove what each lesson says): one per concept, each a worked example,
 * predictions, lines to put in order, a bug to find, and recall cards. Shown and graded here;
 * nothing in them is run on the tablet.
 */
object CodeLessons {
    const val FORMAT = "slothcode-lessons"

    @Serializable
    data class Step(val lines: List<Int>, val label: String, val note: String = "")

    @Serializable
    data class Example(val code: String, val output: String, val steps: List<Step>, val before: String? = null)

    @Serializable
    data class Predict(val code: String, val output: String, val why: String = "")

    @Serializable
    data class Line(val text: String, val indent: Int)

    @Serializable
    data class Distractor(val text: String, val indent: Int, @kotlinx.serialization.SerialName("instead_of") val insteadOf: Int, val why: String = "")

    @Serializable
    data class Parsons(
        val task: String,
        val lines: List<Line>,
        val distractors: List<Distractor> = emptyList(),
        /** Every order of [lines] that passed the check (build_lessons tried them all). */
        val orders: List<List<Int>>,
        val why: String = ""
    )

    @Serializable
    data class Diagnose(val task: String, val code: String, val line: Int, val fix: String, val why: String = "")

    @Serializable
    data class Card(val id: String, val kind: String, val front: String, val back: String, val code: String? = null)

    @Serializable
    data class Lesson(
        val concept: String,
        val idea: String,
        val example: Example,
        val predict: List<Predict>,
        val parsons: Parsons,
        val diagnose: Diagnose,
        val cards: List<Card>
    ) {
        /** The lesson's own cards, and one for each prediction (added when you get it wrong). */
        fun predictionCard(i: Int): Card = predict[i].let { p ->
            val prefix = cards.firstOrNull()?.id?.substringBeforeLast('-') ?: concept
            val back = "It prints:\n\n```\n${p.output}\n```" + if (p.why.isNotBlank()) "\n\n${p.why}" else ""
            Card("$prefix-p${i + 1}", "predict", "What does this print?", back, p.code)
        }
    }

    @Serializable
    data class Lessons(val format: String, val v: Int = 1, val track: String, val lessons: List<Lesson>) {
        fun of(concept: String): Lesson? = lessons.firstOrNull { it.concept == concept }
        val cards: List<Card> get() = lessons.flatMap { l -> l.cards + l.predict.indices.map(l::predictionCard) }
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** The lessons, checked against the pack's concepts: indices in range, card ids unique. */
    fun parse(text: String, track: String, concepts: List<String>): Lessons {
        val l = json.decodeFromString(Lessons.serializer(), text)
        require(l.format == FORMAT && l.track == track) { "Not the $track lessons" }
        require(l.lessons.all { it.concept in concepts }) { "A lesson for a concept the pack doesn't have" }
        val ids = HashSet<String>()
        for (s in l.lessons) {
            val n = s.parsons.lines.size
            require(n in 2..12 && s.parsons.orders.isNotEmpty()) { "${s.concept}: odd lines in order" }
            require(s.parsons.orders.all { o -> o.size == n && o.sorted() == (0 until n).toList() }) { "${s.concept}: an odd order" }
            require(s.parsons.distractors.all { it.insteadOf in 0 until n }) { "${s.concept}: an odd distractor" }
            require(s.diagnose.line in 1..(s.diagnose.code.count { it == '\n' } + 1)) { "${s.concept}: an odd bug line" }
            val lines = s.example.code.count { it == '\n' } + 1
            require(s.example.steps.all { st -> st.lines.all { it in 1..lines } }) { "${s.concept}: an odd step" }
        }
        require(l.cards.all { ids.add(it.id) }) { "Two cards with one id" }
        return l
    }

    // --- predictions ---------------------------------------------------------------------------

    /** Your answer is right when it's the printed text, give or take spaces at line ends and blank lines at the end. */
    fun predictRight(answer: String, output: String): Boolean = tidy(answer) == tidy(output)

    private fun tidy(s: String) = s.replace("\r\n", "\n").lines().map { it.trimEnd() }.dropLastWhile { it.isEmpty() }.dropWhile { it.isEmpty() }

    // --- lines in order ------------------------------------------------------------------------

    /**
     * The lines to choose from, as indices: 0 until lines.size are the solution's, after them the
     * distractors. Mixed the same way each time for a lesson, and never left in the right order.
     */
    fun pool(p: Parsons, seed: String): List<Int> {
        val all = (0 until p.lines.size + p.distractors.size).toMutableList()
        val random = java.util.Random(seed.hashCode().toLong())
        repeat(4) {
            all.shuffle(random)
            if (all.take(p.lines.size) != (0 until p.lines.size).toList()) return all
        }
        return all.reversed()
    }

    fun text(p: Parsons, i: Int): String = if (i < p.lines.size) p.lines[i].text else p.distractors[i - p.lines.size].text

    /** One line you've placed: which ([line], as in [pool]) and how far in. */
    data class Placed(val line: Int, val indent: Int)

    /** How your lines read: [right], or what to look at ([wrong]: the rows, from 0). */
    data class Verdict(val right: Boolean, val message: String, val wrong: Set<Int> = emptySet())

    fun grade(p: Parsons, placed: List<Placed>): Verdict {
        val n = p.lines.size
        placed.indexOfFirst { it.line >= n }.takeIf { it >= 0 }?.let { row ->
            val d = p.distractors[placed[row].line - n]
            return Verdict(false, "One of these lines doesn't belong. " + d.why, setOf(row))
        }
        if (placed.size < n) return Verdict(false, "${n - placed.size} more line${if (n - placed.size == 1) "" else "s"} to place.")
        val order = placed.map { it.line }
        val badIndent = placed.indices.filter { placed[it].indent != p.lines[placed[it].line].indent }.toSet()
        if (order in p.orders) {
            return if (badIndent.isEmpty()) Verdict(true, p.why.ifBlank { "Right." })
            else Verdict(false, "The order's right. Indentation counts in Python: look at the marked line${if (badIndent.size == 1) "" else "s"}.", badIndent)
        }
        // The accepted order closest to yours: the rows where it differs are the ones to look at.
        val closest = p.orders.minBy { o -> o.indices.count { o[it] != order[it] } }
        val off = order.indices.filter { closest[it] != order[it] }.toSet()
        return Verdict(false, "Not in an order that works yet: look at the marked lines.", off)
    }

    /** The indent a new line starts at: the one before it, one deeper after a line ending in ':'. */
    fun indentAfter(p: Parsons, placed: List<Placed>): Int {
        val last = placed.lastOrNull() ?: return 0
        return last.indent + if (text(p, last.line).trimEnd().endsWith(":")) 1 else 0
    }
}
