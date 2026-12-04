package app.localmind.assistant

import app.localmind.assistant.domain.search.SearchHit
import app.localmind.assistant.domain.search.SearchKind
import app.localmind.assistant.domain.search.SearchRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** (1.86) One search across the app. */
class SearchUnitTests {

    @Test
    fun foldingIgnoresCaseAndAccentsAndKeepsLength() {
        assertEquals("cafe creme", SearchRules.fold("Café Crème"))
        assertEquals("Café Crème".length, SearchRules.fold("Café Crème").length)
        assertEquals("我吃饱了", SearchRules.fold("我吃饱了"))
        assertEquals("bao", SearchRules.fold("bǎo"))
    }

    @Test
    fun theQuerysWordsComeOnceWithoutPunctuation() {
        assertEquals(listOf("wealth", "nations"), SearchRules.words("  Wealth, nations? wealth "))
        assertEquals(listOf("饱"), SearchRules.words("饱"))
        assertTrue(SearchRules.words("   ").isEmpty())
    }

    @Test
    fun everyWordMustBeSomewhere() {
        val w = SearchRules.words("smith butcher")
        assertTrue(SearchRules.matches(w, "The Wealth of Nations", "Adam Smith on the butcher"))
        assertFalse(SearchRules.matches(w, "The Wealth of Nations", "the brewer"))
        assertFalse(SearchRules.matches(emptyList(), "anything"))
    }

    @Test
    fun theTitleCountsMostAndTheWholeQueryMore() {
        val exact = SearchRules.score("Meditations", "", "meditations")
        val starts = SearchRules.score("Meditations on First Philosophy", "", "meditations")
        val inside = SearchRules.score("My meditations", "", "meditations")
        val body = SearchRules.score("Notes", "on meditations", "meditations")
        assertTrue(exact > starts && starts > inside && inside > body && body > 0)
        assertEquals(0, SearchRules.score("Notes", "nothing", "meditations"))
    }

    @Test
    fun aSnippetCentresOnTheMatchAndMarksTheCuts() {
        val text = "It is not from the benevolence of the butcher, the brewer, or the baker, that we expect our dinner, " +
            "but from their regard to their own interest. We address ourselves, not to their humanity but to their self-love, " +
            "and never talk to them of our own necessities but of their advantages."
        val s = SearchRules.snippet(text, SearchRules.words("humanity"), width = 60)
        assertTrue(s, s.startsWith("…") && s.endsWith("…"))
        assertTrue(s, "humanity" in s)
        assertTrue(s.length <= 62)
        assertEquals("Short line", SearchRules.snippet("Short\n  line", listOf("line")))
    }

    @Test
    fun groupsComeInOrderRankedNewestBreakingTies() {
        val hits = listOf(
            SearchHit(SearchKind.CHAT, "c1", "a", score = 10, time = 1),
            SearchHit(SearchKind.NOTE, "n1", "b", score = 10, time = 1),
            SearchHit(SearchKind.NOTE, "n2", "c", score = 10, time = 5),
            SearchHit(SearchKind.NOTE, "n3", "d", score = 40, time = 0)
        )
        val g = SearchRules.grouped(hits)
        assertEquals(listOf(SearchKind.NOTE, SearchKind.CHAT), g.map { it.first })
        assertEquals(listOf("n3", "n2", "n1"), g.first().second.map { it.id })
    }

    @Test
    fun recentSearchesKeepTheNewestOnce() {
        val r = SearchRules.remember(listOf("smith", "饱", "atlas"), "Smith ")
        assertEquals(listOf("Smith", "饱", "atlas"), r)
        assertEquals(2, SearchRules.remember(listOf("a", "b", "c"), "d", max = 2).size)
        assertEquals(listOf("a"), SearchRules.remember(listOf("a"), "  "))
    }
}
