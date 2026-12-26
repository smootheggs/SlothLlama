package app.localmind.assistant.domain.sync

/**
 * (2.41) Memories from your other devices go into every chat as your own words, so a few kinds of
 * arrival wait for a look instead of landing at once: one longer than [MAX_QUIET_CHARS], and all
 * of a sync's new ones when it brings more than [MAX_QUIET_BATCH] at a time (a damaged or misused
 * device would show itself that way). The rest land as before, and changes to ones you have do too.
 */
object MemoryReview {
    const val MAX_QUIET_CHARS = 200
    const val MAX_QUIET_BATCH = 10
    /** A memory waiting this long is let go (it comes back if it's still on the other device). */
    const val KEEP_DAYS = 30L
    /** Declined memories remembered, so they don't come back to ask again. */
    const val MAX_DECLINED = 500

    /** Which of a sync's [newOnes] (texts of memories not here yet) wait for review: their indexes. */
    fun waiting(newOnes: List<String>): Set<Int> =
        if (newOnes.size > MAX_QUIET_BATCH) newOnes.indices.toSet()
        else newOnes.indices.filter { newOnes[it].length > MAX_QUIET_CHARS }.toSet()
}
