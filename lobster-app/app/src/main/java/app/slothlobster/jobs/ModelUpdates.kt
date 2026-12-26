package app.slothlobster.jobs

/**
 * (1.40) Whether a model the Lobster brought has something newer on Hugging Face: the same file
 * uploaded again (another SHA-256: a fixed quantisation, say), or new model files in the same
 * repository. It only tells you: nothing is downloaded until you ask for it, and a download is
 * checked against the SHA-256 Hugging Face publishes, as every model order is.
 */
object ModelUpdates {
    /** A model the Lobster brought: its repository, file and SHA-256, and the files the repository had then. */
    data class Brought(val repo: String, val path: String, val sha256: String, val seen: Set<String> = emptySet())

    enum class Kind { CHANGED, NEW }

    data class Update(val repo: String, val path: String, val kind: Kind, val size: Long, val sha256: String?)

    /** What [now] (the repository's list today) holds beyond [brought]: the file changed, and model files not seen before. */
    fun check(brought: Brought, now: List<ModelFetch.Entry>): List<Update> {
        val out = ArrayList<Update>()
        now.firstOrNull { it.path == brought.path }?.let { e ->
            if (e.sha256 != null && !e.sha256.equals(brought.sha256, ignoreCase = true)) {
                out += Update(brought.repo, e.path, Kind.CHANGED, e.size, e.sha256)
            }
        }
        val known = brought.seen + brought.path
        now.filter { it.path !in known && ModelFetch.validPath(it.path) && !it.path.contains("mmproj", ignoreCase = true) }
            .sortedBy { it.path }
            .forEach { out += Update(brought.repo, it.path, Kind.NEW, it.size, it.sha256) }
        return out
    }
}
