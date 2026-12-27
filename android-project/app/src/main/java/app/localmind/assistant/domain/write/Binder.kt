package app.localmind.assistant.domain.write

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * (2.74) Writing: long drafts (manifestos, essays, books) in projects. A project's **binder** is a
 * tree of folders and documents under three fixed folders: **Draft** (what's counted and
 * exported), **Notes** and **Research** (for you). A document's text lives in its own file
 * (Markdown); the project's file (this) holds the tree, the titles, each document's word count
 * and when it last changed. Deleted items wait in [Project.trash] for [TRASH_DAYS].
 */
@Serializable
data class BinderNode(
    val id: String,
    /** "folder" or "doc". */
    val kind: String,
    val title: String,
    val children: List<BinderNode> = emptyList(),
    val words: Int = 0,
    val updatedAt: Long = 0,
    /** A line or two on what it's for (the inspector's "Its notes"). */
    val synopsis: String = "",
    /** (2.75) Words this document is aiming for; 0 for none. */
    val target: Int = 0,
    /** (2.81) When it was jotted (from the bubble or Notes), or 0 for a document made here. */
    val jotted: Long = 0,
    /** (2.81) A jot not opened yet. */
    val fresh: Boolean = false,
    /** (2.81) Where the jot came from: [Jots.FROM_BUBBLE] or [Jots.FROM_NOTES]. */
    val from: String = "",
    /** (2.81) Some of its words came from outside (a quote, a page, a photo). */
    val outside: Boolean = false
) {
    val isFolder: Boolean get() = kind == FOLDER
    val isDocument: Boolean get() = kind == DOC

    companion object {
        const val FOLDER = "folder"
        const val DOC = "doc"
    }
}

/** Something deleted: the item (with what's inside it), where it was, and when. */
@Serializable
data class Trashed(val node: BinderNode, val from: String, val at: Long)

@Serializable
data class Project(
    val format: String = Binder.FORMAT,
    val v: Int = 1,
    val id: String,
    val title: String,
    /** The shape it started from: blank, manifesto, nonfiction, novel. */
    val shape: String = "blank",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    /** Kept out of the model and the library (the only setting so far: nothing reaches them yet). */
    val private: Boolean = true,
    /** Draft, Notes and Research, in that order. */
    val roots: List<BinderNode>,
    val trash: List<Trashed> = emptyList(),
    /** Set when the whole project is deleted: it's kept, hidden, for [Binder.TRASH_DAYS]. */
    val deletedAt: Long = 0,
    /** (2.75) What it's aiming for: words, a date, the days you write, today's goal. */
    val targets: Targets = Targets(),
    /** (2.75) Today's writing: the words it changed by and its goal. */
    val session: Session? = null,
    /** (2.78) How it compiles to Word, EPUB and PDF. */
    val compile: CompileSettings = CompileSettings()
) {
    val draft: BinderNode get() = roots.first { it.id == Binder.DRAFT }
}

/** A starting shape for a new project: the folders and documents it begins with. */
enum class Shape(val id: String, val label: String, val blurb: String) {
    BLANK("blank", "Blank", "Draft, Notes, Research"),
    MANIFESTO("manifesto", "Manifesto", "Preamble, Principles, Demands, Close"),
    NONFICTION("nonfiction", "Non-fiction", "Proposal, Outline, Chapters, Research"),
    NOVEL("novel", "Novel", "Characters, Places, Parts and scenes");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: BLANK
    }
}

object Binder {
    const val FORMAT = "slothwrite-project"
    const val DRAFT = "draft"
    const val NOTES = "notes"
    const val RESEARCH = "research"
    val ROOTS = listOf(DRAFT, NOTES, RESEARCH)
    const val TRASH_DAYS = 30
    const val MAX_NODES = 5_000
    const val MAX_DEPTH = 12
    const val MAX_TITLE = 200
    const val MAX_SYNOPSIS = 2_000
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    private val ID = Regex("^[A-Za-z0-9_-]{1,64}$")

    fun validId(id: String?): String? = id?.takeIf { ID.matches(it) }

    fun cleanTitle(t: String): String = t.filter { !it.isISOControl() }.trim().take(MAX_TITLE)

    private fun folder(id: String, title: String, vararg kids: BinderNode) = BinderNode(id, BinderNode.FOLDER, title, kids.toList())

