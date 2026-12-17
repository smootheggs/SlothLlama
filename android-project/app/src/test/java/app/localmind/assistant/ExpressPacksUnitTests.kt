package app.localmind.assistant

import app.localmind.assistant.domain.edition.EditionPlan
import app.localmind.assistant.domain.edition.EditionSection
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.OutletNote
import app.localmind.assistant.domain.edition.Outlets
import app.localmind.assistant.domain.edition.PackFeed
import app.localmind.assistant.domain.edition.Packs
import app.localmind.assistant.domain.edition.PlaceBook
import app.localmind.assistant.domain.edition.Sections
import app.localmind.assistant.domain.edition.SourcePack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.6: the Express as data: source packs, the outlet table, and settings kept within bounds. */
class ExpressPacksUnitTests {

    private val world = EditionSection("World", listOf("https://feeds.bbci.co.uk/news/world/rss.xml"), id = "s-world")
    private val asia = EditionSection("Hong Kong and China", id = "s-asia")
    private val setup = EditionSetup(plan = EditionPlan(sections = listOf(world, asia)))

    @Test
    fun `an OPML file gives its feeds by category, https only, entities read`() {
        val opml = """<?xml version="1.0"?>
            <opml version="2.0"><head><title>My &amp; feeds</title></head><body>
              <outline text="World">
                <outline text="BBC" type="rss" xmlUrl="http://feeds.bbci.co.uk/news/world/rss.xml"/>
                <outline text="Bad" xmlUrl="javascript:alert(1)"/>
                <outline title='NPR' xmlUrl='https://feeds.npr.org/1004/rss.xml'></outline>
              </outline>
              <outline text="Asia &#x26; more"><outline text="Inner"><outline text="RTHK" xmlUrl="https://rthk.hk/rthk/news/rss/e_expressnews_elocal.xml"/></outline></outline>
              <outline text="Loose" xmlUrl="https://example.org/loose.xml"/>
            </body></opml>"""
        val p = Packs.parse(opml, "mine.opml")
        assertEquals("My & feeds", p.name)
        assertEquals(listOf("World", "Inner", "Feeds"), p.categories.map { it.name })
        assertEquals(listOf("https://feeds.bbci.co.uk/news/world/rss.xml", "https://feeds.npr.org/1004/rss.xml"), p.categories[0].feeds.map { it.url })
        assertEquals("NPR", p.categories[0].feeds[1].name)
        assertEquals(4, p.feedCount)
        assertEquals("a & b", Packs.unescape("a &amp; b"))
        assertEquals("x", Packs.unescape("x&#0;"))
    }

    @Test
    fun `Kagi's list reads as categories, credited only when it's theirs`() {
        val kagi = """{"World":{"category_type":"topic","source_language":"en","display_names":{"en":"World"},
            "feeds":["https://feeds.bbci.co.uk/news/world/rss.xml","https://feeds.bbci.co.uk/news/world/rss.xml","ftp://x"]},
            "Hong Kong":{"source_language":"zh","feeds":["https://hongkongfp.com/feed/"]},
            "Empty":{"feeds":[]}}"""
        val p = Packs.parse(kagi, "kite_feeds.json")
        assertEquals(listOf("World", "Hong Kong"), p.categories.map { it.name })
        assertEquals(1, p.categories[0].feeds.size)
        assertEquals("zh", p.categories[1].lang)
        assertEquals(Packs.KAGI_CREDIT, p.credit)
        assertEquals("", Packs.parse(kagi, "other.json").credit)
    }

    @Test
    fun `files that aren't packs are refused with a reason`() {
        listOf("hello", "{\"a\":1}", "<html></html>", "[1,2]", "{not json").forEach { t ->
            val e = runCatching { Packs.parse(t, "x") }.exceptionOrNull()
            assertTrue("$t should be refused", e is IllegalArgumentException && !e.message.isNullOrBlank())
        }
        val noFeeds = """<opml><body><outline text="World"/></body></opml>"""
        assertTrue(runCatching { Packs.parse(noFeeds) }.isFailure)
    }

    @Test
    fun `a pack saved and read again keeps its feeds and sections by name`() {
        val pack = SourcePack(
            "p-1", "Asia pack", "made by me",
            feeds = listOf(PackFeed("https://hongkongfp.com/feed/", "HKFP", "s-asia"), PackFeed("https://feeds.npr.org/1004/rss.xml", "NPR", "s-world"))
        )
        val back = Packs.parse(Packs.export(pack, setup.plan.sections), "asia.json")
        assertEquals("Asia pack", back.name)
        assertEquals("made by me", back.credit)
        val map = Packs.autoMap(back, setup.plan.sections)
        assertEquals(mapOf("Hong Kong and China" to "s-asia", "World" to "s-world"), map)
        val again = Packs.fromImport(back, map, "p-2", 1)
        assertEquals(pack.feeds.toSet(), again.feeds.toSet())
    }

