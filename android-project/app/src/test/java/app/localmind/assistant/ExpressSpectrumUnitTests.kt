package app.localmind.assistant

import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.OutletNote
import app.localmind.assistant.domain.edition.Outlets
import app.localmind.assistant.domain.edition.Rating
import app.localmind.assistant.domain.edition.Ratings
import app.localmind.assistant.domain.edition.Spectrum
import app.localmind.assistant.domain.edition.SpectrumSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 2.14: the spectrum, counted from your outlet table and the ratings lists. */
class ExpressSpectrumUnitTests {

    /** The built-in list as the app ships it (run from the app's folder). */
    private val shipped = Spectrum.parseFile(File("src/main/assets/spectrum/allsides-2019-10.csv").readText(), "AllSides 2019")
    private val builtIn = Spectrum.Book(shipped)
    private val none = Spectrum.Book(null)

    @Test
    fun `the built-in list is AllSides' 2019 snapshot, credited, and finds outlets as papers name them`() {
        assertEquals("AllSides Media Bias Ratings, October 2019 snapshot", shipped.name)
        assertTrue(shipped.licence.startsWith("CC BY-NC 4.0"))
        assertEquals("2019-10", shipped.date)
        assertTrue(shipped.ratings.size > 200)
        assertEquals(Spectrum.CENTER, builtIn.of("Reuters"))
        assertEquals(Spectrum.CENTER, builtIn.of("BBC"))
        assertEquals(Spectrum.CENTER, builtIn.of("AP News"))
        assertEquals(Spectrum.LEAN_LEFT, builtIn.of("The New York Times"))
        assertEquals(Spectrum.CENTER, builtIn.of("The Wall Street Journal"))
        assertEquals(Spectrum.LEAN_RIGHT, builtIn.of("Fox News"))
        assertNull(builtIn.of("Handelsblatt"))
    }

    private fun st(outlet: String, vararg others: String) = EdStory(
        "Senate passes the spending bill after a late deal", "https://x.example/1", outlet,
        articles = others.map { EdStory("Spending bill passes", "https://${it.lowercase().replace(' ', '-')}.example/", it) }
    )

    @Test
    fun `yours first, then the file, then the built-in list, unless switched off`() {
        // (2.59) The built-in list is used only once you switch it on.
        assertNull(Spectrum.leanOf(EditionSetup(), "Reuters", none, builtIn))
        val setup = EditionSetup(spectrum = SpectrumSetup(builtIn = true, builtInChosen = true))
        val file = Spectrum.Book(Ratings("My list", ratings = listOf(Rating("Reuters", Spectrum.LEAN_LEFT))))
        assertEquals(Spectrum.CENTER to Spectrum.From.BUILT_IN, Spectrum.leanOf(setup, "Reuters", none, builtIn))
        assertEquals(Spectrum.LEAN_LEFT to Spectrum.From.FILE, Spectrum.leanOf(setup, "Reuters", file, builtIn))
        val mine = setup.copy(outlets = listOf(OutletNote("Reuters", lean = Spectrum.RIGHT)))
        assertEquals(Spectrum.RIGHT to Spectrum.From.YOURS, Spectrum.leanOf(mine, "reuters", file, builtIn))
        val notRated = setup.copy(outlets = listOf(OutletNote("Reuters", lean = Spectrum.NONE)))
        assertNull(Spectrum.leanOf(notRated, "Reuters", file, builtIn))
        assertNull(Spectrum.leanOf(setup.copy(spectrum = SpectrumSetup(builtIn = false)), "Reuters", none, builtIn))
        // A leaning the table doesn't know isn't kept.
        assertEquals("", Outlets.clean(OutletNote("Reuters", lean = "far out"))!!.lean)
        assertEquals(Spectrum.NONE, Outlets.clean(OutletNote("Reuters", lean = Spectrum.NONE))!!.lean)
    }

