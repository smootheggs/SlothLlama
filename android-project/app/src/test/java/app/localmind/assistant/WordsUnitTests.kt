package app.localmind.assistant

import app.localmind.assistant.domain.words.WordEntry
import app.localmind.assistant.domain.words.WordFinder
import app.localmind.assistant.domain.words.WordLanguage
import app.localmind.assistant.domain.words.WordsFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.zip.Deflater

/** Writes a small .words file, as scripts/build_words.py does, [block] bytes to a block. */
internal object WordsSample {
    private fun pack(b: ByteArray): ByteArray {
        val d = Deflater(9); d.setInput(b); d.finish()
        val out = ByteArrayOutputStream(); val buf = ByteArray(4096)
        while (!d.finished()) out.write(buf, 0, d.deflate(buf))
        d.end()
        return out.toByteArray()
    }

    private fun quote(s: String) = kotlinx.serialization.json.JsonPrimitive(s).toString()

    fun bytes(lang: String, tables: Map<String, List<Pair<String, String>>>, block: Int = 200): ByteArray {
        val body = ByteArrayOutputStream()
        val head = tables.entries.joinToString(",") { (name, rows) ->
            val at = body.size()
            val sorted = rows.withIndex().sortedWith { a, b -> compare(a.value.first, b.value.first).let { if (it != 0) it else a.index - b.index } }.map { it.value }
            val blocks = ArrayList<String>()
            var raw = ByteArrayOutputStream(); var first: String? = null; var last: String? = null
            fun close() { first?.let { val p = pack(raw.toByteArray()); blocks += "[${quote(it)},${p.size},${raw.size()}]"; body.write(p) }; raw = ByteArrayOutputStream(); first = null }
            for ((k, v) in sorted) {
                if (raw.size() >= block && k != last) close()
                if (first == null) first = k
                raw.write("$k\t$v\n".toByteArray()); last = k
            }
            close()
            "${quote(name)}:{\"at\":$at,\"blocks\":[${blocks.joinToString(",")}]}"
        }
        val start = pack("{\"lang\":${quote(lang)},\"tables\":{$head}}".toByteArray())
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply { write(WordsFile.MAGIC.toByteArray()); writeInt(start.size); write(start); write(body.toByteArray()) }
        return out.toByteArray()
    }

    private fun compare(a: String, b: String): Int {
        val x = a.toByteArray(); val y = b.toByteArray()
        for (i in 0 until minOf(x.size, y.size)) { val d = (x[i].toInt() and 255) - (y[i].toInt() and 255); if (d != 0) return d }
        return x.size - y.size
    }

    fun file(b: ByteArray) = WordsFile(object : WordsFile.Bytes {
        override val size = b.size.toLong()
        override fun read(into: ByteBuffer, at: Long): Int { val n = minOf(into.remaining().toLong(), b.size - at).toInt(); into.put(b, at.toInt(), n); return n }
        override fun close() = Unit
    })

    private fun w(json: String) = WordsFile.fold(Regex("\"w\":\"([^\"]+)\"").find(json)!!.groupValues[1]) to json
    private fun f(form: String, head: String) = WordsFile.fold(form).let { k -> k to (if (k == form) "" else form) + "\t" + head }

