package app.localmind.assistant.data.files

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.PrivateKey
import java.security.PublicKey
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.Cipher

/**
 * (2.99) What you lock: notes, chats and Write projects that open only with your fingerprint or the
 * device's PIN. A locked item leaves the app's ordinary lists altogether, so searches, syncing, look-ups and
 * overnight work never meet it; what stays is its entry here (its title and when it changed).
 *
 * - Files under a locked item's [Item.paths] are locked as they're written ([Durable]), with the public key,
 *   whether it's open or not, and read back through [Sealed] only while it's open.
 * - Opening asks the secure hardware for the private key, which stays in memory until a minute after you
 *   leave the app (the screen going off is leaving too) or Lock now.
 * - With [Status.inBackups], a copy of the private key is kept under the ordinary sealing key: it's what
 *   lets a backup carry locked items, and what brings them back if the screen lock is taken off. Without it,
 *   your finger or PIN on this device is the only way.
 */
object Locks {
    enum class Kind(val folder: String, val word: String) { NOTE("note", "note"), CHAT("chat", "chat"), PROJECT("project", "project") }

    /**
     * [paths]: what's locked with it, under files/; a folder takes all that's in it. (3.0.7) [goneAt]: when it was
     * deleted, 0 if it wasn't: it waits in Recently deleted, still locked.
     */
    @Serializable
    data class Item(val kind: Kind, val id: String, val title: String, val at: Long, val pinned: Boolean = false, val paths: List<String> = emptyList(), val goneAt: Long = 0)

    @Serializable
    private data class Index(val items: List<Item> = emptyList(), val hideTitles: Boolean = false, val inBackups: Boolean = true)

    data class Status(
        val open: Boolean = false, val items: List<Item> = emptyList(), val hideTitles: Boolean = false, val inBackups: Boolean = true,
        /** The keys are made: the first lock has been through your finger. */
        val ready: Boolean = false
    ) {
        fun of(kind: Kind) = items.filter { it.kind == kind && it.goneAt == 0L }.sortedByDescending { it.at }
        /** (3.0.7) The deleted ones, the last first. */
        fun gone(kind: Kind) = items.filter { it.kind == kind && it.goneAt > 0 }.sortedByDescending { it.goneAt }
        fun has(kind: Kind, id: String) = items.any { it.kind == kind && it.id == id }
        fun titleOf(item: Item) = if (hideTitles && !open) "Locked ${item.kind.word}" else item.title
    }

    class LockedException : IOException("This is locked.")

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()
    val isOpen: Boolean get() = private != null

    private var files: File? = null
    private var home: File? = null
    private var auth: AuthKey? = null
    private var clock: () -> Long = { 0 }
    @Volatile private var public: PublicKey? = null
    @Volatile private var private: PrivateKey? = null
    @Volatile private var held: Set<String> = emptySet()
    private val closing = CopyOnWriteArrayList<() -> Unit>()

    private val publicFile get() = File(home!!, "public")
    private val privateFile get() = File(home!!, "private")
    /** Here: the wrapped private key has been opened at least once, so the copy can go if you don't want it. */
    private val provenFile get() = File(home!!, "proven")
    private val folder get() = File(files!!, FOLDER)
    private val indexFile get() = File(folder, "index.json")
    /** The private key under the ordinary sealing key ([Status.inBackups]). */
    private val copyFile get() = File(folder, "key")

    /** After [Sealed.install], before anything reads a file. Everything starts closed. */
    fun install(files: File, home: File, auth: AuthKey, clock: () -> Long) {
        this.files = files; this.home = home; this.auth = auth; this.clock = clock
        private = null; leftAt = 0; timer?.cancel()
        public = runCatching { LockBox.publicOf(publicFile.readBytes()) }.getOrNull()
        val index = if (Sealed.lost || !indexFile.exists()) Index() else runCatching { json.decodeFromString(Index.serializer(), Sealed.readText(indexFile)) }.getOrElse {
            runCatching { Log.e(TAG, "The list of locked items couldn't be read; kept aside", it) }
            runCatching { indexFile.copyTo(File(folder, "index.unreadable.json"), overwrite = true) }
            Index()
        }
        show(index)
    }

    @Synchronized
    private fun show(i: Index) {
        held = i.items.filterNot { it.kind to it.id in releasing }.flatMapTo(HashSet()) { it.paths }
        _status.update { Status(isOpen, i.items, i.hideTitles, i.inBackups, public != null) }
    }