    @Test
    fun `only categories sent to a section are kept`() {
        val p = Packs.parse("""{"World":{"feeds":["https://a.example/1"]},"Sport":{"feeds":["https://b.example/2"]}}""", "kite_feeds.json")
        val kept = Packs.fromImport(p, mapOf("World" to "s-world"), "p-1", 5)
        assertEquals(listOf(PackFeed("https://a.example/1", "", "s-world")), kept.feeds)
        assertTrue(runCatching { Packs.fromImport(p, emptyMap(), "p-2", 5) }.isFailure)
    }

    @Test
    fun `the Lobster reads up to sixteen pack feeds a section, never twice, never a section's own`() {
        val many = (1..20).map { PackFeed("https://f$it.example/rss", section = "s-world") }
        val st = setup.copy(
            packs = listOf(
                SourcePack("p-1", "Big", feeds = many + PackFeed(world.sources[0], section = "s-world") + PackFeed("https://gone.example/rss", section = "s-gone")),
                SourcePack("p-2", "Again", feeds = listOf(PackFeed("https://f1.example/rss", section = "s-world"), PackFeed("https://hongkongfp.com/feed/", section = "s-asia"))),
                SourcePack("p-3", "Off", on = false, feeds = listOf(PackFeed("https://off.example/rss", section = "s-asia")))
            )
        )
        val pool = Packs.pool(st)
        assertEquals(Packs.MAX_PER_SECTION, pool.read["s-world"])
        assertEquals(4, pool.over["s-world"])
        assertEquals(listOf("https://hongkongfp.com/feed/"), pool.feeds.filter { it.s == "Hong Kong and China" }.map { it.u })
        assertFalse(pool.feeds.any { it.u == world.sources[0] || "gone" in it.u || "off" in it.u })
    }

    @Test
    fun `the plan carries pack feeds only for a Lobster that reads them, and headline-only outlets always`() {
        val st = Packs.addMine(setup, "http://hongkongfp.com/feed/", "HKFP", "s-asia", 1)
            .let { Outlets.save(it, OutletNote("Financial Times", "United Kingdom", "en", Outlets.HEADLINE), tapClean = true, muted = false) }
        val withPacks = Editions.planOrder(st, now = false, at = 1, max = Editions.BIG_PLAN_CHARS, packs = true)!!
        assertTrue("\"pool\"" in withPacks && "https://hongkongfp.com/feed/" in withPacks && "\"Hong Kong and China\"" in withPacks)
        assertTrue("\"headlineOnly\":[\"Financial Times\"]" in withPacks)
        val without = Editions.planOrder(st, now = false, at = 1)!!
        assertFalse("\"pool\"" in without)
        // The tablet keeps the packs; the plan in the settings never holds them.
        assertTrue(st.plan.pool.isEmpty())
    }

    @Test
    fun `an outlet note says more than the built-in one or isn't kept`() {
        val same = Outlets.save(setup, OutletNote("reuters", "United Kingdom", "en"), tapClean = true, muted = false)
        assertTrue(same.outlets.isEmpty())
        val changed = Outlets.save(setup, OutletNote("Reuters", "United Kingdom", "en", Outlets.HEADLINE), tapClean = false, muted = true)
        assertEquals(Outlets.HEADLINE, Outlets.of(changed, "REUTERS")?.read)
        assertTrue(Outlets.muted(changed, "reuters"))
        assertFalse(Outlets.tapsClean(changed, "Reuters"))
        assertEquals(listOf("Reuters"), Outlets.headlineOnly(changed))
        // Back to how it was: nothing of yours is left.
        val back = Outlets.save(changed, OutletNote("Reuters", "United Kingdom", "en"), tapClean = true, muted = false)
        assertTrue(back.outlets.isEmpty() && back.plan.muteOutlets.isEmpty() && back.tapPage.isEmpty())
        assertEquals("Hong Kong · en", Outlets.line(Outlets.of(setup, "Hong Kong Free Press")))
        assertNull(Outlets.of(setup, "   "))
        assertTrue(Outlets.table(changed).count { Outlets.key(it.name) == "reuters" } == 1)
    }

