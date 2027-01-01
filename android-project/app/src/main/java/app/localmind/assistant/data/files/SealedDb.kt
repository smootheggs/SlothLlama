package app.localmind.assistant.data.files

import android.content.Context
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteOpenHelper
import java.io.File
import java.io.RandomAccessFile

/**
 * (2.98) The app's databases (the chats, the library, and since 3.0 Ask my tablet's index), sealed with SQLCipher: every page is
 * AES-256 with its own check, under a key made from the sealing key and the database's name.
 *
 * A database can't change its kind while it's open, so it's done the first time it's opened after the
 * setting changed ([Factory]): copied by SQLCipher into a new file, the two compared row by row, the
 * new one opened again on its own and checked, and only then put in the old one's place, in one step. Cut
 * off anywhere before that, the old file is still there, untouched. If it can't be done, the database
 * opens as it was, and Settings says why.
 */
object SealedDb {
    enum class State { UNKNOWN, PLAIN, SEALED }
    data class Kept(val state: State = State.UNKNOWN, val problem: String? = null)

    const val CHATS = "localmind.db"
    const val LIBRARY = "library.db"
    /** (3.0) Ask my tablet's index: made from the rest, so never the only copy. */
    const val RECALL = "recall.db"
    val ALL = listOf(CHATS, LIBRARY, RECALL)

    private val _kept = MutableStateFlow<Map<String, Kept>>(emptyMap())
    /** What each database was when it was opened. */
    val kept: StateFlow<Map<String, Kept>> = _kept.asStateFlow()

    /** Whether this run of the app has loaded SQLCipher; null until it's been tried. */
    @Volatile internal var loaded: Boolean? = null
    /** SQLCipher's own library; missing, databases stay plain. */
    private fun cipher(): Boolean = loaded ?: runCatching { System.loadLibrary("sqlcipher") }
        .onFailure { runCatching { Log.w(TAG, "SQLCipher isn't here", it) } }.isSuccess.also { loaded = it }

    /** Whether [f] is there and isn't a plain SQLite file (which says so in its first bytes). */
    fun isSealed(f: File): Boolean {
        if (!f.isFile || f.length() < PLAIN.size) return false
        val head = RandomAccessFile(f, "r").use { r -> ByteArray(PLAIN.size).also(r::readFully) }
        return !head.contentEquals(PLAIN)
    }

    private fun key(name: String): String = "x'" + Sealed.keyFor("database:$name").joinToString("") { "%02x".format(it) } + "'"

    /** Makes the database what the setting says, before it's opened. Never throws over a database that's fine as it is. */
    private fun ready(f: File): Kept {
        discard(f)
        val sealed = isSealed(f)
        val want = Sealed.everything
        if (!f.exists()) return Kept(if (want && cipher()) State.SEALED else State.PLAIN)
        // Android's log of changes not in the file yet belongs to the plain one; opening takes it in.
        if (sealed == want) return Kept(if (sealed) State.SEALED else State.PLAIN)
        val problem = try {
            check(cipher()) { "This device can't open SQLCipher." }
            // Known to the start of the app before the file changes, so a lost key is told from no key.
            if (want) Sealed.databasesSealed(true)
            move(f, want)
            null
        } catch (e: Exception) {
            runCatching { Log.e(TAG, "${f.name} stays as it was", e) }
            discard(f)
            e.message ?: e.javaClass.simpleName
        }
        return Kept(if (isSealed(f)) State.SEALED else State.PLAIN, problem)
    }

