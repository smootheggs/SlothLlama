package app.localmind.assistant.ui.lobster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.books.PaperOrders
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import java.util.Calendar

/** (2.2) The options of a Papers order: where the Lobster looks, how many, from which year. */
@Stable
class PaperPicks(from: PaperOrders.From, count: Int, sinceYears: Int) {
    var from by mutableStateOf(from)
    var count by mutableStateOf(count)
    /** Years back from this one; 0 = any year. */
    var sinceYears by mutableStateOf(sinceYears)

    private val thisYear: Int get() = Calendar.getInstance().get(Calendar.YEAR)

    /** The order's words for [topic], as the Lobster reads them. */
    fun order(topic: String): String = PaperOrders.compose(topic, from, count, sinceYears, thisYear)

    fun describe(topic: String): String = PaperOrders.describe(topic, from, count, sinceYears, thisYear)

    companion object {
        val Saver = listSaver<PaperPicks, Any>(
            save = { listOf(it.from.name, it.count, it.sinceYears) },
            restore = {
                PaperPicks(
                    runCatching { PaperOrders.From.valueOf(it[0] as String) }.getOrDefault(PaperOrders.From.BOTH),
                    it[1] as Int,
                    it[2] as Int
                )
            }
        )
    }
}

/** Both indexes, ten papers, any year: the Lobster skips OpenAlex (and says so) if it has no key. */
@Composable
fun rememberPaperPicks(): PaperPicks = rememberSaveable(saver = PaperPicks.Saver) { PaperPicks(PaperOrders.From.BOTH, 10, 0) }

/**
 * The rows under a Papers order: From, How many and Since (the last two only for a topic, not for
 * one paper named by its DOI or arXiv link), then what the Lobster will bring, in plain words.
 */
@Composable
fun PaperOrderOptions(topic: String, picks: PaperPicks, modifier: Modifier = Modifier) {
    val one = PaperOrders.single(topic)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionRow("From") {
            PaperOrders.From.entries.forEach { f -> Chip(f.chip, picks.from == f, small = true) { picks.from = f } }
        }
        if (!one) {
            OptionRow("How many") {
                PaperOrders.COUNTS.forEach { n -> Chip("$n", picks.count == n, small = true) { picks.count = n } }
            }
            OptionRow("Since") {
                PaperOrders.SINCE.forEach { (years, label) -> Chip(label, picks.sinceYears == years, small = true) { picks.sinceYears = years } }
            }
        }
        Text(picks.describe(topic), color = P.Muted, style = SlothType.Small)
        Text(
            "OpenAlex ranks every field by citations and needs your free key, saved in the Lobster (Settings → Papers). " +
                "arXiv has economics, physics, maths and CS preprints and needs none. Only free copies are brought.",
            color = P.Faint,
            style = SlothType.Small
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionRow(label: String, chips: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Text(label, color = P.Faint, style = SlothType.Small, modifier = Modifier.width(76.dp).padding(top = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
    }
}
