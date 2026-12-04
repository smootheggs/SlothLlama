package app.localmind.assistant.domain.wiki

/**
 * (1.99) What a Kiwix file's name says: Kiwix names its Wikipedia files
 * `wikipedia_<language>_<selection>_<edition>_<year>-<month>.zim`
 * (wikipedia_en_all_mini_2026-09.zim).
 */
object WikiNames {
    private val NAME = Regex("^wikipedia_([a-z]{2,3}(?:-[a-z]{2,8})?)_", RegexOption.IGNORE_CASE)
    private val EDITION = Regex("_(mini|nopic|maxi)(?:_|\\.|$)", RegexOption.IGNORE_CASE)

    private val LABELS = mapOf(
        "en" to "English", "es" to "Español", "de" to "Deutsch", "fr" to "Français", "it" to "Italiano",
        "pt" to "Português", "nl" to "Nederlands", "zh" to "中文", "yue" to "粵語", "ja" to "日本語",
        "ko" to "한국어", "ru" to "Русский", "ar" to "العربية", "hi" to "हिन्दी", "ca" to "Català"
    )

    /** The language code ("en"), or null when the file isn't a Kiwix Wikipedia. */
    fun lang(fileName: String): String? = NAME.find(fileName.trim())?.groupValues?.get(1)?.lowercase()

    /** "mini", "nopic" or "maxi", or null. */
    fun edition(fileName: String): String? = EDITION.find(fileName)?.groupValues?.get(1)?.lowercase()

    /** The language's own name ("Español"), or its code in capitals. */
    fun label(lang: String): String = LABELS[lang.lowercase()] ?: lang.uppercase()

    /** "Wikipedia · English · mini": how a file's articles say where they come from. */
    fun meta(fileName: String, title: String): String {
        val lang = lang(fileName) ?: return title.ifBlank { "Kiwix" }
        return listOfNotNull("Wikipedia", label(lang), edition(fileName)).joinToString(" · ")
    }

    /** The article on Wikipedia online, for Later and for sharing; null when the file isn't a Wikipedia. */
    fun onlineUrl(fileName: String, path: String): String? {
        val lang = lang(fileName) ?: return null
        val page = path.removePrefix("A/").trim().takeIf { it.isNotEmpty() } ?: return null
        return "https://$lang.wikipedia.org/wiki/" + WikiPaths.escape(page.replace(' ', '_'))
    }
}
