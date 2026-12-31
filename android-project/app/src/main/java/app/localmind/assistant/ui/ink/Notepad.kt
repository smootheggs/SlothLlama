package app.localmind.assistant.ui.ink

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.rememberUpdatedState
import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LayersClear
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.ink.GuideKind
import app.localmind.assistant.domain.ink.GuideSpacing
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkSize
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.InkTools
import app.localmind.assistant.domain.ink.PageSize
import app.localmind.assistant.domain.ink.Paper
import app.localmind.assistant.domain.ink.ShapeKind
import app.localmind.assistant.ui.common.FloatingPill
import app.localmind.assistant.ui.common.Immersive
import app.localmind.assistant.ui.common.PillDivider
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import app.localmind.assistant.domain.ink.FingerTap
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.Underlines
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.localmind.assistant.ui.theme.SlothPalette as P
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import app.localmind.assistant.domain.ink.InkTemplate
import app.localmind.assistant.domain.ink.PaperInk
import app.localmind.assistant.domain.ink.TemplateGroup
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import app.localmind.assistant.domain.ink.TraceReadings
import app.localmind.assistant.domain.ink.TraceRow
import app.localmind.assistant.domain.ink.TraceRules
import app.localmind.assistant.domain.ink.TraceSheet
import app.localmind.assistant.ui.common.SlothField

/**
 * (2.21) A handwritten note, full page: the tools down the left and the pages down the right when
 * the screen is wide (a tablet on its side), the tools along the top and the pages along the
 * bottom otherwise.
 *
 * (2.88) [full] is full screen: the page alone, edge to edge, with the tools on a pill at the top
 * and the app's places and the system's bars hidden. The screen that shows the note holds it, for
 * that note's visit, and [onFull] asks for it (the bar's button) or lets it go (the pill, Back).
 */
@Composable
fun NotepadScreen(
    vm: NotepadViewModel,
    inkId: String,
    title: String,
    onClose: () -> Unit,
    closeIsBack: Boolean,
    modifier: Modifier = Modifier,
    create: Boolean = false,
    full: Boolean = false,
    onFull: ((Boolean) -> Unit)? = null,
    onUseText: ((String) -> Unit)? = null,
    onInked: () -> Unit = {},
    extraMenu: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit = {}
) {
    LaunchedEffect(inkId) { vm.open(inkId, create) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.flush() }
    DisposableEffect(vm) { onDispose { vm.flush() } }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val inked = ui.doc?.let { it.id == inkId && !it.isBlank } == true
    LaunchedEffect(inked) { if (inked) onInked() }
    val snackbar = remember { SnackbarHostState() }
    Messages(ui, vm, snackbar)
    var paperOpen by rememberSaveable { mutableStateOf(false) }
    var traceOpen by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    var layersOpen by rememberSaveable { mutableStateOf(false) }
    var colourOpen by rememberSaveable { mutableStateOf(false) }
    var strip by rememberSaveable { mutableStateOf(StripTab.PAGES) }
    val saves = rememberSaves(vm)
    // (2.88) Only a page that's there goes full screen: not while it loads, or can't be read.
    val fullOn = full && onFull != null && ui.doc != null && ui.unreadable == null && !ui.loading && !ui.missing
    Immersive(fullOn)
    LaunchedEffect(fullOn) { if (fullOn) vm.enteredFullScreen() }
    BackHandler(enabled = fullOn) { onFull?.invoke(false) }

    BoxWithConstraints(modifier.fillMaxSize().background(P.Canvas)) {
        val wide = room().wide
        // Read here: the Column and Box below hide maxWidth.
        val onePill = maxWidth >= FULL_SCREEN_ONE_PILL
        if (fullOn) FullScreenPage(ui, vm, wide = wide, onePill = onePill, onLeave = { onFull?.invoke(false) })
        else Column(Modifier.fillMaxSize()) {
            NotepadBar(
                ui = ui, title = title, closeIsBack = closeIsBack, onClose = { vm.flush(); onClose() },
                wide = wide, onFull = onFull, vm = vm,
                onPaper = { paperOpen = true }, saves = saves, onRemovePage = { confirmRemove = true },
                onTrace = { traceOpen = true },
                extraMenu = extraMenu
            )
            HorizontalDivider(color = P.Border)
            when {
                ui.unreadable != null -> ui.unreadable?.let { UnreadablePages(it, Modifier.fillMaxSize()) }
                ui.loading || (ui.doc == null && !ui.missing) -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = P.Accent)
                }
                ui.missing -> MissingPages(Modifier.fillMaxSize())
                wide -> Row(Modifier.fillMaxSize()) {
                    ToolRail(ui, vm, Modifier.fillMaxHeight(), onMore = { colourOpen = true })
                    VerticalDivider(color = P.Border)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        var drawing by remember { mutableStateOf(false) }
                        InkCanvas(ui, vm, Modifier.fillMaxSize(), onDrawing = { drawing = it })
                        SelectionBar(ui, vm, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
                        SizeBar(ui, vm, Modifier.align(Alignment.BottomEnd).padding(16.dp))
                        // (2.83) With a pen on a big screen: your pens on the right edge, faded while you draw.
                        if (ui.penSeen) PenPalette(ui, vm, drawing, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
                    }
                    VerticalDivider(color = P.Border)
                    PageStrip(ui, vm, strip, { strip = it }, onLayerActions = { id -> vm.pickLayer(id); layersOpen = true },
                        modifier = Modifier.width(if (strip == StripTab.LAYERS) 220.dp else 140.dp).fillMaxHeight())
                }
                else -> Column(Modifier.fillMaxSize()) {
                    ToolRow(ui, vm, onPaper = { paperOpen = true })
                    HorizontalDivider(color = P.Border)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        InkCanvas(ui, vm, Modifier.fillMaxSize())
                        SelectionBar(ui, vm, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                    }
                    HorizontalDivider(color = P.Border)
                    PageRow(ui, vm, onLayers = { layersOpen = true })
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (paperOpen) PaperSheet(ui, vm, onDismiss = { paperOpen = false }, onTrace = { paperOpen = false; traceOpen = true })
    if (traceOpen) TraceBuilderSheet(vm, onDismiss = { traceOpen = false })
    if (layersOpen && ui.current != null) LayersSheet(ui, vm, onDismiss = { layersOpen = false })
    if (colourOpen) ColourSheet(ui, vm, onDismiss = { colourOpen = false })
    ReadSheet(ui, vm, onUseText)
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            containerColor = P.Elevated,
            title = { Text("Remove this page?", color = P.Text, style = SlothType.Heading) },
            text = { Text("Its writing goes too, and can't be brought back with Undo.", color = P.Muted, style = SlothType.Body) },
            confirmButton = { TextButton(onClick = { confirmRemove = false; vm.removePage() }) { Text("Remove", color = P.Danger) } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Keep", color = P.Muted) } }
        )
    }
}

/**
 * (2.21) The bubble's Write tab: a quick page to jot or sketch on, kept as a draft until **Save to
 * Notes** makes it a handwritten note (and a fresh page takes its place). **Open full page** saves
 * it and opens it on the Notes page.
 */
@Composable
fun WritePane(
    vm: NotepadViewModel,
    onOpen: (String) -> Unit,
    onUseText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) { vm.openDraft() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.flush() }
    DisposableEffect(vm) { onDispose { vm.flush() } }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    Messages(ui, vm, snackbar)
    var paperOpen by rememberSaveable { mutableStateOf(false) }
    var traceOpen by rememberSaveable { mutableStateOf(false) }
    Box(modifier.background(P.Canvas)) {
        Column(Modifier.fillMaxSize()) {
            ToolRow(ui, vm, onPaper = { paperOpen = true }, compact = true)
            HorizontalDivider(color = P.Border)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (ui.doc != null) InkCanvas(ui, vm, Modifier.fillMaxSize())
                SelectionBar(ui, vm, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
            }
            HorizontalDivider(color = P.Border)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                UndoRedo(ui, vm)
                SlothLink("Open full page") { vm.saveDraftAsNote { id -> id?.let(onOpen) } }
                Spacer(Modifier.weight(1f))
                SlothButton("Save to Notes", primary = true) { vm.saveDraftAsNote { } }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp))
    }
    if (paperOpen) PaperSheet(ui, vm, onDismiss = { paperOpen = false }, onTrace = { paperOpen = false; traceOpen = true })
    if (traceOpen) TraceBuilderSheet(vm, onDismiss = { traceOpen = false })
    ReadSheet(ui, vm, onUseText)
}

