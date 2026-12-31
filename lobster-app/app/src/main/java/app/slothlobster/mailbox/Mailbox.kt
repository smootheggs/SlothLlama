package app.slothlobster.mailbox

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * The Lobster's side of the mailbox it shares with SlothLlama (the format is in
 * android-project/docs/LOBSTER_MAILBOX.md):
 *
 *   orders/          SlothLlama writes; the Lobster reads and removes an order when it takes it
 *   catch/           the Lobster writes what it brings back; SlothLlama removes it once filed
 *   status.lobster   the Lobster's heartbeat
 *   STOP             while it exists, the Lobster pauses (either app can create or remove it)
 *
 * Everything except STOP is sealed with the key from SlothLlama's pairing code. Calls here touch
 * files, so run them off the main thread.
 */
class Mailbox(private val context: Context, private val prefs: SharedPreferences) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val vault = KeyVault(prefs)
    @Volatile private var cachedKey: ByteArray? = null

    // --- pairing ---

    @Synchronized
    fun key(): ByteArray? {
        cachedKey?.let { return it }
        return vault.load()?.also { cachedKey = it }
    }

    val isPaired: Boolean get() = key() != null

    /** Saves the key from SlothLlama's pairing code. False if the code isn't a valid one. */
    @Synchronized
    fun pair(code: String): Boolean {
        val key = MailboxCrypto.fromPairingCode(code) ?: return false
        vault.save(key)
        cachedKey = key
        return true
    }

    @Synchronized
    fun unpair() {
        vault.clear()
        cachedKey = null
    }

    /** The last three characters of the code, to tell pairings apart without showing the key. */
    fun codeHint(): String? = key()?.let { MailboxCrypto.pairingCode(it).takeLast(3) }

    // --- folder ---

    fun setFolder(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        prefs.getString(KEY_FOLDER, null)?.let { old ->
            if (old != uri.toString()) runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), flags) }
        }
        context.contentResolver.takePersistableUriPermission(uri, flags)
        prefs.edit().putString(KEY_FOLDER, uri.toString()).apply()
        folder()?.let { root ->
            dir(root, ORDERS)
            dir(root, CATCH)
        }
    }

    val hasFolderChoice: Boolean get() = prefs.getString(KEY_FOLDER, null) != null

    fun folderName(): String? = folder()?.name

    /** Paired, with a folder that still opens. */
    fun isReady(): Boolean = isPaired && folder() != null

    // --- pause ---

    fun isStopped(): Boolean = folder()?.findFile(STOP) != null

    fun setStop(on: Boolean) {
        val root = folder() ?: return
        val stop = root.findFile(STOP)
        if (on && stop == null) root.createFile("application/octet-stream", STOP)
        if (!on) stop?.delete()
    }

    // --- orders ---

    /**
     * The orders waiting in the folder that open with our key. Each one taken is removed from
     * the folder (that's how SlothLlama shows "With the Lobster"). Files that don't open are
     * left alone: they may still be syncing, or belong to another pairing.
     */
    fun takeOrders(): List<LobsterOrder> {
        val key = key() ?: return emptyList()
        val root = folder() ?: return emptyList()
        val files = dir(root, ORDERS).listFiles()
            .filter { it.isFile && it.name?.endsWith(".order") == true }
            .sortedBy { it.name }
        return files.mapNotNull { file ->
            val order = read(file)?.let { MailboxCrypto.open(key, "order", it) }
                ?.let { runCatching { json.decodeFromString(LobsterOrder.serializer(), String(it)) }.getOrNull() }
                ?: return@mapNotNull null
            file.delete()
            order
        }
    }

    // --- catch ---

    /** Puts a catch in the folder for SlothLlama. Returns its file name, or null without a mailbox. */
    fun deliver(catch: LobsterCatch): String? {
        val key = key() ?: return null
        val root = folder() ?: return null
        val name = "${catch.createdAt}-${catch.id.take(8)}.catch"
        val bytes = MailboxCrypto.seal(key, "catch", json.encodeToString(LobsterCatch.serializer(), catch).toByteArray())
        write(dir(root, CATCH), name, bytes)
        return name
    }

    /** Names of the catch files still waiting for SlothLlama (gone means it filed them). */
    fun waitingCatch(): Set<String> {
        val root = folder() ?: return emptySet()
        return dir(root, CATCH).listFiles().mapNotNull { it.name }.filter { it.endsWith(".catch") }.toSet()
    }

    // --- status ---

    fun writeStatus(status: LobsterStatus) {
        val key = key() ?: return
        val root = folder() ?: return
        val bytes = MailboxCrypto.seal(key, "status", json.encodeToString(LobsterStatus.serializer(), status).toByteArray())
        val tmpName = "$STATUS.${UUID.randomUUID().toString().take(6)}.tmp"
        val tmp = root.createFile("application/octet-stream", tmpName) ?: return
        val ok = runCatching {
            context.contentResolver.openOutputStream(tmp.uri, "w")?.use { it.write(bytes) } != null
        }.getOrDefault(false)
        if (!ok) {
            tmp.delete()
            return
        }
        // A rename onto an existing name would make "status (1).lobster", so the old one goes first.
        root.findFile(STATUS)?.delete()
        if (!tmp.renameTo(STATUS)) tmp.delete()
    }

    // --- the ticker (1.30) ---

    /** The ticker's prices, sealed like the heartbeat and overwritten at each look; none removes them. */
    fun writeQuotes(quotes: app.slothlobster.jobs.QuotesOut?) {
        val root = folder() ?: return
        if (quotes == null) {
            root.findFile(QUOTES)?.delete()
            return
        }
        val key = key() ?: return
        val bytes = MailboxCrypto.seal(key, "quotes", json.encodeToString(app.slothlobster.jobs.QuotesOut.serializer(), quotes).toByteArray())
        val tmpName = "$QUOTES.${UUID.randomUUID().toString().take(6)}.tmp"
        val tmp = root.createFile("application/octet-stream", tmpName) ?: return
        val ok = runCatching {
            context.contentResolver.openOutputStream(tmp.uri, "w")?.use { it.write(bytes) } != null
        }.getOrDefault(false)
        if (!ok) {
            tmp.delete()
            return
        }
        root.findFile(QUOTES)?.delete()
        if (!tmp.renameTo(QUOTES)) tmp.delete()
    }

    // --- models (1.15) ---
    // Model files are big and public, so they're stored as they are (not encrypted) in models/;
    // the catch that says one is ready is sealed and carries its SHA-256, which SlothLlama checks.

    /** The size of [name] so far (its ".part"), or 0. */
    fun modelPartLength(name: String): Long =
        folder()?.let { root -> dir(root, MODELS).findFile("$name.part")?.length() } ?: 0L

    /** Writes to [name]'s ".part", added to the end when [append], else from the start. */
    fun openModelPart(name: String, append: Boolean): java.io.OutputStream {
        val models = dir(folder() ?: error("No mailbox folder"), MODELS)
        val part = models.findFile("$name.part") ?: models.createFile("application/octet-stream", "$name.part")
            ?: error("Can't write to the mailbox folder.")
        return context.contentResolver.openOutputStream(part.uri, if (append) "wa" else "wt") ?: error("Can't write to the mailbox folder.")
    }

    /** Reads [name] (or its ".part" when [part]). */
    fun openModel(name: String, part: Boolean): java.io.InputStream {
        val file = folder()?.let { root -> dir(root, MODELS).findFile(if (part) "$name.part" else name) } ?: error("$name isn't in the mailbox")
        return context.contentResolver.openInputStream(file.uri) ?: error("Can't read $name")
    }

    /** The finished file's size, or null when it isn't there. */
    fun modelLength(name: String): Long? = folder()?.let { root -> dir(root, MODELS).findFile(name)?.takeIf { it.isFile }?.length() }

    /** The checked ".part" becomes [name]. */
    fun finishModel(name: String) {
        val models = dir(folder() ?: error("No mailbox folder"), MODELS)
        models.findFile(name)?.delete()
        val part = models.findFile("$name.part") ?: error("$name.part is gone")
        if (!part.renameTo(name)) error("Couldn't name $name in the mailbox folder")
    }

    fun deleteModel(name: String, part: Boolean) {
        folder()?.let { root -> dir(root, MODELS).findFile(if (part) "$name.part" else name)?.delete() }
    }

    // --- (1.16) SlothLlama's devices in step: sealed snapshots the Lobster carries but can't open ---

    /**
     * (1.18) This device's SlothLlama files waiting to go out (sync/out): each name with its version
     * ("time:size"), so the carrier reads a file (the press's papers can be megabytes) only when it changed.
     */
    fun syncOutListing(): List<Pair<String, String>> {
        val root = folder() ?: return emptyList()
        val out = root.findFile(SYNC)?.findFile(SYNC_OUT)?.takeIf { it.isDirectory } ?: return emptyList()
        return out.listFiles().filter { it.isFile && isSyncName(it.name.orEmpty()) && it.length() <= MAX_SYNC_BYTES }.take(MAX_SYNC_FILES)
            .map { f -> f.name.orEmpty() to "${f.lastModified()}:${f.length()}" }
    }

    /** One of this device's files in sync/out, read whole; null if it's gone or too big. */
    fun readSyncOut(name: String): ByteArray? {
        if (!isSyncName(name)) return null
        val root = folder() ?: return null
        val f = root.findFile(SYNC)?.findFile(SYNC_OUT)?.findFile(name)?.takeIf { it.isFile } ?: return null
        return read(f, MAX_SYNC_BYTES)
    }

    /** Leaves another device's snapshot for SlothLlama (sync/in/[name]). */
    fun putSyncIn(name: String, bytes: ByteArray) {
        require(isSyncName(name) && bytes.size <= MAX_SYNC_BYTES)
        val root = folder() ?: error("The mailbox folder can't be opened.")
        val inbox = dir(dir(root, SYNC), SYNC_IN)
        write(inbox, name, bytes, replace = true)
    }

    // --- files ---

    private fun folder(): DocumentFile? {
        val uri = prefs.getString(KEY_FOLDER, null)?.let(Uri::parse) ?: return null
        return runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull()?.takeIf { it.exists() && it.canWrite() }
    }

    private fun dir(root: DocumentFile, name: String): DocumentFile =
        root.findFile(name)?.takeIf { it.isDirectory } ?: root.createDirectory(name) ?: error("Can't write to the mailbox folder.")

    private fun read(file: DocumentFile, most: Long = MAX_FILE_BYTES): ByteArray? = try {
        // The size the folder's provider gives is a first check only (it can be wrong, or 0 when
        // unknown): the reading itself stops past [most], so a huge file never fills memory.
        if (file.length() > most) null
        else context.contentResolver.openInputStream(file.uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var total = 0L
            var tooBig = false
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > most) { tooBig = true; break }
                out.write(buf, 0, n)
            }
            if (tooBig) null else out.toByteArray()
        }
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't read ${file.name}", e)
        null
    }

    /**
     * Written under a temporary name and renamed when complete, so no one reads half a file.
     * [replace]: takes the place of the file already called [name], which goes only once the new
     * one is written whole (1.46.9; before, it went first, and a full disk left neither).
     */
    private fun write(dir: DocumentFile, name: String, bytes: ByteArray, replace: Boolean = false) {
        // One left by a write that was cut short.
        if (replace) dir.findFile("$name.tmp")?.delete()
        val tmp = dir.createFile("application/octet-stream", "$name.tmp") ?: error("Can't write to the mailbox folder.")
        try {
            context.contentResolver.openOutputStream(tmp.uri, "w")?.use { it.write(bytes) } ?: error("Can't write to the mailbox folder.")
            if (replace) dir.findFile(name)?.delete()
            if (!tmp.renameTo(name)) error("Can't write to the mailbox folder.")
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            throw e
        }
    }

    companion object {
        private const val TAG = "Mailbox"
        private const val KEY_FOLDER = "folder"
        const val ORDERS = "orders"
        const val CATCH = "catch"
        const val STATUS = "status.lobster"
        /** (1.30) The ticker's prices. */
        const val QUOTES = "quotes.lobster"
        const val STOP = "STOP"
        const val MODELS = "models"
        private const val MAX_FILE_BYTES = 1L * 1024 * 1024
        /** (1.16) sync/out: SlothLlama's own snapshots; sync/in: the other devices'. */
        const val SYNC = "sync"
        const val SYNC_IN = "in"
        const val SYNC_OUT = "out"
        const val MAX_SYNC_BYTES = 16L * 1024 * 1024
        private const val MAX_SYNC_FILES = 24
        private val SYNC_NAME = Regex("^[a-f0-9]{16}(\\.press|\\.ink)?\\.sync$")

        /**
         * A snapshot's name: a device id (16 hex characters) and ".sync"; or (1.18) the device's
         * papers, when it prints the Express for the others: ".press.sync"; or (1.34) its
         * handwritten notes' pages: ".ink.sync". Nothing else. All are sealed by SlothLlama.
         */
        fun isSyncName(name: String): Boolean = SYNC_NAME.matches(name)

        /** The device a sync file belongs to: its first 16 characters. */
        fun deviceOf(name: String): String = name.take(16)
    }
}
