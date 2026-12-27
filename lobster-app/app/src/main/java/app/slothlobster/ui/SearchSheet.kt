package app.slothlobster.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.slothlobster.core.Find
import app.slothlobster.core.Saved

/**
 * (1.23) Search everything, as a sheet over the page (as in SlothLlama and Claude): what the
 * Lobster brought back, your orders, watches and stations. With nothing typed it shows the
 * latest catches and orders. A tap opens the thing where it lives; Back or a tap outside closes it.
 */
@Composable
fun SearchSheet(saved: Saved, onClose: () -> Unit, onOpen: (Find.Hit) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    BackHandler(onBack = onClose)
    val hits = remember(saved, query) { if (query.isBlank()) emptyList() else Find.search(saved, query) }
    val recent = remember(saved) { Find.recent(saved) }
    val opened = remember { System.currentTimeMillis() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The page under it, dimmed; a tap on it closes the sheet.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Close search",
                    onClick = onClose
                )
        )
        Sheet(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp, start = 12.dp, end = 12.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight - 48.dp)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SearchField(query, { query = it }, focus, onClose)
                LazyColumn(Modifier.fillMaxWidth()) {
                    when {
                        query.isBlank() && recent.isEmpty() -> item { Quiet("Nothing to search yet: orders and what the Lobster brings back show here.") }
                        query.isBlank() -> {
                            // (1.46.5) What came back and what's still out, each under its own name, with when.
                            Find.grouped(recent).forEach { (kind, group) ->
                                item(key = "recent-" + kind.name) {
                                    SectionLabel(if (kind == Find.Kind.CATCH) "Lately brought back" else "Orders without a catch yet", Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp))
                                }
                                items(group, key = { "${it.kind}-${it.id}" }) { hit ->
                                    HitRow(hit.copy(detail = listOf(hit.detail, ago(hit.at, opened)).filter { it.isNotBlank() }.joinToString(" · "))) { onOpen(hit) }
                                }
                            }
                        }
                        hits.isEmpty() -> item { Quiet("Nothing found for “${query.trim()}”.") }
                        else -> Find.grouped(hits).forEach { (kind, group) ->
                            item(key = kind.name) { SectionLabel(kind.label, Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp)) }
                            items(group, key = { "${it.kind}-${it.id}" }) { HitRow(it) { onOpen(it) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, focus: FocusRequester, onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(SharedLook.CornerRound)
            .background(Sea.Raised)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(LobsterIcons.Search, contentDescription = null, tint = Sea.Faint, modifier = Modifier.size(20.dp))
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Search" },
            textStyle = TextStyle(color = Sea.Text, fontSize = 16.sp),
            cursorBrush = SolidColor(Sea.Coral),
            decorationBox = { field ->
                Box {
                    if (query.isEmpty()) Text("Search orders, catches, watches and stations", color = Sea.Faint, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
            }
        )
        IconButton(onClick = onClose, modifier = Modifier.size(44.dp)) {
            Icon(LobsterIcons.Close, contentDescription = "Close search", tint = Sea.Muted, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun HitRow(hit: Find.Hit, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(SharedLook.CornerField)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(iconFor(hit.kind), contentDescription = null, tint = Sea.Faint, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f)) {
            Text(hit.title, color = Sea.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (hit.detail.isNotBlank()) Text(hit.detail, color = Sea.Faint, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Quiet(text: String) {
    Text(text, color = Sea.Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp))
}

private fun iconFor(kind: Find.Kind): ImageVector = when (kind) {
    Find.Kind.CATCH -> LobsterIcons.Inbox
    Find.Kind.ORDER -> LobsterIcons.Orders
    Find.Kind.WATCH -> LobsterIcons.Watch
    Find.Kind.STATION -> LobsterIcons.Radio
}