/**
 * (2.94) Writing on a PDF's pages, with the notepad's own tools: on its side, the tool rail on
 * the left and your pens on the right; upright, the tools along the top. ‹ › go through the PDF's
 * pages (a paper's pages are its own, so none are added or taken away). [picture] draws a PDF
 * page [widthPx] wide, to show under the writing; the PDF itself is never changed.
 *
 * Full screen is the reader's ([full], asked for and let go through [onFull]): the page edge to
 * edge and the tools on one pill, with Done. [onDone] goes back to reading, on the page you're at.
 */
@Composable
fun PaperWriting(
    vm: NotepadViewModel,
    title: String,
    full: Boolean,
    onFull: (Boolean) -> Unit,
    picture: suspend (page: Int, widthPx: Int) -> android.graphics.Bitmap?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.flush() }
    DisposableEffect(vm) { onDispose { vm.flush() } }
    val ui by vm.ui.collectAsStateWithLifecycle()
    // Full screen's own Back (the reader's) comes first; then Back goes back to reading.
    BackHandler(enabled = !full) { vm.flush(); onDone() }
    val snackbar = remember { SnackbarHostState() }
    Messages(ui, vm, snackbar)
    var colourOpen by rememberSaveable { mutableStateOf(false) }
    val done = { vm.flush(); onDone() }
    LaunchedEffect(full, ui.doc != null) { if (full && ui.doc != null) vm.enteredFullScreen() }

    BoxWithConstraints(modifier.fillMaxSize().background(P.Canvas)) {
        val wide = room().wide
        val onePill = maxWidth >= FULL_SCREEN_ONE_PILL
        // The PDF's page, drawn twice as sharp as the screen is wide, so it holds up when zoomed.
        val underPx = with(LocalDensity.current) { (maxWidth.roundToPx() * 2).coerceIn(UNDER_MIN_PX, UNDER_MAX_PX) }
        val page = ui.page
        LaunchedEffect(page, underPx, ui.doc?.id) {
            if (ui.doc == null) return@LaunchedEffect
            vm.showUnder(page, picture(page, underPx))
        }
        when {
            ui.unreadable != null -> Column(Modifier.fillMaxSize()) {
                PaperWritingBar(ui, vm, title, wide, onFull = null, onDone = done)
                ui.unreadable?.let { UnreadablePages(it, Modifier.fillMaxSize()) }
            }
            ui.loading || ui.doc == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = P.Accent)
            }
            full -> FullScreenPage(ui, vm, wide = wide, onePill = onePill, onLeave = { onFull(false) }, onDone = done)
            else -> Column(Modifier.fillMaxSize()) {
                PaperWritingBar(ui, vm, title, wide, onFull = { onFull(true) }, onDone = done)
                HorizontalDivider(color = P.Border)
                if (wide) Row(Modifier.fillMaxSize()) {
                    ToolRail(ui, vm, Modifier.fillMaxHeight(), onMore = { colourOpen = true })
                    VerticalDivider(color = P.Border)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        var drawing by remember { mutableStateOf(false) }
                        InkCanvas(ui, vm, Modifier.fillMaxSize(), onDrawing = { drawing = it })
                        SelectionBar(ui, vm, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
                        SizeBar(ui, vm, Modifier.align(Alignment.BottomEnd).padding(16.dp))
                        FloatingPill(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) { PageSteps(ui, vm) }
                        if (ui.penSeen) PenPalette(ui, vm, drawing, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
                    }
                } else {
                    ToolRow(ui, vm, onPaper = null)
                    HorizontalDivider(color = P.Border)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        InkCanvas(ui, vm, Modifier.fillMaxSize())
                        SelectionBar(ui, vm, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                    }
                    HorizontalDivider(color = P.Border)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).navigationBarsPadding(),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
                    ) { PageSteps(ui, vm) }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 64.dp))
    }
    if (colourOpen) ColourSheet(ui, vm, onDismiss = { colourOpen = false })
}

/** (2.94) The bar over a PDF page you're writing on: back to reading, the page, undo and redo, full screen, Done. */
@Composable
private fun PaperWritingBar(ui: NotepadUi, vm: NotepadViewModel, title: String, wide: Boolean, onFull: (() -> Unit)?, onDone: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onDone) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to reading", tint = P.Text)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            ui.doc?.let { d ->
                Text("Writing · page ${ui.page + 1} of ${d.pages.size}", color = P.Faint, style = SlothType.Small, maxLines = 1)
            }
        }
        if (ui.doc != null) UndoRedo(ui, vm)
        if (onFull != null && ui.doc != null) IconButton(onClick = onFull) {
            Icon(Icons.Outlined.Fullscreen, contentDescription = "Full screen", tint = P.Muted)
        }
        if (wide) Spacer(Modifier.width(4.dp))
        SlothButton("Done", primary = true, onClick = onDone)
        Spacer(Modifier.width(8.dp))
    }
}

/** (2.94) The PDF's page under the writing is drawn this many pixels wide, at least and at most. */
private const val UNDER_MIN_PX = 800
private const val UNDER_MAX_PX = 2400

// The page.

