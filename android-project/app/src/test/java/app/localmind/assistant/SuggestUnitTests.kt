package app.localmind.assistant

import app.localmind.assistant.data.study.Flashcard
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.data.study.WordCandidate
import app.localmind.assistant.data.tools.cardsStep
import app.localmind.assistant.domain.books.Book
import app.localmind.assistant.domain.books.Kinds
import app.localmind.assistant.domain.books.UserShelf
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.study.Ask
import app.localmind.assistant.domain.study.Study
import app.localmind.assistant.domain.study.StudySettings
import app.localmind.assistant.domain.study.StudyState
import app.localmind.assistant.domain.suggest.CardWriting
import app.localmind.assistant.domain.suggest.HowOften
import app.localmind.assistant.domain.suggest.Passage
import app.localmind.assistant.domain.suggest.Quiet
import app.localmind.assistant.domain.suggest.Suggest
import app.localmind.assistant.domain.suggest.Suggestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (3.1.1) What's suggested, when it stays quiet, and the cards a model drafts. */
class SuggestUnitTests {
    private val day = 86_400_000L
    private val thermo = UserShelf("t", "Thermo"); private val markets = UserShelf("m", "Markets")
    private fun paper(id: String, title: String, about: String = "", on: List<String> = emptyList(), kind: String = Kinds.PAPER) =
        Book(id = id, kind = kind, title = title, about = about, shelves = on)

    private val shelved = listOf(
        paper("1", "Thermodynamics and an introduction to thermostatistics", "Equilibrium, entropy and free energy", listOf("t")),
        paper("2", "Statistical physics of equilibrium systems", "Entropy, temperature, ensembles", listOf("t")),
        paper("3", "Gold prices and real interest rates", "Commodity markets, inflation, yields", listOf("m")),
        paper("4", "Options, futures and other derivatives", "Pricing in markets", listOf("m"))
    )

    // --- papers ---

    @Test fun `a paper goes to the shelf whose books are about the same things`() {
        val s = Suggest.papers(shelved + paper("g", "On the equilibrium of heterogeneous substances", "Free energy and entropy") + paper("c", "Inflation and commodity prices"), listOf(thermo, markets), emptySet())!!
        assertEquals(listOf("g" to "t", "c" to "m"), s.papers.map { it.book to it.shelf })
        assertEquals("Put 2 papers on your shelves", s.title)
        assertEquals("By their subjects: 1 to Thermo, 1 to Markets.", s.why)
    }

    @Test fun `one that fits nowhere, or two shelves as well, isn't guessed at`() {
        assertNull(Suggest.papers(shelved + paper("x", "A grammar of Old Norse"), listOf(thermo, markets), emptySet()))
        assertNull(Suggest.papers(shelved + paper("x", "Entropy and equilibrium in commodity markets and prices"), listOf(thermo, markets), emptySet()))
        // A word as common as "introduction" is no subject.
        assertNull(Suggest.papers(shelved + paper("x", "An introduction to other systems"), listOf(thermo, markets), emptySet()))
    }

    @Test fun `only papers on no shelf, and not ones you've said not now to`() {
        val g = paper("g", "On the equilibrium of heterogeneous substances", "Free energy and entropy")
        assertNull(Suggest.papers(shelved + g, listOf(thermo, markets), setOf("file:g")))
        assertNull(Suggest.papers(shelved + g.copy(shelves = listOf("m")), listOf(thermo, markets), emptySet()))
        assertNull(Suggest.papers(shelved + g.copy(kind = Kinds.BOOK), listOf(thermo, markets), emptySet()))
        assertNull("no shelves of your own", Suggest.papers(shelved + g, emptyList(), emptySet()))
    }

    // --- notes ---

    private fun note(id: String, text: String, title: String = "", at: Long = 0) =
        Note(id, text, at, at, source = title.takeIf { it.isNotEmpty() }?.let { NoteSource(SourceKind.BOOK, it) })
    private val long = "The gold price follows real yields more closely than it follows inflation itself."
    private val now = 100 * day

    @Test fun `a note gets the tag that the notes near it share`() {
        val mine = note("a", long); val near = listOf(note("b", "x #reading/econ"), note("c", "y #reading/econ"), note("d", "z #other"))
        val s = Suggest.tags(listOf(mine) + near, mapOf("a" to near), emptySet(), now).single()
        assertEquals("reading/econ", s.tag); assertEquals(listOf("a"), s.notes.map { it.id })
        assertEquals("Tag 1 note #reading/econ", s.title)
    }

