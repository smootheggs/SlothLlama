package app.localmind.assistant.data.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.voice.PieceCutter
import app.localmind.assistant.domain.voice.Recordings
import app.localmind.assistant.domain.voice.SoundRing
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

/** (2.44) Where a long recording is. */
enum class RecordingPhase { IDLE, RECORDING, FINISHING }

/** (2.44) A long recording as the screen shows it. */
data class LongRecordingState(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val language: String = "auto",
    val seconds: Int = 0,
    val level: Float = 0f,
    /** The pieces written down so far, in order (the screen shows the newest). */
    val pieces: List<Recordings.Piece> = emptyList(),
    /** Pieces of sound waiting to be written down. */
    val behind: Int = 0,
    /** Cut where the speaker pauses by the VAD model, or at the quietest moment without it. */
    val vad: Boolean = false,
    /** Said once a recording is saved, or when something went wrong. */
    val message: String? = null
)

/**
 * (2.44) Records up to [Recordings.MAX_MINUTES], cutting the speech where the speaker pauses, and
 * writes each piece down while the recording goes on. Each piece's sound is kept in the app's
 * files only until its words are, and its words (with their time) as soon as they're written, so
 * a recording cut short by Android is finished next time. The finished recording becomes a note;
 * no sound is kept. Kept alive with the screen off by [RecordingService].
 */