@Composable
private fun InkCanvas(ui: NotepadUi, vm: NotepadViewModel, modifier: Modifier, onDrawing: (Boolean) -> Unit = {}) {
    val drawingNow = rememberUpdatedState(onDrawing)
    // (2.76) Back puts the eyedropper away without picking.
    BackHandler(enabled = ui.picking) { vm.stopPicking() }
    val page = ui.current ?: return
    val desk = P.Canvas.toArgb()
    val accent = P.Accent.toArgb()
    val listener = remember(vm) {
        object : InkSurface.Listener {
            override fun onStroke(stroke: InkStroke) {
                vm.addStroke(stroke)
            }

            override fun onErase(indices: Set<Int>) {
                vm.erase(indices)
            }

            override fun onSelect(indices: Set<Int>) {
                vm.select(indices)
            }

            override fun onMove(indices: Set<Int>, dx: Float, dy: Float) {
                vm.moveSelection(indices, dx, dy)
            }

            override fun onPenSeen() {
                vm.penSeen()
            }

            override fun onLayerBlocked() {
                vm.layerBlocked()
            }

            override fun onErasePart(pieces: Map<Int, List<InkStroke>>) {
                vm.erasePart(pieces)
            }

            override fun onTurn(indices: Set<Int>, turn: InkTools.Turn) {
                vm.turnSelection(indices, turn)
            }

            override fun onStraightened(drawn: InkStroke, shape: InkStroke, kind: ShapeKind) {
                vm.straightened(drawn, shape, kind)
            }

            override fun onPicked(argb: Int) {
                vm.picked(argb)
            }

            override fun onRuler(ruler: app.localmind.assistant.domain.ink.Ruler) {
                vm.rulerMoved(ruler)
            }

            override fun onDrawing(on: Boolean) {
                drawingNow.value(on)
            }

            override fun onZoomed(zoom: Float) {
                vm.zoomed(zoom)
            }

            // (2.89) Procreate's taps: two fingers undo, three redo.
            override fun onFingerTap(tap: FingerTap) {
                when (tap) {
                    FingerTap.UNDO -> vm.undo()
                    FingerTap.REDO -> vm.redo()
                }
            }
        }
    }
    // (2.89) The pen hovering over the page, as Compose sees it: the surface keeps palms off then.
    val shown = remember { java.util.concurrent.atomic.AtomicReference<InkSurface?>(null) }
    AndroidView(
        factory = { context -> InkSurface(context).also { it.listener = listener; shown.set(it) } },
        modifier = modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val pen = ev.changes.firstOrNull { it.type == PointerType.Stylus || it.type == PointerType.Eraser } ?: continue
                        if (!pen.pressed) shown.get()?.penNear(ev.type != PointerEventType.Exit, pen.uptimeMillis)
                    }
                }
            }
            .semantics { contentDescription = if (ui.onPaper) "Page ${ui.page + 1} of the PDF: write on it here" else "Page ${ui.page + 1}: write or draw here" },
        update = { surface ->
            surface.tool = ui.tool
            surface.colour = ui.colour
            surface.size = ui.size
            surface.shape = ui.shape
            surface.fingerDraws = ui.fingerDraws
            surface.layer = ui.activeLayer
            surface.argb = ui.argb
            surface.penWidth = ui.width
            surface.penOpacity = ui.opacity
            surface.eraseMode = ui.eraseMode
            surface.eraserSize = ui.eraserSize
            surface.guides = ui.guides
            surface.feel = ui.pressure
            surface.smoothing = ui.smoothing
            surface.fillShapes = ui.fillShapes
            surface.picking = ui.picking
            surface.photos = ui.doc?.photos.orEmpty()
            surface.ruler = ui.ruler
            surface.restZoom = if (ui.onPaper) 1f else ui.pageZoom
            // (2.94) On a PDF: the page's own shape, and the PDF's page under the writing.
            surface.fixedHeight = ui.paperRatios?.getOrNull(ui.page)?.let(PaperInk::heightOf) ?: Float.NaN
            surface.underlay = if (ui.onPaper && ui.underPage == ui.page) ui.under else null
            surface.show(page, ui.paperArgb, ui.selection, desk, accent, ui.penSeen)
        }
    )
}

/** (2.72) The note's file is here but this SlothLlama can't open it; it's kept as it is. */
@Composable
private fun UnreadablePages(why: app.localmind.assistant.data.ink.InkStore.Unreadable, modifier: Modifier) {
    val newer = why == app.localmind.assistant.data.ink.InkStore.Unreadable.NEWER
    Column(modifier.padding(32.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (newer) "Written with a newer SlothLlama" else "These pages can't be opened", color = P.Text, style = SlothType.Heading)
        Text(
            if (newer) "This note uses something this version can't show yet (layers need 2.72 or later). Update SlothLlama to open it; its file is kept as it is, and goes in backups."
            else "Its file is damaged. It's kept as it is, and isn't written over; a backup with this note can bring it back.",
            color = P.Muted, style = SlothType.Body
        )
    }
}

@Composable
private fun MissingPages(modifier: Modifier) {
    Column(modifier.padding(32.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("The pages aren't on this device", color = P.Text, style = SlothType.Heading)
        Text(
            "This note was written by hand on another device. Its pages come with Devices in step " +
                "(Handwritten notes' pages on, SlothLobster 1.34 or later) once that device has synced, or from a backup.",
            color = P.Muted, style = SlothType.Body
        )
    }
}

// The bar.

@Composable
private fun NotepadBar(
    ui: NotepadUi,
    title: String,
    closeIsBack: Boolean,
    onClose: () -> Unit,
    wide: Boolean,
    onFull: ((Boolean) -> Unit)?,
    vm: NotepadViewModel,
    onPaper: () -> Unit,
    saves: Saves,
    onRemovePage: () -> Unit,
    onTrace: () -> Unit,
    extraMenu: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    // (2.77.1) Below the status bar, as SlothTopBar is (Material's top bar pads itself; this Row
    // didn't, so on a phone upright the title ran under the clock). Beside the rail the page's
    // sheet has already padded and used up the inset, so this adds nothing there.
    Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) {
            if (closeIsBack) Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to notes", tint = P.Text)
            else Icon(Icons.Outlined.Close, contentDescription = "Close the note", tint = P.Text)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            ui.doc?.let { d ->
                Text(
                    "${paperName(d)} · page ${ui.page + 1} of ${d.pages.size}",
                    color = P.Faint, style = SlothType.Small, maxLines = 1
                )
            }
        }
        UndoRedo(ui, vm)
        if (wide) {
            SlothChip("Paper", onClick = onPaper)
            Spacer(Modifier.width(4.dp))
        }
        // (2.88) Full screen, on every size (the notes list goes too, on a wide screen).
        if (onFull != null) {
            IconButton(onClick = { onFull(true) }) {
                Icon(Icons.Outlined.Fullscreen, contentDescription = "Full screen", tint = P.Muted)
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More", tint = P.Muted) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
                MenuRow(Icons.Outlined.TextFields, "Read my writing") { menu = false; vm.readWriting() }
                MenuRow(Icons.Outlined.Image, "Save page as a picture") { menu = false; saves.picture() }
                MenuRow(Icons.Outlined.Image, "…see-through, without the paper") { menu = false; saves.clearPicture() }
                MenuRow(Icons.Outlined.Image, "Save page as SVG") { menu = false; saves.svg() }
                MenuRow(Icons.Outlined.Description, "Save all pages as a PDF") { menu = false; saves.pdf() }
                if (!wide) MenuRow(Icons.Outlined.Description, "Paper and lines") { menu = false; onPaper() }
                MenuRow(Icons.Outlined.Translate, "Make a trace sheet") { menu = false; onTrace() }
                MenuRow(Icons.Outlined.LayersClear, "Clear this page") { menu = false; vm.clearPage() }
                if ((ui.doc?.pages?.size ?: 1) > 1) MenuRow(Icons.Outlined.Delete, "Remove this page") { menu = false; onRemovePage() }
                extraMenu { menu = false }
            }
        }
    }
}

@Composable
fun MenuRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, color = P.Text) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = P.Muted) },
        onClick = onClick
    )
}

@Composable
private fun UndoRedo(ui: NotepadUi, vm: NotepadViewModel) {
    IconButton(onClick = { vm.undo() }, enabled = ui.canUndo) {
        Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo", tint = if (ui.canUndo) P.Text else P.Border)
    }
    IconButton(onClick = { vm.redo() }, enabled = ui.canRedo) {
        Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo", tint = if (ui.canRedo) P.Text else P.Border)
    }
}

private fun paperName(d: InkDoc): String = d.paper.label

/** (2.73) The ways a page (or all of them) leaves as a file you pick: each writes only that file. */
private class Saves(val picture: () -> Unit, val clearPicture: () -> Unit, val svg: () -> Unit, val pdf: () -> Unit)

