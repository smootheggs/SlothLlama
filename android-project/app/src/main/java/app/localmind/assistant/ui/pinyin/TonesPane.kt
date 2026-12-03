package app.localmind.assistant.ui.pinyin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.pinyin.PinyinTable
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.84) The bubble's Tones tab: one syllable's tones at the top (as in the Pinyin table's sheet),
 * then its initial's syllables to move between. A syllable tapped in Look up arrives here with
 * its tone picked out; a character here opens it in Look up.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TonesPane(
    syllable: String,
    tone: Int?,
    onSyllable: (String) -> Unit,
    onCharacter: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = PinyinTable.ROWS
    // The initial follows the syllable you came with, and can be changed to browse.
    var initial by rememberSaveable(syllable) {
        mutableStateOf(rows.firstOrNull { syllable in it.syllables }?.initial ?: rows.first().initial)
    }
    val row = rows.firstOrNull { it.initial == initial } ?: rows.first()
    Column(
        modifier.background(P.Canvas).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SyllableTones(syllable, tone, onCharacter = onCharacter, modifier = Modifier.fillMaxWidth())
        SectionLabel("Initial", modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { r ->
                val label = r.initial.ifEmpty { "a e o" }
                SlothChip(label, on = r.initial == initial, spoken = "Initial $label") { initial = r.initial }
            }
        }
        SectionLabel("With ${row.initial.ifEmpty { "no initial" }} · ${row.syllables.size}", modifier = Modifier.padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            row.syllables.forEach { s ->
                SlothChip(s, on = s == syllable, spoken = "Syllable $s") { onSyllable(s) }
            }
        }
        Text("Sound from your text-to-speech voice.", color = P.Faint, style = SlothType.Small)
    }
}