    @Test fun `without a meaning model, notes on the same book say what its tag is`() {
        val all = listOf(note("a", long, "Gibbs"), note("b", "x #thermo", "Gibbs"), note("c", "y #thermo", "Gibbs"), note("d", long, "Callen"))
        assertEquals(listOf("a"), Suggest.tags(all, emptyMap(), emptySet(), now).single().notes.map { it.id })
    }

    @Test fun `tagged, short, just written, daily and refused notes are left alone`() {
        val near = listOf(note("b", "x #econ"), note("c", "y #econ"))
        for (n in listOf(note("a", "$long #own"), note("a", "short"), note("a", long, at = now - 60_000), note("day-2027-01-01", long)))
            assertTrue(n.text, Suggest.tags(listOf(n) + near, mapOf(n.id to near), emptySet(), now).isEmpty())
        assertTrue(Suggest.tags(listOf(note("a", long)) + near, mapOf("a" to near), setOf("tag:a"), now).isEmpty())
    }

    @Test fun `a tag goes on, and comes off again as it was`() {
        for (t in listOf("Words of mine", "Words\n\n#first", "", "# A heading")) {
            val on = Suggest.withTag(t, "reading/econ")
            assertTrue(on, app.localmind.assistant.domain.notes.NoteLinks.tagsIn(on).contains("reading/econ"))
            assertEquals(t, Suggest.withoutTag(on, "reading/econ"))
        }
        assertEquals("kept #reading/economy", Suggest.withoutTag("kept #reading/economy", "reading/econ"))
        assertEquals("more, after", Suggest.withoutTag("more, #econ after", "econ"))
    }

    // --- cards ---

    private val passages = listOf(
        Passage("The free energy of a system at constant temperature and pressure is the least it can be.", 0),
        Passage("A drop is round because a sphere has the least surface.", 1), Passage("Two phases in contact share the same potential.", 0)
    )

    @Test fun `three passages that no card was made of yet are worth some`() {
        val s = Suggest.reading("g", "Gibbs", passages, quotes = 1, emptySet(), emptySet())!!
        assertEquals("Make cards from Gibbs", s.title); assertEquals("From 2 highlights and 1 quote. You'll see each card first.", s.why)
        assertNull(Suggest.reading("g", "Gibbs", passages.take(2), 0, emptySet(), emptySet()))
        assertNull(Suggest.reading("g", "Gibbs", passages, 0, setOf(passages[0].key), emptySet()))
        assertNull(Suggest.reading("g", "Gibbs", passages, 0, emptySet(), setOf("cards:g")))
        // Highlighted and quoted: once.
        assertEquals(3, Suggest.reading("g", "Gibbs", passages + passages[0], 1, emptySet(), emptySet())!!.passages.size)
    }

    @Test fun `words a tutor taught become cards, but not ones you have`() {
        fun w(t: String, m: String = "time") = WordCandidate(t, "", m, "")
        val s = Suggest.words(StudyLanguage.MANDARIN, listOf(w("时间"), w("机会"), w("时间"), w("没有", ""), w("学习"), w("银行")), setOf("学习"), emptySet())!!
        assertEquals(listOf("时间", "机会", "银行"), s.words.map { it.term })
        assertEquals("Make 3 cards from your Mandarin chats", s.title)
        assertNull("two aren't worth asking about", Suggest.words(StudyLanguage.MANDARIN, listOf(w("时间"), w("机会")), emptySet(), emptySet()))
        // "时间 / 時間" is the card 时间 already has.
        assertNull(Suggest.words(StudyLanguage.MANDARIN, listOf(w("时间 / 時間"), w("机会"), w("银行")), setOf("时间"), emptySet()))
    }

    @Test fun `a model's cards are read however it dresses them`() {
        val got = CardWriting.read(
            """
            Here are your cards:
            1. **Q:** What is least at equilibrium?
            **A:** The free energy,
            at constant temperature and pressure.

            Q： Why is a drop round?
            A： A sphere has the least surface.
            Question: What is least at equilibrium?
            Answer: Said twice.
            Q: What does the passage say about phases?
            A: They share the same potential.
            Q: Left without an answer?
            """.trimIndent(), emptySet()
        )
        assertEquals(listOf("What is least at equilibrium?", "Why is a drop round?"), got.map { it.question })
        assertEquals("The free energy, at constant temperature and pressure.", got[0].answer)
    }

    @Test fun `a card you have isn't drafted again, and none is endless`() {
        assertTrue(CardWriting.read("Q: Why is a drop round?\nA: A sphere.", setOf("Why is a drop round?")).isEmpty())
        val long = CardWriting.read("Q: ${"why ".repeat(100)}?\nA: because", emptySet())
        assertTrue(long.isEmpty())
        assertEquals(CardWriting.MAX_ANSWER, CardWriting.read("Q: Why is that so?\nA: ${"b".repeat(5000)}", emptySet()).single().answer.length)
    }

