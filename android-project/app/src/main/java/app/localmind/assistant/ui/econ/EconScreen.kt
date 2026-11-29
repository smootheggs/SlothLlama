package app.localmind.assistant.ui.econ

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.econ.ModelSpec
import app.localmind.assistant.domain.econ.Dataset
import app.localmind.assistant.domain.econ.Describe
import app.localmind.assistant.domain.econ.EconData
import app.localmind.assistant.domain.econ.Ols
import app.localmind.assistant.domain.econ.Ols.fmt
import app.localmind.assistant.domain.econ.Ols.fmtP
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.theme.SlothPalette as P
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How much room there is, as the mockups drew it. */
private enum class Room { PHONE, SIDE, TABLET, WIDE, ULTRA }

private enum class Dialog { PASTE, SAMPLES, DESK, HISTORY, TEST, PREDICT, START_OVER, COLUMN, KEPT }

/**
 * (1.62) Econometrics: data, a model and its checks, on this device. Reached from the
 * calculator's tools (and SlothDesk's Calculators), not Home. A phone shows Data, Model and
 * Checks as tabs; a phone on its side puts the model beside its results; a tablet puts the model,
 * results and checks side by side; the widest screens show all three at once.
 */
@Composable
fun EconScreen(
    viewModel: EconViewModel,
    onBack: () -> Unit,
    onAskTutor: ((String) -> Unit)? = null,
    /** A line for SlothDesk's idea book (null when the Desk isn't reachable). */
    onKeepOnDesk: ((String) -> Unit)? = null
) {
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val spec by viewModel.spec.collectAsStateWithLifecycle()
    val fit by viewModel.fit.collectAsStateWithLifecycle()
    val columns by viewModel.columns.collectAsStateWithLifecycle()
    val compared by viewModel.compared.collectAsStateWithLifecycle()
    val log by viewModel.log.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    val restriction by viewModel.restriction.collectAsStateWithLifecycle()
    val deskSeries by viewModel.deskSeries.collectAsStateWithLifecycle()
    val seriesSpec by viewModel.seriesSpec.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.clearMessage() } }
    val clipboard = LocalClipboardManager.current
    val copy = { text: String?, what: String ->
        if (text != null) { clipboard.setText(AnnotatedString(text)); viewModel.say("$what copied") }
    }

    // Files: what you pick is read (at most 16 MB, text only); nothing else on the device is touched.
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::openFile) }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri -> uri?.let(viewModel::saveCsv) }
    val openTypes = arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")

    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }
    var columnShown by rememberSaveable { mutableStateOf("") }
    var keptShown by rememberSaveable { mutableIntStateOf(-1) }
    var tab by rememberSaveable { mutableIntStateOf(-1) }
    var seriesView by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }

    val ready2 = fit as? FitState.Ready
    val act = Acts(
        open = { open.launch(openTypes) },
        paste = { dialog = Dialog.PASTE },
        samples = { dialog = Dialog.SAMPLES },
        desk = if (deskSeries.isNotEmpty()) ({ dialog = Dialog.DESK }) else null,
        column = { name -> columnShown = name; dialog = Dialog.COLUMN },
        test = { viewModel.clearRestriction(); dialog = Dialog.TEST },
        predict = { dialog = Dialog.PREDICT },
        copyReport = { copy(viewModel.report(), "Report") },
        tutor = onAskTutor?.let { ask -> { viewModel.tutorPrompt()?.let(ask) } },
        desk2 = onKeepOnDesk?.let { keep -> { viewModel.deskLine()?.let(keep) } },
        kept = { i -> keptShown = i; dialog = Dialog.KEPT }
    )

    val seriesActs = SeriesActs(
        tutor = onAskTutor?.let { ask -> { viewModel.seriesTutorPrompt()?.let(ask) ?: viewModel.say("Fit a model first") } },
        copyReport = { copy(viewModel.seriesReport(), "Report") },
        copyForecast = { copy(viewModel.forecastCsv(), "Forecast (CSV)") }
    )

    BoxWithConstraints(Modifier.fillMaxSize().background(P.Canvas)) {
        // A phone on its side (the S25+ is about 891 × 412 dp) is told apart by its height first;
        // the Tab S11 Ultra by the width the reader uses for it (1360 dp), which a Y700 doesn't reach.
        val room = when {
            maxHeight < 480.dp && maxWidth >= 600.dp -> Room.SIDE
            maxWidth >= 1360.dp -> Room.ULTRA
            maxWidth >= 840.dp -> Room.WIDE
            maxWidth >= 600.dp -> Room.TABLET
            else -> Room.PHONE
        }
        val tabs = when (room) {
            Room.PHONE, Room.SIDE -> listOf("Data", "Model", "Checks", "Series")
            Room.TABLET, Room.WIDE -> listOf("Data", "Model and checks", "Time series")
            Room.ULTRA -> listOf("Regression", "Time series")
        }
        // The first visit opens on the data; after that, on the model.
        val shown = (if (tab < 0) (if (loaded == null || room == Room.ULTRA) 0 else 1) else tab).coerceAtMost((tabs.size - 1).coerceAtLeast(0))
        val onSeries = shown == tabs.size - 1
        val subtitle = when {
            loaded == null -> "On this device · regressions, time series and checks"
            onSeries -> "Time series · ${seriesSpec.column.ifBlank { "choose a column" }}"
            room == Room.ULTRA || room == Room.WIDE -> "${loaded!!.name} · ${spec.formula.ifBlank { "no model yet" }}"
            shown == 0 -> "${loaded!!.name} · ${"%,d".format(loaded!!.data.rows)} rows"
            shown == 2 -> "Assumption checks · ${ready2?.fit?.n?.let { "%,d rows".format(it) } ?: "no fit yet"}"
            else -> spec.formula.ifBlank { loaded!!.name }
        }

        Column(Modifier.fillMaxSize()) {
            SlothTopBar(title = "Econometrics", subtitle = subtitle, onBack = onBack) {
                if (room == Room.SIDE) Segments(tabs, shown, compact = true) { tab = it }
                if (busy) CircularProgressIndicator(Modifier.padding(horizontal = 8.dp).size(16.dp), color = P.Accent, strokeWidth = 2.dp)
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreHoriz, contentDescription = "More: open a file, paste, samples, copy the report", tint = P.Muted) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
                        @Composable
                        fun item(t: String, enabled: Boolean = true, go: () -> Unit) =
                            DropdownMenuItem(text = { Text(t, color = if (enabled) P.Text else P.Faint) }, enabled = enabled, onClick = { menu = false; go() })
                        item("Open a CSV file", go = act.open)
                        item("Paste data", go = act.paste)
                        item("Samples", go = act.samples)
                        act.desk?.let { item("SlothDesk prices", go = it) }
                        item("Save the data as CSV", enabled = loaded != null) { saveCsv.launch(((loaded?.name ?: "data").substringBeforeLast('.').take(40)) + ".csv") }
                        if (onSeries) item("Copy the series report", go = seriesActs.copyReport)
                        else item("Copy the report", enabled = ready2 != null, go = act.copyReport)
                        item("Copy the side-by-side table", enabled = compared != null) { copy(viewModel.compareReport(), "Table") }
                        act.desk2?.let { item("Keep on the desk", enabled = ready2 != null, go = it) }
                        item("Command history") { dialog = Dialog.HISTORY }
                        item("Start over", enabled = loaded != null || log.isNotEmpty()) { dialog = Dialog.START_OVER }
                    }
                }
            }
            if (!ready) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = P.Accent) }
                return@Column
            }
            if (tabs.isNotEmpty() && room != Room.SIDE) Segments(tabs, shown, modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp)) { tab = it }

            val data = loaded?.data
            val s = Sections(viewModel, loaded, columns, spec, fit, compared, act)
            if (onSeries) {
                SeriesRooms(room, seriesView, { seriesView = it }, SeriesSections(viewModel, seriesActs), noData = data == null, act = act)
                return@Column
            }
            when (room) {
                Room.PHONE -> Pane(Modifier.fillMaxSize()) {
                    when (shown) {
                        0 -> s.data()
                        1 -> s.model(full = false)
                        else -> s.checks()
                    }
                }
                Room.SIDE -> Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (shown) {
                        0 -> {
                            Pane(Modifier.width(330.dp).fillMaxHeight(), pad = false) { s.sources(); s.dataCard() }
                            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { s.sheet(); s.tools() }
                        }
                        1 -> {
                            Pane(Modifier.width(330.dp).fillMaxHeight(), pad = false) { s.modelCard(compact = true); s.actions(small = true) }
                            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { s.results(full = false, size = 12); s.notes(null); s.compare() }
                        }
                        else -> if (ready2 == null) Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { s.checks() } else {
                            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { s.residPlot(); s.qqPlot() }
                            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { s.tests(); s.cooks(); s.vif() }
                        }
                    }
                }
                Room.TABLET -> Pane(Modifier.fillMaxSize()) {
                    if (shown == 0) s.data()
                    else {
                        if (data != null) s.sheet(rows = 4)
                        s.model(full = true)
                        if (data != null) s.checks()
                    }
                }
                Room.WIDE -> Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (shown == 0) {
                        Pane(Modifier.width(360.dp).fillMaxHeight(), pad = false) { s.sources(); s.dataCard() }
                        Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { s.sheet(rows = 12); s.tools() }
                    } else {
                        Pane(Modifier.width(330.dp).fillMaxHeight(), pad = false) { s.modelCard(compact = true); s.actions(small = true) }
                        Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { s.results(full = false, size = 13); s.notes(2); s.compare() }
                        Pane(Modifier.width(330.dp).fillMaxHeight(), pad = false) { s.residPlot(); s.cooks(); s.qqPlot(); s.tests(); s.vif() }
                    }
                }
                Room.ULTRA -> Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pane(Modifier.width(340.dp).fillMaxHeight(), pad = false) { s.sources(); s.dataCard(); s.tools() }
                    Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { s.modelCard(compact = false); s.results(full = true, size = 13); s.actions(small = false); s.compare(); s.sheet(rows = 8) }
                    Pane(Modifier.width(380.dp).fillMaxHeight(), pad = false) { s.residPlot(); s.qqPlot(); s.notes(null); s.tests(); s.cooks(); s.vif() }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }

    // --- dialogs ---

    when (dialog) {
        Dialog.PASTE -> PasteDialog(onDismiss = { dialog = null }) { viewModel.paste(it); dialog = null }
        Dialog.SAMPLES -> Choose("Samples", onDismiss = { dialog = null }) {
            EconData.Samples.all.forEachIndexed { i, (name, _) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).clickable { viewModel.sample(i); dialog = null }
                    .semantics { role = Role.Button }.padding(horizontal = 8.dp, vertical = 8.dp)) {
                    Column {
                        Text(name, color = P.Text, fontSize = 15.sp)
                        Small(SAMPLE_LINES.getOrElse(i) { "" })
                    }
                }
            }
        }
        Dialog.DESK -> DeskDialog(deskSeries, onDismiss = { dialog = null }) { viewModel.fromDesk(it); dialog = null }
        Dialog.HISTORY -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = P.Elevated,
            title = { Text("Command history", color = P.Text) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (log.isEmpty()) Small("Nothing yet. Opening data, new columns, models and tests are written here, as Stata's Review window keeps them.")
                    log.forEach { Text(it, color = P.Text, fontSize = 12.sp, fontFamily = Mono) }
                }
            },
            confirmButton = { TextButton(onClick = { copy(log.joinToString("\n"), "History"); dialog = null }, enabled = log.isNotEmpty()) { Text("Copy", color = P.Accent) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Close", color = P.Muted) } }
        )
        Dialog.START_OVER -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = P.Elevated,
            title = { Text("Start over?", color = P.Text) },
            text = { Text("The data, the model, the kept models and the history are cleared from this workspace. Files you opened aren't touched.", color = P.Muted) },
            confirmButton = { TextButton(onClick = { viewModel.startOver(); tab = 0; dialog = null }) { Text("Start over", color = P.Danger) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel", color = P.Muted) } }
        )
        Dialog.TEST -> TestDialog(ready2?.fit, restriction, onTest = viewModel::test, onDismiss = { dialog = null })
        Dialog.PREDICT -> ready2?.fit?.let { PredictDialog(it, onDismiss = { dialog = null }) } ?: Closed { dialog = null }
        Dialog.COLUMN -> loaded?.data?.column(columnShown)?.let { c ->
            ColumnDialog(c, columns.firstOrNull { it.name == c.name }, onDismiss = { dialog = null },
                onExplain = { viewModel.explain(c.name); dialog = null; tab = 1 },
                onAdd = { viewModel.addTerm(if (c.isNumber) c.name else "C(${c.name})"); dialog = null },
                onGenerate = { viewModel.generate(it); dialog = null },
                onCluster = { viewModel.setCluster(c.name); dialog = null })
        } ?: Closed { dialog = null }
        Dialog.KEPT -> {
            val c = compared
            val spec2 = c?.specs?.getOrNull(keptShown)
            if (c == null || spec2 == null) Closed { dialog = null } else AlertDialog(
                onDismissRequest = { dialog = null }, containerColor = P.Elevated,
                title = { Text("Model (${keptShown + 1})", color = P.Text) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(spec2.formula, color = P.Text, style = Serif, fontSize = 15.sp)
                        Small(listOfNotNull(Ols.Errors.entries.firstOrNull { it.name == spec2.errors }?.label, spec2.filter.takeIf { it.isNotBlank() }?.let { "if $it" }).joinToString(" · "))
                    }
                },
                confirmButton = { TextButton(onClick = { viewModel.use(spec2); dialog = null; tab = 1 }) { Text("Use this model", color = P.Accent) } },
                dismissButton = { TextButton(onClick = { viewModel.unkeep(spec2); dialog = null }) { Text("Take it away", color = P.Muted) } }
            )
        }
        null -> Unit
    }
}

