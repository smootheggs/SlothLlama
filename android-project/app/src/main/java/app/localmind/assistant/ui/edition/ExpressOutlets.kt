package app.localmind.assistant.ui.edition

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.OutletNote
import app.localmind.assistant.domain.edition.Outlets
import app.localmind.assistant.domain.edition.Packs
import app.localmind.assistant.domain.edition.Roundups
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.Field
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.trading.QuietButton

/*
 * (2.6) The outlet table: where each outlet is from and its language, whether its stories are read
 * in full when the page is free or kept as headlines, what a tap opens, and whether it's left out.
 * The outlets in the paper on the page come first, then everything noted; a search finds the rest.
 */

@Composable
internal fun OutletsPage(setup: EditionSetup, vm: EditionViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val seen by vm.seenOutlets.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    // The outlet open in its dialog ("" with [adding] for a new one).
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val table = Outlets.table(setup)
    // (2.14) What the ratings lists say of an outlet, for its row and its dialog.
    val file by vm.fileRatings.collectAsStateWithLifecycle()
    fun listed(name: String): String? = file.of(name) ?: if (setup.spectrum.builtIn) vm.builtInRatings.of(name) else null
    val q = Packs.fold(query)
    fun matches(name: String) = q.isEmpty() || Packs.fold(name).contains(q)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
        Column(Modifier.widthIn(max = 720.dp)) {
            EditorHead("Outlets", "Where each is from, and how its stories are read", onBack = onBack) {}
            Field("Find an outlet", query, "Reuters, Le Monde…") { query = it.take(60) }
            val inPaper = seen.filter(::matches)
            if (inPaper.isNotEmpty()) {
                Caption("In the paper on the page")
                inPaper.forEach { name -> OutletRow(name, Outlets.of(setup, name), setup, listed(name)) { editing = name } }
            }
            val seenKeys = seen.map(Outlets::key).toSet()
            val rest = table.filter { Outlets.key(it.name) !in seenKeys && matches(it.name) }
            Caption(if (inPaper.isEmpty()) "Outlets" else "Others noted")
            rest.take(SHOWN_OUTLETS).forEach { n -> OutletRow(n.name, n, setup, listed(n.name)) { editing = n.name } }
            if (rest.size > SHOWN_OUTLETS) Text("${rest.size - SHOWN_OUTLETS} more: search to find them.", color = P.Faint, style = SlothType.Small)
            Row(Modifier.padding(top = 6.dp)) { QuietButton("+ Note an outlet") { adding = true } }
            Text(
                "Names as the paper prints them. Country and language come built in for well-known outlets and are yours to change; " +
                    "they're never a rating. \u201cWhen free\u201d never gets round a paywall: a story that isn't free stays a headline and a link.",
                color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp)
            )
        }
    }

    val name = editing ?: if (adding) "" else null
    if (name != null) {
        OutletDialog(
            name = name,
            note = if (name.isBlank()) null else Outlets.of(setup, name),
            tapClean = name.isBlank() || Outlets.tapsClean(setup, name),
            muted = name.isNotBlank() && Outlets.muted(setup, name),
            listed = if (name.isBlank()) null else listed(name)?.let(app.localmind.assistant.domain.edition.Spectrum::label),
            onDone = { note, tap, mute ->
                vm.saveOutlet(note, tap, mute)
                editing = null
                adding = false
            },
            onDismiss = {
                editing = null
                adding = false
            }
        )
    }
}

private const val SHOWN_OUTLETS = 150

