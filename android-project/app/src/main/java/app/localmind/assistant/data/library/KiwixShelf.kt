package app.localmind.assistant.data.library

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.util.Log
import app.localmind.assistant.domain.attachments.LibraryPassage
import app.localmind.assistant.domain.wiki.WikiAnswer
import app.localmind.assistant.domain.wiki.WikiHtml
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.kiwix.libkiwix.JNIKiwix
import org.kiwix.libzim.Archive
import org.kiwix.libzim.Query
import org.kiwix.libzim.Searcher
import org.kiwix.libzim.SuggestionSearcher
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Wikipedia (and any other Kiwix .zim file) read in place, offline, with libkiwix. The file stays
 * where it is (picked with the system file picker, which lets the app keep reading it); nothing
 * is copied. libzim is used from one thread only.
 */
@Singleton
class KiwixShelf @Inject constructor(@ApplicationContext private val context: Context) {

    class Info(val title: String, val detail: String, val articles: Int)

    /** An open file: by the handle Android gave for a picked file ([pfd]), or (1.98) by its path (null). */
    private class Opened(val pfd: ParcelFileDescriptor?, val archive: Archive) {
        var searcher: Searcher? = null
        var suggester: SuggestionSearcher? = null
    }

    private val thread = Executors.newSingleThreadExecutor { r -> Thread(r, "kiwix").apply { isDaemon = true } }
        .asCoroutineDispatcher()
    private var natives: Boolean? = null
    private val opened = HashMap<String, Opened>()

    /** Opens [uri] to check it is a ZIM file and read its title and size. */
    suspend fun describe(uri: Uri, fileName: String): Info = withContext(thread) {
        val zim = openZim(uri)
        val a = zim.archive
        val title = meta(a, "Title")?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast('.')
        val language = runCatching { a.mainLanguage }.getOrNull()?.takeIf { it.isNotBlank() }
        val articles = runCatching { a.articleCount }.getOrDefault(0)
        val search = if (runCatching { a.hasFulltextIndex() }.getOrDefault(false)) "full-text search" else "title search"
        val detail = listOfNotNull("%,d articles".format(articles), language, search).joinToString(" · ")
        Info(title, detail, articles)
    }

    /** (2.0) What a search found: its passages, best first, and whether the first is an article the question named. */
    class Found(val passages: List<LibraryPassage>, val sure: Boolean) {
        companion object {
            val NONE = Found(emptyList(), false)
        }
    }

    /** (2.0) An article that may answer: how it was found, and (once read) its page and score. */
    private class Candidate(val path: String, val title: String, val named: Boolean, val exact: Boolean, val words: Int, val asked: Boolean = false) {
        var textRank = -1
        var html = ""
        var score = 0
    }

