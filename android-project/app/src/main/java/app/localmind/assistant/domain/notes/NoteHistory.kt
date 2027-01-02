package app.localmind.assistant.domain.notes

import kotlinx.serialization.Serializable
import java.security.MessageDigest

/** (3.0.7) A note as it was at [at]. [why]: what was about to change it, when that wasn't your own writing. */
@Serializable
data class NoteCopy(
    val at: Long, val text: String = "", val quote: String = "", val source: NoteSource? = null, val checklist: List<CheckItem> = emptyList(),
    val outside: Boolean = false, val why: String = ""
) {
    fun sameAs(o: NoteCopy) = text == o.text && quote == o.quote && source == o.source && checklist == o.checklist

    /** As plain text, as the note itself is read. */
    val plain: String get() = NoteRules.plain(Note("", text, at, quote = quote, source = source, checklist = checklist))

    /** [n] with this copy's words; the rest of it (its pin, its date) stays. Words from outside stay marked so. */
    fun into(n: Note): Note = n.copy(text = text, quote = quote, source = source, checklist = checklist, outside = n.outside || outside)
}

/** A deleted note and when it was. */
@Serializable
data class GoneNote(val note: Note, val at: Long)

/** (3.0.7) Which copies of a note are kept, and which go. */
object NoteHistory {
    const val MAX_COPIES = 50
    /** A note's copies together, in characters: a very long note keeps fewer. */
    const val MAX_CHARS = 1_500_000
    const val DAYS = 30
    private const val DAY_MS = 86_400_000L
    /** Left alone this long, a note is as you meant to leave it. */
    const val SETTLED_MS = 5 * 60_000L
    /** Writing without a stop, a copy is kept this often. */
    const val STEADY_MS = 10 * 60_000L
    /** Losing this much at once keeps what was there, however soon. */
    const val MUCH = 120
    /** These newest ones are never thinned out. */
    private const val NEWEST = 10

    fun copyOf(n: Note, why: String = "") = NoteCopy(n.updatedAt, n.text, n.quote, n.source, n.checklist, n.outside, why)

    /** Whether [old] is worth keeping as it's replaced by [new] at [now]. [last]: when the last copy was kept, null without one. */
    fun keeps(old: Note, new: Note, last: Long?, now: Long): Boolean {
        // Strokes have their own undo, and their pages aren't in the note.
        if (old.handwritten || old.isEmpty || copyOf(old).sameAs(copyOf(new))) return false
        return now - old.updatedAt >= SETTLED_MS || now - (last ?: old.createdAt) >= STEADY_MS ||
            old.plain.length - new.plain.length >= MUCH
    }

    /** [copies] (newest first) with [copy], thinned to what's kept. The same words twice running are one copy. */
    fun add(copies: List<NoteCopy>, copy: NoteCopy): List<NoteCopy> {
        if (copies.firstOrNull()?.sameAs(copy) == true) return copies
        return thin((listOf(copy) + copies).sortedByDescending { it.at })
    }

    /** Too many: the one closest in time to the copy before it goes, never one of the newest nor the first. */
    fun thin(copies: List<NoteCopy>): List<NoteCopy> {
        val out = copies.toMutableList()
        fun chars() = out.sumOf { it.text.length + it.quote.length + it.checklist.sumOf { i -> i.text.length } }
        while (out.size > MAX_COPIES || out.size > 1 && chars() > MAX_CHARS) {
            val middle = (NEWEST until out.lastIndex).minByOrNull { out[it].at - out[it + 1].at }
            out.removeAt(middle ?: out.lastIndex)
        }
        return out
    }

    /** Copies from a backup joined with the ones here. */
    fun merge(mine: List<NoteCopy>, theirs: List<NoteCopy>): List<NoteCopy> =
        thin((mine + theirs).distinctBy { it.at to it.text }.sortedByDescending { it.at })

    fun isOver(at: Long, now: Long): Boolean = now - at >= DAYS * DAY_MS
    /** "30 days left" on the day it's deleted. */
    fun daysLeft(at: Long, now: Long): Int = (DAYS - ((now - at).coerceAtLeast(0) / DAY_MS)).toInt().coerceIn(1, DAYS)

    /** A file name for a note's id. An id can come from a backup or another device, so one that isn't plain is never used as a path. */
    fun fileName(id: String): String =
        (if (PLAIN_ID.matches(id)) id else "h" + MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }) + ".json"

    private val PLAIN_ID = Regex("[A-Za-z0-9_-]{1,64}")

    /** What [copy] changed from [before], the copy it followed: "+2 lines", "−1 line", "1 line changed". */
    fun summary(copy: NoteCopy, before: NoteCopy?): String {
        if (before == null) return "the earliest kept"
        val a = before.plain.lines().filter { it.isNotBlank() }; val b = copy.plain.lines().filter { it.isNotBlank() }
        val counts = HashMap<String, Int>()
        a.forEach { counts.merge(it, 1, Int::plus) }
        val added = b.count { l -> (counts[l] ?: 0).let { n -> if (n > 0) { counts[l] = n - 1; false } else true } }
        val gone = counts.values.sum()
        val changed = minOf(added, gone)
        fun lines(n: Int) = "$n ${if (n == 1) "line" else "lines"}"
        return listOfNotNull(
            lines(added - changed).takeIf { added > changed }?.let { "+$it" }, lines(gone - changed).takeIf { gone > changed }?.let { "−$it" },
            lines(changed).takeIf { changed > 0 }?.let { "$it changed" }
        ).joinToString(", ").ifEmpty { "put in another order" }
    }
}

