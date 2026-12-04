package app.localmind.assistant

import app.localmind.assistant.domain.wiki.WikiAnswer
import app.localmind.assistant.domain.wiki.WikiHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.0: which articles a chat question is about, and what in them answers it. */
class WikiAnswerUnitTests {

    /** As Kiwix keeps a country's page: an infobox with sub-rows, an opening, sections. */
    private val venezuela = """
        <html><head><title>Venezuela</title></head><body><h1>Venezuela</h1>
        <div id="mw-content-text">
          <table class="infobox ib-country"><tr><th colspan="2">Bolivarian Republic of Venezuela</th></tr>
            <tr><th class="infobox-label">Capital</th><td class="infobox-data"><a href="./Caracas">Caracas</a></td></tr>
            <tr><th class="infobox-label">Official languages</th><td>Spanish</td></tr>
            <tr><th class="infobox-label">Demonym(s)</th><td>Venezuelan</td></tr>
            <tr><th class="infobox-label">Religion</th><td>Christianity</td></tr>
            <tr><th class="infobox-label">Ethnic groups</th><td>Mestizo, White</td></tr>
            <tr><th class="infobox-label">Currency</th><td>Bolívar</td></tr>
            <tr><th class="infobox-label">Area</th><td>916,445 km2</td></tr>
            <tr><th class="infobox-label"><a href="./Government">Government</a></th><td>Federal presidential republic</td></tr>
            <tr><th class="infobox-label">• President</th><td>Nicolás Maduro</td></tr>
          </table>
          <p>Venezuela, officially the Bolivarian Republic of Venezuela, is a country on the northern coast of South America, bordered by Colombia to the west.</p>
          <h2 id="History">History</h2>
          <p>Spain colonised the region in 1522. Venezuela became independent in 1821 as part of Gran Colombia.</p>
          <h2 id="Politics">Politics and government</h2>
          <p>The president is elected for six years and leads the executive. The National Assembly is the unicameral legislature.</p>
          <h2 id="Cuisine">Cuisine</h2>
          <p>Arepas are eaten every day.</p>
          <h2 id="References">References</h2><ol><li>A source</li></ol>
        </div></body></html>
    """.trimIndent()

    private val government = """
        <html><body><h1>Government</h1><div id="mw-content-text">
          <p>A government is the system or group of people governing an organized community, generally a state.</p>
          <h2>Types</h2><p>Democracy, monarchy and oligarchy are among the forms of government.</p>
        </div></body></html>
    """.trimIndent()

    private val mercury = """
        <html><body><h1>Mercury</h1><div id="mw-content-text">
          <p>Mercury may refer to: Mercury (planet), Mercury (element), Mercury (mythology).</p>
        </div></body></html>
    """.trimIndent()

    @Test
    fun `the name in a question is tried as a title before its other words`() {
        val spans = WikiAnswer.spans("Look up the kind of government the country of Venezuela has")
        val first = spans.first { "Venezuela" in it.titles }
        assertTrue(first.named)
        // Names come first; the generic "government" is tried, but after them.
        assertTrue(spans.indexOf(first) < spans.indexOfFirst { it.titles.first() == "government" })
        // Nothing starting or ending in a small or question word.
        assertFalse(spans.any { s -> s.titles.first().let { it.startsWith("the ") || it.endsWith(" has") || it.startsWith("kind") } })
    }

    @Test
    fun `Wikipedia itself and the question's opening word are never the article`() {
        val spans = WikiAnswer.spans("According to Wikipedia what is the kind of government in Venezuela?")
        assertFalse(spans.any { it.titles.any { t -> t.equals("Wikipedia", true) || t.equals("According", true) } })
        assertTrue(spans.first().named)
    }

