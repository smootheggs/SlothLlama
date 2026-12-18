package app.localmind.assistant.domain.edition

/**
 * (1.97) A story and your rules, worked out on the tablet the way the Lobster's Sift does it:
 * which stories a rule made since the paper was printed now folds away; which stories go to
 * Later; the words a "Not for this section" can leave out; and the words a followed story's
 * section looks for. Everything here is plain matching of words: nothing is ever run.
 */
object StoryRules {

    // --- words, matched as the Lobster matches them ---

    private fun isCjk(c: Char) = c in '぀'..'ヿ' || c in '㐀'..'䶿' || c in '一'..'鿿' || c in '豈'..'﫿' || c in '가'..'힯'

    /** Folded as the Lobster folds: lower case, accents off, curly quotes straight. */
    fun fold(s: String): String = Sections.fold(s)

    /**
     * A word's test, as the Lobster's: whole words, a stem with "*" (four letters or more),
     * Chinese, Japanese and Korean found inside the text.
     */
    class Word(val label: String) {
        private val f = fold(label)
        private val cjk = f.any(::isCjk)
        private val re: Regex? = if (cjk || f.trimEnd('*').trim().isEmpty()) null else {
            val stem = f.endsWith('*') && f.trimEnd('*').trim().length >= 4
            val body = f.trimEnd('*').trim().split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
            val tail = if (stem) "[\\p{L}\\p{N}]*" else ""
            Regex("(^|[^\\p{L}\\p{N}])" + body + tail + "($|[^\\p{L}\\p{N}])")
        }

        /** In [folded] text (already folded). */
        fun inText(folded: String): Boolean = when {
            cjk -> folded.contains(f.trimEnd('*'))
            re == null -> false
            else -> re.containsMatchIn(folded)
        }
    }

    private fun words(list: List<String>) = list.filter { it.isNotBlank() }.map(::Word)

    private fun outletKey(s: String) = fold(s).trim()

    // --- what your rules now leave out ---

    /**
     * Why your rules leave this story out now, or null: an outlet left out (everywhere or in its
     * section), a muted word, a round-up (2.11, with Roundups.planWith), or one of its section's
     * never words. A paper printed before the rule
     * still has the story; it folds away there, as it will be left out of the next paper.
     */
    fun leftOut(story: EdStory, section: EditionSection?, plan: EditionPlan): String? {
        val o = outletKey(story.outlet)
        if (o.isNotEmpty() && (plan.muteOutlets.any { outletKey(it) == o } || section?.neverFrom.orEmpty().any { outletKey(it) == o })) {
            return "you left out ${story.outlet.take(40)}"
        }
        val text = fold(story.title + "\n" + story.summary)
        words(plan.mute).firstOrNull { it.inText(text) }?.let { return "muted: ${it.label}" }
        // (2.11) A round-up of several stories, when they're left out (the words come with the plan).
        Roundups.find(story.title, plan.roundups)?.let { return "a round-up: ${it.take(40)}" }
        words(section?.never.orEmpty()).firstOrNull { it.inText(text) }?.let { return "never: ${it.label}" }
        return null
    }

    // --- Later ---

    const val TO_PAPER = "paper"
    const val TO_BOTH = "both"
    const val TO_LATER = "later"

    /** A fetch order per paper at most this many: a Later-only section can't flood the mailbox. */
    const val MAX_FETCH = 4

    /**
     * The stories a paper puts on Later: those of each section going to Later (or to the paper and
     * Later), with its stories that went up to the top stories (Lobster 1.19), less any your rules
     * now leave out. Sections are matched by name, as the paper names them.
     */
    fun forLater(e: EditionOut, plan: EditionPlan): List<EdStory> {
        val byName = plan.sections.associateBy { it.name }
        return e.sections.flatMap { sec ->
            val s = byName[sec.name] ?: return@flatMap emptyList()
            if (s.to != TO_BOTH && s.to != TO_LATER) return@flatMap emptyList()
            val up = sec.inTop.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            val tops = e.top.filter { t -> t.url.trim() in up || t.title.trim() in up }
            (sec.stories + tops).filter { leftOut(it, s, plan) == null }
        }.distinctBy(Editions::storyKey)
    }

    /** What to do with each story going to Later: keep it at once, have it fetched, or leave it. */
    data class LaterPlan(val keep: List<EdStory>, val fetch: List<EdStory>, val skip: List<EdStory>)

