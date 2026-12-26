package app.localmind.assistant.domain.japanese

// TinySegmenter 0.2 -- Super compact Japanese tokenizer
// Copyright (c) 2008, Taku Kudo. All rights reserved.
// Ported to Kotlin for SlothLlama from the original JavaScript; the weights are in
// TinySegmenterModel. Freely distributable under the terms of a new BSD licence: the full text
// is in assets/tinysegmenter/LICENCE.txt.

/**
 * (2.69) Where Japanese text breaks into words, by TinySegmenter's small learned model: no
 * dictionary, just character kinds and the characters around each gap. Used only to say where
 * a word may start and end, so the dictionary's longest-match lookup can't run one word into
 * the next (は|ない, not 花 + い). Its own word list isn't used as words.
 */
object TinySegmenter {
    private val tables: Map<String, Map<String, Int>> by lazy {
        val out = HashMap<String, HashMap<String, Int>>()
        TinySegmenterModel.TABLES.lineSequence().forEach { line ->
            val p = line.split('\t')
            if (p.size == 3) out.getOrPut(p[0]) { HashMap() }[p[1]] = p[2].toInt()
        }
        out
    }

    private fun w(table: String, key: String): Int = tables[table]?.get(key) ?: 0

    /** The original's character kinds: kanji numerals, kanji, hiragana, katakana, Latin, digits, other. */
    internal fun kind(c: Char): String = when {
        c in "一二三四五六七八九十百千万億兆" -> "M"
        c in '一'..'龠' || c in "々〆ヵヶ" -> "H"
        c in 'ぁ'..'ん' -> "I"
        c in 'ァ'..'ヴ' || c == 'ー' || c in 'ｱ'..'ﾝ' || c == 'ﾞ' || c == 'ｰ' -> "K"
        c in 'a'..'z' || c in 'A'..'Z' || c in 'ａ'..'ｚ' || c in 'Ａ'..'Ｚ' -> "A"
        c in '0'..'9' || c in '０'..'９' -> "N"
        else -> "O"
    }

    /** Words of [text], in order; joined they give [text] back. */
    fun segment(text: String): List<String> = breaks(text).let { b ->
        if (text.isEmpty()) emptyList() else (listOf(0) + b + text.length).zipWithNext { a, z -> text.substring(a, z) }
    }

    /** The offsets inside [text] (never 0 or its length) where a new word starts. */
    fun breaks(text: String): List<Int> {
        if (text.length < 2) return emptyList()
        val seg = ArrayList<String>(text.length + 6).apply {
            add("B3"); add("B2"); add("B1")
            text.forEach { add(it.toString()) }
            add("E1"); add("E2"); add("E3")
        }
        val ctype = ArrayList<String>(text.length + 6).apply {
            add("O"); add("O"); add("O")
            text.forEach { add(kind(it)) }
            add("O"); add("O"); add("O")
        }
        val out = ArrayList<Int>()
        var p1 = "U"
        var p2 = "U"
        var p3 = "U"
        for (i in 4 until seg.size - 3) {
            val w1 = seg[i - 3]; val w2 = seg[i - 2]; val w3 = seg[i - 1]; val w4 = seg[i]; val w5 = seg[i + 1]; val w6 = seg[i + 2]
            val c1 = ctype[i - 3]; val c2 = ctype[i - 2]; val c3 = ctype[i - 1]; val c4 = ctype[i]; val c5 = ctype[i + 1]; val c6 = ctype[i + 2]
            var score = TinySegmenterModel.BIAS
            score += w("UP1", p1) + w("UP2", p2) + w("UP3", p3)
            score += w("BP1", p1 + p2) + w("BP2", p2 + p3)
            score += w("UW1", w1) + w("UW2", w2) + w("UW3", w3) + w("UW4", w4) + w("UW5", w5) + w("UW6", w6)
            score += w("BW1", w2 + w3) + w("BW2", w3 + w4) + w("BW3", w4 + w5)
            score += w("TW1", w1 + w2 + w3) + w("TW2", w2 + w3 + w4) + w("TW3", w3 + w4 + w5) + w("TW4", w4 + w5 + w6)
            score += w("UC1", c1) + w("UC2", c2) + w("UC3", c3) + w("UC4", c4) + w("UC5", c5) + w("UC6", c6)
            score += w("BC1", c2 + c3) + w("BC2", c3 + c4) + w("BC3", c4 + c5)
            score += w("TC1", c1 + c2 + c3) + w("TC2", c2 + c3 + c4) + w("TC3", c3 + c4 + c5) + w("TC4", c4 + c5 + c6)
            score += w("UQ1", p1 + c1) + w("UQ2", p2 + c2) + w("UQ3", p3 + c3)
            score += w("BQ1", p2 + c2 + c3) + w("BQ2", p2 + c3 + c4) + w("BQ3", p3 + c2 + c3) + w("BQ4", p3 + c3 + c4)
            score += w("TQ1", p2 + c1 + c2 + c3) + w("TQ2", p2 + c2 + c3 + c4) + w("TQ3", p3 + c1 + c2 + c3) + w("TQ4", p3 + c2 + c3 + c4)
            val p = if (score > 0) "B" else "O"
            if (score > 0) out += i - 3
            p1 = p2; p2 = p3; p3 = p
        }
        return out
    }
}