@Singleton
class LongRecorder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transcriber: VoiceTranscriber,
    private val store: RecordingStore,
    private val notes: NotesStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(LongRecordingState(vad = vadAvailable()))
    val state: StateFlow<LongRecordingState> = _state.asStateFlow()

    @Volatile private var keepRecording = false
    private var job: Job? = null

    fun isReadyFor(language: String) = transcriber.isReadyFor(language)
    fun modelNeededFor(language: String) = transcriber.modelNeededFor(language)

    /** Recordings left from before, cut short: they can be finished now. */
    fun leftOver(): List<Recordings.Meta> = store.unfinished(except = activeId)

    @Volatile private var activeId: String? = null

    /** Starts recording (the caller holds RECORD_AUDIO and has started [RecordingService]). */
    fun start(language: String): Boolean {
        if (job?.isActive == true) return false
        if (!transcriber.isReadyFor(language)) {
            _state.update { it.copy(message = "Import ${transcriber.modelNeededFor(language)} on the Models screen first.") }
            return false
        }
        val meta = store.begin(language)
        activeId = meta.id
        keepRecording = true
        _state.value = LongRecordingState(RecordingPhase.RECORDING, language, vad = vadAvailable())
        job = scope.launch {
            try {
                run(meta)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "Recording stopped", e)
                // What was said so far isn't lost: it's kept, to be finished from Notes.
                _state.update {
                    it.copy(phase = RecordingPhase.IDLE, level = 0f,
                        message = "The recording stopped: ${e.message ?: e.javaClass.simpleName}. What was said so far can be finished from Notes.")
                }
            } finally {
                activeId = null
            }
        }
        return true
    }

    /** Stops recording; what's left is written down, then it's saved as a note. */
    fun stop() {
        keepRecording = false
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    /** Finishes a recording left from before: writes down what's left and saves it as a note. */
    fun finishLeftOver(id: String) {
        if (job?.isActive == true) return
        val meta = store.meta(id) ?: return
        job = scope.launch {
            try {
                _state.value = LongRecordingState(RecordingPhase.FINISHING, meta.language, pieces = store.pieces(id), behind = store.held(id).size)
                coroutineScope { writeDown(meta, done = { true }, wake = null) }
                save(meta, cutShort = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(phase = RecordingPhase.IDLE, message = "Couldn't finish it: ${e.message ?: e.javaClass.simpleName}") }
            }
        }
    }

    /** Lets a recording left from before go, unsaved. */
    fun discardLeftOver(id: String) {
        if (id != activeId) store.remove(id)
    }

    private suspend fun run(meta: Recordings.Meta) = coroutineScope {
        val wake = Channel<Unit>(Channel.CONFLATED)
        val recordingDone = java.util.concurrent.atomic.AtomicBoolean(false)
        val writer = launch { writeDown(meta, done = { recordingDone.get() }, wake = wake) }
        try {
            capture(meta) { startMs, samples ->
                store.hold(meta.id, startMs, samples)
                _state.update { it.copy(behind = store.held(meta.id).size) }
                wake.trySend(Unit)
            }
        } finally {
            store.end(meta.id)
            recordingDone.set(true)
            wake.trySend(Unit)
        }
        _state.update { it.copy(phase = RecordingPhase.FINISHING, level = 0f) }
        writer.join()
        save(meta, cutShort = false)
    }

    /** Writes down each held piece in turn until [done] and nothing's left. */
    private suspend fun writeDown(meta: Recordings.Meta, done: () -> Boolean, wake: Channel<Unit>?) {
        while (true) {
            val next = store.held(meta.id).firstOrNull()
            if (next == null) {
                if (done() || wake == null) return
                wake.receive()
                continue
            }
            val (startMs, file) = next
            val samples = store.samples(file, RATE)
            val text = if (samples == null || samples.isEmpty()) "" else transcriber.transcribe(samples, meta.language).trim()
            val piece = Recordings.Piece(startMs, startMs + (samples?.size ?: 0) * 1000L / RATE, text)
            store.written(meta.id, piece, file)
            _state.update { s -> s.copy(pieces = if (text.isEmpty()) s.pieces else s.pieces + piece, behind = store.held(meta.id).size) }
        }
    }

    /** The recording as one note (or a few, if it's very long), and the folder goes. */
    private fun save(meta: Recordings.Meta, cutShort: Boolean) {
        val pieces = store.pieces(meta.id)
        val minutes = ((pieces.maxOfOrNull { it.endMs } ?: 0L) / 60_000L).toInt()
        val name = Recordings.LANGUAGES.firstOrNull { it.first == meta.language }?.second?.takeIf { meta.language != "auto" }
        val heading = listOfNotNull(
            "Recording", SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(meta.startedAt)),
            if (minutes > 0) "$minutes min" else null, name, if (cutShort) "cut short" else null
        ).joinToString(" · ")
        val texts = Recordings.asNotes(heading, pieces)
        // (2.58) A talk, a lesson or a meeting is others' words: outside text.
        texts.forEach { notes.add(it, outside = true) }
        store.remove(meta.id)
        _state.update {
            it.copy(
                phase = RecordingPhase.IDLE, level = 0f, behind = 0,
                message = when {
                    texts.isEmpty() -> "No words were heard, so there's no note."
                    texts.size == 1 -> "Saved to Notes."
                    else -> "Saved to Notes, in ${texts.size} parts."
                }
            )
        }
    }

    /** The microphone, until [stop] or the limit: each piece of speech handed to [onPiece]. */
    @SuppressLint("MissingPermission")
    private suspend fun capture(meta: Recordings.Meta, onPiece: (Long, FloatArray) -> Unit) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val minBuffer = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, RATE) * 2)
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("The microphone isn't available.")
        }
        val vad = runCatching { newVad() }.getOrNull()
        val maxSamples = Recordings.MAX_MINUTES * 60L * RATE
        var total = 0L
        val chunk = ShortArray(WINDOW * 4)
        val window = FloatArray(WINDOW)
        var filled = 0
        // (2.50) Pieces sized for the voice model, with a little sound either side from [ring].
        val cutter = PieceCutter(RATE, transcriber.pieceSecondsFor(meta.language))
        val ring = SoundRing(RING_SECONDS * RATE)
        fun hand(ranges: List<LongRange>) {
            for (range in ranges) {
                val sound = ring.copy(range)
                if (sound.isEmpty()) continue
                for (part in cutter.split(sound)) {
                    onPiece((range.first + part.first) * 1000L / RATE, sound.copyOfRange(part.first, part.last + 1))
                }
            }
        }
        fun drain(v: Vad) {
            while (!v.empty()) {
                val seg = v.front()
                hand(cutter.speech(seg.start.toLong(), seg.samples.size, ring.total))
                v.pop()
            }
        }
        // Without the VAD model: a growing buffer, cut at its quietest moments.
        var buffer = FloatArray(0)
        var bufferStart = 0L
        try {
            recorder.startRecording()
            while (keepRecording && isActive && total < maxSamples) {
                val n = recorder.read(chunk, 0, chunk.size)
                if (n <= 0) continue
                var sumSquares = 0.0
                val floats = FloatArray(n) { i -> (chunk[i] / 32768f).also { sumSquares += it * it } }
                total += n
                ring.append(floats)
                _state.update { it.copy(seconds = (total / RATE).toInt(), level = (sqrt(sumSquares / n).toFloat() * 6).coerceIn(0f, 1f)) }
                if (vad != null) {
                    for (v in floats) {
                        window[filled++] = v
                        if (filled == WINDOW) {
                            vad.acceptWaveform(window.copyOf())
                            filled = 0
                            drain(vad)
                        }
                    }
                    hand(cutter.tick(ring.total))
                } else {
                    buffer += floats
                    val cuts = Recordings.cutsWithoutVad(buffer, RATE, cutter.capSeconds)
                    for (range in cuts) {
                        onPiece(bufferStart + range.first * 1000L / RATE, buffer.copyOfRange(range.first, range.last + 1))
                    }
                    val cut = cuts.lastOrNull()?.last?.plus(1)
                    if (cut != null) {
                        bufferStart += cut * 1000L / RATE
                        buffer = buffer.copyOfRange(cut, buffer.size)
                    }
                }
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
            // The speech still under way when it stopped.
            if (vad != null) {
                runCatching {
                    vad.flush()
                    drain(vad)
                    hand(cutter.finish(ring.total))
                }
                vad.release()
            } else if (buffer.size > RATE / 3) {
                for (part in cutter.split(buffer)) {
                    onPiece(bufferStart + part.first * 1000L / RATE, buffer.copyOfRange(part.first, part.last + 1))
                }
            }
        }
    }

    private fun newVad(): Vad? {
        if (!vadAvailable()) return null
        val config = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = VAD_ASSET,
                threshold = 0.5f,
                // (2.50) Shorter pauses count, so pieces end near the speaker's own breaks; they're
                // joined again by [PieceCutter] up to about 12 s.
                minSilenceDuration = 0.35f,
                minSpeechDuration = 0.25f,
                windowSize = WINDOW,
                maxSpeechDuration = Recordings.VAD_MAX_SPEECH_SECONDS.toFloat()
            ),
            sampleRate = RATE,
            numThreads = 1,
            provider = "cpu"
        )
        return Vad(context.assets, config)
    }

    private fun vadAvailable(): Boolean = runCatching { context.assets.open(VAD_ASSET).use { true } }.getOrDefault(false)

    private companion object {
        const val TAG = "LongRecorder"
        const val RATE = VoiceTranscriber.SAMPLE_RATE
        /** Silero's window at 16 kHz. */
        const val WINDOW = 512
        const val VAD_ASSET = "vad/silero_vad.onnx"
        /** (2.50) Sound kept for a piece's edges: the VAD's longest stretch, with room to spare. */
        const val RING_SECONDS = 64
    }
}
