package app.localmind.assistant.domain.edition

import kotlinx.serialization.Serializable

/** One outlet's leaning in a ratings list. */
@Serializable
data class Rating(val outlet: String, val lean: String)

/**
 * (2.14) A list of outlets' leanings with where it's from: its name, licence and date, shown
 * wherever the spectrum uses it. The built-in one is AllSides' ratings as they stood in October
 * 2019; a file you open replaces it; your own choices in the outlet table win over both.
 */
@Serializable
data class Ratings(
    val name: String,
    val licence: String = "",
    val date: String = "",
    val ratings: List<Rating> = emptyList()
)

/** A story's outlets by leaning: how many of each, how many unrated, and whose ratings they were. */
data class Spread(
    /** Counts in [Spectrum.LEANS] order: left, lean left, center, lean right, right. */
    val counts: List<Int>,
    val unrated: Int,
    /** The outlet's leaning, by its key, for the outlets that have one. */
    val leanOf: Map<String, String>,
    /** How many were rated from each list: yours, the file, the built-in snapshot. */
    val yours: Int,
    val fromFile: Int,
    val fromBuiltIn: Int
) {
    val rated: Int get() = counts.sum()
}

/**
 * The spectrum: how the outlets that carried a story lean, by the leanings you've given them or
 * a ratings list. Nothing is judged here: this counts. A story is "mostly from one side" when at
 * least the share you set of its rated outlets lean that way (left and lean left together, or
 * right and lean right), and only once enough are rated; the same rule for both sides.
 */
object Spectrum {
    const val LEFT = "left"
    const val LEAN_LEFT = "lean left"
    const val CENTER = "center"
    const val LEAN_RIGHT = "lean right"
    const val RIGHT = "right"
    /** Set in the outlet table: rate it as no one, whatever the lists say. */
    const val NONE = "none"
    val LEANS = listOf(LEFT, LEAN_LEFT, CENTER, LEAN_RIGHT, RIGHT)

    /** "Mostly one side" at 2 in 3, 3 in 4 or 4 in 5 of the rated outlets. */
    val SHARES = listOf(67, 75, 80)
    const val MAX_RATINGS = 3_000
    const val MAX_FILE_CHARS = 1_000_000

    fun label(lean: String): String = when (lean) {
        LEFT -> "Left"; LEAN_LEFT -> "Lean left"; CENTER -> "Center"; LEAN_RIGHT -> "Lean right"; RIGHT -> "Right"
        NONE -> "Not rated"; else -> "Not rated"
    }

    /** A leaning as files write it: "left", "lean left", "left-center", "Lean Left", 1–5 (AllSides' numbers); null otherwise. */
    fun lean(raw: String): String? = when (Packs.fold(raw).trim().replace('_', ' ').replace(Regex("\\s+"), " ")) {
        "left", "l", "1" -> LEFT
        "lean left", "left-center", "left center", "center-left", "center left", "leans left", "2" -> LEAN_LEFT
        "center", "centre", "c", "3" -> CENTER
        "lean right", "right-center", "right center", "center-right", "center right", "leans right", "4" -> LEAN_RIGHT
        "right", "r", "5" -> RIGHT
        else -> null
    }

    /**
     * An outlet's name as ratings and papers are matched: lower case, accents off, without "The"
     * in front, or a trailing "(…)", and a few names the paper prints differently ("AP News").
     */
    fun key(name: String): String {
        var k = Packs.fold(name).trim().replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").removePrefix("the ").trim()
        ALIASES[k]?.let { k = it }
        return k.take(60)
    }

    private val ALIASES = mapOf(
        "ap news" to "associated press", "ap" to "associated press", "the associated press" to "associated press",
        "wsj" to "wall street journal", "nyt" to "new york times", "nytimes.com" to "new york times",
        "bbc" to "bbc news", "nbcnews.com" to "nbc news", "cnn international" to "cnn", "foxnews.com" to "fox news",
        "npr news" to "npr", "usa today network" to "usa today"
    )

    /** Ratings by key, and by key without a trailing " news" (so "BBC" finds "BBC News"). */
    class Book(list: Ratings?) {
        val ratings = list
        private val byKey = HashMap<String, String>()
        private val loose = HashMap<String, String>()
        init {
            list?.ratings?.forEach { r ->
                val k = key(r.outlet)
                byKey.putIfAbsent(k, r.lean)
                loose.putIfAbsent(k.removeSuffix(" news").trim(), r.lean)
            }
        }
        fun of(name: String): String? {
            val k = key(name)
            return byKey[k] ?: loose[k.removeSuffix(" news").trim()]
        }
        val size: Int get() = byKey.size
    }

