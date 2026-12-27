package app.localmind.assistant.ui.ink

import android.annotation.SuppressLint
import android.content.Context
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
import app.localmind.assistant.domain.ink.InkGeometry
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkPoint
import app.localmind.assistant.domain.ink.InkTools
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkSize
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.Paper
import app.localmind.assistant.domain.ink.ShapeKind
import java.util.IdentityHashMap
import kotlin.math.hypot

/**
 * (2.21) The notepad's page on screen: the paper and finished strokes drawn underneath, and Jetpack
 * Ink's [InProgressStrokesView] on top, which draws the stroke under the pen with the least delay
 * the screen allows. Every touch comes here first, so this decides what each pointer does:
 *
 * - A pen writes with the chosen tool. Its eraser end, or its side button held, erases.
 * - While a pen is down, or just after, a touch is a resting palm and is ignored.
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
    }

    var listener: Listener? = null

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

    /** (2.72) The layer new strokes go on. */
    var layer: String = InkRules.BASE_LAYER
        set(value) {
            field = value
            inProgress.alpha = page.layers.firstOrNull { it.id == value }?.opacity ?: 1f
        }
    private var penSeen = false

    // What's on the page, from the screen.
    private var page: InkPage = InkRules.newPage("none")
    private var strokes: List<InkStroke> = emptyList()
    private var paperArgb = Paper.WHITE.argb
    private var dark = false
    private var selection: Set<Int> = emptySet()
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
    private var panX = 0f
    private var panY = Float.NaN
    private val margin = 12f * resources.displayMetrics.density

    private enum class Role { DRAW, ERASE, LASSO, SHAPE, MOVE, SCALE, ROTATE, PAN, IGNORE }

    private class Active(val role: Role, val pen: Boolean, val startX: Float = 0f, val startY: Float = 0f) {
        var strokeId: InProgressStrokeId? = null
    }

    private val active = HashMap<Int, Active>()
    private val metas = HashMap<InProgressStrokeId, InkStroke>()
    private var lastPenAt = 0L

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
            // Another page: back to its top, whole width.
            zoom = 1f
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
        updateMatrix()
    }

    private fun inkFor(s: InkStroke): Stroke? = cache[s] ?: InkBrushes.toInk(s, dark)?.also { cache[s] = it }

    // The page on screen.

    private fun scale(): Float = ((width - 2 * margin).coerceAtLeast(1f) / InkRules.PAGE_W) * zoom

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateMatrix()
    }

    private fun updateMatrix() {
        if (width == 0 || height == 0) return
        val s = scale()
        val pageW = InkRules.PAGE_W * s
        val pageH = InkRules.PAGE_H * s
        panX = if (pageW + 2 * margin <= width) (width - pageW) / 2 else panX.coerceIn(width - pageW - margin, margin)
        if (panY.isNaN()) panY = margin
        panY = if (pageH + 2 * margin <= height) margin else panY.coerceIn(height - pageH - margin, margin)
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
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestUnbufferedDispatch(e)
                parent?.requestDisallowInterceptTouchEvent(true)
                down(e, e.actionIndex)
            }
            MotionEvent.ACTION_POINTER_DOWN -> down(e, e.actionIndex)
            MotionEvent.ACTION_MOVE -> move(e)
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> up(e, e.actionIndex)
            MotionEvent.ACTION_CANCEL -> cancelAll(e)
        }
        return true
    }

    private fun down(e: MotionEvent, i: Int) {
        val pid = e.getPointerId(i)
        val type = e.getToolType(i)
        val pen = type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER
        if (pen) {
            lastPenAt = e.eventTime
            if (!penSeen) {
                penSeen = true
                listener?.onPenSeen()
            }
            // A palm or finger already down is taken back.
            active.filterValues { !it.pen }.keys.toList().forEach { cancelPointer(it, e) }
        } else {
            if (active.values.any { it.pen } || e.eventTime - lastPenAt < PALM_MS) {
                active[pid] = Active(Role.IGNORE, pen = false)
                return
            }
            val fingers = active.filterValues { !it.pen && it.role != Role.IGNORE }.keys.toList()
            if (fingers.isNotEmpty() || !fingerDraws) {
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
            else -> Role.DRAW
        }
        // (2.72) Nothing goes on a hidden or locked layer.
        if ((role == Role.DRAW || role == Role.SHAPE) && !InkRules.canDrawOn(page, layer)) {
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
                val id = inProgress.startStroke(
                    event = e,
                    pointerId = pid,
                    brush = InkBrushes.brushFor(meta, dark),
                    motionEventToWorldTransform = Matrix(viewToWorld),
                    strokeToWorldTransform = Matrix()
                )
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
                shapeStart = wx to wy
                shapeEnd = wx to wy
            }
            Role.MOVE -> {
                moveDx = 0f
                moveDy = 0f
            }
            Role.SCALE, Role.ROTATE -> turn = selectionBox()?.let { b -> InkTools.Turn((b.left + b.right) / 2, (b.top + b.bottom) / 2) }
            Role.PAN, Role.IGNORE -> Unit
        }
        dry.invalidate()
    }

    /** (2.73) The pen as set: its tool, colour (its own, or the palette's), width, see-through and layer. */
    private fun penStroke(t: InkTool) = InkStroke(t, colour, InkTools.width(t, penWidth), emptyList(), layer = layer, opacity = penOpacity, argb = argb)

    private fun pointOf(e: MotionEvent, i: Int, wx: Float, wy: Float, t: Int): InkPoint {
        val stylus = e.getToolType(i) == MotionEvent.TOOL_TYPE_STYLUS
        return InkPoint(
            wx, wy, t,
            pressure = if (stylus) e.getPressure(i).coerceIn(0f, 1f) else InkRules.NONE,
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
    private val holdCheck = Runnable {
        val a = active[heldPid] ?: return@Runnable
        if (a.role != Role.DRAW || heldShape != null) return@Runnable
        val still = android.os.SystemClock.uptimeMillis() - heldLastMove
        if (still < HOLD_MS - 20) {
            // It moved since: look again once it could have been still long enough.
            postDelayed(holdCheckAgain, HOLD_MS - still)
            return@Runnable
        }
        val straight = InkTools.straighten(held) ?: return@Runnable
        a.strokeId?.let { id -> inProgress.cancelStroke(id, null); metas.remove(id) }
        a.strokeId = null
        heldShape = straight
        performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        dry.invalidate()
    }

    private val holdCheckAgain = Runnable { holdCheck.run() }

    private fun move(e: MotionEvent) {
        var panning = false
        for (i in 0 until e.pointerCount) {
            val pid = e.getPointerId(i)
            val a = active[pid] ?: continue
            when (a.role) {
                Role.DRAW -> {
                    a.strokeId?.let { inProgress.addToStroke(e, pid, it, null) }
                    if (pid == heldPid) trackHeld(e, i)
                }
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
                Role.SHAPE -> shapeEnd = world(e.getX(i), e.getY(i))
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
            }
        }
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
                val next = (zoom * span / lastSpan).coerceIn(1f, MAX_ZOOM)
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
        val a = active.remove(pid) ?: return
        when (a.role) {
            Role.DRAW -> {
                removeCallbacks(holdCheck)
                removeCallbacks(holdCheckAgain)
                val shape = heldShape
                val meta = heldMeta
                if (shape != null && meta != null && pid == heldPid) {
                    val drawn = meta.copy(points = held.toList())
                    val made = meta.copy(points = InkGeometry.shapePoints(shape.kind, shape.x0, shape.y0, shape.x1, shape.y1))
                    strokes = strokes + made
                    listener?.onStraightened(drawn, made, shape.kind)
                } else {
                    a.strokeId?.let { inProgress.finishStroke(e, pid, it) }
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
                    val ink = penStroke(InkTool.SHAPES).copy(points = InkGeometry.shapePoints(shape, s.first, s.second, end.first, end.second))
                    strokes = strokes + ink
                    listener?.onStroke(ink)
                }
            }
            Role.MOVE -> {
                val box = selectionBox()
                if (box != null && (moveDx != 0f || moveDy != 0f)) {
                    val (dx, dy) = InkGeometry.keepOnPage(box, moveDx, moveDy)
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
        }
        dry.invalidate()
    }

    private fun cancelPointer(pid: Int, e: MotionEvent?) {
        val a = active.remove(pid) ?: return
        when (a.role) {
            Role.DRAW -> {
                a.strokeId?.let { id ->
                    inProgress.cancelStroke(id, e)
                    metas.remove(id)
                }
                if (pid == heldPid) {
                    removeCallbacks(holdCheck)
                    removeCallbacks(holdCheckAgain)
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

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(deskArgb)
            canvas.save()
            canvas.concat(worldToView)
            InkPainter.drawPaper(canvas, paperArgb, page, dark, scale())
            edge.color = if (dark) 0x33FFFFFF else 0x22000000
            edge.strokeWidth = units(1f)
            canvas.drawRect(0f, 0f, InkRules.PAGE_W, InkRules.PAGE_H, edge)
            canvas.clipRect(0f, 0f, InkRules.PAGE_W, InkRules.PAGE_H)
            val moving = moveDx != 0f || moveDy != 0f
            // (2.72) Layer by layer, each in its opacity; strokes just finished are already in [strokes].
            val turning = turn?.takeIf { !it.isNone }
            InkPainter.forEachLayer(canvas, page.copy(strokes = strokes)) { i ->
                if (i in erasing) return@forEachLayer
                parts[i]?.let { pieces ->
                    pieces.forEach { p -> inkFor(p)?.let { renderer.draw(canvas, it, worldToView) } }
                    return@forEachLayer
                }
                val ink = inkFor(strokes[i]) ?: return@forEachLayer
                if (turning != null && i in selection) {
                    turnMatrix.reset()
                    turnMatrix.postScale(turning.scale, turning.scale, turning.cx, turning.cy)
                    turnMatrix.postRotate(Math.toDegrees(turning.radians.toDouble()).toFloat(), turning.cx, turning.cy)
                    canvas.save()
                    canvas.concat(turnMatrix)
                    moved.set(worldToView)
                    moved.preConcat(turnMatrix)
                    renderer.draw(canvas, ink, moved)
                    canvas.restore()
                } else if (moving && i in selection) {
                    canvas.save()
                    canvas.translate(moveDx, moveDy)
                    moved.set(worldToView)
                    moved.preTranslate(moveDx, moveDy)
                    renderer.draw(canvas, ink, moved)
                    canvas.restore()
                } else {
                    renderer.draw(canvas, ink, worldToView)
                }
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
                path.reset()
                pts.forEachIndexed { k, p -> if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
                preview.color = if (argb != 0) argb else InkRules.inkArgb(colour, dark)
                preview.strokeWidth = InkTools.width(InkTool.SHAPES, penWidth)
                canvas.drawPath(path, preview)
            }
            canvas.restore()
        }
    }

    companion object {
        /** How long after the pen lifts a touch is still taken for the palm. */
        private const val PALM_MS = 400L
        private const val MAX_ZOOM = 5f
        /** (2.73) Held still this long, a stroke straightens; "still" is within [STILL_DP]. */
        private const val HOLD_MS = 600L
        private const val STILL_DP = 3f
        private const val MAX_HELD = 10_000
        private const val HANDLE_DP = 14f
        private const val ROTATE_GAP_DP = 28f
        private const val MAX_LASSO = 4000
    }
}
