package app.slothlobster.jobs

import app.slothlobster.web.FeedItem
import kotlinx.serialization.Serializable

/**
 * (1.29) Breaking headlines between papers, as SlothLlama asks for them: whether to look, and
 * how a story counts as breaking. Sent with the plan; kept in bounds when it arrives.
 */
@Serializable
data class BreakingPlan(
    val on: Boolean = false,
    /** How many different outlets must carry it… */
    val outlets: Int = 5,
    /** …within this many minutes. */
    val withinMin: Int = 60,
    /** How often to look (the Lobster's round comes every 15 minutes at best). */
    val everyMin: Int = 30,
    /** "any": anything; "sections": only what one of your sections would keep. */
    val about: String = Breaking.ANY,
    /** A notice on the tablet; else only in the paper. */
    val notify: Boolean = true,
    /** No notice between these minutes of the day (it still reaches the paper). Equal: never quiet. */
    val quietFrom: Int = 23 * 60,
    val quietTo: Int = 7 * 60
)

/** (1.29) A breaking story as sent to SlothLlama: when it was found, and the story with its outlets. */
@Serializable
data class BreakingOut(
    val format: String = Breaking.FORMAT,
    val v: Int = 1,
    val id: String,
    val at: Long,
    /** How many outlets carried it within [withinMin]. */
    val outlets: Int,
    val withinMin: Int,
    val story: EdStory
)

/**
 * The working out of breaking headlines: plain arithmetic and word matching, checked without a
 * phone. A look reads Google News's top stories for the paper's language and its corners'; each
 * fresh story there (not a round-up, muted or from an outlet left out, not sent before) is then
 * searched for by its words in the last [BreakingPlan.withinMin] minutes, and the outlets that
 * told the same story in that time are counted. Enough of them: it's breaking.
 */
object Breaking {
    const val FORMAT = "slothexpress-breaking"
    const val FILE_NAME = "sloth-breaking.json"
    const val ANY = "any"
    const val SECTIONS = "sections"

    /** Stories searched for in one look, per language: a look stays a handful of requests. */
    const val MAX_CANDIDATES = 3
    /** Languages looked at: the paper's and up to two corners'. */
    const val MAX_LANGS = 3
    /** Breaking stories remembered (by their words) so none is sent twice. */
    const val MAX_SENT = 60
    /** Articles kept with a breaking story. */
    const val MAX_ARTICLES = 12

    val WITHIN = listOf(30, 60, 120)
    val EVERY = listOf(15, 30, 60)

    fun bounded(p: BreakingPlan): BreakingPlan = p.copy(
        outlets = p.outlets.coerceIn(3, 10),
        withinMin = WITHIN.minByOrNull { kotlin.math.abs(it - p.withinMin) } ?: 60,
        everyMin = EVERY.minByOrNull { kotlin.math.abs(it - p.everyMin) } ?: 30,
        about = if (p.about == SECTIONS) SECTIONS else ANY,
        quietFrom = p.quietFrom.coerceIn(0, 24 * 60 - 1),
        quietTo = p.quietTo.coerceIn(0, 24 * 60 - 1)
    )

    /** Whether a look is due: switched on, the paper on, and [everyMin] since the last. */
    fun due(plan: EditionPlan?, lastLook: Long, now: Long): Boolean {
        val b = plan?.breaking ?: return false
        return plan.on && b.on && now - lastLook >= b.everyMin * 60_000L - GRACE_MS
    }

    /** A round may come a little early: a look due at :30 still happens in the :29 round. */
    private const val GRACE_MS = 90_000L

    /** Whether [minute] of the day is in the quiet hours (which may run past midnight). */
    fun quiet(b: BreakingPlan, minute: Int): Boolean = when {
        b.quietFrom == b.quietTo -> false
        b.quietFrom < b.quietTo -> minute >= b.quietFrom && minute < b.quietTo
        else -> minute >= b.quietFrom || minute < b.quietTo
    }

    /** The languages to look at: the paper's (English) first, then its corners' (Latin-script ones). */
    fun langs(plan: EditionPlan): List<String> =
        (listOf("en") + plan.corners.map { it.lang }.filter { it in LATIN }).distinct().take(MAX_LANGS)

    /** Corner languages whose headlines can be searched for by their words (not Chinese or Japanese). */
    private val LATIN = setOf("de", "fr", "es", "it")

    /** A breaking story's key: its headline's words, so the same story told again isn't sent twice. */
    fun key(title: String): String = Editions.words(title).sorted().joinToString(" ").take(300)

    /** Whether [title] tells a story already sent ([sent] holds keys). */
    fun sentBefore(title: String, sent: List<String>, common: Set<String> = emptySet()): Boolean {
        val w = Editions.words(title)
        return sent.any { Editions.same(it.split(' ').filter(String::isNotEmpty).toSet(), w, common) }
    }

    /**
     * The fresh stories on a top-stories page worth searching for, newest first: published within
     * [withinMs], with words to search by, and not a round-up, muted, from an outlet left out, in a
     * paper already ([inPaper], by link) or sent as breaking before.
     */
    fun candidates(
        items: List<Pair<String, FeedItem>>, now: Long, withinMs: Long, sent: List<String>, inPaper: Set<String>,
        mute: List<Sift.Word>, muteOutlets: Set<String>, roundups: List<Sift.Word>, common: Set<String> = emptySet(),
        max: Int = MAX_CANDIDATES
    ): List<Pair<String, FeedItem>> = items
        .filter { (outlet, it) ->
            it.at > 0 && it.at >= now - withinMs && it.at <= now + 10 * 60_000L &&
                Editions.coverageQuery(it.title, common) != null &&
                Sift.roundup(it.title, roundups) == null &&
                Sift.fold(outlet).trim() !in muteOutlets &&
                mute.none { w -> w.inText(Sift.fold(it.title + "\n" + it.summary)) } &&
                it.link.trim().lowercase().take(300) !in inPaper &&
                !sentBefore(it.title, sent, common)
        }
        .sortedByDescending { it.second.at }
        .take(max)

    /**
     * [lead] with the articles a search found that tell the same story (as a top story is widened),
     * and how many different outlets told it within [withinMs]: the lead's and each article's, by
     * when it was published (an article that doesn't say when isn't counted).
     */
    fun counted(
        lead: EdStory, found: List<Pair<String, FeedItem>>, now: Long, withinMs: Long,
        common: Set<String> = emptySet(), muteOutlets: Set<String> = emptySet(), roundups: List<Sift.Word> = emptyList()
    ): Pair<EdStory, Int> {
        val fresh = found.filter { (_, it) -> it.at >= now - withinMs && Sift.roundup(it.title, roundups) == null }
        val wide = Editions.widen(lead, fresh, common, muteOutlets)
        val outlets = (listOf(lead) + wide.articles).filter { it.at >= now - withinMs || it === lead }
            .map { it.outlet.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().size
        val kept = wide.copy(articles = wide.articles.take(MAX_ARTICLES), outlets = outlets)
        return kept to outlets
    }

    /** Whether it counts: enough outlets for the plan. */
    fun breaking(b: BreakingPlan, outlets: Int): Boolean = outlets >= b.outlets
}
