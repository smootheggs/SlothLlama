package app.localmind.assistant.domain.edition

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * The edition (1.32): the morning paper the SlothLobster makes from a plan SlothLlama sends it.
 * The plan and the paper are the same JSON as the Lobster's jobs/Edition.kt (keep them in step;
 * docs/LOBSTER_MAILBOX.md has the format). The paper is data: shown and read aloud, never run.
 */

@Serializable
data class EditionTime(val name: String = "Morning", val h: Int = 7, val m: Int = 0)

/**
 * A section. A source is a feed or page link, "search: words" (a news search) or "top" (the
 * region's top stories).
 *
 * (1.95) A section says what it's about ([about]: places, regions, words, a story), and that is
 * worked out here into words: [search] for headline searches in the Google News editions in [news],
 * and the words each story is judged by ([match], [narrow], [never]), as the Lobster's Sift does.
 * [added] and [removed] are your own changes to the worked-out words, kept apart so they survive
 * when [about] changes. The Lobster's jobs/Edition.kt reads the same fields (SlothLobster 1.17).
 */
@Serializable
data class EditionSection(
    val name: String,
    val sources: List<String> = emptyList(),
    val count: Int = 5,
    val search: List<String> = emptyList(),
    val news: List<String> = emptyList(),
    val match: List<String> = emptyList(),
    val atLeast: Int = 1,
    val narrow: List<String> = emptyList(),
    val never: List<String> = emptyList(),
    val lift: List<String> = emptyList(),
    val inSummary: Boolean = false,
    val days: Int = 2,
    val perOutlet: Int = 0,
    val neverFrom: List<String> = emptyList(),
    /** "paper", "both" (the paper and Later) or "later" (Later only). */
    val to: String = "paper",
    /** A followed story's section ends then (epoch ms; 0: never). */
    val until: Long = 0,
    // --- kept on the tablet only (not sent) ---
    /** A key that stays when the name changes ("s-" and 8 letters or digits). */
    val id: String = "",
    val about: List<SectionAbout> = emptyList(),
    val added: List<String> = emptyList(),
    val removed: List<String> = emptyList()
)

@Serializable
data class EditionCorner(
    val lang: String,
    val name: String = "",
    val sources: List<String> = emptyList(),
    val count: Int = 1,
    val topic: String = "",
    /** Kept on the tablet only: a corner switched off isn't sent. */
    val on: Boolean = true
)

/** What the Lobster is asked for. */
@Serializable
data class EditionPlan(
    val format: String = Editions.PLAN_FORMAT,
    val v: Int = 1,
    val on: Boolean = true,
    val times: List<EditionTime> = listOf(EditionTime()),
    val weekends: Boolean = true,
    val top: Int = 3,
    val sections: List<EditionSection> = emptyList(),
    val corners: List<EditionCorner> = emptyList(),
    val lift: List<String> = emptyList(),
    val mute: List<String> = emptyList(),
    /** (1.95) Outlets left out of every section. */
    val muteOutlets: List<String> = emptyList(),
    /**
     * (2.6, Lobster 1.25) How many different outlets a top story needs (2 to 5). [top] keeps the
     * Lobster's default of 3 here, so a plan that leaves it out means the same to both.
     */
    val topAtLeast: Int = 2,
    /** (2.6) Sent only, worked out from your outlet table: outlets whose stories stay headlines. */
    val headlineOnly: List<String> = emptyList(),
    /** (2.6) Sent only, worked out from your source packs: feeds for each section, by name. */
    val pool: List<PoolFeed> = emptyList(),
    /**
     * (2.8, Lobster 1.27) Google News editions (Sections.EDITIONS specs) where each top story is
     * also looked for by its names, in other languages: candidates for the meaning model.
     */
    val coverage: List<String> = emptyList(),
    /**
     * (2.11, Lobster 1.28) Sent only, worked out from your round-up settings: the words that mark a
     * headline as a round-up of several stories, left out everywhere; empty when they're kept.
     */
    val roundups: List<String> = emptyList(),
    /**
     * (2.12, Lobster 1.29) Ready by the time: each timed paper is started early by how long the
     * last ones took, so it's there at its time.
     */
    val early: Boolean = false,
    /** (2.12, Lobster 1.29) Breaking headlines between papers. */
    val breaking: BreakingPlan = BreakingPlan(),
    /** (2.13, Lobster 1.30) The moving ticker's symbols, looked at between papers. */
    val ticker: TickerPlan = TickerPlan(),
    /**
     * (1.96, Lobster 1.18) Keep the plan but make no timed editions (and no daily brief): another
     * device prints the paper. An edition asked for with [now] is still made.
     */
    val quiet: Boolean = false,
    val now: Boolean = false,
    val sentAt: Long = 0
)

@Serializable
data class EdPara(
    val t: String,
    val en: String = "",
    /** A line the page put around the article (a link to another story, a date, a caption): kept, folded in the reader. */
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
    val outlets: Int = 1,
    val also: List<String> = emptyList(),
    /** A language corner's story, or (Lobster 1.11) any story read clean with the paper. */
    val paras: List<EdPara> = emptyList(),
    /** The story's lead picture as the Lobster sent it (base64 JPEG); moved to a file when kept. */
    val pic: String = "",
    /** Why there's no clean text ("Google News links open only in a browser"), when there isn't. */
    val pageOnly: String = "",
    /** (1.95, Lobster 1.17) Why it's in its section: "headline: gold · lifted: Fed". */
    val why: String = "",
    /**
     * (2.7, Lobster 1.26) The same story as the other outlets told it, one article each, so each
     * can be read here (when it came clean), saved for later or opened. An article has none of its own.
     */
    val articles: List<EdStory> = emptyList(),
    /**
     * (2.8, Lobster 1.27) Stories the Lobster found in other languages' news by this one's names:
     * not shown until the meaning model confirms one (Grouping).
     */
    val maybe: List<EdStory> = emptyList(),
    /** (2.8) Set on the tablet only: why an article was joined by meaning ("meaning 0.86 · Lagarde"). */
    val joined: String = ""
)

/** (1.95) A story a section left out, and why: kept with the paper, titles only. */
@Serializable
data class EdLeft(val title: String, val outlet: String = "", val url: String = "", val why: String = "")

