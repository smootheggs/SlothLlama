package app.localmind.assistant

import app.localmind.assistant.domain.tools.ReplyTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 2.28: the calendar and flashcards to read, and timers, alarms and web questions to offer. */
class ReplyReachUnitTests {

    private fun call(name: String, vararg args: Pair<String, String>) =
        ReplyTools.parse("{\"name\": \"$name\", \"args\": {${args.joinToString(", ") { "\"${it.first}\": \"${it.second}\"" }}}}")

    @Test
    fun `the new tools are read, the reads as lookups and the rest as offers`() {
        for (name in listOf("calendar", "flashcards")) assertTrue(name, call(name)!!.isLookup)
        for (name in listOf("timer", "alarm", "web")) {
            val c = call(name)!!
            assertFalse(name, c.isLookup)
            assertTrue(name, name in ReplyTools.OFFERS)
        }
        // Still nothing else.
        assertNull(call("shell", "cmd" to "ls"))
        assertNull(call("send_email"))
    }

    @Test
    fun `the grammar lets the model write every tool, and no other`() {
        for (name in ReplyTools.LOOKUPS + ReplyTools.OFFERS) assertTrue(name, ReplyTools.GRAMMAR.contains("\\\"$name\\\""))
        assertFalse(ReplyTools.GRAMMAR.contains("\\\"shell\\\""))
    }

    @Test
    fun `a timer is minutes and seconds, at least a second, at most a day`() {
        assertEquals(300, ReplyTools.timerSeconds(call("timer", "minutes" to "5")!!))
        assertEquals(90, ReplyTools.timerSeconds(call("timer", "minutes" to "1", "seconds" to "30")!!))
        assertEquals(45, ReplyTools.timerSeconds(call("timer", "seconds" to "45")!!))
        assertEquals(150, ReplyTools.timerSeconds(call("timer", "minutes" to "2.5")!!))
        assertNull(ReplyTools.timerSeconds(call("timer")!!))
        assertNull(ReplyTools.timerSeconds(call("timer", "minutes" to "-3")!!))
        assertNull(ReplyTools.timerSeconds(call("timer", "minutes" to "2000")!!))
        assertNull(ReplyTools.timerSeconds(call("timer", "minutes" to "NaN")!!))
        assertNull(ReplyTools.timerSeconds(call("timer", "minutes" to "five")!!))
    }

    @Test
    fun `an alarm is a 24-hour time`() {
        assertEquals(7 to 30, ReplyTools.alarmTime(call("alarm", "time" to "07:30")!!))
        assertEquals(7 to 5, ReplyTools.alarmTime(call("alarm", "time" to "7:05")!!))
        assertEquals(23 to 59, ReplyTools.alarmTime(call("alarm", "time" to "23.59")!!))
        assertNull(ReplyTools.alarmTime(call("alarm", "time" to "24:00")!!))
        assertNull(ReplyTools.alarmTime(call("alarm", "time" to "7:60")!!))
        assertNull(ReplyTools.alarmTime(call("alarm", "time" to "seven")!!))
        assertNull(ReplyTools.alarmTime(call("alarm")!!))
    }

    @Test
    fun `the calendar is read from today, tomorrow or a date, for one to fourteen days`() {
        val today = LocalDate.of(2026, 12, 25)
        assertEquals(today to 1, ReplyTools.calendarSpan(call("calendar")!!, today))
        assertEquals(today.plusDays(1) to 1, ReplyTools.calendarSpan(call("calendar", "from" to "tomorrow")!!, today))
        assertEquals(LocalDate.of(2027, 1, 4) to 7, ReplyTools.calendarSpan(call("calendar", "from" to "2027-01-04", "days" to "7")!!, today))
        assertEquals(today to 14, ReplyTools.calendarSpan(call("calendar", "days" to "400")!!, today))
        assertEquals(today to 1, ReplyTools.calendarSpan(call("calendar", "days" to "0")!!, today))
        // Nonsense, or years away, is today.
        assertEquals(today to 1, ReplyTools.calendarSpan(call("calendar", "from" to "someday")!!, today))
        assertEquals(today to 1, ReplyTools.calendarSpan(call("calendar", "from" to "2031-01-01")!!, today))
    }

    @Test
    fun `a web question is short enough to show whole`() {
        val long = "price of gold today ".repeat(20)
        val q = ReplyTools.webQuestion(call("web", "question" to long)!!)
        assertTrue(q.length <= ReplyTools.MAX_WEB_CHARS)
        assertEquals("gold price today", ReplyTools.webQuestion(call("web", "question" to "  gold   price\\ntoday ")!!))
        // The label it's shown under has room for it.
        assertTrue("Ask the Lobster to look up: ".length + ReplyTools.MAX_WEB_CHARS <= 160 + 10)
    }

    @Test
    fun `the calendar and the web are offered only when they can be used`() {
        val bare = ReplyTools.instructions(saves = true)
        assertFalse(bare.contains("calendar {"))
        assertFalse(bare.contains("web {"))
        assertTrue(bare.contains("flashcards {"))
        assertTrue(bare.contains("timer {"))
        val all = ReplyTools.instructions(saves = true, calendar = true, web = true)
        assertTrue(all.contains("calendar {"))
        assertTrue(all.contains("web {"))
        assertTrue(all.contains("nothing private"))
        // Without saves, no offers at all.
        val none = ReplyTools.instructions(saves = false, calendar = true, web = true)
        assertFalse(none.contains("timer {"))
        assertFalse(none.contains("web {"))
        assertTrue(none.contains("calendar {"))
    }

    @Test
    fun `each suggestion says what tapping it does`() {
        assertEquals("Save it", ReplyTools.offerWords("card").first)
        assertEquals("Set it", ReplyTools.offerWords("timer").first)
        assertEquals("Set it", ReplyTools.offerWords("alarm").first)
        assertEquals("Look it up", ReplyTools.offerWords("web").first)
        assertEquals("Sent to the Lobster", ReplyTools.offerWords("web").second)
    }
}
