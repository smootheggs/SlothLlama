package app.localmind.assistant.data.backup

import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.yourPrefs
import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import app.localmind.assistant.data.files.gunzipAtMost
import app.localmind.assistant.data.files.readAtMost
import app.localmind.assistant.BuildConfig
import app.localmind.assistant.data.local.ConversationEntity
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.local.LocalMindDatabase
import app.localmind.assistant.data.local.MessageEntity
import app.localmind.assistant.data.local.PersonaEntity
import app.localmind.assistant.data.local.VocabularyItemEntity
import app.localmind.assistant.data.local.UserMemoryEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything a backup holds. Models aren't included: they're large and can be imported again.
 * (2.16) An older backup's projects, forecasts, briefings and world parts are passed over: those
 * places left the app.
 */
@Serializable
data class BackupContents(
    val format: Int = BackupManager.FORMAT,
    val exportedAt: Long,
    val appVersion: String,
    val conversations: List<ConversationEntity>,
    val messages: List<MessageEntity>,
    val personas: List<PersonaEntity>,
    val flashcards: List<VocabularyItemEntity>,
    /** SharedPreferences file → key → type-tagged value ("b:true", "i:9", "f:1.2", "l:…", "s:…"). */
    val settings: Map<String, Map<String, String>> = emptyMap(),
    /** What else was on the device (names only), so a restore can list what to import again. */
    val inventory: BackupInventory = BackupInventory(),
    /** Memory of you (Settings → Memory). */
    val memories: List<UserMemoryEntity> = emptyList(),
    /** SlothDesk's settings, trial log and paper journal (desk/state.json); prices are fetched again. */
    val desk: String? = null,
    /** The Later shelf: saved articles and how far you'd read them. */
    val later: String? = null,
    /** The idea book: trade ideas, notes and reviews (trading/ideas.json). */
    val trading: String? = null,
    /** SlothBooks' shelf: books, papers and your reading (books/shelf.json); the files stay in Documents/SlothBooks. */
    val books: String? = null,
    /** The edition's settings (editions/setup.json); the papers themselves aren't kept. */
    val edition: String? = null,
    /** Music: the songbook's chord sheets (music/songs.json). */
    val songs: String? = null,
    /** Sports: the leagues you follow, your prices and factors (sports/yours.json); results are fetched again. */
    val sports: String? = null,
    /** Flashcard review: settings and each card's meaning→word schedule (study/study.json); the cards are in [flashcards]. */
    val study: String? = null,
    /** (1.80) Notes (notes/notes.json). Older backups carry them in [settings] instead. */
    val notes: String? = null,
    /** (2.21) Handwritten notes' pages (files/ink), each file's bytes in Base64. */
    val ink: String? = null,
    /** (2.74) Writing's projects (files/writing): each binder and its documents' text. */
    val writing: String? = null,
    /** (2.99) What you locked, still locked, with its key: only in a backup with a password (`Locks.backupText`). */
    val locked: String? = null,
    /** (3.0.7) Earlier copies of notes, and the deleted ones still waiting. */
    val notesKept: String? = null,
    /** (3.1) Highlights on papers; the papers' files stay in Documents/SlothBooks. */
    val paperMarks: String? = null
)

/** Names of the models and Library files, which are too large to go into a backup. */
@Serializable
data class BackupInventory(
    val models: List<String> = emptyList(),
    val library: List<String> = emptyList()
)

