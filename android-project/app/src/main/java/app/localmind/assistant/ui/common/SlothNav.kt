package app.localmind.assistant.ui.common

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import app.localmind.assistant.ui.theme.SharedLook
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.Add
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Sailing
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.localmind.assistant.R
import app.localmind.assistant.data.home.BarSlot
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType

/**
 * (1.73) The app's places, the same on every screen: Home, your chats, Learn and Know. (1.74) Four,
 * as SlothLobster has: Weigh's Markets, Sports and World are Know's "The world". (3.0.4) Today sits beside Home. Everything else
 * lives inside one of them (Flashcards in Learn, the Atlas in Know), on Home (pinned) or behind
 * Settings (Models, Personas).
 */
enum class Place(
    val label: String,
    val icon: ImageVector,
    /** (3.0.4) On a phone's bar, which has room for four and your fifth. Today can be that fifth. */
    val onBar: Boolean = true
) {
    HOME("Home", Icons.Outlined.Home),
    /** (3.0.4) What's waiting today, beside Home. */
    TODAY("Today", Icons.Outlined.Today, onBar = false),
    CHATS("Chats", Icons.Outlined.ChatBubbleOutline),
    LEARN("Learn", Icons.Outlined.School),
    KNOW("Know", Icons.Outlined.AutoStories)
}

/** (1.74) The place you chose for the bar's fifth slot (Settings to start), ready to draw. */
data class NavSlot(val label: String, val icon: ImageVector, val selected: Boolean, val onClick: () -> Unit)

/** The icon for each choice of fifth place. */
fun slotIcon(slot: BarSlot): ImageVector = when (slot) {
    BarSlot.SETTINGS -> Icons.Outlined.Settings
    BarSlot.SEARCH -> Icons.Outlined.Search
    BarSlot.CALCULATOR -> Icons.Outlined.Calculate
    BarSlot.NOTES -> Icons.Outlined.StickyNote2
    BarSlot.MARKETS -> Icons.Outlined.ShowChart
    BarSlot.LOBSTER -> Icons.Outlined.Sailing
    BarSlot.TODAY -> Icons.Outlined.Today
}

/**
 * (1.73.1) True while the app's rail is showing. The rail carries the SlothLlama mark, so a page
 * beside it leaves its own mark out (Home's hello, the chat's start page), as SlothLobster's Deck
 * does.
 */
val LocalRailShown = staticCompositionLocalOf { false }

/**
 * The rail, the same as SlothLobster's (2.3): the SlothLlama mark, a white + for a new chat and
 * Search under it, the places, your fifth, and Settings at the foot. The place you're on has a
 * soft moss pill behind its icon; nothing marks the rail's edge and no line divides it from the
 * page (the page sits in its own rounded sheet). Used on every screen but a phone held upright
 * (the Y700 either way, the Ultra, a phone on its side). A count rides on its place ("9" on Learn
 * for cards due). [labels] off (Settings → Look → Compact rail) shows the icons alone. [compact]
 * (a phone on its side) packs it into shorter rows; a screen too short even for that scrolls the
 * rail rather than lose Settings.
 */
@Composable
fun SlothRail(
    current: Place?,
    settingsOpen: Boolean,
    counts: Map<Place, Int>,
    compact: Boolean,
    /** Your fifth place, when it isn't already on the rail (Search, Settings). */
    slot: NavSlot?,
    onPlace: (Place) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** (1.86) Search everything is open. */
    searchOpen: Boolean = false,
    /** (2.3) The places' names under their icons; off, the rail is narrower. */
    labels: Boolean = true,
    /** (2.3) The rail's white +. */
    onNewChat: () -> Unit = {},
    /** (2.4) The gear's menu; empty, the gear opens Settings. */
    settingsMenu: List<RailMenuItem> = emptyList()
) {
    val item = when {
        !labels -> 48.dp
        compact -> 52.dp
        else -> 60.dp
    }
    val mark = if (compact) 36.dp else 52.dp
    val gap = if (compact) 4.dp else 6.dp
    val places = Place.entries.size + (if (slot != null) 1 else 0)
    // Everything stacked, gaps included; a shorter screen scrolls the rail rather than lose Settings.
    val needs = mark + 12.dp + SharedLook.CircleButton * 3 + item * places + gap * (places + 6) + 32.dp
    BoxWithConstraints(modifier.width(if (labels) SharedLook.RailWidth else SharedLook.RailCompactWidth).fillMaxHeight()) {
        val fits = maxHeight >= needs
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (fits) Modifier.fillMaxHeight() else Modifier.verticalScroll(rememberScrollState()))
                .padding(vertical = if (compact) 8.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(gap)
        ) {
            Image(
                painterResource(R.drawable.sloth_llama),
                contentDescription = "SlothLlama: a sloth riding a llama",
                modifier = Modifier.size(width = mark * 8 / 7, height = mark)
            )
            Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
            RailCircle(Icons.Outlined.Add, "New chat", onClick = onNewChat, main = true)
            RailCircle(Icons.Outlined.Search, "Search", onClick = onSearch, selected = searchOpen)
            Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
            Place.entries.forEach { p ->
                RailItem(p.icon, p.label, selected = p == current && !settingsOpen, count = counts[p], height = item, labels = labels) { onPlace(p) }
            }
            slot?.let { RailItem(it.icon, it.label, selected = it.selected, count = null, height = item, labels = labels, onClick = it.onClick) }
            if (fits) Spacer(Modifier.weight(1f)) else Spacer(Modifier.height(12.dp))
            if (settingsMenu.isEmpty()) {
                RailCircle(Icons.Outlined.Settings, "Settings", onClick = onSettings, selected = settingsOpen)
            } else {
                GearMenu(settingsOpen, settingsMenu)
            }
        }
    }
}

