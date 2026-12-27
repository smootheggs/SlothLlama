package app.localmind.assistant.data.atlas

import app.localmind.assistant.domain.atlas.AtlasFacts
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.localmind.assistant.domain.atlas.AtlasCountry
import app.localmind.assistant.domain.atlas.AtlasFiles
import app.localmind.assistant.domain.atlas.AtlasPlace
import app.localmind.assistant.domain.atlas.AtlasSubdivision
import app.localmind.assistant.domain.atlas.EqualEarth
import app.localmind.assistant.domain.atlas.PlaceFinder
import app.localmind.assistant.domain.atlas.Rings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** A country or subdivision's outline, projected (Equal Earth), with its box and area. */
class Outline(val rings: Rings, val bounds: FloatArray, val areaKm2: Double)

/** The world as the Atlas draws it: countries in order, their outlines, and the places. */
class AtlasWorld(
    val countries: List<AtlasCountry>,
    val outlines: List<Outline>,
    val places: List<AtlasPlace>
) {
    val byA3: Map<String, AtlasCountry> = countries.associateBy { it.a3 }
    val indexOf: Map<String, Int> = countries.withIndex().associate { (i, c) -> c.a3 to i }
    val capitals: List<AtlasPlace> = places.filter { it.kind == "capital" }
    /** (2.87) Which names the map places first; worked out once, not on every frame. */
    val labelOrder: List<AtlasCountry> = AtlasFacts.labelOrder(countries) { outlines.getOrNull(it)?.areaKm2 ?: 0.0 }
}

/** A country's subdivisions and their outlines, in the same order. */
class AtlasRegions(val a3: String, val subdivisions: List<AtlasSubdivision>, val outlines: List<Outline>)

/** The map's look: Night (dark), White, or Paper (an old atlas's cream and sepia). */
enum class AtlasStyle(val key: String, val label: String) {
    NIGHT("night", "Night"), WHITE("white", "White"), PAPER("paper", "Paper");

    companion object {
        fun of(key: String?): AtlasStyle = entries.firstOrNull { it.key == key } ?: NIGHT
    }
}

/**
 * The Atlas's settings: its look, the shaded relief, the language of its labels, and which of your
 * places are pinned (today's stories, your books).
 */
data class AtlasPrefs(
    val style: AtlasStyle = AtlasStyle.NIGHT,
    val relief: Boolean = true,
    val labels: String = "en",
    val stories: Boolean = false,
    val books: Boolean = false
)

/**
 * The Atlas's data, from the app's own assets (nothing is downloaded): Natural Earth's countries,
 * subdivisions and places, and flag-icons' flags. Read once, off the main thread, when first asked.
 */
/** A search result: a country, or a place or subdivision in one. */
data class AtlasHit(val a3: String, val title: String, val detail: String, val subIndex: Int = -1)

