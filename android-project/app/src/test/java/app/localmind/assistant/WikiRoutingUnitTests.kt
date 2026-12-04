package app.localmind.assistant

import app.localmind.assistant.domain.tools.ReplyTools
import app.localmind.assistant.domain.tools.ToolRequest
import app.localmind.assistant.domain.tools.ToolRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

/** 2.0: questions for Wikipedia reach it, and the model is offered it. */
class WikiRoutingUnitTests {

    private fun library(text: String): String? =
        ToolRouter.route(text, ZonedDateTime.now()).filterIsInstance<ToolRequest.Library>().firstOrNull()?.query

    @Test
    fun `look up with nowhere named searches the library and Wikipedia`() {
        assertEquals("the kind of government the country of Venezuela has", library("Look up the kind of government the country of Venezuela has"))
        assertEquals("Simón Bolívar", library("Could you look up Simón Bolívar?"))
    }

    @Test
    fun `Wikipedia named anywhere sends the question there`() {
        assertEquals("what is the kind of government in Venezuela", library("According to Wikipedia what is the kind of government in Venezuela?"))
        assertEquals("the Andes", library("What does Wikipedia say about the Andes?"))
        assertEquals("Venezuela's population", library("Venezuela's population according to Wikipedia"))
    }

    @Test
    fun `Chinese words, notes and the calendar keep their own tools`() {
        assertEquals(null, library("look up 拿铁"))
        assertEquals(null, library("look up my notes"))
        assertEquals(null, library("look it up"))
        assertEquals(null, library("what's the capital of Venezuela"))
    }

    @Test
    fun `the model is told about Wikipedia only when it's there`() {
        assertTrue(ReplyTools.instructions(saves = false, wiki = true).contains("wikipedia {\"title\", \"find\"}"))
        assertTrue(ReplyTools.parse("{\"name\": \"wikipedia\", \"args\": {\"title\": \"Venezuela\", \"find\": \"government\"}}")?.isLookup == true)
    }
}