/**
 * (1.68) The Series tab in each room. A phone shows Look, ARIMA and Volatility one at a time; on
 * its side the controls sit beside the results; a Y700 held sideways shows the series, the model
 * and its correlations in three columns; the Ultra shows all three views at once.
 */
@Composable
private fun SeriesRooms(room: Room, view: Int, onView: (Int) -> Unit, t: SeriesSections, noData: Boolean, act: Acts) {
    if (noData) {
        Pane(Modifier.fillMaxSize()) {
            EconCard {
                Label("No data yet")
                Small("Open a CSV file or try a sample: lh (R) for ARIMA, Simulated returns for Volatility. Rows are read in order as the steps of the series.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button("Samples", primary = true, onClick = act.samples)
                    Button("Open a CSV file", onClick = act.open)
                }
            }
        }
        return
    }
    val views = SeriesView.entries.map { it.label }
    val v = SeriesView.entries[view.coerceIn(0, SeriesView.entries.size - 1)]
    when (room) {
        Room.PHONE, Room.TABLET -> Pane(Modifier.fillMaxSize()) {
            Segments(views, v.ordinal, compact = false, onPick = onView)
            val wide = room == Room.TABLET
            when (v) {
                SeriesView.LOOK -> { t.seriesCard(); t.wander(); t.follows(stacked = !wide) }
                SeriesView.ARIMA -> { t.modelCard(); t.arimaResults(); t.forecast(); t.kept() }
                SeriesView.VOL -> { t.volCluster(); t.volToday(); t.garch() }
            }
        }
        Room.SIDE -> Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pane(Modifier.width(330.dp).fillMaxHeight(), pad = false) {
                Segments(views, v.ordinal, compact = false, onPick = onView)
                when (v) {
                    SeriesView.LOOK -> t.seriesCard(plotHeight = 110)
                    SeriesView.ARIMA -> { t.modelCard(); t.kept() }
                    SeriesView.VOL -> t.volToday()
                }
            }
            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) {
                when (v) {
                    SeriesView.LOOK -> { t.wander(); t.follows(stacked = false) }
                    SeriesView.ARIMA -> { t.arimaResults(); t.forecast(plotHeight = 140) }
                    SeriesView.VOL -> { t.volCluster(plotHeight = 130); t.garch(plotHeight = 110) }
                }
            }
        }
        Room.WIDE -> Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // Look is the first and third columns here, so the switch is between ARIMA and Volatility.
            val right = if (v == SeriesView.VOL) SeriesView.VOL else SeriesView.ARIMA
            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { t.seriesCard(); t.wander() }
            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) {
                Segments(listOf("ARIMA", "Volatility"), if (right == SeriesView.VOL) 1 else 0, compact = false) {
                    onView(if (it == 1) SeriesView.VOL.ordinal else SeriesView.ARIMA.ordinal)
                }
                if (right == SeriesView.ARIMA) { t.modelCard(); t.arimaResults(); t.forecast(); t.kept() }
                else { t.volCluster(); t.volToday() }
            }
            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) {
                if (right == SeriesView.ARIMA) t.follows(stacked = true) else t.garch()
            }
        }
        Room.ULTRA -> Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { t.seriesCard(); t.wander(); t.follows(stacked = true) }
            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { t.modelCard(); t.arimaResults(); t.forecast(); t.kept() }
            Pane(Modifier.weight(1f).fillMaxHeight(), pad = false) { t.volCluster(); t.volToday(); t.garch() }
        }
    }
}