    /**
     * (2.0) Up to [maxArticles] articles for [query], each as the facts and paragraphs that answer
     * it in about [tokensPerArticle] tokens (see [WikiAnswer]). The names in the question are tried
     * as exact titles first ([title], when the model named the article, before all), Kiwix's
     * full-text search adds articles the words point to, and each candidate is ranked by how much
     * of the question its infobox, headings and opening cover. Title suggestions are the last
     * resort, for files without a full-text index.
     */
    suspend fun search(
        uri: Uri,
        shelfName: String,
        query: String,
        maxArticles: Int = 2,
        tokensPerArticle: Int = 420,
        title: String? = null
    ): Found = withContext(thread) {
        val zim = try {
            openZim(uri)
        } catch (e: Throwable) {
            Log.w(TAG, "Can't open $shelfName", e)
            return@withContext Found.NONE
        }
        val q = query.trim().take(MAX_QUERY)
        val cands = LinkedHashMap<String, Candidate>()
        var lookups = 0

        fun link(text: String, named: Boolean, words: Int, asked: Boolean = false): Boolean {
            if (lookups >= MAX_LOOKUPS || text.isBlank()) return false
            lookups++
            val entry = runCatching { zim.archive.getEntryByTitle(text) }.getOrNull() ?: return false
            val item = runCatching { entry.getItem(true) }.getOrNull() ?: return false
            if (!item.mimetype.startsWith("text/html")) return false
            cands.getOrPut(item.path) { Candidate(item.path, item.title.ifBlank { entry.title }, named, true, words, asked) }
            return true
        }

        // 1. The article the model asked for, as it wrote it.
        title?.trim()?.take(MAX_QUERY)?.takeIf { it.isNotEmpty() }?.let { t ->
            for (v in WikiAnswer.titlesFor(t)) if (link(v, named = true, words = 1, asked = true)) break
        }
        // 2. The question's names and words, tried as titles (longest names first, no overlaps).
        val used = HashSet<Int>()
        val cjkFound = ArrayList<String>()
        for (span in WikiAnswer.spans(q)) {
            if (cands.values.count { it.exact } >= MAX_LINKED || lookups >= MAX_LOOKUPS) break
            if (span.cjk) {
                val piece = span.words[0]
                if (cjkFound.any { it.contains(piece) || piece.contains(it) }) continue
                if (span.titles.any { link(it, named = false, words = piece.length / 2) }) cjkFound += piece
            } else {
                if ((span.from..span.to).any { it in used }) continue
                if (span.titles.any { link(it, span.named, span.size) }) used += span.from..span.to
            }
        }
        // 3. Kiwix's full-text search on the question's words.
        val words = WikiAnswer.aspects(q).take(5)
        if (words.isNotEmpty()) {
            val ranked = LinkedHashMap<String, String>()
            fullText(zim, words.joinToString(" "), ranked, MAX_TEXT_HITS)
            ranked.entries.forEachIndexed { i, (path, t) ->
                cands.getOrPut(path) { Candidate(path, t, named = false, exact = false, words = 0) }.textRank = i
            }
        }
        // 4. No full-text index and no title: titles that start like the question's words.
        if (cands.isEmpty()) {
            val starts = LinkedHashMap<String, String>()
            for (k in SearchTokens.keywords(q).take(2)) suggestions(zim, k, starts, maxArticles)
            starts.forEach { (path, t) -> cands.putIfAbsent(path, Candidate(path, t, named = false, exact = false, words = 0)) }
        }
        if (cands.isEmpty()) return@withContext Found.NONE

        // Rank: a glance at each (named first, then the full-text order).
        val looked = cands.values.sortedWith(compareByDescending<Candidate> { it.asked }.thenByDescending { it.exact }.thenBy { if (it.textRank < 0) 99 else it.textRank })
            .take(MAX_GLANCE)
            .mapNotNull { c ->
                c.html = runCatching { html(zim.archive, c.path) }.getOrNull() ?: return@mapNotNull null
                val g = runCatching { WikiAnswer.glance(c.html) }.getOrNull() ?: return@mapNotNull null
                if (g.disambiguation && !c.asked) return@mapNotNull null
                c.score = WikiAnswer.score(g, WikiAnswer.aspects(q, c.title), c.named, c.exact, c.words, c.textRank) + if (c.asked) 10 else 0
                c
            }
            .sortedByDescending { it.score }
        val top = looked.firstOrNull() ?: return@withContext Found.NONE
        val keep = listOf(top) + looked.drop(1).filter { it.score >= maxOf(4, top.score * 3 / 5) }
        val passages = keep.take(maxArticles).mapIndexedNotNull { i, c ->
            runCatching {
                val article = WikiHtml.article(c.html, c.path, c.title, maxFacts = 80)
                val text = WikiAnswer.passage(article, WikiAnswer.aspects(q, article.title), if (i == 0) tokensPerArticle else tokensPerArticle * 2 / 3)
                if (text.isBlank()) null else LibraryPassage(title = article.title.ifBlank { c.title }, where = shelfName, text = text)
            }.onFailure { Log.w(TAG, "Couldn't read ${c.path}", it) }.getOrNull()
        }
        looked.forEach { it.html = "" }
        Found(passages, sure = top.exact && passages.isNotEmpty())
    }

