package app.localmind.assistant.data.edition

import android.content.Context
import android.util.Log
import app.localmind.assistant.domain.edition.DeskNote
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionOut
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.SavedEdition
import app.localmind.assistant.domain.edition.Breaking
import app.localmind.assistant.domain.edition.BreakingKept
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** An edition in the archive list: enough to show it without reading the whole paper. */
data class EditionEntry(
    val file: String,
    val id: String,
    val name: String,
    val made: Long,
    val stories: Int,
    val read: Int,
    val headlines: List<String>,
    /** (1.96) The device that printed it, when it came from another device. */
    val from: String = "",
    /** (2.12) How long it took to gather (Lobster 1.29), or 0. */
    val took: Long = 0
)

/**
 * The editions the Lobster brought (editions/<made>-<id>.json, kept 30 days, or (2.6) as long as the
 * settings say), what you've read in
 * each, the desk's notes, and the edition's settings (editions/setup.json). Private storage; the
 * settings are in backups, the papers aren't (they're news, and the Lobster can make more).
 *
 * Calls that block on file IO are made from a background thread; a lock keeps them in order.
 */
@Singleton
class EditionStore @Inject constructor(@ApplicationContext context: Context) {

    private val dir = File(context.filesDir, "editions").apply { mkdirs() }
    private val setupFile = File(dir, "setup.json")
    /** The lead pictures of stories read clean, kept beside their papers. */
    val pictures = StoryPictures(File(dir, "pics"))
    private val lock = Any()
    @Volatile private var loaded = false

    private val _setup = MutableStateFlow(EditionSetup())
    val setup: StateFlow<EditionSetup> = _setup.asStateFlow()

    private val _entries = MutableStateFlow<List<EditionEntry>>(emptyList())
    /** Newest first. */
    val entries: StateFlow<List<EditionEntry>> = _entries.asStateFlow()

    private val _latest = MutableStateFlow<SavedEdition?>(null)
    /** The newest edition, read whole (for Home and the page's first view). */
    val latest: StateFlow<SavedEdition?> = _latest.asStateFlow()
    /** The file [latest] was read from. */
    @Volatile private var latestName: String? = null

    private val _ready = MutableStateFlow(false)
    /**
     * (1.54.2) True once the papers have been read from storage. Until then the Express shows
     * that it's opening, not "no edition yet" (which it used to, for the moment it took).
     */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    /**
     * A story to open in the Express, until it does: its link, read clean (asked from the Lobster's
     * tab) or [asTap], as a tap on it in the paper would (from the Atlas's pins).
     */
    data class OpenAsk(val url: String, val asTap: Boolean = false)

    private val _openAsk = MutableStateFlow<OpenAsk?>(null)
    val openAsk: StateFlow<OpenAsk?> = _openAsk.asStateFlow()

    fun askOpen(url: String, asTap: Boolean = false) {
        _openAsk.value = OpenAsk(url.take(2_000), asTap)
    }

    fun openAnswered() {
        _openAsk.value = null
    }

    /**
     * (1.95) Sections tried ("Try it"): the Lobster's newest answer for each, by the section's key,
     * and when each was asked and not yet answered. Kept while the app runs; a try is for now.
     */
    private val _tries = MutableStateFlow<Map<String, app.localmind.assistant.domain.edition.TryOut>>(emptyMap())
    val tries: StateFlow<Map<String, app.localmind.assistant.domain.edition.TryOut>> = _tries.asStateFlow()
    private val _trying = MutableStateFlow<Map<String, Long>>(emptyMap())
    val trying: StateFlow<Map<String, Long>> = _trying.asStateFlow()

    fun askedTry(ref: String) {
        _trying.value = _trying.value + (ref to System.currentTimeMillis())
    }

    /** Keeps a section's try (its file's text). False if it isn't one. */
    fun keepTryBlocking(text: String): Boolean {
        val t = runCatching { Editions.parseTry(text) }.getOrElse {
            Log.w(TAG, "Not a section tried", it)
            return false
        }
        if (t.ref.isEmpty()) return true
        _tries.value = _tries.value + (t.ref to t)
        _trying.value = _trying.value - t.ref
        return true
    }

