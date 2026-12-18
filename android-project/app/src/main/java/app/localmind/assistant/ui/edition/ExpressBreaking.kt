package app.localmind.assistant.ui.edition

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.edition.Breaking
import app.localmind.assistant.domain.edition.BreakingKept
import app.localmind.assistant.domain.edition.BreakingPlan
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Timing
import app.localmind.assistant.ui.settings.ToggleRow
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.Pill
import java.time.ZoneId

/*
 * (2.12) Breaking headlines between papers, and when a paper is ready: the banner at the top of the
 * paper, and their settings.
 */

/**
 * The newest breaking story not dismissed: when it broke and how many outlets carried it, its
 * headline, and Read it here (when its clean copy came), Coverage (its own page, its outlets) and
 * Dismiss. The story still goes into the next paper if it's a top story then.
 */
@Composable
internal fun BreakingBanner(
    kept: BreakingKept,
    onRead: (() -> Unit)?,
    onCoverage: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val b = kept.out
    Column(
        modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp).clip(RoundedCornerShape(12.dp))
            .border(1.dp, P.Warning, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(Breaking.kicker(b, ZoneId.systemDefault()), color = P.Warning, style = SlothType.Small, fontWeight = FontWeight.Medium)
        Text(b.story.title, color = P.Text, style = SlothType.Heading.copy(fontFamily = SERIF, fontWeight = FontWeight.Normal))
        if (b.story.outlet.isNotBlank()) Text(b.story.outlet, color = P.Faint, style = SlothType.Small)
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onRead != null) BannerAction("Read it here", onRead)
            BannerAction("Coverage  ›", onCoverage)
            Box(Modifier.weight(1f))
            BannerAction("Dismiss", onDismiss, quiet = true)
        }
    }
}

@Composable
private fun BannerAction(label: String, onClick: () -> Unit, quiet: Boolean = false) {
    Text(
        label, color = if (quiet) P.Muted else P.Accent, style = SlothType.Small,
        modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp)
    )
}

/** Settings: ready by the time, with how long the last papers took and when the next one starts. */
@Composable
internal fun ReadyByTime(setup: EditionSetup, took: List<Long>, onEarly: (Boolean) -> Unit) {
    val plan = setup.plan
    val first = plan.times.minByOrNull { it.h * 60 + it.m }
    ToggleRow(
        "Ready by the time",
        "The Lobster starts early by how long your last papers took, so " +
            (first?.let { "${Editions.label(it.name)} is there at %02d:%02d.".format(it.h, it.m) } ?: "each paper is there at its time."),
        plan.early, onEarly
    )
    val usual = Timing.usualMinutes(took)
    val minutes = took.filter { it > 0 }.map { ((it + 30_000) / 60_000).toInt().coerceAtLeast(1) }
    val line = when {
        usual == null -> "Needs SlothLobster 1.29. Until a paper says how long it took, it starts ten minutes early."
        else -> {
            val span = if (minutes.min() == minutes.max()) "${minutes.min()} min" else "${minutes.min()} to ${minutes.max()} min"
            val lead = (usual + 2).coerceAtMost(30)
            "Last ${minutes.size} papers: $span" + (first?.takeIf { plan.early }?.let { t ->
                val start = (t.h * 60 + t.m - lead).coerceAtLeast(0)
                " · starts about %02d:%02d · never more than 30 min early".format(start / 60, start % 60)
            } ?: "")
        }
    }
    Text(line, color = P.Faint, style = SlothType.Small)
    Text(
        "Summaries are written as soon as a paper arrives while the tablet charges: on the charger overnight, they're ready when you read.",
        color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 4.dp)
    )
}

/** Settings: breaking headlines between papers. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BreakingSettings(setup: EditionSetup, lobsterReads: Boolean, onChange: ((BreakingPlan) -> BreakingPlan) -> Unit) {
    val b = setup.plan.breaking
    ToggleRow(
        "Look between papers",
        "The Lobster reads Google News's top stories for your paper's language and its corners', and searches for the newest few " +
            "to count who carries them." + if (!lobsterReads) " Needs SlothLobster 1.29." else "",
        b.on
    ) { on -> onChange { it.copy(on = on) } }
    if (!b.on) return
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Breaking when", color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
            Stepper(b.outlets, 3, 10) { n -> onChange { it.copy(outlets = n) } }
            Text("outlets", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(start = 8.dp))
        }
        Choice("carry it within", Breaking.WITHIN.map { it to if (it % 60 == 0) "${it / 60} h" else "$it min" }, b.withinMin) { v -> onChange { it.copy(withinMin = v) } }
        Choice("Look every", Breaking.EVERY.map { it to if (it == 60) "1 h" else "$it min" }, b.everyMin) { v -> onChange { it.copy(everyMin = v) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("About", color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
            Pill("Anything", selected = b.about == Breaking.ANY, quiet = true, small = true) { onChange { it.copy(about = Breaking.ANY) } }
            Pill("Your sections", selected = b.about == Breaking.SECTIONS, quiet = true, small = true) { onChange { it.copy(about = Breaking.SECTIONS) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Notify", color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
            Pill("Yes", selected = b.notify, quiet = true, small = true) { onChange { it.copy(notify = true) } }
            Pill("Only in the paper", selected = !b.notify, quiet = true, small = true) { onChange { it.copy(notify = false) } }
        }
        if (b.notify) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Quiet from", color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
                Stepper(b.quietFrom / 60, 0, 23) { h -> onChange { it.copy(quietFrom = h * 60) } }
                Text("to", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(horizontal = 8.dp))
                Stepper(b.quietTo / 60, 0, 23) { h -> onChange { it.copy(quietTo = h * 60) } }
            }
            Text(
                if (b.quietFrom == b.quietTo) "Never quiet." else "%02d:00 to %02d:00: no notice, still in the paper.".format(b.quietFrom / 60, b.quietTo / 60),
                color = P.Faint, style = SlothType.Small
            )
        }
        Text(
            "A story you've dismissed stays dismissed; one that's still big goes into the next paper as a top story. " +
                "Muted words, outlets left out and round-ups count here too.",
            color = P.Faint, style = SlothType.Small
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choice(label: String, options: List<Pair<Int, String>>, value: Int, onPick: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (v, l) -> Pill(l, selected = value == v, quiet = true, small = true) { onPick(v) } }
        }
    }
}
