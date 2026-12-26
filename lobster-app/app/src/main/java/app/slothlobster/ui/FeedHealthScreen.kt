package app.slothlobster.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.slothlobster.core.Saved
import app.slothlobster.jobs.FeedHealth
import app.slothlobster.web.Web

/**
 * (1.40) Feed health: the paper's feeds the Lobster has set aside, each with why in a sentence and
 * its last two weeks as a strip; feeds not answering; and the healthy ones under one line. You
 * can read one now, or let one back in (which starts its record again). A feed is added or
 * removed in SlothLlama's sources; here it's only watched. Side by side on a wide screen.
 */
@Composable
fun FeedHealthScreen(
    saved: Saved,
    now: Long,
    test: Pair<String, String?>?,
    onTest: (String) -> Unit,
    onRelease: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = saved.feedLog.keys.map { url ->
        val log = saved.feedLog[url].orEmpty()
        Row3(url, log, FeedHealth.assess(url, log, now), saved.feedAside[url])
    }
    val aside = rows.filter { it.aside != null }.sortedByDescending { it.aside?.since ?: 0L }
    val failing = rows.filter { it.aside == null && it.health.failing }
    val healthy = rows.filter { it.aside == null && !it.health.failing }.sortedBy { Web.site(it.url) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var showHealthy by rememberSaveable { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        ScreenHeader("Feed health", subtitle = "From the last 14 days of fetches", onBack = onBack)
        if (rows.isEmpty()) {
            Text(
                "Nothing yet: the paper's feeds are watched from its next edition.",
                style = LobsterType.Body, color = Sea.Muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
            )
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 840.dp
            val list = @Composable { m: Modifier ->
                Column(m.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (aside.isNotEmpty()) SectionLabel("Set aside · ${aside.size}")
                    aside.forEach { r ->
                        if (wide) PickRow(r, r.url == chosen) { chosen = r.url }
                        else FeedCard(r, now, test, onTest, onRelease)
                    }
                    if (failing.isNotEmpty()) SectionLabel("Not answering · ${failing.size}", Modifier.padding(top = 8.dp))
                    failing.forEach { r ->
                        if (wide) PickRow(r, r.url == chosen) { chosen = r.url }
                        else FeedCard(r, now, test, onTest, onRelease)
                    }
                    SectionLabel("Healthy · ${healthy.size}", Modifier.padding(top = 8.dp))
                    if (!showHealthy) {
                        Text(
                            if (healthy.isEmpty()) "None yet." else "Read cleanly lately. Show them",
                            style = LobsterType.Small, color = if (healthy.isEmpty()) Sea.Faint else Sea.Coral,
                            modifier = Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, enabled = healthy.isNotEmpty()) { showHealthy = true }.padding(vertical = 12.dp)
                        )
                    } else healthy.forEach { r ->
                        if (wide) PickRow(r, r.url == chosen) { chosen = r.url }
                        else ListRow(Web.site(r.url), "${r.health.latest} stories last time · usually ${r.health.usual}", divider = false)
                    }
                    Text(
                        "Feeds are added and removed in SlothLlama's sources. A feed set aside is still read, so it can show it's well, but brings nothing into the paper.",
                        style = LobsterType.Small, color = Sea.Faint, modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    list(Modifier.width(360.dp).fillMaxHeight())
                    Box(Modifier.width(1.dp).fillMaxHeight().background(Sea.Divider))
                    val r = rows.firstOrNull { it.url == chosen } ?: aside.firstOrNull() ?: failing.firstOrNull() ?: rows.firstOrNull()
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                        if (r != null) Detail(r, now, test, onTest, onRelease)
                    }
                }
            } else list(Modifier.fillMaxSize())
        }
    }
}

private class Row3(val url: String, val log: List<FeedHealth.Fetch>, val health: FeedHealth.Health, val aside: FeedHealth.Aside?)

private fun label(r: Row3): String = when (r.aside?.why) {
    FeedHealth.Why.MOVED -> "Moved"
    FeedHealth.Why.SPIKED -> "Spike"
    FeedHealth.Why.MARKED -> "Markers"
    null -> if (r.health.failing) "Not answering" else "Healthy"
}

private fun why(r: Row3): String {
    val a = r.aside ?: return if (r.health.failing) "${r.health.failures} of the last ${r.health.fetches} fetches failed." else "${r.health.latest} stories last time; usually ${r.health.usual}."
    return when (a.why) {
        FeedHealth.Why.MOVED -> "${a.detail}, not where its earlier fetches ended."
        FeedHealth.Why.SPIKED -> "${a.detail}. It comes back by itself after ${FeedHealth.CLEAN_TO_RELEASE} clean reads (${a.clean} so far)."
        FeedHealth.Why.MARKED -> "${a.detail}: text written to steer an AI, which no news story carries."
    }
}


