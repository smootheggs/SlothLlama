package app.localmind.assistant.domain.tutor

import kotlinx.serialization.Serializable

/**
 * (1.91) The tutor loop's mistake log. Every tutor marks a correction with a line starting "✏️":
 * the corrected sentence and one short explanation. Each one is kept here with what you wrote,
 * and the part that changed ("了", "the article") is what tells a repeat: the same fix needed
 * again is the same habit, and a habit is worth a flashcard. Plain Kotlin, tested on the computer.
 */
@Serializable
data class Mistake(
    val id: String,
    /** The study language's code ("zh", "yue", "ja", "fr"…). */
    val language: String,
    /** What you wrote. */
    val said: String,
    /** The tutor's corrected version. */
    val corrected: String,
    /** The tutor's short explanation ("" if it gave none). */
    val why: String = "",
    /** The part that changed, folded, for telling repeats. */
    val fix: String = "",
    val personaId: String = "",
    val conversationId: String = "",
    val at: Long = 0,
    /** Made into a flashcard already. */
    val carded: Boolean = false
)

/** One habit: the mistakes that needed the same fix, newest first. */
data class Habit(val fix: String, val language: String, val mistakes: List<Mistake>) {
    val times: Int get() = mistakes.size
    val latest: Mistake get() = mistakes.first()
}

object MistakeRules {
    const val MAX = 2_000
    const val MAX_SAID = 400
    const val MAX_WHY = 300
    /** How many times the same fix makes a habit worth a card. */
    const val REPEAT = 2

    /** Where the corrected text stops and the explanation starts, in the ways tutors write it. */
    private val SPLITS = listOf(" — ", " – ", " - ", " -- ", "（", "(", " → ", "：", ": ", "。 ", ". ")

    /**
     * The correction in a tutor's [reply], or null when it has none. The first "✏️" line counts;
     * labels such as "Correction:" are dropped. [said] is what you wrote, kept with it.
     */
    fun extract(reply: String, said: String, language: String, at: Long, id: String, personaId: String = "", conversationId: String = ""): Mistake? {
        val line = reply.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("✏") } ?: return null
        var body = line.removePrefix("✏️").removePrefix("✏").replace("**", "").trim()
        body = body.replace(Regex("^(?i)(correction|corrected|better|correct)\\s*[:：]\\s*"), "")
        if (body.isEmpty()) return null
        val cut = SPLITS.mapNotNull { s -> body.indexOf(s).takeIf { it > 0 }?.let { it to s } }.minByOrNull { it.first }
        val corrected: String
        val why: String
        if (cut == null) {
            corrected = body
            why = ""
        } else {
            val (at0, sep) = cut
            // Keep a sentence's own full stop with it ("我吃了。 ").
            val keep = if (sep == "。 " || sep == ". ") sep.trim() else ""
            corrected = (body.substring(0, at0) + keep).trim()
            why = body.substring(at0 + sep.length).trim().removeSuffix(")").removeSuffix("）").trim()
        }
        val c = corrected.trim('"', '“', '”', '「', '」', '*').trim()
        val s = said.trim().take(MAX_SAID)
        if (c.isEmpty() || s.isEmpty() || fold(c) == fold(s)) return null
        return Mistake(
            id = id, language = language, said = s, corrected = c.take(MAX_SAID), why = why.take(MAX_WHY),
            fix = fold(changed(s, c)), personaId = personaId, conversationId = conversationId, at = at
        )
    }

    /**
     * The part of [corrected] that differs from [said]: what's left once the shared start and end
     * go (closing punctuation aside). In a language written with spaces it's widened to whole
     * words ("les", not "l").
     */
    fun changed(said: String, corrected: String): String {
        val a = said.trim().trimEnd(*ENDS)
        val b = corrected.trim().trimEnd(*ENDS)
        var start = 0
        while (start < a.length && start < b.length && a[start] == b[start]) start++
        var end = 0
        while (end < a.length - start && end < b.length - start && a[a.length - 1 - end] == b[b.length - 1 - end]) end++
        fun widen(t: String, from: Int, to: Int): String {
            if (' ' !in t) return t.substring(from, to)
            var f = from
            var e = to
            while (f > 0 && t[f - 1] != ' ') f--
            while (e < t.length && t[e] != ' ') e++
            return t.substring(f, e)
        }
        val fix = widen(b, start, b.length - end).trim()
        // Nothing added (a word dropped): the dropped part is the fix.
        return fix.ifEmpty { widen(a, start, a.length - end).trim() }.ifEmpty { b }.take(40)
    }

    private val ENDS = charArrayOf('。', '.', '!', '！', '?', '？', ',', '，', '、', ' ')

    /** Lowercased, without punctuation and spaces, for comparing. */
    fun fold(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

    /** A new mistake joins the log unless it's the same correction of the same words again. */
    fun add(log: List<Mistake>, m: Mistake): List<Mistake> {
        if (log.any { it.language == m.language && fold(it.said) == fold(m.said) && fold(it.corrected) == fold(m.corrected) }) return log
        return (listOf(m) + log).take(MAX)
    }

    /** The log as habits, the most repeated first, then the most recent. */
    fun habits(log: List<Mistake>): List<Habit> =
        log.filter { it.fix.isNotEmpty() }
            .groupBy { it.language to it.fix }
            .map { (k, ms) -> Habit(k.second, k.first, ms.sortedByDescending { it.at }) }
            .sortedWith(compareByDescending<Habit> { it.times }.thenByDescending { it.latest.at })

    /** Habits seen at least [REPEAT] times and not carded yet: the ones to suggest as cards. */
    fun worthACard(log: List<Mistake>): List<Habit> = habits(log).filter { h -> h.times >= REPEAT && h.mistakes.none { it.carded } }
}
