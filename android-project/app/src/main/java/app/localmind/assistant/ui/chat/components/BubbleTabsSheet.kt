package app.localmind.assistant.ui.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.bubble.BubbleTab
import app.localmind.assistant.domain.bubble.BubbleTabRules
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (2.20) Choosing the bubble's tabs: the ones shown, in order (move up or down, or hide), and
 * the ones you could add. Chat always stays. Each change is kept at once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BubbleTabsSheet(
    shown: List<BubbleTab>,
    onChange: (List<BubbleTab>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = P.Card
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Bubble tabs", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            Text(
                "Up to ${BubbleTabRules.MAX}, in the order you like. SlothLlama's bubble opens on Note (or your first tab if " +
                    "Note is hidden); a tutor's opens on Chat, which always stays.",
                color = P.Muted, style = SlothType.Body
            )
            SectionLabel("Shown · ${shown.size} of ${BubbleTabRules.MAX}")
            TabList {
                shown.forEachIndexed { i, tab ->
                    if (i > 0) HorizontalDivider(color = P.Border)
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(tab.label, color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onChange(BubbleTabRules.move(shown, tab, -1)) }, enabled = i > 0) {
                            Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Move ${tab.label} earlier", tint = if (i > 0) P.Muted else P.Border)
                        }
                        IconButton(onClick = { onChange(BubbleTabRules.move(shown, tab, 1)) }, enabled = i < shown.lastIndex) {
                            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Move ${tab.label} later", tint = if (i < shown.lastIndex) P.Muted else P.Border)
                        }
                        if (BubbleTabRules.canHide(tab)) {
                            IconButton(onClick = { onChange(BubbleTabRules.hide(shown, tab)) }) {
                                Icon(Icons.Outlined.Remove, contentDescription = "Hide ${tab.label}", tint = P.Muted)
                            }
                        } else {
                            Text("stays", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(horizontal = 14.dp))
                        }
                    }
                }
            }
            val hidden = BubbleTabRules.hidden(shown)
            if (hidden.isNotEmpty()) {
                SectionLabel("Available")
                val full = shown.size >= BubbleTabRules.MAX
                TabList {
                    hidden.forEachIndexed { i, tab ->
                        if (i > 0) HorizontalDivider(color = P.Border)
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tab.label, color = if (full) P.Faint else P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onChange(BubbleTabRules.show(shown, tab)) }, enabled = !full) {
                                Icon(Icons.Outlined.Add, contentDescription = "Show ${tab.label}", tint = if (full) P.Border else P.Accent)
                            }
                        }
                    }
                }
                if (full) Text("To add one, hide one first.", color = P.Faint, style = SlothType.Small)
                if (BubbleTab.TONES !in shown) {
                    Text("Look up still opens Tones from a word's reading.", color = P.Faint, style = SlothType.Small)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SlothButton("Reset", modifier = Modifier.weight(1f), onClick = onReset)
                SlothButton("Done", primary = true, modifier = Modifier.weight(1f), onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun TabList(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Elevated).border(1.dp, P.Border, SlothShapes.Card)
    ) { content() }
}