@Composable
private fun PickRow(r: Row3, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SharedLook.CornerCard).background(Sea.Card)
            .border(1.dp, if (on) Sea.Coral else Sea.Border, SharedLook.CornerCard)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(Web.site(r.url), style = LobsterType.Body, color = Sea.Text, modifier = Modifier.weight(1f), maxLines = 1)
        Pill(label(r), hot = r.aside != null)
    }
}

@Composable
private fun FeedCard(r: Row3, now: Long, test: Pair<String, String?>?, onTest: (String) -> Unit, onRelease: (String) -> Unit) {
    Panel {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Web.site(r.url), style = LobsterType.Heading, color = Sea.Text, modifier = Modifier.weight(1f), maxLines = 1)
                Pill(label(r), hot = r.aside != null)
            }
            Text(why(r), style = LobsterType.Body, color = Sea.Muted)
            Strip(r.log, now)
            Actions(r, test, onTest, onRelease)
        }
    }
}

@Composable
private fun Detail(r: Row3, now: Long, test: Pair<String, String?>?, onTest: (String) -> Unit, onRelease: (String) -> Unit) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Web.site(r.url), style = LobsterType.Title, color = Sea.Text, modifier = Modifier.weight(1f))
            Pill(label(r), hot = r.aside != null)
        }
        Text(r.url.take(200), style = LobsterType.Small, color = Sea.Faint)
        Text(why(r), style = LobsterType.Body, color = Sea.Muted)
        SectionLabel("Two weeks")
        Strip(r.log, now)
        SectionLabel("Usually")
        Text(
            "${r.health.usual} stories a fetch · ${r.health.fetches} fetches, ${r.health.failures} failed" +
                (r.log.lastOrNull { it.ok && it.host.isNotBlank() }?.let { " · ends at ${it.host}" } ?: ""),
            style = LobsterType.Body, color = Sea.Text
        )
        Actions(r, test, onTest, onRelease)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(r: Row3, test: Pair<String, String?>?, onTest: (String) -> Unit, onRelease: (String) -> Unit) {
    val mine = test?.takeIf { it.first == r.url }
    val testing = mine != null && mine.second == null
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton(if (testing) "Reading…" else "Test now", onClick = { onTest(r.url) }, enabled = !testing)
        // (1.42) A security quarantine says what you're accepting: the new site, or text that tried
        // to steer an AI. A spike only needs letting back in.
        when (r.aside?.why) {
            FeedHealth.Why.MOVED -> GhostButton("Accept the new site: ${newSite(r)}", onClick = { onRelease(r.url) })
            FeedHealth.Why.MARKED -> GhostButton("Clear the warning and resume", onClick = { onRelease(r.url) })
            FeedHealth.Why.SPIKED -> GhostButton("Let it back in", onClick = { onRelease(r.url) })
            null -> Unit
        }
    }
    mine?.second?.let { Text(it, style = LobsterType.Small, color = Sea.Muted) }
}

/** (1.42) Where a moved feed now goes: where its last fetch ended, or where its stories now link. */
private fun newSite(r: Row3): String {
    val last = r.log.lastOrNull { it.ok }
    val host = last?.host.orEmpty()
    return (if (last != null && last.linkTop.isNotBlank() && r.aside?.detail?.contains(last.linkTop) == true) last.linkTop else host).ifBlank { "unknown" }.take(60)
}

/** The last 14 days, a cell each: read, failed, or not fetched (oldest on the left). */
@Composable
private fun Strip(log: List<FeedHealth.Fetch>, now: Long) {
    val dayMs = 24L * 60 * 60 * 1000
    val days = (13 downTo 0).map { back ->
        val from = now - (back + 1) * dayMs
        val that = log.filter { it.at in from until from + dayMs }
        when {
            that.isEmpty() -> 0
            that.any { it.ok } && that.none { !it.ok } -> 1
            that.any { it.ok } -> 2
            else -> 3
        }
    }
    val read = days.count { it == 1 || it == 2 }
    val failed = days.count { it == 3 || it == 2 }
    Row(
        Modifier.semantics { contentDescription = "Last two weeks: read on $read days, failures on $failed days" },
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        days.forEach { d ->
            Box(
                Modifier.size(width = 14.dp, height = 18.dp).clip(SharedLook.CornerRow).background(
                    when (d) {
                        1 -> Sea.Coral.copy(alpha = 0.45f)
                        2 -> Sea.Coral.copy(alpha = 0.2f)
                        3 -> Sea.Danger.copy(alpha = 0.7f)
                        else -> Sea.Raised
                    }
                )
            )
        }
    }
    Text("Read · some failed · failed · not fetched, oldest first", style = LobsterType.Small, color = Sea.Faint)
}
