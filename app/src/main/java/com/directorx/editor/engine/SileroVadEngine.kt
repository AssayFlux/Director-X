package com.directorx.editor.engine

import android.content.Context
import android.net.Uri
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

data class SpeechActivitySegment(val startMs: Long, val endMs: Long) {
    init {
        require(startMs >= 0L && endMs > startMs)
    }
}

/**
 * Streaming-frame Silero VAD adapter.
 *
 * The app decodes at most five minutes of source audio, downmixes and linearly
 * resamples it to 16 kHz, then feeds the model its documented 512-sample frames
 * with 64 samples of context and the recurrent [2,1,128] state. A single
 * serialized session owns its state per analysis call; calls never share state.
 */
@Singleton
class SileroVadEngine @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
    private val audioEngine: AudioEngine,
    memoryTrimRegistry: MemoryTrimRegistry,
) {
    private val sessionMutex = Mutex()
    private val lifecycleScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val trimReleaseScheduled = AtomicBoolean(false)
    @Volatile private var sessionHandle: OnnxSessionFactory.SessionHandle? = null
    @Volatile private var sessionEnvironment: OrtEnvironment? = null

    init {
        memoryTrimRegistry.register(
            MemoryTrimAction.UNLOAD_LARGE_MODELS,
            "model.sileroVadSession",
        ) {
            // Never close a session while an inference call owns its recurrent state.
            if (!sessionMutex.tryLock()) {
                scheduleSessionRelease()
            } else {
                try {
                    closeSessionLocked()
                } finally {
                    sessionMutex.unlock()
                }
            }
        }
    }

    companion object {
        const val MODEL_SHA256 = "a4a068cd6cf1ea8355b84327595838ca748ec29a25bc91fc82e6c299ccdc5808"
        private const val MODEL_RELATIVE_PATH = "models/audio/silero-vad/model.onnx"
        private const val MODEL_MIN_BYTES = 2_000_000L
        private const val MAX_DURATION_MS = 5 * 60 * 1000L
        // Bound decoded interleaved PCM independently of duration and codec output format.
        private const val MAX_DECODED_PCM_SAMPLES = 32_000_000
        private const val SAMPLE_RATE = 16_000
        private const val FRAME_SAMPLES = 512
        private const val CONTEXT_SAMPLES = 64
        private const val INPUT_SAMPLES = FRAME_SAMPLES + CONTEXT_SAMPLES
        private const val STATE_FLOATS = 2 * 1 * 128
    }

    fun isModelReady(): Boolean {
        val file = File(context.filesDir, MODEL_RELATIVE_PATH)
        return file.isFile && file.length() >= MODEL_MIN_BYTES && sha256(file) == MODEL_SHA256
    }

    suspend fun detectSpeech(
        uri: Uri,
        onProgress: (Float) -> Unit = {},
    ): List<SpeechActivitySegment> = withContext(Dispatchers.IO) {
        require(uri.scheme == "content" || uri.scheme == "file") {
            "Silero VAD accepts only local content:// or file:// media URIs"
        }
        val format = audioEngine.probeAudioFormat(uri)
            ?: throw IllegalArgumentException("Silero VAD could not find a decodable audio track")
        require(format.sampleRate in 8_000..192_000 && format.channelCount in 1..8) {
            "Silero VAD source audio format is outside supported bounds"
        }
        require(format.durationUs <= 0L || format.durationUs <= MAX_DURATION_MS * 1_000L) {
            "Silero VAD is limited to five minutes per analysis; split longer media into ranges"
        }
        if (format.durationUs > 0L) {
            val estimatedSamples = format.durationUs.toDouble() / 1_000_000.0 *
                format.sampleRate.toDouble() * format.channelCount.toDouble()
            require(estimatedSamples <= MAX_DECODED_PCM_SAMPLES.toDouble()) {
                "Silero VAD source exceeds the bounded decoded-PCM memory budget; use a lower-rate or shorter audio range"
            }
        }
        check(isModelReady()) { "Silero VAD model is missing or failed SHA-256 verification" }

        val decoded = audioEngine.decodeToPcmWithFormat(uri, maxSamples = MAX_DECODED_PCM_SAMPLES)
        require(decoded.samples.isNotEmpty() && decoded.sampleRate > 0 && decoded.channelCount in 1..8) {
            "Silero VAD received no decoded PCM audio"
        }
        val sourceFrames = decoded.samples.size / decoded.channelCount
        require(sourceFrames > 0 && sourceFrames.toLong() * 1_000L <=
            decoded.sampleRate.toLong() * MAX_DURATION_MS) {
            "Silero VAD decoded audio exceeds its five-minute processing limit"
        }
        currentCoroutineContext().ensureActive()
        val mono16k = AudioModelPreprocessor.toMono16k(decoded.samples, decoded.sampleRate, decoded.channelCount)
        currentCoroutineContext().ensureActive()
        require(mono16k.isNotEmpty()) { "Silero VAD could not resample source audio" }

        sessionMutex.withLock {
            currentCoroutineContext().ensureActive()
            val session = getSession()
            val recurrentState = FloatArray(STATE_FLOATS)
            val contextSamples = FloatArray(CONTEXT_SAMPLES)
            val probabilities = ArrayList<Float>((mono16k.size + FRAME_SAMPLES - 1) / FRAME_SAMPLES)
            val frame = FloatArray(INPUT_SAMPLES)
            val environment = requireNotNull(sessionEnvironment)

            var offset = 0
            while (offset < mono16k.size) {
                currentCoroutineContext().ensureActive()
                contextSamples.copyInto(frame, destinationOffset = 0)
                val available = min(FRAME_SAMPLES, mono16k.size - offset)
                mono16k.copyInto(
                    destination = frame,
                    destinationOffset = CONTEXT_SAMPLES,
                    startIndex = offset,
                    endIndex = offset + available,
                )
                if (available < FRAME_SAMPLES) {
                    frame.fill(0f, CONTEXT_SAMPLES + available, INPUT_SAMPLES)
                }

                // Tensor creation itself can fail (native allocation pressure).
                // Own each tensor immediately so a later allocation failure cannot
                // leak an earlier ONNX native buffer.
                var audioTensor: OnnxTensor? = null
                var stateTensor: OnnxTensor? = null
                var sampleRateTensor: OnnxTensor? = null
                try {
                    audioTensor = OnnxTensor.createTensor(
                        environment, FloatBuffer.wrap(frame), longArrayOf(1L, INPUT_SAMPLES.toLong())
                    )
                    stateTensor = OnnxTensor.createTensor(
                        environment, FloatBuffer.wrap(recurrentState), longArrayOf(2L, 1L, 128L)
                    )
                    sampleRateTensor = OnnxTensor.createTensor(
                        environment, LongBuffer.wrap(longArrayOf(SAMPLE_RATE.toLong())), longArrayOf(1L)
                    )
                    session.session.run(
                        mapOf(
                            "input" to requireNotNull(audioTensor),
                            "state" to requireNotNull(stateTensor),
                            "sr" to requireNotNull(sampleRateTensor),
                        )
                    ).use { result ->
                        val probabilityTensor = result.get("output").get() as OnnxTensor
                        val stateOutput = result.get("stateN").get() as OnnxTensor
                        val probabilityBuffer = probabilityTensor.floatBuffer.duplicate()
                        check(probabilityBuffer.remaining() >= 1) {
                            "Silero VAD returned an empty probability tensor"
                        }
                        val probability = probabilityBuffer.get()
                        check(probability.isFinite() && probability in 0f..1f) {
                            "Silero VAD returned an invalid speech probability"
                        }
                        probabilities += probability
                        val nextState = stateOutput.floatBuffer.duplicate()
                        check(nextState.remaining() == STATE_FLOATS) {
                            "Silero VAD returned an unexpected recurrent-state shape"
                        }
                        nextState.get(recurrentState)
                    }
                } finally {
                    sampleRateTensor?.close()
                    stateTensor?.close()
                    audioTensor?.close()
                }

                // The last 64 samples of this frame become the next frame's context.
                frame.copyInto(
                    destination = contextSamples,
                    destinationOffset = 0,
                    startIndex = FRAME_SAMPLES,
                    endIndex = INPUT_SAMPLES,
                )
                offset += available
                onProgress((offset.toFloat() / mono16k.size).coerceIn(0f, 1f))
            }
            SileroVadPostProcessor.toSegments(probabilities)
        }
    }

    private fun scheduleSessionRelease() {
        if (!trimReleaseScheduled.compareAndSet(false, true)) return
        lifecycleScope.launch {
            try {
                sessionMutex.withLock { closeSessionLocked() }
            } finally {
                trimReleaseScheduled.set(false)
            }
        }
    }

    /** Caller must own [sessionMutex]. */
    private fun closeSessionLocked() {
        val active = sessionHandle
        try {
            active?.close()
        } finally {
            sessionHandle = null
            sessionEnvironment = null
        }
    }

    private fun getSession(): OnnxSessionFactory.SessionHandle {
        sessionHandle?.let { return it }
        val model = File(context.filesDir, MODEL_RELATIVE_PATH)
        check(isModelReady()) { "Silero VAD model is unavailable or corrupt" }
        val environment = OrtEnvironment.getEnvironment()
        val created = OnnxSessionFactory.createSession(environment, model.absolutePath, cpuThreads = 2)
        sessionEnvironment = environment
        sessionHandle = created
        return created
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

/** Pure hysteresis/smoothing stage, intentionally independent of ONNX Runtime. */
internal object SileroVadPostProcessor {
    private const val FRAME_MS = 32L
    private const val SPEECH_THRESHOLD = 0.50f
    private const val SILENCE_THRESHOLD = 0.35f
    private const val MIN_SPEECH_MS = 120L
    private const val MIN_SILENCE_MS = 180L
    private const val PADDING_MS = 30L

    fun toSegments(probabilities: List<Float>): List<SpeechActivitySegment> {
        if (probabilities.isEmpty()) return emptyList()
        require(probabilities.all { it.isFinite() && it in 0f..1f })
        val result = mutableListOf<SpeechActivitySegment>()
        var speechStart: Long? = null
        var speechOnset: Long? = null
        var silenceStart: Long? = null

        probabilities.forEachIndexed { index, probability ->
            val timestamp = index * FRAME_MS
            if (speechStart == null) {
                if (probability >= SPEECH_THRESHOLD) {
                    speechOnset = timestamp
                    speechStart = (timestamp - PADDING_MS).coerceAtLeast(0L)
                    silenceStart = null
                }
            } else if (probability < SILENCE_THRESHOLD) {
                if (silenceStart == null) silenceStart = timestamp
                if (timestamp - requireNotNull(silenceStart) >= MIN_SILENCE_MS) {
                    val onset = requireNotNull(speechOnset)
                    val end = (requireNotNull(silenceStart) + PADDING_MS)
                        .coerceAtLeast(requireNotNull(speechStart) + 1L)
                    // Minimum speech duration excludes trailing silence and padding.
                    if (requireNotNull(silenceStart) - onset >= MIN_SPEECH_MS) {
                        result += SpeechActivitySegment(requireNotNull(speechStart), end)
                    }
                    speechStart = null
                    speechOnset = null
                    silenceStart = null
                }
            } else {
                silenceStart = null
            }
        }

        speechStart?.let { start ->
            val onset = requireNotNull(speechOnset)
            val end = (probabilities.size * FRAME_MS).coerceAtLeast(start + 1L)
            if (end - onset >= MIN_SPEECH_MS) result += SpeechActivitySegment(start, end)
        }
        return result
    }
}
