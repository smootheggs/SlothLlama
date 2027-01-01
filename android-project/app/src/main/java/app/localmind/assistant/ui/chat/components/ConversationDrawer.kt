package app.localmind.assistant.ui.chat.components

import app.localmind.assistant.ui.common.LockedCard
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.TraderGold
import java.util.Locale
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.Instant
import android.text.format.DateUtils
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.domain.persona.Persona
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.outlined.Add
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.domain.model.Conversation
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.75) The chat list: "Chats" with New chat, the search, then your conversations by day (Today,
 * Yesterday, This week, Earlier), each with its persona's badge, who it's with and when. Getting
 * around is the rail's (or the bar's) job, so the list no longer carries the app's links or its
 * mark. Archived chats and Delete all sit at the end of the list.
 */
@Composable
fun ConversationDrawerContent(
    conversations: List<Conversation>,
    archivedConversations: List<Conversation>,
    activeConversationId: String?,
    onSelectConversation: (String) -> Unit,
    onNewConversation: () -> Unit,
    onRenameConversation: (Conversation) -> Unit,
    onArchiveConversation: (Conversation) -> Unit,
    onDeleteConversation: (Conversation) -> Unit,
    onClearAll: () -> Unit,
    /** The persona a chat is with, for its badge and name. */
    personaOf: (String) -> Persona? = { null },
    /** (2.99) Locked chats, and opening one: not shown among search results. */
    locks: Locks.Status = Locks.Status(),
    onOpenLocked: (String) -> Unit = {},
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var archivedOpen by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val groups = remember(conversations, searchQuery, now / 60_000) {
        if (searchQuery.isBlank()) chatGroups(conversations, now, ZoneId.systemDefault()) else listOf("Matches" to conversations)
    }

    Column(modifier.fillMaxHeight().padding(horizontal = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Chats", color = P.Text, style = SlothType.Display,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            NewChatButton(onNewConversation)
        }
        SearchField(searchQuery, onSearchQueryChange)

        // (2.87) A little air between the chats, so each reads as its own.
        LazyColumn(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (conversations.isEmpty() && (searchQuery.isNotBlank() || locks.of(Locks.Kind.CHAT).isEmpty())) {
                item {
                    Text(
                        if (searchQuery.isBlank()) "No conversations yet" else "No chats mention “${searchQuery.trim()}”",
                        color = P.Faint, style = SlothType.Small,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }
            }
            val locked = if (searchQuery.isBlank()) locks.of(Locks.Kind.CHAT) else emptyList()
            if (locked.isNotEmpty()) {
                item(key = "group-locked") { GroupLabel("Locked") }
                items(locked, key = { "locked-${it.id}" }) { i -> LockedCard(i, locks, selected = i.id == activeConversationId) { onOpenLocked(i.id) } }
            }
            groups.forEach { (label, list) ->
                item(key = "group-$label") { GroupLabel(label) }
                items(list, key = { it.id }) { conversation ->
                    ConversationDrawerItem(
                        conversation = conversation,
                        persona = personaOf(conversation.personaId),
                        now = now,
                        isActive = conversation.id == activeConversationId,
                        onSelect = { onSelectConversation(conversation.id) },
                        onRename = { onRenameConversation(conversation) },
                        onArchive = { onArchiveConversation(conversation) },
                        onDelete = { onDeleteConversation(conversation) }
                    )
                }
            }
            if (archivedConversations.isNotEmpty()) {
                item(key = "archived-head") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .heightIn(min = 44.dp)
                            .clip(SlothShapes.Field)
                            .clickable(role = Role.Button) { archivedOpen = !archivedOpen }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Archived · ${archivedConversations.size}", color = P.Muted, style = SlothType.Section,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            if (archivedOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (archivedOpen) "Hide archived chats" else "Show archived chats",
                            tint = P.Faint, modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (archivedOpen) {
                    items(archivedConversations, key = { "archived-${it.id}" }) { conversation ->
                        ConversationDrawerItem(
                            conversation = conversation,
                            persona = personaOf(conversation.personaId),
                            now = now,
                            isActive = conversation.id == activeConversationId,
                            onSelect = { onSelectConversation(conversation.id) },
                            onRename = { onRenameConversation(conversation) },
                            onArchive = { onArchiveConversation(conversation) },
                            onDelete = { onDeleteConversation(conversation) }
                        )
                    }
                }
            }
            if (conversations.isNotEmpty() || archivedConversations.isNotEmpty()) {
                item(key = "clear-all") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 8.dp)
                            .heightIn(min = 44.dp)
                            .clip(SlothShapes.Field)
                            .clickable(role = Role.Button, onClick = onClearAll)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = null, tint = P.Faint, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Delete all conversations", color = P.Faint, style = SlothType.Small)
                    }
                }
            }
        }
    }
}

