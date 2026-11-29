package app.localmind.assistant

import app.localmind.assistant.domain.books.GistCard
import app.localmind.assistant.domain.desk.RuleCard
import app.localmind.assistant.domain.inference.CardShapes
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.domain.trading.IdeaCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.63 engine: the card grammars agree with the personas' instructions and with the parsers that
 * read the cards back. (The grammars themselves are checked by llama.cpp's own grammar parser on
 * the host, with the same texts as here.)
 */
class EngineUnitTests {

    private val idea = """
        Instrument: GLD
        Direction: Long
        Entry: 240
        Stop: 232
        Target: 260
        Horizon: 3 months
        Size: 1% of the account at risk
        Thesis: Real yields are rolling over.
        Wrong if: GLD closes below 232.
    """.trimIndent()

    @Test
    fun `only the Trader and the Librarian get a shape`() {
        assertNotNull(CardShapes.forPersona("persona-trader"))
        assertNotNull(CardShapes.forPersona("persona-librarian"))
        assertNull(CardShapes.forPersona("persona-mandarin-partner"))
        assertNull(CardShapes.forPersona("persona-general-assistant"))
        assertTrue(BuiltInPersonas.all.any { it.id == CardShapes.TRADER_ID })
        assertTrue(BuiltInPersonas.all.any { it.id == CardShapes.LIBRARIAN_ID })
    }

    @Test
    fun `the idea grammar lists the Trader's lines in the Trader's order`() {
        val trader = BuiltInPersonas.all.first { it.id == CardShapes.TRADER_ID }.systemInstruction
        val asked = Regex("idea card with these lines: ([^.]+)\\.").find(trader)!!.groupValues[1].split(", ").map { it.trim() }
        val inGrammar = Regex("\"(Instrument|Direction|Entry|Stop|Target|Horizon|Size|Thesis|Wrong if)\"").findAll(CardShapes.IDEA).map { it.groupValues[1] }.toList()
        assertEquals(asked, inGrammar)
    }

    @Test
    fun `a card in the grammar's shape is read back whole`() {
        val d = IdeaCard.parse("Gold looks stretched.\n\n$idea\n\nNothing here is certain.")!!
        assertEquals("GLD", d.instrument)
        assertEquals("240", d.entry)
        assertEquals("1% of the account at risk", d.size)
        assertEquals("GLD closes below 232.", d.wrongIf)
        // Bold, bullets and a blank line, as the grammar allows.
        val bold = IdeaCard.parse("**Instrument:** GLD\n**Direction:** Short\n\n- Entry: 240\n* **Stop**: 250\nTarget: 220\nHorizon: 3m\nSize: 1%\nThesis: x\nWrong if: y")!!
        assertEquals("short", bold.direction)
        assertEquals("250", bold.stop)
    }

    @Test
    fun `rule and gist cards in the grammar's shape are read back`() {
        val rule = "Rule: Gold trend\nWhen: GLD above its 200-day average\nThen: hold GLD 100%\nOtherwise: cash 100%"
        assertTrue(RuleCard.has(rule))
        assertTrue(RuleCard.has("Here's a rule to test it.\n\n$rule\n\nThis tests the trend idea."))
        val gist = "Book: Thinking, Fast and Slow — Daniel Kahneman\nThesis: Two systems shape judgement.\n" +
            "Claim: a\nClaim: b\nClaim: c\nPushback: Some priming studies failed to replicate.\nRecall: What is System 1?\nRecall: Name one bias."
        val g = GistCard.parse(gist)!!
        assertEquals(listOf("a", "b", "c"), g.gist.claims)
        assertEquals(2, g.recall.size)
        assertEquals("Some priming studies failed to replicate.", g.gist.pushback)
    }

    @Test
    fun `the gist grammar asks for what the Librarian's prompt asks for`() {
        // Three to five Claim lines (three required, two optional), two Recall lines.
        val gistLine = CardShapes.GIST.lines().first { it.startsWith("gist ::=") }
        assertEquals(3, Regex("g-claim(?!\\?)").findAll(gistLine).count())
        assertEquals(2, Regex("g-claim\\?").findAll(gistLine).count())
        assertEquals(2, Regex("g-recall").findAll(gistLine).count())
    }

    @Test
    fun `cards start only at the start of a line`() {
        val (ideaStart, ruleStart) = CardShapes.TRADER.triggers.map { Regex(it) }
        val m = ideaStart.find("Here is one idea.\n\n**Instrument:** GLD")!!
        assertEquals("Instrument", m.groups[1]!!.value)
        assertTrue(ideaStart.containsMatchIn("Instrument: GLD"))
        assertFalse(ruleStart.containsMatchIn("The golden Rule: never chase."))
        assertTrue(ruleStart.containsMatchIn("Say how it tests the idea.\n- Rule: Gold trend"))
        val bookStart = Regex(CardShapes.LIBRARIAN.triggers.single())
        assertTrue(bookStart.containsMatchIn("A gist:\nBook: Middlemarch"))
        assertFalse(bookStart.containsMatchIn("My favourite Book: Middlemarch"))
    }

    @Test
    fun `every grammar has a root and closes its quotes`() {
        for (shape in listOf(CardShapes.TRADER, CardShapes.LIBRARIAN)) {
            assertTrue(shape.grammar.startsWith("root ::= "))
            for (line in shape.grammar.lines()) assertEquals("unbalanced quotes: $line", 0, line.replace("\\\"", "").count { it == '"' } % 2)
        }
    }
}