@Composable
private fun OutletRow(name: String, note: OutletNote?, setup: EditionSetup, listed: String?, onClick: () -> Unit) {
    val mine = note?.lean.orEmpty()
    val lean = when {
        !setup.spectrum.on -> null
        mine == app.localmind.assistant.domain.edition.Spectrum.NONE -> "not rated (yours)"
        mine.isNotEmpty() -> app.localmind.assistant.domain.edition.Spectrum.label(mine).lowercase() + " (yours)"
        listed != null -> app.localmind.assistant.domain.edition.Spectrum.label(listed).lowercase()
        else -> null
    }
    val flags = listOfNotNull(
        lean,
        if (!Outlets.tapsClean(setup, name)) "opens the page" else null,
        if (Outlets.muted(setup, name)) "left out" else null
    )
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClickLabel = "Change what's noted", onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, color = if (Outlets.muted(setup, name)) P.Faint else P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (listOf(Outlets.line(note)) + flags).joinToString(" · "),
                color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutletDialog(
    name: String,
    note: OutletNote?,
    tapClean: Boolean,
    muted: Boolean,
    listed: String?,
    onDone: (OutletNote, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by rememberSaveable { mutableStateOf(name) }
    var country by rememberSaveable { mutableStateOf(note?.country.orEmpty()) }
    var lang by rememberSaveable { mutableStateOf(note?.lang.orEmpty()) }
    var read by rememberSaveable { mutableStateOf(note?.read ?: Outlets.FREE) }
    var clean by rememberSaveable { mutableStateOf(tapClean) }
    var out by rememberSaveable { mutableStateOf(muted) }
    var remark by rememberSaveable { mutableStateOf(note?.note.orEmpty()) }
    var lean by rememberSaveable { mutableStateOf(note?.lean.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Card,
        title = { Text(name.ifBlank { "Note an outlet" }, color = P.Text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (name.isBlank()) Field("Name, as the paper prints it", newName, "Hong Kong Free Press") { newName = it.take(60) }
                Field("Country", country, "United Kingdom") { country = it.take(40) }
                Field("Language", lang, "en, de, zh…") { lang = it.take(20) }
                Text("Its stories", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Read in full when free", selected = read == Outlets.FREE, quiet = true, small = true) { read = Outlets.FREE }
                    Pill("Headline only", selected = read == Outlets.HEADLINE, quiet = true, small = true) { read = Outlets.HEADLINE }
                }
                Text("A tap opens", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("The clean copy", selected = clean, quiet = true, small = true) { clean = true }
                    Pill("The page", selected = !clean, quiet = true, small = true) { clean = false }
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Leave it out", color = P.Text, style = SlothType.Body)
                        Text("Of every section", color = P.Faint, style = SlothType.Small)
                    }
                    OnSwitch(out, "Leave it out of every section") { out = it }
                }
                // (2.14) Its leaning for the spectrum: as the ratings list says, or yours.
                LeanPicker(lean, listed) { lean = it }
                Field("Your note", remark, "Why you trust it, or don't") { remark = it.take(120) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = newName.isNotBlank(),
                onClick = { onDone(OutletNote(newName.trim(), country.trim(), lang.trim(), read, remark.trim(), lean), clean, out) }
            ) { Text("Done", color = P.Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = P.Muted) } }
    )
}

/**
 * (2.6) The markets strip: which of SlothDesk's price series it shows, in order. Tap one on the
 * strip to take it off; tap one below to add it at the end.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StripPage(setup: EditionSetup, vm: EditionViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val series by vm.series.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
        Column(Modifier.widthIn(max = 720.dp)) {
            EditorHead("Markets strip", "SlothDesk's prices, in the order shown", onBack = onBack) {}
            Caption("On the strip")
            if (setup.strip.isEmpty()) Text("Nothing: the strip is hidden.", color = P.Faint, style = SlothType.Small)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                setup.strip.forEachIndexed { i, n ->
                    Pill("${i + 1}  ${Editions.stripLabel(n)}  ×", selected = true, quiet = true, small = true) { vm.setStrip(setup.strip - n) }
                }
            }
            Caption("Add")
            val more = series.filter { it !in setup.strip }
            when {
                series.isEmpty() -> Text("SlothDesk has no prices yet: fetch them from the Desk first.", color = P.Faint, style = SlothType.Small)
                more.isEmpty() -> Text("Every series is on the strip.", color = P.Faint, style = SlothType.Small)
                else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    more.forEach { n ->
                        Pill("+ ${Editions.stripLabel(n)}", selected = false, small = true) {
                            if (setup.strip.size < Editions.MAX_STRIP) vm.setStrip(setup.strip + n)
                        }
                    }
                }
            }
            Text(
                "Up to ${Editions.MAX_STRIP}. These are SlothDesk's daily closes, with the move since the close before; " +
                    "add a series to the Desk's prices order to see it here.",
                color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 10.dp)
            )
            if (setup.strip != Editions.DEFAULT_STRIP) {
                Row(Modifier.padding(top = 6.dp)) { QuietButton("Back to the usual four", muted = true) { vm.setStrip(Editions.DEFAULT_STRIP) } }
            }
        }
    }
}

/**
 * (2.11) Round-ups: whether a headline that gathers several stories is left out (as the Lobster
 * sifts, and folded away in papers printed before) or kept and marked; the words that mark one,
 * built-in (each can be switched off) and yours; and a field to try a headline against them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoundupsPage(setup: EditionSetup, vm: EditionViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var trying by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
        Column(Modifier.widthIn(max = 720.dp)) {
            EditorHead("Round-ups", "Headlines that gather several stories", onBack = onBack) {}
            Text(
                "A round-up (\u201cThe week in review: \u2026\u201d, \u201cYour Friday briefing\u201d, \u201cRevue de presse\u201d) can carry a " +
                    "section's word for one of its stories while the rest are about other things. It's found by its headline: one of " +
                    "these words, or two semicolons or more.",
                color = P.Faint, style = SlothType.Small
            )
            Caption("Round-ups")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Leave out", selected = setup.roundups == Roundups.OUT, quiet = true, small = true) { vm.setRoundups(Roundups.OUT) }
                Pill("Keep, marked", selected = setup.roundups == Roundups.KEEP, quiet = true, small = true) { vm.setRoundups(Roundups.KEEP) }
            }
            Text(
                if (setup.roundups == Roundups.OUT) {
                    "Left out by the Lobster (1.28 or newer) and listed under the section with why; in a paper printed before, folded away."
                } else {
                    "Kept where they come, marked \u201cRound-up of several stories\u201d, never joined with other stories or summarised."
                },
                color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp)
            )

            Caption("Try a headline")
            Field("Headline", trying, "The week in review: \u2026") { trying = it.take(300) }
            if (trying.isNotBlank()) {
                val hit = Roundups.find(trying, Roundups.words(setup))
                Text(
                    if (hit == null) "One story: none of the words." else "A round-up: $hit",
                    color = if (hit == null) P.Muted else P.Accent, style = SlothType.Small, modifier = Modifier.padding(top = 4.dp)
                )
            }

            WordChips("Your words", "a phrase from a round-up's headline", setup.roundupAdded) { vm.setRoundupAdded(it) }

            Caption("Built in · tap one to switch it off or on")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Roundups.BUILT_IN.forEach { w ->
                    val on = w !in setup.roundupOff
                    Pill(w, selected = on, quiet = true, small = true) { vm.toggleRoundupWord(w) }
                }
            }
            if (setup.roundupOff.isNotEmpty()) {
                Row(Modifier.padding(top = 6.dp)) {
                    QuietButton("Switch every built-in word on", muted = true) { setup.roundupOff.forEach(vm::toggleRoundupWord) }
                }
            }
        }
    }
}
