package app.localmind.assistant.data.files

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * (2.98) A settings file that holds words of yours (a note's draft, highlights, searches, your name). The
 * same interface as Android's own, so what uses it needn't know. Until everything is sealed it is
 * Android's own file; from then on it's `files/settings/<name>.json`, sealed like every other file, and
 * Android's copy is emptied once the new one has been read back.
 *
 * What's here wins over Android's copy, whichever way sealing is set: undoing it opens the file in place.
 */
class SealedPrefs internal constructor(private val file: File, private val plain: SharedPreferences) : SharedPreferences {
    /** For [values]; held only for a moment, so a page never waits on the disk. */
    private val lock = Any()
    /** For the file: one write at a time, each of what the values are by then. */
    private val writing = Any()
    private var values: Map<String, Any> = emptyMap()
    @Volatile private var inFile = file.exists()
    /** The file is here and wouldn't open: nothing is kept over it (see [Sealed]). */
    @Volatile private var shut = false
    private val listeners = ConcurrentHashMap.newKeySet<SharedPreferences.OnSharedPreferenceChangeListener>()
    private val waiting = AtomicBoolean()

    init {
        values = if (!inFile) copy(plain.all) else try {
            decode(Sealed.readText(file))
        } catch (e: Sealed.NoKeyException) {
            shut = true
            emptyMap()
        } catch (e: Exception) {
            // Damaged: kept beside, as the other stores do, and begun again.
            runCatching { Log.w(TAG, "Couldn't read ${file.name}; set aside", e) }
            runCatching { file.copyTo(File(file.parentFile, file.nameWithoutExtension + ".unreadable.json"), overwrite = true) }
            emptyMap()
        }
    }

    /** Moves Android's copy into the file, if it hasn't been. Throws when it can't, leaving Android's as it was. */
    fun moveIn() = synchronized(writing) {
        if (inFile) return@synchronized
        file.parentFile?.mkdirs()
        val now = synchronized(lock) { values }
        Durable.writeText(file, encode(now), "settings")
        check(decode(Sealed.readText(file)) == now) { "${file.name} didn't read back as it was" }
        inFile = true
        plain.edit().clear().commit()
    }

    private fun keep(): Boolean = synchronized(writing) {
        if (shut) return false
        try {
            if (inFile) Durable.writeText(file, encode(synchronized(lock) { values }), "settings") else moveIn()
            true
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Couldn't save ${file.name}", e) }
            false
        }
    }

    private fun change(clear: Boolean, puts: Map<String, Any?>, now: Boolean): Boolean {
        val changed: Set<String>
        val toFile: Boolean
        synchronized(lock) {
            val next = LinkedHashMap(if (clear) emptyMap() else values)
            puts.forEach { (k, v) -> if (v == null) next.remove(k) else next[k] = v }
            changed = (values.keys + next.keys).filter { values[it] != next[it] }.toSet()
            values = next
            toFile = shut || inFile || Sealed.everything
            // Android's own file takes the same change, in the same order.
            if (!toFile) {
                val e = plain.edit()
                if (clear) e.clear()
                puts.forEach { (k, v) -> e.put(k, v) }
                if (now) { if (!e.commit()) return false } else e.apply()
            }
        }
        var ok = true
        if (toFile) {
            if (now) ok = keep()
            // Many small changes in a row (a page scrolled) are one write of the last of them.
            else if (waiting.compareAndSet(false, true)) writer.execute { waiting.set(false); keep() }
        }
        changed.forEach { k -> listeners.forEach { it.onSharedPreferenceChanged(this, k) } }
        return ok
    }

    override fun getAll(): MutableMap<String, *> = synchronized(lock) { LinkedHashMap(values) }
    @Suppress("UNCHECKED_CAST")
    private fun <T> get(key: String?, default: T): T = synchronized(lock) { values[key] as T? } ?: default
    override fun getString(key: String?, defValue: String?): String? = get(key, defValue)
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (synchronized(lock) { values[key] } as Set<String>?)?.toMutableSet() ?: defValues
    override fun getInt(key: String?, defValue: Int): Int = get(key, defValue)
    override fun getLong(key: String?, defValue: Long): Long = get(key, defValue)
    override fun getFloat(key: String?, defValue: Float): Float = get(key, defValue)
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = get(key, defValue)
    override fun contains(key: String?): Boolean = synchronized(lock) { key in values }
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) { listeners += l }
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) { listeners -= l }

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private var clear = false
        private val puts = LinkedHashMap<String, Any?>()
        private fun put(k: String, v: Any?) = apply { synchronized(puts) { puts[k] = v } }
        override fun putString(key: String, value: String?) = put(key, value)
        override fun putStringSet(key: String, values: MutableSet<String>?) = put(key, values?.toSet())
        override fun putInt(key: String, value: Int) = put(key, value)
        override fun putLong(key: String, value: Long) = put(key, value)
        override fun putFloat(key: String, value: Float) = put(key, value)
        override fun putBoolean(key: String, value: Boolean) = put(key, value)
        override fun remove(key: String) = put(key, null)
        override fun clear() = apply { clear = true }
        override fun commit(): Boolean = done(true)
        override fun apply() { done(false) }
        private fun done(now: Boolean) = synchronized(puts) { change(clear, LinkedHashMap(puts), now) }.also { synchronized(puts) { puts.clear() }; clear = false }
    }

    companion object {
        private const val TAG = "SealedPrefs"

        /** The settings files with words of yours in them. The rest are switches, sizes and which model runs what. */
        val YOURS = listOf(
            "ask", "highlights", "home", "lobster", "look_ups", "memory_inbox", "notes", "prompts", "reader", "reading_places",
            "search", "recall", "starters", "trading_inputs", "wiki"
        )

        private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "settings-writer").apply { isDaemon = true } }
        private val open = ConcurrentHashMap<String, SealedPrefs>()

        fun of(context: Context, name: String): SealedPrefs {
            require(name in YOURS) { "$name isn't on the list" }
            val app = context.applicationContext ?: context
            // One for each name, as Android keeps, so everyone sees the same values.
            return open.getOrPut(name) { synchronized(open) { open[name] ?: SealedPrefs(File(app.filesDir, "settings/$name.json"), app.getSharedPreferences(name, Context.MODE_PRIVATE)) } }
        }

        /** Moves all of them; the names of any that couldn't be. */
        fun moveAllIn(context: Context): List<String> = YOURS.filter { n -> runCatching { of(context, n).moveIn() }.isFailure }

        /** Waits until what was changed so far is on the disk: as the app leaves the screen, as Android does for its own. */
        fun settle() { runCatching { writer.submit {}.get(2, java.util.concurrent.TimeUnit.SECONDS) } }

        internal fun forget() = open.clear()

        private fun copy(all: Map<String, *>): Map<String, Any> =
            all.mapNotNull { (k, v) -> v?.let { k to if (it is Set<*>) it.toSet() else it } }.toMap()

        private fun SharedPreferences.Editor.put(k: String, v: Any?) {
            when (v) {
                null -> remove(k)
                is String -> putString(k, v)
                is Boolean -> putBoolean(k, v)
                is Int -> putInt(k, v)
                is Long -> putLong(k, v)
                is Float -> putFloat(k, v)
                is Set<*> -> putStringSet(k, v.map { it.toString() }.toSet())
            }
        }

        private val json = Json { ignoreUnknownKeys = true }
        private val map = MapSerializer(String.serializer(), String.serializer())
        private val list = ListSerializer(String.serializer())

        private fun encode(values: Map<String, Any>): String = json.encodeToString(map, values.mapValues { (_, v) ->
            when (v) {
                is String -> "s:$v"
                is Boolean -> "b:$v"
                is Int -> "i:$v"
                is Long -> "l:$v"
                is Float -> "f:$v"
                is Set<*> -> "S:" + json.encodeToString(list, v.map { it.toString() })
                else -> error("A setting of a kind that isn't kept")
            }
        })

        private fun decode(text: String): Map<String, Any> = json.decodeFromString(map, text).mapValues { (_, t) ->
            val v = t.substring(2)
            when (t.take(2)) {
                "s:" -> v
                "b:" -> v.toBooleanStrict()
                "i:" -> v.toInt()
                "l:" -> v.toLong()
                "f:" -> v.toFloat()
                "S:" -> json.decodeFromString(list, v).toSet()
                else -> error("Not a setting")
            }
        }
    }
}

/** (2.98) The settings file [name], sealed when everything is. For the names in [SealedPrefs.YOURS]; use this and not getSharedPreferences. */
fun Context.yourPrefs(name: String): SharedPreferences = SealedPrefs.of(this, name)
