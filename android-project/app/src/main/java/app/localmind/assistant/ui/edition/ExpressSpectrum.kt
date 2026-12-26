package app.localmind.assistant.ui.edition

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Spectrum
import app.localmind.assistant.domain.edition.Spread
import app.localmind.assistant.ui.settings.ToggleRow
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SpectrumColors
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.trading.QuietButton

/*
 * (2.14) The spectrum: how the outlets that carried a story lean, by the leanings in your outlet
 * table or a ratings list (the built-in one is AllSides' October 2019 snapshot). Counted here,
 * never judged: every bar has its words and numbers, and says whose ratings it used.
 */

/** The bar: a segment for each leaning with outlets, then the unrated (dashed). */
@Composable
internal fun SpectrumBar(s: Spread, height: Dp = 10.dp, withUnrated: Boolean = true, modifier: Modifier = Modifier) {
    val label = Spectrum.LEANS.mapIndexedNotNull { i, l -> s.counts[i].takeIf { it > 0 }?.let { "${Spectrum.label(l)} $it" } }
        .plus(if (withUnrated && s.unrated > 0) listOf("not rated ${s.unrated}") else emptyList()).joinToString(", ")
    Row(
        modifier.height(height).clip(RoundedCornerShape(height / 2)).semantics { contentDescription = "Leanings: $label" },
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        s.counts.forEachIndexed { i, n ->
            if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxSize().background(SpectrumColors.all[i]))
        }
        if (withUnrated && s.unrated > 0) {
            Box(Modifier.weight(s.unrated.toFloat()).fillMaxSize().border(1.dp, P.BorderStrong, RoundedCornerShape(2.dp)))
        }
    }
}

/** Which of a story's sources to list: all, one side, the center, or the unrated. */
internal enum class LeanFilter(val label: String) { ALL("All"), LEFT("Left"), CENTER("Center"), RIGHT("Right"), UNRATED("Not rated") }

internal fun LeanFilter.keeps(lean: String?): Boolean = when (this) {
    LeanFilter.ALL -> true
    LeanFilter.LEFT -> lean == Spectrum.LEFT || lean == Spectrum.LEAN_LEFT
    LeanFilter.CENTER -> lean == Spectrum.CENTER
    LeanFilter.RIGHT -> lean == Spectrum.RIGHT || lean == Spectrum.LEAN_RIGHT
    LeanFilter.UNRATED -> lean == null
}