@Composable
private fun rememberSaves(vm: NotepadViewModel): Saves {
    val png = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri -> uri?.let { vm.savePicture(it) } }
    val clearPng = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri -> uri?.let { vm.savePicture(it, clear = true) } }
    val svg = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/svg+xml")) { uri -> uri?.let { vm.saveSvg(it) } }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let { vm.savePdf(it) } }
    fun go(launch: () -> Unit) {
        try {
            launch()
        } catch (e: ActivityNotFoundException) {
            // No file picker on the device: nothing to do.
        }
    }
    return Saves(
        picture = { go { png.launch(vm.pictureName()) } },
        clearPicture = { go { clearPng.launch(vm.pictureName()) } },
        svg = { go { svg.launch(vm.svgName()) } },
        pdf = { go { pdf.launch(vm.pdfName()) } }
    )
}

/** What the notepad has to say, one line at a time; a pen taken off the palette can be put back from it. */
@Composable
private fun Messages(ui: NotepadUi, vm: NotepadViewModel, snackbar: SnackbarHostState) {
    // Both keys: a second pen taken off says the same words.
    LaunchedEffect(ui.message, ui.undoPens) {
        val text = ui.message ?: return@LaunchedEffect
        val answer = snackbar.showSnackbar(
            text, actionLabel = if (ui.undoPens != null) "Undo" else null, duration = androidx.compose.material3.SnackbarDuration.Short
        )
        if (answer == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.undoRemovePreset()
        vm.clearMessage()
    }
}

// The tools.

/** The tools down the side of a wide page: each tool, then the colours, then the shapes when drawing shapes. */
@Composable
private fun ToolRail(ui: NotepadUi, vm: NotepadViewModel, modifier: Modifier, onMore: () -> Unit) {
    Column(
        modifier.width(76.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        InkTool.shown.forEach { t -> ToolButton(t, ui.tool == t, labelled = true) { vm.setTool(t) } }
        // (2.79) The ruler, a tap away beside the page.
        SlothChip("Ruler", on = ui.guides.ruler, textStyle = SlothType.Label, spoken = if (ui.guides.ruler) "Ruler: on" else "Ruler: off") { vm.setRuler(!ui.guides.ruler) }
        if (ui.tool == InkTool.SHAPES) {
            HorizontalDivider(color = P.Border, modifier = Modifier.width(40.dp).padding(vertical = 4.dp))
            ShapeKind.entries.forEach { k -> ShapeButton(k, ui.shape == k) { vm.setShape(k) } }
            SlothChip("Filled", on = ui.fillShapes, textStyle = SlothType.Label, spoken = if (ui.fillShapes) "Filled shapes: on" else "Filled shapes: off") {
                vm.setFillShapes(!ui.fillShapes)
            }
        }
        if (ui.tool.inks || ui.tool == InkTool.SHAPES) {
            HorizontalDivider(color = P.Border, modifier = Modifier.width(40.dp).padding(vertical = 4.dp))
            InkColour.entries.forEach { c -> Swatch(c, ui, vm) }
            // (2.73) Any colour, the width and see-through.
            MoreColours(ui, onMore)
        }
        if (ui.tool == InkTool.ERASER) {
            HorizontalDivider(color = P.Border, modifier = Modifier.width(40.dp).padding(vertical = 4.dp))
            InkTools.EraseMode.entries.forEach { m ->
                SlothChip(if (m == InkTools.EraseMode.WHOLE) "Whole" else "Part", on = ui.eraseMode == m, textStyle = SlothType.Label) { vm.setEraseMode(m) }
            }
            InkTools.EraserSize.entries.forEach { z ->
                SlothChip(z.label, on = ui.eraserSize == z, textStyle = SlothType.Label, spoken = "Eraser size ${z.label}") { vm.setEraserSize(z) }
            }
        }
    }
}

/** (2.73) The pen's own colour (or a ring of hues), opening any colour, the width and see-through. */
@Composable
private fun MoreColours(ui: NotepadUi, onClick: () -> Unit) {
    val hues = remember { (0..6).map { Color.hsv(it * 60f % 360f, 0.8f, 0.9f) } }
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = ui.argb != 0; contentDescription = "Any colour, width and see-through" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).border(if (ui.argb != 0) 3.dp else 1.dp, if (ui.argb != 0) P.Accent else P.Border, CircleShape)
                .padding(if (ui.argb != 0) 5.dp else 0.dp).clip(CircleShape)
                .then(if (ui.argb != 0) Modifier.background(Color(ui.argb)) else Modifier.background(androidx.compose.ui.graphics.Brush.sweepGradient(hues)))
        )
    }
}

/** The tools along the top: a row that scrolls, then the colour and width, and Paper. */
@Composable
private fun ToolRow(ui: NotepadUi, vm: NotepadViewModel, onPaper: (() -> Unit)?, compact: Boolean = false) {
    var options by rememberSaveable { mutableStateOf(false) }
    val tools = if (compact) listOf(InkTool.PEN, InkTool.PENCIL, InkTool.BRUSH, InkTool.HIGHLIGHTER, InkTool.ERASER, InkTool.SELECT, InkTool.SHAPES) else InkTool.shown
    // (2.82) On a phone (and in the bubble) the tools fold into one button, the tool in hand and
    // ▾, that opens them in a row: the row no longer scrolls under a thumb or pushes the colour
    // off the edge. From 600 dp they're laid out as before.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val folded = maxWidth < 600.dp
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (folded) {
            Box(Modifier.weight(1f)) { ToolPicker(ui, vm, tools) }
        } else Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            tools.forEach { t -> ToolButton(t, ui.tool == t, labelled = false) { vm.setTool(t) } }
        }
        Box(
            Modifier.heightIn(min = 44.dp).clip(SlothShapes.Round).border(1.dp, P.Control, SlothShapes.Round)
                .clickable(role = Role.Button) { options = true }
                .semantics { contentDescription = "Colour, width and finger drawing" }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // (2.82) A lighter ring, so black ink still shows on the dark bar.
                Box(Modifier.size(20.dp).clip(CircleShape).background(Color(penArgb(ui))).border(1.dp, P.Muted, CircleShape))
                Text(widthLabel(ui), color = P.Muted, style = SlothType.Small, maxLines = 1, softWrap = false)
            }
        }
        // (2.94) On a PDF the paper is the PDF's.
        if (onPaper != null) IconButton(onClick = onPaper) { Icon(Icons.Outlined.Description, contentDescription = "Paper", tint = P.Muted) }
    }
    }
    if (options) OptionsSheet(ui, vm, onDismiss = { options = false })
}

/**
 * (2.82) The tool in hand and ▾: a tap opens the tools in a row to choose from. The phone's tool
 * row folds into it, and full screen's pill holds it.
 */
@Composable
private fun ToolPicker(ui: NotepadUi, vm: NotepadViewModel, tools: List<InkTool>) {
    var picking by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.heightIn(min = 44.dp).clip(SlothShapes.Round).background(P.AccentSoft).border(1.dp, P.Accent, SlothShapes.Round)
                .clickable(role = Role.Button, onClickLabel = "Choose a tool") { picking = true }
                .semantics { contentDescription = "Tool: ${ui.tool.label}. Choose another" }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(InkIcons.of(ui.tool), contentDescription = null, tint = P.Accent, modifier = Modifier.size(20.dp))
            Text(ui.tool.label + " ▾", color = P.Accent, style = SlothType.Small, maxLines = 1, softWrap = false)
        }
        DropdownMenu(expanded = picking, onDismissRequest = { picking = false }, modifier = Modifier.background(P.Elevated)) {
            // (2.95.12) Four to a row on a phone: in one row the eight ran past its edge.
            val across = if (LocalConfiguration.current.screenWidthDp < 480) 4 else tools.size
            Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                tools.chunked(across).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { t -> ToolButton(t, ui.tool == t, labelled = false) { vm.setTool(t); picking = false } }
                    }
                }
            }
        }
    }
}

