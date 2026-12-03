package app.localmind.assistant.domain.pinyin

/**
 * (1.77) The Mandarin syllables, by initial, as Hanyu Pinyin spells them (ü where it's written,
 * so lü and nüe, but ju and yu), and an everyday character for each syllable and tone, chosen
 * from the dictionary. Interjections (hm, ng) and the rarest spellings are left out.
 */
object PinyinTable {

    /** One initial and the syllables that start with it; "" is the syllables with none. */
    data class Row(val initial: String, val syllables: List<String>)

    val ROWS: List<Row> = listOf(
        row("", "a o e ei ai ao ou an en ang eng er yi ya yo ye yao you yan yin yang ying yong wu wa wo wai wei wan wen wang weng yu yue yuan yun"),
        row("b", "ba bo bai bei bao ban ben bang beng bi bie biao bian bin bing bu"),
        row("p", "pa po pai pei pao pou pan pen pang peng pi pie piao pian pin ping pu"),
        row("m", "ma mo me mai mei mao mou man men mang meng mi mie miao miu mian min ming mu"),
        row("f", "fa fo fei fou fan fen fang feng fu"),
        row("d", "da de dai dei dao dou dan dang deng dong di dia die diao diu dian ding du duo dui duan dun"),
        row("t", "ta te tai tao tou tan tang teng tong ti tie tiao tian ting tu tuo tui tuan tun"),
        row("n", "na ne nai nei nao nou nan nen nang neng nong ni nie niao niu nian nin niang ning nu nuo nuan nü nüe"),
        row("l", "la le lai lei lao lou lan lang leng long li lia lie liao liu lian lin liang ling lu luo luan lun lü lüe"),
        row("g", "ga ge gai gei gao gou gan gen gang geng gong gu gua guo guai gui guan gun guang"),
        row("k", "ka ke kai kao kou kan ken kang keng kong ku kua kuo kuai kui kuan kun kuang"),
        row("h", "ha he hai hei hao hou han hen hang heng hong hu hua huo huai hui huan hun huang"),
        row("j", "ji jia jie jiao jiu jian jin jiang jing jiong ju jue juan jun"),
        row("q", "qi qia qie qiao qiu qian qin qiang qing qiong qu que quan qun"),
        row("x", "xi xia xie xiao xiu xian xin xiang xing xiong xu xue xuan xun"),
        row("zh", "zha zhe zhi zhai zhei zhao zhou zhan zhen zhang zheng zhong zhu zhua zhuo zhuai zhui zhuan zhun zhuang"),
        row("ch", "cha che chi chai chao chou chan chen chang cheng chong chu chuo chuai chui chuan chun chuang"),
        row("sh", "sha she shi shai shei shao shou shan shen shang sheng shu shua shuo shuai shui shuan shun shuang"),
        row("r", "re ri rao rou ran ren rang reng rong ru ruo rui ruan run"),
        row("z", "za ze zi zai zei zao zou zan zen zang zeng zong zu zuo zui zuan zun"),
        row("c", "ca ce ci cai cao cou can cen cang ceng cong cu cuo cui cuan cun"),
        row("s", "sa se si sai sao sou san sen sang seng song su suo sui suan sun")
    )

    private fun row(initial: String, syllables: String) = Row(initial, syllables.split(' '))

    /** How an initial sounds, roughly, to an English speaker. */
    fun hint(initial: String): String = when (initial) {
        "" -> "No initial. Before i, u and ü they're written with y or w: yi, wu, yu."
        "b" -> "Like the p in spy: no puff of air"
        "p" -> "Like p in pie, with a puff of air"
        "m" -> "As in English"
        "f" -> "As in English"
        "d" -> "Like the t in sty: no puff of air"
        "t" -> "Like t in tie, with a puff of air"
        "n" -> "As in English"
        "l" -> "As in English"
        "g" -> "Like the k in sky: no puff of air"
        "k" -> "Like k in kite, with a puff of air"
        "h" -> "Rougher than English h, like the ch in loch"
        "j" -> "Like j in jeep, the tongue flat behind the lower teeth"
        "q" -> "Like ch in cheap, with a puff, the tongue flat"
        "x" -> "Like sh in she, said with a smile"
        "zh" -> "Like j in judge, the tongue curled back"
        "ch" -> "Like ch in church, the tongue curled back, with a puff"
        "sh" -> "Like sh in shoe, the tongue curled back"
        "r" -> "Like the s in pleasure, the tongue curled back"
        "z" -> "Like ds in kids"
        "c" -> "Like ts in cats, with a puff of air"
        "s" -> "As in English"
        else -> ""
    }

    /** The tones a syllable can carry: the four, then the neutral tone (5). */
    val TONES = listOf(1, 2, 3, 4, 5)

    /** How each tone moves, for the sheet. */
    fun toneName(tone: Int): String = when (tone) {
        1 -> "1st · high and level"
        2 -> "2nd · rising"
        3 -> "3rd · low, dipping"
        4 -> "4th · falling"
        else -> "Neutral · light and short"
    }

