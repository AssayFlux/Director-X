package com.directorx.editor.engine

import android.content.Context
import android.net.Uri
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import kotlinx.coroutines.Dispatchers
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
    @Volatile private var interpreter: Interpreter? = null
    @Volatile private var labels: List<String>? = null

    init {
        memoryTrimRegistry.register(MemoryTrimAction.UNLOAD_LARGE_MODELS, "model.yamnetInterpreter") {
            if (!inferenceMutex.tryLock()) {
                throw IllegalStateException("YAMNet inference is active; defer interpreter release")
            }
            try {
                val active = interpreter
                interpreter = null
                active?.close()
            } finally {
                inferenceMutex.unlock()
            }
        }
    }

    companion object {
        const val MODEL_SHA256 = "141fba1cdaae842c816f28edc4937e8b4f0af4c8df21862ccc6b52dc567993c3"
        private const val MODEL_PATH = "models/audio/yamnet/model.tflite"
        private const val LABELS_PATH = "models/audio/yamnet/yamnet_class_map.csv"
        private const val MIN_MODEL_BYTES = 15_000_000L
        private const val SAMPLE_RATE = 16_000
        private const val WINDOW_SAMPLES = 15_600
        private const val HOP_SAMPLES = 8_000
        private const val CLASS_COUNT = 521
        private const val MAX_DURATION_MS = 5 * 60 * 1000L
    }

    fun isModelReady(): Boolean {
        val model = File(context.filesDir, MODEL_PATH)
        val classMap = File(context.filesDir, LABELS_PATH)
        return model.isFile && model.length() >= MIN_MODEL_BYTES &&
            sha256(model) == MODEL_SHA256 && classMap.isFile && classMap.length() > 1_000L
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
        check(isModelReady()) { "YAMNet model or AudioSet class map is missing or failed verification" }
        val decoded = audioEngine.decodeToPcmWithFormat(uri)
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
            val input = arrayOf(FloatArray(WINDOW_SAMPLES))
            val output = Array(1) { FloatArray(CLASS_COUNT) }
            val windows = mutableListOf<YamnetAudioWindow>()
            var start = 0
            while (start < mono.size) {
                currentCoroutineContext().ensureActive()
                input[0].fill(0f)
                val count = min(WINDOW_SAMPLES, mono.size - start)
                mono.copyInto(input[0], destinationOffset = 0, startIndex = start, endIndex = start + count)
                model.run(input, output)
                val top = output[0].indices
                    .asSequence()
                    .filter { output[0][it].isFinite() }
                    .sortedByDescending { output[0][it] }
                    .take(5)
                    .map { index -> YamnetClassScore(index, classLabels[index], output[0][index].coerceIn(0f, 1f)) }
                    .toList()
                windows += YamnetAudioWindow(start * 1_000L / SAMPLE_RATE, top)
                start += HOP_SAMPLES
                onProgress((start.toFloat() / mono.size).coerceIn(0f, 1f))
            }
            windows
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
            val inputTensor = created.getInputTensor(0)
            val outputTensor = created.getOutputTensor(0)
            check(inputTensor.dataType() == DataType.FLOAT32 &&
                inputTensor.shape().contentEquals(intArrayOf(1, WINDOW_SAMPLES))) {
                "YAMNet input tensor does not match [1, 15600] float32 waveform contract"
            }
            check(outputTensor.dataType() == DataType.FLOAT32 &&
                outputTensor.shape().contentEquals(intArrayOf(1, CLASS_COUNT))) {
                "YAMNet output tensor does not match [1, 521] float32 class contract"
            }
            interpreter = created
            return created
        } catch (failure: Throwable) {
            created.close()
            throw failure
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
