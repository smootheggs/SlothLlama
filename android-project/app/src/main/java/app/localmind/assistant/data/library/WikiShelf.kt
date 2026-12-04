package app.localmind.assistant.data.library

import android.net.Uri
import app.localmind.assistant.domain.wiki.WikiArticle
import app.localmind.assistant.domain.wiki.WikiHtml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** (1.99) A hit with the file it's in. */
data class WikiFound(val file: WikiFile, val hit: WikiHit)

/** (1.99) An article ready to read: the file, its path (after redirects) and the article. */
data class WikiRead(val file: WikiFile, val path: String, val article: WikiArticle)

/**
 * (1.99) Wikipedia to read, across every Kiwix file in the library: titles as you type, words
 * inside articles, an article made readable, a link's preview, a random article, and the same
 * title in your other files. Everything is read from the files on the tablet.
 */
@Singleton
class WikiShelf @Inject constructor(
    private val library: LibraryStore,
    private val kiwix: KiwixShelf
) {
    suspend fun files(): List<WikiFile> = library.wikiFiles()

    private suspend fun file(id: Long): WikiFile? = files().firstOrNull { it.id == id }

    /** Titles starting like [text]: each file's best, taking turns, so another language shows too. */
    suspend fun titles(text: String, only: Long? = null, max: Int = 10): List<WikiFound> {
        if (text.isBlank()) return emptyList()
        val per = files().filter { only == null || it.id == only }.map { f -> kiwix.titles(Uri.parse(f.uri), text, max).map { WikiFound(f, it) } }
        return interleave(per).take(max)
    }

    /** Articles holding [text], with their snippets, taking turns across files. */
    suspend fun inside(text: String, only: Long? = null, max: Int = 20): List<WikiFound> {
        if (text.isBlank()) return emptyList()
        val per = files().filter { only == null || it.id == only }.map { f -> kiwix.inside(Uri.parse(f.uri), text, max).map { WikiFound(f, it) } }
        return interleave(per).take(max)
    }

    /** The article at [path] in file [id], made readable; null when it isn't there. */
    suspend fun read(id: Long, path: String): WikiRead? {
        val f = file(id) ?: return null
        val page = kiwix.page(Uri.parse(f.uri), path) ?: return null
        val article = withContext(Dispatchers.Default) { WikiHtml.article(page.html, page.path, page.title) }
        return WikiRead(f, page.path, article)
    }

    /** A link's preview: the article's title and opening. */
    suspend fun preview(id: Long, path: String): Pair<String, String>? {
        val f = file(id) ?: return null
        val page = kiwix.page(Uri.parse(f.uri), path) ?: return null
        val lead = withContext(Dispatchers.Default) { WikiHtml.lead(page.html) }
        return page.title to lead
    }

    /** A random article, from file [id] or the first file. */
    suspend fun random(id: Long? = null): WikiFound? {
        val f = files().let { all -> all.firstOrNull { it.id == id } ?: all.firstOrNull() } ?: return null
        return kiwix.random(Uri.parse(f.uri))?.let { WikiFound(f, it) }
    }

    /**
     * The article for [text] (a place, a name, a selected word): its exact title first, in the
     * file for [lang] when there is one, else the best title starting so in any file.
     */
    suspend fun lookUp(text: String, lang: String? = null): WikiFound? {
        val all = files()
        val ordered = all.sortedBy { if (lang != null && it.lang == lang) 0 else 1 }
        for (f in ordered) kiwix.best(Uri.parse(f.uri), text)?.let { return WikiFound(f, it) }
        return null
    }

    /** The same title in your other files (Caracas in the Spanish Wikipedia too). */
    suspend fun elsewhere(title: String, except: Long): List<WikiFound> =
        files().filter { it.id != except }.mapNotNull { f ->
            kiwix.best(Uri.parse(f.uri), title)?.takeIf { it.title.equals(title, ignoreCase = true) }?.let { WikiFound(f, it) }
        }

    private fun <T> interleave(lists: List<List<T>>): List<T> {
        val out = ArrayList<T>()
        val its = lists.map { it.iterator() }
        while (its.any { it.hasNext() }) its.forEach { if (it.hasNext()) out += it.next() }
        return out
    }
}
