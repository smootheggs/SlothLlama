package app.localmind.assistant.domain.chat

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * (2.24) A saved prompt: typed as "/name" in the composer, it's replaced by its [text] when the
 * message goes, with whatever you wrote after the name below it.
 */
@Serializable
data class SavedPrompt(
    /** What you type after "/": lower-case letters, digits and hyphens. */
    val name: String,
    /** The instruction it stands for. */
    val text: String,
    /** A few words shown beside the name in the list. */
    val hint: String = ""
)

/** (2.24) The rules for saved prompts, kept apart from Android so they can be tested. */
object SlashPrompts {
    const val MAX_PROMPTS = 50
    const val MAX_NAME = 24
    const val MAX_TEXT = 2_000
    const val MAX_HINT = 60
    /** At most this many suggestions show at once. */
    const val SHOWN = 5

    val DEFAULTS: List<SavedPrompt> = listOf(
        SavedPrompt("summarize", "Summarize this in five short lines, the main point first.", "Five lines, the point first"),
        SavedPrompt("simply", "Explain this simply, as to a smart friend new to the subject, with one everyday example.", "As to a smart friend"),
        SavedPrompt("proofread", "Proofread this: fix spelling, grammar and clumsy phrasing, keep my voice and meaning, then list the main changes.", "Fix it, keep my voice"),
        SavedPrompt("reply", "Draft a short, friendly reply to this message. Keep my tone; leave a [gap] where you'd need a detail from me.", "A short reply to a message"),
        SavedPrompt("steps", "Turn this into clear, numbered steps, one action each.", "Numbered steps"),
        SavedPrompt("proscons", "Give the main pros and cons of this, then a one-line verdict.", "Pros, cons and a verdict"),
        SavedPrompt("translate", "Translate this. If it's in English, translate it into Mandarin Chinese with Pinyin; otherwise into English. Keep the tone.", "To or from English")
    )

    /** 1 to [MAX_NAME] (24) letters, digits and hyphens. */
    private val NAME = Regex("^[a-z0-9-]{1,24}\$")

    /** [raw] as a prompt name ("Sum Up!" → "sum-up"), or null if nothing usable is left. */
    fun cleanName(raw: String): String? {
        val n = raw.trim().removePrefix("/").lowercase()
            .replace(Regex("[\\s_]+"), "-")
            .filter { it in 'a'..'z' || it in '0'..'9' || it == '-' }
            .trim('-')
            .take(MAX_NAME)
        return n.takeIf { NAME.matches(it) }
    }

    /** One prompt made safe to keep: its name cleaned, text and hint trimmed and capped; null if it can't be. */
    fun clean(p: SavedPrompt): SavedPrompt? {
        val name = cleanName(p.name) ?: return null
        val text = p.text.trim().take(MAX_TEXT)
        if (text.isEmpty()) return null
        return SavedPrompt(name, text, p.hint.replace('\n', ' ').trim().take(MAX_HINT))
    }

    /** A list made safe to keep: each cleaned, the first of any name kept, at most [MAX_PROMPTS]. */
    fun clean(list: List<SavedPrompt>): List<SavedPrompt> =
        list.mapNotNull(::clean).distinctBy { it.name }.take(MAX_PROMPTS)

    /**
     * The prompts to suggest while you type a name: only while the box holds "/" and letters with
     * no space yet. Names starting with what's typed come first, then names containing it.
     */
    fun suggestions(input: String, prompts: List<SavedPrompt>): List<SavedPrompt> {
        if (!input.startsWith("/") || input.any { it.isWhitespace() }) return emptyList()
        val typed = input.removePrefix("/").lowercase()
        val starts = prompts.filter { it.name.startsWith(typed) }
        val contains = prompts.filter { typed.isNotEmpty() && typed in it.name && it !in starts }
        return (starts + contains).take(SHOWN)
    }

    /** The prompt named at the start of [input] ("/summarize …"), if there is one. */
    fun leading(input: String, prompts: List<SavedPrompt>): SavedPrompt? {
        if (!input.startsWith("/")) return null
        val name = input.removePrefix("/").takeWhile { !it.isWhitespace() }.lowercase()
        return prompts.firstOrNull { it.name == name }
    }

    /**
     * What's sent for [input]: a known "/name" at the start becomes its text, with the rest (if
     * any) below a blank line. Anything else goes as typed.
     */
    fun expand(input: String, prompts: List<SavedPrompt>): String {
        val p = leading(input, prompts) ?: return input
        val rest = input.trimStart().removePrefix("/").dropWhile { !it.isWhitespace() }.trim()
        return if (rest.isEmpty()) p.text else "${p.text}\n\n$rest"
    }
}

/** (2.24) How long replies are in a chat. */
enum class ReplyLength(val id: String, val label: String) {
    SHORT("short", "Short"), NORMAL("normal", "Normal"), DETAILED("detailed", "Detailed");