    /** Where an outlet's leaning comes from. */
    enum class From { YOURS, FILE, BUILT_IN }

    /**
     * An outlet's leaning and where it's from: your choice in the outlet table first ("none" means
     * not rated, whatever the lists say), then the file you opened, then the built-in snapshot
     * (unless you've switched it off); null when none rates it.
     */
    fun leanOf(setup: EditionSetup, name: String, file: Book, builtIn: Book): Pair<String, From>? {
        val mine = setup.outlets.firstOrNull { Outlets.key(it.name) == Outlets.key(name) }?.lean.orEmpty()
        if (mine == NONE) return null
        if (mine in LEANS) return mine to From.YOURS
        file.of(name)?.let { return it to From.FILE }
        if (setup.spectrum.useBuiltIn) builtIn.of(name)?.let { return it to From.BUILT_IN }
        return null
    }

    /** A story's spread: each outlet that carried it once (its own article and every other outlet's). */
    fun spread(story: EdStory, setup: EditionSetup, file: Book, builtIn: Book): Spread {
        val outlets = (Coverages.sources(story).map { it.outlet } + story.also)
            .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { Outlets.key(it) }
        val counts = IntArray(LEANS.size)
        val leanOf = LinkedHashMap<String, String>()
        var unrated = 0
        var yours = 0; var fromFile = 0; var fromBuiltIn = 0
        for (o in outlets) {
            val l = leanOf(setup, o, file, builtIn)
            if (l == null) { unrated++; continue }
            counts[LEANS.indexOf(l.first)]++
            leanOf[Outlets.key(o)] = l.first
            when (l.second) { From.YOURS -> yours++; From.FILE -> fromFile++; From.BUILT_IN -> fromBuiltIn++ }
        }
        return Spread(counts.toList(), unrated, leanOf, yours, fromFile, fromBuiltIn)
    }

    const val FROM_LEFT = "left"
    const val FROM_RIGHT = "right"

    /** "left" or "right" when the story is mostly from that side by your settings, else null. */
    fun oneSided(s: Spread, setup: EditionSetup): String? {
        val p = setup.spectrum
        if (s.rated < p.minRated || s.rated == 0) return null
        val left = s.counts[0] + s.counts[1]
        val right = s.counts[3] + s.counts[4]
        // The share as the fraction it stands for (67 is two in three), so 4 of 6 counts.
        val (num, den) = when (p.share) { 67 -> 2 to 3; 80 -> 4 to 5; else -> 3 to 4 }
        return when {
            left * den >= num * s.rated -> FROM_LEFT
            right * den >= num * s.rated -> FROM_RIGHT
            else -> null
        }
    }

    /** "Mostly from the left: 9 of 17 rated lean left, 3 lean right." */
    fun oneSidedLine(s: Spread, side: String): String {
        val left = s.counts[0] + s.counts[1]
        val right = s.counts[3] + s.counts[4]
        return if (side == FROM_LEFT) "Mostly from the left: $left of ${s.rated} rated lean left, $right lean right."
        else "Mostly from the right: $right of ${s.rated} rated lean right, $left lean left."
    }

    fun oneSidedMark(side: String): String = if (side == FROM_LEFT) "Mostly from the left" else "Mostly from the right"

    /** Whose ratings a spread used, said plainly with the lists' names and dates. */
    fun credit(s: Spread, file: Ratings?, builtIn: Ratings?): String = listOfNotNull(
        s.fromFile.takeIf { it > 0 && file != null }?.let { "$it from \u201c${file!!.name}\u201d" + if (file.licence.isNotBlank()) " (${file.licence})" else "" },
        s.fromBuiltIn.takeIf { it > 0 && builtIn != null }?.let { "$it from \u201c${builtIn!!.name}\u201d" + if (builtIn.licence.isNotBlank()) " (${builtIn.licence})" else "" },
        s.yours.takeIf { it > 0 }?.let { "$it yours" }
    ).joinToString(", ").let { if (it.isBlank()) "" else "By your outlet table: $it." }

    // --- ratings files ---