    @Test
    fun `settings from elsewhere are kept within bounds`() {
        val wild = setup.copy(
            plan = setup.plan.copy(top = 40, topAtLeast = 0, muteOutlets = List(200) { "o$it" }, pool = listOf(app.localmind.assistant.domain.edition.PoolFeed("https://x.example", "World"))),
            outlets = List(500) { OutletNote("Outlet $it") } + OutletNote("   "),
            packs = List(30) { SourcePack("p-$it!", "P".repeat(90), feeds = listOf(PackFeed("javascript:x", section = "s-world"), PackFeed("https://ok.example/rss", section = "s-world"))) },
            keepDays = 3,
            strip = listOf("GLD", "GLD", "bad name", "<x>", "SLV", "A", "B", "C", "D", "E")
        )
        val b = Editions.bounded(wild)
        assertEquals(Editions.MAX_TOP, b.plan.top)
        assertEquals(2, b.plan.topAtLeast)
        assertEquals(60, b.plan.muteOutlets.size)
        assertTrue(b.plan.pool.isEmpty())
        assertEquals(Outlets.MAX_TABLE, b.outlets.size)
        assertEquals(Packs.MAX_PACKS, b.packs.size)
        assertEquals("p-0", b.packs[0].id)
        assertEquals(40, b.packs[0].name.length)
        assertEquals(listOf("https://ok.example/rss"), b.packs[0].feeds.map { it.url })
        assertEquals(Editions.KEEP_DAYS, b.keepDays)
        assertEquals(listOf("GLD", "SLV", "A", "B", "C", "D"), b.strip)
    }

    @Test
    fun `the settings saved as a file come back the same, unsent`() {
        val st = Packs.addMine(setup, "https://hongkongfp.com/feed/", "HKFP", "s-asia", 1).copy(keepDays = 90, strip = listOf("GLD", "GVZ"), sentAt = 7, acceptedAt = 8)
        val back = Editions.parseSettingsFile(Editions.settingsFile(st))
        assertEquals(st.copy(sentAt = 0, acceptedAt = 0), back)
        assertTrue(runCatching { Editions.parseSettingsFile("""{"format":"slothexpress-pack","v":1}""") }.isFailure)
    }

    @Test
    fun `older settings get a top seven, unless they'd chosen their own number`() {
        val book = PlaceBook(emptyList())
        val old = EditionSetup(plan = EditionPlan(top = 3, sections = listOf(world.copy(id = ""))), shape = 1)
        val up = Sections.upgrade(old, book) { "s-new" }
        assertEquals(Editions.DEFAULT_TOP, up.plan.top)
        assertEquals(Sections.SHAPE, up.shape)
        assertEquals("s-new", up.plan.sections.single().id)
        assertEquals(5, Sections.upgrade(old.copy(plan = old.plan.copy(top = 5)), book) { "s-new" }.plan.top)
        assertEquals(Editions.DEFAULT_TOP, Editions.defaultPlan().top)
    }

    @Test
    fun `the strip shows the series chosen, in order`() {
        val series = mapOf(
            "GLD" to Triple("bars", listOf("a", "b"), listOf(200.0, 202.0)),
            "GVZ" to Triple("vol", listOf("a", "b"), listOf(0.20, 0.21))
        )
        assertEquals(listOf("Gold vol", "GLD"), Editions.marketTiles(series, listOf("GVZ", "SLV", "GLD")).map { it.name })
        assertTrue(Editions.marketTiles(series, emptyList()).isEmpty())
    }

    @Test
    fun `a feed test is read within bounds`() {
        val t = Packs.parseTest(
            """{"format":"slothexpress-feedtest","v":1,"url":"https://hongkongfp.com/feed/","name":"HKFP\n","kind":"feed","items":25,
               "newest":5,"titles":["a","b","c","d"],"outlets":["HKFP"],"clean":true,"why":"","problem":""}"""
        )
        assertNotNull(t)
        assertEquals("HKFP", t!!.name)
        assertEquals(3, t.titles.size)
        assertTrue(t.clean)
        assertNull(Packs.parseTest("""{"format":"other","url":"x"}"""))
        assertNull(Packs.parseTest("nonsense"))
    }

    @Test
    fun `feed links are https with a real host`() {
        assertEquals("https://example.org/rss", Packs.feedUrl(" http://example.org/rss "))
        listOf("ftp://x.org", "https://localhost", "https://a b.org", "https://user@evil.org/x", "example.org", "https://.org").forEach {
            assertNull(it, Packs.feedUrl(it))
        }
    }
}
