package app.localmind.assistant.domain.settings

import app.localmind.assistant.domain.search.SearchRules

/**
 * (2.83) Settings in four groups, and a search over them. Each of Settings' sections belongs to a
 * group by its title; a search finds a section by its title or the words of what's in it. The
 * sections themselves (their wording, where they're kept) don't change: only the way in.
 */
object SettingsGroups {
    enum class Group(val label: String, val about: String) {
        LOOK("Look & layout", "Theme, Home, the bar's fifth place, Chinese size, the touches"),
        MODELS("Models & memory", "The assistant, the model engine, memory"),
        PRIVATE("Privacy, devices & backups", "The privacy screen, backups, devices in step"),
        LEARNING("Learning & voice", "Tutors, flashcards, voices and dictation"),
        ABOUT("About", "Version, sources, diagnostics")
    }

    private val SECTIONS: Map<String, Pair<Group, List<String>>> = mapOf(
        "Appearance" to (Group.LOOK to listOf("theme", "dark", "light", "white", "oled", "black", "full screen", "compact rail", "rail", "touches", "game mode", "game assistant", "legion", "performance mode")),
        "Home" to (Group.LOOK to listOf("home", "favourites", "pinned", "places", "fifth", "bar", "word of the day", "idiom", "almanac")),
        "Chinese" to (Group.LOOK to listOf("chinese", "simplified", "traditional", "pinyin", "jyutping", "character size")),
        "Assistant" to (Group.MODELS to listOf("assistant", "tools", "look things up", "calendar", "suggestions", "starters", "web")),
        "Model engine" to (Group.MODELS to listOf("model", "engine", "gpu", "vulkan", "opencl", "threads", "context", "thinking")),
        "Memory" to (Group.MODELS to listOf("memory", "remember", "inbox", "facts")),
        "Privacy" to (Group.PRIVATE to listOf("privacy", "screenshots", "secure", "privacy screen", "lock")),
        "Backup" to (Group.PRIVATE to listOf("backup", "restore", "export", "import", "password", "weekly")),
        "Tutors" to (Group.LEARNING to listOf("tutors", "drill", "corrections", "languages", "partner")),
        "Flashcards" to (Group.LEARNING to listOf("flashcards", "cards", "new cards", "review", "reverse", "reminder")),
        "Voice" to (Group.LEARNING to listOf("voice", "speech", "dictation", "read aloud", "whisper", "sensevoice", "tts")),
        "About" to (Group.ABOUT to listOf("about", "version", "diagnostics", "licences", "sources", "crash"))
    )

    /** Whether any section matches [query]. */
    fun anyMatch(query: String): Boolean = SECTIONS.keys.any { matches(it, query) }

    /** The group a section belongs to; one this list doesn't know is shown under Look & layout. */
    fun groupOf(title: String): Group = SECTIONS[title]?.first ?: Group.LOOK

    /** Every word of [query] in the section's title, its group's name or the words of what's in it. */
    fun matches(title: String, query: String): Boolean {
        val words = SearchRules.words(query)
        if (words.isEmpty()) return true
        val (group, keys) = SECTIONS[title] ?: (Group.LOOK to emptyList())
        val texts = (listOf(title, group.label) + keys).map(SearchRules::fold)
        return words.all { w -> texts.any { w in it } }
    }

    /** What's open: a group, a search, both or neither (the four groups to pick from). */
    data class View(val group: Group? = null, val query: String = "", val all: Boolean = false) {
        /** Whether the section titled [title] is shown. [all]: everything, as before 2.83. */
        fun shows(title: String): Boolean = when {
            all -> true
            query.isNotBlank() -> matches(title, query)
            else -> group != null && groupOf(title) == group
        }
    }
}
