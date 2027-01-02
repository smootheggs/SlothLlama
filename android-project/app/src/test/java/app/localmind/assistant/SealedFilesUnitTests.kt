package app.localmind.assistant

import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.FileSealer
import app.localmind.assistant.data.files.KeyWrapper
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.data.files.SealedBox
import app.localmind.assistant.data.files.SealedPrefs
import app.localmind.assistant.data.files.SharedCopies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.random.Random

/** (2.97) Your files sealed at rest: nothing lost when it's cut off, undone, or the key goes. */
class SealedFilesUnitTests {
    @get:Rule val tmp = TemporaryFolder()

    /** Stands in for the tablet's Keystore: [broken] times it fails to answer, or always. */
    private class Vault(val mask: Byte = 0x5A, var broken: Int = 0, val forgets: Boolean = false) : KeyWrapper {
        override fun wrap(key: ByteArray) = key.map { (it.toInt() xor mask.toInt()).toByte() }.toByteArray()
        override fun unwrap(wrapped: ByteArray): ByteArray {
            if (broken > 0) { broken--; error("Keystore not ready") }
            return if (forgets) ByteArray(32) else wrap(wrapped)
        }
        override fun inHardware() = true
    }

    private lateinit var home: File
    private lateinit var files: File

    @Before fun start() { home = File(tmp.root, "seal"); files = tmp.newFolder("files"); open() }
    @After fun end() { Sealed.install(File(tmp.root, "none"), Vault()) }

    /** As the app opening: whatever was in memory is gone. */
    private fun open(vault: Vault = Vault()) = Sealed.install(home, vault) {}
    private fun file(name: String, text: String, at: Long = 1_700_000_000_000) =
        File(files, name).apply { parentFile!!.mkdirs(); writeText(text); setLastModified(at) }
    private fun sealed(f: File) = SealedBox.isSealed(f.readBytes())
    private fun go() = runBlocking { FileSealer.goThrough(listOf(files)) { _, _ -> } }

