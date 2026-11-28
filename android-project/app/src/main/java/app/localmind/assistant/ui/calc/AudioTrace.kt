package app.localmind.assistant.ui.calc

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * (1.58) Audio trace: a curve played as a tone from left to right across the view, higher where
 * the curve is higher, silent where it has no value, so it can be followed by ear (as Desmos does).
 * Made on the tablet as plain sound; no permission, nothing recorded.
 */
class AudioTrace {
    private var track: AudioTrack? = null

    /** Plays [values] (left to right) over [seconds], low at [lo] and two octaves up at [hi]. */
    fun play(values: DoubleArray, lo: Double, hi: Double, seconds: Double = 3.0) {
        stop()
        if (values.isEmpty() || !(hi > lo)) return
        val rate = 22_050
        val n = (rate * seconds).toInt()
        val pcm = ShortArray(n)
        var phase = 0.0
        var level = 0.0
        for (i in 0 until n) {
            val v = values[((i.toLong() * values.size) / n).toInt()]
            val sounding = v.isFinite()
            // A short fade in and out at gaps, so they're heard as gaps and not clicks.
            level = if (sounding) minOf(1.0, level + 1.0 / 200) else maxOf(0.0, level - 1.0 / 200)
            if (level == 0.0) { phase = 0.0; continue }
            val t = if (sounding) ((v - lo) / (hi - lo)).coerceIn(0.0, 1.0) else 0.5
            val freq = 220.0 * 2.0.pow(2 * t)
            phase += 2 * PI * freq / rate
            if (phase > 2 * PI) phase -= 2 * PI
            pcm[i] = (sin(phase) * level * 0.3 * Short.MAX_VALUE).toInt().toShort()
        }
        val t = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(n * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return
        t.write(pcm, 0, n)
        runCatching { t.play() }
        track = t
    }

    fun stop() {
        track?.let { t ->
            runCatching { t.stop() }
            t.release()
        }
        track = null
    }
}
