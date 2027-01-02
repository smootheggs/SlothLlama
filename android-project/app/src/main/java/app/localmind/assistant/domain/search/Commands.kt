package app.localmind.assistant.domain.search

/**
 * (2.83) Search everything as a command palette: the places and the things to do, found by their
 * words as you type ("drill", "compile", "safety"), each with where it lives, so a search once
 * teaches the way there. [id] is what the app opens or does; a command only ever opens a page or
 * changes a setting of the app's own. Anything that would act in the world, or go online, opens
 * the page where you check it first (the house rule): there's no command that sends.
 */
data class Command(val id: String, val title: String, val where: String, val words: List<String>, val kind: Kind = Kind.GO) {
    enum class Kind { GO, DO }
}

object Commands {
    const val MAX_SHOWN = 6

    /** Every command, by id. The ids starting "go:" name a page; the rest are actions. */
    val ALL: List<Command> = listOf(
        Command("go:HOME", "Home", "The first place", listOf("home", "start")),
        Command("go:TODAY", "Today", "Beside Home", listOf("today", "daily note", "to do", "tasks", "list", "day", "due")),
        Command("go:SUGGEST", "Suggestions", "Today", listOf("suggestions", "suggested", "make flashcards", "file papers", "tag notes", "assistant")),
        Command("go:CHAT", "Chats", "A place", listOf("chats", "conversations", "talk")),
        Command("do:new-chat", "New chat", "The + on the rail, or Home", listOf("new chat", "ask", "start a chat"), Command.Kind.DO),
        Command("go:PERSONAS", "Personas", "The gear's menu", listOf("personas", "tutors", "trader", "scribe", "grill", "drill", "assistant")),
        Command("go:FLASHCARDS", "Flashcards", "Learn", listOf("flashcards", "cards", "review", "due", "spaced repetition", "fsrs")),
        Command("go:DICTIONARY", "Dictionary", "Learn", listOf("dictionary", "look up", "word", "cedict", "jmdict", "kanji", "stroke order", "thesaurus", "synonyms", "antonyms", "translate", "meaning", "german", "french", "spanish", "italian", "english")),
        Command("go:CORE", "Core words", "Learn", listOf("core words", "frequency", "hsk", "vocabulary", "conjugation")),
        Command("go:PINYIN", "The Pinyin table", "Learn", listOf("pinyin", "tones", "syllables")),
        Command("go:PRACTICE", "Practice", "Learn", listOf("practice", "corrections", "repeat after me", "drill")),
        Command("go:CODE", "Code", "Learn", listOf("code", "python", "exercises", "lessons", "termux", "programming")),
        Command("go:MUSIC", "Music", "Learn", listOf("music", "tuner", "metronome", "chords", "scales", "songbook", "guitar", "saxophone", "ear")),
        Command("go:BOOKS", "Library", "Know", listOf("library", "slothbooks", "books", "shelf", "papers", "insights")),
        Command("go:WIKI", "Wikipedia", "Know › Library", listOf("wikipedia", "encyclopedia", "article")),
        Command("go:EDITION", "The Sloth Express", "Know", listOf("news", "paper", "edition", "express", "headlines", "stories")),
        Command("go:ATLAS", "Atlas", "Know", listOf("atlas", "map", "world", "country", "countries")),
        Command("go:READER", "Later", "Know", listOf("later", "read later", "reader", "saved pages")),
        Command("go:DESK", "Markets", "Know › The world", listOf("markets", "slothdesk", "desk", "trading", "rules", "ideas", "gold", "prices", "yields")),
        Command("go:SPORTS", "Sports", "Know › The world", listOf("sports", "games", "odds", "leagues", "nba", "football")),
        Command("go:ECON", "Econometrics", "SlothDesk › Calculators", listOf("econometrics", "regression", "csv", "statistics")),
        Command("go:ASK", "Ask my tablet", "Know › Your own", listOf("ask", "question", "answer", "my tablet", "sources", "what did i")),
        Command("go:NOTES", "Notes", "Know › Your own", listOf("notes", "notepad", "handwriting", "recording", "quote")),
        Command("go:WRITE", "Write", "Know › Your own", listOf("write", "writing", "draft", "project", "binder", "compile", "epub", "word", "pdf", "manuscript")),
        Command("go:CALC", "Calculator", "Home", listOf("calculator", "sums", "maths", "math")),
        Command("go:LOBSTER", "The Lobster", "Home", listOf("lobster", "mailbox", "catch", "orders", "research", "fetch", "watch", "online")),
        Command("go:MODELS", "Models", "The gear's menu", listOf("models", "gguf", "gpu", "vulkan", "opencl", "llama")),
        Command("go:SAFETY", "Safety check", "Models", listOf("safety", "canary", "canaries", "check the model")),
        Command("go:DEVICES", "Devices in step", "Settings", listOf("devices", "sync", "in step", "syncthing")),
        Command("go:SETTINGS", "Settings", "The gear", listOf("settings", "preferences", "options", "backup", "memory", "voice")),
        Command("do:compact-rail", "Compact rail, on or off", "The gear's menu", listOf("compact rail", "rail", "icons only"), Command.Kind.DO),
        Command("do:theme-dark", "OLED black", "The gear's menu › Look", listOf("dark", "black", "oled", "theme", "night"), Command.Kind.DO),
        Command("do:theme-light", "White", "The gear's menu › Look", listOf("light", "white", "theme", "day"), Command.Kind.DO)
    )

    /**
     * The commands for [query], best first: a title starting with the query, then a word of it
     * starting with the query, then a word containing it. Every word of the query must match
     * somewhere. Nothing for an empty query (the search shows your recent ones instead).
     */
    fun match(query: String, all: List<Command> = ALL): List<Command> {
        val words = SearchRules.words(query)
        if (words.isEmpty()) return emptyList()
        val whole = SearchRules.fold(query.trim())
        return all.mapNotNull { c ->
            val title = SearchRules.fold(c.title)
            val texts = (listOf(title) + c.words.map(SearchRules::fold))
            if (!words.all { w -> texts.any { w in it } }) return@mapNotNull null
            val score = when {
                title.startsWith(whole) -> 0
                texts.any { t -> t.split(' ').any { it.startsWith(words.first()) } } -> 1
                else -> 2
            }
            c to score
        }.sortedWith(compareBy({ it.second }, { it.first.kind != Command.Kind.GO })).map { it.first }.take(MAX_SHOWN)
    }
}
