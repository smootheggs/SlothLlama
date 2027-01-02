package app.localmind.assistant

import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteFilter
import app.localmind.assistant.domain.notes.NoteNear
import app.localmind.assistant.domain.notes.NoteRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (3.0.8) Which notes count as near one another in meaning, and what they have to offer. */
class NoteNearUnitTests {
    private fun note(id: String, text: String = id, quote: String = "") = Note(id, text, 1, quote = quote)

    @Test
    fun whatStandsOut() {
        fun ids(vararg s: Float) = NoteNear.standOut(s.mapIndexed { i, f -> "n$i" to f }).map { it.first }
        assertEquals("nothing to compare", emptyList<String>(), ids())
        assertEquals("few notes: only what's plainly alike", listOf("n1"), ids(0.5f, 0.7f, 0.3f))
        assertEquals("one well above the rest", listOf("n3"), ids(0.5f, 0.51f, 0.52f, 0.8f, 0.5f, 0.49f, 0.5f, 0.52f, 0.5f))
        assertEquals("all much alike, and none more so", emptyList<String>(), ids(*FloatArray(10) { 0.3f }))
        assertEquals("the least that counts", emptyList<String>(), ids(*FloatArray(20) { 0.1f }, 0.4f))
        val many = (1..100).map { "m$it" to if (it <= 9) 0.9f - it * 0.01f else 0.3f }
        assertEquals(listOf("m1", "m2", "m3", "m4", "m5"), NoteNear.standOut(many).map { it.first })
    }

    @Test
    fun theGauge() {
        assertEquals(0f, NoteNear.gauge(0.2f)); assertEquals(1f, NoteNear.gauge(0.99f)); assertTrue(NoteNear.gauge(0.7f) in 0.4f..0.6f)
        assertEquals(listOf("somewhat close", "close", "very close"), listOf(0.1f, 0.5f, 0.9f).map(NoteNear::said))
    }

    @Test
    fun tagsTheyShare() {
        val near = listOf(note("a", "x #econ/trade #pins"), note("b", "y #econ/trade #template"), note("c", "z #pins #econ/trade #template"), note("d", "#alone"))
        assertEquals(listOf("econ/trade", "pins"), NoteNear.tags(note("me"), near))
        assertEquals("not one it has", listOf("econ/trade"), NoteNear.tags(note("me", "mine #pins"), near))
        assertEquals(emptyList<String>(), NoteNear.tags(note("me"), near.take(1)))
    }

    @Test
    fun whatASearchIsAbout() {
        assertEquals("position sizing", NoteNear.about("position sizing tag:trading -gold")); assertEquals("", NoteNear.about("tag:trading has:list"))
        assertEquals("", NoteNear.about("ab")); assertEquals("高兴", NoteNear.about("高兴")); assertEquals("", NoteNear.about("高"))
    }

    @Test
    fun theRestOfTheSearchStillHolds() {
        val found = listOf(note("a", "one #trading"), note("b", "two"), note("c", "three #trading", quote = "q")).map { NoteNear.Near(it, 0.5f) }
        fun ids(q: String, filter: NoteFilter = NoteFilter.ALL, words: Set<String> = emptySet()) = NoteNear.others(q, found, NoteRules.ALL, filter, words).map { it.note.id }
        assertEquals("the words needn't be there", listOf("a", "b", "c"), ids("sizing"))
        assertEquals(listOf("a", "c"), ids("sizing tag:trading")); assertEquals(listOf("a", "b"), ids("sizing -three"))
        assertEquals(listOf("c"), ids("sizing", NoteFilter.QUOTES)); assertEquals("found by its words already", listOf("b", "c"), ids("sizing", words = setOf("a")))
    }
}