    private val files = mapOf(
        "en" to mapOf(
            "w" to listOf(
                w("""{"w":"bright","p":"adjective","i":"bɹaɪt","r":1795,"s":[{"d":"having strong or striking color","x":["bright dress"],"y":["brilliant","vivid"]},{"d":"emitting or reflecting light readily","a":["dull"]}]}"""),
                w("""{"w":"bright","p":"adverb","r":1795,"s":[{"d":"with brightness","y":["brightly"]}]}"""),
                w("""{"w":"brilliant","p":"adjective","r":2100,"s":[{"d":"of surpassing excellence","y":["superb"]}]}"""),
                w("""{"w":"vivid","p":"adjective","r":9000,"s":[{"d":"evoking lifelike images","y":["graphic","lifelike"]}]}"""),
                w("""{"w":"boat","p":"noun","r":800,"s":[{"d":"a small vessel"}]}"""), w("""{"w":"carry","p":"verb","r":700,"s":[{"d":"move while supporting"}]}"""),
                w("""{"w":"run","p":"verb","r":100,"s":[{"d":"move fast"}]}"""), w("""{"w":"happy","p":"adjective","r":300,"s":[{"d":"enjoying or showing joy","y":["glad"],"z":["cheerful"],"a":["unhappy"]}]}"""),
                w("""{"w":"go","p":"verb","r":20,"s":[{"d":"change location"}]}""")
            ),
            "f" to listOf(f("went", "go")),
            "t" to listOf("bright" to """{"de":[{"l":"vivid","w":[{"w":"lebhaft"}]},{"l":"luminous","w":[{"w":"hell"},{"w":"glänzend"}]}],"fr":[{"l":"happy","w":[{"w":"heureux","g":"m"}]}],"ja":[{"l":"luminous","w":[{"w":"明るい","r":"あかるい"}]}],"zh":[{"l":"intelligent","w":[{"w":"聪明","r":"cōngmíng","t":"聰明"}]}]}""",
                "happy" to """{"de":[{"w":[{"w":"glücklich"}]}],"es":[{"w":[{"w":"feliz"}]}]}""")
        ),
        "de" to mapOf(
            "w" to listOf(
                w("""{"w":"Haus","p":"noun","g":"n","n":"Häuser","i":"haʊ̯s","r":255,"s":[{"d":"house"},{"d":"home (in various phrases)"}]}"""), w("""{"w":"hausen","p":"verb","s":[{"d":"to dwell"}]}"""),
                w("""{"w":"Tür","p":"noun","g":"f","n":"Türen","r":400,"s":[{"d":"door"}]}"""), w("""{"w":"Arbeit","p":"noun","g":"f","r":500,"s":[{"d":"work"}]}"""), w("""{"w":"Amt","p":"noun","g":"n","r":900,"s":[{"d":"office"}]}"""),
                w("""{"w":"glücklich","p":"adjective","i":"ˈɡlʏklɪç","r":597,"s":[{"d":"happy; both momentarily and generally in life","l":"of living beings"},{"d":"lucky; fortunate","l":"of events"}]}"""),
                w("""{"w":"froh","p":"adjective","r":730,"s":[{"d":"glad"}]}"""), w("""{"w":"gehen","p":"verb","r":60,"s":[{"d":"to go"}]}"""),
                w("""{"w":"laufen","p":"verb","r":695,"s":[{"d":"to run"}]}"""), w("""{"w":"Lauf","p":"noun","g":"m","r":900,"s":[{"d":"run"}]}""")
            ),
            "f" to listOf(f("Häuser", "Haus"), f("hause", "hausen"), f("Hause", "Haus"), f("ging", "gehen"), f("Läufen", "Lauf"), f("Laufen", "laufen"), f("Türen", "Tür")),
            "e" to listOf("happy" to "glücklich\u001ffroh", "house" to "Haus"),
            "s" to listOf("glucklich" to "glücklich\t0 1", "froh" to "froh\t0"),
            "g" to listOf("000000" to """{"w":["glücklich","froh","happy (ugs., engl.)"]}""", "000001" to """{"w":["glücklich","frei von Sorgen"]}""")
        ),
        "es" to mapOf(
            "w" to listOf(w("""{"w":"casa","p":"noun","g":"f","r":91,"s":[{"d":"house"}]}"""), w("""{"w":"casar","p":"verb","r":3000,"s":[{"d":"to marry"}]}"""), w("""{"w":"dar","p":"verb","r":80,"s":[{"d":"to give"}]}"""),
                w("""{"w":"ir","p":"verb","r":30,"s":[{"d":"to go"}]}"""), w("""{"w":"ser","p":"verb","r":10,"s":[{"d":"to be"}]}"""), w("""{"w":"feliz","p":"adjective","r":338,"s":[{"d":"happy, merry (trait)"}]}"""), w("""{"w":"sentar","p":"verb","r":900,"s":[{"d":"to sit"}]}""")),
            "f" to listOf(f("casa", "casar"), f("da", "dar"), f("fuimos", "ir"), f("fuimos", "ser"), f("sentemos", "sentar")),
            "e" to listOf("happy" to "feliz"), "s" to emptyList(), "g" to emptyList()
        ),
        "fr" to mapOf("w" to listOf(w("""{"w":"heure","p":"noun","g":"f","r":90,"s":[{"d":"hour"}]}"""), w("""{"w":"cote","p":"noun","g":"f","r":4000,"s":[{"d":"quotation"}]}"""), w("""{"w":"côté","p":"noun","g":"m","r":200,"s":[{"d":"side"}]}"""))),
        "it" to mapOf("w" to listOf(w("""{"w":"parlare","p":"verb","r":70,"s":[{"d":"to speak"}]}""")), "f" to emptyList()),
        "zh" to mapOf("s" to listOf("高兴" to "高兴\t0"), "g" to listOf("000000" to """{"l":"the emotion of great happiness","w":["高兴","快乐","欢喜"]}""")),
        "ja" to mapOf("s" to listOf("嬉しい" to "嬉しい\t0"), "g" to listOf("000000" to """{"l":"enjoying or showing joy","w":["嬉しい","喜ばしい","幸せ"]}"""))
    )