data class BackupSummary(
    val chats: Int,
    val messages: Int,
    val personas: Int,
    val flashcards: Int,
    val memories: Int = 0,
    /** After a restore: models the backup lists that aren't on this device. */
    val missingModels: List<String> = emptyList(),
    /** After a restore: Library files the backup lists that aren't on this device. */
    val missingLibrary: List<String> = emptyList(),
    /** (2.97) After a backup: parts that couldn't be read, so aren't in it. */
    val leftOut: List<String> = emptyList(),
    /** (2.99) Locked items: in this backup (or brought back from it), and left out of it. */
    val locked: Int = 0,
    val lockedOut: Int = 0,
    /** The backup holds locked items, and this device has to be sealed before they can come. */
    val lockedWait: Boolean = false
) {
    val aboutLocked: String get() = when {
        locked > 0 -> ", $locked locked"
        lockedWait -> ", but not what's locked: seal this device, then restore it again"
        lockedOut > 0 -> ", but not the $lockedOut you locked"
        else -> ""
    }
}

class WrongPasswordException : Exception("Wrong password, or the backup file is damaged.")
class PasswordRequiredException : Exception("This backup is protected with a password.")

/**
 * Backups: one file with all chats, custom personas, flashcards and settings. Cloud backup is off
 * by design, so this is how data survives a reset or moves to a new tablet.
 *
 * File layout: "SLLB" · version (1) · flags (bit 0 = encrypted) · [salt 16 · IV 12] · payload.
 * The payload is gzipped JSON; with a password it's sealed with AES-256-GCM using a key from
 * PBKDF2-HMAC-SHA256 (310,000 rounds), so a wrong password or any tampering is detected.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: LocalMindDatabase,
    private val dao: LocalMindDao,
    private val notes: app.localmind.assistant.data.tools.NotesStore,
    private val desk: app.localmind.assistant.data.desk.DeskStore,
    private val models: app.localmind.assistant.data.models.ModelLibrary,
    private val library: app.localmind.assistant.data.library.LibraryStore,
    private val home: app.localmind.assistant.data.home.HomePrefs,
    private val later: app.localmind.assistant.data.later.ReadingList,
    private val ideas: app.localmind.assistant.data.trading.IdeaBook,
    private val books: app.localmind.assistant.data.books.BookShelf,
    private val editions: app.localmind.assistant.data.edition.EditionStore,
    private val songs: app.localmind.assistant.data.music.SongBook,
    private val study: app.localmind.assistant.data.study.StudyBook,
    private val sports: app.localmind.assistant.data.sports.SportsStore,
    private val highlights: app.localmind.assistant.data.reading.HighlightStore,
    private val ink: app.localmind.assistant.data.ink.InkStore,
    private val writing: app.localmind.assistant.data.write.WritingStore,
    private val paperMarks: app.localmind.assistant.data.books.PaperMarkStore
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /**
     * Writes a backup to [uri] and (2.97) reads it back: unlocked, unpacked and compared, byte for byte, with
     * what was meant to be in it. A part that couldn't be read is named in the summary; it used to be
     * left out without a word. With [whole], that stops the backup instead.
     */
    suspend fun export(uri: Uri, password: String?, whole: Boolean = false): BackupSummary = withContext(Dispatchers.IO) {
        val left = mutableListOf<String>()
        suspend fun part(name: String, read: suspend () -> String?): String? =
            runCatching { read() }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                left += name
            }.getOrNull()
        val contents = BackupContents(
            exportedAt = System.currentTimeMillis(),
            appVersion = BuildConfig.VERSION_NAME,
            conversations = dao.getAllConversations().filterNot { Locks.isLocked(Locks.Kind.CHAT, it.id) },
            messages = dao.getAllMessages().filterNot { Locks.isLocked(Locks.Kind.CHAT, it.conversationId) },
            personas = dao.getCustomPersonas(),
            flashcards = dao.getAllVocabulary(),
            settings = readSettings(),
            inventory = inventory(),
            memories = dao.getAllMemories(),
            desk = desk.backupText(),
            later = part("Later") { later.backupText() },
            trading = part("the idea book") { ideas.backupText() },
            books = part("the bookshelf") { books.backupText() },
            edition = part("the Express's settings") { editions.backupText() },
            songs = part("the songbook") { songs.backupText() },
            study = part("the review schedule") { study.backupText() },
            sports = part("Sports") { sports.backupText() },
            notes = part("notes") { notes.backupText() },
            notesKept = part("notes' earlier copies") { notes.keptText() },
            paperMarks = part("highlights on papers") { paperMarks.backupText() },
            ink = part("handwriting") { ink.backupText() },
            writing = part("Writing") { writing.backupText() },
            locked = if (password.isNullOrEmpty()) null else part("what's locked") { Locks.backupText() }
        )
        check(!whole || left.isEmpty()) { "The backup would be without ${left.joinToString(", ")}, which couldn't be read." }
        val plain = json.encodeToString(BackupContents.serializer(), contents).toByteArray()
        // (2.95.6) Never a backup too big to restore.
        check(plain.size <= MAX_PAYLOAD_BYTES) {
            "This backup would be ${plain.size / MB} MB, more than SlothLlama can restore (${MAX_PAYLOAD_BYTES / MB} MB). Clear old chats or handwriting you don't need, then try again."
        }
        val payload = gzip(plain)
        val bytes = if (password.isNullOrEmpty()) header(encrypted = false) + payload else seal(payload, password)
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't write to that location.")
        out.use { it.write(bytes) }
        val back = context.contentResolver.openInputStream(uri)?.use { it.readAtMost(MAX_FILE_BYTES) }
        check(back != null && runCatching { gunzip(payloadOf(back, password)) }.getOrNull().contentEquals(plain)) {
            "The backup didn't read back as it was written. Check the folder's drive or card, then try again."
        }
        val locks = Locks.status.value.items.size
        contents.summary().copy(leftOut = left, locked = if (contents.locked != null) locks else 0, lockedOut = if (contents.locked == null) locks else 0)
    }

    /** True if the backup at [uri] needs a password. */
    suspend fun isEncrypted(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val head = context.contentResolver.openInputStream(uri)?.use { it.readNBytesCompat(6) } ?: error("Couldn't open the file.")
        checkHeader(head)
        (head[5].toInt() and FLAG_ENCRYPTED) != 0
    }

    /**
     * Adds everything in the backup to this device. Items with the same id are replaced by the
     * backup's copy; nothing else is deleted. Settings take effect after the app restarts.
     */
    suspend fun restore(uri: Uri, password: String?): BackupSummary = withContext(Dispatchers.IO) {
        // (2.95.6) Read and unpacked within limits: a crafted file can't fill the memory.
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readAtMost(MAX_FILE_BYTES) }
            ?: error("That file is over ${MAX_FILE_BYTES / MB} MB, or couldn't be opened: it isn't a SlothLlama backup.")
        val contents = json.decodeFromString(BackupContents.serializer(), String(gunzip(payloadOf(bytes, password))))
        require(contents.format <= FORMAT) { "This backup was made by a newer version of SlothLlama. Update the app first." }

        database.withTransaction {
            // (2.99) One that's locked here isn't brought back beside itself as a plain one.
            val conversations = contents.conversations.filterNot { Locks.isLocked(Locks.Kind.CHAT, it.id) }
            conversations.forEach { dao.upsertConversation(it) }
            val conversationIds = conversations.map { it.id }.toSet()
            contents.messages.filter { it.conversationId in conversationIds }.forEach { dao.insertMessage(it) }
            contents.personas.filter { !it.isBuiltIn }.forEach { dao.upsertPersona(it) }
            contents.flashcards.forEach { dao.upsertVocabularyItem(it) }
            contents.memories.forEach { dao.upsertMemory(it) }
        }
        writeSettings(contents.settings)
        notes.reload()
        contents.notes?.let { runCatching { notes.mergeBackup(it) } }
        contents.paperMarks?.let { runCatching { paperMarks.mergeBackup(it) } }
        contents.notesKept?.let { runCatching { notes.mergeKept(it) } }
        contents.ink?.let { runCatching { ink.mergeBackup(it) } }
        contents.writing?.let { runCatching { writing.mergeBackup(it) } }
        home.reload()
        highlights.reload()
        contents.desk?.let { runCatching { desk.mergeBackup(it) } }
        contents.later?.let { runCatching { later.mergeBackup(it) } }
        contents.trading?.let { runCatching { ideas.mergeBackup(it) } }
        contents.books?.let { runCatching { books.mergeBackup(it) } }
        contents.edition?.let { runCatching { editions.mergeBackup(it) } }
        contents.songs?.let { runCatching { songs.mergeBackup(it) } }
        contents.study?.let { runCatching { study.mergeBackup(it) } }
        contents.sports?.let { runCatching { sports.mergeBackup(it) } }
        // (2.99) Last, so what's here already, plain, is known.
        val mayLock = app.localmind.assistant.data.files.Sealed.status.value.everything
        val lockedBack = contents.locked?.takeIf { mayLock }?.let { text ->
            val chats = dao.getAllConversations().map { it.id }.toSet()
            val own = notes.notes.value.map { it.id }.toSet()
            runCatching {
                Locks.restore(text) { i ->
                    when (i.kind) {
                        Locks.Kind.NOTE -> i.id in own
                        Locks.Kind.CHAT -> i.id in chats
                        Locks.Kind.PROJECT -> writing.get(i.id) != null
                    }
                }
            }.onFailure { android.util.Log.e("BackupManager", "Locked items couldn't be brought back", it) }.getOrDefault(0)
        } ?: 0
        val here = inventory()
        contents.summary().copy(
            locked = lockedBack,
            lockedWait = contents.locked != null && !mayLock,
            missingModels = contents.inventory.models - here.models.toSet(),
            missingLibrary = contents.inventory.library - here.library.toSet()
        )
    }

    /** The packed contents of a backup file, unlocked with [password] when it needs one. */
    private fun payloadOf(bytes: ByteArray, password: String?): ByteArray {
        checkHeader(bytes)
        return when {
            (bytes[5].toInt() and FLAG_ENCRYPTED) == 0 -> bytes.copyOfRange(HEADER_SIZE, bytes.size)
            password.isNullOrEmpty() -> throw PasswordRequiredException()
            else -> unseal(bytes, password)
        }
    }

    private suspend fun inventory(): BackupInventory = runCatching {
        library.refresh()
        BackupInventory(
            models = models.refresh().map { it.file.name }.sorted(),
            library = library.items.value.orEmpty().map { it.name }.sorted()
        )
    }.getOrDefault(BackupInventory())

    // --- Settings --------------------------------------------------------------------------

    private fun prefs(file: String) =
        if (file in app.localmind.assistant.data.files.SealedPrefs.YOURS) context.yourPrefs(file) else context.getSharedPreferences(file, Context.MODE_PRIVATE)

    private fun readSettings(): Map<String, Map<String, String>> = SETTINGS_FILES.associateWith { file ->
        prefs(file).all.mapNotNull { (key, value) ->
            when (value) {
                is Boolean -> key to "b:$value"
                is Int -> key to "i:$value"
                is Long -> key to "l:$value"
                is Float -> key to "f:$value"
                is String -> key to "s:$value"
                else -> null
            }
        }.toMap()
    }

    private fun writeSettings(settings: Map<String, Map<String, String>>) {
        settings.filterKeys { it in SETTINGS_FILES }.forEach { (file, values) ->
            val editor = prefs(file).edit()
            values.forEach { (key, tagged) ->
                val value = tagged.substringAfter(':', "")
                when (tagged.substringBefore(':')) {
                    "b" -> editor.putBoolean(key, value.toBoolean())
                    "i" -> value.toIntOrNull()?.let { editor.putInt(key, it) }
                    "l" -> value.toLongOrNull()?.let { editor.putLong(key, it) }
                    "f" -> value.toFloatOrNull()?.let { editor.putFloat(key, it) }
                    "s" -> editor.putString(key, value)
                }
            }
            editor.apply()
        }
    }

    // --- File format and crypto ------------------------------------------------------------

    private fun header(encrypted: Boolean) =
        MAGIC + byteArrayOf(VERSION, (if (encrypted) FLAG_ENCRYPTED else 0).toByte())

    private fun checkHeader(bytes: ByteArray) {
        require(bytes.size >= HEADER_SIZE && bytes.copyOfRange(0, 4).contentEquals(MAGIC)) {
            "That file isn't a SlothLlama backup."
        }
        require(bytes[4] <= VERSION) { "This backup was made by a newer version of SlothLlama. Update the app first." }
    }

    private fun seal(payload: ByteArray, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_SIZE).also(random::nextBytes)
        val iv = ByteArray(IV_SIZE).also(random::nextBytes)
        val head = header(encrypted = true)
        val cipher = Cipher.getInstance(CIPHER).apply {
            init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(head)   // the header can't be altered without detection
        }
        return head + salt + iv + cipher.doFinal(payload)
    }

    private fun unseal(bytes: ByteArray, password: String): ByteArray {
        val head = bytes.copyOfRange(0, HEADER_SIZE)
        val salt = bytes.copyOfRange(HEADER_SIZE, HEADER_SIZE + SALT_SIZE)
        val iv = bytes.copyOfRange(HEADER_SIZE + SALT_SIZE, HEADER_SIZE + SALT_SIZE + IV_SIZE)
        val sealed = bytes.copyOfRange(HEADER_SIZE + SALT_SIZE + IV_SIZE, bytes.size)
        return try {
            Cipher.getInstance(CIPHER).apply {
                init(Cipher.DECRYPT_MODE, key(password, salt), GCMParameterSpec(TAG_BITS, iv))
                updateAAD(head)
            }.doFinal(sealed)
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ROUNDS, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun gzip(data: ByteArray): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(data) } }.toByteArray()

    private fun gunzip(data: ByteArray): ByteArray =
        gunzipAtMost(data, MAX_PAYLOAD_BYTES) ?: error("This backup unpacks to more than ${MAX_PAYLOAD_BYTES / MB} MB, so it isn't one SlothLlama made.")

    private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
        val buf = ByteArray(n)
        var read = 0
        while (read < n) {
            val r = read(buf, read, n - read)
            if (r < 0) break
            read += r
        }
        return buf.copyOf(read)
    }

    private fun BackupContents.summary() =
        BackupSummary(conversations.size, messages.size, personas.size, flashcards.size, memories = memories.size)

    companion object {
        const val FORMAT = 1
        private const val MB = 1024 * 1024
        /**
         * (2.95.6) A backup file, and what it unpacks to, are read up to here and no further. Past
         * this the unpacked text wouldn't fit the app's memory as a string anyway, so nothing that
         * restored before is refused now; a crafted file just can't take the memory with it.
         */
        const val MAX_FILE_BYTES = 256 * MB
        const val MAX_PAYLOAD_BYTES = 256 * MB
        private val MAGIC = "SLLB".toByteArray()
        private const val VERSION: Byte = 1
        private const val FLAG_ENCRYPTED = 1
        private const val HEADER_SIZE = 6
        private const val SALT_SIZE = 16
        private const val IV_SIZE = 12
        private const val TAG_BITS = 128
        private const val PBKDF2_ROUNDS = 310_000
        private const val CIPHER = "AES/GCM/NoPadding"
        /** Settings worth carrying over (appearance, Chinese, assistant, persona models; (2.20) the bubble's tabs; (2.21) the notepad's pen; (2.24) saved prompts, reply lengths). */
        private val SETTINGS_FILES = listOf("appearance", "chinese_style", "assistant", "persona_models", "tutor_levels", "notes", "memory", "home", "core_words", "highlights", "bubble_tabs", "notepad", "prompts", "reply_length", "writing")
    }
}