    /**
     * A ratings file, read and kept in bounds: our JSON (`{ "format": "slothexpress-ratings",
     * "name", "licence", "date", "ratings": [{ "outlet", "lean" }] }`), or CSV with an outlet column
     * and a leaning column (by their headers: outlet/name/news_source/source, lean/rating/bias),
     * with "# name:", "# licence:" and "# date:" lines on top if it has them. Rows with a leaning
     * the Express doesn't know ("mixed", "allsides") are left out. Throws with a plain reason.
     */
    fun parseFile(text: String, fileName: String): Ratings {
        require(text.length <= MAX_FILE_CHARS) { "That file is too big to be a ratings list" }
        val t = text.trimStart('\uFEFF').trim()
        if (t.startsWith("{")) {
            val r = runCatching { Editions.json.decodeFromString(RatingsFile.serializer(), t) }.getOrElse { error("Not a ratings file") }
            require(r.format == FORMAT) { "Not a ratings file" }
            return bounded(Ratings(r.name.ifBlank { fileName }, r.licence, r.date, r.ratings.mapNotNull { x -> lean(x.lean)?.let { Rating(x.outlet, it) } }))
        }
        val lines = t.lines()
        val meta = lines.takeWhile { it.startsWith("#") }.associate { l ->
            l.removePrefix("#").substringBefore(':').trim().lowercase() to l.substringAfter(':', "").trim()
        }
        val rows = lines.dropWhile { it.startsWith("#") }.filter { it.isNotBlank() }.map(::csvRow)
        require(rows.size >= 2) { "No ratings in that file" }
        val head = rows.first().map { it.trim().lowercase() }
        val oi = head.indexOfFirst { it in setOf("outlet", "name", "news_source", "source", "outlet name") }
        val li = head.indexOfFirst { it in setOf("lean", "rating", "bias", "leaning", "bias_rating") }
        require(oi >= 0 && li >= 0) { "A ratings file needs an outlet column and a leaning column" }
        val list = rows.drop(1).mapNotNull { r ->
            val name = r.getOrNull(oi)?.trim().orEmpty()
            val l = r.getOrNull(li)?.let(::lean)
            if (name.isEmpty() || l == null) null else Rating(name, l)
        }
        require(list.isNotEmpty()) { "None of its rows has a leaning the Express knows (left, lean left, center, lean right, right)" }
        return bounded(Ratings(meta["name"]?.ifBlank { null } ?: fileName, meta["licence"] ?: meta["license"].orEmpty(), meta["date"].orEmpty(), list))
    }

    const val FORMAT = "slothexpress-ratings"

    @Serializable
    private data class RatingsFile(val format: String = "", val v: Int = 1, val name: String = "", val licence: String = "", val date: String = "", val ratings: List<Rating> = emptyList())

    fun bounded(r: Ratings): Ratings = r.copy(
        name = Packs.plain(r.name, 80).ifBlank { "Ratings" }, licence = Packs.plain(r.licence, 120), date = Packs.plain(r.date, 20),
        ratings = r.ratings.mapNotNull { x -> lean(x.lean)?.let { Rating(Packs.plain(x.outlet, 60), it) } }
            .filter { it.outlet.isNotBlank() }.distinctBy { key(it.outlet) }.take(MAX_RATINGS)
    )

    /** One CSV row: commas, with double quotes around a field that has one. */
    private fun csvRow(line: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                quoted && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> { cur.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> { out += cur.toString(); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out
    }
}

/** (2.14) The spectrum's settings. */
@Serializable
data class SpectrumSetup(
    val on: Boolean = true,
    /** Use the built-in October 2019 snapshot where neither you nor a file rates an outlet. */
    val builtIn: Boolean = false,
    /**
     * (2.59) You chose [builtIn] yourself, here. The snapshot is off unless you switch it on: a
     * 2019 list of US outlets says little about Hong Kong, Latin American or European news, and
     * settings saved before 2.59 had it on without anyone choosing it.
     */
    val builtInChosen: Boolean = false,
    /** "Mostly one side" at this percentage of the rated outlets… */
    val share: Int = 75,
    /** …once at least this many are rated. */
    val minRated: Int = 5,
    /** A part of the paper for stories seen mostly from one side. */
    val part: Boolean = true,
    /** The ratings file you opened, if any. */
    val file: Ratings? = null
) {
    /** (2.59) Whether the 2019 snapshot is used: only when you switched it on. */
    val useBuiltIn: Boolean get() = builtIn && builtInChosen
}
