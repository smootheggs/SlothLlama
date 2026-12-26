package app.localmind.assistant.ui.edition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.ask.AskInbox
import app.localmind.assistant.data.ask.LaunchRequest
import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.core.CoreWordsRepository
import app.localmind.assistant.data.desk.DeskStore
import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.data.dictionary.DictionaryEntry
import app.localmind.assistant.data.dictionary.Segment
import app.localmind.assistant.data.dictionary.WordLookup
import app.localmind.assistant.data.edition.EditionEntry
import app.localmind.assistant.data.edition.EditionStore
import app.localmind.assistant.data.lobster.LobsterMailbox
import app.localmind.assistant.data.lobster.OrderKind
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.data.persona.PersonaRepository
import app.localmind.assistant.data.persona.TutorLevelStore
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.domain.core.CoreLanguage
import app.localmind.assistant.domain.core.CoreWords
import app.localmind.assistant.domain.edition.Briefs
import app.localmind.assistant.domain.edition.CornerLanguage
import app.localmind.assistant.domain.edition.Coverages
import app.localmind.assistant.domain.edition.EdCorner
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.KeyWord
import app.localmind.assistant.domain.edition.MarketTile
import app.localmind.assistant.domain.edition.Roundups
import app.localmind.assistant.domain.edition.Ticker
import app.localmind.assistant.domain.edition.SavedEdition
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.persona.Persona
import app.localmind.assistant.domain.persona.SpeechLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A corner story opened: the text split into words (with readings, for Chinese) and its key words. */
data class StoryView(
    val corner: EdCorner,
    val story: EdStory,
    val language: CornerLanguage?,
    /** The title and each paragraph as pieces; one piece each for a language without readings. */
    val title: List<Segment>,
    val paras: List<List<Segment>>,
    /** The source's own English for each paragraph ("" where it gives none). */
    val english: List<String>,
    val keyWords: List<KeyWord>,
    val idiom: KeyWord?,
    /** "Words above HSK 2 are underlined: your level in Settings → Tutors." */
    val levelNote: String,
    /** Words above your level, to underline faintly. */
    val hard: Set<String>,
    /** (2.66) How much of it you know (Mandarin, Cantonese, French); null where it can't be told. */
    val coverage: app.localmind.assistant.domain.study.Reading.Coverage? = null,
    /** (2.66) The words you don't know yet, as written (Chinese: to underline on request). */
    val newWords: Set<String> = emptySet(),
    /** (2.66) Where those words are in each paragraph and the title (French), to underline on request. */
    val newRanges: List<List<IntRange>> = emptyList(),
    val newInTitle: List<IntRange> = emptyList()
)

/** The edition: the paper, the desk, the language corners, the archive and the settings sent to the Lobster. */
/** (2.66) A French word as written, apostrophes and hyphens included ("l'enfant", "peut-être"). */
private val FRENCH_WORD = Regex("[\\p{L}'’-]+")

