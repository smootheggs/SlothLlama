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
    }

    var listener: Listener? = null

    // What the pen does now.
    var tool: InkTool = InkTool.PEN
    var colour: InkColour = InkColour.INK
    var size: InkSize = InkSize.MEDIUM
    var shape: ShapeKind = ShapeKind.LINE
    var fingerDraws: Boolean = true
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

    private enum class Role { DRAW, ERASE, LASSO, SHAPE, MOVE, PAN, IGNORE }

    private class Active(val role: Role, val pen: Boolean, val startX: Float = 0f, val startY: Float = 0f) {
        var strokeId: InProgressStrokeId? = null
    }

    private val active = HashMap<Int, Active>()
    private val metas = HashMap<InProgressStrokeId, InkStroke>()
    private var lastPenAt = 0L

    // The eraser's sweep, the lasso, the shape being drawn, the selection being moved.
    private val erasing = HashSet<Int>()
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
            tool == InkTool.SELECT -> if (selectionBox()?.contains(wx, wy, units(12f)) == true) Role.MOVE else Role.LASSO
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
                val meta = InkStroke(tool, colour, InkRules.strokeSize(tool, size), emptyList(), layer = layer)
                val id = inProgress.startStroke(
                    event = e,
                    pointerId = pid,
                    brush = InkBrushes.brushFor(meta, dark),
                    motionEventToWorldTransform = Matrix(viewToWorld),
                    strokeToWorldTransform = Matrix()
                )
                a.strokeId = id
                metas[id] = meta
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
            Role.PAN, Role.IGNORE -> Unit
        }
        dry.invalidate()
    }

    private fun move(e: MotionEvent) {
        var panning = false
        for (i in 0 until e.pointerCount) {
            val pid = e.getPointerId(i)
            val a = active[pid] ?: continue
            when (a.role) {
                Role.DRAW -> a.strokeId?.let { inProgress.addToStroke(e, pid, it, null) }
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
                Role.PAN -> panning = true
                Role.IGNORE -> Unit
            }
        }
        if (panning) pan(e)
        dry.invalidate()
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
            Role.DRAW -> a.strokeId?.let { inProgress.finishStroke(e, pid, it) }
            Role.ERASE -> {
                if (erasing.isNotEmpty()) listener?.onErase(erasing.toSet())
                erasing.clear()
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
                    val ink = InkStroke(
                        InkTool.SHAPES, colour, InkRules.strokeSize(InkTool.SHAPES, size),
                        InkGeometry.shapePoints(shape, s.first, s.second, end.first, end.second), layer = layer
                    )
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
            Role.PAN -> gestureFresh = true
            Role.IGNORE -> Unit
        }
        dry.invalidate()
    }

    private fun cancelPointer(pid: Int, e: MotionEvent?) {
        val a = active.remove(pid) ?: return
        when (a.role) {
            Role.DRAW -> a.strokeId?.let { id ->
                inProgress.cancelStroke(id, e)
                metas.remove(id)
            }
            Role.ERASE -> erasing.clear()
            Role.LASSO -> lasso.clear()
            Role.SHAPE -> {
                shapeStart = null
                shapeEnd = null
            }
            Role.MOVE -> {
                moveDx = 0f
                moveDy = 0f
            }
            Role.PAN -> gestureFresh = true
            Role.IGNORE -> Unit
        }
    }

    private fun cancelAll(e: MotionEvent?) {
        active.keys.toList().forEach { cancelPointer(it, e) }
        dry.invalidate()
    }

    private fun eraseAt(x: Float, y: Float) {
        erasing += InkGeometry.touched(strokes, x, y, units(ERASER_DP)).filter { it in reachable }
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
            InkPainter.forEachLayer(canvas, page.copy(strokes = strokes)) { i ->
                if (i in erasing) return@forEachLayer
                val ink = inkFor(strokes[i]) ?: return@forEachLayer
                if (moving && i in selection) {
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
                canvas.drawRect(box.left - pad, box.top - pad, box.right + pad, box.bottom + pad, dash)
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
            val s = shapeStart
            val end = shapeEnd
            if (s != null && end != null) {
                val pts = InkGeometry.shapePoints(shape, s.first, s.second, end.first, end.second)
                path.reset()
                pts.forEachIndexed { k, p -> if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
                preview.color = InkRules.inkArgb(colour, dark)
                preview.strokeWidth = InkRules.strokeSize(InkTool.SHAPES, size)
                canvas.drawPath(path, preview)
            }
            canvas.restore()
        }
    }

    companion object {
        /** How long after the pen lifts a touch is still taken for the palm. */
        private const val PALM_MS = 400L
        private const val MAX_ZOOM = 5f
        private const val ERASER_DP = 10f
        private const val MAX_LASSO = 4000
    }
}
