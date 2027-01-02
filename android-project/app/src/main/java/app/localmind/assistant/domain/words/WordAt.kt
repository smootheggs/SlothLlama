package app.localmind.assistant.domain.words

/** (3.0.6) The word at the cursor in a text, and putting another in its place. */
object WordAt {
    private const val LONGEST = 60
    private const val NEAR = 400

    /**
     * The word [start] until [end] (a cursor, or a selection) is in or just after; a selection on one line counts as it is.
     * Not for Chinese and Japanese, which have no spaces: their dictionaries find the word.
     */
    fun range(text: String, start: Int, end: Int, language: WordLanguage?): IntRange? {
        val a = minOf(start, end).coerceIn(0, text.length)
        val z = maxOf(start, end).coerceIn(0, text.length)
        if (a < z) {
            var from = a; var to = z
            while (from < to && !text[from].isLetterOrDigit()) from++
            while (to > from && !text[to - 1].isLetterOrDigit()) to--
            return if (from < to && to - from <= LONGEST && '\n' !in text.substring(from, to)) from until to else null
        }
        var from = a; var to = a
        while (from > 0 && inWord(text, from - 1)) from--
        while (to < text.length && inWord(text, to)) to++
        if (from == to || to - from > LONGEST) return null
        // l'heure, dell'acqua: the word is what comes after.
        if (language == WordLanguage.FRENCH || language == WordLanguage.ITALIAN) {
            val cut = (from until to).firstOrNull { text[it] == '\'' || text[it] == '’' }
            if (cut != null && cut - from in 1..5 && cut + 1 < to) { if (a <= cut && cut - from > 2) to = cut else from = cut + 1 }
        }
        return from until to
    }

    /** Letters, and an apostrophe or hyphen between two of them. */
    private fun inWord(text: String, i: Int): Boolean {
        val c = text[i]
        if (c.isLetterOrDigit() || Character.getType(c) == Character.NON_SPACING_MARK.toInt()) return true
        return (c == '\'' || c == '’' || c == '-') && i > 0 && i + 1 < text.length && text[i - 1].isLetter() && text[i + 1].isLetter()
    }

    /**
     * The language of what's around [at]: a Chinese or Japanese character is never looked up as German, nor a German
     * word as Chinese, whatever most of the page is in. Null when there's too little to tell.
     */
    fun language(text: String, at: Int): WordLanguage? {
        val near = text.substring((at - NEAR).coerceIn(0, text.length), (at + NEAR).coerceIn(0, text.length))
        val c = text.getOrNull(at - 1)?.takeIf { it.isLetter() } ?: text.getOrNull(at)
        if (c != null && unspaced(c)) {
            val asian = near.filter(::unspaced)
            return if (asian.any { it in '\u3040'..'\u30ff' }) WordLanguage.JAPANESE else WordLanguage.guess(asian) ?: WordLanguage.MANDARIN
        }
        return WordLanguage.guess(near.map { if (unspaced(it)) ' ' else it }.joinToString("")) ?: WordLanguage.guess(text)?.takeIf { it.own }
    }

    /** Of a language written without spaces. */
    fun unspaced(c: Char) = c in '\u3040'..'\u30ff' || c in '\u3400'..'\u9fff' || c == '々'

    /** [new] as it stands in place of [old]: with a capital where it had one, without what the dictionary says about it. */
    fun inPlaceOf(old: String, new: String): String {
        val w = WordFinder.bare(new)
        val letters = old.filter { it.isLetter() }
        return when {
            letters.length > 1 && letters.all { it.isUpperCase() } -> w.uppercase()
            letters.firstOrNull()?.isUpperCase() == true -> w.replaceFirstChar { it.titlecase() }
            else -> w
        }
    }
}
