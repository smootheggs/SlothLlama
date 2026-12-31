package app.localmind.assistant.domain.books

/** (2.95) Names for a paper's copy with your notes. */
object PaperCopyRules {
    private const val MAX_NAME = 80
    private const val SUFFIX = " (with my notes).pdf"

    /**
     * A file name from the paper's title: characters that can't be in a file name (or could
     * reach another folder) become spaces, it's at most [MAX_NAME] characters before the
     * ending, and never empty or hidden.
     */
    fun fileName(title: String): String {
        val plain = buildString {
            for (c in title) append(if (c in "\\/:*?\"<>|" || c.isISOControl() || Character.getType(c) == Character.FORMAT.toInt()) ' ' else c)
        }.split(' ').filter { it.isNotEmpty() }.joinToString(" ").trimStart('.', ' ').take(MAX_NAME).trimEnd('.', ' ')
        return plain.ifEmpty { "Paper" } + SUFFIX
    }
}
