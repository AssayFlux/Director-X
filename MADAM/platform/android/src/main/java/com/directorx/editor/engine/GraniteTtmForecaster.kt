package com.directorx.editor.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Debug
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.nio.FloatBuffer
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong
import java.util.ArrayDeque

/**
 * Optional IBM Granite TTM-R2 inference adapter owned by MADAM.
 *
 * The model is owner-imported through the explicit model/manifest picker and is
 * intentionally not bundled in the APK/AAB while redistribution rights remain
 * under review. This adapter validates the manifest and model digest before
 * inference. A missing or invalid model returns null, and deterministic live
 * memory admission remains authoritative.
 */
@Singleton
class GraniteTtmForecaster @Inject constructor(
    @ApplicationContext context: Context,
) : AutoCloseable {
    companion object {
        const val MODEL_REVISION = "5b53f7d55d58e6af41957533437d6a1c86c59b61"
        const val CHECKPOINT_SHA256 = "a706726a7eb01bbcb42994b7dcb3c06ea9557898dbae8d480eb04fe8ccb89710"
        val FEATURES = listOf("total_bytes", "available_bytes", "process_bytes")
        private const val MAX_MODEL_BYTES = 64L * 1024L * 1024L
        private const val MAX_MANIFEST_BYTES = 64L * 1024L
    }

    private val appContext = context.applicationContext
    private val modelDirectory = File(appContext.filesDir, "models/madam/granite")
    private val modelFile = File(modelDirectory, "model.onnx")
    private val manifestFile = File(modelDirectory, "model.onnx.manifest.json")
    private val lock = Any()
    @Volatile private var sessionHandle: OnnxSessionFactory.SessionHandle? = null
    @Volatile private var manifest: JSONObject? = null
    @Volatile private var verifiedInstall: Boolean = false
    private val telemetryWindow = ArrayDeque<JSONObject>()
    private val _latestForecast = MutableStateFlow<JSONObject?>(null)
    val latestForecast: StateFlow<JSONObject?> = _latestForecast.asStateFlow()

    /** Includes active, staged and rollback model/manifest files for storage accounting. */
    fun storageBytesOnDisk(): Long =
        listOf(
            modelFile,
            manifestFile,
            File(modelDirectory, "model.onnx.installing"),
            File(modelDirectory, "manifest.installing"),
            File(modelDirectory, "model.onnx.previous"),
            File(modelDirectory, "manifest.previous"),
        ).sumOf { file -> if (file.isFile) file.length() else 0L }

    /** Owner-controlled import hook; the model and manifest are never bundled by default. */
    suspend fun install(modelUri: Uri, manifestUri: Uri): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            closeSessionLocked()
            modelDirectory.mkdirs()
            val stagedModel = File(modelDirectory, "model.onnx.installing")
            val stagedManifest = File(modelDirectory, "manifest.installing")
            val backupModel = File(modelDirectory, "model.onnx.previous")
            val backupManifest = File(modelDirectory, "manifest.previous")
            var modelBackedUp = false
            var manifestBackedUp = false
            var newModelInstalled = false
            var newManifestInstalled = false
            try {
                backupModel.delete()
                backupManifest.delete()
                appContext.contentResolver.openInputStream(modelUri).useInput(stagedModel, MAX_MODEL_BYTES)
                appContext.contentResolver.openInputStream(manifestUri).useInput(stagedManifest, MAX_MANIFEST_BYTES)
                val parsed = JSONObject(stagedManifest.readText(Charsets.UTF_8))
                validateManifest(parsed, stagedModel)

                // Preserve the last known-good pair until both staged files are in place.
                if (modelFile.exists()) {
                    check(modelFile.renameTo(backupModel)) { "Unable to preserve previous Granite model" }
                    modelBackedUp = true
                }
                if (manifestFile.exists()) {
                    check(manifestFile.renameTo(backupManifest)) { "Unable to preserve previous Granite manifest" }
                    manifestBackedUp = true
                }
                check(stagedModel.renameTo(modelFile)) { "Unable to install Granite ONNX model" }
                newModelInstalled = true
                check(stagedManifest.renameTo(manifestFile)) { "Unable to install Granite manifest" }
                newManifestInstalled = true

                // Re-verify the final paths before discarding the rollback copies.
                validateManifest(parsed, modelFile)
                backupModel.delete()
                backupManifest.delete()
                manifest = parsed
                verifiedInstall = true
                telemetryWindow.clear()
                _latestForecast.value = null
                true
            } catch (failure: Exception) {
                stagedModel.delete()
                stagedManifest.delete()
                if (newModelInstalled) modelFile.delete()
                if (newManifestInstalled) manifestFile.delete()
                if (modelBackedUp) backupModel.renameTo(modelFile)
                if (manifestBackedUp) backupManifest.renameTo(manifestFile)
                manifest = null
                verifiedInstall = false
                false
            }
        }
    }

    /** Returns null when no verified model is installed or telemetry is incompatible. */
    suspend fun forecast(samples: JSONArray): JSONObject? = withContext(Dispatchers.Default) {
        synchronized(lock) {
            val contract = try {
                val current = manifest ?: if (manifestFile.isFile) JSONObject(manifestFile.readText()).also { manifest = it } else return@synchronized null
                if (!verifiedInstall) {
                    validateManifest(current, modelFile)
                    verifiedInstall = true
                }
                current
            } catch (_: Exception) {
                return@synchronized null
            }
            try {
                val input = contract.getJSONObject("input")
                val output = contract.getJSONObject("output")
                val contextLength = input.getInt("context_length")
                val horizon = output.getInt("forecast_horizon")
                if (samples.length() != contextLength) return@synchronized null
                val values = FloatArray(contextLength * FEATURES.size)
                for (row in 0 until contextLength) {
                    val sample = samples.optJSONObject(row) ?: return@synchronized null
                    val timestamp = sample.optLong("timestamp_ms", -1L)
                    val total = sample.optLong("total_bytes", -1L)
                    val available = sample.optLong("available_bytes", -1L)
                    val process = sample.optLong("process_bytes", -1L)
                    if (timestamp < 0L || total <= 0L || available < 0L || available > total || process < 0L) return@synchronized null
                    if (row > 0 && timestamp <= samples.getJSONObject(row - 1).optLong("timestamp_ms", -1L)) return@synchronized null
                    if (row > 0 && timestamp - samples.getJSONObject(0).optLong("timestamp_ms", timestamp) > 86_400_000L) return@synchronized null
                    val offset = row * FEATURES.size
                    values[offset] = total.toFloat()
                    values[offset + 1] = available.toFloat()
                    values[offset + 2] = process.toFloat()
                    if (values.slice(offset until offset + 3).any { !it.isFinite() }) return@synchronized null
                }

                val handle = sessionHandle ?: OnnxSessionFactory.createSession(
                    OrtEnvironment.getEnvironment(), modelFile.absolutePath, cpuThreads = 1,
                ).also { sessionHandle = it }
                if (handle.session.inputNames != setOf("past_values") ||
                    handle.session.outputNames != setOf("prediction_outputs")) return@synchronized null
                val tensor = OnnxTensor.createTensor(
                    OrtEnvironment.getEnvironment(),
                    FloatBuffer.wrap(values),
                    longArrayOf(1L, contextLength.toLong(), FEATURES.size.toLong()),
                )
                try {
                    val result = handle.session.run(mapOf("past_values" to tensor))
                    try {
                        val raw = result[0].value as? Array<*> ?: return@synchronized null
                        val batch = raw.firstOrNull() as? Array<*> ?: return@synchronized null
                        if (batch.size != horizon) return@synchronized null
                        val forecastRows = JSONArray()
                        for (step in batch) {
                            val channels = step as? FloatArray ?: return@synchronized null
                            if (channels.size != FEATURES.size || channels.any { !it.isFinite() || it < 0f }) return@synchronized null
                            val total = channels[0].toDouble()
                            val available = channels[1].toDouble().coerceIn(0.0, total)
                            val process = channels[2].toDouble().coerceAtLeast(0.0)
                            forecastRows.put(JSONObject()
                                .put("total_bytes", total.roundToLong())
                                .put("available_bytes", available.roundToLong())
                                .put("process_bytes", process.roundToLong()))
                        }
                        val last = forecastRows.getJSONObject(forecastRows.length() - 1)
                        val total = last.getLong("total_bytes")
                        val available = last.getLong("available_bytes")
                        JSONObject()
                            .put("worker", "GRANITE")
                            .put("forecast_kind", "ibm_granite_ttm_r2")
                            .put("model_revision", MODEL_REVISION)
                            .put("forecast", forecastRows)
                            .put("predicted_available_bytes", available)
                            .put("total_bytes", total)
                            .put("predicted_available_ratio", if (total > 0L) available.toDouble() / total else 0.0)
                            .put("horizon_steps", horizon)
                            .put("advisory_only", true)
                            .put("requires_admission_controller", true)
                    } finally {
                        result.close()
                    }
                } finally {
                    tensor.close()
                }
            } catch (_: Exception) {
                closeSessionLocked()
                null
            }
        }
    }

    /**
     * Samples aggregate OS memory counters only while the verified model is installed.
     * History stays in RAM, is bounded to the model context, and is never persisted.
     */
    suspend fun runTelemetrySampler(intervalMs: Long = 5_000L) {
        require(intervalMs in 1_000L..60_000L)
        val manager = appContext.getSystemService(ActivityManager::class.java)
        val memoryInfo = ActivityManager.MemoryInfo()
        while (currentCoroutineContext().isActive) {
            if (isInstalled()) {
                try {
                    manager.getMemoryInfo(memoryInfo)
                    val processInfo = Debug.MemoryInfo()
                    Debug.getMemoryInfo(processInfo)
                    val sample = JSONObject()
                        .put("timestamp_ms", SystemClock.elapsedRealtime())
                        .put("total_bytes", memoryInfo.totalMem.coerceAtLeast(1L))
                        .put("available_bytes", memoryInfo.availMem.coerceIn(0L, memoryInfo.totalMem.coerceAtLeast(1L)))
                        .put("process_bytes", processInfo.totalPss.toLong().coerceAtLeast(0L) * 1024L)
                    val readyWindow = synchronized(lock) {
                        val current = manifest ?: JSONObject(manifestFile.readText()).also { manifest = it }
                        val contextLength = current.getJSONObject("input").getInt("context_length")
                        telemetryWindow.addLast(sample)
                        while (telemetryWindow.size > contextLength) telemetryWindow.removeFirst()
                        if (telemetryWindow.size == contextLength) JSONArray().also { array ->
                            telemetryWindow.forEach { array.put(JSONObject(it.toString())) }
                        } else null
                    }
                    if (readyWindow != null) {
                        val prediction = forecast(readyWindow)
                        if (prediction != null) _latestForecast.value = prediction
                    }
                } catch (_: Exception) {
                    // Forecast telemetry is optional; deterministic MADAM remains active.
                }
            }
            delay(intervalMs)
        }
    }

    fun isInstalled(): Boolean = synchronized(lock) {
        try {
            if (verifiedInstall && modelFile.isFile && manifestFile.isFile) return@synchronized true
            val current = manifest ?: if (manifestFile.isFile) JSONObject(manifestFile.readText()) else return@synchronized false
            validateManifest(current, modelFile)
            manifest = current
            verifiedInstall = true
            true
        } catch (_: Exception) {
            verifiedInstall = false
            false
        }
    }

    /** Remove only the owner-imported optional forecast model and its manifest. */
    suspend fun removeModel(): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            closeSessionLocked()
            val existed = modelFile.exists() || manifestFile.exists()
            val removed = (!modelFile.exists() || modelFile.delete()) &&
                (!manifestFile.exists() || manifestFile.delete()) &&
                (!File(modelDirectory, "model.onnx.installing").exists() || File(modelDirectory, "model.onnx.installing").delete()) &&
                (!File(modelDirectory, "manifest.installing").exists() || File(modelDirectory, "manifest.installing").delete()) &&
                (!File(modelDirectory, "model.onnx.previous").exists() || File(modelDirectory, "model.onnx.previous").delete()) &&
                (!File(modelDirectory, "manifest.previous").exists() || File(modelDirectory, "manifest.previous").delete())
            manifest = null
            verifiedInstall = false
            telemetryWindow.clear()
            _latestForecast.value = null
            removed && (!existed || (!modelFile.exists() && !manifestFile.exists()))
        }
    }

    override fun close() = synchronized(lock) { closeSessionLocked() }

    private fun closeSessionLocked() {
        try { sessionHandle?.close() } catch (_: Exception) { }
        sessionHandle = null
    }

    private fun validateManifest(value: JSONObject, model: File) {
        check(value.optString("model") == "IBM Granite Time-Series TTM-R2")
        check(value.optString("source_revision") == MODEL_REVISION)
        check(value.optString("checkpoint_sha256") == CHECKPOINT_SHA256)
        val input = value.getJSONObject("input")
        val output = value.getJSONObject("output")
        check(input.optString("name") == "past_values")
        check(output.optString("name") == "prediction_outputs")
        val features = input.getJSONArray("features")
        check(features.length() == FEATURES.size && FEATURES.indices.all { features.optString(it) == FEATURES[it] })
        val contextLength = input.optInt("context_length")
        val forecastHorizon = output.optInt("forecast_horizon")
        check(input.optInt("channels") == FEATURES.size)
        check(contextLength in 1..4096)
        check(forecastHorizon in 1..4096)
        val inputShape = input.getJSONArray("shape")
        val outputShape = output.getJSONArray("shape")
        check(inputShape.length() == 3 && inputShape.getInt(0) == 1 &&
            inputShape.getInt(1) == contextLength && inputShape.getInt(2) == FEATURES.size)
        check(outputShape.length() == 3 && outputShape.getInt(0) == 1 &&
            outputShape.getInt(1) == forecastHorizon && outputShape.getInt(2) == FEATURES.size)
        val validation = value.getJSONObject("validation")
        check(validation.optString("onnx_checker") == "passed")
        check(validation.optString("onnxruntime_cpu") == "passed")
        check(validation.optString("pytorch_parity") == "passed")
        val expectedHash = value.optString("onnx_sha256")
        check(expectedHash.matches(Regex("[a-fA-F0-9]{64}")))
        check(model.isFile && model.length() in 1..MAX_MODEL_BYTES)
        check(sha256(model) == expectedHash.lowercase())
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { stream ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun InputStream?.useInput(destination: File, maxBytes: Long) {
        requireNotNull(this) { "Unable to open selected Granite model file" }.use { input ->
            destination.outputStream().buffered().use { output ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= maxBytes) { "Granite model input exceeds size limit" }
                    output.write(buffer, 0, count)
                }
                output.flush()
            }
        }
        check(destination.isFile && destination.length() > 0L)
    }
}
