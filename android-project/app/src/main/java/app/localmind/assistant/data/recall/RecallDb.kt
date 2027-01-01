package app.localmind.assistant.data.recall

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import app.localmind.assistant.data.files.SealedDb

/**
 * (3.0) The index Ask my tablet looks in, for what isn't a Library document (those have their own):
 *  - sources: one row per note, draft, chat, saved page, book card or highlight, with a stamp that
 *    changes when it does;
 *  - pieces: its passages, and pieces_fts their search words (docid = pieces.id);
 *  - vectors: a passage's meaning, and the model that made it.
 * All of it is made from your things and can be made again, so it's never backed up. Sealed with the other
 * databases ([SealedDb]), and what's taken out is overwritten (secure_delete).
 */
class RecallDb(context: Context) : SupportSQLiteOpenHelper.Callback(VERSION) {
    private val helper = SealedDb.Factory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(SealedDb.RECALL).callback(this).build())
    val writable: SupportSQLiteDatabase get() = helper.writableDatabase
    val readable: SupportSQLiteDatabase get() = helper.readableDatabase

    override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE sources (id INTEGER PRIMARY KEY AUTOINCREMENT, place TEXT NOT NULL, ref TEXT NOT NULL, stamp TEXT NOT NULL, " +
                "title TEXT NOT NULL, at INTEGER NOT NULL, UNIQUE (place, ref))"
        )
        db.execSQL(
            "CREATE TABLE pieces (id INTEGER PRIMARY KEY AUTOINCREMENT, source_id INTEGER NOT NULL, place_in TEXT NOT NULL, text TEXT NOT NULL, " +
                "outside INTEGER NOT NULL, reply INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX pieces_source ON pieces(source_id)")
        db.execSQL("CREATE VIRTUAL TABLE pieces_fts USING fts4(tokens, tokenize=simple)")
        db.execSQL("CREATE TABLE vectors (piece_id INTEGER PRIMARY KEY, model TEXT NOT NULL, vec BLOB NOT NULL)")
    }

    override fun onOpen(db: SupportSQLiteDatabase) {
        db.query("PRAGMA secure_delete = ON").use { it.moveToFirst() }
    }

    /** Nothing here is the only copy: another version's index is made again. */
    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = remake(db)
    override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = remake(db)

    private fun remake(db: SupportSQLiteDatabase) {
        listOf("sources", "pieces", "pieces_fts", "vectors").forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
        onCreate(db)
    }

    private companion object { const val VERSION = 1 }
}