    /**
     * (2.6) Feeds tested from the sources page: the Lobster's newest answer for each link, and when
     * each was asked and not yet answered. Kept while the app runs.
     */
    private val _feedTests = MutableStateFlow<Map<String, app.localmind.assistant.domain.edition.FeedTest>>(emptyMap())
    val feedTests: StateFlow<Map<String, app.localmind.assistant.domain.edition.FeedTest>> = _feedTests.asStateFlow()
    private val _testing = MutableStateFlow<Map<String, Long>>(emptyMap())
    val testing: StateFlow<Map<String, Long>> = _testing.asStateFlow()

    fun askedFeedTest(url: String) {
        _testing.value = _testing.value + (url to System.currentTimeMillis())
    }

    /** Keeps a feed test's answer (the catch's text). False if it isn't one. */
    fun keepFeedTestBlocking(text: String): Boolean {
        val t = app.localmind.assistant.domain.edition.Packs.parseTest(text) ?: return false
        // The Lobster answers with the link it read (https), which may differ from the one typed.
        val asked = _testing.value.keys.firstOrNull { it == t.url || app.localmind.assistant.domain.edition.Packs.feedUrl(it) == t.url } ?: t.url
        _feedTests.value = (_feedTests.value + (asked to t)).entries.toList().takeLast(30).associate { it.key to it.value }
        _testing.value = _testing.value - asked
        return true
    }

