package app.localmind.assistant.domain.japanese

/**
 * (2.62) Japanese entries in plain words: JMdict's part-of-speech codes as a learner reads them,
 * and kana in Hepburn romaji. Display only; nothing here decides what a word is.
 */
object JaWords {
    private val POS = mapOf(
        "n" to "noun", "pn" to "pronoun", "adv" to "adverb", "adv-to" to "adverb (takes と)",
        "adj-i" to "i-adjective", "adj-ix" to "i-adjective (いい/よい)", "adj-na" to "na-adjective", "adj-no" to "takes の",
        "adj-pn" to "pre-noun adjective", "adj-t" to "taru adjective", "adj-f" to "before a noun",
        "v1" to "ichidan verb", "v1-s" to "ichidan verb (くれる)", "vk" to "kuru verb", "vs" to "takes する",
        "vs-i" to "suru verb", "vs-s" to "suru verb", "vz" to "zuru verb", "vt" to "transitive", "vi" to "intransitive",
        "aux" to "auxiliary", "aux-v" to "auxiliary verb", "aux-adj" to "auxiliary adjective", "prt" to "particle",
        "conj" to "conjunction", "int" to "interjection", "exp" to "expression", "ctr" to "counter",
        "pref" to "prefix", "suf" to "suffix", "n-suf" to "noun suffix", "n-pref" to "noun prefix", "num" to "number",
        "cop" to "copula", "unc" to "unclassified"
    )

    /** "v5k" → "godan verb"; codes it doesn't know are left out. */
    fun pos(code: String): String? = POS[code] ?: when {
        code == "v5k-s" -> "godan verb (行く)"
        code.startsWith("v5") -> "godan verb"
        code.startsWith("v2") || code.startsWith("v4") -> "classical verb"
        else -> null
    }

    /** A sense's parts of speech as one line: "ichidan verb · transitive". */
    fun posLine(codes: List<String>): String = codes.mapNotNull(::pos).distinct().joinToString(" · ").replaceFirstChar { it.uppercase() }

    private const val SMALL_OR_OLD = "ぁぃぅぇぉゐゑを"

    private val KANA: Map<String, String> = buildMap {
        val rows = listOf(
            "あいうえお" to listOf("a", "i", "u", "e", "o"), "かきくけこ" to listOf("ka", "ki", "ku", "ke", "ko"),
            "がぎぐげご" to listOf("ga", "gi", "gu", "ge", "go"), "さしすせそ" to listOf("sa", "shi", "su", "se", "so"),
            "ざじずぜぞ" to listOf("za", "ji", "zu", "ze", "zo"), "たちつてと" to listOf("ta", "chi", "tsu", "te", "to"),
            "だぢづでど" to listOf("da", "ji", "zu", "de", "do"), "なにぬねの" to listOf("na", "ni", "nu", "ne", "no"),
            "はひふへほ" to listOf("ha", "hi", "fu", "he", "ho"), "ばびぶべぼ" to listOf("ba", "bi", "bu", "be", "bo"),
            "ぱぴぷぺぽ" to listOf("pa", "pi", "pu", "pe", "po"), "まみむめも" to listOf("ma", "mi", "mu", "me", "mo"),
            "やゆよ" to listOf("ya", "yu", "yo"), "らりるれろ" to listOf("ra", "ri", "ru", "re", "ro"),
            "わゐゑを" to listOf("wa", "i", "e", "o"), "ぁぃぅぇぉ" to listOf("a", "i", "u", "e", "o"), "ん" to listOf("n"), "ゔ" to listOf("vu")
        )
        rows.forEach { (k, r) -> k.forEachIndexed { i, c -> put(c.toString(), r[i]) } }
        for ((c, cons) in listOf("き" to "k", "ぎ" to "g", "に" to "n", "ひ" to "h", "び" to "b", "ぴ" to "p", "み" to "m", "り" to "r")) {
            put(c + "ゃ", cons + "ya"); put(c + "ゅ", cons + "yu"); put(c + "ょ", cons + "yo")
        }
        for ((c, cons) in listOf("し" to "sh", "じ" to "j", "ち" to "ch", "ぢ" to "j")) {
            put(c + "ゃ", cons + "a"); put(c + "ゅ", cons + "u"); put(c + "ょ", cons + "o")
        }
    }

    /** Hepburn romaji for [kana] (katakana read as hiragana; っ doubles the next consonant; ー repeats the vowel). */
    fun romaji(kana: String): String {
        val h = kana.map { if (it in '\u30a1'..'\u30f6') it - 0x60 else it }.joinToString("")
        val out = StringBuilder()
        var i = 0
        var double = false
        while (i < h.length) {
            val c = h[i]
            if (c == 'っ') { double = true; i++; continue }
            if (c == 'ー') { out.lastOrNull()?.takeIf { it in "aeiou" }?.let { out.append(it) }; i++; continue }
            val two = if (i + 1 < h.length) KANA[h.substring(i, i + 2)] else null
            val r = two ?: KANA[c.toString()]
            if (r == null) { out.append(c); i++; double = false; continue }
            if (double) { out.append(if (r.startsWith("ch")) 't' else r[0]); double = false }
            // ん before a vowel or y is written n' so it isn't read as a new syllable.
            if (out.endsWith("n") && i > 0 && h[i - 1] == 'ん' && (r[0] in "aeiouy")) out.append('\'')
            out.append(r)
            i += if (two != null) 2 else 1
        }
        return out.toString()
    }

    private val FROM_ROMAJI: Map<String, String> = buildMap {
        // The everyday kana for each sound: "ji" is じ, "o" is お.
        for ((kana, sound) in KANA) if (kana !in SMALL_OR_OLD) putIfAbsent(sound, kana)
        put("si", "し"); put("ti", "ち"); put("tu", "つ"); put("hu", "ふ"); put("zi", "じ"); put("n'", "ん")
    }

    /** (3.0.6) Hiragana for [romaji] as it's typed ("taberu", "gakkou", "Tōkyō"); null when it isn't romaji. */
    fun kana(romaji: String): String? {
        val r = romaji.trim().lowercase().replace("ā", "aa").replace("ī", "ii").replace("ū", "uu").replace("ē", "ei").replace("ō", "ou").replace("-", "ー").replace(" ", "")
        if (r.isEmpty() || r.length > 60) return null
        val out = StringBuilder()
        var i = 0
        while (i < r.length) {
            val c = r[i]
            if (c == 'ー') { out.append(c); i++; continue }
            // kk, tt, and tch for っち.
            if (i + 1 < r.length && c !in "aeioun" && (r[i + 1] == c || c == 't' && r.startsWith("ch", i + 1))) { out.append('っ'); i++; continue }
            val size = (3 downTo 1).firstOrNull { n -> i + n <= r.length && r.substring(i, i + n) in FROM_ROMAJI } ?: return null
            out.append(FROM_ROMAJI.getValue(r.substring(i, i + size)))
            i += size
        }
        return out.toString()
    }

    /** "polite", "past" → "polite · past", in the order a learner reads them (innermost first). */
    fun reasonsLine(reasons: List<String>): String = reasons.reversed().joinToString(" · ")
}
