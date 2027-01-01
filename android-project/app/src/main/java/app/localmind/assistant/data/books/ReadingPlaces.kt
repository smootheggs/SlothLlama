package app.localmind.assistant.data.books

import app.localmind.assistant.data.files.yourPrefs
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** (2.1) Where you stopped in a PDF: its page (from 0), how many it has, and when you were there. */
data class ReadingPlace(val bookId: String, val page: Int, val pages: Int, val at: Long)

/**
 * (2.1) The page you stopped on in each PDF, so a paper opens where you left it and the Library
 * can offer "Continue reading". Kept in app preferences (in backups like the rest), at most
 * [MAX] papers; the oldest place is forgotten first.
 */
@Singleton
class ReadingPlaces @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.yourPrefs(PREFS)
    private val _all = MutableStateFlow(read())

    /** Every place, newest first. */
    val all: StateFlow<List<ReadingPlace>> = _all.asStateFlow()

    fun of(bookId: String): ReadingPlace? = _all.value.firstOrNull { it.bookId == bookId }

    /** You're on [page] of [pages] in [bookId], now. */
    fun at(bookId: String, page: Int, pages: Int, now: Long = System.currentTimeMillis()) {
        if (bookId.isBlank() || pages <= 0) return
        val place = ReadingPlace(bookId, page.coerceIn(0, pages - 1), pages, now)
        val kept = (listOf(place) + _all.value.filter { it.bookId != bookId }).take(MAX)
        _all.value = kept
        prefs.edit().putString(KEY, kept.joinToString("\n") { "${it.bookId}\t${it.page}\t${it.pages}\t${it.at}" }).apply()
    }

    fun forget(bookId: String) {
        val kept = _all.value.filter { it.bookId != bookId }
        _all.value = kept
        prefs.edit().putString(KEY, kept.joinToString("\n") { "${it.bookId}\t${it.page}\t${it.pages}\t${it.at}" }).apply()
    }

    private fun read(): List<ReadingPlace> =
        prefs.getString(KEY, "").orEmpty().lines().mapNotNull { line ->
            val f = line.split('\t')
            if (f.size != 4) return@mapNotNull null
            val page = f[1].toIntOrNull() ?: return@mapNotNull null
            val pages = f[2].toIntOrNull() ?: return@mapNotNull null
            val at = f[3].toLongOrNull() ?: return@mapNotNull null
            if (f[0].isBlank() || pages <= 0) null else ReadingPlace(f[0], page.coerceIn(0, pages - 1), pages, at)
        }.sortedByDescending { it.at }.take(MAX)

    private companion object {
        const val PREFS = "reading_places"
        const val KEY = "places"
        const val MAX = 200
    }
}
