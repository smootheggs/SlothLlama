package app.localmind.assistant.domain.japanese

/**
 * (2.62) A Japanese word as you meet it (食べました, 書いて, 高くなかった) taken back to the forms a
 * dictionary lists (食べる, 書く, 高い), as Yomichan-style readers do: endings are undone one rule
 * at a time, each rule saying what kind of word it leaves (an ichidan verb, a godan verb, an
 * i-adjective…), so a chain like 食べたくない → 食べたい → 食べる only follows rules that fit. The
 * dictionary then keeps a candidate only if one of its entries is that kind of word.
 *
 * A guess at the form, never at the meaning: plain string rules, tested in JapaneseUnitTests.
 */
object Deinflect {
    // Kinds of word, as bits. ANY: the word as met, before any rule.
    const val V1 = 1
    const val V5 = 2
    const val VS = 4
    const val VK = 8
    const val ADJ_I = 16
    /** A te-form ("て" or "で"), which "いる" can follow. */
    const val TE = 32
    /** (2.64) A na-adjective, once its copula (だ, な, に, でした…) is taken off. */
    const val ADJ_NA = 64
    const val ANY = 0xFF

    /** A form the word may have come from: the text, what kind of word it would be, and the rules undone (outermost first). */
    data class Candidate(val term: String, val kind: Int, val reasons: List<String>)

    /**
     * An ending: [inflected] (on a word of kind [kindIn]) undone to [base] (a word of kind
     * [kindOut]). [asMet]: only on the word as met, never after another rule (a bare stem, which
     * would otherwise match far too much).
     */
    private class Rule(val inflected: String, val base: String, val kindIn: Int, val kindOut: Int, val reason: String, val asMet: Boolean = false)

    /** (2.64) Deep enough for 食べさせられませんでした (polite past negative of causative-passive). */
    private const val MAX_DEPTH = 7

    /**
     * (2.64) The five honorific godan verbs whose い-stem drops the r: いらっしゃいます, not
     * いらっしゃります. Their stems, kana and kanji.
     */
    private val HONORIFIC = listOf("いらっしゃ", "おっしゃ", "仰っしゃ", "仰しゃ", "くださ", "下さ", "なさ", "為さ", "ござ", "御座")

    private data class Quad(val t: String, val d: String, val reason: String, val kinds: Int)

    // Godan endings: the dictionary ending, then its i, a, e and o stems.
    private val GODAN = listOf(
        listOf("う", "い", "わ", "え", "お"), listOf("く", "き", "か", "け", "こ"), listOf("ぐ", "ぎ", "が", "げ", "ご"),
        listOf("す", "し", "さ", "せ", "そ"), listOf("つ", "ち", "た", "て", "と"), listOf("ぬ", "に", "な", "ね", "の"),
        listOf("ぶ", "び", "ば", "べ", "ぼ"), listOf("む", "み", "ま", "め", "も"), listOf("る", "り", "ら", "れ", "ろ")
    )
    /** Godan te- and ta-forms: their ending (without て/た), the dictionary ending. */
    private val GODAN_TE = listOf("っ" to "う", "っ" to "つ", "っ" to "る", "い" to "く", "し" to "す", "ん" to "ぬ", "ん" to "ぶ", "ん" to "む")