/**
 * (2.4) A line in the gear's menu. [checked] shows a tick when true (a choice that's on), nothing
 * when false, and leaves room for none when null; [section] starts a new group under that name.
 */
class RailMenuItem(val label: String, val onClick: () -> Unit, val checked: Boolean? = null, val section: String? = null)

/**
 * (2.4) The gear at the rail's foot opens a small menu, as Claude's and SlothLobster's do:
 * Settings, the look, the compact rail, and the pages that live behind Settings.
 */
@Composable
private fun GearMenu(settingsOpen: Boolean, items: List<RailMenuItem>) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        RailCircle(Icons.Outlined.Settings, "Settings and look", onClick = { menuOpen = true }, selected = settingsOpen || menuOpen)
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            items.forEach { item ->
                if (item.section != null) {
                    HorizontalDivider(color = P.Border)
                    Text(item.section, color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp))
                }
                DropdownMenuItem(
                    text = { Text(item.label, color = P.Text, style = SlothType.Body) },
                    trailingIcon = if (item.checked == true) ({ Icon(Icons.Outlined.Check, contentDescription = "On", tint = P.Accent, modifier = Modifier.size(18.dp)) }) else null,
                    onClick = {
                        menuOpen = false
                        item.onClick()
                    }
                )
            }
        }
    }
}

/**
 * (2.3) A round button on the rail: [main] is the one main action, white on OLED black (New
 * chat); [selected] wears the moss pill's colours (Search or Settings while open).
 */
@Composable
private fun RailCircle(icon: ImageVector, label: String, onClick: () -> Unit, main: Boolean = false, selected: Boolean = false) {
    Box(
        Modifier
            .size(SharedLook.CircleButton)
            .clip(CircleShape)
            .background(
                when {
                    main -> P.Inverse
                    selected -> P.AccentSoft
                    else -> P.Elevated
                }
            )
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, contentDescription = null, modifier = Modifier.size(22.dp),
            tint = when {
                main -> P.OnInverse
                selected -> P.Accent
                else -> P.Text
            }
        )
    }
}

/** A rail entry: the icon in its pill (moss on the place you're on), its name under it unless the rail is compact. */
@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, count: Int?, height: Dp, labels: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                when {
                    count != null && count > 0 -> contentDescription = "$label, $count"
                    !labels -> contentDescription = label
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        PlacePill(icon, selected, count)
        if (labels) {
            Text(
                label, color = if (selected) P.Text else P.Muted, maxLines = 1, softWrap = false,
                style = SlothType.Small.copy(fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal)
            )
        }
    }
}

/** (2.3) A place's icon in its pill, as SlothLobster's: moss on the place you're on, bare otherwise. */
@Composable
private fun PlacePill(icon: ImageVector, on: Boolean, count: Int?) {
    Box(
        Modifier
            .size(width = SharedLook.PillWidth, height = SharedLook.PillHeight)
            // (2.4.1) Drawn behind, not clipped: a count's badge reaches past the pill's corner.
            .background(if (on) P.AccentSoft else Color.Transparent, RoundedCornerShape(SharedLook.PillHeight / 2)),
        contentAlignment = Alignment.Center
    ) {
        CountedIcon(icon, if (on) P.Accent else P.Muted, count)
    }
}

/**
 * The same places along the bottom of a phone held upright, with your fifth (1.74), as SlothLobster's bar: an icon
 * in a pill over its name, the moss pill on the place you're on (2.3, without the line above the
 * bar). Hidden while the keyboard is up, so a chat's box keeps the room.
 */
@Composable
fun SlothBar(current: Place?, counts: Map<Place, Int>, slot: NavSlot, onPlace: (Place) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().background(P.Canvas).padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
        // The four places, then your fifth.
        val items = Place.entries.filter { it.onBar }.map { p -> NavSlot(p.label, p.icon, p == current) { onPlace(p) } to counts[p] } + (slot to null)
        items.forEach { (item, count) ->
            val on = item.selected
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 60.dp)
                    .clip(SlothShapes.Field)
                    .clickable(role = Role.Tab, onClick = item.onClick)
                    .semantics {
                        selected = on
                        count?.takeIf { it > 0 }?.let { contentDescription = "${item.label}, $it" }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
            ) {
                PlacePill(item.icon, on, count)
                Text(
                    item.label, color = if (on) P.Text else P.Muted, maxLines = 1, softWrap = false,
                    style = SlothType.Small.copy(fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
                )
            }
        }
    }
}

/** A place's icon with its count in a small moss badge at the top right ("99+" past 99). */
@Composable
private fun CountedIcon(icon: ImageVector, tint: androidx.compose.ui.graphics.Color, count: Int?) {
    Box {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        if (count != null && count > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 12.dp, y = (-6).dp)
                    .heightIn(min = 16.dp)
                    .widthIn(min = 16.dp)
                    .clip(SlothShapes.Row)
                    .background(P.Accent)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (count > 99) "99+" else count.toString(), color = P.OnAccent, maxLines = 1,
                    style = SlothType.Label.copy(letterSpacing = SlothType.Small.letterSpacing, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}
