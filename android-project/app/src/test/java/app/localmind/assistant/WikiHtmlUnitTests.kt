package app.localmind.assistant

import app.localmind.assistant.domain.wiki.WikiHtml
import app.localmind.assistant.domain.wiki.WikiNames
import app.localmind.assistant.domain.wiki.WikiPaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.99: a Kiwix article made readable, its links kept inside the file. */
class WikiHtmlUnitTests {

    private val page = """
        <html><head><title>Caracas</title><script>alert(1)</script></head><body>
        <h1>Caracas</h1>
        <div id="mw-content-text">
          <table class="infobox"><tr><th colspan="2">Caracas</th></tr>
            <tr><th>Country</th><td><a href="./Venezuela">Venezuela</a></td></tr>
            <tr><th>Founded</th><td>25 July 1567</td></tr></table>
          <p class="hatnote">For other uses, see Caracas (disambiguation).</p>
          <p><b>Caracas</b> is the capital of <a href="./Venezuela">Venezuela</a><sup class="reference">[1]</sup>,
             in a valley of the <a href="Venezuelan_Coastal_Range" title="x">Coastal Range</a>.
             See <a href="https://www.caracas.gob.ve/">its site</a> or <a href="javascript:steal()">this</a>
             and <a href="#History">below</a> and <a href="./Bol%C3%ADvar_(currency)">the bolívar</a>.</p>
          <details><summary><h2 id="History">History <span class="mw-editsection">[edit]</span></h2></summary>
            <p>Founded in 1567 by <a href="./Diego_de_Losada">Diego de Losada</a>, the city grew.</p>
            <h3>Colonial era</h3><ul><li>One<ul><li>One a</li></ul></li><li>Two</li></ul>
          </details>
          <details><summary><h2>References</h2></summary><h3>Citations</h3><ol><li>A source</li></ol></details>
          <details><summary><h2>Geography</h2></summary><p>About 900 m above the sea, on a plain.</p></details>
          <div class="navbox">Navigation stuff</div>
        </div></body></html>
    """.trimIndent()

    @Test
    fun `an article reads as headings, paragraphs, lists and facts`() {
        val a = WikiHtml.article(page, "Caracas", "fallback")
        assertEquals("Caracas", a.title)
        assertEquals(listOf("Country" to "Venezuela", "Founded" to "25 July 1567"), a.facts.map { it.label to it.value })
        assertTrue(a.markdown.startsWith("## At a glance\n\n- **Country**: Venezuela\n"))
        assertEquals(listOf("History", "Colonial era", "Geography"), a.headings)
        val md = a.markdown
        assertTrue(md.contains("**Caracas** is the capital of [Venezuela](wiki:Venezuela), in a valley of the [Coastal Range](wiki:Venezuelan_Coastal_Range)."))
        assertTrue(md.contains("[its site](https://www.caracas.gob.ve/)"))
        assertTrue(md.contains("or this and below and [the bolívar](wiki:Bolívar_%28currency%29)."))
        assertTrue(md.contains("- One · One a\n- Two"))
        assertTrue(md.contains("## Geography"))
        assertFalse(md.contains("alert") || md.contains("[1]") || md.contains("[edit]") || md.contains("Navigation stuff"))
        assertFalse(md.contains("A source") || md.contains("References") || md.contains("Citations") || md.contains("For other uses"))
        assertTrue(a.lead.startsWith("Caracas is the capital of Venezuela"))
    }

    @Test
    fun `links resolve inside the file and nothing else gets through`() {
        assertEquals("wiki:Petare", WikiPaths.link("Caracas", "./Petare#History"))
        assertEquals("wiki:A/Petare", WikiPaths.link("A/Caracas", "Petare"))
        assertEquals("wiki:Petare", WikiPaths.link("A/Caracas", "../Petare"))
        assertEquals("wiki:El%20Ávila", WikiPaths.link("Caracas", "El%20%C3%81vila"))
        assertEquals("El Ávila", WikiPaths.pathOf(WikiPaths.link("Caracas", "El_%C3%81vila".replace('_', ' '))!!))
        assertEquals("https://en.wikipedia.org/x", WikiPaths.link("Caracas", "//en.wikipedia.org/x"))
        assertNull(WikiPaths.link("Caracas", "javascript:steal()"))
        assertNull(WikiPaths.link("Caracas", "data:text/html,hi"))
        assertNull(WikiPaths.link("Caracas", "#History"))
        assertNull(WikiPaths.pathOf("https://example.com"))
        assertEquals("名字", WikiPaths.decode("%E5%90%8D%E5%AD%97"))
        assertEquals("100%", WikiPaths.decode("100%"))
        assertEquals("🦥 sloth", WikiPaths.decode("🦥%20sloth"))
    }

    @Test
    fun `snippets keep their bold words, and files say their language`() {
        val (text, bold) = WikiHtml.snippet("  …holds its <b>gold reserves</b> at the bank… ")
        assertEquals("…holds its gold reserves at the bank…", text)
        assertEquals("gold reserves", text.substring(bold.single()))
        assertEquals("en", WikiNames.lang("wikipedia_en_all_mini_2026-09.zim"))
        assertEquals("yue", WikiNames.lang("wikipedia_yue_all_nopic_2026-09.zim"))
        assertNull(WikiNames.lang("wiktionary_en_all_2026.zim"))
        assertEquals("Wikipedia · Español · mini", WikiNames.meta("wikipedia_es_all_mini_2026-10.zim", ""))
        assertEquals("https://en.wikipedia.org/wiki/Bolívar_%28currency%29", WikiNames.onlineUrl("wikipedia_en_all_mini_2026-09.zim", "Bolívar (currency)"))
        assertEquals("Caracas", WikiHtml.lead("<p>Short.</p><p>Caracas is the capital and largest city of Venezuela, in a valley.</p>").substringBefore(' '))
    }
}
