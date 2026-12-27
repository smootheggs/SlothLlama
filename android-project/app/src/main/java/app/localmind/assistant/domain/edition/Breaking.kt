package app.localmind.assistant.domain.edition

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * (2.12, Lobster 1.29) Breaking headlines between papers, as you set them: whether the Lobster
 * looks, how a story counts as breaking (this many outlets within this long), how often it looks,
 * whether only what one of your sections would keep, and whether it notifies (not in quiet hours).
 * Sent with the plan; the Lobster keeps it in the same bounds.
 */
@Serializable
data class BreakingPlan(
    val on: Boolean = false,
    val outlets: Int = 5,
    val withinMin: Int = 60,
    val everyMin: Int = 30,
    val about: String = Breaking.ANY,
    val notify: Boolean = true,
    /** Minutes of the day; equal means never quiet. */
    val quietFrom: Int = 23 * 60,
    val quietTo: Int = 7 * 60
)

/** A breaking story as the Lobster sends it (catch kind `breaking`, file sloth-breaking.json). */
@Serializable
data class BreakingOut(
    val format: String = Breaking.FORMAT,
    val v: Int = 1,
    val id: String,
    val at: Long,
    val outlets: Int,
    val withinMin: Int,
    val story: EdStory
)

/** A breaking story kept on the tablet, and whether you've dismissed its banner. */
@Serializable
data class BreakingKept(val out: BreakingOut, val dismissed: Boolean = false)

object Breaking {
    const val FORMAT = "slothexpress-breaking"
    const val ANY = "any"
    const val SECTIONS = "sections"
    /** The reader's reference for a breaking story's text: "breaking|<story key>". */
    const val FILE = "breaking"

    val WITHIN = listOf(30, 60, 120)
    val EVERY = listOf(15, 30, 60)

    /** Kept on the tablet: the newest few, two days at most. */
    const val MAX_KEPT = 20
    const val KEEP_MS = 48L * 60 * 60 * 1000
    /** A banner shows for half a day, until you dismiss it. */
    const val BANNER_MS = 12L * 60 * 60 * 1000
    const val MAX_ARTICLES = 12

    fun bounded(p: BreakingPlan): BreakingPlan = p.copy(
        outlets = p.outlets.coerceIn(3, 10),
        withinMin = WITHIN.minByOrNull { kotlin.math.abs(it - p.withinMin) } ?: 60,
        everyMin = EVERY.minByOrNull { kotlin.math.abs(it - p.everyMin) } ?: 30,
        about = if (p.about == SECTIONS) SECTIONS else ANY,
        quietFrom = p.quietFrom.coerceIn(0, 24 * 60 - 1),
        quietTo = p.quietTo.coerceIn(0, 24 * 60 - 1)
    )

    /** What the Lobster sent, read and kept in bounds; null if it isn't a breaking story. */
    fun parse(text: String): BreakingOut? {
        if (text.length > MAX_FILE_CHARS) return null
        val b = runCatching { Editions.json.decodeFromString(BreakingOut.serializer(), text) }.getOrNull() ?: return null
        if (b.format != FORMAT || b.v != 1 || b.story.title.isBlank()) return null
        fun tidy(s: EdStory) = s.copy(title = s.title.take(240), outlet = s.outlet.take(60), url = s.url.takeIf { it.startsWith("https://") }.orEmpty().take(2_000))
        return b.copy(
            id = b.id.filter { it.isLetterOrDigit() || it == '-' }.take(40).ifBlank { b.at.toString() },
            outlets = b.outlets.coerceIn(1, 99), withinMin = b.withinMin.coerceIn(1, 24 * 60),
            story = tidy(b.story).copy(articles = b.story.articles.take(MAX_ARTICLES).map(::tidy), maybe = emptyList())
        )
    }

    private const val MAX_FILE_CHARS = 2_000_000

    /** The kept list with [b] added (once), newest first, the old ones dropped. */
    fun keep(list: List<BreakingKept>, b: BreakingOut, now: Long): List<BreakingKept> =
        (listOf(BreakingKept(b)) + list.filter { it.out.id != b.id })
            .filter { now - it.out.at < KEEP_MS }
            .sortedByDescending { it.out.at }
            .take(MAX_KEPT)

    /** The banner to show: the newest breaking story not dismissed, from the last half day. */
    fun banner(list: List<BreakingKept>, now: Long): BreakingKept? =
        list.filter { !it.dismissed && now - it.out.at < BANNER_MS }.maxByOrNull { it.out.at }

    /** "Breaking · 9 outlets in the last hour · 09:12" */
    fun kicker(b: BreakingOut, zone: ZoneId): String {
        val within = when {
            b.withinMin % 60 == 0 && b.withinMin > 60 -> "the last ${b.withinMin / 60} hours"
            b.withinMin == 60 -> "the last hour"
            else -> "${b.withinMin} min"
        }
        val time = Instant.ofEpochMilli(b.at).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
        return "Breaking · ${b.outlets} outlets in $within · $time"
    }

    /** The breaking stories as a paper, for the reader to open their clean text by key. */
    fun asPaper(list: List<BreakingKept>): SavedEdition =
        SavedEdition(EditionOut(id = FILE, name = "Breaking", made = list.maxOfOrNull { it.out.at } ?: 0, top = list.map { it.out.story }))
}

/**
 * (2.12) When a paper was ready, how long it took to gather and how far its summaries have got:
 * (2.87) a tap on the dateline shows it. Lobster 1.29 says when gathering began ([EditionOut.started]).
 */
object Timing {

    /** The middle of the last papers' gathering times, in whole minutes; null with none to go by. */
    fun usualMinutes(took: List<Long>): Int? {
        val ok = took.filter { it in 1..(2L * 60 * 60 * 1000) }.takeLast(5).sorted()
        if (ok.isEmpty()) return null
        val middle = if (ok.size % 2 == 1) ok[ok.size / 2] else (ok[ok.size / 2 - 1] + ok[ok.size / 2]) / 2
        return ((middle + 30_000) / 60_000).toInt().coerceAtLeast(1)
    }

    /** How long a paper took to gather, or 0 when its Lobster didn't say. */
    fun took(e: EditionOut): Long = if (e.started in 1 until e.made) e.made - e.started else 0

    /**
     * (2.87) What the dateline opens to, as a name and what to say: when the paper was ready, when
     * gathering began and how long it took, its summaries, and how long it takes to hear. Rows it
     * can't fill are left out; empty when there's nothing to say beyond the masthead.
     */
    fun details(e: EditionOut, usual: Int?, written: Int, total: Int, lastWritten: Long, listenMinutes: Int, zone: ZoneId): List<Pair<String, String>> {
        fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
        return buildList {
            val took = took(e)
            if (took > 0) {
                add("Ready" to clock(e.made))
                add("Gathered" to "from ${clock(e.started)}, ${((took + 30_000) / 60_000).coerceAtLeast(1)} min" + if (usual != null) " (usually $usual)" else "")
            }
            if (total > 0) add("Summaries" to "$written of $total" + if (written > 0 && lastWritten > 0) ", the last at ${clock(lastWritten)}" else "")
            if (listenMinutes > 0) add("To listen" to "about $listenMinutes min")
        }
    }
}
