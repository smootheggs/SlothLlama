package app.localmind.assistant.data.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Base64
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * (2.97) Your files, sealed at rest. Every file the app keeps of yours is read through here, and written
 * through here by [Durable].
 *
 * - **Reading** takes sealed and plain files alike, told apart by their first bytes, so sealing (and
 *   undoing it) can go file by file, be cut off anywhere, and carry on at the next start.
 * - **Writing** seals when sealing is on.
 * - **Without the key nothing is written.** Many places start afresh when their file can't be read;
 *   if the key couldn't be opened, that would put an empty file over a good one. So the state is found
 *   once, before anything else runs, and when it's [Mode.LOST] every write fails, for as long as this
 *   process lives, and the app shows only its way back (SealLostActivity).
 *
 * The key is random, kept in [home] wrapped by [KeyWrapper], and in memory while the app runs. Not
 * sealed: models, dictionaries and the like (they aren't yours), crash notes (no content of yours), and
 * what's handed to another app (copies in the cache, cleared after a day).
 */
object Sealed {
    enum class Mode { OFF, ON, LOST }

    /** [settled]: every file is as [mode] says; false while files are still being sealed or opened. */
    data class Status(
        val mode: Mode = Mode.OFF, val settled: Boolean = true, val inHardware: Boolean? = null, val why: String? = null,
        /** (2.98) The chats, the library and your settings too, not only files (2.97 sealed only those). */
        val everything: Boolean = false
    )

    class NoKeyException(why: String?) : IOException("Your files are sealed, and the key couldn't be opened" + (why?.let { ": $it" } ?: "."))

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()
    val lost: Boolean get() = _status.value.mode == Mode.LOST
    /** The databases and settings are to be sealed as well. */
    val everything: Boolean get() = _status.value.let { it.mode == Mode.ON && it.everything }

    @Volatile private var box: SealedBox? = null
    @Volatile private var key: ByteArray? = null
    /** Which turning on or off this is, so a run that belongs to the one before can't call this one done. */
    @Volatile internal var turn = 0
        private set
    private var home: File? = null
    private var wrapper: KeyWrapper? = null

    private val keyFile get() = File(home!!, "key")
    /** Here: new files are sealed. */
    private val onFile get() = File(home!!, "on")
    /** Here: some files may not be as the setting says yet. */
    private val movingFile get() = File(home!!, "moving")
    /** Here: [Status.everything]. */
    private val everythingFile get() = File(home!!, "everything")
    /** Here: a database is sealed, or was about to be. */
    private val databasesFile get() = File(home!!, "databases")

    /** Finds the state and opens the key. Called once, before anything reads or writes a file. */
    fun install(home: File, wrapper: KeyWrapper, pause: (Long) -> Unit = Thread::sleep) {
        this.home = home
        this.wrapper = wrapper
        box = null
        key = null
        val on = onFile.exists()
        val moving = movingFile.exists() || databasesFile.exists()
        val everything = on && everythingFile.exists()
        if (!keyFile.exists()) {
            _status.value = if (on || moving) Status(Mode.LOST, why = "the key's file is missing") else Status()
            return
        }
        var problem: Throwable? = null
        // The Keystore is a service of its own, and can be slow to answer just after a restart.
        for (wait in RETRIES) {
            try {
                if (wait > 0) pause(wait)
                val k = wrapper.unwrap(keyFile.readBytes())
                box = SealedBox(k)
                key = k
                break
            } catch (e: Exception) {
                problem = e
            }
        }
        _status.value = when {
            box != null -> Status(if (on) Mode.ON else Mode.OFF, settled = !movingFile.exists(), inHardware = if (on) wrapper.inHardware() else null, everything = everything)
            on || moving -> Status(Mode.LOST, why = problem?.message ?: problem?.javaClass?.simpleName)
            // Undone long ago: nothing needs the key.
            else -> Status()
        }
    }

    /**
     * Turns sealing on for new writes; what's here already is left to [FileSealer] and, with [everything], to
     * [SealedDb] at the next start. The key is made, kept, and tried first.
     */
    @Synchronized
    fun turnOn(everything: Boolean = false) {
        checkKey()
        val h = home ?: error("Not ready yet.")
        val w = wrapper!!
        if (box == null) {
            h.mkdirs()
            val k = SealedBox.newKey()
            raw(keyFile, w.wrap(k))
            // Read back from the disk and opened by the Keystore again, before anything depends on it.
            check(w.unwrap(keyFile.readBytes()).contentEquals(k)) { "This tablet's secure storage didn't give the key back, so nothing was sealed." }
            box = SealedBox(k)
            key = k
        }
        if (everything) raw(everythingFile, byteArrayOf(1))
        raw(movingFile, byteArrayOf(1))
        raw(onFile, byteArrayOf(1))
        turn++
        _status.value = Status(Mode.ON, settled = false, inHardware = w.inHardware(), everything = everythingFile.exists())
    }

    /** Undoes it: new writes are plain, and [FileSealer] opens the rest. The key stays, in case a sealed file turns up. */
    @Synchronized
    fun turnOff() {
        checkKey()
        raw(movingFile, byteArrayOf(1))
        onFile.delete()
        everythingFile.delete()
        turn++
        _status.value = Status(Mode.OFF, settled = false)
    }

    /** Every file has been gone through, by a run that began at [of]. */
    @Synchronized
    internal fun settled(of: Int) {
        if (of != turn) return
        movingFile.delete()
        _status.value = _status.value.copy(settled = true)
    }

    /**
     * The last way out when the key is gone for good: [folders] and what's left of the key move to [aside],
     * whole and undeleted, and the next start is a plain one, ready for a backup.
     */
    @Synchronized
    fun setAside(folders: List<File>, aside: File) {
        check(lost) { "The key opens: nothing needs setting aside." }
        aside.mkdirs()
        (folders + home!!).filter { it.exists() }.forEach { check(it.renameTo(File(aside, it.name))) { "Couldn't move ${it.name}" } }
    }

    /** A key of its own for [purpose], made from the sealing key; the same one each time. */
    fun keyFor(purpose: String): ByteArray {
        val k = key ?: throw NoKeyException(_status.value.why)
        return javax.crypto.Mac.getInstance("HmacSHA256").run { init(javax.crypto.spec.SecretKeySpec(k, "HmacSHA256")); doFinal("slothllama:$purpose".toByteArray()) }
    }

    /** Noted before a database is sealed, and taken back once none is: without the key, the app must not take it for damaged. */
    @Synchronized
    fun databasesSealed(any: Boolean) {
        if (any) { if (!databasesFile.exists()) raw(databasesFile, byteArrayOf(1)) } else databasesFile.delete()
    }

    private fun checkKey() {
        if (lost) throw NoKeyException(_status.value.why)
    }

    // --- Reading -----------------------------------------------------------------------------

    /** [bytes] as they were before sealing (or as they are, when they weren't sealed). */
    fun open(bytes: ByteArray): ByteArray {
        // (2.99) Locked ones open only while the lock is.
        if (LockBox.isLocked(bytes)) return Locks.open(bytes)
        if (!SealedBox.isSealed(bytes)) return bytes
        return (box ?: throw NoKeyException(_status.value.why)).open(bytes)
    }

    fun readBytes(f: File): ByteArray = open(f.readBytes())

    fun readText(f: File): String = readBytes(f).toString(Charsets.UTF_8)

    /** At most [limit] bytes of what [f] holds, or null when it holds more. */
    fun readAtMost(f: File, limit: Int): ByteArray? =
        f.inputStream().use { it.readAtMost(limit + LockBox.OVERHEAD) }?.let(::open)?.takeIf { it.size <= limit }

    /** A picture, read at [options]' size; null when it won't decode. */
    fun picture(f: File, options: BitmapFactory.Options): Bitmap? {
        val bytes = runCatching { readBytes(f) }.getOrNull() ?: return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    // --- Writing -----------------------------------------------------------------------------

    /** [plain] as it goes to the disk: sealed when sealing is on. Throws when the key is lost. */
    fun forDisk(plain: ByteArray): ByteArray = when (_status.value.mode) {
        Mode.OFF -> plain
        Mode.ON -> (box ?: throw NoKeyException(null)).seal(plain)
        Mode.LOST -> throw NoKeyException(_status.value.why)
    }

    /** Whether writes are sealed now. Throws when the key is lost. */
    fun sealing(): Boolean {
        checkKey()
        return _status.value.mode == Mode.ON
    }

    /** Adds a line to a log kept a line at a time (each sealed on its own), and has it on the disk before returning. */
    fun appendLine(f: File, line: String) = writing(f) {
        val out = if (sealing()) LINE + Base64.getEncoder().encodeToString(forDisk(line.toByteArray())) else line
        FileOutputStream(f, true).use { s ->
            s.write((out + "\n").toByteArray())
            s.fd.sync()
        }
    }

    /** The lines [appendLine] kept; one that can't be opened (cut short by a power cut) is left out, as a broken plain one is. */
    fun readLines(f: File): List<String> = f.readLines().mapNotNull(::openLine)

    private fun openLine(line: String): String? =
        if (!line.startsWith(LINE)) line
        else runCatching { open(Base64.getDecoder().decode(line.removePrefix(LINE))).toString(Charsets.UTF_8) }.getOrNull()

    /** Holds the one lock for [f], so a file being saved and the same file being sealed never cross. */
    fun <T> writing(f: File, work: () -> T): T = locks[Math.floorMod(f.absolutePath.hashCode(), locks.size)].withLock(work)

    // --- Going through what's there -------------------------------------------------------------

    enum class Moved { CHANGED, ALREADY, GONE }

    /**
     * Makes [f] what the setting says: sealed, or plain. The new file is opened again and compared before
     * it takes the old one's place, in one step; the old one's date is kept, since the app sorts and
     * syncs by it.
     */
    fun move(f: File): Moved = writing(f) {
        checkKey()
        if (!f.isFile) return@writing Moved.GONE
        val seal = sealing()
        val stamp = f.lastModified()
        val out: ByteArray
        if (f.name.endsWith(LINES)) {
            val lines = f.readLines()
            if (lines.all { it.startsWith(LINE) == seal }) return@writing Moved.ALREADY
            // A line already lost to a power cut stays as it is; it isn't this step's to throw away.
            out = lines.joinToString("") { l ->
                val plain = openLine(l)
                (if (plain == null) l else if (seal) LINE + Base64.getEncoder().encodeToString(forDisk(plain.toByteArray())) else plain) + "\n"
            }.toByteArray()
        } else {
            val head = f.inputStream().use { s -> ByteArray(SealedBox.MARK.size).let { b -> b.copyOf(s.read(b).coerceAtLeast(0)) } }
            // (2.99) Locked is locked, whichever way sealing goes.
            if (LockBox.isLocked(head) || SealedBox.isSealed(head) == seal) return@writing Moved.ALREADY
            check(f.length() <= MOST) { "${f.name} is too big to seal in one piece" }
            val now = f.readBytes()
            val plain = open(now)
            out = forDisk(plain)
            check(open(out).contentEquals(plain)) { "${f.name} didn't open as it was" }
        }
        val beside = File(f.parentFile, f.name + MOVING)
        try {
            FileOutputStream(beside).use { s -> s.write(out); s.fd.sync() }
            check(beside.length() == out.size.toLong()) { "${f.name} wasn't written whole" }
            // Deleted meanwhile (a deleted note's page): it stays deleted.
            if (!f.isFile) return@writing Moved.GONE
            check(beside.renameTo(f)) { "Couldn't put ${f.name} in place" }
            f.setLastModified(stamp)
        } finally {
            beside.delete()
        }
        Moved.CHANGED
    }

    private fun raw(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        FileOutputStream(tmp).use { it.write(bytes); it.fd.sync() }
        check(tmp.renameTo(target)) { "Couldn't save the key" }
    }

    /** What's left aside while a file is moved; never one of the app's own files. */
    const val MOVING = ".sealing"
    private const val LINES = ".jsonl"
    private const val LINE = "sealed:"
    private const val MOST = 200L * 1024 * 1024
    private val RETRIES = longArrayOf(0, 100, 300, 700)
    private val locks = Array(64) { ReentrantLock() }
}