    @Test
    fun `what's sealed opens as it was, and any change to it shows`() {
        val box = SealedBox(SealedBox.newKey())
        for (size in listOf(0, 1, 15, 16, 17, 4096, 1_000_003)) {
            val plain = Random(size).nextBytes(size)
            val out = box.seal(plain)
            assertEquals(size + SealedBox.OVERHEAD, out.size)
            assertArrayEquals(plain, box.open(out))
            assertFalse(out.contentEquals(box.seal(plain)))
        }
        val out = box.seal("a private note".toByteArray())
        for (i in out.indices) assertThrows(Exception::class.java) { box.open(out.copyOf().also { it[i] = (it[i] + 1).toByte() }) }
        assertThrows(Exception::class.java) { box.open(out.copyOf(out.size - 1)) }
        assertThrows(Exception::class.java) { SealedBox(SealedBox.newKey()).open(out) }
        // Nothing the app writes starts as a sealed file does.
        for (start in listOf("{", "[", "# Title", "é", "\uFEFF{")) assertFalse(SealedBox.isSealed((start + "        ").toByteArray()))
        assertFalse(SealedBox.isSealed(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0, 0, 0)))
    }

    @Test
    fun `off, files are as before, and on, they're sealed and read the same after a restart`() {
        val a = File(files, "a.json")
        Durable.writeText(a, "before")
        assertEquals("before", a.readText())
        Sealed.turnOn()
        assertEquals("before", Sealed.readText(a))
        Durable.writeText(a, "after 🦥")
        assertTrue(sealed(a))
        assertFalse(String(a.readBytes(), Charsets.ISO_8859_1).contains("after"))
        Durable.writeStream(File(files, "b.csv")) { it.write("1,2\n".toByteArray()) }
        open()
        assertEquals(Sealed.Mode.ON, Sealed.status.value.mode)
        assertEquals("after 🦥", Sealed.readText(a))
        assertEquals("1,2\n", String(Sealed.readAtMost(File(files, "b.csv"), 4)!!))
        assertEquals(null, Sealed.readAtMost(File(files, "b.csv"), 3))
    }

    @Test
    fun `without the key nothing is written, so a store that starts afresh can't put an empty file over yours`() {
        val notes = File(files, "notes.json")
        Sealed.turnOn()
        Durable.writeText(notes, "[three years of notes]")
        val kept = notes.readBytes()
        open(Vault(broken = 99))
        assertTrue(Sealed.lost)
        val read = runCatching { Sealed.readText(notes) }.getOrDefault("[]")
        assertEquals("[]", read)
        assertThrows(Sealed.NoKeyException::class.java) { Durable.writeText(notes, read) }
        assertThrows(Sealed.NoKeyException::class.java) { Durable.writeText(File(files, "new.json"), "x") }
        assertThrows(Sealed.NoKeyException::class.java) { Sealed.appendLine(File(files, "p.jsonl"), "x") }
        assertThrows(Sealed.NoKeyException::class.java) { Sealed.turnOff() }
        assertThrows(Sealed.NoKeyException::class.java) { Sealed.turnOn() }
        assertArrayEquals(kept, notes.readBytes())
        assertEquals(listOf("notes.json"), files.list()!!.toList())
        // The key's file gone altogether is the same.
        File(home, "key").renameTo(File(home, "elsewhere"))
        open()
        assertTrue(Sealed.lost)
        File(home, "elsewhere").renameTo(File(home, "key"))
        // And with the key back, everything's there.
        open()
        assertEquals("[three years of notes]", Sealed.readText(notes))
    }

    @Test
    fun `a Keystore that's slow to answer is asked again`() {
        Sealed.turnOn()
        open(Vault(broken = 3))
        assertEquals(Sealed.Mode.ON, Sealed.status.value.mode)
        open(Vault(broken = 4))
        assertTrue(Sealed.lost)
    }

    @Test
    fun `a Keystore that doesn't give the key back is found out before anything is sealed`() {
        open(Vault(forgets = true))
        assertThrows(IllegalStateException::class.java) { Sealed.turnOn() }
        assertEquals(Sealed.Mode.OFF, Sealed.status.value.mode)
        val f = File(files, "a").also { Durable.writeText(it, "plain") }
        assertEquals("plain", f.readText())
        open()
        assertEquals(Sealed.Mode.OFF, Sealed.status.value.mode)
    }

    @Test
    fun `cut off at any file, sealing goes on at the next start, and nothing changes but the seal`() {
        val texts = (0 until 40).associate { "sub${it % 4}/f$it.json" to "text $it ".repeat(it + 1) }
        for (stopAt in listOf(0, 9, 19, 39)) {
            files.deleteRecursively()
            val all = texts.map { (n, t) -> file(n, t, 1_700_000_000_000 + n.length * 1000) }
            open()
            Sealed.turnOn()
            runCatching { runBlocking { FileSealer.goThrough(listOf(files)) { done, _ -> if (done > stopAt) throw CancellationException() } } }
            // Killed as a file was being written beside the old one.
            File(files, "sub1/f1.json" + Sealed.MOVING).writeText("half")
            open()
            assertFalse(Sealed.status.value.settled)
            all.forEach { assertEquals(texts.getValue(it.relativeTo(files).path), Sealed.readText(it)) }
            assertEquals(emptyList<String>(), go())
            assertTrue(Sealed.status.value.settled)
            all.forEach {
                assertTrue(sealed(it))
                assertEquals(texts.getValue(it.relativeTo(files).path), Sealed.readText(it))
                assertEquals(1_700_000_000_000 + it.relativeTo(files).path.length * 1000, it.lastModified())
            }
            assertEquals(40, files.walk().count { it.isFile })
            Sealed.turnOff()
            assertEquals(emptyList<String>(), go())
            all.forEach { assertEquals(texts.getValue(it.relativeTo(files).path), it.readText()) }
        }
    }

    @Test
    fun `a file saved while it's being sealed keeps what was saved last`() {
        val f = file("busy.json", "0")
        Sealed.turnOn()
        val stop = AtomicBoolean()
        val mover = thread { while (!stop.get()) { Sealed.move(f); File(files, "x").exists() } }
        repeat(300) { n ->
            // As an older version left it, then saved by the app.
            Sealed.writing(f) { f.writeText("old $n") }
            Durable.writeText(f, "saved $n")
            assertEquals("saved $n", Sealed.readText(f))
        }
        stop.set(true); mover.join()
        assertEquals("saved 299", Sealed.readText(f))
        assertEquals(listOf("busy.json"), files.list()!!.toList())
    }

    @Test
    fun `undone while it finishes, a run can't call the other way done`() {
        file("a", "1")
        Sealed.turnOn()
        runBlocking { FileSealer.goThrough(listOf(files)) { done, _ -> if (done == 1) Sealed.turnOff() } }
        assertFalse(Sealed.status.value.settled)
        assertEquals(emptyList<String>(), go())
        assertEquals("1", File(files, "a").readText())
    }

    @Test
    fun `a file that won't open is named, left alone, and tried again`() {
        Sealed.turnOn()
        val bad = File(files, "bad").apply { writeBytes(SealedBox(SealedBox.newKey()).seal("x".toByteArray())) }
        file("good", "g")
        Sealed.turnOff()
        val was = bad.readBytes()
        assertEquals(listOf("bad"), go())
        assertArrayEquals(was, bad.readBytes())
        assertFalse(Sealed.status.value.settled)
    }

    @Test
    fun `a log kept a line at a time holds plain and sealed lines together`() {
        val log = File(files, "rec/pieces.jsonl").apply { parentFile!!.mkdirs() }
        Sealed.appendLine(log, "{\"a\":1}")
        Sealed.turnOn()
        Sealed.appendLine(log, "{\"b\":\"é\"}")
        assertFalse(log.readText().contains("é"))
        assertEquals(listOf("{\"a\":1}", "{\"b\":\"é\"}"), Sealed.readLines(log))
        assertEquals(emptyList<String>(), go())
        assertFalse(log.readText().contains("\"a\""))
        Sealed.appendLine(log, "{\"c\":3}")
        log.appendText("sealed:cut sho")
        assertEquals(3, Sealed.readLines(log).size)
        Sealed.turnOff(); go()
        assertTrue(log.readText().startsWith("{\"a\":1}\n{\"b\":\"é\"}\n{\"c\":3}\n"))
    }

    @Test
    fun `with the key gone for good, the files are set aside whole and the app starts plain`() {
        Sealed.turnOn()
        val f = File(files, "notes/n.json").apply { parentFile!!.mkdirs() }.also { Durable.writeText(it, "x") }
        val bytes = f.readBytes()
        assertThrows(IllegalStateException::class.java) { Sealed.setAside(listOf(f.parentFile!!), File(tmp.root, "aside")) }
        open(Vault(broken = 99))
        Sealed.setAside(listOf(f.parentFile!!, File(files, "none")), File(tmp.root, "aside"))
        assertArrayEquals(bytes, File(tmp.root, "aside/notes/n.json").readBytes())
        assertTrue(File(tmp.root, "aside/seal/key").isFile)
        open()
        assertEquals(Sealed.Status(), Sealed.status.value)
        Durable.writeText(File(files, "again"), "y")
        assertEquals("y", File(files, "again").readText())
    }

    @Test
    fun `copies made for other apps go after a day`() {
        val now = 1_800_000_000_000
        val old = File(tmp.root, "cache/shared/old.pdf").apply { parentFile!!.mkdirs(); writeText("x"); setLastModified(now - 90_000_000) }
        val new = File(tmp.root, "cache/lobster/new.pdf").apply { parentFile!!.mkdirs(); writeText("x"); setLastModified(now - 1000) }
        assertEquals(1, SharedCopies.clearOld(File(tmp.root, "cache"), now))
        assertFalse(old.exists()); assertTrue(new.exists())
    }

    /** A store that read or wrote a file directly would find sealed bytes, or leave plain ones. */
    @Test
    fun `no store goes round the layer, and every folder of yours is on the list`() {
        val main = listOf("src/main/java", "app/src/main/java").map(::File).first { it.isDirectory }.resolve("app/localmind/assistant")
        val direct = Regex("""\.writeText\(|\.writeBytes\(|\.readText\(\)|\.readBytes\(\)|FileOutputStream\(|FileInputStream\(|decodeFile\(|startWrite\(|\.outputStream\(\)|\.inputStream\(\)|RandomAccessFile\(|FileReader\(|FileWriter\(""")
        // Public data, crash notes, copies for other apps, and streams that aren't the app's files.
        val fine = setOf(
            "data/models/ModelLibrary.kt", "data/voice/VoiceTranscriber.kt", "data/dictionary/ChineseDictionary.kt", "data/japanese/JapaneseDictionary.kt", "data/words/WordBooks.kt",
            "data/meaning/MeaningModel.kt", "data/inference/GpuSettings.kt", "data/library/KiwixShelf.kt", "data/diagnostics/Diagnostics.kt",
            "data/retired/RetiredData.kt", "ui/lobster/LobsterViewModel.kt", "ui/books/PaperCopy.kt"
        )
        val found = (File(main, "data").walk() + File(main, "ui").walk()).filter { it.extension == "kt" && "/data/files/" !in it.path }.flatMap { f ->
            val rel = f.relativeTo(main).path
            f.readLines().filter { l ->
                direct.containsMatchIn(l) && rel !in fine && !l.trim().startsWith("*") && !l.trim().startsWith("//") &&
                    listOf("Durable.", "assets.open", "openInputStream", "openOutputStream", "xml.inputStream").none { it in l }
            }.map { "$rel: ${it.trim()}" }
        }.toList()
        assertEquals(emptyList<String>(), found)
        // files/<folder> named in the code: listed as yours, or known to hold nothing of yours.
        val notYours = setOf("voice", "models", "meaning", "set-aside", "diagnostics")
        val folders = main.walk().filter { it.extension == "kt" }.flatMap { Regex("""File\(context\.filesDir, "([^"/]+)"\)""").findAll(it.readText()).map { m -> m.groupValues[1] } }.toSet()
        assertTrue(folders.size > 15)
        assertEquals(emptySet<String>(), folders - FileSealer.YOURS.toSet() - notYours)
        assertNotEquals(0, FileSealer.YOURS.size)
        // (2.98) Settings with words of yours are asked for by yourPrefs, wherever they're named.
        val names = SealedPrefs.YOURS.toSet()
        val asked = main.walk().filter { it.extension == "kt" && "/data/files/" !in it.path }.flatMap { f ->
            val text = f.readText()
            Regex("""getSharedPreferences\(\s*([A-Za-z_".]+)""").findAll(text).map { it.groupValues[1] }.flatMap { a ->
                if (a.startsWith("\"")) listOf(a.trim('"')) else if (a == "file") emptyList()
                // A constant: the one nearest after the call, as each class keeps its own.
                else listOfNotNull(Regex("const val $a\\s*=\\s*\"([^\"]*)\"").findAll(text).map { it.groupValues[1] }.toList().let { v -> if (v.size == 1) v[0] else null })
            }.map { it to f.name }
        }.filter { it.first in names }.toList()
        assertEquals(emptyList<Pair<String, String>>(), asked)
    }
}
