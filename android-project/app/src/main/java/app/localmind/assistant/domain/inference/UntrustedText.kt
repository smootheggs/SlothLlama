package app.localmind.assistant.domain.inference

/**
 * (2.32) Text the user didn't write (a page the Lobster brought, a shared article, a document),
 * cleaned of what a reader can't see but a model can: Unicode tag characters (U+E0000 to
 * U+E007F, used to hide instructions in plain sight), zero-width and joiner characters, the
 * byte-order mark, soft hyphens, bidirectional overrides and isolates (which can make text read
 * differently from how it shows), the other invisible formatting characters, and control
 * characters other than tabs and line breaks. Everything visible stays exactly as it was:
 * Chinese, Japanese and Korean, pinyin tone marks, full-width punctuation, emoji, accents.
 *
 * This doesn't make the text trustworthy; it makes what the model reads the same as what you'd
 * see. The rest of the defence is in what the model may do with it (see ReplyTools, 2.32).
 */
object UntrustedText {

    fun clean(raw: String): String {
        if (raw.isEmpty()) return raw
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val cp = raw.codePointAt(i)
            i += Character.charCount(cp)
            if (keep(cp)) out.appendCodePoint(cp)
        }
        return out.toString()
    }

    /** How many characters [clean] would take out (for the tests and the diagnostics). */
    fun hiddenCount(raw: String): Int {
        var n = 0
        var i = 0
        while (i < raw.length) {
            val cp = raw.codePointAt(i)
            i += Character.charCount(cp)
            if (!keep(cp)) n++
        }
        return n
    }

    private fun keep(cp: Int): Boolean = when {
        cp == '\n'.code || cp == '\t'.code || cp == '\r'.code -> true
        // Tag characters: invisible copies of ASCII, the classic way to hide an instruction.
        cp in 0xE0000..0xE007F -> false
        // Control characters (C0 and C1, and DEL).
        cp < 0x20 || cp in 0x7F..0x9F -> false
        // Zero-width space, non-joiner, joiner, the direction marks.
        cp in 0x200B..0x200F -> false
        // Bidirectional embeddings and overrides; the word joiner and invisible operators; isolates.
        cp in 0x202A..0x202E || cp in 0x2060..0x2064 || cp in 0x2066..0x2069 -> false
        // Byte-order mark / zero-width no-break space, soft hyphen, Mongolian vowel separator.
        cp == 0xFEFF || cp == 0x00AD || cp == 0x180E -> false
        // Interlinear annotation marks and other "format" characters, such as variation
        // selector supplements, are kept only where they shape visible text (emoji variation
        // selectors U+FE00 to U+FE0F are visible-shaping, so they stay).
        cp in 0xFFF9..0xFFFB -> false
        else -> true
    }
}