/**
 * A section of the paper. (1.95, Lobster 1.17) With what it looked at, what it wanted, how many were
 * the same story from another outlet, how far back its searches looked, and the titles it left out.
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
    /** (1.97, Lobster 1.19) Links (or titles) of its stories that went up to the top stories. */
    val inTop: List<String> = emptyList()
)

/** (1.95) "Try it": one section the Lobster made just now (an "edition-try" catch's file). */
@Serializable
data class TryOut(
    val format: String = Editions.TRY_FORMAT,
    val v: Int = 1,
    val ref: String = "",
    val name: String,
    val made: Long,
    val stories: List<EdStory> = emptyList(),
    val left: List<EdLeft> = emptyList(),
    val looked: Int = 0,
    val folded: Int = 0,
    val spare: Int = 0,
    val notes: List<String> = emptyList()
)

/** (1.95) What a "Try it" order asks the Lobster: one section, with the paper's own mute and lift. */
@Serializable
data class TryOrder(
    val format: String = Editions.TRY_FORMAT,
    val v: Int = 1,
    val ref: String = "",
    val section: EditionSection,
    val lift: List<String> = emptyList(),
    val mute: List<String> = emptyList(),
    val muteOutlets: List<String> = emptyList(),
    /** (2.11, Lobster 1.28) The round-up words in effect, so a try judges as the paper does. */
    val roundups: List<String> = emptyList()
)

@Serializable
data class EdCorner(val lang: String, val name: String, val source: String = "", val stories: List<EdStory> = emptyList())

/** The paper as the Lobster sends it (sloth-express.json). */
@Serializable
data class EditionOut(
    val format: String = Editions.FORMAT,
    val v: Int = 1,
    val id: String,
    val name: String,
    val made: Long,
    val top: List<EdStory> = emptyList(),
    val sections: List<EdSection> = emptyList(),
    val corners: List<EdCorner> = emptyList(),
    val notes: List<String> = emptyList(),
    /** (2.12, Lobster 1.29) When gathering it began; 0 from an older Lobster. */
    val started: Long = 0
)

/** A desk persona's notes on an edition: written by the model in a chat, kept here when you choose. */
@Serializable
data class DeskNote(val personaId: String, val text: String, val at: Long)

/** An edition as kept on the tablet: the paper, what you've read, and the desk's notes. */
@Serializable
data class SavedEdition(
    val edition: EditionOut,
    /** Links (or titles) of stories opened or ticked as read. */
    val read: List<String> = emptyList(),
    val desk: List<DeskNote> = emptyList(),
    val received: Long = 0,
    /** Each story's lead picture, by story key: a file kept beside the paper (editions/pics). */
    val pics: Map<String, String> = emptyMap(),
    /** (1.96) When each story in [read] was read, by its key, so the newest choice wins across devices. */
    val readAt: Map<String, Long> = emptyMap(),
    /** (1.96) The device that printed it, when it came from another device ("" for this device's Lobster). */
    val from: String = "",
    /** (2.8) The same stories across languages, joined by meaning on this tablet: laid over the paper when shown. */
    val joins: Joins? = null,
    /** (2.9) Summaries written and checked on this tablet, a story each, by its key. */
    val briefs: List<Brief> = emptyList()
) {
    /** (2.9) A story's summary, if it has one. */
    fun brief(key: String): Brief? = briefs.firstOrNull { it.key == key }
    /** The paper as it's shown: with its joins (2.8), so a joined story counts once. */
    val shown: EditionOut get() = Grouping.apply(edition, joins)
    val stories: List<EdStory> get() = Editions.stories(shown)
    val readCount: Int get() = stories.count { Editions.storyKey(it) in read }
}

/** The edition's settings: the plan, plus what stays on the tablet (who sits on the desk). */
@Serializable
data class EditionSetup(
    val plan: EditionPlan = Editions.defaultPlan(),
    /** "quick", "standard" or "long": the section sizes last picked. */
    val length: String = "standard",
    /** Personas whose desk notes the edition offers (the Trader to start with). */
    val desk: List<String> = listOf(Editions.TRADER_ID),
    /** When the plan was last put in the mailbox, and when the Lobster said it had it. */
    val sentAt: Long = 0,
    val acceptedAt: Long = 0,
    val changedAt: Long = 0,
    /**
     * Outlets (as the paper names them, lower case) whose stories a tap opens on their page (1.45).
     * Every other story with clean text opens clean; one without opens its page.
     */
    val tapPage: List<String> = emptyList(),
    /** (1.95) Sections kept as starting points for new ones: yours to add to, edit or delete. */
    val starters: List<EditionSection> = Sections.defaultStarters(),
    /** (1.95) Which shape the settings are in; older ones are brought up to date when read. */
    val shape: Int = 0,
    /**
     * (1.96) The device whose Lobster prints the paper for all your devices (its devices-in-step id);
     * "" when each device's Lobster prints its own.
     */
    val press: String = "",
    /** (2.6) Your outlet table: what you've said about outlets, over the built-in notes (Outlets). */
    val outlets: List<OutletNote> = emptyList(),
    /** (2.6) Source packs: feeds for your sections, yours or imported (Packs). */
    val packs: List<SourcePack> = emptyList(),
    /** (2.6) How long papers, and the clean copies in them, are kept (days). Later keeps what you save. */
    val keepDays: Int = Editions.KEEP_DAYS,
    /** (2.6) SlothDesk's series on the markets strip, in order. */
    val strip: List<String> = Editions.DEFAULT_STRIP,
    /** (2.8) How close stories must be to be joined by meaning: Grouping.STRICT, USUAL or LOOSE. */
    val group: String = Grouping.USUAL,
    /** (2.9) Which stories get a summary written on the tablet: Briefs.OFF, TOP or ALL. */
    val summaries: String = Briefs.TOP,
    /** (2.9) How many outlets make a story "corroborated" (with every line on two or more). */
    val corroboratedAt: Int = 3,
    /** (2.11) Round-ups of several stories: Roundups.OUT (left out) or KEEP (kept, marked). */
    val roundups: String = Roundups.OUT,
    /** (2.11) Your own round-up words, and the built-in ones you switched off. */
    val roundupAdded: List<String> = emptyList(),
    val roundupOff: List<String> = emptyList(),
    /** (2.13) Your names for a ticker symbol in the news, by symbol (else Ticker.BUILT_IN's). */
    val tickerNames: Map<String, List<String>> = emptyMap(),
    /** (2.13) Ticker chips on the stories that name your symbols, and a part of their own. */
    val tickerChips: Boolean = true,
    val tickerPart: Boolean = true,
    /** (2.14) The spectrum: how the outlets that carried a story lean, by your table or a ratings list. */
    val spectrum: SpectrumSetup = SpectrumSetup()
) {
    /** Changed since the Lobster last took it. */
    val unsent: Boolean get() = changedAt > sentAt
}

