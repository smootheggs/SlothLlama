package app.localmind.assistant

import app.localmind.assistant.domain.edition.EdSection
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionOut
import app.localmind.assistant.domain.edition.EditionPlan
import app.localmind.assistant.domain.edition.EditionSection
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.Grouping
import app.localmind.assistant.domain.edition.Roundups
import app.localmind.assistant.domain.edition.StoryRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.11: round-ups of several stories, and the golden set they're tuned on. */
class ExpressRoundupsUnitTests {

    private val words = Roundups.words(EditionSetup())

    /** Headlines that gather several stories: each must be found. */
    private val roundups = listOf(
        "The week in review: ECB holds, Venezuela votes, floods in Valencia",
        "Your Friday Briefing: Gaza talks, a Fed pause and the Ashes",
        "Thursday briefing: what we know about the budget, plus Venezuela's opposition",
        "Morning Briefing: Asia markets, Hong Kong's budget, and more",
        "Five things to start your day",
        "What you need to know today, December 18",
        "Weekly roundup: gold hits a record, Caracas protests, Apple earnings",
        "Round-up: the stories you might have missed this week",
        "The news quiz: how closely did you follow the week?",
        "Week ahead: Fed decision, China data and Nvidia earnings",
        "Stories of the week: from Caracas to Kyiv",
        "In brief: Venezuela, Germany's coalition and a new pope",
        "Wochenrückblick: Koalition, Venezuela und die EZB",
        "Nachrichten am Morgen – die News des Tages",
        "Die Lage am Morgen: Was heute wichtig ist",
        "Presseschau zur Wahl in Venezuela",
        "Revue de presse : la BCE, le Venezuela et la réforme des retraites",
        "L'essentiel de l'actu du 18 décembre",
        "Ce qu'il faut retenir de la semaine",
        "Resumen de noticias: Venezuela, la Fed y el oro",
        "Lo que tienes que saber hoy, 18 de diciembre",
        "Las claves del día: Maduro, la OTAN y el oro",
        "Rassegna stampa: le notizie del giorno",
        "Resumo da semana: Venezuela, Lula e o Fed",
        "新闻速览：委内瑞拉选举、美联储议息",
        "一周回顾｜香港预算案、黄金新高",
        "今日要聞：委內瑞拉、聯儲局",
        "今週のニュースまとめ",
        "Venezuela votes; ECB holds; gold at a record",
    )

    /** Single stories, some with a round-up-ish word: none may be taken for one. */
    private val oneStory = listOf(
        "Pentagon briefing: officials say strikes will continue",
        "White House briefing turns tense over Venezuela",
        "Bayer wins Roundup appeal in Missouri",
        "Police round up suspects after Caracas riot",
        "What to know about the ECB's decision on rates",
        "Things to know before you buy gold coins",
        "Lo que debes saber sobre la nueva ley de Venezuela",
        "Ce qu'il faut savoir sur la réforme des retraites",
        "Gold hits a record as the Fed signals a cut",
        "The week Venezuela's opposition took the streets",
        "Week of protests ends with a deal in Caracas",
        "Review: a sharp new production of Tosca",
        "In Brief, a short film about Hong Kong, wins at Berlin",
        "Fed holds rates; Powell signals patience",
        "联合早报：新加坡总理访问北京",
        "ECB's Lagarde: \"We are in a good place\"",
    )

    @Test
    fun `the golden set, every round-up found and no single story`() {
        val missed = roundups.filter { Roundups.find(it, words) == null }
        assertTrue("Missed: $missed", missed.isEmpty())
        val wrong = oneStory.filter { Roundups.find(it, words) != null }.map { it to Roundups.find(it, words) }
        assertTrue("Taken for round-ups: $wrong", wrong.isEmpty())
        // Several stories in one line, by its semicolons.
        assertEquals(Roundups.SEVERAL, Roundups.find("Venezuela votes; ECB holds; gold at a record", words))
        // Without words (round-ups kept), nothing is one.
        assertNull(Roundups.find("The week in review", emptyList()))
    }

