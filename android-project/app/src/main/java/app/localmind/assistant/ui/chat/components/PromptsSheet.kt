package app.localmind.assistant.ui.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.chat.SavedPrompt
import app.localmind.assistant.domain.chat.SlashPrompts
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothField
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (2.24) Your saved prompts: each one's name and what it stands for, to edit or delete; a new
 * one; or back to the usual set. [onUse] puts a prompt's name in the message box.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptsSheet(
    prompts: List<SavedPrompt>,
    onSave: (SavedPrompt, String?) -> Boolean,
    onDelete: (String) -> Unit,
    onReset: () -> Unit,
    onUse: (SavedPrompt) -> Unit,
    onDismiss: () -> Unit
) {
    // The prompt being edited: its old name, or "" for a new one; null while just listing.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp)
                .navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val open = editing
            if (open != null) {
                PromptEditor(
                    original = prompts.firstOrNull { it.name == open },
                    onSave = { p -> if (onSave(p, open.ifEmpty { null })) { editing = null; true } else false },
                    onDelete = if (open.isNotEmpty()) ({ onDelete(open); editing = null }) else null,
                    onCancel = { editing = null }
                )
                return@Column
            }
            Text("Your prompts", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            Text(
                "Type / in the message box and pick one: it's sent in place of its name, with anything you write after it below.",
                color = P.Muted, style = SlothType.Small
            )
            Column(Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Elevated).border(1.dp, P.Border, SlothShapes.Card)) {
                prompts.forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(color = P.Border)
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Edit /${p.name}") { editing = p.name }.padding(vertical = 8.dp)) {
                            Text("/${p.name}", color = P.Text, style = SlothType.Body.copy(fontWeight = FontWeight.Medium))
                            Text(p.hint.ifBlank { p.text }, color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SlothLink("Use") { onUse(p) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SlothButton("Back to the usual ones", modifier = Modifier.weight(1f), onClick = onReset)
                SlothButton("New prompt", primary = true, enabled = prompts.size < SlashPrompts.MAX_PROMPTS, modifier = Modifier.weight(1f)) { editing = "" }
            }
        }
    }
}

@Composable
private fun PromptEditor(original: SavedPrompt?, onSave: (SavedPrompt) -> Boolean, onDelete: (() -> Unit)?, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var hint by rememberSaveable { mutableStateOf(original?.hint.orEmpty()) }
    var text by rememberSaveable { mutableStateOf(original?.text.orEmpty()) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    val cleanName = SlashPrompts.cleanName(name)
    Text(if (original == null) "New prompt" else "/${original.name}", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
    SlothField(
        name, { name = it; problem = null }, label = "Name, typed after /", placeholder = "tldr",
        hint = when {
            name.isBlank() -> "Letters, digits and hyphens"
            cleanName == null -> "Use letters or digits"
            else -> "Typed as /$cleanName"
        },
        max = SlashPrompts.MAX_NAME + 4
    )
    SlothField(
        text, { text = it; problem = null }, label = "What it stands for", placeholder = "Give me the gist in two sentences.",
        lines = 4, max = SlashPrompts.MAX_TEXT
    )
    SlothField(hint, { hint = it }, label = "A few words for the list (optional)", placeholder = "The gist", max = SlashPrompts.MAX_HINT)
    problem?.let { Text(it, color = P.Danger, style = SlothType.Small) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onDelete != null) SlothLink("Delete", onClick = onDelete)
        SlothButton("Cancel", modifier = Modifier.weight(1f), onClick = onCancel)
        SlothButton("Save", primary = true, enabled = cleanName != null && text.isNotBlank(), modifier = Modifier.weight(1f)) {
            if (!onSave(SavedPrompt(name, text, hint))) problem = "Couldn't keep it: check the name and text (at most ${SlashPrompts.MAX_PROMPTS} prompts)."
        }
    }
}
