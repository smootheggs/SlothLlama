package app.localmind.assistant.domain.edition

import kotlinx.serialization.Serializable
import java.text.Normalizer

/*
 * Sections from anything (1.95). A section is about places, regions, words or a story; here that
 * becomes words: a few to search headlines with, and all of them to judge each story by (the
 * Lobster's Sift does the judging, SlothLobster 1.17). Places and regions come from the Atlas,
 * what their people are called from assets/atlas/demonyms.json. Nothing here is hard-wired to a
 * section: starters are settings like any other, yours to change.
 */

/** What a section is about: a country ("place", by its code), a region, words, or a followed story. */
@Serializable
data class SectionAbout(
    val kind: String,
    /** The country's code ("VEN") or the region's key ("latam"); "" for words or a story. */
    val key: String = "",
    val label: String,
    /** Words and a story: the words themselves. */
    val words: List<String> = emptyList()
) {
    companion object {
        const val PLACE = "place"
        const val REGION = "region"
        const val WORDS = "words"
        const val STORY = "story"
    }
}

/** What the Atlas knows about a country that a section can use. */
data class PlaceFacts(
    val a3: String,
    val a2: String,
    val english: String,
    /** Its name in other languages, by code ("es", "fr", "de", "it", "zh", "zht", "ja", "ko"). */
    val names: Map<String, String> = emptyMap(),
    val capital: String? = null,
    val capitalNames: Map<String, String> = emptyMap(),
    /** Its biggest cities after the capital, biggest first. */
    val cities: List<String> = emptyList(),
    /** What its people are called, by language: words, or stems ending in "*". */
    val demonyms: Map<String, List<String>> = emptyMap(),
    val continent: String = "",
    val subregion: String = "",
    val pop: Long = 0
)

/**
 * The places a section can be about, and the place names more than one country has (Valencia,
 * Mérida, Santiago), by their folded name, with the countries that have them.
 */
class PlaceBook(val places: List<PlaceFacts>, val shared: Map<String, List<String>> = emptyMap()) {
    val byA3: Map<String, PlaceFacts> = places.associateBy { it.a3 }
    fun english(a3: String): String = byA3[a3]?.english ?: a3
}

/** A Google News edition a section can search: "hl|gl|ceid-language", and how it's named here. */
data class NewsEdition(val spec: String, val label: String, val lang: String, val country: String)

/** A region a section can be about: which countries are in it, and the words that name it. */
data class Region(
    val key: String,
    val label: String,
    val phrases: Map<String, List<String>>,
    /** Google News editions to offer first. */
    val suggest: List<String> = listOf(Sections.ENGLISH_US),
    val has: (PlaceFacts) -> Boolean
)

/** What a section's words came to: to search with, to judge by, and what's worth saying about them. */
data class Compiled(val search: List<String>, val match: List<String>, val notes: List<String> = emptyList())

/** A section's line under it in the paper: how it went, and the fix worth one tap. */
data class SectionHealth(val text: String, val lookBack: Boolean = false)

object Sections {

    const val SHAPE = 2
    const val ENGLISH_US = "en-US|US|en"
    const val MAX_SEARCH = 16
    const val MAX_MATCH = 200
    /** Cities after the capital taken from the Atlas for a country. */
    private const val CITIES = 4

