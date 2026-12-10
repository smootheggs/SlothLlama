package app.slothlobster.radio

/**
 * (1.21) Who may control the radio's media session, and how. The service isn't exported, so
 * only this app can bind to it; the system still reaches the session through Android's own
 * media session (the notification, the lock screen, headphones, Bluetooth). Those get play,
 * pause, ⏮ ⏭ and stop, never "play this address": what plays is always picked in the Lobster.
 */
object RadioAccess {

    enum class Level { FULL, BUTTONS, NONE }

    /** System parts that show media controls or carry headphone buttons. */
    private val SYSTEM = setOf(
        "com.android.systemui",
        "com.android.bluetooth",
        "com.google.android.bluetooth",
        "android"
    )

    /**
     * [own] is this app's package; [legacy] is the name Android gives controllers that come through
     * its own media session; [uid] below 10000 is part of the system itself.
     */
    fun level(packageName: String, own: String, uid: Int, notification: Boolean, legacy: String): Level = when {
        packageName == own || notification -> Level.FULL
        packageName in SYSTEM || packageName == legacy || uid in 0 until FIRST_APP_UID -> Level.BUTTONS
        else -> Level.NONE
    }

    private const val FIRST_APP_UID = 10_000

    /** Whether a play that failed with [errorCode] (Media3's PlaybackException codes) is worth trying again. */
    fun retryable(errorCode: Int): Boolean = when (errorCode / 1000) {
        // 2xxx: the network or the server. 1xxx: unspecified, often a dropped stream.
        1, 2 -> true
        // 3xxx: the stream can't be read; 4xxx: it can't be decoded; others: the device.
        else -> false
    }

    /** Why it stopped, in words, from Media3's PlaybackException code. */
    fun why(errorCode: Int): String = when {
        errorCode == 2001 || errorCode == 2002 -> "The internet dropped"
        errorCode == 2004 -> "The station answered with an error"
        errorCode == 2007 -> "The station's address is unencrypted, so the Lobster won't play it"
        errorCode / 1000 == 2 -> "The stream couldn't be reached"
        errorCode / 1000 == 3 -> "This station's stream can't be read here"
        errorCode / 1000 == 4 -> "This station's sound can't be decoded on this device"
        else -> "The stream stopped"
    }
}