/** A dialog whose subject has gone (the fit changed, say): closed after this frame. */
@Composable
private fun Closed(close: () -> Unit) = LaunchedEffect(Unit) { close() }

/** What the buttons do, gathered so each layout can place them. */
private class Acts(
    val open: () -> Unit, val paste: () -> Unit, val samples: () -> Unit, val desk: (() -> Unit)?,
    val column: (String) -> Unit, val test: () -> Unit, val predict: () -> Unit, val copyReport: () -> Unit,
    val tutor: (() -> Unit)?, val desk2: (() -> Unit)?, val kept: (Int) -> Unit
)

/** A scrolling column of cards. */
@Composable
private fun Pane(modifier: Modifier, pad: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = if (pad) 12.dp else 0.dp).padding(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content
    )
}

/** The section switch: a pill track, the chosen one lifted and outlined in moss. */
@Composable
private fun Segments(items: List<String>, chosen: Int, modifier: Modifier = Modifier, compact: Boolean = false, onPick: (Int) -> Unit) {
    val h = if (compact) 36.dp else 40.dp
    Row(
        modifier.then(if (compact) Modifier.padding(end = 4.dp) else Modifier.fillMaxWidth())
            .clip(RoundedCornerShape(h / 2 + 4.dp)).background(if (compact) P.Canvas else P.Card).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEachIndexed { i, t ->
            val on = i == chosen
            Box(
                (if (compact) Modifier else Modifier.weight(1f)).heightIn(min = 44.dp).clip(RoundedCornerShape(h / 2))
                    .clickable { onPick(i) }.semantics { role = Role.Tab; selected = on },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.height(h).then(if (compact) Modifier else Modifier.fillMaxWidth()).clip(RoundedCornerShape(h / 2))
                        .background(if (on) P.Elevated else androidx.compose.ui.graphics.Color.Transparent)
                        .then(if (on) Modifier.border(1.dp, P.Accent, RoundedCornerShape(h / 2)) else Modifier).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) { Text(t, color = if (on) P.Accent else P.Muted, fontSize = if (compact) 13.sp else 14.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
            }
        }
    }
}

private val SAMPLE_LINES = listOf(
    "US employment 1947–62: NIST's test of how accurately software fits a regression. 16 rows, 7 columns.",
    "Luteinizing hormone in one woman's blood, every 10 minutes (Diggle 1990): R's first series for ARIMA. 48 values.",
    "1,500 days of returns in percent, made from a GARCH(1,1): swings that bunch together, for Volatility."
)

// --- the sections, placed by each layout ---

private class Sections(
    private val vm: EconViewModel,
    private val loaded: Loaded?,
    private val columns: List<ColumnInfo>,
    private val spec: ModelSpec,
    private val fit: FitState,
    private val compared: Compared?,
    private val act: Acts
) {
    private val data: Dataset? get() = loaded?.data
    private val ready: Ols.Fit? get() = (fit as? FitState.Ready)?.fit

    @Composable
    fun data() {
        sources()
        if (data == null) {
            Small("Files stay on this device. Text that isn't a number becomes a group, ready for C(name). Up to 100,000 rows and 60 columns.", P.Faint)
            return
        }
        dataCard()
        sheet()
        tools()
    }

    @Composable
    fun model(full: Boolean) {
        modelCard(compact = false)
        if (data == null) return
        results(full, 13)
        notes(2)
        actions(small = false)
        compare()
    }

    @Composable
    fun checks() {
        if (data == null) { noData(); return }
        if (ready == null) { EconCard { Label("Assumption checks"); Small("Once a model fits, its residual plots and tests appear here.") }; return }
        residPlot(); tests(); cooks(); qqPlot(); vif()
    }

    @Composable
    private fun noData() = EconCard {
        Label("No data yet")
        Small("Open a CSV file, paste a table or try a sample. The model and its checks follow from there.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button("Samples", primary = true, onClick = act.samples)
            Button("Open a CSV file", onClick = act.open)
        }
    }

    @Composable
    fun sources() {
        Chips {
            Button("Open a CSV file", primary = true, onClick = act.open)
            Button("Paste", onClick = act.paste)
            Button("Samples", onClick = act.samples)
            act.desk?.let { Button("SlothDesk prices", onClick = it) }
        }
    }

    @Composable
    fun dataCard() {
        val l = loaded ?: return
        EconCard {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(l.name, color = P.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Small("${"%,d".format(l.data.rows)} rows · ${l.data.columns.size} columns", P.Faint)
            }
            l.data.notes.take(3).forEach { Small(it) }
            Row { Text("COLUMN", color = P.Faint, fontSize = 11.sp, letterSpacing = 0.5.sp, modifier = Modifier.weight(1f)); Text("MEAN", color = P.Faint, fontSize = 11.sp, letterSpacing = 0.5.sp) }
            Column {
                columns.forEach { c ->
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable { act.column(c.name) }
                            .semantics(mergeDescendants = true) { role = Role.Button }.padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(c.name, color = P.Text, fontSize = 14.sp, style = Serif, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(c.summary?.let { fmt(it.mean) } ?: "${c.groups?.levels?.size ?: 0} groups", color = P.Text, fontSize = 13.sp, fontFamily = Mono)
                        }
                        Row {
                            val missing = (c.summary?.missing ?: c.groups?.missing ?: 0).let { if (it > 0) " · $it missing" else "" }
                            Small((c.summary?.let { "number · sd ${fmt(it.sd)}" } ?: "text · most ${c.groups?.levels?.firstOrNull()?.first ?: "–"}") + missing, P.Faint)
                            Spacer(Modifier.weight(1f))
                            c.summary?.let { Small("${fmt(it.min)} to ${fmt(it.max)}", P.Faint) }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(P.Border.copy(alpha = 0.5f)))
                }
            }
        }
    }

    @Composable
    fun sheet(rows: Int = 8) {
        val d = data ?: return
        var more by rememberSaveable(d.rows, d.columns.size) { mutableIntStateOf(0) }
        val shown = (rows + more).coerceAtMost(d.rows)
        val cw = 96.dp
        EconCard {
            Label("Data")
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, P.Border.copy(alpha = 0.6f), RoundedCornerShape(12.dp))) {
                Column(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                    Row(Modifier.padding(horizontal = 4.dp)) {
                        d.columns.forEach { c -> Text(c.name, color = P.Faint, fontSize = 11.sp, style = Serif, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(cw).padding(horizontal = 6.dp, vertical = 6.dp)) }
                    }
                    for (r in 0 until shown) Row(Modifier.padding(horizontal = 4.dp)) {
                        d.columns.forEach { c ->
                            val v = c.numbers?.get(r)?.let { if (it.isNaN()) "·" else fmt(it, 6) } ?: c.text!![r].ifEmpty { "·" }
                            Text(v, color = P.Text, fontSize = 12.sp, fontFamily = Mono, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(cw).padding(horizontal = 6.dp, vertical = 5.dp))
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Small("Rows 1–$shown of ${"%,d".format(d.rows)} · tap a column above to describe it", P.Faint)
                Spacer(Modifier.weight(1f))
                if (shown < d.rows && shown < MAX_SHEET) Link("More rows") { more += 50 }
            }
        }
    }

    @Composable
    fun tools() {
        val d = data ?: return
        var gen by rememberSaveable { mutableStateOf("") }
        EconCard {
            Label("New column")
            Field(gen, { gen = it }, "name = formula", hint = "lny = log(employed)", serif = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Small("log, exp, sqrt, abs, lag(x, k), diff(x) and + − × ÷ ^. A name in use is replaced.", P.Faint)
            }
            Row { Spacer(Modifier.weight(1f)); Button("Add", primary = true, small = true) { if (gen.isNotBlank()) { vm.generate(gen); gen = "" } } }
        }
        plots(d)
        correlations(d)
    }

    @Composable
    private fun plots(d: Dataset) {
        val numbers = d.columns.filter { it.isNumber }.map { it.name }
        if (numbers.isEmpty()) return
        var kind by rememberSaveable { mutableIntStateOf(0) }
        var xPicked by rememberSaveable { mutableStateOf("") }
        var yPicked by rememberSaveable { mutableStateOf("") }
        val xName = xPicked.takeIf { it in numbers } ?: numbers.getOrElse(1) { numbers[0] }
        val yName = yPicked.takeIf { it in numbers } ?: numbers[0]
        EconCard {
            Label("Plot")
            Chips {
                listOf("Scatter", "Line", "Histogram").forEachIndexed { i, t -> Chip(t, on = i == kind) { kind = i } }
            }
            Chips {
                Pick(if (kind == 2) "Of $yName" else "Up: $yName", numbers) { yPicked = it }
                if (kind == 0) Pick("Across: $xName", numbers) { xPicked = it }
            }
            // Worked out once per choice, not on every keystroke elsewhere on the screen.
            val drawn = remember(d, kind, xName, yName) {
                val y = d.column(yName)!!.numbers!!
                val idx = Describe.thin(d.rows)
                when (kind) {
                    2 -> Describe.histogram(y)?.let { h -> Triple(Shape.Bars(h.start, h.width, h.counts) as Shape, yName to "count", "Histogram of $yName in ${h.counts.size} bins") }
                    1 -> Triple(Shape.Points(DoubleArray(idx.size) { idx[it] + 1.0 }, DoubleArray(idx.size) { y[idx[it]] }, joined = true), "row" to yName, "$yName in row order")
                    else -> {
                        val x = d.column(xName)!!.numbers!!
                        Triple(Shape.Points(DoubleArray(idx.size) { x[idx[it]] }, DoubleArray(idx.size) { y[idx[it]] }), xName to yName,
                            "$yName against $xName; correlation ${fmt(Describe.pearson(x, y), 3)}")
                    }
                }
            }
            drawn?.let { (shape, axes, spoken) -> Plot(shape, axes.first, axes.second, spoken) }
        }
    }

    @Composable
    private fun correlations(d: Dataset) {
        var open by rememberSaveable { mutableStateOf(false) }
        EconCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("Correlations")
                Spacer(Modifier.weight(1f))
                Link(if (open) "Hide" else "Show") { open = !open }
            }
            if (open) {
                val m by produceState<Pair<List<String>, Array<DoubleArray>>?>(null, d) { value = withContext(Dispatchers.Default) { Describe.correlations(d) } }
                val (names, r) = m ?: run { Small("Working…"); return@EconCard }
                val cw = 72.dp
                Column(Modifier.horizontalScroll(rememberScrollState())) {
                    Row { Box(Modifier.width(96.dp)); names.forEach { Text(it, color = P.Faint, fontSize = 11.sp, style = Serif, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(cw)) } }
                    names.forEachIndexed { i, n ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text(n, color = P.Text, fontSize = 12.sp, style = Serif, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(96.dp))
                            r[i].forEachIndexed { j, v ->
                                val strong = i != j && kotlin.math.abs(v) >= 0.8
                                Text(if (i == j) "1" else fmt(v, 2), color = if (strong) P.Accent else P.Muted, fontSize = 12.sp, fontFamily = Mono, textAlign = TextAlign.End, modifier = Modifier.width(cw))
                            }
                        }
                    }
                }
                Small("Pearson, each pair over the rows both have. In moss: 0.8 or more either way.", P.Faint)
            }
        }
    }

    // --- the model ---

    @Composable
    fun modelCard(compact: Boolean) {
        val d = data ?: run { noData(); return }
        val terms = app.localmind.assistant.domain.econ.Models.terms(spec.formula)
        val numbers = d.columns.filter { it.isNumber }.map { it.name }
        val texts = d.columns.filter { !it.isNumber }.map { it.name }
        val y = app.localmind.assistant.domain.econ.Models.explained(spec.formula)
        val unused = numbers.filter { it != y && it !in terms }
        val errors = Ols.Errors.entries.firstOrNull { it.name == spec.errors } ?: Ols.Errors.CLASSIC
        EconCard {
            Label("Model")
            Field(spec.formula, vm::setFormula, "y ~ x1 + x2", hint = "employed ~ gnp + unemployed", serif = true, lines = if (compact) 1 else 2)
            Chips {
                terms.forEach { t -> Chip(t, on = true, removable = true, serif = true, spoken = "Take $t out of the model") { vm.removeTerm(t) } }
                unused.take(if (compact) 3 else 5).forEach { n -> Chip("+ $n", serif = true, spoken = "Add $n") { vm.addTerm(n) } }
                if (unused.size > (if (compact) 3 else 5)) Pick("+ more", unused.drop(if (compact) 3 else 5)) { vm.addTerm(it) }
                Pick("+ log(…)", numbers.filter { n -> "log($n)" !in terms }) { vm.addTerm("log($it)") }
                if (texts.isNotEmpty()) Pick("+ group", texts.filter { n -> "C($n)" !in terms }) { vm.addTerm("C($it)") }
                Pick("+ lag", numbers) { vm.addTerm("lag($it, 1)") }
                Pick("+ y", numbers.filter { it != y }, spoken = "Choose what's explained") { vm.explain(it) }
            }
            Small("Standard errors", P.Faint)
            Chips {
                listOf(Ols.Errors.CLASSIC to "Classic", Ols.Errors.HC1 to "Robust HC1", Ols.Errors.HC3 to "Robust HC3", Ols.Errors.HAC to "Newey–West")
                    .forEach { (e, t) -> Chip(t, on = e == errors) { vm.setErrors(e) } }
                val groupable = remember(d) { texts + numbers.filter { n -> d.column(n)!!.numbers!!.filter { it.isFinite() }.distinct().size in 2..2_000 } }
                Pick(if (errors == Ols.Errors.CLUSTER) "Clustered: ${spec.cluster}" else "Clustered…", groupable, on = errors == Ols.Errors.CLUSTER) { vm.setCluster(it) }
            }
            if (errors == Ols.Errors.HAC) {
                val auto = (fit as? FitState.Ready)?.fit?.let { Ols.defaultLags(it.n) }
                var lags by rememberSaveable(spec.lags) { mutableStateOf(spec.lags?.toString().orEmpty()) }
                Field(lags, { t -> lags = t.filter(Char::isDigit).take(3); vm.setLags(lags.toIntOrNull()) }, "Lags", hint = auto?.let { "automatic: $it" } ?: "automatic")
            }
            Field(spec.filter, vm::setFilter, "Rows to use (if)", hint = "year >= 1950 & region == \"West\"")
        }
    }

    @Composable
    fun results(full: Boolean, size: Int) {
        if (data == null) return
        EconCard {
            when (val f = fit) {
                is FitState.Ready -> {
                    val r = f.fit
                    Label("Results · ${r.errors.label.substringBefore(" (")}")
                    StatsRow(r, if (full) 20 else 18)
                    CoefTable(r, full, size)
                    if (f.flips.isNotEmpty()) Small(
                        "With ${errorsPhrase(r.errors)}, " + f.flips.joinToString("; ") { fl ->
                            "${fl.term} ${if (fl.after < 0.05) "becomes" else "is no longer"} significant at 5% (p ${fmtP(fl.before)} → ${fmtP(fl.after)})"
                        } + "."
                    )
                    Small(buildList {
                        add("Residual SE ${fmt(r.residualSe)}")
                        add("AIC ${fmt(r.aic, 6)}")
                        add("BIC ${fmt(r.bic, 6)}")
                        if (r.design.dropped > 0) add("${"%,d".format(r.design.dropped)} rows left out")
                        if (r.errors == Ols.Errors.HAC) add("${r.hacLags} lags")
                        r.clusters?.let { add("$it clusters; t and F on ${r.dfTest} degrees of freedom") }
                    }.joinToString(" · "), P.Faint)
                }
                is FitState.Failed -> { Label("Results"); Text(f.message, color = P.Warning, fontSize = 14.sp, lineHeight = 19.sp) }
                FitState.Empty -> { Label("Results"); Small("Write a model above, like y ~ x1 + x2: results follow as you type.") }
            }
        }
    }

    @Composable
    fun notes(limit: Int?) {
        val r = ready ?: return
        if (r.notes.isEmpty()) return
        var all by rememberSaveable { mutableStateOf(false) }
        EconCard {
            Label("Worth knowing")
            NotesList(r.notes, if (all) null else limit) { all = true }
        }
    }

    @Composable
    fun actions(small: Boolean) {
        if (ready == null) return
        Chips {
            act.tutor?.let { Button("Ask the maths tutor", primary = true, small = small, onClick = it) }
            Button("Test a restriction", small = small, onClick = act.test)
            Button("Copy report", small = small, onClick = act.copyReport)
        }
        Chips {
            Link("Predict", act.predict)
            Link("Keep for comparison", vm::keep)
            Link("Add fitted and residuals", vm::savePredictions)
            act.desk2?.let { Link("Keep on the desk", it) }
        }
    }

    @Composable
    fun compare() {
        val c = compared ?: return
        EconCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("Side by side")
                Spacer(Modifier.weight(1f))
                Link("Clear", vm::clearKept)
            }
            CompareTable(c) { i -> if (!(c.nowShown && i == c.specs.size - 1)) act.kept(i) }
            if (c.missing > 0) Small("${c.missing} kept ${if (c.missing == 1) "model doesn't" else "models don't"} fit this data.", P.Warning)
        }
    }

    // --- the checks ---

    @Composable
    fun residPlot() {
        val r = ready ?: return
        val worst = remember(r) { r.cooks.indices.maxByOrNull { r.cooks[it] } }
        val shape = remember(r) {
            val idx = Describe.thin(r.n).let { t -> if (worst != null && worst !in t) t + worst else t }
            Shape.Points(DoubleArray(idx.size) { r.fitted[idx[it]] }, DoubleArray(idx.size) { r.residuals[idx[it]] }, highlight = worst?.let { idx.indexOf(it) }, zero = true)
        }
        val bp = r.tests.firstOrNull { it.name.startsWith("Breusch") }
        EconCard {
            Label("Residuals against fitted")
            Plot(shape, "fitted", "residual", "Residuals against fitted values for ${r.n} rows${bp?.let { "; ${it.reading}" } ?: ""}")
            Small(listOfNotNull(bp?.reading, worst?.let { "Row ${r.design.rows[it] + 1}, in amber, pulls hardest." }).joinToString(" "))
        }
    }

    @Composable
    fun qqPlot() {
        val r = ready ?: return
        val shape = remember(r) {
            val q = Describe.qq(r.residuals, r.residualSe)
            val idx = Describe.thin(q.size)
            if (q.isEmpty()) null else Shape.Points(DoubleArray(idx.size) { q[idx[it]].first }, DoubleArray(idx.size) { q[idx[it]].second }, diagonal = true)
        } ?: return
        val jb = r.tests.firstOrNull { it.name.startsWith("Jarque") }
        EconCard {
            Label("Normal Q-Q")
            Plot(shape, "normal quantile", "residual ÷ SE", "Normal Q-Q plot of the residuals${jb?.let { "; ${it.reading}" } ?: ""}")
            Small("On the line: residuals shaped like a normal's. Bends at the ends: heavier tails than a normal.", P.Faint)
        }
    }

    @Composable
    fun tests() {
        val r = ready ?: return
        EconCard { Label("Assumption checks"); TestsList(r.tests) }
    }

    @Composable
    fun cooks() {
        val r = ready ?: return
        val line = if (r.n <= 200) 4.0 / r.n else 1.0
        val worst = remember(r) { r.cooks.indices.maxByOrNull { r.cooks[it] } }
        val shape = remember(r) {
            val idx = Describe.thin(r.n).let { t -> if (worst != null && worst !in t) t + worst else t }
            Shape.Points(DoubleArray(idx.size) { r.design.rows[idx[it]] + 1.0 }, DoubleArray(idx.size) { r.cooks[idx[it]] }, highlight = worst?.let { idx.indexOf(it) }, zero = true, level = line)
        }
        EconCard {
            Label("Cook's distance")
            Plot(shape, "row", "D", "Cook's distance for each row; the most is row ${worst?.let { r.design.rows[it] + 1 }}", height = 120)
            Small("${r.cooks.count { it > line }} above ${if (r.n <= 200) "4/n (${fmt(line, 2)})" else "1"}: rows that move the fit most. Worth a look, not a reason to drop them.", P.Faint)
        }
    }

    @Composable
    fun vif() {
        val r = ready ?: return
        if (r.coefficients.none { it.vif != null }) return
        EconCard { Label("Collinearity"); VifList(r) }
    }
}