    /** A desk persona asked for notes from a chat: (edition id, persona id), until the notes are kept. */
    private val _pendingDesk = MutableStateFlow<Pair<String, String>?>(null)
    val pendingDesk: StateFlow<Pair<String, String>?> = _pendingDesk.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) { loadBlocking() }

    // --- the ticker (2.13) ---

    private val _quotes = MutableStateFlow<app.localmind.assistant.domain.edition.QuotesOut?>(null)
    /** The ticker's latest prices, as the Lobster left them in the mailbox; null when there are none. */
    val quotes: StateFlow<app.localmind.assistant.domain.edition.QuotesOut?> = _quotes.asStateFlow()

    /** The ticker's file (its text), or null when the Lobster has taken it away. */
    fun keepQuotes(text: String?) {
        _quotes.value = text?.let { app.localmind.assistant.domain.edition.Ticker.parse(it) }
    }

    // --- breaking headlines (2.12) ---

    private val breakingFile = File(dir, "breaking.json")
    private val _breaking = MutableStateFlow<List<BreakingKept>>(emptyList())
    /** Breaking stories the Lobster sent between papers, newest first (two days at most). */
    val breaking: StateFlow<List<BreakingKept>> = _breaking.asStateFlow()

    /** Keeps a breaking story (the catch's file). False if it isn't one. */
    fun keepBreakingBlocking(text: String): Boolean {
        val b = Breaking.parse(text) ?: return false
        loadBlocking()
        synchronized(lock) {
            _breaking.value = Breaking.keep(_breaking.value, b, System.currentTimeMillis())
            saveBreakingLocked()
        }
        return true
    }

    /** Its banner gone (the story is still kept, and opens from Breaking). */
    suspend fun dismissBreaking(id: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _breaking.value = _breaking.value.map { if (it.out.id == id) it.copy(dismissed = true) else it }
            saveBreakingLocked()
        }
    }

    private fun saveBreakingLocked() {
        runCatching {
            val tmp = File(dir, "breaking.json.tmp")
            tmp.writeText(Editions.json.encodeToString(BREAKING_LIST, _breaking.value))
            if (!tmp.renameTo(breakingFile)) { breakingFile.delete(); tmp.renameTo(breakingFile) }
        }.onFailure { Log.w(TAG, "Couldn't keep the breaking stories", it) }
    }

    private fun loadBlocking() {
        synchronized(lock) {
            if (loaded) return
            try {
                _setup.value = if (!setupFile.exists()) EditionSetup() else runCatching { Editions.parseSetup(setupFile.readText()) }.getOrElse {
                    runCatching { setupFile.copyTo(File(dir, "setup.unreadable.json"), overwrite = true) }
                    EditionSetup()
                }
                prune()
                refresh()
                // (2.12) Breaking stories between papers, the old ones dropped.
                _breaking.value = runCatching {
                    if (!breakingFile.isFile) emptyList()
                    else Editions.json.decodeFromString(BREAKING_LIST, breakingFile.readText())
                        .filter { System.currentTimeMillis() - it.out.at < Breaking.KEEP_MS }
                }.getOrElse {
                    Log.w(TAG, "Couldn't read the breaking stories", it)
                    emptyList()
                }
                loaded = true
            } finally {
                // Even if storage failed, the page stops saying it's opening (and says what it has).
                _ready.value = true
            }
        }
    }

    /** The papers: "<made>-<id>.json" (1.96: nothing else in the folder, such as pending.json, is taken for one). */
    private fun paperFiles(): List<File> =
        dir.listFiles { f -> f.isFile && PAPER_NAME.matches(f.name) }
            .orEmpty().sortedByDescending { it.name }

    private fun read(f: File): SavedEdition? = runCatching { Editions.parseSaved(f.readText()) }
        .onFailure { Log.w(TAG, "Couldn't read ${f.name}", it) }
        .getOrNull()

    /** Archive lines by file, with the file's time when read, so only changed papers are read again. */
    private val cache = HashMap<String, Pair<Long, EditionEntry>>()

    private fun entryOf(f: File, s: SavedEdition) = EditionEntry(
        f.name, s.edition.id, s.edition.name, s.edition.made, s.stories.size, s.readCount,
        s.edition.top.take(3).map { it.title }.ifEmpty { s.edition.sections.flatMap { it.stories }.take(3).map { it.title } },
        s.from, app.localmind.assistant.domain.edition.Timing.took(s.edition)
    )

    private fun refresh() {
        val files = paperFiles()
        // (1.54.2) The newest paper that reads: one that doesn't (cut short, or from a newer
        // Lobster) no longer leaves the page empty while the archive still lists the others.
        var latestFile: File? = null
        var latest: SavedEdition? = null
        for (f in files.take(LATEST_TRIES)) {
            val s = read(f) ?: continue
            latestFile = f
            latest = s
            break
        }
        val list = files.mapNotNull { f ->
            val stamp = f.lastModified()
            cache[f.name]?.takeIf { it.first == stamp }?.second
                ?: (if (f == latestFile) latest else read(f))?.let { s -> entryOf(f, s).also { cache[f.name] = stamp to it } }
        }
        cache.keys.retainAll(files.map { it.name }.toSet())
        _entries.value = list
        latestName = latestFile?.name
        _latest.value = latest
    }

    /**
     * Papers made longer ago than the settings keep them (30 days unless you chose otherwise) go, by
     * the time in their name, and never more than [MAX_KEPT] are kept.
     */
    private fun prune() {
        val days = _setup.value.keepDays.takeIf { it in Editions.KEEP_CHOICES } ?: Editions.KEEP_DAYS
        val cutoff = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        paperFiles().forEachIndexed { i, f ->
            val made = f.name.take(13).toLongOrNull() ?: f.lastModified()
            if (i >= MAX_KEPT || made < cutoff) f.delete()
        }
        pictures.prune(paperFiles().map { StoryPictures.base(it.name) }.toSet())
    }

    // --- papers ---

    /**
     * Keeps an edition (its file's text): from this device's Lobster, or (1.96) from the device that
     * prints the paper, named in [from]. False if it isn't one. What you'd already read in it on
     * another device, and its desk notes, are put in place. Blocking.
     */
    fun keepBlocking(text: String, from: String = "", onNew: ((EditionOut, EditionSetup) -> Unit)? = null): Boolean {
        loadBlocking()
        val edition = runCatching { Editions.parse(text) }.getOrElse {
            Log.w(TAG, "Not an edition", it)
            return false
        }
        synchronized(lock) {
            if (_entries.value.any { it.id == edition.id }) return true
            val name = "%013d-%s.json".format(edition.made.coerceAtLeast(0), edition.id.filter { it.isLetterOrDigit() }.take(12))
            val (paper, pics) = keepPictures(edition, name)
            val waiting = pending.take(edition.id)
            val saved = SavedEdition(paper, received = System.currentTimeMillis(), pics = pics, from = from.take(40))
                .let { s -> if (waiting == null) s else s.copy(read = (s.read + waiting.reads.keys).distinct(), readAt = s.readAt + waiting.reads, desk = waiting.desk,
                    // (2.64) Briefs that waited for this paper are held to its stories too.
                    briefs = waiting.briefs.map(app.localmind.assistant.domain.edition.Briefs::clean)
                        .mapNotNull { b -> Editions.findByKey(paper, b.key)?.let { st -> app.localmind.assistant.domain.edition.Briefs.boundTo(b, st) } }) }
            write(File(dir, name), Editions.encodeSaved(saved))
            prune()
            refresh()
        }
        // (1.97) A paper kept for the first time: its stories for Later, with the settings as they are now.
        onNew?.let { f -> runCatching { f(edition, _setup.value) }.onFailure { Log.w(TAG, "Couldn't hand on the paper", it) } }
        return true
    }

    // --- one Express on every device (1.96) ---

    /** Read marks and desk notes for papers that haven't arrived yet: put in place when they do. */
    private val pending by lazy { PendingMarks(File(dir, "pending.json")) }

    /** A paper's marks: its id, what was read (key, when) and the desk's notes. */
    private class Marks(val id: String, val reads: List<Pair<String, Long>>, val desk: List<DeskNote>)

    /** Marks by paper file, with the file's time when read: a paper is only read again when it changed. */
    private val marksCache = HashMap<String, Pair<Long, Marks>>()

    private fun marks(): List<Marks> {
        val files = paperFiles()
        val out = files.mapNotNull { f ->
            val stamp = f.lastModified()
            marksCache[f.name]?.takeIf { it.first == stamp }?.second
                ?: ((if (f.name == latestName) _latest.value else null) ?: read(f))?.let { s ->
                    Marks(s.edition.id, s.read.map { k -> k to (s.readAt[k] ?: s.received) }, s.desk).also { marksCache[f.name] = stamp to it }
                }
        }
        marksCache.keys.retainAll(files.map { it.name }.toSet())
        return out
    }

    /** What travels with devices in step: every read mark (paper, story key, when) in the kept papers. */
    fun readMarksBlocking(): List<Triple<String, String, Long>> {
        loadBlocking()
        synchronized(lock) {
            return marks().flatMap { m -> m.reads.map { (k, at) -> Triple(m.id, k, at) } } + pending.reads()
        }
    }

    /** Every desk note in the kept papers, with its paper. */
    fun deskNotesBlocking(): List<Pair<String, DeskNote>> {
        loadBlocking()
        synchronized(lock) {
            return marks().flatMap { m -> m.desk.map { m.id to it } } + pending.desk()
        }
    }

    /**
     * Read marks from another device put in place ([read] true) or taken away; for a paper not here
     * yet, kept until it comes. Desk notes likewise ([notes]: paper and note; [dropped]: paper and persona).
     */
    fun applyMarksBlocking(
        reads: List<Triple<String, String, Long>>,
        unreads: List<Pair<String, String>>,
        notes: List<Pair<String, DeskNote>>,
        dropped: List<Pair<String, String>>
    ) {
        loadBlocking()
        synchronized(lock) {
            val ids = (reads.map { it.first } + unreads.map { it.first } + notes.map { it.first } + dropped.map { it.first }).toSet()
            for (id in ids) {
                val add = reads.filter { it.first == id }.associate { it.second to it.third }
                val take = unreads.filter { it.first == id }.map { it.second }.toSet()
                val put = notes.filter { it.first == id }.map { it.second }
                val drop = dropped.filter { it.first == id }.map { it.second }.toSet()
                val entry = _entries.value.firstOrNull { it.id == id }
                if (entry == null) {
                    pending.put(id, add, take, put, drop)
                    continue
                }
                val f = File(dir, entry.file)
                val saved = read(f) ?: continue
                val next = saved.copy(
                    read = (saved.read - take + add.keys).distinct(),
                    readAt = (saved.readAt - take) + add,
                    desk = (saved.desk.filterNot { d -> d.personaId in drop || put.any { it.personaId == d.personaId } } + put).take(MAX_DESK)
                )
                if (next != saved) write(f, Editions.encodeSaved(next))
            }
            pending.save()
            refresh()
        }
    }

    /**
     * The newest papers this device's own Lobster made, as the Lobster sent them (pictures put
     * back), for the press to send to your other devices; newest first.
     */
    fun ownPapersBlocking(max: Int): List<app.localmind.assistant.domain.edition.PressPaper> {
        loadBlocking()
        synchronized(lock) {
            val own = _entries.value.filter { it.from.isEmpty() }.take(max).map { it.file }.toSet()
            return paperFiles().asSequence()
                .filter { it.name in own }
                .mapNotNull { f -> ((if (f.name == latestName) _latest.value else null) ?: read(f))?.let { f to it } }
                .filter { (_, s) -> s.from.isEmpty() }
                .take(max)
                .map { (_, s) ->
                    fun withPic(st: EdStory): EdStory {
                        val file = s.pics[Editions.storyKey(st)]?.let { pictures.file(it) } ?: return st
                        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return st
                        return st.copy(pic = java.util.Base64.getEncoder().encodeToString(bytes))
                    }
                    val e = s.edition.copy(top = s.edition.top.map(::withPic), sections = s.edition.sections.map { sec -> sec.copy(stories = sec.stories.map(::withPic)) })
                    app.localmind.assistant.domain.edition.PressPaper(e.id, e.made, Editions.encodeEdition(e))
                }.toList()
        }
    }

    /** The ids of the newest papers this device's own Lobster made: the press's file changes when they do. */
    fun ownPaperIds(max: Int): List<String> = _entries.value.filter { it.from.isEmpty() }.take(max).map { it.id }

    /** The settings from another device put in place, keeping what's this device's own. */
    fun applySetupBlocking(remote: EditionSetup) {
        loadBlocking()
        synchronized(lock) {
            val next = app.localmind.assistant.domain.edition.OneExpress.applyShared(_setup.value, remote)
            write(setupFile, Editions.encodeSetup(next))
            _setup.value = next
        }
    }

    /**
     * Each news story's lead picture, decoded and drawn again as a file beside the paper; the paper
     * then keeps only the file's name, by story key. A picture that won't decode is left out.
     */
    private fun keepPictures(e: EditionOut, paperFile: String): Pair<EditionOut, Map<String, String>> {
        val pics = LinkedHashMap<String, String>()
        var n = 0
        fun strip(st: EdStory): EdStory {
            if (st.pic.isBlank()) return st
            val bytes = runCatching { java.util.Base64.getMimeDecoder().decode(st.pic) }.getOrNull()
            if (bytes != null && n < MAX_PICS) {
                val kept = runCatching { pictures.keep(StoryPictures.nameFor(paperFile, n), bytes) }
                    .onFailure { Log.w(TAG, "Couldn't keep a story's picture", it) }.getOrNull()
                if (kept != null) {
                    pics[Editions.storyKey(st)] = kept
                    n++
                }
            }
            return st.copy(pic = "")
        }
        val paper = e.copy(top = e.top.map(::strip), sections = e.sections.map { sec -> sec.copy(stories = sec.stories.map(::strip)) })
        return paper to pics
    }

    /** A news story in a kept paper by its link, newest paper first: the paper's file and the story. */
    suspend fun findNews(url: String): Pair<String, EdStory>? = withContext(Dispatchers.IO) {
        loadBlocking()
        for (f in paperFiles()) {
            val s = (if (f.name == latestName) _latest.value else null) ?: read(f) ?: continue
            Editions.findNews(s.edition, url)?.let { return@withContext f.name to it }
        }
        null
    }

    /**
     * (2.66) The language corners' stories in [lang] ("fr", "ja"…) from the papers of the last
     * [days] days (at most [maxPapers]), newest first: text to find a flashcard's word in. Each
     * is outside text, shown as a quotation with where it came from.
     */
    suspend fun cornerTexts(lang: String, days: Int = 14, maxPapers: Int = 20): List<app.localmind.assistant.domain.study.Reading.Source> = withContext(Dispatchers.IO) {
        loadBlocking()
        val since = System.currentTimeMillis() - days * 86_400_000L
        paperFiles().take(maxPapers).mapNotNull { read(it) }.filter { it.edition.made >= since }.flatMap { s ->
            s.edition.corners.filter { it.lang == lang }.flatMap { c ->
                c.stories.map { st ->
                    app.localmind.assistant.domain.study.Reading.Source(
                        listOf(c.source.ifBlank { c.name }, "Language corner").filter { it.isNotBlank() }.joinToString(" · "),
                        (listOf(st.title) + st.paras.map { it.t }).joinToString("\n"),
                        st.at.takeIf { it > 0 } ?: s.edition.made
                    )
                }
            }
        }
    }

    suspend fun paper(file: String): SavedEdition? = withContext(Dispatchers.IO) {
        loadBlocking()
        // (2.12) The breaking stories, as a paper, so their clean text opens in the reader.
        if (file == Breaking.FILE) return@withContext Breaking.asPaper(_breaking.value)
        val f = File(dir, file)
        if (f.parentFile != dir || !f.isFile) null else read(f)
    }

    private fun change(id: String, edit: (SavedEdition) -> SavedEdition): SavedEdition? {
        synchronized(lock) {
            val entry = _entries.value.firstOrNull { it.id == id } ?: return null
            val f = File(dir, entry.file)
            val saved = read(f) ?: return null
            val next = edit(saved)
            write(f, Editions.encodeSaved(next))
            refresh()
            return next
        }
    }

    /** Ticks a story as read (or not), and when (1.96: so the newest choice wins on every device). */
    suspend fun setRead(id: String, key: String, read: Boolean): SavedEdition? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        change(id) { s -> if (read) s.copy(read = (s.read + key).distinct(), readAt = s.readAt + (key to now)) else s.copy(read = s.read - key, readAt = s.readAt - key) }
    }

    /** (2.8) The joins the meaning model made for a paper, kept beside it. */
    suspend fun setJoins(id: String, joins: app.localmind.assistant.domain.edition.Joins): SavedEdition? = withContext(Dispatchers.IO) {
        change(id) { it.copy(joins = joins) }
    }

    /** (2.61) The summaries in the newest [papers] papers (paper id, summary), for the press to send to your other devices. */
    fun briefsBlocking(papers: Int = PRESS_BRIEF_PAPERS): List<Pair<String, app.localmind.assistant.domain.edition.Brief>> {
        loadBlocking()
        synchronized(lock) {
            return _entries.value.sortedByDescending { it.made }.take(papers).flatMap { e ->
                read(File(dir, e.file))?.let { s -> s.briefs.filter { it.lines.isNotEmpty() }.map { e.id to it } }.orEmpty()
            }
        }
    }

    /**
     * (2.61) Summaries the press wrote, from devices in step: each put beside its paper unless this
     * device has a newer one for the story; for a paper not here yet, kept until it comes.
     */
    fun applyBriefsBlocking(briefs: List<Pair<String, app.localmind.assistant.domain.edition.Brief>>) {
        if (briefs.isEmpty()) return
        loadBlocking()
        synchronized(lock) {
            for ((id, list) in briefs.groupBy({ it.first }, { app.localmind.assistant.domain.edition.Briefs.clean(it.second) })) {
                val entry = _entries.value.firstOrNull { it.id == id }
                if (entry == null) {
                    pending.putBriefs(id, list)
                    continue
                }
                val f = File(dir, entry.file)
                val saved = read(f) ?: continue
                val mine = saved.briefs.associateBy { it.key }
                // (2.64) Each held to its own story in this paper: no story here, or no line that
                // still stands against its sources, and it's not taken.
                val take = list.filter { b -> (mine[b.key]?.at ?: -1L) < b.at }
                    .mapNotNull { b -> Editions.findByKey(saved.edition, b.key)?.let { st -> app.localmind.assistant.domain.edition.Briefs.boundTo(b, st) } }
                if (take.isEmpty()) continue
                write(f, Editions.encodeSaved(saved.copy(briefs = saved.briefs.filterNot { m -> take.any { it.key == m.key } } + take)))
            }
            pending.save()
            refresh()
        }
    }

    /** (2.9) A story's checked summary, kept beside the paper (replacing an earlier one for the story). */
    suspend fun setBrief(id: String, brief: app.localmind.assistant.domain.edition.Brief): SavedEdition? = withContext(Dispatchers.IO) {
        val b = app.localmind.assistant.domain.edition.Briefs.clean(brief)
        change(id) { s -> s.copy(briefs = s.briefs.filterNot { it.key == b.key } + b) }
    }

    /** Ticks a whole section read (or not) in one write. */
    suspend fun setReadMany(id: String, keys: List<String>, read: Boolean): SavedEdition? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        change(id) { s ->
            if (read) s.copy(read = (s.read + keys).distinct(), readAt = s.readAt + keys.filter { it !in s.readAt }.associateWith { now })
            else s.copy(read = s.read - keys.toSet(), readAt = s.readAt - keys.toSet())
        }
    }

    suspend fun delete(file: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val f = File(dir, file)
            if (f.parentFile == dir && f.name != setupFile.name) f.delete()
            pictures.prune(paperFiles().map { StoryPictures.base(it.name) }.toSet())
            refresh()
        }
    }

    // --- the desk ---

    fun askedDesk(editionId: String, personaId: String) {
        _pendingDesk.value = editionId to personaId
    }

    /** Keeps a desk persona's reply on its edition, replacing that persona's earlier notes. */
    suspend fun keepDesk(text: String): SavedEdition? = withContext(Dispatchers.IO) {
        val (id, persona) = _pendingDesk.value ?: return@withContext null
        val clean = text.trim().take(MAX_NOTE)
        if (clean.isEmpty()) return@withContext null
        change(id) { s -> s.copy(desk = s.desk.filterNot { it.personaId == persona } + DeskNote(persona, clean, System.currentTimeMillis())) }
    }

    suspend fun dropDesk(id: String, personaId: String) = withContext(Dispatchers.IO) {
        change(id) { s -> s.copy(desk = s.desk.filterNot { it.personaId == personaId }) }
    }

    // --- settings ---

    suspend fun saveSetup(edit: (EditionSetup) -> EditionSetup) = withContext(Dispatchers.IO) {
        loadBlocking()
        synchronized(lock) {
            val before = _setup.value.keepDays
            val next = edit(_setup.value)
            write(setupFile, Editions.encodeSetup(next))
            _setup.value = next
            // (2.6) Keeping papers for less time takes the older ones away now.
            if (next.keepDays < before) {
                prune()
                refresh()
            }
        }
    }

    /** The Lobster took the plan (its "edition-plan" note, or an edition answering the order). Blocking. */
    fun acceptedBlocking(at: Long) {
        loadBlocking()
        synchronized(lock) {
            val next = _setup.value.copy(acceptedAt = maxOf(at, _setup.value.acceptedAt))
            write(setupFile, Editions.encodeSetup(next))
            _setup.value = next
        }
    }

    /** For backups: the settings only. */
    suspend fun backupText(): String? = withContext(Dispatchers.IO) {
        loadBlocking()
        if (setupFile.exists()) setupFile.readText() else null
    }

    suspend fun mergeBackup(text: String) = withContext(Dispatchers.IO) {
        val restored = runCatching { Editions.bounded(Editions.parseSetup(text)) }.getOrNull() ?: return@withContext
        loadBlocking()
        synchronized(lock) {
            // A restored plan hasn't been sent from this tablet yet.
            val next = restored.copy(sentAt = 0, acceptedAt = 0, changedAt = System.currentTimeMillis())
            write(setupFile, Editions.encodeSetup(next))
            _setup.value = next
        }
    }

    private fun write(file: File, text: String) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "Couldn't save ${file.name}" }
        }
    }

    companion object {
        /** (2.61) The papers whose summaries travel from the press: as many as its file carries. */
        const val PRESS_BRIEF_PAPERS = 4
        private const val TAG = "EditionStore"
        private val BREAKING_LIST = kotlinx.serialization.builtins.ListSerializer(BreakingKept.serializer())
        /** (2.6) Two papers a day for 90 days, at most. */
        private const val MAX_KEPT = 200
        private const val MAX_NOTE = 2_000
        private const val MAX_PICS = 60
        private const val MAX_DESK = 8
        private val PAPER_NAME = Regex("\\d{13}-[A-Za-z0-9]{0,12}\\.json")
        /** How many of the newest papers are tried for the page before it gives up. */
        private const val LATEST_TRIES = 5
    }
}
