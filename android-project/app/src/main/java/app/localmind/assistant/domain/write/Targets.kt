package app.localmind.assistant.domain.write

import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * (2.75) A project's targets: [words] for the whole of it (0 for none), optionally [by] a day
 * (days since 1970, 0 for none), the [days] you write (bit 0 Monday … bit 6 Sunday), and today's
 * session: the pace that date needs ([usePace]) or a number of your own ([session]).
 * [draftOnly]: only the Draft's words count. [note]: a quiet word when today's goal is reached.
 */
@Serializable
data class Targets(
    val words: Int = 0,
    val by: Long = 0,
    val days: Int = Pace.WEEKDAYS,
    val session: Int = 0,
    val usePace: Boolean = true,
    val draftOnly: Boolean = true,
    val note: Boolean = false
)

/**
 * (2.75) One day's writing: what the counted words changed by ([written], so cutting counts as
 * well as adding) and the [goal] set when it began. A session is a calendar day, midnight to
 * midnight where you are.
 */
/**
 * (2.77) The colour of Writing's page: as the app (dark or light, as set), white, cream (the
 * notepad's cream paper) or black, whatever the app's own colours are.
 */
enum class WritingPage(val label: String) {
    APP("As the app"), WHITE("White"), CREAM("Cream"), BLACK("Black");

    companion object {
        fun of(name: String?): WritingPage = entries.firstOrNull { it.name == name } ?: APP
    }
}

@Serializable
data class Session(val day: Long, val written: Int = 0, val goal: Int = 0, val reached: Boolean = false)

object Pace {
    /** Monday to Friday. */
    const val WEEKDAYS = 0b0011111
    const val EVERY_DAY = 0b1111111
    const val MAX_WORDS = 10_000_000
    /** Counting days further ahead than this isn't useful, and keeps the count quick. */
    private const val MAX_SPAN = 3_660L

    fun clean(t: Targets): Targets = t.copy(
        words = t.words.coerceIn(0, MAX_WORDS),
        by = t.by.coerceAtLeast(0),
        days = (t.days and EVERY_DAY).takeIf { it != 0 } ?: EVERY_DAY,
        session = t.session.coerceIn(0, MAX_WORDS)
    )

    /** Whether [day] (days since 1970) is one of [days]. */
    fun writes(days: Int, day: Long): Boolean = days and (1 shl (LocalDate.ofEpochDay(day).dayOfWeek.value - 1)) != 0

    /** The writing days from [from] to [to], both included. */
    fun writingDays(from: Long, to: Long, days: Int): Int {
        if (to < from) return 0
        var n = 0
        var d = from
        val end = minOf(to, from + MAX_SPAN)
        while (d <= end) { if (writes(days, d)) n++; d++ }
        return n
    }

    /**
     * Words a writing day needs to reach the target by its date, [today] included; null without a
     * target and a date. Past the date (or with no writing day left), all that's left.
     */
    fun daily(t: Targets, counted: Int, today: Long): Int? {
        if (t.words <= 0 || t.by <= 0) return null
        val left = (t.words - counted).coerceAtLeast(0)
        if (left == 0) return 0
        val n = writingDays(today, t.by, t.days)
        return if (n <= 0) left else (left + n - 1) / n
    }

    /** Today's goal: the pace (when it's a writing day) or your own number; 0 for none. */
    fun goal(t: Targets, counted: Int, today: Long): Int =
        if (t.usePace) (daily(t, counted, today)?.takeIf { writes(t.days, today) } ?: 0) else t.session

    /** "500 words a day to reach 80,000 by 1 June 2027: 56,040 to go over 112 writing days, 5 a week." */
    fun describe(t: Targets, counted: Int, today: Long, date: (Long) -> String): String? {
        if (t.words <= 0) return null
        val left = (t.words - counted).coerceAtLeast(0)
        if (left == 0) return "Reached: ${grouped(counted)} of ${grouped(t.words)}."
        if (t.by <= 0) return "${grouped(left)} to go. Add a date for a daily pace."
        val n = writingDays(today, t.by, t.days)
        val perWeek = Integer.bitCount(t.days)
        if (n <= 0) return "The date has passed with ${grouped(left)} to go: choose a later one for a pace."
        val pace = (left + n - 1) / n
        return "${grouped(pace)} words a day to reach ${grouped(t.words)} by ${date(t.by)}: ${grouped(left)} to go over " +
            "$n writing ${if (n == 1) "day" else "days"}, $perWeek a week."
    }

    fun grouped(n: Int): String = "%,d".format(n)
}
