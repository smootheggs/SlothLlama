package app.localmind.assistant

import app.localmind.assistant.domain.voice.PieceCutter
import app.localmind.assistant.domain.voice.Recordings
import app.localmind.assistant.domain.voice.SoundRing
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.50: long recordings' pieces are sized for the voice model, with their edges kept. */
class PieceCutterUnitTests {
    private val rate = 1000 // one sample a millisecond keeps the arithmetic readable

    @Test
    fun `a piece keeps a little sound before and after it`() {
        val c = PieceCutter(rate, capSeconds = 16)
        assertEquals(emptyList<LongRange>(), c.speech(5_000, 2_000, now = 7_400))
        // Quiet for 1.5 s after its end: written down, 300 ms before and 250 ms after.
        assertEquals(listOf(4_700L until 7_250L), c.tick(8_500))
    }

    @Test
    fun `stretches close together are joined up to about twelve seconds`() {
        val c = PieceCutter(rate, capSeconds = 16)
        assertTrue(c.speech(0, 3_000, 3_400).isEmpty())
        assertTrue(c.speech(3_600, 3_000, 7_000).isEmpty())
        assertTrue(c.speech(7_200, 3_000, 10_600).isEmpty())
        // This one would take it past 12 s: the first three go, and it waits.
        assertEquals(listOf(0L until 10_450L), c.speech(10_800, 3_000, 14_200))
        assertEquals(listOf(10_500L until 14_050L), c.finish(14_200))
    }

    @Test
    fun `a longer pause after enough speech starts a new piece`() {
        val c = PieceCutter(rate, capSeconds = 16)
        // 5 s of speech, then a 0.9 s pause: the next stretch starts a piece of its own.
        assertTrue(c.speech(0, 5_000, 5_400).isEmpty())
        assertEquals(listOf(0L until 5_250L), c.speech(5_900, 2_000, 8_300))
        // After 2 s of speech, the same pause doesn't: it's too short to stand alone.
        assertTrue(c.speech(8_800, 2_000, 11_200).isEmpty())
        // While waiting, 0.85 s of quiet ends a piece long enough; less doesn't.
        val d = PieceCutter(rate, capSeconds = 16)
        d.speech(0, 5_000, 5_400)
        assertTrue(d.tick(5_800).isEmpty())
        assertEquals(listOf(0L until 5_250L), d.tick(5_850))
    }

    @Test
    fun `no sound is written down twice`() {
        val c = PieceCutter(rate, capSeconds = 16, targetSeconds = 4)
        val a = c.speech(0, 3_900, 4_300)
        val b = c.speech(4_000, 3_900, 8_300)
        assertEquals(listOf(0L until 4_150L), a)
        // Its 300 ms before would reach 3,700: it starts where the last piece ended instead.
        assertEquals(listOf(4_150L until 8_150L), b)
    }

    @Test
    fun `a long stretch is cut to the cap at its quietest moments`() {
        val c = PieceCutter(16, capSeconds = 16)
        val sound = FloatArray(16 * 30) { i -> if (i in 16 * 14 until 16 * 15) 0f else 0.5f }
        val parts = c.split(sound)
        assertTrue(parts.all { it.last + 1 - it.first <= 16 * 16 })
        assertEquals(sound.size, parts.sumOf { it.last + 1 - it.first })
        // The cut falls in the quiet second.
        assertTrue(parts.first().last + 1 in 16 * 14..16 * 15)
    }

    @Test
    fun `the end of the recording limits a piece's after`() {
        val c = PieceCutter(rate, capSeconds = 16)
        c.speech(1_000, 2_000, 3_100)
        assertEquals(listOf(700L until 3_100L), c.finish(3_100))
    }

    @Test
    fun `SenseVoice's pieces are shorter than Whisper's`() {
        assertTrue(Recordings.SENSE_VOICE_PIECE_SECONDS < Recordings.MAX_PIECE_SECONDS)
        assertTrue(PieceCutter.TARGET_SECONDS < Recordings.SENSE_VOICE_PIECE_SECONDS)
    }

    @Test
    fun `the ring keeps the newest sound by its place in the recording`() {
        val r = SoundRing(5)
        r.append(floatArrayOf(1f, 2f, 3f))
        assertArrayEquals(floatArrayOf(2f, 3f), r.copy(1L until 3L), 0f)
        r.append(floatArrayOf(4f, 5f, 6f, 7f))
        assertEquals(2L, r.oldest)
        assertArrayEquals(floatArrayOf(3f, 4f, 5f, 6f, 7f), r.copy(0L until 10L), 0f)
        assertEquals(0, r.copy(0L until 2L).size)
    }
}
