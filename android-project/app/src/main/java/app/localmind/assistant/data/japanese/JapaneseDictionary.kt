package app.localmind.assistant.data.japanese

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import app.localmind.assistant.domain.japanese.Deinflect
import app.localmind.assistant.domain.japanese.JaSplit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** (2.62) One sense of a Japanese word: its parts of speech (JMdict's codes) and English glosses. */
@Serializable
data class JaSense(val p: List<String> = emptyList(), val g: List<String> = emptyList(), val m: List<String> = emptyList())

/** (2.62) A Japanese dictionary entry: its written forms (most usual first), readings, and senses. */
data class JaEntry(val id: Long, val kanji: List<String>, val kana: List<String>, val common: Boolean, val senses: List<JaSense>) {
    val headword: String get() = kanji.firstOrNull() ?: kana.first()
}

/** (2.62) A kanji's readings and meanings, from KANJIDIC2. */
data class JaKanji(val literal: String, val on: List<String>, val kun: List<String>, val meanings: String, val grade: Int, val strokes: Int, val jlpt: Int)

/** (2.62) One entry a tap found: the dictionary form it was found under, the forms undone ("polite", "past"), the entry. */
data class JaHit(val term: String, val reasons: List<String>, val entry: JaEntry)

/** (2.62) What a tap found: the text as met and every entry it may be, most usual first. */
data class JaLookup(val met: String, val hits: List<JaHit>)

/**
 * (2.62) A word for its sheet: the lookup and the kanji its entries are written in. (2.66)
 * [pitch]: Kanjium's accent field for each entry's headword and first reading, by entry id.
 */
data class JaWord(val lookup: JaLookup, val kanji: List<JaKanji>, val pitch: Map<Long, String> = emptyMap())

/**
 * (2.62) The offline Japanese dictionary (assets/japanese/japanese.db, built at build time from
 * JMdict and KANJIDIC2 by scripts/fetch-japanese.sh; CC BY-SA 4.0, EDRDG). Copied out of the APK
 * once, then opened read-only, like the Chinese one. A tap looks for the longest word starting
 * there, its endings undone by [Deinflect] and kept only where the entry is that kind of word.
 */
@Singleton
class JapaneseDictionary @Inject constructor(@ApplicationContext private val context: Context) {
    private val mutex = Mutex()
    @Volatile private var db: SQLiteDatabase? = null
    private val json = Json { ignoreUnknownKeys = true }
    private val senses = ListSerializer(JaSense.serializer())

    val isAvailable: Boolean by lazy { runCatching { context.assets.open("$ASSET_DIR/PINNED").close() }.isSuccess }

    private suspend fun database(): SQLiteDatabase? {
        db?.let { return it }
        if (!isAvailable) return null
        return mutex.withLock {
            db ?: withContext(Dispatchers.IO) {
                runCatching { openLocked() }.onFailure { Log.e(TAG, "Couldn't open the Japanese dictionary", it) }.getOrNull()
            }
        }
    }

    private fun openLocked(): SQLiteDatabase {
        val version = context.assets.open("$ASSET_DIR/PINNED").bufferedReader().use { it.readText().trim() }
        val dir = File(context.noBackupFilesDir, "japanese").apply { mkdirs() }
        val file = File(dir, "japanese.db")
        val stamp = File(dir, "PINNED")
        if (!file.isFile || !stamp.isFile || stamp.readText().trim() != version) {
            val part = File(dir, "japanese.db.part")
            context.assets.open("$ASSET_DIR/japanese.db").use { input -> part.outputStream().use { input.copyTo(it, 1 shl 16) } }
            check(part.renameTo(file)) { "Couldn't move the Japanese dictionary into place" }
            stamp.writeText(version)
        }
        return SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).also { db = it }
    }

    /** The longest word starting at [offset] in [text], or null if there's none (or it isn't Japanese). */
    suspend fun lookupAt(text: String, offset: Int): JaLookup? {
        if (offset !in text.indices || !Deinflect.isJapanese(text[offset])) return null
        val db = database() ?: return null
        return withContext(Dispatchers.IO) {
            var end = offset
            while (end < text.length && end - offset < MAX_SCAN && Deinflect.isJapanese(text[end])) end++
            for (stop in end downTo offset + 1) {
                find(db, text.substring(offset, stop))?.let { return@withContext it }
            }
            null
        }
    }

    /** (2.62) The word at [offset] with its kanji, for a sheet or a card. */
    suspend fun wordAt(text: String, offset: Int): JaWord? {
        val found = lookupAt(text, offset) ?: return null
        val pitch = found.hits.map { it.entry }.distinctBy { it.id }.mapNotNull { e ->
            val reading = e.kana.firstOrNull() ?: return@mapNotNull null
            pitchOf(e.headword, reading)?.let { e.id to it }
        }.toMap()
        return JaWord(found, kanjiOf(found.hits.joinToString("") { it.entry.headword }), pitch)
    }

    /**
     * (2.69) The dictionary words of [text] for coverage ([JaSplit]: TinySegmenter's breaks, the
     * longest match, endings undone), each with its most usual entry. At most [MAX_SPLIT] characters.
     */
    suspend fun wordsIn(text: String): List<JaSplit.Hit<JaEntry>> {
        val db = database() ?: return emptyList()
        return withContext(Dispatchers.IO) { JaSplit.words(text.take(MAX_SPLIT)) { piece -> find(db, piece)?.hits?.firstOrNull()?.entry } }
    }

    /** [word] as met, or what its endings undo to. */
    suspend fun lookup(word: String): JaLookup? {
        val db = database() ?: return null
        return withContext(Dispatchers.IO) { find(db, word) }
    }

    /** (3.0.6) Entries written or read with something that starts with [start], the common and the short first. */
    suspend fun startingWith(start: String, limit: Int = 40): List<JaEntry> {
        if (start.isEmpty() || !Deinflect.isJapanese(start[0])) return emptyList()
        val db = database() ?: return emptyList()
        return withContext(Dispatchers.IO) {
            val ids = db.rawQuery(
                "SELECT id, MIN(rank * 4 + length(term)) AS o FROM terms WHERE term >= ? AND term < ? GROUP BY id ORDER BY o LIMIT $limit",
                arrayOf(start, start + "\uffff")
            ).use { r -> buildList { while (r.moveToNext()) add(r.getLong(0)) } }
            ids.mapNotNull { id ->
                db.rawQuery("SELECT id, kanji, kana, common, senses FROM entries WHERE id = ?", arrayOf(id.toString())).use { r -> if (r.moveToFirst()) entry(r) else null }
            }
        }
    }

    private fun entry(r: android.database.Cursor): JaEntry {
        val s = runCatching { json.decodeFromString(senses, r.getString(4)) }.getOrDefault(emptyList())
        return JaEntry(r.getLong(0), r.getString(1).split('｜').filter { it.isNotBlank() }, r.getString(2).split('｜').filter { it.isNotBlank() }, r.getInt(3) == 1, s)
    }

    /** (2.65) Kanjium's pitch accent for [term] read [reading] ("2", "0,2"…), or null. */
    suspend fun pitchOf(term: String, reading: String): String? {
        val db = database() ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                db.rawQuery("SELECT accents FROM pitch WHERE term = ? AND reading = ?", arrayOf(term, reading)).use { r -> if (r.moveToFirst()) r.getString(0) else null }
            }.getOrNull()
        }
    }

    /** The kanji in [text] that KANJIDIC2 has, in order. */
    suspend fun kanjiOf(text: String): List<JaKanji> {
        val db = database() ?: return emptyList()
        return withContext(Dispatchers.IO) {
            text.filter { it in '\u3400'..'\u9fff' }.toList().distinct().take(12).mapNotNull { c ->
                db.rawQuery("SELECT onyomi, kunyomi, meanings, grade, strokes, jlpt FROM kanji WHERE literal = ?", arrayOf(c.toString())).use { r ->
                    if (!r.moveToFirst()) null else JaKanji(
                        c.toString(), r.getString(0).split('、').filter { it.isNotBlank() }, r.getString(1).split('、').filter { it.isNotBlank() },
                        r.getString(2), r.getInt(3), r.getInt(4), r.getInt(5)
                    )
                }
            }
        }
    }

    /**
     * Every entry [met] may be: 行った is the past of 行く and of 行う, きます is polite 来る and 着る,
     * so all are kept, ordered by how usual the written form is (then by fewer endings undone).
     */
    private fun find(db: SQLiteDatabase, met: String): JaLookup? {
        val hits = Deinflect.candidates(met).flatMap(Deinflect::lookupTerms).flatMap { c ->
            entriesFor(db, c.term).filter { (_, e) -> Deinflect.fits(c.kind, e.senses.flatMap { it.p }) }
                .map { (rank, e) ->
                    // (2.64) Usually written in kana, but tapped in kanji: lower down (遣る under 行く).
                    val uk = Deinflect.usuallyKanaPenalty(met, e.senses.firstOrNull()?.m.orEmpty())
                    Triple(rank + uk, c.reasons.size, JaHit(c.term, c.reasons, e))
                }
        // (2.64) Common forms first (rank under 10), then fewer endings undone (できず: 出来る before
        // する's potential), then the form's own place.
        }.sortedWith(compareBy({ it.first / 10 }, { it.second }, { it.first })).map { it.third }.distinctBy { it.entry.id }.take(MAX_ENTRIES)
        return if (hits.isEmpty()) null else JaLookup(met, hits)
    }

    /** [term]'s entries with the rank of the form matched (0 for a common form). */
    private fun entriesFor(db: SQLiteDatabase, term: String): List<Pair<Int, JaEntry>> =
        db.rawQuery(
            "SELECT e.id, e.kanji, e.kana, e.common, e.senses, t.rank FROM terms t JOIN entries e ON e.id = t.id WHERE t.term = ? ORDER BY t.rank, e.common DESC LIMIT $MAX_ENTRIES",
            arrayOf(term)
        ).use { r ->
            buildList {
                while (r.moveToNext()) add(r.getInt(5) to entry(r))
            }
        }

    companion object {
        /** (2.62) The Japanese data's attribution (assets/japanese/NOTICE.txt), shown in Settings. */
        fun licenseText(context: Context): String? =
            runCatching { context.assets.open("$ASSET_DIR/NOTICE.txt").bufferedReader().use { it.readText() } }.getOrNull()
                // (2.69) TinySegmenter's licence goes with it: it splits Japanese corner stories into words.
                ?.let { notice -> runCatching { context.assets.open("tinysegmenter/LICENCE.txt").bufferedReader().use { notice.trimEnd() + "\n\n" + it.readText() } }.getOrDefault(notice) }

        private const val TAG = "JapaneseDictionary"
        private const val ASSET_DIR = "japanese"
        private const val MAX_SCAN = 16
        private const val MAX_SPLIT = 8_000
        private const val MAX_ENTRIES = 8
    }
}
