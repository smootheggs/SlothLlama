package app.localmind.assistant.domain.reading

import kotlinx.serialization.Serializable

/**
 * A passage you highlighted while reading (1.66), kept to come back to: in the morning paper's
 * "From your reading", spaced like flashcards, so what you remember comes back less often.
 * [savedOn] and [dueOn] are days since 1970 (local).
 */
@Serializable
data class Highlight(
    val id: String,
    val text: String,
    /** The book, article or story it's from. */
    val title: String,
    /** Where you read it: SlothBooks, Later, the Express, the Library, a catch. */
    val where: String,
    val savedOn: Long,
    val dueOn: Long,
    /** How many times in a row you've remembered it (which step of [Highlights.STEPS] is next). */
    val step: Int = 0,
    val lapses: Int = 0
)

object Highlights {
    /** Days until it comes back: the first look, then each time you remember it. */
    val STEPS = listOf(3, 7, 30, 90, 240)
    /** The most kept, the longest passage, and how many come back on one morning. */
    const val MAX_KEPT = 1_000
    const val MAX_CHARS = 800
    const val PER_DAY = 3

    fun new(id: String, text: String, title: String, where: String, today: Long): Highlight =
        Highlight(id, clean(text), title.trim().take(160), where.trim().take(40), today, today + STEPS[0])

    /** You remembered it: it comes back after the next, longer step. */
    fun remembered(h: Highlight, today: Long): Highlight {
        val next = (h.step + 1).coerceAtMost(STEPS.size - 1)
        return h.copy(step = next, dueOn = today + STEPS[next])
    }

    /** Again soon: tomorrow, and the ladder starts over. */
    fun again(h: Highlight, today: Long): Highlight = h.copy(step = 0, lapses = h.lapses + 1, dueOn = today + 1)

    /** Those due by [today], the longest-waiting first, at most [limit]. */
    fun due(all: List<Highlight>, today: Long, limit: Int = PER_DAY): List<Highlight> =
        all.filter { it.dueOn <= today }.sortedWith(compareBy({ it.dueOn }, { it.savedOn })).take(limit)

    /** A line under the passage: when it was last seen, in words. */
    fun seen(h: Highlight, today: Long): String {
        val gap = (today - h.savedOn).coerceAtLeast(0)
        return when {
            h.lapses > 0 && h.step == 0 -> "back again, as you asked"
            h.step == 0 -> "first look back, ${days(gap)} after you saved it"
            else -> "back after ${days(STEPS[h.step].toLong())}"
        }
    }

    /** Next time, in words, for the Library's list. */
    fun next(h: Highlight, today: Long): String {
        val d = h.dueOn - today
        return when {
            d <= 0 -> "due today"
            d == 1L -> "back tomorrow"
            else -> "back in ${days(d)}"
        }
    }

    private fun days(n: Long): String = when {
        n == 7L -> "a week"
        n in 28L..31L -> "a month"
        n == 1L -> "a day"
        else -> "$n days"
    }

    /** One passage, as kept: spaces folded, no control characters, capped. */
    fun clean(text: String): String =
        text.filter { it == '\n' || !it.isISOControl() }.replace(Regex("[ \\t]+"), " ").replace(Regex("\\n{3,}"), "\n\n").trim().take(MAX_CHARS)

    /** True when [text] is mostly Chinese (it can make a flashcard from its words). */
    fun isChinese(text: String): Boolean {
        val han = text.count { it in '一'..'鿿' }
        return han >= 2 && han * 2 >= text.count { it.isLetter() }
    }
}
