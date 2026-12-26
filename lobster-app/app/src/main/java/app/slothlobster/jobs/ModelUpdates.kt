package app.slothlobster.jobs

/**
 * (1.40) Whether a model the Lobster brought has something newer on Hugging Face: the same file
 * uploaded again (another SHA-256: a fixed quantisation, say), or new model files in the same
 * repository. It only tells you: nothing is downloaded until you ask for it, and a download is
 * checked against the SHA-256 Hugging Face publishes, as every model order is.
 */
object ModelUpdates {
    /** A model the Lobster brought: its repository, file and SHA-256, and the files the repository had then. */
    @kotlinx.serialization.Serializable
    data class Brought(val repo: String, val path: String, val sha256: String, val seen: Set<String> = emptySet(), val commit: String = "")

    @kotlinx.serialization.Serializable
    enum class Kind { CHANGED, NEW }

    /** [yours]: the file you have from that repository. */
    @kotlinx.serialization.Serializable
    data class Update(
        val repo: String, val path: String, val kind: Kind, val size: Long, val sha256: String?, val yours: String = "",
        /** (1.42) The commit it's in, and who made it, when, and its title: shown on the card before you approve. */
        val commit: String = "", val by: String = "", val at: String = "", val title: String = ""
    )

    /** model-update.json in a "model-update" catch. */
    @kotlinx.serialization.Serializable
    data class Notice(val checked: Long, val updates: List<Update>)

    const val CHECK_EVERY_MS = 7L * 24 * 60 * 60 * 1000
    const val MAX_REPOS = 8
    const val MAX_NOTICED = 200
    const val FILE_NAME = "model-update.json"

    private val json = kotlinx.serialization.json.Json { encodeDefaults = true }
    fun encode(n: Notice): String = json.encodeToString(Notice.serializer(), n)

    /** What's told once: the repository, file and (for a changed file) its new SHA-256. */
    fun key(u: Update): String = "${u.repo}|${u.path}|${if (u.kind == Kind.CHANGED) u.sha256.orEmpty() else "new"}"

    /** [list] with [b] in place of the same repository and file. */
    fun remember(list: List<Brought>, b: Brought): List<Brought> = (list.filterNot { it.repo == b.repo && it.path == b.path } + b).takeLast(MAX_REPOS * 2)

    /** What [now] (the repository's list today) holds beyond [brought]: the file changed, and model files not seen before. */
    fun check(brought: Brought, now: List<ModelFetch.Entry>): List<Update> {
        val out = ArrayList<Update>()
        now.firstOrNull { it.path == brought.path }?.let { e ->
            if (e.sha256 != null && !e.sha256.equals(brought.sha256, ignoreCase = true)) {
                out += Update(brought.repo, e.path, Kind.CHANGED, e.size, e.sha256, brought.path)
            }
        }
        val known = brought.seen + brought.path
        now.filter { it.path !in known && ModelFetch.validPath(it.path) && !it.path.contains("mmproj", ignoreCase = true) }
            .sortedBy { it.path }
            .forEach { out += Update(brought.repo, it.path, Kind.NEW, it.size, it.sha256, brought.path) }
        return out
    }
}
