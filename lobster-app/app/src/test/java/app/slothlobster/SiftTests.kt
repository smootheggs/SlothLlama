package app.slothlobster

import app.slothlobster.jobs.EditionSection
import app.slothlobster.jobs.Editions
import app.slothlobster.jobs.Rules
import app.slothlobster.jobs.Sift
import app.slothlobster.web.FeedItem
import app.slothlobster.web.Feeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.17: sections that stay on their topic. */
class SiftTests {

    private val metals = Rules(
        match = listOf("gold", "silver", "bullion", "LBMA", "precious metal*"),
        never = listOf("medal", "Olympic*", "colour", "Gold Coast", "silver lining"),
        lift = listOf("price", "Fed")
    )

    private fun judge(title: String, summary: String = "", rules: Rules = metals, outlet: String = "Reuters") =
        Sift.judge(FeedItem(title, "https://example.org/" + title.hashCode(), summary), outlet, rules)

    @Test
    fun `a headline must name the section's topic, as a whole word`() {
        assertEquals("headline: gold", judge("Gold steadies near its record as traders weigh a Fed cut").why)
        val golden = judge("Golden State edge the Lakers in overtime")
        assertFalse(golden.kept)
        assertEquals("no section word in the headline", golden.why)
        // Only in the summary: not enough, unless the section looks there too.
        assertFalse(judge("Markets wait for the Fed", "Gold and bonds were quiet").kept)
        val wide = Rules(match = listOf("gold"), inSummary = true)
        assertEquals("summary: gold", judge("Markets wait for the Fed", "Gold and bonds were quiet", wide).why)
    }

    @Test
    fun `never words beat everything, in the headline or the summary`() {
        assertEquals("never: Olympic*", judge("Olympic hopefuls chase gold in Milan").why)
        assertEquals("never: Gold Coast", judge("Gold Coast council approves the next light-rail stage").why)
        assertEquals("never: colour", judge("Warm gold is the season's look", "The colour of 2027").why)
        assertEquals("never: silver lining", judge("A silver lining for small shops this Christmas").why)
        assertTrue(judge("Silver jumps 3% as solar demand tightens supply").kept)
    }

    @Test
    fun `accents and case are ignored, and a stem takes its endings`() {
        val ve = Rules(match = listOf("Venezuela", "venezolan*", "Caracas"))
        assertTrue(judge("Las exportaciones de cacao VENEZOLANAS crecen", rules = ve).kept)
        assertTrue(judge("Caracas amplía el horario del metro", rules = ve).kept)
        assertFalse(judge("Venecia celebra su carnaval", rules = ve).kept)
        // "Mérida" matches "merida", whatever the accents.
        assertTrue(judge("Merida hosts the festival", rules = Rules(match = listOf("Mérida"))).kept)
        // A stem needs four letters before its star; shorter ones and odd characters are dropped from a plan.
        assertEquals(listOf("venezolan*", "Gold Coast", "ab"), Editions.ruleWords(listOf("ven*", "venezolan*", "Gold Coast", "<script>", "a\u0000b", "gold coast"), 10))
    }

    @Test
    fun `Chinese and Japanese words are found inside the text`() {
        val zh = Rules(match = listOf("委内瑞拉"))
        assertTrue(judge("委内瑞拉宣布新的货币政策", rules = zh).kept)
        assertFalse(judge("哥伦比亚宣布新的货币政策", rules = zh).kept)
    }

    @Test
    fun `a followed story needs two of its words, and narrowing words narrow`() {
        val strike = Rules(match = listOf("port", "strike", "backlog", "dockworkers"), atLeast = 2)
        assertTrue(Sift.judge(FeedItem("Dockworkers end the port strike", "x"), "AP", strike).kept)
        val one = Sift.judge(FeedItem("Port of Rotterdam reports a record year", "y"), "AP", strike)
        assertFalse(one.kept)
        assertEquals("only port: it needs 2 of the words", one.why)
        val latam = Rules(match = listOf("Brazil", "Mexico"), narrow = listOf("election", "economy"))
        assertTrue(Sift.judge(FeedItem("Brazil's economy grows 3%", "a"), "FT", latam).kept)
        assertEquals("none of the narrowing words", Sift.judge(FeedItem("Brazil beat Mexico 2-1", "b"), "ESPN", latam).why)
    }

