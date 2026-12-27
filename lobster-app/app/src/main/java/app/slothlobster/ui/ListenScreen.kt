package app.slothlobster.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.slothlobster.core.Radio
import app.slothlobster.core.RadioWake
import app.slothlobster.core.Station
import app.slothlobster.radio.RadioBook
import app.slothlobster.radio.RadioBrowser
import app.slothlobster.radio.RadioLive
import app.slothlobster.run.EditionAlarm
import kotlinx.coroutines.delay

/**
 * (1.21) Listen: radio stations from Radio Browser (HTTPS only), your favourites, and what's
 * playing. Upright, the player opens over the list; on a wide screen it sits beside it.
 */
@Composable
fun ListenScreen(
    radio: Radio,
    vm: ListenViewModel,
    twoPane: Boolean,
    nowOpen: Boolean,
    onOpenNow: () -> Unit,
    onCloseNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val now by vm.now.collectAsStateWithLifecycle()
    val note by vm.note.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    when {
        // (1.22) Two sheets side by side, with a gap rather than a line between them.
        twoPane -> Row(modifier, horizontalArrangement = Arrangement.spacedBy(SharedLook.SheetGap)) {
            Sheet(Modifier.width(460.dp).fillMaxHeight()) {
                StationList(radio, vm, now, onPlayed = {}, onAdd = { adding = true }, modifier = Modifier.fillMaxSize())
            }
            Sheet(Modifier.weight(1f).fillMaxHeight()) {
                NowPlaying(radio, now, vm, onBack = null, modifier = Modifier.fillMaxSize())
            }
        }
        nowOpen -> NowPlaying(radio, now, vm, onBack = onCloseNow, modifier = modifier)
        else -> StationList(radio, vm, now, onPlayed = onOpenNow, onAdd = { adding = true }, modifier = modifier)
    }
    if (adding) AddLinkDialog(onDismiss = { adding = false }, onAdd = { name, link -> vm.addByLink(name, link); adding = false })
    note?.let { text ->
        AlertDialog(
            onDismissRequest = vm::noteShown,
            confirmButton = { TextButton(onClick = vm::noteShown) { Text("OK", color = Sea.Coral) } },
            text = { Text(text, color = Sea.Text, fontSize = 15.sp) },
            containerColor = Sea.Raised
        )
    }
}

