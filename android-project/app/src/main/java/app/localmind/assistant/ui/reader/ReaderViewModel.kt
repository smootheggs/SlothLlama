package app.localmind.assistant.ui.reader

import app.localmind.assistant.data.files.yourPrefs
import app.localmind.assistant.domain.edition.Editions
import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.later.LaterItem
import app.localmind.assistant.data.later.ReadingList
import app.localmind.assistant.data.library.LibraryItem
import app.localmind.assistant.data.library.LibraryStore
import app.localmind.assistant.data.lobster.LobsterMailbox
import app.localmind.assistant.data.lobster.LobsterSource
import app.localmind.assistant.data.lobster.MailboxState
import app.localmind.assistant.data.lobster.OrderKind
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Where a text in the reader came from. */
enum class ReaderSource { CATCH, LIBRARY, NOTE, LATER, EXPRESS, WIKI }

/** A text open in the reader. [key] names it for the saved reading position. */
data class ReaderDoc(
    val key: String,
    val source: ReaderSource,
    /** The catch's file name, the library item's id, the note's id, the Later item's id, or "paper|story key". */
    val ref: String,
    val title: String,
    val meta: String,
    val text: String,
    val sources: List<LobsterSource> = emptyList(),
    /** [text] split for showing; worked out off the main thread when the text is opened. */
    val blocks: List<ReaderBlock> = emptyList(),
    /** An Express story's page (opened through the Lobster) and its lead picture's file name. */
    val url: String = "",
    val picture: String? = null
)

/** (1.99) A Wikipedia link's preview: where it goes ("<file id>|<path>"), its title and opening. */
data class WikiPreview(val ref: String, val title: String, val lead: String)

/** What a paragraph's long-press menu can ask the chat to do with it. */
enum class ParagraphAsk(val label: String, val prompt: String) {
    EXPLAIN("Explain", "Explain the attached passage simply, and say what it means"),
    SIMPLIFY("Simplify", "Rewrite the attached passage in plain, simple words"),
    TRANSLATE("Translate", "Translate the attached passage into English"),
    POINTS("Five points", "Sum up the attached passage in five short bullet points")
}

/**
 * The reader: catches from the Lobster, library documents and notes, read in full. Everything
 * stays on the tablet; links go to the Lobster as Fetch orders, because SlothLlama never goes
 * online itself. Text size and where you stopped reading are kept in app preferences.
 */