/**
 * On a story's page: the bar with each leaning's count, "mostly from one side" when it is, whose
 * ratings these are, and pills that narrow the source list below to one side.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpectrumView(s: Spread, oneSided: String?, credit: String, filter: LeanFilter, onFilter: (LeanFilter) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(SlothShapes.Field).background(P.Card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Leanings of who carried it", color = P.Text, style = SlothType.Body, fontWeight = FontWeight.Medium)
        if (s.rated == 0) {
            Text("None of its ${s.unrated} outlets is rated. Give an outlet its leaning in the outlet table.", color = P.Faint, style = SlothType.Small)
            return@Column
        }
        SpectrumBar(s, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Spectrum.LEANS.forEachIndexed { i, l ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(SpectrumColors.all[i]))
                    Text(" ${Spectrum.label(l)} ${s.counts[i]}", color = P.Muted, style = SlothType.Small)
                }
            }
            if (s.unrated > 0) Text("Not rated ${s.unrated}", color = P.Faint, style = SlothType.Small)
        }
        oneSided?.let { Text(Spectrum.oneSidedLine(s, it), color = P.Text, style = SlothType.Small) }
        if (credit.isNotBlank()) Text(credit + " Ratings use a US left\u2013right scale; most outlets elsewhere aren't rated.", color = P.Faint, style = SlothType.Small)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LeanFilter.values().forEach { f ->
                val n = when (f) {
                    LeanFilter.ALL -> s.rated + s.unrated
                    LeanFilter.LEFT -> s.counts[0] + s.counts[1]
                    LeanFilter.CENTER -> s.counts[2]
                    LeanFilter.RIGHT -> s.counts[3] + s.counts[4]
                    LeanFilter.UNRATED -> s.unrated
                }
                if (n > 0 || f == LeanFilter.ALL) Pill("${f.label} · $n", selected = filter == f, quiet = true, small = true) { onFilter(f) }
            }
        }
    }
}

/** "Seen mostly from one side": the stories that are, each with its side and its bar; a tap opens its page. */
@Composable
internal fun OneSidedPart(items: List<Triple<EdStory, String, Spread>>, onStory: (EdStory) -> Unit, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        SectionHead("Seen mostly from one side", "${items.size}")
        items.forEach { (st, side, s) ->
            Column(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Row)
                    .clickable(role = Role.Button, onClickLabel = "See who carried it") { onStory(st) }.padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SpectrumBar(s, height = 6.dp, withUnrated = false, modifier = Modifier.width(72.dp))
                    Text("  " + if (side == Spectrum.FROM_LEFT) "From the left" else "From the right", color = P.Muted, style = SlothType.Small)
                }
                Text(st.title, color = P.Text, style = SlothType.Body.copy(fontFamily = SERIF), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("By the leanings in your outlet table; the same rule for both sides.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Settings → Spectrum: on or off, when a story counts as one-sided, the ratings in use, and a file to open. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpectrumPage(setup: EditionSetup, builtIn: Spectrum.Book, vm: EditionViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val p = setup.spectrum
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::openRatings) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
        Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            EditorHead("Spectrum", "How the outlets that carried a story lean", onBack = onBack) {}
            ToggleRow("Show the spectrum", "From the leanings in your outlet table; the Express counts them and judges nothing.", p.on) { on -> vm.setSpectrum { it.copy(on = on) } }
            Caption("Mostly one side")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(67 to "2 in 3", 75 to "3 in 4", 80 to "4 in 5").forEach { (v, l) -> Pill(l, selected = p.share == v, quiet = true, small = true) { vm.setSpectrum { it.copy(share = v) } } }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("of at least", color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
                Stepper(p.minRated, 3, 8) { n -> vm.setSpectrum { it.copy(minRated = n) } }
                Text("rated outlets", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(start = 8.dp))
            }
            Text("The same rule for both sides: left and lean left together, or right and lean right.", color = P.Faint, style = SlothType.Small)
            ToggleRow("A part of its own", "Stories seen mostly from one side, after the top stories.", p.part) { on -> vm.setSpectrum { it.copy(part = on) } }

            Caption("Leanings")
            val yours = setup.outlets.count { it.lean in Spectrum.LEANS || it.lean == Spectrum.NONE }
            Text(
                listOfNotNull(
                    p.file?.let { f -> "${f.ratings.size} from \u201c${f.name}\u201d" + listOfNotNull(f.date.ifBlank { null }, f.licence.ifBlank { null }).joinToString(", ").let { if (it.isBlank()) "" else " ($it)" } },
                    if (p.useBuiltIn) builtIn.ratings?.let { "${builtIn.size} from \u201c${it.name}\u201d (${it.licence})" } else null,
                    "$yours set by you"
                ).joinToString(" · ") + ". Yours win, then the file, then the built-in list.",
                color = P.Muted, style = SlothType.Small
            )
            ToggleRow(
                "Use the 2019 snapshot",
                "AllSides Media Bias Ratings\u2122 by AllSides.com, as they stood in October 2019 (CC BY-NC 4.0), for US outlets only: " +
                    "used where neither you nor a file rates an outlet. Off unless you switch it on; many will have changed since.",
                p.useBuiltIn
            ) { on -> vm.setSpectrum { it.copy(builtIn = on, builtInChosen = true) } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton("Open a ratings file") { pick.launch(arrayOf("*/*")) }
                if (p.file != null) QuietButton("Remove the file's ratings", muted = true) { vm.setSpectrum { it.copy(file = null) } }
            }
            Text(
                "CSV or JSON: an outlet column and a leaning column (left, lean left, center, lean right, right, AllSides' own words or " +
                    "numbers 1 to 5), with \u201c# name:\u201d, \u201c# licence:\u201d and \u201c# date:\u201d lines on top if you like; they're kept and shown. " +
                    "Set or change one outlet's leaning in Outlets.",
                color = P.Faint, style = SlothType.Small
            )
        }
    }
}

/** In the outlet table's dialog: its leaning, and what the lists say when it's yours to set. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LeanPicker(lean: String, listed: String?, onLean: (String) -> Unit) {
    Text("Its leaning", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill(if (listed != null) "As listed: $listed" else "As listed: not rated", selected = lean.isEmpty(), quiet = true, small = true) { onLean("") }
        Spectrum.LEANS.forEach { l -> Pill(Spectrum.label(l), selected = lean == l, quiet = true, small = true) { onLean(l) } }
        Pill("Not rated", selected = lean == Spectrum.NONE, quiet = true, small = true) { onLean(Spectrum.NONE) }
    }
}
