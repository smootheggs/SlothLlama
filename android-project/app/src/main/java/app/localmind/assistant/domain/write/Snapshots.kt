package app.localmind.assistant.domain.write

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * (2.75) A snapshot: a document's text kept as it was, with a [name] and a time. Some are taken
 * for you ([auto]): before Replace all, before a document is emptied, before one is put back.
 */
@Serializable
data class Snap(val id: String, val at: Long, val name: String = "", val words: Int = 0, val auto: Boolean = false)

object Snapshots {
    /** A document's most; past it, the oldest taken for you go first, then the oldest. */
    const val MAX = 50
    const val MAX_NAME = 120

    fun cleanName(name: String): String = name.filter { !it.isISOControl() }.trim().take(MAX_NAME)

    /** [list] with [snap] added (newest first), and the ones that no longer fit. */
    fun add(list: List<Snap>, snap: Snap): Pair<List<Snap>, List<Snap>> {
        val all = (listOf(snap) + list.filter { it.id != snap.id }).sortedByDescending { it.at }.toMutableList()
        val dropped = ArrayList<Snap>()
        while (all.size > MAX) {
            val victim = all.lastOrNull { it.auto && it.id != snap.id } ?: all.last { it.id != snap.id }
            all.remove(victim)
            dropped += victim
        }
        return all to dropped
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val listOf = ListSerializer(Snap.serializer())

    fun encode(list: List<Snap>): String = json.encodeToString(listOf, list)

    /** An index read back: ids checked, names cleaned, newest first, at most [MAX]. */
    fun decode(text: String): List<Snap> =
        runCatching { json.decodeFromString(listOf, text) }.getOrDefault(emptyList())
            .filter { Binder.validId(it.id) != null }
            .distinctBy { it.id }
            .map { it.copy(name = cleanName(it.name), words = it.words.coerceAtLeast(0)) }
            .sortedByDescending { it.at }
            .take(MAX)
}