private const val MAX_SHEET = 1_000

/** The errors as a sentence says them: "robust (HC3) errors", "Newey–West errors". */
private fun errorsPhrase(e: Ols.Errors) = when (e) {
    Ols.Errors.CLASSIC -> "classic errors"
    Ols.Errors.HAC -> "Newey–West errors"
    Ols.Errors.CLUSTER -> "clustered errors"
    else -> "robust (${e.name}) errors"
}

/** A chip that opens a list to pick from. */
@Composable
private fun Pick(text: String, options: List<String>, on: Boolean = false, spoken: String? = null, onPick: (String) -> Unit) {
    if (options.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        Chip(text, on = on, serif = false, spoken = spoken) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(P.Elevated).heightIn(max = 360.dp)) {
            options.forEach { o -> DropdownMenuItem(text = { Text(o, color = P.Text, style = Serif) }, onClick = { open = false; onPick(o) }) }
        }
    }
}

@Composable
private fun Choose(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, containerColor = P.Elevated,
    title = { Text(title, color = P.Text) },
    text = { Column(Modifier.verticalScroll(rememberScrollState()), content = content) },
    confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = P.Muted) } }
)

@Composable
private fun PasteDialog(onDismiss: () -> Unit, onRead: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = P.Elevated,
        title = { Text("Paste data", color = P.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Small("Comma, semicolon or tab separated, names in the first row. From a spreadsheet, copy the cells and paste.")
                Field(text, { text = it }, "Data", mono = true, lines = 8, max = PASTE_MAX)
                if (text.length >= PASTE_MAX) Small("That's as much as can be pasted: for more, open the file.", P.Warning)
            }
        },
        confirmButton = { TextButton(onClick = { onRead(text) }, enabled = text.isNotBlank()) { Text("Read", color = P.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = P.Muted) } }
    )
}

