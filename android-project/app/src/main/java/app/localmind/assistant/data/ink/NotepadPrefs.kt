package app.localmind.assistant.data.ink

import android.content.Context
import app.localmind.assistant.domain.ink.GuideKind
import app.localmind.assistant.domain.ink.GuideSpacing
import app.localmind.assistant.domain.ink.Guides
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkSize
import app.localmind.assistant.domain.ink.InkTemplate
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.InkTools
import app.localmind.assistant.domain.ink.PageSize
import app.localmind.assistant.domain.ink.Paper
import app.localmind.assistant.domain.ink.PressureFeel
import app.localmind.assistant.domain.ink.ShapeKind
import app.localmind.assistant.domain.ink.TraceReadings
import app.localmind.assistant.domain.ink.TraceRules
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.21) How you last left the notepad's pen: the tool, each tool's colour and width, the shape,
 * whether a finger draws, and the paper (and (2.22) lines) new notes start on. App preferences (`notepad`), in
 * backups with the other settings.
 */
@Singleton
class NotepadPrefs @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var tool: InkTool
        get() = enumOr(prefs.getString(TOOL, null), InkTool.PEN)
        set(v) = prefs.edit().putString(TOOL, v.name).apply()

    fun colour(tool: InkTool): InkColour = enumOr(prefs.getString("c.${tool.name}", null), InkRules.defaultColour(tool))

    fun setColour(tool: InkTool, c: InkColour) = prefs.edit().putString("c.${tool.name}", c.name).apply()

    fun size(tool: InkTool): InkSize = enumOr(prefs.getString("s.${tool.name}", null), InkSize.MEDIUM)

    fun setSize(tool: InkTool, s: InkSize) = prefs.edit().putString("s.${tool.name}", s.name).apply()

    // (2.73) Each tool's own colour (0: its palette colour), width (a scale, 0.3 to 4) and
    // see-through, the colours used last, and how the eraser works.

    fun argb(tool: InkTool): Int = prefs.getInt("a.${tool.name}", 0)

    fun setArgb(tool: InkTool, argb: Int) = prefs.edit().putInt("a.${tool.name}", argb).apply()

    fun width(tool: InkTool): Float =
        prefs.getFloat("w.${tool.name}", size(tool).scale).takeIf { it.isFinite() }?.coerceIn(InkTools.MIN_WIDTH, InkTools.MAX_WIDTH) ?: 1f

    fun setWidth(tool: InkTool, w: Float) = prefs.edit().putFloat("w.${tool.name}", w.coerceIn(InkTools.MIN_WIDTH, InkTools.MAX_WIDTH)).apply()

    fun opacity(tool: InkTool): Float = prefs.getFloat("o.${tool.name}", 1f).takeIf { it.isFinite() }?.coerceIn(MIN_OPACITY, 1f) ?: 1f

    fun setOpacity(tool: InkTool, o: Float) = prefs.edit().putFloat("o.${tool.name}", o.coerceIn(MIN_OPACITY, 1f)).apply()

    var recent: List<Int>
        get() = prefs.getString(RECENT, "").orEmpty().split(',').mapNotNull { it.toLongOrNull(16)?.toInt() }.take(InkTools.MAX_RECENT)
        set(v) = prefs.edit().putString(RECENT, v.take(InkTools.MAX_RECENT).joinToString(",") { Integer.toHexString(it) }).apply()

    /** (2.83) The big tablet's pen presets (the defaults until any are changed). */
    var presets: List<app.localmind.assistant.domain.ink.PenPreset>
        get() = app.localmind.assistant.domain.ink.PenPresets.decode(prefs.getString(PRESETS, null))
        set(v) = prefs.edit().putString(PRESETS, app.localmind.assistant.domain.ink.PenPresets.encode(v)).apply()

    var eraseMode: InkTools.EraseMode
        get() = enumOr(prefs.getString(ERASE_MODE, null), InkTools.EraseMode.WHOLE)
        set(v) = prefs.edit().putString(ERASE_MODE, v.name).apply()

    var eraserSize: InkTools.EraserSize
        get() = enumOr(prefs.getString(ERASER_SIZE, null), InkTools.EraserSize.MEDIUM)
        set(v) = prefs.edit().putString(ERASER_SIZE, v.name).apply()

    var shape: ShapeKind
        get() = enumOr(prefs.getString(SHAPE, null), ShapeKind.LINE)
        set(v) = prefs.edit().putString(SHAPE, v.name).apply()

    /** True until a pen is first used on this device, then whatever you choose. */
    var fingerDraws: Boolean
        get() = prefs.getBoolean(FINGER, true)
        set(v) = prefs.edit().putBoolean(FINGER, v).apply()

    /** Set the first time a pen touches the notepad here. */
    var penSeen: Boolean
        get() = prefs.getBoolean(PEN_SEEN, false)
        set(v) = prefs.edit().putBoolean(PEN_SEEN, v).apply()

    /** (2.88) Set once full screen has said how to leave it. */
    var fullScreenSeen: Boolean
        get() = prefs.getBoolean(FULL_SCREEN_SEEN, false)
        set(v) = prefs.edit().putBoolean(FULL_SCREEN_SEEN, v).apply()

    /** (2.22) The printed lines new notes start with: the ones you chose last. */
    var template: String
        get() = InkTemplate.of(prefs.getString(TEMPLATE, null)).id
        set(v) = prefs.edit().putString(TEMPLATE, InkTemplate.of(v).id).apply()

    /** (2.23) How the last trace sheet was made: its squares, grey copies and readings. */
    var traceSquare: InkTemplate
        get() = InkTemplate.of(prefs.getString(TRACE_SQUARE, null)).takeIf { it in TraceRules.SQUARES } ?: InkTemplate.MI
        set(v) = prefs.edit().putString(TRACE_SQUARE, v.id).apply()

    var traceCount: Int
        get() = prefs.getInt(TRACE_COUNT, 2).coerceIn(0, TraceRules.MAX_TRACES)
        set(v) = prefs.edit().putInt(TRACE_COUNT, v.coerceIn(0, TraceRules.MAX_TRACES)).apply()

    var traceReadings: TraceReadings
        get() = TraceReadings.of(prefs.getString(TRACE_READINGS, null))
        set(v) = prefs.edit().putString(TRACE_READINGS, v.id).apply()

    var paper: Paper
        get() = enumOr(prefs.getString(PAPER, null), Paper.WHITE).takeIf { it != Paper.MORE } ?: Paper.WHITE
        set(v) = prefs.edit().putString(PAPER, v.name).apply()

    /** (2.76) The size new pages take (and an empty page, when it's chosen). */
    var pageSize: PageSize
        get() = enumOr(prefs.getString(PAGE_SIZE, null), PageSize.A4)
        set(v) = prefs.edit().putString(PAGE_SIZE, v.name).apply()

    /** (2.76) Guides over the paper, on this device (they're never in a note). */
    var guides: Guides
        get() = Guides(
            enumOr(prefs.getString(GUIDE_KIND, null), GuideKind.NONE), enumOr(prefs.getString(GUIDE_SPACING, null), GuideSpacing.M),
            prefs.getBoolean(GUIDE_SNAP, true), prefs.getBoolean(GUIDE_RULER, false)
        )
        set(v) = prefs.edit().putString(GUIDE_KIND, v.kind.name).putString(GUIDE_SPACING, v.spacing.name).putBoolean(GUIDE_SNAP, v.snap)
            .putBoolean(GUIDE_RULER, v.ruler).apply()

    /**
     * (2.86.2) The size pages open at (1 fits the width, down to a third). Only a smaller page is
     * kept: zooming in for detail is for the moment.
     */
    var pageZoom: Float
        get() = prefs.getFloat(PAGE_ZOOM, 1f).takeIf { it.isFinite() }?.coerceIn(0.35f, 1f) ?: 1f
        set(v) = prefs.edit().putFloat(PAGE_ZOOM, v.coerceIn(0.35f, 1f)).apply()

    /** (2.76) How the pen's pressure feels. */
    var pressure: PressureFeel
        get() = enumOr(prefs.getString(PRESSURE, null), PressureFeel.NORMAL)
        set(v) = prefs.edit().putString(PRESSURE, v.name).apply()

    /** (2.89) How much a line is steadied as it's drawn: Light to start, as most writing wants. */
    var smoothing: app.localmind.assistant.domain.ink.Smoothing
        get() = enumOr(prefs.getString(SMOOTHING, null), app.localmind.assistant.domain.ink.Smoothing.LIGHT)
        set(v) = prefs.edit().putString(SMOOTHING, v.name).apply()

    /** (2.76) Boxes and ovals from Shapes come out filled. */
    var fillShapes: Boolean
        get() = prefs.getBoolean(FILL_SHAPES, false)
        set(v) = prefs.edit().putBoolean(FILL_SHAPES, v).apply()

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    companion object {
        const val FILE = "notepad"
        private const val TOOL = "tool"
        private const val PRESETS = "pen_presets"
        private const val SHAPE = "shape"
        private const val FINGER = "finger_draws"
        private const val PEN_SEEN = "pen_seen"
        private const val FULL_SCREEN_SEEN = "full_screen_seen"
        private const val PAPER = "paper"
        private const val TEMPLATE = "template"
        private const val TRACE_SQUARE = "trace_square"
        private const val TRACE_COUNT = "trace_count"
        private const val TRACE_READINGS = "trace_readings"
        private const val RECENT = "recent_colours"
        private const val ERASE_MODE = "erase_mode"
        private const val ERASER_SIZE = "eraser_size"
        private const val PAGE_SIZE = "page_size"
        private const val GUIDE_KIND = "guide_kind"
        private const val GUIDE_SPACING = "guide_spacing"
        private const val GUIDE_SNAP = "guide_snap"
        private const val GUIDE_RULER = "guide_ruler"
        private const val PRESSURE = "pressure_feel"
        private const val SMOOTHING = "smoothing"
        private const val PAGE_ZOOM = "page_zoom"
        private const val FILL_SHAPES = "fill_shapes"
        const val MIN_OPACITY = 0.1f
    }
}
