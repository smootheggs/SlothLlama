package app.localmind.assistant

import android.app.ApplicationExitInfo
import app.localmind.assistant.data.inference.ContextBudgetManager
import app.localmind.assistant.data.inference.GpuBlame
import app.localmind.assistant.data.inference.SecurePromptAssembler
import app.localmind.assistant.domain.chat.AssistantContext
import app.localmind.assistant.domain.chat.ReplyTimes
import app.localmind.assistant.domain.inference.GenerationRequest
import app.localmind.assistant.domain.tools.ReplyTools
import app.localmind.assistant.domain.tools.TimeTools
import app.localmind.assistant.domain.tools.ToolNames
import app.localmind.assistant.domain.tools.ToolRequest
import app.localmind.assistant.domain.tools.ToolRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** (2.96.1) Days counted by the tablet, not the model; and a first word that needn't wait. */
class FirstWordUnitTests {
    private val zone = ZoneId.of("America/Los_Angeles")
    private val eve = ZonedDateTime.of(2026, 12, 31, 14, 0, 0, 0, zone)
    private val asked = "How many days until my next birthday? Ask me the date"

    private fun routed(answer: String, before: String? = asked) =
        (ToolRouter.route(answer, eve, before).singleOrNull() as? ToolRequest.Computed)?.result

    @Test
    fun `a birthday sent in answer is counted from the question before it`() {
        val r = routed("August 13 1990")!!
        assertEquals("225 days until Friday 13 August 2027", r.label)
        assertEquals(ToolNames.DATES, r.tool)
        assertTrue(r.text, r.text.contains("37 years since Monday 13 August 1990"))
        for (said in listOf("13 August 1990", "It's August 13, 1990", "aug 13", "1990-08-13", "8/13/1990", "13.8.1990", "My birthday is the 13th of August")) {
            assertEquals(said, "225 days until Friday 13 August 2027", routed(said)?.label)
        }
    }

    @Test
    fun `a date is only an answer when a date was asked for`() {
        assertNull(routed("August 13 1990", before = null))
        assertNull(routed("August 13 1990", before = "Who was born on that day?"))
        // The question had its date, and was answered then.
        assertNull(routed("August 13 1990", before = "how many days until christmas"))
        // 3 April or 4 March: not guessed.
        assertNull(TimeTools.findAnswered(asked, "3/4/1990", eve))
        assertNull(TimeTools.findAnswered(asked, "What happened on August 13 1990?", eve))
        assertNull(TimeTools.findAnswered(asked, "Never mind that, tell me about the summer of August 13 1990 instead", eve))
        assertTrue(ToolRouter.route("set a timer for 10 minutes", eve, asked).single() is ToolRequest.Timer)
    }

    @Test
    fun `a birthday in one message is the next one, whatever its year`() {
        fun label(s: String) = TimeTools.find(s, eve)?.label
        assertEquals("225 days until Friday 13 August 2027", label("how many days until my birthday, august 13 1990"))
        assertEquals("225 days until Friday 13 August 2027", label("How many days from today until my birthday on August 13 1990?"))
        assertEquals("1 day until Friday 1 January 2027", label("how many days until my anniversary, 1 January 2015"))
        assertEquals("Today: Thursday 31 December 2026", label("how many days until my birthday, 31 December 1980"))
        // 29 February is kept on the 28th in other years.
        assertEquals("59 days until Sunday 28 February 2027", label("how many days until my birthday 29 february 1992"))
        // Not a day that comes round: the plain sum.
        assertEquals("Tuesday 1 December 2026 was 30 days ago", label("how many days until 2026-12-01"))
    }

    @Test
    fun `the model's own question about days is worked out`() {
        assertEquals("225 days until Friday 13 August 2027", TimeTools.between("", "2027-08-13", eve)!!.label)
        val past = TimeTools.between("", "1990-08-13", eve)!!.text
        assertTrue(past, past.contains("13289 days ago") && past.contains("225 days until Friday 13 August 2027"))
        assertEquals("30 days between 2026-01-01 and 2026-01-31", TimeTools.between("2026-01-01", "2026-01-31", eve)!!.label)
        assertNull(TimeTools.between("", "soon", eve))
        assertTrue(ReplyTools.instructions(saves = true).contains("never count days yourself"))
        assertEquals("2027-08-13", ReplyTools.parse("""{"name": "date", "args": {"to": "2027-08-13"}}""")!!.arg("to"))
    }

    @Test
    fun `what changes comes after what stays, so tomorrow's instructions start as today's do`() {
        fun system(day: LocalDate, memories: List<String>) = SecurePromptAssembler(ContextBudgetManager()).planChat(
            GenerationRequest(
                conversationId = "c", modelId = "m", personaSystemInstruction = "You are helpful.\n\nTOOLS",
                changingInstruction = AssistantContext.dateLine(day, zone), conversationSummary = null, recentMessages = emptyList(),
                retrievedPassages = emptyList(), userMemories = memories, userPrompt = "Hi"
            )
        ).systemText
        val today = system(LocalDate.of(2026, 12, 31), listOf("I play guitar"))
        val tomorrow = system(LocalDate.of(2027, 1, 1), emptyList())
        assertTrue(today, today.startsWith("You are helpful.\n\nTOOLS\n\nToday is Thursday, 31 December 2026"))
        assertTrue(today.indexOf("Today is") < today.indexOf("I play guitar"))
        assertTrue(tomorrow.startsWith("You are helpful.\n\nTOOLS\n\nToday is Friday, 1 January 2027"))
    }

    @Test
    fun `a model leaves the GPU for a crash, not for an update or being closed once`() {
        fun of(reason: Int?, doubts: Int = 1, status: Int = 9) = GpuBlame.of(reason, doubts, status)
        assertEquals(GpuBlame.Verdict.GPU, of(ApplicationExitInfo.REASON_CRASH_NATIVE))
        assertEquals(GpuBlame.Verdict.GPU, of(ApplicationExitInfo.REASON_ANR))
        assertEquals(GpuBlame.Verdict.GPU, of(null))
        assertEquals(GpuBlame.Verdict.GPU, of(ApplicationExitInfo.REASON_SIGNALED, status = 11))
        assertEquals(GpuBlame.Verdict.NOT_THE_GPU, of(ApplicationExitInfo.REASON_PACKAGE_UPDATED, doubts = 9))
        for (r in listOf(ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_LOW_MEMORY, ApplicationExitInfo.REASON_SIGNALED)) {
            assertEquals(GpuBlame.Verdict.DOUBT, of(r, 1))
            assertEquals(GpuBlame.Verdict.DOUBT, of(r, 2))
            assertEquals(GpuBlame.Verdict.GPU, of(r, GpuBlame.MAX_DOUBTS))
        }
    }

    @Test
    fun `the wait for the first word is shown under the reply`() {
        ReplyTimes.firstWord("a", 4_230)
        ReplyTimes.firstWord("b", 23_600)
        assertEquals("first word 4.2 s", ReplyTimes.label("a"))
        assertEquals("first word 24 s", ReplyTimes.label("b"))
        assertNull(ReplyTimes.label("never"))
    }
}