    @Synchronized
    private fun change(edit: (Index) -> Index) {
        val s = _status.value
        val next = edit(Index(s.items, s.hideTitles, s.inBackups))
        folder.mkdirs()
        Durable.writeText(indexFile, json.encodeToString(Index.serializer(), next), "the list of locked items")
        show(next)
    }

    // --- Opening and closing -----------------------------------------------------------------

    /** A cipher for your fingerprint to release, and then for [finish]. */
    class Step internal constructor(val cipher: Cipher, internal val settingUp: Boolean)

    /** Not on the main thread. Throws with a plain reason when it can't be done on this device. */
    fun begin(): Step {
        val key = auth!!
        check(public != null || Sealed.status.value.everything) { SEAL_FIRST }
        check(key.possible()) { "Set a screen lock (a PIN and a fingerprint) in Android's settings first." }
        val kept = privateFile.takeIf { it.isFile }?.readBytes()
        if (kept != null) try {
            return Step(key.toUnwrap(kept.copyOf(IV)), settingUp = false)
        } catch (e: AuthKey.Gone) {
            check(copyFile.isFile) { "${e.message} Without the copy for backups, what was locked can't be opened any more." }
        } else check(public == null || copyFile.isFile) { "The key for what's locked isn't on this device any more." }
        return Step(key.toWrap(), settingUp = true)
    }

    /** With [Step.cipher] released. Opens everything that's locked. */
    @Synchronized
    fun finish(step: Step) {
        if (step.settingUp) {
            val pkcs8: ByteArray
            if (public == null) {
                val pair = LockBox.newPair()
                pkcs8 = pair.private.encoded
                home!!.mkdirs(); folder.mkdirs()
                // The copy first: until the wrapped key has been opened once, it's the only proof against a faulty one.
                Durable.write(copyFile, pkcs8, "the lock's key")
                raw(publicFile, pair.public.encoded)
                public = pair.public
            } else pkcs8 = Sealed.readBytes(copyFile)
            provenFile.delete()
            raw(privateFile, step.cipher.iv + step.cipher.doFinal(pkcs8))
            private = LockBox.privateOf(pkcs8)
        } else {
            val kept = privateFile.readBytes()
            private = LockBox.privateOf(step.cipher.doFinal(kept, IV, kept.size - IV))
            if (!provenFile.exists()) raw(provenFile, byteArrayOf(1))
            if (!_status.value.inBackups) copyFile.delete()
        }
        leftAt = 0
        _status.update { it.copy(open = true, ready = true) }
    }

    /** Lock now. What keeps opened words in memory lets them go ([onClose]). */
    fun close() {
        timer?.cancel()
        if (private == null) return
        before.forEach { runCatching(it) }
        private = null
        _status.update { it.copy(open = false) }
        closing.forEach { runCatching(it) }
    }

    private val before = CopyOnWriteArrayList<() -> Unit>()

    /** [work] runs just before it locks (a page's last words handed to its store), until the returned function is called. */
    fun beforeClose(work: () -> Unit): () -> Unit { before += work; return { before -= work } }

    /** With nothing locked any more: the keys go too, so undoing sealing leaves no plain copy of one behind. */
    @Synchronized
    fun forgetKeys() {
        check(_status.value.items.isEmpty()) { "Take the locks off first: they're kept on top of sealing." }
        close()
        listOf(copyFile, privateFile, provenFile, publicFile).forEach { it.delete() }
        public = null
        _status.update { it.copy(ready = false) }
    }

    /** [work] runs each time it locks, on whatever thread locked it: keep it short. */
    fun onClose(work: () -> Unit) { closing += work }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timer: Job? = null
    @Volatile private var leftAt = 0L

    /** You left the app, or the screen went off. */
    fun left() {
        if (private == null) return
        leftAt = clock().coerceAtLeast(1)
        timer?.cancel()
        timer = scope.launch { delay(GRACE_MS); if (leftAt != 0L) close() }
    }

    /** You're back. Android may have frozen the app meanwhile, timer and all, so the clock decides. */
    fun back() {
        val at = leftAt
        leftAt = 0
        timer?.cancel()
        if (at != 0L && clock() - at >= GRACE_MS) close()
    }

    // --- What's locked ------------------------------------------------------------------------

    fun isLocked(kind: Kind, id: String): Boolean = _status.value.has(kind, id)

    /** Whether [f] is one of a locked item's files. */
    fun holds(f: File): Boolean {
        val h = held
        if (h.isEmpty()) return false
        val rel = f.absoluteFile.path.removePrefix((files ?: return false).absolutePath + File.separator)
        return h.any { rel == it || rel.startsWith("$it/") }
    }

