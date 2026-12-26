package app.slothlobster.jobs

import app.slothlobster.web.FeedItem
import app.slothlobster.web.Web
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import java.text.Normalizer
import java.util.Calendar

/*
 * The edition (1.8): SlothLlama's morning paper. SlothLlama sends a plan (an "edition" order whose
 * text is the JSON below); the Lobster keeps it and, at each of its times, reads the sections'
 * feeds and the language corners' sources and sends the paper back as an "edition" catch, with a
 * plain Markdown copy for anything that can't show the paper. Everything here is plain data: the
 * plan names feeds, searches and pages to read, never anything to run.
 */

/** When an edition is made: "Morning" at 07:00. */
@Serializable
data class EditionTime(val name: String = "Morning", val h: Int = 7, val m: Int = 0)

/**
 * A section: its name, where its stories come from and how many it shows. A source is a feed or
 * page link, "search: words" (a news search), or "top" (the region's top stories).
 *
 * (1.17) A section can also say what it's about, as SlothLlama worked it out: [search] words for a
 * headline search in each of the Google News editions in [news], and the words every story is
 * judged by ([match], [narrow], [never]; see Sift). A section without them works as before.
 */
@Serializable
data class EditionSection(
    val name: String,
    val sources: List<String> = emptyList(),
    val count: Int = 5,
    /** Words to search headlines for ("Venezuela", "Caracas"). */
    val search: List<String> = emptyList(),
    /** Google News editions to search, "hl|gl|ceid-language" ("es-419|VE|es-419"); none means the US English one. */
    val news: List<String> = emptyList(),
    /** A story's headline must have one of these (or [atLeast] of them); none means no check. */
    val match: List<String> = emptyList(),
    val atLeast: Int = 1,
    /** And, when given, one of these too. */
    val narrow: List<String> = emptyList(),
    /** Left out wherever these appear, headline or summary. */
    val never: List<String> = emptyList(),
    /** Stories with these come first. */
    val lift: List<String> = emptyList(),
    /** Look for the words in the summary too. */
    val inSummary: Boolean = false,
    /** How far back a search looks, in days (1 to 7). */
    val days: Int = 2,
    /** At most this many stories from one outlet (0: any). */
    val perOutlet: Int = 0,
    /** Outlets left out of this section. */
    val neverFrom: List<String> = emptyList(),
    /** "paper", "both" or "later": where SlothLlama puts its stories. The Lobster makes it the same way. */
    val to: String = "paper",
    /** A followed story's section ends at this time (epoch ms; 0: never). */
    val until: Long = 0
)

/** A language corner: the day's biggest stories in [lang] ("zh", "yue", "ja", "fr", "de", "es", "it"). */
@Serializable
data class EditionCorner(
    val lang: String,
    val name: String = "",
    val sources: List<String> = emptyList(),
    val count: Int = 1,
    /** Words to prefer ("economy"); stories with them come first. */
    val topic: String = ""
)

/**
 * (1.25) A feed from one of your source packs, for the section named [s]: read with the section's
 * own sources and judged by its rules. Kept short ("u", "s"): a plan may carry a couple of hundred.
 */
@Serializable
data class PoolFeed(val u: String, val s: String)

/** What SlothLlama asks for. */
@Serializable
data class EditionPlan(
    val format: String = Editions.PLAN_FORMAT,
    val v: Int = 1,
    val on: Boolean = true,
    val times: List<EditionTime> = listOf(EditionTime()),
    val weekends: Boolean = true,
    /** How many top stories: those carried by [topAtLeast] or more outlets. (1.25) Up to eight. */
    val top: Int = 3,
    val sections: List<EditionSection> = emptyList(),
    val corners: List<EditionCorner> = emptyList(),
    /** Stories with these words go first in their section. */
    val lift: List<String> = emptyList(),
    /** Stories with these words are left out. */
    val mute: List<String> = emptyList(),
    /** (1.17) Outlets left out of every section. */
    val muteOutlets: List<String> = emptyList(),
    /** (1.25) How many different outlets a top story needs (2 to 5). */
    val topAtLeast: Int = 2,
    /** (1.25) Outlets whose stories stay headlines: never read clean (your outlet table says so). */
    val headlineOnly: List<String> = emptyList(),
    /** (1.25) Feeds from your source packs, each for one section by name. */
    val pool: List<PoolFeed> = emptyList(),
    /** (1.27) Google News editions (hl|gl|lang) where each top story is also looked for, by its names. */
    val coverage: List<String> = emptyList(),
    /**
     * (1.28) Words that mark a headline as a round-up of several stories (SlothLlama's list and
     * yours). Such a headline is left out everywhere: sections, top stories' articles, corners.
     * Empty: round-ups are kept.
     */
    val roundups: List<String> = emptyList(),
    /**
     * (1.29) Ready by the time: each timed edition is started early by how long the last ones took
     * (EditionClock.leadMs), so the paper is there at its time rather than a few minutes after.
     */
    val early: Boolean = false,
    /** (1.29) Breaking headlines between papers. */
    val breaking: BreakingPlan = BreakingPlan(),
    /** (1.30) The moving ticker: its symbols, looked at between papers (Tiingo, with your key). */
    val ticker: TickerPlan = TickerPlan(),
    /**
     * (1.18) Another of your devices prints the paper: keep the plan, but make no edition at its
     * times (and no daily brief). One asked for ([now], or Make one from the Lobster) is still made.
     */
    val quiet: Boolean = false,
    /** Make an edition as soon as the plan arrives. */
    val now: Boolean = false,
    val sentAt: Long = 0
)