// --- the list ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StationList(
    radio: Radio,
    vm: ListenViewModel,
    now: RadioLive.Now,
    onPlayed: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val results by vm.results.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf<String?>(null) }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    // Typing searches after a pause; a chip searches at once.
    LaunchedEffect(query, language, tag) {
        if (query.isNotBlank() && language == null && tag == null) delay(500)
        if (query.isBlank() || query.trim().length >= 2 || language != null || tag != null) vm.search(query, language, tag)
    }
    val play: (Station) -> Unit = { s ->
        vm.play(s)
        onPlayed()
    }
    val side = Modifier.padding(horizontal = 20.dp)
    LazyColumn(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item {
            ScreenHeader("Listen", "Radio from Radio Browser · HTTPS only") {
                IconButton(onClick = onAdd) { Icon(LobsterIcons.Plus, contentDescription = "Add a station by its link", tint = Sea.Soft) }
            }
        }
        item(key = "search") {
          Column(side) {
            SearchBox(query, onChange = { query = it }, onSearch = { vm.search(query, language, tag) })
            // (1.46.5) Languages and styles were one block of twelve chips, three or four lines of
            // it on a phone: now a line each, that slides.
            ChipLine("Language", RadioBrowser.LANGUAGES.map { it.first }, language) { label -> language = if (language == label) null else label; tag = null }
            ChipLine("Style", RadioBrowser.TAGS.map { it.first }, tag) { label -> tag = if (tag == label) null else label; language = null }
          }
        }
        if (radio.favourites.isNotEmpty()) {
            item(key = "favourites") {
              Column(side) {
                SectionLabel("Favourites", Modifier.padding(top = 20.dp, bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    radio.favourites.forEach { s ->
                        FavouriteChip(
                            s, playing = now.station?.id == s.id,
                            first = s == radio.favourites.first(), last = s == radio.favourites.last(),
                            onPlay = { play(s) },
                            onMove = { by -> vm.moveFavourite(s.id, by) },
                            onRemove = { vm.favourite(s, false) }
                        )
                    }
                }
              }
            }
        }
        val searched = results.title.isNotEmpty()
        val shown = if (searched) results.stations else radio.recent.filterNot { r -> radio.favourites.any { it.id == r.id } }
        item(key = "label") {
          Column(side) {
            val label = when {
                !searched -> if (shown.isEmpty()) "" else "Played lately"
                results.loading -> "${results.title} · searching…"
                results.problem.isNotEmpty() -> results.title
                else -> buildString {
                    append(results.title).append(" · ")
                    append(if (results.stations.size == 1) "1 station" else "${results.stations.size} stations")
                    if (results.leftOut > 0) append(" · ${results.leftOut} without HTTPS left out")
                }
            }
            if (label.isNotEmpty()) SectionLabel(label, Modifier.padding(top = 20.dp, bottom = 8.dp))
            if (searched && results.problem.isNotEmpty()) {
                Text(results.problem, color = Sea.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
                GhostButton("Try again", onClick = { vm.search(query, language, tag) }, icon = LobsterIcons.Refresh)
            }
            if (searched && !results.loading && results.problem.isEmpty() && results.stations.isEmpty()) {
                Text("No HTTPS stations found. Fewer words, or a language chip, may find more.", color = Sea.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
            }
            if (!searched && radio.favourites.isEmpty() && radio.recent.isEmpty()) {
                Text(
                    "Search for a station by name, or pick a language. Stations that only stream unencrypted are left out: " +
                        "the Lobster never goes online without HTTPS.",
                    color = Sea.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 20.dp)
                )
            }
          }
        }
        items(shown, key = { it.id }) { s ->
            StationRow(
                side,
                s,
                favourite = radio.favourites.any { it.id == s.id },
                playing = now.station?.id == s.id,
                onPlay = { play(s) },
                onFavourite = { on -> vm.favourite(s, on) }
            )
        }
    }
}

/** One line of choices with its name in front. */
@Composable
private fun ChipLine(name: String, labels: List<String>, chosen: String?, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = Sea.Muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.widthIn(min = 72.dp).padding(end = 8.dp))
        Row(Modifier.weight(1f).slidingRow(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.forEach { label -> Chip(label, selected = label == chosen, onClick = { onPick(label) }) }
        }
    }
}

@Composable
private fun SearchBox(text: String, onChange: (String) -> Unit, onSearch: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(PanelShape)
            .background(Sea.Raised)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(LobsterIcons.Search, null, tint = Sea.Faint, modifier = Modifier.size(20.dp))
        BasicTextField(
            value = text,
            onValueChange = { onChange(it.take(80)) },
            modifier = Modifier.weight(1f).semantics { contentDescription = "Search stations" },
            textStyle = TextStyle(color = Sea.Text, fontSize = 16.sp),
            cursorBrush = SolidColor(Sea.Coral),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { field ->
                Box {
                    if (text.isEmpty()) Text("Station name, city or style…", color = Sea.Faint, fontSize = 16.sp)
                    field()
                }
            }
        )
        if (text.isNotEmpty()) {
            Icon(
                LobsterIcons.Close, contentDescription = "Clear",
                tint = Sea.Muted,
                modifier = Modifier.size(20.dp).clickable(role = Role.Button) { onChange("") }
            )
        }
    }
}