    /** The one file a locked note or chat is kept in. */
    fun body(kind: Kind, id: String): File = File(folder, "${kind.folder}/$id.json")
    fun bodyPath(kind: Kind, id: String): String = "$FOLDER/${kind.folder}/$id.json"

    fun seal(plain: ByteArray): ByteArray = LockBox.seal(public ?: error("Nothing has been locked here yet."), plain)
    fun open(sealed: ByteArray): ByteArray = LockBox.open(private ?: throw LockedException(), sealed)

    /** Adds [item], or takes its changed title, date and files. */
    fun put(item: Item) = change { i -> i.copy(items = i.items.filterNot { it.kind == item.kind && it.id == item.id } + item.copy(title = cleanTitle(item.title, item.kind))) }
    fun item(kind: Kind, id: String): Item? = _status.value.items.firstOrNull { it.kind == kind && it.id == id }

    /** Items on their way out: what's saved to their files meanwhile is no longer locked. In memory only, so a stop half way leaves them locked ([tidy]). */
    private val releasing: MutableSet<Pair<Kind, String>> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * Takes an item's lock off for good; needs it open. Its files under [paths] are given back to the ordinary way
     * of keeping files, and only then does it leave the list: a save that lands between the two stays readable.
     */
    fun release(kind: Kind, id: String, paths: List<String>) {
        if (!isOpen) throw LockedException()
        releasing += kind to id
        try {
            change { it }
            paths.forEach { move(it, lock = false) }
            drop(kind, id)
        } finally {
            releasing -= kind to id
            // Read and shown as one step, or an item locked meanwhile would be lost from the list.
            synchronized(this) { show(_status.value.let { Index(it.items, it.hideTitles, it.inBackups) }) }
        }
    }

    fun drop(kind: Kind, id: String) = change { i -> i.copy(items = i.items.filterNot { it.kind == kind && it.id == id }) }

    private fun cleanTitle(t: String, kind: Kind) =
        t.lineSequence().map(String::trim).firstOrNull { it.isNotEmpty() }?.take(80) ?: "Locked ${kind.word}"

    fun setHideTitles(on: Boolean) = change { it.copy(hideTitles = on) }

    /** Turning it on needs it open. Turning it off drops the copy once the wrapped key is known to work. */
    @Synchronized
    fun setInBackups(on: Boolean) {
        if (on) { if (public != null) Durable.write(copyFile, (private ?: throw LockedException()).encoded, "the lock's key") }
        else if (provenFile.exists()) copyFile.delete()
        change { it.copy(inBackups = on) }
    }

    /** Writes [text] as a locked item's body, whatever the list says yet. */
    fun writeBody(kind: Kind, id: String, text: String) {
        val f = body(kind, id)
        f.parentFile!!.mkdirs()
        Sealed.writing(f) { replace(f, seal(text.toByteArray())) }
    }

    fun readBody(kind: Kind, id: String): String = Sealed.readText(body(kind, id))

    /** Every file under [path] locked, or (with it open) given back to the ordinary way of keeping files. Checked before each is replaced; the date is kept. */
    fun move(path: String, lock: Boolean) {
        File(files!!, path).walkTopDown().filter { it.isFile }.toList().forEach { f ->
            if (f.name.endsWith(".tmp") || f.name.endsWith(Sealed.MOVING)) return@forEach
            Sealed.writing(f) {
                if (!f.isFile) return@writing
                val now = f.readBytes()
                if (LockBox.isLocked(now) == lock) return@writing
                val plain = Sealed.open(now)
                val stamp = f.lastModified()
                val out = if (lock) seal(plain) else Sealed.forDisk(plain).also { check(Sealed.open(it).contentEquals(plain)) { "${f.name} didn't open as it was" } }
                replace(f, out)
                f.setLastModified(stamp)
            }
        }
    }

    /** At the start: anything of a locked item that isn't locked (the app was killed half way) is. Needs no finger. */
    fun tidy() {
        if (public == null) return
        _status.value.items.forEach { i -> i.paths.forEach { p -> runCatching { move(p, lock = true) }.onFailure { runCatching { Log.w(TAG, "Couldn't lock $p yet", it) } } } }
    }

    private fun replace(f: File, bytes: ByteArray) {
        if (Sealed.lost) throw Sealed.NoKeyException(null)
        val beside = File(f.parentFile, f.name + Sealed.MOVING)
        try {
            FileOutputStream(beside).use { it.write(bytes); it.fd.sync() }
            check(beside.length() == bytes.size.toLong()) { "${f.name} wasn't written whole" }
            check(beside.renameTo(f)) { "Couldn't put ${f.name} in place" }
        } finally {
            beside.delete()
        }
    }

