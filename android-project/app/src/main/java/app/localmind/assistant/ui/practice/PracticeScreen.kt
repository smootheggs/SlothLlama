package app.localmind.assistant.ui.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.tutor.Habit
import app.localmind.assistant.domain.tutor.Mistake
import app.localmind.assistant.ui.common.ConfirmDialog
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.SlothPanel
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.notes.ago
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.91) Learn → Practice: every correction your tutors made (the ✏️ lines), the habits that keep
 * coming back, and a flashcard from any of them in one tap. (1.92) [scenarios] adds the
 * scenario practice beside it.
 */
@Composable
fun PracticeScreen(
    viewModel: PracticeViewModel,
    onBack: () -> Unit,
    scenarios: (@Composable () -> Unit)? = null
) {
    val mistakes by viewModel.mistakes.collectAsStateWithLifecycle()
    val worth by viewModel.worth.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var clearing by remember { mutableStateOf(false) }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(P.Canvas)) {
        val wide = room().wide
        Column(Modifier.fillMaxSize()) {
            SlothTopBar(
                title = "Practice",
                subtitle = "${mistakes.size} ${if (mistakes.size == 1) "correction" else "corrections"} from your tutors · on this device",
                onBack = onBack
            ) {
                if (mistakes.isNotEmpty()) SlothLink("Clear all") { clearing = true }
            }
            val side: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    scenarios?.invoke()
                    Habits(worth, viewModel::card)
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { Box(Modifier.padding(top = 12.dp)) { side() } }
                    }
                    Log(mistakes, viewModel, Modifier.weight(1f))
                }
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { Box(Modifier.padding(top = 12.dp)) { side() } }
                    item { SectionLabel("Every correction", Modifier.padding(top = 8.dp)) }
                    if (mistakes.isEmpty()) item { Empty() }
                    items(mistakes, key = { it.id }) { m -> MistakeRow(m, onCard = { viewModel.card(m) }, onDelete = { viewModel.delete(m) }) }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    if (clearing) {
        ConfirmDialog(
            title = "Clear the mistake log?",
            text = "Every correction is removed from this list. Flashcards you made from them stay.",
            confirm = "Clear",
            onDismiss = { clearing = false },
            onConfirm = viewModel::clear
        )
    }
}

@Composable
private fun Log(mistakes: List<Mistake>, viewModel: PracticeViewModel, modifier: Modifier) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionLabel("Every correction", Modifier.padding(top = 12.dp)) }
        if (mistakes.isEmpty()) item { Empty() }
        items(mistakes, key = { it.id }) { m -> MistakeRow(m, onCard = { viewModel.card(m) }, onDelete = { viewModel.delete(m) }) }
    }
}

@Composable
private fun Empty() {
    Text(
        "When a tutor corrects you (its ✏️ line), the correction is kept here with what you wrote. The same fix needed twice is a habit, and a habit is worth a flashcard.",
        style = SlothType.Body, color = P.Muted
    )
}

@Composable
private fun Habits(habits: List<Habit>, onCard: (Habit) -> Unit) {
    if (habits.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Worth a flashcard")
        habits.take(8).forEach { h ->
            SlothPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(h.fix, style = SlothType.Title, color = P.Accent, modifier = Modifier.weight(1f))
                    Text("${h.times} times", style = SlothType.Small, color = P.Muted)
                }
                Text(h.latest.corrected, style = SlothType.Body, color = P.Text)
                if (h.latest.why.isNotBlank()) Text(h.latest.why, style = SlothType.Small, color = P.Muted)
                SlothButton("Make a flashcard", primary = true) { onCard(h) }
            }
        }
    }
}

@Composable
private fun MistakeRow(m: Mistake, onCard: () -> Unit, onDelete: () -> Unit) {
    SlothPanel(gap = 6.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(m.said, style = SlothType.Body.copy(textDecoration = TextDecoration.LineThrough), color = P.Faint)
                Text(m.corrected, style = SlothType.Body, color = P.Text)
                if (m.why.isNotBlank()) Text(m.why, style = SlothType.Small, color = P.Muted)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove this correction", tint = P.Muted, modifier = Modifier.size(20.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(listOfNotNull(m.fix.takeIf { it.isNotBlank() }?.let { "Fix: $it" }, ago(m.at)).joinToString(" · "), style = SlothType.Small, color = P.Faint, modifier = Modifier.weight(1f))
            if (m.carded) Text("Carded", style = SlothType.Small, color = P.Accent) else SlothLink("Make a flashcard", onClick = onCard)
        }
    }
}
