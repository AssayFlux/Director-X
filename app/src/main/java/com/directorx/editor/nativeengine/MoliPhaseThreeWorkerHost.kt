package com.directorx.editor.nativeengine

import android.content.Context
import android.net.Uri
import com.directorx.editor.engine.NoiseReductionEngine
import com.directorx.editor.model.EffectType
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
 * Final MOLI adapters. DENOISE performs a measured audio transformation.
 * CHROMA emits a non-destructive clip-effect descriptor for the existing
 * EffectBuilder/Media3 GPU render pipeline; it does not claim to render video.
 */
@Singleton
internal class MoliPhaseThreeWorkerHost @Inject constructor(
    @ApplicationContext context: Context,
    private val noiseReduction: NoiseReductionEngine,
) {
    private val appContext = context.applicationContext

    fun availability() = JSONArray()
        .put(capability("CHROMA", "EffectType.CHROMA_KEY via EffectBuilder GPU render pipeline"))
        .put(capability("DENOISE", "DeepFilterNet 3 with measured spectral-gate fallback"))

    suspend fun execute(codename: String, inputs: JSONObject, onProgress: (Float) -> Unit = {}) =
        withContext(Dispatchers.IO) {
            val text = inputs.optString("uri").takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("$codename requires a non-empty SAF uri")
            val uri = Uri.parse(text)
            require(uri.scheme == "content" || uri.scheme == "file") {
                "$codename accepts only content:// or file:// media URIs"
            }
            when (codename.uppercase()) {
                "DENOISE" -> {
                    val mode = when (inputs.optString("mode", "MODERATE").uppercase()) {
                        "LIGHT" -> NoiseReductionEngine.NoiseReductionMode.LIGHT
                        "MODERATE" -> NoiseReductionEngine.NoiseReductionMode.MODERATE
                        "AGGRESSIVE" -> NoiseReductionEngine.NoiseReductionMode.AGGRESSIVE
                        "SPECTRAL_GATE" -> NoiseReductionEngine.NoiseReductionMode.SPECTRAL_GATE
                        else -> throw IllegalArgumentException("DENOISE mode must be LIGHT, MODERATE, AGGRESSIVE or SPECTRAL_GATE")
                    }
                    val result = noiseReduction.processAudio(uri, mode) { onProgress(it.coerceIn(0f, 1f)) }
                    currentCoroutineContext().ensureActive()
                    check(result.outcome == NoiseReductionEngine.NoiseReductionOutcome.APPLIED) {
                        "DENOISE did not produce an improved artifact (${result.outcome}): ${result.detail}"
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
                                input.copyTo(target)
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
                "CHROMA" -> {
                    fun bounded(key: String, default: Double, min: Double, max: Double): Double {
                        val value = inputs.optDouble(key, default)
                        require(value.isFinite() && value in min..max) {
                            "CHROMA $key must be within $min..$max"
                        }
                        return value
                    }
                    val red = bounded("key_r", 0.0, 0.0, 1.0)
                    val green = bounded("key_g", 1.0, 0.0, 1.0)
                    val blue = bounded("key_b", 0.0, 0.0, 1.0)
                    val similarity = bounded("similarity", 0.4, 0.0, 1.0)
                    val smoothness = bounded("smoothness", 0.1, 0.0, 0.5)
                    val spill = bounded("spill", 0.1, 0.0, 1.0)
                    currentCoroutineContext().ensureActive()
                    onProgress(1f)
                    JSONObject()
                        .put("worker", "CHROMA")
                        .put("effect_type", EffectType.CHROMA_KEY.name)
                        .put("source_uri", uri.toString())
                        .put("effect_scope", "clip_effect_descriptor")
                        .put("renderer", "EffectBuilder.CHROMA_KEY")
                        .put("rendered", false)
                        .put("params", JSONObject()
                            .put("keyR", red).put("keyG", green).put("keyB", blue)
                            .put("similarity", similarity).put("smoothness", smoothness).put("spill", spill))
                }
                else -> throw IllegalArgumentException("Unsupported Phase 3 worker: $codename")
            }
        }

    private fun capability(code: String, backend: String) = JSONObject()
        .put("codename", code).put("kind", "android_host_adapter")
        .put("registered", true).put("available", true)
        .put("availability", "ready").put("backend", backend)
}
