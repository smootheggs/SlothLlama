package app.localmind.assistant.ui.common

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
import androidx.compose.material3.HorizontalDivider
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
 * as SlothLobster has: Weigh's Markets, Sports and World are Know's "The world". Everything else
 * lives inside one of them (Flashcards in Learn, the Atlas in Know), on Home (pinned) or behind
 * Settings (Models, Personas).
 */
enum class Place(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Outlined.Home),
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
}

/**
 * (1.73.1) True while the app's rail is showing. The rail carries the SlothLlama mark, so a page
 * beside it leaves its own mark out (Home's hello, the chat's start page), as SlothLobster's Deck
 * does.
 */
val LocalRailShown = staticCompositionLocalOf { false }

/**
 * The rail, built like SlothLobster's: the SlothLlama mark at the top, the places, your fifth, and Search
 * and Settings at the foot. The place you're on is moss, with a mark at the rail's edge. Used on
 * every screen but a phone held upright (the Y700 either way, the Ultra, a phone on its side).
 * A count rides on its place ("9" on Learn for cards due). [compact] (a phone on its side) packs
 * it into 80 dp and 48 dp rows; a screen too short even for that scrolls the rail rather than lose
 * Settings.
 */
@Composable
fun SlothRail(
    current: Place?,
    settingsOpen: Boolean,
    counts: Map<Place, Int>,
    compact: Boolean,
    /** Your fifth place, when it isn't already at the rail's foot (Search, Settings). */
    slot: NavSlot?,
    onPlace: (Place) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** (1.86) Search everything is open. */
    searchOpen: Boolean = false
) {
    val item = if (compact) 48.dp else 64.dp
    val mark = if (compact) 36.dp else 56.dp
    // Everything stacked, gaps included; a shorter screen scrolls the rail rather than lose Settings.
    val needs = mark + (if (compact) 4.dp else 14.dp) + item * (Place.entries.size + 2 + (if (slot != null) 1 else 0)) + (if (compact) 16.dp else 32.dp) +
        (if (compact) 0.dp else 6.dp * (Place.entries.size + 3))
    BoxWithConstraints(modifier.width(if (compact) 80.dp else 96.dp).fillMaxHeight()) {
        val fits = maxHeight >= needs
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (fits) Modifier.fillMaxHeight() else Modifier.verticalScroll(rememberScrollState()))
                .padding(vertical = if (compact) 8.dp else 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 6.dp)
        ) {
            Image(
                painterResource(R.drawable.sloth_llama),
                contentDescription = "SlothLlama: a sloth riding a llama",
                modifier = Modifier.size(width = mark * 8 / 7, height = mark)
            )
            Spacer(Modifier.height(if (compact) 4.dp else 14.dp))
            Place.entries.forEach { p ->
                RailItem(p.icon, p.label, selected = p == current && !settingsOpen, count = counts[p], height = item) { onPlace(p) }
            }
            slot?.let { RailItem(it.icon, it.label, selected = it.selected, count = null, height = item, onClick = it.onClick) }
            if (fits) Spacer(Modifier.weight(1f))
            RailItem(Icons.Outlined.Search, "Search", selected = searchOpen, count = null, height = item, onClick = onSearch)
            RailItem(Icons.Outlined.Settings, "Settings", selected = settingsOpen, count = null, height = item, onClick = onSettings)
        }
    }
}

/** A rail entry: icon over label; the chosen one is moss with a mark at the edge. */
@Composable
private fun RailItem(icon: ImageVector, label: String, selected: Boolean, count: Int?, height: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                if (count != null && count > 0) contentDescription = "$label, $count"
            },
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                    .background(P.Accent)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (height < 56.dp) 2.dp else 4.dp)) {
            CountedIcon(icon, if (selected) P.Accent else P.Muted, count)
            Text(
                label, color = if (selected) P.Text else P.Muted, maxLines = 1, softWrap = false,
                style = SlothType.Small.copy(fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal)
            )
        }
    }
}

/**
 * The same places along the bottom of a phone held upright, with your fifth (1.74), as SlothLobster's bar: an icon
 * over its name, moss on the place you're on, with a short mark above it. Hidden while the
 * keyboard is up, so a chat's box keeps the room.
 */
@Composable
fun SlothBar(current: Place?, counts: Map<Place, Int>, slot: NavSlot, onPlace: (Place) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(P.Canvas)) {
        HorizontalDivider(color = P.Border)
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
            // The four places, then your fifth.
            val items = Place.entries.map { p -> NavSlot(p.label, p.icon, p == current) { onPlace(p) } to counts[p] } + (slot to null)
            items.forEach { (item, count) ->
                val on = item.selected
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 60.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Tab, onClick = item.onClick)
                        .semantics {
                            selected = on
                            count?.takeIf { it > 0 }?.let { contentDescription = "${item.label}, $it" }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (on) {
                        Box(
                            Modifier.align(Alignment.TopCenter).width(32.dp).height(3.dp)
                                .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp)).background(P.Accent)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CountedIcon(item.icon, if (on) P.Accent else P.Muted, count)
                        Text(
                            item.label, color = if (on) P.Text else P.Muted, maxLines = 1, softWrap = false,
                            style = SlothType.Small.copy(fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
                        )
                    }
                }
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
                    .clip(RoundedCornerShape(8.dp))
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