    /**
     * Read clean: kept at once. Not read yet, with a plain web link: fetched by the Lobster (up to
     * [max]). A page the Lobster couldn't read, or a Google News link (which opens only in a
     * browser), stays in the paper. A link already on Later (even archived) is never added again.
     */
    fun laterPlan(stories: List<EdStory>, known: (String) -> Boolean, max: Int = MAX_FETCH): LaterPlan {
        val keep = ArrayList<EdStory>()
        val fetch = ArrayList<EdStory>()
        val skip = ArrayList<EdStory>()
        for (s in stories) {
            if (s.url.isBlank() || known(s.url)) continue
            when {
                Editions.hasClean(s) -> keep += s
                fetchable(s) && fetch.size < max -> fetch += s
                else -> skip += s
            }
        }
        return LaterPlan(keep, fetch, skip)
    }

    /** A story the Lobster could fetch: not tried and failed with the paper, a plain https link, not Google News. */
    fun fetchable(s: EdStory): Boolean {
        if (s.pageOnly.isNotBlank() || !s.url.startsWith("https://") || s.url.length > 2000) return false
        val host = s.url.substringAfter("://").substringBefore('/').substringBefore('?').lowercase()
        return host.isNotEmpty() && host != "news.google.com" && !host.endsWith(".news.google.com")
    }

    // --- a headline's words ---

    /** Words that say nothing about what a story is (in the languages the paper reads most). */
    private val STOP: Set<String> = """
        the and for with from into over under after before amid about than that this these those what when where which while who whom whose why how
        are was were been being has have had not but its it's his her their our your you they them she him will would could should may might must can
        says said say new more most less some any all one two three just also only very much many off out now then here there via per vs
        next last first year years week weeks day days today
        los las del por para con una uno unos unas que como mas pero sus esta este estos estas ese esa son fue han hay sin sobre entre tras ante desde hasta segun
        les des une pour dans par sur avec sans aux est ont qui que pas plus son ses leur leurs cette ces apres avant selon
        der die das und mit von fur auf aus bei nach zum zur dem den ein eine einer eines ist sind wird werden nicht auch noch uber vor
        gli che per con una uno della delle degli dei nel nella sul sulla dopo come piu
        dos das nos nas pelo pela uma com sem sobre apos
    """.trim().split(Regex("\\s+")).toSet()

    /** A headline's words as written: punctuation off the ends, a hyphenated word kept whole. */
    fun tokens(title: String): List<String> =
        title.split(Regex("\\s+"))
            .map { it.trim { c -> !c.isLetterOrDigit() }.removeSuffix("'s").removeSuffix("’s") }
            .filter { it.isNotEmpty() }

    private fun plain(t: String) = t.all { it.isLetterOrDigit() || it == '-' || it == '\'' } && t.any { it.isLetter() }

    private fun isStop(t: String) = fold(t) in STOP

    private fun capital(t: String) = t.firstOrNull()?.isUpperCase() == true

    private fun useful(t: String) = plain(t) && !isStop(t) && t.length >= 3 && t.any { it.isLetter() } && !t.all { it.isDigit() || it == '-' }

    // --- Not for this section ---

    /**
     * What a "Not for this section" can leave out of a story: [phrases] that hold one of the
     * section's own words with a name beside it ("Gold Coast" in a gold section), so only that
     * leaves, never the word itself; [words] of the headline the section doesn't need; the
     * [outlet]. [held] names the section words the phrases hold.
     */
    data class LessLike(val phrases: List<String>, val words: List<String>, val outlet: String, val held: List<String>)

    fun lessLike(story: EdStory, section: EditionSection?): LessLike {
        val toks = if (story.title.any(::isCjk)) emptyList() else tokens(story.title)
        val own = words(section?.match.orEmpty())
        val ownAt = toks.map { t -> own.firstOrNull { it.inText(fold(t)) } }
        val phrases = ArrayList<String>()
        val held = ArrayList<String>()
        val inPhrase = HashSet<Int>()
        toks.forEachIndexed { i, t ->
            val w = ownAt[i]?.takeIf { plain(t) } ?: return@forEachIndexed
            val next = toks.getOrNull(i + 1)?.takeIf { ownAt[i + 1] == null && capital(it) && useful(it) }
            val prev = toks.getOrNull(i - 1)?.takeIf { ownAt[i - 1] == null && capital(it) && useful(it) }
            val phrase = when {
                next != null -> { inPhrase += i + 1; "$t $next" }
                prev != null -> { inPhrase += i - 1; "$prev $t" }
                else -> null
            } ?: return@forEachIndexed
            inPhrase += i
            phrases += phrase
            held += w.label
        }
        val words = toks.filterIndexed { i, t -> i !in inPhrase && ownAt[i] == null && useful(t) }
            .distinctBy(::fold).take(8)
        return LessLike(phrases.distinctBy(::fold).take(3), words, story.outlet.trim().take(60), held.distinctBy(::fold))
    }

