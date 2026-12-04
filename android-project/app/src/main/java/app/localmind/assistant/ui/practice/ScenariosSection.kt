package app.localmind.assistant.ui.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.tutor.Scenarios
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.SlothPanel
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.92) Scenes to practise: pick a language and a scene, and a chat with that language's tutor
 * opens with the scene's set-up in the box. Write "Finish" for a feedback card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScenariosSection(onStart: (app.localmind.assistant.domain.tutor.Scenario, app.localmind.assistant.domain.tutor.SceneLanguage) -> Unit) {
    var code by rememberSaveable { mutableStateOf("zh") }
    val language = Scenarios.language(code)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Practise a scene")
        Text(
            "The tutor plays the other person and keeps correcting you. Write \"${Scenarios.FINISH}\" for a feedback card; corrections land in your log below.",
            style = SlothType.Small, color = P.Muted
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Scenarios.LANGUAGES.forEach { l -> SlothChip(l.label, on = l.code == code) { code = l.code } }
        }
        Scenarios.ALL.forEach { s ->
            SlothPanel(gap = 4.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.title, style = SlothType.Heading, color = P.Text)
                        Text("${s.them.replaceFirstChar { it.uppercase() }} in ${language.city}: ${s.goal}", style = SlothType.Small, color = P.Muted)
                    }
                    SlothLink("Start") { onStart(s, language) }
                }
            }
        }
    }
}