    /** An article's HTML (a redirect followed), or null when it isn't a page or is too big. */
    private fun html(a: Archive, path: String): String? {
        val item = a.getEntryByPath(path).getItem(true)
        if (!item.mimetype.startsWith("text/html") || item.size > MAX_PAGE_BYTES) return null
        val blob = item.data
        return try { String(blob.data, Charsets.UTF_8) } finally { runCatching { blob.dispose() } }
    }

    // --- reading (1.99) ---

    /** Titles that start like [text] (Kiwix's title index), best first. */
    suspend fun titles(uri: Uri, text: String, max: Int): List<WikiHit> = withContext(thread) {
        val zim = runCatching { openZim(uri) }.getOrNull() ?: return@withContext emptyList()
        val into = LinkedHashMap<String, String>()
        suggestions(zim, text.trim().take(MAX_QUERY), into, max)
        into.map { (path, title) -> WikiHit(title, path) }
    }

    /** Articles whose text holds [text] (Kiwix's full-text index), with the snippet Kiwix marks. */
    suspend fun inside(uri: Uri, text: String, max: Int): List<WikiHit> = withContext(thread) {
        val zim = runCatching { openZim(uri) }.getOrNull() ?: return@withContext emptyList()
        if (!runCatching { zim.archive.hasFulltextIndex() }.getOrDefault(false)) return@withContext emptyList()
        val out = ArrayList<WikiHit>()
        runCatching {
            val searcher = zim.searcher ?: Searcher(zim.archive).also { zim.searcher = it }
            val query = Query(text.trim().take(MAX_QUERY))
            val search = searcher.search(query)
            val results = search.getResults(0, max)
            while (results.hasNext() && out.size < max) {
                val entry = results.next()
                val snippet = runCatching { results.snippet }.getOrNull().orEmpty().take(600)
                out += WikiHit(entry.title, entry.path, snippet)
            }
            runCatching { results.dispose() }
            runCatching { search.dispose() }
            runCatching { query.dispose() }
        }.onFailure { Log.w(TAG, "Full-text search failed", it) }
        out.distinctBy { it.path }
    }

    /**
     * The article at [path] (a redirect followed): its title, its own path and its HTML. Null
     * when the file has no such article, or it isn't a page.
     */
    suspend fun page(uri: Uri, path: String): WikiPage? = withContext(thread) {
        val zim = openZim(uri)
        val entry = runCatching { zim.archive.getEntryByPath(path) }.getOrNull() ?: return@withContext null
        val item = entry.getItem(true)
        if (!item.mimetype.startsWith("text/html") || item.size > MAX_PAGE_BYTES) return@withContext null
        val blob = item.data
        val html = try { String(blob.data, Charsets.UTF_8) } finally { runCatching { blob.dispose() } }
        WikiPage(item.title.ifBlank { entry.title }, item.path, html)
    }

    /** A random article (Kiwix picks among articles; a few tries for one that is a page). */
    suspend fun random(uri: Uri): WikiHit? = withContext(thread) {
        val zim = runCatching { openZim(uri) }.getOrNull() ?: return@withContext null
        repeat(6) {
            val hit = runCatching {
                val item = zim.archive.randomEntry.getItem(true)
                if (item.mimetype.startsWith("text/html")) WikiHit(item.title, item.path) else null
            }.getOrNull()
            if (hit != null) return@withContext hit
        }
        null
    }