    private val RULES: List<Rule> = buildList {
        val polite = listOf("ます", "ません", "ました", "ませんでした", "ましょう")
        // Polite forms.
        polite.forEach { p ->
            add(Rule(p, "る", ANY, V1, "polite"))
            GODAN.forEach { g -> add(Rule(g[1] + p, g[0], ANY, V5, "polite")) }
            add(Rule("し$p", "する", ANY, VS, "polite"))
            add(Rule("き$p", "くる", ANY, VK, "polite"))
            add(Rule("来$p", "来る", ANY, VK, "polite"))
        }
        // Past (た), te-form (て) and the たら conditional, with their voiced だ/で/だら after ぐ, む, ぶ, ぬ.
        // A te-form can carry いる (progressive), so it's kind TE as well.
        for ((t, d, reason, kinds) in listOf(
            Quad("た", "だ", "past", ANY), Quad("て", "で", "te", ANY or TE), Quad("たら", "だら", "conditional", ANY)
        )) {
            add(Rule(t, "る", kinds, V1, reason))
            GODAN_TE.forEach { (stem, end) -> add(Rule(stem + t, end, kinds, V5, reason)) }
            add(Rule("い$d", "ぐ", kinds, V5, reason))
            for (end in listOf("む", "ぶ", "ぬ")) add(Rule("ん$d", end, kinds, V5, reason))
            add(Rule("行っ$t", "行く", kinds, V5, reason))
            add(Rule("いっ$t", "いく", kinds, V5, reason))
            add(Rule("し$t", "する", kinds, VS, reason))
            add(Rule("き$t", "くる", kinds, VK, reason))
            add(Rule("来$t", "来る", kinds, VK, reason))
        }
        // Progressive: て/で + いる (or the spoken てる).
        for (te in listOf("て", "で")) {
            add(Rule("${te}いる", te, V1, TE, "progressive"))
            add(Rule("${te}る", te, V1, TE, "progressive"))
        }
        // Negative: conjugates like an i-adjective (ない, なかった…).
        add(Rule("ない", "る", ADJ_I, V1, "negative"))
        GODAN.forEach { g -> add(Rule(g[2] + "ない", g[0], ADJ_I, V5, "negative")) }
        add(Rule("しない", "する", ADJ_I, VS, "negative"))
        add(Rule("こない", "くる", ADJ_I, VK, "negative"))
        add(Rule("来ない", "来る", ADJ_I, VK, "negative"))
        // Want to (たい): an i-adjective too.
        add(Rule("たい", "る", ADJ_I, V1, "want"))
        GODAN.forEach { g -> add(Rule(g[1] + "たい", g[0], ADJ_I, V5, "want")) }
        add(Rule("したい", "する", ADJ_I, VS, "want"))
        add(Rule("きたい", "くる", ADJ_I, VK, "want"))
        // Potential, passive, causative: each an ichidan verb itself.
        add(Rule("られる", "る", V1, V1, "potential or passive"))
        add(Rule("させる", "る", V1, V1, "causative"))
        GODAN.forEach { g ->
            add(Rule(g[3] + "る", g[0], V1, V5, "potential"))
            add(Rule(g[2] + "れる", g[0], V1, V5, "passive"))
            add(Rule(g[2] + "せる", g[0], V1, V5, "causative"))
        }
        add(Rule("される", "する", V1, VS, "passive"))
        add(Rule("させる", "する", V1, VS, "causative"))
        add(Rule("できる", "する", V1, VS, "potential"))
        add(Rule("こられる", "くる", V1, VK, "potential or passive"))
        // Volitional and conditional (ば).
        add(Rule("よう", "る", ANY, V1, "volitional"))
        GODAN.forEach { g -> add(Rule(g[4] + "う", g[0], ANY, V5, "volitional")) }
        add(Rule("しよう", "する", ANY, VS, "volitional"))
        add(Rule("こよう", "くる", ANY, VK, "volitional"))
        add(Rule("れば", "る", ANY, V1, "conditional"))
        GODAN.forEach { g -> add(Rule(g[3] + "ば", g[0], ANY, V5, "conditional")) }
        add(Rule("すれば", "する", ANY, VS, "conditional"))
        add(Rule("くれば", "くる", ANY, VK, "conditional"))
        // (2.64) The honorific five: いらっしゃいます, おっしゃいました, ございます, and their
        // imperatives いらっしゃい, ください, なさい.
        HONORIFIC.forEach { h ->
            polite.forEach { p -> add(Rule("${h}い$p", "${h}る", ANY, V5, "polite")) }
            add(Rule("${h}い", "${h}る", ANY, V5, "imperative"))
        }
        // (2.64) Spoken contractions, each leaving a te-form for the verb before it:
        // てしまう/ちゃう (done, regrettably), ておく/とく (in advance), てみる (try).
        for ((te, chau, toku) in listOf(Triple("て", "ちゃう", "とく"), Triple("で", "じゃう", "どく"))) {
            add(Rule("${te}しまう", te, V5, TE, "completely"))
            add(Rule(chau, te, V5, TE, "completely"))
            add(Rule("${te}おく", te, V5, TE, "in advance"))
            add(Rule(toku, te, V5, TE, "in advance"))
            add(Rule("${te}みる", te, V1, TE, "try"))
        }
        // ちゃいけない / じゃだめ / てはいけない: must not.
        for ((te, cha) in listOf("て" to "ちゃ", "で" to "じゃ")) {
            for (end in listOf("いけない", "いけません", "だめ", "ダメ", "駄目")) {
                add(Rule("$cha$end", te, ANY, TE, "must not"))
                add(Rule("${te}は$end", te, ANY, TE, "must not"))
            }
        }
        // なきゃ / なくちゃ / なければ: must (ない then undoes to the verb).
        for (must in listOf("なきゃ", "なくちゃ", "なくては", "なければ")) add(Rule(must, "ない", ANY, ADJ_I, "must"))
        // Causative-passive, the short godan form: 待たされる, 飲まされる, 行かされる (made to).
        GODAN.filter { it[0] != "す" }.forEach { g -> add(Rule(g[2] + "される", g[0], V1, V5, "made to")) }
        // Classical negative ず / ずに (news prose: 知らず, できず, 止まらず).
        for (zu in listOf("ず", "ずに")) {
            add(Rule(zu, "る", ANY, V1, "without"))
            GODAN.forEach { g -> add(Rule(g[2] + zu, g[0], ANY, V5, "without")) }
            add(Rule("せ$zu", "する", ANY, VS, "without"))
            add(Rule("こ$zu", "くる", ANY, VK, "without"))
        }
        // Imperatives: 食べろ, 書け, しろ / せよ, こい / 来い; and the soft なさい.
        add(Rule("ろ", "る", ANY, V1, "imperative"))
        add(Rule("よ", "る", ANY, V1, "imperative"))
        GODAN.forEach { g -> add(Rule(g[3], g[0], ANY, V5, "imperative")) }
        add(Rule("しろ", "する", ANY, VS, "imperative"))
        add(Rule("せよ", "する", ANY, VS, "imperative"))
        add(Rule("こい", "くる", ANY, VK, "imperative"))
        add(Rule("来い", "来る", ANY, VK, "imperative"))
        add(Rule("なさい", "る", ANY, V1, "do (polite command)"))
        GODAN.forEach { g -> add(Rule(g[1] + "なさい", g[0], ANY, V5, "do (polite command)")) }
        // The bare い-stem that ends a clause in news prose (発表し、 上がり、), as met only.
        GODAN.forEach { g -> add(Rule(g[1], g[0], ANY, V5, "stem", asMet = true)) }
        add(Rule("し", "する", ANY, VS, "stem", asMet = true))
        // na-adjectives with their copula: 静かな, 静かに, 静かだった, 静かじゃない.
        for (cop in listOf("な", "に", "だ", "で", "です", "でした", "だった", "じゃない", "ではない", "じゃなかった", "ではなかった", "じゃありません")) {
            add(Rule(cop, "", ANY, ADJ_NA, "na-adjective + $cop", asMet = cop.length == 1))
        }
        // i-adjectives.
        add(Rule("かった", "い", ANY, ADJ_I, "past"))
        add(Rule("かったら", "い", ANY, ADJ_I, "conditional"))
        add(Rule("くない", "い", ADJ_I, ADJ_I, "negative"))
        add(Rule("くて", "い", ANY, ADJ_I, "te"))
        add(Rule("ければ", "い", ANY, ADJ_I, "conditional"))
        add(Rule("く", "い", ANY, ADJ_I, "adverb"))
        add(Rule("さ", "い", ANY, ADJ_I, "noun"))
    }