    private fun doc(id: String, title: String) = BinderNode(id, BinderNode.DOC, title)

    /** A new project in [shape]; [ids] gives each starting item an id. */
    fun create(id: String, title: String, shape: Shape, now: Long, ids: () -> String): Project {
        val draftKids: List<BinderNode> = when (shape) {
            Shape.BLANK -> listOf(doc(ids(), "Untitled"))
            Shape.MANIFESTO -> listOf(
                doc(ids(), "Preamble"),
                folder(ids(), "Principles", doc(ids(), "1. ")),
                folder(ids(), "Demands", doc(ids(), "1. ")),
                doc(ids(), "Close")
            )
            Shape.NONFICTION -> listOf(
                folder(ids(), "Chapter 1", doc(ids(), "Opening")),
                folder(ids(), "Chapter 2", doc(ids(), "Opening"))
            )
            Shape.NOVEL -> listOf(
                folder(ids(), "Part one", folder(ids(), "Chapter 1", doc(ids(), "Scene 1")))
            )
        }
        val notesKids: List<BinderNode> = when (shape) {
            Shape.NONFICTION -> listOf(doc(ids(), "Proposal"), doc(ids(), "Outline"))
            Shape.NOVEL -> listOf(folder(ids(), "Characters"), folder(ids(), "Places"))
            Shape.MANIFESTO -> listOf(doc(ids(), "What this is for"))
            Shape.BLANK -> emptyList()
        }
        return Project(
            id = id, title = cleanTitle(title).ifEmpty { "Untitled project" }, shape = shape.id, createdAt = now, updatedAt = now,
            roots = listOf(
                BinderNode(DRAFT, BinderNode.FOLDER, "Draft", draftKids),
                BinderNode(NOTES, BinderNode.FOLDER, "Notes", notesKids),
                BinderNode(RESEARCH, BinderNode.FOLDER, "Research")
            )
        )
    }

    // --- finding --------------------------------------------------------------------------------

    fun find(p: Project, id: String): BinderNode? = p.roots.firstNotNullOfOrNull { find(it, id) }

    private fun find(n: BinderNode, id: String): BinderNode? = if (n.id == id) n else n.children.firstNotNullOfOrNull { find(it, id) }

    /** The folder [id] sits in, or null for a root (or an id not there). */
    fun parentOf(p: Project, id: String): BinderNode? = p.roots.firstNotNullOfOrNull { parentIn(it, id) }

    private fun parentIn(n: BinderNode, id: String): BinderNode? =
        if (n.children.any { it.id == id }) n else n.children.firstNotNullOfOrNull { parentIn(it, id) }

    /** The items from the root down to [id], itself included ("Draft › Principles › 2. Languages"); empty if it isn't there. */
    fun path(p: Project, id: String): List<BinderNode> {
        val out = ArrayList<BinderNode>()
        fun walk(n: BinderNode): Boolean {
            out += n
            if (n.id == id) return true
            for (c in n.children) if (walk(c)) return true
            out.removeAt(out.lastIndex)
            return false
        }
        p.roots.forEach { if (walk(it)) return out }
        return emptyList()
    }

    fun isRoot(id: String) = id in ROOTS

    /** Every document id under [n] (itself included). */
    fun documents(n: BinderNode): List<String> = if (n.isDocument) listOf(n.id) + n.children.flatMap(::documents) else n.children.flatMap(::documents)

    fun count(n: BinderNode): Int = 1 + n.children.sumOf(::count)

    fun words(n: BinderNode): Int = n.words + n.children.sumOf(::words)

    /** The words that count: the Draft's. */
    fun draftWords(p: Project): Int = words(p.draft)

    /** A row of the binder as shown: the item, how deep, and whether it has anything inside. */
    data class Row(val node: BinderNode, val depth: Int, val open: Boolean)

    /** The binder as rows, folders open only when [open] holds their id (the roots always are listed). */
    fun rows(p: Project, open: Set<String>): List<Row> {
        val out = ArrayList<Row>()
        fun walk(n: BinderNode, depth: Int) {
            val isOpen = n.id in open
            out += Row(n, depth, isOpen)
            if (isOpen) n.children.forEach { walk(it, depth + 1) }
        }
        p.roots.forEach { walk(it, 0) }
        return out
    }

