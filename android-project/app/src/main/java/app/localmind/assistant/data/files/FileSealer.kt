package app.localmind.assistant.data.files

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.97) Goes through your files and seals them, or opens them again when sealing is undone, a file at a
 * time in the background ([Sealed.move]). Cut off anywhere, it goes on at the next start.
 */
@Singleton
class FileSealer @Inject constructor(@ApplicationContext private val context: Context) {
    data class Progress(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val failed: List<String> = emptyList())

    private val roots = YOURS.map { File(context.filesDir, it) } + File(context.noBackupFilesDir, "bench.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    /** Starts if there's anything left to do. */
    @Synchronized
    fun start() {
        if (Sealed.lost || Sealed.status.value.settled) return
        // One already running may be going the other way for the rest of its files, so it's begun again.
        job?.cancel()
        job = scope.launch {
            // (2.98) Settings with words of yours move into files first, so they're gone through with the rest.
            val settings = if (Sealed.everything) SealedPrefs.moveAllIn(context).map { "settings: $it" } else emptyList()
            val failed = settings + goThrough(roots) { done, total -> _progress.value = Progress(true, done, total) }
            _progress.value = _progress.value.copy(running = false, failed = failed)
        }
    }

    companion object {
        private const val TAG = "FileSealer"

        /** The folders under files/ that hold what's yours. A new one that writes through [Durable] belongs here. */
        val YOURS = listOf(
            "attachments", "books", "calc", "code", "desk", "econ", "editions", "ink", "later", "locked", "music", "notes",
            "recordings", "settings", "sports", "study", "suggest", "sync", "trading", "tutor", "writing"
        )

        /** Goes through [roots] and says which files couldn't be done; settled when there are none. */
        internal suspend fun goThrough(roots: List<File>, onProgress: (Int, Int) -> Unit): List<String> {
            val turn = Sealed.turn
            val files = roots.flatMap { r -> r.walkTopDown().filter { it.isFile } }
            // Left by a run that was cut off, before the old file was replaced.
            files.filter { it.name.endsWith(Sealed.MOVING) }.forEach { it.delete() }
            val todo = files.filterNot { it.name.endsWith(Sealed.MOVING) || it.name.endsWith(".tmp") || it.name.endsWith(".new") }
            val failed = mutableListOf<String>()
            onProgress(0, todo.size)
            todo.forEachIndexed { i, f ->
                kotlinx.coroutines.currentCoroutineContext().let { if (it[Job]?.isActive == false) throw kotlinx.coroutines.CancellationException() }
                try {
                    Sealed.move(f)
                } catch (e: Exception) {
                    runCatching { Log.w(TAG, "Couldn't move ${f.name}", e) }
                    failed += f.name
                }
                if (i % 10 == 9 || i == todo.lastIndex) onProgress(i + 1, todo.size)
            }
            if (failed.isEmpty()) Sealed.settled(turn)
            return failed
        }
    }
}