    fun fold(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace('’', '\'').trim()

    // --- Google News editions ---

    /**
     * Editions Google News publishes, by country. The language part of a spec is how Google names
     * it in the edition's ceid ("pt-419" for Brazil); [NewsEdition.lang] is the language's own code.
     */
    val EDITIONS: List<NewsEdition> = listOf(
        NewsEdition(ENGLISH_US, "English · US", "en", "US"),
        NewsEdition("en-GB|GB|en", "English · UK", "en", "GB"),
        NewsEdition("en-CA|CA|en", "English · Canada", "en", "CA"),
        NewsEdition("en-AU|AU|en", "English · Australia", "en", "AU"),
        NewsEdition("en-IN|IN|en", "English · India", "en", "IN"),
        NewsEdition("en-IE|IE|en", "English · Ireland", "en", "IE"),
        NewsEdition("en-NZ|NZ|en", "English · New Zealand", "en", "NZ"),
        NewsEdition("en-SG|SG|en", "English · Singapore", "en", "SG"),
        NewsEdition("en-ZA|ZA|en", "English · South Africa", "en", "ZA"),
        NewsEdition("en-PH|PH|en", "English · Philippines", "en", "PH"),
        NewsEdition("en-NG|NG|en", "English · Nigeria", "en", "NG"),
        NewsEdition("en-KE|KE|en", "English · Kenya", "en", "KE"),
        NewsEdition("en-PK|PK|en", "English · Pakistan", "en", "PK"),
        NewsEdition("es-419|MX|es-419", "Spanish · Mexico", "es", "MX"),
        NewsEdition("es-419|AR|es-419", "Spanish · Argentina", "es", "AR"),
        NewsEdition("es-419|CO|es-419", "Spanish · Colombia", "es", "CO"),
        NewsEdition("es-419|CL|es-419", "Spanish · Chile", "es", "CL"),
        NewsEdition("es-419|PE|es-419", "Spanish · Peru", "es", "PE"),
        NewsEdition("es-419|VE|es-419", "Spanish · Venezuela", "es", "VE"),
        NewsEdition("es-419|CU|es-419", "Spanish · Cuba", "es", "CU"),
        NewsEdition("es-419|US|es-419", "Spanish · US", "es", "US"),
        NewsEdition("es|ES|es", "Spanish · Spain", "es", "ES"),
        NewsEdition("pt-BR|BR|pt-419", "Portuguese · Brazil", "pt", "BR"),
        NewsEdition("pt-PT|PT|pt-150", "Portuguese · Portugal", "pt", "PT"),
        NewsEdition("fr|FR|fr", "French · France", "fr", "FR"),
        NewsEdition("fr|BE|fr", "French · Belgium", "fr", "BE"),
        NewsEdition("fr|CH|fr", "French · Switzerland", "fr", "CH"),
        NewsEdition("fr-CA|CA|fr", "French · Canada", "fr", "CA"),
        NewsEdition("de|DE|de", "German · Germany", "de", "DE"),
        NewsEdition("de|AT|de", "German · Austria", "de", "AT"),
        NewsEdition("de|CH|de", "German · Switzerland", "de", "CH"),
        NewsEdition("it|IT|it", "Italian · Italy", "it", "IT"),
        NewsEdition("nl|NL|nl", "Dutch · Netherlands", "nl", "NL"),
        NewsEdition("ja|JP|ja", "Japanese · Japan", "ja", "JP"),
        NewsEdition("ko|KR|ko", "Korean · South Korea", "ko", "KR"),
        NewsEdition("zh-CN|CN|zh-Hans", "Chinese · China", "zh", "CN"),
        NewsEdition("zh-HK|HK|zh-Hant", "Chinese · Hong Kong", "zht", "HK"),
        NewsEdition("zh-TW|TW|zh-Hant", "Chinese · Taiwan", "zht", "TW")
    )

    fun edition(spec: String): NewsEdition? = EDITIONS.firstOrNull { it.spec == spec }

    fun editionLabel(spec: String): String = edition(spec)?.label ?: spec

    /** The editions to offer a country first: its own, then English (US). */
    fun editionsFor(a2: String): List<String> = (EDITIONS.filter { it.country == a2 && it.lang != "en" }.map { it.spec } + ENGLISH_US).distinct()

    /** The languages a section's words come in: English always, and each edition's. */
    fun languages(news: List<String>): Set<String> = setOf("en") + news.mapNotNull { edition(it)?.lang }

    // --- regions ---

    private fun sub(vararg names: String): (PlaceFacts) -> Boolean = { it.subregion in names }

    val REGIONS: List<Region> = listOf(
        Region(
            "latam", "Latin America and the Caribbean",
            mapOf(
                "en" to listOf("Latin America", "Latin American*", "Caribbean"),
                "es" to listOf("América Latina", "Latinoamérica", "latinoamerican*", "Caribe"),
                "pt" to listOf("América Latina", "latino-american*"),
                "fr" to listOf("Amérique latine"), "de" to listOf("Lateinamerika*"), "it" to listOf("America Latina")
            ),
            listOf("es-419|MX|es-419", "pt-BR|BR|pt-419", ENGLISH_US), sub("South America", "Central America", "Caribbean")
        ),
        Region(
            "south-america", "South America",
            mapOf("en" to listOf("South America", "South American*"), "es" to listOf("Sudamérica", "Suramérica", "América del Sur", "sudamerican*", "suramerican*"), "pt" to listOf("América do Sul")),
            listOf("es-419|AR|es-419", "pt-BR|BR|pt-419", ENGLISH_US), sub("South America")
        ),
        Region(
            "central-america", "Central America",
            mapOf("en" to listOf("Central America", "Central American*"), "es" to listOf("Centroamérica", "centroamerican*")),
            listOf("es-419|MX|es-419", ENGLISH_US), sub("Central America")
        ),
        Region("caribbean", "The Caribbean", mapOf("en" to listOf("Caribbean"), "es" to listOf("Caribe", "caribeñ*")), listOf(ENGLISH_US, "es-419|CU|es-419"), sub("Caribbean")),
        Region("north-america", "North America", mapOf("en" to listOf("North America", "North American*")), listOf(ENGLISH_US), sub("Northern America")),
        Region(
            "europe", "Europe",
            mapOf("en" to listOf("Europe", "European*", "EU"), "es" to listOf("Europa", "europe*", "UE"), "fr" to listOf("Europe", "européen*", "UE"), "de" to listOf("Europa", "europäisch*", "EU"), "it" to listOf("Europa", "europe*", "UE")),
            listOf("en-GB|GB|en"), { it.continent == "Europe" }
        ),
        Region("western-europe", "Western Europe", mapOf("en" to listOf("Western Europe")), listOf("en-GB|GB|en"), sub("Western Europe")),
        Region("northern-europe", "Northern Europe", mapOf("en" to listOf("Northern Europe", "Nordic*", "Scandinavia*")), listOf("en-GB|GB|en"), sub("Northern Europe")),
        Region("southern-europe", "Southern Europe", mapOf("en" to listOf("Southern Europe", "Mediterranean")), listOf("en-GB|GB|en"), sub("Southern Europe")),
        Region("eastern-europe", "Eastern Europe", mapOf("en" to listOf("Eastern Europe", "Eastern European*")), listOf("en-GB|GB|en"), sub("Eastern Europe")),
        Region("asia", "Asia", mapOf("en" to listOf("Asia", "Asian*"), "zh" to listOf("亚洲"), "zht" to listOf("亞洲"), "ja" to listOf("アジア")), listOf(ENGLISH_US), { it.continent == "Asia" }),
        Region("east-asia", "East Asia", mapOf("en" to listOf("East Asia", "East Asian*"), "zh" to listOf("东亚"), "zht" to listOf("東亞"), "ja" to listOf("東アジア")), listOf(ENGLISH_US), sub("Eastern Asia")),
        Region("southeast-asia", "Southeast Asia", mapOf("en" to listOf("Southeast Asia", "Southeast Asian*", "ASEAN")), listOf("en-SG|SG|en"), sub("South-Eastern Asia")),
        Region("south-asia", "South Asia", mapOf("en" to listOf("South Asia", "South Asian*")), listOf("en-IN|IN|en"), sub("Southern Asia")),
        Region("central-asia", "Central Asia", mapOf("en" to listOf("Central Asia", "Central Asian*")), listOf(ENGLISH_US), sub("Central Asia")),
        Region("middle-east", "The Middle East", mapOf("en" to listOf("Middle East", "Mideast", "Gulf states")), listOf(ENGLISH_US), { it.subregion == "Western Asia" || it.a3 == "EGY" }),
        Region("africa", "Africa", mapOf("en" to listOf("Africa", "African*"), "fr" to listOf("Afrique", "africain*")), listOf("en-ZA|ZA|en", "en-NG|NG|en"), { it.continent == "Africa" }),
        Region("north-africa", "North Africa", mapOf("en" to listOf("North Africa", "North African*", "Maghreb"), "fr" to listOf("Afrique du Nord", "Maghreb")), listOf(ENGLISH_US, "fr|FR|fr"), sub("Northern Africa")),
        Region("oceania", "Oceania", mapOf("en" to listOf("Oceania", "Pacific Islands", "Pacific island*")), listOf("en-AU|AU|en", "en-NZ|NZ|en"), { it.continent == "Oceania" })
    )

    fun region(key: String): Region? = REGIONS.firstOrNull { it.key == key }

    /** Regions whose name has [query] in it, case and accents ignored. */
    fun regionsFor(query: String): List<Region> {
        val q = fold(query)
        if (q.length < 2) return emptyList()
        return REGIONS.filter { r -> fold(r.label).contains(q) || r.phrases.values.flatten().any { fold(it.trimEnd('*')).contains(q) } }
    }

    // --- words from what a section is about ---

    /** Words one by one: "Falkland Islands / Malvinas" is two names. */
    private fun each(words: List<String>): List<String> =
        words.flatMap { it.split(Regex("\\s*[/,]\\s*")) }.map { it.trim() }.filter { it.isNotEmpty() }

    /** A place name another country has too: the countries that have it, other than [a3]. */
    private fun elsewhere(book: PlaceBook, name: String, a3: String): List<String> =
        book.shared[fold(name)].orEmpty().filter { it != a3 }

    /**
     * A country's words in [langs]: its names, what its people are called, its capital and biggest
     * cities, but not a city another country has a place by the same name (said in [Compiled.notes]).
     * It searches by its names and its capital.
     */
    fun place(f: PlaceFacts, langs: Set<String>, book: PlaceBook): Compiled {
        val notes = ArrayList<String>()
        val names = listOf(f.english) + langs.mapNotNull { l -> f.names[l] ?: if (l == "zht") f.names["zh"] else null }
        fun usable(city: String): Boolean {
            val other = elsewhere(book, city, f.a3)
            if (other.isEmpty()) return true
            val where = other.take(2).joinToString(" and ") { book.english(it) }
            notes += "$city is left out: it's also a place in $where. Add it back if you want it."
            return false
        }
        val capitals = (listOfNotNull(f.capital) + langs.mapNotNull { f.capitalNames[it] }).distinctBy(::fold)
        val capital = capitals.takeIf { it.isNotEmpty() && usable(capitals.first()) }.orEmpty()
        val cities = f.cities.filter(::usable).take(CITIES)
        val people = langs.flatMap { f.demonyms[it].orEmpty() }
        val match = each(names + people + capital + cities).distinctBy(::fold)
        val search = each(names + capital).distinctBy(::fold).take(6)
        return Compiled(search, match, notes.distinct())
    }

    /** A region's words: the words that name it, then each of its countries' names, people and capitals. */
    fun region(r: Region, langs: Set<String>, book: PlaceBook): Compiled {
        val members = book.places.filter(r.has).sortedByDescending { it.pop }
        val phrases = langs.flatMap { r.phrases[it].orEmpty() }.ifEmpty { r.phrases["en"].orEmpty() }
        val words = members.flatMap { f ->
            val names = listOf(f.english) + langs.mapNotNull { f.names[it] }
            val capital = f.capital?.takeIf { elsewhere(book, it, f.a3).isEmpty() }
            names + langs.flatMap { f.demonyms[it].orEmpty() } + listOfNotNull(capital)
        }
        val match = each(phrases + words).distinctBy(::fold).take(MAX_MATCH)
        // Search by the words that name it, then its biggest countries' names, so the net is wide.
        val search = each(phrases.filterNot { it.endsWith('*') } + members.map { it.english }).distinctBy(::fold).take(12)
        return Compiled(search, match)
    }

    /** What a section is about, in words; your own changes on top ([EditionSection.added], [EditionSection.removed]). */
    fun compile(s: EditionSection, book: PlaceBook): Compiled {
        val langs = languages(s.news)
        val parts = s.about.map { a ->
            when (a.kind) {
                SectionAbout.PLACE -> book.byA3[a.key]?.let { place(it, langs, book) } ?: Compiled(listOf(a.label), listOf(a.label))
                SectionAbout.REGION -> region(a.key)?.let { region(it, langs, book) } ?: Compiled(emptyList(), emptyList())
                else -> Compiled(a.words, a.words)
            }
        }
        val removed = s.removed.map(::fold).toSet()
        val match = (parts.flatMap { it.match }.filterNot { fold(it) in removed } + s.added).distinctBy(::fold).take(MAX_MATCH)
        val search = (parts.flatMap { it.search }.filterNot { fold(it) in removed } + s.added.filterNot { it.endsWith('*') })
            .distinctBy(::fold).take(MAX_SEARCH)
        return Compiled(search, match, parts.flatMap { it.notes })
    }

    /** The section with its words worked out again (after what it's about, or your changes, changed). */
    fun recompile(s: EditionSection, book: PlaceBook): EditionSection {
        if (s.about.isEmpty() && s.added.isEmpty()) return s.copy(search = emptyList(), match = emptyList())
        val c = compile(s, book)
        return s.copy(search = c.search, match = c.match)
    }

    /** A new section from a place, a region or words, with the editions it should search. */
    fun fromPlace(f: PlaceFacts, book: PlaceBook, id: String, count: Int): EditionSection =
        recompile(EditionSection(name = f.english.take(40), count = count, id = id, news = editionsFor(f.a2).take(1),
            about = listOf(SectionAbout(SectionAbout.PLACE, f.a3, f.english))), book)

    fun fromRegion(r: Region, book: PlaceBook, id: String, count: Int): EditionSection =
        recompile(EditionSection(name = r.label.removePrefix("The ").take(40), count = count, id = id, news = r.suggest.take(1),
            about = listOf(SectionAbout(SectionAbout.REGION, r.key, r.label))), book)

    fun fromWords(words: List<String>, id: String, count: Int): EditionSection {
        val clean = words.map { it.trim().take(40) }.filter { it.isNotEmpty() }.distinctBy(::fold).take(20)
        val name = clean.take(3).joinToString(", ").replaceFirstChar { it.uppercase() }.take(40).ifBlank { "News" }
        return EditionSection(name = name, count = count, id = id, search = clean.filterNot { it.endsWith('*') }.take(MAX_SEARCH), match = clean,
            about = listOf(SectionAbout(SectionAbout.WORDS, label = clean.joinToString(", ").take(80), words = clean)))
    }

    /** Words as typed: "gold, silver; LBMA" → [gold, silver, LBMA]. A phrase stays one word. */
    fun split(text: String): List<String> =
        text.split(Regex("[,;\\n]|\\s+OR\\s+")).map { it.trim().trim('"', '“', '”') }.filter { it.isNotEmpty() }

    // --- starters ---

    private fun starter(name: String, words: List<String>, never: List<String> = emptyList(), lift: List<String> = emptyList()) =
        EditionSection(name = name, count = 4, search = words.filterNot { it.endsWith('*') }, match = words, never = never, lift = lift,
            about = listOf(SectionAbout(SectionAbout.WORDS, label = name, words = words)))

    /** Starting points for new sections: settings, kept in the edition's setup, yours to change or delete. */
    fun defaultStarters(): List<EditionSection> = listOf(
        starter(
            "Precious metals",
            listOf("gold", "silver", "platinum", "palladium", "bullion", "LBMA", "precious metal*"),
            never = listOf("medal*", "Olympic*", "colour", "color", "jewel*", "Gold Coast", "Golden State", "silver lining", "silver screen", "gold standard"),
            lift = listOf("price*", "Fed", "ETF*", "central bank*", "ounce*")
        ),
        starter("AI and chips", listOf("artificial intelligence", "AI", "chips", "chipmaker*", "semiconductor*", "Nvidia", "TSMC", "ASML")),
        starter("Formula 1", listOf("Formula 1", "Formula One", "F1", "Grand Prix"), never = listOf("MotoGP")),
        EditionSection(name = "Europe", count = 4, news = listOf("en-GB|GB|en"), about = listOf(SectionAbout(SectionAbout.REGION, "europe", "Europe"))),
        EditionSection(name = "Latin America", count = 4, news = listOf(ENGLISH_US), about = listOf(SectionAbout(SectionAbout.REGION, "latam", "Latin America and the Caribbean")))
    )

    /** Every section with a key of its own (they're found by it when edited). */
    fun withIds(setup: EditionSetup, newId: () -> String): EditionSetup {
        if (setup.plan.sections.none { it.id.isBlank() }) return setup
        val seen = HashSet<String>()
        val sections = setup.plan.sections.map { s -> if (s.id.isBlank() || !seen.add(s.id)) s.copy(id = newId().also { seen += it }) else s }
        return setup.copy(plan = setup.plan.copy(sections = sections))
    }

    // --- bringing older settings up to date ---

    private val OLD_MARKETS = listOf("search: gold OR silver OR LBMA")
    private val OLD_ASIA = listOf("search: Hong Kong OR China economy")

    /**
     * Settings from before 1.95, brought up to date once: the old default Markets and Asia sections
     * become their better-judged versions; any other section's "search:" sources become words it's
     * about (searched in headlines, and every story judged by them); feeds stay as they are. Every
     * section gets a key, and the words of every section that says what it's about are worked out.
     */
    fun upgrade(setup: EditionSetup, book: PlaceBook, newId: () -> String): EditionSetup {
        if (setup.shape >= SHAPE) return setup
        val one = if (setup.shape >= 1) setup else upgradeToOne(setup, book, newId)
        // (2.6) Shape 2: the top stories become a top seven, unless you'd set your own number.
        val top = if (one.plan.top in 2..3) Editions.DEFAULT_TOP else one.plan.top
        return withIds(one, newId).let { it.copy(plan = it.plan.copy(top = top), shape = SHAPE) }
    }

    private fun upgradeToOne(setup: EditionSetup, book: PlaceBook, newId: () -> String): EditionSetup {
        val sections = withIds(setup, newId).plan.sections.map { withId ->
            when {
                withId.sources == OLD_MARKETS && withId.about.isEmpty() -> {
                    val metals = defaultStarters().first()
                    metals.copy(name = withId.name, count = withId.count, id = withId.id)
                }
                withId.sources == OLD_ASIA && withId.about.isEmpty() -> withId.copy(
                    sources = emptyList(), news = listOf(ENGLISH_US),
                    about = listOf(SectionAbout(SectionAbout.PLACE, "HKG", "Hong Kong"), SectionAbout(SectionAbout.PLACE, "CHN", "China"))
                )
                withId.about.isEmpty() && withId.sources.any { it.startsWith("search:") } -> {
                    val words = withId.sources.filter { it.startsWith("search:") }.flatMap { split(it.substringAfter(':')) }.distinctBy(::fold).take(20)
                    withId.copy(
                        sources = withId.sources.filterNot { it.startsWith("search:") },
                        about = listOf(SectionAbout(SectionAbout.WORDS, label = words.joinToString(", ").take(80), words = words))
                    )
                }
                else -> withId
            }
        }.map { if (it.about.isNotEmpty() || it.added.isNotEmpty()) recompile(it, book) else it }
        return setup.copy(plan = setup.plan.copy(sections = sections), shape = 1)
    }

    // --- in the paper ---

    /**
     * The line under a section: nothing when it filled up; how many it found when it came up short,
     * and (when it searches and looked back less than a week) the offer to look back a week.
     */
    fun health(sec: EdSection): SectionHealth? {
        if (sec.wanted <= 0) return null
        val got = sec.stories.size
        if (sec.looked == 0) return SectionHealth("Nothing came from its sources this time")
        if (got >= sec.wanted) return null
        val days = when (sec.days) { 0 -> ""; 1 -> " in a day"; 7 -> " in a week"; else -> " in ${sec.days} days" }
        return SectionHealth("$got of ${sec.wanted} found$days", lookBack = sec.days in 1..6)
    }

    /** "4 kept · 9 left out · 1 told by two outlets": what a section did with what it looked at. */
    fun tally(sec: EdSection): String? {
        if (sec.looked == 0 && sec.left.isEmpty()) return null
        val parts = listOfNotNull(
            "${sec.stories.size} kept",
            sec.left.size.takeIf { it > 0 }?.let { "$it left out" },
            sec.folded.takeIf { it > 0 }?.let { if (it == 1) "1 folded in" else "$it folded in" }
        )
        return parts.joinToString(" · ")
    }

    /** A plain summary of a section's words for its row in the settings. */
    fun summary(s: EditionSection, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val about = s.about.joinToString(", ") { it.label }.ifBlank { null }
        val feeds = if (s.about.isEmpty()) s.sources.joinToString(", ", transform = Editions::sourceLabel).ifBlank { null }
        else s.sources.size.takeIf { it > 0 }?.let { if (it == 1) "1 feed" else "$it feeds" }
        val news = s.news.takeIf { it.isNotEmpty() && s.search.isNotEmpty() }?.joinToString(", ") { editionLabel(it).substringBefore(" ·") }
        val never = s.never.size.takeIf { it > 0 }?.let { "never $it" }
        val to = when (s.to) { "later" -> "Later only"; "both" -> "and Later"; else -> null }
        // (1.97) A followed story's section says when it folds away.
        if (s.until > 0) {
            val day = java.time.Instant.ofEpochMilli(s.until).atZone(zone).toLocalDate()
            val ends = "folds away on ${day.dayOfMonth} ${day.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)}"
            return listOfNotNull("Story", news, to, ends).joinToString(" · ")
        }
        return listOfNotNull(about, news, feeds, never, to).joinToString(" · ")
    }
}
