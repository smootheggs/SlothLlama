package app.localmind.assistant.domain.voice

/**
 * (1.88) Long recordings, written down in pieces. The voice models read about half a minute at a
 * time (Whisper stops at 30 seconds), so a voice memo is cut into pieces of at most [MAX_SECONDS],
 * each cut made at the quietest moment between [MIN_SECONDS] and [MAX_SECONDS] so a word isn't
 * split in two. The pieces' words are joined back with a space, or none between Chinese or
 * Japanese characters. Plain Kotlin, so it's tested on the computer.
 */
object SpeechSegments {
    const val MAX_SECONDS = 25
    const val MIN_SECONDS = 12
    /** The longest voice memo, and the longest audio file written down (10 minutes). */
    const val MEMO_SECONDS = 600

    /** How long the quiet stretch a cut looks for is, in 100 ms frames. */
    private const val QUIET_FRAMES = 3

    /**
     * The pieces of [samples] (mono, [rate] per second) as index ranges, in order, covering all
     * of it. Empty for no samples.
     */
    fun split(samples: FloatArray, rate: Int, maxSeconds: Int = MAX_SECONDS, minSeconds: Int = MIN_SECONDS): List<IntRange> {
        require(rate > 0 && maxSeconds > 0 && minSeconds in 1..maxSeconds)
        if (samples.isEmpty()) return emptyList()
        val most = maxSeconds * rate
        val frame = (rate / 10).coerceAtLeast(1)
        val out = ArrayList<IntRange>()
        var start = 0
        while (samples.size - start > most) {
            val from = start + minSeconds * rate
            val to = start + most
            out += start until quietest(samples, from, to, frame).also { start = it }
        }
        out += start until samples.size
        return out
    }

    /** The middle of the quietest [QUIET_FRAMES]-frame stretch in [from, to), as a sample index. */
    private fun quietest(samples: FloatArray, from: Int, to: Int, frame: Int): Int {
        val frames = (to - from) / frame
        if (frames < QUIET_FRAMES) return to
        val energy = DoubleArray(frames) { f ->
            var sum = 0.0
            val s = from + f * frame
            for (i in s until minOf(s + frame, samples.size)) sum += samples[i] * samples[i]
            sum
        }
        var best = 0
        var bestSum = Double.MAX_VALUE
        var window = 0.0
        for (f in 0 until frames) {
            window += energy[f]
            if (f >= QUIET_FRAMES) window -= energy[f - QUIET_FRAMES]
            // Ties go to the later stretch, so pieces stay as long as they can.
            if (f >= QUIET_FRAMES - 1 && window <= bestSum) {
                bestSum = window
                best = f - QUIET_FRAMES + 1
            }
        }
        return (from + best * frame + QUIET_FRAMES * frame / 2).coerceIn(from, to)
    }

    /** The pieces' words as one text: a space between pieces, none between CJK characters. */
    fun join(parts: List<String>): String {
        val out = StringBuilder()
        for (raw in parts) {
            val p = raw.trim()
            if (p.isEmpty()) continue
            if (out.isNotEmpty() && !(isCjk(out.last()) && isCjk(p.first()))) out.append(' ')
            out.append(p)
        }
        return out.toString()
    }

    /** "0:07", "1:12", "10:00". */
    fun clock(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }

    private fun isCjk(c: Char): Boolean {
        if (c in "。，、！？；：「」『』（）…") return true
        return when (Character.UnicodeScript.of(c.code)) {
            Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> true
            else -> false
        }
    }
}
