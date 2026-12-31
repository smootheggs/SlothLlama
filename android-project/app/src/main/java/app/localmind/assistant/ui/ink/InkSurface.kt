package app.localmind.assistant.ui.ink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import app.localmind.assistant.domain.ink.InkBox
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.GuideKind
import app.localmind.assistant.domain.ink.Guides
import app.localmind.assistant.domain.ink.InkGeometry
import app.localmind.assistant.domain.ink.InkGuides
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkPhoto
import app.localmind.assistant.domain.ink.InkRulers
import app.localmind.assistant.domain.ink.Ruler
import app.localmind.assistant.domain.ink.InkPoint
import app.localmind.assistant.domain.ink.InkTools
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkSize
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.Paper
import app.localmind.assistant.domain.ink.PressureFeel
import app.localmind.assistant.domain.ink.FingerTap
import app.localmind.assistant.domain.ink.FingerTaps
import app.localmind.assistant.domain.ink.PalmRules
import app.localmind.assistant.domain.ink.Smoothing
import app.localmind.assistant.domain.ink.StreamLine
import app.localmind.assistant.domain.ink.ShapeKind
import java.util.IdentityHashMap
import kotlin.math.hypot

/**
 * (2.21) The notepad's page on screen: the paper and finished strokes drawn underneath, and Jetpack
 * Ink's [InProgressStrokesView] on top, which draws the stroke under the pen with the least delay
 * the screen allows. Every touch comes here first, so this decides what each pointer does:
 *
 * - A pen writes with the chosen tool. Its eraser end, or its side button held, erases.
 * - (2.89) A touch is a resting palm, and ignored, while a pen is down or hovering over the page,
 *   for a moment after it was last near, when it's as wide as a palm, and when Android says so
 *   (FLAG_CANCELED as it lifts: what it drew is taken back). A palm that moved the page just
 *   before the pen landed puts the page back.
 * - (2.89) The line is steadied as it's drawn ([smoothing], Procreate's StreamLine), and ends
 *   where the pen lifted. Two fingers tapped together undo; three redo.
 * - A finger writes only when "Finger draws" is on (until a pen is first used here, and on a
 *   phone); otherwise one finger moves the page. Two fingers always move and zoom, and a stroke
 *   the first finger began is taken back.
 *
 * Finished strokes go to [listener]; the screen's state comes back through [show].
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class InkSurface(context: Context) : FrameLayout(context) {

    interface Listener {
        fun onStroke(stroke: InkStroke)
        fun onErase(indices: Set<Int>)
        fun onSelect(indices: Set<Int>)
        fun onMove(indices: Set<Int>, dx: Float, dy: Float)
        fun onPenSeen()
        /** (2.72) A stroke was started on a hidden or locked layer, so nothing was drawn. */
        fun onLayerBlocked()
        /** (2.73) The eraser rubbed out parts: each touched stroke's index, with what's left of it. */
        fun onErasePart(pieces: Map<Int, List<InkStroke>>)
        /** (2.73) The selection was sized or turned with its handles. */
        fun onTurn(indices: Set<Int>, turn: InkTools.Turn)
        /** (2.73) A stroke held still at its end, as drawn and as the shape it became. */
        fun onStraightened(drawn: InkStroke, shape: InkStroke, kind: ShapeKind)
        /** (2.76) The eyedropper took the colour under the pen (opaque). */
        fun onPicked(argb: Int)
        /** (2.79) The ruler was moved or turned and let go here. */
        fun onRuler(ruler: Ruler)
        /** (2.83) A stroke began ([on]) or every drawing pointer lifted: the pen palette fades meanwhile. */
        fun onDrawing(on: Boolean) {}
        /** (2.86.2) Two fingers let go at [zoom] (1 = the page fits the width). */
        fun onZoomed(zoom: Float) {}
        /** (2.89) Two fingers tapped (undo), or three (redo). */
        fun onFingerTap(tap: FingerTap) {}
    }

    var listener: Listener? = null
    private var drawing = false

    // What the pen does now.
    var tool: InkTool = InkTool.PEN
    var colour: InkColour = InkColour.INK
    var size: InkSize = InkSize.MEDIUM
    var shape: ShapeKind = ShapeKind.LINE
    var fingerDraws: Boolean = true
    /** (2.73) The pen's own colour (0: [colour] for this paper), width scale and see-through. */
    var argb: Int = 0
    var penWidth: Float = 1f
    var penOpacity: Float = 1f
    var eraseMode: InkTools.EraseMode = InkTools.EraseMode.WHOLE
    var eraserSize: InkTools.EraserSize = InkTools.EraserSize.MEDIUM
    /** (2.76) Guides over the paper (never saved), and whether shapes snap to them. */
    var guides: Guides = Guides()
        set(value) {
            if (field != value) { field = value; dry.invalidate() }
        }
    /** (2.76) How the pen's pressure becomes ink, applied as it's written. */
    var feel: PressureFeel = PressureFeel.NORMAL
    /** (2.89) How much a line is steadied as it's drawn. */
    var smoothing: Smoothing = Smoothing.LIGHT
    /** (2.76) Boxes and ovals from Shapes come out filled. */
    var fillShapes: Boolean = false
    /** (2.76) The next touch picks a colour off the page instead of drawing. */
    var picking: Boolean = false
    /** (2.79) Where the ruler lies (null: its first place on this page), when [Guides.ruler] is on. */
    var ruler: Ruler? = null
        set(value) {
            if (field != value) { field = value; dry.invalidate() }
        }
    /** (2.76) The note's photos, for its photo layers. */
    var photos: List<InkPhoto> = emptyList()
        set(value) {
            if (field !== value) { field = value; dry.invalidate() }
        }

    /** (2.72) The layer new strokes go on. */
    var layer: String = InkRules.BASE_LAYER
        set(value) {
            field = value
            inProgress.alpha = page.layers.firstOrNull { it.id == value }?.opacity ?: 1f
        }
    private var penSeen = false

    /**
     * (2.94) A picture drawn under the writing, fitted to the page (a PDF's page, to write on);
     * null for none. It's only shown: nothing of it is kept with the writing.
     */
    var underlay: android.graphics.Bitmap? = null
        set(v) {
            if (v === field) return
            field = v
            dry.invalidate()
        }

    /** (2.94) The page's height in units when its shape comes from outside (a PDF page's); NaN otherwise. */
    var fixedHeight: Float = Float.NaN
        set(v) {
            if (v == field || (v.isNaN() && field.isNaN())) return
            field = v
            measurePage()
        }

    // What's on the page, from the screen.
    private var page: InkPage = InkRules.newPage("none")
    private var strokes: List<InkStroke> = emptyList()
    private var paperArgb = Paper.WHITE.argb
    private var dark = false
    private var selection: Set<Int> = emptySet()
    /** (2.76) The page's size in units: a long page's height follows its writing. */
    private var pageW = InkRules.PAGE_W
    private var pageH = InkRules.PAGE_H
    private var deskArgb = Paper.GREY.argb
    private var accentArgb = InkColour.GREEN.onDark

    private val renderer = CanvasStrokeRenderer.create()
    private val cache = IdentityHashMap<InkStroke, Stroke>()
    private val inProgress = InProgressStrokesView(context)
    private val dry = Dry(context)

    // Page units to the screen: the page fits the width (less a margin), then zoom and pan.
    private val worldToView = Matrix()
    private val viewToWorld = Matrix()
    private var zoom = 1f
    /**
     * (2.86.2) The size a page opens at: 1 fits the width; less shows it smaller, centred (on a big
     * screen, or in a wide bubble, a page that fits the width has cells too big to write in).
     */
    var restZoom = 1f
        set(v) { field = v.coerceIn(MIN_ZOOM, 1f) }
    private var panX = 0f
    private var panY = Float.NaN
    private val margin = 12f * resources.displayMetrics.density

    private enum class Role { DRAW, ERASE, LASSO, SHAPE, MOVE, SCALE, ROTATE, PAN, IGNORE, RULER_MOVE, RULER_DRAW }

    private class Active(val role: Role, val pen: Boolean, val startX: Float = 0f, val startY: Float = 0f) {
        var strokeId: InProgressStrokeId? = null
    }

    private val active = HashMap<Int, Active>()
    private val metas = HashMap<InProgressStrokeId, InkStroke>()
    /** When a pen was last down, lifting or hovering here (2.89: not only when it went down). */
    private var lastPenAt = Long.MIN_VALUE / 2
    /** (2.89) A pen hovers over the page now. */
    private var penHovering = false
    /** (2.89) Each drawing pointer's line, steadied. */
    private val lines = HashMap<Int, StreamLine>()
    private val steadied = FloatArray(2)
    /** (2.89) The page's place when one finger began moving it, to put back if it was the palm. */
    private var panBefore: FloatArray? = null
    // (2.89) A tap of several fingers: when the first went down, how many, how far they moved.
    private var tapStart = 0L
    private var tapFingers = 0
    private var tapTravel = 0f
    private var tapSpoiled = false
    private val tapDown = HashMap<Int, Pair<Float, Float>>()
    private val tapSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop * 1.5f
    /** Screen pixels in a millimetre, to tell a palm by its width. */
    private val pxPerMm = resources.displayMetrics.xdpi / 25.4f

    // The eraser's sweep, the lasso, the shape being drawn, the selection being moved.
    private val erasing = HashSet<Int>()
    /** (2.73) Part erasing: each touched stroke's index, with what's left of it so far. */
    private val parts = HashMap<Int, List<InkStroke>>()
    /** (2.73) The selection's handles being dragged: the turn so far, about the box's centre. */
    private var turn: InkTools.Turn? = null
    /** (2.73) The stroke under the pen, as its points arrive, to straighten it if it's held still. */
    private val held = ArrayList<InkPoint>()
    private var heldStart = 0L
    private var heldLastMove = 0L
    private var heldShape: InkTools.Straight? = null
    private var heldMeta: InkStroke? = null
    private var heldPid = -1
    /** (2.72) The strokes the eraser and the lasso may take: on shown, unlocked layers. */
    private var reachable: Set<Int> = emptySet()
    private val lasso = ArrayList<Float>()
    private var shapeEnd: Pair<Float, Float>? = null
    private var shapeStart: Pair<Float, Float>? = null
    private var moveDx = 0f
    private var moveDy = 0f
    // (2.79) The ruler: where it lies as fingers move it, the fingers on it, and a line along its edge.
    private var rulerLive: Ruler? = null
    private var rulerStart: Ruler? = null
    private val rulerFingers = LinkedHashMap<Int, Pair<Float, Float>>()
    private var rulerGrip: FloatArray? = null
    private var rulerEdge = 0
    private var rulerFrom: Pair<Float, Float>? = null
    private var rulerTo: Pair<Float, Float>? = null

    /** The ruler as it lies now: being moved, or as set, or its first place. */
    private fun rulerNow(): Ruler = rulerLive ?: ruler ?: InkRulers.start(pageW, pageH)

    // Two-finger moving and zooming.
    private var gestureFresh = true
    private var lastFx = 0f
    private var lastFy = 0f
    private var lastSpan = 0f

    private val finished = object : InProgressStrokesFinishedListener {
        override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
            val added = ArrayList<InkStroke>()
            for ((id, stroke) in strokes) {
                val meta = metas.remove(id) ?: continue
                val ink = InkBrushes.fromInk(stroke, meta) ?: continue
                cache[ink] = stroke
                added += ink
            }
            // Drawn underneath in this same frame, then taken off the top layer: no flicker.
            this@InkSurface.strokes = this@InkSurface.strokes + added
            measurePage()
            dry.invalidate()
            inProgress.removeFinishedStrokes(strokes.keys)
            added.forEach { listener?.onStroke(it) }
        }
    }

    init {
        addView(dry, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(inProgress, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        inProgress.addFinishedStrokesListener(finished)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    /** The screen's state: the page, its paper, what's selected, and the app's colours around it. */
    fun show(page: InkPage, paperArgb: Int, selection: Set<Int>, deskArgb: Int, accentArgb: Int, penSeen: Boolean) {
        val nowDark = InkRules.isDark(paperArgb)
        if (nowDark != dark) cache.clear()
        dark = nowDark
        this.paperArgb = paperArgb
        this.deskArgb = deskArgb
        this.accentArgb = accentArgb
        this.penSeen = penSeen
        if (page.id != this.page.id) {
            // Another page: back to its top, at the size you keep pages at.
            zoom = restZoom
            panY = Float.NaN
            cancelAll(null)
        }
        this.page = page
        this.strokes = page.strokes
        inProgress.alpha = page.layers.firstOrNull { it.id == layer }?.opacity ?: 1f
        this.selection = selection.filterTo(HashSet()) { it in page.strokes.indices }
        if (cache.size > strokes.size + 64) {
            val keep = java.util.Collections.newSetFromMap(IdentityHashMap<InkStroke, Boolean>()).apply { addAll(strokes) }
            cache.keys.retainAll(keep)
        }
        measurePage()
    }

    /** (2.76) The page's width and height as it is now (a long page grows as it's written on). */
    private fun measurePage() {
        val p = page.copy(strokes = strokes)
        val w = InkRules.width(p)
        val h = if (fixedHeight.isFinite() && fixedHeight > 0f) fixedHeight else InkRules.height(p)
        if (w != pageW || h != pageH) {
            pageW = w
            pageH = h
        }
        updateMatrix()
    }

    private fun inkFor(s: InkStroke): Stroke? = cache[s] ?: InkBrushes.toInk(s, dark)?.also { cache[s] = it }

    // The page on screen.

    private fun scale(): Float = ((width - 2 * margin).coerceAtLeast(1f) / pageW) * zoom

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateMatrix()
    }

    private fun updateMatrix() {
        if (width == 0 || height == 0) return
        val s = scale()
        val shownW = pageW * s
        val shownH = pageH * s
        panX = if (shownW + 2 * margin <= width) (width - shownW) / 2 else panX.coerceIn(width - shownW - margin, margin)
        if (panY.isNaN()) panY = margin
        panY = if (shownH + 2 * margin <= height) margin else panY.coerceIn(height - shownH - margin, margin)
        worldToView.reset()
        worldToView.postScale(s, s)
        worldToView.postTranslate(panX, panY)
        worldToView.invert(viewToWorld)
        dry.invalidate()
    }

    private val pt = FloatArray(2)

    private fun world(x: Float, y: Float): Pair<Float, Float> {
        pt[0] = x
        pt[1] = y
        viewToWorld.mapPoints(pt)
        return pt[0] to pt[1]
    }

    /** [dp] on screen, in page units. */
    private fun units(dp: Float): Float = dp * resources.displayMetrics.density / scale()

    private fun selectionBox(): InkBox? = InkGeometry.bounds(selection.mapNotNull { strokes.getOrNull(it) })

    // Touch.

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onTouchEvent(e: MotionEvent): Boolean {
        // (2.89) Any pen on the page, writing or lifting, keeps palms off for a moment after.
        for (k in 0 until e.pointerCount) if (isPen(e.getToolType(k))) lastPenAt = e.eventTime
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestUnbufferedDispatch(e)
                parent?.requestDisallowInterceptTouchEvent(true)
                down(e, e.actionIndex)
            }
            MotionEvent.ACTION_POINTER_DOWN -> down(e, e.actionIndex)
            MotionEvent.ACTION_MOVE -> move(e)
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP ->
                // (2.89) Android found this touch was a palm: whatever it did is taken back.
                if ((e.flags and MotionEvent.FLAG_CANCELED) != 0) {
                    tapSpoiled = true
                    tapEnded(e, e.getPointerId(e.actionIndex))
                    cancelPointer(e.getPointerId(e.actionIndex), e)
                } else up(e, e.actionIndex)
            MotionEvent.ACTION_CANCEL -> {
                tapSpoiled = true
                tapDown.clear()
                cancelAll(e)
            }
        }
        // (2.83) Tell the page when drawing starts and stops (only on a change).
        val drawingNow = active.values.any { it.role == Role.DRAW || it.role == Role.RULER_DRAW }
        if (drawingNow != drawing) {
            drawing = drawingNow
            listener?.onDrawing(drawingNow)
        }
        return true
    }

    /** (2.89) A pen hovering over the page (the S Pen, within a centimetre or so): palms are off. */
    override fun dispatchHoverEvent(e: MotionEvent): Boolean {
        if (isPen(e.getToolType(0))) penNear(e.actionMasked != MotionEvent.ACTION_HOVER_EXIT, e.eventTime)
        return super.dispatchHoverEvent(e)
    }

    /**
     * (2.89) A pen is [hovering] over the page at [uptimeMillis] (MotionEvent's clock), or has
     * just left. Told by [dispatchHoverEvent], and by the page around this view, as hover may
     * not reach a view inside Compose.
     */
    fun penNear(hovering: Boolean, uptimeMillis: Long) {
        lastPenAt = maxOf(lastPenAt, uptimeMillis)
        penHovering = hovering
    }

    private fun isPen(type: Int): Boolean = type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER

    /**
     * (2.89) The touch's width in millimetres, as the screen reports it; 0 (never a palm by width)
     * until a pen has been used here, so a screen that reports widths oddly can't stop fingers.
     */
    private fun widthMm(e: MotionEvent, i: Int): Float = if (!penSeen || pxPerMm <= 0f) 0f else e.getTouchMajor(i) / pxPerMm

    /** (2.89) A finger lifted from a tap being watched: the last one decides what it was. */
    private fun tapEnded(e: MotionEvent, pid: Int) {
        if (tapDown.remove(pid) == null || tapDown.isNotEmpty()) return
        FingerTaps.of(tapFingers, e.eventTime - tapStart, tapTravel, tapSlop, tapSpoiled)?.let { listener?.onFingerTap(it) }
    }

    private fun down(e: MotionEvent, i: Int) {
        val pid = e.getPointerId(i)
        val type = e.getToolType(i)
        val pen = isPen(type)
        // (2.89) A tap of fingers is watched from its first finger; a pen spoils it.
        if (pen) tapSpoiled = true
        else {
            if (tapDown.isEmpty()) {
                tapStart = e.eventTime
                tapFingers = 0
                tapTravel = 0f
                tapSpoiled = active.values.any { it.pen }
            }
            tapFingers++
            tapDown[pid] = e.getX(i) to e.getY(i)
        }
        // (2.76) The eyedropper: the colour under the pen or finger, as it's shown.
        if (picking && active.isEmpty()) {
            active[pid] = Active(Role.IGNORE, pen)
            picking = false
            listener?.onPicked(colourAt(e.getX(i), e.getY(i)))
            return
        }
        if (pen) {
            lastPenAt = e.eventTime
            if (!penSeen) {
                penSeen = true
                listener?.onPenSeen()
            }
            // A palm or finger already down is taken back; (2.79) not one holding the ruler, which
            // is how you keep it still while the pen draws along it.
            val taken = active.filterValues { !it.pen && it.role != Role.RULER_MOVE }
            // (2.89) One finger was moving the page as the pen landed: that was the palm, so the
            // page goes back where it was. (Two, a pinch, is meant, and stays.)
            val before = panBefore
            if (before != null && taken.values.count { it.role == Role.PAN } == 1) {
                zoom = before[0]
                panX = before[1]
                panY = before[2]
                updateMatrix()
            }
            taken.keys.toList().forEach { cancelPointer(it, e) }
        } else {
            val penDown = active.values.any { it.pen }
            if (PalmRules.isPalm(penDown, penHovering, e.eventTime - lastPenAt, widthMm(e, i))) {
                active[pid] = Active(Role.IGNORE, pen = false)
                tapSpoiled = true
                return
            }
            // (2.79) A finger on the ruler picks it up; a second finger, anywhere, turns it.
            if (guides.ruler) {
                val (fx, fy) = world(e.getX(i), e.getY(i))
                val holding = rulerFingers.size
                if ((holding == 0 && active.isEmpty() && rulerNow().holds(fx, fy, units(8f))) || holding == 1) {
                    active[pid] = Active(Role.RULER_MOVE, pen = false, fx, fy)
                    tapSpoiled = true
                    rulerFingers[pid] = fx to fy
                    gripRuler()
                    dry.invalidate()
                    return
                }
            }
            val fingers = active.filterValues { !it.pen && it.role != Role.IGNORE }.keys.toList()
            if (fingers.isNotEmpty() || !fingerDraws) {
                // (2.92) A second finger makes it a pinch, which is meant: nothing to put back. Kept,
                // lifting one finger and setting the pen down undid the pinch.
                panBefore = if (active.values.none { it.role == Role.PAN }) floatArrayOf(zoom, panX, panY) else null
                fingers.forEach { k ->
                    if (active[k]?.role != Role.PAN) {
                        cancelPointer(k, e)
                        active[k] = Active(Role.PAN, pen = false)
                    }
                }
                active[pid] = Active(Role.PAN, pen = false)
                gestureFresh = true
                return
            }
        }
        val (wx, wy) = world(e.getX(i), e.getY(i))
        val eraserEnd = type == MotionEvent.TOOL_TYPE_ERASER || (pen && (e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0)
        val role = when {
            eraserEnd || tool == InkTool.ERASER -> Role.ERASE
            tool == InkTool.SELECT -> handleAt(wx, wy) ?: if (selectionBox()?.contains(wx, wy, units(12f)) == true) Role.MOVE else Role.LASSO
            tool == InkTool.SHAPES -> Role.SHAPE
            // (2.79) Starting at one of the ruler's long edges: a straight line along it.
            guides.ruler && tool.inks && rulerNow().edgeNear(wx, wy, units(RULER_REACH_DP)) != null -> Role.RULER_DRAW
            else -> Role.DRAW
        }
        // (2.72) Nothing goes on a hidden or locked layer.
        if ((role == Role.DRAW || role == Role.SHAPE || role == Role.RULER_DRAW) && !InkRules.canDrawOn(page, layer)) {
            active[pid] = Active(Role.IGNORE, pen)
            listener?.onLayerBlocked()
            return
        }
        val a = Active(role, pen, wx, wy)
        active[pid] = a
        if (role == Role.ERASE || role == Role.LASSO) reachable = InkRules.editable(page.copy(strokes = strokes))
        when (role) {
            Role.DRAW -> {
                val meta = penStroke(tool)
                lines[pid] = StreamLine(smoothing)
                val id = withFeel(e, smooth = setOf(pid)) { ev ->
                    inProgress.startStroke(
                        event = ev,
                        pointerId = pid,
                        // (2.77.1) The pressure pen for a pen only: a finger gets an even line.
                        brush = InkBrushes.brushFor(meta, dark, stylus = type == MotionEvent.TOOL_TYPE_STYLUS),
                        motionEventToWorldTransform = Matrix(viewToWorld),
                        strokeToWorldTransform = Matrix()
                    )
                }
                a.strokeId = id
                metas[id] = meta
                held.clear()
                heldShape = null
                heldMeta = meta
                heldPid = pid
                heldStart = e.eventTime
                heldLastMove = e.eventTime
                held += pointOf(e, i, wx, wy, 0)
                removeCallbacks(holdCheck)
                postDelayed(holdCheck, HOLD_MS)
            }
            Role.ERASE -> {
                erasing.clear()
                eraseAt(wx, wy)
            }
            Role.LASSO -> {
                if (selection.isNotEmpty()) {
                    selection = emptySet()
                    listener?.onSelect(emptySet())
                }
                lasso.clear()
                lasso += wx
                lasso += wy
            }
            Role.SHAPE -> {
                val start = if (guides.snaps) InkGuides.snap(wx, guides.spacing) to InkGuides.snap(wy, guides.spacing) else wx to wy
                shapeStart = start
                shapeEnd = start
            }
            Role.MOVE -> {
                moveDx = 0f
                moveDy = 0f
            }
            Role.SCALE, Role.ROTATE -> turn = selectionBox()?.let { b -> InkTools.Turn((b.left + b.right) / 2, (b.top + b.bottom) / 2) }
            Role.RULER_DRAW -> {
                val r = rulerNow()
                rulerEdge = r.edgeNear(wx, wy, units(RULER_REACH_DP)) ?: 1
                val start = r.onEdge(rulerEdge, wx, wy)
                rulerFrom = start
                rulerTo = start
            }
            Role.PAN, Role.IGNORE, Role.RULER_MOVE -> Unit
        }
        dry.invalidate()
    }

    /**
     * (2.79) The ruler held by the fingers on it now: where it lay, and where they were, so a
     * finger lifted or added carries on from here without a jump.
     */
    private fun gripRuler() {
        val r = rulerNow()
        rulerStart = r
        rulerLive = r
        val f = rulerFingers.values.toList()
        rulerGrip = when (f.size) {
            0 -> null
            1 -> floatArrayOf(f[0].first, f[0].second)
            else -> floatArrayOf((f[0].first + f[1].first) / 2, (f[0].second + f[1].second) / 2, InkRulers.angleOf(f[0].first, f[0].second, f[1].first, f[1].second))
        }
    }

    /** (2.79) The ruler where the fingers on it have taken it: moved by one, moved and turned by two. */
    private fun followRuler() {
        val start = rulerStart ?: return
        val grip = rulerGrip ?: return
        val f = rulerFingers.values.toList()
        rulerLive = when {
            f.size >= 2 && grip.size == 3 -> {
                val mx = (f[0].first + f[1].first) / 2
                val my = (f[0].second + f[1].second) / 2
                val a = InkRulers.angleOf(f[0].first, f[0].second, f[1].first, f[1].second)
                start.moved(mx - grip[0], my - grip[1]).turnedTo(start.angle + (a - grip[2]))
            }
            f.size == 1 && grip.size >= 2 -> start.moved(f[0].first - grip[0], f[0].second - grip[1])
            else -> rulerLive
        }
    }

    /** (2.73) The pen as set: its tool, colour (its own, or the palette's), width, see-through and layer. */
    private fun penStroke(t: InkTool) = InkStroke(t, colour, InkTools.width(t, penWidth), emptyList(), layer = layer, opacity = penOpacity, argb = argb)

    private fun pointOf(e: MotionEvent, i: Int, wx: Float, wy: Float, t: Int): InkPoint {
        val stylus = e.getToolType(i) == MotionEvent.TOOL_TYPE_STYLUS
        return InkPoint(
            wx, wy, t,
            pressure = if (stylus) feel.apply(e.getPressure(i).coerceIn(0f, 1f)) else InkRules.NONE,
            tilt = if (stylus) e.getAxisValue(MotionEvent.AXIS_TILT, i).coerceIn(0f, (Math.PI / 2).toFloat()) else InkRules.NONE,
            orientation = if (stylus) ((e.getOrientation(i) + 2 * Math.PI.toFloat()) % (2 * Math.PI.toFloat())) else InkRules.NONE
        )
    }

    /** (2.73) The selection's handle at (x, y): a corner sizes it, the round one above turns it. */
    private fun handleAt(x: Float, y: Float): Role? {
        val b = selectionBox() ?: return null
        val pad = units(6f)
        val reach = units(HANDLE_DP + 4f)
        val corners = listOf(b.left - pad to b.top - pad, b.right + pad to b.top - pad, b.left - pad to b.bottom + pad, b.right + pad to b.bottom + pad)
        if (corners.any { (cx, cy) -> hypot(x - cx, y - cy) <= reach }) return Role.SCALE
        val (rx, ry) = rotateHandle(b)
        if (hypot(x - rx, y - ry) <= reach) return Role.ROTATE
        return null
    }

    private fun rotateHandle(b: InkBox): Pair<Float, Float> = (b.left + b.right) / 2 to b.top - units(6f) - units(ROTATE_GAP_DP)

    /**
     * (2.73) The pen has stayed still for [HOLD_MS] with a stroke under it: if the stroke is a
     * line, box or oval, it's taken off the top layer and drawn as that shape, which follows the
     * pen until it lifts (a line's end; a box or oval keeps its fit).
     */
    private val holdCheck: Runnable = Runnable { checkHold() }

    private fun checkHold() {
        val a = active[heldPid] ?: return
        if (a.role != Role.DRAW || heldShape != null) return
        val still = android.os.SystemClock.uptimeMillis() - heldLastMove
        if (still < HOLD_MS - 20) {
            // It moved since: look again once it could have been still long enough.
            postDelayed(holdCheck, HOLD_MS - still)
            return
        }
        val straight = InkTools.straighten(held) ?: return
        a.strokeId?.let { id -> inProgress.cancelStroke(id, null); metas.remove(id) }
        a.strokeId = null
        heldShape = straight
        performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        dry.invalidate()
    }

    private fun move(e: MotionEvent) {
        var panning = false
        for (i in 0 until e.pointerCount) {
            val pid = e.getPointerId(i)
            tapDown[pid]?.let { (sx, sy) -> tapTravel = maxOf(tapTravel, hypot(e.getX(i) - sx, e.getY(i) - sy)) }
            // (2.89) A touch that spreads as wide as a palm (a hand settling) is taken back.
            val now = active[pid]
            if (now != null && !now.pen && (now.role == Role.DRAW || now.role == Role.PAN) && widthMm(e, i) >= PalmRules.PALM_MM) {
                tapSpoiled = true
                cancelPointer(pid, e)
                active[pid] = Active(Role.IGNORE, pen = false)
            }
        }
        // (2.89) Every drawing pointer's points, steadied, in one copy of the event.
        val inking = active.filter { (_, a) -> a.role == Role.DRAW && a.strokeId != null }
        if (inking.isNotEmpty()) withFeel(e, smooth = inking.keys) { ev ->
            inking.forEach { (pid, a) -> a.strokeId?.let { id -> inProgress.addToStroke(ev, pid, id, null) } }
        }
        for (i in 0 until e.pointerCount) {
            val pid = e.getPointerId(i)
            val a = active[pid] ?: continue
            when (a.role) {
                Role.DRAW -> if (pid == heldPid) trackHeld(e, i)
                Role.ERASE -> {
                    for (h in 0 until e.historySize) {
                        val (hx, hy) = world(e.getHistoricalX(i, h), e.getHistoricalY(i, h))
                        eraseAt(hx, hy)
                    }
                    val (wx, wy) = world(e.getX(i), e.getY(i))
                    eraseAt(wx, wy)
                }
                Role.LASSO -> {
                    val (wx, wy) = world(e.getX(i), e.getY(i))
                    if (lasso.size < MAX_LASSO * 2) {
                        lasso += wx
                        lasso += wy
                    }
                }
                Role.SHAPE -> shapeEnd = world(e.getX(i), e.getY(i)).let { (x, y) ->
                    // (2.76) Onto the guides, when they snap.
                    if (guides.snaps) InkGuides.snap(x, guides.spacing) to InkGuides.snap(y, guides.spacing) else x to y
                }
                Role.MOVE -> {
                    val (wx, wy) = world(e.getX(i), e.getY(i))
                    moveDx = wx - a.startX
                    moveDy = wy - a.startY
                }
                Role.SCALE -> turn?.let { t ->
                    val (wx, wy) = world(e.getX(i), e.getY(i))
                    turn = t.copy(scale = InkTools.scaleFrom(t.cx, t.cy, a.startX, a.startY, wx, wy))
                }
                Role.ROTATE -> turn?.let { t ->
                    val (wx, wy) = world(e.getX(i), e.getY(i))
                    turn = t.copy(radians = InkTools.angleFrom(t.cx, t.cy, a.startX, a.startY, wx, wy))
                }
                Role.PAN -> panning = true
                Role.IGNORE -> Unit
                Role.RULER_MOVE -> rulerFingers[pid] = world(e.getX(i), e.getY(i))
                Role.RULER_DRAW -> {
                    val (wx, wy) = world(e.getX(i), e.getY(i))
                    rulerTo = rulerNow().onEdge(rulerEdge, wx, wy)
                }
            }
        }
        if (rulerFingers.isNotEmpty()) followRuler()
        if (panning) pan(e)
        dry.invalidate()
    }

    /** (2.73) The held stroke's points, and when it last moved (a shape already found follows the pen). */
    private fun trackHeld(e: MotionEvent, i: Int) {
        val (wx, wy) = world(e.getX(i), e.getY(i))
        val last = held.lastOrNull()
        if (last == null || hypot(wx - last.x, wy - last.y) > units(STILL_DP)) heldLastMove = e.eventTime
        val shape = heldShape
        if (shape != null) {
            if (shape.kind == ShapeKind.LINE) heldShape = shape.copy(x1 = wx, y1 = wy)
            return
        }
        if (held.size < MAX_HELD) held += pointOf(e, i, wx, wy, (e.eventTime - heldStart).toInt().coerceAtLeast(last?.t ?: 0))
    }

    private fun pan(e: MotionEvent) {
        val idx = active.filterValues { it.role == Role.PAN }.keys.mapNotNull { pid -> e.findPointerIndex(pid).takeIf { it >= 0 } }
        if (idx.isEmpty()) return
        val fx = idx.map { e.getX(it) }.average().toFloat()
        val fy = idx.map { e.getY(it) }.average().toFloat()
        val span = if (idx.size >= 2) hypot(e.getX(idx[0]) - e.getX(idx[1]), e.getY(idx[0]) - e.getY(idx[1])) else 0f
        if (!gestureFresh) {
            panX += fx - lastFx
            panY += fy - lastFy
            if (span > 0f && lastSpan > 0f) {
                // (2.86.2) Out to MIN_ZOOM too: smaller than the width, centred.
                val next = (zoom * span / lastSpan).coerceIn(MIN_ZOOM, MAX_ZOOM)
                val k = next / zoom
                panX = fx - (fx - panX) * k
                panY = fy - (fy - panY) * k
                zoom = next
            }
            updateMatrix()
        }
        gestureFresh = false
        lastFx = fx
        lastFy = fy
        lastSpan = span
    }

    private fun up(e: MotionEvent, i: Int) {
        val pid = e.getPointerId(i)
        tapEnded(e, pid)
        lines.remove(pid)
        val a = active.remove(pid) ?: return
        // (2.86.2) A pinch ended: the page's size is kept for next time (out to 1, not a zoom in).
        if (a.role == Role.PAN && active.values.none { it.role == Role.PAN }) listener?.onZoomed(zoom)
        when (a.role) {
            Role.DRAW -> {
                removeCallbacks(holdCheck)
                val shape = heldShape
                val meta = heldMeta
                if (shape != null && meta != null && pid == heldPid) {
                    val drawn = meta.copy(points = held.toList())
                    val ends = InkGuides.snapEnds(guides, shape.x0, shape.y0, shape.x1, shape.y1)
                    val made = meta.copy(points = InkGeometry.shapePoints(shape.kind, ends[0], ends[1], ends[2], ends[3]))
                    strokes = strokes + made
                    measurePage()
                    listener?.onStraightened(drawn, made, shape.kind)
                } else {
                    // (2.89) The last point is where the pen lifted, not steadied: the line ends there.
                    a.strokeId?.let { id -> withFeel(e, smooth = emptySet()) { ev -> inProgress.finishStroke(ev, pid, id) } }
                }
                if (pid == heldPid) {
                    heldShape = null
                    heldPid = -1
                    held.clear()
                }
            }
            Role.ERASE -> {
                if (parts.isNotEmpty()) listener?.onErasePart(parts.toMap())
                if (erasing.isNotEmpty()) listener?.onErase(erasing.toSet())
                erasing.clear()
                parts.clear()
            }
            Role.LASSO -> {
                val found = InkGeometry.lassoed(strokes, lasso.toFloatArray()) intersect reachable
                lasso.clear()
                selection = found
                listener?.onSelect(found)
            }
            Role.SHAPE -> {
                val s = shapeStart
                val end = shapeEnd
                shapeStart = null
                shapeEnd = null
                if (s != null && end != null && hypot(end.first - s.first, end.second - s.second) > units(6f)) {
                    val e4 = InkGuides.snapEnds(guides, s.first, s.second, end.first, end.second)
                    val closed = shape == ShapeKind.RECT || shape == ShapeKind.ELLIPSE
                    val ink = penStroke(InkTool.SHAPES).copy(
                        points = InkGeometry.shapePoints(shape, e4[0], e4[1], e4[2], e4[3]),
                        filled = fillShapes && closed
                    )
                    strokes = strokes + ink
                    measurePage()
                    listener?.onStroke(ink)
                }
            }
            Role.MOVE -> {
                val box = selectionBox()
                if (box != null && (moveDx != 0f || moveDy != 0f)) {
                    val (dx, dy) = InkGeometry.keepOnPage(box, moveDx, moveDy, pageW, pageH)
                    listener?.onMove(selection, dx, dy)
                }
                moveDx = 0f
                moveDy = 0f
            }
            Role.SCALE, Role.ROTATE -> {
                turn?.takeIf { !it.isNone }?.let { listener?.onTurn(selection, it) }
                turn = null
            }
            Role.PAN -> gestureFresh = true
            Role.IGNORE -> Unit
            Role.RULER_MOVE -> {
                rulerFingers.remove(pid)
                if (rulerFingers.isEmpty()) {
                    val r = InkRulers.keep(rulerNow(), pageW, pageH)
                    rulerLive = null
                    rulerStart = null
                    rulerGrip = null
                    ruler = r
                    listener?.onRuler(r)
                } else {
                    gripRuler()
                }
            }
            Role.RULER_DRAW -> {
                val from = rulerFrom
                val to = rulerTo
                rulerFrom = null
                rulerTo = null
                if (from != null && to != null && hypot(to.first - from.first, to.second - from.second) > units(4f)) {
                    val ink = penStroke(tool).copy(points = InkRulers.line(from, to))
                    strokes = strokes + ink
                    measurePage()
                    listener?.onStroke(ink)
                }
            }
        }
        dry.invalidate()
    }

    private fun cancelPointer(pid: Int, e: MotionEvent?) {
        lines.remove(pid)
        val a = active.remove(pid) ?: return
        when (a.role) {
            Role.DRAW -> {
                a.strokeId?.let { id ->
                    inProgress.cancelStroke(id, e)
                    metas.remove(id)
                }
                if (pid == heldPid) {
                    removeCallbacks(holdCheck)
                        heldShape = null
                    heldPid = -1
                    held.clear()
                }
            }
            Role.ERASE -> {
                erasing.clear()
                parts.clear()
            }
            Role.LASSO -> lasso.clear()
            Role.SHAPE -> {
                shapeStart = null
                shapeEnd = null
            }
            Role.MOVE -> {
                moveDx = 0f
                moveDy = 0f
            }
            Role.SCALE, Role.ROTATE -> turn = null
            Role.PAN -> gestureFresh = true
            Role.IGNORE -> Unit
            Role.RULER_MOVE -> {
                rulerFingers.remove(pid)
                if (rulerFingers.isEmpty()) {
                    // Taken back: the ruler stays where it was.
                    rulerLive = null
                    rulerStart = null
                    rulerGrip = null
                } else gripRuler()
            }
            Role.RULER_DRAW -> {
                rulerFrom = null
                rulerTo = null
            }
        }
    }

    private fun cancelAll(e: MotionEvent?) {
        active.keys.toList().forEach { cancelPointer(it, e) }
        dry.invalidate()
    }

    private fun eraseAt(x: Float, y: Float) {
        val radius = units(eraserSize.dp)
        if (eraseMode == InkTools.EraseMode.WHOLE) {
            erasing += InkGeometry.touched(strokes, x, y, radius).filter { it in reachable }
            return
        }
        // (2.73) Part: each stroke the eraser touches is cut where it went, piece by piece.
        for (i in reachable) {
            val now = parts[i] ?: listOf(strokes.getOrNull(i) ?: continue)
            if (now.none { InkGeometry.touches(it, x, y, radius) }) continue
            parts[i] = now.flatMap { InkTools.erasePart(it, x, y, radius) }
        }
    }

    /**
     * (2.76) [use] given [e] with the pen's pressure bent by [feel] (a copy, recycled after), or
     * [e] itself when the feel is Normal, so the line drawn live is the line that's kept. (2.89)
     * The pointers in [smooth] are steadied too, each through its own line, point by point in
     * order; call it once per event, as each call moves those lines on.
     */
    private fun <T> withFeel(e: MotionEvent, smooth: Set<Int>, use: (MotionEvent) -> T): T {
        val steady = smooth.filter { lines[it] != null && smoothing.on }.toSet()
        if (feel == PressureFeel.NORMAL && steady.isEmpty()) return use(e)
        val n = e.pointerCount
        val props = Array(n) { MotionEvent.PointerProperties().also { p -> e.getPointerProperties(it, p) } }
        val density = resources.displayMetrics.density
        fun coords(h: Int): Array<MotionEvent.PointerCoords> = Array(n) { i ->
            MotionEvent.PointerCoords().also { c ->
                if (h < 0) e.getPointerCoords(i, c) else e.getHistoricalPointerCoords(i, h, c)
                if (e.getToolType(i) == MotionEvent.TOOL_TYPE_STYLUS) c.pressure = feel.apply(c.pressure.coerceIn(0f, 1f))
                val line = if (props[i].id in steady) lines[props[i].id] else null
                if (line != null) {
                    val t = if (h < 0) e.eventTime else e.getHistoricalEventTime(h)
                    // In dp, so it feels the same on every screen and at every zoom.
                    line.next(c.x / density, c.y / density, t, steadied)
                    c.x = steadied[0] * density
                    c.y = steadied[1] * density
                }
            }
        }
        val history = e.historySize
        val copy = MotionEvent.obtain(
            e.downTime, if (history > 0) e.getHistoricalEventTime(0) else e.eventTime, e.action, n, props,
            coords(if (history > 0) 0 else -1), e.metaState, e.buttonState, e.xPrecision, e.yPrecision, e.deviceId, e.edgeFlags, e.source, e.flags
        )
        for (h in 1 until history) copy.addBatch(e.getHistoricalEventTime(h), coords(h), e.metaState)
        if (history > 0) copy.addBatch(e.eventTime, coords(-1), e.metaState)
        return try { use(copy) } finally { copy.recycle() }
    }

    /** (2.76) The colour shown at (x, y) on the screen: the page drawn into one pixel there, guides left out. */
    private fun colourAt(x: Float, y: Float): Int {
        val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        return try {
            val c = Canvas(pixel)
            c.translate(-x, -y)
            drawingPick = true
            dry.draw(c)
            pixel.getPixel(0, 0) or OPAQUE
        } finally {
            drawingPick = false
            pixel.recycle()
        }
    }

    private var drawingPick = false

    // Drawing.

    private inner class Dry(context: Context) : View(context) {
        private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val preview = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val path = Path()
        private val moved = Matrix()
        private val turnMatrix = Matrix()
        private val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val underRect = android.graphics.RectF()
        private val underPaint = Paint(Paint.FILTER_BITMAP_FLAG)

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(deskArgb)
            canvas.save()
            canvas.concat(worldToView)
            InkPainter.drawPaper(canvas, paperArgb, page, dark, scale(), pageW, pageH)
            // (2.94) A PDF's page under the writing.
            underlay?.takeIf { !it.isRecycled }?.let { b ->
                underRect.set(0f, 0f, pageW, pageH)
                canvas.drawBitmap(b, null, underRect, underPaint)
            }
            edge.color = if (dark) 0x33FFFFFF else 0x22000000
            edge.strokeWidth = units(1f)
            canvas.drawRect(0f, 0f, pageW, pageH, edge)
            canvas.clipRect(0f, 0f, pageW, pageH)
            val moving = moveDx != 0f || moveDy != 0f
            // (2.72) Layer by layer, each in its opacity; strokes just finished are already in [strokes].
            val turning = turn?.takeIf { !it.isNone }
            InkPainter.forEachLayer(canvas, page.copy(strokes = strokes), onLayer = { layer ->
                InkPainter.drawPhoto(canvas, layer, photos, pageW, pageH)
            }) { i ->
                if (i in erasing) return@forEachLayer
                parts[i]?.let { pieces ->
                    pieces.forEach { p -> inkFor(p)?.let { renderer.draw(canvas, it, worldToView) } }
                    return@forEachLayer
                }
                val stroke = strokes[i]
                val ink = inkFor(stroke) ?: return@forEachLayer
                if (turning != null && i in selection) {
                    turnMatrix.reset()
                    turnMatrix.postScale(turning.scale, turning.scale, turning.cx, turning.cy)
                    turnMatrix.postRotate(Math.toDegrees(turning.radians.toDouble()).toFloat(), turning.cx, turning.cy)
                    canvas.save()
                    canvas.concat(turnMatrix)
                    moved.set(worldToView)
                    moved.preConcat(turnMatrix)
                    InkPainter.drawFill(canvas, stroke, dark)
                    renderer.draw(canvas, ink, moved)
                    canvas.restore()
                } else if (moving && i in selection) {
                    canvas.save()
                    canvas.translate(moveDx, moveDy)
                    moved.set(worldToView)
                    moved.preTranslate(moveDx, moveDy)
                    InkPainter.drawFill(canvas, stroke, dark)
                    renderer.draw(canvas, ink, moved)
                    canvas.restore()
                } else {
                    InkPainter.drawFill(canvas, stroke, dark)
                    renderer.draw(canvas, ink, worldToView)
                }
            }
            if (!drawingPick) drawGuides(canvas)
            if (!drawingPick && guides.ruler) drawRuler(canvas)
            val rf = rulerFrom
            val rt = rulerTo
            if (rf != null && rt != null) {
                preview.color = if (argb != 0) argb else InkRules.inkArgb(colour, dark)
                preview.strokeWidth = InkTools.width(tool, penWidth)
                canvas.drawLine(rf.first, rf.second, rt.first, rt.second, preview)
            }
            val w = units(1.5f)
            dash.color = accentArgb
            dash.strokeWidth = w
            dash.pathEffect = DashPathEffect(floatArrayOf(w * 4, w * 3), 0f)
            selectionBox()?.let { b ->
                val box = if (moving) b.moved(moveDx, moveDy) else b
                val pad = units(6f)
                if (turning != null) {
                    canvas.save()
                    turnMatrix.reset()
                    turnMatrix.postScale(turning.scale, turning.scale, turning.cx, turning.cy)
                    turnMatrix.postRotate(Math.toDegrees(turning.radians.toDouble()).toFloat(), turning.cx, turning.cy)
                    canvas.concat(turnMatrix)
                }
                canvas.drawRect(box.left - pad, box.top - pad, box.right + pad, box.bottom + pad, dash)
                // (2.73) Handles: the corners size it, the round one above turns it.
                if (tool == InkTool.SELECT && !moving) {
                    handle.color = accentArgb
                    val r = units(HANDLE_DP / 2)
                    for ((hx, hy) in listOf(box.left - pad to box.top - pad, box.right + pad to box.top - pad, box.left - pad to box.bottom + pad, box.right + pad to box.bottom + pad)) {
                        canvas.drawCircle(hx, hy, r, handle)
                    }
                    val (rx, ry) = rotateHandle(box)
                    canvas.drawLine((box.left + box.right) / 2, box.top - pad, rx, ry, dash)
                    canvas.drawCircle(rx, ry, r * 1.2f, handle)
                }
                if (turning != null) canvas.restore()
            }
            if (lasso.size >= 4) {
                path.reset()
                path.moveTo(lasso[0], lasso[1])
                var k = 2
                while (k + 1 < lasso.size) {
                    path.lineTo(lasso[k], lasso[k + 1])
                    k += 2
                }
                canvas.drawPath(path, dash)
            }
            heldShape?.let { st ->
                val pts = InkGeometry.shapePoints(st.kind, st.x0, st.y0, st.x1, st.y1)
                path.reset()
                pts.forEachIndexed { k, p -> if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
                preview.color = if (argb != 0) argb else InkRules.inkArgb(colour, dark)
                preview.strokeWidth = InkTools.width(tool, penWidth)
                canvas.drawPath(path, preview)
            }
            val s = shapeStart
            val end = shapeEnd
            if (s != null && end != null) {
                val pts = InkGeometry.shapePoints(shape, s.first, s.second, end.first, end.second)
                if (fillShapes && (shape == ShapeKind.RECT || shape == ShapeKind.ELLIPSE)) {
                    InkPainter.drawFill(canvas, penStroke(InkTool.SHAPES).copy(points = pts, filled = true), dark)
                }
                path.reset()
                pts.forEachIndexed { k, p -> if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
                preview.color = if (argb != 0) argb else InkRules.inkArgb(colour, dark)
                preview.strokeWidth = InkTools.width(InkTool.SHAPES, penWidth)
                canvas.drawPath(path, preview)
            }
            canvas.restore()
        }

        private val guide = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rulerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rulerLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val rulerText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

        /** (2.79) The ruler: a see-through band with ticks along both long edges, and its angle while it turns. */
        private fun drawRuler(canvas: Canvas) {
            val r = rulerNow()
            val half = Ruler.WIDTH / 2
            val l = r.length / 2
            canvas.save()
            canvas.translate(r.cx, r.cy)
            canvas.rotate(Math.toDegrees(r.angle.toDouble()).toFloat())
            rulerFill.color = (accentArgb and 0xFFFFFF) or (0x26 shl 24)
            canvas.drawRect(-l, -half, l, half, rulerFill)
            rulerLine.color = (accentArgb and 0xFFFFFF) or (0xB0 shl 24)
            rulerLine.strokeWidth = units(1f)
            canvas.drawRect(-l, -half, l, half, rulerLine)
            var a = -l
            var k = 0
            while (a <= l + 0.01f && k < 2000) {
                val tick = if (k % 5 == 0) 14f else 7f
                canvas.drawLine(a, -half, a, -half + tick, rulerLine)
                canvas.drawLine(a, half, a, half - tick, rulerLine)
                a += Ruler.TICK
                k++
            }
            if (rulerFingers.isNotEmpty()) {
                rulerText.color = accentArgb
                rulerText.textSize = units(13f)
                val d = r.degrees
                canvas.drawText((if (d < 0) "−" else "") + "${kotlin.math.abs(d)}°", 0f, rulerText.textSize / 3, rulerText)
            }
            canvas.restore()
        }

        /** (2.76) The grid or dots, over the paper and the writing, faint, never saved. */
        private fun drawGuides(canvas: Canvas) {
            val g = guides
            if (g.kind == GuideKind.NONE) return
            guide.color = (accentArgb and 0xFFFFFF) or (if (g.kind == GuideKind.DOTS) 0x99 shl 24 else 0x55 shl 24)
            val xs = InkGuides.lines(pageW, g.spacing)
            val ys = InkGuides.lines(pageH, g.spacing)
            when (g.kind) {
                GuideKind.GRID -> {
                    guide.style = Paint.Style.STROKE
                    guide.strokeWidth = units(1f)
                    for (x in xs) canvas.drawLine(x, 0f, x, pageH, guide)
                    for (y in ys) canvas.drawLine(0f, y, pageW, y, guide)
                }
                GuideKind.DOTS -> {
                    guide.style = Paint.Style.FILL
                    val r = units(1.6f)
                    for (x in xs) for (y in ys) canvas.drawCircle(x, y, r, guide)
                }
                GuideKind.NONE -> Unit
            }
        }
    }

    companion object {
        private const val OPAQUE = -0x1000000
        /** (2.79) How near a long edge a pen must start for its line to follow the ruler. */
        private const val RULER_REACH_DP = 14f
        private const val MAX_ZOOM = 5f
        /** (2.86.2) A third of the width: small enough for a big screen's cells. */
        const val MIN_ZOOM = 0.35f
        /** (2.73) Held still this long, a stroke straightens; "still" is within [STILL_DP]. */
        private const val HOLD_MS = 600L
        private const val STILL_DP = 3f
        private const val MAX_HELD = 10_000
        private const val HANDLE_DP = 14f
        private const val ROTATE_GAP_DP = 28f
        private const val MAX_LASSO = 4000
    }
}
