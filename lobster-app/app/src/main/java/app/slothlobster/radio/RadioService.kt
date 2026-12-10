package app.slothlobster.radio

import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommands
import app.slothlobster.MainActivity
import app.slothlobster.R
import app.slothlobster.core.Lobster
import app.slothlobster.core.Station
import app.slothlobster.web.Web
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * (1.21) The radio: Media3's ExoPlayer in a media session service, so it plays on with the screen
 * off and shows in the notification and on the lock screen, with headphone and Bluetooth buttons.
 *
 * Safety: every stream goes through the Lobster's own HTTP client (public addresses only, HTTPS
 * only, redirects stay on HTTPS), and only stations the Lobster already knows (favourites and
 * recent ones) can be played: a request from outside names a station, never an address. The
 * service isn't exported; Android's own media session is how the system reaches it.
 *
 * A dropped stream is tried again after 2, 4, 8, 15, 30 and then 60 seconds (ten tries); a stream
 * that can't be read or decoded isn't. The sleep timer fades out over the last ten seconds. The
 * radio alarm starts it here, on the alarm volume, rising gently.
 */
@OptIn(UnstableApi::class)
class RadioService : MediaSessionService() {

    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val handler = Handler(Looper.getMainLooper())
    private val scope = MainScope()
    private var tries = 0
    private val lobster by lazy { Lobster.get(applicationContext) }