    @Test fun `while it writes, only finished cards show`() {
        val text = "Q: Why is a drop round?\nA: A sphere has the least surf"
        assertTrue(CardWriting.read(text, emptySet(), done = false).isEmpty())
        assertEquals(1, CardWriting.read("$text\n\nQ: And", emptySet(), done = false).size)
    }

    @Test fun `a card says the page it came from, and when its answer isn't in what you marked`() {
        val a = CardWriting.place(CardWriting.read("Q: Why is a drop round?\nA: A sphere has the least surface.", emptySet()).single(), passages, "Gibbs")
        assertEquals("Gibbs, p. 2", a.from); assertFalse(a.check)
        val b = CardWriting.place(CardWriting.read("Q: When did Gibbs publish it?\nA: Between 1875 and 1878, in Connecticut.", emptySet()).single(), passages, "Gibbs")
        assertTrue(b.check)
        // 1976 isn't 1876, however close the rest is.
        assertTrue(CardWriting.place(CardWriting.read("Q: How much of it?\nA: 40 of the free energy of a system", emptySet()).single(), passages, "Gibbs").check)
    }

    // --- quiet ---

    @Test fun `not now is a week, and the second time for good`() {
        val once = Quiet.more(null, now)
        assertTrue(once.holds(now + 6 * day)); assertFalse(once.holds(now + 8 * day))
        assertTrue(Quiet.more(once, now + 8 * day).holds(now + 4000 * day))
    }

    @Test fun `Today mentions them as often as you chose`() {
        fun at(h: HowOften, since: Long) = Suggest.mention(h, opened = now, now = now + since)
        assertTrue(at(HowOften.DAILY, day)); assertFalse(at(HowOften.DAILY, day / 2))
        assertTrue(at(HowOften.WEEKLY, 7 * day)); assertFalse(at(HowOften.WEEKLY, 6 * day))
        assertFalse(at(HowOften.NEVER, 400 * day))
        assertTrue("never opened yet", Suggest.mention(HowOften.WEEKLY, opened = 0, now = now))
    }

    // --- cards that are ideas ---

    private fun card(id: String, l: StudyLanguage, days: Int = 3) = Flashcard(id, l, "Why is a drop round?", "", "A sphere has the least surface", "", 2.5f, days, 0, "")

    @Test fun `an idea is asked as its question, whichever way words are asked`() {
        assertFalse(StudyLanguage.IDEAS.isLanguage); assertTrue(StudyLanguage.MANDARIN.isLanguage)
        val s = StudyState(settings = StudySettings(askWith = "MEANING"))
        assertEquals(listOf(Ask.WORD), Study.plan(listOf(card("i", StudyLanguage.IDEAS)), s, now, "2027-01-02").items.map { it.ask })
        assertFalse(Study.canReverse(card("i", StudyLanguage.IDEAS))); assertTrue(Study.canReverse(card("w", StudyLanguage.GERMAN)))
    }

    @Test fun `a chat that reads an idea holds text from outside, and one that reads your words doesn't`() {
        val word = card("w", StudyLanguage.GERMAN).copy(term = "Tropfen", meaning = "drop"); val all = listOf(word, card("i", StudyLanguage.IDEAS))
        assertTrue(cardsStep(all, listOf("w", "i"), "").run { outside && shown!!.outside })
        assertTrue(cardsStep(all, emptyList(), "round").outside)
        assertFalse(cardsStep(all, listOf("w"), "").outside); assertFalse(cardsStep(all, emptyList(), "Tropfen").outside)
        assertFalse("only counted", cardsStep(all, emptyList(), "").outside)
    }

    @Test fun `no language is still Mandarin, never Ideas`() {
        assertEquals(StudyLanguage.MANDARIN, StudyLanguage.from(null)); assertEquals(StudyLanguage.IDEAS, StudyLanguage.fromCode("idea"))
    }

    @Test fun `every kind of suggestion has its own id`() {
        val all: List<Suggestion> = listOfNotNull(
            Suggest.reading("g", "Gibbs", passages, 0, emptySet(), emptySet()), Suggest.reading("h", "Callen", passages, 0, emptySet(), emptySet()),
            Suggest.words(StudyLanguage.GERMAN, listOf("a", "b", "c").map { WordCandidate(it, "", "m", "") }, emptySet(), emptySet())
        )
        assertEquals(3, all.map { it.id }.toSet().size)
    }
}