/** (3.0.7) Two texts side by side, in one: what both have, and what only one of them has. */
object TextDiff {
    enum class In { BOTH, FIRST, SECOND }
    data class Piece(val text: String, val of: In)

    /** Cells of the table of common words that are worked out at most; past this, a stretch is shown as replaced whole. */
    private const val MOST = 1_500_000
    private val WORD = Regex("""[\u3040-\u30ff\u3400-\u9fff]|[\p{L}\p{N}_'’]+|\s+|.""", RegexOption.DOT_MATCHES_ALL)

    /** By lines first, then by words within the lines that differ. */
    fun of(first: String, second: String): List<Piece> {
        if (first == second) return if (first.isEmpty()) emptyList() else listOf(Piece(first, In.BOTH))
        val out = ArrayList<Piece>()
        fun put(t: String, of: In) {
            if (t.isEmpty()) return
            val last = out.lastOrNull()
            if (last?.of == of) out[out.lastIndex] = Piece(last.text + t, of) else out += Piece(t, of)
        }
        var a = ""; var b = ""
        fun stretch() {
            if (a.isNotEmpty() && b.isNotEmpty()) {
                steps(WORD.findAll(a).map { it.value }.toList(), WORD.findAll(b).map { it.value }.toList()).forEach { (t, of) -> put(t, of) }
            } else { put(a, In.FIRST); put(b, In.SECOND) }
            a = ""; b = ""
        }
        for ((t, of) in steps(split(first), split(second))) when (of) {
            In.BOTH -> { stretch(); put(t, of) }
            In.FIRST -> a += t
            In.SECOND -> b += t
        }
        stretch()
        return joined(out)
    }

    /** "48,000 pins a day" for "a lot of pins": a space both have between two words that differ is part of the change, not a break in it. */
    private fun joined(pieces: List<Piece>): List<Piece> {
        val out = ArrayList<Piece>()
        val first = StringBuilder(); val second = StringBuilder()
        fun end() {
            if (first.isNotEmpty()) out += Piece(first.toString(), In.FIRST)
            if (second.isNotEmpty()) out += Piece(second.toString(), In.SECOND)
            first.clear(); second.clear()
        }
        pieces.forEachIndexed { i, p ->
            when (p.of) {
                In.FIRST -> first.append(p.text)
                In.SECOND -> second.append(p.text)
                In.BOTH -> if (i > 0 && i < pieces.lastIndex && first.isNotEmpty() && second.isNotEmpty() && p.text.isBlank() && '\n' !in p.text) { first.append(p.text); second.append(p.text) }
                else { end(); out += p }
            }
        }
        end()
        return out
    }

    /** Lines with their ends, so they join up again as they were. */
    private fun split(s: String): List<String> {
        val out = ArrayList<String>(); var from = 0
        while (from < s.length) { val to = s.indexOf('\n', from).let { if (it < 0) s.length else it + 1 }; out += s.substring(from, to); from = to }
        return out
    }

    private fun steps(a: List<String>, b: List<String>): List<Pair<String, In>> {
        var start = 0
        while (start < a.size && start < b.size && a[start] == b[start]) start++
        var end = 0
        while (end < a.size - start && end < b.size - start && a[a.size - 1 - end] == b[b.size - 1 - end]) end++
        val x = a.subList(start, a.size - end); val y = b.subList(start, b.size - end)
        val out = ArrayList<Pair<String, In>>(a.size + b.size)
        a.subList(0, start).forEach { out += it to In.BOTH }
        if (x.isEmpty() || y.isEmpty() || x.size.toLong() * y.size > MOST) {
            x.forEach { out += it to In.FIRST }; y.forEach { out += it to In.SECOND }
        } else {
            val w = y.size + 1
            val t = IntArray((x.size + 1) * w)
            for (i in x.indices.reversed()) for (j in y.indices.reversed()) {
                t[i * w + j] = if (x[i] == y[j]) t[(i + 1) * w + j + 1] + 1 else maxOf(t[(i + 1) * w + j], t[i * w + j + 1])
            }
            var i = 0; var j = 0
            while (i < x.size || j < y.size) when {
                i < x.size && j < y.size && x[i] == y[j] -> { out += x[i] to In.BOTH; i++; j++ }
                j == y.size || i < x.size && t[(i + 1) * w + j] >= t[i * w + j + 1] -> out += x[i++] to In.FIRST
                else -> out += y[j++] to In.SECOND
            }
        }
        a.subList(a.size - end, a.size).forEach { out += it to In.BOTH }
        return out
    }
}
