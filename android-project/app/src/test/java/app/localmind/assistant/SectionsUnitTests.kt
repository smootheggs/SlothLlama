package app.localmind.assistant

import app.localmind.assistant.domain.edition.EdLeft
import app.localmind.assistant.domain.edition.EdSection
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionPlan
import app.localmind.assistant.domain.edition.EditionSection
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.PlaceBook
import app.localmind.assistant.domain.edition.PlaceFacts
import app.localmind.assistant.domain.edition.SectionAbout
import app.localmind.assistant.domain.edition.Sections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 1.95: sections from anything, worked out into words the Lobster judges stories by. */
class SectionsUnitTests {

    private val ven = PlaceFacts(
        "VEN", "VE", "Venezuela", names = mapOf("es" to "Venezuela", "zh" to "委内瑞拉"), capital = "Caracas",
        cities = listOf("Maracaibo", "Valencia", "Barquisimeto", "Ciudad Guayana", "Mérida"),
        demonyms = mapOf("en" to listOf("Venezuelan", "Venezuelans"), "es" to listOf("venezolan*")),
        continent = "South America", subregion = "South America", pop = 28_000_000
    )
    private val col = PlaceFacts(
        "COL", "CO", "Colombia", names = mapOf("es" to "Colombia"), capital = "Bogotá",
        demonyms = mapOf("en" to listOf("Colombian", "Colombians"), "es" to listOf("colombian*")),
        continent = "South America", subregion = "South America", pop = 50_000_000
    )
    private val mex = PlaceFacts(
        "MEX", "MX", "Mexico", names = mapOf("es" to "México"), capital = "Mexico City", capitalNames = mapOf("es" to "Ciudad de México"),
        cities = listOf("Guadalajara", "Mérida"), continent = "North America", subregion = "Central America", pop = 127_000_000
    )
    private val esp = PlaceFacts("ESP", "ES", "Spain", names = mapOf("es" to "España"), capital = "Madrid", cities = listOf("Barcelona", "Valencia"), continent = "Europe", subregion = "Southern Europe", pop = 47_000_000)
    private val book = PlaceBook(
        listOf(ven, col, mex, esp),
        shared = mapOf("valencia" to listOf("VEN", "ESP"), "merida" to listOf("VEN", "MEX", "ESP"))
    )

    @Test
    fun `a country becomes its names, its people, its capital and its cities`() {
        val c = Sections.place(ven, setOf("en", "es"), book)
        assertEquals(listOf("Venezuela", "Caracas"), c.search)
        assertTrue(c.match.containsAll(listOf("Venezuela", "Venezuelan", "Venezuelans", "venezolan*", "Caracas", "Maracaibo", "Barquisimeto", "Ciudad Guayana")))
        // Valencia and Mérida are also places in Spain (and Mexico): left out, and said so.
        assertFalse("Valencia" in c.match)
        assertFalse("Mérida" in c.match)
        assertEquals("Valencia is left out: it's also a place in Spain. Add it back if you want it.", c.notes[0])
        assertTrue("Mexico" in c.notes[1])
        // In English only, no Spanish words.
        assertFalse("venezolan*" in Sections.place(ven, setOf("en"), book).match)
        // In Chinese, its Chinese name too.
        assertTrue("委内瑞拉" in Sections.place(ven, setOf("en", "zh"), book).match)
    }

    @Test
    fun `a region searches by its name and its biggest countries, and judges by all of them`() {
        val r = Sections.region("latam")!!
        val c = Sections.region(r, setOf("en", "es"), book)
        assertEquals(listOf("Latin America", "Caribbean", "América Latina", "Latinoamérica", "Caribe", "Mexico"), c.search.take(6))
        assertFalse(c.search.any { it.endsWith('*') })
        assertTrue(c.match.containsAll(listOf("Latin American*", "Venezuela", "venezolan*", "Colombia", "Bogotá", "Mexico", "Caracas")))
        // "México" is "Mexico" with an accent: accents are ignored, so it is there once.
        assertFalse("Spain" in c.match)
        assertTrue(Sections.regionsFor("latin").any { it.key == "latam" })
        assertTrue(Sections.regionsFor("sudam").any { it.key == "south-america" })
        assertTrue(Sections.regionsFor("x").isEmpty())
    }