    /** The article titled [text] (as written, or with a capital first), else the best title that starts so. */
    suspend fun best(uri: Uri, text: String): WikiHit? = withContext(thread) {
        val zim = runCatching { openZim(uri) }.getOrNull() ?: return@withContext null
        val t = text.trim().take(MAX_QUERY)
        if (t.isEmpty()) return@withContext null
        for (title in listOf(t, t.replaceFirstChar { it.titlecase() })) {
            runCatching { zim.archive.getEntryByTitle(title) }.getOrNull()?.let { e ->
                return@withContext runCatching { e.getItem(true) }.getOrNull()?.let { WikiHit(it.title, it.path) } ?: WikiHit(e.title, e.path)
            }
        }
        val into = LinkedHashMap<String, String>()
        suggestions(zim, t, into, 1)
        into.entries.firstOrNull()?.let { WikiHit(it.value, it.key) }
    }

    /** Forgets an open file (it was removed from the library). */
    suspend fun close(uri: Uri) = withContext(thread) {
        opened.remove(uri.toString())?.let { z ->
            runCatching { z.searcher?.dispose() }
            runCatching { z.suggester?.dispose() }
            runCatching { z.archive.dispose() }
            runCatching { z.pfd?.close() }
        }
        Unit
    }

    private fun openZim(uri: Uri): Opened {
        opened[uri.toString()]?.let { return it }
        if (natives == null) {
            natives = try {
                JNIKiwix(context)
                true
            } catch (e: Throwable) {
                Log.e(TAG, "libkiwix didn't load", e)
                false
            }
        }
        check(natives == true) { "Wikipedia files can't be read on this device (the Kiwix library didn't load)." }
        // (1.98) A file in SlothLlama's own folder is opened by its path.
        if (uri.scheme == "file") return openPath(uri.path ?: error("Can't open that file."), uri.toString())
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: error("Can't open that file.")
        // (1.97.1) Say why a file can't be read, before and after Kiwix tries, rather than one
        // message for every cause.
        fun fail(why: String): Nothing {
            runCatching { pfd.close() }
            error(why)
        }
        val fd = pfd.fileDescriptor
        val st = runCatching { Os.fstat(fd) }.getOrNull()
        if (st != null && !OsConstants.S_ISREG(st.st_mode)) {
            Log.w(TAG, "Not a plain file from ${uri.authority}: mode ${Integer.toOctalString(st.st_mode)}")
            fail("Android hands this file over as a stream (from ${uri.authority}), which Kiwix can't read. In the picker, open it from Downloads or the tablet's own storage instead.")
        }
        val head = ByteArray(ZimHeader.SIZE)
        val got = runCatching { Os.pread(fd, head, 0, head.size, 0L) }
        got.exceptionOrNull()?.let { e ->
            Log.w(TAG, "Can't read the start of ${uri.authority}", e)
            fail("Android wouldn't let SlothLlama read the file (${e.message?.take(120) ?: e.javaClass.simpleName}).")
        }
        ZimHeader.problem(head.copyOf(got.getOrDefault(0).coerceIn(0, head.size)), st?.st_size ?: -1L)?.let { fail(it) }
        // (1.98) Picked, but really in SlothLlama's folder: opened by its path, which Kiwix needs.
        realPath(pfd)?.takeIf { WikiFolder.holds(context, it) }?.let { path ->
            runCatching { pfd.close() }
            return openPath(path, uri.toString())
        }
        val archive = try {
            Archive(fd)
        } catch (e: Throwable) {
            Log.w(TAG, "Kiwix didn't open ${uri.authority} (${st?.st_size} bytes)", e)
            val why = (e.message ?: e.javaClass.simpleName).replace(Regex("\\s+"), " ").take(200)
            // Kiwix reopens the file by a path, which Android refuses outside the app's own folder.
            if (why.contains("Permission denied", ignoreCase = true)) fail(WikiFolder.moveHint(context))
            fail("Kiwix couldn't open it: $why")
        }
        return Opened(pfd, archive).also { opened[uri.toString()] = it }
    }