    /** "lü" + 3 → "lv3": how a syllable and tone are keyed (CC-CEDICT writes ü as u:). */
    fun key(syllable: String, tone: Int): String = syllable.replace('ü', 'v') + tone

    private val NUMBERED = Regex("^([a-z]+)([1-5])$")

    /** CC-CEDICT's "Lu:4" or "hao3" as a key ("lv4", "hao3"); null for anything else ("xx5", "r5" are kept). */
    fun keyOf(numbered: String): String? =
        numbered.trim().lowercase().replace("u:", "v").takeIf { NUMBERED.matches(it) }

    private val ALL: Set<String> by lazy { ROWS.flatMap { it.syllables }.toSet() }
    private val SYLLABLE = Regex("^([a-zü]+)([1-5])$")

    /**
     * (1.79) CC-CEDICT's numbered pinyin, syllable by syllable: "ni3 hao3" → (ni, 3), (hao, 3);
     * "lu:4" → (lü, 4). Anything not in the table ("r5", "xx", a comma) comes back null, so it's
     * shown but can't be opened.
     */
    fun syllablesIn(numbered: String): List<Pair<String, Pair<String, Int>?>> =
        numbered.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.map { token ->
            val m = SYLLABLE.matchEntire(token.lowercase().replace("u:", "ü"))
            token to m?.let { found -> found.groupValues[1].takeIf { it in ALL }?.let { it to found.groupValues[2].toInt() } }
        }

    /** One reading of a single character, as the dictionary gives it. */
    data class CharReading(
        val simplified: String,
        val traditional: String,
        /** Numbered, as CC-CEDICT writes it: "hao3", "lu:4", "Li3" (capitals: a name). */
        val pinyin: String,
        val definitions: List<String>
    )

    /**
     * The character shown for a syllable and tone, with a short meaning. (1.78) [speakable]: the
     * voice reads it in this tone. A voice reads a lone character in its everyday tone, so one
     * with several readings, shown for a tone that isn't its everyday one (啊 for á), is shown
     * but not played: played, it would sound like another tone.
     */
    data class Example(val simplified: String, val traditional: String, val gloss: String, val speakable: Boolean = true)

    /**
     * An everyday character for each syllable and tone, keyed by [key]. [readings] come most
     * common first. [usual] is each character's everyday reading (from Core words), so 的 stands
     * for de and not for dí, and the voice reads it as shown. Ranked: a character whose usual
     * reading this is; then one with only this reading; then one that has others; and one that's
     * only a surname or a variant of another last. Names (capitalised pinyin) never count.
     */
    fun examples(readings: List<CharReading>, usual: Map<String, String>): Map<String, Example> {
        val everyday = readings.filter { !it.pinyin.first().isUpperCase() }
        val readingsOf = HashMap<String, MutableSet<String>>()
        everyday.forEach { r -> keyOf(r.pinyin)?.let { readingsOf.getOrPut(r.simplified) { HashSet() }.add(it) } }
        val best = HashMap<String, Pair<Long, Example>>()
        everyday.forEachIndexed { order, r ->
            val key = keyOf(r.pinyin) ?: return@forEachIndexed
            val meanings = r.definitions.filterNot { it.startsWith("CL:") || it.startsWith("surname ") }
            // Only a surname, or only "variant of …": a last resort.
            val minor = meanings.isEmpty() || meanings.all { "variant of" in it }
            val tier = when {
                minor -> 3
                usual[r.simplified] == key -> 0
                usual[r.simplified] == null && readingsOf[r.simplified]?.size == 1 -> 1
                else -> 2
            }
            val score = tier * 1_000_000L + order
            if (score < (best[key]?.first ?: Long.MAX_VALUE)) {
                best[key] = score to Example(r.simplified, r.traditional, gloss(meanings.ifEmpty { r.definitions }), speakable = tier <= 1)
            }
        }
        return best.mapValues { it.value.second }
    }

    /** The first meaning, short: "to eat; to consume" → "to eat". */
    private fun gloss(definitions: List<String>): String {
        val first = definitions.firstOrNull().orEmpty().substringBefore(';').trim()
        return if (first.length <= GLOSS_MAX) first else first.take(GLOSS_MAX - 1).trimEnd() + "…"
    }

    private const val GLOSS_MAX = 36

    /** Tone-marked: "lü" + 3 → "lǚ", "ma" + 5 → "ma". */
    fun marked(syllable: String, tone: Int): String {
        if (tone !in 1..4) return syllable
        val at = when {
            'a' in syllable -> syllable.indexOf('a')
            'e' in syllable -> syllable.indexOf('e')
            "ou" in syllable -> syllable.indexOf('o')
            else -> syllable.indexOfLast { it in VOWELS }
        }
        if (at < 0) return syllable
        val marks = MARKS[syllable[at]] ?: return syllable
        return syllable.substring(0, at) + marks[tone - 1] + syllable.substring(at + 1)
    }

    private const val VOWELS = "aeiouü"
    private val MARKS = mapOf(
        'a' to "āáǎà", 'e' to "ēéěè", 'i' to "īíǐì", 'o' to "ōóǒò", 'u' to "ūúǔù", 'ü' to "ǖǘǚǜ"
    )
}
