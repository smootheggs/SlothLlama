package app.localmind.assistant

import app.localmind.assistant.domain.chat.DayPart
import app.localmind.assistant.domain.chat.Pooled
import app.localmind.assistant.domain.chat.Starter
import app.localmind.assistant.domain.chat.StarterFacts
import app.localmind.assistant.domain.chat.StarterPools
import app.localmind.assistant.domain.chat.Starters
import app.localmind.assistant.domain.persona.BuiltInPersonas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 2.29: a new chat's Try asking changes, leans on the time of day, and may start from your own things. */
class StartersUnitTests {

    @Test
    fun `every built-in assistant has a pool of a dozen or more, keeping its old ideas`() {
        for (p in BuiltInPersonas.all) {
            val pool = StarterPools.forPersona(p.id)
            assertNotNull(p.id, pool)
            assertTrue("${p.id}: ${pool!!.size}", pool.size >= 12)
            assertEquals(p.id, pool.size, pool.map { it.text }.distinct().size)
            for (old in p.starterPrompts) assertTrue("${p.id} lost \"$old\"", pool.any { it.text == old })
        }
        assertEquals(BuiltInPersonas.all.map { it.id }.toSet(), StarterPools.ids.toSet())
        assertNull(StarterPools.forPersona("my-own-persona"))
    }

    @Test
    fun `a mix is four different ideas, and the next leaves those out`() {
        val pool = StarterPools.forPersona("persona-general-assistant")!!
        val first = Starters.mix(pool, emptyList(), DayPart.AFTERNOON, emptySet(), Random(1))
        assertEquals(4, first.size)
        assertEquals(4, first.map { it.text }.distinct().size)
        val second = Starters.mix(pool, emptyList(), DayPart.AFTERNOON, first.map { it.text }.toSet(), Random(2))
        assertTrue(second.none { s -> first.any { it.text == s.text } })
    }

    @Test
    fun `mixes change from one new chat to the next`() {
        val pool = StarterPools.forPersona("persona-mandarin-partner")!!
        val sets = (1..10).map { seed -> Starters.mix(pool, emptyList(), DayPart.MORNING, emptySet(), Random(seed)).map { it.text }.toSet() }
        assertTrue(sets.distinct().size > 3)
    }

    @Test
    fun `the time of day leads, and other parts' ideas stay away`() {
        val pool = StarterPools.forPersona("persona-general-assistant")!!
        repeat(20) { seed ->
            val morning = Starters.mix(pool, emptyList(), DayPart.MORNING, emptySet(), Random(seed))
            val texts = morning.map { it.text }
            assertTrue(texts.any { t -> pool.any { it.text == t && it.part == DayPart.MORNING } })
            assertFalse(texts.any { t -> pool.any { it.text == t && it.part != null && it.part != DayPart.MORNING } })
        }
    }

    @Test
    fun `a small pool repeats rather than leave the page short`() {
        val pool = Starters.poolOf(listOf("One idea", "Another", "", "Third"))
        assertEquals(3, pool.size)
        val mix = Starters.mix(pool, emptyList(), DayPart.EVENING, pool.map { it.text }.toSet(), Random(3))
        assertEquals(3, mix.size)
        assertTrue(Starters.mix(emptyList(), emptyList(), DayPart.EVENING, emptySet(), Random(3)).isEmpty())
    }

    @Test
    fun `at most two come from your own things, labelled, and the rest from the pool`() {
        val pool = StarterPools.forPersona("persona-general-assistant")!!
        val personal = listOf(Starter("A", "Your cards"), Starter("B", "Your calendar"), Starter("C", "Your notes"))
        val mix = Starters.mix(pool, personal, DayPart.MORNING, emptySet(), Random(4))
        assertEquals(4, mix.size)
        assertEquals(2, mix.count { it.from != null })
        assertTrue(mix.take(2).all { it.from != null })
    }

    @Test
    fun `cards due become a quiz, a tutor's in its language`() {
        val one = Starters.personal(StarterFacts(cardsDue = 1), DayPart.MORNING, general = true)
        assertEquals("Quiz me on my 1 flashcard that is due", one.single().text)
        assertEquals("Your cards", one.single().from)
        val tutor = Starters.personal(StarterFacts(cardsDue = 12, cardsLanguage = "Mandarin", eventsLeftToday = 3, recentNote = "Shopping"), DayPart.MORNING, general = false)
        assertEquals(listOf("Quiz me on my 12 Mandarin flashcards that are due"), tutor.map { it.text })
        assertTrue(Starters.personal(StarterFacts(), DayPart.MORNING, general = true).isEmpty())
    }

    @Test
    fun `the calendar is offered for the rest of today, or tomorrow in the evening, only when there's something on`() {
        fun cal(today: Int?, tomorrow: Int?, part: DayPart) =
            Starters.personal(StarterFacts(eventsLeftToday = today, eventsTomorrow = tomorrow), part, general = true).map { it.text }
        assertEquals(listOf("What's on my calendar today?"), cal(2, 0, DayPart.MORNING))
        assertEquals(listOf("What's left on my calendar today?"), cal(1, 0, DayPart.AFTERNOON))
        assertEquals(listOf("What's on my calendar tomorrow?"), cal(1, 3, DayPart.EVENING))
        assertEquals(listOf("What's still on my calendar tonight?"), cal(1, 0, DayPart.EVENING))
        assertTrue(cal(0, 0, DayPart.MORNING).isEmpty())
        // Not readable: nothing said.
        assertTrue(cal(null, null, DayPart.MORNING).isEmpty())
    }

    @Test
    fun `a note is quoted by its first words only`() {
        assertEquals("Groceries for Sunday", Starters.noteWords("\n  Groceries for Sunday\nmilk, eggs"))
        val long = Starters.noteWords("Ideas for the trip to Kyoto in spring with my sister and her family")!!
        assertTrue(long, long.length <= Starters.NOTE_WORDS + 1)
        assertTrue(long.endsWith("…"))
        assertFalse(long.contains("\n"))
        assertEquals("He said hi", Starters.noteWords("He said \u201chi\u201d"))
        assertNull(Starters.noteWords("  \n "))
        assertNull(Starters.noteWords("ok"))
        val note = Starters.personal(StarterFacts(recentNote = "Groceries for Sunday"), DayPart.AFTERNOON, general = true).single()
        assertEquals("Help me tidy up my note \u201cGroceries for Sunday\u201d", note.text)
        assertEquals("Your notes", note.from)
    }

    @Test
    fun `day parts follow the clock`() {
        assertEquals(DayPart.NIGHT, DayPart.at(2))
        assertEquals(DayPart.MORNING, DayPart.at(7))
        assertEquals(DayPart.AFTERNOON, DayPart.at(14))
        assertEquals(DayPart.EVENING, DayPart.at(20))
        assertEquals(DayPart.NIGHT, DayPart.at(23))
    }

    @Test
    fun `every idea fits on a card`() {
        for (pool in StarterPools.all) for (p: Pooled in pool) assertTrue(p.text, p.text.length in 5..160)
    }
}
