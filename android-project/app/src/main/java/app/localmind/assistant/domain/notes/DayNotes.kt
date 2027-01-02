package app.localmind.assistant.domain.notes

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * (3.0.4) Today's note: an ordinary note whose id is its day ("day-2027-01-01"), so there's one a day, the
 * same one on every device, and an older version still opens it. Its title is its date.
 *
 * Items not ticked off move to today's note ([carry]): moved, not copied, and never ticked for you. Each
 * keeps the day it was first written ([CheckItem.from]).
 */
object DayNotes {
    private const val PREFIX = "day-"
    private val ID = Regex("""day-(\d{4}-\d{2}-\d{2})""")
    private val TITLE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH)
    private val SHORT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private val WEEKDAY = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
    private val DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val DATE_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    fun id(day: LocalDate): String = PREFIX + day

    /** The day [id] is the note of; null for any other note, a copy of a day's note included. */
    fun dayOf(id: String): LocalDate? = ID.matchEntire(id)?.let { day(it.groupValues[1]) }

    fun isDay(n: Note): Boolean = dayOf(n.id) != null

    /** "Friday 1 January 2027". */
    fun title(day: LocalDate): String = TITLE.format(day)

    /** "Fri 1 Jan". */
    fun short(day: LocalDate): String = SHORT.format(day)

    fun blank(day: LocalDate, now: Long): Note = Note(id(day), "", now, now)

    /** A date as kept in [CheckItem.from], or null for anything else (a backup or a sync can hold anything). */
    fun day(text: String): LocalDate? = if (text.length != 10) null else runCatching { LocalDate.parse(text) }.getOrNull()

    /** "yesterday", "Wed" within the week, else "28 Dec"; null for today's own, or a day still to come. */
    fun since(from: String, today: LocalDate): String? {
        val d = day(from) ?: return null
        return when (ChronoUnit.DAYS.between(d, today)) {
            in Long.MIN_VALUE..0L -> null
            1L -> "yesterday"
            in 2L..6L -> WEEKDAY.format(d)
            else -> (if (d.year == today.year) DATE else DATE_YEAR).format(d)
        }
    }

    /** Two items that say the same thing. */
    private fun key(i: CheckItem) = NoteLinks.key(i.text)

    /**
     * [notes] with what earlier days left unticked moved to the top of [today]'s note, the oldest first; null
     * when there's nothing to move. Today's note is started (from [start]) if there isn't one. What today's list already says
     * isn't put there twice, even if it's ticked. An earlier note left with nothing in it goes; one with ticked
     * items or words stays as that day's record. What doesn't fit on today's list stays where it is.
     */
    fun carry(notes: List<Note>, today: LocalDate, now: Long, start: Note = blank(today, now)): List<Note>? {
        val earlier = notes.mapNotNull { n -> dayOf(n.id)?.takeIf { it < today && n.checklist.any { i -> !i.done } }?.let { it to n } }.sortedBy { it.first }
        if (earlier.isEmpty()) return null
        val mine = notes.firstOrNull { it.id == id(today) } ?: start
        val there = mine.checklist.mapTo(HashSet(), ::key)
        var room = NoteRules.MAX_ITEMS - mine.checklist.size
        val moved = ArrayList<CheckItem>()
        val left = HashMap<String, Note>()
        var outside = mine.outside
        for ((day, n) in earlier) {
            val stays = n.checklist.filter { i ->
                when {
                    i.done -> true
                    key(i) in there -> false
                    room <= 0 -> true
                    else -> {
                        there += key(i); room--
                        moved += i.copy(from = i.from.ifEmpty { day.toString() })
                        // (2.58) Words from outside stay marked as that wherever they go.
                        outside = outside || n.outside
                        false
                    }
                }
            }
            if (stays.size != n.checklist.size) left[n.id] = n.copy(checklist = stays, updatedAt = now)
        }
        if (left.isEmpty()) return null
        val into = if (moved.isEmpty()) null else mine.copy(checklist = moved + mine.checklist, outside = outside, updatedAt = now)
        val kept = notes.mapNotNull { n ->
            when {
                into != null && n.id == into.id -> into
                else -> (left[n.id] ?: n).takeUnless { it.id in left && it.isEmpty }
            }
        }
        return if (into == null || notes.any { it.id == into.id }) kept else listOf(into) + kept
    }

    /**
     * One day's note changed on two devices, put together: everything on either list (ticked if either ticked
     * it), and both devices' words. Both work out the same note. Null when that can't be done without losing
     * something (two quotes, two sources); then the older one is kept as a copy, as for any note.
     */
    fun together(newer: Note, older: Note): Note? {
        if (newer.id != older.id || !isDay(newer)) return null
        if (newer.ink != older.ink || newer.source != older.source && newer.source != null && older.source != null) return null
        if (newer.quote != older.quote && newer.quote.isNotBlank() && older.quote.isNotBlank()) return null
        val theirs = older.checklist.groupBy(::key)
        val mine = newer.checklist.mapTo(HashSet(), ::key)
        val list = newer.checklist.map { i ->
            val same = theirs[key(i)].orEmpty()
            i.copy(done = i.done || same.any { it.done }, from = (same.map { it.from } + i.from).filter { it.isNotEmpty() }.minOrNull().orEmpty())
        } + older.checklist.filter { key(it) !in mine }
        val a = newer.text.trim(); val b = older.text.trim()
        val text = when {
            b in a -> newer.text
            a in b -> older.text
            else -> "$a\n\n$b"
        }
        // Too much for one note: nothing is cut to make it fit.
        if (list.size > NoteRules.MAX_ITEMS || text.length > NoteRules.MAX_TEXT) return null
        val both = newer.copy(
            text = text, checklist = list, quote = newer.quote.ifBlank { older.quote }, source = newer.source ?: older.source,
            pinned = newer.pinned || older.pinned, outside = newer.outside || older.outside, createdAt = minOf(newer.createdAt, older.createdAt)
        )
        // The newer one already has it all: it stands as it is, so the devices settle on it.
        return if (both == newer) newer else both.copy(updatedAt = newer.updatedAt + 1)
    }
}
