package app.localmind.assistant.data.ink

import android.content.Context
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkSize
import app.localmind.assistant.domain.ink.InkTemplate
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.Paper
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

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    companion object {
        const val FILE = "notepad"
        private const val TOOL = "tool"
        private const val SHAPE = "shape"
        private const val FINGER = "finger_draws"
        private const val PEN_SEEN = "pen_seen"
        private const val PAPER = "paper"
        private const val TEMPLATE = "template"
        private const val TRACE_SQUARE = "trace_square"
        private const val TRACE_COUNT = "trace_count"
        private const val TRACE_READINGS = "trace_readings"
    }
}
