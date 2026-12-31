package app.localmind.assistant.ui.home


import app.localmind.assistant.ui.common.WhileShown
import app.localmind.assistant.ui.common.fadeEdges
import androidx.compose.foundation.horizontalScroll
import app.localmind.assistant.ui.theme.SharedLook
import app.localmind.assistant.ui.theme.TraderGold
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.SlothButton
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Edit
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.TrackChanges
import android.provider.Settings
import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.R
import app.localmind.assistant.data.home.HomeSettings
import app.localmind.assistant.domain.home.ChineseHello
import app.localmind.assistant.domain.home.DailyWord
import app.localmind.assistant.domain.home.DailyWords
import app.localmind.assistant.domain.home.GreetingFacts
import app.localmind.assistant.domain.home.GreetingOptions
import app.localmind.assistant.domain.home.HomeGreeting
import app.localmind.assistant.domain.home.Idiom
import app.localmind.assistant.domain.home.SkyCalendar
import app.localmind.assistant.domain.home.SlothMood
import app.localmind.assistant.domain.model.Conversation
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.persona.Persona
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.ui.chat.components.chineseToday
import app.localmind.assistant.ui.chat.components.clockText
import app.localmind.assistant.ui.chat.components.slothHello
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothPalette as P
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay

/**
 * How a tile's value is coloured. Colour means "needs you": the accent for something to do, coral for
 * something the Lobster brought, red for a problem. QUIET is nothing to do; OK is healthy (grey, with
 * a small green dot).
 */
/** (2.82) [STALE]: the line in amber (old prices), as the palette says; it doesn't light the tile. */
enum class Tone { ACCENT, LOBSTER, QUIET, OK, PROBLEM, STALE;
    val needsYou: Boolean get() = this == ACCENT || this == LOBSTER || this == PROBLEM
}

/** One shortcut on the Home page: an icon (or a small text mark), a name and a live status line. */
data class HomeTile(
    val icon: ImageVector,
    val label: String,
    val detail: String,
    val onClick: () -> Unit,
    val tone: Tone = Tone.QUIET,
    /** Stable name for arranging ("library", "desk"…). */
    val key: String = label,
    /** A small count on the icon ("24" unread) when the tile needs you; the line under the name stays as it is. */
    val badge: String? = null
)

/**
 * (1.41) The line under Weigh: your record across every call ([detail]: calls checked, the Brier
 * score, how often you beat the reference), what's left to mark, and a tap to the whole record.
 */
data class RecordLine(val label: String, val detail: String, val toMark: Int, val onClick: () -> Unit)

/**
 * One calm fact for the line under the hello ("backup saved Wed", "nothing new from the Lobster"),
 * or a problem (in red) that needs a look. A tap goes where it's from.
 */
data class StatusNote(val text: String, val onClick: () -> Unit, val problem: Boolean = false)

/** The Home page's optional touches, as set in Settings → Home, with what they need. */
data class HomeExtrasUi(
    val settings: HomeSettings = HomeSettings(),
    /** Things the Lobster brought back, and flashcards due: for the hello. */
    val caught: Int = 0,
    val due: Int = 0,
    val practice: PracticeWeek? = null,
    /** "yesterday", per language. */
    val lastPractised: Map<SpeechLanguage, String> = emptyMap(),
    /** Languages practised in the last two weeks: their chips show; the rest fold into "+N". */
    val recentLanguages: Set<SpeechLanguage> = emptySet(),
    /** Languages practised today: their chips are filled. */
    val todayLanguages: Set<SpeechLanguage> = emptySet()
)

/** What the Home page's extras can do. */
data class HomeActions(
    val onDrill: (Persona) -> Unit = {},
    val onSpeak: (String, SpeechLanguage) -> Unit = { _, _ -> },
    val onAddWord: (DailyWord) -> Unit = {},
    val onAskWord: (DailyWord) -> Unit = {},
    val onAskIdiom: (Idiom) -> Unit = {},
    /** (1.74) Editing Home: move an item of a section ("fav", "pin") from one position to the next. */
    val onMove: (String, Int, Int) -> Unit = { _, _, _ -> },
    /** Take an item off a section, by its id or key. */
    val onRemove: (String, String) -> Unit = { _, _ -> },
    /** Pin a place on Home, by its key. */
    val onPin: (String) -> Unit = {}
)

/** (1.74) Something waiting for you on Today, with the place it's from ("Learn", "Know"). */
data class TodayItem(val from: String, val tile: HomeTile)