/** A paragraph of a corner story; [en] is the source's own English line for it, when it gives one. */
@Serializable
data class EdPara(
    val t: String,
    val en: String = "",
    /** (1.13.3) From the page around the article (a related link, a date, a caption): SlothLlama folds it away. */
    val aside: Boolean = false
)

@Serializable
data class EdStory(
    val title: String,
    val url: String = "",
    val outlet: String = "",
    val at: Long = 0,
    val summary: String = "",
    val meta: String = "",
    /** How many outlets carried it (top stories). */
    val outlets: Int = 1,
    /** The other outlets' names. */
    val also: List<String> = emptyList(),
    /** The story itself: a language corner's, or (1.11) any story read clean with the paper. */
    val paras: List<EdPara> = emptyList(),
    /** The story's own lead picture, drawn again here as a small JPEG, in base64 (1.11). */
    val pic: String = "",
    /** Why there's no clean text, when there isn't ("a paywall or a page that needs its script"). */
    val pageOnly: String = "",
    /** (1.17) Why it's in its section: "headline: gold · lifted: Fed". */
    val why: String = "",
    /**
     * (1.26) The same story as the other outlets told it, one article each: their own headline,
     * link and time (and for a top story, a few read clean), so each can be read or saved. An
     * article's own [articles] is always empty.
     */
    val articles: List<EdStory> = emptyList(),
    /**
     * (1.27) Stories that may be this one, found in other languages' news by its names: not
     * judged here (their words differ), for SlothLlama to confirm by meaning or leave out.
     */
    val maybe: List<EdStory> = emptyList()
)

/**
 * A section of the paper. (1.17) With what the section looked at, what it wanted, how many
 * stories were the same story told by another outlet, and the titles it left out with why.
 */
@Serializable
data class EdSection(
    val name: String,
    val stories: List<EdStory> = emptyList(),
    val looked: Int = 0,
    val wanted: Int = 0,
    val folded: Int = 0,
    val days: Int = 0,
    val left: List<EdLeft> = emptyList(),
    /**
     * (1.19) Links (or titles) of this section's stories that went up to the top stories instead:
     * a section whose stories also go to Later still sends those there.
     */
    val inTop: List<String> = emptyList()
)

/**
 * (1.17) "Try it": one section made now, without reading the stories or remembering them, so a
 * section can be tuned before the next paper. The answer to an "edition-try" order.
 */
@Serializable
data class TryOut(
    val format: String = Editions.TRY_FORMAT,
    val v: Int = 1,
    /** SlothLlama's own name for the section it asked about, sent back as it came. */
    val ref: String = "",
    val name: String,
    val made: Long,
    val stories: List<EdStory> = emptyList(),
    val left: List<EdLeft> = emptyList(),
    val looked: Int = 0,
    val folded: Int = 0,
    /** Stories that passed but didn't fit the section's number. */
    val spare: Int = 0,
    val notes: List<String> = emptyList()
)

/** What an "edition-try" order asks: one section, with the paper's own mute and lift. */
@Serializable
data class TryOrder(
    val format: String = Editions.TRY_FORMAT,
    val v: Int = 1,
    val ref: String = "",
    val section: EditionSection,
    val lift: List<String> = emptyList(),
    val mute: List<String> = emptyList(),
    val muteOutlets: List<String> = emptyList(),
    /** (1.28) The paper's round-up words, so a try judges as the paper does. */
    val roundups: List<String> = emptyList()
)

/**
 * (1.25) A feed tested now, for SlothLlama's sources page: what it is, how many stories it has and
 * the newest, a few titles and outlets, and whether its first story reads clean ([why] if not).
 * [problem] says what went wrong when it couldn't be read at all.
 */
@Serializable
data class FeedTestResult(
    val format: String = Editions.FEED_TEST_FORMAT,
    val v: Int = 1,
    val url: String,
    val name: String = "",
    /** "feed", or "page" for a page that lists stories. */
    val kind: String = "",
    val items: Int = 0,
    val newest: Long = 0,
    val titles: List<String> = emptyList(),
    val outlets: List<String> = emptyList(),
    val clean: Boolean = false,
    val why: String = "",
    val problem: String = ""
)

@Serializable
data class EdCorner(val lang: String, val name: String, val source: String = "", val stories: List<EdStory> = emptyList())

/** The paper itself: an "edition" catch's file, sloth-express.json. */
@Serializable
data class EditionOut(
    val format: String = Editions.FORMAT,
    val v: Int = 1,
    val id: String,
    /** "Morning", "Evening", or "Edition" for one made by hand. */
    val name: String,
    val made: Long,
    val top: List<EdStory> = emptyList(),
    val sections: List<EdSection> = emptyList(),
    val corners: List<EdCorner> = emptyList(),
    /** (1.29) When gathering it began: [made] less this is how long it took. 0 from an older Lobster. */
    val started: Long = 0,
    /** What went wrong on the way ("Couldn't read rthk.hk"). */
    val notes: List<String> = emptyList()
)

object Editions {

    /** (1.13.2) An edition's title: "Morning edition"; one made on demand is the "Extra edition". Same rule as SlothLlama's. */
    fun label(name: String): String {
        val n = name.trim()
        return when {
            n.isEmpty() || n.equals("edition", ignoreCase = true) -> "Extra edition"
            n.endsWith(" edition", ignoreCase = true) -> n
            else -> "$n edition"
        }
    }
    const val PLAN_FORMAT = "slothexpress-plan"
    const val FORMAT = "slothexpress-edition"
    const val FILE_NAME = "sloth-express.json"
    const val TRY_FORMAT = "slothexpress-try"
    const val TRY_FILE = "sloth-try.json"
    const val FEED_TEST_FORMAT = "slothexpress-feedtest"
    /**
     * (1.17) A plan or a try may be this long: sections that say what they're about take room.
     * (1.25) Pack feeds take more: up to 64,000 characters.
     */
    const val MAX_PLAN_CHARS = 64_000
    /** (1.25) Pack feeds a section reads (besides its own links), and in the whole plan. */
    const val MAX_POOL_PER_SECTION = 16
    const val MAX_POOL = 240
    const val MAX_TOP = 8

