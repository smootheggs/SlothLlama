package app.slothlobster

import android.app.Application
import androidx.work.Configuration
import app.slothlobster.run.LobsterWorker
import app.slothlobster.run.Notifier

/**
 * (1.33) A [Configuration.Provider], so WorkManager can start on demand with its default settings
 * whenever nothing has started it yet. On the tablet Android's start-up provider still starts it
 * first, exactly as before; the screen check (Robolectric) doesn't run start-up providers, and
 * without this the first [LobsterWorker.schedule] threw "WorkManager is not initialized".
 */
class LobsterApp : Application(), Configuration.Provider {

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        // Crashes are noted in private storage for Settings → Diagnostics (nothing is sent).
        app.slothlobster.core.Diagnostics.install(this)
        Notifier.channels(this)
        app.slothlobster.radio.RadioAlarm.channel(this)
        LobsterWorker.schedule(this)
        // (1.42) The Public Suffix List, read once off the main thread (FeedHealth falls back to a
        // short built-in list until it's in).
        Thread {
            runCatching { assets.open("psl/public_suffix_list.dat").bufferedReader().use { app.slothlobster.jobs.Psl.install(it.readText()) } }
        }.apply { name = "psl"; isDaemon = true }.start()
    }
}
