package app.localmind.assistant.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.localmind.assistant.ui.common.Place
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType

/** (1.73) A group on a place's page: tiles to go to, or people to talk to (Learn's tutors). */
data class PlaceSection(
    val label: String,
    val tiles: List<HomeTile> = emptyList(),
    val people: List<PlacePerson> = emptyList(),
    /** A line under the section, like Weigh's record; null for none. */
    val footer: RecordLine? = null
)

/** Someone to talk to on a place's page: a tutor, with when you last wrote. */
data class PlacePerson(
    val badge: String,
    val name: String,
    val note: String?,
    val active: Boolean,
    val onClick: () -> Unit,
    /** A long press: a five-minute drill with this language's teacher. */
    val onLongClick: (() -> Unit)? = null,
    /** (1.78) Float this tutor over other apps as a bubble, from the long-press menu. */
    val onFloat: (() -> Unit)? = null
)

/**
 * (1.73) The page of Learn, Know or Weigh: everything in that pillar, with Home's tiles. Home keeps
 * a few of each; here are all of them. The tiles take as many columns as fit at 220 dp (at least
 * two), and a wide screen keeps the page to a readable width.
 */
@Composable
fun PlaceScreen(place: Place, sections: List<PlaceSection>, header: (@Composable () -> Unit)? = null) {
    BoxWithConstraints(
        Modifier.fillMaxSize().background(P.Canvas).statusBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        val r = room()
        val side = when {
            r.wide -> 40.dp
            maxWidth < PHONE_WIDTH -> 16.dp
            else -> 24.dp
        }
        Column(
            Modifier
                .widthIn(max = PAGE_MAX)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = side, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    place.label, color = P.Text, style = SlothType.Display, maxLines = 1,
                    modifier = Modifier.semantics { heading() }
                )
                if (header != null) {
                    Spacer(Modifier.width(16.dp))
                    header()
                }
            }
            sections.filter { it.tiles.isNotEmpty() || it.people.isNotEmpty() }.forEach { section ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionLabel(section.label)
                    if (section.people.isNotEmpty()) PeopleGrid(section.people)
                    if (section.tiles.isNotEmpty()) TileGrid(section.tiles)
                    section.footer?.let { RecordRow(it) }
                }
            }
        }
    }
}

/** Tiles in equal columns, as many as fit at [TILE_MIN] (two at least), each row as tall as its tallest. */
@Composable
private fun TileGrid(tiles: List<HomeTile>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val perRow = columns(maxWidth, TILE_MIN)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            tiles.chunked(perRow).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { tile ->
                        ThingTile(
                            tile, stacked = false, arranging = false, picked = false,
                            modifier = Modifier.weight(1f).fillMaxHeight(), onClick = tile.onClick
                        )
                    }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * (1.75) Tutors as small cards, four across on a tablet upright and two on a phone, rather than
 * pills stretched across half the page: the badge, the name over two lines if it needs them, and
 * when you last wrote. Practised today, the badge is moss. (1.78) A long press opens a small menu:
 * a five-minute drill, where the language has a teacher, and Float as a bubble.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PeopleGrid(people: List<PlacePerson>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val perRow = columns(maxWidth, PERSON_MIN)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            people.chunked(perRow).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { p ->
                        var menu by remember(p.name) { mutableStateOf(false) }
                        val hasMenu = p.onLongClick != null || p.onFloat != null
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .heightIn(min = 120.dp)
                                    .clip(SlothShapes.Card)
                                    .border(1.dp, P.Border, SlothShapes.Card)
                                    .combinedClickable(
                                        role = Role.Button,
                                        onClickLabel = "Chat with ${p.name}",
                                        onLongClickLabel = if (hasMenu) "More for ${p.name}" else null,
                                        onLongClick = if (hasMenu) ({ menu = true }) else null,
                                        onClick = p.onClick
                                    )
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape).background(if (p.active) P.AccentSoft else P.Elevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(p.badge, color = P.Accent, style = SlothType.Small.copy(fontWeight = FontWeight.Medium), maxLines = 1)
                                }
                                Column {
                                    Text(p.name, color = P.Text, style = SlothType.Body, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    p.note?.takeIf { it.isNotBlank() }?.let {
                                        Text(it, color = P.Faint, style = SlothType.Small, maxLines = 1)
                                    }
                                }
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
                                p.onLongClick?.let { drill ->
                                    DropdownMenuItem(text = { Text("Five-minute drill", color = P.Text) }, onClick = { menu = false; drill() })
                                }
                                p.onFloat?.let { float ->
                                    DropdownMenuItem(text = { Text("Float as a bubble", color = P.Text) }, onClick = { menu = false; float() })
                                }
                            }
                        }
                    }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** How many columns of at least [min] fit in [width] with 12 dp gaps: [least] at least, four at most. */
internal fun columns(width: Dp, min: Dp, least: Int = 2): Int =
    ((width + 12.dp) / (min + 12.dp)).toInt().coerceIn(least, 4)

/** A tile's narrowest on a place's page. */
private val TILE_MIN = 220.dp

/** A tutor card's narrowest. */
private val PERSON_MIN = 140.dp

/** A place's page is no wider than this, centred, so a line of tiles stays easy to take in. */
private val PAGE_MAX = 1040.dp

/** Narrower than this is a phone's column, with its smaller margins. */
private val PHONE_WIDTH = 600.dp
