package app.slothlobster.radio

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.slothlobster.MainActivity
import app.slothlobster.R
import app.slothlobster.core.Lobster
import app.slothlobster.run.EditionAlarm
import java.util.Calendar

/**
 * (1.21) Wake me with the radio. An alarm clock alarm (Android shows it as the next alarm, and
 * it rings on time even in Doze) that reaches only [RadioAlarmReceiver], inside this app, and
 * carries nothing: the station and time are read from the Lobster's own storage.
 *
 * When the station can't play (gone from the favourites, no internet, the stream silent a minute
 * later), a notification rings instead, with a button to try the station again: an alarm that
 * stays quiet is the one thing it mustn't do.
 */
object RadioAlarm {
    const val ACTION = "app.slothlobster.action.RADIO_ALARM"
    const val ACTION_WAKE = "app.slothlobster.action.RADIO_WAKE"
    const val CHANNEL = "radio_alarm"
    private const val REQUEST = 7302
    private const val NOTICE_ID = 7303

    fun channel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Radio alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "When the radio alarm can't play its station, this rings instead"
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                enableVibration(true)
            }
        )
    }

    private fun intent(context: Context, create: Boolean): PendingIntent? {
        val i = Intent(context, RadioAlarmReceiver::class.java).setAction(ACTION).setPackage(context.packageName)
        val flags = PendingIntent.FLAG_IMMUTABLE or if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, REQUEST, i, flags)
    }

    private fun openListen(context: Context): PendingIntent = PendingIntent.getActivity(
        context, REQUEST + 10,
        Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_LISTEN).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** When it's set for, as last armed; 0 when it's off. */
    @Volatile var armedFor: Long = 0
        private set

    /** Sets the alarm for its next time, or clears it. Returns that time (0 when off). */
    fun arm(context: Context): Long {
        val am = context.getSystemService(AlarmManager::class.java) ?: return 0
        val wake = Lobster.get(context).store.value.radio.wake
        val at = RadioBook.nextWake(wake, Calendar.getInstance())
        if (at == null) {
            intent(context, create = false)?.let { am.cancel(it); it.cancel() }
            armedFor = 0
            return 0
        }
        val pi = intent(context, create = true) ?: return 0
        try {
            if (EditionAlarm.exact(context)) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, openListen(context)), pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        armedFor = at
        return at
    }

    /** The station couldn't play: a notification that rings, with "Try again" and the app. */
    fun couldntPlay(context: Context, station: String, why: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val again = PendingIntent.getForegroundService(
            context, REQUEST + 20,
            Intent(context, RadioService::class.java).setAction(ACTION_WAKE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_lobster)
            .setContentTitle("Radio alarm")
            .setContentText("$why${if (station.isNotBlank()) " · $station" else ""}")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openListen(context))
            .addAction(0, "Try the station again", again)
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        context.getSystemService(NotificationManager::class.java)?.notify(NOTICE_ID, n)
    }
}

/**
 * The radio alarm went off: the next one is set, and the radio starts (an alarm clock alarm may
 * start it from the background). When it can't, the ringing notification takes its place.
 */
class RadioAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RadioAlarm.ACTION) return
        val app = context.applicationContext
        val radio = Lobster.get(app).store.value.radio
        try {
            RadioAlarm.arm(app)
        } catch (e: Exception) {
            Log.w("RadioAlarm", "Couldn't set the next radio alarm", e)
        }
        if (RadioBook.find(radio, radio.wake.stationId) == null) {
            RadioAlarm.couldntPlay(app, "", "The alarm's station is no longer in your favourites")
            return
        }
        try {
            ContextCompat.startForegroundService(app, Intent(app, RadioService::class.java).setAction(RadioAlarm.ACTION_WAKE))
        } catch (e: Exception) {
            // Android didn't allow it (an inexact alarm can't start playback from the background).
            Log.w("RadioAlarm", "Couldn't start the radio", e)
            RadioAlarm.couldntPlay(app, RadioBook.find(radio, radio.wake.stationId)?.name.orEmpty(), "Tap to start the radio")
        }
    }
}
