package app.localmind.assistant.domain.words

import app.localmind.assistant.domain.persona.SpeechLanguage
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** (3.0.6) The languages of the Dictionary. [own]: its words are in a .words file; the others have the dictionaries they had. */
enum class WordLanguage(val code: String, val label: String, val own: Boolean, val speech: SpeechLanguage?) {
    ENGLISH("en", "English", true, null),
    SPANISH("es", "Spanish", true, SpeechLanguage.SPANISH),
    GERMAN("de", "German", true, SpeechLanguage.GERMAN),
    FRENCH("fr", "French", true, SpeechLanguage.FRENCH),
    ITALIAN("it", "Italian", true, SpeechLanguage.ITALIAN),
    MANDARIN("zh", "Mandarin", false, SpeechLanguage.MANDARIN),
    CANTONESE("yue", "Cantonese", false, SpeechLanguage.CANTONESE),
    JAPANESE("ja", "Japanese", false, SpeechLanguage.JAPANESE);

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name }

        // The short words each language can't do without, and the others mostly don't have.
        private val COMMON = mapOf(
            ENGLISH to "the and of to is was that with for his her she they it on as at be this have not you are were had but from",
            SPANISH to "el los las que y en una por con del se su para como más pero es al lo está fue muy sin sobre yo hay",
            GERMAN to "der die und das nicht ist ein eine mit sich auf den dem zu von ich sie wie auch es war für im aber noch nur",
            FRENCH to "le les et des est une dans que qui pour pas sur au avec son ce il elle nous vous mais du je par plus était",
            ITALIAN to "il che di non gli una per sono con della del nel più anche come ma si lo le ha era questo alla io"
        ).mapValues { (_, w) -> w.split(" ").toSet() }

        /** The language [text] is most likely in; null when there's too little to tell. */
        fun guess(text: String): WordLanguage? {
            val sample = text.take(SAMPLE)
            val kana = sample.count { it in '\u3040'..'\u30ff' }
            val han = sample.count { it in '\u3400'..'\u9fff' }
            val letters = sample.count { it.isLetter() }
            if (letters > 0 && (kana + han) * 2 > letters) return if (kana * 10 > han) JAPANESE else if (sample.any { it in CANTONESE_ONLY }) CANTONESE else MANDARIN
            val words = sample.lowercase().split(NOT_LETTERS).filter { it.isNotEmpty() }
            val scores = COMMON.map { (l, common) -> l to words.count { it in common } }.sortedByDescending { it.second }
            return scores[0].takeIf { it.second >= 2 && it.second > scores[1].second }?.first
        }

        private val NOT_LETTERS = Regex("[^\\p{L}]+")
        private const val SAMPLE = 4_000
        private const val CANTONESE_ONLY = "嘅咗喺嚟冇啲嗰佢哋唔係嘢咁"
    }
}

/** One meaning: [d]; [l] when or where it's meant; [x] examples; [y] words for the same; [z] words close to it; [a] opposites. */
@Serializable
data class WordSense(val d: String, val l: String = "", val x: List<String> = emptyList(), val y: List<String> = emptyList(), val z: List<String> = emptyList(), val a: List<String> = emptyList())

/** A word as one part of speech: [w]; [p] the part of speech; [g] gender; [n] plural; [i] how it sounds; [r] how common it is, 1 the most. */
@Serializable
data class WordEntry(
    val w: String, val p: String = "", val g: String = "", val n: String = "", val i: String = "", val r: Int = 0, val s: List<WordSense> = emptyList()
) {
    /** "feminine noun", "noun · plural Häuser" is for the page. */
    val kind: String get() = listOf(GENDERS[g].orEmpty(), p).filter { it.isNotEmpty() }.joinToString(" ")
    val gloss: String get() = s.take(3).joinToString("; ") { it.d }

    companion object {
        val GENDERS = mapOf("m" to "masculine", "f" to "feminine", "n" to "neuter", "mf" to "masculine or feminine", "m/n" to "masculine or neuter", "n/m" to "neuter or masculine", "f/n" to "feminine or neuter", "m/f" to "masculine or feminine", "f/m" to "feminine or masculine", "n/f" to "neuter or feminine")
    }
}

