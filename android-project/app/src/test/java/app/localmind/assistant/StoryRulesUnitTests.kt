package app.localmind.assistant

import app.localmind.assistant.domain.edition.EdPara
import app.localmind.assistant.domain.edition.EdSection
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionOut
import app.localmind.assistant.domain.edition.EditionPlan
import app.localmind.assistant.domain.edition.EditionSection
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.SectionAbout
import app.localmind.assistant.domain.edition.Sections
import app.localmind.assistant.domain.edition.StoryRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

/** 1.97: Later per section, rules that fold stories away, Not for this section, Follow this story. */
class StoryRulesUnitTests {

    private val markets = EditionSection("Markets", match = listOf("gold", "silver", "bullion", "LBMA"), never = listOf("Gold Cup"))
    private val coast = EdStory("Gold Coast council approves the next light-rail stage", "https://abc.net.au/news/gold-coast", "ABC News")

    @Test
    fun `words match whole, folded, with stems and phrases`() {
        assertTrue(StoryRules.Word("gold").inText(StoryRules.fold("GOLD steadies")))
        assertFalse(StoryRules.Word("gold").inText(StoryRules.fold("Goldman Sachs")))
        assertTrue(StoryRules.Word("venezolan*").inText(StoryRules.fold("Cacao venezolano")))
        assertTrue(StoryRules.Word("Gold Coast").inText(StoryRules.fold("Gold  Coast council")))
        assertTrue(StoryRules.Word("Bogotá").inText(StoryRules.fold("bogota decide")))
        assertTrue(StoryRules.Word("黄金").inText("今日黄金价格"))
    }

    @Test
    fun `a new rule folds a printed story away, with why`() {
        val plan = EditionPlan(sections = listOf(markets), mute = listOf("Bitcoin"), muteOutlets = listOf("Daily Rumour"))
        assertNull(StoryRules.leftOut(coast, markets, plan))
        assertEquals("never: Gold Coast", StoryRules.leftOut(coast, markets.copy(never = listOf("Gold Coast")), plan))
        assertEquals("you left out ABC News", StoryRules.leftOut(coast, markets.copy(neverFrom = listOf("abc news")), plan))
        assertEquals("muted: Bitcoin", StoryRules.leftOut(EdStory("Bitcoin and gold both rise"), markets, plan))
        assertEquals("you left out Daily Rumour", StoryRules.leftOut(EdStory("Gold!", outlet = "Daily Rumour"), null, plan))
    }

    @Test
    fun `not for this section offers the place, never the section's own word`() {
        val l = StoryRules.lessLike(coast, markets)
        assertEquals(listOf("Gold Coast"), l.phrases)
        assertEquals(listOf("gold"), l.held)
        assertEquals(listOf("council", "approves", "light-rail", "stage"), l.words)
        assertEquals("ABC News", l.outlet)
        // Top stories have no section: every word is offered.
        assertTrue("Gold" in StoryRules.lessLike(coast, null).words)
    }

    @Test
    fun `leaving out adds to the section or the paper, once each`() {
        val s = StoryRules.leaveOut(markets, listOf("Gold Coast", "gold coast"), "ABC News")
        assertEquals(listOf("Gold Cup", "Gold Coast"), s.never)
        assertEquals(listOf("ABC News"), s.neverFrom)
        val p = StoryRules.leaveOut(EditionPlan(muteOutlets = listOf("abc news")), listOf("council"), "ABC News")
        assertEquals(listOf("council"), p.mute)
        assertEquals(listOf("abc news"), p.muteOutlets)
    }

    private fun clean(title: String, url: String) = EdStory(title, url, "Reuters", paras = listOf(EdPara("Text of $title")))

