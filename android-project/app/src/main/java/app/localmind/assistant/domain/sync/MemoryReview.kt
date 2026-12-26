package app.localmind.assistant.domain.sync

/**
 * (2.41, 2.45) Memories from your other devices go into every chat as your own words, so every
 * new one waits for a look before it's used: a working injection fits in a few dozen characters,
 * and memories change rarely enough that a look costs little. (An edit arrives as a new memory,
 * so it waits too.) Only deletions, and a change of letter case to one you have, apply at once.
 */
object MemoryReview {
    /** A memory waiting this long is let go (it comes back if it's still on the other device). */
    const val KEEP_DAYS = 30L
    /** Declined memories remembered, so they don't come back to ask again. */
    const val MAX_DECLINED = 500

    /** Which of a sync's [newOnes] (texts of memories not here yet) wait for review: all of them. */
    fun waiting(newOnes: List<String>): Set<Int> = newOnes.indices.toSet()
}