/** (2.88) Below this width full screen's page controls go on a pill of their own, at the bottom. */
private val FULL_SCREEN_ONE_PILL = 520.dp

/**
 * (2.88) Full screen: the page edge to edge, the tools on a pill at the top (the tool, colour and
 * width, undo and redo, the pages, and the way out), and on the big tablet the pens on the right.
 * The pill and the pens fade while you draw. Clear of a camera cut-out, which full screen can
 * draw under.
 */
@Composable
private fun FullScreenPage(ui: NotepadUi, vm: NotepadViewModel, wide: Boolean, onePill: Boolean, onLeave: () -> Unit, onDone: (() -> Unit)? = null) {
    var drawing by remember { mutableStateOf(false) }
    val alpha by androidx.compose.animation.core.animateFloatAsState(if (drawing) 0.3f else 1f, label = "pill")
    Box(Modifier.fillMaxSize()) {
        InkCanvas(ui, vm, Modifier.fillMaxSize(), onDrawing = { drawing = it })
        Column(
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.displayCutout).padding(top = 12.dp, start = 12.dp, end = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FloatingPill(Modifier.graphicsLayer { this.alpha = alpha }) {
                ToolPicker(ui, vm, InkTool.shown)
                ColourButton(ui, vm)
                UndoRedo(ui, vm)
                if (onePill) {
                    PillDivider()
                    PageSteps(ui, vm)
                }
                PillDivider()
                // (2.94) On a PDF: back to reading it.
                if (onDone != null) TextButton(onClick = onDone) { Text("Done", color = P.Accent, style = SlothType.Small) }
                IconButton(onClick = onLeave) {
                    Icon(Icons.Outlined.FullscreenExit, contentDescription = "Leave full screen", tint = P.Text)
                }
            }
            SelectionBar(ui, vm, Modifier)
        }
        if (!onePill) FloatingPill(
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.displayCutout).padding(bottom = 12.dp)
                .graphicsLayer { this.alpha = alpha }
        ) { PageSteps(ui, vm) }
        // As beside the tool rail: with a pen on a big screen, your pens on the right edge.
        if (wide && ui.penSeen) PenPalette(
            ui, vm, drawing, Modifier.align(Alignment.CenterEnd).windowInsetsPadding(WindowInsets.displayCutout).padding(end = 12.dp)
        )
    }
}

/** (2.88) The colour and width, as on the phone's tool row: a tap opens their sheet. */
@Composable
private fun ColourButton(ui: NotepadUi, vm: NotepadViewModel) {
    var options by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { options = true }, modifier = Modifier.semantics { contentDescription = "Colour, width and finger drawing" }) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(penArgb(ui))).border(1.dp, P.Muted, CircleShape))
    }
    if (options) OptionsSheet(ui, vm, onDismiss = { options = false })
}

/** (2.88) ‹ page › in full screen; past the last page, + adds one, so writing needn't stop. */
@Composable
private fun PageSteps(ui: NotepadUi, vm: NotepadViewModel) {
    val doc = ui.doc ?: return
    val count = doc.pages.size
    IconButton(onClick = { vm.goToPage(ui.page - 1) }, enabled = ui.page > 0) {
        Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous page", tint = if (ui.page > 0) P.Text else P.Border)
    }
    Text(
        "${ui.page + 1}/$count", color = P.Muted, style = SlothType.Small, maxLines = 1, softWrap = false,
        modifier = Modifier.semantics { contentDescription = "Page ${ui.page + 1} of $count" }
    )
    if (ui.page < doc.pages.lastIndex) IconButton(onClick = { vm.goToPage(ui.page + 1) }) {
        Icon(Icons.Outlined.ChevronRight, contentDescription = "Next page", tint = P.Text)
    } else if (ui.onPaper) IconButton(onClick = {}, enabled = false) {
        // (2.94) A PDF's pages are its own: no page to add after its last.
        Icon(Icons.Outlined.ChevronRight, contentDescription = "Next page", tint = P.Border)
    } else IconButton(onClick = vm::addPage) {
        Icon(Icons.Outlined.Add, contentDescription = "Add a page", tint = P.Accent)
    }
}

/**
 * (2.83) The big tablet's pen palette, on the right edge of the page: your pens (a tap takes one;
 * hold to take it off), the eraser and the lasso, and + to keep the pen in hand. It fades to 30%
 * while the pen draws and comes back when it lifts, so it never hides the line you're making.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PenPalette(ui: NotepadUi, vm: NotepadViewModel, drawing: Boolean, modifier: Modifier) {
    val alpha by androidx.compose.animation.core.animateFloatAsState(if (drawing) 0.3f else 1f, label = "palette")
    val dark = InkRules.isDark(ui.paperArgb)
    Column(
        modifier.graphicsLayer { this.alpha = alpha }.clip(SlothShapes.Round).background(P.Elevated).border(1.dp, P.Control, SlothShapes.Round)
            // (2.95.12) It scrolls where the page is too short for it (a split screen, the keyboard up).
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ui.presets.forEachIndexed { i, p ->
            val on = ui.tool == p.tool && ui.argb == p.argb && (p.argb != 0 || ui.colour == p.colour) && ui.width == p.width
            val argb = if (p.argb != 0) p.argb else InkRules.inkArgb(p.colour, dark)
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(if (on) P.AccentSoft else Color.Transparent)
                    .border(if (on) 1.5.dp else 0.dp, if (on) P.Accent else Color.Transparent, CircleShape)
                    .combinedClickable(role = Role.Button, onClick = { vm.usePreset(p) }, onLongClick = { vm.removePreset(i) })
                    .semantics { selected = on; contentDescription = "${p.tool.label}, ${p.colour.label}. Hold to take it off" },
                contentAlignment = Alignment.Center
            ) {
                val dot = (10 + 6 * p.width).coerceIn(10f, 28f).dp
                Box(Modifier.size(dot).clip(CircleShape).background(Color(argb)).border(1.dp, P.Muted, CircleShape))
            }
        }
        HorizontalDivider(color = P.Border, modifier = Modifier.width(28.dp))
        ToolButton(InkTool.ERASER, ui.tool == InkTool.ERASER, labelled = false) { vm.setTool(InkTool.ERASER) }
        ToolButton(InkTool.SELECT, ui.tool == InkTool.SELECT, labelled = false) { vm.setTool(InkTool.SELECT) }
        if (ui.tool.inks) {
            IconButton(onClick = vm::keepPreset) { Icon(Icons.Outlined.Add, contentDescription = "Keep this pen on the palette", tint = P.Muted) }
        }
    }
}

@Composable
private fun ToolButton(tool: InkTool, on: Boolean, labelled: Boolean, onClick: () -> Unit) {
    val side: Dp = if (labelled) 56.dp else 44.dp
    Column(
        Modifier.size(side).clip(SlothShapes.Field)
            .background(if (on) P.AccentSoft else Color.Transparent)
            .border(1.dp, if (on) P.Accent else Color.Transparent, SlothShapes.Field)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = on; contentDescription = tool.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(InkIcons.of(tool), contentDescription = null, tint = if (on) P.Accent else P.Muted, modifier = Modifier.size(22.dp))
        if (labelled) Text(tool.label, color = if (on) P.Accent else P.Muted, style = SlothType.Label, maxLines = 1)
    }
}

@Composable
private fun ShapeButton(shape: ShapeKind, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(SlothShapes.Field).background(if (on) P.AccentSoft else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).semantics { selected = on; contentDescription = shape.label },
        contentAlignment = Alignment.Center
    ) { Icon(InkIcons.of(shape), contentDescription = null, tint = if (on) P.Accent else P.Muted, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun Swatch(c: InkColour, ui: NotepadUi, vm: NotepadViewModel, dot: Dp = 32.dp) {
    val on = ui.argb == 0 && ui.colour == c
    val argb = InkRules.inkArgb(c, InkRules.isDark(ui.paperArgb))
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button) { vm.setColour(c) }
            .semantics { selected = on; contentDescription = "${c.label} ink" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(dot).clip(CircleShape).border(if (on) 3.dp else 1.dp, if (on) P.Accent else P.Border, CircleShape)
                .padding(if (on) 5.dp else 0.dp).clip(CircleShape).background(Color(argb))
        )
    }
}

/** The width and whether a finger draws, over the corner of a wide page. */
@Composable
private fun SizeBar(ui: NotepadUi, vm: NotepadViewModel, modifier: Modifier, compact: Boolean = false) {
    // (2.77) One line, always: squeezed, its words would wrap a letter at a time and the round
    // ends would make it a tall circle. [compact] (a phone upright) leaves the sizes to the
    // colour and width button above, and the finger switch to its icon.
    Row(
        modifier.heightIn(max = 52.dp).clip(SlothShapes.Round).background(P.Elevated).border(1.dp, P.Border, SlothShapes.Round).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!compact && (ui.tool.inks || ui.tool == InkTool.SHAPES)) {
            Text("Size", color = P.Muted, style = SlothType.Small, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 6.dp, end = 2.dp))
            InkSize.entries.forEach { s -> SizeDot(s, ui.size == s && ui.width == s.scale) { vm.setSize(s) } }
            VerticalDivider(color = P.Border, modifier = Modifier.height(20.dp).padding(horizontal = 4.dp))
        }
        val finger = if (ui.fingerDraws) "Finger draws" else "Finger moves"
        Row(
            Modifier.heightIn(min = 44.dp).widthIn(min = 44.dp).clip(SlothShapes.Round).clickable(role = Role.Button) { vm.setFingerDraws(!ui.fingerDraws) }
                .semantics { contentDescription = "$finger. Tap to change." }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            Icon(Icons.Outlined.TouchApp, contentDescription = null, tint = if (ui.fingerDraws) P.Accent else P.Muted, modifier = Modifier.size(18.dp))
            if (!compact) Text(finger, color = if (ui.fingerDraws) P.Accent else P.Muted, style = SlothType.Small, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun SizeDot(s: InkSize, on: Boolean, onClick: () -> Unit) {
    val dot = when (s) {
        InkSize.FINE -> 4.dp
        InkSize.MEDIUM -> 8.dp
        InkSize.BOLD -> 13.dp
    }
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = on; contentDescription = s.label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (on) P.AccentSoft else Color.Transparent)
                .border(1.dp, if (on) P.Accent else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center
        ) { Box(Modifier.size(dot).clip(CircleShape).background(if (on) P.Accent else P.Muted)) }
    }
}