private const val PASTE_MAX = 200_000

@Composable
private fun DeskDialog(names: List<String>, onDismiss: () -> Unit, onUse: (List<String>) -> Unit) {
    val chosen = remember { mutableStateListOf<String>().apply { addAll(names.take(2)) } }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = P.Elevated,
        title = { Text("SlothDesk prices", color = P.Text) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Small("Each series brings its level and its daily move (log returns for prices, changes for rates), on the dates they share.")
                names.forEach { n ->
                    val on = n in chosen
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { if (on) chosen.remove(n) else if (chosen.size < DESK_MAX) chosen.add(n) }
                            .semantics(mergeDescendants = true) { role = Role.Checkbox; selected = on },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = P.Accent, uncheckedColor = P.Muted, checkmarkColor = P.OnAccent))
                        Text(n, color = P.Text, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                if (chosen.size >= DESK_MAX) Small("Up to $DESK_MAX series at once.", P.Faint)
            }
        },
        confirmButton = { TextButton(onClick = { onUse(chosen.toList()) }, enabled = chosen.isNotEmpty()) { Text("Use these", color = P.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = P.Muted) } }
    )
}

private const val DESK_MAX = 20

@Composable
private fun TestDialog(fit: Ols.Fit?, result: Restriction?, onTest: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = P.Elevated,
        title = { Text("Test a restriction", color = P.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Small("In the coefficients' names, or b0, b1, …; several at once with commas. A Wald F test with the errors chosen, as Stata's test.")
                fit?.let { f -> Small(f.coefficients.mapIndexed { i, c -> "b$i ${c.name}" }.joinToString(" · "), P.Faint) }
                Field(text, { text = it }, "Restriction", hint = "x2 = 0, x3 = x4", serif = true)
                result?.takeIf { it.text == text.trim() }?.let { r ->
                    if (r.test != null) Column(Modifier.semantics(mergeDescendants = true) {}) {
                        Text("${r.test.df} = ${fmt(r.test.statistic, 4)}, p ${fmtP(r.test.p)}", color = P.Text, fontSize = 15.sp, fontFamily = Mono)
                        Small(r.test.reading)
                    } else Text(r.error ?: "That can't be tested", color = P.Warning, fontSize = 14.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onTest(text) }, enabled = fit != null && text.isNotBlank()) { Text("Test", color = P.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = P.Muted) } }
    )
}

