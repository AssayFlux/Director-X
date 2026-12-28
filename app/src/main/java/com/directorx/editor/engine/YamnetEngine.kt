package com.directorx.editor.engine

import android.content.Context
import android.net.Uri
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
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
import java.io.FileInputStream
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

 data class YamnetClassScore(val index: Int, val label: String, val score: Float)
data class YamnetAudioWindow(val startMs: Long, val classes: List<YamnetClassScore>)

/** Offline YAMNet audio-event classifier using the pinned 521-class TFLite model. */
@Singleton
class YamnetEngine @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
    private val audioEngine: AudioEngine,
    memoryTrimRegistry: MemoryTrimRegistry,
) {
    private val inferenceMutex = Mutex()
    private val lifecycleScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val trimReleaseScheduled = AtomicBoolean(false)
    @Volatile private var interpreter: Interpreter? = null
    @Volatile private var labels: List<String>? = null

    init {
        memoryTrimRegistry.register(MemoryTrimAction.UNLOAD_LARGE_MODELS, "model.yamnetInterpreter") {
            if (!inferenceMutex.tryLock()) {
                scheduleInterpreterRelease()
            } else {
                try {
                    closeInterpreterLocked()
                } finally {
                    inferenceMutex.unlock()
                }
            }
        }
    }

    companion object {
        const val MODEL_SHA256 = "141fba1cdaae842c816f28edc4937e8b4f0af4c8df21862ccc6b52dc567993c3"
        const val LABELS_SHA256 = "cdf24d193e196d9e95912a2667051ae203e92a2ba09449218ccb40ef787c6df2"
        private const val MODEL_PATH = "models/audio/yamnet/model.tflite"
        private const val LABELS_PATH = "models/audio/yamnet/yamnet_class_map.csv"
        private const val MIN_MODEL_BYTES = 15_000_000L
        private const val SAMPLE_RATE = 16_000
        private const val WINDOW_SAMPLES = 15_600
        private const val HOP_SAMPLES = 7_680
        private const val CLASS_COUNT = 521
        private const val MAX_DURATION_MS = 5 * 60 * 1000L
        private const val MAX_DECODED_PCM_SAMPLES = 32_000_000
    }

    fun isModelReady(): Boolean {
        val model = File(context.filesDir, MODEL_PATH)
        val classMap = File(context.filesDir, LABELS_PATH)
        val payloadVerified = model.isFile && model.length() >= MIN_MODEL_BYTES &&
            sha256(model) == MODEL_SHA256 && classMap.isFile && classMap.length() > 1_000L &&
            sha256(classMap) == LABELS_SHA256
        if (!payloadVerified) return false
        return runCatching { getLabels().size == CLASS_COUNT }.getOrDefault(false)
    }

    suspend fun classify(
        uri: Uri,
        onProgress: (Float) -> Unit = {},
    ): List<YamnetAudioWindow> = withContext(Dispatchers.IO) {
        require(uri.scheme == "content" || uri.scheme == "file") {
            "YAMNet accepts only local content:// or file:// media URIs"
        }
        val format = audioEngine.probeAudioFormat(uri)
            ?: throw IllegalArgumentException("YAMNet could not find a decodable audio track")
        require(format.durationUs <= 0L || format.durationUs <= MAX_DURATION_MS * 1_000L) {
            "YAMNet is limited to five minutes per analysis; split longer media into ranges"
        }
        if (format.durationUs > 0L) {
            val estimatedSamples = format.durationUs.toDouble() / 1_000_000.0 *
                format.sampleRate.toDouble() * format.channelCount.toDouble()
            require(estimatedSamples <= MAX_DECODED_PCM_SAMPLES.toDouble()) {
                "YAMNet source exceeds the bounded decoded-PCM memory budget; use a lower-rate or shorter audio range"
            }
        }
        check(isModelReady()) { "YAMNet model or AudioSet class map is missing or failed verification" }
        val decoded = audioEngine.decodeToPcmWithFormat(uri, maxSamples = MAX_DECODED_PCM_SAMPLES)
        require(decoded.samples.isNotEmpty() && decoded.sampleRate > 0 && decoded.channelCount in 1..8) {
            "YAMNet received no decoded PCM audio"
        }
        val mono = AudioModelPreprocessor.toMono16k(decoded.samples, decoded.sampleRate, decoded.channelCount)
        require(mono.isNotEmpty() && mono.size <= SAMPLE_RATE * 60 * 5) {
            "YAMNet decoded audio exceeds its five-minute processing limit"
        }

        inferenceMutex.withLock {
            currentCoroutineContext().ensureActive()
            val model = getInterpreter()
            val classLabels = getLabels()
            val input = createInputBuffer(model)
            val outputBuffers = createOutputBuffers(model)
            val scoreOutput = outputBuffers.values.firstNotNullOfOrNull(::findScoreVector)
                ?: throw IllegalStateException("YAMNet 521-class score tensor was not allocated")
            val windows = mutableListOf<YamnetAudioWindow>()
            var start = 0
            while (start < mono.size) {
                currentCoroutineContext().ensureActive()
                fillInput(input, mono, start)
                model.runForMultipleInputsOutputs(arrayOf(input), outputBuffers)
                val scores = scoreOutput
                val top = scores.indices
                    .asSequence()
                    .filter { scores[it].isFinite() }
                    .sortedByDescending { scores[it] }
                    .take(5)
                    .map { index -> YamnetClassScore(index, classLabels[index], scores[index].coerceIn(0f, 1f)) }
                    .toList()
                windows += YamnetAudioWindow(start * 1_000L / SAMPLE_RATE, top)
                start += HOP_SAMPLES
                onProgress((start.toFloat() / mono.size).coerceIn(0f, 1f))
            }
            windows
        }
    }

    private fun scheduleInterpreterRelease() {
        if (!trimReleaseScheduled.compareAndSet(false, true)) return
        lifecycleScope.launch {
            try {
                inferenceMutex.withLock { closeInterpreterLocked() }
            } finally {
                trimReleaseScheduled.set(false)
            }
        }
    }

    /** Caller must own [inferenceMutex]. */
    private fun closeInterpreterLocked() {
        val active = interpreter
        try {
            active?.close()
        } finally {
            interpreter = null
            labels = null
        }
    }

    private fun getInterpreter(): Interpreter {
        interpreter?.let { return it }
        val file = File(context.filesDir, MODEL_PATH)
        check(isModelReady()) { "YAMNet model failed checksum verification" }
        val mapped = FileInputStream(file).channel.use { channel ->
            channel.map(FileChannel.MapMode.READ_ONLY, 0L, channel.size()).order(ByteOrder.nativeOrder())
        }
        val created = Interpreter(mapped, Interpreter.Options().setNumThreads(2))
        try {
            val initialInputShape = created.getInputTensor(0).shape()
            val resizedShape = when (initialInputShape.size) {
                1 -> intArrayOf(WINDOW_SAMPLES)
                2 -> intArrayOf(1, WINDOW_SAMPLES)
                else -> throw IllegalStateException("YAMNet input rank is unsupported: ${initialInputShape.contentToString()}")
            }
            created.resizeInput(0, resizedShape)
            created.allocateTensors()
            val inputTensor = created.getInputTensor(0)
            check(inputTensor.dataType() == DataType.FLOAT32 &&
                inputTensor.shape().contentEquals(resizedShape)) {
                "YAMNet input tensor must accept a 15600-sample mono 16 kHz waveform"
            }
            check((0 until created.outputTensorCount).any { index ->
                val tensor = created.getOutputTensor(index)
                tensor.dataType() == DataType.FLOAT32 && tensor.shape().lastOrNull() == CLASS_COUNT
            }) { "YAMNet has no float32 AudioSet scores output with 521 classes" }
            interpreter = created
            return created
        } catch (failure: Throwable) {
            created.close()
            throw failure
        }
    }

    private fun createInputBuffer(model: Interpreter): Any {
        val shape = model.getInputTensor(0).shape()
        return when (shape.size) {
            1 -> FloatArray(WINDOW_SAMPLES)
            2 -> Array(1) { FloatArray(WINDOW_SAMPLES) }
            else -> throw IllegalStateException("YAMNet input rank is unsupported: ${shape.contentToString()}")
        }
    }

    private fun fillInput(buffer: Any, samples: FloatArray, start: Int) {
        when (buffer) {
            is FloatArray -> {
                buffer.fill(0f)
                val count = min(WINDOW_SAMPLES, samples.size - start)
                samples.copyInto(buffer, destinationOffset = 0, startIndex = start, endIndex = start + count)
            }
            is Array<*> -> {
                val row = buffer.firstOrNull() as? FloatArray
                    ?: throw IllegalStateException("YAMNet input batch buffer is malformed")
                row.fill(0f)
                val count = min(WINDOW_SAMPLES, samples.size - start)
                samples.copyInto(row, destinationOffset = 0, startIndex = start, endIndex = start + count)
            }
            else -> throw IllegalStateException("YAMNet input buffer type is unsupported")
        }
    }

    private fun createOutputBuffers(model: Interpreter): MutableMap<Int, Any> {
        val outputs = mutableMapOf<Int, Any>()
        for (index in 0 until model.outputTensorCount) {
            val tensor = model.getOutputTensor(index)
            check(tensor.dataType() == DataType.FLOAT32) { "YAMNet output $index is not float32" }
            val shape = tensor.shape()
            check(shape.isNotEmpty() && shape.all { it > 0 }) {
                "YAMNet output $index has an unresolved or empty shape ${shape.contentToString()}"
            }
            outputs[index] = allocateFloatOutput(shape)
        }
        check(outputs.values.any { findScoreVector(it) != null }) {
            "YAMNet score output was not allocated"
        }
        return outputs
    }

    private fun findScoreVector(value: Any): FloatArray? = when (value) {
        is FloatArray -> value.takeIf { it.size == CLASS_COUNT }
        is Array<*> -> value.firstNotNullOfOrNull { child -> child?.let(::findScoreVector) }
        else -> null
    }

    private fun allocateFloatOutput(shape: IntArray, dimension: Int = 0): Any {
        return when (shape.size - dimension) {
            1 -> FloatArray(shape[dimension])
            2 -> Array(shape[dimension]) { FloatArray(shape[dimension + 1]) }
            3 -> Array(shape[dimension]) {
                Array(shape[dimension + 1]) { FloatArray(shape[dimension + 2]) }
            }
            else -> throw IllegalStateException("YAMNet output rank is unsupported: ${shape.contentToString()}")
        }
    }

    private fun getLabels(): List<String> {
        labels?.let { return it }
        val file = File(context.filesDir, LABELS_PATH)
        val parsed = file.readLines(Charsets.UTF_8).drop(1).mapNotNull { line ->
            val fields = line.split(',', limit = 3)
            val index = fields.getOrNull(0)?.trim()?.toIntOrNull() ?: return@mapNotNull null
            val label = fields.getOrNull(2)?.trim()?.removeSurrounding("\"") ?: return@mapNotNull null
            index to label
        }.sortedBy { it.first }
        check(parsed.size == CLASS_COUNT && parsed.indices.all { parsed[it].first == it } &&
            parsed.all { it.second.isNotBlank() }) {
            "YAMNet AudioSet class map must contain exactly 521 ordered labels"
        }
        return parsed.map { it.second }.also { labels = it }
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