    fun open(code: String): WordsFile? = files[code]?.let { file(bytes(code, it)) }
}

/** (3.0.6) The .words files and what's found in them. */
class WordsUnitTests {
    private val finder = WordFinder(HashMap<String, WordsFile?>().let { m -> { c -> m.getOrPut(c) { WordsSample.open(c) } } })
    private fun found(l: WordLanguage, w: String) = finder.find(l, w)
    private fun heads(l: WordLanguage, w: String) = found(l, w)?.entries?.map { it.w }

    // --- the file ---

    @Test fun `every key is found, and what's between isn't`() {
        val rows = (0 until 900).map { "k%04d".format(it * 2) to "v$it" } + ("k0100" to "again") + ("水" to "water") + ("😀" to "face")
        val f = WordsSample.file(WordsSample.bytes("x", mapOf("w" to rows), block = 300))
        for (i in 0 until 900) assertEquals(if (i == 50) listOf("v50", "again") else listOf("v$i"), f.get("w", "k%04d".format(i * 2)))
        listOf("", "a", "k", "k0001", "k1799", "z", "火").forEach { assertEquals(it, emptyList<String>(), f.get("w", it)) }
        assertEquals(listOf("water"), f.get("w", "水")); assertEquals(listOf("face"), f.get("w", "😀"))
        val out = ArrayList<String>(); f.startingWith("w", "k17") { k, _ -> out += k; true }
        assertEquals(50, out.size)
        assertEquals(emptyList<String>(), f.get("none", "k0000"))
    }

    @Test fun `a file that's wrong is refused, not read`() {
        val good = WordsSample.bytes("x", mapOf("w" to (0 until 200).map { "k$it" to "v" }))
        listOf(ByteArray(0), ByteArray(12), good.copyOf(40), good.copyOf(good.size - 30), good.clone().also { it[0] = 0 }, good.clone().also { it[8] = 0x7f }, good.clone().also { it[30] = (it[30] + 1).toByte() })
            .forEachIndexed { i, b -> assertThrows("case $i", Exception::class.java) { WordsSample.file(b).get("w", "k199") } }
        val broken = good.clone().also { for (i in it.size - 20 until it.size) it[i] = 0 }
        assertThrows(IOException::class.java) { WordsSample.file(broken).get("w", "k99") }
    }

    @Test fun `folding`() = listOf("Häuser" to "hauser", "Straße" to "strasse", "cœur" to "coeur", "L’Été " to "l'ete", "ÑANDÚ" to "nandu", "が" to "か").forEach { (a, b) -> assertEquals(b, WordsFile.fold(a)) }

    // --- finding a word ---