/** The list's one filled button: white on OLED black, black on White (2.4), the main action. */
@Composable
private fun NewChatButton(onClick: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .clip(SlothShapes.Round)
            .background(P.Inverse)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Add, contentDescription = null, tint = P.OnInverse, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("New chat", color = P.OnInverse, style = SlothType.Body.copy(fontWeight = FontWeight.Medium), maxLines = 1)
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text, color = P.Muted, style = SlothType.Section,
        modifier = Modifier.padding(start = 10.dp, top = 16.dp, bottom = 6.dp).semantics { heading() }
    )
}

/** Searches chat titles and everything said in them. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(SlothShapes.Round)
            .background(P.Elevated)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = P.Faint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = SlothType.Body.copy(color = P.Text),
            cursorBrush = SolidColor(P.Accent),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) Text("Search chats", color = P.Faint, style = SlothType.Body)
                    inner()
                }
            }
        )
        if (query.isNotEmpty()) {
            Icon(
                Icons.Outlined.Close, contentDescription = "Clear search", tint = P.Faint,
                modifier = Modifier.size(44.dp).clip(SlothShapes.Round).clickable(role = Role.Button) { onChange("") }.padding(13.dp)
            )
        }
    }
}

/**
 * A chat in the list: its persona's badge, the title, and who it's with and when. The open one is
 * moss-tinted; ⋯ renames, archives or deletes.
 */
@Composable
fun ConversationDrawerItem(
    conversation: Conversation,
    persona: Persona?,
    now: Long,
    isActive: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clip(SlothShapes.Field)
                // (2.4) The open chat is a filled grey block, as in SlothLobster's lists.
                .background(if (isActive) P.Elevated else Color.Transparent)
                .clickable(role = Role.Button, onClick = onSelect)
                .semantics { selected = isActive }
                .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(if (isActive) P.Card else P.Elevated), contentAlignment = Alignment.Center) {
                Text(
                    persona?.badge.orEmpty().ifBlank { "·" }, color = if (persona?.badge == "Au") TraderGold else P.Accent,
                    style = SlothType.Small.copy(fontWeight = FontWeight.Medium), maxLines = 1
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    conversation.title.ifBlank { "Chat" }, color = P.Text, style = SlothType.Body,
                    fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(persona?.name, whenText(conversation.updatedAt, now)).joinToString(" · "),
                    color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Outlined.MoreHoriz, contentDescription = "Options for ${conversation.title}", tint = P.Faint, modifier = Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.align(Alignment.TopEnd)) {
            DropdownMenuItem(
                text = { Text("Rename", color = P.Text, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null, tint = P.Muted, modifier = Modifier.size(18.dp)) },
                onClick = { menuOpen = false; onRename() }
            )
            DropdownMenuItem(
                text = { Text(if (conversation.isArchived) "Unarchive" else "Archive", color = P.Text, fontSize = 14.sp) },
                leadingIcon = {
                    Icon(
                        if (conversation.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                        null, tint = P.Muted, modifier = Modifier.size(18.dp)
                    )
                },
                onClick = { menuOpen = false; onArchive() }
            )
            DropdownMenuItem(
                text = { Text("Delete", color = P.Danger, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = P.Danger, modifier = Modifier.size(18.dp)) },
                onClick = { menuOpen = false; onDelete() }
            )
        }
    }
}

/** "2 hr. ago" today and yesterday; the weekday this week; the date before that. */
private fun whenText(time: Long, now: Long): String {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val days = java.time.temporal.ChronoUnit.DAYS.between(day, today)
    return when {
        now - time < 60_000 -> "just now"
        days <= 1 -> DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
        days < 7 -> day.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()))
        else -> day.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
    }
}

/**
 * (1.75) Chats by day, newest first within each: Today, Yesterday, This week (the six days before
 * yesterday), Earlier. Empty groups are left out.
 */
internal fun chatGroups(conversations: List<Conversation>, now: Long, zone: ZoneId): List<Pair<String, List<Conversation>>> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    fun groupOf(c: Conversation): String {
        val days = java.time.temporal.ChronoUnit.DAYS.between(Instant.ofEpochMilli(c.updatedAt).atZone(zone).toLocalDate(), today)
        return when {
            days <= 0 -> "Today"
            days == 1L -> "Yesterday"
            days < 7 -> "This week"
            else -> "Earlier"
        }
    }
    val byGroup = conversations.sortedByDescending { it.updatedAt }.groupBy(::groupOf)
    return listOf("Today", "Yesterday", "This week", "Earlier").mapNotNull { g -> byGroup[g]?.let { g to it } }
}
