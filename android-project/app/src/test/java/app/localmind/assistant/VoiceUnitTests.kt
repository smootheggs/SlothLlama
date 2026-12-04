package app.localmind.assistant

import app.localmind.assistant.domain.voice.SpeechSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (1.88) Voice memos: cut into pieces the voice models can read, and joined back. */
class VoiceUnitTests {

    private val rate = 1_000

    /** Loud everywhere except quiet stretches at the given seconds. */
    private fun speech(seconds: Int, quietAt: List<Double> = emptyList()): FloatArray =
        FloatArray(seconds * rate) { i ->
            val t = i.toDouble() / rate
            if (quietAt.any { q -> t >= q - 0.2 && t < q + 0.2 }) 0f else if (i % 2 == 0) 0.5f else -0.5f
        }

    @Test
    fun shortRecordingIsOnePiece() {
        assertEquals(listOf(0 until 20 * rate), SpeechSegments.split(speech(20), rate))
        assertEquals(emptyList<IntRange>(), SpeechSegments.split(FloatArray(0), rate))
    }

    @Test
    fun piecesCoverEverythingInOrderAndStayShort() {
        val samples = speech(130)
        val pieces = SpeechSegments.split(samples, rate)
        assertEquals(0, pieces.first().first)
        assertEquals(samples.size - 1, pieces.last().last)
        pieces.zipWithNext().forEach { (a, b) -> assertEquals(a.last + 1, b.first) }
        pieces.forEach { assertTrue("piece of ${it.count()} samples", it.count() <= SpeechSegments.MAX_SECONDS * rate) }
        pieces.dropLast(1).forEach { assertTrue(it.count() >= SpeechSegments.MIN_SECONDS * rate) }
    }

    @Test
    fun cutsAtThePause() {
        val pieces = SpeechSegments.split(speech(40, quietAt = listOf(17.0)), rate)
        assertEquals(2, pieces.size)
        val cut = pieces[1].first.toDouble() / rate
        assertTrue("cut at $cut", cut in 16.8..17.2)
    }

    @Test
    fun joinsWithSpacesButNotBetweenCharacters() {
        assertEquals("the pin factory ten men", SpeechSegments.join(listOf(" the pin factory", "", "ten men ")))
        assertEquals("我们去吃饭吧。然后回家", SpeechSegments.join(listOf("我们去吃饭吧。", "然后回家")))
        assertEquals("我们 then home", SpeechSegments.join(listOf("我们", "then home")))
    }

    @Test
    fun clock() {
        assertEquals("0:07", SpeechSegments.clock(7))
        assertEquals("1:12", SpeechSegments.clock(72))
        assertEquals("10:00", SpeechSegments.clock(600))
    }
}