    /**
     * Lists kept to the sizes the Lobster takes (newest kept): a section's never words, a paper's
     * muted words, outlets left out; a word or phrase up to 40 characters, an outlet up to 60.
     */
    const val MAX_NEVER = 40
    const val MAX_MUTE = 30
    const val MAX_OUTLETS = 30

    private fun ruleWords(words: List<String>) = words.map { it.trim().take(40) }.filter { it.isNotEmpty() }
    private fun outletOf(o: String?) = listOfNotNull(o?.trim()?.take(60)?.takeIf { it.isNotEmpty() })

    /** The section with these words and outlet left out of it from now on. */
    fun leaveOut(s: EditionSection, words: List<String>, outlet: String?): EditionSection = s.copy(
        never = (s.never + ruleWords(words)).distinctBy(::fold).takeLast(MAX_NEVER),
        neverFrom = (s.neverFrom + outletOf(outlet)).distinctBy(::outletKey).takeLast(MAX_OUTLETS)
    )

    /** The paper with these words muted and this outlet left out everywhere. */
    fun leaveOut(p: EditionPlan, words: List<String>, outlet: String?): EditionPlan = p.copy(
        mute = (p.mute + ruleWords(words)).distinctBy(::fold).takeLast(MAX_MUTE),
        muteOutlets = (p.muteOutlets + outletOf(outlet)).distinctBy(::outletKey).takeLast(MAX_OUTLETS)
    )

    // --- Follow this story ---

    /** A followed story's section lasts this long. */
    const val FOLLOW_DAYS = 7
    private const val DAY_MS = 86_400_000L

    /** Words a followed story's section looks for, and how many of them a headline needs. */
    const val FOLLOW_WORDS = 4
    const val FOLLOW_NEEDS = 2

    /**
     * The headline's rarer words, rarest first: those fewest of the paper's other headlines
     * ([others]) carry, names before other words, longer before shorter. Words more than one in
     * seven of the other headlines carry are too common to follow a story by.
     */
    fun rareWords(title: String, others: List<String>, max: Int = FOLLOW_WORDS): List<String> {
        if (title.any(::isCjk)) return emptyList()
        val folded = others.map(::fold)
        val cut = maxOf(2, folded.size / 7)
        return tokens(title).filter(::useful).distinctBy(::fold)
            .map { t -> t to folded.count { Word(t).inText(it) } }
            .filter { it.second < cut }
            .sortedWith(compareBy<Pair<String, Int>> { it.second }.thenByDescending { capital(it.first) }.thenByDescending { it.first.length })
            .take(max).map { it.first }
    }

    /**
     * A section of its own for a story, for a week: its rarer words, two of them in a headline,
     * in the editions its section searched. Null when the headline has too few words to go on.
     */
    fun follow(story: EdStory, others: List<String>, news: List<String>, id: String, now: Long): EditionSection? {
        val words = rareWords(story.title, others)
        if (words.size < FOLLOW_NEEDS) return null
        return EditionSection(
            name = followName(story.title),
            count = 3,
            search = words, match = words, atLeast = FOLLOW_NEEDS,
            news = news.take(3), days = 2,
            until = now + FOLLOW_DAYS * DAY_MS,
            id = id,
            about = listOf(SectionAbout(SectionAbout.STORY, label = story.title.trim().take(80), words = words))
        )
    }

    /** "Following: " and the headline, cut at a word to fit a section's name. */
    fun followName(title: String): String {
        val room = 40 - "Following: ".length
        val t = title.trim().replace(Regex("\\s+"), " ")
        val short = if (t.length <= room) t else t.take(room - 1).substringBeforeLast(' ').trimEnd(',', ':', ';', '-', '—') + "…"
        return "Following: $short"
    }

    /** Whether a section follows this story already. */
    fun following(plan: EditionPlan, story: EdStory): Boolean =
        plan.sections.any { s -> s.about.any { it.kind == SectionAbout.STORY && fold(it.label) == fold(story.title.trim().take(80)) } }

    /** The settings without the followed stories whose week is over; null when none is. */
    fun expire(setup: EditionSetup, now: Long): EditionSetup? {
        val (gone, live) = setup.plan.sections.partition { it.until in 1..now }
        if (gone.isEmpty()) return null
        return setup.copy(plan = setup.plan.copy(sections = live), changedAt = now)
    }
}