@Singleton
class AtlasRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val lock = Mutex()
    private var world: AtlasWorld? = null
    private var subdivisions: List<AtlasSubdivision>? = null
    private var subOutlines: List<Rings>? = null
    private var finder: PlaceFinder? = null
    private var placeBook: app.localmind.assistant.domain.edition.PlaceBook? = null
    private val regions = HashMap<String, AtlasRegions>()
    private val flags = object : LruCache<String, ImageBitmap>(80) {}
    private val prefs = context.getSharedPreferences("atlas", Context.MODE_PRIVATE)

    // Before 1.35 the map was dark or white ("light"); that choice carries over.
    private val _prefs = MutableStateFlow(
        AtlasPrefs(
            style = prefs.getString(KEY_STYLE, null)?.let(AtlasStyle::of)
                ?: if (prefs.getBoolean(KEY_LIGHT, false)) AtlasStyle.WHITE else AtlasStyle.NIGHT,
            relief = prefs.getBoolean(KEY_RELIEF, true),
            labels = prefs.getString(KEY_LABELS, "en") ?: "en",
            stories = prefs.getBoolean(KEY_STORIES, false),
            books = prefs.getBoolean(KEY_BOOKS, false)
        )
    )
    val settings: StateFlow<AtlasPrefs> = _prefs.asStateFlow()

    fun setStyle(style: AtlasStyle) {
        prefs.edit().putString(KEY_STYLE, style.key).apply()
        _prefs.value = _prefs.value.copy(style = style)
    }

    fun setRelief(on: Boolean) {
        prefs.edit().putBoolean(KEY_RELIEF, on).apply()
        _prefs.value = _prefs.value.copy(relief = on)
    }

    /** Today's stories pinned on the map, or not. */
    fun setStories(on: Boolean) {
        prefs.edit().putBoolean(KEY_STORIES, on).apply()
        _prefs.value = _prefs.value.copy(stories = on)
    }

    /** Your books pinned where they're set, or not. */
    fun setBooks(on: Boolean) {
        prefs.edit().putBoolean(KEY_BOOKS, on).apply()
        _prefs.value = _prefs.value.copy(books = on)
    }

    private val reliefLock = Mutex()
    private var reliefImage: ImageBitmap? = null

    /**
     * Natural Earth's shaded relief, already projected to Equal Earth (5120 × 2492): white where
     * slopes catch the light, black where they're in shadow, clear on flat land and water. Kept in
     * graphics memory (a hardware bitmap), read once.
     */
    suspend fun relief(): ImageBitmap? = reliefLock.withLock {
        reliefImage ?: withContext(Dispatchers.IO) {
            runCatching {
                val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE }
                context.assets.open("atlas/relief.webp").use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
            }.onFailure { Log.w(TAG, "The shaded relief didn't open", it) }.getOrNull()
        }.also { reliefImage = it }
    }

    fun setLabels(lang: String) {
        prefs.edit().putString(KEY_LABELS, lang).apply()
        _prefs.value = _prefs.value.copy(labels = lang)
    }

    private fun asset(name: String): ByteArray = context.assets.open("atlas/$name").use { it.readBytes() }

    private fun outline(rings: Rings): Outline {
        val projected = EqualEarth.project(rings)
        return Outline(projected, EqualEarth.bounds(projected), EqualEarth.areaKm2(projected))
    }

    suspend fun world(): AtlasWorld = lock.withLock {
        world ?: withContext(Dispatchers.Default) {
            val countries = AtlasFiles.countries(String(asset("countries.json"), Charsets.UTF_8))
            val shapes = AtlasFiles.shapes(asset("countries.bin"))
            require(shapes.size == countries.size) { "The Atlas's outlines don't match its countries" }
            val places = AtlasFiles.places(String(asset("places.json"), Charsets.UTF_8))
            AtlasWorld(countries, shapes.map(::outline), places)
        }.also { world = it }
    }

    private suspend fun allSubdivisions(): Pair<List<AtlasSubdivision>, List<Rings>> {
        val subs = subdivisions
        val shapes = subOutlines
        if (subs != null && shapes != null) return subs to shapes
        return withContext(Dispatchers.Default) {
            val s = AtlasFiles.subdivisions(String(asset("subdivisions.json"), Charsets.UTF_8))
            val o = AtlasFiles.shapes(asset("subdivisions.bin"))
            require(o.size == s.size) { "The Atlas's subdivision outlines don't match" }
            s to o
        }.also { (s, o) ->
            subdivisions = s
            subOutlines = o
        }
    }

    /** A country's subdivisions (provinces, states…) with their outlines. */
    suspend fun regions(a3: String): AtlasRegions = lock.withLock {
        regions[a3] ?: run {
            val (subs, shapes) = allSubdivisions()
            withContext(Dispatchers.Default) {
                val picked = subs.indices.filter { subs[it].a3 == a3 }
                AtlasRegions(a3, picked.map { subs[it] }, picked.map { outline(shapes[it]) })
            }.also { regions[a3] = it }
        }
    }

    /** Every subdivision's names (no outlines): for search. */
    suspend fun subdivisionNames(): List<AtlasSubdivision> = lock.withLock { allSubdivisions().first }

    /** Finds the places a text names (for the edition, the Reader and SlothBooks). */
    /**
     * (1.86) Countries, then cities, then provinces and states whose names (in any language the
     * atlas has) contain [query], case and accents ignored: the Atlas's search and search
     * everything's. At most [limit].
     */
    suspend fun find(query: String, limit: Int = 40): List<AtlasHit> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val w = world()
        val subs = subdivisionNames()
        return withContext(Dispatchers.Default) {
            val f = PlaceFinder.fold(q)
            fun hits(names: List<String>) = names.any { PlaceFinder.fold(it).contains(f) }
            val countries = w.countries.filter { hits(listOf(it.name, it.english) + it.names.all()) }
                .sortedBy { if (PlaceFinder.fold(it.english).startsWith(f)) 0 else 1 }
                .map { AtlasHit(it.a3, it.english, listOf(it.capital?.name, it.subregion).filter { s -> !s.isNullOrBlank() }.joinToString(" · ")) }
            val cities = w.places.filter { hits(listOf(it.name) + it.names.all()) }.sortedBy { it.rank }.take(12)
                .map { AtlasHit(it.a3, it.name, (w.byA3[it.a3]?.english ?: it.a3) + if (it.kind == "capital") " · capital" else "") }
            val regions = subs.withIndex().filter { (_, s) -> hits(listOf(s.name, s.english) + s.names.all()) }.take(20)
                .map { (_, s) -> AtlasHit(s.a3, s.english, listOfNotNull(s.type.ifBlank { null }, w.byA3[s.a3]?.english).joinToString(" · ")) }
            (countries + cities + regions).distinctBy { it.a3 + it.title }.take(limit)
        }
    }

    /**
     * (1.95) The countries as places an Express section can be about: their names, capitals, biggest
     * cities and what their people are called (demonyms.json), read without the outlines.
     */
    suspend fun placeBook(): app.localmind.assistant.domain.edition.PlaceBook = lock.withLock {
        placeBook ?: withContext(Dispatchers.Default) {
            val countries = world?.countries ?: AtlasFiles.countries(String(asset("countries.json"), Charsets.UTF_8))
            val places = world?.places ?: AtlasFiles.places(String(asset("places.json"), Charsets.UTF_8))
            val subs = subdivisions ?: AtlasFiles.subdivisions(String(asset("subdivisions.json"), Charsets.UTF_8))
            val demonyms = runCatching { app.localmind.assistant.domain.edition.PlaceBooks.demonyms(String(asset("demonyms.json"), Charsets.UTF_8)) }
                .onFailure { Log.w(TAG, "No demonyms", it) }.getOrDefault(emptyMap())
            app.localmind.assistant.domain.edition.PlaceBooks.build(countries, places, subs, demonyms)
        }.also { placeBook = it }
    }

    suspend fun finder(): PlaceFinder {
        finder?.let { return it }
        val w = world()
        val subs = subdivisionNames()
        return withContext(Dispatchers.Default) { PlaceFinder(w.countries, w.places, subs) }.also { finder = it }
    }

    /** A flag, drawn from the app's own PNGs (96×72). */
    suspend fun flag(code: String): ImageBitmap? {
        if (code.isBlank() || !code.all { it.isLetter() || it == '-' }) return null
        flags.get(code)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching { context.assets.open("atlas/flags/$code.png").use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }
                .onFailure { Log.w(TAG, "No flag for $code") }
                .getOrNull()
        }?.also { flags.put(code, it) }
    }

    companion object {
        private const val TAG = "AtlasRepository"
        private const val KEY_LIGHT = "light"
        private const val KEY_STYLE = "style"
        private const val KEY_RELIEF = "relief"
        private const val KEY_LABELS = "labels"
        private const val KEY_STORIES = "pin_stories"
        private const val KEY_BOOKS = "pin_books"
    }
}