    @Test
    fun `your own words count, and a built-in one can be switched off`() {
        val mine = EditionSetup(roundupAdded = listOf("Sunday long read"), roundupOff = listOf("news quiz"))
        val w = Roundups.words(mine)
        assertEquals("Sunday long read", Roundups.find("Sunday long read: inside the Caracas talks", w))
        assertNull(Roundups.find("The news quiz: how closely did you follow?", w))
        // Kept: nothing is sent or folded, but the words still mark them.
        val keep = mine.copy(roundups = Roundups.KEEP)
        assertTrue(Roundups.inEffect(keep).isEmpty())
        assertTrue(Roundups.planWith(keep).roundups.isEmpty())
        assertEquals(w, Roundups.inEffect(mine))
        // In bounds: an unknown choice, too many words, an unknown word switched off.
        val wild = Roundups.clean(EditionSetup(roundups = "maybe", roundupAdded = List(50) { "w$it" } + "  ", roundupOff = listOf("not a word")))
        assertEquals(Roundups.OUT, wild.roundups)
        assertEquals(Roundups.MAX_ADDED, wild.roundupAdded.size)
        assertTrue(wild.roundupOff.isEmpty())
        assertEquals(Roundups.MAX_ADDED, Editions.bounded(EditionSetup(roundupAdded = List(50) { "w$it" })).roundupAdded.size)
    }

    private fun st(title: String, url: String) = EdStory(title, url, "Outlet", at = 1)

    @Test
    fun `a round-up in a paper printed before folds away, and isn't shelved or joined`() {
        val digest = st("The week in review: ECB holds, Venezuela votes", "https://a.example/1")
        val story = st("Venezuela's opposition calls for a recount", "https://b.example/2")
        val plan = Roundups.planWith(EditionSetup())
        assertEquals("a round-up: week in review", StoryRules.leftOut(digest, null, plan))
        assertNull(StoryRules.leftOut(story, null, plan))
        // Kept: it stays.
        assertNull(StoryRules.leftOut(digest, null, Roundups.planWith(EditionSetup(roundups = Roundups.KEEP))))
        // Never given to the meaning model, so it never leads or joins a group.
        val e = EditionOut(id = "p", name = "Morning", made = 1, sections = listOf(EdSection("Venezuela", listOf(digest, story))))
        val texts = Grouping.toEmbed(e, words)
        assertEquals(listOf(Editions.storyKey(story)), texts.keys.toList())
        assertEquals(2, Grouping.toEmbed(e).size)
    }

    @Test
    fun `the Lobster gets the words only when it reads them, and only when they're left out`() {
        val setup = EditionSetup(plan = EditionPlan(sections = listOf(EditionSection(name = "Venezuela", sources = listOf("search: Venezuela")))))
        val withWords = Editions.planOrder(setup, now = false, at = 1, max = Editions.BIG_PLAN_CHARS, packs = true, roundups = true)!!
        assertTrue("\"roundups\"" in withWords && "week in review" in withWords)
        val older = Editions.planOrder(setup, now = false, at = 1, max = Editions.BIG_PLAN_CHARS, packs = true)!!
        assertFalse("\"roundups\"" in older)
        val kept = Editions.planOrder(setup.copy(roundups = Roundups.KEEP), now = false, at = 1, max = Editions.BIG_PLAN_CHARS, packs = true, roundups = true)!!
        assertFalse("\"roundups\"" in kept)
        // Every word fits what the Lobster keeps (240 words of up to 60 letters).
        assertTrue(Roundups.BUILT_IN.size + Roundups.MAX_ADDED <= 240)
        assertTrue(Roundups.BUILT_IN.all { it.length <= 60 })
        assertEquals(Roundups.BUILT_IN.size, Roundups.BUILT_IN.distinct().size)
        // A try judges as the paper does.
        val t = Editions.tryOrder(setup, setup.plan.sections[0], "ref", roundups = true)!!
        assertTrue("week in review" in t)
    }
}