    @Test
    fun `later takes later and both sections, and their stories that went to the top`() {
        val plan = EditionPlan(sections = listOf(
            EditionSection("Long reads", to = "later"),
            EditionSection("Tech", to = "both"),
            markets
        ))
        val top = clean("Chips race heats up", "https://example.com/chips")
        val e = EditionOut(
            id = "e1", name = "Morning", made = 1,
            top = listOf(top, clean("Gold record", "https://example.com/gold")),
            sections = listOf(
                EdSection("Long reads", listOf(clean("A long read", "https://example.com/long"))),
                EdSection("Tech", listOf(clean("Phones", "https://example.com/phones")), inTop = listOf("https://example.com/chips")),
                EdSection("Markets", listOf(clean("Silver", "https://example.com/silver"))),
                EdSection("Renamed since", listOf(clean("Orphan", "https://example.com/orphan")))
            )
        )
        assertEquals(listOf("A long read", "Phones", "Chips race heats up"), StoryRules.forLater(e, plan).map { it.title })
    }

    @Test
    fun `later keeps clean stories, fetches a few, and leaves pages it can't read`() {
        val stories = listOf(
            clean("Clean", "https://a.com/1"),
            EdStory("Not read yet", "https://b.com/2"),
            EdStory("Google link", "https://news.google.com/rss/articles/abc"),
            EdStory("Paywalled", "https://c.com/3", pageOnly = "The page wants a subscription"),
            EdStory("Known", "https://d.com/4"),
            EdStory("No link")
        ) + (5..9).map { EdStory("More $it", "https://e.com/$it") }
        val plan = StoryRules.laterPlan(stories, known = { it == "https://d.com/4" })
        assertEquals(listOf("Clean"), plan.keep.map { it.title })
        assertEquals(listOf("Not read yet", "More 5", "More 6", "More 7"), plan.fetch.map { it.title })
        assertEquals(listOf("Google link", "Paywalled", "More 8", "More 9"), plan.skip.map { it.title })
        assertFalse(StoryRules.fetchable(EdStory("plain", "http://a.com/x")))
    }

    @Test
    fun `follow picks the rarer words and lasts a week`() {
        val others = listOf(
            "Trump says tariffs will rise", "Trump meets Xi", "Trump and Congress on the budget",
            "Rotterdam port strike enters its third day", "Gold steadies", "Oil falls"
        )
        val title = "Trump warns Rotterdam dockworkers as port strike spreads"
        val words = StoryRules.rareWords(title, others)
        assertFalse("Trump" in words)
        assertEquals(StoryRules.FOLLOW_WORDS, words.size)
        assertEquals("dockworkers", words.first().lowercase())
        val now = 1_000_000L
        val s = StoryRules.follow(EdStory(title), others, listOf("en-GB|GB|en"), "s-follow01", now)!!
        assertEquals(2, s.atLeast)
        assertEquals(now + 7 * 86_400_000L, s.until)
        assertEquals(SectionAbout.STORY, s.about.single().kind)
        assertTrue(s.name.length <= 40 && s.name.startsWith("Following: "))
        assertEquals(listOf("en-GB|GB|en"), s.news)
        assertNull(StoryRules.follow(EdStory("Trump speaks"), others, emptyList(), "s-x", now))
    }

    @Test
    fun `a followed story folds away when its week is over`() {
        val follow = EditionSection("Following: the strike", until = 5_000)
        val setup = EditionSetup(plan = EditionPlan(sections = listOf(markets, follow)))
        assertNull(StoryRules.expire(setup, 4_999))
        val after = StoryRules.expire(setup, 5_000)!!
        assertEquals(listOf("Markets"), after.plan.sections.map { it.name })
        assertEquals(5_000L, after.changedAt)
        assertTrue(Sections.summary(follow.copy(until = 1_765_324_800_000L), ZoneOffset.UTC).endsWith("folds away on 10 December"))
        assertTrue(StoryRules.following(EditionPlan(sections = listOf(follow.copy(about = listOf(SectionAbout(SectionAbout.STORY, label = "Port strike")))) ), EdStory("Port strike ")))
    }
}
