package app.localmind.assistant.domain.voice

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * (2.44) Long recordings: a talk, a lesson, a meeting, up to [MAX_MINUTES]. Speech is cut where
 * the speaker pauses (Silero VAD, or the quietest moment when the VAD model isn't there), each
 * piece written down as the recording goes on, and kept with its time as soon as it's written,
 * so an app closed by Android at minute 45 loses at most the piece being spoken.
 */
object Recordings {
    const val MAX_MINUTES = 60
    /** A piece is cut at most this long, where the speaker pauses if they do (Whisper reads 30 s). */
    const val MAX_PIECE_SECONDS = 25
    /**
     * (2.50) SenseVoice's pieces are kept shorter: it was trained on short clips, and over about
     * 20 seconds it starts dropping words. 16 s leaves room for a piece's edges.
     */
    const val SENSE_VOICE_PIECE_SECONDS = 16
    /** (2.50) The VAD's own limit on one stretch of speech; longer ones are cut at their quietest. */
    const val VAD_MAX_SPEECH_SECONDS = 30
    /** A note's room for a recording, with a margin under the note's own limit. */
    const val NOTE_CHARS = 95_000

    /** The languages a recording can be written down in: (code, name). "auto" guesses. */
    val LANGUAGES: List<Pair<String, String>> = listOf(
        "auto" to "Guess",
        "en" to "English",
        "zh" to "Mandarin",
        "yue" to "Cantonese",
        "ja" to "Japanese",
        "ko" to "Korean",
        "es" to "Spanish",
        "de" to "German",
        "fr" to "French",
        "it" to "Italian"
    )

    /** One written-down piece: where it starts and ends in the recording, and its words. */
    @Serializable
    data class Piece(val startMs: Long, val endMs: Long, val text: String)

    /** What a recording is: kept beside its pieces, so a cut-short one can be finished later. */
    @Serializable
    data class Meta(val id: String, val startedAt: Long, val language: String, val endedAt: Long = 0)

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(p: Piece): String = json.encodeToString(Piece.serializer(), p)

    /** A kept line back as a piece; null for a damaged line (one cut short as the app closed). */
    fun decode(line: String): Piece? = runCatching { json.decodeFromString(Piece.serializer(), line) }.getOrNull()
        ?.takeIf { it.startMs >= 0 && it.endMs >= it.startMs }

    fun encodeMeta(m: Meta): String = json.encodeToString(Meta.serializer(), m)
    fun decodeMeta(s: String): Meta? = runCatching { json.decodeFromString(Meta.serializer(), s) }.getOrNull()

    /** "0:07", "12:34", "1:02:03". */
    fun stamp(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }

    /**
     * The recording as note text: a heading, then each piece on its own line after its time, in
     * order. Split into parts when it's longer than a note holds; each part says which it is.
     */
    fun asNotes(heading: String, pieces: List<Piece>): List<String> {
        val lines = pieces.sortedBy { it.startMs }.filter { it.text.isNotBlank() }
            .map { "[${stamp(it.startMs)}] ${it.text.trim()}" }
        if (lines.isEmpty()) return emptyList()
        val parts = ArrayList<StringBuilder>()
        var current = StringBuilder()
        for (line in lines) {
            if (current.isNotEmpty() && current.length + line.length + 1 > NOTE_CHARS - heading.length - 20) {
                parts += current
                current = StringBuilder()
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(line.take(NOTE_CHARS - heading.length - 20))
        }
        parts += current
        return parts.mapIndexed { i, body ->
            val head = if (parts.size > 1) "$heading (part ${i + 1} of ${parts.size})" else heading
            "$head\n\n$body"
        }
    }

    /**
     * Without the VAD model: where to cut a buffer of [samples] that has reached [capSeconds]:
     * the pieces to write down now (all but the last, which keeps growing).
     */
    fun cutsWithoutVad(samples: FloatArray, rate: Int, capSeconds: Int = MAX_PIECE_SECONDS): List<IntRange> {
        if (samples.size < capSeconds * rate) return emptyList()
        val pieces = SpeechSegments.split(samples, rate, maxSeconds = capSeconds, minSeconds = (capSeconds / 2).coerceAtLeast(1))
        return if (pieces.size > 1) pieces.dropLast(1) else pieces
    }
}