    private fun move(f: File, seal: Boolean) {
        val new = File(f.parentFile, f.name + Sealed.MOVING)
        val need = f.length() + File(f.path + "-wal").length()
        check(f.parentFile!!.usableSpace > need * 2 + 50L * 1024 * 1024) { "There isn't room for a second copy while it's done (${need / 1_000_000} MB)." }
        val k = key(f.name)
        val was = if (seal) "" else k
        val will = if (seal) k else ""
        open(f, was).use { db ->
            db.rawExecSQL("PRAGMA journal_mode=DELETE")
            db.rawExecSQL("ATTACH DATABASE '${new.path.replace("'", "''")}' AS moved KEY \"$will\"")
            db.one("SELECT sqlcipher_export('moved')")
            db.rawExecSQL("PRAGMA moved.user_version = ${db.one("PRAGMA main.user_version")}")
            same(db, exact = f.length() <= EXACT_BYTES)
            db.rawExecSQL("DETACH DATABASE moved")
        }
        // On its own, as the app will open it.
        open(new, will).use { db ->
            check(db.one("PRAGMA quick_check") == "ok") { "The new copy didn't pass its check." }
            if (seal) check(db.rawQuery("PRAGMA cipher_integrity_check", null as Array<String>?).use { it.count } == 0) { "The new copy didn't pass its seal's check." }
        }
        check(isSealed(new) == seal) { "The new copy isn't what was asked for." }
        check(File(f.path + "-wal").length() == 0L) { "The database is still in use." }
        RandomAccessFile(new, "rw").use { it.fd.sync() }
        SIDE.forEach { File(f.path + it).delete(); File(new.path + it).delete() }
        check(new.renameTo(f)) { "Couldn't put the new copy in place." }
    }

    /** Every table made the same way, and holding the same rows (their number, for a very large one). */
    private fun same(db: SQLiteDatabase, exact: Boolean) {
        fun list(of: String) = db.rawQuery("SELECT type || ' ' || name || ' ' || coalesce(sql, '') FROM $of.sqlite_master WHERE name NOT LIKE 'sqlite_%' ORDER BY 1", null as Array<String>?)
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        check(list("main") == list("moved")) { "The new copy isn't laid out as the old one." }
        val tables = db.rawQuery("SELECT name FROM main.sqlite_master WHERE type = 'table' AND coalesce(sql, '') NOT LIKE 'CREATE VIRTUAL%' AND name NOT LIKE 'sqlite_stat%'", null as Array<String>?)
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        for (t in tables) {
            val q = "\"" + t.replace("\"", "\"\"") + "\""
            check(db.one("SELECT count(*) FROM main.$q") == db.one("SELECT count(*) FROM moved.$q")) { "The new copy is missing rows." }
            if (exact) check(db.one("SELECT count(*) FROM (SELECT * FROM main.$q EXCEPT SELECT * FROM moved.$q)") == "0") { "The new copy's rows differ." }
        }
    }

    private fun open(f: File, key: String): SQLiteDatabase =
        SQLiteDatabase.openDatabase(f.path, key, null, SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY, null, null)

    private fun SQLiteDatabase.one(sql: String): String? = rawQuery(sql, null as Array<String>?).use { if (it.moveToFirst()) it.getString(0) else null }

    /** A copy begun and not finished. */
    private fun discard(f: File) = (listOf("") + SIDE).forEach { File(f.path + Sealed.MOVING + it).delete() }

    /** For Room and the library alike: finds out (or changes) what the file is as it's first opened, off the main thread, and opens it so. */
    class Factory : SupportSQLiteOpenHelper.Factory {
        override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper = Helper(configuration)
    }

    private class Helper(private val c: SupportSQLiteOpenHelper.Configuration) : SupportSQLiteOpenHelper {
        private var wal: Boolean? = null
        private var inner: SupportSQLiteOpenHelper? = null
        override val databaseName: String? get() = c.name

        @Synchronized
        private fun inner(): SupportSQLiteOpenHelper = inner ?: run {
            val name = c.name!!
            val file = c.context.getDatabasePath(name)
            val kept = ready(file)
            if (!Sealed.lost) Sealed.databasesSealed(kept.state == State.SEALED || sealedFiles(c.context).isNotEmpty())
            // (3.0.1) Every time, not only when something is being sealed: on a start with all of it sealed already, nothing else loads it.
            if (kept.state == State.SEALED) check(cipher()) { "This device can't open SQLCipher, and $name is sealed with it. It's left as it is." }
            val made = if (kept.state == State.SEALED) CipherHelper(c, key(name)) else FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(c.context).name(name).callback(Careful(c.callback, file))
                    .noBackupDirectory(c.useNoBackupDirectory).allowDataLossOnRecovery(false).build()
            )
            wal?.let(made::setWriteAheadLoggingEnabled)
            _kept.update { it + (name to kept) }
            made
        }.also { inner = it }

