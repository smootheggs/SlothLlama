package app.localmind.assistant.data.reading

import app.localmind.assistant.data.files.yourPrefs
import android.content.Context
import app.localmind.assistant.domain.reading.Highlight
import app.localmind.assistant.domain.reading.Highlights
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Your highlights (1.66), kept in app preferences like Notes, so they need no database change
 * and go into backups with the settings. Newest first.
 */
@Singleton
class HighlightStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.yourPrefs(PREFS)
    private val json = Json { ignoreUnknownKeys = true }

    private val _all = MutableStateFlow(read())
    val all: StateFlow<List<Highlight>> = _all.asStateFlow()

    private fun today(): Long = LocalDate.now().toEpochDay()

    /** Keeps [text]; false when it's empty, already kept, or there's no room. */
    fun add(text: String, title: String, where: String): Boolean {
        val clean = Highlights.clean(text)
        if (clean.length < 2) return false
        if (_all.value.any { it.text == clean }) return false
        if (_all.value.size >= Highlights.MAX_KEPT) return false
        _all.update { listOf(Highlights.new(UUID.randomUUID().toString(), clean, title, where, today())) + it }
        save()
        return true
    }

    fun remembered(id: String) = change(id) { Highlights.remembered(it, today()) }

    fun again(id: String) = change(id) { Highlights.again(it, today()) }

    fun remove(id: String) {
        _all.update { list -> list.filterNot { it.id == id } }
        save()
    }

    /** Re-reads them (after a backup is restored). */
    fun reload() {
        _all.value = read()
    }

    private fun change(id: String, f: (Highlight) -> Highlight) {
        _all.update { list -> list.map { if (it.id == id) f(it) else it } }
        save()
    }

    private fun read(): List<Highlight> =
        prefs.getString(KEY, null)?.let { runCatching { json.decodeFromString(LIST, it) }.getOrNull() }.orEmpty()

    private fun save() {
        prefs.edit().putString(KEY, json.encodeToString(LIST, _all.value)).apply()
    }

    companion object {
        const val PREFS = "highlights"
        private const val KEY = "items"
        private val LIST = ListSerializer(Highlight.serializer())
    }
}
