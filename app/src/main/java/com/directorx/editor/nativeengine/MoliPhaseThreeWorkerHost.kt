package com.directorx.editor.nativeengine

import android.content.Context
import android.net.Uri
import com.directorx.editor.ai.AiFeatures
import com.directorx.editor.ai.ColorCorrection
import com.directorx.editor.engine.NoiseReductionEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Final MOLI adapters.
 *
 * CHROMA runs the editor's real five-frame histogram auto-colour analysis and
 * returns effect descriptors using the same EffectType/parameter contract as
 * the Media3 render pipeline. It is deliberately non-destructive: applying the
 * descriptors to a project remains an editor transaction, not a hidden export.
 *
 * DENOISE runs measured audio cleanup and publishes a private M4A artifact only
 * when the NoiseReductionEngine confirms a real SNR improvement.
 */
@Singleton
internal class MoliPhaseThreeWorkerHost @Inject constructor(
    @ApplicationContext context: Context,
    private val aiFeatures: AiFeatures,
    private val noiseReduction: NoiseReductionEngine,
) {
    private val appContext = context.applicationContext

    fun availability() = JSONArray()
        .put(capability(
            "CHROMA",
            true,
            "AiFeatures histogram auto-colour analysis; BRIGHTNESS/CONTRAST/SATURATION/TEMPERATURE effect descriptors"
        ))
        .put(capability(
            "DENOISE",
            noiseReduction.isAvailable(),
            if (noiseReduction.isAvailable())
                "DeepFilterNet 3 with measured spectral-gate fallback; FFmpeg audio decode/encode required"
            else
                "FFmpeg audio decode/encode runtime unavailable"
        ))

    suspend fun execute(codename: String, inputs: JSONObject, onProgress: (Float) -> Unit = {}) =
        withContext(Dispatchers.IO) {
            val text = inputs.optString("uri").takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("$codename requires a non-empty SAF uri")
            val uri = Uri.parse(text)
            require(uri.scheme == "content" || uri.scheme == "file") {
                "$codename accepts only content:// or file:// media URIs"
            }
            when (codename.uppercase()) {
                "CHROMA" -> {
                    onProgress(0.05f)
                    val correction = aiFeatures.autoColorCorrect(uri) { progress ->
                        onProgress((0.05f + progress * 0.9f).coerceIn(0f, 1f))
                    }
                    currentCoroutineContext().ensureActive()
                    check(correction.confidence.isFinite() && correction.confidence >= 0.1f) {
                        "CHROMA could not obtain a reliable colour analysis from the selected media"
                    }
                    val result = chromaWorkerResult(correction)
                    onProgress(1f)
                    result
                }
                "DENOISE" -> {
                    check(noiseReduction.isAvailable()) {
                        "DENOISE requires the FFmpeg audio decode/encode runtime"
                    }
                    val mode = when (inputs.optString("mode", "MODERATE").uppercase()) {
                        "LIGHT" -> NoiseReductionEngine.NoiseReductionMode.LIGHT
                        "MODERATE" -> NoiseReductionEngine.NoiseReductionMode.MODERATE
                        "AGGRESSIVE" -> NoiseReductionEngine.NoiseReductionMode.AGGRESSIVE
                        "SPECTRAL_GATE" -> NoiseReductionEngine.NoiseReductionMode.SPECTRAL_GATE
                        else -> throw IllegalArgumentException(
                            "DENOISE mode must be LIGHT, MODERATE, AGGRESSIVE or SPECTRAL_GATE"
                        )
                    }
                    val result = noiseReduction.processAudio(uri, mode) {
                        onProgress(it.coerceIn(0f, 1f))
                    }
                    currentCoroutineContext().ensureActive()
                    if (result.outcome == NoiseReductionEngine.NoiseReductionOutcome.NO_OP) {
                        check(result.outputFile == null) {
                            "DENOISE returned an output file for a no-op result"
                        }
                        return@withContext JSONObject()
                            .put("worker", "DENOISE")
                            .put("outcome", result.outcome.name)
                            .put("mode", mode.name)
                            .put("changed", false)
                            .put("original_snr_db", result.originalSnrDb)
                            .put("processed_snr_db", result.processedSnrDb)
                            .put("improvement_db", result.improvementDb)
                            .put("noise_profile", result.noiseProfile?.type)
                            .put("detail", result.detail)
                    }
                    check(result.outcome == NoiseReductionEngine.NoiseReductionOutcome.APPLIED) {
                        "DENOISE could not complete (${result.outcome}): ${result.detail}"
                    }
                    val source = result.outputFile
                        ?: throw IllegalStateException("DENOISE reported APPLIED without an output file")
                    val root = File(appContext.cacheDir, "moli-phase-three")
                    check(root.isDirectory || root.mkdirs()) { "DENOISE output directory is unavailable" }
                    val output = File(root, "denoise-${UUID.randomUUID()}.m4a")
                    val staging = File(root, ".${output.name}.partial")
                    try {
                        FileInputStream(source).use { input ->
                            FileOutputStream(staging).use { target ->
                                val buffer = ByteArray(64 * 1024)
                                var copied = 0L
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    copied += count
                                    check(copied <= MAX_DENOISE_OUTPUT_BYTES) {
                                        "DENOISE output exceeds the 1 GiB publication limit"
                                    }
                                    target.write(buffer, 0, count)
                                }
                                target.fd.sync()
                            }
                        }
                        currentCoroutineContext().ensureActive()
                        check(staging.isFile && staging.length() > 0L && staging.renameTo(output)) {
                            "DENOISE could not atomically publish its output"
                        }
                        onProgress(1f)
                        JSONObject()
                            .put("worker", "DENOISE")
                            .put("outcome", result.outcome.name)
                            .put("mode", mode.name)
                            .put("changed", true)
                            .put("output_path", output.canonicalPath)
                            .put("output_bytes", output.length())
                            .put("original_snr_db", result.originalSnrDb)
                            .put("processed_snr_db", result.processedSnrDb)
                            .put("improvement_db", result.improvementDb)
                            .put("noise_profile", result.noiseProfile?.type)
                            .put("detail", result.detail)
                    } catch (failure: Throwable) {
                        staging.delete()
                        output.delete()
                        throw failure
                    } finally {
                        source.delete()
                    }
                }
                else -> throw IllegalArgumentException("Unsupported Phase 3 worker: $codename")
            }
        }

    private companion object {
        const val MAX_DENOISE_OUTPUT_BYTES = 1024L * 1024L * 1024L
    }

    private fun capability(code: String, ready: Boolean, backend: String) = JSONObject()
        .put("codename", code)
        .put("kind", "android_host_adapter")
        .put("registered", true)
        .put("available", ready)
        .put("availability", if (ready) "ready" else "runtime_unavailable")
        .put("backend", backend)
}