@Composable
private fun PredictDialog(fit: Ols.Fit, onDismiss: () -> Unit) {
    val d = fit.design
    val means = remember(fit) { app.localmind.assistant.domain.econ.Models.means(d) }
    val values = remember(fit) { mutableStateListOf<String>().apply { means.forEach { add(plain(it)) } } }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = P.Elevated,
        title = { Text("Predict", color = P.Text) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Small("A value for each term (they start at the means). The fit's ${d.yName} there, with 95% intervals.")
                d.names.forEachIndexed { j, n ->
                    if (d.intercept && j == 0) return@forEachIndexed
                    Field(values[j], { values[j] = it }, n, serif = false)
                }
                val row = DoubleArray(d.k) { j -> if (d.intercept && j == 0) 1.0 else EconData.number(values[j].trim()) ?: Double.NaN }
                if (row.any { it.isNaN() }) Small("Each box needs a number.", P.Warning)
                else {
                    val p = Ols.predict(fit, row)
                    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(fmt(p.value), color = P.Text, fontSize = 20.sp, fontFamily = Mono)
                        Small("Mean there: ${fmt(p.meanLow)} to ${fmt(p.meanHigh)}")
                        Small("A new row there: ${fmt(p.low)} to ${fmt(p.high)}")
                    }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = P.Muted) } }
    )
}

