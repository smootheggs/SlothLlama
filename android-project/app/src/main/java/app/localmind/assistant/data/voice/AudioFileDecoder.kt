package app.localmind.assistant.data.voice

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import app.localmind.assistant.domain.voice.SpeechSegments
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (1.88) An audio file you pick (a voice memo from another app, a recording of a lesson) as the
 * 16 kHz mono samples the voice models read. Android's own decoders do the work (MediaExtractor
 * and MediaCodec: m4a, mp3, ogg, opus, wav, flac…), on the device; the file is read once through
 * the link the picker gave and nothing is copied. At most [SpeechSegments.MEMO_SECONDS] are read.
 */
@Singleton
class AudioFileDecoder @Inject constructor(@ApplicationContext private val context: Context) {

    /** The file's sound, mixed to one channel and brought to 16 kHz; [onSeconds] counts what's read. */
    suspend fun decode(uri: Uri, onSeconds: (Int) -> Unit = {}): Decoded = withContext(Dispatchers.IO) {
        val type = context.contentResolver.getType(uri).orEmpty()
        require(type.isEmpty() || type.startsWith("audio/") || type == "application/ogg") { "That isn't an audio file." }
        val extractor = MediaExtractor()
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { fd -> extractor.setDataSource(fd.fileDescriptor) }
                ?: error("That file couldn't be opened.")
            val track = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            } ?: error("There's no sound in that file.")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            decodeTrack(extractor, format, onSeconds)
        } finally {
            extractor.release()
        }
    }

    private suspend fun decodeTrack(extractor: MediaExtractor, format: MediaFormat, onSeconds: (Int) -> Unit): Decoded {
        val mime = format.getString(MediaFormat.KEY_MIME) ?: error("That file's sound can't be read.")
        val codec = runCatching { MediaCodec.createDecoderByType(mime) }.getOrElse { error("This tablet can't read that kind of audio.") }
        var rate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44_100
        var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
        var floats = false
        val out = Resampler(VoiceTranscriber.SAMPLE_RATE)
        val limit = SpeechSegments.MEMO_SECONDS.toLong() * VoiceTranscriber.SAMPLE_RATE
        var cut = false
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastSecond = -1
            while (!outputDone) {
                kotlin.coroutines.coroutineContext.ensureActive()
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (i >= 0) {
                        val buffer = codec.getInputBuffer(i) ?: error("The decoder stopped.")
                        val n = extractor.readSampleData(buffer, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, extractor.sampleTime.coerceAtLeast(0), 0)
                            extractor.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        floats = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    o >= 0 -> {
                        val buffer = codec.getOutputBuffer(o)
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val pcm = buffer.slice().order(ByteOrder.nativeOrder())
                            val ch = channels.coerceAtLeast(1)
                            if (floats) {
                                val fb = pcm.asFloatBuffer()
                                while (fb.remaining() >= ch) {
                                    var sum = 0f
                                    repeat(ch) { sum += fb.get() }
                                    out.add(sum / ch, rate)
                                }
                            } else {
                                val sb = pcm.asShortBuffer()
                                while (sb.remaining() >= ch) {
                                    var sum = 0f
                                    repeat(ch) { sum += sb.get() / 32768f }
                                    out.add(sum / ch, rate)
                                }
                            }
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                        val second = (out.size / VoiceTranscriber.SAMPLE_RATE).toInt()
                        if (second != lastSecond) {
                            lastSecond = second
                            onSeconds(second)
                        }
                        if (out.size >= limit) {
                            cut = true
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }
        return Decoded(out.toArray(limit.toInt()), cut)
    }

    /** The samples, and whether the file was longer than a memo and was cut short. */
    class Decoded(val samples: FloatArray, val cut: Boolean)

    /**
     * Brings any rate to [target] by averaging the source samples that fall in each output sample
     * (enough of a low-pass for speech) or, going up, by holding the last one.
     */
    private class Resampler(private val target: Int) {
        private var data = FloatArray(target * 30)
        var size = 0L
            private set
        private var acc = 0f
        private var accN = 0
        private var pos = 0.0

        fun add(v: Float, rate: Int) {
            val step = target.toDouble() / rate.coerceAtLeast(1)
            pos += step
            if (step >= 1.0) {
                while (pos >= 1.0) {
                    push(v)
                    pos -= 1.0
                }
                return
            }
            acc += v
            accN++
            if (pos >= 1.0) {
                push(acc / accN)
                acc = 0f
                accN = 0
                pos -= 1.0
            }
        }

        private fun push(v: Float) {
            if (size >= data.size) data = data.copyOf(data.size * 2)
            data[size.toInt()] = v
            size++
        }

        fun toArray(max: Int): FloatArray = data.copyOf(minOf(size, max.toLong()).toInt())
    }

    private companion object {
        const val TIMEOUT_US = 10_000L
    }
}