/** Duplicate and Delete for what the lasso holds. */
@Composable
private fun SelectionBar(ui: NotepadUi, vm: NotepadViewModel, modifier: Modifier) {
    if (ui.tool != InkTool.SELECT || ui.selection.isEmpty()) return
    Row(
        modifier.clip(SlothShapes.Round).background(P.Elevated).border(1.dp, P.Border, SlothShapes.Round).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${ui.selection.size} selected · drag to move, corners to size, ○ to turn",
            color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(horizontal = 8.dp).widthIn(max = 220.dp)
        )
        IconButton(onClick = vm::duplicateSelection) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate", tint = P.Text) }
        // (2.73) Mirror it, or put it on another layer.
        IconButton(onClick = { vm.flipSelection(sideways = true) }) { Icon(Icons.Outlined.Flip, contentDescription = "Flip left to right", tint = P.Text) }
        IconButton(onClick = { vm.flipSelection(sideways = false) }) {
            Icon(Icons.Outlined.Flip, contentDescription = "Flip top to bottom", tint = P.Text, modifier = Modifier.rotate(90f))
        }
        val others = ui.current?.layers.orEmpty().filter { it.id != ui.activeLayer && it.visible && !it.locked }
        if (others.isNotEmpty()) {
            var toLayer by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { toLayer = true }) { Icon(Icons.Outlined.Layers, contentDescription = "Move to another layer", tint = P.Text) }
                DropdownMenu(expanded = toLayer, onDismissRequest = { toLayer = false }, modifier = Modifier.background(P.Elevated)) {
                    others.asReversed().forEach { l ->
                        DropdownMenuItem(text = { Text("To “${l.name}”", color = P.Text) }, onClick = { toLayer = false; vm.selectionToLayer(l.id) })
                    }
                }
            }
        }
        IconButton(onClick = vm::deleteSelection) { Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = P.Text) }
        IconButton(onClick = { vm.select(emptySet()) }) { Icon(Icons.Outlined.Close, contentDescription = "Done", tint = P.Muted) }
    }
}

// Pages.

/** The tablet's right-hand strip: (2.72) its pages, or the open page's layers. */
@Composable
private fun PageStrip(ui: NotepadUi, vm: NotepadViewModel, tab: StripTab, onTab: (StripTab) -> Unit, onLayerActions: (String) -> Unit, modifier: Modifier) {
    val doc = ui.doc ?: return
    Column(modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Underlines(StripTab.entries.map { it.label }, tab.ordinal) { onTab(StripTab.entries[it]) }
        when (tab) {
            StripTab.PAGES -> {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(doc.pages, key = { _, p -> p.id }) { i, p ->
                        PageThumb(doc, i, i == ui.page) { vm.goToPage(i) }
                    }
                }
                SlothButton("+ Page", modifier = Modifier.fillMaxWidth()) { vm.addPage() }
            }
            StripTab.LAYERS -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                LayerList(ui, vm, compact = true, onActions = onLayerActions)
            }
        }
    }
}

@Composable
private fun PageThumb(doc: InkDoc, index: Int, on: Boolean, onClick: () -> Unit) {
    val page = doc.pages[index]
    // Drawn again when this page's strokes change (a new list), its lines or the paper.
    // (2.72) The page itself: its layers' visibility and opacity change the picture too.
    val picture by produceState<ImageBitmap?>(null, page.id, System.identityHashCode(page), page.template, doc.paper, doc.paperArgb) {
        value = withContext(Dispatchers.Default) { runCatching { InkPainter.picture(doc, index, THUMB_WIDTH)?.asImageBitmap() }.getOrNull() }
    }
    Box(
        // (2.76) In the page's own shape.
        Modifier.fillMaxWidth().aspectRatio(InkRules.width(page) / InkRules.height(page)).clip(SlothShapes.Row)
            .background(Color(InkRules.paperArgb(doc)))
            .border(if (on) 2.dp else 1.dp, if (on) P.Accent else P.Border, SlothShapes.Row)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = on; contentDescription = "Page ${index + 1}" }
    ) {
        picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
        Text(
            "${index + 1}", color = P.Faint, style = SlothType.Label,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
        )
    }
}

