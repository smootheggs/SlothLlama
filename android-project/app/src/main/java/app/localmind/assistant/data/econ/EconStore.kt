package app.localmind.assistant.data.econ

import android.content.Context
import android.util.Log
import app.localmind.assistant.data.files.readAtMost
import app.localmind.assistant.domain.econ.Dataset
import app.localmind.assistant.domain.econ.EconData
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** (1.62) A model as written: enough to fit it again. */
@Serializable
data class ModelSpec(
    val formula: String,
    val errors: String = "CLASSIC",
    val lags: Int? = null,
    val cluster: String = "",
    val filter: String = ""
)

/** (1.68) An ARIMA order kept for comparison. */
@Serializable
data class KeptOrder(val p: Int, val d: Int, val q: Int, val constant: Boolean)

/**
 * (1.68) The Series tab: which column, read how, and the ARIMA order being tried. Checked again
 * when it's used (a saved file is data like any other).
 */
@Serializable
data class SeriesSpec(
    val column: String = "",
    val transform: String = "LEVEL",
    val p: Int = 1,
    val d: Int = 0,
    val q: Int = 0,
    val constant: Boolean = true,
    val kept: List<KeptOrder> = emptyList()
)

/**
 * (1.62) The econometrics workspace on this device: the data's name, the model, the kept models and
 * the log. The data itself is kept beside it as CSV ([EconStore.saveData]), written only when it changes.
 */
@Serializable
data class EconSaved(
    val v: Int = 1,
    val dataName: String = "",
    val model: ModelSpec = ModelSpec(""),
    val kept: List<ModelSpec> = emptyList(),
    /** What was done, in order, as commands (Stata's Review window, R's history). */
    val log: List<String> = emptyList(),
    /** (1.68) The Series tab. */
    val series: SeriesSpec = SeriesSpec()
)

/**
 * (1.62) Keeps the workspace in econ/workspace.json and its data in econ/data.csv, which, like
 * everything in the app's files, are left out of backups. A workspace that can't be read is set
 * aside, not lost.
 */
@Singleton
class EconStore @Inject constructor(@ApplicationContext context: Context) {
    private val dir = File(context.filesDir, "econ").apply { mkdirs() }
    private val file = File(dir, "workspace.json")
    private val data = File(dir, "data.csv")
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun load(): EconSaved = lock.withLock {
        withContext(Dispatchers.IO) {
            if (!file.exists()) EconSaved() else runCatching { json.decodeFromString(EconSaved.serializer(), file.readText()) }.getOrElse {
                Log.w(TAG, "Couldn't read workspace.json; set aside", it)
                runCatching { file.copyTo(File(dir, "workspace.unreadable.json"), overwrite = true) }
                EconSaved()
            }
        }
    }

    suspend fun save(s: EconSaved) = lock.withLock {
        withContext(Dispatchers.IO) { replace(file) { it.write(json.encodeToString(EconSaved.serializer(), s)) } }
    }

    /** The kept data, or null when there's none (or it can't be read back, which is logged). */
    suspend fun loadData(): Dataset? = lock.withLock {
        withContext(Dispatchers.IO) {
            if (!data.exists()) return@withContext null
            runCatching {
                val bytes = data.inputStream().use { it.readAtMost(MAX_SAVED) } ?: return@withContext null
                EconData.csv(String(bytes, Charsets.UTF_8), MAX_SAVED)
            }.onFailure { Log.w(TAG, "Couldn't read the kept data", it) }.getOrNull()
        }
    }

    /**
     * Keeps [d] (or clears it, for null), written a row at a time. False when it would be over
     * [MAX_SAVED] as text: it isn't kept then, and the old copy goes, so a stale table never returns.
     */
    suspend fun saveData(d: Dataset?): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            if (d == null) { data.delete(); return@withContext true }
            try {
                replace(data) { w -> EconData.writeCsv(d, Capped(w, MAX_SAVED)) }
                true
            } catch (e: TooLarge) {
                data.delete()
                false
            }
        }
    }

    /** Writes to a temporary file, then puts it in place, so a half-written file never replaces a good one. */
    private inline fun replace(target: File, write: (java.io.Writer) -> Unit) {
        val tmp = File(dir, target.name + ".tmp")
        try {
            tmp.bufferedWriter(Charsets.UTF_8).use(write)
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        }
        if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
    }

    private class TooLarge : Exception()

    /** Stops a write past [limit] bytes of UTF-8 (counted a little high for characters outside the BMP). */
    private class Capped(private val w: java.io.Writer, private val limit: Int) : Appendable {
        private var n = 0L
        private fun count(c: Char) { n += if (c.code < 0x80) 1 else if (c.code < 0x800) 2 else 3; if (n > limit) throw TooLarge() }
        override fun append(c: CharSequence?): Appendable { val t = c ?: "null"; for (ch in t) count(ch); w.append(t); return this }
        override fun append(c: CharSequence?, start: Int, end: Int): Appendable { val t = c ?: "null"; for (i in start until end) count(t[i]); w.append(t, start, end); return this }
        override fun append(c: Char): Appendable { count(c); w.append(c); return this }
    }

    companion object {
        private const val TAG = "EconStore"
        const val MAX_LOG = 200
        /** The most data kept between visits, as CSV bytes: twice a file's limit, for columns made here. */
        const val MAX_SAVED = 32_000_000
    }
}
