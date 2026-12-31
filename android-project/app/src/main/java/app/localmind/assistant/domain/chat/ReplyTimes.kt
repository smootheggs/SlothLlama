package app.localmind.assistant.domain.chat

import java.util.Collections

/**
 * (2.96.1) How long each reply took to show its first word, for the line under it. The tokens/s there
 * start at the first word, so a long wait before it was never seen. Kept while the app runs only: it
 * says how the tablet is doing now, and isn't worth a place in the chat's record.
 */
object ReplyTimes {
    private const val MAX = 200
    private val waits = Collections.synchronizedMap(object : LinkedHashMap<String, Long>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > MAX
    })

    fun firstWord(messageId: String, millis: Long) { waits[messageId] = millis }

    /** "first word 4.2 s", or null when it isn't known (a reply from before the app was last opened). */
    fun label(messageId: String): String? = waits[messageId]?.let { ms ->
        "first word " + if (ms < 9_950) "%.1f s".format(ms / 1000.0) else "${(ms + 500) / 1000} s"
    }
}