    @Test
    fun `outlets can be left out here or everywhere, whatever their case`() {
        val here = Rules(match = listOf("gold"), neverFrom = listOf("ABC News"))
        assertEquals("you left out ABC News", Sift.judge(FeedItem("Gold rises", "a"), "ABC News", here).why)
        assertFalse(Sift.judge(FeedItem("Gold rises", "a"), "Daily Rumour", metals, muteOutlets = setOf("daily rumour")).kept)
        assertTrue(Sift.judge(FeedItem("Gold rises", "a"), "Reuters", here).kept)
    }

    @Test
    fun `1_38 - a headline search takes no operators or exclusions`() {
        assertEquals(
            listOf("intitle:\"site example com\" OR intitle:gold OR intitle:\"silver rally\""),
            Sift.headlineSearches(listOf("site:example.com", "-gold", "\"silver\" (rally)"))
        )
    }

    @Test
    fun `headline searches are plain, short and in a real edition`() {
        assertEquals(
            listOf("intitle:Venezuela OR intitle:\"América Latina\" OR intitle:Caracas"),
            Sift.headlineSearches(listOf("Venezuela", "\"América Latina\"", "Caracas", "venezuela", "venezolan*").take(4))
        )
        val many = Sift.headlineSearches((1..20).map { "word$it" })
        assertEquals(2, many.size)
        assertEquals(8, many[0].split(" OR ").size)
        assertEquals("hl=es-419&gl=VE&ceid=VE:es-419", Sift.edition("es-419|VE|es-419"))
        assertEquals("hl=en-US&gl=US&ceid=US:en", Sift.edition("en-US|US|en"))
        assertNull(Sift.edition("en&x=1|US|en"))
        assertNull(Sift.edition("en|us|en"))
        assertNull(Sift.edition("en|US"))
        val url = Feeds.headlineSearch("intitle:Caracas", 2, "es-419|VE|es-419")!!
        assertEquals("https://news.google.com/rss/search?q=intitle%3ACaracas+when%3A2d&hl=es-419&gl=VE&ceid=VE:es-419", url)
        assertNull(Feeds.headlineSearch("x", 2, "es|ve|es"))
    }

    private fun item(title: String, at: Long = 0, summary: String = "") = FeedItem(title, "https://example.org/" + title.hashCode(), summary, at)

    @Test
    fun `the same story from several outlets is told once, by its best version`() {
        val items = listOf(
            "Reuters" to item("Gold steadies near its record as traders weigh a Fed rate cut", 10),
            "AP" to item("Gold steadies near record as traders weigh Fed rate cut", 20, "Prices held at…"),
            "Kitco" to item("LBMA vault holdings fall for a third month", 5)
        )
        val s = Editions.sift(items, Rules(match = listOf("gold", "LBMA")))
        assertEquals(1, s.folded)
        assertEquals(2, s.kept.size)
        val lead = s.kept[0]
        assertEquals("AP", lead.outlet)
        assertEquals(listOf("Reuters"), lead.also)
        assertEquals(2, lead.story().outlets)
        assertEquals(3, s.looked)
    }

    @Test
    fun `a name in many headlines doesn't make them one story`() {
        val titles = listOf(
            "Trump meets Mexico's president over trade at the border",
            "Trump signs order on Mexico's steel trade quotas at the White House"
        )
        // Alone, these share enough words to look like one story…
        val a = Editions.words(titles[0])
        val b = Editions.words(titles[1])
        // …but on a day when every headline says "Trump" and "Mexico" and "trade", those don't count.
        val common = setOf("trump", "mexico", "trade")
        assertFalse(Editions.same(a, b, common))
        val day = (1..20).map { Editions.words("Trump and Mexico trade story number $it") }
        assertTrue(Sift.common(day).containsAll(listOf("trump", "mexico", "trade")))
        assertTrue(Sift.common(day.take(5)).isEmpty())
    }

    @Test
    fun `no more than so many from one outlet, and lifted stories first, saying why`() {
        val items = listOf(
            "Kitco" to item("Gold miners report output"),
            "Kitco" to item("Silver ETF holdings climb"),
            "Kitco" to item("Platinum deficit widens as bullion demand grows"),
            "Reuters" to item("Gold price slips as the Fed holds")
        )
        val s = Editions.sift(items, Rules(match = listOf("gold", "silver", "bullion"), lift = listOf("price")), perOutlet = 2)
        assertEquals(listOf("Reuters", "Kitco", "Kitco"), s.kept.map { it.outlet })
        assertEquals("headline: gold · lifted: price", s.kept[0].why)
        assertEquals("more than 2 from Kitco", s.left.single().why)
    }

