package app.slothlobster.run

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.slothlobster.MainActivity
import app.slothlobster.R

/** The Lobster's two kinds of notice: a quiet "awake" one, and "brought back" when something lands. */
object Notifier {
    const val AWAKE_CHANNEL = "awake"
    const val CATCH_CHANNEL = "catch"
    const val AWAKE_ID = 7101
    /** (1.14) A rushed edition job's notice, below Android 12 only. */
    const val RUSH_ID = 7102
    private var nextId = 7200

    fun channels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(AWAKE_CHANNEL, "Awake", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Shown while the Lobster stays awake to check the mailbox"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CATCH_CHANNEL, "Brought back", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When a job is done, a brief is ready or a watched page changes"
            }
        )
    }

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    fun awake(context: Context, text: String): Notification =
        NotificationCompat.Builder(context, AWAKE_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_lobster)
            .setContentTitle("SlothLobster is awake")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openApp(context))
            .build()

    /**
     * (1.29) A breaking headline: opens SlothLlama's Express when it's yours (same signing key),
     * else the Lobster. It goes on its own channel, so you can silence it alone in Android.
     */
    fun breaking(context: Context, title: String, text: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(BREAKING_CHANNEL, "Breaking headlines", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A story many outlets carry at once, between papers"
            }
        )
        val llama = app.slothlobster.HandOff.llamaPackage(context.packageName)
        val open = if (app.slothlobster.HandOff.llamaIsOurs(context)) {
            PendingIntent.getActivity(
                context, 1,
                Intent(LLAMA_SHORTCUT).setPackage(llama).setClassName(llama, "app.localmind.assistant.MainActivity")
                    .putExtra("target", "express").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else openApp(context)
        val n = NotificationCompat.Builder(context, BREAKING_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_lobster)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(BREAKING_ID, n) }
    }

    const val BREAKING_CHANNEL = "breaking"
    /** One at a time: a newer breaking story replaces the notice of the last. */
    const val BREAKING_ID = 7103
    private const val LLAMA_SHORTCUT = "app.localmind.assistant.SHORTCUT"

    fun brought(context: Context, title: String, text: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val n = NotificationCompat.Builder(context, CATCH_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_lobster)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(nextId++, n) }
    }
}
