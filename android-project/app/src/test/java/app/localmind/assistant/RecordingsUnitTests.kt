package app.localmind.assistant

import app.localmind.assistant.domain.voice.Recordings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.44: long recordings, written down piece by piece with their times. */
class RecordingsUnitTests {

    @Test
    fun `times read as minutes and seconds, hours when there are any`() {
        assertEquals("0:07", Recordings.stamp(7_400))
        assertEquals("12:34", Recordings.stamp(754_000))
        assertEquals("1:02:03", Recordings.stamp(3_723_000))
    }

    @Test
    fun `a kept piece reads back, a damaged line doesn't`() {
        val p = Recordings.Piece(12_000, 20_500, "我们开始吧。")
        assertEquals(p, Recordings.decode(Recordings.encode(p)))
        assertNull(Recordings.decode("{\"startMs\":12000,\"endMs\":"))
        assertNull(Recordings.decode("{\"startMs\":5,\"endMs\":1,\"text\":\"x\"}"))
    }

    @Test
    fun `the note lists each piece after its time, in order`() {
        val notes = Recordings.asNotes("Recording · 25 Dec", listOf(
            Recordings.Piece(65_000, 70_000, "Second."),
            Recordings.Piece(3_000, 9_000, "First."),
            Recordings.Piece(80_000, 81_000, "  ")
        ))
        assertEquals(listOf("Recording · 25 Dec\n\n[0:03] First.\n[1:05] Second."), notes)
        assertTrue(Recordings.asNotes("x", emptyList()).isEmpty())
    }

    @Test
    fun `a very long recording becomes a few notes, each within a note's size`() {
        val pieces = (0 until 900).map { Recordings.Piece(it * 4_000L, it * 4_000L + 3_000, "word ".repeat(30)) }
        val notes = Recordings.asNotes("Recording", pieces)
        assertTrue(notes.size > 1)
        assertTrue(notes.all { it.length <= Recordings.NOTE_CHARS })
        assertTrue(notes.first().startsWith("Recording (part 1 of ${notes.size})"))
    }

    @Test
    fun `without the VAD, a full buffer is cut, keeping the last piece growing`() {
        val rate = 16_000
        assertTrue(Recordings.cutsWithoutVad(FloatArray(10 * rate), rate).isEmpty())
        val cuts = Recordings.cutsWithoutVad(FloatArray(40 * rate) { if (it / rate == 20) 0f else 0.3f }, rate)
        assertEquals(1, cuts.size)
        assertEquals(0, cuts.first().first)
    }
}
