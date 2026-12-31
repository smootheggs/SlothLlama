package app.localmind.assistant.data.code

import app.localmind.assistant.data.files.Sealed
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.readAtMost
import app.localmind.assistant.data.study.Flashcard
import app.localmind.assistant.data.study.Grade
import app.localmind.assistant.data.study.Scheduler
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.domain.code.CodeLessons
import app.localmind.assistant.domain.code.CodePack
import app.localmind.assistant.domain.code.CodeResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** How far an exercise has got: [passedSha] is the version of your file that passed every test. */
@Serializable
data class CodeProgress(
    val started: Boolean = false,
    val passedSha: String = "",
    val bestPassed: Int = 0,
    val total: Int = 0,
    /** (2.71) You asked to see one way to write it before solving it. */
    val peeked: Boolean = false
) {
    val solved: Boolean get() = passedSha.isNotEmpty()
}

/** (2.71) A concept's lesson: the steps done ([STEPS]), or proven (you showed you know it already). */
@Serializable
data class LessonProgress(val steps: List<String> = emptyList(), val proven: Boolean = false) {
    val done: Boolean get() = proven || steps.containsAll(STEPS)
    val count: Int get() = if (proven) STEPS.size else STEPS.count { it in steps }

    companion object {
        val STEPS = listOf("example", "predict", "order", "diagnose")
    }
}

/**
 * (2.71) A code card's schedule: the same FSRS-5 the flashcards use (Scheduler), kept here, in
 * Learn › Code's own files, not in the flashcards' table (whose cards are words in a language).
 */
@Serializable
data class CardState(val dueAt: Long = 0, val intervalDays: Int = 0, val ease: Float = 2.5f, val memory: String = "") {
    fun isDue(now: Long = System.currentTimeMillis()) = dueAt <= now

    private fun asFlashcard() = Flashcard("", StudyLanguage.MANDARIN, "", "", "", "", ease, intervalDays, dueAt, memory)

    fun next(grade: Grade, now: Long = System.currentTimeMillis()): Scheduler.Next = Scheduler.next(asFlashcard(), grade, now)

    fun after(grade: Grade, now: Long = System.currentTimeMillis()): CardState =
        next(grade, now).let { CardState(it.dueAt, it.intervalDays, it.ease, it.memory) }
}

/**
 * (2.70) Learn › Code's files. The packs come with the app (assets/code/<track>/, each file checked
 * against PACK.json before use); your drafts stay in the app's own files; the shared folder you
 * choose (Documents/SlothCode) only ever gets the one solution file you send to Termux, and only
 * results/<track>-<slug>.json is read back from it. SlothLlama never runs any of it.
 * Not in backups yet.
 */