/** A language a corner can be in, its tutor, and the help the edition gives with it. */
enum class CornerLanguage(val code: String, val label: String, val badge: String, val partnerId: String, val locale: String) {
    MANDARIN("zh", "Mandarin", "普", "persona-mandarin-partner", "zh-CN"),
    CANTONESE("yue", "Cantonese", "粵", "persona-cantonese-partner", "zh-HK"),
    JAPANESE("ja", "Japanese", "日", "persona-japanese-partner", "ja-JP"),
    FRENCH("fr", "French", "Fr", "persona-french-partner", "fr-FR"),
    GERMAN("de", "German", "De", "persona-german-partner", "de-DE"),
    SPANISH("es", "Spanish", "Es", "persona-spanish-partner", "es-ES"),
    ITALIAN("it", "Italian", "It", "persona-italian-partner", "it-IT");

    val isChinese: Boolean get() = this == MANDARIN || this == CANTONESE

    /** What the corner adds to the story, said plainly in Settings. */
    val help: String
        get() = when (this) {
            MANDARIN -> "Pinyin, tap a word, key words by HSK level"
            CANTONESE -> "Jyutping, tap a word, key words"
            FRENCH -> "Key words with their gender"
            else -> "The story, and its tutor to talk it over with"
        }

    companion object {
        fun of(code: String): CornerLanguage? = entries.firstOrNull { it.code == code }
    }
}

/** One price on the markets strip, worked out from SlothDesk's prices. */
data class MarketTile(val name: String, val value: String, val change: String, val up: Boolean?, val asOf: String, val label: String)

/** A word worth learning in a corner story: computed from the dictionary and word lists, not written by a model. */
data class KeyWord(
    val word: String,
    val reading: String,
    val meaning: String,
    /** "HSK 4", "f.", "not in HSK"… */
    val note: String,
    val known: Boolean = false
)

object Editions {

    /**
     * An edition's name as people read it (1.50.3): "Morning edition"; a paper made on demand
     * (the Lobster names it "Edition") is the "Extra edition"; a name that already ends in
     * "edition" isn't given the word twice.
     */
    fun label(name: String): String {
        val n = name.trim()
        return when {
            n.isEmpty() || n.equals("edition", ignoreCase = true) -> "Extra edition"
            n.endsWith(" edition", ignoreCase = true) -> n
            else -> "$n edition"
        }
    }
    /** (1.54.2) Minutes after an edition's time before the Express says it's late. */
    const val LATE_AFTER_MIN = 30L

    /**
     * Today's edition that's late (1.54.2): the latest of today's times passed [LATE_AFTER_MIN]
     * minutes ago with no paper made since it ([newestMade], 0 for none). Null when the plan is off
     * or not sent yet, on a weekend for a weekdays plan, or when a paper (an extra one too) came.
     */
    fun late(setup: EditionSetup, now: ZonedDateTime, newestMade: Long): EditionTime? {
        val plan = setup.plan
        if (setup.sentAt == 0L || !plan.on) return null
        if (!plan.weekends && (now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY)) return null
        val (time, at) = plan.times
            .map { it to now.toLocalDate().atTime(it.h.coerceIn(0, 23), it.m.coerceIn(0, 59)).atZone(now.zone) }
            .filter { (_, at) -> !at.plusMinutes(LATE_AFTER_MIN).isAfter(now) }
            .maxByOrNull { it.second } ?: return null
        return time.takeIf { newestMade < at.toInstant().toEpochMilli() }
    }

    /** The Lobster's word on a late edition: one plain line of a sane length, or null. */
    fun lobsterNote(raw: String?): String? =
        raw?.replace(Regex("[\\p{Cntrl}\\s]+"), " ")?.trim()?.take(200)?.takeIf { it.isNotEmpty() }

    const val PLAN_FORMAT = "slothexpress-plan"
    const val FORMAT = "slothexpress-edition"
    const val FILE_NAME = "sloth-express.json"
    const val TRY_FORMAT = "slothexpress-try"
    const val TRY_FILE = "sloth-try.json"
    const val TRADER_ID = "persona-trader"
    /**
     * (1.95) A plan may be this long for SlothLobster 1.17 and later, which takes the edition's
     * settings whole up to 16,000 characters; an older Lobster cuts every order at 4,000.
     */
    const val MAX_PLAN_CHARS = 15_900
    const val OLD_LOBSTER_PLAN_CHARS = 3_900
    /** (2.6) SlothLobster 1.25 takes a plan up to 64,000 characters: room for your pack feeds. */
    const val BIG_PLAN_CHARS = 63_900

    /** (2.6) Top stories: up to eight (SlothLobster 1.24 and older make six at most). */
    const val MAX_TOP = 8
    const val DEFAULT_TOP = 7

    /** (2.6) How long papers are kept: the choices, and the default. */
    val KEEP_CHOICES = listOf(7, 14, 30, 90)
    const val KEEP_DAYS = 30