    @Test
    fun `your own changes to the words survive when the place changes`() {
        val s = Sections.fromPlace(ven, book, "s-1", 4)
        assertEquals("Venezuela", s.name)
        assertEquals(listOf("es-419|VE|es-419"), s.news)
        assertTrue("venezolan*" in s.match)
        val tuned = Sections.recompile(s.copy(added = listOf("Valencia"), removed = listOf("Maracaibo")), book)
        assertTrue("Valencia" in tuned.match)
        assertFalse("Maracaibo" in tuned.match)
        // Add Colombia too: Valencia stays added, Maracaibo stays out.
        val both = Sections.recompile(tuned.copy(about = tuned.about + SectionAbout(SectionAbout.PLACE, "COL", "Colombia")), book)
        assertTrue(both.match.containsAll(listOf("Valencia", "Colombia", "colombian*")))
        assertFalse("Maracaibo" in both.match)
        assertEquals(listOf("Venezuela", "Caracas", "Colombia", "Bogotá", "Valencia"), both.search)
    }

    @Test
    fun `words are taken as typed, phrases whole`() {
        assertEquals(listOf("gold", "silver", "LBMA", "precious metals"), Sections.split("gold, silver OR LBMA; \"precious metals\""))
        val s = Sections.fromWords(listOf("F1", "Grand Prix", "f1", " "), "s-2", 3)
        assertEquals("F1, Grand Prix", s.name)
        assertEquals(listOf("F1", "Grand Prix"), s.match)
        assertEquals(SectionAbout.WORDS, s.about.single().kind)
    }

    @Test
    fun `the editions offered are the country's own, then English`() {
        assertEquals(listOf("es-419|VE|es-419", Sections.ENGLISH_US), Sections.editionsFor("VE"))
        assertEquals(listOf(Sections.ENGLISH_US), Sections.editionsFor("ZZ"))
        assertEquals(setOf("en", "es", "pt"), Sections.languages(listOf("es-419|MX|es-419", "pt-BR|BR|pt-419", "nonsense")))
        assertEquals("Spanish · Venezuela", Sections.editionLabel("es-419|VE|es-419"))
        // Every edition is plain codes, as the Lobster checks them.
        val code = Regex("^[a-z]{2,3}(-[A-Za-z0-9]{2,4})?\\|[A-Z]{2}\\|[a-z]{2,3}(-[A-Za-z0-9]{2,4})?$")
        assertTrue(Sections.EDITIONS.all { code.matches(it.spec) })
    }

    @Test
    fun `settings from before are brought up to date once`() {
        var n = 0
        val old = EditionSetup(
            plan = EditionPlan(
                sections = listOf(
                    EditionSection("World", listOf("https://feeds.bbci.co.uk/news/world/rss.xml"), 5),
                    EditionSection("Markets", listOf("search: gold OR silver OR LBMA"), 4),
                    EditionSection("Asia", listOf("search: Hong Kong OR China economy"), 3),
                    EditionSection("Racing", listOf("search: F1 OR \"Grand Prix\"", "https://example.org/f1.xml"), 2)
                )
            )
        )
        val up = Sections.upgrade(old, book) { "s-${++n}" }
        assertEquals(Sections.SHAPE, up.shape)
        val (world, markets, asia, racing) = up.plan.sections
        assertEquals(listOf("s-1", "s-2", "s-3", "s-4"), up.plan.sections.map { it.id })
        assertEquals(old.plan.sections[0].sources, world.sources)
        assertTrue(world.match.isEmpty())
        assertEquals("Markets", markets.name)
        assertEquals(4, markets.count)
        assertTrue(markets.sources.isEmpty())
        assertTrue("Gold Coast" in markets.never && "bullion" in markets.match)
        assertEquals(listOf("HKG", "CHN"), asia.about.map { it.key })
        assertEquals(3, asia.count)
        assertEquals(listOf("https://example.org/f1.xml"), racing.sources)
        assertEquals(listOf("F1", "Grand Prix"), racing.match)
        // Once only.
        assertEquals(up, Sections.upgrade(up, book) { "never" })
    }

