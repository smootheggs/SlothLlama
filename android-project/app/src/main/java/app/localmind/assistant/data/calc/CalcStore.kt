package app.localmind.assistant.data.calc

import android.content.Context
import android.util.Log
import app.localmind.assistant.domain.calc.Calc
import app.localmind.assistant.domain.calc.CalcSaved
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (1.56) The calculator on this device (calc/calc.json): the mode, degrees or radians, and the
 * last hundred sums. Written whole through a temporary file. Not in backups: sums are for now,
 * and each device keeps its own mode (the phone Simple, a tablet Scientific).
 */
@Singleton
class CalcStore @Inject constructor(@ApplicationContext context: Context) {
    private val dir = File(context.filesDir, "calc").apply { mkdirs() }
    private val file = File(dir, "calc.json")
    private val lock = Mutex()
    private var loaded = false

    private val _saved = MutableStateFlow(CalcSaved())
    val saved: StateFlow<CalcSaved> = _saved.asStateFlow()

    suspend fun load() = lock.withLock {
        if (loaded) return@withLock
        _saved.value = withContext(Dispatchers.IO) {
            if (!file.exists()) CalcSaved() else runCatching { Calc.decode(file.readText()) }.getOrElse {
                Log.w(TAG, "Couldn't read calc.json; set aside", it)
                runCatching { file.copyTo(File(dir, "calc.unreadable.json"), overwrite = true) }
                CalcSaved()
            }
        }
        loaded = true
    }

    suspend fun update(edit: (CalcSaved) -> CalcSaved) {
        load()
        lock.withLock {
            val next = edit(_saved.value)
            if (next == _saved.value) return@withLock
            _saved.value = next
            withContext(Dispatchers.IO) {
                val tmp = File(dir, file.name + ".tmp")
                tmp.writeText(Calc.encode(next))
                if (!tmp.renameTo(file)) {
                    file.delete()
                    check(tmp.renameTo(file)) { "Couldn't save calc.json" }
                }
            }
        }
    }

    private companion object {
        const val TAG = "CalcStore"
    }
}
