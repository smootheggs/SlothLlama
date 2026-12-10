package app.slothlobster.radio

import app.slothlobster.core.Station
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * (1.21) What the radio is doing, for the screens: the player lives in [RadioService], in this
 * same app, and tells this what it plays, what the stream says is on, and whether it's trying
 * to reconnect. Screens send commands through a MediaController; sleep goes through here.
 */
object RadioLive {

    data class Now(
        val station: Station? = null,
        val playing: Boolean = false,
        /** Waiting for the stream (starting, or after a drop). */
        val buffering: Boolean = false,
        /** What the stream says is on ("Artist - Title", a programme), cleaned; "" when it says nothing. */
        val onAir: String = "",
        /** Seconds until the next reconnect try; 0 when not reconnecting. */
        val retryIn: Int = 0,
        /** Why it stopped, in words; "" when it didn't. */
        val problem: String = "",
        /** When the sleep timer stops it (millis); 0 when there's none. */
        val sleepAt: Long = 0,
        /** Playing as the radio alarm (on the alarm volume). */
        val waking: Boolean = false,
        /** Paused with the station still loaded (play carries on from here). */
        val paused: Boolean = false
    ) {
        /** Sound, or trying for it. */
        val active: Boolean get() = station != null && (playing || buffering || retryIn > 0)

        /** Worth a strip at the bottom of the other screens: playing, paused, or stopped by a problem. */
        val shown: Boolean get() = station != null && (active || paused || problem.isNotEmpty())
    }

    private val _now = MutableStateFlow(Now())
    val now: StateFlow<Now> = _now.asStateFlow()

    fun set(change: (Now) -> Now) = _now.update(change)

    /** Stops in [minutes] (fading out over the last few seconds); 0 turns the timer off. */
    fun sleepIn(minutes: Int) = set { it.copy(sleepAt = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0) }

    /** The service ended: nothing plays. The sleep timer goes with it. */
    fun ended() = set { Now(station = it.station) }
}
