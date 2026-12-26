package app.localmind.assistant.data.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.localmind.assistant.MainActivity
import app.localmind.assistant.R
import app.localmind.assistant.domain.voice.Recordings
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * (2.44) Keeps a long recording going with the screen off or another app in front: a foreground
 * service of the microphone type, with a notification that shows the time and has Stop. Not
 * exported; it stops itself when the recording is done.
 */
@AndroidEntryPoint
class RecordingService : Service() {

    @Inject lateinit var recorder: LongRecorder

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watch: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            recorder.stop()
            return START_NOT_STICKY
        }
        ensureChannel()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(0, RecordingPhase.RECORDING), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        if (watch == null) {
            watch = scope.launch {
                recorder.state.distinctUntilChangedBy { it.phase to it.seconds / 5 }.collect { s ->
                    if (s.phase == RecordingPhase.IDLE) {
                        ServiceCompat.stopForeground(this@RecordingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(s.seconds, s.phase))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(seconds: Int, phase: RecordingPhase): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val recording = phase == RecordingPhase.RECORDING
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_chat)
            .setContentTitle(if (recording) "Recording · ${Recordings.stamp(seconds * 1000L)}" else "Writing the recording down")
            .setContentText(if (recording) "Written down on the tablet as it goes. Nothing leaves it." else "Then it's saved to Notes.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .apply { if (recording) addAction(0, "Stop", stop) }
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Recordings", NotificationManager.IMPORTANCE_LOW).apply {
                description = "While a long recording is under way. Says only that it is, and for how long."
                setShowBadge(false)
            }
        )
    }

    companion object {
        private const val CHANNEL_ID = "recordings"
        private const val NOTIFICATION_ID = 4_404
        private const val ACTION_STOP = "app.localmind.assistant.recording.STOP"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, RecordingService::class.java))
        }
    }
}