internal fun chromaWorkerResult(correction: ColorCorrection): JSONObject {
    require(correction.confidence.isFinite() && correction.confidence in 0.1f..1f) {
        "CHROMA correction confidence must be finite and at least 0.1"
    }
    fun bounded(value: Float, default: Float, min: Float, max: Float): Float =
        (if (value.isFinite()) value else default).coerceIn(min, max)

    val brightness = bounded(correction.brightness, 0f, -0.5f, 0.5f)
    val contrast = bounded(correction.contrast, 1f, 0f, 2f)
    val saturation = bounded(correction.saturation, 1f, 0f, 3f)
    val temperature = bounded(correction.temperature, 0f, -1f, 1f)
    val effects = JSONArray()
    if (kotlin.math.abs(brightness) > 0.02f) {
        effects.put(JSONObject().put("type", "BRIGHTNESS")
            .put("params", JSONObject().put("value", brightness)))
    }
    if (kotlin.math.abs(contrast - 1f) > 0.05f) {
        effects.put(JSONObject().put("type", "CONTRAST")
            .put("params", JSONObject().put("value", contrast)))
    }
    if (kotlin.math.abs(saturation - 1f) > 0.05f) {
        effects.put(JSONObject().put("type", "SATURATION")
            .put("params", JSONObject().put("value", saturation)))
    }
    if (kotlin.math.abs(temperature) > 0.05f) {
        effects.put(JSONObject().put("type", "TEMPERATURE")
            .put("params", JSONObject().put("value", temperature)))
    }
    return JSONObject()
        .put("worker", "CHROMA")
        .put("analysis", "five_frame_rgb_histogram")
        .put("confidence", correction.confidence.coerceIn(0f, 1f))
        .put("effect_scope", "clip_effect_descriptors")
        .put("renderer", "Media3 EffectBuilder")
        .put("rendered", false)
        .put("changed", effects.length() > 0)
        .put("effects", effects)
}
