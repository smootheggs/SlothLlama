package app.slothlobster.core

import app.slothlobster.mailbox.OrderKind
import java.text.Normalizer
import java.util.Locale

/**
 * (1.23) Search everything the Lobster keeps, as SlothLlama's Search does for the tablet: what
 * it brought back, your orders, your watches and your stations. Every word must appear (any
 * order, any case, accents ignored: "zurich" finds "Zürich"). A title that starts with the first
 * word comes first, then a title that has every word, then the rest; newest first within each.
 * Plain Kotlin, so it's tested on the computer.
 */
object Find {
    /** What a hit is, in the order the results show them. */
    enum class Kind(val label: String) {
        CATCH("Brought back"),
        ORDER("Orders"),
        WATCH("Watches"),
        STATION("Stations")
    }

    data class Hit(val kind: Kind, val id: String, val title: String, val detail: String, val at: Long)

    const val MAX_HITS = 40

    /** Lower case without accents, so a search matches however it's typed. */
    fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)

    fun words(query: String): List<String> = fold(query).split(SPACES).filter { it.isNotBlank() }

    fun search(saved: Saved, query: String, limit: Int = MAX_HITS): List<Hit> {
        val words = words(query)
        if (words.isEmpty()) return emptyList()
        val found = everything(saved).mapNotNull { (hit, haystack) ->
            val all = fold(haystack)
            if (words.all { it in all }) hit to rank(hit.title, words) else null
        }
        return found
            .sortedWith(compareBy<Pair<Hit, Int>> { it.second }.thenByDescending { it.first.at })
            .take(limit)
            .map { it.first }
    }

    /**
     * With nothing typed: the latest things brought back, then the latest orders. (1.46.5) Each
     * thing once: an order that has brought something back is its catch, so only the rest are
     * listed as orders; and of catches or orders with the same name (each morning's paper, a
     * repeating order) the newest stands for them all.
     */
    fun recent(saved: Saved): List<Hit> {
        val answered = saved.delivered.mapNotNull { it.jobId }.toSet()
        val catches = saved.delivered.sortedByDescending { it.at }.distinctBy { fold(it.title) }.take(RECENT_CATCHES).map(::catchHit)
        val orders = saved.jobs.filter { it.id !in answered }.sortedByDescending { it.createdAt }.map(::orderHit)
            .distinctBy { it.detail to fold(it.title) }.take(RECENT_ORDERS)
        return catches + orders
    }

    /** Hits grouped by kind, in [Kind]'s order, each group in the order it came. */
    fun grouped(hits: List<Hit>): List<Pair<Kind, List<Hit>>> =
        Kind.entries.mapNotNull { k -> hits.filter { it.kind == k }.takeIf { it.isNotEmpty() }?.let { k to it } }

    private fun rank(title: String, words: List<String>): Int {
        val t = fold(title)
        return when {
            t.startsWith(words.first()) -> 0
            words.all { it in t } -> 1
            else -> 2
        }
    }

    /** Every searchable thing with the text it's found by. */
    private fun everything(saved: Saved): List<Pair<Hit, String>> = buildList {
        saved.delivered.forEach { d -> add(catchHit(d) to "${d.title} ${d.subtitle}") }
        saved.jobs.forEach { j -> add(orderHit(j) to "${OrderKind.of(j.kind).label} ${j.text}") }
        saved.watches.forEach { w ->
            add(Hit(Kind.WATCH, w.id, w.title.ifBlank { w.target }, w.target, w.createdAt) to "${w.title} ${w.target}")
        }
        // Favourites first, then recent stations not already among them.
        (saved.radio.favourites + saved.radio.recent).distinctBy { it.id }.forEachIndexed { i, s ->
            val tags = s.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val detail = listOf(s.language, s.country, tags.take(2).joinToString(", ")).filter { it.isNotBlank() }.joinToString(" · ")
            // Stations have no date: keep their own order after the dated things.
            add(Hit(Kind.STATION, s.id, s.name, detail, -i.toLong()) to "${s.name} ${s.language} ${s.country} ${tags.joinToString(" ")}")
        }
    }

    private fun catchHit(d: Delivered) = Hit(Kind.CATCH, d.id, d.title, d.subtitle, d.at)

    private fun orderHit(j: Job) =
        Hit(Kind.ORDER, j.id, j.text.lineSequence().firstOrNull().orEmpty().take(120), OrderKind.of(j.kind).label, j.createdAt)

    private val MARKS = Regex("\\p{Mn}+")
    private val SPACES = Regex("\\s+")
    private const val RECENT_CATCHES = 5
    private const val RECENT_ORDERS = 3
}
