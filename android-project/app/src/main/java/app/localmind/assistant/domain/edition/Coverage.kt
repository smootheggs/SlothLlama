package app.localmind.assistant.domain.edition

/*
 * (2.7) How widely a story was carried: how many outlets, from how many countries and in how many
 * languages, as far as the outlet table knows them (an outlet it doesn't know counts as an outlet
 * only). Worked out on the tablet from the story's articles; nothing here is a rating.
 */

/** A story's coverage: [outlets] in all; per country (most first); languages; outlets not in the table. */
data class Coverage(
    val outlets: Int,
    val countries: List<Pair<String, Int>>,
    val langs: List<String>,
    val unknown: Int
) {
    /** "23 outlets · 9 countries · 4 languages"; "" for a story only one outlet told. */
    val line: String
        get() = if (outlets < 2) "" else listOfNotNull(
            "$outlets outlets",
            countries.size.takeIf { it >= 2 }?.let { "$it countries" },
            langs.size.takeIf { it >= 2 }?.let { "$it languages" }
        ).joinToString(" · ")
}

object Coverages {

    /** The outlets that told [story]: its own, then its articles', then those named only. */
    fun outletNames(story: EdStory): List<String> =
        (listOf(story.outlet) + story.articles.map { it.outlet } + story.also)
            .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy(Outlets::key)

    fun of(story: EdStory, setup: EditionSetup): Coverage {
        val names = outletNames(story)
        val notes = names.map { Outlets.of(setup, it) }
        val countries = notes.mapNotNull { it?.country?.takeIf { c -> c.isNotBlank() } }
            .groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
        val langs = notes.mapNotNull { it?.lang?.trim()?.lowercase()?.takeIf { l -> l.isNotBlank() } }.distinct()
        return Coverage(
            outlets = maxOf(story.outlets, names.size),
            countries = countries,
            langs = langs,
            unknown = notes.count { it == null || it.country.isBlank() }
        )
    }

    /**
     * The story's sources in order: the story itself first, then its articles. Each is a story the
     * paper's actions work on (read clean, save for later, open the page).
     */
    fun sources(story: EdStory): List<EdStory> = listOf(story.copy(articles = emptyList())) + story.articles

    /** How much of a source can be read here: "read in full · 4 min", or why not. */
    fun reading(s: EdStory, minutes: Int): String = when {
        Editions.hasClean(s) -> "read in full" + if (minutes > 0) " · $minutes min" else ""
        s.pageOnly.isNotBlank() -> "page only: ${s.pageOnly}"
        s.url.isBlank() -> "headline only"
        else -> "headline and link"
    }
}
