package app.slothlobster.jobs

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * (1.15) Model orders: which GGUF files to bring from Hugging Face, and what Hugging Face says
 * they are. Only huggingface.co is ever asked, by repository and file name; a link in an order is
 * read for those two and nothing else.
 */
object ModelFetch {

    /** What an order asks for: a repository, and a model file and a vision file (either may be missing). */
    /** (1.42) [revision]: the commit to fetch at (40 hex), when the order names one (a newer-file notice's Fetch it). */
    data class Ask(val repo: String, val file: String?, val vision: String?, val revision: String? = null)

    /** (1.42) A commit on Hugging Face: its id, who made it, when (ISO date as given), and its title. */
    @Serializable
    data class Commit(val id: String, val by: String = "", val at: String = "", val title: String = "")

    /** A file Hugging Face lists, with the SHA-256 it publishes (its LFS id). */
    data class Entry(val path: String, val size: Long, val sha256: String?)

    /** What SlothLlama is sent: model.json in a "model" catch (and "model-list" for a listing). */
    @Serializable
    data class Ready(val repo: String, val files: List<ReadyFile>, val commit: String = "")

    @Serializable
    data class ReadyFile(val name: String, val path: String, val size: Long, val sha256: String, val role: String)

    @Serializable
    data class Listing(val repo: String, val files: List<ListedFile>)

    @Serializable
    data class ListedFile(val path: String, val size: Long, val vision: Boolean)

    const val MODEL = "model"
    const val VISION = "vision"
    /** The biggest file brought (a 32B model at Q8 is about 35 GB). */
    const val MAX_BYTES = 40L * 1024 * 1024 * 1024

