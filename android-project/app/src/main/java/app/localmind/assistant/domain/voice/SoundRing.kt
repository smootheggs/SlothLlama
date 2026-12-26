package app.localmind.assistant.domain.voice

/**
 * (2.50) The last [capacity] samples a recording heard, so a piece can be taken with a little of
 * the sound before and after it. Positions count from the start of the recording; anything older
 * than [capacity] is gone. Not thread-safe: the recorder's own thread uses it.
 */
class SoundRing(private val capacity: Int) {
    init { require(capacity > 0) }

    private val buf = FloatArray(capacity)

    /** Samples heard so far. */
    var total = 0L
        private set

    fun append(samples: FloatArray, count: Int = samples.size) {
        for (i in 0 until count) {
            buf[(total % capacity).toInt()] = samples[i]
            total++
        }
    }

    /** The oldest position still held. */
    val oldest: Long get() = maxOf(0L, total - capacity)

    /** The samples in [range], clamped to what's still held (empty if none of it is). */
    fun copy(range: LongRange): FloatArray {
        val from = maxOf(range.first, oldest)
        val to = minOf(range.last + 1, total)
        if (to <= from) return FloatArray(0)
        return FloatArray((to - from).toInt()) { i -> buf[((from + i) % capacity).toInt()] }
    }
}
