package app.localmind.assistant.domain.edition

/**
 * (2.11) Round-ups: a headline that gathers several stories ("The week in review: …", "Your Friday
 * briefing", "Revue de presse", "新闻速览"). One of its stories can carry a section's word while the
 * rest are about other things, so a round-up is never treated as one story. Left out (the default),
 * it's sifted out by the Lobster (1.28) and folds away here in papers printed before; kept, it stays
 * marked, and is never joined with other stories or summarised.
 *
 * It's found by words in the headline only (a story's summary may well say "what you need to know"),
 * matched as the Lobster matches section words, or by two semicolons or more in the headline. The
 * built-in words are data: you can switch any off and add your own, without an update.
 */
object Roundups {

    const val OUT = "out"
    const val KEEP = "keep"
    val CHOICES = listOf(OUT, KEEP)

    /** Your own words: as many as a section's. */
    const val MAX_ADDED = 30
    const val MAX_WORD = 60

    /**
     * Words a round-up's headline has, in the languages the Express reads. Chosen so a single story
     * doesn't trip them: "briefing" alone is often one story ("Pentagon briefing: …"), so it's a day's
     * or a morning's briefing; "Roundup" alone is also a weedkiller, so it's a news or weekly roundup.
     */
    val BUILT_IN: List<String> = listOf(
        // English
        "week in review", "week in pictures", "the week that was", "the week ahead", "week ahead:",
        "news roundup", "weekly roundup", "daily roundup", "morning roundup", "evening roundup", "weekend roundup", "roundup:", "round-up",
        "morning briefing", "evening briefing", "daily briefing", "weekly briefing", "your briefing",
        "monday briefing", "tuesday briefing", "wednesday briefing", "thursday briefing", "friday briefing", "saturday briefing", "sunday briefing",
        "things to know today", "things you need to know today", "things to start your day", "what you need to know today", "what to know today",
        "news quiz", "quiz of the week", "today's headlines", "top headlines", "headlines of the day", "news in brief", "in brief:",
        "daily digest", "weekly digest", "news digest", "morning digest", "this week's news", "the week's news", "news of the week",
        "stories of the week", "top stories this week", "best of the week", "what we're reading", "weekend reading", "weekend reads",
        "evening update", "morning update", "news wrap", "news recap", "weekly recap", "recap of the week", "morning bid", "the download:", "the morning:",
        // German
        "wochenrückblick", "jahresrückblick", "rückblick auf die woche", "die woche im überblick", "nachrichtenüberblick", "nachrichten im überblick",
        "news-überblick", "nachrichten am morgen", "nachrichten am abend", "nachrichten des tages", "news des tages", "das wichtigste am morgen",
        "das wichtigste des tages", "was heute wichtig ist", "presseschau", "der tag im überblick", "die lage am morgen", "die lage am abend",
        // French
        "revue de presse", "l'essentiel de l'actualité", "l'essentiel de l'actu", "l'essentiel du jour", "ce qu'il faut retenir", "ce qu'il faut savoir aujourd'hui",
        "la semaine en images", "la semaine en bref", "l'actu en bref", "les infos du jour", "l'actualité du jour", "récap de la semaine", "le point sur l'actualité",
        // Spanish
        "resumen de noticias", "resumen semanal", "resumen de la semana", "resumen informativo", "noticias del día", "las noticias de hoy",
        "lo que tienes que saber hoy", "lo que debes saber hoy", "lo que necesitas saber hoy", "claves del día", "repaso semanal", "repaso de la semana",
        "la semana en imágenes", "titulares del día", "portadas del día",
        // Italian
        "rassegna stampa", "le notizie del giorno", "notizie del giorno", "notizie in breve", "la settimana in breve", "il meglio della settimana", "le notizie di oggi",
        // Portuguese
        "resumo da semana", "resumo do dia", "notícias do dia", "o que você precisa saber hoje",
        // Chinese (simplified and traditional), Japanese, Korean
        "新闻速览", "要闻速览", "一周回顾", "一周要闻", "一周新闻", "每日简报", "早间新闻", "晚间新闻", "新闻早餐", "新闻摘要", "今日要闻", "要闻回顾",
        "新聞速覽", "要聞速覽", "一週回顧", "一週要聞", "每日簡報", "新聞摘要", "今日要聞",
        "ニュースまとめ", "今日のニュース", "今週のニュース", "週間ニュース",
        "뉴스 브리핑", "주간 뉴스", "오늘의 뉴스", "오늘의 주요 뉴스"
    )

    /** The words in use: the built-in ones you haven't switched off, then yours. */
    fun words(s: EditionSetup): List<String> =
        (BUILT_IN.filter { it !in s.roundupOff } + s.roundupAdded).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** What the Lobster is sent: the words when round-ups are left out, else none (kept). */
    fun inEffect(s: EditionSetup): List<String> = if (s.roundups == OUT) words(s) else emptyList()

    /** The plan with the round-up words in effect, for working out what folds away here as the Lobster would. */
    fun planWith(s: EditionSetup): EditionPlan = s.plan.copy(roundups = inEffect(s))

    /** Whether [title] is a round-up, and by what (the word, or "several stories in one headline"); null if not. */
    fun find(title: String, words: List<String>): String? {
        if (words.isEmpty()) return null
        val t = StoryRules.fold(title)
        matchers(words).firstOrNull { it.inText(t) }?.let { return it.label }
        if (title.count { it == ';' || it == '；' } >= 2) return SEVERAL
        return null
    }

    const val SEVERAL = "several stories in one headline"

    /** The words made into tests once, as a paper's every story is looked at with the same list. */
    @Volatile private var made: Pair<List<String>, List<StoryRules.Word>> = emptyList<String>() to emptyList()

    private fun matchers(words: List<String>): List<StoryRules.Word> {
        val m = made
        if (m.first == words) return m.second
        val tests = words.filter { it.isNotBlank() }.map { StoryRules.Word(it) }
        made = words to tests
        return tests
    }

    /** Your settings, kept in bounds. */
    fun clean(s: EditionSetup): EditionSetup = s.copy(
        roundups = s.roundups.takeIf { it in CHOICES } ?: OUT,
        roundupAdded = s.roundupAdded.map { it.trim().take(MAX_WORD) }.filter { it.isNotEmpty() }.distinct().take(MAX_ADDED),
        roundupOff = s.roundupOff.filter { it in BUILT_IN }.distinct()
    )
}