/**
 * (1.74) Home as Today. Top: the date, today in Chinese and the almanac line, and a ⋯ menu (Edit
 * Home, Settings). Then a hello with a quiet status line; a new chat beside your last three; Today,
 * only what's waiting, from every place, each card saying where it's from; a word and an idiom for
 * the day; your favourites, whole; and what you've pinned. Learn and Know have pages of their own on
 * the rail (or the bar), so Home no longer repeats them.
 * Editing moves favourites and pins with arrows (a screen reader can use them too) and takes them
 * off with −, under a bar that stays at the top with Done; Edit sits by each section it changes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    script: ChineseScript,
    conversations: List<Conversation>,
    personas: List<Persona>,
    /** The quiet line under the hello: what's calm, and any problem. What needs you is on Today. */
    status: List<StatusNote> = emptyList(),
    /** What's waiting, from every place. */
    today: List<TodayItem>,
    /** Your pinned places, in order. */
    pinned: List<HomeTile>,
    /** Places that could be pinned and aren't. */
    pinnable: List<HomeTile> = emptyList(),
    /** The rail is showing: it carries the SlothLlama mark, Search and Settings, so Home doesn't. */
    railed: Boolean = false,
    /** Favourite personas, in order: a chip each that starts a chat. */
    favourites: List<Persona> = emptyList(),
    /** persona id → when you last wrote to it ("today", "yesterday"…). */
    favouriteNotes: Map<String, String> = emptyMap(),
    /** The "+" after the favourites: choose them in Personas. */
    onChooseFavourites: () -> Unit = {},
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    /** Every chat, with its search. */
    onAllChats: () -> Unit = onSearch,
    onOpenConversation: (String) -> Unit,
    onNewChat: () -> Unit,
    onStartWith: (Persona) -> Unit,
    extras: HomeExtrasUi = HomeExtrasUi(),
    actions: HomeActions = HomeActions()
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    WhileShown {
        while (true) {
            now = System.currentTimeMillis()
            delay(20_000)
        }
    }
    val s = extras.settings
    val traditional = script == ChineseScript.TRADITIONAL
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(now).atZone(zone)
    val day = date.toLocalDate()
    val hour = date.hour
    val lunar = remember(day) { IcuLunar() }
    // The calendar work runs once a day (and when a setting changes), not every tick.
    val dateLine = remember(day, s, traditional) { almanacLine(day, s, lunar, traditional) }
    val shortDateLine = remember(day, s, traditional) { almanacLine(day, s, lunar, traditional, short = true) }
    val todayNote = remember(day, s.festivals) { if (s.festivals) SkyCalendar.next(day, lunar)?.takeIf { it.daysAway == 0 } else null }
    val birthday = remember(day, s.birthday) { s.isBirthday(day.monthValue, day.dayOfMonth, day.isLeapYear) }
    val greeting = remember(now / 3_600_000, s, extras.caught, extras.due, todayNote, birthday, traditional) {
        HomeGreeting.compose(
            GreetingFacts(
                hour = hour, epochDay = day.toEpochDay(), base = slothHello(now), name = s.name,
                birthday = birthday, today = todayNote, caught = extras.caught, due = extras.due
            ),
            GreetingOptions(context = s.contextGreeting, language = s.chineseGreeting, traditional = traditional, moods = s.slothMoods)
        )
    }
    val word = remember(day, s.wordLanguage) { DailyWords.wordFor(day.toEpochDay(), s.wordLanguage) }
    val idiom = remember(day) { DailyWords.idiomFor(day.toEpochDay()) }
    val personaOf = personas.associateBy { it.id }
    val tutorGroups = remember(personas) { tutorGroups(personas) }
    val chineseLine = chineseToday(now, script) +
        if (s.chineseZodiac) " · ${SkyCalendar.BRANCHES[SkyCalendar.doubleHour(hour)]}${if (traditional) "時" else "时"}" else ""

    var editing by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = editing) { editing = false }

    // (2.87) On a phone the almanac's line is shortened, and takes a second line rather than end in "…".
    val top: @Composable (Boolean) -> Unit = { phone ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            DateBlock(
                clock = clockText(now),
                chinese = chineseLine,
                almanac = if (phone) shortDateLine else dateLine,
                almanacLines = if (phone) 2 else 1,
                rows = { almanac(day, hour, s, lunar, traditional) },
                modifier = Modifier.weight(1f).padding(top = 4.dp)
            )
            // Beside the rail, Search and Settings are the rail's.
            if (!railed) {
                IconButton(onClick = onSearch, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.Search, contentDescription = "Search chats", tint = P.Muted)
                }
            }
            HomeMenu(onEdit = { editing = true }, onSettings = onSettings)
        }
    }
    val greetingBlock: @Composable (Boolean) -> Unit = { compact ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            // (1.73) Beside the rail, the mark is at the rail's top, as in SlothLobster.
            if (!railed) {
                SlothPortrait(greeting.mood, compact)
                Spacer(Modifier.width(20.dp))
            }
            Column {
                greeting.chinese?.let { zh -> ChineseHelloLine(zh, actions.onSpeak) }
                Text(
                    greeting.hello, color = P.Text, fontSize = if (compact) 30.sp else 34.sp, fontWeight = FontWeight.Medium,
                    lineHeight = if (compact) 36.sp else 40.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    greeting.sub, color = P.Muted, fontSize = 17.sp, lineHeight = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (status.isNotEmpty()) StatusLine(status)
            }
        }
    }
    val mainActions: @Composable (Boolean) -> Unit = { phone ->
        // (2.82) On a phone, the last chat only (All chats › for the rest), so Your places starts higher.
        val recent = conversations.take(if (phone) 1 else 3)
        if (phone) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NewChatBar(onNewChat)
                if (recent.isNotEmpty()) RecentChats(recent, personaOf, now, onOpenConversation, onAllChats, Modifier.fillMaxWidth())
            }
        } else if (recent.isEmpty()) {
            NewChatCard(Modifier.fillMaxWidth(), onNewChat)
        } else {
            // A new chat beside your last three, the same height.
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                NewChatCard(Modifier.weight(2f).fillMaxHeight(), onNewChat)
                RecentChats(recent, personaOf, now, onOpenConversation, onAllChats, Modifier.weight(3f).fillMaxHeight())
            }
        }
    }
    val daily: @Composable (Boolean, Boolean) -> Unit = { sideBySide, phone ->
        if (s.wordOfDay || s.idiomOfDay) {
            Column {
                SectionLabel("A little Chinese", if (phone) 6.dp else SECTION_LABEL_GAP)
                DailyStrip(
                    word = word.takeIf { s.wordOfDay },
                    idiom = idiom.takeIf { s.idiomOfDay },
                    traditional = traditional,
                    script = script,
                    actions = actions,
                    sideBySide = sideBySide,
                    phone = phone
                )
            }
        }
    }
    // (2.82) Your places: Today and Pinned as one grid, so nothing shows twice. Your pins keep
    // their order and light up where they are when they need you; what needs you but isn't
    // pinned comes first, until it's done. (Until 2.82 a pinned tile that needed you showed in
    // Today and again in Pinned.)
    val places: List<HomeTile> = remember(today, pinned) {
        val pinnedKeys = pinned.map { it.key }.toSet()
        today.map { it.tile }.filter { it.key !in pinnedKeys }.distinctBy { it.key } + pinned
    }
    val placesSection: @Composable () -> Unit = {
        Column {
            SectionHead("Your places", if (editing) null else ({ editing = true }))
            if (places.isEmpty()) {
                Text("Nothing's waiting. Edit pins the places you use most.", color = P.Muted, style = SlothType.Body)
            } else {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val perRow = columns(maxWidth, PIN_MIN)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        places.chunked(perRow).forEach { row ->
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { tile ->
                                    ThingTile(tile, stacked = false, arranging = false, picked = false, modifier = Modifier.weight(1f).fillMaxHeight(), onClick = tile.onClick)
                                }
                                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
    // (2.82) [oneLine], on a phone: one line of chips to slide along (faded at the edge where
    // there's more), without their "2 days ago" notes, so Your places starts higher. Elsewhere,
    // and while arranging, every favourite wraps onto more lines, as since 1.74.
    val favouritesSection: @Composable (Boolean) -> Unit = { oneLine ->
        val chips: @Composable () -> Unit = {
                favourites.forEachIndexed { i, persona ->
                    FavouriteChip(
                        persona = persona,
                        note = if (oneLine) null else favouriteNotes[persona.id],
                        active = persona.speech != null && persona.speech in extras.todayLanguages,
                        editing = editing,
                        onClick = { onStartWith(persona) },
                        onDrill = if (s.tutorDrills && persona.speech != null && !editing) ({
                            tutorGroups.firstOrNull { it.language == persona.speech }?.let { actions.onDrill(drillTutor(it)) }
                        }) else null,
                        onEarlier = if (i > 0) ({ actions.onMove("fav", i, i - 1) }) else null,
                        onLater = if (i < favourites.lastIndex) ({ actions.onMove("fav", i, i + 1) }) else null,
                        onRemove = { actions.onRemove("fav", persona.id) }
                    )
                }
                AddFavourite(onChooseFavourites)
        }
        Column {
            SectionHead("Favourites", if (editing) null else ({ editing = true }))
            if (oneLine && !editing) {
                val scroll = rememberScrollState()
                Row(
                    Modifier.fillMaxWidth().fadeEdges(scroll).horizontalScroll(scroll),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
                ) { chips() }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { chips() }
            }
        }
    }
    val pinnedSection: @Composable () -> Unit = {
        if (pinned.isNotEmpty() || editing) {
            Column {
                SectionHead("Pinned", if (editing) null else ({ editing = true }))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val perRow = columns(maxWidth, PIN_MIN)
                    val cells: List<HomeTile?> = pinned + if (editing) listOf(null) else emptyList()
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        cells.chunked(perRow).forEachIndexed { r, row ->
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEachIndexed { j, tile ->
                                    val i = r * perRow + j
                                    val m = Modifier.weight(1f).fillMaxHeight()
                                    when {
                                        tile == null -> PinPlace(pinnable, m) { actions.onPin(it) }
                                        editing -> EditTile(
                                            tile, m,
                                            onEarlier = if (i > 0) ({ actions.onMove("pin", i, i - 1) }) else null,
                                            onLater = if (i < pinned.lastIndex) ({ actions.onMove("pin", i, i + 1) }) else null,
                                            onRemove = { actions.onRemove("pin", tile.key) }
                                        )
                                        else -> ThingTile(tile, stacked = false, arranging = false, picked = false, modifier = m, onClick = tile.onClick)
                                    }
                                }
                                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
    // Editing: Today fills itself, so the page shows only what can be arranged.
    val editingPage: @Composable () -> Unit = {
        favouritesSection(false)
        pinnedSection()
        Text(
            "What's waiting in Learn and Know joins your places by itself, lit, until it's done. Long-press a tutor among your favourites for a five-minute drill.",
            color = P.Muted, style = SlothType.Small
        )
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(P.Canvas)
            .statusBarsPadding()
    ) {
        // (1.74) No padding for the navigation bar here: the app's frame already keeps every page
        // clear of it and of the places' bar, and padding again here is the likely source of the
        // empty band a phone showed above the bar.
        val twoPages = maxWidth >= TWO_PAGES && maxWidth > maxHeight
        val phone = maxWidth < PHONE
        // Read here, in the box's own scope: inside the Box below, maxHeight isn't reachable.
        val tallScreen = maxHeight >= TALL_PORTRAIT
        val roomy = room().wide
        Column(Modifier.fillMaxSize()) {
            if (editing) EditBar { editing = false }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                when {
                    editing -> HomePage(
                        Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = if (phone) 16.dp else 24.dp),
                        top = 16.dp, bottom = 20.dp, maxGap = 32.dp
                    ) { editingPage() }
                    twoPages -> {
                        // Sideways: you on the left (the hello, chats, favourites, the day's
                        // Chinese), what's waiting and your pins on the right.
                        Column(Modifier.fillMaxSize().padding(horizontal = if (roomy) 40.dp else 24.dp, vertical = 16.dp)) {
                            top(false)
                            Row(Modifier.weight(1f).padding(top = 12.dp)) {
                                HomePage(Modifier.weight(1f)) {
                                    greetingBlock(true)
                                    mainActions(false)
                                    favouritesSection(false)
                                    daily(false, false)
                                }
                                Box(Modifier.padding(horizontal = if (roomy) 32.dp else 20.dp, vertical = 8.dp).width(1.dp).fillMaxHeight().background(P.Card))
                                HomePage(Modifier.weight(1f), top = 8.dp) {
                                    placesSection()
                                }
                            }
                        }
                    }
                    phone -> HomePage(Modifier.fillMaxWidth().padding(horizontal = 16.dp), top = 12.dp, bottom = 16.dp) {
                        top(true)
                        greetingBlock(true)
                        mainActions(true)
                        favouritesSection(true)
                        placesSection()
                        daily(true, true)
                    }
                    else -> HomePage(
                        Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 24.dp),
                        top = 16.dp, bottom = 20.dp, maxGap = if (tallScreen) 56.dp else 40.dp
                    ) {
                        top(false)
                        greetingBlock(false)
                        mainActions(false)
                        favouritesSection(false)
                        placesSection()
                        daily(true, false)
                    }
                }
            }
        }
    }
}

/** A page of Home: its sections spread over the height available, scrolling only if they can't fit. */
@Composable
private fun HomePage(modifier: Modifier, top: Dp = 0.dp, bottom: Dp = 0.dp, maxGap: Dp = 48.dp, content: @Composable () -> Unit) {
    BoxWithConstraints(modifier.fillMaxHeight()) {
        val height = maxHeight
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = height)
                .padding(top = top, bottom = bottom),
            verticalArrangement = Spread(20.dp, maxGap)
        ) { content() }
    }
}

/** Narrowest sideways screen that gets Home's two pages (an open foldable is about 750–880dp). */
private val TWO_PAGES = 720.dp

/** Narrower than this upright is a phone (a Galaxy S25+ is about 412 dp; a small tablet 600+). */
private val PHONE = 600.dp

/** An upright screen at least this tall (a Y700 is about 1,280 dp) spreads Home out more. */
private val TALL_PORTRAIT = 1000.dp

/** A favourite's name gets at most this much room; past it, it ends in "…". */
private val FAV_NAME = 180.dp

/** Today's cards and the pinned tiles: the narrowest each gets before the grid drops a column. */
private val PIN_MIN = 200.dp

/** Every favourite chip is this tall, with or without its "today" line. */
private val FAV_HEIGHT = 60.dp

// --- The date, today in Chinese, and the almanac ----------------------------------------------

/**
 * The date, today in Chinese (with the double hour) and a faint third line: the festival or
 * solar term, the New Year countdown and the Sun's sign. A tap opens the almanac.
 */
@Composable
private fun DateBlock(
    clock: String,
    chinese: String,
    almanac: AlmanacLine?,
    almanacLines: Int,
    rows: () -> List<AlmanacRow>,
    modifier: Modifier
) {
    var shown by remember { mutableStateOf(false) }
    Box(modifier) {
        Column(
            Modifier
                .clip(SlothShapes.Field)
                .clickable(role = Role.Button, onClickLabel = "Open the almanac") { shown = true }
                .padding(end = 8.dp, bottom = 2.dp)
        ) {
            Text(clock, color = P.Muted, fontSize = 15.sp)
            Text(chinese, color = P.Faint, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
            almanac?.let {
                Text(
                    it.text, color = if (it.special) P.Accent else P.Faint, fontSize = 13.sp, lineHeight = 18.sp,
                    maxLines = almanacLines, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        DropdownMenu(expanded = shown, onDismissRequest = { shown = false }, modifier = Modifier.background(P.Elevated)) {
            Column(Modifier.widthIn(min = 280.dp, max = 420.dp).padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text(
                    "ALMANAC", color = P.Faint, fontSize = 11.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                val list = rows()
                if (list.isEmpty()) Text("Turn on festivals or the zodiac in Settings → Home.", color = P.Muted, fontSize = 13.sp)
                list.forEach { r ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(r.label, color = P.Faint, fontSize = 13.sp)
                        Text(r.text, color = P.Text, fontSize = 14.sp, lineHeight = 19.sp)
                    }
                }
                Text(
                    "Worked out on this tablet: the solar terms from the Sun's position, in China's time.",
                    color = P.Faint, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                )
            }
        }
    }
}

// --- The hello ---------------------------------------------------------------------------------

/** 早晨 · zou2 san4, small above the hello; a tap says it aloud. */
@Composable
private fun ChineseHelloLine(zh: ChineseHello, onSpeak: (String, SpeechLanguage) -> Unit) {
    val language = if (zh.cantonese) SpeechLanguage.CANTONESE else SpeechLanguage.MANDARIN
    Row(
        Modifier
            .clip(SlothShapes.Row)
            .clickable(role = Role.Button, onClickLabel = "Say it") { onSpeak(zh.text, language) }
            .padding(bottom = 6.dp)
            .semantics { contentDescription = "${zh.text}, ${zh.reading}. ${language.label}." },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(zh.text, color = P.Accent, fontSize = 16.sp)
        Spacer(Modifier.width(8.dp))
        Text(zh.reading, color = P.Faint, fontSize = 13.sp)
    }
}

/** The sloth, with a small touch for the moment: a coffee, a lantern, a party, the coral of a catch. */
@Composable
private fun SlothPortrait(mood: SlothMood, compact: Boolean) {
    val w = if (compact) 58.dp else 66.dp
    val h = if (compact) 50.dp else 58.dp
    Box(Modifier.size(width = w + 10.dp, height = h + 8.dp)) {
        Image(
            painter = painterResource(R.drawable.sloth_llama),
            contentDescription = null,
            modifier = Modifier.size(width = w, height = h).align(Alignment.BottomStart)
        )
        when (mood) {
            SlothMood.COFFEE -> Text("☕", fontSize = 15.sp, modifier = Modifier.align(Alignment.BottomEnd).clearAndSetSemantics {})
            SlothMood.LANTERN -> Text("🏮", fontSize = 15.sp, modifier = Modifier.align(Alignment.TopEnd).clearAndSetSemantics {})
            SlothMood.BIRTHDAY -> Text("🎂", fontSize = 15.sp, modifier = Modifier.align(Alignment.BottomEnd).clearAndSetSemantics {})
            SlothMood.CATCH -> Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-4).dp, y = 4.dp)
                    .size(11.dp)
                    .border(2.dp, P.Canvas, CircleShape)
                    .clip(CircleShape)
                    .background(P.Lobster)
            )
            SlothMood.SLEEPY -> Sleepy(Modifier.align(Alignment.TopEnd))
            SlothMood.NONE -> {}
        }
    }
}

/** Two small z's drifting in and out (still, if animations are off on the tablet). */
@Composable
private fun Sleepy(modifier: Modifier) {
    val context = LocalContext.current
    val still = remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val fade = if (still) 0.7f else {
        val t = rememberInfiniteTransition(label = "sleepy")
        val a by t.animateFloat(0.25f, 0.85f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Reverse), label = "z")
        a
    }
    Row(modifier.alpha(fade).clearAndSetSemantics {}, verticalAlignment = Alignment.Top) {
        Text("z", color = P.Faint, fontSize = 11.sp, fontStyle = FontStyle.Italic, modifier = Modifier.offset(y = 6.dp))
        Text("z", color = P.Faint, fontSize = 14.sp, fontStyle = FontStyle.Italic)
    }
}

// --- A word and an idiom for the day ------------------------------------------------------------

/**
 * The day's word and idiom as two quiet lines (side by side in portrait). The word has Listen and
 * a menu (flashcards, ask the teacher); a tap on the idiom tells its story. (2.87) On a [phone] each
 * is a small stack in half the width, and Listen moves into the word's menu: side by side as on a
 * tablet, the two buttons left the reading and the meaning no room.
 */
@Composable
private fun DailyStrip(word: DailyWord?, idiom: Idiom?, traditional: Boolean, script: ChineseScript, actions: HomeActions, sideBySide: Boolean, phone: Boolean) {
    if (phone && word != null && idiom != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
            WordStack(word, traditional, script, actions, Modifier.weight(1f))
            IdiomLine(idiom, traditional, actions, Modifier.weight(1f), stacked = true)
        }
    } else if (sideBySide && word != null && idiom != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            WordLine(word, traditional, script, actions, Modifier.weight(1f))
            IdiomLine(idiom, traditional, actions, Modifier.weight(1f))
        }
    } else {
        Column {
            word?.let { WordLine(it, traditional, script, actions, Modifier.fillMaxWidth()) }
            idiom?.let { IdiomLine(it, traditional, actions, Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun WordLine(word: DailyWord, traditional: Boolean, script: ChineseScript, actions: HomeActions, modifier: Modifier) {
    val language = if (word.cantonese) SpeechLanguage.CANTONESE else SpeechLanguage.MANDARIN
    val written = word.written(traditional)
    var menu by remember { mutableStateOf(false) }
    Row(modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(languageMark(language, script), color = P.Faint, fontSize = 11.sp, modifier = Modifier.width(22.dp))
        Text(written, color = P.Text, lineHeight = 24.sp, fontSize = 22.sp, maxLines = 1)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(word.reading, color = P.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(word.meaning, color = P.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { actions.onSpeak(written, language) }, modifier = Modifier.size(44.dp)) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Say $written", tint = P.Muted, modifier = Modifier.size(20.dp))
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Outlined.MoreHoriz, contentDescription = "More for $written", tint = P.Muted, modifier = Modifier.size(20.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
                WordActions(word, language, actions) { menu = false }
            }
        }
    }
}

/** What you can do with the day's word: keep it, or ask its teacher. */
@Composable
private fun WordActions(word: DailyWord, language: SpeechLanguage, actions: HomeActions, onPicked: () -> Unit) {
    DropdownMenuItem(
        leadingIcon = { Icon(Icons.Outlined.LibraryAdd, contentDescription = null, tint = P.Muted) },
        text = { Text("Add to flashcards", color = P.Text) },
        onClick = { onPicked(); actions.onAddWord(word) }
    )
    DropdownMenuItem(
        leadingIcon = { Icon(Icons.Outlined.School, contentDescription = null, tint = P.Muted) },
        text = { Text("Ask the ${language.label} teacher", color = P.Text) },
        onClick = { onPicked(); actions.onAskWord(word) }
    )
}

/** (2.87) The day's word on a phone: characters, reading, meaning; a tap says it whole, with Listen. */
@Composable
private fun WordStack(word: DailyWord, traditional: Boolean, script: ChineseScript, actions: HomeActions, modifier: Modifier) {
    val language = if (word.cantonese) SpeechLanguage.CANTONESE else SpeechLanguage.MANDARIN
    val written = word.written(traditional)
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        DailyStack(written, languageMark(language, script), word.reading, word.meaning, "Say it, or more") { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(P.Elevated)) {
            Column(Modifier.widthIn(max = 300.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(written, color = P.Text, style = SlothType.Title)
                Text(word.reading, color = P.Muted, style = SlothType.Small)
                Text(word.meaning, color = P.Text, style = SlothType.Body, modifier = Modifier.padding(top = 4.dp))
            }
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = P.Muted) },
                text = { Text("Say it", color = P.Text) },
                onClick = { actions.onSpeak(written, language) }
            )
            WordActions(word, language, actions) { open = false }
        }
    }
}

/** (2.87) Characters over their reading and meaning, one line each: a day's word or idiom on a phone. */
@Composable
private fun DailyStack(written: String, mark: String, reading: String, meaning: String, tapLabel: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(SlothShapes.Field).clickable(role = Role.Button, onClickLabel = tapLabel, onClick = onClick).padding(vertical = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(written, color = P.Text, style = SlothType.Title, maxLines = 1)
            Text(mark, color = P.Faint, style = SlothType.Small, modifier = Modifier.clearAndSetSemantics {})
        }
        Text(reading, color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(meaning, color = P.Text, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun IdiomLine(idiom: Idiom, traditional: Boolean, actions: HomeActions, modifier: Modifier, stacked: Boolean = false) {
    var story by remember(idiom) { mutableStateOf(false) }
    Box(modifier) {
        if (stacked) DailyStack(idiom.written(traditional), "成", idiom.pinyin, idiom.meaning, "Tell its story") { story = true }
        else Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(SlothShapes.Field)
                .clickable(role = Role.Button, onClickLabel = "Tell its story") { story = true },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("成", color = P.Faint, fontSize = 11.sp, modifier = Modifier.width(22.dp).clearAndSetSemantics {})
            Text(idiom.written(traditional), color = P.Text, lineHeight = 24.sp, fontSize = 22.sp, maxLines = 1)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(idiom.pinyin, color = P.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(idiom.meaning, color = P.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        DropdownMenu(expanded = story, onDismissRequest = { story = false }, modifier = Modifier.background(P.Elevated)) {
            Column(Modifier.widthIn(min = 260.dp, max = 420.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(idiom.written(traditional), color = P.Text, lineHeight = 24.sp, fontSize = 22.sp)
                Text(idiom.pinyin, color = P.Muted, fontSize = 13.sp)
                Text(idiom.meaning, color = P.Text, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
                Text(
                    "Literally: ${idiom.literal}", color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp, fontStyle = FontStyle.Italic,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (idiom.story.isNotBlank()) {
                    Text(idiom.story, color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
            DropdownMenuItem(
                leadingIcon = { Icon(Icons.Outlined.School, contentDescription = null, tint = P.Muted) },
                text = { Text("Ask the teacher about it", color = P.Text) },
                onClick = { story = false; actions.onAskIdiom(idiom) }
            )
        }
    }
}

// --- Practice -------------------------------------------------------------------------------------

/** (1.73) The practice dots with their label, for Learn's page. */
@Composable
internal fun PracticeLine(week: PracticeWeek) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PracticeDots(week)
        Spacer(Modifier.width(8.dp))
        Text("past 7 days", color = P.Faint, style = SlothType.Small, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
    }
}

/** Seven quiet dots, today last: filled for a day with any practice. */
@Composable
private fun PracticeDots(week: PracticeWeek) {
    Row(
        Modifier
            .padding(top = 2.dp)
            .semantics { contentDescription = "Practised ${week.count} of the last 7 days" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        week.days.forEachIndexed { i, done ->
            val todayDot = i == week.days.lastIndex
            Box(
                Modifier
                    .size(if (todayDot) 9.dp else 7.dp)
                    .clip(CircleShape)
                    .then(if (done) Modifier.background(P.Accent) else Modifier.border(1.dp, if (todayDot) P.Muted else P.BorderStrong, CircleShape))
            )
        }
    }
}

/** The tutors for one language: a partner, a teacher, custom ones. */
data class TutorGroup(val language: SpeechLanguage, val tutors: List<Persona>)

/** One group per language, in the languages' order; each group's partner first. */
fun tutorGroups(personas: List<Persona>): List<TutorGroup> =
    personas.filter { it.speech != null }
        .groupBy { it.speech!! }
        .toSortedMap(compareBy { it.ordinal })
        .map { (language, list) -> TutorGroup(language, list.sortedBy { if (roleOf(it, language) == "Partner") 0 else 1 }) }

/** "Mandarin Teacher" → "Teacher"; a tutor named just for its language is the partner. */
fun roleOf(tutor: Persona, language: SpeechLanguage): String {
    val rest = tutor.name.removePrefix(language.label).trim()
    return if (rest.isEmpty()) "Partner" else rest
}

/** The tutor who runs a drill: the teacher if there is one. */
fun drillTutor(group: TutorGroup): Persona =
    group.tutors.firstOrNull { roleOf(it, group.language) == "Teacher" } ?: group.tutors.first()

/** A short mark for a language: its own script for Chinese and Japanese, a code otherwise. */
fun languageMark(language: SpeechLanguage, script: ChineseScript): String = when (language) {
    SpeechLanguage.MANDARIN -> "中"
    SpeechLanguage.CANTONESE -> if (script == ChineseScript.TRADITIONAL) "粵" else "粤"
    SpeechLanguage.JAPANESE -> "日"
    SpeechLanguage.FRENCH -> "FR"
    SpeechLanguage.GERMAN -> "DE"
    SpeechLanguage.SPANISH -> "ES"
    SpeechLanguage.ITALIAN -> "IT"
}

private fun ago(time: Long, now: Long): String =
    if (time <= 0 || now - time < 60_000) "just now"
    else DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()

@Composable
private fun toneColor(tone: Tone): Color = when (tone) {
    Tone.ACCENT -> P.Accent
    Tone.LOBSTER -> P.Lobster
    Tone.QUIET, Tone.OK -> P.Muted
    Tone.PROBLEM -> P.Danger
    Tone.STALE -> P.Warning
}

@Composable
private fun SectionLabel(text: String, gap: Dp = SECTION_LABEL_GAP) {
    Text(
        text, color = P.Muted, style = SlothType.Section,
        modifier = Modifier.padding(bottom = gap).semantics { heading() }
    )
}

private val SECTION_LABEL_GAP = 14.dp

/**
 * Like SpaceBetween while everything fits (gaps up to [max]), but never closer than [min]: once the
 * page is taller than the screen it scrolls with steady gaps instead of squeezing them to nothing.
 */
private class Spread(private val min: Dp, private val max: Dp) : Arrangement.Vertical {
    override val spacing: Dp = min

    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        if (sizes.isEmpty()) return
        val gaps = (sizes.size - 1).coerceAtLeast(1)
        val gap = ((totalSize - sizes.sum()) / gaps).coerceIn(min.roundToPx(), max.roundToPx())
        var y = 0
        sizes.forEachIndexed { i, size ->
            outPositions[i] = y
            y += size + gap
        }
    }
}

/**
 * (2.5) New chat as the writing box, as in Claude and the chat itself: "Ask anything" waiting in a
 * raised box, the white + at its corner. A tap anywhere on it starts the chat.
 */
@Composable
private fun NewChatCard(modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(SharedLook.WritingBoxCorner)
    Column(
        modifier
            .heightIn(min = 124.dp)
            .clip(shape)
            .background(P.Elevated)
            .border(1.dp, P.Border, shape)
            .clickable(role = Role.Button, onClickLabel = "New chat", onClick = onClick)
            .semantics { contentDescription = "New chat: ask anything, private, on this device" }
            .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text("Ask anything", color = P.Muted, style = SlothType.Title.copy(fontWeight = FontWeight.Normal), modifier = Modifier.padding(end = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("New chat · private, on this device", color = P.Faint, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(44.dp).clip(CircleShape).background(P.Inverse), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = P.OnInverse, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/**
 * The quiet line under the hello: a green dot and what's calm ("Nothing new from the Lobster ·
 * backup saved Wed"), or a red dot with the problem first. A tap opens the first thing it names.
 */
@Composable
private fun StatusLine(notes: List<StatusNote>) {
    val ordered = notes.sortedByDescending { it.problem }
    val problem = ordered.first().problem
    val text = buildAnnotatedString {
        ordered.forEachIndexed { i, note ->
            if (i > 0) append(" · ")
            val words = if (i == 0) note.text.replaceFirstChar { it.uppercase() } else note.text
            if (note.problem) withStyle(SpanStyle(color = P.Danger)) { append(words) } else append(words)
        }
    }
    Row(
        Modifier
            .padding(top = 6.dp)
            .clip(SlothShapes.Field)
            .clickable(role = Role.Button) { ordered.first().onClick() }
            .padding(vertical = 4.dp),
        // (2.4.1) The dot sits by the first line, and two lines sit close, not 24 sp apart.
        verticalAlignment = Alignment.Top
    ) {
        Box(Modifier.padding(top = 6.5.dp).size(7.dp).clip(CircleShape).background(if (problem) P.Danger else P.Success))
        Spacer(Modifier.width(10.dp))
        Text(text, color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A place to go: an outlined tile with an icon, a name and a live line. Narrow: the icon above the
 * name. Arranging: a dashed outline, and a filled moss one on the tile picked to swap.
 */
@Composable
internal fun ThingTile(tile: HomeTile, stacked: Boolean, arranging: Boolean, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = SlothShapes.Card
    val lit = tile.badge != null && tile.tone.needsYou
    val litColor = if (tile.tone == Tone.LOBSTER) P.Lobster else P.Accent
    val frame = when {
        picked -> Modifier.background(P.AccentSoft).border(2.dp, P.Accent, shape)
        arranging -> Modifier.dashedBorder(P.BorderStrong, 16.dp)
        lit -> Modifier.border(1.dp, litColor.copy(alpha = 0.55f), shape)
        else -> Modifier.border(1.dp, P.Border, shape)
    }
    val icon: @Composable () -> Unit = {
        Box {
            Icon(tile.icon, contentDescription = null, tint = if (lit || tile.tone == Tone.LOBSTER) litColor else P.Muted, modifier = Modifier.size(22.dp))
            if (lit && !picked && !arranging) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 9.dp, y = (-7).dp)
                        .heightIn(min = 16.dp)
                        .widthIn(min = 16.dp)
                        .clip(SlothShapes.Row)
                        .background(litColor)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tile.badge.orEmpty(), color = P.OnAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp, maxLines = 1)
                }
            }
        }
    }
    val text: @Composable () -> Unit = {
        Column {
            Text(tile.label, color = P.Text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = if (picked) "Picked" else tile.detail
            if (line.isNotBlank()) {
                // A lit tile's line keeps its own colour (the badge carries the count); a status line takes the accent.
                Text(
                    line, color = when {
                        picked || (tile.tone == Tone.ACCENT && tile.badge == null) -> P.Accent
                        tile.tone == Tone.STALE -> P.Warning
                        else -> P.Muted
                    }, fontSize = 13.sp,
                    lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
    val base = modifier
        .heightIn(min = 76.dp)
        .clip(shape)
        .then(frame)
        .clickable(role = Role.Button, onClickLabel = if (arranging) "Pick to swap" else null, onClick = onClick)
    if (stacked) {
        Column(base.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            icon()
            text()
        }
    } else {
        Row(base.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) { text() }
        }
    }
}

/** A dashed rounded outline, for tiles while Home is being arranged. */
private fun Modifier.dashedBorder(color: Color, radius: Dp): Modifier = drawBehind {
    val stroke = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
    val inset = stroke.width / 2
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - stroke.width, size.height - stroke.width),
        cornerRadius = CornerRadius(radius.toPx()),
        style = stroke
    )
}

/**
 * A favourite persona: its badge, its name and when you last wrote to it. A tap starts a chat;
 * a long press on a tutor starts a five-minute drill. (1.74) Editing: a dashed outline, arrows to
 * move it a step, and − to take it off the favourites.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavouriteChip(
    persona: Persona,
    note: String?,
    active: Boolean,
    editing: Boolean,
    onClick: () -> Unit,
    onDrill: (() -> Unit)?,
    onEarlier: (() -> Unit)?,
    onLater: (() -> Unit)?,
    onRemove: () -> Unit
) {
    val shape = RoundedCornerShape(30.dp)
    Box {
        Row(
            Modifier
                .heightIn(min = FAV_HEIGHT)
                .clip(shape)
                .then(if (editing) Modifier.dashedBorder(P.BorderStrong, 30.dp) else Modifier.border(1.dp, P.Control, shape))
                .then(
                    if (editing) Modifier
                    else Modifier.combinedClickable(
                        role = Role.Button,
                        onClickLabel = "Chat with ${persona.name}",
                        onLongClickLabel = if (onDrill != null) "Five-minute drill" else null,
                        onLongClick = onDrill,
                        onClick = onClick
                    )
                )
                .padding(start = 8.dp, end = if (editing) 6.dp else 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(if (active) P.AccentSoft else P.Elevated),
                contentAlignment = Alignment.Center
            ) {
                Text(persona.badge, color = if (persona.badge == "Au") TraderGold else P.Accent, style = SlothType.Body.copy(fontWeight = FontWeight.Medium), maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.widthIn(max = FAV_NAME)) {
                Text(persona.name, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!note.isNullOrBlank() && !editing) Text(note, color = P.Faint, style = SlothType.Small, maxLines = 1)
            }
            if (editing) MoveArrows(persona.name, onEarlier, onLater)
        }
        if (editing) RemoveBadge("Take ${persona.name} off favourites", onRemove)
    }
}


/** After the favourites: choose them in Personas (the star on each). */
@Composable
private fun AddFavourite(onClick: () -> Unit) {
    Box(
        Modifier
            .size(FAV_HEIGHT)
            .clip(CircleShape)
            .dashedBorder(P.BorderStrong, 30.dp)
            .clickable(role = Role.Button, onClickLabel = "Choose favourites", onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Outlined.Add, contentDescription = "Choose favourites", tint = P.Muted, modifier = Modifier.size(20.dp))
    }
}

/** Screens at least this wide get two panes (a Y700 in landscape is about 1,280 dp). */
val WIDE = 840.dp

/** The record line under Weigh: a quiet bordered row, the count to mark in the accent. */
@Composable
internal fun RecordRow(r: RecordLine) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(SlothShapes.Field)
            .border(1.dp, P.Border, SlothShapes.Field)
            .clickable(role = Role.Button, onClick = r.onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Outlined.TrackChanges, contentDescription = null, tint = P.Accent, modifier = Modifier.size(18.dp))
        Text(r.label, color = P.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Text(r.detail, color = P.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (r.toMark > 0) Text("${r.toMark} to mark", color = P.Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = P.Faint, modifier = Modifier.size(18.dp))
    }
}

/** (1.74) Home's ⋯ menu: Edit Home (favourites and pins) and Settings. */
@Composable
private fun HomeMenu(onEdit: () -> Unit, onSettings: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Outlined.MoreHoriz, contentDescription = "More: edit Home, settings", tint = P.Muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(P.Elevated)) {
            DropdownMenuItem(
                text = { Text("Edit Home", color = P.Text) },
                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null, tint = P.Muted) },
                onClick = { open = false; onEdit() }
            )
            DropdownMenuItem(
                text = { Text("Settings", color = P.Text) },
                leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null, tint = P.Muted) },
                onClick = { open = false; onSettings() }
            )
        }
    }
}

/** A section's label, with Edit at its end when the section can be arranged. */
@Composable
private fun SectionHead(text: String, onEdit: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SectionLabel(text, gap = 0.dp) }
        if (onEdit != null) SlothLink("Edit", onClick = onEdit)
    }
}

/** (1.74) While editing: one bar at the top that stays put, saying what to do, with Done. */
@Composable
private fun EditBar(onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(P.AccentSoft).padding(start = 24.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Editing Home", color = P.Text, style = SlothType.Heading, modifier = Modifier.semantics { heading() })
            Text("Move with the arrows, take off with −.", color = P.Muted, style = SlothType.Small)
        }
        SlothButton("Done", primary = true, onClick = onDone)
    }
}

/** Two small arrows that move an item a step earlier or later; one that can't is left out. */
@Composable
private fun MoveArrows(name: String, onEarlier: (() -> Unit)?, onLater: (() -> Unit)?) {
    Row(Modifier.padding(start = 4.dp)) {
        IconButton(onClick = { onEarlier?.invoke() }, enabled = onEarlier != null, modifier = Modifier.size(44.dp)) {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Move $name earlier",
                tint = if (onEarlier != null) P.Text else P.Border
            )
        }
        IconButton(onClick = { onLater?.invoke() }, enabled = onLater != null, modifier = Modifier.size(44.dp)) {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Move $name later",
                tint = if (onLater != null) P.Text else P.Border
            )
        }
    }
}

/** The − at an item's top left while editing. */
@Composable
private fun BoxScope.RemoveBadge(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .align(Alignment.TopStart)
            .offset(x = (-8).dp, y = (-8).dp)
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(P.DangerSoft), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Remove, contentDescription = null, tint = P.Danger, modifier = Modifier.size(16.dp))
        }
    }
}

/** A pinned place while editing: its icon and name, the arrows, and −. */
@Composable
private fun EditTile(tile: HomeTile, modifier: Modifier, onEarlier: (() -> Unit)?, onLater: (() -> Unit)?, onRemove: () -> Unit) {
    Box(modifier) {
        Row(
            Modifier.fillMaxSize().heightIn(min = 72.dp).clip(SlothShapes.Card).dashedBorder(P.BorderStrong, 16.dp)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(tile.icon, contentDescription = null, tint = P.Muted, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Text(tile.label, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            MoveArrows(tile.label, onEarlier, onLater)
        }
        RemoveBadge("Unpin ${tile.label}", onRemove)
    }
}

/** "Pin a place": a dashed tile that lists every place not pinned yet. */
@Composable
private fun PinPlace(pinnable: List<HomeTile>, modifier: Modifier, onPin: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxSize().heightIn(min = 72.dp).clip(SlothShapes.Card).dashedBorder(P.BorderStrong, 16.dp)
                .clickable(role = Role.Button, enabled = pinnable.isNotEmpty()) { open = true },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, tint = P.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (pinnable.isEmpty()) "Everything's pinned" else "Pin a place", color = P.Accent, style = SlothType.Body)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(P.Elevated)) {
            pinnable.forEach { tile ->
                DropdownMenuItem(
                    text = { Text(tile.label, color = P.Text) },
                    leadingIcon = {
                        Icon(tile.icon, contentDescription = null, tint = P.Muted)
                    },
                    onClick = { open = false; onPin(tile.key) }
                )
            }
        }
    }
}


/**
 * (1.74) Your last chats, each a row to tap (what it's about, who with, when), and All chats. Took
 * the place of the one Continue card.
 */
@Composable
private fun RecentChats(
    recent: List<Conversation>,
    personaOf: Map<String, Persona>,
    now: Long,
    onOpen: (String) -> Unit,
    onAll: () -> Unit,
    modifier: Modifier
) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(P.Elevated).padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Schedule, contentDescription = null, tint = P.Faint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Pick up where you left off", color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            SlothLink("All chats", onClick = onAll)
        }
        recent.forEachIndexed { i, c ->
            if (i > 0) HorizontalDivider(color = P.Border)
            Column(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .clickable(role = Role.Button, onClickLabel = "Continue this chat") { onOpen(c.id) }
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(c.title.ifBlank { "Chat" }, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(personaOf[c.personaId]?.name.orEmpty(), ago(c.updatedAt, now)).filter { it.isNotBlank() }.joinToString(" · "),
                    color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** (1.74) A phone's new chat: one filled row, as tall as a touch wants, with the promise beside it. */
@Composable
private fun NewChatBar(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(20.dp)).background(P.Accent)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(P.OnAccent), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Add, contentDescription = null, tint = P.Accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text("New chat", color = P.OnAccent, style = SlothType.Title.copy(fontWeight = FontWeight.Medium))
            Text("Ask anything · private, on this device", color = P.OnAccent, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