/** A favourite: tap plays it; a long press moves it along or takes it out. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavouriteChip(s: Station, playing: Boolean, first: Boolean, last: Boolean, onPlay: () -> Unit, onMove: (Int) -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val shape = SharedLook.CornerRound
    Box {
        Row(
            Modifier
                .defaultMinSize(minHeight = 40.dp)
                .clip(shape)
                .background(if (playing) Sea.CoralSoft else Sea.Raised)
                .border(1.dp, if (playing) Sea.CoralSoft else Sea.BorderStrong, shape)
                .combinedClickable(onClickLabel = "Play", onLongClickLabel = "Move or remove", onLongClick = { menu = true }, onClick = onPlay)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(s.name, color = if (playing) Sea.Coral else Sea.Soft, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (!first) DropdownMenuItem(text = { Text("Move earlier") }, onClick = { menu = false; onMove(-1) })
            if (!last) DropdownMenuItem(text = { Text("Move later") }, onClick = { menu = false; onMove(1) })
            DropdownMenuItem(text = { Text("Remove from favourites") }, onClick = { menu = false; onRemove() })
        }
    }
}

@Composable
private fun StationRow(modifier: Modifier, s: Station, favourite: Boolean, playing: Boolean, onPlay: () -> Unit, onFavourite: (Boolean) -> Unit) {
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "Play", onClick = onPlay)
                .heightIn(min = 64.dp)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Badge(s.name, 40, playing)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // (1.46.5) No padlock or ▶ on every row: they're all HTTPS (the page says so once), and
                // a tap anywhere plays. The one playing says so in coral.
                Text(s.name, color = if (playing) Sea.Coral else Sea.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val line = RadioBook.line(s)
                if (line.isNotEmpty()) Text(line, color = Sea.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { onFavourite(!favourite) }) {
                Icon(
                    if (favourite) LobsterIcons.StarFilled else LobsterIcons.Star,
                    contentDescription = if (favourite) "Remove from favourites" else "Add to favourites",
                    tint = if (favourite) Sea.Coral else Sea.Muted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Divider()
    }
}

/** A station's initials on a small tile (logos aren't fetched: fewer sites asked, nothing to decode). */
@Composable
private fun Badge(name: String, size: Int, on: Boolean) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size / 4).dp))
            .background(if (on) Sea.CoralSoft else Sea.Raised),
        contentAlignment = Alignment.Center
    ) {
        Text(
            RadioBook.initials(name).take(4),
            color = if (on) Sea.Coral else Sea.Soft,
            lineHeight = 24.sp, fontSize = (size / 4).coerceIn(10, 40).sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

// --- now playing ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NowPlaying(radio: Radio, now: RadioLive.Now, vm: ListenViewModel, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    val station = now.station
    var waking by rememberSaveable { mutableStateOf(false) }
    Column(modifier.verticalScroll(rememberScrollState())) {
        ScreenHeader(if (station == null) "Nothing playing" else "Playing", onBack = onBack) {
            if (station != null) {
                val fav = RadioBook.isFavourite(radio, station.id)
                IconButton(onClick = { vm.favourite(station, !fav) }) {
                    Icon(
                        if (fav) LobsterIcons.StarFilled else LobsterIcons.Star,
                        contentDescription = if (fav) "Remove from favourites" else "Add to favourites",
                        tint = if (fav) Sea.Coral else Sea.Soft
                    )
                }
            }
        }
        if (station == null) {
            Text(
                "Pick a station from the list${if (radio.favourites.isNotEmpty()) " or your favourites" else ""}. It plays on with the screen off, " +
                    "and the notification, lock screen and headphones can pause it and move through your favourites.",
                color = Sea.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            WakeRow(radio, null, onOpen = { waking = true })
            if (waking) WakeDialog(radio.wake, radio, null, onDismiss = { waking = false }, onSave = { w, s -> vm.setWake(w, s); waking = false })
            return@Column
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Badge(station.name, 150, true)
            Spacer(Modifier.height(16.dp))
            Text(station.name, color = Sea.Text, lineHeight = 24.sp, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(status(now), color = if (now.problem.isNotEmpty() && now.retryIn == 0 && !now.playing) Sea.Danger else Sea.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            val details = listOfNotNull(
                RadioBook.line(station).ifBlank { null },
                RadioBook.megabytesPerHour(station.bitrate)?.let { "about $it MB an hour" }
            ).joinToString(" · ")
            if (details.isNotEmpty()) Text("$details · HTTPS", color = Sea.Faint, fontSize = 13.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                IconButton(onClick = vm::previous) { Icon(LobsterIcons.Previous, contentDescription = "Previous favourite", tint = Sea.Soft, modifier = Modifier.size(26.dp)) }
                val on = now.playing || now.buffering || now.retryIn > 0
                Box(
                    Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Sea.Inverse)
                        .clickable(role = Role.Button, onClickLabel = if (on) "Pause" else "Play", onClick = vm::toggle),
                    contentAlignment = Alignment.Center
                ) {
                    // (1.22) The main action in white (black on White), as Send is.
                    Icon(if (on) LobsterIcons.Pause else LobsterIcons.Play, contentDescription = if (on) "Pause" else "Play", tint = Sea.OnInverse, modifier = Modifier.size(28.dp))
                }
                IconButton(onClick = vm::next) { Icon(LobsterIcons.Next, contentDescription = "Next favourite", tint = Sea.Soft, modifier = Modifier.size(26.dp)) }
            }
            Spacer(Modifier.height(8.dp))
            GhostButton("Stop", onClick = vm::stop, icon = LobsterIcons.Stop)
        }
        Spacer(Modifier.height(12.dp))
        // (1.24) Sleep as one quiet card with a segmented choice, as the alarm under it. The choice
        // stays lit while it runs; it goes back to Off when the radio has faded out.
        var sleepPick by rememberSaveable { mutableStateOf(0) }
        Panel(Modifier.padding(horizontal = 20.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(LobsterIcons.Moon, null, tint = Sea.Muted, modifier = Modifier.size(20.dp))
                    Text(
                        if (now.sleepAt > 0) "Sleep · stops at ${clockTime(now.sleepAt)}" else "Sleep",
                        color = Sea.Text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium
                    )
                }
                val minutes = listOf(0, 15, 30, 60, 90)
                Segmented(
                    options = minutes.map { if (it == 0) "Off" else "$it" },
                    selected = minutes.indexOf(if (now.sleepAt == 0L) 0 else sleepPick).coerceAtLeast(0),
                    label = { i -> if (minutes[i] == 0) "Sleep off" else "Sleep in ${minutes[i]} minutes" }
                ) { i ->
                    sleepPick = minutes[i]
                    vm.sleep(minutes[i])
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        WakeRow(radio, station, onOpen = { waking = true })
        if (waking) WakeDialog(radio.wake, radio, station, onDismiss = { waking = false }, onSave = { w, s -> vm.setWake(w, s); waking = false })
        Spacer(Modifier.height(24.dp))
    }
}

/** What the player is doing, in words. */
private fun status(now: RadioLive.Now): String = when {
    now.retryIn > 0 -> "${now.problem.ifBlank { "The stream dropped" }}: trying again in ${now.retryIn} s"
    now.problem.isNotEmpty() && !now.playing -> now.problem
    now.buffering -> "Connecting…"
    now.playing && now.onAir.isNotEmpty() -> "On air: ${now.onAir}"
    now.playing -> if (now.waking) "Live · your radio alarm" else "Live"
    else -> "Paused"
}

@Composable
private fun WakeRow(radio: Radio, station: Station?, onOpen: () -> Unit) {
    val context = LocalContext.current
    val wake = radio.wake
    val wakeStation = RadioBook.find(radio, wake.stationId)
    Panel(Modifier.padding(horizontal = 20.dp)) {
        ListRow(
            "Wake me with the radio",
            when {
                wake.on && wakeStation != null -> "${RadioBook.wakeLabel(wake)} · ${wakeStation.name}"
                station != null -> "Off. Set a time to wake up to ${station.name}"
                else -> "Off"
            },
            onClick = onOpen,
            divider = false
        ) { Icon(LobsterIcons.Alarm, null, tint = if (wake.on) Sea.Coral else Sea.Muted, modifier = Modifier.size(22.dp)) }
    }
    if (wake.on && !EditionAlarm.exact(context)) {
        Text(
            "Alarms & reminders isn't allowed for the Lobster, so the radio alarm may ring a few minutes late. Allow it in Settings → Diagnostics.",
            color = Sea.Danger, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WakeDialog(wake: RadioWake, radio: Radio, playing: Station?, onDismiss: () -> Unit, onSave: (RadioWake, Station?) -> Unit) {
    var hour by rememberSaveable { mutableStateOf(wake.hour) }
    var minute by rememberSaveable { mutableStateOf(wake.minute) }
    var days by rememberSaveable { mutableStateOf(wake.days.toList()) }
    val station = playing ?: RadioBook.find(radio, wake.stationId) ?: radio.favourites.firstOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sea.Raised,
        title = { Text("Wake me with the radio", color = Sea.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    if (station != null) "${station.name} plays on the alarm volume, rising over a minute. If it can't play, a notification rings instead."
                    else "Play a station first: the alarm wakes you with the station you choose.",
                    color = Sea.Muted, fontSize = 13.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stepper(String.format(java.util.Locale.ENGLISH, "%02d", hour), "hour", onDown = { hour = (hour + 23) % 24 }, onUp = { hour = (hour + 1) % 24 })
                    Text(":", color = Sea.Text, lineHeight = 24.sp, fontSize = 22.sp)
                    Stepper(String.format(java.util.Locale.ENGLISH, "%02d", minute), "minutes", onDown = { minute = (minute + 55) % 60 }, onUp = { minute = (minute + 5) % 60 })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RadioBook.DAY_ORDER.forEach { d ->
                        Chip(RadioBook.DAY_NAMES.getValue(d), selected = d in days, onClick = { days = if (d in days) days - d else days + d })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = station != null && days.isNotEmpty(),
                onClick = { onSave(wake.copy(on = true, hour = hour, minute = minute, days = days.toSet()), station) }
            ) { Text("Set alarm", color = Sea.Coral) }
        },
        dismissButton = {
            Row {
                if (wake.on) TextButton(onClick = { onSave(wake.copy(on = false), null) }) { Text("Turn off", color = Sea.Muted) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = Sea.Muted) }
            }
        }
    )
}

@Composable
private fun Stepper(value: String, what: String, onDown: () -> Unit, onUp: () -> Unit) {
    Row(
        Modifier.clip(SharedLook.CornerField).background(Sea.Card),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onDown) { Text("−", color = Sea.Soft, lineHeight = 24.sp, fontSize = 20.sp, modifier = Modifier.semantics { contentDescription = "Earlier $what" }) }
        Text(value, color = Sea.Text, lineHeight = 24.sp, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        IconButton(onClick = onUp) { Text("+", color = Sea.Soft, lineHeight = 24.sp, fontSize = 20.sp, modifier = Modifier.semantics { contentDescription = "Later $what" }) }
    }
}

@Composable
private fun AddLinkDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sea.Raised,
        title = { Text("Add a station by its link", color = Sea.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("The stream's https:// link, or a .pls or .m3u playlist that names one. It goes into your favourites.", color = Sea.Muted, fontSize = 13.sp)
                OutlinedTextField(value = name, onValueChange = { name = it.take(120) }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(
                    value = link, onValueChange = { link = it.trim().take(500) }, label = { Text("https://…") }, singleLine = true,
                    isError = link.isNotEmpty() && !link.startsWith("https://", ignoreCase = true)
                )
            }
        },
        confirmButton = {
            TextButton(enabled = link.startsWith("https://", ignoreCase = true), onClick = { onAdd(name, link) }) { Text("Add", color = Sea.Coral) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Sea.Muted) } }
    )
}

// --- the mini player, on every tab ---

/** A strip at the bottom while the radio plays: tap for the player, or pause it from here. */
@Composable
fun MiniPlayer(now: RadioLive.Now, onOpen: () -> Unit, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val station = now.station ?: return
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Sea.Raised)
            .border(1.dp, Sea.BorderStrong, RoundedCornerShape(28.dp))
            .clickable(onClickLabel = "Open the player", onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Badge(station.name, 34, now.playing)
        Column(Modifier.weight(1f)) {
            Text(station.name, color = Sea.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status(now), color = Sea.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val on = now.playing || now.buffering || now.retryIn > 0
        // (1.22) A white circle, as the player's own button is.
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Sea.Inverse)
                .clickable(role = Role.Button, onClickLabel = if (on) "Pause" else "Play", onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (on) LobsterIcons.Pause else LobsterIcons.Play, contentDescription = if (on) "Pause" else "Play", tint = Sea.OnInverse, modifier = Modifier.size(20.dp))
        }
    }
}
