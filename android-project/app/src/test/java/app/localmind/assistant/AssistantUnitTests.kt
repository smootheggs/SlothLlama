package app.localmind.assistant

import app.localmind.assistant.domain.chat.AnswerVersions
import app.localmind.assistant.domain.chat.AssistantContext
import app.localmind.assistant.domain.chat.LookUpRules
import app.localmind.assistant.domain.model.ChatMessage
import app.localmind.assistant.domain.model.MessageRole
import app.localmind.assistant.domain.model.MessageStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** (2.25) The assistant: the date it's told, versions of a reply, and looking things up. */
class AssistantUnitTests {

    private fun user(id: String, text: String, at: Long) = ChatMessage(id, "c", MessageRole.USER, text, createdAt = at)
    private fun reply(id: String, parent: String, at: Long, status: MessageStatus = MessageStatus.COMPLETE) =
        ChatMessage(id, "c", MessageRole.ASSISTANT, "answer $id", status = status, parentMessageId = parent, createdAt = at)

    @Test
    fun theDateLineNamesTheDayAndZoneButNotTheMinute() {
        val line = AssistantContext.dateLine(LocalDate.of(2026, 12, 24), ZoneId.of("America/Chicago"))
        assertTrue(line.startsWith("Today is Thursday, 24 December 2026 (time zone: America/Chicago)."))
        assertFalse(Regex("\\d{1,2}:\\d{2}").containsMatchIn(line))
    }

    @Test
    fun versionsAreTheRepliesToTheSameQuestion() {
        val msgs = listOf(
            user("u1", "hi", 1), reply("a1", "u1", 2),
            user("u2", "and?", 3), reply("a2", "u2", 4, MessageStatus.ALTERNATE), reply("a3", "u2", 5, MessageStatus.ALTERNATE), reply("a4", "u2", 6)
        )
        val shown = AnswerVersions.shown(msgs)
        assertEquals(listOf("u1", "a1", "u2", "a4"), shown.map { it.id })
        val (id, v) = AnswerVersions.forLatest(msgs)!!
        assertEquals("a4", id)
        assertEquals("3 / 3", v.label)
        assertEquals("a3", v.previous)
        assertNull(v.next)
        assertNull(AnswerVersions.of(msgs[1], msgs))
    }

    @Test
    fun steppingBackShowsTheEarlierVersionInPlace() {
        val msgs = listOf(user("u", "q", 1), reply("a", "u", 2), reply("b", "u", 3, MessageStatus.ALTERNATE))
        val v = AnswerVersions.forLatest(msgs)!!.second
        assertEquals("1 / 2", v.label)
        assertEquals("b", v.next)
    }

    @Test
    fun theQuestionForAReplyIsYourWordsWithoutAttachments() {
        val msgs = listOf(user("u", "[[document:Notes.pdf]]\nWhat's new in it?", 1), reply("a", "u", 2))
        assertEquals("[[document:Notes.pdf]]\nWhat's new in it?".let { app.localmind.assistant.domain.attachments.Attachments.parse(it).text }, LookUpRules.questionFor(msgs[1], msgs))
        val orphan = reply("x", "gone", 3)
        assertEquals("[[document:Notes.pdf]]\nWhat's new in it?".let { app.localmind.assistant.domain.attachments.Attachments.parse(it).text }, LookUpRules.questionFor(orphan, msgs + orphan))
    }

    @Test
    fun anOrderIsOneShortLine() {
        assertEquals("who won  the game".replace("  ", " "), LookUpRules.orderText("  who won\n\n the game "))
        assertEquals(LookUpRules.MAX_QUESTION, LookUpRules.orderText("x".repeat(2000)).length)
    }

    @Test
    fun findingsNumberTheirSourcesAndKeepOnlyWebLinks() {
        val doc = LookUpRules.document(
            "ECB\u0000 decision", "The ECB cut rates.",
            listOf("ECB press release" to "https://ecb.europa.eu/x", "Odd" to "javascript:alert(1)", "\nReuters\t" to "http://reuters.com/y")
        )
        assertTrue(doc.startsWith("ECB decision"))
        assertTrue("[1] ECB press release · https://ecb.europa.eu/x" in doc)
        assertTrue("[2] Odd\n" in doc)
        assertFalse("javascript" in doc)
        assertTrue("[3] Reuters · http://reuters.com/y" in doc)
        assertTrue(doc.endsWith("Findings:\nThe ECB cut rates."))
        val many = LookUpRules.document("t", "x", (1..30).map { "s$it" to "https://e.com/$it" })
        assertFalse("[13]" in many)
    }

    @Test
    fun thePromptAsksForNumberedCitations() {
        val p = LookUpRules.prompt("What changed?")
        assertTrue("[1]" in p && p.endsWith("My question: What changed?"))
    }

    @Test
    fun theGeneralAssistantHasItsFullBrief() {
        val brief = app.localmind.assistant.domain.persona.BuiltInPersonas.GENERAL_ASSISTANT.systemInstruction
        assertTrue(brief.startsWith("You are SlothLlama"))
        assertTrue("Look it up" in brief && "Never invent" in brief)
        assertTrue(brief.length < 2_000)
    }
}
