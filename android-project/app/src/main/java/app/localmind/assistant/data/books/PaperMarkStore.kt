package app.localmind.assistant.data.books

import android.content.Context
import android.util.Log
import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.domain.books.PaperMark
import app.localmind.assistant.domain.books.PaperMarks
import app.localmind.assistant.domain.ink.PaperInk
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

/** (3.1) Your highlights on papers, a file for each (files/books/marks), sealed like the rest and in backups. The PDF is never changed. */
@Singleton
class PaperMarkStore @Inject constructor(@ApplicationContext context: Context) {
    private val dir = File(context.filesDir, "books/marks")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }
    private val lock = Mutex()

    @Serializable
    private data class Kept(val book: String, val marks: List<PaperMark> = emptyList())

    /** Named as the paper's handwriting is: a plain name whatever its id holds. */
    private fun file(book: String) = File(dir, PaperInk.idFor(book) + ".json")

    suspend fun of(book: String): List<PaperMark> = withContext(Dispatchers.IO) { lock.withLock { read(file(book))?.marks.orEmpty() } }

    private fun read(f: File): Kept? {
        if (!f.exists()) return null
        val text = Sealed.readText(f)
        return runCatching { json.decodeFromString(Kept.serializer(), text).let { k -> k.copy(marks = k.marks.mapNotNull(PaperMarks::clean)) } }.getOrElse {
            Log.e(TAG, "A paper's highlights couldn't be read; kept aside", it)
            runCatching { f.copyTo(File(dir, f.name + ".unreadable"), overwrite = true) }
            null
        }
    }

    /** [book]'s highlights with [edit] made to them, saved. Throws when they can't be. */
    suspend fun change(book: String, edit: (List<PaperMark>) -> List<PaperMark>): List<PaperMark> = withContext(Dispatchers.IO) {
        lock.withLock {
            val f = file(book)
            val next = PaperMarks.inOrder(edit(read(f)?.marks.orEmpty()).mapNotNull(PaperMarks::clean).take(PaperMarks.MAX))
            write(f, Kept(book, next))
            next
        }
    }

    private fun write(f: File, k: Kept) {
        if (k.marks.isEmpty()) { f.delete(); return }
        dir.mkdirs()
        Durable.writeText(f, json.encodeToString(Kept.serializer(), k), "the paper's highlights")
    }

    suspend fun backupText(): String? = withContext(Dispatchers.IO) {
        lock.withLock {
            val all = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull(::read)
            if (all.isEmpty()) null else json.encodeToString(LIST, all)
        }
    }

    /** A backup's highlights joined with the ones here. */
    suspend fun mergeBackup(text: String) = json.decodeFromString(LIST, text).forEach { k -> change(k.book) { PaperMarks.merge(it, k.marks) } }

    private companion object {
        const val TAG = "PaperMarkStore"
        val LIST = ListSerializer(Kept.serializer())
    }
}