/** Words for one thing: [l] which thing, when it's known; [z] others close in meaning, which aren't quite the same. */
@Serializable
data class WordGroup(val l: String = "", val w: List<String> = emptyList(), val z: List<String> = emptyList())

@Serializable
data class WordTranslation(val w: String, val g: String = "", val r: String = "", val t: String = "", val n: String = "")

/** An English word's translations for one meaning [l]. */
@Serializable
data class WordTranslations(val l: String = "", val w: List<WordTranslation> = emptyList())

/** What was found for a word as it stands in a text: [entries] of the word itself, or of what it's a form of. */
data class WordFound(
    val met: String,
    val entries: List<WordEntry>,
    /** The dictionary's words [met] is a form of ("ging" is gehen); empty when it's one itself. */
    val formOf: List<String> = emptyList(),
    /** The parts of a German word that isn't in the dictionary whole: Haus + Tür. */
    val parts: List<String> = emptyList()
) {
    /** The word to look for synonyms of. */
    val head: String get() = entries.first().w
}

/**
 * (3.0.6) Finds words in the .words files: whole words, their forms, and what starts with what's typed.
 * [file] gives a language's file by its code, or null when this build hasn't got it.
 */
class WordFinder(private val file: (String) -> WordsFile?) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun entries(f: WordsFile, key: String): List<WordEntry> =
        f.get("w", key).mapNotNull { runCatching { json.decodeFromString(WordEntry.serializer(), it) }.getOrNull() }

    /** [met] as it stands in a text: itself, what it's a form of, or its parts. */
    fun find(language: WordLanguage, met: String): WordFound? {
        val f = file(language.code)?.takeIf { language.own } ?: return null
        val word = met.trim().trim { !it.isLetterOrDigit() }
        if (word.isEmpty() || word.length > MAX_WORD) return null
        direct(f, word)?.let { return it }
        for (other in lesser(language, word)) direct(f, other)?.let { return it.copy(met = word, formOf = it.formOf.ifEmpty { listOf(it.head) }) }
        return if (language == WordLanguage.GERMAN) compound(f, word) else null
    }

    private fun direct(f: WordsFile, word: String): WordFound? {
        val key = WordsFile.fold(word)
        if (key.isEmpty()) return null
        // As written first, then without regard to capitals, then to accents.
        val own = entries(f, key).sortedBy { closeness(it.w, word) }.let { all -> all.filter { closeness(it.w, word) == closeness(all.first().w, word) } }
        val forms = f.get("f", key).mapNotNull { line ->
            val form = line.substringBefore('\t').ifEmpty { key }
            line.substringAfter('\t', "").takeIf { it.isNotEmpty() }?.let { closeness(form, word) to it }
        }
        val best = forms.minOfOrNull { it.first }
        val heads = forms.filter { it.first == best }.map { it.second }.distinct()
        val ownCloseness = own.firstOrNull()?.let { closeness(it.w, word) }
        // "casa" is a house first, and a form of casar after; "häuser" is Häuser's, not hausen's.
        if (own.isNotEmpty() && (best == null || ownCloseness!! <= best)) {
            val also = if (best == ownCloseness) heads.filter { h -> own.none { it.w == h } }.flatMap { named(f, it) } else emptyList()
            return WordFound(word, own + also.take(MAX_ALSO))
        }
        val from = heads.flatMap { named(f, it) }.sortedBy { if (it.r == 0) Int.MAX_VALUE else it.r }
        if (from.isNotEmpty()) return WordFound(word, (from + own).take(MAX_ENTRIES), formOf = from.map { it.w }.distinct())
        return if (own.isEmpty()) null else WordFound(word, own)
    }

    private fun named(f: WordsFile, head: String) = entries(f, WordsFile.fold(head)).filter { it.w == head }

    private fun closeness(a: String, b: String) = if (a == b) 0 else if (a.equals(b, ignoreCase = true)) 1 else 2

    /** What [word] may be once something put on it is taken off: l'heure, dámelo, boats. */
    private fun lesser(language: WordLanguage, word: String): List<String> = buildList {
        val w = word.replace('’', '\'')
        when (language) {
            WordLanguage.FRENCH, WordLanguage.ITALIAN -> w.indexOf('\'').takeIf { it in 1..5 }?.let { add(w.substring(it + 1)) }
            WordLanguage.ENGLISH -> {
                val s = w.lowercase()
                if (s.endsWith("'s") || s.endsWith("s'")) add(w.dropLast(if (s.endsWith("'s")) 2 else 1))
                if (s.endsWith("ies") && s.length > 4) add(w.dropLast(3) + "y")
                if (s.endsWith("es") && s.length > 3) add(w.dropLast(2))
                if (s.endsWith("s") && !s.endsWith("ss") && s.length > 2) add(w.dropLast(1))
                if (s.endsWith("ied") && s.length > 4) add(w.dropLast(3) + "y")
                for (end in listOf("ed", "ing", "er", "est")) if (s.endsWith(end) && s.length > end.length + 2) {
                    val stem = w.dropLast(end.length)
                    add(stem); add(stem + "e")
                    if (stem.length > 2 && stem[stem.length - 1] == stem[stem.length - 2]) add(stem.dropLast(1))
                    if (stem.endsWith("i")) add(stem.dropLast(1) + "y")
                }
            }
            else -> Unit
        }
        CLITICS[language]?.let { rule ->
            // dámelo: damelo, then da; sentémonos: sentemos lost its s, parlarne: parlar lost its e.
            var k = WordsFile.fold(w)
            repeat(2) {
                val cut = rule.find(k) ?: return@repeat
                k = k.substring(0, cut.range.first)
                if (k.length < 2) return@repeat
                // "parlar" is a word of its own in Italian, but parlare is the one wanted.
                if (language == WordLanguage.ITALIAN) { add(k + "e"); add(k) } else { add(k); add(k + "s"); add(k + "d") }
            }
        }
    }

    /** Haustürschlüssel: the longest word it ends with that's a noun, and the rest, with or without the s between. */
    private fun compound(f: WordsFile, word: String): WordFound? {
        if (word.length < 8 || word.any { !it.isLetter() }) return null
        val parts = ArrayList<WordFound>()
        var left = word
        while (parts.size < 4) {
            val whole = if (parts.isEmpty()) null else first(f, left)
            if (whole != null) { parts.add(0, whole); left = ""; break }
            val at = (3..left.length - 3).firstOrNull { i -> direct(f, left.substring(i).replaceFirstChar { it.uppercase() })?.let { it.entries.first().p == "noun" && it.entries.first().r > 0 && it.entries.first().w.length > 2 } == true } ?: break
            parts.add(0, direct(f, left.substring(at).replaceFirstChar { it.uppercase() })!!)
            left = left.substring(0, at)
        }
        if (left.isNotEmpty() || parts.size < 2) return null
        return WordFound(word, parts.asReversed().flatMap { it.entries.take(1) }, parts = parts.map { it.head })
    }

    private fun first(f: WordsFile, part: String): WordFound? = listOf(part, part.removeSuffix("s"), part.removeSuffix("es"), part.removeSuffix("n")).distinct()
        .filter { it.length >= 3 }.firstNotNullOfOrNull { p -> direct(f, p.replaceFirstChar { it.uppercase() }) ?: direct(f, p.lowercase()) }

    /** What [query] could be, as it's typed: the word itself, what it's a form of, what starts with it, and (not in English) what means it in English. */
    fun search(language: WordLanguage, query: String, limit: Int = 40): List<WordEntry> {
        val f = file(language.code)?.takeIf { language.own } ?: return emptyList()
        val key = WordsFile.fold(query)
        if (key.isEmpty() || key.length > MAX_WORD) return emptyList()
        val out = LinkedHashMap<String, WordEntry>()
        fun take(e: WordEntry) { out.getOrPut(e.w + "\t" + e.p) { e } }
        val itself = find(language, query)?.takeIf { it.parts.isEmpty() }?.entries.orEmpty()
        val meaning = if (language == WordLanguage.ENGLISH) emptyList()
        else f.get("e", key).firstOrNull()?.split('\u001f')?.take(MEANING_IT)?.flatMap { w -> named(f, w).take(2) }.orEmpty()
        // "happy" is a German word too, but glücklich is the one used; "die" is the article before it's sterben.
        fun used(l: List<WordEntry>) = l.firstOrNull()?.r?.takeIf { it > 0 } ?: Int.MAX_VALUE
        (if (used(itself) <= used(meaning)) itself + meaning else meaning.take(3) + itself + meaning.drop(3)).forEach(::take)
        val starts = ArrayList<WordEntry>()
        var seen = 0
        f.startingWith("w", key) { _, v ->
            runCatching { json.decodeFromString(WordEntry.serializer(), v()) }.getOrNull()?.let { starts += it }
            ++seen < SCAN
        }
        starts.sortedWith(compareBy({ if (it.r == 0) Int.MAX_VALUE else it.r }, { it.w.length })).forEach(::take)
        return out.values.take(limit)
    }

    /** Words for the same thing, by meaning. English words carry theirs in their meanings. */
    fun synonyms(language: WordLanguage, head: String): List<WordGroup> {
        val f = file(language.code) ?: return emptyList()
        val key = WordsFile.fold(head)
        if (language == WordLanguage.ENGLISH) return entries(f, key).filter { closeness(it.w, head) < 2 }.flatMap { e -> e.s.filter { it.y.isNotEmpty() || it.z.isNotEmpty() }.map { WordGroup(it.d, it.y, it.z) } }
        val rows = f.get("s", key)
        // The word as it's written, when the file has that; else one that differs by its accents.
        val best = rows.minOfOrNull { closeness(it.substringBefore('\t'), head) } ?: return emptyList()
        return rows.filter { closeness(it.substringBefore('\t'), head) == best }.flatMap { it.substringAfter('\t').split(' ') }.distinct().mapNotNull { id ->
            val g = id.toIntOrNull()?.let { f.get("g", "%06d".format(java.util.Locale.ROOT, it)) }?.firstOrNull() ?: return@mapNotNull null
            runCatching { json.decodeFromString(WordGroup.serializer(), g) }.getOrNull()?.let { it.copy(w = it.w.filter { w -> !w.equals(head, ignoreCase = true) }) }?.takeIf { it.w.isNotEmpty() }
        }
    }

    /** An English word in the other languages, by meaning. */
    fun translations(english: String): Map<WordLanguage, List<WordTranslations>> {
        val f = file("en") ?: return emptyMap()
        val all = f.get("t", WordsFile.fold(english)).mapNotNull { runCatching { json.decodeFromString(TRANSLATIONS, it) }.getOrNull() }
        return WordLanguage.entries.mapNotNull { l -> all.flatMap { it[l.code].orEmpty() }.takeIf { it.isNotEmpty() }?.let { l to it } }.toMap()
    }

    companion object {
        private const val MAX_WORD = 60
        private const val MAX_ENTRIES = 8
        private const val MAX_ALSO = 3
        private const val MEANING_IT = 12
        /** So one letter doesn't read a whole language. */
        private const val SCAN = 400
        private val TRANSLATIONS = MapSerializer(String.serializer(), ListSerializer(WordTranslations.serializer()))
        private val CLITICS = mapOf(
            WordLanguage.SPANISH to Regex("(?:me|te|se|nos|os|lo|la|los|las|le|les)$"),
            WordLanguage.ITALIAN to Regex("(?:mi|ti|si|ci|vi|lo|la|li|le|ne|gli|me|te|se|ce|ve|glie)$")
        )

        /** "happy (ugs., engl.)" and "(sich) freuen" without what's said about them: the word to put in a text or look up. */
        fun bare(word: String): String = word.replace(ASIDE, " ").split(' ').filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { word }
        private val ASIDE = Regex("\\([^)]*\\)")

        /** The short English words a meaning gives: "happy, merry (trait)" is happy and merry. */
        fun plainMeanings(e: WordEntry): List<String> = e.s.flatMap { s ->
            bare(s.d).split(';', ',').map { it.trim().trimEnd('.').removePrefix("to ").removePrefix("a ").removePrefix("an ").removePrefix("the ") }
        }.filter { it.length in 1..30 && it.count { c -> c == ' ' } <= 2 && " of" !in it }.distinct()
    }
}