    val LANGS = setOf("zh", "yue", "ja", "fr", "de", "es", "it", "en")
    private const val MAX_TIMES = 4
    private const val MAX_SECTIONS = 12
    private const val MAX_CORNERS = 8
    private const val MAX_SOURCES = 6
    private const val MAX_WORDS = 30
    const val MAX_PARAS = 14
    const val MAX_STORY_CHARS = 3_500

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(e: EditionOut): String = json.encodeToString(EditionOut.serializer(), e)
    fun encodePlan(p: EditionPlan): String = json.encodeToString(EditionPlan.serializer(), p)
    fun encodeBreaking(b: BreakingOut): String = json.encodeToString(BreakingOut.serializer(), b)

    /** The plan, checked and kept within bounds. Throws if it isn't a plan. */
    fun parsePlan(text: String): EditionPlan {
        val p = json.decodeFromString(EditionPlan.serializer(), text)
        require(p.format == PLAN_FORMAT) { "Not an edition plan" }
        require(p.v == 1) { "A newer edition plan than this SlothLobster reads (v${p.v}); update it" }
        return p.copy(
            times = p.times.take(MAX_TIMES).map {
                EditionTime(name(it.name, "Edition"), it.h.coerceIn(0, 23), it.m.coerceIn(0, 59))
            }.distinctBy { it.name }.ifEmpty { listOf(EditionTime()) },
            top = p.top.coerceIn(0, MAX_TOP),
            sections = p.sections.take(MAX_SECTIONS).map(::section).filter { it.sources.isNotEmpty() || it.search.isNotEmpty() || p.pool.any { f -> Sift.fold(f.s).trim() == Sift.fold(name(it.name, "News")).trim() } },
            corners = p.corners.take(MAX_CORNERS).filter { it.lang in LANGS }.map {
                EditionCorner(it.lang, name(it.name, it.lang), sources(it.sources), it.count.coerceIn(1, 4), it.topic.trim().take(80))
            }.filter { it.sources.isNotEmpty() },
            lift = words(p.lift),
            mute = words(p.mute),
            muteOutlets = outlets(p.muteOutlets),
            topAtLeast = p.topAtLeast.coerceIn(2, 5),
            headlineOnly = outlets(p.headlineOnly),
            pool = pool(p.pool, p.sections.take(MAX_SECTIONS).map { name(it.name, "News") }),
            coverage = p.coverage.map { it.trim() }.filter { Sift.edition(it) != null }.distinct().take(MAX_COVERAGE_EDITIONS),
            roundups = roundupWords(p.roundups),
            breaking = Breaking.bounded(p.breaking),
            ticker = Quotes.bounded(p.ticker)
        )
    }

    /** (1.28) Round-up words: SlothLlama's built-in list and yours, so more than a section's words. */
    const val MAX_ROUNDUP_WORDS = 240

    fun roundupWords(list: List<String>): List<String> =
        list.map { it.trim().take(60) }.filter { it.isNotBlank() && it != "*" }.distinct().take(MAX_ROUNDUP_WORDS)

    /** (1.27) Other languages' editions searched for each top story, and the candidates kept a story. */
    const val MAX_COVERAGE_EDITIONS = 4
    const val MAX_MAYBE = 12

    /**
     * (1.27) The names in a headline, to look for the story in another language's news: words
     * written with a capital (not the first word, unless it's all capitals), and numbers, as they
     * stand; months and days left out. Up to three; null without one, or for a headline in
     * Chinese, Japanese or Korean.
     */
    fun coverageNames(title: String): String? {
        if (fold(title).count(::isCjk) >= 4) return null
        // (1.38) Plain words, as for coverageQuery.
        val tokens = title.split(Regex("[^\\p{L}\\p{N}'’-]+"))
            .map { it.trim('\'', '’', '-').removeSuffix("'s").removeSuffix("’s") }
            .filter { it.isNotEmpty() && it.length <= MAX_QUERY_WORD }
        val names = tokens.withIndex().filter { (i, t) ->
            val caps = t.length >= 2 && t.all { it.isUpperCase() || it.isDigit() }
            val name = t.first().isUpperCase() && t.length >= 3 && (i > 0 || caps)
            val number = t.length >= 3 && t.all { it.isDigit() }
            (name || number) && t.lowercase() !in CALENDAR
        }.map { it.value }.distinctBy { it.lowercase() }.take(3)
        return if (names.isEmpty()) null else names.joinToString(" ")
    }

    private val CALENDAR = setOf(
        "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"
    )

    /**
     * (1.27) Candidates for [story] from another language's news: from outlets it doesn't have
     * (and not left out), each once, up to [MAX_MAYBE] with those it has already.
     */
    fun maybes(story: EdStory, found: List<Pair<String, FeedItem>>, muteOutlets: Set<String> = emptySet()): EdStory {
        val have = (listOf(story.outlet) + story.also + story.articles.map { it.outlet } + story.maybe.map { it.outlet })
            .map { it.lowercase() }.toHashSet()
        val links = (listOf(story.url) + story.articles.map { it.url } + story.maybe.map { it.url }).toHashSet()
        val added = ArrayList<EdStory>()
        for ((outlet, item) in found) {
            if (story.maybe.size + added.size >= MAX_MAYBE) break
            val o = outlet.trim()
            if (o.isEmpty() || o.lowercase() in have || item.link in links || Sift.fold(o).trim() in muteOutlets) continue
            have += o.lowercase()
            links += item.link
            added += story(o, item)
        }
        return if (added.isEmpty()) story else story.copy(maybe = story.maybe + added)
    }