    /** Every form [word] may have come from, itself first; at most a few rules deep. */
    fun candidates(word: String): List<Candidate> {
        val out = LinkedHashMap<Pair<String, Int>, Candidate>()
        fun walk(c: Candidate, depth: Int) {
            val key = c.term to c.kind
            if (key in out) return
            out[key] = c
            if (depth >= MAX_DEPTH) return
            for (r in RULES) {
                if (!c.term.endsWith(r.inflected) || c.term.length <= r.inflected.length - r.base.length) continue
                if (c.kind != ANY && (c.kind and r.kindIn) == 0) continue
                if (r.asMet && depth > 0) continue
                val stem = c.term.dropLast(r.inflected.length)
                if (stem.isEmpty() && r.base.length <= 1) continue
                walk(Candidate(stem + r.base, r.kindOut, c.reasons + r.reason), depth + 1)
            }
        }
        walk(Candidate(word, ANY, emptyList()), 0)
        return out.values.filter { it.kind != TE }
    }

    /**
     * The terms to look [c] up under. JMdict lists a suru-verb by its noun (勉強, marked "vs"),
     * never as 勉強する, so a candidate ending in する is also looked up without it.
     */
    fun lookupTerms(c: Candidate): List<Candidate> {
        if (c.kind and VS == 0 || !c.term.endsWith("する") || c.term.length <= 2) return listOf(c)
        return listOf(c, c.copy(term = c.term.dropLast(2)))
    }

