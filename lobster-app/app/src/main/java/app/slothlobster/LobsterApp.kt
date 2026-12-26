package app.slothlobster

import android.app.Application
import androidx.work.Configuration
import app.slothlobster.run.LobsterWorker
import app.slothlobster.run.Notifier

/**
 * (1.33) A [Configuration.Provider], so WorkManager starts on demand with these settings the first
 * time it's asked for ([LobsterWorker.schedule], below). (1.43.1) The only way it starts now: the
 * manifest removes androidx.startup's WorkManagerInitializer, as WorkManager requires of a
 * provider (lint's RemoveWorkManagerInitializer), so the tablet and the screen check (Robolectric,
 * which doesn't run start-up providers) start it the same way.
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