    /**
     * (1.25) Pack feeds within bounds: https links the Lobster may read, each for a section the plan
     * has (by name), each once a section, at most [MAX_POOL_PER_SECTION] a section and [MAX_POOL] in all.
     */
    fun pool(list: List<PoolFeed>, sectionNames: List<String>): List<PoolFeed> {
        val names = sectionNames.associateBy { Sift.fold(it).trim() }
        val perSection = HashMap<String, Int>()
        val seen = HashSet<String>()
        val out = ArrayList<PoolFeed>()
        for (f in list) {
            if (out.size >= MAX_POOL) break
            val key = Sift.fold(f.s.replace(Regex("[\\p{Cntrl}]"), "")).trim().take(40)
            val section = names[key] ?: continue
            val url = Web.safeUrl(f.u.trim()) ?: continue
            if (!seen.add(key + " " + url)) continue
            val n = perSection[key] ?: 0
            if (n >= MAX_POOL_PER_SECTION) continue
            perSection[key] = n + 1
            out += PoolFeed(url, section)
        }
        return out
    }

    /** (1.25) The pack feeds for [section], by its name. */
    fun poolFor(plan: EditionPlan, section: EditionSection): List<String> {
        val key = Sift.fold(section.name).trim()
        return plan.pool.filter { Sift.fold(it.s).trim() == key }.map { it.u }.take(MAX_POOL_PER_SECTION)
    }

    /** (1.25) Whether [outlet]'s stories stay headlines, as the plan says. */
    fun headlineOnly(plan: EditionPlan, outlet: String): Boolean {
        val k = Sift.fold(outlet).trim()
        return k.isNotEmpty() && plan.headlineOnly.any { Sift.fold(it).trim() == k }
    }

    /** One section within bounds: its words checked as words, its editions as codes, its numbers in range. */
    fun section(s: EditionSection) = EditionSection(
        name = name(s.name, "News"),
        sources = sources(s.sources),
        count = s.count.coerceIn(1, 12),
        search = ruleWords(s.search, MAX_SEARCH),
        news = s.news.map { it.trim() }.filter { Sift.edition(it) != null }.distinct().take(MAX_NEWS),
        match = ruleWords(s.match, MAX_MATCH),
        atLeast = s.atLeast.coerceIn(1, 3),
        narrow = ruleWords(s.narrow, MAX_RULE),
        never = ruleWords(s.never, MAX_RULE),
        lift = ruleWords(s.lift, MAX_RULE),
        inSummary = s.inSummary,
        days = s.days.coerceIn(1, 7),
        perOutlet = s.perOutlet.coerceIn(0, 5),
        neverFrom = outlets(s.neverFrom),
        to = s.to.takeIf { it in setOf("paper", "both", "later") } ?: "paper",
        until = s.until.coerceAtLeast(0)
    )

    /** An "edition-try" order's text: the section checked like a plan's. Throws if it isn't one. */
    fun parseTry(text: String): TryOrder {
        val t = json.decodeFromString(TryOrder.serializer(), text)
        require(t.format == TRY_FORMAT) { "Not a section to try" }
        require(t.v == 1) { "A newer section than this SlothLobster reads (v${t.v}); update it" }
        val s = section(t.section)
        require(s.sources.isNotEmpty() || s.search.isNotEmpty()) { "The section has nowhere to look" }
        return TryOrder(
            ref = t.ref.filter { it.isLetterOrDigit() || it == '-' }.take(40), section = s, lift = words(t.lift), mute = words(t.mute),
            muteOutlets = outlets(t.muteOutlets), roundups = roundupWords(t.roundups)
        )
    }

    fun encodeTry(t: TryOut): String = json.encodeToString(TryOut.serializer(), t)

    fun encodeFeedTest(r: FeedTestResult): String = json.encodeToString(FeedTestResult.serializer(), r)

    /**
     * Words a rule may hold: plain words and phrases, a stem ending in "*" (four letters or more
     * before it), up to 40 characters; nothing else.
     */
    fun ruleWords(list: List<String>, max: Int): List<String> = list.mapNotNull { raw ->
        val w = raw.replace(Regex("[\\p{Cntrl}]"), "").trim().take(40)
        val core = w.trimEnd('*')
        when {
            core.isBlank() || !RULE_WORD.matches(w) -> null
            w.endsWith('*') && core.trim().length < 4 -> null
            else -> w
        }
    }.distinctBy { Sift.fold(it) }.take(max)

    private val RULE_WORD = Regex("^[\\p{L}\\p{N}][\\p{L}\\p{N}\\p{M} '’.&-]*\\*?$")

    private fun outlets(list: List<String>) = list.map { it.replace(Regex("[\\p{Cntrl}]"), "").trim().take(60) }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.take(MAX_OUTLETS)

    private const val MAX_SEARCH = 16
    private const val MAX_NEWS = 3
    private const val MAX_MATCH = 200
    private const val MAX_RULE = 40
    private const val MAX_OUTLETS = 60
    /** Titles left out kept for each section. */
    const val MAX_LEFT = 30

    private fun name(s: String, fallback: String) = s.replace(Regex("[\\p{Cntrl}]"), "").trim().take(40).ifBlank { fallback }

    private fun words(list: List<String>) = list.map { it.trim().take(40) }.filter { it.isNotBlank() }.distinct().take(MAX_WORDS)

