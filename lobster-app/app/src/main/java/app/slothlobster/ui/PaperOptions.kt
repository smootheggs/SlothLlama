package app.slothlobster.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.slothlobster.jobs.PaperIndex
import app.slothlobster.jobs.Papers
import java.util.Calendar

/** (1.20) The options of a Papers order: where to look, how many, from which year. */
@Stable
class PaperPicks(from: PaperIndex, count: Int, sinceYears: Int) {
    var from by mutableStateOf(from)
    var count by mutableStateOf(count)
    /** Years back from this one; 0 = any year. */
    var sinceYears by mutableStateOf(sinceYears)

    /** The order's words for [topic], as both apps read them. */
    fun order(topic: String, newest: Boolean = false): String =
        Papers.compose(topic, from, count, sinceYears.takeIf { it > 0 }, Calendar.getInstance().get(Calendar.YEAR), newest)

    companion object {
        val Saver = listSaver<PaperPicks, Any>(
            save = { listOf(it.from.name, it.count, it.sinceYears) },
            restore = { PaperPicks(runCatching { PaperIndex.valueOf(it[0] as String) }.getOrDefault(PaperIndex.ARXIV), it[1] as Int, it[2] as Int) }
        )
    }
}

/** Both indexes when there's an OpenAlex key, else arXiv (which needs none). */
@Composable
fun rememberPaperPicks(hasKey: Boolean): PaperPicks =
    rememberSaveable(saver = PaperPicks.Saver) { PaperPicks(if (hasKey) PaperIndex.BOTH else PaperIndex.ARXIV, Papers.DEFAULT_COUNT, 0) }

/**
 * The rows under a Papers order: From, How many and Since (the last two only for a topic, not
 * for one paper named by its DOI or arXiv link), then what the order will do, in plain words.
 */
@Composable
fun PaperOptions(topic: String, picks: PaperPicks, hasKey: Boolean, newest: Boolean, onKey: () -> Unit) {
    val ask = Papers.parse(picks.order(topic, newest))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionRow("From") {
            listOf(PaperIndex.OPENALEX to "OpenAlex", PaperIndex.ARXIV to "arXiv", PaperIndex.BOTH to "Both").forEach { (index, label) ->
                Chip(label, selected = picks.from == index, onClick = { picks.from = index })
            }
        }
        if (!ask.single) {
            OptionRow("How many") {
                listOf(1, 5, 10, 20).forEach { n -> Chip("$n", selected = picks.count == n, onClick = { picks.count = n }) }
            }
            OptionRow("Since") {
                listOf(0 to "Any year", 5 to "5 years", 10 to "10 years", 20 to "20 years").forEach { (years, label) ->
                    Chip(label, selected = picks.sinceYears == years, onClick = { picks.sinceYears = years })
                }
            }
        }
        Text(Papers.describe(ask, hasKey), color = Sea.Muted, fontSize = 12.sp, lineHeight = 17.sp)
        val wantsOpenAlex = ask.doi != null || (ask.arxivId == null && picks.from != PaperIndex.ARXIV)
        if (!hasKey && wantsOpenAlex) {
            Text(
                if (picks.from == PaperIndex.BOTH && ask.doi == null) "OpenAlex is skipped until you add your free key: Settings → Papers."
                else "OpenAlex needs your free key: Settings → Papers.",
                color = Sea.Coral,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Open Settings", onClick = onKey)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionRow(label: String, chips: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Text(label, color = Sea.Faint, fontSize = 12.sp, modifier = Modifier.width(72.dp).padding(top = 10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
    }
}