    @Test
    fun `the plan sent leaves out what only the tablet needs, and an ended story`() {
        val s = Sections.fromPlace(ven, book, "s-1", 4).copy(added = listOf("Valencia"))
        val ended = Sections.fromWords(listOf("port strike"), "s-2", 3).copy(until = 100)
        val setup = EditionSetup(plan = EditionPlan(sections = listOf(s, ended)))
        val text = Editions.planOrder(setup, now = false, at = 200)!!
        assertTrue(text.startsWith("{\"format\":\"slothexpress-plan\",\"v\":1,"))
        assertTrue("venezolan*" in text)
        assertFalse("\"about\"" in text)
        assertFalse("\"added\"" in text)
        assertFalse("\"id\"" in text)
        assertFalse("port strike" in text)
        // Before it ends it goes.
        assertTrue("port strike" in Editions.planOrder(setup, now = false, at = 50)!!)
        // An older Lobster takes 4,000 characters at most.
        assertNull(Editions.planOrder(EditionSetup().copy(plan = EditionPlan(mute = List(600) { "word$it" })), false, 0, Editions.OLD_LOBSTER_PLAN_CHARS))
        val t = Editions.tryOrder(setup, s, "s-1")!!
        assertTrue(t.startsWith("{\"format\":\"slothexpress-try\",\"v\":1,"))
        assertTrue("\"ref\":\"s-1\"" in t && "\"section\":{" in t)
    }

    @Test
    fun `a try comes back within bounds`() {
        val text = """{"format":"slothexpress-try","v":1,"ref":"s-1<script>","name":"Venezuela\u0007","made":5,
            "stories":[{"title":"Caracas amplía el metro","url":"javascript:x","why":"headline: Caracas","paras":[{"t":"x"}]}],
            "left":[{"title":"Valencia estrena tranvía","why":"no section word in the headline","url":"http://x.org"}],"looked":18,"spare":2}"""
        val t = Editions.parseTry(text)
        assertEquals("s-1script", t.ref)
        assertEquals("Venezuela", t.name)
        assertEquals("", t.stories[0].url)
        assertTrue(t.stories[0].paras.isEmpty())
        assertEquals("headline: Caracas", t.stories[0].why)
        assertEquals("", t.left[0].url)
        assertEquals(2, t.spare)
        assertTrue(runCatching { Editions.parseTry("""{"format":"slothexpress-edition","v":1,"name":"x","made":1}""") }.isFailure)
    }

    @Test
    fun `a section says how it went, and offers to look further back`() {
        val story = EdStory("x")
        assertNull(Sections.health(EdSection("A", List(4) { story }, looked = 20, wanted = 4, days = 2)))
        val short = Sections.health(EdSection("A", List(3) { story }, looked = 20, wanted = 4, days = 2))!!
        assertEquals("3 of 4 found in 2 days", short.text)
        assertTrue(short.lookBack)
        assertFalse(Sections.health(EdSection("A", emptyList(), looked = 5, wanted = 4, days = 7))!!.lookBack)
        assertEquals("Nothing came from its sources this time", Sections.health(EdSection("A", emptyList(), looked = 0, wanted = 4))!!.text)
        // Papers from before 1.17 say nothing.
        assertNull(Sections.health(EdSection("A", emptyList())))
        val sec = EdSection("A", List(4) { story }, looked = 14, wanted = 4, folded = 1, left = List(9) { EdLeft("t") })
        assertEquals("4 kept · 9 left out · 1 folded in", Sections.tally(sec))
        assertNull(Sections.tally(EdSection("A", listOf(story))))
    }

    @Test
    fun `a section's row says what it's about`() {
        val s = Sections.fromPlace(ven, book, "s-1", 4).copy(sources = listOf("https://x.org/feed"), never = listOf("Gran Hermano"), to = "both")
        assertEquals("Venezuela · Spanish · 1 feed · never 1 · and Later", Sections.summary(s))
        assertNotNull(Sections.defaultStarters().firstOrNull { it.name == "Precious metals" })
    }