    /**
     * (1.95) Whether the Lobster's version (as its status says, "1.17.0") is at least [major].[minor].
     * Unknown (no status yet) counts as yes: an order it doesn't know comes back with a note.
     */
    fun lobsterAtLeast(version: String?, major: Int, minor: Int): Boolean {
        val parts = version?.trim()?.split('.')?.mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() } ?: return true
        if (parts.size < 2) return true
        return parts[0] > major || (parts[0] == major && parts[1] >= minor)
    }

    internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun parse(text: String): EditionOut {
        val e = json.decodeFromString(EditionOut.serializer(), text)
        require(e.format == FORMAT) { "Not an edition" }
        require(e.v == 1) { "A newer edition than this SlothLlama reads (v${e.v})" }
        return tidy(e)
    }

    /** Within bounds, so a damaged or odd file can't swamp the page. */
    private fun tidy(e: EditionOut): EditionOut {
        fun s(x: EdStory) = x.copy(
            title = x.title.take(240), summary = x.summary.take(400), outlet = x.outlet.take(60), meta = x.meta.take(80),
            also = x.also.take(8).map { it.take(60) },
            paras = x.paras.take(20).map { EdPara(it.t.take(1_200), it.en.take(1_200), it.aside) },
            url = x.url.takeIf { it.startsWith("https://") }.orEmpty().take(2_000),
            pic = "", pageOnly = "", why = plain(x.why, 80), articles = emptyList(), maybe = emptyList(), joined = ""
        )
        // A news story read clean: a whole article's worth, its picture, or why it's page only.
        fun clean(x: EdStory) = s(x).copy(
            paras = cleanParas(x.paras),
            pic = x.pic.take(MAX_PIC_CHARS).takeIf { it.length < MAX_PIC_CHARS }.orEmpty(),
            pageOnly = x.pageOnly.replace(Regex("[\\p{Cntrl}]"), " ").take(200)
        )
        // (2.7) With its other outlets' articles: each like a story, without a picture or articles of its own.
        fun newsStory(x: EdStory) = clean(x).copy(
            articles = x.articles.take(MAX_ARTICLES).map { a -> clean(a).copy(pic = "", articles = emptyList()) }
                .filter { it.title.isNotBlank() },
            // (2.8) Candidates from abroad: headlines and links only, until confirmed by meaning.
            maybe = x.maybe.take(MAX_MAYBE).map { a -> s(a).copy(paras = emptyList()) }.filter { it.title.isNotBlank() }
        )
        return e.copy(
            name = e.name.take(40),
            top = e.top.take(8).map(::newsStory),
            sections = e.sections.take(12).map { sec ->
                EdSection(
                    sec.name.take(40), sec.stories.take(15).map(::newsStory),
                    looked = sec.looked.coerceIn(0, 10_000), wanted = sec.wanted.coerceIn(0, 12), folded = sec.folded.coerceIn(0, 10_000),
                    days = sec.days.coerceIn(0, 7), left = sec.left.take(30).map(::left),
                    inTop = sec.inTop.take(8).map { it.replace(Regex("[\\p{Cntrl}]+"), "").trim().take(300) }.filter { it.isNotEmpty() }
                )
            },
            corners = e.corners.take(10).map { c -> EdCorner(c.lang.take(4), c.name.take(40), c.source.take(60), c.stories.take(5).map(::s)) },
            notes = e.notes.take(20).map { it.take(200) }
        )
    }

    /** One plain line of at most [max] characters: no control characters. */
    private fun plain(t: String, max: Int) = t.replace(Regex("[\\p{Cntrl}]+"), " ").trim().take(max)

    private fun left(l: EdLeft) = EdLeft(
        plain(l.title, 200), plain(l.outlet, 60),
        l.url.takeIf { it.startsWith("https://") }.orEmpty().take(2_000), plain(l.why, 80)
    )

    /** A "Try it" answer, within bounds. Throws if it isn't one. */
    fun parseTry(text: String): TryOut {
        val t = json.decodeFromString(TryOut.serializer(), text)
        require(t.format == TRY_FORMAT) { "Not a section tried" }
        require(t.v == 1) { "A newer answer than this SlothLlama reads (v${t.v})" }
        return t.copy(
            ref = t.ref.filter { it.isLetterOrDigit() || it == '-' }.take(40),
            name = plain(t.name, 40),
            stories = t.stories.take(12).map { x ->
                x.copy(
                    title = plain(x.title, 240), summary = plain(x.summary, 400), outlet = plain(x.outlet, 60), meta = plain(x.meta, 80),
                    also = x.also.take(8).map { plain(it, 60) }, paras = emptyList(), pic = "", pageOnly = "", why = plain(x.why, 80),
                    url = x.url.takeIf { it.startsWith("https://") }.orEmpty().take(2_000)
                )
            },
            left = t.left.take(30).map(::left),
            looked = t.looked.coerceIn(0, 10_000), folded = t.folded.coerceIn(0, 10_000), spare = t.spare.coerceIn(0, 10_000),
            notes = t.notes.take(10).map { plain(it, 200) }
        )
    }

    /** (1.96) A paper as the Lobster sends it, for the press's file. */
    fun encodeEdition(e: EditionOut): String = json.encodeToString(EditionOut.serializer(), e)

    fun encodeSaved(s: SavedEdition): String = json.encodeToString(SavedEdition.serializer(), s)
    fun parseSaved(text: String): SavedEdition = json.decodeFromString(SavedEdition.serializer(), text)
    fun encodeSetup(s: EditionSetup): String = json.encodeToString(EditionSetup.serializer(), s)
    fun parseSetup(text: String): EditionSetup = json.decodeFromString(EditionSetup.serializer(), text)

    /**
     * (2.6) Settings from outside this device (another device in step, or a settings file) within the
     * bounds this device keeps its own to, so nothing that arrives can swamp the page or the plan.
     * The Lobster checks the plan again when it takes it.
     */
    fun bounded(s: EditionSetup): EditionSetup = Roundups.clean(s).copy(
        plan = s.plan.copy(
            sections = s.plan.sections.take(12), corners = s.plan.corners.take(10), times = s.plan.times.take(4),
            top = s.plan.top.coerceIn(0, MAX_TOP), topAtLeast = s.plan.topAtLeast.coerceIn(2, 5),
            lift = s.plan.lift.take(30), mute = s.plan.mute.take(30), muteOutlets = s.plan.muteOutlets.take(60),
            headlineOnly = emptyList(), pool = emptyList(), roundups = emptyList(), breaking = Breaking.bounded(s.plan.breaking), ticker = Ticker.bounded(s.plan.ticker),
            coverage = s.plan.coverage.filter { Sections.edition(it) != null }.distinct().take(MAX_COVERAGE_EDITIONS)
        ),
        group = s.group.takeIf { it in Grouping.LEVELS } ?: Grouping.USUAL,
        summaries = s.summaries.takeIf { it in Briefs.SCOPES } ?: Briefs.TOP,
        corroboratedAt = s.corroboratedAt.coerceIn(2, 8),
        spectrum = s.spectrum.copy(
            share = Spectrum.SHARES.minByOrNull { kotlin.math.abs(it - s.spectrum.share) } ?: 75,
            minRated = s.spectrum.minRated.coerceIn(3, 8),
            file = s.spectrum.file?.let(Spectrum::bounded)
        ),
        tickerNames = s.tickerNames.entries.filter { Ticker.valid(it.key) }.take(Ticker.MAX_SYMBOLS * 2)
            .associate { (k, v) -> k to v.map { it.trim().take(40) }.filter { it.isNotEmpty() }.distinct().take(Ticker.MAX_NAMES) },
        starters = s.starters.take(20),
        desk = s.desk.take(10),
        tapPage = s.tapPage.take(100),
        outlets = s.outlets.take(Outlets.MAX_TABLE).mapNotNull(Outlets::clean),
        packs = s.packs.take(Packs.MAX_PACKS).map(Packs::clean),
        keepDays = s.keepDays.takeIf { it in KEEP_CHOICES } ?: KEEP_DAYS,
        strip = s.strip.map { it.trim().take(20) }.filter { STRIP_NAME.matches(it) }.distinct().take(MAX_STRIP)
    )

    private val STRIP_NAME = Regex("^[A-Za-z0-9._^-]{1,20}$")

    /** (2.6) The Express's settings as a file of their own, to keep or move to another tablet. */
    const val SETTINGS_FORMAT = "slothexpress-settings"

    fun settingsFile(s: EditionSetup): String =
        withFormat(SETTINGS_FORMAT, kotlinx.serialization.json.JsonObject(mapOf("setup" to json.encodeToJsonElement(EditionSetup.serializer(), s))))

    /** A settings file, read and kept within bounds; what was sent and when is left behind. Throws if it isn't one. */
    fun parseSettingsFile(text: String): EditionSetup {
        require(text.length <= Packs.MAX_FILE_CHARS) { "That file is too big to be the Express's settings" }
        val o = json.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject ?: error("Not the Express's settings")
        require((o["format"] as? kotlinx.serialization.json.JsonPrimitive)?.content == SETTINGS_FORMAT) { "Not the Express's settings" }
        val setup = json.decodeFromJsonElement(EditionSetup.serializer(), o["setup"] ?: error("Not the Express's settings"))
        return bounded(setup).copy(sentAt = 0, acceptedAt = 0)
    }

    /** The plan as sent: only what differs from the defaults, so sections that say a lot still fit. */
    private val wire = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    /**
     * The order text: the plan as JSON, without the corners switched off, a followed story's section
     * that has ended, or what only the tablet needs (what a section is about, your own changes to its
     * words, its key). Null when it's longer than [max] characters.
     */
    fun planOrder(
        setup: EditionSetup, now: Boolean, at: Long, max: Int = MAX_PLAN_CHARS, quiet: Boolean = false, packs: Boolean = false,
        roundups: Boolean = false
    ): String? {
        val live = setup.plan.sections.filter { it.until == 0L || it.until > at }
        val plan = setup.plan.copy(
            quiet = quiet,
            sections = live.map(::wireSection),
            corners = setup.plan.corners.filter { it.on }.map { it.copy(on = true) },
            // (2.6) Worked out as it's sent: your outlet table's headline-only outlets, and (for a
            // Lobster that reads them) your packs' feeds for the sections being sent.
            headlineOnly = Outlets.headlineOnly(setup),
            pool = if (packs) Packs.pool(setup.copy(plan = setup.plan.copy(sections = live))).feeds else emptyList(),
            // (2.11) For a Lobster that reads them (1.28): the round-up words, when they're left out.
            roundups = if (roundups) Roundups.inEffect(setup) else emptyList(),
            now = now,
            sentAt = at
        )
        val full = withFormat(PLAN_FORMAT, wire.encodeToJsonElement(EditionPlan.serializer(), plan))
        return full.takeIf { it.length <= max }
    }

    /** A section as the Lobster reads it. */
    fun wireSection(s: EditionSection) = s.copy(id = "", about = emptyList(), added = emptyList(), removed = emptyList())

    /** A "Try it" order's text for one section, with the paper's mute and lift; null when it's too long. */
    fun tryOrder(setup: EditionSetup, section: EditionSection, ref: String, roundups: Boolean = false): String? {
        val t = TryOrder(
            ref = ref, section = wireSection(section).copy(until = 0), lift = setup.plan.lift, mute = setup.plan.mute, muteOutlets = setup.plan.muteOutlets,
            roundups = if (roundups) Roundups.inEffect(setup) else emptyList()
        )
        val full = withFormat(TRY_FORMAT, wire.encodeToJsonElement(TryOrder.serializer(), t))
        return full.takeIf { it.length <= MAX_PLAN_CHARS }
    }

    /** The JSON with its format and version always written first: a reader takes them as given, never as defaults. */
    internal fun withFormat(format: String, e: kotlinx.serialization.json.JsonElement): String {
        val fields = (e as? kotlinx.serialization.json.JsonObject).orEmpty()
        return kotlinx.serialization.json.JsonObject(
            linkedMapOf<String, kotlinx.serialization.json.JsonElement>(
                "format" to kotlinx.serialization.json.JsonPrimitive(format),
                "v" to kotlinx.serialization.json.JsonPrimitive(1)
            ) + fields.filterKeys { it != "format" && it != "v" }
        ).toString()
    }

    fun stories(e: EditionOut): List<EdStory> = e.top + e.sections.flatMap { it.stories } + e.corners.flatMap { it.stories }

    /** The paper's motto, under its name on the masthead and on Home. */
    const val MOTTO = "Slowly digesting a rapidly changing world"

    fun storyKey(s: EdStory): String = s.url.ifBlank { s.title }.trim().lowercase().take(300)

    // --- reading a story (1.43) ---

    /** A clean story's paragraphs within bounds: 120 at most, 24,000 characters in all. */
    const val MAX_CLEAN_PARAS = 120
    const val MAX_CLEAN_CHARS = 24_000
    /** A lead picture as sent: a 720-pixel JPEG is well under this in base64. */
    const val MAX_PIC_CHARS = 600_000

    /** The page's own lines around the article (1.51.1): an allowance of their own, so they never crowd it out. */
    const val MAX_ASIDES = 60
    const val MAX_ASIDE_CHARS = 6_000

    fun cleanParas(paras: List<EdPara>): List<EdPara> {
        var left = MAX_CLEAN_CHARS
        var count = 0
        var asideLeft = MAX_ASIDE_CHARS
        var asides = 0
        return paras.mapNotNull { p ->
            if (p.aside) {
                if (asides >= MAX_ASIDES || asideLeft <= 0) return@mapNotNull null
                val t = p.t.take(minOf(1_200, asideLeft))
                asideLeft -= t.length
                asides++
                return@mapNotNull EdPara(t, aside = true)
            }
            if (left <= 0 || count >= MAX_CLEAN_PARAS) return@mapNotNull null
            val t = p.t.take(minOf(4_000, left))
            left -= t.length
            count++
            EdPara(t)
        }.filter { it.t.isNotBlank() }
    }

    /** Whether a news story came with its own text to read here. */
    fun hasClean(s: EdStory): Boolean = s.paras.isNotEmpty() && s.pageOnly.isBlank()

    /**
     * The clean story as Markdown for the reader: its paragraphs, headings and lists as the Lobster kept them.
     * The page's own lines around the article (links, dates, captions) come marked with [ASIDE_MARK], so the
     * reader folds them away without losing them; [asides] false leaves them out, for chats and reading time.
     */
    fun cleanText(s: EdStory, asides: Boolean = true): String = s.paras
        .filter { asides || !it.aside }
        .map { p ->
            // The mark is ours alone: a page can't fold its own article text by writing it.
            val t = p.t.replace(ASIDE_TOKEN, "").trim()
            if (p.aside) ASIDE_MARK + t.replace(Regex("\\s*\\n\\s*"), " ") else t
        }
        .filter { it.isNotBlank() && it != ASIDE_MARK }
        .joinToString("\n\n")

    /** Starts a line the page put around the article, in a clean text. */
    const val ASIDE_TOKEN = "%%aside%%"
    const val ASIDE_MARK = "$ASIDE_TOKEN "

    /** A text without the page's lines around the article: what goes to a chat, the library or a reading time. */
    fun withoutAsides(text: String): String =
        if (ASIDE_TOKEN !in text) text
        else text.lineSequence().filterNot { it.trimStart().startsWith(ASIDE_TOKEN) }.joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n").trim()

    /** Whether a tap on this story reads it clean: whenever the text is here, unless its outlet is set to the page. */
    fun tapsClean(setup: EditionSetup, s: EdStory): Boolean =
        hasClean(s) && s.outlet.trim().lowercase() !in setup.tapPage

    /** The setup with this outlet's taps reading clean (the default), or opening the page. */
    fun withTap(setup: EditionSetup, outlet: String, clean: Boolean): EditionSetup {
        val o = outlet.trim().lowercase().take(60)
        if (o.isEmpty()) return setup
        val next = if (clean) setup.tapPage - o else (setup.tapPage + o).distinct().takeLast(MAX_TAP_OUTLETS)
        return setup.copy(tapPage = next)
    }

    private const val MAX_TAP_OUTLETS = 100

    /** The news stories (top and sections; not the language corners, which open their own page). */
    fun news(e: EditionOut): List<EdStory> = e.top + e.sections.flatMap { it.stories }

    /** A news story in the paper by its link (as the Lobster sent it, or as it was handed back). */
    fun findNews(e: EditionOut, url: String): EdStory? {
        val k = url.trim().lowercase()
        if (k.isEmpty()) return null
        return newsAndArticles(e).firstOrNull { it.url.trim().lowercase() == k }
    }

    /** (2.7) The paper's news stories, each followed by its other outlets' articles. */
    fun newsAndArticles(e: EditionOut): List<EdStory> = news(e).flatMap { listOf(it) + it.articles }

    /** (2.7) A story or an article in a paper by its key. */
    fun findByKey(e: EditionOut, key: String): EdStory? = newsAndArticles(e).firstOrNull { storyKey(it) == key }

    /** (2.7) A top story's articles, and a section story's, as the Lobster sends them at most. */
    const val MAX_ARTICLES = 24
    /** (2.8) Candidates from other languages, a story, and the editions searched for them. */
    const val MAX_MAYBE = 12
    const val MAX_COVERAGE_EDITIONS = 4

    // --- the default plan ---

    private const val HN = "https://hnrss.org/frontpage"

    /** Section sizes for Quick, Standard and Long. */
    fun sizes(length: String): Int = when (length) {
        "quick" -> 3
        "long" -> 8
        else -> 5
    }

    fun defaultPlan(): EditionPlan = EditionPlan(
        times = listOf(EditionTime("Morning", 7, 0)),
        top = DEFAULT_TOP,
        // (1.95) Markets and Asia say what they're about; their words are worked out from the
        // Atlas when the settings are first read (Sections.upgrade).
        sections = listOf(
            EditionSection("World", listOf("https://feeds.bbci.co.uk/news/world/rss.xml", "https://feeds.npr.org/1001/rss.xml"), 5),
            Sections.defaultStarters().first().copy(name = "Markets", count = 4),
            EditionSection(
                "Hong Kong and China", count = 4, news = listOf(Sections.ENGLISH_US),
                about = listOf(SectionAbout(SectionAbout.PLACE, "HKG", "Hong Kong"), SectionAbout(SectionAbout.PLACE, "CHN", "China"))
            ),
            EditionSection("Tech", listOf(HN), 5)
        ),
        corners = defaultCorners()
    )

    /** One corner per tutor language. Each falls back to Google News's top stories for its region. */
    fun defaultCorners(): List<EditionCorner> = listOf(
        EditionCorner("zh", "Mandarin", listOf("https://easymandarin.news/en", "top"), 2),
        EditionCorner("yue", "Cantonese", listOf("top"), 1),
        EditionCorner("ja", "Japanese", listOf("https://www3.nhk.or.jp/rss/news/cat0.xml", "top"), 1),
        EditionCorner("fr", "French", listOf("https://www.rfi.fr/fr/rss", "top"), 2),
        EditionCorner("de", "German", listOf("https://www.tagesschau.de/index~rss2.xml", "top"), 1),
        EditionCorner("es", "Spanish", listOf("https://feeds.bbci.co.uk/mundo/rss.xml", "top"), 1),
        EditionCorner("it", "Italian", listOf("https://www.ansa.it/sito/ansait_rss.xml", "top"), 1, on = false)
    )

    /** Every section set to the length's size. (2.6) The top stories keep their own number. */
    fun withLength(plan: EditionPlan, length: String): EditionPlan =
        plan.copy(sections = plan.sections.map { it.copy(count = sizes(length)) })

    /**
     * A source as typed: a link, "search: words", "top", or plain words (taken as a search).
     * Null for nothing usable.
     */
    fun source(text: String): String? {
        val t = text.trim()
        return when {
            t.isEmpty() -> null
            t.equals("top", ignoreCase = true) -> "top"
            t.startsWith("search:", ignoreCase = true) -> t.substringAfter(':').trim().takeIf { it.isNotEmpty() }?.let { "search: ${it.take(120)}" }
            t.startsWith("https://", ignoreCase = true) -> t.take(500)
            t.startsWith("http://", ignoreCase = true) -> "https://" + t.substring(7).take(500)
            ' ' !in t && '.' in t && t.length <= 200 -> "https://$t"
            else -> "search: ${t.take(120)}"
        }
    }

    /** A source shown in a line: the site's name, or the search. */
    fun sourceLabel(source: String): String = when {
        source == "top" -> "Top stories (Google News)"
        source.startsWith("search:") -> "News search: \"" + source.substringAfter(':').trim() + "\""
        else -> source.substringAfter("://").substringBefore('/').removePrefix("www.").removePrefix("feeds.")
    }

    /** Swaps two items (tap one, then another). */
    fun <T> swap(list: List<T>, a: Int, b: Int): List<T> {
        if (a !in list.indices || b !in list.indices || a == b) return list
        val out = list.toMutableList()
        val x = out[a]
        out[a] = out[b]
        out[b] = x
        return out
    }

    // --- words on the page ---

    /** "35 min", "2 h", "yesterday", "3 days"; "" when the time isn't known. */
    fun ago(at: Long, now: Long): String {
        if (at <= 0) return ""
        val minutes = ((now - at) / 60_000).coerceAtLeast(0)
        return when {
            minutes < 1 -> "now"
            minutes < 60 -> "$minutes min"
            minutes < 24 * 60 -> "${minutes / 60} h"
            minutes < 48 * 60 -> "yesterday"
            else -> "${minutes / (24 * 60)} days"
        }
    }

    /** The small print under a story: "The Guardian · 3 outlets · 2 h", or "60 points · 12 comments". */
    fun smallPrint(s: EdStory, now: Long, outlets: Boolean = true): String = listOf(
        s.outlet,
        s.meta,
        if (outlets && s.outlets >= 2) "${s.outlets} outlets" else "",
        ago(s.at, now)
    ).filter { it.isNotBlank() }.joinToString(" · ")

    /** The masthead's line: "MORNING EDITION · FRIDAY 20 NOVEMBER 2026 · 24 STORIES · 9 MIN". */
    fun masthead(e: EditionOut, zone: ZoneId, listenMinutes: Int, short: Boolean = false): String {
        // (2.87) On a phone, one line: "MORNING · SUN 27 DEC · 42 STORIES". The rest is a tap away.
        if (short) {
            val day = Instant.ofEpochMilli(e.made).atZone(zone).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
            return listOf(label(e.name).removeSuffix(" edition"), day, "${stories(e).size} stories").joinToString(" · ").uppercase(Locale.ENGLISH)
        }
        val day = Instant.ofEpochMilli(e.made).atZone(zone).format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH))
        val parts = listOf(label(e.name), day, "${stories(e).size} stories") + if (listenMinutes > 0) listOf("$listenMinutes min") else emptyList()
        return parts.joinToString(" · ").uppercase(Locale.ENGLISH)
    }

    /** What reading it aloud would say, block by block, each with its language ("" = the tablet's). */
    fun listen(e: EditionOut): List<Pair<String, String>> = buildList {
        add("The ${e.name.lowercase(Locale.ENGLISH)} edition." to "")
        if (e.top.isNotEmpty()) {
            add("Top stories." to "")
            e.top.forEach { add(spoken(it) to "") }
        }
        e.sections.filter { it.stories.isNotEmpty() }.forEach { s ->
            add("${s.name}." to "")
            s.stories.forEach { add(spoken(it) to "") }
        }
        e.corners.filter { it.stories.isNotEmpty() }.forEach { c ->
            add("${c.name} corner." to "")
            c.stories.forEach { add(it.title to c.lang) }
        }
    }

    private fun spoken(s: EdStory): String = s.title.trimEnd('.') + "." + if (s.summary.isNotBlank()) " " + s.summary else ""

    /** About how long the listen version runs, at a news reader's 150 words a minute. */
    fun listenMinutes(e: EditionOut): Int {
        val blocks = listen(e)
        val words = blocks.sumOf { (t, lang) -> if (lang == "zh" || lang == "yue" || lang == "ja") t.length / 3 else t.split(' ').size }
        return maxOf(1, (words + 149) / 150)
    }

    // --- the desk ---

    /** Stories a desk reads: those of sections named like markets, money or Asia, and the top stories. */
    fun deskStories(e: EditionOut): List<EdStory> {
        val wanted = Regex("(?i)market|money|business|econom|metal|gold|asia|finance|trade|crypto|stock")
        val picked = e.sections.filter { wanted.containsMatchIn(it.name) }.flatMap { it.stories }
        return (e.top + picked).distinctBy(::storyKey).take(14)
    }

    /** The card a desk persona is given: today's prices (worked out on the tablet) and the headlines. */
    fun deskCard(e: EditionOut, tiles: List<MarketTile>): String = buildString {
        append("The ").append(label(e.name).lowercase(Locale.ENGLISH)).append("'s markets and headlines.\n\n")
        if (tiles.isNotEmpty()) {
            append("Prices (SlothDesk's latest data, worked out on the tablet):\n")
            tiles.forEach { append("- ").append(it.name).append(": ").append(it.value).append(' ').append(it.change).append(" (").append(it.asOf).append(")\n") }
            append('\n')
        }
        append("Headlines (titles and the feeds' one-line summaries only, not the articles):\n")
        deskStories(e).forEachIndexed { i, s ->
            append(i + 1).append(". ").append(s.title)
            if (s.outlet.isNotBlank()) append(" (").append(s.outlet).append(')')
            if (s.summary.isNotBlank()) append(" — ").append(s.summary)
            append('\n')
        }
    }.trim()

    fun deskPrompt(e: EditionOut): String =
        "From this card only: in three short numbered lines, what would your desk watch today, and why? " +
            "Name the headline or price each line comes from. These are headlines, not articles: say so where it matters. Not advice."

    // --- the markets strip ---

    /** (2.6) The strip's series to start with; you choose and order them in the Express's settings. */
    val DEFAULT_STRIP = listOf("GLD", "SLV", "USDJPY", "DTB3")
    const val MAX_STRIP = 6

    /** A series' name on the strip: SlothDesk's own, or a plainer one for the rates and the gold volatility index. */
    fun stripLabel(name: String): String = when (name) {
        "DTB3" -> "US 3M"
        "JP3M" -> "JP 3M"
        "GVZ" -> "Gold vol"
        else -> name
    }

    /**
     * Tiles from SlothDesk's price series, those in [names] in order (up to [MAX_STRIP]): the last
     * close and the move since the close before (percent for prices, basis points for rates, points
     * for volatility). [series] maps a name to (kind, dates, closes or values).
     */
    fun marketTiles(series: Map<String, Triple<String, List<String>, List<Double>>>, names: List<String> = DEFAULT_STRIP): List<MarketTile> =
        names.distinct().take(MAX_STRIP).map { it to stripLabel(it) }.mapNotNull { (name, label) ->
            val (kind, dates, values) = series[name] ?: return@mapNotNull null
            if (values.size < 2 || dates.size != values.size) return@mapNotNull null
            val last = values.last()
            val before = values[values.size - 2]
            if (!last.isFinite() || !before.isFinite()) return@mapNotNull null
            when (kind) {
                "bars" -> {
                    val pct = (last / before - 1) * 100
                    MarketTile(
                        label, "%.2f".format(Locale.ENGLISH, last),
                        "%+.2f%%".format(Locale.ENGLISH, pct), if (pct == 0.0) null else pct > 0, dates.last(), "close"
                    )
                }
                "vol" -> {
                    // A volatility index moves in points, not basis points.
                    val pts = (last - before) * 100
                    MarketTile(
                        label, "%.1f".format(Locale.ENGLISH, last * 100), "%+.1f pts".format(Locale.ENGLISH, pts),
                        if (pts == 0.0) null else pts > 0, dates.last(), "index"
                    )
                }
                else -> {
                    val bp = (last - before) * 10_000
                    MarketTile(
                        label, "%.2f%%".format(Locale.ENGLISH, last * 100), "%+.0f bp".format(Locale.ENGLISH, bp),
                        if (bp == 0.0) null else bp > 0, dates.last(), "rate"
                    )
                }
            }
        }

    // --- key words ---

    /** The HSK level a tutor level reads without help: words above it are key words. */
    fun hskCutoff(level: String): Int = when (level) {
        "BEGINNER" -> 1
        "ELEMENTARY" -> 2
        "INTERMEDIATE" -> 4
        "ADVANCED" -> 5
        else -> 6
    }

    /** The frequency rank a tutor level knows up to, for French. */
    fun rankCutoff(level: String): Int = when (level) {
        "BEGINNER" -> 300
        "ELEMENTARY" -> 800
        "INTERMEDIATE" -> 2_000
        "ADVANCED" -> 4_000
        else -> 8_000
    }

    /**
     * A Chinese story's key words: words of two characters or more with an HSK level above
     * [cutoff] (or no level, when the dictionary knows them), most used in the story first, then
     * the harder ones. [words] are (word, reading, meaning) as the dictionary split the text.
     */
    fun chineseKeyWords(
        words: List<Triple<String, String, String>>,
        hsk: Map<String, Int>,
        cutoff: Int,
        known: Set<String>,
        max: Int = 6
    ): List<KeyWord> {
        val counts = words.groupingBy { it.first }.eachCount()
        return words.asSequence()
            // Names (a capital in the reading: 香港 Xiānggǎng) aren't vocabulary.
            .filter { it.first.length >= 2 && it.third.isNotBlank() && it.second.firstOrNull()?.isUpperCase() != true }
            .filter { (hsk[it.first] ?: 99) > cutoff }
            .distinctBy { it.first }
            .sortedWith(compareByDescending<Triple<String, String, String>> { counts[it.first] ?: 0 }.thenBy { hsk[it.first] ?: 99 })
            .take(max)
            .map { (w, r, m) -> KeyWord(w, r, m, hsk[w]?.let { "HSK $it" } ?: "beyond HSK", w in known) }
            .toList()
    }

    /** A four-character idiom (成语) in the story, if the dictionary marks one. */
    fun idiom(words: List<Triple<String, String, String>>): Triple<String, String, String>? =
        words.firstOrNull { it.first.length == 4 && it.third.contains("(idiom", ignoreCase = true) }

    /** A French story's words, folded for looking up: "l'économie" → "economie". */
    fun frenchTokens(text: String): List<String> =
        text.replace('’', '\'').split(Regex("[^\\p{L}'-]+"))
            .map { it.substringAfter('\'').trim('-') }
            .filter { it.length >= 3 }
}