    // --- changing -------------------------------------------------------------------------------

    private fun map(p: Project, now: Long, change: (List<BinderNode>) -> List<BinderNode>): Project =
        p.copy(roots = change(p.roots), updatedAt = now)

    /** Every node, [change]d where it's [id]. */
    private fun edit(nodes: List<BinderNode>, id: String, change: (BinderNode) -> BinderNode): List<BinderNode> =
        nodes.map { n -> if (n.id == id) change(n) else n.copy(children = edit(n.children, id, change)) }

    /** [node] put in [into] at [at] (or the end). */
    private fun insert(nodes: List<BinderNode>, into: String, node: BinderNode, at: Int = -1): List<BinderNode> =
        edit(nodes, into) { f ->
            val kids = f.children.toMutableList()
            if (at in 0..kids.size) kids.add(at, node) else kids.add(node)
            f.copy(children = kids)
        }

    private fun remove(nodes: List<BinderNode>, id: String): List<BinderNode> =
        nodes.filter { it.id != id }.map { it.copy(children = remove(it.children, id)) }

    private fun depthOf(p: Project, id: String): Int = path(p, id).size - 1

    private fun height(n: BinderNode): Int = 1 + (n.children.maxOfOrNull(::height) ?: 0)

    /**
     * A new [kind] item next to [near]: inside it at the end when it's a folder, else just after
     * it. Null when the binder is full or it would be too deep.
     */
    fun add(p: Project, near: String, kind: String, id: String, title: String, now: Long): Project? {
        if (validId(id) == null || find(p, id) != null || p.roots.sumOf(::count) >= MAX_NODES) return null
        val target = find(p, near) ?: p.draft
        val node = BinderNode(id, kind, cleanTitle(title).ifEmpty { if (kind == BinderNode.FOLDER) "New folder" else "Untitled" }, updatedAt = now)
        return if (target.isFolder) {
            if (depthOf(p, target.id) + 1 > MAX_DEPTH) return null
            map(p, now) { insert(it, target.id, node) }
        } else {
            val parent = parentOf(p, target.id) ?: return null
            if (depthOf(p, parent.id) + 1 > MAX_DEPTH) return null
            val at = parent.children.indexOfFirst { it.id == target.id } + 1
            map(p, now) { insert(it, parent.id, node, at) }
        }
    }

    fun rename(p: Project, id: String, title: String, now: Long): Project {
        val t = cleanTitle(title)
        if (t.isEmpty() || find(p, id) == null) return p
        return map(p, now) { edit(it, id) { n -> n.copy(title = t) } }
    }

    fun setSynopsis(p: Project, id: String, text: String, now: Long): Project =
        map(p, now) { edit(it, id) { n -> n.copy(synopsis = text.take(MAX_SYNOPSIS)) } }

    /** (2.75) A document's own target in words (0 for none). */
    fun setTarget(p: Project, id: String, words: Int, now: Long): Project {
        if (find(p, id)?.isDocument != true) return p
        return map(p, now) { edit(it, id) { n -> n.copy(target = words.coerceIn(0, Pace.MAX_WORDS)) } }
    }

    /** (2.75) The project's targets, each value kept sensible. */
    fun setTargets(p: Project, t: Targets, now: Long): Project {
        val clean = Pace.clean(t)
        val next = p.copy(targets = clean, updatedAt = now)
        // Today's goal follows the change (worked out from where the day began).
        val s = p.session ?: return next
        val goal = Pace.goal(clean, counted(next) - s.written, s.day)
        return next.copy(session = s.copy(goal = goal, reached = goal > 0 && s.written >= goal))
    }

    /**
     * (2.81) A jot ([id], [title]) put at the top of the Notes folder, new until it's opened.
     * Null when the binder is full.
     */
    fun jot(p: Project, id: String, title: String, now: Long, from: String, outside: Boolean): Project? {
        if (validId(id) == null || find(p, id) != null || p.roots.sumOf(::count) >= MAX_NODES) return null
        val node = BinderNode(
            id, BinderNode.DOC, cleanTitle(title).ifEmpty { "Jot" }, updatedAt = now,
            jotted = now, fresh = true, from = from.takeIf { it in Jots.FROMS } ?: "", outside = outside
        )
        return map(p, now) { insert(it, NOTES, node, 0) }
    }