@HiltViewModel
class ReaderViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val mailbox: LobsterMailbox,
    private val library: LibraryStore,
    private val notes: NotesStore,
    private val later: ReadingList,
    private val atlas: app.localmind.assistant.data.atlas.AtlasRepository,
    private val editions: app.localmind.assistant.data.edition.EditionStore,
    private val wiki: app.localmind.assistant.data.library.WikiShelf,
    private val highlights: app.localmind.assistant.data.reading.HighlightStore
) : ViewModel() {

    /** The papers' lead pictures, for an Express story's. */
    val pictures: app.localmind.assistant.data.edition.StoryPictures get() = editions.pictures

    private val prefs = context.yourPrefs(PREFS)

    val mailboxState: StateFlow<MailboxState> = mailbox.state
    val libraryItems: StateFlow<List<LibraryItem>?> = library.items
    val noteList: StateFlow<List<Note>> = notes.notes
    /** The Later shelf, newest first. */
    val laterItems: StateFlow<List<LaterItem>> = later.items

    private val _doc = MutableStateFlow<ReaderDoc?>(null)
    val doc: StateFlow<ReaderDoc?> = _doc.asStateFlow()

    private val _places = MutableStateFlow<List<app.localmind.assistant.domain.atlas.PlaceHit>>(emptyList())
    /** The places the open text names, most named first: found on the tablet with the Atlas's names. */
    val places: StateFlow<List<app.localmind.assistant.domain.atlas.PlaceHit>> = _places.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _scale = MutableStateFlow(prefs.getFloat(KEY_SCALE, 1f).coerceIn(MIN_SCALE, MAX_SCALE))
    /** Text size, 0.8× to 1.8×. */
    val scale: StateFlow<Float> = _scale.asStateFlow()

    private val _page = MutableStateFlow(pageFrom(prefs))
    /**
     * (2.82) The page's colour (the rest of the app stays as it is): as the app, white, cream or
     * black, as Write's. Until 2.82 white or the app's; a white page carries over.
     */
    val page: StateFlow<app.localmind.assistant.ui.common.PageTone> = _page.asStateFlow()

    fun setPage(tone: app.localmind.assistant.ui.common.PageTone) {
        _page.value = tone
        prefs.edit().putString(KEY_PAGE, tone.name).apply()
    }

    private val _width = MutableStateFlow(widthFrom(prefs))
    /**
     * (2.82) How wide the text runs at most, Write's three measures (Book, about 65 characters a
     * line, to start); it grows with the text size, so a line holds about as many words at any size.
     */
    val width: StateFlow<app.localmind.assistant.domain.write.WriteWidth> = _width.asStateFlow()

    fun setWidth(w: app.localmind.assistant.domain.write.WriteWidth) {
        _width.value = w
        prefs.edit().putString(KEY_WIDTH, w.name).apply()
    }

    private fun pageFrom(p: SharedPreferences): app.localmind.assistant.ui.common.PageTone =
        app.localmind.assistant.ui.common.PageTone.of(p.getString(KEY_PAGE, null))
            ?: if (p.getBoolean(KEY_WHITE, false)) app.localmind.assistant.ui.common.PageTone.WHITE else app.localmind.assistant.ui.common.PageTone.APP

    private fun widthFrom(p: SharedPreferences): app.localmind.assistant.domain.write.WriteWidth =
        app.localmind.assistant.domain.write.WriteWidth.entries.firstOrNull { it.name == p.getString(KEY_WIDTH, null) }
            ?: app.localmind.assistant.domain.write.WriteWidth.BOOK

    // Two readers share these settings (the Reader and the Express's own), so a change in one shows in the other.
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        when (key) {
            KEY_WHITE, KEY_PAGE -> _page.value = pageFrom(p)
            KEY_WIDTH -> _width.value = widthFrom(p)
            KEY_SCALE -> _scale.value = p.getFloat(KEY_SCALE, 1f).coerceIn(MIN_SCALE, MAX_SCALE)
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onCleared() {
        prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        super.onCleared()
    }

    private val _picked = MutableStateFlow<Set<String>>(emptySet())
    /** Links picked to send to the Lobster together. */
    val picked: StateFlow<Set<String>> = _picked.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch { runCatching { library.refresh() } }
    }

    /** (3.0) [passage]: open where this text is, instead of where you last were. */
    fun open(source: ReaderSource, ref: String, passage: String? = null) {
        viewModelScope.launch {
            _loading.value = true
            _doc.value = null
            _places.value = emptyList()
            _picked.value = emptySet()
            try {
                val loaded = load(source, ref)?.let { d ->
                    d.copy(blocks = withContext(Dispatchers.Default) { readerBlocks(d.text) })
                }
                if (loaded != null && passage != null) withContext(Dispatchers.Default) {
                    app.localmind.assistant.domain.recall.PageMatch.find(passage, 0, loaded.blocks.size) { loaded.blocks[it].text }
                }?.let { savePosition(loaded.key, it) }
                _doc.value = loaded
                if (loaded == null) _message.value = "That isn't there any more."
                loaded?.let { d ->
                    _places.value = runCatching {
                        val finder = atlas.finder()
                        withContext(Dispatchers.Default) { finder.find(d.title + "\n" + Editions.withoutAsides(d.text).take(40_000), 4) }
                    }.getOrDefault(emptyList())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _message.value = e.message?.takeIf { it.isNotBlank() } ?: "That couldn't be opened."
            } finally {
                _loading.value = false
            }
        }
    }

    fun close() {
        _doc.value = null
        _places.value = emptyList()
        _picked.value = emptySet()
    }

    // --- Wikipedia (1.99) ---

    /** The articles read before this one, to go back through ("<file id>|<path>"). */
    private val wikiTrail = ArrayList<String>()
    private val _wikiDepth = MutableStateFlow(0)
    /** How many articles Back goes through before leaving the article. */
    val wikiDepth: StateFlow<Int> = _wikiDepth.asStateFlow()

    private val _wikiPreview = MutableStateFlow<WikiPreview?>(null)
    /** A tapped link's preview: its title and opening, before you leave the article you're in. */
    val wikiPreview: StateFlow<WikiPreview?> = _wikiPreview.asStateFlow()

    /** Opens an article; the one being read joins the trail Back goes through. */
    fun openWiki(ref: String, fresh: Boolean = false) {
        if (fresh) {
            wikiTrail.clear()
        } else {
            _doc.value?.takeIf { it.source == ReaderSource.WIKI && it.ref != ref }?.let { wikiTrail.add(it.ref) }
        }
        while (wikiTrail.size > MAX_TRAIL) { wikiTrail.removeAt(0) }
        _wikiDepth.value = wikiTrail.size
        _wikiPreview.value = null
        this.open(ReaderSource.WIKI, ref)
    }

    /** Back through the articles read; false when there's none left. */
    fun wikiBack(): Boolean {
        val prev = wikiTrail.removeLastOrNull() ?: return false
        _wikiDepth.value = wikiTrail.size
        _wikiPreview.value = null
        this.open(ReaderSource.WIKI, prev)
        return true
    }

    /** A `wiki:` link tapped in the article: its preview, from the same file. */
    fun previewWiki(link: String) {
        val path = app.localmind.assistant.domain.wiki.WikiPaths.pathOf(link) ?: return
        val id = _doc.value?.takeIf { it.source == ReaderSource.WIKI }?.ref?.substringBefore('|')?.toLongOrNull() ?: return
        viewModelScope.launch {
            val p = runCatching { wiki.preview(id, path) }.getOrNull()
            if (p == null) {
                _message.value = "That article isn't in this file."
            } else {
                _wikiPreview.value = WikiPreview("$id|$path", p.first, p.second)
            }
        }
    }

    fun closeWikiPreview() {
        _wikiPreview.value = null
    }

    /** The previewed article, read in full. */
    fun openPreview() {
        _wikiPreview.value?.let { openWiki(it.ref) }
    }

    /**
     * (2.1) The previewed article, to ask about beside the one being read (the app's Ask): its
     * title and text, read when the Ask sheet needs it. The preview closes.
     */
    fun askPreview(): Pair<String, suspend () -> String>? {
        val p = _wikiPreview.value ?: return null
        val id = p.ref.substringBefore('|').toLongOrNull() ?: return null
        val path = p.ref.substringAfter('|')
        _wikiPreview.value = null
        val load: suspend () -> String = { runCatching { wiki.read(id, path) }.getOrNull()?.article?.markdown?.take(MAX_ASK_CHARS).orEmpty() }
        return p.title to load
    }

    /** The previewed article to the Later shelf, without leaving the one being read. */
    fun savePreview() {
        val p = _wikiPreview.value ?: return
        val id = p.ref.substringBefore('|').toLongOrNull() ?: return
        val path = p.ref.substringAfter('|')
        act {
            val r = wiki.read(id, path) ?: return@act "That article couldn't be read."
            val url = app.localmind.assistant.domain.wiki.WikiNames.onlineUrl(r.file.fileName, r.path) ?: "wiki:$id|${r.path}"
            withContext(Dispatchers.IO) { later.keepText(r.article.title, url, r.article.markdown) }
            _wikiPreview.value = null
            "Saved for later 🦥 It's on the Later shelf."
        }
    }

    /** The article being read to the Later shelf, its text and all, under its address on Wikipedia. */
    fun saveWiki() = act {
        val d = _doc.value?.takeIf { it.source == ReaderSource.WIKI } ?: return@act null
        val url = d.url.ifBlank { "wiki:" + d.ref }
        withContext(Dispatchers.IO) { later.keepText(d.title, url, d.text) }
        "Saved for later 🦥 It's on the Later shelf."
    }

    private suspend fun load(source: ReaderSource, ref: String): ReaderDoc? = when (source) {
        ReaderSource.CATCH -> {
            mailbox.refresh()
            mailbox.state.value.catch.firstOrNull { it.fileName == ref }?.item?.let { c ->
                ReaderDoc(
                    key = "catch:${c.id}",
                    source = source,
                    ref = ref,
                    title = c.title.ifBlank { "From the Lobster" },
                    meta = "${c.kind.replaceFirstChar { it.uppercase() }} · from the Lobster",
                    text = c.text,
                    sources = c.sources
                )
            }
        }
        ReaderSource.LIBRARY -> {
            val id = ref.toLongOrNull() ?: return null
            library.fullText(id)?.let { (name, text) ->
                ReaderDoc(key = "lib:$id", source = source, ref = ref, title = name, meta = "Library", text = text)
            }
        }
        ReaderSource.LATER -> later.items.value.firstOrNull { it.id == ref }?.let { item ->
            val text = withContext(Dispatchers.IO) { later.text(item.id) } ?: return null
            ReaderDoc(
                key = "later:${item.id}",
                source = source,
                ref = ref,
                title = item.title,
                meta = listOf(item.site, "Later").filter { it.isNotBlank() }.joinToString(" · "),
                text = text,
                sources = if (item.url.isBlank()) emptyList() else listOf(LobsterSource(item.site, item.url))
            )
        }
        ReaderSource.EXPRESS -> {
            val file = ref.substringBefore('|')
            val key = ref.substringAfter('|', "")
            editions.paper(file)?.let { saved ->
                // (2.7) A story, or one of its other outlets' articles.
                app.localmind.assistant.domain.edition.Editions.findByKey(saved.edition, key)
                    ?.takeIf { app.localmind.assistant.domain.edition.Editions.hasClean(it) }
                    ?.let { st ->
                        ReaderDoc(
                            key = "express:$key",
                            source = source,
                            ref = ref,
                            title = st.title,
                            meta = listOf(st.outlet, "read clean").filter { it.isNotBlank() }.joinToString(" · "),
                            text = app.localmind.assistant.domain.edition.Editions.cleanText(st),
                            sources = listOf(LobsterSource(st.outlet.ifBlank { ReadingList.siteOf(st.url) }, st.url)),
                            url = st.url,
                            picture = saved.pics[key]
                        )
                    }
            }
        }
        ReaderSource.WIKI -> {
            val id = ref.substringBefore('|').toLongOrNull() ?: return null
            val path = ref.substringAfter('|', "").takeIf { it.isNotEmpty() } ?: return null
            wiki.read(id, path)?.let { r ->
                val names = app.localmind.assistant.domain.wiki.WikiNames
                ReaderDoc(
                    key = "wiki:$id|${r.path}",
                    source = source,
                    ref = "$id|${r.path}",
                    title = r.article.title,
                    meta = names.meta(r.file.fileName, r.file.title),
                    text = r.article.markdown,
                    url = names.onlineUrl(r.file.fileName, r.path).orEmpty()
                )
            }
        }
        ReaderSource.NOTE -> notes.notes.value.firstOrNull { it.id == ref }?.let { n ->
            val (title, body) = NoteRules.forReader(n)
            ReaderDoc(key = "note:${n.id}", source = source, ref = ref, title = title, meta = "Note", text = body)
        }
    }

    // --- reading comfort ---

    fun bigger() = setScale(_scale.value + STEP)
    fun smaller() = setScale(_scale.value - STEP)

    private fun setScale(value: Float) {
        val v = (Math.round(value * 10) / 10f).coerceIn(MIN_SCALE, MAX_SCALE)
        _scale.value = v
        prefs.edit().putFloat(KEY_SCALE, v).apply()
    }

    /** The block to start at: where this text was left last time. */
    fun position(key: String): Int = prefs.getInt(POS + key, 0)

    fun savePosition(key: String, block: Int) {
        val keys = prefs.getStringSet(KEY_RECENT, emptySet()).orEmpty()
        val e = prefs.edit().putInt(POS + key, block)
        if (key !in keys) {
            // At most 200 texts keep a position; the rest are forgotten.
            val kept = (keys + key).toList().takeLast(MAX_POSITIONS).toSet()
            (keys - kept).forEach { e.remove(POS + it) }
            e.putStringSet(KEY_RECENT, kept)
        }
        e.apply()
    }

    // --- the Later shelf ---

    /** How far a Later article has been read (0 to 1), as the page scrolls. */
    fun laterProgress(id: String, progress: Float) = act {
        withContext(Dispatchers.IO) { later.setProgress(id, progress) }
        null
    }

    /** Finished: off the to-read list, kept in the archive. */
    fun finishLater(id: String) = act {
        withContext(Dispatchers.IO) { later.setArchived(id, true) }
        close()
        "Archived. It's under Archive on the Later shelf."
    }

    fun restoreLater(id: String) = act {
        withContext(Dispatchers.IO) { later.setArchived(id, false) }
        "Back on your Later list"
    }

    fun favouriteLater(id: String, on: Boolean) = act {
        withContext(Dispatchers.IO) { later.setFavourite(id, on) }
        if (on) "Kept as a favourite ★" else "No longer a favourite"
    }

    fun removeLater(id: String) = act {
        withContext(Dispatchers.IO) { later.remove(id) }
        if (_doc.value?.ref == id) close()
        "Deleted from Later"
    }

    /** A copy goes to the Library, where it's searchable by meaning and usable in chats. */
    fun laterToLibrary(id: String) = act {
        val item = later.items.value.firstOrNull { it.id == id } ?: return@act null
        val text = withContext(Dispatchers.IO) { later.text(id) } ?: return@act null
        val body = Editions.withoutAsides(text)
        library.addText(item.title, if (item.url.isBlank()) body else "$body\n\nSource: ${item.url}")
        "Added to your library 📚"
    }

    // --- links: the Lobster fetches them ---

    fun togglePick(url: String) = _picked.update { if (url in it) it - url else it + url }

    fun clearPicks() {
        _picked.value = emptySet()
    }

    fun fetch(url: String) = sendFetches(listOf(url))

    fun fetchPicked() = sendFetches(_picked.value.toList())

    /** The Lobster fetches the page onto the Later shelf. */
    /** An Express story to the Later shelf at once: its clean text is already here. */
    fun keepClean() = act {
        val d = _doc.value ?: return@act null
        if (d.source != ReaderSource.EXPRESS) return@act null
        withContext(Dispatchers.IO) { later.keepText(d.title, d.url, d.text) }
        "Saved for later 🦥 It's on the Later shelf."
    }

    fun saveForLater(url: String) = act {
        mailbox.send(OrderKind.FETCH, url, deep = false, deliver = "later")
        "Saved for later 🦞 It will appear on the Later shelf."
    }

    private fun sendFetches(urls: List<String>) = act {
        if (urls.isEmpty()) return@act null
        urls.forEach { mailbox.send(OrderKind.FETCH, it, deep = false, deliver = "library") }
        _picked.value = emptySet()
        if (urls.size == 1) "Sent to the Lobster 🦞 It will bring the page back."
        else "Sent ${urls.size} links to the Lobster 🦞"
    }

    // --- passages ---

    /** (1.66) Keeps the passage to come back in the morning paper (Library › Highlights). */
    fun highlight(passage: String) = act {
        val d = _doc.value
        val where = when (d?.source) {
            ReaderSource.LIBRARY -> "Library"
            ReaderSource.LATER -> "Later"
            ReaderSource.EXPRESS -> "The Sloth Express"
            ReaderSource.CATCH -> "The Lobster"
            ReaderSource.NOTE -> "Notes"
            ReaderSource.WIKI -> "Wikipedia"
            null -> "Reader"
        }
        if (highlights.add(passage, d?.title ?: "Reader", where)) "Highlighted: it comes back in three days" else "Already highlighted"
    }

    fun highlightToNotes(passage: String) = act {
        val d = _doc.value
        val link = d?.url?.ifBlank { null } ?: d?.sources?.firstOrNull { it.url.isNotBlank() }?.url.orEmpty()
        val source = d?.let { doc ->
            when (doc.source) {
                ReaderSource.NOTE -> null
                ReaderSource.LIBRARY -> NoteSource(SourceKind.BOOK, doc.title)
                // (1.99) A Wikipedia article is kept with its address on Wikipedia, like a page.
                ReaderSource.LATER, ReaderSource.EXPRESS, ReaderSource.CATCH, ReaderSource.WIKI -> NoteSource(SourceKind.WEB, doc.title, url = link)
            }
        }
        notes.add(text = "", quote = passage, source = source)
        "Saved to Notes 📝"
    }

    /** (2.1) The open text as it's asked about (the app's Ask): the article and its sources. */
    fun textForAsking(d: ReaderDoc): String = withSources(d)

    /** The text as Markdown, for Share. */
    fun markdown(): String? = _doc.value?.let { d -> "# ${d.title}\n\n${withSources(d)}" }

    fun clearMessage() {
        _message.value = null
    }

    /** The text as it goes out of the reader (a chat, Share): the page's lines around the article stay behind. */
    private fun withSources(d: ReaderDoc): String = buildString {
        append(Editions.withoutAsides(d.text).trim())
        if (d.sources.isNotEmpty() && d.sources.none { s -> s.url.isNotBlank() && d.text.contains(s.url) }) {
            append("\n\nSources:\n")
            d.sources.forEachIndexed { i, s -> append("${i + 1}. ${s.title.ifBlank { s.url }} ${s.url}\n") }
        }
    }.trim()

    private fun act(block: suspend () -> String?) {
        viewModelScope.launch {
            try {
                block()?.let { _message.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _message.value = e.message?.takeIf { it.isNotBlank() } ?: "That didn't work."
            }
        }
    }

    companion object {
        private const val PREFS = "reader"
        private const val KEY_SCALE = "scale"
        /** Before 2.82: white or not. Read once, for a page with no [KEY_PAGE] yet. */
        private const val KEY_WHITE = "white_page"
        private const val KEY_PAGE = "reader_page"
        private const val KEY_WIDTH = "reader_width"
        private const val KEY_RECENT = "recent"
        private const val POS = "pos:"
        private const val STEP = 0.1f
        const val MIN_SCALE = 0.8f
        const val MAX_SCALE = 1.8f
        private const val MAX_POSITIONS = 200
        /** (1.99) Articles Back goes through at most. */
        private const val MAX_TRAIL = 50
        /** (1.99) An article sent to a chat (the attachment fits it to the model after). */
        private const val MAX_ASK_CHARS = 120_000

        /** A plain note's first line is its title when it's short; otherwise "Note". */
        fun splitNote(text: String): Pair<String, String> = NoteRules.forReader(Note("", text, 0))
    }
}
