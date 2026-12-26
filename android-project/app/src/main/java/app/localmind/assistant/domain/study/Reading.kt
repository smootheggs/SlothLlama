package app.localmind.assistant.domain.study

/**
 * (2.65) How much of a text you already know, and real sentences for your cards: both from words
 * already found in the text by the dictionaries' own tap lookup (the longest word at each place,
 * its endings undone for Japanese), so this file only counts and picks. No model is asked.
 */
object Reading {
    /** A word found in a text: its dictionary form and where it was met. */
    data class Found(val term: String, val at: Int, val length: Int)

    /**
     * A text's coverage: the share of its words (by occurrence) you know, and the new ones, most
     * frequent first. (2.68) [known] and [words] leave grammar words out; [withGrammar] is the
     * share counting them as well. Grammar words are never in [newWords].
     */
    data class Coverage(
        val known: Double,
        val words: Int,
        val newWords: List<Pair<String, Int>>,
        val withGrammar: Double = known,
        val grammarWords: Int = 0
    ) {
        fun share(countGrammar: Boolean): Double = if (countGrammar) withGrammar else known
    }

    /** A flashcard counts as known once FSRS expects it to last this long (days at 90% recall)… */
    const val KNOWN_STABILITY_DAYS = 21.0

    /** (2.68) …and you'd still recall it today with at least this chance: a card long unreviewed has faded. */
    const val KNOWN_RECALL = 0.8

    fun isKnown(stability: Double, recallToday: Double): Boolean =
        stability >= KNOWN_STABILITY_DAYS && recallToday >= KNOWN_RECALL

    /**
     * Coverage of [found] against [known] (dictionary forms you know: mature cards, words marked
     * known). Single kana are left out (particles and okurigana aren't vocabulary); so is anything
     * in [ignore]. [grammar] words are counted only in [Coverage.withGrammar]. Null with fewer than
     * [MIN_WORDS] words other than grammar words.
     */
    fun coverage(found: List<Found>, known: Set<String>, ignore: Set<String> = emptySet(), grammar: Set<String> = emptySet()): Coverage? {
        val all = found.map { it.term }.filter { counts(it) && it !in ignore }
        val words = all.filter { it !in grammar }
        if (words.size < MIN_WORDS) return null
        val k = words.count { it in known }
        val fresh = words.filter { it !in known }.groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value }
        return Coverage(k.toDouble() / words.size, words.size, fresh, all.count { it in known }.toDouble() / all.size, all.size - words.size)
    }

    private fun counts(term: String): Boolean = term.isNotBlank() && !(term.length == 1 && term[0].isKana())

    private fun Char.isKana() = this in '\u3041'..'\u309f' || this in '\u30a0'..'\u30ff'

    private const val MIN_WORDS = 20

    /** A sentence from something you've read, with where it came from. */
    data class Example(val sentence: String, val source: String, val at: Long)

    /** A source of sentences: its title, its text, when it was read or published. */
    data class Source(val title: String, val text: String, val at: Long)

    private val SENTENCE = Regex("(?<=[。！？!?.])\\s*|\\n+")

    /**
     * Fresh sentences that use [forms] (the word as you study it and any form it took, e.g. 食べる
     * and 食べました), from [sources], newest first: the shortest whole sentence in each source
     * between [MIN_CHARS] and [MAX_CHARS] characters, one per source, at most [max].
     * A form in a spaced language must stand as a whole word, in any case.
     */
    fun examples(forms: Set<String>, sources: List<Source>, max: Int = 3): List<Example> {
        val wanted = forms.filter { it.isNotBlank() }
        if (wanted.isEmpty()) return emptyList()
        // A word in a spaced language matches whole words only (rat isn't in ratifier); Chinese and
        // Japanese, written without spaces, match where the characters appear.
        val matchers = wanted.map { f ->
            if (f.any { it.isLetter() && it.code < 0x2E80 }) Regex("(?<![\\p{L}\\p{M}])" + Regex.escape(f) + "(?![\\p{L}\\p{M}])", RegexOption.IGNORE_CASE)
            else null
        }
        fun uses(sentence: String) = wanted.indices.any { i -> matchers[i]?.containsMatchIn(sentence) ?: (wanted[i] in sentence) }
        return sources.sortedByDescending { it.at }.mapNotNull { s ->
            s.text.split(SENTENCE).asSequence().map { it.trim() }
                .filter { it.length in MIN_CHARS..MAX_CHARS && uses(it) }
                .minByOrNull { it.length }?.let { Example(it, s.title.take(80), s.at) }
        }.distinctBy { it.sentence }.take(max)
    }

    private const val MIN_CHARS = 8
    private const val MAX_CHARS = 90
}