    @Test fun `the word itself, and one it's a form of`() {
        assertEquals(listOf("glücklich"), heads(WordLanguage.GERMAN, "glücklich"))
        found(WordLanguage.GERMAN, "ging")!!.let { assertEquals("gehen", it.head); assertEquals(listOf("gehen"), it.formOf) }
        found(WordLanguage.SPANISH, "fuimos")!!.let { assertEquals(listOf("ser", "ir"), it.entries.map { e -> e.w }) }
        found(WordLanguage.SPANISH, "casa")!!.let { assertEquals(listOf("casa", "casar"), it.entries.map { e -> e.w }); assertTrue(it.formOf.isEmpty()) }
        assertNull(found(WordLanguage.GERMAN, "xyzzy")); assertNull(found(WordLanguage.GERMAN, " .,")); assertNull(found(WordLanguage.MANDARIN, "水"))
    }

    @Test fun `capitals and accents choose between words`() {
        assertEquals("Haus", found(WordLanguage.GERMAN, "Häuser")!!.head)
        assertEquals("Haus", found(WordLanguage.GERMAN, "Hause")!!.head)
        assertEquals("Lauf", found(WordLanguage.GERMAN, "Läufen")!!.head)
        assertEquals("côté", found(WordLanguage.FRENCH, "côté")!!.head)
        assertEquals("cote", found(WordLanguage.FRENCH, "cote")!!.head)
        assertEquals("typed without its accent", "glücklich", found(WordLanguage.GERMAN, "glucklich")!!.head)
    }

    @Test fun `what's put on a word comes off`() {
        assertEquals("heure", found(WordLanguage.FRENCH, "l’heure")!!.head)
        assertEquals("dar", found(WordLanguage.SPANISH, "dámelo")!!.head)
        assertEquals("sentar", found(WordLanguage.SPANISH, "sentémonos")!!.head)
        assertEquals("parlare", found(WordLanguage.ITALIAN, "parlarne")!!.head)
        listOf("boats" to "boat", "boat's" to "boat", "carries" to "carry", "carried" to "carry", "running" to "run", "happier" to "happy", "brightest" to "bright", "went" to "go")
            .forEach { (a, b) -> assertEquals(a, b, found(WordLanguage.ENGLISH, a)?.head) }
    }

    @Test fun `a German word made of others is taken apart`() {
        assertEquals(listOf("Haus", "Tür"), found(WordLanguage.GERMAN, "Haustüren")!!.parts)
        assertEquals(listOf("Arbeit", "Amt"), found(WordLanguage.GERMAN, "Arbeitsamt")!!.parts)
        assertNull(found(WordLanguage.GERMAN, "Haustürxx"))
    }

    // --- searching, synonyms, translations ---

    @Test fun `searching by the word, its start, or English`() {
        fun s(l: WordLanguage, q: String) = finder.search(l, q).map { it.w }.distinct()
        assertEquals(listOf("glücklich", "froh"), s(WordLanguage.GERMAN, "happy"))
        assertEquals("the most used first", listOf("Haus", "hausen"), s(WordLanguage.GERMAN, "hau"))
        assertEquals("gehen", s(WordLanguage.GERMAN, "ging").first())
        assertEquals(listOf("bright", "brilliant"), s(WordLanguage.ENGLISH, "bri"))
        assertEquals(emptyList<String>(), s(WordLanguage.ENGLISH, "  "))
    }

    @Test fun `synonyms, without the word itself`() {
        assertEquals(listOf(listOf("froh", "happy (ugs., engl.)"), listOf("frei von Sorgen")), finder.synonyms(WordLanguage.GERMAN, "glücklich").map { it.w })
        assertEquals(listOf("having strong or striking color", "with brightness"), finder.synonyms(WordLanguage.ENGLISH, "bright").map { it.l })
        assertEquals(listOf("快乐", "欢喜"), finder.synonyms(WordLanguage.MANDARIN, "高兴").single().w)
        assertEquals(0, finder.synonyms(WordLanguage.CANTONESE, "開心").size)
        assertEquals("happy", WordFinder.bare("happy (ugs., engl.)")); assertEquals("freuen", WordFinder.bare("(sich) freuen")); assertEquals("(x)", WordFinder.bare("(x)"))
    }

