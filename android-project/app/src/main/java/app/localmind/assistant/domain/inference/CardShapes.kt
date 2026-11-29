package app.localmind.assistant.domain.inference

/**
 * Grammars for the cards personas write (1.63): the Trader's idea and rule cards, the Librarian's
 * gist. A card is free until it starts ("Instrument:", "Rule:", "Book:" at the start of a line);
 * from there llama.cpp only lets the model write the card's lines, in the card's order, so the
 * save buttons under the reply always find a whole card. Text after the card is free again.
 *
 * Each line is read back by the card's own parser ([app.localmind.assistant.domain.trading.IdeaCard],
 * [app.localmind.assistant.domain.desk.RuleCard], [app.localmind.assistant.domain.books.GistCard]),
 * which already allows the bullets and bold these grammars allow.
 */
object CardShapes {

    /**
     * The shape for [personaId]'s replies, or null when it writes no cards and has no [tools].
     * With [tools] (1.65), a call (`<tool>{…}</tool>`) is held to its JSON form too.
     */
    fun forPersona(personaId: String, tools: Boolean = false): ReplyShape? {
        val cards = when (personaId) {
            TRADER_ID -> TRADER
            LIBRARIAN_ID -> LIBRARIAN
            else -> null
        }
        if (!tools) return cards
        val grammar = if (cards == null) "root ::= toolcall tail\n$COMMON" else
            cards.grammar.replaceFirst("\n", " | toolcall tail\n")
        return ReplyShape(grammar + app.localmind.assistant.domain.tools.ReplyTools.GRAMMAR, (cards?.triggers.orEmpty()) + app.localmind.assistant.domain.tools.ReplyTools.TRIGGER)
    }

    const val TRADER_ID = "persona-trader"
    const val LIBRARIAN_ID = "persona-librarian"

    /** A card starts at its first label, at the start of a line, after any bullet or bold. */
    private fun startsAt(label: String) = """(?:^|\n)[ *>\-]*($label)\*{0,2} ?\*{0,2}:"""

    // Shared pieces. A value is one line, 1–400 characters; "**" may wrap a label either side of
    // its colon; a blank line may separate the idea's fields; after the card, anything.
    private const val COMMON = """
lab  ::= "**"? " "? ":" "**"? " "?
v    ::= [^\n]{1,400}
nl   ::= "\n" "\n"?
pre  ::= ("- " | "* ")? "**"?
tail ::= ("\n" [^\x00]*)?
"""

    /** Instrument, Direction, Entry, Stop, Target, Horizon, Size, Thesis, Wrong if — the Trader's order. */
    const val IDEA = """
idea ::= "Instrument" lab v f-direction f-entry f-stop f-target f-horizon f-size f-thesis f-wrong
f-direction ::= nl pre "Direction" lab v
f-entry     ::= nl pre "Entry" lab v
f-stop      ::= nl pre "Stop" lab v
f-target    ::= nl pre "Target" lab v
f-horizon   ::= nl pre "Horizon" lab v
f-size      ::= nl pre "Size" lab v
f-thesis    ::= nl pre "Thesis" lab v
f-wrong     ::= nl pre "Wrong if" lab v
"""

    /** A Rule line, then label lines from [app.localmind.assistant.domain.desk.RuleCard]'s labels; a blank line ends it. */
    const val RULE = """
rule   ::= "Rule" lab v rline+ ("\n\n" [^\x00]*)?
rline  ::= "\n" pre rlabel lab v
rlabel ::= "When" | "And" | "Else when" | "Then" | "Held" | "Otherwise" | "Exit" | "Check" | "Size" | "Market" | "Carry" | "Compare with" | "Trades"
"""

    /** Book, Thesis, three to five Claims, Pushback, two Recall questions. */
    const val GIST = """
gist ::= "Book" lab v g-thesis g-claim g-claim g-claim g-claim? g-claim? g-pushback g-recall g-recall
g-thesis   ::= nl pre "Thesis" lab v
g-claim    ::= nl pre "Claim" lab v
g-pushback ::= nl pre "Pushback" lab v
g-recall   ::= nl pre "Recall" lab v
"""

    val TRADER = ReplyShape(
        grammar = "root ::= idea tail | rule\n$IDEA$RULE$COMMON",
        triggers = listOf(startsAt("Instrument"), startsAt("Rule"))
    )

    val LIBRARIAN = ReplyShape(
        grammar = "root ::= gist tail\n$GIST$COMMON",
        triggers = listOf(startsAt("Book"))
    )
}