    /** Whether a dictionary entry with parts of speech [pos] (JMdict's: "v1", "v5k", "vs-i", "adj-i"…) is a word of [kind]. */
    fun fits(kind: Int, pos: List<String>): Boolean {
        if (kind == ANY) return true
        return pos.any { p ->
            (kind and V1 != 0 && (p == "v1" || p == "v1-s")) ||
                (kind and V5 != 0 && p.startsWith("v5")) ||
                (kind and VS != 0 && (p.startsWith("vs"))) ||
                (kind and VK != 0 && p == "vk") ||
                (kind and ADJ_I != 0 && (p == "adj-i" || p == "adj-ix")) ||
                (kind and ADJ_NA != 0 && p == "adj-na")
        }
    }

    /**
     * Whether a tap at [offset] in [text] is in Japanese rather than Chinese: kana nearby (within
     * [NEAR] characters, the same line). Kanji alone can't tell the two apart.
     */
    fun looksJapanese(text: String, offset: Int): Boolean {
        if (offset !in text.indices) return false
        var from = offset
        while (from > 0 && offset - from < NEAR && text[from - 1] != '\n') from--
        var to = offset
        while (to < text.length && to - offset < NEAR && text[to] != '\n') to++
        return (from until to).any { text[it] in '\u3041'..'\u3096' || text[it] in '\u30a1'..'\u30fa' }
    }

    private const val NEAR = 24

    /**
     * (2.64) How far down to list an entry: a form written in kanji that JMdict says is usually
     * written in kana (遣る for やる) goes below the others when what was tapped is in kanji.
     */
    fun usuallyKanaPenalty(met: String, misc: List<String>): Int =
        if ("uk" in misc && met.any { it in '\u4e00'..'\u9fff' || it in '\u3400'..'\u4dbf' }) UK_PENALTY else 0

    private const val UK_PENALTY = 50

    /** Whether [c] can be part of a Japanese word (kana, kanji, the long-vowel mark, 々). */
    fun isJapanese(c: Char): Boolean =
        c in '\u3041'..'\u309f' || c in '\u30a0'..'\u30ff' || c in '\u4e00'..'\u9fff' || c in '\u3400'..'\u4dbf' || c == '々' || c == 'ー'
}
