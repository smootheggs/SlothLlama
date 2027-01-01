package app.localmind.assistant.domain.chat

import app.localmind.assistant.domain.attachments.Attachments

/**
 * (3.0.2) A reply that speaks of having read the user's own things when nothing of them was read: "I used the library
 * tool", "your writings say", 'a document titled "European History Notes"'. Small models do this readily, and asked
 * where, name a document that doesn't exist. Whether anything was looked up is the app's to say, so it says it.
 * Plain patterns in English, kept to sayings that can only mean the user's own things; missing one costs less than a false alarm.
 */
object Unsourced {
    private const val THINGS = "writings?|notes?|notebooks?|documents?|drafts?|files|papers|library|saved pages"
    private val CLAIMS = listOf(
        Regex("\\b(?:i|i've|i have)\\s+(?:just\\s+|already\\s+)?(?:used|searched|checked|read|reviewed|looked (?:in|into|through|at))\\s+(?:through\\s+)?(?:the|your)\\s+(?:own\\s+)?(?:$THINGS)\\b"),
        Regex("\\b(?:i|i've|i have)\\s+found\\s+[^.\\n]{0,50}\\b(?:in|from)\\s+your\\s+(?:own\\s+)?(?:$THINGS)\\b"),
        Regex("\\byour\\s+(?:own\\s+)?(?:$THINGS)\\s+(?:says?|states?|mentions?|describes?|notes?|shows?|indicates?|explains?)\\b"),
        Regex("\\b(?:according to|based on)\\s+your\\s+(?:own\\s+)?(?:$THINGS)\\b"),
        Regex("\\b(?:document|notes?|file|draft|paper)\\s+(?:titled|called|named|entitled)\\s+[\"“'‘*]")
    )
    /** Words of yours this long in the chat may be the writing it speaks of. */
    private const val PASTED = 400

    /** [reply] claims it, and nothing in [before] (the question and the chat so far) brought anything of yours along. */
    fun claims(reply: String, before: List<String>): Boolean {
        val said = reply.lowercase().replace('’', '\'')
        if (CLAIMS.none { it.containsMatchIn(said) }) return false
        return before.none { Attachments.hasAttachments(it) || it.length > PASTED }
    }
}
