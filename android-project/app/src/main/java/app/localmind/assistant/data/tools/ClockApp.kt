package app.localmind.assistant.data.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.util.Log
import app.localmind.assistant.domain.attachments.ToolResult
import app.localmind.assistant.domain.tools.ToolNames
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Timers and alarms, set in the tablet's own clock app (no permission of ours: the clock app
 * asks for nothing and shows what was set). Used by the offline tools for what you type (1.x)
 * and, on your tap, for what the model offered (2.28).
 */
@Singleton
class ClockApp @Inject constructor(@ApplicationContext private val context: Context) {

    fun timer(seconds: Int, message: String?): ToolResult {
        val length = duration(seconds)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        message?.let { intent.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
        val what = "Timer for $length" + (message?.let { " ($it)" } ?: "")
        return if (start(intent)) ToolResult(ToolNames.TIMER, "$what set", "$what: started in the tablet's clock app.")
        else ToolResult(ToolNames.TIMER, "No clock app for timers", "The user asked for a timer ($length), but no clock app on the tablet accepts timers. Say so.")
    }

    fun alarm(hour: Int, minute: Int, message: String?): ToolResult {
        val time = "%02d:%02d".format(hour, minute)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        message?.let { intent.putExtra(AlarmClock.EXTRA_MESSAGE, it) }
        val what = "Alarm at $time" + (message?.let { " ($it)" } ?: "")
        return if (start(intent)) ToolResult(ToolNames.ALARM, "$what set", "$what: set in the tablet's clock app (next $time).")
        else ToolResult(ToolNames.ALARM, "No clock app for alarms", "The user asked for an alarm at $time, but no clock app on the tablet accepts alarms. Say so.")
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "Clock app refused", e)
        false
    }

    companion object {
        private const val TAG = "ClockApp"

        /** "1 h 5 min", "90 s" and the like. */
        fun duration(seconds: Int): String {
            val h = seconds / 3600
            val m = (seconds % 3600) / 60
            val s = seconds % 60
            return listOfNotNull(
                if (h > 0) "$h h" else null,
                if (m > 0) "$m min" else null,
                if (s > 0) "$s s" else null
            ).joinToString(" ")
        }
    }
}
