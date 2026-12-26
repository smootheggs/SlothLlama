package app.slothlobster.ui

import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import app.slothlobster.core.Find
import androidx.compose.runtime.remember
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.slothlobster.R
import app.slothlobster.core.Job
import app.slothlobster.core.JobState
import app.slothlobster.core.Saved

enum class Tab(val label: String, val icon: ImageVector) {
    DECK("Deck", LobsterIcons.Deck),
    ORDERS("Orders", LobsterIcons.Orders),
    WATCH("Watch", LobsterIcons.Watch),
    // (1.21) The radio.
    LISTEN("Listen", LobsterIcons.Radio),
    LOG("Log", LobsterIcons.Log)
}

/**
 * The whole app. On a phone: one screen at a time with a bar of five tabs at the bottom. On a
 * tablet (or a phone sideways): a rail on the left, and the page in a rounded sheet beside it
 * (1.22); on wide screens the Deck and Orders show the chosen job in a second sheet beside the
 * list, and Listen the player beside the stations.
 */
@Composable
fun LobsterUi(vm: LobsterViewModel) {
    val saved by vm.saved.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val dataKeySaved by vm.dataKey.collectAsStateWithLifecycle()
    val paperKeySaved by vm.paperKey.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()
    val feedTest by vm.feedTest.collectAsStateWithLifecycle()
    val shared by vm.shared.collectAsStateWithLifecycle()
    val listenAsked by vm.listenAsked.collectAsStateWithLifecycle()
    val orderAsked by vm.orderAsked.collectAsStateWithLifecycle()
    val listen: ListenViewModel = viewModel()
    val radioNow by listen.now.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(Tab.DECK) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    /** (1.40) The Feed health page, opened from Settings. */
    var healthOpen by rememberSaveable { mutableStateOf(false) }
    var openJob by rememberSaveable { mutableStateOf<String?>(null) }
    var readerId by rememberSaveable { mutableStateOf<String?>(null) }
    var listOpen by rememberSaveable { mutableStateOf(false) }
    // (1.21) The player, open over the station list (upright).
    var nowOpen by rememberSaveable { mutableStateOf(false) }
    // (1.23) Search everything, as a sheet over the page.
    var searchOpen by rememberSaveable { mutableStateOf(false) }

    // (1.33) The screen check (debug builds only) opens one page by name.
    val screenAsked by vm.screenAsked.collectAsStateWithLifecycle()
    LaunchedEffect(screenAsked) {
        when (val name = screenAsked) {
            null -> Unit
            "SETTINGS" -> settingsOpen = true
            "FEED_HEALTH" -> healthOpen = true
            "SEARCH" -> searchOpen = true
            else -> Tab.entries.firstOrNull { it.name == name }?.let { tab = it }
        }
    }

    // The radio's notification (or its alarm) opens the player.
    LaunchedEffect(listenAsked) {
        if (listenAsked > 0) {
            tab = Tab.LISTEN
            nowOpen = true
            settingsOpen = false
            readerId = null
            listOpen = false
            vm.listenUsed()
        }
    }

    // Something shared from another app goes to the order box.
    LaunchedEffect(shared) {
        if (shared != null) {
            tab = Tab.ORDERS
            settingsOpen = false
            openJob = null
            readerId = null
            listOpen = false
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Sea.Canvas)
            // (1.23.2) The system bars and the keyboard, as SlothLlama: not the camera's cutout at the
            // side, which on a phone on its side pushed the rail and sheet in by its width.
            // The cutout's top stays, for full screen held upright.
            .windowInsetsPadding(
                WindowInsets.systemBars
                    .union(WindowInsets.ime)
                    .union(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
            )
    ) {
        val railed = maxWidth >= 600.dp
        val twoPane = maxWidth >= 840.dp

        BackHandler(enabled = healthOpen || settingsOpen || readerId != null || listOpen || (!twoPane && openJob != null) || tab != Tab.DECK) {
            when {
                healthOpen -> healthOpen = false
                settingsOpen -> settingsOpen = false
                readerId != null -> readerId = null
                listOpen -> listOpen = false
                tab == Tab.LISTEN && nowOpen && !twoPane -> nowOpen = false
                !twoPane && openJob != null -> openJob = null
                else -> tab = Tab.DECK
            }
        }

        val pickTab: (Tab) -> Unit = { t ->
            tab = t
            settingsOpen = false
            healthOpen = false
            readerId = null
            listOpen = false
            if (!twoPane) openJob = null
        }

        val content: @Composable (Modifier) -> Unit = { mod ->
            when {
                healthOpen -> FeedHealthScreen(
                    saved, now, feedTest,
                    onTest = vm::testFeed, onRelease = vm::releaseFeed,
                    onBack = { healthOpen = false },
                    modifier = mod
                )
                settingsOpen -> SettingsScreen(
                    saved = saved,
                    live = live,
                    onBack = { settingsOpen = false },
                    onPair = vm::pair,
                    onUnpair = vm::unpair,
                    onFolder = vm::setFolder,
                    onSettings = vm::settings,
                    onSetFeeds = vm::setFeeds,
                    onImportOpml = vm::importOpml,
                    onBriefNow = vm::briefNow,
                    dataKeySaved = dataKeySaved,
                    onDataKey = vm::setDataKey,
                    paperKeySaved = paperKeySaved,
                    onPaperKey = vm::setPaperKey,
                    onCountClicks = listen::setCountClicks,
                    onStopEverything = vm::stopEverything,
                    modifier = mod,
                    onFeedHealth = { healthOpen = true }
                )
                readerId != null -> {
                    val id = readerId.orEmpty()
                    ReaderScreen(
                        id = id,
                        now = now,
                        jobId = saved.delivered.find { it.id == id }?.jobId?.takeIf { j -> saved.jobs.any { it.id == j } },
                        load = vm::loadCatch,
                        onBack = { readerId = null },
                        onOpenJob = { j ->
                            readerId = null
                            listOpen = false
                            tab = Tab.ORDERS
                            openJob = j
                        },
                        modifier = mod
                    )
                }
                listOpen -> BroughtBackScreen(
                    saved, live, now,
                    onBack = { listOpen = false },
                    onOpen = { d -> readerId = d.id },
                    modifier = mod
                )
                tab == Tab.WATCH -> WatchScreen(
                    saved, now,
                    onAdd = vm::addWatch, onFilter = vm::setWatchFilter, onToggle = vm::setWatchOn, onEvery = vm::setWatchEvery,
                    onCheckNow = vm::checkWatchNow, onRemove = vm::removeWatch, modifier = mod
                )
                tab == Tab.LOG -> LogScreen(saved, now, mod)
                tab == Tab.LISTEN -> ListenScreen(
                    saved.radio, listen, twoPane, nowOpen,
                    onOpenNow = { nowOpen = true },
                    onCloseNow = { nowOpen = false },
                    modifier = mod
                )
                else -> {
                    val selected = selectedJob(saved, openJob, live.workingId, tab)
                    val detail: @Composable (Modifier, (() -> Unit)?) -> Unit = { m, back ->
                        JobDetail(
                            job = saved.jobs.find { it.id == selected },
                            now = now,
                            onBack = back,
                            onCancel = vm::cancel,
                            onSendNow = vm::sendNow,
                            onAgain = vm::again,
                            onRemove = { id -> vm.remove(id); openJob = null },
                            catchId = saved.delivered.firstOrNull { it.jobId == selected }?.id,
                            onRead = { c -> readerId = c },
                            modifier = m
                        )
                    }
                    val list: @Composable (Modifier) -> Unit = { m ->
                        if (tab == Tab.ORDERS) {
                            OrdersScreen(
                                saved, now, twoPane, selected, shared,
                                onSharedUsed = vm::sharedUsed,
                                onSend = vm::send,
                                paperKey = paperKeySaved,
                                onPaperKey = { settingsOpen = true },
                                onOpenJob = { openJob = it },
                                onRepeatOn = vm::setRepeatOn,
                                onRepeatRemove = vm::removeRepeat,
                                modifier = m
                            )
                        } else {
                            DeckScreen(
                                saved, live, now, railed, selected,
                                onSettings = { settingsOpen = true },
                                onOpenJob = { openJob = it },
                                onOpenCatch = { readerId = it },
                                onSeeAll = { listOpen = true },
                                onPause = vm::setPaused,
                                onPair = { settingsOpen = true },
                                onSend = { kind, text -> vm.send(kind, text, false, null) },
                                paperKey = paperKeySaved,
                                onSendNow = vm::sendNow,
                                onWatches = { pickTab(Tab.WATCH) },
                                onOrders = { pickTab(Tab.ORDERS) },
                                onSearch = if (railed) null else ({ searchOpen = true }),
                                orderAsked = orderAsked,
                                onOrderFocused = vm::orderUsed,
                                modifier = m
                            )
                        }
                    }
                    when {
                        // (1.22) Two sheets side by side, with a gap rather than a line between them.
                        twoPane -> Row(mod, horizontalArrangement = Arrangement.spacedBy(SharedLook.SheetGap)) {
                            Sheet(Modifier.width(500.dp).fillMaxHeight()) { list(Modifier.fillMaxSize()) }
                            Sheet(Modifier.weight(1f).fillMaxHeight()) { detail(Modifier.fillMaxSize(), null) }
                        }
                        openJob != null && saved.jobs.any { it.id == openJob } -> detail(mod, { openJob = null })
                        else -> list(mod)
                    }
                }
            }
        }

        // (1.21) While the radio plays, a strip at the bottom of every other screen.
        val playerShown = tab == Tab.LISTEN && !settingsOpen && readerId == null && !listOpen && (nowOpen || twoPane)
        val mini: @Composable () -> Unit = {
            if (!playerShown && radioNow.shown) {
                MiniPlayer(
                    radioNow,
                    onOpen = {
                        tab = Tab.LISTEN
                        nowOpen = true
                        settingsOpen = false
                        readerId = null
                        listOpen = false
                    },
                    onToggle = listen::toggle
                )
            }
        }

        // (1.22) Beside the rail, the page sits in a rounded sheet; the screens that already split
        // into two (list and detail, stations and player) make their own two sheets instead.
        val paired = twoPane && !settingsOpen && readerId == null && !listOpen && tab != Tab.WATCH && tab != Tab.LOG
        if (railed) {
            Row(Modifier.fillMaxSize()) {
                Rail(
                    tab, settingsOpen, compact = saved.settings.compactRail,
                    onTab = pickTab, onSettings = { settingsOpen = true },
                    onNewOrder = {
                        pickTab(Tab.DECK)
                        vm.askOrder()
                    },
                    searchOpen = searchOpen,
                    onSearch = { searchOpen = true },
                    gear = GearChoices(
                        theme = ThemeChoice.of(saved.settings.theme),
                        onTheme = { choice -> vm.settings { it.copy(theme = choice.id) } },
                        compact = saved.settings.compactRail,
                        onCompact = { on -> vm.settings { it.copy(compactRail = on) } },
                        paused = live.paused,
                        onPause = vm::setPaused
                    )
                )
                Column(Modifier.weight(1f).fillMaxHeight().padding(top = 4.dp, end = SharedLook.SheetGap, bottom = SharedLook.SheetGap)) {
                    if (paired) {
                        content(Modifier.weight(1f).fillMaxWidth())
                    } else {
                        Sheet(Modifier.weight(1f).fillMaxWidth()) { content(Modifier.fillMaxSize()) }
                    }
                    mini()
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                content(Modifier.weight(1f).fillMaxWidth())
                mini()
                BottomBar(if (settingsOpen) null else tab, onTab = pickTab)
            }
        }

        // (1.23) Over everything, rail included: a hit opens where it lives.
        if (searchOpen) {
            SearchSheet(
                saved,
                onClose = { searchOpen = false },
                onOpen = { hit ->
                    searchOpen = false
                    settingsOpen = false
                    listOpen = false
                    when (hit.kind) {
                        Find.Kind.CATCH -> readerId = hit.id
                        Find.Kind.ORDER -> {
                            readerId = null
                            tab = Tab.ORDERS
                            openJob = hit.id
                        }
                        Find.Kind.WATCH -> {
                            readerId = null
                            tab = Tab.WATCH
                        }
                        Find.Kind.STATION -> {
                            readerId = null
                            (saved.radio.favourites + saved.radio.recent).firstOrNull { it.id == hit.id }?.let(listen::play)
                            tab = Tab.LISTEN
                            nowOpen = true
                        }
                    }
                }
            )
        }
    }
}

/** The job shown beside the list on wide screens: the one picked, else the one in hand, else the latest. */
private fun selectedJob(saved: Saved, picked: String?, working: String?, tab: Tab): String? {
    if (picked != null && saved.jobs.any { it.id == picked }) return picked
    if (working != null) return working
    val candidates: List<Job> = if (tab == Tab.DECK) saved.jobs.filter { it.state == JobState.WORKING || it.state == JobState.QUEUED } else saved.jobs
    return (candidates.firstOrNull() ?: saved.jobs.firstOrNull())?.id
}

/**
 * The tabs along the bottom of a phone held upright: an icon in a pill over its name; the tab
 * you're on has the coral pill (1.22, as SlothLlama's bar). No line above it.
 */
@Composable
private fun BottomBar(tab: Tab?, onTab: (Tab) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp)) {
        Tab.entries.forEach { t ->
            val on = t == tab
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 60.dp)
                    .clip(SharedLook.CornerField)
                    .clickable(role = Role.Tab) { onTab(t) }
                    .semantics { selected = on },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
            ) {
                PlacePill(t.icon, on)
                Text(t.label, color = if (on) Sea.Text else Sea.Muted, fontSize = 12.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

/** (1.22) A place's icon in its pill: coral on the place you're on, bare otherwise. */
@Composable
private fun PlacePill(icon: ImageVector, on: Boolean) {
    Box(
        Modifier
            .size(width = SharedLook.PillWidth, height = SharedLook.PillHeight)
            // (1.23.1) Drawn behind, not clipped, as SlothLlama's (where a count's badge reaches past the corner).
            .background(if (on) Sea.CoralSoft else Color.Transparent, RoundedCornerShape(SharedLook.PillHeight / 2)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = if (on) Sea.Coral else Sea.Muted, modifier = Modifier.size(22.dp))
    }
}

/**
 * The rail, as SlothLlama's (1.22): the SlothLobster mark, a white + for a new order, the five
 * tabs and Settings at the foot. The tab you're on has a coral pill; nothing marks the rail's edge
 * and no line divides it from the page. [compact] (Settings → Look) shows the icons without their
 * names. A screen too short for it all (a phone on its side) scrolls the rail rather than lose
 * Settings.
 */
@Composable
private fun Rail(
    tab: Tab,
    settingsOpen: Boolean,
    compact: Boolean,
    onTab: (Tab) -> Unit,
    onSettings: () -> Unit,
    onNewOrder: () -> Unit,
    searchOpen: Boolean,
    onSearch: () -> Unit,
    gear: GearChoices
) {
    val item = if (compact) 48.dp else 60.dp
    val needs = 52.dp + 12.dp + SharedLook.CircleButton * 2 + 18.dp + item * Tab.entries.size + 6.dp * Tab.entries.size + SharedLook.CircleButton + 32.dp
    BoxWithConstraints(Modifier.width(if (compact) SharedLook.RailCompactWidth else SharedLook.RailWidth).fillMaxHeight()) {
        val fits = maxHeight >= needs
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (fits) Modifier.fillMaxHeight() else Modifier.verticalScroll(rememberScrollState()))
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Image(
                painterResource(R.drawable.sloth_lobster),
                contentDescription = "SlothLobster: a sloth riding a lobster",
                modifier = Modifier.size(width = 60.dp, height = 52.dp)
            )
            Spacer(Modifier.height(6.dp))
            CircleButton(LobsterIcons.Plus, "New order", onClick = onNewOrder, main = true)
            CircleButton(LobsterIcons.Search, "Search", onClick = onSearch, selected = searchOpen)
            Spacer(Modifier.height(6.dp))
            Tab.entries.forEach { t ->
                RailItem(t.icon, t.label, selected = t == tab && !settingsOpen, compact = compact, height = item) { onTab(t) }
            }
            if (fits) Spacer(Modifier.weight(1f)) else Spacer(Modifier.height(12.dp))
            GearMenu(settingsOpen, onSettings, gear)
        }
    }
}

/** (1.23) What the gear's menu changes in place, without opening Settings. */
class GearChoices(
    val theme: ThemeChoice,
    val onTheme: (ThemeChoice) -> Unit,
    val compact: Boolean,
    val onCompact: (Boolean) -> Unit,
    val paused: Boolean,
    val onPause: (Boolean) -> Unit
)

/**
 * (1.23) The gear at the rail's foot opens a small menu, as Claude's does: Settings, the look,
 * the compact rail, and pausing the Lobster, each a tap away.
 */
@Composable
private fun GearMenu(settingsOpen: Boolean, onSettings: () -> Unit, gear: GearChoices) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        CircleButton(LobsterIcons.Settings, "Settings and look", onClick = { menuOpen = true }, selected = settingsOpen || menuOpen)
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Settings") },
                leadingIcon = { Icon(LobsterIcons.Settings, contentDescription = null, tint = Sea.Muted, modifier = Modifier.size(20.dp)) },
                onClick = { menuOpen = false; onSettings() }
            )
            Divider()
            Text("Look", color = Sea.Faint, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp))
            ThemeChoice.entries.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.label) },
                    trailingIcon = if (gear.theme == choice) ({ Icon(LobsterIcons.Check, contentDescription = "Chosen", tint = Sea.Coral, modifier = Modifier.size(18.dp)) }) else null,
                    onClick = { menuOpen = false; gear.onTheme(choice) }
                )
            }
            DropdownMenuItem(
                text = { Text("Compact rail") },
                trailingIcon = if (gear.compact) ({ Icon(LobsterIcons.Check, contentDescription = "On", tint = Sea.Coral, modifier = Modifier.size(18.dp)) }) else null,
                onClick = { menuOpen = false; gear.onCompact(!gear.compact) }
            )
            Divider()
            DropdownMenuItem(
                text = { Text(if (gear.paused) "Resume the Lobster" else "Pause the Lobster") },
                leadingIcon = { Icon(if (gear.paused) LobsterIcons.Play else LobsterIcons.Pause, contentDescription = null, tint = Sea.Muted, modifier = Modifier.size(20.dp)) },
                onClick = { menuOpen = false; gear.onPause(!gear.paused) }
            )
        }
    }
}

/** A rail entry: the icon in its pill, its name under it unless the rail is compact. */
@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, compact: Boolean, height: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                if (compact) contentDescription = label
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        PlacePill(icon, selected)
        if (!compact) {
            Text(label, color = if (selected) Sea.Text else Sea.Muted, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal, maxLines = 1)
        }
    }
}
