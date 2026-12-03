package app.localmind.assistant.ui.home

import app.localmind.assistant.ui.chat.components.rememberFloatAsBubble
import app.localmind.assistant.ui.common.Place
import androidx.compose.material.icons.outlined.Checklist
import app.localmind.assistant.data.home.HomeSettings
import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Sailing
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsBasketball
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.FormatListNumbered
import app.localmind.assistant.ui.common.AppMessages
import app.localmind.assistant.ui.trading.TradingViewModel
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.backup.AutoBackupState
import app.localmind.assistant.data.lobster.MailboxState
import app.localmind.assistant.domain.desk.DeskMath
import app.localmind.assistant.domain.home.DailyWord
import app.localmind.assistant.domain.home.Idiom
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.persona.Persona
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.ui.chat.ChatViewModel
import app.localmind.assistant.ui.notes.NotesViewModel
import app.localmind.assistant.ui.speech.rememberTutorSpeaker
import app.localmind.assistant.ui.study.FlashcardsViewModel
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.Date

/** The Home page, fed from the chat's state, flashcards, the library, notes, backups, the Desk and the Lobster. */
@Composable
fun HomeRoute(
    chatViewModel: ChatViewModel,
    /** (1.73) Home, or the page of Learn, Know or Weigh: the same tiles, from the same state. */
    page: Place = Place.HOME,
    /** The app's rail is showing (it carries the mark, Search and Settings). */
    railed: Boolean = false,
    script: ChineseScript,
    onOpenChat: () -> Unit,
    onOpenChats: () -> Unit,
    onFlashcards: () -> Unit,
    onDictionary: () -> Unit,
    /** The Core words lists. */
    onCoreWords: () -> Unit = {},
    onPersonas: () -> Unit,
    onModels: () -> Unit,
    onSettings: () -> Unit,
    /** SlothBooks: the shelf, papers and the Librarian. */
    onBooks: () -> Unit = {},
    /** The Sloth Express: the edition the Lobster makes. */
    onEdition: () -> Unit = {},
    /** The Atlas: the world map on the tablet. */
    onAtlas: () -> Unit = {},
    /** Projects: the record of each project, and write-ups from it. */
    onProjects: () -> Unit = {},
    /** Forecasts: every call with a chance and a date. */
    onForecasts: () -> Unit = {},
    /** Music: tuner, metronome, chords, scales, songbook, ear training. */
    onMusic: () -> Unit = {},
    /** (1.77) The Pinyin table. */
    onPinyin: () -> Unit = {},
    /** Sports: results from the Lobster, the models, and picks. */
    onSports: () -> Unit = {},
    /** World: events you follow, the crowd's prices, and your calls against them (1.42). */
    onWorld: () -> Unit = {},
    onCalc: () -> Unit = {},
    onNotes: () -> Unit,
    onDesk: () -> Unit = {},
    /** The Later shelf (in the Reader). */
    onLater: () -> Unit = {},
    onLobster: (() -> Unit)? = null,
    /** The Lobster's mailbox, when the Lobster is switched on. */
    lobster: MailboxState? = null,
    /** Search: the chat list with its search, opened. */
    onSearch: () -> Unit = onOpenChats
) {
    val context = LocalContext.current
    val ui by chatViewModel.uiState.collectAsStateWithLifecycle()
    val flashcards: FlashcardsViewModel = hiltViewModel()
    val cards by flashcards.uiState.collectAsStateWithLifecycle()
    val booksVm: app.localmind.assistant.ui.books.BooksViewModel = hiltViewModel()
    val bookList by booksVm.books.collectAsStateWithLifecycle()
    val notesVm: NotesViewModel = hiltViewModel()
    val notes by notesVm.notes.collectAsStateWithLifecycle()
    val home: HomeViewModel = hiltViewModel()
    val trading: TradingViewModel = hiltViewModel()
    val tradingStats by trading.stats.collectAsStateWithLifecycle()
    val worldVm: app.localmind.assistant.ui.world.WorldViewModel = hiltViewModel()
    val worldYours by worldVm.yours.collectAsStateWithLifecycle()
    val sportsVm: app.localmind.assistant.ui.sports.SportsViewModel = hiltViewModel()
    val sportsResults by sportsVm.results.collectAsStateWithLifecycle()
    val sportsYours by sportsVm.yours.collectAsStateWithLifecycle()
    val forecastsVm: app.localmind.assistant.ui.forecasts.ForecastsViewModel = hiltViewModel()
    val callList by forecastsVm.calls.collectAsStateWithLifecycle()
    val projectsVm: app.localmind.assistant.ui.projects.ProjectsViewModel = hiltViewModel()
    val projectList by projectsVm.projects.collectAsStateWithLifecycle()
    val backup by home.backup.collectAsStateWithLifecycle()
    val meaningOn by home.meaningOn.collectAsStateWithLifecycle()
    val settings by home.settings.collectAsStateWithLifecycle()
    val desk by home.deskState.collectAsStateWithLifecycle()
    val written by home.written.collectAsStateWithLifecycle()
    val lastByPersona by home.lastByPersona.collectAsStateWithLifecycle()
    val reviews by home.reviews.collectAsStateWithLifecycle()
    val message by home.message.collectAsStateWithLifecycle()
    val laterItems by home.laterItems.collectAsStateWithLifecycle()
    val editionVm: app.localmind.assistant.ui.edition.EditionViewModel = hiltViewModel()
    val paper by editionVm.latest.collectAsStateWithLifecycle()
    val speaker = rememberTutorSpeaker()
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val todayDate = LocalDate.now(zone)

    LaunchedEffect(message) {
        message?.let {
            AppMessages.show(it)
            home.clearMessage()
        }
    }

    // Ourjong is a separate app: look for it each time Home comes back into view.
    var ourjong by remember { mutableStateOf<Intent?>(null) }
    LifecycleResumeEffect(Unit) {
        ourjong = OURJONG.firstNotNullOfOrNull { pkg -> runCatching { context.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() }
        onPauseOrDispose { }
    }

    val lobsterLine = lobster?.let { lobsterStatus(it, now) }
    val glance = deskGlance(desk)
    val caught = lobster?.catch?.size ?: 0
    // Today's edition, until it's a day old: what's unread lights up The Sloth Express.
    val freshPaper = paper?.takeIf { now - it.edition.made < 20L * 60 * 60 * 1000 }
    val unreadNews = freshPaper?.let { it.stories.size - it.readCount }?.takeIf { it > 0 }
    // Paper tickets still to mark, while they're fresh: they light up SlothDesk.
    val ticketsToMark = glance?.takeIf {
        settings.deskTile && it.unmarked > 0 && DeskMath.businessDaysBetween(it.dataDate, todayDate) <= FRESH_DAYS
    }?.unmarked

    // The quiet line under the hello: what's calm, and a backup problem in red. What needs you
    // lights up its own tile below instead, so nothing shows twice.
    val status = buildList {
        if (lobster != null && onLobster != null && caught == 0) add(StatusNote("nothing new from the Lobster", onLobster))
        add(backupNote(backup, now, onSettings))
    }

    // Learn: the word tools beside the tutors (the tutors themselves are their own row).
    val learn = listOf(
        HomeTile(Icons.Outlined.FormatListNumbered, "Core words", "", onCoreWords),
        HomeTile(
            Icons.Outlined.Style, "Flashcards", cards.dueCount.takeIf { it > 0 }?.let { "$it due" } ?: "", onFlashcards,
            if (cards.dueCount > 0) Tone.ACCENT else Tone.QUIET
        ),
        HomeTile(Icons.Outlined.Translate, "Dictionary", "", onDictionary),
        HomeTile(Icons.Outlined.GridView, "Pinyin table", "", onPinyin, key = "pinyin"),
        HomeTile(Icons.Outlined.MusicNote, "Music", "", onMusic)
    )

    // Watch items from the briefing whose day has come: marked in the paper.
    val watchDue = callList.count { it.source == "briefing" && app.localmind.assistant.domain.forecasts.Forecasts.due(it, todayDate) }

    // Know: what you read (SlothBooks), what you note, and what's saved for later.
    val know = buildList {
        val reading = bookList.filter { !it.isPaper && it.status == app.localmind.assistant.domain.books.Status.READING }
            .maxByOrNull { it.updatedAt }
        val freshPapers = bookList.count { it.fresh }
        val shelved = bookList.count { !it.isPaper }
        add(
            HomeTile(
                // Plain names on Home (1.44); the places keep theirs inside (SlothBooks, The Sloth
                // Express, SlothDesk).
                Icons.AutoMirrored.Outlined.MenuBook, "Library",
                when {
                    freshPapers == 1 -> "1 new paper"
                    freshPapers > 1 -> "$freshPapers new papers"
                    reading != null -> "${reading.title} · ${reading.progress}%"
                    shelved > 0 -> "%,d books".format(shelved)
                    else -> ""
                },
                onBooks,
                if (freshPapers > 0 || reading != null) Tone.ACCENT else Tone.QUIET,
                key = "books"
            )
        )
        if (onLobster != null || paper != null) {
            add(
                HomeTile(
                    Icons.Outlined.Newspaper, "News",
                    // (1.72.1) What's new is said on the tile's second line, like Library's and
                    // Later's, rather than as a badge over the icon.
                    when {
                        watchDue == 1 -> "1 to mark"
                        watchDue > 1 -> "$watchDue to mark"
                        unreadNews != null -> "${badgeCount(unreadNews)} new"
                        else -> ""
                    },
                    onEdition,
                    if (unreadNews != null || watchDue > 0) Tone.ACCENT else Tone.QUIET,
                    key = "edition"
                )
            )
        }
        add(HomeTile(Icons.Outlined.Public, "Atlas", "", onAtlas, key = "atlas"))
        val toRead = laterItems.filter { !it.archived }
        add(
            HomeTile(
                Icons.Outlined.BookmarkBorder, "Later",
                if (toRead.isEmpty()) "" else "${toRead.size} to read · ${toRead.sumOf { it.minutesLeft }} min",
                onLater,
                key = "later"
            )
        )
    }

    // Weigh: SlothDesk (strategies, ideas, price calls), Sports and World; Your record is the line beneath.
    val act = buildList {
        val ideasDue = tradingStats.due
        val priceDue = callList.count { it.price != null && app.localmind.assistant.domain.forecasts.Forecasts.due(it, todayDate) }
        add(
            HomeTile(
                Icons.Outlined.ShowChart, "Markets",
                when {
                    priceDue == 1 -> "1 price call to check"
                    priceDue > 1 -> "$priceDue price calls to check"
                    ideasDue == 1 -> "1 idea to review"
                    ideasDue > 1 -> "$ideasDue ideas to review"
                    ticketsToMark != null -> if (ticketsToMark == 1) "1 ticket to mark" else "$ticketsToMark tickets to mark"
                    else -> glance?.let { pricesAge(it.dataDate, todayDate) } ?: ""
                },
                onDesk,
                if (ideasDue > 0 || priceDue > 0 || ticketsToMark != null) Tone.ACCENT else Tone.QUIET,
                key = "desk"
            )
        )
        // Sports: the next game (or race) in what you follow.
        val nextGame = sportsResults?.let { b ->
            sportsYours.follow.mapNotNull { id -> b.leagues[id]?.let { id to it } }.flatMap { (id, d) ->
                d.games.filter { !it.played && it.state != "in" }.map { g -> Triple(g.date, if (id in setOf("nba", "nfl")) "${g.awayAbbr.ifBlank { g.away }} at ${g.homeAbbr.ifBlank { g.home }}" else "${g.home} v ${g.away}", g) }
            }.filter { app.localmind.assistant.ui.sports.SportsViewModel.dayOf(it.third) >= todayDate }.minByOrNull { it.first }
        }
        add(
            HomeTile(
                Icons.Outlined.SportsBasketball, "Sports",
                nextGame?.let { "${it.second} · ${app.localmind.assistant.ui.sports.whenOf(it.third).substringAfter("· ")}" } ?: "",
                onSports,
                key = "sports"
            )
        )
        // World: lit with settlements to confirm and your own questions due; otherwise the first
        // market you follow and the crowd's chance on it.
        val toConfirm = callList.count { c ->
            c.open && when {
                c.source == "world:own" -> app.localmind.assistant.domain.forecasts.Forecasts.due(c, todayDate)
                c.source.startsWith("world:") ->
                    app.localmind.assistant.domain.world.WorldData.settlement(app.localmind.assistant.domain.world.WorldData.keyOf(c)?.let { worldYours.markets[it] }) != null
                else -> false
            }
        }
        val firstMarket = app.localmind.assistant.domain.world.WorldData.followed(worldYours).firstOrNull { it.chance != null && it.status == "open" }
        add(
            HomeTile(
                Icons.Outlined.Balance, "World",
                when {
                    toConfirm == 1 -> "1 to confirm"
                    toConfirm > 1 -> "$toConfirm to confirm"
                    firstMarket != null -> "${firstMarket.question.take(36).trimEnd()}… · crowd ${app.localmind.assistant.domain.forecasts.Forecasts.percent(firstMarket.chance!!)}%"
                    else -> ""
                },
                onWorld,
                if (toConfirm > 0) Tone.ACCENT else Tone.QUIET,
                key = "world",
                badge = toConfirm.takeIf { it > 0 }?.let(::badgeCount)
            )
        )
    }

    // Projects (in the bottom row since 1.41): lit when a milestone is late, across your projects.
    val current = projectList.filter { !it.archived }
    val glances = current.map { app.localmind.assistant.domain.projects.Projects.glance(it, todayDate) }
    val late = glances.sumOf { it.overdue.size }
    val projectsTile =
        HomeTile(
            Icons.Outlined.WorkOutline, "Projects",
            // The bottom row shows a short status only when a milestone is late.
            if (late > 0) "$late late" else "",
            onProjects,
            if (late > 0) Tone.ACCENT else Tone.QUIET,
            key = "projects"
        )

    // (1.73) Home's tools: what isn't a pillar of its own. Chats is one of the five places now, and
    // Personas and Models sit under Settings (Personas also behind the favourites' "+").
    val calcTile = HomeTile(Icons.Outlined.Calculate, "Calculator", "", onCalc, key = "calculator")
    val notesTile = HomeTile(Icons.Outlined.StickyNote2, "Notes", "", onNotes, key = "notes")
    val tools = listOf(calcTile, notesTile, projectsTile) + buildList {
        // The Lobster and Ourjong are places you go, not things to weigh: they joined this row in 1.37.
        // A catch still shows: the Lobster's coral, with the count.
        if (onLobster != null && lobsterLine != null) {
            add(
                HomeTile(
                    Icons.Outlined.Sailing, "Lobster", if (caught > 0) "${badgeCount(caught)} new" else "",
                    onLobster, if (caught > 0) Tone.LOBSTER else Tone.QUIET, key = "lobster",
                    badge = caught.takeIf { it > 0 }?.let(::badgeCount)
                )
            )
        }
        if (settings.ourjongTile) {
            val intent = ourjong
            add(
                HomeTile(
                    Icons.Outlined.Translate, "Ourjong", "",
                    onClick = {
                        if (intent != null) runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        else AppMessages.show("Ourjong isn't installed. Add it in Obtainium, then it opens from here.", long = true)
                    },
                    mark = "中",
                    key = "ourjong"
                )
            )
        }
    }

    // Practice: writing to a tutor, or reviewing a flashcard.
    val tutors = ui.personas.filter { it.speech != null }
    val practice = if (settings.practiceWeek) practiceWeek(written, tutors.map { it.id }.toSet(), reviews.map { it.second }, todayDate, zone) else null
    val lastAtByLanguage: Map<SpeechLanguage, Long> = tutors.groupBy { it.speech!! }.mapNotNull { (language, list) ->
        val chats = list.mapNotNull { lastByPersona[it.id] }.maxOrNull()
        val reviewed = reviews.filter { it.first.speech == language }.maxOfOrNull { it.second }
        listOfNotNull(chats, reviewed).maxOrNull()?.let { language to it }
    }.toMap()
    val lastPractised = if (!settings.practiceWeek) emptyMap() else
        lastAtByLanguage.mapNotNull { (language, at) -> practisedAgo(at, todayDate, zone)?.let { language to it } }.toMap()
    val recentLanguages = lastAtByLanguage.filterValues { now - it < RECENT_MS }.keys
    val todayLanguages = lastAtByLanguage.filterValues { practisedAgo(it, todayDate, zone) == "today" }.keys

    /** Starts a chat with [persona] (or the current one) and sends [prompt]. */
    fun startAndSend(persona: Persona?, prompt: String) {
        if (persona != null) chatViewModel.startConversationWith(persona.id) else chatViewModel.createNewConversation()
        chatViewModel.sendQuickAction(prompt)
        onOpenChat()
    }
    fun teacherFor(language: SpeechLanguage): Persona? =
        tutorGroups(ui.personas).firstOrNull { it.language == language }?.let(::drillTutor)

    // Arranged as you left them (Home → Arrange), and your favourite personas in their order.
    // SlothBooks took the Library's place in Know (1.29), so an order saved before keeps its slot.
    val knowArranged = HomeSettings.arranged(know, settings.knowOrder.map { if (it == "library") "books" else it }) { it.key }
    val actArranged = HomeSettings.arranged(act, settings.doOrder) { it.key }
    val favourites = settings.favourites.mapNotNull { id -> ui.personas.firstOrNull { it.id == id } }
    val favouriteNotes = favourites.mapNotNull { p -> practisedAgo(lastByPersona[p.id], todayDate, zone)?.let { p.id to it } }.toMap()

    // Your record lives in the places you make calls (Sports, World, Markets, the News) since
    // 1.45. Home shows its line only when a call no tile lights up is due to be marked: price
    // calls light Markets, the paper's watch items light News, followed markets light World.
    val uncovered = callList.count { c ->
        app.localmind.assistant.domain.forecasts.Forecasts.due(c, todayDate) &&
            c.price == null && c.source != "briefing" && !c.source.startsWith("world:")
    }

    // (1.74) Your record, as a tile: on Know's "The world", and pinnable.
    val recordTile = HomeTile(
        Icons.Outlined.Checklist, "Your record",
        if (uncovered > 0) "$uncovered to mark" else "every call, and how it went",
        onForecasts, if (uncovered > 0) Tone.ACCENT else Tone.QUIET, key = "record"
    )

    when (page) {
        Place.LEARN -> {
            val groups = tutorGroups(ui.personas)
            // (1.78) A tutor can float from its card: long press, Float as a bubble.
            val floatTutor = rememberFloatAsBubble(null) { id, colors -> chatViewModel.floatTutor(id, colors) }
            PlaceScreen(
                Place.LEARN,
                listOf(
                    PlaceSection(
                        "Tutors",
                        people = groups.flatMap { g -> g.tutors }.map { t ->
                            val language = t.speech
                            PlacePerson(
                                badge = t.badge, name = t.name,
                                note = language?.let { lastPractised[it] },
                                active = language != null && language in todayLanguages,
                                onClick = { chatViewModel.startConversationWith(t.id); onOpenChat() },
                                onLongClick = language?.let { l -> teacherFor(l)?.let { teacher -> { startAndSend(teacher, DRILL) } } },
                                onFloat = { floatTutor(t.id) }
                            )
                        }
                    ),
                    PlaceSection("Words and practice", tiles = learn)
                ),
                header = practice?.let { week -> @Composable { PracticeLine(week) } }
            )
            return
        }
        Place.KNOW -> {
            // (1.74) Know holds what you read, the world you keep up with (Weigh until 1.73), and your own.
            PlaceScreen(
                Place.KNOW,
                listOf(
                    PlaceSection("Reading", tiles = knowArranged),
                    PlaceSection("The world", tiles = actArranged + recordTile),
                    PlaceSection("Your own", tiles = listOf(notesTile, projectsTile))
                )
            )
            return
        }
        else -> Unit
    }

    // (1.74) Today: only what's waiting, from every place, each card saying where it's from. A
    // lit tile is one that needs you (cards due, unread news, a catch, a late milestone); Later
    // counts when something's saved to read.
    val today = buildList {
        learn.filter { it.tone.needsYou }.forEach { add(TodayItem("Learn", it)) }
        knowArranged.filter { it.tone.needsYou || (it.key == "later" && it.detail.isNotBlank()) }.forEach { add(TodayItem("Know", it)) }
        actArranged.filter { it.tone.needsYou }.forEach { add(TodayItem("The world", it)) }
        if (uncovered > 0) add(TodayItem("The world", recordTile))
        tools.filter { it.tone.needsYou }.forEach { add(TodayItem(if (it.key == "lobster") "Lobster" else "Yours", it)) }
    }
    // Pinned: any place, by its key, in your order. What isn't pinned can be.
    val pinnable = (tools + knowArranged + actArranged + recordTile + learn).distinctBy { it.key }
    val pinned = settings.pinned.mapNotNull { key -> pinnable.firstOrNull { it.key == key } }

    HomeScreen(
        script = script,
        conversations = ui.conversations,
        personas = ui.personas,
        status = status,
        today = today,
        pinned = pinned,
        pinnable = pinnable.filter { it !in pinned },
        railed = railed,
        favourites = favourites,
        favouriteNotes = favouriteNotes,
        onChooseFavourites = onPersonas,
        onSearch = onSearch,
        onSettings = onSettings,
        onAllChats = onOpenChats,
        onOpenConversation = { id ->
            chatViewModel.selectConversation(id)
            onOpenChat()
        },
        onNewChat = {
            chatViewModel.createNewConversation()
            onOpenChat()
        },
        onStartWith = { tutor ->
            chatViewModel.startConversationWith(tutor.id)
            onOpenChat()
        },
        extras = HomeExtrasUi(
            settings = settings,
            caught = lobster?.catch?.size ?: 0,
            due = cards.dueCount,
            practice = practice,
            lastPractised = lastPractised,
            recentLanguages = recentLanguages,
            todayLanguages = todayLanguages
        ),
        actions = HomeActions(
            onDrill = { tutor -> startAndSend(tutor, DRILL) },
            onSpeak = { text, language -> speaker.speak(text, language) },
            onAddWord = { word -> home.addToFlashcards(word, script == ChineseScript.TRADITIONAL) },
            onAskWord = { word ->
                val language = if (word.cantonese) SpeechLanguage.CANTONESE else SpeechLanguage.MANDARIN
                startAndSend(teacherFor(language), askWord(word, script == ChineseScript.TRADITIONAL))
            },
            onAskIdiom = { idiom -> startAndSend(teacherFor(SpeechLanguage.MANDARIN), askIdiom(idiom, script == ChineseScript.TRADITIONAL)) },
            // (1.74) Editing Home: a favourite or a pin moves one step, or comes off; a place is pinned.
            onMove = { section, a, b ->
                when (section) {
                    "fav" -> home.update { it.copy(favourites = HomeSettings.swapped(favourites.map { p -> p.id }, a, b) + it.favourites.filter { id -> favourites.none { p -> p.id == id } }) }
                    "pin" -> home.update { it.copy(pinned = HomeSettings.swapped(pinned.map { t -> t.key }, a, b) + it.pinned.filter { k -> pinned.none { t -> t.key == k } }) }
                }
            },
            onRemove = { section, key ->
                when (section) {
                    "fav" -> home.update { it.copy(favourites = it.favourites - key) }
                    "pin" -> home.update { it.copy(pinned = it.pinned - key) }
                }
            },
            onPin = { key -> home.update { if (key in it.pinned) it else it.copy(pinned = it.pinned + key) } }
        )
    )
}

/** Languages practised within two weeks keep their chip on Home. */
private const val RECENT_MS = 14 * 24 * 60 * 60 * 1000L

/** Ourjong's release build, then its dev build ("Ourjong Dev"). */
private val OURJONG = listOf("app.ourjong", "app.ourjong.debug")

/** Desk tickets older than this many business days aren't "today" any more. */
private const val FRESH_DAYS = 2

private const val DRILL =
    "Let's do a five-minute drill. Ask me five short questions, one at a time, at my level, mixing " +
        "vocabulary, a little grammar and one I answer by speaking. Wait for each answer, correct me " +
        "gently, and finish with one line on what to review."

internal fun askWord(word: DailyWord, traditional: Boolean): String {
    val written = word.written(traditional)
    val reading = if (word.cantonese) "Jyutping" else "pinyin"
    return "Teach me today's word, $written (${word.reading}, \"${word.meaning}\"): when people use it, " +
        "two short example sentences with $reading and English, and one mistake learners make with it."
}

internal fun askIdiom(idiom: Idiom, traditional: Boolean): String =
    "Tell me about the idiom ${idiom.written(traditional)} (${idiom.pinyin}): its story in a few lines, " +
        "how it's used today, and one natural example sentence with pinyin and English."

/** A count for a tile's badge: "24", or "99+". */
/** (1.72.1) How old the desk's prices are, in days rather than a date to work out. */
internal fun pricesAge(dataDate: LocalDate, today: LocalDate): String =
    when (val d = java.time.temporal.ChronoUnit.DAYS.between(dataDate, today)) {
        in Long.MIN_VALUE..0L -> "Prices from today"
        1L -> "Prices from yesterday"
        else -> "Prices $d days old"
    }

private fun badgeCount(n: Int): String = if (n > 99) "99+" else n.toString()

/** "Awake", "Working: …", "Paused", "Last seen 2 hr. ago". */
private fun lobsterStatus(state: MailboxState, now: Long): String {
    val status = state.status
    return when {
        state.paused -> "Paused"
        status == null -> "Not heard from yet"
        now - status.at < AWAKE_MS -> status.working?.let { "Working: $it" } ?: "Awake"
        else -> "Last seen " + DateUtils.getRelativeTimeSpanString(status.at, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
    }
}

private fun backupNote(state: AutoBackupState, now: Long, onSettings: () -> Unit): StatusNote = when {
    !state.enabled -> StatusNote("weekly backup off", onSettings)
    state.lastAt == 0L -> StatusNote("first backup within a day", onSettings)
    !state.lastOk -> StatusNote("backup not saved · open Settings", onSettings, problem = true)
    else -> StatusNote("backup saved ${dayLabel(state.lastAt, now)}", onSettings)
}

/** "today", "yesterday", "Sun" within the week, else a short date. */
private fun dayLabel(time: Long, now: Long): String {
    val day = Calendar.getInstance().apply { timeInMillis = time }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val daysAgo = ((startOfDay(today) - startOfDay(day)) / DateUtils.DAY_IN_MILLIS).toInt()
    return when {
        daysAgo <= 0 -> "today"
        daysAgo == 1 -> "yesterday"
        daysAgo < 7 -> android.text.format.DateFormat.format("EEE", Date(time)).toString()
        else -> DateFormat.getDateInstance(DateFormat.SHORT).format(Date(time))
    }
}

private fun startOfDay(c: Calendar): Long = (c.clone() as Calendar).apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** A heartbeat younger than this means the Lobster is up (as on the Lobster page). */
private const val AWAKE_MS = 3 * 60 * 1000L
