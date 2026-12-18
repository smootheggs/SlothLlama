package app.localmind.assistant

import app.localmind.assistant.domain.edition.Coverages
import app.localmind.assistant.domain.edition.EdPara
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.OutletNote
import app.localmind.assistant.domain.edition.Outlets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.7: every outlet's article with a story, and how widely it was carried. */
class ExpressCoverageUnitTests {

    private fun paper(top: String) = """{"format":"slothexpress-edition","v":1,"id":"p1","name":"Morning","made":1,
        "top":[$top],"sections":[{"name":"World","stories":[{"title":"Plain story","url":"https://x.example/1","outlet":"BBC"}]}]}"""

    private val ecb = """{"title":"ECB holds rates at 2%","url":"https://www.reuters.com/a","outlet":"Reuters","outlets":4,
        "also":["Handelsblatt","Le Monde","Unknown Weekly"],
        "articles":[
          {"title":"EZB lässt Zinsen unverändert","url":"https://www.handelsblatt.com/b","outlet":"Handelsblatt","paras":[{"t":"Die EZB hat die Zinsen am Donnerstag unverändert gelassen und hielt sich alle Optionen offen."}]},
          {"title":"La BCE maintient ses taux","url":"https://www.lemonde.fr/c","outlet":"Le Monde","pageOnly":"a paywall","pic":"AAAA",
           "articles":[{"title":"nested","url":"https://n.example/n"}]},
          {"title":"ECB pause","url":"javascript:alert(1)","outlet":"Unknown Weekly"},
          {"title":"","url":"https://empty.example/e","outlet":"Nobody"}
        ]}"""

    @Test
    fun `a story's articles arrive bounded, with https links, no pictures and none of their own`() {
        val e = Editions.parse(paper(ecb))
        val st = e.top.single()
        assertEquals(listOf("Handelsblatt", "Le Monde", "Unknown Weekly"), st.articles.map { it.outlet })
        assertEquals("", st.articles[1].pic)
        assertTrue(st.articles[1].articles.isEmpty())
        assertEquals("a paywall", st.articles[1].pageOnly)
        assertEquals("", st.articles[2].url)
        assertTrue(Editions.hasClean(st.articles[0]))
        // The section's story has none, as before.
        assertTrue(e.sections.single().stories.single().articles.isEmpty())
        // Too many are cut to what the Lobster sends at most.
        val many = (1..40).joinToString(",") { """{"title":"t$it","url":"https://m.example/$it","outlet":"O$it"}""" }
        assertEquals(Editions.MAX_ARTICLES, Editions.parse(paper("""{"title":"Big","url":"https://b.example/","articles":[$many]}""")).top.single().articles.size)
    }

    @Test
    fun `an article is found by its key and its link, for the reader and Later`() {
        val e = Editions.parse(paper(ecb))
        val article = e.top.single().articles[0]
        assertEquals(article, Editions.findByKey(e, Editions.storyKey(article)))
        assertEquals(article, Editions.findNews(e, "https://www.handelsblatt.com/b"))
        assertEquals("Plain story", Editions.findByKey(e, "https://x.example/1")?.title)
        assertNull(Editions.findByKey(e, "nothing"))
        // Articles aren't stories of the paper: counts and unread stay as they were.
        assertEquals(2, Editions.news(e).size)
    }

    @Test
    fun `coverage counts outlets, and countries and languages the outlet table knows`() {
        val e = Editions.parse(paper(ecb))
        val st = e.top.single()
        val c = Coverages.of(st, EditionSetup())
        assertEquals(4, c.outlets)
        assertEquals(listOf("France" to 1, "Germany" to 1, "United Kingdom" to 1), c.countries)
        assertEquals(listOf("en", "de", "fr"), c.langs)
        assertEquals(1, c.unknown)
        assertEquals("4 outlets · 3 countries · 3 languages", c.line)
        // Noting the unknown outlet counts its country.
        val noted = Outlets.save(EditionSetup(), OutletNote("Unknown Weekly", "Germany", "de"), tapClean = true, muted = false)
        val c2 = Coverages.of(st, noted)
        assertEquals("Germany" to 2, c2.countries.first())
        assertEquals(0, c2.unknown)
        assertEquals("", Coverages.of(EdStory("Alone", outlet = "BBC"), EditionSetup()).line)
    }

    @Test
    fun `a story's sources are itself first, then its articles, each saying what can be read`() {
        val st = Editions.parse(paper(ecb)).top.single()
        val src = Coverages.sources(st)
        assertEquals(listOf("Reuters", "Handelsblatt", "Le Monde", "Unknown Weekly"), src.map { it.outlet })
        assertTrue(src.first().articles.isEmpty())
        assertEquals("read in full · 1 min", Coverages.reading(src[1], 1))
        assertEquals("page only: a paywall", Coverages.reading(src[2], 0))
        assertEquals("headline only", Coverages.reading(src[3], 0))
        assertEquals("headline and link", Coverages.reading(src[0], 0))
        assertEquals("headline and link", Coverages.reading(EdStory("x", url = "https://a.example", paras = emptyList<EdPara>()), 0))
    }

    @Test
    fun `the small print can leave the outlet count to the coverage line`() {
        val st = EdStory("x", outlet = "BBC", outlets = 5)
        assertTrue("5 outlets" in Editions.smallPrint(st, 0))
        assertTrue("outlets" !in Editions.smallPrint(st, 0, outlets = false))
    }
}
