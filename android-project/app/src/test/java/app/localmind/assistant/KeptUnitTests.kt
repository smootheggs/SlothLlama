package app.localmind.assistant

import app.localmind.assistant.domain.attachments.Attachments
import app.localmind.assistant.domain.attachments.LibraryPassage
import app.localmind.assistant.domain.chat.Unsourced
import app.localmind.assistant.domain.recall.RecallPlace
import app.localmind.assistant.domain.recall.RecallPlace.BOOKS
import app.localmind.assistant.domain.recall.RecallPlace.CHATS
import app.localmind.assistant.domain.recall.RecallPlace.NOTES
import app.localmind.assistant.domain.recall.RecallPlace.PAPERS
import app.localmind.assistant.domain.recall.RecallPlace.WRITE
import app.localmind.assistant.domain.recall.RecallRef
import app.localmind.assistant.domain.tools.ReplyTools
import app.localmind.assistant.domain.tools.ToolRequest
import app.localmind.assistant.domain.tools.ToolRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

/** (3.0.2) Asking a chat about your own things: known as such, looked up, and never made up unseen. */
class KeptUnitTests {
    private fun all(text: String, before: String? = null) = ToolRouter.route(text, ZonedDateTime.parse("2027-01-01T09:37:00-06:00"), before)
    private fun kept(text: String, before: String? = null) = all(text, before).filterIsInstance<ToolRequest.Kept>().singleOrNull()
    private val first = "According to my writings, what is napoleon responsible for?"

    @Test
    fun `the questions that went wrong are looked up`() {
        assertEquals(ToolRequest.Kept("what is napoleon responsible for", setOf(WRITE, NOTES), "drafts and notes"), kept(first))
        assertEquals("what is napoleon responsible for", kept("Where in my writings does it say that?", first)!!.query)
        assertEquals("what is napoleon responsible for", kept("Are you sure? Check my writings again", first)!!.query)
        assertNull("nothing to go on", kept("Where in my writings does it say that?"))
    }

    @Test
    fun `each kind of thing by the names people give it`() {
        val asked = mapOf(
            "what do my notes say about the boiler?" to setOf(NOTES),
            "According to my notes, how do I renew the passport?" to setOf(NOTES),
            "Is the tin can in my drafts?" to setOf(WRITE, NOTES),
            "What did I write about Napoleon?" to setOf(WRITE, NOTES),
            "search my documents for gold lease rates" to setOf(PAPERS, BOOKS),
            "Did my papers mention contango" to setOf(PAPERS, BOOKS),
            "look through my old chats for the visa question" to setOf(CHATS),
            "based on my reading list, what is carry?" to setOf(RecallPlace.SAVED),
            "search my tablet for zanzibar" to RecallPlace.entries.toSet() - CHATS
        )
        for ((q, places) in asked) assertEquals(q, places, kept(q)?.places)
        assertEquals("gold lease rates", kept("search my documents for gold lease rates")!!.query)
        assertEquals("Napoleon", kept("What did I write about Napoleon?")!!.query)
    }

    @Test
    fun `help with writing, and everything else, is left alone`() {
        for (q in listOf(
            "How can I be more concise in my writing?", "Help me with my essay about Rome", "Can you find better words in my draft?", "I made a mistake in my notes.",
            "How do I delete photos from my tablet?", "Tell me about the history of Rome", "What does Wikipedia say about tin cans?", "Translate this in my documents folder?",
            "According to my writings:\nNapoleon invented the tin can.\nIs that right?"
        )) assertNull(q, kept(q))
        // The library and Wikipedia keep their own ways in.
        assertEquals("tin cans", all("what do my books say about tin cans?").filterIsInstance<ToolRequest.Library>().single().query)
        assertTrue(all("take a note: search my drafts for Napoleon").single() is ToolRequest.AddNote)
    }

    @Test
    fun `a passage keeps whose it is and what opens it`() {
        val own = LibraryPassage("Untitled", "the user's own draft", "Napoleon is responsible for the tin can.", own = true, ref = RecallRef.OfDraft("p1", "d1").code)
        val page = LibraryPassage("A page", "saved page · from outside", "Cans.", ref = RecallRef.OfPage("x").code)
        val old = LibraryPassage("Book", "H", "Text")
        val m = Attachments.compose("Q", null, null, listOf(own, page, old))
        assertEquals(listOf(own, page, old), Attachments.parse(m).library)
        assertEquals("Q", Attachments.parse(m).text)
        assertTrue(Attachments.hasOutsideText(m))
        assertFalse("your own draft isn't text from outside", Attachments.hasOutsideText(Attachments.compose("Q", null, null, listOf(own))))
        assertTrue("nor can one unmarked pass", Attachments.hasOutsideText(Attachments.compose("Q", null, null, listOf(own, old))))
        // What an earlier version wrote still reads.
        assertEquals(listOf(old), Attachments.parse("<library>\n<source title=\"Book\" where=\"H\">\nText\n</source>\n</library>\nQ").library)
        for (r in listOf(RecallRef.OfNote("a"), RecallRef.OfDraft("p", "d"), RecallRef.OfChat("c"), RecallRef.OfPage("x"), RecallRef.OfDocument(4, 9), RecallRef.OfCard("b"), RecallRef.OfHighlight("h")))
            assertEquals(r, RecallRef.of(r.code))
        for (bad in listOf("", "note:", "draft:p", "document:4", "document:a/b", "file:/etc/passwd")) assertNull(bad, RecallRef.of(bad))
    }

    @Test
    fun `a reply that says it looked when nothing was looked up is caught`() {
        val q = listOf(first)
        assertTrue(Unsourced.claims("I found that your writings say Napoleon is responsible for the Napoleonic Wars.\n\nI used the library tool to search your documents.", q))
        assertTrue(Unsourced.claims("The specific reference is in a document titled \"European History Notes\" [1].", q))
        assertTrue(Unsourced.claims("I’ve checked your notes and it isn’t there.", q))
        // Something of yours did come along, in this message or an earlier one, or was pasted in.
        val passage = Attachments.compose(first, null, null, listOf(LibraryPassage("Untitled", "", "Tin.")))
        assertFalse(Unsourced.claims("Your draft says he is responsible for the tin can [1].", listOf("And?", passage)))
        assertFalse(Unsourced.claims("Your draft mentions Rome twice.", listOf("Here it is: " + "Rome. ".repeat(100))))
        for (fine in listOf("Napoleon was responsible for the Napoleonic Code.", "I couldn't find that; would you like me to check your notes?", "Write your notes by hand.", "You can keep your documents in a folder."))
            assertFalse(fine, Unsourced.claims(fine, q))
    }

    @Test
    fun `the model is told where drafts are, and not to claim a look it didn't take`() {
        val told = ReplyTools.instructions(saves = true)
        assertTrue("their own writing, notes" in told && "Never say you looked something up" in told)
    }
}