    @Test
    fun `a story's spread, and one-sided by the same rule for both sides`() {
        val list = Ratings("Test", ratings = listOf(
            Rating("L1", "left"), Rating("L2", "left"), Rating("LL1", "lean left"), Rating("LL2", "lean left"),
            Rating("C1", "center"), Rating("R1", "right"), Rating("R2", "right"), Rating("LR1", "lean right"), Rating("LR2", "lean right")
        ))
        val book = Spectrum.Book(list)
        val setup = EditionSetup(spectrum = SpectrumSetup(builtIn = false, share = 75, minRated = 5))
        val left = Spectrum.spread(st("L1", "L2", "LL1", "LL2", "C1", "Unknown", "L1"), setup, book, none)
        assertEquals(listOf(2, 2, 1, 0, 0), left.counts)
        assertEquals(1, left.unrated)
        assertEquals(5, left.fromFile)
        assertEquals(Spectrum.FROM_LEFT, Spectrum.oneSided(left, setup))
        assertEquals("Mostly from the left: 4 of 5 rated lean left, 0 lean right.", Spectrum.oneSidedLine(left, Spectrum.FROM_LEFT))
        // The mirror image is marked the same way.
        val right = Spectrum.spread(st("R1", "R2", "LR1", "LR2", "C1"), setup, book, none)
        assertEquals(Spectrum.FROM_RIGHT, Spectrum.oneSided(right, setup))
        // Too few rated: no mark. A mixed story: no mark.
        assertNull(Spectrum.oneSided(Spectrum.spread(st("L1", "L2", "LL1"), setup, book, none), setup))
        assertNull(Spectrum.oneSided(Spectrum.spread(st("L1", "LL1", "C1", "R1", "LR1"), setup, book, none), setup))
        // A lower share marks more.
        val loose = setup.copy(spectrum = setup.spectrum.copy(share = 67))
        assertEquals(Spectrum.FROM_LEFT, Spectrum.oneSided(Spectrum.spread(st("L1", "L2", "LL1", "LL2", "C1", "R1"), loose, book, none), loose))
        assertEquals("By your outlet table: 5 from \u201cTest\u201d.", Spectrum.credit(left, list, null))
    }

    @Test
    fun `ratings files in their usual shapes`() {
        val allsides = """
            news_source,rating,rating_num,type
            Reuters,center,3,News Media
            "Smith, Jane",left,1,Author
            AllSides,allsides,6,News Media
        """.trimIndent()
        val a = Spectrum.parseFile(allsides, "allsides_data")
        assertEquals("allsides_data", a.name)
        assertEquals(listOf(Rating("Reuters", Spectrum.CENTER), Rating("Smith, Jane", Spectrum.LEFT)), a.ratings)
        val mine = "# name: My leanings\n# licence: mine\n# date: 2026-12\noutlet,lean\nThe Times,lean right\nLe Monde,2\n"
        val m = Spectrum.parseFile(mine, "x.csv")
        assertEquals("My leanings", m.name)
        assertEquals("2026-12", m.date)
        assertEquals(listOf(Spectrum.LEAN_RIGHT, Spectrum.LEAN_LEFT), m.ratings.map { it.lean })
        val json = """{"format":"slothexpress-ratings","v":1,"name":"J","ratings":[{"outlet":"NPR","lean":"Lean Left"},{"outlet":"X","lean":"mixed"}]}"""
        assertEquals(listOf(Rating("NPR", Spectrum.LEAN_LEFT)), Spectrum.parseFile(json, "j.json").ratings)
        for (bad in listOf("", "just,text\n", "outlet,lean\nA,mixed\n", """{"format":"other"}""")) {
            assertTrue(runCatching { Spectrum.parseFile(bad, "b") }.isFailure)
        }
        // Kept in bounds with the settings.
        val big = Ratings("x".repeat(200), ratings = List(4_000) { Rating("O$it", "left") })
        val b = Editions.bounded(EditionSetup(spectrum = SpectrumSetup(share = 90, minRated = 1, file = big))).spectrum
        assertEquals(80, b.share)
        assertEquals(3, b.minRated)
        assertEquals(Spectrum.MAX_RATINGS, b.file!!.ratings.size)
        assertEquals(80, b.file!!.name.length)
    }
}