    /** (2.81) The jot [id] opened: it isn't new any more. */
    fun seen(p: Project, id: String): Project {
        if (find(p, id)?.fresh != true) return p
        return p.copy(roots = edit(p.roots, id) { it.copy(fresh = false) })
    }

    /** (2.81) Jots not opened yet. */
    fun freshJots(p: Project): Int = p.roots.sumOf { countFresh(it) }

    private fun countFresh(n: BinderNode): Int = (if (n.fresh) 1 else 0) + n.children.sumOf(::countFresh)

    /** (2.78) How the project compiles, each value kept sensible. */
    fun setCompile(p: Project, s: CompileSettings, now: Long): Project = p.copy(compile = Books.clean(s), updatedAt = now)

    /** (2.75) The root (Draft, Notes or Research) [id] is under. */
    fun rootOf(p: Project, id: String): String? = path(p, id).firstOrNull()?.id

    /** (2.75) The words the targets count: the Draft's, or every folder's if you chose so. */
    fun counted(p: Project): Int = if (p.targets.draftOnly) draftWords(p) else p.roots.sumOf(::words)

    /** (2.75) Today's words (the change since the day began, so cuts count too) and today's goal (0 for none). */
    data class Today(val written: Int, val goal: Int)

    fun today(p: Project, day: Long): Today {
        val s = p.session?.takeIf { it.day == day }
        return Today(s?.written ?: 0, s?.goal ?: Pace.goal(p.targets, counted(p), day))
    }

    /**
     * A document's words counted after its text changed, and today's session moved on by the
     * change when it's in what's counted. A new [day] starts a new session, its goal set then.
     */
    fun saved(p: Project, id: String, words: Int, now: Long, day: Long = -1): Project {
        val before = find(p, id)?.takeIf { it.isDocument }?.words ?: return p
        val w = words.coerceAtLeast(0)
        val next = map(p, now) { edit(it, id) { n -> n.copy(words = w, updatedAt = now) } }
        if (day < 0 || w == before || (p.targets.draftOnly && rootOf(p, id) != DRAFT)) return next
        val s = p.session?.takeIf { it.day == day } ?: Session(day, 0, Pace.goal(p.targets, counted(p), day))
        val written = (s.written + w - before).coerceIn(-Pace.MAX_WORDS, Pace.MAX_WORDS)
        return next.copy(session = s.copy(written = written, reached = s.reached || (s.goal > 0 && written >= s.goal)))
    }

    /** [id] moved [by] places among its folder's items (up is -1). */
    fun move(p: Project, id: String, by: Int, now: Long): Project {
        val parent = parentOf(p, id) ?: return p
        val i = parent.children.indexOfFirst { it.id == id }
        val to = (i + by).coerceIn(0, parent.children.lastIndex)
        if (i < 0 || i == to) return p
        return map(p, now) { edit(it, parent.id) { f -> f.copy(children = f.children.toMutableList().apply { add(to, removeAt(i)) }) } }
    }

    /** [id] into the folder just above it, at its end (nothing happens when the item above isn't a folder). */
    fun indent(p: Project, id: String, now: Long): Project {
        val parent = parentOf(p, id) ?: return p
        val i = parent.children.indexOfFirst { it.id == id }
        val above = parent.children.getOrNull(i - 1)?.takeIf { it.isFolder } ?: return p
        return moveInto(p, id, above.id, now) ?: p
    }

    /** [id] out of its folder, just after it (not out of a root). */
    fun outdent(p: Project, id: String, now: Long): Project {
        val parent = parentOf(p, id) ?: return p
        if (isRoot(parent.id)) return p
        val grand = parentOf(p, parent.id) ?: return p
        val node = find(p, id) ?: return p
        val at = grand.children.indexOfFirst { it.id == parent.id } + 1
        return map(p, now) { insert(remove(it, id), grand.id, node, at) }
    }

    /** [id] into [folder], at its end: not into itself or what's inside it, and not too deep. */
    fun moveInto(p: Project, id: String, folder: String, now: Long): Project? {
        if (isRoot(id)) return null
        val node = find(p, id) ?: return null
        val target = find(p, folder)?.takeIf { it.isFolder } ?: return null
        if (find(node, folder) != null) return null
        if (depthOf(p, folder) + height(node) > MAX_DEPTH) return null
        return map(p, now) { insert(remove(it, id), folder, node) }
    }

