package app.localmind.assistant.ui.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.data.memory.Memory
import app.localmind.assistant.data.memory.MemoryRules
import app.localmind.assistant.ui.theme.SlothPalette as P

/** Settings → Memory: everything SlothLlama keeps about the user, to add to, edit or delete. */
@Composable
fun MemoryDialog(
    memories: List<Memory>,
    onSave: (id: String?, text: String) -> Unit,
    onDelete: (String) -> Unit,
    onDeleteAll: () -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<String?>(null) }
    var confirmAll by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Elevated,
        title = { Text("What SlothLlama remembers", color = P.Text) },
        text = {
            Column {
                Text(
                    "Only what you add is kept, in your words, on this tablet. Tap one to edit it. In a chat, " +
                        "\"remember that …\" adds one and \"forget that …\" removes one.",
                    color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp
                )
                Spacer(Modifier.height(8.dp))
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    if (memories.isEmpty()) {
                        Text("Nothing yet.", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    memories.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                m.text,
                                color = if (editing == m.id) P.Accent else P.Text,
                                fontSize = 14.sp, lineHeight = 19.sp,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(role = Role.Button) { editing = m.id; draft = m.text }
                                    .padding(vertical = 8.dp)
                            )
                            IconButton(onClick = {
                                onDelete(m.id)
                                if (editing == m.id) { editing = null; draft = "" }
                            }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = P.Muted, modifier = Modifier.size(18.dp))
                            }
                        }
                        HorizontalDivider(color = P.Border)
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(MemoryRules.MAX_CHARS) },
                    label = { Text(if (editing == null) "Add one, e.g. I'm vegetarian" else "Edit this memory") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = P.Text, unfocusedTextColor = P.Text,
                        focusedContainerColor = P.Card, unfocusedContainerColor = P.Card,
                        focusedBorderColor = P.Accent, unfocusedBorderColor = P.Control,
                        focusedLabelColor = P.Accent, unfocusedLabelColor = P.Muted, cursorColor = P.Accent
                    )
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (memories.isNotEmpty()) {
                        TextButton(onClick = {
                            if (confirmAll) { onDeleteAll(); confirmAll = false; editing = null; draft = "" } else confirmAll = true
                        }) {
                            Text(if (confirmAll) "Tap again to delete all" else "Forget everything", color = P.Danger, fontSize = 13.sp)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (editing != null) {
                        TextButton(onClick = { editing = null; draft = "" }) { Text("Cancel", color = P.Muted) }
                    }
                    TextButton(
                        enabled = draft.isNotBlank(),
                        onClick = {
                            onSave(editing, draft)
                            editing = null
                            draft = ""
                        }
                    ) { Text(if (editing == null) "Add" else "Save", color = if (draft.isNotBlank()) P.Accent else P.Faint) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = P.Accent) } }
    )
}

/**
 * (2.41) Memories from your other devices waiting for a look: each with a tick (all ticked to
 * start), "Keep ticked" and "Decline all". Kept ones go into chats; declined ones don't come back.
 */
@Composable
fun MemoryReviewDialog(
    waiting: List<app.localmind.assistant.data.memory.WaitingMemory>,
    onKeep: (Set<String>) -> Unit,
    onDecline: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var ticked by remember(waiting.map { it.id }) { mutableStateOf(waiting.map { it.id }.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Elevated,
        title = { Text("From your other devices", color = P.Text) },
        text = {
            Column {
                Text(
                    "These came with Devices in step and wait because there were many at once, or they're long. " +
                        "Kept ones go with each message as things you've said about yourself, so keep only what you recognise; the others are declined.",
                    color = P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Small
                )
                Spacer(Modifier.height(8.dp))
                Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                    waiting.forEach { m ->
                        val on = m.id in ticked
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(role = Role.Checkbox) { ticked = if (on) ticked - m.id else ticked + m.id }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = on, onCheckedChange = null,
                                colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = P.Accent, uncheckedColor = P.BorderStrong)
                            )
                            Text(m.text, color = if (on) P.Text else P.Faint, style = app.localmind.assistant.ui.theme.SlothType.Body, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onKeep(ticked); onDecline(waiting.map { it.id }.toSet() - ticked); onDismiss() }, enabled = ticked.isNotEmpty()) {
                Text(if (ticked.size == waiting.size) "Keep all" else "Keep ticked", color = P.Accent)
            }
        },
        dismissButton = {
            TextButton(onClick = { onDecline(waiting.map { it.id }.toSet()); onDismiss() }) { Text("Decline all", color = P.Muted) }
        }
    )
}