    private fun raw(target: File, bytes: ByteArray) {
        target.parentFile!!.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        FileOutputStream(tmp).use { it.write(bytes); it.fd.sync() }
        check(tmp.renameTo(target)) { "Couldn't save the lock's key" }
    }

    // --- Backups ------------------------------------------------------------------------------

    /** What a backup carries: the items, their files as they're kept, and the key. Only ever inside a backup's own password. */
    @Serializable
    private data class Carried(val key: String, val items: List<Item>, val files: Map<String, String>)

    /** For a backup with a password; null when there's nothing locked, or you keep them out. Photos aren't in backups, locked or not. */
    fun backupText(): String? {
        val s = _status.value
        if (s.items.isEmpty() || !s.inBackups) return null
        val carried = s.items.flatMap { it.paths }.filterNot { it.startsWith(PHOTOS) }.flatMap { p -> File(files!!, p).walkTopDown().filter { it.isFile } }
            .associate { f ->
                val bytes = f.readBytes()
                f.path.removePrefix(files!!.path + File.separator) to Base64.getEncoder().encodeToString(if (LockBox.isLocked(bytes)) bytes else seal(Sealed.open(bytes)))
            }
        return json.encodeToString(Carried.serializer(), Carried(Base64.getEncoder().encodeToString(Sealed.readBytes(copyFile)), s.items, carried))
    }

    /**
     * Locked items from a backup, locked for this device. Ones already here ([here], or locked) are left alone.
     * With no lock on this device yet, the backup's key becomes it, and your finger is asked for when
     * you first open one. Returns how many came.
     */
    fun restore(text: String, here: (Item) -> Boolean): Int {
        // The key comes with them, and may only be kept under the seal.
        check(Sealed.status.value.everything) { SEAL_FIRST }
        val c = json.decodeFromString(Carried.serializer(), text)
        val pkcs8 = Base64.getDecoder().decode(c.key)
        val theirs = LockBox.privateOf(pkcs8)
        val added = c.items.filter { i -> i.id.matches(ID) && !isLocked(i.kind, i.id) && !here(i) }
        if (added.isEmpty()) return 0
        if (public == null) {
            home!!.mkdirs(); folder.mkdirs()
            val crt = theirs as java.security.interfaces.RSAPrivateCrtKey
            val pub = java.security.KeyFactory.getInstance("RSA").generatePublic(java.security.spec.RSAPublicKeySpec(crt.modulus, crt.publicExponent))
            Durable.write(copyFile, pkcs8, "the lock's key")
            raw(publicFile, pub.encoded)
            public = pub
        }
        var n = 0
        for (i in added) {
            // Only where this kind of item keeps its files, whatever the backup says.
            val paths = i.paths.filter { p -> allowed(i, p) }
            val of = c.files.filterKeys { f -> paths.any { f == it || f.startsWith("$it/") } && ".." !in f.split('/') && !f.startsWith("/") }
            if (i.kind != Kind.PROJECT && bodyPath(i.kind, i.id) !in of) continue
            val opened = of.mapValues { (_, b) -> LockBox.open(theirs, Base64.getDecoder().decode(b)) }
            opened.forEach { (p, plain) ->
                val f = File(files!!, p)
                if (!f.canonicalPath.startsWith(files!!.canonicalPath + File.separator)) return@forEach
                f.parentFile!!.mkdirs()
                Sealed.writing(f) { replace(f, seal(plain)) }
            }
            put(i.copy(paths = paths))
            n++
        }
        return n
    }

    private fun allowed(i: Item, p: String): Boolean = when (i.kind) {
        Kind.NOTE -> p == bodyPath(i.kind, i.id) || INK.matches(p) || HISTORY.matches(p)
        Kind.CHAT -> p == bodyPath(i.kind, i.id)
        Kind.PROJECT -> p == "writing/${i.id}"
    }

    private const val SEAL_FIRST = "Seal everything first: Settings → Sealed on this tablet."
    const val GRACE_MS = 60_000L
    const val FOLDER = "locked"
    const val PHOTOS = "attachments/"
    private const val IV = 12
    private const val TAG = "Locks"
    private val ID = Regex("[A-Za-z0-9_-]{1,64}")
    private val HISTORY = Regex("notes/history/[A-Za-z0-9_-]{1,65}\\.json")
    private val INK = Regex("ink/[A-Za-z0-9_-]{1,64}\\.ink")
}
