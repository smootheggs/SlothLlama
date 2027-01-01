package app.localmind.assistant

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import app.localmind.assistant.data.files.KeyWrapper
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.data.files.SealedDb
import app.localmind.assistant.data.files.SealedDb.State
import app.localmind.assistant.data.files.SealedPrefs
import app.localmind.assistant.data.files.yourPrefs
import app.localmind.assistant.data.library.LibraryDb
import app.localmind.assistant.data.library.rawQuery
import app.localmind.assistant.data.local.ConversationEntity
import app.localmind.assistant.data.local.LocalMindDatabase
import app.localmind.assistant.data.local.MessageEntity
import app.localmind.assistant.di.DatabaseModule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.io.File

/**
 * (2.98) The chats, the library and settings: sealed, reopened, opened again, and met with every trouble.
 * The databases need SQLCipher built for the machine running the tests (-PsqlcipherHost); without it
 * those are skipped and only the settings run.
 */
@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class ScreenCheckSealedDb {
    private class Vault(val opens: Boolean = true) : KeyWrapper {
        override fun wrap(key: ByteArray) = key.reversedArray()
        override fun unwrap(wrapped: ByteArray) = if (opens) wrapped.reversedArray() else error("no answer")
        override fun inHardware() = true
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val home = File(context.noBackupFilesDir, "seal")
    private val chatsFile get() = context.getDatabasePath(SealedDb.CHATS)
    private val libraryFile get() = context.getDatabasePath(SealedDb.LIBRARY)

    /** As a new run of the app: what the last one held in memory, SQLCipher too, is gone. */
    private fun reopen(keyOpens: Boolean = true) { SealedPrefs.settle(); SealedPrefs.forget(); SealedDb.loaded = null; Sealed.install(home, Vault(keyOpens)) {} }
    @Before fun begin() = reopen()
    @After fun end() { home.deleteRecursively(); reopen() }

    private fun cipherIsHere() = assumeTrue("SQLCipher for this machine", System.getProperty("java.library.path").orEmpty().split(File.pathSeparator).any { File(it, "libsqlcipher.so").isFile })

    private fun <T> chats(use: suspend (LocalMindDatabase) -> T): T {
        val db = DatabaseModule.provideLocalMindDatabase(context)
        return try { runBlocking { use(db) } } finally { db.close() }
    }

    private fun message(i: Int, chat: String = "c${i % 20}") = MessageEntity(
        id = "m$i", conversationId = chat, role = if (i % 2 == 0) "USER" else "ASSISTANT", content = "Message $i: 黄金掉期 🦥 it's \"quoted\" ${"x".repeat(i % 300)}",
        status = "COMPLETE", errorCode = null, parentMessageId = null, modelIdUsed = null, personaIdUsed = null, isCloudResponse = false,
        promptTokens = i, completionTokens = 0, generationSpeedTps = i / 7f, createdAt = i.toLong(), updatedAt = i.toLong()
    )

    private fun fill(messages: Int) = chats { db ->
        repeat(20) { db.dao().upsertConversation(ConversationEntity("c$it", "Chat $it", "p", "m", if (it == 3) "A summary" else null, null, it == 4, it.toLong(), it.toLong())) }
        repeat(messages) { db.dao().insertMessage(message(it)) }
    }

    private fun everything() = chats { db -> Triple(db.dao().getAllConversations(), db.dao().getAllMessages(), db.dao().conversationIdsMatching("掉期").size) }

    private fun fillLibrary() = LibraryDb(context).run {
        val w = writableDatabase
        w.execSQL("INSERT INTO documents (id, name, kind, added_at) VALUES (1, 'Metals', 'DOCUMENT', 5)")
        for (i in 1..400) {
            w.execSQL("INSERT INTO chunks (id, doc_id, ord, heading, text) VALUES (?, 1, ?, 'H', ?)", arrayOf<Any>(i, i, "Passage $i about gold"))
            w.execSQL("INSERT INTO chunks_fts (docid, tokens) VALUES (?, ?)", arrayOf<Any>(i, "passage n$i gold" + if (i % 9 == 0) " swap swap" else ""))
            w.execSQL("INSERT INTO vectors VALUES (?, 'e5', ?)", arrayOf<Any>(i, ByteArray(64) { (it * i).toByte() }))
        }
        close()
    }

    /** The search the library makes, its scores' raw numbers, and a passage's vector. */
    private fun search(): List<String> = LibraryDb(context).run {
        val r = readableDatabase
        val hits = r.rawQuery(
            "SELECT chunks_fts.docid, matchinfo(chunks_fts, 'pcnalx'), c.text FROM chunks_fts JOIN chunks c ON c.id = chunks_fts.docid WHERE chunks_fts MATCH ? ORDER BY 1",
            arrayOf("\"swap\" OR \"n17\"")
        ).use { c -> buildList { while (c.moveToNext()) add("${c.getLong(0)} ${c.getBlob(1).joinToString("")} ${c.getString(2)}") } }
        val v = r.rawQuery("SELECT vec FROM vectors WHERE chunk_id = ?", arrayOf("33")).use { it.moveToFirst(); it.getBlob(0).joinToString("") }
        close()
        hits + v
    }

    private fun holds(f: File, words: String) = listOf("", "-wal").any { File(f.path + it).let { x -> x.isFile && String(x.readBytes(), Charsets.UTF_8).contains(words) } }

    @Test
    fun `the chats and library are sealed as they're opened, hold the same, and open again when it's undone`() {
        cipherIsHere()
        fill(1500); fillLibrary()
        val before = everything(); val found = search()
        assertEquals(1500, before.second.size); assertTrue(found.size > 40)
        assertFalse(SealedDb.isSealed(chatsFile)); assertTrue(holds(chatsFile, "黄金掉期")); assertTrue(holds(libraryFile, "about gold"))
        // Files only, as 2.97: the databases aren't touched.
        Sealed.turnOn(); reopen()
        assertEquals(before, everything()); assertFalse(SealedDb.isSealed(chatsFile))

        Sealed.turnOn(everything = true)
        assertEquals(listOf(SealedDb.CHATS, SealedDb.LIBRARY), SealedDb.waiting(context))
        reopen()
        assertEquals(before, everything()); assertEquals(found, search())
        assertEquals(mapOf(SealedDb.CHATS to SealedDb.Kept(State.SEALED), SealedDb.LIBRARY to SealedDb.Kept(State.SEALED)), SealedDb.kept.value)
        assertEquals(emptyList<String>(), SealedDb.waiting(context))
        for ((f, words) in listOf(chatsFile to "黄金掉期", chatsFile to "Chat 1", chatsFile to "CREATE TABLE", libraryFile to "about gold")) assertFalse(holds(f, words))
        assertEquals("only the databases and their logs", emptyList<String>(), chatsFile.parentFile!!.list()!!.filter { Sealed.MOVING in it })
        // Written while sealed, and still there after a restart. The log beside it is sealed too.
        chats { it.dao().insertMessage(message(9001)); assertFalse(holds(chatsFile, "Message 9001")) }
        reopen()
        assertEquals(before.second.size + 1, everything().second.size)
        chats { it.dao().deleteMessage("m9001") }

        Sealed.turnOff(); reopen()
        assertEquals(before, everything()); assertEquals(found, search())
        assertFalse(SealedDb.isSealed(chatsFile)); assertFalse(SealedDb.isSealed(libraryFile))
        assertFalse(File(home, "databases").exists())
        // Android's own SQLite reads it again.
        SQLiteDatabase.openDatabase(chatsFile.path, null, SQLiteDatabase.OPEN_READONLY).use { assertEquals(LocalMindDatabase.VERSION, it.version) }
    }

    /**
     * (3.0.1) Every other check here seals its databases in the same process, and a library once loaded stays loaded, so
     * none of them could see that a start with it all sealed already never asked for SQLCipher: on a tablet, the second
     * start after sealing stopped at once.
     */
    @Test
    fun `a start that finds everything sealed loads SQLCipher itself`() {
        cipherIsHere()
        fill(20); fillLibrary(); Sealed.turnOn(everything = true); reopen()
        val before = everything(); val found = search()
        reopen(); assertNull(SealedDb.loaded)
        assertEquals(before, everything()); assertEquals(true, SealedDb.loaded)
        reopen(); assertNull(SealedDb.loaded)
        assertEquals(found, search()); assertEquals(true, SealedDb.loaded)
    }

    @Test
    fun `without the key, or with another one, a sealed database is refused and left as it is`() {
        cipherIsHere()
        fill(50); Sealed.turnOn(everything = true); reopen(); val before = everything()
        val bytes = chatsFile.readBytes()
        reopen(keyOpens = false)
        assertTrue(Sealed.lost)
        assertNotNull(runCatching { everything() }.exceptionOrNull())
        assertArrayEquals(bytes, chatsFile.readBytes())
        // Another tablet's key: the file is no use, and isn't taken for a damaged one and deleted.
        val mine = File(home, "key").readBytes()
        File(home, "key").writeBytes(Vault().wrap(ByteArray(32) { 7 })); reopen()
        assertNotNull(runCatching { everything() }.exceptionOrNull())
        assertArrayEquals(bytes, chatsFile.readBytes())
        File(home, "key").writeBytes(mine); reopen()
        assertEquals(before, everything())
        // Undone for files only, with the chats still sealed, and then the key goes: known as lost, not as nothing sealed.
        Sealed.turnOff(); Sealed.settled(Sealed.turn); reopen(keyOpens = false)
        assertTrue(Sealed.lost)
    }

    @Test
    fun `cut off or refused half way, the chats are as they were, and it's done the next time`() {
        cipherIsHere()
        fill(200); val before = everything(); Sealed.turnOn(everything = true)
        // The app was killed while the copy was being written.
        File(chatsFile.path + Sealed.MOVING).writeText("half a copy"); File(chatsFile.path + Sealed.MOVING + "-journal").writeText("x")
        // And now the new copy can't be written at all.
        val inTheWay = File(chatsFile.path + Sealed.MOVING).apply { delete(); mkdirs(); File(this, "x").writeText("x") }
        reopen()
        assertEquals(before, everything())
        assertEquals(State.PLAIN, SealedDb.kept.value.getValue(SealedDb.CHATS).state); assertNotNull(SealedDb.kept.value.getValue(SealedDb.CHATS).problem)
        assertEquals(listOf(SealedDb.CHATS), SealedDb.waiting(context))
        inTheWay.deleteRecursively(); reopen()
        assertEquals(before, everything())
        assertEquals(SealedDb.Kept(State.SEALED), SealedDb.kept.value.getValue(SealedDb.CHATS))
    }

    @Test
    fun `new on a device that's sealed, a database begins sealed`() {
        cipherIsHere()
        Sealed.turnOn(everything = true); reopen()
        fill(10)
        assertTrue(SealedDb.isSealed(chatsFile)); assertEquals(10, everything().second.size)
    }

    @Test
    fun `a large history takes seconds, and reads about as fast as before`() {
        cipherIsHere()
        fill(100)
        chats { db -> db.openHelper.writableDatabase.run { beginTransaction(); for (i in 100 until 40_000) execSQL("INSERT INTO messages SELECT 'n$i', conversationId, role, content || hex(randomblob(300)), status, errorCode, parentMessageId, modelIdUsed, personaIdUsed, isCloudResponse, promptTokens, completionTokens, generationSpeedTps, $i, $i FROM messages WHERE id = 'm${i % 100}'"); setTransactionSuccessful(); endTransaction() } }
        fun time(work: () -> Unit): Long { val t = System.nanoTime(); work(); return (System.nanoTime() - t) / 1_000_000 }
        val plain = (1..3).minOf { time { everything() } }
        Sealed.turnOn(everything = true); reopen()
        val move = time { chats { it.dao().getConversationById("c1") } }
        val sealed = (1..3).minOf { time { everything() } }
        println("SEALED DB: ${chatsFile.length() / 1_000_000} MB; sealed in $move ms; all read in $plain ms plain, $sealed ms sealed")
        assertTrue(move < 60_000)
    }

    @Test
    fun `a damaged plain database is kept beside the new one, not deleted`() {
        fill(50)
        java.io.RandomAccessFile(chatsFile, "rw").use { f -> f.seek(100); f.write(ByteArray(minOf(f.length(), 40_000L).toInt() - 100) { 0x5A }) }
        runCatching { everything() }
        val kept = chatsFile.parentFile!!.list()!!.filter { it.startsWith(SealedDb.CHATS) && "damaged" in it }
        assertTrue("$kept", kept.isNotEmpty())
        assertEquals(0, everything().second.size)
    }

    @Test
    fun `settings with your words move into sealed files, and keep every kind of value`() {
        val old = context.getSharedPreferences("search", Context.MODE_PRIVATE)
        old.edit().putString("recent", "gold 黄金\nswaps").putInt("i", -3).putLong("l", 1L shl 40).putFloat("f", 1.25f).putBoolean("b", true).putStringSet("set", setOf("a", "b c")).commit()
        var p = context.yourPrefs("search")
        assertEquals(old.all, p.all)
        p.edit().putString("more", "x").apply()
        assertEquals("while plain, Android's own file keeps it", "x", old.getString("more", null))
        val all = p.all.toMap()
        val file = File(context.filesDir, "settings/search.json")

        Sealed.turnOn(everything = true)
        assertEquals(emptyList<String>(), SealedPrefs.moveAllIn(context))
        assertTrue(old.all.isEmpty()); assertTrue(file.isFile); assertFalse(file.readBytes().toString(Charsets.UTF_8).contains("gold"))
        reopen(); p = context.yourPrefs("search")
        assertEquals(all, p.all)
        val heard = mutableListOf<String?>()
        val ear = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, k -> heard += k }
        p.registerOnSharedPreferenceChangeListener(ear)
        repeat(200) { p.edit().putInt("i", it).apply() }
        p.edit().remove("more").putInt("i", 199).apply()
        assertEquals(201, heard.size)
        SealedPrefs.settle(); reopen()
        assertEquals(199, context.yourPrefs("search").getInt("i", 0)); assertNull(context.yourPrefs("search").getString("more", null))
        assertTrue(context.yourPrefs("search").edit().clear().putString("only", "1").commit())
        reopen(); assertEquals(mapOf("only" to "1"), context.yourPrefs("search").all)

        // No key: nothing is kept over it, and nothing leaks into Android's own file.
        val bytes = file.readBytes()
        reopen(keyOpens = false)
        assertTrue(context.yourPrefs("search").all.isEmpty())
        assertFalse(context.yourPrefs("search").edit().putString("only", "2").commit())
        assertArrayEquals(bytes, file.readBytes()); assertTrue(old.all.isEmpty())
        // Undone: opened in place.
        reopen(); Sealed.turnOff(); Sealed.move(file)
        assertTrue(file.readText().contains("only")); reopen()
        assertEquals("1", context.yourPrefs("search").getString("only", null))
        assertTrue(context.yourPrefs("search").edit().putString("only", "3").commit())
        reopen(); assertEquals("3", context.yourPrefs("search").getString("only", null))
    }
}