/** A number as it would be typed: six significant figures, no grouping, no exponent. */
private fun plain(v: Double): String =
    if (!v.isFinite()) "" else java.math.BigDecimal(v).round(java.math.MathContext(6)).stripTrailingZeros().toPlainString()

@Composable
private fun ColumnDialog(
    c: app.localmind.assistant.domain.econ.Column, info: ColumnInfo?, onDismiss: () -> Unit,
    onExplain: () -> Unit, onAdd: () -> Unit, onGenerate: (String) -> Unit, onCluster: () -> Unit
) {
    val base = c.name.take(36)
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = P.Elevated,
        title = { Text(c.name, color = P.Text, style = Serif) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                info?.summary?.let { s ->
                    listOf(
                        "Rows" to "%,d".format(s.n), "Missing" to "%,d".format(s.missing), "Mean" to fmt(s.mean), "SD" to fmt(s.sd),
                        "Min" to fmt(s.min), "Median" to fmt(s.median), "Max" to fmt(s.max), "Skew" to fmt(s.skew, 3), "Kurtosis" to fmt(s.kurtosis, 3)
                    ).forEach { (k, v) -> Row { Text(k, color = P.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f)); Text(v, color = P.Text, fontSize = 13.sp, fontFamily = Mono) } }
                    Describe.histogram(c.numbers!!)?.let { h -> Plot(Shape.Bars(h.start, h.width, h.counts), c.name, "count", "Histogram of ${c.name}", height = 130) }
                }
                info?.groups?.let { g ->
                    Small("${g.levels.size} groups · ${"%,d".format(g.n)} rows${if (g.missing > 0) " · ${g.missing} missing" else ""}")
                    g.levels.take(12).forEach { (lv, n) -> Row { Text(lv, color = P.Text, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); Text("%,d".format(n), color = P.Muted, fontSize = 13.sp, fontFamily = Mono) } }
                    if (g.levels.size > 12) Small("and ${g.levels.size - 12} more", P.Faint)
                }
                Chips {
                    if (c.isNumber) {
                        Chip("Explain this", onClick = onExplain)
                        Chip("Add to the model", onClick = onAdd)
                        Chip("Add its log") { onGenerate("ln_$base = log(${c.name})") }
                        Chip("Add its change") { onGenerate("d_$base = diff(${c.name})") }
                    } else {
                        Chip("Add as groups", onClick = onAdd)
                        Chip("Cluster by this", onClick = onCluster)
                    }
                }
            }
        },
        confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = P.Muted) } }
    )
}