@Composable
private fun PageRow(ui: NotepadUi, vm: NotepadViewModel, onLayers: () -> Unit) {
    val doc = ui.doc ?: return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // (2.77) Read here: the Row below hides maxWidth. Under 640 dp (a phone upright) the row
        // keeps to what fits: the sizes are in the colour and width button at the top.
        val compact = maxWidth < 640.dp
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp, max = 60.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.goToPage(ui.page - 1) }, enabled = ui.page > 0) {
                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous page", tint = if (ui.page > 0) P.Text else P.Border)
            }
            Text(
                if (compact) "${ui.page + 1} / ${doc.pages.size}" else "Page ${ui.page + 1} of ${doc.pages.size}",
                color = P.Muted, style = SlothType.Small, maxLines = 1, softWrap = false,
                modifier = Modifier.semantics { contentDescription = "Page ${ui.page + 1} of ${doc.pages.size}" }
            )
            IconButton(onClick = { vm.goToPage(ui.page + 1) }, enabled = ui.page < doc.pages.lastIndex) {
                Icon(Icons.Outlined.ChevronRight, contentDescription = "Next page", tint = if (ui.page < doc.pages.lastIndex) P.Text else P.Border)
            }
            Spacer(Modifier.weight(1f))
            SizeBar(ui, vm, Modifier, compact = compact)
            Spacer(Modifier.width(6.dp))
            // (2.72) The page's layers, marked when the one chosen can't take ink.
            IconButton(onClick = onLayers) {
                Icon(
                    Icons.Outlined.Layers, contentDescription = "Layers" + (blockedLayer(ui)?.let { ": ${it.name} is ${if (!it.visible) "hidden" else "locked"}" } ?: ""),
                    tint = if (blockedLayer(ui) != null) P.Warning else P.Text
                )
            }
            IconButton(onClick = vm::addPage) { Icon(Icons.Outlined.Add, contentDescription = "Add a page", tint = P.Accent) }
        }
    }
}

// Sheets.

/** The width as a word when it's one of the three, else its scale ("×1.3"). */
private fun widthLabel(ui: NotepadUi): String = InkSize.entries.firstOrNull { it.scale == ui.width }?.label ?: "×" + "%.1f".format(ui.width)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionsSheet(ui: NotepadUi, vm: NotepadViewModel, onDismiss: () -> Unit) {
    var more by rememberSaveable { mutableStateOf(false) }
    if (more) {
        ColourSheet(ui, vm, onDismiss = { more = false; onDismiss() })
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(ui.tool.label, color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            if (ui.tool == InkTool.SHAPES) {
                SectionLabel("Shape")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShapeKind.entries.forEach { k -> SlothChip(k.label, on = ui.shape == k) { vm.setShape(k) } }
                }
                // (2.76) Boxes and ovals filled with their colour (its see-through too).
                FillRow(ui, vm)
            }
            if (ui.tool.inks || ui.tool == InkTool.SHAPES) {
                SectionLabel("Colour")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    InkColour.entries.forEach { c -> Swatch(c, ui, vm, dot = 36.dp) }
                    MoreColours(ui) { more = true }
                }
                SectionLabel("Width")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    InkSize.entries.forEach { s -> SlothChip(s.label, on = ui.size == s && ui.width == s.scale) { vm.setSize(s) } }
                }
                SlothLink("Any colour, any width, see-through") { more = true }
            }
            if (ui.tool == InkTool.ERASER) {
                SectionLabel("Eraser")
                EraserOptions(ui, vm)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Finger draws", color = P.Text, style = SlothType.Body)
                    Text(
                        if (ui.fingerDraws) "One finger writes; two move and zoom." else "A pen writes; your finger moves and zooms the page.",
                        color = P.Muted, style = SlothType.Small
                    )
                }
                Switch(
                    checked = ui.fingerDraws, onCheckedChange = vm::setFingerDraws,
                    colors = SwitchDefaults.colors(checkedTrackColor = P.Accent, checkedThumbColor = P.OnAccent)
                )
            }
            SlothLink("Read my writing") { onDismiss(); vm.readWriting() }
        }
    }
}

/** (2.76) Filled boxes and ovals, on or off. */
@Composable
private fun FillRow(ui: NotepadUi, vm: NotepadViewModel) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Filled", color = P.Text, style = SlothType.Body)
            Text("Boxes and ovals filled with their colour; see-through makes the fill lighter.", color = P.Muted, style = SlothType.Small)
        }
        Switch(
            checked = ui.fillShapes, onCheckedChange = vm::setFillShapes,
            colors = SwitchDefaults.colors(checkedTrackColor = P.Accent, checkedThumbColor = P.OnAccent)
        )
    }
}

/** (2.76) The page's size (new pages, and this one while it's empty), and guides over the paper. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SizeAndGuides(ui: NotepadUi, vm: NotepadViewModel) {
    val page = ui.current
    Text("Size", color = P.Text, style = SlothType.Heading, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PageSize.entries.forEach { s -> SlothChip(s.label, on = ui.pageSize == s) { vm.setPageSize(s) } }
    }
    Text(
        when {
            page == null -> "For new pages."
            page.trace != null -> "For new pages: a trace sheet stays A4."
            InkRules.isEmpty(page) -> "For new pages, and this one while it's empty. This page: ${page.size.label}."
            else -> "For new pages. This page has writing, so it stays ${page.size.label}."
        } + if (ui.pageSize == PageSize.LONG) " A long page grows as you write, to about twice A4." else "",
        color = P.Muted, style = SlothType.Small
    )
    Text("Guides", color = P.Text, style = SlothType.Heading, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
    Text("Drawn over the paper to line things up; never saved in the drawing or its pictures.", color = P.Muted, style = SlothType.Small)
    val g = ui.guides
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GuideKind.entries.forEach { k -> SlothChip(k.label, on = g.kind == k) { vm.setGuides(g.copy(kind = k)) } }
    }
    // (2.79) The ruler, with or without a grid or dots.
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Ruler", color = P.Text, style = SlothType.Body)
            Text(
                "A straightedge on the page: one finger moves it, a second turns it (it settles on 15° steps). Start a line at either long edge and it comes out straight along it. Hold it with a finger while the pen draws.",
                color = P.Muted, style = SlothType.Small
            )
        }
        Switch(
            checked = g.ruler, onCheckedChange = vm::setRuler,
            colors = SwitchDefaults.colors(checkedTrackColor = P.Accent, checkedThumbColor = P.OnAccent)
        )
    }
    if (g.kind != GuideKind.NONE) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Spacing", color = P.Muted, style = SlothType.Small)
            GuideSpacing.entries.forEach { sp -> SlothChip(sp.label, on = g.spacing == sp, spoken = "Spacing ${sp.label}") { vm.setGuides(g.copy(spacing = sp)) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Snap to them", color = P.Text, style = SlothType.Body)
                Text("A shape's ends, from Shapes or a line held still, land on the nearest guide.", color = P.Muted, style = SlothType.Small)
            }
            Switch(
                checked = g.snap, onCheckedChange = { vm.setGuides(g.copy(snap = it)) },
                colors = SwitchDefaults.colors(checkedTrackColor = P.Accent, checkedThumbColor = P.OnAccent)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaperSheet(ui: NotepadUi, vm: NotepadViewModel, onDismiss: () -> Unit, onTrace: () -> Unit) {
    val doc = ui.doc ?: return
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Paper", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            Text("For this note. Ink flips to suit: black writing turns white on dark paper.", color = P.Muted, style = SlothType.Small)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Paper.entries.filter { it != Paper.MORE }.forEach { p ->
                    PaperDot(Color(p.argb), p.label, doc.paper == p) { vm.setPaper(p) }
                }
            }
            SectionLabel("More colours")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InkRules.MORE_PAPERS.forEachIndexed { i, argb ->
                    PaperDot(Color(argb), "Colour ${i + 1}", doc.paper == Paper.MORE && (doc.paperArgb or OPAQUE) == argb) { vm.setPaper(Paper.MORE, argb) }
                }
            }
            SizeAndGuides(ui, vm)
            PaperExtras(ui, vm, onTrace)
        }
    }
}

/** (2.22) The printed lines: for this page or every page, by group, each drawn as it will look. */
@Composable
private fun PaperExtras(ui: NotepadUi, vm: NotepadViewModel, onTrace: () -> Unit) {
    val current = InkTemplate.of(ui.current?.template)
    var everyPage by rememberSaveable { mutableStateOf(false) }
    val pages = ui.doc?.pages?.size ?: 1
    Text("Lines", color = P.Text, style = SlothType.Heading, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
    if (pages > 1) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (everyPage) "For all $pages pages" else "For this page", color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
            Text("Every page", color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(end = 8.dp))
            Switch(
                checked = everyPage, onCheckedChange = { everyPage = it },
                colors = SwitchDefaults.colors(checkedTrackColor = P.Accent, checkedThumbColor = P.OnAccent)
            )
        }
    }
    TemplateGroup.entries.forEach { g ->
        SectionLabel(g.label)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // (2.23) The trace sheet leads the Chinese and Japanese row: it makes pages rather than lines.
            if (g == TemplateGroup.CJK) TraceTile(ui.paperArgb, onTrace)
            InkTemplate.entries.filter { it.group == g }.forEach { t ->
                TemplateTile(t, ui.paperArgb, t == current) { vm.setTemplate(t, everyPage) }
            }
        }
    }
    Text(
        "A new page takes the lines of the page you're on; a new note starts with the ones you chose last.",
        color = P.Faint, style = SlothType.Small
    )
}