    companion object {
        fun of(id: String?): ReplyLength = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

object ReplyLengthRules {
    const val SHORT_MAX_TOKENS = 400
    const val DETAILED_MAX_TOKENS = 2_048

    /** What the model is told for [length]; nothing for Normal (the persona's own style). */
    fun instruction(length: ReplyLength): String? = when (length) {
        ReplyLength.SHORT -> "Reply length: short. Answer in two or three sentences, or a few bullet points, unless the user asks for more."
        ReplyLength.NORMAL -> null
        ReplyLength.DETAILED -> "Reply length: detailed. Give a thorough answer: cover the important points, use short headings or lists where they help, and include an example."
    }

    /** The most tokens a reply may run to: Short caps it, Detailed lifts it, within a quarter of [context]. */
    fun maxTokens(length: ReplyLength, personaMax: Int, context: Int): Int {
        val wanted = when (length) {
            ReplyLength.SHORT -> minOf(personaMax, SHORT_MAX_TOKENS)
            ReplyLength.NORMAL -> personaMax
            ReplyLength.DETAILED -> maxOf(personaMax, DETAILED_MAX_TOKENS)
        }
        val ceiling = if (context > 0) maxOf(personaMax, context / 4) else wanted
        return wanted.coerceAtMost(ceiling).coerceAtLeast(64)
    }
}

/** (2.24) How full the model's context is, for the chat's top bar. */
data class ContextMeter(val used: Int, val size: Int) {
    enum class Level { ROOMY, FILLING, FULL }

    val fraction: Float get() = if (size <= 0) 0f else (used.toFloat() / size).coerceIn(0f, 1f)

    val level: Level
        get() = when {
            fraction >= 0.9f -> Level.FULL
            fraction >= 0.75f -> Level.FILLING
            else -> Level.ROOMY
        }

    /** "2.3K of 6K". */
    val label: String get() = "${short(used)} of ${short(size)}"

    companion object {
        /** 950 → "950", 2,340 → "2.3K", 16,384 → "16K". */
        fun short(n: Int): String = when {
            n < 1000 -> "$n"
            n < 10_000 -> {
                val tenths = (n / 100.0).roundToInt()
                if (tenths % 10 == 0) "${tenths / 10}K" else "${tenths / 10}.${tenths % 10}K"
            }
            else -> "${(n / 1000.0).roundToInt()}K"
        }
    }
}

/**
 * (2.40, 2.51) Text pasted into the chat box. Typed words are yours; a page or an e-mail pasted in
 * isn't, and could carry instructions meant for the model. So pastes are noticed, and once they
 * add up to [MIN_CHARS] or more still in the box, they can be made outside text (a document of
 * their own) with one tap.
 *
 * (2.51) Counted across pastes, so a page put in a few lines at a time is noticed too. A change
 * counts as a paste only when it puts in [CHUNK_CHARS] or more at once outside the keyboard's
 * composing region: typing, swiping, a picked suggestion and voice typing all grow or replace
 * that region (or add a few letters at a time), while a paste, from the menu or the keyboard's
 * clipboard, is committed whole. Some Chinese and Japanese keyboards keep the pinyin or romaji in
 * their own bar and commit a whole clause at once, so text that's mostly CJK needs
 * [CJK_CHUNK_CHARS] in one change.
 */
object Pastes {
    const val MIN_CHARS = 200
    /** (2.51) The least one change must put in to count as a paste. */
    const val CHUNK_CHARS = 20
    /** (2.51) The same for text that's mostly Chinese or Japanese (a clause committed at once is shorter). */
    const val CJK_CHUNK_CHARS = 40

    /**
     * What one change to the box put in, when it's a paste: the text between what stayed the
     * same at either end, if that's [min] or more and doesn't touch [composing] (the keyboard's
     * composing region in [after], start until end); null for typing, deleting and small edits.
     */
    fun inserted(before: String, after: String, composing: IntRange? = null, min: Int = CHUNK_CHARS): String? {
        if (after.length - before.length < min) return null
        var start = 0
        val most = minOf(before.length, after.length)
        while (start < most && before[start] == after[start]) start++
        var end = 0
        while (end < most - start && before[before.length - 1 - end] == after[after.length - 1 - end]) end++
        val stop = after.length - end
        if (composing != null && !composing.isEmpty() && composing.first < stop && start <= composing.last) return null
        val added = after.substring(start, stop)
        val text = added.trim()
        val cjk = text.count { isCjk(it) }
        val least = if (min == CHUNK_CHARS && cjk * 2 >= text.length) CJK_CHUNK_CHARS else min
        return added.takeIf { text.length >= least }
    }

    private fun isCjk(c: Char): Boolean = when (Character.UnicodeScript.of(c.code)) {
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL -> true
        else -> c in "。，、！？；：「」『』（）…"
    }

    /** The pastes still in [box], each once, in order. */
    fun still(pastes: List<String>, box: String): List<String> = pastes.distinct().filter { it in box }

    /** The pastes in [box] when together they're long enough to offer; null otherwise. */
    fun offered(pastes: List<String>, box: String): List<String>? =
        still(pastes, box).takeIf { left -> left.sumOf { it.trim().length } >= MIN_CHARS }

    /** The box without [pasted] (its first appearance), tidied; null if it's no longer there. */
    fun without(box: String, pasted: String): String? {
        val at = box.indexOf(pasted)
        if (at < 0) return null
        return (box.substring(0, at) + " " + box.substring(at + pasted.length)).replace(Regex("[ \\t]{2,}"), " ").trim()
    }

    /** (2.51) The box without each of [pastes] (tidied once, at the end); null if any is no longer there. */
    fun withoutAll(box: String, pastes: List<String>): String? {
        var rest = box
        for (p in pastes) {
            val at = rest.indexOf(p)
            if (at < 0) return null
            rest = rest.substring(0, at) + " " + rest.substring(at + p.length)
        }
        return rest.replace(Regex("[ \\t]{2,}"), " ").trim()
    }
}