    @Test
    fun `a title typed in lower case is tried as Wikipedia writes it`() {
        assertTrue("United States" in WikiAnswer.titlesFor("united states"))
        assertTrue("Gulf of Mexico" in WikiAnswer.titlesFor("gulf of mexico"))
        assertTrue("Venezuela" in WikiAnswer.titlesFor("venezuela"))
        assertTrue("NATO" in WikiAnswer.titlesFor("NATO"))
        assertTrue(WikiAnswer.spans("what is the population of the united states").any { "United States" in it.titles })
    }

    @Test
    fun `a Chinese question gives the name and leaves the particles`() {
        val spans = WikiAnswer.spans("委内瑞拉的政府是什么")
        assertTrue(spans.any { it.titles == listOf("委内瑞拉") })
        assertFalse(spans.any { it.titles.first().startsWith("的") || it.titles.first().endsWith("的") })
        assertEquals(listOf("政府"), WikiAnswer.aspects("委内瑞拉的政府是什么", "委内瑞拉"))
    }

    @Test
    fun `what is wanted is the question less the article's own name`() {
        assertEquals(listOf("government"), WikiAnswer.aspects("According to Wikipedia what is the kind of government in Venezuela?", "Venezuela"))
        assertEquals(listOf("capital", "venezuela"), WikiAnswer.aspects("What's the capital of Venezuela's?"))
    }

    @Test
    fun `the article that covers the question outranks a generic one`() {
        val aspects = { title: String -> WikiAnswer.aspects("Look up the kind of government the country of Venezuela has", title) }
        val v = WikiAnswer.score(WikiAnswer.glance(venezuela), aspects("Venezuela"), named = true, exact = true, spanWords = 1, textRank = -1)
        val g = WikiAnswer.score(WikiAnswer.glance(government), aspects("Government"), named = false, exact = true, spanWords = 1, textRank = 0)
        assertTrue("Venezuela $v vs Government $g", v > g)
        // Government is a label in Venezuela's infobox: it counts most.
        assertEquals(3, WikiAnswer.coverage(WikiAnswer.glance(venezuela), listOf("government")))
    }

    @Test
    fun `a list of meanings is seen for what it is`() {
        assertTrue(WikiAnswer.glance(mercury).disambiguation)
        assertFalse(WikiAnswer.glance(venezuela).disambiguation)
    }

    @Test
    fun `the passage leads with the fact that answers, then the opening and the section about it`() {
        val article = WikiHtml.article(venezuela, "Venezuela", "Venezuela", maxFacts = 80)
        val text = WikiAnswer.passage(article, listOf("government"), 300)
        assertTrue(text, text.startsWith("Facts: Government: Federal presidential republic."))
        assertTrue(text.contains("officially the Bolivarian Republic"))
        assertTrue(text.contains("(Politics and government) The president is elected"))
        assertFalse(text.contains("Arepas"))
        assertFalse(text.contains("]("))
        // The bullet of a sub-row is gone.
        assertTrue(article.facts.any { it.label == "President" })
    }

    @Test
    fun `with nothing particular asked, the first facts and the opening`() {
        val article = WikiHtml.article(venezuela, "Venezuela", "Venezuela", maxFacts = 80)
        val text = WikiAnswer.passage(article, emptyList(), 300)
        assertTrue(text.startsWith("Facts: Capital: Caracas."))
        assertTrue(text.contains("northern coast of South America"))
    }

    @Test
    fun `a long passage keeps to its budget`() {
        val long = venezuela.replace("<p>Arepas are eaten every day.</p>", "<p>" + "The government cooks arepas. ".repeat(400) + "</p>")
        val text = WikiAnswer.passage(WikiHtml.article(long, "V", "V", maxFacts = 80), listOf("government"), 300)
        assertTrue(WikiAnswer.tokens(text) <= 340)
    }

    @Test
    fun `words match by their stem and across accents`() {
        assertTrue(WikiAnswer.has("Forms of governments", "government"))
        assertTrue(WikiAnswer.has("Simón Bolívar", "bolivar"))
        assertFalse(WikiAnswer.has("The Count of Monte Cristo", "country"))
        assertTrue(WikiAnswer.has("中华人民共和国政府", "政府"))
    }
}
