package app.localmind.assistant.ui.books

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.ask.AskInbox
import app.localmind.assistant.data.ask.LaunchRequest
import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.books.BookShelf
import app.localmind.assistant.data.books.CoverStore
import app.localmind.assistant.domain.books.CoverSource
import app.localmind.assistant.domain.books.DefaultShelf
import app.localmind.assistant.domain.books.GroupBy
import app.localmind.assistant.domain.books.ShelfPick
import app.localmind.assistant.domain.books.UserShelf
import app.localmind.assistant.data.books.PaperFiles
import app.localmind.assistant.data.books.SheetReader
import app.localmind.assistant.data.library.LibraryStore
import app.localmind.assistant.domain.books.Book
import app.localmind.assistant.domain.books.Gist
import app.localmind.assistant.domain.books.GistCard
import app.localmind.assistant.domain.books.GistSource
import app.localmind.assistant.domain.books.Kinds
import app.localmind.assistant.domain.books.LibrarianContext
import app.localmind.assistant.domain.books.ShelfImport
import app.localmind.assistant.domain.books.ShelfStats
import app.localmind.assistant.domain.books.Status
import app.localmind.assistant.domain.books.withStatus
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.persona.BuiltInPersonas
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

/** How the shelf is shown. */
enum class BookView { LIST, SMALL, LARGE }