    override fun onCreate() {
        super.onCreate()
        val http = OkHttpDataSource.Factory(Web.streaming()).setUserAgent(Web.USER_AGENT)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .setAudioAttributes(MEDIA, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(listener)
        session = MediaSession.Builder(this, player)
            .setCallback(callback)
            .setSessionActivity(openListen())
            .build()
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_lobster) })
        // The sleep timer: a new time replaces the old; 0 turns it off.
        scope.launch {
            RadioLive.now.map { it.sleepAt }.distinctUntilChanged().collectLatest { at ->
                if (at <= 0) return@collectLatest
                val fadeFrom = at - FADE_MS
                delay((fadeFrom - System.currentTimeMillis()).coerceAtLeast(0))
                val steps = 20
                for (i in steps downTo 1) {
                    player.volume = i / steps.toFloat()
                    delay(FADE_MS / steps)
                }
                player.pause()
                player.volume = 1f
                RadioLive.set { it.copy(sleepAt = 0) }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        if (intent?.action == RadioAlarm.ACTION_WAKE) wake()
        return result
    }

    /** Swiped away while playing: it plays on (it's the radio). Not playing: it goes. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        RadioLive.ended()
        super.onDestroy()
    }

    // --- the radio alarm ---

    /** The alarm went off: the wake station plays on the alarm volume, rising from a third over a minute. */
    private fun wake() {
        val radio = lobster.store.value.radio
        val station = RadioBook.find(radio, radio.wake.stationId)
        if (station == null) {
            RadioAlarm.couldntPlay(this, radio.wake.stationId, "The alarm's station is no longer in your favourites")
            return
        }
        player.setAudioAttributes(ALARM, false)
        RadioLive.set { it.copy(waking = true, problem = "") }
        val (ids, at) = RadioBook.queue(radio, station)
        player.setMediaItems(ids.mapNotNull { id -> RadioBook.find(radio, id)?.let(::item) }, at, C.TIME_UNSET)
        player.volume = 0.33f
        player.prepare()
        player.play()
        // Rises to full over a minute.
        for (i in 1..12) handler.postDelayed({ player.volume = (0.33f + i * (0.67f / 12)).coerceAtMost(1f) }, i * 5_000L)
        // Silence a minute later is worse than no alarm: then a notification rings instead.
        handler.postDelayed({
            if (!player.isPlaying) RadioAlarm.couldntPlay(this, station.name, RadioLive.now.value.problem.ifBlank { "The station didn't answer" })
        }, WAKE_CHECK_MS)
    }

    // --- the player ---

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                tries = 0
                handler.removeCallbacks(retry)
            }
            RadioLive.set { it.copy(playing = isPlaying, retryIn = if (isPlaying) 0 else it.retryIn, problem = if (isPlaying) "" else it.problem) }
            syncPaused()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            RadioLive.set { it.copy(buffering = playbackState == Player.STATE_BUFFERING) }
            syncPaused()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = syncPaused()

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val station = mediaItem?.mediaId?.let { RadioBook.find(lobster.store.value.radio, it) }
            tries = 0
            handler.removeCallbacks(retry)
            RadioLive.set { it.copy(station = station, onAir = "", retryIn = 0, problem = "") }
            if (station != null) {
                lobster.store.update { s -> s.copy(radio = RadioBook.played(s.radio, station)) }
                if (lobster.store.value.radio.countClicks) lobster.scope.launch { RadioBrowser.click(station.id) }
            }
        }

        override fun onMetadata(metadata: Metadata) {
            for (i in 0 until metadata.length()) {
                val icy = metadata.get(i) as? IcyInfo ?: continue
                val on = RadioBook.onAir(icy.title)
                val station = RadioLive.now.value.station
                // Some streams send their own name as "now playing": not worth showing twice.
                RadioLive.set { it.copy(onAir = if (station != null && on.equals(station.name, ignoreCase = true)) "" else on) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val code = error.errorCode
            val wait = if (RadioAccess.retryable(code)) RadioBook.retryAfter(tries) else null
            if (wait == null) {
                RadioLive.set { it.copy(playing = false, buffering = false, retryIn = 0, problem = RadioAccess.why(code)) }
                lobster.store.log("radio", "Stopped", "${RadioLive.now.value.station?.name.orEmpty()} · ${error.errorCodeName}")
                return
            }
            tries++
            RadioLive.set { it.copy(playing = false, buffering = false, retryIn = wait, problem = RadioAccess.why(code)) }
            handler.removeCallbacks(retry)
            handler.postDelayed(retry, wait * 1000L)
        }
    }

    /** Paused by you (not stopped, not failed): the strip on other screens stays, to play on. */
    private fun syncPaused() {
        val paused = !player.playWhenReady && player.mediaItemCount > 0 && player.playbackState != Player.STATE_IDLE
        RadioLive.set { it.copy(paused = paused) }
    }

    /** Another try at the stream in hand, from the live edge. */
    private val retry = Runnable {
        if (player.mediaItemCount == 0) return@Runnable
        RadioLive.set { it.copy(retryIn = 0, buffering = true) }
        player.seekToDefaultPosition()
        player.prepare()
        player.play()
    }

    private val callback = object : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val level = RadioAccess.level(
                packageName = controller.packageName,
                own = packageName,
                uid = controller.uid,
                notification = session.isMediaNotificationController(controller),
                legacy = MediaSession.ControllerInfo.LEGACY_CONTROLLER_PACKAGE_NAME
            )
            return when (level) {
                RadioAccess.Level.FULL -> super.onConnect(session, controller)
                RadioAccess.Level.BUTTONS -> MediaSession.ConnectionResult.accept(SessionCommands.EMPTY, BUTTONS)
                RadioAccess.Level.NONE -> MediaSession.ConnectionResult.reject()
            }
        }

        /** Stations are named by their id; what they play is looked up here, never taken from the request. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val radio = lobster.store.value.radio
            val items = mediaItems.mapNotNull { m -> RadioBook.find(radio, m.mediaId)?.let(::item) }.toMutableList()
            // A normal play (not the alarm) goes back to the media volume.
            if (RadioLive.now.value.waking && controller.packageName == packageName) {
                player.setAudioAttributes(MEDIA, true)
                player.volume = 1f
                RadioLive.set { it.copy(waking = false) }
            }
            return Futures.immediateFuture(items)
        }
    }

    private fun item(s: Station): MediaItem = MediaItem.Builder()
        .setMediaId(s.id)
        .setUri(s.stream)
        .apply { if (s.hls) setMimeType(MimeTypes.APPLICATION_M3U8) }
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(s.name)
                .setArtist("Live radio")
                .setStation(s.name)
                .build()
        )
        .build()

    private fun openListen(): PendingIntent = PendingIntent.getActivity(
        this, 7310,
        Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_LISTEN).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private companion object {
        const val FADE_MS = 10_000L
        const val WAKE_CHECK_MS = 60_000L
        val MEDIA: AudioAttributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        val ALARM: AudioAttributes = AudioAttributes.Builder().setUsage(C.USAGE_ALARM).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()

        /** What the system (notification, lock screen, headphones, Bluetooth) may do: buttons only. */
        val BUTTONS: Player.Commands = Player.Commands.Builder().addAll(
            Player.COMMAND_PLAY_PAUSE,
            Player.COMMAND_PREPARE,
            Player.COMMAND_STOP,
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
            Player.COMMAND_GET_TIMELINE,
            Player.COMMAND_GET_METADATA
        ).build()
    }
}
