package app.localmind.assistant.domain.edition

import app.localmind.assistant.domain.atlas.AtlasCountry
import app.localmind.assistant.domain.atlas.AtlasPlace
import app.localmind.assistant.domain.atlas.AtlasSubdivision
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** assets/atlas/demonyms.json: what each country's people are called, by country code and language. */
@Serializable
data class DemonymsFile(val format: String, val v: Int = 1, val source: String = "", val d: Map<String, Map<String, List<String>>> = emptyMap())

/** (1.95) The Atlas's countries, as the places a section can be about. */
object PlaceBooks {

    private val json = Json { ignoreUnknownKeys = true }

    fun demonyms(text: String): Map<String, Map<String, List<String>>> {
        val f = json.decodeFromString(DemonymsFile.serializer(), text)
        require(f.format == "slothllama-demonyms") { "Not the demonyms file" }
        return f.d
    }

    /**
     * Every country with its names, capital, biggest cities and what its people are called; and the
     * place names more than one country has (a city or a province by the same name), which a
     * section leaves out unless you add them.
     */
    fun build(
        countries: List<AtlasCountry>,
        places: List<AtlasPlace>,
        subdivisions: List<AtlasSubdivision>,
        demonyms: Map<String, Map<String, List<String>>>
    ): PlaceBook {
        val owners = HashMap<String, MutableSet<String>>()
        fun own(name: String?, a3: String) {
            val k = name?.let(Sections::fold)?.takeIf { it.length >= 2 } ?: return
            owners.getOrPut(k) { HashSet() } += a3
        }
        places.forEach { own(it.name, it.a3) }
        subdivisions.forEach { own(it.name, it.a3); own(it.en, it.a3) }
        countries.forEach { own(it.capital?.name, it.a3) }
        val shared = owners.filterValues { it.size > 1 }.mapValues { (_, v) -> v.sorted() }

        val cities = places.groupBy { it.a3 }
        val facts = countries.filter { it.type != "Indeterminate" && it.a3.length == 3 }.map { c ->
            val n = c.names
            PlaceFacts(
                a3 = c.a3, a2 = c.a2, english = c.english,
                names = listOfNotNull(n.es?.let { "es" to it }, n.fr?.let { "fr" to it }, n.de?.let { "de" to it }, n.it?.let { "it" to it },
                    n.zh?.let { "zh" to it }, n.zht?.let { "zht" to it }, n.ja?.let { "ja" to it }, n.ko?.let { "ko" to it }).toMap(),
                capital = c.capital?.name,
                capitalNames = c.capital?.names?.let { cn ->
                    listOfNotNull(cn.es?.let { "es" to it }, cn.fr?.let { "fr" to it }, cn.de?.let { "de" to it }, cn.it?.let { "it" to it },
                        cn.zh?.let { "zh" to it }, cn.zht?.let { "zht" to it }, cn.ja?.let { "ja" to it }, cn.ko?.let { "ko" to it }).toMap()
                }.orEmpty(),
                cities = cities[c.a3].orEmpty().filter { it.kind != "capital" && it.name != c.capital?.name }.sortedBy { it.rank }.map { it.name }.distinct().take(6),
                demonyms = demonyms[c.a3].orEmpty(),
                continent = c.continent, subregion = c.subregion, pop = c.pop
            )
        }
        return PlaceBook(facts, shared)
    }
}
