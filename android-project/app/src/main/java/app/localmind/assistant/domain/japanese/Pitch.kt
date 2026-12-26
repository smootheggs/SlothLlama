package app.localmind.assistant.domain.japanese

/**
 * (2.65) Japanese pitch accent, from Kanjium's numbers (CC BY-SA 4.0): the number is the mora
 * after which the pitch drops, 0 for none. Tokyo pattern: the first mora is low unless the drop
 * comes after it, the rest stay high until the drop. A particle after the word ([particleHigh])
 * is high only for heiban (0): that's what tells 箸 (1), 橋 (2) and 端 (0) apart.
 */
object Pitch {
    /** One pattern: its drop, the morae with high (true) or low, the particle's pitch, and its name. */
    data class Pattern(val drop: Int, val morae: List<String>, val high: List<Boolean>, val particleHigh: Boolean, val name: String, val pos: String?)

    private val SMALL = setOf('ゃ', 'ゅ', 'ょ', 'ぁ', 'ぃ', 'ぅ', 'ぇ', 'ぉ', 'ゎ', 'ャ', 'ュ', 'ョ', 'ァ', 'ィ', 'ゥ', 'ェ', 'ォ', 'ヮ')

    /** [reading]'s morae: a small ゃゅょ (and ぁぃ…) joins the kana before it; っ, ん and ー are morae. */
    fun morae(reading: String): List<String> {
        val out = ArrayList<String>()
        for (c in reading) {
            if (c in SMALL && out.isNotEmpty()) out[out.size - 1] = out.last() + c else out += c.toString()
        }
        return out
    }

    /** Kanjium's field ("2", "0,2", "(副)1,(形動)0") as (part of speech or null, drop) pairs. */
    fun parse(raw: String): List<Pair<String?, Int>> {
        val out = ArrayList<Pair<String?, Int>>()
        var pos: String? = null
        for (part in raw.split(',')) {
            val m = Regex("^(?:\\(([^)]{1,12})\\))?(\\d{1,2})$").find(part.trim()) ?: continue
            if (m.groupValues[1].isNotEmpty()) pos = m.groupValues[1]
            out += pos to m.groupValues[2].toInt()
        }
        return out.distinct()
    }

    /** The pattern for [reading] with its drop after mora [drop]; null when [drop] doesn't fit the word. */
    fun pattern(reading: String, drop: Int, pos: String? = null): Pattern? {
        val m = morae(reading)
        if (m.isEmpty() || drop < 0 || drop > m.size) return null
        val high = m.indices.map { i ->
            when (drop) {
                0 -> i > 0
                1 -> i == 0
                else -> i in 1 until drop
            }
        }
        val name = when {
            drop == 0 -> "heiban"
            drop == 1 -> "atamadaka"
            drop == m.size -> "odaka"
            else -> "nakadaka"
        }
        return Pattern(drop, m, high, drop == 0, name, pos?.let(::posName))
    }

    /** Every pattern Kanjium gives [reading], first the usual. */
    fun patterns(reading: String, raw: String): List<Pattern> = parse(raw).mapNotNull { (pos, d) -> pattern(reading, d, pos) }.distinctBy { it.drop to it.pos }

    private fun posName(p: String): String = p.split(';').joinToString(", ") {
        when (it) {
            "名" -> "noun"; "副" -> "adverb"; "形動" -> "na-adjective"; "代" -> "pronoun"; "感" -> "interjection"
            "接" -> "conjunction"; "形" -> "adjective"; "動" -> "verb"; "連体" -> "pre-noun"; else -> it
        }
    }
}