/** SlothBooks: the shelf, its cards, papers kept as files, the counts, and the way into the Librarian. */
@HiltViewModel
class BooksViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shelf: BookShelf,
    private val files: PaperFiles,
    private val covers: CoverStore,
    private val library: LibraryStore,
    private val askInbox: AskInbox,
    private val attachments: AttachmentStore,
    private val mailbox: app.localmind.assistant.data.lobster.LobsterMailbox,
    private val notesStore: NotesStore,
    private val places: app.localmind.assistant.data.books.ReadingPlaces,
    private val paperMarks: app.localmind.assistant.data.books.PaperMarkStore
) : ViewModel() {

    /** (2.1) The Library's tab, remembered: it opens where you were. */
    fun lastTab(): String? = context.getSharedPreferences("books", Context.MODE_PRIVATE).getString("tab", null)

    fun rememberTab(name: String) {
        context.getSharedPreferences("books", Context.MODE_PRIVATE).edit().putString("tab", name).apply()
    }

    /** (2.1) The PDFs you were reading lately, newest first, with where you stopped: "Continue reading". */
    val continueReading: StateFlow<List<Pair<Book, app.localmind.assistant.data.books.ReadingPlace>>> =
        kotlinx.coroutines.flow.combine(shelf.books, places.all) { books, at ->
            val byId = books.associateBy { it.id }
            at.mapNotNull { p -> byId[p.bookId]?.takeIf { it.hasFile && !it.fileName.endsWith(".epub", ignoreCase = true) }?.let { it to p } }
                .take(CONTINUE)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** (2.1) The page (from 0) to open [book] at. */
    fun pageOf(book: Book): Int = found?.takeIf { it.first == book.id }?.second ?: places.of(book.id)?.page ?: 0

    /** (2.1) You're on [page] of [pages] in [book]. */
    fun readingAt(book: Book, page: Int, pages: Int) = places.at(book.id, page, pages)

    /**
     * (2.1) The text of [book]'s file, for asking about it: from the Library's index when it's
     * there (papers are indexed when kept), else read from the file now. Empty when neither works.
     */
    suspend fun textOf(book: Book): String {
        book.libraryId?.takeIf { it > 0 }?.let { id -> library.fullText(id)?.second?.takeIf { it.isNotBlank() }?.let { return it } }
        if (!book.hasFile) return ""
        return runCatching { attachments.extractText(Uri.parse(book.file)).text }
            .onFailure { if (it is CancellationException) throw it }
            .getOrDefault("")
    }

    /** (1.85) Notes, for a book's own on its page. */
    val notes = notesStore.notes
    /**
     * (1.85) What the bubble's notes go with. Not [reading], which is the book open in the
     * in-app reader.
     */
    val noteSource = notesStore.reading

    /** (1.85) Notes from the bubble and selections now go with this book, at the page you're up to. */
    fun readThis(book: Book) {
        val page = book.upTo.trim().takeIf { it.length <= NoteRules.MAX_PAGE }.orEmpty()
        notesStore.setReading(NoteSource(SourceKind.BOOK, book.title, page))
    }

    /** (1.86) A book to open on the shelf (from search everything), until the screen shows it. */
    private val _show = MutableStateFlow<String?>(null)
    val show: StateFlow<String?> = _show.asStateFlow()

    fun showBook(id: String) {
        _show.value = id
    }

    fun shown() {
        _show.value = null
    }

    /** (1.85) The Notes page, showing this book's notebook. */
    fun openNotes(book: Book) {
        askInbox.post(LaunchRequest.OpenNotes(noteId = null, notebook = NoteRules.notebookForBook(book.title)))
    }

    val books: StateFlow<List<Book>> = shelf.books

    /** Your own shelves (the default ones aren't in here). */
    val shelves: StateFlow<List<UserShelf>> = shelf.shelves

    private val prefs = context.getSharedPreferences("books", Context.MODE_PRIVATE)

    private val _view = MutableStateFlow(BookView.entries.firstOrNull { it.name == prefs.getString("view", null) } ?: BookView.LIST)
    /** List, small covers or large covers; remembered. */
    val view: StateFlow<BookView> = _view.asStateFlow()

    private val _group = MutableStateFlow(GroupBy.entries.firstOrNull { it.name == prefs.getString("group", null) } ?: GroupBy.AUTHOR)
    val group: StateFlow<GroupBy> = _group.asStateFlow()

    private val _pick = MutableStateFlow<ShelfPick>(ShelfPick.Default(DefaultShelf.ALL))
    /** The shelf the list shows. */
    val pick: StateFlow<ShelfPick> = _pick.asStateFlow()

    fun setView(v: BookView) {
        _view.value = v
        prefs.edit().putString("view", v.name).apply()
    }

    fun setGroup(g: GroupBy) {
        _group.value = g
        prefs.edit().putString("group", g.name).apply()
    }

    fun choose(p: ShelfPick) {
        _pick.value = p
    }

    // --- your shelves ---

    fun createShelf(name: String, addTo: Book? = null) = act {
        val made = shelf.createShelf(name)
        if (addTo != null) shelf.setOnShelf(addTo.id, made.id, true) else _pick.value = ShelfPick.Mine(made.id)
        if (addTo != null) "${addTo.title} is on ${made.name}" else null
    }

    fun renameShelf(s: UserShelf, name: String) = act { shelf.renameShelf(s.id, name); null }

    fun deleteShelf(s: UserShelf) = act {
        shelf.deleteShelf(s.id)
        if ((_pick.value as? ShelfPick.Mine)?.id == s.id) _pick.value = ShelfPick.Default(DefaultShelf.ALL)
        "${s.name} is gone; its books are still on your shelf"
    }

    fun setOnShelf(book: Book, s: UserShelf, on: Boolean) = act { shelf.setOnShelf(book.id, s.id, on); null }

    // --- covers ---

    /** True when the Lobster is set up to take orders (covers come through it). */
    val lobsterReady: Boolean get() = mailbox.isReady

    /**
     * Asks the Lobster for covers for every book that has only a made one (photos you chose and
     * covers from a book's own file stay). Sent as a few orders of up to about 70 books each.
     */
    fun fetchCovers() = act("Asking the Lobster for covers…") {
        if (!mailbox.isReady) return@act "Switch the SlothLobster on first (Settings → SlothLobster). Covers need SlothLobster 1.7."
        val want = shelf.books.value.filter { !it.isPaper && it.cover.isBlank() && !CoverSource.keeps(it.coverSource) }
        if (want.isEmpty()) return@act "Every book has a cover."
        val orders = coverOrders(want, choices = 1)
        orders.forEach { mailbox.send(app.localmind.assistant.data.lobster.OrderKind.COVERS, it, deliver = "books") }
        "Asked the Lobster for ${want.size} covers 🦞 They arrive in batches of 20, a few minutes per batch."
    }

    /**
     * (2.2) A Papers order: the Lobster finds free papers on OpenAlex and/or arXiv and each one
     * arrives in Papers with its card filled in. Needs SlothLobster 1.20.
     */
    fun findPapers(order: String) = act("Sending to the Lobster…") {
        if (!mailbox.isReady) return@act "Switch the SlothLobster on first (Settings → SlothLobster). Papers need SlothLobster 1.20."
        mailbox.send(app.localmind.assistant.data.lobster.OrderKind.PAPERS, order.trim().take(1_000), deliver = "library")
        "Sent to the Lobster 🦞 Papers arrive here one by one as it finds them."
    }

    /** Asks the Lobster for up to three covers to choose from for [book]. */
    fun findCovers(book: Book) = act("Asking the Lobster…") {
        if (!mailbox.isReady) return@act "Switch the SlothLobster on first (Settings → SlothLobster)."
        withContext(Dispatchers.IO) { covers.dropChoices(book.id, 3) }
        shelf.update(book.id) { it.copy(coverChoices = 0) }
        mailbox.send(app.localmind.assistant.data.lobster.OrderKind.COVERS, coverOrders(listOf(book), choices = 3).first(), deliver = "books")
        "Asked the Lobster for covers for ${book.title} 🦞"
    }

    /** The Lobster's candidate files for [book] (1-based), for the cover sheet. */
    fun candidates(book: Book): List<Int> = if (book.coverChoices > 0) (1..book.coverChoices).filter { covers.file(CoverStore.nameFor(book.id, it)) != null } else emptyList()

    fun candidateBitmap(book: Book, choice: Int, widthPx: Int): android.graphics.Bitmap? = covers.load(CoverStore.nameFor(book.id, choice), widthPx)

    fun chooseCandidate(book: Book, choice: Int) = act {
        val name = withContext(Dispatchers.IO) { covers.promote(book.id, choice, book.coverChoices) } ?: return@act "That cover is gone; ask again."
        shelf.update(book.id) { it.copy(cover = name, coverSource = CoverSource.LOBSTER, coverChoices = 0) }
        null
    }

    /** A photo you picked (of your own copy, say): cropped to a book's shape and kept. */
    fun usePhoto(book: Book, uri: Uri) = act("Keeping the photo…") {
        val name = withContext(Dispatchers.IO) { covers.keepPhoto(CoverStore.nameFor(book.id), uri) } ?: return@act "That photo couldn't be read."
        shelf.update(book.id) { it.copy(cover = name, coverSource = CoverSource.PHOTO) }
        null
    }

    /** Back to the made cover (and the Lobster won't replace it on a shelf-wide fetch until you ask). */
    fun useMadeCover(book: Book) = act {
        withContext(Dispatchers.IO) {
            if (book.cover.isNotBlank()) covers.delete(book.cover)
            covers.dropChoices(book.id, 3)
        }
        shelf.update(book.id) { it.copy(cover = "", coverSource = "", coverChoices = 0) }
        null
    }

    /** "SlothBooks covers / choices: n / id<tab>title<tab>author", split to fit an order. */
    private fun coverOrders(books: List<Book>, choices: Int): List<String> {
        val head = "SlothBooks covers\nchoices: $choices\n"
        val out = mutableListOf<String>()
        val sb = StringBuilder(head)
        books.forEach { b ->
            val line = "${b.id.take(SHORT_ID)}\t${clean(b.title, 90)}\t${clean(b.author, 60)}\n"
            if (sb.length + line.length > MAX_ORDER) {
                out += sb.toString()
                sb.setLength(0)
                sb.append(head)
            }
            sb.append(line)
        }
        if (sb.length > head.length) out += sb.toString()
        return out
    }

    private fun clean(s: String, max: Int) = s.replace(Regex("[\\t\\r\\n]+"), " ").trim().take(max)

    /** The kept cover for [book] at about [widthPx] wide, or null for the made one. Blocking: call off the main thread. */
    fun coverBitmap(book: Book, widthPx: Int): android.graphics.Bitmap? =
        book.cover.takeIf { it.isNotBlank() }?.let { covers.load(it, widthPx) }

    val stats: StateFlow<ShelfStats> = shelf.books.map { ShelfStats.of(it, LocalDate.now()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShelfStats.of(emptyList(), LocalDate.now()))

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _busy = MutableStateFlow<String?>(null)
    /** What's being done right now ("Reading your list…"), or null. */
    val busy: StateFlow<String?> = _busy.asStateFlow()

    private val _preview = MutableStateFlow<ShelfImport.Preview?>(null)
    /** A spreadsheet read and waiting for "Bring in". */
    val preview: StateFlow<ShelfImport.Preview?> = _preview.asStateFlow()

    private val _reading = MutableStateFlow<Book?>(null)
    /** A PDF open in the viewer. */
    val reading: StateFlow<Book?> = _reading.asStateFlow()

    /** The book last talked about, for a gist card that doesn't name one. */
    private var lastBookId: String? = null

    init {
        viewModelScope.launch {
            shelf.load()
            indexFiles()
        }
    }

    // --- bringing books in ---

    /** Reads a spreadsheet (.xlsx or .csv) and shows what it would add. */
    fun readSheet(uri: Uri) = act("Reading your list…") {
        val name = files.displayName(uri)
        val rows = withContext(Dispatchers.IO) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Couldn't open $name.")
            check(bytes.size < MAX_SHEET_BYTES) { "$name is too large for a book list." }
            SheetReader.read(bytes, name)
        }
        check(rows.isNotEmpty()) { "No books found in $name: it needs a column called Title." }
        _preview.value = ShelfImport.preview(rows, shelf.books.value, System.currentTimeMillis()) { shelf.newId() }
        null
    }

    fun confirmImport() = act("Bringing in your books…") {
        val p = _preview.value ?: return@act null
        shelf.addAll(p.fresh)
        _preview.value = null
        if (p.fresh.size == 1) "1 book on your shelf 📚" else "${p.fresh.size} books on your shelf 📚"
    }

    fun cancelImport() {
        _preview.value = null
    }

    /** A new book, or an edit to one: the catalogue half. */
    fun save(book: Book) = act {
        val clean = book.copy(title = book.title.trim(), author = book.author.trim())
        if (clean.title.isEmpty()) return@act "A book needs a title."
        val isNew = shelf.books.value.none { it.id == clean.id }
        if (isNew && shelf.books.value.any { it.key == clean.key }) return@act "${clean.title} is already on your shelf."
        shelf.put(clean)
        if (isNew) "${clean.title} is on your shelf" else null
    }

    fun newBook(paper: Boolean = false): Book =
        Book(id = shelf.newId(), kind = if (paper) Kinds.PAPER else Kinds.BOOK, title = "", form = if (paper) "Paper" else "")

    /** A PDF or EPUB picked on the tablet: copied into Documents/SlothBooks and added. */
    fun addFile(uri: Uri, paper: Boolean) = act("Keeping the file…") {
        val book = withContext(Dispatchers.IO) {
            val (saved, name) = files.copyIn(uri, if (paper) PaperFiles.PAPERS else PaperFiles.BOOKS)
            shelf.addFileBlocking(PaperFiles.titleFrom(name), if (paper) Kinds.PAPER else Kinds.BOOK, saved.toString(), name, "", fresh = false)
        }
        indexFiles()
        "Kept in Documents/${PaperFiles.ROOT}/${if (paper) PaperFiles.PAPERS else PaperFiles.BOOKS} · ${book.title}"
    }

    /**
     * (2.1) Keeps several files at once. One already on the shelf (same file name) is skipped;
     * [shelfName] puts them all on one of your shelves (a folder's name).
     */
    fun addFiles(uris: List<Uri>, paper: Boolean, shelfName: String? = null) = act("Keeping ${uris.size} file${if (uris.size == 1) "" else "s"}…") {
        if (uris.isEmpty()) return@act null
        val folder = if (paper) PaperFiles.PAPERS else PaperFiles.BOOKS
        val onShelf = shelfName?.trim()?.takeIf { it.isNotEmpty() }?.let { shelf.createShelf(it) }
        var kept = 0
        var skipped = 0
        val failed = ArrayList<String>()
        for (uri in uris.take(MAX_AT_ONCE)) {
            val name = withContext(Dispatchers.IO) { files.displayName(uri) }
            val there = shelf.books.value.firstOrNull { it.hasFile && it.fileName.equals(name, ignoreCase = true) }
            if (there != null) {
                skipped++
                onShelf?.let { shelf.setOnShelf(there.id, it.id, true) }
                continue
            }
            try {
                val book = withContext(Dispatchers.IO) {
                    val (saved, savedName) = files.copyIn(uri, folder)
                    shelf.addFileBlocking(PaperFiles.titleFrom(savedName), if (paper) Kinds.PAPER else Kinds.BOOK, saved.toString(), savedName, "", fresh = false)
                }
                onShelf?.let { shelf.setOnShelf(book.id, it.id, true) }
                kept++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                failed += name
            }
        }
        indexFiles()
        listOfNotNull(
            "Kept $kept in Documents/${PaperFiles.ROOT}/$folder" + (onShelf?.let { " · on ${it.name}" } ?: ""),
            if (skipped > 0) "$skipped already here" else null,
            if (failed.isNotEmpty()) "couldn't keep ${failed.take(3).joinToString(", ")}${if (failed.size > 3) "…" else ""}" else null,
            if (uris.size > MAX_AT_ONCE) "the first $MAX_AT_ONCE only" else null
        ).joinToString(" · ")
    }

    /**
     * (2.1) Keeps every PDF and EPUB at the top of a folder you picked (not its subfolders), on a
     * shelf named after the folder.
     */
    fun addFolder(tree: Uri, paper: Boolean) = act {
        val (name, found) = withContext(Dispatchers.IO) { files.listFolder(tree) }
        if (found.isEmpty()) return@act "No PDFs or EPUBs at the top of $name."
        addFiles(found, paper, shelfName = name)
        null
    }

    fun delete(book: Book) = act {
        shelf.delete(book.id)
        places.forget(book.id)
        paperMarks.change(book.id) { emptyList() }
        if (book.cover.isNotBlank()) withContext(Dispatchers.IO) { covers.delete(book.cover) }
        "${book.title} is off the shelf" + if (book.hasFile) " (the file stays in Documents/${PaperFiles.ROOT})" else ""
    }

    // --- your half ---

    fun setStatus(book: Book, status: String) = act {
        shelf.update(book.id) { it.withStatus(status, LocalDate.now()) }
        if (status == Status.READ && book.status != Status.READ) "Finished · ${book.title}" else null
    }

    fun setProgress(book: Book, percent: Int, upTo: String) = act {
        shelf.update(book.id) { it.copy(progress = percent.coerceIn(0, 100), upTo = upTo.trim()) }
        null
    }

    fun queue(book: Book, queued: Boolean) = act {
        shelf.queue(book.id, queued)
        if (queued) "Up next · ${book.title}" else null
    }

    fun edit(book: Book, change: (Book) -> Book) = act {
        shelf.update(book.id, edit = change)
        null
    }

    fun seen(book: Book) {
        if (book.fresh) edit(book) { it.copy(fresh = false) }
    }

    fun clearGist(book: Book) = edit(book) { it.copy(gist = null) }

    /** Your own gist, typed on the card. */
    fun saveOwnGist(book: Book, thesis: String) = edit(book) {
        it.copy(gist = Gist(thesis.trim(), it.gist?.claims.orEmpty(), it.gist?.pushback.orEmpty(), GistSource.YOU, System.currentTimeMillis(),
            // The claims and pushback stay, so their mark does too.
            outside = it.gist?.outside == true))
    }

    /**
     * Saves the gist card in a Librarian reply to the book it names. Returns what happened, for
     * the chat to show. (2.95.10) [outside]: the reply's chat held outside text; the gist keeps that mark.
     */
    suspend fun saveGistFrom(reply: String, outside: Boolean): String {
        shelf.load()
        val parsed = GistCard.parse(reply, System.currentTimeMillis()) ?: return "There's no gist card in that reply."
        val last = shelf.books.value.firstOrNull { it.id == lastBookId }
        val book = GistCard.find(parsed.book, shelf.books.value, fallback = last.takeIf { parsed.book.isBlank() })
            ?: return "Couldn't find \"${parsed.book}\" on your shelf."
        // A chat answers from the model's general knowledge, whatever the shelf holds.
        shelf.saveGist(book.id, parsed.gist.copy(source = GistSource.GENERAL, outside = outside), parsed.recall)
        return "Gist saved to ${book.title}'s card"
    }

    // --- the Librarian ---

    /**
     * Opens a chat about [book], its card attached. (2.1) [personaId] answers (the Librarian
     * unless you picked someone else), and [send] sends [prompt] at once.
     */
    fun talk(book: Book, prompt: String = "", personaId: String = BuiltInPersonas.LIBRARIAN.id, send: Boolean = false) {
        lastBookId = book.id
        val text = LibrarianContext.forBook(book, shelf.books.value)
        askInbox.post(
            LaunchRequest.Shared(
                prompt = prompt,
                document = attachments.textDocument("${book.title} · your card", text,
                    own = !LibrarianContext.bookIsOutside(book, shelf.books.value)),
                personaId = personaId,
                send = send
            )
        )
    }

    fun draftGist(book: Book) = talk(book, LibrarianContext.gistPrompt(book))

    /** (2.1) The words "Quiz me" asks with. */
    fun quizPrompt(book: Book): String =
        "Quiz me on ${book.title}: one question at a time, starting with my recall questions if there are any. Wait for my answer each time."

    fun quizMe(book: Book) = talk(book, quizPrompt(book))

    /** The whole shelf, for "what should I read next?". (2.1) With whoever you pick; [send] sends it at once. */
    fun askShelf(prompt: String = NEXT_PROMPT, personaId: String = BuiltInPersonas.LIBRARIAN.id, send: Boolean = false) {
        askInbox.post(
            LaunchRequest.Shared(
                prompt = prompt,
                document = attachments.textDocument("Your shelf", LibrarianContext.forShelf(shelf.books.value, LocalDate.now()),
                    own = !LibrarianContext.shelfIsOutside(shelf.books.value, LocalDate.now())),
                personaId = personaId,
                send = send
            )
        )
    }

    // --- files ---

    fun open(book: Book) {
        seen(book)
        if (!files.exists(book.file)) {
            _message.value = "${book.fileName.ifBlank { book.title }} isn't in Documents/${PaperFiles.ROOT} any more."
            return
        }
        openings++
        _reading.value = book
    }

    /** (3.1) Goes up each time a paper is opened: one that's open already starts again, at the page it's opened at. */
    var openings = 0
        private set

    /** (3.0) The page a passage was found on, for the viewer to open at; your own place otherwise. */
    private var found: Pair<String, Int>? = null

    /** (3.0) Opens the file [doc] was read from, at the page that holds passage [id]. False when it isn't a PDF on your shelf. */
    fun openPassage(doc: Long, id: Long): Boolean {
        val book = shelf.books.value.firstOrNull { it.libraryId == doc } ?: return false
        if (!book.hasFile || book.fileName.endsWith(".epub", ignoreCase = true) || !files.exists(book.file)) return false
        viewModelScope.launch {
            found = runCatching {
                library.passageOf(id)?.let { p -> book.id to attachments.pageHolding(Uri.parse(book.file), p.text, p.far) }
            }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            open(book)
        }
        return true
    }

    /** (3.1) Opens the paper [id] at [page] (from 0), where a note quoted it. False when it isn't a PDF on your shelf any more. */
    fun openAt(id: String, page: Int?): Boolean {
        val book = shelf.books.value.firstOrNull { it.id == id } ?: return false
        if (!book.hasFile || book.fileName.endsWith(".epub", ignoreCase = true) || !files.exists(book.file)) return false
        found = page?.let { id to it }
        open(book)
        return true
    }

    fun closeViewer() {
        found = null
        _reading.value = null
    }

    /** Files on the shelf whose text isn't in the Library yet: indexed one at a time, quietly. Covers come from the files too. */
    private suspend fun indexFiles() {
        for (b in shelf.books.value.filter { it.hasFile && it.cover.isBlank() && it.coverSource.isBlank() }) {
            val epub = b.fileName.endsWith(".epub", ignoreCase = true)
            val made = withContext(Dispatchers.IO) {
                val name = CoverStore.nameFor(b.id)
                if (epub) covers.fromEpub(name, Uri.parse(b.file)) else covers.fromPdf(name, Uri.parse(b.file))
            }
            // A file with no usable first page or cover keeps the made one, and isn't tried again.
            shelf.update(b.id) { it.copy(cover = made.orEmpty(), coverSource = if (made == null) "none" else if (epub) CoverSource.EPUB else CoverSource.PDF) }
        }
        for (b in shelf.books.value.filter { it.hasFile && it.libraryId == null }) {
            try {
                val item = library.addDocument(Uri.parse(b.file))
                shelf.update(b.id) { it.copy(libraryId = item.id) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // A scan with no text, or a file that's gone: the card still works without it.
                shelf.update(b.id) { it.copy(libraryId = NOT_INDEXED) }
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun act(working: String? = null, block: suspend () -> String?) {
        viewModelScope.launch {
            if (working != null) _busy.value = working
            try {
                block()?.let { _message.value = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _message.value = e.message?.takeIf { it.isNotBlank() } ?: "That didn't work."
            } finally {
                if (working != null) _busy.value = null
            }
        }
    }

    companion object {
        private const val MAX_SHEET_BYTES = 30 * 1024 * 1024
        /** Book ids are UUIDs: their first 12 characters are plenty to tell a shelf's books apart. */
        private const val SHORT_ID = 12
        /** An order's text is cut at 4,000 characters; stay under it. */
        private const val MAX_ORDER = 3_800
        /** Marks a file the Library couldn't read, so it isn't tried on every visit. */
        const val NOT_INDEXED = -1L
        /** (2.1) Files kept in one go. */
        private const val MAX_AT_ONCE = 200
        /** (2.1) Papers under "Continue reading". */
        private const val CONTINUE = 3
        /** What asking about the shelf starts from. */
        const val NEXT_PROMPT = "What should I read next from my shelf, and why?"
    }
}
