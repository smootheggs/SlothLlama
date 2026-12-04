package app.localmind.assistant.ui.edition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionSection
import app.localmind.assistant.domain.edition.StoryRules
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.FilledButton
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.trading.QuietButton

/**
 * (1.97) "Not for Markets…": what of this story to leave out from the next paper. Its headline's
 * words (a name beside the section's own word comes as one, "Gold Coast", already picked, so the
 * section's word itself never goes), or its outlet; in this section or everywhere. The story folds
 * away at once; the rule reaches the Lobster that prints with the settings.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun NotForSheet(
    story: EdStory,
    /** The section's name in the paper; null for a top story. */
    sectionName: String?,
    /** The section in the settings now; null when it's a top story or was renamed since. */
    section: EditionSection?,
    /** Where the rule goes: "your Lobster" or "the S25's Lobster". */
    pressNote: String,
    onDismiss: () -> Unit,
    onLeave: (words: List<String>, outlet: String?, everywhere: Boolean) -> Unit
) {
    val less = remember(story, section) { StoryRules.lessLike(story, section) }
    var picked by rememberSaveable(story.title) { mutableStateOf(less.phrases.take(1)) }
    var outlet by rememberSaveable(story.title) { mutableStateOf(false) }
    var everywhere by rememberSaveable(story.title) { mutableStateOf(section == null) }
    val title = if (sectionName != null) "Not for $sectionName" else "Not for the paper"
    fun toggle(w: String) { picked = if (w in picked) picked - w else picked + w }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = P.Card, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding()
        ) {
            Text(title, color = P.Text, fontFamily = SERIF, style = SlothType.Title)
            Text(
                listOf(story.title, story.outlet).filter { it.isNotBlank() }.joinToString(" · "),
                color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(top = 4.dp)
            )

            val choices = less.phrases + less.words
            if (choices.isNotEmpty()) {
                Caption("Leave out headlines with")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    choices.forEach { w -> Pill(w, selected = w in picked, quiet = true, small = true) { toggle(w) } }
                }
                less.phrases.firstOrNull()?.let { p ->
                    val own = less.held.firstOrNull() ?: ""
                    Text(
                        "“$p” is suggested: it holds the section’s word, so only it is left out, never $own itself.",
                        color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            if (less.outlet.isNotBlank()) {
                Caption("Or leave out the outlet")
                Pill(less.outlet, selected = outlet, quiet = true, small = true) { outlet = !outlet }
            }
            if (section != null) {
                Choices("Keep", listOf(false to "In ${section.name}", true to "Everywhere"), everywhere) { everywhere = it }
            }
            Text(
                "This story folds away now. The rule goes to $pressNote with the settings, so the next paper leaves it out on every device.",
                color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 14.dp)
            )

            val n = picked.size + if (outlet) 1 else 0
            val label = when {
                n == 0 -> "Leave out"
                n == 1 && picked.size == 1 -> "Leave out “${picked.single()}”"
                n == 1 -> "Leave out ${less.outlet}"
                else -> "Leave out $n"
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                QuietButton("Cancel", muted = true, onClick = onDismiss)
                Spacer(Modifier.weight(1f))
                FilledButton(label, enabled = n > 0) {
                    onLeave(picked, less.outlet.takeIf { outlet }, everywhere)
                    onDismiss()
                }
            }
        }
    }
}