    /** (1.98) Opens a Kiwix file by its path, after checking its header and length. */
    private fun openPath(path: String, key: String): Opened {
        val f = File(path)
        check(f.isFile && f.canRead()) { "${f.name} isn't in SlothLlama's Wikipedia folder any more." }
        val head = ByteArray(ZimHeader.SIZE)
        val got = runCatching { RandomAccessFile(f, "r").use { it.read(head) } }.getOrDefault(-1)
        ZimHeader.problem(head.copyOf(got.coerceIn(0, head.size)), f.length())?.let { error(it) }
        val archive = try {
            Archive(f.path)
        } catch (e: Throwable) {
            Log.w(TAG, "Kiwix didn't open ${f.name} (${f.length()} bytes)", e)
            val why = (e.message ?: e.javaClass.simpleName).replace(Regex("\\s+"), " ").take(200)
            error("Kiwix couldn't open it: $why")
        }
        return Opened(null, archive).also { opened[key] = it }
    }

    /** (1.98) Where a picked file really is, when Android says; null otherwise. */
    suspend fun realPath(uri: Uri): String? = withContext(thread) {
        runCatching { context.contentResolver.openFileDescriptor(uri, "r")?.use { realPath(it) } }.getOrNull()
    }

    private fun realPath(pfd: ParcelFileDescriptor): String? =
        runCatching { Os.readlink("/proc/self/fd/${pfd.fd}") }.getOrNull()?.takeIf { it.startsWith("/") }

    private fun meta(a: Archive, name: String): String? = runCatching { a.getMetadata(name) }.getOrNull()

    private fun suggestions(zim: Opened, text: String, into: MutableMap<String, String>, max: Int) {
        if (!runCatching { zim.archive.hasTitleIndex() }.getOrDefault(false)) {
            // Older files: an exact title is still found.
            runCatching { zim.archive.getEntryByTitle(text) }.getOrNull()?.let { into.putIfAbsent(it.path, it.title) }
            return
        }
        runCatching {
            val searcher = zim.suggester ?: SuggestionSearcher(zim.archive).also { zim.suggester = it }
            val search = searcher.suggest(text)
            val results = search.getResults(0, max + 2)
            while (results.hasNext() && into.size < max) {
                val item = results.next()
                into.putIfAbsent(item.path, item.title)
            }
            runCatching { results.dispose() }
            runCatching { search.dispose() }
        }.onFailure { Log.w(TAG, "Title search failed", it) }
    }

    private fun fullText(zim: Opened, text: String, into: MutableMap<String, String>, max: Int) {
        if (!runCatching { zim.archive.hasFulltextIndex() }.getOrDefault(false)) return
        runCatching {
            val searcher = zim.searcher ?: Searcher(zim.archive).also { zim.searcher = it }
            val query = Query(text)
            val search = searcher.search(query)
            val results = search.getResults(0, max + 2)
            while (results.hasNext() && into.size < max) {
                val entry = results.next()
                into.putIfAbsent(entry.path, entry.title)
            }
            runCatching { results.dispose() }
            runCatching { search.dispose() }
            runCatching { query.dispose() }
        }.onFailure { Log.w(TAG, "Full-text search failed", it) }
    }

    private companion object {
        const val TAG = "KiwixShelf"
        const val MAX_QUERY = 200
        /** (2.0) Titles tried for one question, articles linked by title, full-text hits, and articles looked at. */
        const val MAX_LOOKUPS = 60
        const val MAX_LINKED = 3
        const val MAX_TEXT_HITS = 4
        const val MAX_GLANCE = 5
        /** An article's HTML at most (the longest Wikipedia articles are well under this). */
        const val MAX_PAGE_BYTES = 8L * 1024 * 1024
    }
}

/** (1.99) A search hit in a Kiwix file: the entry's title and path, and a full-text hit's snippet (HTML, matches in bold). */
data class WikiHit(val title: String, val path: String, val snippet: String = "")

/** (1.99) An article's title, its own path (after a redirect) and its HTML. */
class WikiPage(val title: String, val path: String, val html: String)
