package app.localmind.assistant.domain.code

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * (2.70) Learn › Code's exercises: a track's pack (learn-code/<track>/PACK.json in the repository,
 * bundled as an asset), as tools/slothcode/build_pack.py writes it and slothcode runs it. SlothLlama
 * only reads it: the instructions to show, the starting file to edit, the example to compare.
 * Nothing in it is run here.
 */
object CodePack {
    const val FORMAT = "slothcode-pack"
    private const val MAX_EXERCISES = 400

    @Serializable
    data class Files(val solution: String, val test: String, val example: String, val docs: List<String> = emptyList())

    @Serializable
    data class Exercise(
        val slug: String,
        val concept: String,
        val order: Int,
        val module: String,
        val kind: String = "practice",
        val blurb: String = "",
        val source: String = "",
        @SerialName("source_url") val sourceUrl: String = "",
        val files: Files,
        val sha256: Map<String, String>
    ) {
        val isRefactor: Boolean get() = kind == "refactor"
    }

    @Serializable
    data class Concept(val id: String, val title: String, val exercises: List<String>)

    @Serializable
    data class Source(val repo: String, val commit: String, val licence: String = "", @SerialName("licence_file") val licenceFile: String = "")

    @Serializable
    data class Pack(
        val format: String,
        val v: Int = 1,
        val track: String,
        val source: Source,
        val concepts: List<Concept>,
        val exercises: List<Exercise>
    ) {
        fun exercise(slug: String): Exercise? = exercises.firstOrNull { it.slug == slug }
        val ordered: List<Exercise> get() = exercises.sortedBy { it.order }
    }

    private val json = Json { ignoreUnknownKeys = true }
    val SLUG = Regex("^[a-z0-9]+(?:-[a-z0-9]+)*$")
    private val FILE = Regex("^[A-Za-z0-9_][A-Za-z0-9_.-]{0,60}$")
    private val HEX = Regex("^[0-9a-f]{64}$")

    /** A pack, checked: every name a plain file name, every hash 64 hex, every concept's exercise real. */
    fun parse(text: String, track: String): Pack {
        val p = json.decodeFromString(Pack.serializer(), text)
        require(p.format == FORMAT && p.track == track) { "Not the $track pack" }
        require(p.exercises.size in 1..MAX_EXERCISES) { "The pack has no exercises" }
        val slugs = HashSet<String>()
        for (e in p.exercises) {
            require(SLUG.matches(e.slug) && slugs.add(e.slug)) { "An odd exercise name: ${e.slug.take(40)}" }
            val names = listOf(e.files.solution, e.files.test, e.files.example) + e.files.docs
            require(names.all { FILE.matches(it) && !it.startsWith(".") }) { "${e.slug}: an odd file name" }
            require(names.all { it in e.sha256 } && e.sha256.values.all { HEX.matches(it) }) { "${e.slug}: a file without its SHA-256" }
        }
        require(p.concepts.all { c -> c.exercises.all { it in slugs } }) { "A concept names an exercise the pack doesn't have" }
        return p
    }

    fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** [bytes] if they're the file [name] PACK.json describes; otherwise the pack was changed, and it throws. */
    fun checked(e: Exercise, name: String, bytes: ByteArray): ByteArray {
        require(sha256(bytes) == e.sha256[name]) { "${e.slug}/$name doesn't match the pack" }
        return bytes
    }

    /**
     * What "Test in Termux" copies: slothcode tests the file it finds in the shared folder only if
     * its SHA-256 is this one, so a file another app changed there isn't run.
     */
    fun command(track: String, slug: String, solution: ByteArray): String {
        require(SLUG.matches(track) && SLUG.matches(slug))
        return "slothcode test $track $slug --sha256 ${sha256(solution)}"
    }
}