    @Test
    fun `every section gets a key of its own, and a feeds section shows its feeds`() {
        var n = 0
        val setup = EditionSetup(plan = EditionPlan(sections = listOf(
            EditionSection("A", listOf("https://feeds.bbci.co.uk/news/world/rss.xml"), id = "s-x"),
            EditionSection("B", id = "s-x"),
            EditionSection("C")
        )))
        val ids = Sections.withIds(setup) { "s-${++n}" }.plan.sections.map { it.id }
        assertEquals(listOf("s-x", "s-1", "s-2"), ids)
        assertEquals("bbci.co.uk", Sections.summary(setup.plan.sections[0]))
    }

    @Test
    fun `the Lobster's version decides what it can take`() {
        assertTrue(Editions.lobsterAtLeast("1.17.0", 1, 17))
        assertTrue(Editions.lobsterAtLeast("1.18", 1, 17))
        assertTrue(Editions.lobsterAtLeast("2.0.1", 1, 17))
        assertFalse(Editions.lobsterAtLeast("1.16.1", 1, 17))
        assertTrue(Editions.lobsterAtLeast(null, 1, 17))
        assertTrue(Editions.lobsterAtLeast("dev", 1, 17))
    }

    // --- with the Atlas's own data ---

    private val real by lazy {
        val dir = File("src/main/assets/atlas")
        app.localmind.assistant.domain.edition.PlaceBooks.build(
            app.localmind.assistant.domain.atlas.AtlasFiles.countries(File(dir, "countries.json").readText()),
            app.localmind.assistant.domain.atlas.AtlasFiles.places(File(dir, "places.json").readText()),
            app.localmind.assistant.domain.atlas.AtlasFiles.subdivisions(File(dir, "subdivisions.json").readText()),
            app.localmind.assistant.domain.edition.PlaceBooks.demonyms(File(dir, "demonyms.json").readText())
        )
    }

    @Test
    fun `Venezuela from the Atlas, in Spanish and English`() {
        val s = Sections.fromPlace(real.byA3.getValue("VEN"), real, "s-1", 4)
        assertTrue(s.match.containsAll(listOf("Venezuela", "Venezuelan", "venezolan*", "Caracas", "Maracaibo")))
        assertFalse("Valencia" in s.match)
        val notes = Sections.compile(s, real).notes
        assertTrue(notes.any { it.startsWith("Valencia is left out") && "Spain" in it })
        assertEquals(listOf("Venezuela", "Caracas"), s.search)
    }

    @Test
    fun `Latin America from the Atlas fits a plan easily`() {
        val r = Sections.fromRegion(Sections.region("latam")!!, real, "s-2", 5)
        assertTrue(r.match.containsAll(listOf("Brazil", "Brazilian", "Mexico", "Venezuela", "Cuba", "Latin America")))
        assertFalse("Spain" in r.match)
        assertTrue(r.search.size <= 12)
        val text = Editions.planOrder(EditionSetup(plan = EditionPlan(sections = listOf(r))), false, 0)!!
        assertTrue(text.length < 6_000)
    }

    @Test
    fun `every country's words are words the Lobster takes`() {
        val rule = Regex("^[\\p{L}\\p{N}][\\p{L}\\p{N}\\p{M} '’.&-]*\\*?$")
        val bad = real.places.flatMap { f -> Sections.place(f, setOf("en", "es", "fr"), real).match }.filterNot { rule.matches(it) }
        assertTrue("Not plain words: ${bad.take(10)}", bad.size <= real.places.size / 50)
    }

    @Test
    fun `a new reader's default settings come out whole`() {
        var n = 0
        val up = Sections.upgrade(EditionSetup(), real) { "s-${++n}" }
        val (world, markets, hk, tech) = up.plan.sections
        assertTrue(world.match.isEmpty() && tech.match.isEmpty())
        assertTrue("bullion" in markets.match && "Gold Coast" in markets.never)
        assertTrue(hk.match.containsAll(listOf("Hong Kong", "China", "Chinese", "Beijing")))
        assertEquals(listOf("Hong Kong", "China", "Beijing"), hk.search.take(3).let { s -> s.filter { it in listOf("Hong Kong", "China", "Beijing") } })
        assertTrue(up.starters.any { it.name == "Latin America" })
        assertNotNull(Editions.planOrder(up, false, 0))
    }
}