    private val REPO = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,95}/[A-Za-z0-9][A-Za-z0-9._-]{0,95}$")
    private val PATH = Regex("^[A-Za-z0-9._-]{1,160}(/[A-Za-z0-9._-]{1,160}){0,3}$")
    private val json = Json { ignoreUnknownKeys = true }

    fun validRepo(repo: String) = REPO.matches(repo) && ".." !in repo
    fun validPath(path: String) = PATH.matches(path) && path.split('/').none { it == "." || it == ".." } && path.endsWith(".gguf", ignoreCase = true) &&
        !SPLIT.containsMatchIn(path)

    /** A model split into parts (-00001-of-00003.gguf): one file isn't a model, so these aren't fetched or listed. */
    private val SPLIT = Regex("-\\d{5}-of-\\d{5}\\.gguf$", RegexOption.IGNORE_CASE)

    /** The name a file gets in the mailbox: its last part, which [validPath] keeps plain. */
    fun localName(path: String): String = path.substringAfterLast('/')

    /**
     * An order's text: JSON {"repo", "file", "vision"}, or "owner/repo [file.gguf] [mmproj.gguf]",
     * or a huggingface.co link to a repository or a file. Null when it names no valid repository
     * (or a file that isn't a plain .gguf path).
     */
    fun parse(text: String): Ask? {
        val t = text.trim()
        val ask = if (t.startsWith("{")) {
            val o = runCatching { json.parseToJsonElement(t) as JsonObject }.getOrNull() ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            Ask(s("repo") ?: return null, s("file"), s("vision"), s("revision"))
        } else {
            val words = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val first = words.firstOrNull() ?: return null
            val link = Regex("^https://(?:www\\.)?huggingface\\.co/([^/?#]+/[^/?#]+)(?:/(?:blob|resolve)/main/([^?#]+))?/?(?:[?#].*)?$").find(first)
            if (link != null) Ask(link.groupValues[1], link.groupValues[2].ifEmpty { null } ?: words.getOrNull(1), words.getOrNull(if (link.groupValues[2].isEmpty()) 2 else 1))
            else Ask(first, words.getOrNull(1), words.getOrNull(2))
        }
        if (!validRepo(ask.repo)) return null
        if (ask.file != null && !validPath(ask.file)) return null
        if (ask.vision != null && !validPath(ask.vision)) return null
        if (ask.file != null && ask.vision != null && localName(ask.file) == localName(ask.vision)) return null
        if (ask.revision != null && !validRevision(ask.revision)) return null
        return ask
    }

    /** Hugging Face and its download hosts (a file link redirects to its CDN), and nothing else. */
    fun isHuggingFace(host: String): Boolean {
        val h = host.lowercase()
        return h == "huggingface.co" || h.endsWith(".huggingface.co") || h == "hf.co" || h.endsWith(".hf.co")
    }

    /** (1.42) "main", or a full commit id: nothing else is put in a URL. */
    fun validRevision(rev: String) = rev == "main" || COMMIT.matches(rev)
    private val COMMIT = Regex("^[0-9a-f]{40}$")

    /**
     * (1.42) The file list and the files are read at one commit, so what was checked is what's
     * fetched: a repository changed in between can't swap a file under the order.
     */
    fun treeUrl(repo: String, rev: String = "main") = "https://huggingface.co/api/models/$repo/tree/${rev.takeIf(::validRevision) ?: "main"}?recursive=true"
    fun fileUrl(repo: String, path: String, rev: String = "main") = "https://huggingface.co/$repo/resolve/${rev.takeIf(::validRevision) ?: "main"}/$path"
    /** (1.42) The repository's latest commits on main, newest first. */
    fun commitsUrl(repo: String) = "https://huggingface.co/api/models/$repo/commits/main"

    /** (1.42) The newest commit in a commits answer, its text fields cut short and kept to plain characters; null if there's none. */
    fun parseLatestCommit(body: String): Commit? {
        val list = runCatching { json.parseToJsonElement(body) as JsonArray }.getOrNull() ?: return null
        val o = list.firstOrNull() as? JsonObject ?: return null
        val id = (o["id"] as? JsonPrimitive)?.contentOrNull?.lowercase()?.takeIf { COMMIT.matches(it) } ?: return null
        fun plain(s: String?, max: Int) = s.orEmpty().replace(Regex("[\\p{Cntrl}\\p{Cf}]+"), " ").replace(Regex("\\s+"), " ").trim().take(max)
        val by = (o["authors"] as? JsonArray)?.mapNotNull { a -> ((a as? JsonObject)?.get("user") as? JsonPrimitive)?.contentOrNull }
            ?.joinToString(", ")
        val at = (o["date"] as? JsonPrimitive)?.contentOrNull?.takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}[T ][0-9:.]+Z?$").matches(it) }
        return Commit(id, plain(by, 80), at.orEmpty(), plain((o["title"] as? JsonPrimitive)?.contentOrNull, 120))
    }

    /** Hugging Face's file list (the tree API): files only, with the LFS SHA-256 where there is one. */
    fun parseTree(body: String): List<Entry> {
        val list = runCatching { json.parseToJsonElement(body) as JsonArray }.getOrNull() ?: return emptyList()
        return list.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            if ((o["type"] as? JsonPrimitive)?.contentOrNull != "file") return@mapNotNull null
            val path = (o["path"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            val lfs = o["lfs"] as? JsonObject
            val sha = (lfs?.get("oid") as? JsonPrimitive)?.contentOrNull?.lowercase()?.takeIf { Regex("^[0-9a-f]{64}$").matches(it) }
            val size = (lfs?.get("size") as? JsonPrimitive)?.longOrNull ?: (o["size"] as? JsonPrimitive)?.longOrNull ?: 0L
            Entry(path, size, sha)
        }
    }

    /** The .gguf files worth listing: models first by size, vision files marked. Split models are left out. */
    fun ggufs(entries: List<Entry>): List<ListedFile> =
        entries.filter { validPath(it.path) }
            .map { ListedFile(it.path, it.size, "mmproj" in it.path.lowercase()) }
            .sortedWith(compareBy({ it.vision }, { it.size }))
            .take(80)

    fun encode(ready: Ready): String = json.encodeToString(Ready.serializer(), ready)
    fun encode(listing: Listing): String = json.encodeToString(Listing.serializer(), listing)

    /** "2.1 / 4.6 GB". */
    fun progress(done: Long, total: Long): String {
        fun gb(b: Long) = "%.1f".format(java.util.Locale.ROOT, b / 1_073_741_824.0)
        return if (total > 0) "${gb(done)} / ${gb(total)} GB" else "${gb(done)} GB"
    }
}