    @Test fun `translations by meaning`() {
        val t = finder.translations("Bright")
        assertEquals(listOf(WordLanguage.GERMAN, WordLanguage.FRENCH, WordLanguage.MANDARIN, WordLanguage.JAPANESE), t.keys.toList())
        assertEquals(listOf("hell", "glänzend"), t[WordLanguage.GERMAN]!![1].w.map { it.w })
        assertEquals("聰明", t[WordLanguage.MANDARIN]!!.single().w.single().t)
        assertEquals(listOf("happy", "both momentarily and generally in life", "lucky", "fortunate").filter { it.length <= 30 }, WordFinder.plainMeanings(finder.find(WordLanguage.GERMAN, "glücklich")!!.entries.first()))
    }

    @Test fun `which language a text is in`() {
        mapOf(
            "By the time they reached the harbour the rain had gone." to WordLanguage.ENGLISH, "Nous étions heureux dans cette maison, même quand il pleuvait sur les toits." to WordLanguage.FRENCH,
            "Ich habe das Haus nicht gesehen, und es war dunkel." to WordLanguage.GERMAN, "No sé por qué los perros ladran en la noche, pero es así." to WordLanguage.SPANISH,
            "Non so perché il cane abbaia, ma è una notte come le altre." to WordLanguage.ITALIAN, "我昨天去了北京。" to WordLanguage.MANDARIN, "佢哋喺屋企食飯。" to WordLanguage.CANTONESE, "昨日、東京へ行きました。" to WordLanguage.JAPANESE
        ).forEach { (t, l) -> assertEquals(t, l, WordLanguage.guess(t)) }
        assertNull(WordLanguage.guess("Ok")); assertNull(WordLanguage.guess(""))
    }

    // --- the real files, when this build has them ---

    @Test fun `the files as built`() {
        val dir = File("src/main/assets/words")
        assumeTrue(File(dir, "en.words").isFile)
        val real = WordFinder(HashMap<String, WordsFile>().let { m -> { c ->
            m.getOrPut(c) {
                val f = RandomAccessFile(File(dir, "$c.words"), "r")
                WordsFile(object : WordsFile.Bytes { override val size = f.length(); override fun read(into: ByteBuffer, at: Long) = f.channel.read(into, at); override fun close() = f.close() })
            }
        } })
        fun head(l: WordLanguage, w: String) = real.find(l, w)?.head
        listOf(
            Triple(WordLanguage.GERMAN, "Häuser", "Haus"), Triple(WordLanguage.GERMAN, "ging", "gehen"), Triple(WordLanguage.SPANISH, "dámelo", "dar"), Triple(WordLanguage.SPANISH, "casa", "casa"),
            Triple(WordLanguage.FRENCH, "l'heure", "heure"), Triple(WordLanguage.FRENCH, "allâmes", "aller"), Triple(WordLanguage.ITALIAN, "parlarne", "parlare"), Triple(WordLanguage.ITALIAN, "andato", "andare"),
            Triple(WordLanguage.ENGLISH, "boats", "boat"), Triple(WordLanguage.ENGLISH, "went", "go"), Triple(WordLanguage.ENGLISH, "running", "running")
        ).forEach { (l, w, h) -> assertEquals("$w", h, head(l, w)) }
        assertEquals("glücklich", real.search(WordLanguage.GERMAN, "happy").first().w)
        assertTrue(real.search(WordLanguage.GERMAN, "die").first().w in listOf("der", "die", "das"))
        mapOf(WordLanguage.GERMAN to "glücklich", WordLanguage.SPANISH to "feliz", WordLanguage.FRENCH to "heureux", WordLanguage.ITALIAN to "felice", WordLanguage.ENGLISH to "bright", WordLanguage.JAPANESE to "嬉しい", WordLanguage.MANDARIN to "高兴", WordLanguage.CANTONESE to "開心")
            .forEach { (l, w) -> assertTrue(w, real.synonyms(l, w).isNotEmpty()) }
        assertEquals(setOf(WordLanguage.SPANISH, WordLanguage.GERMAN, WordLanguage.FRENCH, WordLanguage.ITALIAN, WordLanguage.JAPANESE, WordLanguage.MANDARIN), real.translations("water").keys)
        println("water " + real.translations("water")); println("happy " + real.translations("happy")[WordLanguage.MANDARIN]); println("compound " + real.find(WordLanguage.GERMAN, "Krankenversicherungsbeitrag"))
        for (c in listOf("en", "es", "de", "fr", "it")) {
            val l = WordLanguage.entries.first { it.code == c }; val t = System.nanoTime()
            repeat(200) { i -> real.search(l, "abcdefghilmnoprstuv"[i % 19].toString() + "aeiou"[i % 5]) }
            println("$c: ${(System.nanoTime() - t) / 200_000} µs a search")
        }
        assertNotNull(WordEntry("x").kind)
    }