        override fun setWriteAheadLoggingEnabled(enabled: Boolean) = synchronized(this) { wal = enabled; inner?.setWriteAheadLoggingEnabled(enabled) ?: Unit }
        override val writableDatabase: SupportSQLiteDatabase get() = inner().writableDatabase
        override val readableDatabase: SupportSQLiteDatabase get() = inner().readableDatabase
        override fun close() = synchronized(this) { inner?.close() ?: Unit }
    }

    /** Android deletes a database it finds damaged, without a word. This keeps it, beside the new one. */
    private class Careful(private val to: SupportSQLiteOpenHelper.Callback, private val file: File) : SupportSQLiteOpenHelper.Callback(to.version) {
        override fun onConfigure(db: SupportSQLiteDatabase) = to.onConfigure(db)
        override fun onCreate(db: SupportSQLiteDatabase) = to.onCreate(db)
        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = to.onUpgrade(db, oldVersion, newVersion)
        override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = to.onDowngrade(db, oldVersion, newVersion)
        override fun onOpen(db: SupportSQLiteDatabase) = to.onOpen(db)
        override fun onCorruption(db: SupportSQLiteDatabase) {
            runCatching { Log.e(TAG, "${file.name} is damaged; kept beside the new one") }
            runCatching { db.close() }
            val beside = File(file.parentFile, "${file.name}.damaged-${System.currentTimeMillis()}")
            (listOf("") + SIDE).forEach { File(file.path + it).renameTo(File(beside.path + it)) }
        }
    }

    /** SQLCipher's helper, as Room asks for one. With its library a wrong key never deletes the file; it's an error. */
    private class CipherHelper(private val c: SupportSQLiteOpenHelper.Configuration, key: String) : SupportSQLiteOpenHelper {
        private val helper = object : SQLiteOpenHelper(c.context, c.name, key, null, c.callback.version, 0, { db, e -> runCatching { Log.e(TAG, "${db.path} reads as damaged; left as it is", e) } }, null, false) {
            override fun onConfigure(db: SQLiteDatabase) = c.callback.onConfigure(db)
            override fun onCreate(db: SQLiteDatabase) = c.callback.onCreate(db)
            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = c.callback.onUpgrade(db, oldVersion, newVersion)
            override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = c.callback.onDowngrade(db, oldVersion, newVersion)
            override fun onOpen(db: SQLiteDatabase) = c.callback.onOpen(db)
        }
        override val databaseName: String? get() = c.name
        override fun setWriteAheadLoggingEnabled(enabled: Boolean) = helper.setWriteAheadLoggingEnabled(enabled)
        override val writableDatabase: SupportSQLiteDatabase get() = helper.writableDatabase
        override val readableDatabase: SupportSQLiteDatabase get() = helper.readableDatabase
        override fun close() = helper.close()
    }

    /** Databases here that aren't as the setting says yet: they're done as they're next opened, after a restart. */
    fun waiting(context: Context): List<String> = ALL.filter { n ->
        context.getDatabasePath(n).let { it.exists() && isSealed(it) != Sealed.everything }
    }

    /** The databases' files that are sealed, to set aside when the key is gone for good. */
    fun sealedFiles(context: Context): List<File> = ALL.map(context::getDatabasePath).filter(::isSealed)
        .flatMap { f -> (listOf("") + SIDE).map { File(f.path + it) } }

    private const val TAG = "SealedDb"
    private val PLAIN = "SQLite format 3\u0000".toByteArray()
    private val SIDE = listOf("-wal", "-shm", "-journal")
    /** Up to here every row is compared; past it, their number, with SQLite's and SQLCipher's own checks. */
    private const val EXACT_BYTES = 64L * 1024 * 1024
}
