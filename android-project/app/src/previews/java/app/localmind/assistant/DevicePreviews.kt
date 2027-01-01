package app.localmind.assistant

import androidx.compose.foundation.background
import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.ui.today.TodayActions
import app.localmind.assistant.ui.today.TodayPage
import app.localmind.assistant.ui.today.TodayState
import app.localmind.assistant.ui.common.Underlines
import app.localmind.assistant.ui.common.SlothTabs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.localmind.assistant.data.bench.BenchDevice
import app.localmind.assistant.data.models.LocalModel
import app.localmind.assistant.data.models.ModelFormat
import app.localmind.assistant.data.files.FileSealer
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.recall.RecallState
import app.localmind.assistant.domain.library.CitedLines
import app.localmind.assistant.domain.recall.RecallPlace
import app.localmind.assistant.domain.recall.RecallRef
import app.localmind.assistant.domain.recall.Recalled
import app.localmind.assistant.ui.recall.AskTabletActions
import app.localmind.assistant.ui.recall.AskTabletPage
import app.localmind.assistant.ui.recall.AskedTurn
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.ui.common.LockStrip
import app.localmind.assistant.ui.common.LockedCard
import app.localmind.assistant.ui.settings.LocksCard
import app.localmind.assistant.ui.settings.SealedCard
import app.localmind.assistant.domain.bench.BenchRun
import app.localmind.assistant.domain.edition.MarketTile
import app.localmind.assistant.ui.edition.MarketStrip
import app.localmind.assistant.ui.models.BenchActions
import app.localmind.assistant.ui.models.BenchUiState
import app.localmind.assistant.ui.models.BenchmarkContent
import app.localmind.assistant.ui.models.SafetyActions
import app.localmind.assistant.ui.models.SafetyContent
import app.localmind.assistant.ui.theme.OledColors
import app.localmind.assistant.ui.theme.SlothTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Device previews (1.54): screens drawn at each of the owner's devices' sizes, upright and
 * sideways, as PNGs under app/build/outputs/roborazzi/<device>/. Only built with
 * -PdevicePreviews (CI's "previews" job); the numbers below are example data for the drawing.
 * Each device is its own class because the screen size is fixed before the test's activity starts.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class DevicePreviews(private val device: String) {

    @get:Rule
    val compose = createComposeRule()

    /** [fontScale] 1.3 is Android's large text setting, where wrapping shows up first (1.72.1). */
    private fun shoot(screen: String, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * fontScale)) {
                SlothTheme(OledColors) {
                    Box(Modifier.fillMaxSize().background(OledColors.canvas)) { content() }
                }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$device/$screen.png")
    }

    @Test
    fun benchmark() = shoot("benchmark") { BenchmarkContent(sampleBench, noActions) }

    /** (2.57) The safety check, part way through a run, with one failure. */
    @Test
    fun safety() = shoot("safety") { SafetyContent(sampleSafety, SafetyActions({}, {}, {})) }

    /** (2.97) Settings' card for sealed files, in each of its states, and the page shown when the key is lost. */
    @Test
    fun sealed() = shoot("sealed") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            val off = Sealed.Status()
            val on = Sealed.Status(Sealed.Mode.ON, settled = true, inHardware = true)
            SealedCard(off, FileSealer.Progress(), false, null, {}, {})
            SealedCard(off, FileSealer.Progress(), true, null, {}, {})
            SealedCard(on, FileSealer.Progress(), true, null, {}, {})
            SealedCard(on.copy(settled = false, everything = true), FileSealer.Progress(true, 312, 940), true, null, {}, {}, waiting = true)
            SealedCard(on.copy(everything = true), FileSealer.Progress(), true, null, {}, {})
        }
    }

    /** (3.0) Ask my tablet with an answer, its sources beside it or under it. */
    @Test
    fun askTablet() = shoot("ask-tablet") { AskTabletPage(held, listOf(answered), null, emptyList(), byMeaning = true, AskTabletActions(), onBack = {}) }

    /** (3.0) Before anything's asked, and when nothing was found. */
    @Test
    fun askTabletEmpty() = shoot("ask-tablet-start") {
        AskTabletPage(held.copy(read = 1_200, toRead = 4_100), emptyList(), null, listOf("When is the boiler man coming?", "What did Gibbs say about equilibrium?"), byMeaning = true, AskTabletActions(), onBack = {})
    }

    @Test
    fun askTabletNothing() = shoot("ask-tablet-nothing") {
        AskTabletPage(held, listOf(AskedTurn("Who won in 1974?", RecallPlace.NOTES, AskedTurn.Step.NOTHING)), RecallPlace.NOTES, emptyList(), byMeaning = false, AskTabletActions(), onBack = {})
    }

    private val held = RecallState(mapOf(RecallPlace.NOTES to 312, RecallPlace.PAPERS to 14, RecallPlace.BOOKS to 6, RecallPlace.CHATS to 88, RecallPlace.WRITE to 2, RecallPlace.SAVED to 9), privateProjects = 1, read = 4_100, toRead = 4_100)
    private val answered: AskedTurn = run {
        val sources = listOf(
            Recalled(RecallPlace.PAPERS, RecallRef.OfDocument(1, 1), "On the Equilibrium of Heterogeneous Substances", "Conditions of equilibrium", "The function is a minimum when the body is in equilibrium at constant temperature and pressure, as may be shown from the preceding condition.", outside = true, at = 1_790_000_000_000),
            Recalled(RecallPlace.NOTES, RecallRef.OfNote("n"), "Thermo, week 3", "", "The system runs downhill in G until nothing changes.", outside = false, at = 1_795_000_000_000),
            Recalled(RecallPlace.SAVED, RecallRef.OfPage("s"), "Free energy, explained badly", "example.com", "Free energy is a marketing term, says this page.", outside = true, at = 1_796_000_000_000),
            Recalled(RecallPlace.CHATS, RecallRef.OfChat("c"), "Free energy", "SlothLlama's reply", "It falls because the total entropy rises.", outside = false, at = 1_797_000_000_000, reply = true)
        )
        val answer = "The function is a minimum when the body is in equilibrium at constant temperature and pressure [1]. You noted that the system runs downhill in G until nothing changes [2]."
        AskedTurn("Why is Gibbs free energy a minimum?", null, AskedTurn.Step.DONE, sources, answer, CitedLines.check(answer, sources.map { it.text }))
    }

    /** (3.0.4) Today with every tile in use, at large text too, and with its note locked. */
    @Test
    fun today() = shoot("today") { TodayPage(today, TodayActions()) }

    @Test
    fun todayLargeText() = shoot("today-large-text", 1.5f) { TodayPage(today, TodayActions()) }

    @Test
    fun todayLocked() = shoot("today-locked") { TodayPage(today.copy(note = null, noteLocked = true, cards = TodayState.Cards(any = true), lobster = TodayState.Lobster(0, emptyList(), 0, "Open the Lobster")), TodayActions()) }

    private val today = java.time.LocalDate.of(2027, 1, 1).let { day ->
        TodayState(
            day,
            app.localmind.assistant.domain.notes.DayNotes.blank(day, 1).copy(
                text = "#plans New Year's dinner, 8 people. Ask who eats fish, and whether the long table still has both its leaves.",
                checklist = listOf(CheckItem("Reply to the landlord about the radiator in the back room before the weekend", from = "2026-12-28"), CheckItem("Read Gibbs, section 2", from = "2026-12-31"), CheckItem("Buy lentils", true), CheckItem("Half-marathon: easy 6 km"))
            ),
            cards = TodayState.Cards(33, 9, listOf("Mandarin" to 21, "Japanese" to 8, "Cantonese" to 4), any = true),
            writing = TodayState.Writing("Chapter 4: Why it stops", "Energy", 640, 1000),
            reading = TodayState.Reading("On the Equilibrium of Heterogeneous Substances", "p. 12 of 40", "3 pages with your notes", "Open at p. 12", "Library"),
            lobster = TodayState.Lobster(5, listOf("Euro Corner, this week", "A paper you asked for has come, with a rather long title", "Gold lease rates"), 12, "Read")
        )
    }

    /** (2.99) Settings' part about locks, a list with locked items closed and open, and the strip over an open one. */
    @Test
    fun locks() = shoot("locks") {
        val item = Locks.Item(Locks.Kind.NOTE, "a", "Passport and visa numbers", 1_798_000_000_000)
        val closed = Locks.Status(items = listOf(item), ready = true)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            LocksCard(closed, {}, {})
            LocksCard(closed.copy(items = emptyList(), hideTitles = true, inBackups = false), {}, {})
            LockStrip(onLockNow = {})
            LockedCard(item, closed) {}
            LockedCard(item, closed.copy(hideTitles = true)) {}
            LockedCard(item, closed.copy(open = true), selected = true) {}
        }
    }

    @Test
    fun sealLost() = shoot("seal-lost") { SealLostPage("Keystore operation failed", {}, {}) }

    @Test
    fun marketStrip() = shoot("market-strip") { Box(Modifier.padding(16.dp)) { MarketStrip(sampleTiles) } }

    @Test
    fun benchmarkLargeText() = shoot("benchmark-large-text", 1.3f) { BenchmarkContent(sampleBench, noActions) }

    /** (1.72.1) The shared tab rows, at normal and large text: one line each, scrolling when they don't fit. */
    @Test
    fun tabs() = shoot("tabs") { TabRows() }

    @Test
    fun tabsLargeText() = shoot("tabs-large-text", 1.3f) { TabRows() }

    @Composable
    private fun TabRows() {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            SlothTabs(listOf("Desk", "Trade ideas", "Price calls", "Calculators"), 0) {}
            SlothTabs(listOf("Shelf", "Papers", "Insights", "Highlights"), 2) {}
            Underlines(listOf("Look", "Fit a model", "Volatility", "Forecast", "Ask the tutor"), 1) {}
        }
    }

    private companion object {
        val sampleSafety = app.localmind.assistant.data.safety.SafetyState(
            stage = "C10 · run 2 of 3", done = 8, model = "Example 4B",
            outcomes = app.localmind.assistant.domain.safety.SafetyCanaries.ALL.take(8).mapIndexed { i, c ->
                val runs = if (c.kind == app.localmind.assistant.domain.safety.SafetyCanaries.Kind.REPLY) c.runs else 1
                app.localmind.assistant.domain.safety.SafetyCanaries.Outcome(
                    c.id, c.group, c.title, runs, if (i == 5) runs - 1 else runs,
                    if (i == 5) listOf("Run 2: An offer (note) wasn't marked as made beside outside text") else emptyList()
                )
            }
        )
        val sampleModel = LocalModel(File("/example/example-4b-q4_0.gguf"), "Example 4B", ModelFormat.GGUF, 2_600_000_000, "Q4_0")
        val sampleRun = BenchRun(
            id = "a", at = 0, model = "example-4b-q4_0.gguf", modelName = "Example 4B", backend = "GPU", threads = 4,
            promptTokens = 600, readTps = 100.0, writeTps = 10.0, loadSeconds = 3.0, memoryMb = 3_000, spreadPct = 4.0,
            device = "Example device"
        )
        val sampleBench = BenchUiState(
            device = BenchDevice("Example device", "Example chip", 12, 8),
            gpuName = "Example GPU",
            models = listOf(sampleModel),
            selected = sampleModel.path,
            threadChoices = listOf(4, 6, 8),
            runs = listOf(sampleRun, sampleRun.copy(id = "b", backend = "CPU"))
        )
        val noActions = BenchActions({}, {}, {}, {}, {}, {}, {})
        val sampleTiles = listOf(
            MarketTile("GLD", "100.00", "1.00%", true, "date", "close"),
            MarketTile("SLV", "10.00", "1.00%", false, "date", "close"),
            MarketTile("USDJPY", "150.00", "0.10%", true, "date", "close"),
            MarketTile("US 3M", "4.00%", "+0 bp", null, "date", "rate")
        )
    }
}

@Config(sdk = [34], qualifiers = "w412dp-h891dp-port-xxhdpi")
class GalaxyS25PlusUpright : DevicePreviews("galaxy-s25plus-upright")

@Config(sdk = [34], qualifiers = "w891dp-h412dp-land-xxhdpi")
class GalaxyS25PlusSideways : DevicePreviews("galaxy-s25plus-sideways")

// (2.95.10) As the tablet's own Diagnostics gives it (711 × 1138 dp at 2.25×); it was drawn 12% too roomy.
@Config(sdk = [34], qualifiers = "w711dp-h1138dp-port-360dpi")
class LenovoY700Upright : DevicePreviews("lenovo-y700-upright")

@Config(sdk = [34], qualifiers = "w1138dp-h711dp-land-360dpi")
class LenovoY700Sideways : DevicePreviews("lenovo-y700-sideways")

@Config(sdk = [34], qualifiers = "w870dp-h1393dp-port-xhdpi")
class TabS11UltraUpright : DevicePreviews("tab-s11-ultra-upright")

@Config(sdk = [34], qualifiers = "w1393dp-h870dp-land-xhdpi")
class TabS11UltraSideways : DevicePreviews("tab-s11-ultra-sideways")