    /** Only sources the Lobster can read: https links, "search: …" and "top". */
    fun sources(list: List<String>): List<String> = list.mapNotNull { raw ->
        val s = raw.trim()
        when {
            s.equals("top", ignoreCase = true) -> "top"
            s.startsWith("search:", ignoreCase = true) -> s.substringAfter(':').trim().take(120).takeIf { it.isNotBlank() }?.let { "search: $it" }
            else -> Web.safeUrl(s)
        }
    }.distinct().take(MAX_SOURCES)

    // --- when ---

    /**
     * The edition due now, if any: the latest time already passed today that hasn't been made.
     * Earlier ones missed today are skipped (one paper, not three in a row after a long sleep).
     * (1.14) Only an edition that came out is in [made]: one that failed is tried again (see [EditionClock]).
     */
    fun due(plan: EditionPlan, now: Calendar, made: Collection<String>, leadMs: Long = 0): EditionTime? {
        if (!plan.on || plan.quiet) return null
        val weekday = now.get(Calendar.DAY_OF_WEEK)
        if (!plan.weekends && (weekday == Calendar.SATURDAY || weekday == Calendar.SUNDAY)) return null
        // (1.29) Started early by [leadMs]: 06:48 with twelve minutes' lead counts as 07:00. Never
        // across midnight: a time just after it is simply started at midnight.
        val minutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE) + (leadMs / 60_000L).toInt()
        val latest = plan.times.filter { it.h * 60 + it.m <= minutes }.maxByOrNull { it.h * 60 + it.m } ?: return null
        return latest.takeIf { EditionClock.key(now, it) !in made }
    }

    /** The keys to remember once [time] is made: it and every earlier time today. */
    fun madeKeys(plan: EditionPlan, now: Calendar, time: EditionTime): List<String> =
        plan.times.filter { it.h * 60 + it.m <= time.h * 60 + time.m }.map { EditionClock.key(now, it) }

    // --- choosing stories ---

    private fun fold(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private fun has(item: FeedItem, words: List<String>): Boolean {
        if (words.isEmpty()) return false
        val text = fold(item.title + " " + item.summary)
        return words.any { w ->
            val f = fold(w)
            if (f.any { isCjk(it) }) f in text else Regex("(^|[^\\p{L}\\p{N}])" + Regex.escape(f) + "($|[^\\p{L}\\p{N}])").containsMatchIn(text)
        }
    }

    /** Muted stories out, lifted ones first (each group keeps its order). */
    fun <T> arrange(items: List<T>, lift: List<String>, mute: List<String>, of: (T) -> FeedItem): List<T> {
        val kept = items.filterNot { has(of(it), mute) }
        val (up, rest) = kept.partition { has(of(it), lift) }
        return up + rest
    }

    /** Stories about [topic] first ("economy, trade" or "economy OR trade"). */
    fun <T> preferTopic(items: List<T>, topic: String, of: (T) -> FeedItem): List<T> {
        val words = topic.split(Regex("[,;]|\\s+OR\\s+")).map { it.trim() }.filter { it.isNotBlank() }
        if (words.isEmpty()) return items
        val (on, off) = items.partition { has(of(it), words) }
        return on + off
    }

    /** Several feeds' items taken in turn, so one busy feed doesn't fill a section. */
    fun <T> interleave(lists: List<List<T>>): List<T> {
        val out = ArrayList<T>()
        val longest = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) for (l in lists) if (i < l.size) out += l[i]
        return out
    }

    private val STOP = setOf(
        "the", "and", "for", "with", "from", "that", "this", "into", "over", "after", "about", "amid", "says", "said",
        "will", "has", "have", "are", "was", "were", "its", "his", "her", "their", "new", "more", "than", "how",
        "why", "what", "who", "when", "out", "off", "not", "but", "can", "may", "could", "would", "as", "at", "by",
        "of", "on", "in", "to", "a", "an", "is", "be", "it", "up", "us", "vs"
    )

    private fun isCjk(c: Char) = c in '぀'..'ヿ' || c in '㐀'..'䶿' || c in '一'..'鿿' || c in '豈'..'﫿'

    /** A title's telling words; Chinese and Japanese titles by pairs of characters. */
    fun words(title: String): Set<String> {
        val t = fold(title)
        val cjk = t.filter(::isCjk)
        if (cjk.length >= 4) return cjk.windowed(2).toSet()
        return t.split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && it !in STOP }
            .map { if (it.length > 4 && it.endsWith("s")) it.dropLast(1) else it }
            .toSet()
    }

    /**
     * Two titles tell the same story when most of the shorter one's words are in the other.
     * (1.17) Words [common] to the day's headlines don't count: two stories that only share a
     * name in the news aren't one story.
     */
    fun same(a: Set<String>, b: Set<String>, common: Set<String> = emptySet()): Boolean = Sift.same(a, b, common)

    /**
     * Stories several outlets carry: groups of [items] (outlet, item) telling the same story,
     * biggest first, then newest. Only groups with [atLeast] (two or more) different outlets count.
     */
    fun topStories(items: List<Pair<String, FeedItem>>, max: Int, common: Set<String> = emptySet(), atLeast: Int = 2): List<List<Pair<String, FeedItem>>> {
        if (max <= 0) return emptyList()
        val keyed = items.map { it to words(it.second.title) }
        val groups = ArrayList<MutableList<Pair<Pair<String, FeedItem>, Set<String>>>>()
        for (k in keyed) {
            val home = groups.firstOrNull { g -> g.any { same(it.second, k.second, common) } }
            if (home != null) home += k else groups += mutableListOf(k)
        }
        // (1.39) Counted by independent reports: an agency's dispatch and its pickups are one.
        return groups
            .map { g -> g.map { it.first } }
            .map { g -> g to independent(g) }
            .filter { (_, n) -> n >= atLeast.coerceAtLeast(2) }
            .sortedWith(compareByDescending<Pair<List<Pair<String, FeedItem>>, Int>> { it.second }
                .thenByDescending { (g, _) -> g.map { it.first.lowercase() }.distinct().size }
                .thenByDescending { (g, _) -> g.maxOf { it.second.at } })
            .map { it.first }
            .take(max)
    }

    /** (1.39) How many independent reports [group] (outlet, item) holds: see [Wires]. */
    fun independent(group: List<Pair<String, FeedItem>>): Int =
        Wires.independent(group.map { (o, item) -> Wires.Piece(o, item.title, item.summary) })

    /** A top story: the best-told version (a summary, the newest), and who else carried it. */
    fun topStory(group: List<Pair<String, FeedItem>>): EdStory {
        val lead = group.maxWith(compareBy<Pair<String, FeedItem>> { if (it.second.summary.isNotBlank()) 1 else 0 }.thenBy { it.second.at })
        val outlets = group.map { it.first }.distinctBy { it.lowercase() }
        return story(lead.first, lead.second).copy(
            outlets = outlets.size,
            also = outlets.filterNot { it.equals(lead.first, ignoreCase = true) },
            articles = articlesOf(lead.first, group, MAX_TOP_ARTICLES)
        )
    }

    /** (1.26) An article from each outlet in [group] but [lead]'s, as stories: the first each outlet gave. */
    fun articlesOf(lead: String, group: List<Pair<String, FeedItem>>, max: Int): List<EdStory> =
        group.filterNot { it.first.equals(lead, ignoreCase = true) }
            .distinctBy { it.first.lowercase() }
            .take(max)
            .map { (o, item) -> story(o, item) }

    /** (1.38) The longest word a coverage search takes from a headline. */
    const val MAX_QUERY_WORD = 24

    /** (1.26) A top story's articles, and those of a section's story. */
    const val MAX_TOP_ARTICLES = 24
    const val MAX_SECTION_ARTICLES = 8

    /**
     * (1.26) Words to search the news for, to find who else carried a story: up to four of its
     * headline's words that aren't common today, names (capitalised) first, in the headline's
     * order. Null for a headline in Chinese, Japanese or Korean, or without two such words.
     */
    fun coverageQuery(title: String, common: Set<String> = emptySet()): String? {
        if (fold(title).count(::isCjk) >= 4) return null
        // (1.38) Plain words only: no dots (so no web addresses), and nothing long enough to be a token.
        val tokens = title.split(Regex("[^\\p{L}\\p{N}'’-]+"))
            .map { it.trim('\'', '’', '-').removeSuffix("'s").removeSuffix("’s") }
            .filter { it.length in 3..MAX_QUERY_WORD }
            .distinctBy { it.lowercase() }
        val scored = tokens.mapIndexedNotNull { i, t ->
            val w = words(t)
            if (w.isEmpty() || w.any { it in common }) null else Triple(i, t, (if (t.first().isUpperCase() && i > 0) 10 else 0) + t.length.coerceAtMost(9))
        }
        // Four words: enough to find the story, few enough that every outlet's headline has them.
        val picked = scored.sortedByDescending { it.third }.take(4).sortedBy { it.first }.map { it.second }
        return if (picked.size >= 2) picked.joinToString(" ") else null
    }

    /**
     * (1.26) [story] widened by a search for it: each result that tells the same story, from an
     * outlet it doesn't have yet (and not one left out), becomes another article; the outlet count
     * grows with them.
     */
    fun widen(story: EdStory, found: List<Pair<String, FeedItem>>, common: Set<String> = emptySet(), muteOutlets: Set<String> = emptySet()): EdStory {
        val mine = (listOf(story) + story.articles).map { words(it.title) }
        val have = (listOf(story.outlet) + story.also + story.articles.map { it.outlet }).map { it.lowercase() }.toHashSet()
        val links = (listOf(story.url) + story.articles.map { it.url }).toHashSet()
        val added = ArrayList<EdStory>()
        for ((outlet, item) in found) {
            if (story.articles.size + added.size >= MAX_TOP_ARTICLES) break
            val o = outlet.trim()
            if (o.isEmpty() || o.lowercase() in have || item.link in links || Sift.fold(o).trim() in muteOutlets) continue
            val w = words(item.title)
            if (mine.none { same(it, w, common) }) continue
            have += o.lowercase()
            links += item.link
            added += story(o, item)
        }
        if (added.isEmpty()) return story
        return story.copy(
            articles = story.articles + added,
            also = (story.also + added.map { it.outlet }).distinctBy { it.lowercase() },
            outlets = maxOf(story.outlets, 1 + (story.also + story.articles.map { it.outlet }).distinctBy { it.lowercase() }.size) + added.size
        )
    }

    // --- sifting a section (1.17) ---

    /**
     * (1.19) The stories the top stories are picked from: each section's best (twice what it shows),
     * with every outlet that told them. A "Later only" section gives none: its stories are for Later,
     * not the front page.
     */
    fun topPool(sections: List<EditionSection>, sifted: List<Sifted>): List<Pair<String, FeedItem>> =
        sifted.flatMapIndexed { i, sf ->
            val s = sections[i]
            if (s.to == "later") emptyList()
            // (1.26) Each outlet with its own article, so the top story keeps them all.
            else sf.kept.take(s.count * 2).flatMap { c -> listOf(c.outlet to c.item) + c.others }
        }

    /**
     * A story that made it through a section's rules: its outlet, why it's in, and who else told it
     * ((1.26) with their own articles in [others]).
     */
    data class Candidate(
        val outlet: String,
        val item: FeedItem,
        val why: String = "",
        val also: List<String> = emptyList(),
        val others: List<Pair<String, FeedItem>> = emptyList()
    ) {
        fun story(): EdStory = story(outlet, item).copy(
            why = why.take(80), outlets = 1 + also.size, also = also.take(8),
            articles = articlesOf(outlet, others, MAX_SECTION_ARTICLES)
        )
    }

    /** A section sifted: what stays (in order), what was left out and why, and how many were the same story. */
    data class Sifted(val kept: List<Candidate>, val left: List<EdLeft>, val folded: Int, val looked: Int)

    /**
     * A section's stories, sifted: each judged by the section's rules (and the paper's mute words and
     * outlets), the same story from several outlets told once (by its best version), no more than
     * [perOutlet] from one outlet, and lifted stories first. [items] come interleaved from the
     * section's sources, newest of each first; their order is kept otherwise.
     */
    fun sift(
        items: List<Pair<String, FeedItem>>,
        rules: Rules,
        perOutlet: Int = 0,
        mute: List<Sift.Word> = emptyList(),
        muteOutlets: Set<String> = emptySet(),
        lift: List<Sift.Word> = emptyList(),
        common: Set<String> = emptySet(),
        roundups: List<Sift.Word> = emptyList()
    ): Sifted {
        val left = ArrayList<EdLeft>()
        fun leave(outlet: String, item: FeedItem, why: String) {
            if (left.size < MAX_LEFT) left += EdLeft(item.title.take(200), outlet.take(60), item.link.takeIf { it.startsWith("https://") }.orEmpty().take(2_000), why.take(80))
        }
        val kept = ArrayList<Candidate>()
        for ((outlet, item) in items) {
            val v = Sift.judge(item, outlet, rules, mute, muteOutlets, roundups)
            if (v.kept) kept += Candidate(outlet, item, v.why) else leave(outlet, item, v.why)
        }
        // One story, told once: the version with a summary (then the newest) leads, where the first came.
        val groups = ArrayList<MutableList<Pair<Candidate, Set<String>>>>()
        for (c in kept) {
            val w = words(c.item.title)
            val home = groups.firstOrNull { g -> g.any { same(it.second, w, common) } }
            if (home != null) home += c to w else groups += mutableListOf(c to w)
        }
        val told = groups.map { g ->
            val lead = g.maxWith(compareBy<Pair<Candidate, Set<String>>> { if (it.first.item.summary.isNotBlank()) 1 else 0 }.thenBy { it.first.item.at }).first
            val others = g.map { it.first }.filterNot { it.outlet.equals(lead.outlet, ignoreCase = true) }.distinctBy { it.outlet.lowercase() }
            lead.copy(also = others.map { it.outlet }, others = others.map { it.outlet to it.item })
        }
        val perCount = HashMap<String, Int>()
        val spread = told.filter { c ->
            if (perOutlet <= 0) return@filter true
            val k = c.outlet.lowercase()
            val n = perCount[k] ?: 0
            if (n >= perOutlet) {
                leave(c.outlet, c.item, "more than $perOutlet from ${c.outlet.take(40)}")
                false
            } else {
                perCount[k] = n + 1
                true
            }
        }
        val lifts = (rules.lift + lift)
        val withLift = spread.map { c -> Sift.lifted(c.item, lifts)?.let { w -> c.copy(why = listOf(c.why, "lifted: ${w.label}").filter { it.isNotBlank() }.joinToString(" · ")) to true } ?: (c to false) }
        val ordered = withLift.filter { it.second }.map { it.first } + withLift.filterNot { it.second }.map { it.first }
        return Sifted(ordered, left, kept.size - told.size, items.size)
    }

    fun story(outlet: String, item: FeedItem, paras: List<EdPara> = emptyList()) = EdStory(
        title = item.title.take(240),
        url = item.link,
        outlet = outlet.take(60),
        at = item.at,
        summary = item.summary.take(300),
        meta = item.meta.take(80),
        paras = paras
    )

    // --- pages without a feed ---

    /**
     * The stories a listing page links to, for sites without a feed (Easy Mandarin News): links
     * to the same site whose path looks like an article, grouped by their folder; the biggest
     * group is taken as the site's articles, in page order.
     */
    fun listing(html: String, pageUrl: String, max: Int): List<FeedItem> {
        val doc = Jsoup.parse(html, pageUrl)
        val host = Web.site(pageUrl)
        val page = pageUrl.substringBefore('#').substringBefore('?').trimEnd('/')
        val seen = HashSet<String>()
        val found = ArrayList<Pair<String, FeedItem>>()
        for (a in doc.select("a[href]")) {
            val href = Web.safeUrl(a.absUrl("href")) ?: continue
            val clean = href.substringBefore('#')
            if (Web.site(clean) != host || '?' in clean) continue
            val path = clean.substringAfter("://").substringAfter('/', "").trimEnd('/')
            val parts = path.split('/').filter { it.isNotBlank() }
            if (parts.size < 2 || clean.trimEnd('/') == page) continue
            val last = parts.last()
            // An article's address ends in a long name or id, not a short section word.
            if (last.length < 8) continue
            val text = a.text().trim().replace(Regex("\\s+"), " ")
            if (text.length < 6 || !seen.add(clean)) continue
            found += parts.dropLast(1).joinToString("/") to FeedItem(text.take(240), clean)
        }
        val folder = found.groupingBy { it.first }.eachCount().maxByOrNull { it.value }?.key ?: return emptyList()
        return found.filter { it.first == folder }.map { it.second }.take(max)
    }

    // --- the story itself ---

    private val TONE = Regex("[āáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜ]")
    private const val ZH_PUNCT = "。！？，、；：“”「」『』（）《》…—"

    private fun isZh(c: Char) = c in '㐀'..'䶿' || c in '一'..'鿿' || c in '豈'..'﫿' || c in ZH_PUNCT

    /**
     * A Chinese line without the Pinyin some learner sites print beside each word ("měi guó美国"):
     * words with tone marks go, and so do short lower-case words written right before a character
     * (the neutral tones: "de的"). Names in Latin letters ("AI", "Nvidia") stay.
     */
    fun withoutPinyin(line: String): String {
        val tokens = Regex("[A-Za-zāáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜüÜ']+").findAll(line).toList()
        if (tokens.isEmpty()) return line
        val out = StringBuilder()
        var at = 0
        var dropped = false
        for (m in tokens) {
            val w = m.value
            val next = line.getOrNull(m.range.last + 1)
            val glued = next != null && isZh(next) && next !in ZH_PUNCT
            val drop = TONE.containsMatchIn(w) || (glued && w.length <= 6 && w == w.lowercase())
            out.append(line, at, m.range.first)
            if (drop) dropped = true else out.append(w)
            at = m.range.last + 1
        }
        if (!dropped) return line
        out.append(line, at, line.length)
        // The spaces only parted one Pinyin-and-word from the next: Chinese is written without them.
        return out.toString()
            .replace(Regex("\\s+(?=[\\u3400-\\u9FFF。！？，、；：])"), "")
            .replace(Regex("(?<=[\\u3400-\\u9FFF。！？，、；：])\\s+"), "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    /**
     * A Chinese story as paragraphs, each with the English line the source gives after it (learner
     * sites print a translation under each sentence). Pinyin is taken out; SlothLlama adds its own.
     */
    fun chineseParas(lines: List<String>): List<EdPara> {
        val out = ArrayList<EdPara>()
        var chars = 0
        for (raw in lines) {
            val line = raw.trimStart('#', '-', '>', ' ').trim()
            if (line.isEmpty()) continue
            val zhChars = line.count { it in '㐀'..'鿿' }
            if (zhChars >= 2) {
                val clean = withoutPinyin(line)
                // English sentences between Chinese ones, in a single block: pulled out as the translation.
                val english = ArrayList<String>()
                val chinese = clean.replace(Regex("(?<=[。！？])\\s*([A-Z][^\\u3400-\\u9FFF]{12,}?[.!?])(?=\\s*([\\u3400-\\u9FFF“「]|$))")) { m ->
                    english += m.groupValues[1].trim()
                    ""
                }
                val last = chinese.indexOfLast { isZh(it) }
                val zh = if (last >= 0) chinese.substring(0, last + 1).trim() else chinese.trim()
                val tail = if (last >= 0) chinese.substring(last + 1).trim() else ""
                if (tail.split(' ').size >= 3) english += tail
                if (zh.isBlank()) continue
                out += EdPara(zh.take(600), english.joinToString(" ").take(600))
                chars += zh.length
            } else if (out.isNotEmpty() && out.last().en.isBlank() && line.length >= 12 && zhChars == 0) {
                out[out.lastIndex] = out.last().copy(en = line.take(600))
            }
            if (out.size >= MAX_PARAS || chars >= MAX_STORY_CHARS) break
        }
        return out
    }

    /** A Chinese story's own Chinese title (its first heading), when the listing only gave an English one. */
    fun chineseTitle(lines: List<String>): String? =
        lines.firstOrNull { it.startsWith("# ") }?.removePrefix("# ")?.let(::withoutPinyin)?.trim()
            ?.takeIf { t -> t.count { it in '\u3400'..'\u9FFF' } >= 2 }?.take(160)

    /** Any other language's story: its paragraphs, headings and lists as plain lines. */
    fun paras(lines: List<String>): List<EdPara> {
        val out = ArrayList<EdPara>()
        var chars = 0
        for (raw in lines) {
            val line = raw.trimStart('#', '-', '>', ' ').trim()
            if (line.length < 25) continue
            out += EdPara(line.take(900))
            chars += line.length
            if (out.size >= MAX_PARAS || chars >= MAX_STORY_CHARS) break
        }
        return out
    }

    // --- the plain copy ---

    /** Square brackets in a title would break a Markdown link ("[pdf]"): round ones read the same. */
    fun linkText(s: String) = s.replace('[', '(').replace(']', ')')

    /** The edition as Markdown, for the Lobster's own shelf and any SlothLlama that can't show the paper. */
    fun markdown(e: EditionOut, date: String): String = buildString {
        append("# ").append(e.name).append(" edition\n\n_").append(date).append("_\n\n")
        fun line(s: EdStory) {
            append("- ")
            if (s.url.isNotBlank()) append('[').append(linkText(s.title)).append("](").append(s.url).append(')') else append(linkText(s.title))
            val small = listOf(s.outlet, s.meta).filter { it.isNotBlank() }.joinToString(" · ")
            if (small.isNotBlank()) append(" — ").append(small)
            append('\n')
        }
        if (e.top.isNotEmpty()) {
            append("## Top stories\n\n")
            e.top.forEach(::line)
            append('\n')
        }
        e.sections.filter { it.stories.isNotEmpty() }.forEach { s ->
            append("## ").append(s.name).append("\n\n")
            s.stories.forEach(::line)
            append('\n')
        }
        e.corners.filter { it.stories.isNotEmpty() }.forEach { c ->
            append("## ").append(c.name).append("\n\n")
            c.stories.forEach(::line)
            append('\n')
        }
    }.trim()

    /** Every story in the edition. */
    fun stories(e: EditionOut): List<EdStory> = e.top + e.sections.flatMap { it.stories } + e.corners.flatMap { it.stories }
}