@Composable
private fun TemplateTile(t: InkTemplate, paperArgb: Int, on: Boolean, onClick: () -> Unit) {
    val dark = InkRules.isDark(paperArgb)
    Column(
        Modifier.width(80.dp).clip(SlothShapes.Row).clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = on; contentDescription = t.spoken }.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(InkRules.PAGE_W / InkRules.PAGE_H).clip(SlothShapes.Tag)
                .border(if (on) 2.dp else 1.dp, if (on) P.Accent else P.Border, SlothShapes.Tag)
        ) {
            val k = size.width / InkRules.PAGE_W
            drawIntoCanvas { c ->
                val native = c.nativeCanvas
                native.drawColor(paperArgb)
                native.save()
                native.scale(k, k)
                InkPainter.drawTemplate(native, t, dark, k)
                native.restore()
            }
        }
        Text(t.label, color = if (on) P.Accent else P.Muted, style = SlothType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PaperDot(colour: Color, label: String, on: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(SlothShapes.Row).clickable(role = Role.Button, onClick = onClick).semantics { selected = on; role = Role.Button }.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(colour).border(if (on) 3.dp else 1.dp, if (on) P.Accent else P.BorderStrong, CircleShape))
        Text(label, color = if (on) P.Accent else P.Muted, style = SlothType.Label, maxLines = 1)
    }
}

/** (2.23) The tile that opens the trace sheet builder, drawn as a small sheet. */
@Composable
private fun TraceTile(paperArgb: Int, onClick: () -> Unit) {
    val dark = InkRules.isDark(paperArgb)
    val sample = remember { TraceSheet(listOf(TraceRow("水"), TraceRow("火"), TraceRow("木")), InkTemplate.MI.id, 2, TraceReadings.NONE.id) }
    Column(
        Modifier.width(80.dp).clip(SlothShapes.Row).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Trace sheet: make pages of characters to write over" }.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(InkRules.PAGE_W / InkRules.PAGE_H).clip(SlothShapes.Tag)
                .border(1.dp, P.Accent, SlothShapes.Tag)
        ) {
            val k = size.width / InkRules.PAGE_W
            drawIntoCanvas { c ->
                val native = c.nativeCanvas
                native.drawColor(paperArgb)
                native.save()
                native.scale(k, k)
                InkPainter.drawTrace(native, sample, dark, k)
                native.restore()
            }
        }
        Text("Trace sheet…", color = P.Accent, style = SlothType.Label, maxLines = 1)
    }
}

/**
 * (2.23) Making a trace sheet: the characters (typed, pasted or from your flashcards), the squares,
 * how many grey copies to write over, and which readings to print.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TraceBuilderSheet(vm: NotepadViewModel, onDismiss: () -> Unit) {
    val defaults = remember { vm.traceDefaults() }
    var text by rememberSaveable { mutableStateOf("") }
    var square by rememberSaveable { mutableStateOf(defaults.first) }
    var traces by rememberSaveable { mutableStateOf(defaults.second) }
    var readings by rememberSaveable { mutableStateOf(defaults.third) }
    val scope = rememberCoroutineScope()
    val count = TraceRules.chars(text).size
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Trace sheet", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            Text(
                "Each character gets a row: written once in full, then in grey to write over, then empty squares to try on your own. " +
                    "Readings come from the dictionary on the device.",
                color = P.Muted, style = SlothType.Small
            )
            SlothField(
                text, { text = it }, label = "Characters to practise", placeholder = "凍檸茶",
                hint = when {
                    count == 0 -> "Chinese characters only; anything else is skipped."
                    count >= TraceRules.MAX_CHARS -> "$count characters (the most one sheet takes)"
                    else -> "$count ${if (count == 1) "character" else "characters"}"
                },
                max = 300
            )
            SlothLink("From my flashcards, due soonest first") {
                scope.launch {
                    val cards = vm.cardCharacters()
                    if (cards.isNotEmpty()) text = cards
                }
            }
            SectionLabel("Squares")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TraceRules.SQUARES.forEach { t -> SlothChip(t.label, on = square == t, spoken = t.spoken) { square = t } }
            }
            SectionLabel("Grey copies to write over")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..TraceRules.MAX_TRACES).forEach { n -> SlothChip("$n", on = traces == n) { traces = n } }
            }
            SectionLabel("Readings")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TraceReadings.entries.forEach { r -> SlothChip(r.label, on = readings == r) { readings = r } }
            }
            SlothButton("Make sheet", primary = true, enabled = count > 0, modifier = Modifier.fillMaxWidth()) {
                vm.makeTraceSheet(text, square, traces, readings)
                onDismiss()
            }
        }
    }
}

/** What the reader found on the page, to copy or use as the note's words. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadSheet(ui: NotepadUi, vm: NotepadViewModel, onUseText: ((String) -> Unit)?) {
    if (!ui.reading && ui.readText == null) return
    val clipboard = LocalClipboardManager.current
    ModalBottomSheet(onDismissRequest = vm::closeReading, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Your writing", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            val text = ui.readText
            when {
                ui.reading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = P.Accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Reading the page on the device…", color = P.Muted, style = SlothType.Body)
                }
                text.isNullOrBlank() -> Text(
                    "No words found. Neat print reads best; drawings and joined-up writing may not read at all.",
                    color = P.Muted, style = SlothType.Body
                )
                else -> {
                    SelectionContainer { Text(text, color = P.Text, style = SlothType.Body) }
                    Text("Read on the device. Check it: handwriting reads less surely than print.", color = P.Faint, style = SlothType.Small)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SlothButton("Copy") { clipboard.setText(AnnotatedString(text)) }
                        if (onUseText != null) SlothButton("Use as typed words", primary = true) { onUseText(text); vm.closeReading() }
                    }
                }
            }
        }
    }
}

private const val THUMB_WIDTH = 240
private const val OPAQUE = 0xFF000000.toInt()