@HiltViewModel
class EditionViewModel @Inject constructor(
    private val store: EditionStore,
    private val mailbox: LobsterMailbox,
    private val desk: DeskStore,
    private val dictionary: ChineseDictionary,
    private val core: CoreWordsRepository,
    private val flashcards: FlashcardRepository,
    private val levels: TutorLevelStore,
    private val style: ChineseStyleStore,
    private val askInbox: AskInbox,
    private val attachments: AttachmentStore,
    private val atlas: app.localmind.assistant.data.atlas.AtlasRepository,
    private val later: app.localmind.assistant.data.later.ReadingList,
    private val sender: app.localmind.assistant.data.edition.ExpressSender,
    private val sync: app.localmind.assistant.data.sync.DeviceSync,
    personas: PersonaRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val meaning: app.localmind.assistant.data.meaning.MeaningModel,
    private val grouping: app.localmind.assistant.data.edition.ExpressGrouping,
    private val writer: app.localmind.assistant.data.edition.ExpressWriter,
    private val spectrumBook: app.localmind.assistant.data.edition.SpectrumBook,
    private val japanese: app.localmind.assistant.data.japanese.JapaneseDictionary
) : ViewModel() {

    /** (1.96) Your devices in step: who could print the paper. */
    val devices: StateFlow<app.localmind.assistant.data.sync.DevicesState> = sync.state

    val setup: StateFlow<EditionSetup> = store.setup
    val entries: StateFlow<List<EditionEntry>> = store.entries
    val latest: StateFlow<SavedEdition?> = store.latest
    /** (1.54.2) The papers have been read from storage. */
    val ready: StateFlow<Boolean> = store.ready

    /**
     * (1.54.2) What the Lobster says about today's edition when it hasn't come out ("Morning edition
     * is late: … Trying again at 07:45"), from its sealed status file; only a status written today.
     */
    val lobsterNote: StateFlow<String?> = mailbox.state.map { m ->
        val st = m.status ?: return@map null
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now(zone)
        if (java.time.Instant.ofEpochMilli(st.at).atZone(zone).toLocalDate() != today) null else Editions.lobsterNote(st.edition)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val personas: StateFlow<List<Persona>> = personas.personas.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _chosen = MutableStateFlow<SavedEdition?>(null)
    /** The edition on the page: one picked from the archive, or the latest. */
    val shown: StateFlow<SavedEdition?> = combine(_chosen, store.latest) { c, l -> c ?: l }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The markets strip, worked out from SlothDesk's latest prices: (2.6) the series the settings choose. */
    val tiles: StateFlow<List<MarketTile>> = combine(desk.prices, store.setup) { b, st ->
        b?.series?.mapValues { (_, s) -> Triple(s.kind, s.dates, if (s.kind == "bars") s.closes else s.values) }
            ?.let { Editions.marketTiles(it, st.strip) }.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** (2.6) SlothDesk's price series the strip can show, by name. */
    val series: StateFlow<List<String>> = desk.prices.map { b -> b?.series?.keys?.sorted().orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _story = MutableStateFlow<StoryView?>(null)
    val story: StateFlow<StoryView?> = _story.asStateFlow()

    /** Corner headlines split into words with readings, by story key (filled as they're worked out). */
    private val _places = MutableStateFlow<Map<String, app.localmind.assistant.domain.atlas.PlaceHit>>(emptyMap())
    /** The place each story names most, by story key: found on the tablet with the Atlas's names. */
    val places: StateFlow<Map<String, app.localmind.assistant.domain.atlas.PlaceHit>> = _places.asStateFlow()

    private val _heads = MutableStateFlow<Map<String, List<Segment>>>(emptyMap())
    val heads: StateFlow<Map<String, List<Segment>>> = _heads.asStateFlow()

    private val _pinyin = MutableStateFlow(style.style.value.romanization)
    /** Pinyin or Jyutping over the words. */
    val readings: StateFlow<Boolean> = _pinyin.asStateFlow()

    private val _traditional = MutableStateFlow(style.style.value.script == ChineseScript.TRADITIONAL)
    val traditional: StateFlow<Boolean> = _traditional.asStateFlow()

    private val _lookup = MutableStateFlow<WordLookup?>(null)
    val lookup: StateFlow<WordLookup?> = _lookup.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var lookupJob: Job? = null

    private var started = false

    /** (1.95) The Atlas's countries as places a section can be about; null until read. */
    private val _book = MutableStateFlow<app.localmind.assistant.domain.edition.PlaceBook?>(null)
    val book: StateFlow<app.localmind.assistant.domain.edition.PlaceBook?> = _book.asStateFlow()

    /** (1.95) Sections tried: the Lobster's answer for each (by section key), and those still waited for. */
    val tries: StateFlow<Map<String, app.localmind.assistant.domain.edition.TryOut>> = store.tries
    val trying: StateFlow<Map<String, Long>> = store.trying

    /** (1.95) The Lobster's version, as its status says ("1.17.0"); null until it has said. */
    val lobsterVersion: StateFlow<String?> = mailbox.state.map { it.status?.version?.takeIf { v -> v.isNotBlank() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // (2.8) The newest paper grouped across languages, when the meaning model is there.
        grouping.start()
        // (2.9) And its summaries written and checked, on this tablet.
        writer.start()
        viewModelScope.launch {
            store.load()
            runCatching { desk.load() }
            // (1.95) Every section has a key (they're found by it when edited), Atlas or not.
            if (store.setup.value.plan.sections.any { it.id.isBlank() }) {
                store.saveSetup { app.localmind.assistant.domain.edition.Sections.withIds(it, ::newSectionId) }
            }
            // (1.97) A followed story's section folds away when its week is over.
            if (app.localmind.assistant.domain.edition.StoryRules.expire(store.setup.value, System.currentTimeMillis()) != null) {
                store.saveSetup { st -> app.localmind.assistant.domain.edition.StoryRules.expire(st, System.currentTimeMillis()) ?: st }
            }
            // Older settings are brought up to date once, with the Atlas's words for their sections;
            // they're then changed since they were sent, so the settings say to send them.
            val b = runCatching { atlas.placeBook() }.getOrNull() ?: return@launch
            _book.value = b
            if (store.setup.value.shape < app.localmind.assistant.domain.edition.Sections.SHAPE) {
                store.saveSetup { st ->
                    val up = app.localmind.assistant.domain.edition.Sections.upgrade(st, b, ::newSectionId)
                    if (st.sentAt > 0) up.copy(changedAt = System.currentTimeMillis()) else up
                }
            }
        }
    }

    /** The edition page is open: corner headlines get their readings (the dictionary loads only then). */
    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            shown.collect { s ->
                s?.let {
                    placesFor(it)
                    headsFor(it)
                }
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    // --- the paper ---

    fun openEdition(entry: EditionEntry) = viewModelScope.launch {
        _chosen.value = store.paper(entry.file)
    }

    fun showLatest() {
        _chosen.value = null
    }

    fun delete(entry: EditionEntry) = viewModelScope.launch {
        if (_chosen.value?.edition?.id == entry.id) _chosen.value = null
        store.delete(entry.file)
    }

    fun setRead(story: EdStory, read: Boolean) = viewModelScope.launch {
        val id = shown.value?.edition?.id ?: return@launch
        val next = store.setRead(id, Editions.storyKey(story), read)
        if (_chosen.value?.edition?.id == id) _chosen.value = next
    }

    /** A section's stories all read (or all unread again). */
    fun setReadAll(stories: List<EdStory>, read: Boolean) = viewModelScope.launch {
        val id = shown.value?.edition?.id ?: return@launch
        val next = store.setReadMany(id, stories.map(Editions::storyKey), read)
        if (_chosen.value?.edition?.id == id) _chosen.value = next
    }

    /** Links on the Later shelf (not archived), so a story's bookmark shows it's saved. */
    val shelved: StateFlow<Set<String>> = later.items
        .map { items -> items.filterNot { it.archived }.map { it.url }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** A story the Lobster's tab (clean) or the Atlas (as a tap) asked to open, until it's opened. */
    val openAsk: StateFlow<EditionStore.OpenAsk?> = store.openAsk

    /** A story in a kept paper by its link (newest first), or null. */
    suspend fun storyFor(url: String): EdStory? = store.findNews(url)?.second

    fun openAnswered() = store.openAnswered()

    /** The reader's reference for a story read clean: "paper file|story key"; null if it can't be. */
    fun cleanRef(story: EdStory): String? {
        if (!Editions.hasClean(story)) return null
        // (2.12) A breaking story (or one of its articles) opens from the breaking stories kept.
        val key = Editions.storyKey(story)
        if (store.breaking.value.any { b -> Editions.storyKey(b.out.story) == key || b.out.story.articles.any { Editions.storyKey(it) == key } }) {
            return app.localmind.assistant.domain.edition.Breaking.FILE + "|" + key
        }
        val id = shown.value?.edition?.id ?: return null
        val file = store.entries.value.firstOrNull { it.id == id }?.file ?: return null
        return file + "|" + Editions.storyKey(story)
    }

    /** The reader's reference for a story by its link, in whichever kept paper has it. */
    suspend fun cleanRefFor(url: String): String? {
        val (file, story) = store.findNews(url) ?: return null
        return if (Editions.hasClean(story)) file + "|" + Editions.storyKey(story) else null
    }

    /** What a tap on this outlet's stories does, here on the tablet only (not part of the Lobster's plan). */
    fun setTap(story: EdStory, clean: Boolean) = viewModelScope.launch {
        store.saveSetup { Editions.withTap(it, story.outlet, clean) }
    }

    fun say(message: String) {
        _message.value = message
    }

    /** (2.1) A story's text as it's asked about (the app's Ask): its clean text, or its summary. */
    fun storyText(story: EdStory): String = buildString {
        append(story.title).append("\n\n")
        if (Editions.hasClean(story)) append(Editions.cleanText(story, asides = false)) else append(story.summary)
        if (story.outlet.isNotBlank()) append("\n\n(").append(story.outlet).append(")")
        if (story.url.isNotBlank()) append("\n").append(story.url)
    }.trim().take(MAX_ASK_CHARS)

    /**
     * The story on the Later shelf: at once when its clean text came with the paper; otherwise the
     * Lobster fetches the whole article (SlothLlama itself never goes online).
     */
    fun keepForLater(story: EdStory) = viewModelScope.launch {
        if (Editions.hasClean(story)) {
            _message.value = runCatching {
                withContext(Dispatchers.IO) { later.keepText(story.title, story.url, Editions.cleanText(story)) }
                "Saved for later 🦥"
            }.getOrElse { it.message ?: "Couldn't save it" }
            return@launch
        }
        if (story.url.isBlank()) {
            _message.value = "This story has no link to fetch"
            return@launch
        }
        _message.value = runCatching {
            mailbox.send(OrderKind.FETCH, story.url, deliver = "later")
            "The Lobster will fetch it to Later"
        }.getOrElse { it.message ?: "Couldn't send the order" }
    }

    /**
     * (2.10) The whole story on Later as one text: its checked summary (when written), the sources
     * numbered with their links, and every article that came clean. Saved again, it's updated.
     */
    fun keepStoryForLater(story: EdStory) = viewModelScope.launch {
        if (story.url.isBlank()) {
            _message.value = "This story has no link to keep it by"
            return@launch
        }
        val brief = shown.value?.brief(Editions.storyKey(story))
        _message.value = runCatching {
            withContext(Dispatchers.IO) {
                val text = Briefs.storyText(story, brief, Coverages.of(story, store.setup.value))
                later.keepText(story.title, Briefs.storyLink(story), text)
            }
            "The whole story is on Later 🦥"
        }.getOrElse { it.message ?: "Couldn't save it" }
    }

    private suspend fun placesFor(s: SavedEdition) {
        val finder = runCatching { atlas.finder() }.getOrNull() ?: return
        _places.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            s.stories.mapNotNull { st ->
                val text = st.title + "\n" + st.summary + "\n" + st.paras.joinToString("\n") { it.t }
                finder.find(text, 1).firstOrNull()?.let { Editions.storyKey(st) to it }
            }.toMap()
        }
    }

    private suspend fun headsFor(s: SavedEdition) {
        val out = HashMap<String, List<Segment>>()
        for (c in s.edition.corners) {
            val lang = CornerLanguage.of(c.lang) ?: continue
            if (!lang.isChinese) continue
            for (story in c.stories) {
                out[Editions.storyKey(story)] = runCatching { dictionary.segment(story.title, speech(lang)) }.getOrDefault(listOf(Segment(story.title, null, null)))
            }
        }
        _heads.value = out
    }

    private fun speech(lang: CornerLanguage): SpeechLanguage = when (lang) {
        CornerLanguage.MANDARIN -> SpeechLanguage.MANDARIN
        CornerLanguage.CANTONESE -> SpeechLanguage.CANTONESE
        CornerLanguage.JAPANESE -> SpeechLanguage.JAPANESE
        CornerLanguage.FRENCH -> SpeechLanguage.FRENCH
        CornerLanguage.GERMAN -> SpeechLanguage.GERMAN
        CornerLanguage.SPANISH -> SpeechLanguage.SPANISH
        CornerLanguage.ITALIAN -> SpeechLanguage.ITALIAN
    }

    // --- a corner story ---

    fun openStory(corner: EdCorner, story: EdStory) = viewModelScope.launch {
        val lang = CornerLanguage.of(corner.lang)
        setRead(story, true)
        _story.value = build(corner, story, lang)
    }

    fun closeStory() {
        _story.value = null
        dismissLookup()
    }

    private val _coverage = MutableStateFlow<Map<String, app.localmind.assistant.domain.study.Reading.Coverage>>(emptyMap())
    /** (2.66) How much of each corner story you know, by story key, once measured. */
    val coverage: StateFlow<Map<String, app.localmind.assistant.domain.study.Reading.Coverage>> = _coverage.asStateFlow()

    private val readingPrefs = context.getSharedPreferences("corner_reading", android.content.Context.MODE_PRIVATE)
    private val _countGrammar = MutableStateFlow(readingPrefs.getBoolean("count_grammar", false))
    /** (2.68) Whether coverage counts grammar words (的, 嘅, le, de…); off unless you turn it on. Remembered. */
    val countGrammar: StateFlow<Boolean> = _countGrammar.asStateFlow()

    fun setCountGrammar(on: Boolean) {
        _countGrammar.value = on
        readingPrefs.edit().putBoolean("count_grammar", on).apply()
    }

    /** (2.66) Measures a corner's stories (Mandarin, Cantonese, French; 2.69 Japanese) for their badges, once each. */
    fun measureCorner(corner: EdCorner) = viewModelScope.launch {
        val lang = CornerLanguage.of(corner.lang) ?: return@launch
        if (!lang.isChinese && lang != CornerLanguage.FRENCH && lang != CornerLanguage.JAPANESE) return@launch
        for (st in corner.stories) {
            val key = Editions.storyKey(st)
            if (key in _coverage.value) continue
            val m = runCatching { measure(st, lang) }.getOrNull() ?: continue
            m.coverage?.let { c -> _coverage.value = _coverage.value + (key to c) }
        }
    }

    /** What [measure] finds: the coverage, the new words as written, and (French) where they are. */
    private class Measured(
        val coverage: app.localmind.assistant.domain.study.Reading.Coverage?,
        val newWords: Set<String>,
        val ranges: List<List<IntRange>>,
        val titleRanges: List<IntRange>
    )

    /**
     * (2.66) Known means a flashcard FSRS expects to last three weeks or more (2.68: and that you'd
     * still recall today with 80% or better), or a core word you marked known. Chinese words come from the dictionary's segmentation (names left out); French
     * words are matched to the Core words list's dictionary forms, so a plural or a tense counts as
     * the word.
     */
    private suspend fun measure(story: EdStory, lang: CornerLanguage): Measured? {
        val paras = story.paras.map { it.t }.ifEmpty { listOf(story.summary) }.filter { it.isNotBlank() }
        val study = when (lang) {
            CornerLanguage.MANDARIN -> StudyLanguage.MANDARIN
            CornerLanguage.CANTONESE -> StudyLanguage.CANTONESE
            CornerLanguage.FRENCH -> StudyLanguage.FRENCH
            CornerLanguage.JAPANESE -> StudyLanguage.JAPANESE
            else -> return null
        }
        val cards = runCatching { flashcards.cards.first().filter { it.language == study } }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        val mature = cards.filter { c ->
            val m = app.localmind.assistant.data.study.CardMemory.decode(c.memory) ?: return@filter false
            val days = ((now - m.lastReview) / 86_400_000.0).coerceAtLeast(0.0)
            app.localmind.assistant.domain.study.Reading.isKnown(m.stability, app.localmind.assistant.data.study.Scheduler.retrievability(days, m.stability))
        }.map { it.term }
        if (lang.isChinese) {
            val speech = speech(lang)
            val list = runCatching { core.load(if (lang == CornerLanguage.MANDARIN) CoreLanguage.MANDARIN else CoreLanguage.CANTONESE) }.getOrNull()
            val known = HashSet<String>(mature)
            list?.words?.forEach { w ->
                if (core.markOf(list.language, w) == app.localmind.assistant.domain.core.CoreMark.KNOWN) { known += w.word; w.traditional?.let { known += it } }
            }
            val segs = (listOf(story.title) + paras).flatMap { dictionary.segment(it, speech) }
            val words = segs.filter { it.reading != null }
            val names = words.filter { it.reading?.firstOrNull()?.isUpperCase() == true }.map { it.text }.toSet()
            val found = words.mapIndexed { i, sg -> app.localmind.assistant.domain.study.Reading.Found(sg.text, i, sg.text.length) }
            val knownForms = known + words.filter { sg -> sg.traditional?.let { it in known } == true || sg.simplified?.let { it in known } == true }.map { it.text }
            val grammar = if (lang == CornerLanguage.MANDARIN) app.localmind.assistant.domain.study.GrammarWords.MANDARIN else app.localmind.assistant.domain.study.GrammarWords.CANTONESE
            val cov = app.localmind.assistant.domain.study.Reading.coverage(found, knownForms, names, grammar)
            return Measured(cov, cov?.newWords?.map { it.first }?.toSet().orEmpty(), emptyList(), emptyList())
        }
        if (lang == CornerLanguage.JAPANESE) return measureJapanese(story.title, paras, mature.toSet())
        val list = runCatching { core.load(CoreLanguage.FRENCH) }.getOrNull() ?: return null
        fun bare(t: String) = listOf("le/la ", "le ", "la ", "les ", "l'", "l’").firstOrNull { t.startsWith(it) }?.let { t.removePrefix(it) } ?: t
        val known = HashSet<String>()
        mature.forEach { known += CoreWords.fold(bare(it.trim())) }
        list.words.forEach { w -> if (core.markOf(list.language, w) == app.localmind.assistant.domain.core.CoreMark.KNOWN) known += CoreWords.fold(w.word) }
        // Each word's dictionary form (folded); a capitalised word the list doesn't have is a name.
        fun tokens(text: String): List<Triple<String, IntRange, Boolean>> = FRENCH_WORD.findAll(text).mapNotNull { m ->
            val raw = m.value.replace('’', '\'')
            val cut = raw.lastIndexOf('\'').let { if (it >= 0) it + 1 else 0 }
            val w = raw.substring(cut).trim('-')
            if (w.length < 3) return@mapNotNull null
            val start = m.range.first + cut + raw.substring(cut).indexOf(w)
            val entry = list.index[CoreWords.fold(w)]?.firstOrNull()?.let { list.words[it] }
            val name = entry == null && w[0].isUpperCase()
            Triple(CoreWords.fold(entry?.word ?: w), start until start + w.length, name)
        }.toList()
        val titleTokens = tokens(story.title)
        val paraTokens = paras.map(::tokens)
        val all = titleTokens + paraTokens.flatten()
        val names = all.filter { it.third }.map { it.first }.toSet()
        val found = all.mapIndexed { i, t -> app.localmind.assistant.domain.study.Reading.Found(t.first, i, 1) }
        val grammar = app.localmind.assistant.domain.study.GrammarWords.FRENCH.mapTo(HashSet()) { CoreWords.fold(it) }
        val cov = app.localmind.assistant.domain.study.Reading.coverage(found, known, names, grammar)
        val fresh = cov?.newWords?.map { it.first }?.toSet().orEmpty()
        fun ranges(ts: List<Triple<String, IntRange, Boolean>>) = ts.filter { it.first in fresh }.map { it.second }
        return Measured(cov, fresh, paraTokens.map(::ranges), ranges(titleTokens))
    }

    /**
     * (2.69) Japanese: the text as dictionary words (TinySegmenter's breaks, the dictionary's
     * longest match, endings undone), each counted by its dictionary entry; known when any of
     * the entry's forms is a known card. There's no Japanese core list yet, so only cards count.
     */
    private suspend fun measureJapanese(title: String, paras: List<String>, cards: Set<String>): Measured? {
        if (!japanese.isAvailable) return null
        val titleHits = japanese.wordsIn(title)
        val paraHits = paras.map { japanese.wordsIn(it) }
        val all = titleHits + paraHits.flatten()
        fun forms(e: app.localmind.assistant.data.japanese.JaEntry) = e.kanji + e.kana
        val known = all.filter { h -> forms(h.entry).any { it in cards } }.mapTo(HashSet()) { it.entry.headword }
        val grammar = all.filter { h -> forms(h.entry).any { it in app.localmind.assistant.domain.study.GrammarWords.JAPANESE } }.mapTo(HashSet()) { it.entry.headword }
        val found = all.mapIndexed { i, h -> app.localmind.assistant.domain.study.Reading.Found(h.entry.headword, i, h.length) }
        val cov = app.localmind.assistant.domain.study.Reading.coverage(found, known, emptySet(), grammar)
        val fresh = cov?.newWords?.map { it.first }?.toSet().orEmpty()
        fun ranges(hits: List<app.localmind.assistant.domain.japanese.JaSplit.Hit<app.localmind.assistant.data.japanese.JaEntry>>) =
            hits.filter { it.entry.headword in fresh }.map { it.at until it.at + it.length }
        return Measured(cov, fresh, paraHits.map(::ranges), ranges(titleHits))
    }

    private suspend fun known(language: StudyLanguage): Set<String> =
        runCatching { flashcards.cards.first().filter { it.language == language }.map { it.term }.toSet() }.getOrDefault(emptySet())

    private suspend fun build(corner: EdCorner, story: EdStory, lang: CornerLanguage?): StoryView {
        val paras = story.paras.ifEmpty { if (story.summary.isNotBlank()) listOf(app.localmind.assistant.domain.edition.EdPara(story.summary)) else emptyList() }
        val english = paras.map { it.en }
        val level = lang?.let { levels.levels.value[speech(it)] }
        if (lang != null && lang.isChinese) {
            val speech = speech(lang)
            val title = dictionary.segment(story.title, speech)
            val body = paras.map { dictionary.segment(it.t, speech) }
            val words = (title + body.flatten()).filter { it.reading != null }.map { Triple(it.text, it.reading.orEmpty(), it.meaning.orEmpty()) }
            val list = runCatching { core.load(if (lang == CornerLanguage.MANDARIN) CoreLanguage.MANDARIN else CoreLanguage.CANTONESE) }.getOrNull()
            val hsk = HashMap<String, Int>()
            list?.words?.forEach { w ->
                w.hsk?.let { h ->
                    hsk.putIfAbsent(w.word, h)
                    w.traditional?.let { t -> hsk.putIfAbsent(t, h) }
                }
            }
            val cutoff = Editions.hskCutoff(level?.name ?: "ELEMENTARY")
            val mine = known(if (lang == CornerLanguage.MANDARIN) StudyLanguage.MANDARIN else StudyLanguage.CANTONESE)
            val keys = if (lang == CornerLanguage.MANDARIN) Editions.chineseKeyWords(words, hsk, cutoff, mine)
            else Editions.chineseKeyWords(words, emptyMap(), 0, mine).map { it.copy(note = "") }
            val idiom = Editions.idiom(words)?.let { (w, r, m) -> KeyWord(w, r, m, "idiom", w in mine) }
            val hard = if (lang == CornerLanguage.MANDARIN) words.filter { it.first.length >= 2 && (hsk[it.first] ?: 99) > cutoff && it.second.firstOrNull()?.isUpperCase() != true }.map { it.first }.toSet() else emptySet()
            val note = if (lang == CornerLanguage.MANDARIN) "Words above HSK $cutoff are underlined faintly: your level is set in Settings → Tutors. Readings and meanings: CC-CEDICT."
            else "Jyutping and meanings: CC-CEDICT and its Cantonese readings."
            val m = runCatching { measure(story, lang) }.getOrNull()
            m?.coverage?.let { c -> _coverage.value = _coverage.value + (Editions.storyKey(story) to c) }
            return StoryView(corner, story, lang, title, body, english, keys, idiom, note, hard, m?.coverage, m?.newWords.orEmpty())
        }
        val title = listOf(Segment(story.title, null, null))
        val body = paras.map { listOf(Segment(it.t, null, null)) }
        val keys = if (lang == CornerLanguage.FRENCH) frenchKeyWords(paras.joinToString(" ") { it.t } + " " + story.title, level?.name ?: "ELEMENTARY") else emptyList()
        val note = if (lang == CornerLanguage.FRENCH) "Key words: beyond the commonest words for your level (Settings → Tutors), from the Core words list." else ""
        val m = if (lang == CornerLanguage.FRENCH || lang == CornerLanguage.JAPANESE) runCatching { measure(story, lang) }.getOrNull() else null
        m?.coverage?.let { c -> _coverage.value = _coverage.value + (Editions.storyKey(story) to c) }
        return StoryView(corner, story, lang, title, body, english, keys, null, note, emptySet(), m?.coverage, m?.newWords.orEmpty(), m?.ranges.orEmpty(), m?.titleRanges.orEmpty())
    }

    private suspend fun frenchKeyWords(text: String, level: String): List<KeyWord> {
        val list = runCatching { core.load(CoreLanguage.FRENCH) }.getOrNull() ?: return emptyList()
        val cutoff = Editions.rankCutoff(level)
        val mine = known(StudyLanguage.FRENCH)
        val counts = HashMap<Int, Int>()
        Editions.frenchTokens(text).forEach { t ->
            list.index[CoreWords.fold(t)]?.firstOrNull()?.let { counts[it] = (counts[it] ?: 0) + 1 }
        }
        return counts.keys
            .filter { list.words[it].rank > cutoff }
            .sortedWith(compareByDescending<Int> { counts[it] ?: 0 }.thenBy { list.words[it].rank })
            .take(6)
            .map { list.words[it] }
            .map { w ->
                val gender = when (w.gender) { "m" -> "m."; "f" -> "f."; "mf" -> "m./f."; else -> w.mainPos?.label.orEmpty() }
                // The card's own article (l'arbre, le/la secrétaire), not a bare le or la.
                val article = if (w.gender != null) app.localmind.assistant.ui.core.CoreText.article(w) else ""
                KeyWord(article + w.word, "", w.gloss, listOf(gender, "#${w.rank}").filter { it.isNotBlank() }.joinToString(" · "), w.word in mine || (article + w.word) in mine)
            }
    }

    fun toggleReadings() {
        _pinyin.value = !_pinyin.value
    }

    fun setTraditional(on: Boolean) {
        _traditional.value = on
    }

    fun lookUp(text: String) {
        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            dictionary.lookup(text)?.let { _lookup.value = it }
        }
    }

    fun dismissLookup() {
        lookupJob?.cancel()
        _lookup.value = null
    }

    fun saveEntry(entry: DictionaryEntry, cantonese: Boolean) = viewModelScope.launch {
        val language = if (cantonese) SpeechLanguage.CANTONESE else SpeechLanguage.MANDARIN
        val added = flashcards.add(
            language = StudyLanguage.from(language),
            term = entry.headword(style.style.value.script, language),
            pronunciation = entry.reading(language),
            meaning = entry.definitions.take(3).joinToString("; "),
            example = ""
        )
        _message.value = if (added) "Added to flashcards" else "Already in your flashcards"
    }

    /** The story's key words that aren't cards yet, added in one go. */
    fun saveKeyWords(view: StoryView) = viewModelScope.launch {
        val language = view.language ?: return@launch
        val study = when (language) {
            CornerLanguage.MANDARIN -> StudyLanguage.MANDARIN
            CornerLanguage.CANTONESE -> StudyLanguage.CANTONESE
            CornerLanguage.FRENCH -> StudyLanguage.FRENCH
            else -> return@launch
        }
        var added = 0
        (view.keyWords + listOfNotNull(view.idiom)).filterNot { it.known }.forEach { k ->
            if (flashcards.add(study, k.word, k.reading, k.meaning.take(200), view.story.title.take(120))) added++
        }
        _message.value = if (added > 0) "$added added to flashcards" else "They're all in your flashcards already"
        _story.value = _story.value?.let { v -> v.copy(keyWords = v.keyWords.map { it.copy(known = true) }, idiom = v.idiom?.copy(known = true)) }
    }

    /** A chat with the language's partner about the story, its text attached and a question waiting. */
    fun talkOver(view: StoryView) {
        val lang = view.language ?: return
        val text = buildString {
            append(view.story.title).append("\n\n")
            view.story.paras.ifEmpty { listOf(app.localmind.assistant.domain.edition.EdPara(view.story.summary)) }.forEach { append(it.t).append("\n\n") }
            if (view.story.outlet.isNotBlank()) append("(").append(view.story.outlet).append(")")
        }.trim()
        askInbox.post(
            LaunchRequest.Shared(
                prompt = "Let's talk about this story from today's edition. Ask me one question about it at my level, then wait for my answer.",
                document = attachments.textDocument("${lang.label} corner · ${view.story.title.take(40)}", text),
                personaId = lang.partnerId
            )
        )
    }

    // --- the desk ---

    /** A chat with a desk persona, the edition's prices and headlines attached; its reply can be kept here. */
    fun askDesk(persona: Persona) {
        val s = shown.value ?: return
        store.askedDesk(s.edition.id, persona.id)
        askInbox.post(
            LaunchRequest.Shared(
                prompt = Editions.deskPrompt(s.edition),
                document = attachments.textDocument("Desk card · ${Editions.label(s.edition.name)}", Editions.deskCard(s.edition, tiles.value)),
                personaId = persona.id
            )
        )
    }

    /** Who the edition asked for desk notes (edition id, persona id), for the chat's keep button. */
    val pendingDesk: StateFlow<Pair<String, String>?> = store.pendingDesk

    /** Keeps a desk persona's chat reply on the edition that asked; the message to show. */
    suspend fun keepDesk(text: String): String {
        val kept = store.keepDesk(text) ?: return "Couldn't keep it: open the edition and ask the desk again"
        if (_chosen.value?.edition?.id == kept.edition.id) _chosen.value = kept
        return "Kept on the ${kept.edition.name.lowercase()} edition's desk"
    }

    fun dropDesk(personaId: String) = viewModelScope.launch {
        val id = shown.value?.edition?.id ?: return@launch
        store.dropDesk(id, personaId)
        _chosen.value?.let { c -> if (c.edition.id == id) _chosen.value = c.copy(desk = c.desk.filterNot { it.personaId == personaId }) }
    }

    // --- settings ---

    fun edit(change: (EditionSetup) -> EditionSetup) = viewModelScope.launch {
        store.saveSetup { s -> change(s).copy(changedAt = System.currentTimeMillis()) }
    }

    // --- sections (1.95) ---

    /** The section open on its own page and whether it's new; kept here so turning the tablet keeps your changes. */
    data class SectionDraft(val section: app.localmind.assistant.domain.edition.EditionSection, val isNew: Boolean)

    private val _draft = MutableStateFlow<SectionDraft?>(null)
    val draft: StateFlow<SectionDraft?> = _draft.asStateFlow()
    private val _picking = MutableStateFlow(false)
    /** The new-section page is open. */
    val picking: StateFlow<Boolean> = _picking.asStateFlow()

    fun openSection(s: app.localmind.assistant.domain.edition.EditionSection, isNew: Boolean) {
        _picking.value = false
        _draft.value = SectionDraft(s, isNew)
    }

    fun changeDraft(s: app.localmind.assistant.domain.edition.EditionSection) {
        _draft.value = _draft.value?.copy(section = s)
    }

    fun closeSection() {
        _draft.value = null
    }

    fun setPicking(on: Boolean) {
        _picking.value = on
    }

    /** A section's words worked out again from what it's about and your changes (as is until the Atlas is read). */
    fun recompile(s: app.localmind.assistant.domain.edition.EditionSection): app.localmind.assistant.domain.edition.EditionSection =
        _book.value?.let { app.localmind.assistant.domain.edition.Sections.recompile(s, it) } ?: s

    /** What's worth saying about a section's words ("Valencia is left out: …"). */
    fun notes(s: app.localmind.assistant.domain.edition.EditionSection): List<String> =
        _book.value?.let { b -> app.localmind.assistant.domain.edition.Sections.compile(s, b).notes }.orEmpty()

    /** Countries whose name (in any language the Atlas has) has [query] in it, best first. */
    fun places(query: String): List<app.localmind.assistant.domain.edition.PlaceFacts> {
        val b = _book.value ?: return emptyList()
        val q = app.localmind.assistant.domain.edition.Sections.fold(query)
        if (q.length < 2) return emptyList()
        return b.places.filter { f -> (listOf(f.english) + f.names.values).any { app.localmind.assistant.domain.edition.Sections.fold(it).contains(q) } }
            .sortedWith(compareBy<app.localmind.assistant.domain.edition.PlaceFacts> { if (app.localmind.assistant.domain.edition.Sections.fold(it.english).startsWith(q)) 0 else 1 }.thenByDescending { it.pop })
            .take(6)
    }

    /** A new section, not yet in the settings: from a place, a region, words or a starter. */
    fun newPlace(f: app.localmind.assistant.domain.edition.PlaceFacts) =
        _book.value?.let { app.localmind.assistant.domain.edition.Sections.fromPlace(f, it, newSectionId(), Editions.sizes(setup.value.length)) }

    fun newRegion(r: app.localmind.assistant.domain.edition.Region) =
        _book.value?.let { app.localmind.assistant.domain.edition.Sections.fromRegion(r, it, newSectionId(), Editions.sizes(setup.value.length)) }

    fun newWords(words: List<String>) =
        app.localmind.assistant.domain.edition.Sections.fromWords(words, newSectionId(), Editions.sizes(setup.value.length))

    fun newFromStarter(st: app.localmind.assistant.domain.edition.EditionSection) =
        recompile(st.copy(id = newSectionId(), count = Editions.sizes(setup.value.length)))

    /** Keeps a section: the one with its key replaced, or a new one added at the end. */
    fun saveSection(s: app.localmind.assistant.domain.edition.EditionSection) = edit { st ->
        val section = recompile(s)
        val sections = st.plan.sections
        val next = if (sections.any { it.id == s.id }) sections.map { if (it.id == s.id) section else it } else (sections + section).take(MAX_SECTIONS)
        st.copy(plan = st.plan.copy(sections = next))
    }

    fun removeSection(id: String) = edit { st -> st.copy(plan = st.plan.copy(sections = st.plan.sections.filterNot { it.id == id })) }

    /** A section kept as a starter: what it's about and its rules, under its name. */
    fun saveStarter(s: app.localmind.assistant.domain.edition.EditionSection) = edit { st ->
        val starter = s.copy(id = "", until = 0)
        st.copy(starters = (st.starters.filterNot { it.name.equals(s.name, ignoreCase = true) } + starter).takeLast(MAX_STARTERS))
    }.also { _message.value = "Kept as a starter" }

    fun removeStarter(name: String) = edit { st -> st.copy(starters = st.starters.filterNot { it.name == name }) }

    /** Outlets left out of every section. */
    fun setMuteOutlets(list: List<String>) = edit { st -> st.copy(plan = st.plan.copy(muteOutlets = list.distinctBy { it.lowercase() }.take(60))) }

    // --- Not for this section, Follow this story (1.97) ---

    /** The section a story came in, as the settings have it now (by the paper's name for it). */
    fun sectionNamed(name: String?): app.localmind.assistant.domain.edition.EditionSection? =
        name?.let { n -> setup.value.plan.sections.firstOrNull { it.name == n } }

    /**
     * Leaves words and an outlet out: of the section ([everywhere] false) or of the whole paper.
     * The settings change here and travel; the story folds away in this paper at once.
     */
    fun leaveOut(sectionName: String?, words: List<String>, outlet: String?, everywhere: Boolean) {
        val clean = words.map { it.trim().take(40) }.filter { it.isNotEmpty() }
        val o = outlet?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
        if (clean.isEmpty() && o == null) return
        val R = app.localmind.assistant.domain.edition.StoryRules
        val target = sectionNamed(sectionName)
        edit { st ->
            if (everywhere || target == null) st.copy(plan = R.leaveOut(st.plan, clean, o))
            else st.copy(plan = st.plan.copy(sections = st.plan.sections.map { if (it.id == target.id) R.leaveOut(it, clean, o) else it }))
        }
        val what = (clean.map { "\u201c$it\u201d" } + listOfNotNull(o)).joinToString(", ")
        _message.value = if (everywhere || target == null) "Left out of the paper: $what" else "Left out of ${target.name}: $what"
    }

    /**
     * A section of its own for a story, for a week, from its rarer words (rarer than the rest of
     * this paper's headlines), searched in the editions its own section searched.
     */
    fun follow(story: EdStory, sectionName: String?) {
        val R = app.localmind.assistant.domain.edition.StoryRules
        val st = setup.value
        val paper = shown.value?.edition
        when {
            R.following(st.plan, story) -> { _message.value = "Already following this story"; return }
            st.plan.sections.size >= MAX_SECTIONS -> { _message.value = "Twelve sections is the most: remove one to follow this story"; return }
        }
        val others = paper?.let { Editions.news(it) }.orEmpty().filterNot { it.title == story.title }.map { it.title }
        val section = R.follow(story, others, sectionNamed(sectionName)?.news.orEmpty(), newSectionId(), System.currentTimeMillis())
        if (section == null) {
            _message.value = "Its headline hasn't enough words of its own to follow it by"
            return
        }
        edit { s -> s.copy(plan = s.plan.copy(sections = (s.plan.sections + section).take(MAX_SECTIONS))) }
        _message.value = "Following it for a week: ${section.match.joinToString(", ")}"
    }

    /** "Look back a week" under a section that came up short: changed and sent, for the next paper. */
    fun lookBack(sectionName: String) = viewModelScope.launch {
        store.saveSetup { st ->
            st.copy(plan = st.plan.copy(sections = st.plan.sections.map { if (it.name == sectionName) it.copy(days = 7) else it }), changedAt = System.currentTimeMillis())
        }
        send(now = false).join()
    }

    /** True when the Lobster says it's older than 1.17, which doesn't know what sections are about. */
    fun oldLobster(): Boolean = !Editions.lobsterAtLeast(lobsterVersion.value, 1, 17)

    /**
     * "Try it": the section (as it is in the editor) sent to the Lobster to make now; its answer
     * comes back to [tries]. Needs SlothLobster 1.17.
     */
    fun tryIt(s: app.localmind.assistant.domain.edition.EditionSection) = viewModelScope.launch {
        if (oldLobster()) {
            _message.value = "Try it needs SlothLobster 1.17: update it in Obtainium"
            return@launch
        }
        val section = recompile(s)
        if (section.search.isEmpty() && section.sources.isEmpty()) {
            _message.value = "Say what it's about, or add a feed, first"
            return@launch
        }
        // (2.11) With the round-up words for a Lobster that reads them, if they fit; else as before.
        val text = (if (lobsterReadsRoundups()) Editions.tryOrder(store.setup.value, section, s.id, roundups = true) else null)
            ?: Editions.tryOrder(store.setup.value, section, s.id) ?: run {
            _message.value = "Too many words to try at once: take a few out"
            return@launch
        }
        _message.value = runCatching {
            mailbox.send(OrderKind.EDITION_TRY, text, deliver = "edition")
            store.askedTry(s.id)
            "Asked the Lobster: its answer shows here"
        }.getOrElse { it.message ?: "Couldn't send it" }
    }

    /**
     * Puts the settings in the mailbox; with [now], this device's Lobster makes an edition straight
     * away (1.96: "Make one here" on a device that doesn't print the paper).
     */
    fun send(now: Boolean) = viewModelScope.launch {
        _message.value = runCatching { sender.send(now) }.getOrElse { it.message ?: "Couldn't send the settings" }
    }

    /** (1.96) The device whose Lobster prints the paper for all of them ("" for each its own). */
    fun setPress(deviceId: String) = edit { it.copy(press = deviceId) }

    /** (1.96) Whether another device prints the paper, and this one's Lobster stays quiet. */
    fun quiet(setup: EditionSetup): Boolean = sender.quiet(setup)

    /** The press's name as the Express says it: "this device", the other device's name, or null for each its own. */
    fun pressName(setup: EditionSetup): String? {
        val st = sync.state.value
        if (!st.paired || setup.press.isBlank()) return null
        if (setup.press == st.deviceId) return "this device"
        return st.peers.firstOrNull { it.id == setup.press }?.name ?: "another device"
    }

    // --- (2.6) sources & packs, outlets, the strip, keeping and moving the settings ---

    /** The pack feeds as they'd be sent now: how many each section reads, and what's over. */
    val pool: StateFlow<app.localmind.assistant.domain.edition.Pool> = store.setup
        .map { app.localmind.assistant.domain.edition.Packs.pool(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), app.localmind.assistant.domain.edition.Pool(emptyList(), emptyMap(), emptyMap()))

    val feedTests: StateFlow<Map<String, app.localmind.assistant.domain.edition.FeedTest>> = store.feedTests
    val testing: StateFlow<Map<String, Long>> = store.testing

    /** Whether this Lobster reads pack feeds (1.25); unknown counts as no, as the sender does. */
    fun lobsterReadsPacks(): Boolean = lobsterVersion.value?.let { Editions.lobsterAtLeast(it, 1, 25) } == true

    /** (2.11) SlothLobster 1.28 leaves round-ups out itself; an older one's papers fold them away here. */
    fun lobsterReadsRoundups(): Boolean = lobsterVersion.value?.let { Editions.lobsterAtLeast(it, 1, 28) } == true

    fun setRoundups(choice: String) = edit { it.copy(roundups = choice.takeIf { c -> c in Roundups.CHOICES } ?: Roundups.OUT) }

    fun setRoundupAdded(words: List<String>) = edit {
        Roundups.clean(it.copy(roundupAdded = words))
    }

    /** A built-in round-up word switched off, or on again. */
    fun toggleRoundupWord(word: String) = edit {
        if (word !in Roundups.BUILT_IN) it
        else it.copy(roundupOff = if (word in it.roundupOff) it.roundupOff - word else it.roundupOff + word)
    }

    /** Asks the Lobster to read a feed now and say what's in it (the answer shows on the sources page). */
    fun testFeed(raw: String) = viewModelScope.launch {
        val url = app.localmind.assistant.domain.edition.Packs.feedUrl(raw.trim()) ?: run {
            _message.value = "That isn't a feed link: it should start with https://"
            return@launch
        }
        if (!lobsterReadsPacks()) {
            _message.value = "Testing a feed needs SlothLobster 1.25: update it in Obtainium"
            return@launch
        }
        _message.value = runCatching {
            mailbox.send(OrderKind.FEED_TEST, url, deliver = "edition")
            store.askedFeedTest(url)
            "Asked the Lobster to read it: the answer shows here"
        }.getOrElse { it.message ?: "Couldn't send it" }
    }

    fun addFeed(raw: String, name: String, sectionId: String) {
        val url = app.localmind.assistant.domain.edition.Packs.feedUrl(raw.trim()) ?: run {
            _message.value = "That isn't a feed link: it should start with https://"
            return
        }
        if (store.setup.value.plan.sections.none { it.id == sectionId }) {
            _message.value = "Choose a section for it first"
            return
        }
        edit { app.localmind.assistant.domain.edition.Packs.addMine(it, url, name, sectionId, System.currentTimeMillis()) }
        _message.value = "Added to Your feeds"
    }

    fun setPackOn(id: String, on: Boolean) = edit { app.localmind.assistant.domain.edition.Packs.setOn(it, id, on) }
    fun removePack(id: String) = edit { app.localmind.assistant.domain.edition.Packs.remove(it, id) }
    fun removePackFeed(id: String, feed: app.localmind.assistant.domain.edition.PackFeed) =
        edit { app.localmind.assistant.domain.edition.Packs.removeFeed(it, id, feed) }

    /** A file read for importing, waiting for you to say where its categories go. */
    data class Importing(val pack: app.localmind.assistant.domain.edition.ImportedPack, val map: Map<String, String>)

    private val _importing = MutableStateFlow<Importing?>(null)
    val importing: StateFlow<Importing?> = _importing.asStateFlow()

    /** Reads a pack file (OPML, Kagi's list, or a saved pack) and opens the step that maps its categories. */
    fun openPack(uri: android.net.Uri) = viewModelScope.launch {
        val read = runCatching {
            val (text, name) = readFile(uri)
            app.localmind.assistant.domain.edition.Packs.parse(text, name)
        }
        read.onSuccess { pack ->
            _importing.value = Importing(pack, app.localmind.assistant.domain.edition.Packs.autoMap(pack, store.setup.value.plan.sections))
        }.onFailure { _message.value = it.message ?: "Couldn't read that file" }
    }

    fun mapCategory(category: String, sectionId: String?) {
        val i = _importing.value ?: return
        _importing.value = i.copy(map = if (sectionId == null) i.map - category else i.map + (category to sectionId))
    }

    fun cancelImport() {
        _importing.value = null
    }

    fun confirmImport() {
        val i = _importing.value ?: return
        runCatching {
            val id = "p-" + java.util.UUID.randomUUID().toString().replace("-", "").take(8)
            val pack = app.localmind.assistant.domain.edition.Packs.fromImport(i.pack, i.map, id, System.currentTimeMillis())
            // Checked before saving, so the message is about this pack and not a later one.
            app.localmind.assistant.domain.edition.Packs.add(store.setup.value, pack)
            pack
        }.onSuccess { pack ->
            edit { st -> runCatching { app.localmind.assistant.domain.edition.Packs.add(st, pack) }.getOrDefault(st) }
            _importing.value = null
            _message.value = "Added ${pack.name}: ${pack.feeds.size} feeds"
        }.onFailure { _message.value = it.message ?: "Couldn't add the pack" }
    }

    /** Saves a pack as a file you can keep, share or import on another tablet. */
    fun savePack(id: String, uri: android.net.Uri) = viewModelScope.launch {
        val st = store.setup.value
        val p = st.packs.firstOrNull { it.id == id } ?: return@launch
        _message.value = runCatching {
            writeFile(uri, app.localmind.assistant.domain.edition.Packs.export(p, st.plan.sections))
            "Saved ${p.name}"
        }.getOrElse { it.message ?: "Couldn't save it" }
    }

    /** Saves all the Express's settings as one file. */
    fun saveSettings(uri: android.net.Uri) = viewModelScope.launch {
        _message.value = runCatching {
            writeFile(uri, Editions.settingsFile(store.setup.value))
            "Saved the Express's settings"
        }.getOrElse { it.message ?: "Couldn't save them" }
    }

    private val _replacing = MutableStateFlow<EditionSetup?>(null)
    /** A settings file read and waiting for you to say yes before it replaces these settings. */
    val replacing: StateFlow<EditionSetup?> = _replacing.asStateFlow()

    fun openSettings(uri: android.net.Uri) = viewModelScope.launch {
        runCatching { Editions.parseSettingsFile(readFile(uri).first) }
            .onSuccess { _replacing.value = it }
            .onFailure { _message.value = it.message ?: "Couldn't read that file" }
    }

    fun cancelReplace() {
        _replacing.value = null
    }

    /** Puts the file's settings in place of these; they go to the Lobster like any change. */
    fun confirmReplace() {
        val next = _replacing.value ?: return
        _replacing.value = null
        edit { now -> next.copy(sentAt = now.sentAt, acceptedAt = now.acceptedAt, press = now.press) }
        _message.value = "The Express's settings are now the file's"
    }

    /** Reads a file you chose: its text and name, refused when it's bigger than a pack may be. */
    private suspend fun readFile(uri: android.net.Uri): Pair<String, String> = withContext(Dispatchers.IO) {
        val max = app.localmind.assistant.domain.edition.Packs.MAX_FILE_CHARS
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                require(out.size() <= max) { "That file is too big (4 MB at most)" }
            }
            out.toByteArray()
        } ?: error("Couldn't open that file")
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull().orEmpty()
        String(bytes, Charsets.UTF_8) to name
    }

    private suspend fun writeFile(uri: android.net.Uri, text: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: error("Couldn't write that file")
    }

    /** (2.6) An outlet as you set it in the outlet table. */
    fun saveOutlet(note: app.localmind.assistant.domain.edition.OutletNote, tapClean: Boolean, muted: Boolean) =
        edit { app.localmind.assistant.domain.edition.Outlets.save(it, note, tapClean, muted) }

    /** The outlets in the paper on the page, for the outlet table. */
    val seenOutlets: StateFlow<List<String>> = shown.map { app.localmind.assistant.domain.edition.Outlets.seen(it?.edition) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setStrip(names: List<String>) = edit { it.copy(strip = names.distinct().take(Editions.MAX_STRIP)) }
    fun setKeepDays(days: Int) = edit { it.copy(keepDays = days.takeIf { d -> d in Editions.KEEP_CHOICES } ?: Editions.KEEP_DAYS) }

    // --- (2.9) summaries you can check ---

    val writerState: StateFlow<app.localmind.assistant.data.edition.WriterState> = writer.state

    /** The Express is on screen (or not): summaries are written while it is, charging or not. */
    private var watching: kotlinx.coroutines.Job? = null

    /**
     * The Express on screen (or not): summaries are written while it is (2.9), and (2.12) the
     * mailbox is looked at every two minutes meanwhile, so a breaking story shows without waiting
     * for the 15-minute check.
     */
    fun shown(on: Boolean) {
        writer.shown(on)
        watching?.cancel()
        watching = if (!on) null else viewModelScope.launch {
            while (true) {
                runCatching { mailbox.refresh() }
                kotlinx.coroutines.delay(2 * 60_000L)
            }
        }
    }

    // --- breaking headlines and timing (2.12) ---

    val breaking: StateFlow<List<app.localmind.assistant.domain.edition.BreakingKept>> = store.breaking

    fun dismissBreaking(id: String) = viewModelScope.launch { store.dismissBreaking(id) }

    /** How long the kept papers took to gather, oldest first (those whose Lobster said). */
    val took: StateFlow<List<Long>> = store.entries.map { list -> list.map { it.took }.filter { it > 0 }.take(5).reversed() }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setEarly(on: Boolean) = edit { it.copy(plan = it.plan.copy(early = on)) }

    fun setBreaking(change: (app.localmind.assistant.domain.edition.BreakingPlan) -> app.localmind.assistant.domain.edition.BreakingPlan) = edit {
        it.copy(plan = it.plan.copy(breaking = app.localmind.assistant.domain.edition.Breaking.bounded(change(it.plan.breaking))))
    }

    fun lobsterReadsBreaking(): Boolean = lobsterVersion.value?.let { Editions.lobsterAtLeast(it, 1, 29) } == true

    // --- the spectrum (2.14) ---

    /** The built-in ratings (AllSides, October 2019), read once. */
    val builtInRatings: app.localmind.assistant.domain.edition.Spectrum.Book get() = spectrumBook.builtIn

    /** The ratings file you opened, as a book, kept with the settings. */
    val fileRatings: StateFlow<app.localmind.assistant.domain.edition.Spectrum.Book> = store.setup.map { it.spectrum.file }
        .distinctUntilChanged().map { app.localmind.assistant.domain.edition.Spectrum.Book(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, app.localmind.assistant.domain.edition.Spectrum.Book(null))

    fun setSpectrum(change: (app.localmind.assistant.domain.edition.SpectrumSetup) -> app.localmind.assistant.domain.edition.SpectrumSetup) = edit {
        Editions.bounded(it.copy(spectrum = change(it.spectrum))).let { b -> it.copy(spectrum = b.spectrum) }
    }

    /** A ratings file: read, kept with the settings, and said how many it rates. */
    fun openRatings(uri: android.net.Uri) = viewModelScope.launch {
        runCatching {
            val (text, name) = readFile(uri)
            app.localmind.assistant.domain.edition.Spectrum.parseFile(text, name.substringBeforeLast('.').ifBlank { "Your ratings" })
        }.onSuccess { r ->
            setSpectrum { it.copy(file = r) }
            _message.value = "${r.ratings.size} outlets rated from \u201c${r.name}\u201d"
        }.onFailure { _message.value = it.message ?: "Couldn't read that file" }
    }

    // --- the ticker (2.13) ---

    /** The ticker's latest prices, as the Lobster left them. */
    val quotes: StateFlow<app.localmind.assistant.domain.edition.QuotesOut?> = store.quotes

    fun lobsterReadsTicker(): Boolean = lobsterVersion.value?.let { Editions.lobsterAtLeast(it, 1, 30) } == true

    private fun ticker(change: (app.localmind.assistant.domain.edition.TickerPlan) -> app.localmind.assistant.domain.edition.TickerPlan) = edit {
        it.copy(plan = it.plan.copy(ticker = Ticker.bounded(change(it.plan.ticker))))
    }

    /** Adds a symbol as typed; says why when it can't. */
    fun addSymbol(raw: String) {
        val s = Ticker.tidy(raw)
        val have = setup.value.plan.ticker.symbols
        _message.value = when {
            s.isEmpty() -> return
            !Ticker.valid(s) -> "Not a symbol the ticker knows: a US ticker (GLD), fx:EURUSD or crypto:BTCUSD"
            s in have -> "${Ticker.label(s)} is on the ticker already"
            have.size >= Ticker.MAX_SYMBOLS -> "Twenty symbols is the most: take one off first"
            else -> { ticker { it.copy(symbols = it.symbols + s) }; return }
        }
    }

    fun removeSymbol(s: String) = ticker { it.copy(symbols = it.symbols - s) }
    fun setTickerEvery(min: Int) = ticker { it.copy(everyMin = min) }
    fun setTickerAllDay(on: Boolean) = ticker { it.copy(allDay = on) }
    fun setTickerChips(on: Boolean) = edit { it.copy(tickerChips = on) }
    fun setTickerPart(on: Boolean) = edit { it.copy(tickerPart = on) }

    /** Your names for a symbol in the news; none goes back to the built-in ones. */
    fun setTickerNames(symbol: String, names: List<String>) = edit {
        val clean = names.map { n -> n.trim().take(40) }.filter { n -> n.isNotEmpty() }.distinct().take(Ticker.MAX_NAMES)
        it.copy(tickerNames = if (clean.isEmpty()) it.tickerNames - symbol else it.tickerNames + (symbol to clean))
    }

    /** "Follow in the news": a section from the symbol's names, sent with the next paper. */
    fun followSymbol(symbol: String) {
        val st = setup.value
        if (st.plan.sections.size >= MAX_SECTIONS) { _message.value = "Twelve sections is the most: remove one to follow this"; return }
        val sec = Ticker.followSection(st, symbol, newSectionId(), 4) ?: run { _message.value = "Give ${Ticker.label(symbol)} a name to follow it by"; return }
        if (st.plan.sections.any { it.name == sec.name }) { _message.value = "There's a ${sec.name} section already"; return }
        edit { s -> s.copy(plan = s.plan.copy(sections = (s.plan.sections + sec).take(MAX_SECTIONS))) }
        _message.value = "A ${sec.name} section in the next paper: ${sec.match.joinToString(", ")}"
    }

    /** SlothDesk's last month for a symbol, when its prices have it. */
    fun month(symbol: String): Ticker.Month? = desk.prices.value?.series?.get(symbol)?.let { s ->
        Ticker.month(s.dates, if (s.kind == "bars") s.closes else s.values)
    }

    fun setSummaries(scope: String) = edit {
        it.copy(summaries = scope.takeIf { s -> s in app.localmind.assistant.domain.edition.Briefs.SCOPES } ?: app.localmind.assistant.domain.edition.Briefs.TOP)
    }

    fun setCorroboratedAt(n: Int) = edit { it.copy(corroboratedAt = n.coerceIn(2, 8)) }

    // --- (2.8) stories across languages ---

    val meaningState: StateFlow<app.localmind.assistant.data.meaning.MeaningModelState> = meaning.state
    val groupingState: StateFlow<app.localmind.assistant.data.edition.GroupingState> = grouping.state

    /** EmbeddingGemma brought by the Lobster and waiting in the mailbox to be imported, if it is. */
    val embedArrived: StateFlow<app.localmind.assistant.data.lobster.ModelCatch?> = mailbox.state.map { m ->
        m.models.firstOrNull { mc ->
            mc.ready?.files?.any { app.localmind.assistant.domain.models.ModelOrder.isEmbedding(it.name) } == true
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Whether EmbeddingGemma has been asked for and not brought back yet. */
    val embedOnItsWay: StateFlow<Boolean> = mailbox.state.map { m ->
        m.orders.any { o ->
            o.sent.order.kind == OrderKind.MODEL.id && o.state != app.localmind.assistant.data.lobster.OrderState.DONE &&
                app.localmind.assistant.domain.models.ModelOrder.EMBED_FILE in o.sent.order.text
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _embedImporting = MutableStateFlow(false)
    val embedImporting: StateFlow<Boolean> = _embedImporting.asStateFlow()

    /** Asks the Lobster for EmbeddingGemma from Hugging Face (334 MB), checked by its SHA-256 when it arrives. */
    fun fetchMeaningModel() = viewModelScope.launch {
        val text = app.localmind.assistant.domain.models.ModelOrder.text(
            app.localmind.assistant.domain.models.ModelOrder.EMBED_REPO, app.localmind.assistant.domain.models.ModelOrder.EMBED_FILE, ""
        ) ?: return@launch
        _message.value = runCatching {
            mailbox.send(OrderKind.MODEL, text, deliver = "models")
            "Asked the Lobster for EmbeddingGemma (334 MB): import it here when it arrives"
        }.getOrElse { it.message ?: "Couldn't write to the mailbox" }
    }

    /** Imports the EmbeddingGemma the Lobster brought, checked against its published SHA-256. */
    fun importMeaningModel() = viewModelScope.launch {
        val mc = embedArrived.value ?: return@launch
        val file = mc.ready?.files?.firstOrNull { app.localmind.assistant.domain.models.ModelOrder.isEmbedding(it.name) } ?: return@launch
        if (_embedImporting.value) return@launch
        _embedImporting.value = true
        _message.value = try {
            val uri = mailbox.modelFile(file.name) ?: error("${file.name} isn't in the mailbox's models folder yet (still syncing?)")
            meaning.import(uri, expectedSha256 = file.sha256).getOrThrow()
            mailbox.doneWithModel(mc, deleteFiles = true)
            "EmbeddingGemma is ready: the next paper (and this one) is grouped across languages"
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            e.message ?: "Couldn't import it"
        } finally {
            _embedImporting.value = false
        }
    }

    fun setGroupLevel(level: String) =
        edit { it.copy(group = level.takeIf { l -> l in app.localmind.assistant.domain.edition.Grouping.LEVELS } ?: app.localmind.assistant.domain.edition.Grouping.USUAL) }

    /** The other languages' editions each top story is also looked for in (four at most). */
    fun setCoverage(specs: List<String>) = edit { st ->
        st.copy(plan = st.plan.copy(coverage = specs.filter { app.localmind.assistant.domain.edition.Sections.edition(it) != null }.distinct().take(Editions.MAX_COVERAGE_EDITIONS)))
    }

    private fun newSectionId(): String = "s-" + java.util.UUID.randomUUID().toString().replace("-", "").take(8)

    private companion object {
        /** A story attached to a chat: the clean text, cut at this. */
        const val MAX_ASK_CHARS = 24_000
        const val MAX_SECTIONS = 12
        const val MAX_STARTERS = 20
    }
}
