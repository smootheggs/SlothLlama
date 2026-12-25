package app.localmind.assistant.domain.chat

import app.localmind.assistant.domain.attachments.Attachments
import app.localmind.assistant.domain.model.ChatMessage
import app.localmind.assistant.domain.model.MessageRole
import app.localmind.assistant.domain.model.MessageStatus
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** (2.25) What every persona is told about the moment it's answering in. */
object AssistantContext {
    private val DAY = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH)

    /**
     * "Today is Thursday, 24 December 2026 (time zone: America/Chicago)." The day only, not the
     * minute: the instructions stay the same all day, so the model's saved start still fits and a
     * reply doesn't wait while the whole chat is read again. The time comes from the date tool.
     */
    fun dateLine(today: LocalDate, zone: ZoneId): String =
        "Today is ${DAY.format(today)} (time zone: ${zone.id}). For the exact time, use the date tool or say you can't see a clock."
}

/** (2.25) The versions of a reply after Try again: where the one shown sits, and its neighbours. */
data class Versions(val index: Int, val count: Int, val previous: String?, val next: String?) {
    /** "2 / 3". */
    val label: String get() = "${index + 1} / $count"
}

object AnswerVersions {
    /** At most this many versions of one reply are kept; the oldest go first. */
    const val MAX = 5

    /** What the chat shows: everything but the versions stepped away from. */
    fun shown(messages: List<ChatMessage>): List<ChatMessage> = messages.filter { it.status != MessageStatus.ALTERNATE }

    /** The versions of [reply] (replies to the same question), or null when there's only the one. */
    fun of(reply: ChatMessage, messages: List<ChatMessage>): Versions? {
        val parent = reply.parentMessageId ?: return null
        val siblings = messages.filter { it.role == MessageRole.ASSISTANT && it.parentMessageId == parent }.sortedBy { it.createdAt }
        if (siblings.size < 2) return null
        val i = siblings.indexOfFirst { it.id == reply.id }
        if (i < 0) return null
        return Versions(i, siblings.size, siblings.getOrNull(i - 1)?.id, siblings.getOrNull(i + 1)?.id)
    }

    /** The versions of the latest reply shown, if it has any: only the last exchange can be stepped through. */
    fun forLatest(messages: List<ChatMessage>): Pair<String, Versions>? {
        val latest = shown(messages).lastOrNull { it.role == MessageRole.ASSISTANT } ?: return null
        return of(latest, messages)?.let { latest.id to it }
    }
}

/** (2.25) Asking the Lobster to look something up from a chat, and answering with what it found. */
object LookUpRules {
    const val MAX_QUESTION = 500
    const val MAX_SOURCES = 12
    private const val MAX_TITLE = 160
    private const val MAX_URL = 500

    /** The question as an order: one line, capped. */
    fun orderText(question: String): String = question.replace(Regex("\\s+"), " ").trim().take(MAX_QUESTION)

    /** The question a reply answered: your message's words, without its attachments. */
    fun questionFor(reply: ChatMessage, messages: List<ChatMessage>): String? {
        val asked = messages.firstOrNull { it.id == reply.parentMessageId }
            ?: messages.takeWhile { it.id != reply.id }.lastOrNull { it.role == MessageRole.USER }
            ?: return null
        return Attachments.parse(asked.content).text.trim().takeIf { it.isNotEmpty() }
    }

    /**
     * The Lobster's findings as a document for the model: its sources numbered (titles cleaned,
     * links only when they're http(s)), then what it wrote. It goes in as reference data, as any
     * document does, so nothing in it is taken as an instruction.
     */
    fun document(title: String, text: String, sources: List<Pair<String, String>>): String = buildString {
        append(clean(title).take(MAX_TITLE).ifBlank { "The Lobster's findings" })
        val listed = sources.take(MAX_SOURCES)
        if (listed.isNotEmpty()) {
            append("\n\nSources:")
            listed.forEachIndexed { i, (t, url) ->
                val name = clean(t).take(MAX_TITLE).ifBlank { "Source" }
                val link = url.trim().takeIf { Regex("^https?://[^\\s<>\"]+$", RegexOption.IGNORE_CASE).matches(it) }?.take(MAX_URL)
                append("\n[${i + 1}] ").append(name)
                if (link != null) append(" · ").append(link)
            }
        }
        append("\n\nFindings:\n").append(text.trim())
    }

    /** What's asked of the model with the findings attached. */
    fun prompt(question: String): String =
        "Answer my question from the Lobster's findings attached. Cite them as [1], [2] by their numbers, " +
            "and say plainly if they don't answer it.\n\nMy question: ${question.trim()}"

    private fun clean(s: String): String = s.filter { !it.isISOControl() }.replace(Regex("\\s+"), " ").trim()
}
