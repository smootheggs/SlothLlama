package app.localmind.assistant.domain.voice

/**
 * (2.50) Turns the VAD's stretches of speech into the pieces a long recording writes down.
 *
 * The VAD's own stretches are poor pieces on their own: a short "yes" is too little for a voice
 * model to place in its language, a stretch's edges can clip the first and last sounds of a word,
 * and the VAD's own cut of very long speech falls wherever its limit does. So:
 *
 * - each piece gets [preMs] of the sound before it and [postMs] after (from the recorder's own
 *   buffer), never reaching into the piece before, so no sound is written down twice;
 * - stretches that follow one another closely are joined into one piece of about [targetSeconds];
 * - a piece waiting to grow is written down once the speaker has been quiet for [quietMs], or
 *   (2.56) sooner, after [switchMs], once it already holds [switchSeconds] of speech: a longer
 *   pause is where speakers usually change language, and each piece gets its own language guess;
 * - a piece longer than [capSeconds] is cut at its quietest moments ([SpeechSegments.split]),
 *   which the recorder does with the sound in hand ([split]).
 *
 * All positions are sample indices from the start of the recording. Plain Kotlin, so it's tested
 * on the computer.
 */
class PieceCutter(
    private val rate: Int,
    val capSeconds: Int,
    private val targetSeconds: Int = TARGET_SECONDS,
    private val preMs: Int = PRE_MS,
    private val postMs: Int = POST_MS,
    private val quietMs: Int = QUIET_MS,
    private val switchMs: Int = SWITCH_MS,
    private val switchSeconds: Double = SWITCH_SECONDS
) {
    init {
        require(rate > 0 && capSeconds > 0 && targetSeconds in 1..capSeconds)
    }

    private val pre = preMs.toLong() * rate / 1000
    private val post = postMs.toLong() * rate / 1000
    private val quiet = quietMs.toLong() * rate / 1000
    private val target = targetSeconds.toLong() * rate
    private val switchGap = switchMs.toLong() * rate / 1000
    private val switchLength = (switchSeconds * rate).toLong()

    /** (2.56) [g] has enough speech to stand alone, and the pause after it is a long one. */
    private fun endsAtPause(g: LongRange, gapUntil: Long): Boolean =
        g.last + 1 - g.first >= switchLength && gapUntil - (g.last + 1) >= switchGap

    /** The speech waiting to grow: (first start, last end), or null. */
    private var group: LongRange? = null

    /** Where the last piece written down ended: the next one never starts before it. */
    private var lastEnd = 0L

    /**
     * The VAD found speech from [start], [length] samples long; [now] is how much has been heard.
     * Returns the pieces (start until end) ready to write down.
     */
    fun speech(start: Long, length: Int, now: Long): List<LongRange> {
        val end = start + length
        val out = ArrayList<LongRange>(2)
        val g = group
        group = when {
            g == null -> start until end
            // (2.56) A long pause after enough speech: a piece of its own.
            endsAtPause(g, start) -> {
                out += emit(g, now)
                start until end
            }
            // Joined, the piece (with its edges) still fits the target: it grows.
            (end - g.first) + pre + post <= target -> g.first until end
            else -> {
                out += emit(g, now)
                start until end
            }
        }
        // A stretch already at the target can't grow: written down now.
        group?.let { if (it.last + 1 - it.first + pre + post >= target) { out += emit(it, now); group = null } }
        return out
    }

    /** Called as sound comes in: a waiting piece is written down once it's been quiet a while. */
    fun tick(now: Long): List<LongRange> {
        val g = group ?: return emptyList()
        if (now - (g.last + 1) < quiet && !endsAtPause(g, now)) return emptyList()
        group = null
        return listOf(emit(g, now))
    }

    /** The recording stopped at [now]: whatever is waiting. */
    fun finish(now: Long): List<LongRange> {
        val g = group ?: return emptyList()
        group = null
        return listOf(emit(g, now))
    }

    private fun emit(g: LongRange, now: Long): LongRange {
        val from = maxOf(g.first - pre, lastEnd, 0L)
        val to = minOf(g.last + 1 + post, maxOf(now, g.last + 1))
        lastEnd = to
        return from until to
    }

    /** [samples] of one piece as the parts to write down, each at most [capSeconds]. */
    fun split(samples: FloatArray): List<IntRange> =
        SpeechSegments.split(samples, rate, maxSeconds = capSeconds, minSeconds = (capSeconds / 2).coerceAtLeast(1))

    companion object {
        /** What joined pieces aim for: long enough to place, short enough to write down soon. */
        const val TARGET_SECONDS = 12
        const val PRE_MS = 300
        const val POST_MS = 250
        /** A waiting piece is written down after this long without speech. */
        const val QUIET_MS = 1500
        /** (2.56) A pause this long ends a piece that already holds [SWITCH_SECONDS] of speech. */
        const val SWITCH_MS = 850
        const val SWITCH_SECONDS = 4.5
    }
}