    /** The folders [id] could move into (not itself, nor inside it), as rows with their depth. */
    fun foldersFor(p: Project, id: String): List<Row> {
        val node = find(p, id)
        return rows(p, allFolders(p)).filter { it.node.isFolder && (node == null || find(node, it.node.id) == null) }
    }

    private fun allFolders(p: Project): Set<String> {
        val out = HashSet<String>()
        fun walk(n: BinderNode) { if (n.isFolder) { out += n.id; n.children.forEach(::walk) } }
        p.roots.forEach(::walk)
        return out
    }

    /** [id] and what's inside it to the trash (roots stay). */
    fun trash(p: Project, id: String, now: Long): Project {
        if (isRoot(id)) return p
        val node = find(p, id) ?: return p
        val from = parentOf(p, id)?.id ?: DRAFT
        return map(p, now) { remove(it, id) }.copy(trash = p.trash + Trashed(node, from, now))
    }

    /** Back where it was (or into Draft, if that folder has gone too). */
    fun restore(p: Project, id: String, now: Long): Project {
        val t = p.trash.firstOrNull { it.node.id == id } ?: return p
        val into = find(p, t.from)?.takeIf { it.isFolder }?.id ?: DRAFT
        return map(p, now) { insert(it, into, t.node) }.copy(trash = p.trash - t)
    }

    /** The project without trash older than [TRASH_DAYS], and the documents whose files can go. */
    fun purge(p: Project, now: Long): Pair<Project, List<String>> {
        val (old, keep) = p.trash.partition { now - it.at > TRASH_DAYS * DAY_MS }
        if (old.isEmpty()) return p to emptyList()
        return p.copy(trash = keep) to old.flatMap { documents(it.node) }
    }

    /** Every document id the project holds, binder and trash. */
    fun allDocuments(p: Project): Set<String> = (p.roots.flatMap(::documents) + p.trash.flatMap { documents(it.node) }).toSet()

    // --- the file -------------------------------------------------------------------------------

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(p: Project): String = json.encodeToString(Project.serializer(), p)

    /**
     * A project file read back with everything checked: the format, ids plain and once only, the
     * three roots, kinds, depth and size, titles cleaned. Null if it isn't a sensible project.
     */
    fun decode(text: String): Project? {
        val p = runCatching { json.decodeFromString(Project.serializer(), text) }.getOrNull() ?: return null
        if (p.format != FORMAT || p.v > 1 || validId(p.id) == null) return null
        if (p.roots.map { it.id } != ROOTS || p.roots.any { !it.isFolder }) return null
        val seen = HashSet<String>()
        fun ok(n: BinderNode, depth: Int): Boolean =
            depth <= MAX_DEPTH && validId(n.id) != null && seen.add(n.id) && (n.isFolder || n.isDocument) &&
                (n.isFolder || n.children.isEmpty()) && n.children.all { ok(it, depth + 1) }
        if (!p.roots.all { ok(it, 0) } || !p.trash.all { ok(it.node, 1) } || seen.size > MAX_NODES) return null
        fun clean(n: BinderNode): BinderNode = n.copy(
            title = cleanTitle(n.title).ifEmpty { "Untitled" }, words = n.words.coerceAtLeast(0),
            synopsis = n.synopsis.take(MAX_SYNOPSIS), target = n.target.coerceIn(0, Pace.MAX_WORDS), children = n.children.map(::clean),
            jotted = n.jotted.coerceAtLeast(0), from = n.from.takeIf { it in Jots.FROMS } ?: "", fresh = n.fresh && n.isDocument
        )
        return p.copy(
            title = cleanTitle(p.title).ifEmpty { "Untitled project" },
            roots = p.roots.map(::clean),
            trash = p.trash.map { it.copy(node = clean(it.node), from = validId(it.from) ?: DRAFT) },
            targets = Pace.clean(p.targets),
            compile = Books.clean(p.compile),
            session = p.session?.let { s ->
                s.copy(written = s.written.coerceIn(-Pace.MAX_WORDS, Pace.MAX_WORDS), goal = s.goal.coerceIn(0, Pace.MAX_WORDS))
            }
        )
    }
}