    // --- at the cursor ---

    private fun at(marked: String, l: WordLanguage? = null): String? {
        val i = marked.indexOf('|'); val j = marked.lastIndexOf('|')
        val t = marked.replace("|", "")
        return app.localmind.assistant.domain.words.WordAt.range(t, i, if (j > i) j - 1 else i, l)?.let { t.substring(it) }
    }

    @Test
    fun theWordAtTheCursor() {
        assertEquals("quick", at("the qu|ick fox"))
        assertEquals("quick", at("the quick| fox"))
        assertEquals("quick", at("the |quick fox"))
        assertEquals("don't", at("I do|n't know"))
        assertEquals("well-known", at("a well-kno|wn fact"))
        assertEquals(null, at("the fox. |"))
        assertEquals(null, at("|"))
        assertEquals("glücklich", at("**glück|lich**"))
        assertEquals("heure", at("à l'heu|re", WordLanguage.FRENCH))
        assertEquals("heure", at("à l’heure|", WordLanguage.FRENCH))
        assertEquals("acqua", at("dell'acq|ua", WordLanguage.ITALIAN))
        assertEquals("look up", at("to |look up| a word"))
        assertEquals("look", at("to |look |a word"))
        assertEquals(null, at("two\n|li\nnes| here"))
    }

    @Test
    fun aWordKeepsTheCapitalsOfTheOneItReplaces() {
        val put = app.localmind.assistant.domain.words.WordAt::inPlaceOf
        assertEquals("froh", put("glücklich", "froh"))
        assertEquals("Froh", put("Glücklich", "froh"))
        assertEquals("FROH", put("GLÜCKLICH", "froh"))
        assertEquals("Gebäude", put("Haus", "Gebäude"))
        assertEquals("happy", put("froh", "happy (ugs., engl.)"))
        assertEquals("高兴", put("快乐", "高兴"))
    }

    @Test
    fun theLanguageAtTheCursor() {
        val at = { t: String, i: Int -> app.localmind.assistant.domain.words.WordAt.language(t, i) }
        assertEquals(WordLanguage.ENGLISH, at("The word for it is 高兴 and that was the end of it.", 3))
        assertEquals(WordLanguage.MANDARIN, at("The word for it is 高兴 and that was the end of it.", 21))
        assertEquals(WordLanguage.JAPANESE, at("今日はとても嬉しいです", 2))
        assertEquals(WordLanguage.CANTONESE, at("我哋今日好開心，冇嘢做", 3))
        assertEquals(WordLanguage.GERMAN, at("Das ist nicht der Weg, und sie war auch da.", 20))
        assertEquals(null, at("hello", 2))
        assertEquals(null, at("", 0))
    }

    @Test
    fun romajiIsReadAsKana() {
        val k = app.localmind.assistant.domain.japanese.JaWords::kana
        assertEquals("たべる", k("taberu")); assertEquals("がっこう", k("gakkou")); assertEquals("とうきょう", k("Tōkyō"))
        assertEquals("こんにちは", k("konnichiha")); assertEquals("しんぶん", k("shinbun")); assertEquals("まっちゃ", k("matcha"))
        assertEquals("うれしい", k("ureshii")); assertEquals("きんようび", k("kin'youbi")); assertEquals("じしょ", k("jisho"))
        assertEquals(null, k("bright")); assertEquals(null, k("")); assertEquals(null, k("嬉しい"))
    }
}