    @Test
    fun `left-out titles are kept with their reason, within bounds`() {
        val items = (1..50).map { "AP" to item("Football result number $it") }
        val s = Editions.sift(items, Rules(match = listOf("gold")))
        assertTrue(s.kept.isEmpty())
        assertEquals(Editions.MAX_LEFT, s.left.size)
        assertEquals("no section word in the headline", s.left[0].why)
        assertTrue(s.left[0].url.startsWith("https://"))
    }

    @Test
    fun `a section's rules are kept within bounds in a plan`() {
        val text = """{"format":"slothexpress-plan","v":1,"sections":[
            {"name":"Venezuela","search":["Venezuela","Caracas"],"news":["es-419|VE|es-419","bad|xx|y","en-US|US|en"],
             "match":["Venezuela","venezolan*","ve*",""],"atLeast":9,"days":30,"perOutlet":-1,"to":"elsewhere","count":4},
            {"name":"Feeds only","sources":["https://example.org/feed.xml"]},
            {"name":"Nothing","match":["gold"]}
        ],"muteOutlets":["  Daily Rumour ","daily rumour"]}"""
        val p = Editions.parsePlan(text)
        assertEquals(listOf("Venezuela", "Feeds only"), p.sections.map { it.name })
        val ve = p.sections[0]
        assertEquals(listOf("es-419|VE|es-419", "en-US|US|en"), ve.news)
        assertEquals(listOf("Venezuela", "venezolan*"), ve.match)
        assertEquals(3, ve.atLeast)
        assertEquals(7, ve.days)
        assertEquals(0, ve.perOutlet)
        assertEquals("paper", ve.to)
        assertEquals(listOf("Daily Rumour"), p.muteOutlets)
        // A plan from before 1.17 reads as it did.
        assertEquals(EditionSection("Feeds only", listOf("https://example.org/feed.xml"), 5), p.sections[1])
    }

    @Test
    fun `a section to try is read like a plan's, and nothing else is`() {
        val t = Editions.parseTry("""{"format":"slothexpress-try","v":1,"ref":"s-1<>","section":{"name":"Markets","search":["gold"],"match":["gold"]},"mute":["football"]}""")
        assertEquals("s-1", t.ref)
        assertEquals("Markets", t.section.name)
        assertEquals(listOf("football"), t.mute)
        assertTrue(runCatching { Editions.parseTry("""{"format":"slothexpress-plan","v":1,"section":{"name":"x","search":["a"]}}""") }.isFailure)
        assertTrue(runCatching { Editions.parseTry("""{"format":"slothexpress-try","v":1,"section":{"name":"x"}}""") }.isFailure)
    }

    @Test
    fun `a round-up of several stories is never one story, whichever word matched`() {
        val roundups = listOf("week in review", "friday briefing", "revue de presse", "新闻速览").map(Sift::word)
        fun judgeR(title: String) = Sift.judge(FeedItem(title, "https://example.org/" + title.hashCode(), ""), "Reuters", metals, roundups = roundups)
        val digest = judgeR("The week in review: gold at a record, Venezuela votes, floods")
        assertFalse(digest.kept)
        assertEquals("a round-up: week in review", digest.why)
        assertEquals("a round-up: friday briefing", judgeR("Your Friday Briefing: gold, Gaza and the Ashes").why)
        assertEquals("a round-up: 新闻速览", judgeR("新闻速览：黄金创新高").why)
        assertEquals("a round-up: several stories in one headline", judgeR("Gold at a record; Venezuela votes; ECB holds").why)
        // One story keeps its place; without words (round-ups kept) a digest is judged as before.
        assertTrue(judgeR("Gold steadies near its record as traders weigh a Fed cut").kept)
        assertTrue(judge("The week in review: gold at a record, Venezuela votes").kept)
        assertNull(Sift.roundup("Pentagon briefing: officials say", roundups))
        // Sifting lists it under the section with why.
        val sf = Editions.sift(
            listOf("Reuters" to FeedItem("The week in review: gold at a record", "https://example.org/r", "")),
            metals, roundups = roundups
        )
        assertTrue(sf.kept.isEmpty())
        assertEquals("a round-up: week in review", sf.left.single().why)
    }
}
