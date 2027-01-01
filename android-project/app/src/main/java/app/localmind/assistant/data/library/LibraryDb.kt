package app.localmind.assistant.data.library

import android.content.Context
import android.database.Cursor
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import app.localmind.assistant.data.files.SealedDb

/**
 * The library's own database, kept apart from the chats (and their backups):
 *  - documents: one row per book, document or Wikipedia (Kiwix) file;
 *  - chunks: each document's passages, in order, with the heading they fall under;
 *  - chunks_fts: a full-text index of the passages' search words (see [SearchTokens]),
 *    row for row with chunks (docid = chunks.id).
 * (2.98) Opened through [SealedDb], plain or sealed, so everything here speaks to either.
 * Kiwix files are read in place, so they only get a row in documents.
 */
class LibraryDb(context: Context) : SupportSQLiteOpenHelper.Callback(VERSION) {
    private val helper = SealedDb.Factory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(NAME).callback(this).build())
    val writableDatabase: SupportSQLiteDatabase get() = helper.writableDatabase
    val readableDatabase: SupportSQLiteDatabase get() = helper.readableDatabase
    fun close() = helper.close()

    override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE documents (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, kind TEXT NOT NULL, " +
                "uri TEXT, detail TEXT NOT NULL DEFAULT '', chars INTEGER NOT NULL DEFAULT 0, " +
                "chunks INTEGER NOT NULL DEFAULT 0, added_at INTEGER NOT NULL, enabled INTEGER NOT NULL DEFAULT 1)"
        )
        db.execSQL(
            "CREATE TABLE chunks (id INTEGER PRIMARY KEY AUTOINCREMENT, doc_id INTEGER NOT NULL, ord INTEGER NOT NULL, " +
                "heading TEXT NOT NULL, text TEXT NOT NULL)"
        )
        db.execSQL("CREATE INDEX chunks_doc ON chunks(doc_id, ord)")
        db.execSQL("CREATE VIRTUAL TABLE chunks_fts USING fts4(tokens, tokenize=simple)")
        createVectors(db)
    }

    /** (3.0) What's deleted is overwritten, not only marked free. */
    override fun onOpen(db: SupportSQLiteDatabase) {
        db.query("PRAGMA secure_delete = ON").use { it.moveToFirst() }
    }

    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createVectors(db)
    }

    /** Search by meaning: one vector per passage (float32, little-endian), and the model that made it. */
    private fun createVectors(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS vectors (chunk_id INTEGER PRIMARY KEY, model TEXT NOT NULL, vec BLOB NOT NULL)")
    }

    companion object {
        const val NAME = SealedDb.LIBRARY
        private const val VERSION = 2
    }
}

/** As Android's own database has it: arguments are text, and SQLite makes of them what the column is. */
internal fun SupportSQLiteDatabase.rawQuery(sql: String, args: Array<String>?): Cursor =
    if (args == null) query(sql) else query(sql, Array<Any?>(args.size) { args[it] })
