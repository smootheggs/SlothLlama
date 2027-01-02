package app.localmind.assistant

import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteCopy
import app.localmind.assistant.domain.notes.NoteHistory
import app.localmind.assistant.domain.notes.TextDiff
import app.localmind.assistant.domain.notes.TextDiff.In
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** (3.0.7) Which copies of a note are kept, and how two of them are set side by side. */
class NoteHistoryUnitTests {
    private val min = 60_000L
    private fun note(text: String, at: Long = 0, created: Long = 0) = Note("n", text, created, at)
    private fun copy(at: Long, text: String = "t$at") = NoteCopy(at, text)

    @Test
    fun whatIsWorthKeeping() {
        fun keeps(old: Note, new: String, last: Long?, now: Long) = NoteHistory.keeps(old, old.copy(text = new, updatedAt = now), last, now)
        assertTrue("left alone, then changed", keeps(note("a", at = 0), "b", null, 5 * min))
        assertFalse("still writing", keeps(note("a", at = 4 * min), "b", 0, 5 * min))
        assertTrue("writing for ten minutes", keeps(note("a", at = 10 * min), "b", 0, 10 * min + 1))
        assertFalse(keeps(note("a", at = 10 * min), "b", 3 * min, 10 * min + 1))
        assertTrue("a lot gone at once", keeps(note("x".repeat(200), at = min), "", min, min + 1))
        assertFalse("the same words", keeps(note("a", at = 0), "a", null, 99 * min))
        assertFalse("nothing to keep", keeps(note("", at = 0), "a", null, 99 * min))
        assertFalse("its strokes have their own undo", keeps(note("a", at = 0).copy(ink = "i"), "b", null, 99 * min))
    }

    @Test
    fun fiftyAndNoMore() {
        var all = emptyList<NoteCopy>()
        for (i in 1..200L) all = NoteHistory.add(all, copy(i * 10 * min))
        assertEquals(50, all.size)
        assertEquals("the newest ones are all there", (191..200L).map { it * 10 * min }.reversed(), all.take(10).map { it.at })
        assertEquals("and the first", 10 * min, all.last().at)
        assertEquals(all.sortedByDescending { it.at }, all)
        assertEquals("the same words twice are one copy", all, NoteHistory.add(all, all[0].copy(at = 9_999 * min)))
        val big = (1..5L).fold(emptyList<NoteCopy>()) { a, i -> NoteHistory.add(a, copy(i, "$i" + "x".repeat(400_000))) }
        assertEquals("very long ones, fewer", listOf(5L, 4L, 3L), big.map { it.at })
        assertEquals(listOf(3L, 2L, 1L), NoteHistory.merge(listOf(copy(3), copy(1)), listOf(copy(2), copy(1))).map { it.at })
    }

    @Test
    fun aCopyGoesBackIntoItsNote() {
        val n = note("now", at = 9, created = 1).copy(pinned = true)
        val c = NoteCopy(3, "then", checklist = listOf(CheckItem("a")), outside = true)
        val back = c.into(n)
        assertEquals("then", back.text); assertTrue(back.pinned && back.outside); assertEquals(1L, back.createdAt); assertEquals(1, back.checklist.size)
    }

    @Test
    fun whatACopyChanged() {
        fun said(a: String, b: String) = NoteHistory.summary(copy(2, b), copy(1, a))
        assertEquals("+2 lines", said("a", "a\nb\nc")); assertEquals("−1 line", said("a\nb", "a")); assertEquals("1 line changed", said("a\nb", "a\nc"))
        assertEquals("+1 line, 1 line changed", said("a\nb", "a\nc\nd")); assertEquals("put in another order", said("a\nb", "b\na"))
        assertEquals("the earliest kept", NoteHistory.summary(copy(1), null))
    }

    @Test
    fun daysLeft() {
        val day = 86_400_000L
        assertEquals(30, NoteHistory.daysLeft(0, 0)); assertEquals(30, NoteHistory.daysLeft(0, day - 1)); assertEquals(1, NoteHistory.daysLeft(0, 30 * day - 1))
        assertEquals("a clock set back", 30, NoteHistory.daysLeft(5 * day, 0))
        assertFalse(NoteHistory.isOver(0, 30 * day - 1)); assertTrue(NoteHistory.isOver(0, 30 * day))
    }

    @Test
    fun aFileNameIsNeverAPath() {
        assertEquals("day-2027-01-01.json", NoteHistory.fileName("day-2027-01-01"))
        for (id in listOf("../x", "a/b", "", "x".repeat(65), "é", "a.b")) assertTrue(id, Regex("h[0-9a-f]{64}\\.json").matches(NoteHistory.fileName(id)))
    }

    @Test
    fun twoTextsSideBySide() {
        fun d(a: String, b: String) = TextDiff.of(a, b).map { it.text to it.of }
        assertEquals(listOf("the " to In.BOTH, "red" to In.FIRST, "blue" to In.SECOND, " fox" to In.BOTH), d("the red fox", "the blue fox"))
        assertEquals(listOf("a\n" to In.BOTH, "b\n" to In.FIRST, "c" to In.BOTH), d("a\nb\nc", "a\nc"))
        assertEquals(listOf("我" to In.BOTH, "很" to In.FIRST, "不" to In.SECOND, "高兴" to In.BOTH), d("我很高兴", "我不高兴"))
        assertEquals(listOf("making " to In.BOTH, "48,000 pins a day" to In.FIRST, "a lot of pins" to In.SECOND, ", where" to In.BOTH), d("making 48,000 pins a day, where", "making a lot of pins, where"))
        assertEquals(listOf("x" to In.SECOND), d("", "x")); assertEquals(emptyList<Any>(), d("", "")); assertEquals(listOf("x" to In.BOTH), d("x", "x"))
        // Whatever they are, each comes back whole.
        val r = java.util.Random(7)
        repeat(300) {
            fun any() = (0 until r.nextInt(30)).joinToString("") { listOf("a", "b ", "\n", "é", "中", ",", "  ", "word")[r.nextInt(8)] }
            val a = any(); val b = any(); val p = TextDiff.of(a, b)
            assertEquals(a, p.filter { it.of != In.SECOND }.joinToString("") { it.text }); assertEquals(b, p.filter { it.of != In.FIRST }.joinToString("") { it.text })
        }
        // The longest a note can be, all of it different, in good time.
        val t = System.nanoTime(); TextDiff.of((1..20_000).joinToString(" ") { "a$it" }, (1..20_000).joinToString(" ") { "b$it" })
        TextDiff.of((1..9_000).joinToString("\n") { "a$it" }, (1..9_000).joinToString("\n") { "b$it" })
        assertTrue((System.nanoTime() - t) / 1_000_000 < 3_000)
    }
}
