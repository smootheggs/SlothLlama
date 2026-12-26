package app.slothlobster.jobs

/**
 * (1.42) The Public Suffix List (publicsuffix.org, MPL-2.0; assets/psl, pinned to a commit and
 * SHA-256 in assets/psl/PINNED, refreshed with scripts/update-psl.sh): which part of a host a
 * site owns. "news.bbc.co.uk" is bbc.co.uk; "rthk.gov.hk" is rthk.gov.hk; and, from the list's
 * private section, "someone.substack.com" is the whole name, since each publisher there is its
 * own site. Longest matching rule wins, "*." rules match any one label, "!" rules are
 * exceptions; a host no rule names falls under its last label. Read as text: nothing is run.
 */
object Psl {
    class Rules(val exact: Set<String>, val wild: Set<String>, val except: Set<String>)

    @Volatile private var rules: Rules? = null

    /** Whether the list is loaded (the app loads it at start; tests may not). */
    val isLoaded: Boolean get() = rules != null

    /** [text] read as the list: one rule a line, comments and blanks skipped. */
    fun parse(text: String): Rules {
        val exact = HashSet<String>()
        val wild = HashSet<String>()
        val except = HashSet<String>()
        text.lineSequence().map { it.substringBefore(' ').substringBefore('\t').trim().lowercase() }
            .filter { it.isNotEmpty() && !it.startsWith("//") && it.length <= 253 }
            .forEach { r ->
                when {
                    r.startsWith("!") -> except += r.drop(1)
                    r.startsWith("*.") -> wild += r.drop(2)
                    else -> exact += r
                }
            }
        return Rules(exact, wild, except)
    }

    fun install(text: String) { rules = parse(text) }

    /** The registrable part of [host], or null when the list isn't loaded (or the host is itself a suffix). */
    fun registrable(host: String, with: Rules? = rules): String? {
        val r = with ?: return null
        val labels = toUnicode(host.lowercase().trim('.')).split('.').filter { it.isNotEmpty() }
        if (labels.isEmpty()) return null
        var suffixLen = 1
        for (i in labels.indices) {
            val name = labels.drop(i).joinToString(".")
            val n = labels.size - i
            if (name in r.except) { suffixLen = n - 1; break }
            val parent = labels.drop(i + 1).joinToString(".")
            if (name in r.exact || (i + 1 <= labels.size - 1 && parent in r.wild)) { suffixLen = maxOf(suffixLen, n); break }
        }
        if (labels.size <= suffixLen) return null
        return labels.takeLast(suffixLen + 1).joinToString(".")
    }

    private fun toUnicode(host: String): String =
        if ("xn--" in host) runCatching { java.net.IDN.toUnicode(host, java.net.IDN.ALLOW_UNASSIGNED) }.getOrDefault(host).lowercase() else host
}