@Singleton
class CodeRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val root = File(context.filesDir, "code")
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val packs = HashMap<String, CodePack.Pack>()
    /** For saves that must finish after the screen has gone. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _folder = MutableStateFlow(prefs.getString(KEY_FOLDER, null)?.let(Uri::parse))
    val folder: StateFlow<Uri?> = _folder.asStateFlow()

    /** Each track's progress, by exercise. */
    val progress: StateFlow<Map<String, Map<String, CodeProgress>>> get() = exercises.flow

    /** The track's pack, read once. Throws if the APK's copy is damaged. */
    suspend fun pack(track: String): CodePack.Pack = withContext(Dispatchers.IO) {
        lock.withLock {
            packs[track] ?: run {
                val text = asset("$track/PACK.json", MAX_PACK).toString(Charsets.UTF_8)
                CodePack.parse(text, track).also { packs[track] = it; loadProgress(track) }
            }
        }
    }

    /** One of an exercise's files from the pack, checked against its SHA-256. */
    suspend fun file(track: String, e: CodePack.Exercise, name: String): String = withContext(Dispatchers.IO) {
        CodePack.checked(e, name, asset("$track/${e.slug}/$name", CodeLimits.FILE_MAX)).toString(Charsets.UTF_8)
    }

    /** Your draft of [e], or its starting file when you haven't changed it. */
    suspend fun draft(track: String, e: CodePack.Exercise): String = withContext(Dispatchers.IO) {
        pending["$track/${e.slug}"]?.let { return@withContext it }
        val f = draftFile(track, e)
        if (f.isFile) Sealed.readAtMost(f, CodeLimits.SOLUTION_MAX)?.toString(Charsets.UTF_8)?.let { return@withContext it }
        file(track, e, e.files.solution)
    }

    suspend fun saveDraft(track: String, e: CodePack.Exercise, text: String) = withContext(Dispatchers.IO) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        require(bytes.size <= CodeLimits.SOLUTION_MAX) { "The file is over ${CodeLimits.SOLUTION_MAX / 1024} KB" }
        Durable.write(draftFile(track, e), bytes)
        if (exercises.flow.value[track]?.get(e.slug)?.started != true) update(track, e.slug) { it.copy(started = true) }
    }

    /** [saveDraft], not tied to the screen: the last edit is kept when you leave. */
    fun saveLater(track: String, e: CodePack.Exercise, text: String) {
        val key = "$track/${e.slug}"
        pending[key] = text
        scope.launch {
            runCatching { saveDraft(track, e, text) }
            pending.remove(key, text)
        }
    }

    /** Edits on their way to [saveLater]'s file: [draft] reads these first. */
    private val pending = ConcurrentHashMap<String, String>()

    /** Back to the starting file (your draft is gone; the progress stays). */
    suspend fun reset(track: String, e: CodePack.Exercise): String = withContext(Dispatchers.IO) {
        pending.remove("$track/${e.slug}")
        draftFile(track, e).delete()
        file(track, e, e.files.solution)
    }

    private fun draftFile(track: String, e: CodePack.Exercise): File {
        require(CodePack.SLUG.matches(track) && CodePack.SLUG.matches(e.slug))
        return File(trackDir(track), "${e.slug}.py")
    }

    private fun trackDir(track: String): File {
        require(CodePack.SLUG.matches(track))
        return File(root, track).also { it.mkdirs() }
    }

    // --- the shared folder ---------------------------------------------------------------------

    fun setFolder(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(uri, flags)
        prefs.getString(KEY_FOLDER, null)?.let(Uri::parse)?.takeIf { it != uri }?.let { old ->
            runCatching { context.contentResolver.releasePersistableUriPermission(old, flags) }
        }
        prefs.edit().putString(KEY_FOLDER, uri.toString()).apply()
        _folder.value = uri
    }

    /** The chosen folder's name ("SlothCode" when it's the one slothcode uses), or null. */
    suspend fun folderName(): String? = withContext(Dispatchers.IO) {
        _folder.value?.let { runCatching { DocumentFile.fromTreeUri(context, it)?.name }.getOrNull() }
    }

    private fun tree(): DocumentFile =
        _folder.value?.let { DocumentFile.fromTreeUri(context, it) }?.takeIf { it.exists() && it.canWrite() }
            ?: error("SlothLlama can't reach the shared folder. Choose Documents › SlothCode again.")

    /**
     * [text] into the shared folder as <track>/<slug>/<solution> (written under a temporary name,
     * then renamed), and the command that tests exactly these bytes.
     */
    suspend fun send(track: String, e: CodePack.Exercise, text: String): String = withContext(Dispatchers.IO) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        require(bytes.size <= CodeLimits.SOLUTION_MAX) { "The file is over ${CodeLimits.SOLUTION_MAX / 1024} KB" }
        saveDraft(track, e, text)
        val dir = folderIn(folderIn(tree(), track), e.slug)
        val name = e.files.solution
        val partial = dir.createFile("application/octet-stream", "$name.partial") ?: error("Couldn't create a file in the shared folder.")
        try {
            context.contentResolver.openOutputStream(partial.uri, "wt")?.use { it.write(bytes) } ?: error("Couldn't write to the shared folder.")
        } catch (t: Throwable) {
            partial.delete()
            throw t
        }
        dir.findFile(name)?.delete()
        if (!partial.renameTo(name)) {
            partial.delete()
            error("Couldn't finish the file in the shared folder.")
        }
        CodePack.command(track, e.slug, bytes)
    }

    private fun folderIn(parent: DocumentFile, name: String): DocumentFile {
        val found = parent.findFile(name)
        if (found != null) return found.takeIf { it.isDirectory } ?: error("$name in the shared folder isn't a folder.")
        return parent.createDirectory(name) ?: error("Couldn't make the folder $name.")
    }

    /** What slothcode last wrote for [e], or null (none yet, no folder, or not a result for it). */
    suspend fun result(track: String, e: CodePack.Exercise): CodeResult.Result? = withContext(Dispatchers.IO) {
        val folder = _folder.value ?: return@withContext null
        val file = runCatching {
            DocumentFile.fromTreeUri(context, folder)?.findFile("results")?.takeIf { it.isDirectory }?.findFile("$track-${e.slug}.json")
        }.getOrNull()?.takeIf { it.isFile } ?: return@withContext null
        val bytes = runCatching {
            context.contentResolver.openInputStream(file.uri)?.use { it.readAtMost(CodeResult.MAX_BYTES) }
        }.getOrNull() ?: return@withContext null
        CodeResult.parse(bytes, track, e.slug)?.also { r -> record(track, e, r) }
    }

    /** A result for your current file counts: a full pass solves the exercise. */
    private suspend fun record(track: String, e: CodePack.Exercise, r: CodeResult.Result) {
        val mine = CodePack.sha256(draft(track, e).toByteArray(Charsets.UTF_8))
        if (r.sha256 != mine) return
        update(track, e.slug) { p ->
            val passedAll = r.status == CodeResult.Status.PASSED && r.total > 0
            p.copy(
                started = true,
                passedSha = if (passedAll) r.sha256 else p.passedSha,
                bestPassed = maxOf(p.bestPassed, r.passed),
                total = maxOf(p.total, r.total)
            )
        }
    }

    // --- progress, lessons, cards ----------------------------------------------------------------

    /**
     * One small JSON file per track (files/code/<track>/[name]), a map by key, read once and
     * written whole on each change.
     */
    private inner class TrackStore<T>(private val name: String, serializer: KSerializer<T>, private val empty: T) {
        private val map = MapSerializer(String.serializer(), serializer)
        private val mutex = Mutex()
        val flow = MutableStateFlow<Map<String, Map<String, T>>>(emptyMap())

        fun load(track: String) {
            val f = File(trackDir(track), name)
            val read = runCatching {
                f.takeIf { it.isFile }?.let { Sealed.readAtMost(it, MAX_STORE) }?.let { json.decodeFromString(map, it.toString(Charsets.UTF_8)) }
            }.getOrNull().orEmpty()
            flow.value = flow.value + (track to read)
        }

        suspend fun update(track: String, keys: Collection<String>, change: (String, T) -> T) = mutex.withLock {
            val next = flow.value[track].orEmpty().toMutableMap()
            for (k in keys) next[k] = change(k, next[k] ?: empty)
            Durable.writeText(File(trackDir(track), name), json.encodeToString(map, next))
            flow.value = flow.value + (track to next)
        }
    }

    private val exercises = TrackStore("progress.json", CodeProgress.serializer(), CodeProgress())
    private val lessonStore = TrackStore("lessons.json", LessonProgress.serializer(), LessonProgress())
    private val cardStore = TrackStore("cards.json", CardState.serializer(), CardState())

    private fun loadProgress(track: String) {
        exercises.load(track)
        lessonStore.load(track)
        cardStore.load(track)
    }

    private suspend fun update(track: String, slug: String, change: (CodeProgress) -> CodeProgress) =
        exercises.update(track, listOf(slug)) { _, p -> change(p) }

    /** Each track's lessons, by concept: the steps done. */
    val lessonProgress: StateFlow<Map<String, Map<String, LessonProgress>>> get() = lessonStore.flow

    /** Each track's code cards you've collected, by card id. */
    val cards: StateFlow<Map<String, Map<String, CardState>>> get() = cardStore.flow

    suspend fun markStep(track: String, concept: String, step: String) =
        lessonStore.update(track, listOf(concept)) { _, l -> if (step in l.steps) l else l.copy(steps = l.steps + step) }

    suspend fun markProven(track: String, concept: String) =
        lessonStore.update(track, listOf(concept)) { _, l -> l.copy(proven = true) }

    /** Cards into your deck, due now; ones already there keep their schedule. */
    suspend fun addCards(track: String, ids: List<String>) {
        val have = cardStore.flow.value[track].orEmpty()
        val now = System.currentTimeMillis()
        val new = ids.filter { it !in have }
        if (new.isNotEmpty()) cardStore.update(track, new) { _, _ -> CardState(dueAt = now) }
    }

    suspend fun review(track: String, id: String, grade: Grade) =
        cardStore.update(track, listOf(id)) { _, c -> c.after(grade) }

    suspend fun markPeeked(track: String, slug: String) = update(track, slug) { it.copy(peeked = true) }

    /** The lessons for [track], read once and checked against the pack's concepts. */
    suspend fun lessons(track: String): CodeLessons.Lessons = withContext(Dispatchers.IO) {
        val p = pack(track)
        lock.withLock {
            lessonsRead[track] ?: CodeLessons.parse(asset("$track/LESSONS.json", MAX_PACK * 2).toString(Charsets.UTF_8), track, p.concepts.map { it.id })
                .also { lessonsRead[track] = it }
        }
    }

    private val lessonsRead = HashMap<String, CodeLessons.Lessons>()

    private fun asset(path: String, max: Int): ByteArray =
        context.assets.open("code/$path").use { it.readAtMost(max) } ?: error("$path is too big")

    companion object {
        private const val PREFS = "learn_code"
        private const val KEY_FOLDER = "shared_folder"
        private const val MAX_PACK = 512 * 1024
        private const val MAX_STORE = 256 * 1024

        /** Where the picker starts: Documents/SlothCode on the tablet's own storage, as slothcode expects it. */
        val SUGGESTED_FOLDER: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents/SlothCode")
    }
}

/** Sizes the editor, the app and slothcode agree on. */
object CodeLimits {
    /** slothcode's own SOLUTION_MAX. */
    const val SOLUTION_MAX = 64 * 1024
    const val FILE_MAX = 256 * 1024
}
