package com.directorx.editor.nativeengine

import android.app.ActivityManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Context
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.SystemClock
import androidx.annotation.Keep
import com.directorx.editor.ai.SceneChangeAnalyzer
import com.directorx.editor.model.Caption
import com.directorx.editor.engine.FFmpegEngine
import com.directorx.editor.engine.CodecInstanceBudget
import com.directorx.editor.engine.BeatDetectionEngine
import com.directorx.editor.engine.Siglip2RuntimeInstaller
import com.directorx.editor.engine.Siglip2ModelPackageManager
import com.directorx.editor.engine.billing.EntitlementFeature
import com.directorx.editor.engine.billing.EntitlementStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_AI_EDIT_ANALYSIS_ASSETS = 24
private const val MAX_AI_EDIT_AUDIO_MODEL_ASSETS = 4
private const val MAX_AI_EDIT_ANALYSIS_JSON_CHARS = 36_000
private const val MAX_AI_EDIT_WARNINGS = 32
private const val MAX_AI_EDIT_VISION_MODEL_ASSETS = 2
private const val MAX_SIGLIP2_SOURCE_PIXELS = 16_000_000L
private const val MAX_SIGLIP2_SOURCE_DIMENSION = 8_192
private const val MAX_AI_EDIT_TRANSCRIPT_SEGMENTS = 4
private const val MAX_AI_EDIT_BEATS_PER_ASSET = 4
private const val MAX_AI_EDIT_SCENE_CUTS_PER_ASSET = 4
private const val SCENE_CHANGE_THRESHOLD = 0.28f

data class MoliOrbitVideoClip(
    val uri: Uri,
    val sourceStartSeconds: Double,
    val durationSeconds: Double,
    val timelineStartSeconds: Double = 0.0,
)

data class MoliOrbitAudioClip(
    val uri: Uri,
    val sourceStartSeconds: Double,
    val durationSeconds: Double,
    val timelineStartSeconds: Double,
)

data class MoliWaveTrack(
    val uri: Uri,
    val gainDb: Double = 0.0,
    val offsetMs: Long = 0L,
)

/**
 * Android entry point for MOLI-managed media probing.
 *
 * SAF access and ML inference remain in Android. JNI-registered native MOLI
 * Tool adapters dispatch PIXEL/VOX/VISION/VAD/YAMNET/OBJECTS/POSE/TRACK/FLOW/UPSCALE/CHROMA/DENOISE/BEAT/SCENE/GRANITE_EDIT plans and WAVE native jobs into this
 * orchestrator; FFmpeg-backed LENS/ORBIT/FORGE remain native C++ workers.
 */
@Singleton
class MoliMediaOrchestrator @Inject internal constructor(
    @ApplicationContext context: Context,
    private val phaseOneWorkers: MoliPhaseOneWorkerHost,
    private val phaseTwoWorkers: MoliPhaseTwoWorkerHost,
    private val phaseThreeWorkers: MoliPhaseThreeWorkerHost,
    private val ffmpegEngine: FFmpegEngine,
    private val beatDetectionEngine: BeatDetectionEngine,
    private val graniteTtmForecaster: com.directorx.editor.engine.GraniteTtmForecaster,
    private val siglip2RuntimeInstaller: Siglip2RuntimeInstaller,
    private val siglip2ModelPackageManager: Siglip2ModelPackageManager,
    private val entitlementStore: EntitlementStore,
) {
    private val appContext = context.applicationContext

    /** Latest optional IBM TTM-R2 advisory forecast; null until a verified model has a full telemetry window. */
    val latestGraniteMemoryForecast: StateFlow<JSONObject?> = graniteTtmForecaster.latestForecast

    init {
        if (MoliEngineBridge.isLoaded()) {
            MoliEngineBridge.attachHostDispatcher(this)
        }
    }

    /**
     * Ask SAGE to construct and execute a local deterministic media plan.
     * Each selected worker's concrete inputs must be supplied in workerInputs;
     * SAGE never guesses SAF URIs or invents paths. Set requestedWorkers to
     * bypass intent matching and request an explicit ordered pipeline.
     */
    suspend fun runSagePlan(
        goal: String,
        workerInputs: JSONObject,
        requestedWorkers: List<String>? = null,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        require(goal.isNotBlank()) { "SAGE goal must not be blank" }
        require(workerInputs.length() <= 16) { "SAGE accepts at most 16 worker input objects" }
        check(isWorkerAvailable("SAGE")) { "MOLI SAGE planner is unavailable" }
        requestedWorkers?.let {
            require(it.isNotEmpty() && it.size <= 16 && it.all { worker -> worker.isNotBlank() }) {
                "SAGE requestedWorkers must contain 1..16 non-empty codenames"
            }
        }
        val normalizedWorkerInputs = JSONObject()
        val inputKeys = workerInputs.keys()
        while (inputKeys.hasNext()) {
            val key = inputKeys.next()
            normalizedWorkerInputs.put(key.trim().uppercase(), workerInputs.get(key))
        }
        val inputs = JSONObject().put("worker_inputs", normalizedWorkerInputs)
        requestedWorkers?.let { workers ->
            inputs.put("requested_workers", JSONArray().apply {
                workers.forEach { put(it.trim().uppercase()) }
            })
        }
        val request = JSONObject()
            .put("planner", "SAGE")
            .put("goal", goal)
            .put("inputs", inputs)
        val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), request.toString(), onEvent))
        check(result.optBoolean("success", false)) {
            result.optString("error").ifBlank { "MOLI SAGE plan failed" }
        }
        result
    }

    /**
     * Prefer verified IBM Granite TTM-R2 when installed and given the exact
     * total_bytes/available_bytes/process_bytes history contract; otherwise use
     * the native bounded trend forecaster. Both are advisory and never replace
     * live native memory admission.
     */
    /** Install a locally supplied, checksum-verified Granite TTM-R2 ONNX export. */
    suspend fun installGraniteTtmModel(modelUri: Uri, manifestUri: Uri): Boolean =
        graniteTtmForecaster.install(modelUri, manifestUri)

    /** True only when the installed model and its export manifest pass pinned integrity checks. */
    fun isGraniteTtmModelInstalled(): Boolean = graniteTtmForecaster.isInstalled()

    suspend fun forecastMemoryPressure(
        samples: JSONArray,
        horizonMs: Long = 60_000L,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        require(samples.length() in 3..512) { "GRANITE requires 3..512 telemetry samples" }
        require(horizonMs in 1_000L..3_600_000L) { "GRANITE horizon must be within 1 second..1 hour" }
        // Prefer the pinned IBM TTM-R2 ONNX model when installed and when the
        // caller supplied the full three-channel MADAM history. Otherwise keep
        // the existing native trend forecaster as a deterministic fallback.
        graniteTtmForecaster.forecast(samples)?.let { return@withContext it }
        check(isWorkerAvailable("GRANITE")) { "MOLI GRANITE forecaster is unavailable" }
        val request = JSONObject()
            .put("goal", "Forecast near-term memory pressure")
            .put("inputs", JSONObject())
            .put("steps", JSONArray().put(JSONObject()
                .put("id", "granite-memory-forecast")
                .put("tool", "GRANITE")
                .put("inputs", JSONObject()
                    .put("samples", samples)
                    .put("horizon_ms", horizonMs))))
        val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), request.toString(), onEvent))
        check(result.optBoolean("success", false)) {
            result.optString("error").ifBlank { "MOLI GRANITE forecast failed" }
        }
        val step = result.optJSONArray("steps")?.optJSONObject(0)
        check(step?.optString("status") == "succeeded") {
            step?.optString("error").orEmpty().ifBlank { "MOLI GRANITE did not complete" }
        }
        step?.optJSONObject("outputs")
            ?: throw IllegalStateException("MOLI GRANITE returned no forecast")
    }

    /**
     * Synchronous JNI boundary. Native MOLI calls this only from its dedicated
     * job thread; runBlocking bridges into the existing suspend-based Android engines.
     */
    @Keep
    fun executeNativeWorker(
        jobId: String,
        stepId: String,
        codename: String,
        inputsJson: String,
    ): String = runBlocking(Dispatchers.IO) {
        coroutineScope {
            val cancellationMonitor = launch {
                while (isActive) {
                    if (MoliEngineBridge.isNativeJobCancelled(jobId)) {
                        this@coroutineScope.cancel(CancellationException("MOLI job $jobId was cancelled"))
                        return@launch
                    }
                    delay(40L)
                }
            }
            val progress: (Float) -> Unit = { value ->
                MoliEngineBridge.reportNativeWorkerProgress(
                    jobId, stepId, value, "$codename Android engine progress"
                )
            }
            var dispatchedResult: String? = null
            try {
                currentCoroutineContext().ensureActive()
                if (MoliEngineBridge.isNativeJobCancelled(jobId)) {
                    throw CancellationException("MOLI job $jobId was cancelled before Android dispatch")
                }
                val inputs = JSONObject(inputsJson)
                val result = when (codename.uppercase()) {
                    "SIGLIP2" -> executeSiglip2Worker(inputs, progress).toString()
                    "PIXEL", "VOX", "VISION", "VAD", "YAMNET", "OBJECTS", "POSE" ->
                        executePhaseOneWorker(codename, inputs, progress).toString()
                    "TRACK", "FLOW", "UPSCALE", "GRANITE_EDIT", "SCENE", "BEAT" ->
                        executePhaseTwoWorker(codename, inputs, progress).toString()
                    "WAVE" -> executeWaveWorker(inputs, progress).toString()
                    "CHROMA", "DENOISE" ->
                        phaseThreeWorkers.execute(codename, inputs, progress).toString()
                    else -> throw IllegalArgumentException("No Android host adapter for $codename")
                }
                dispatchedResult = result
                // Native cancellation can arrive while a synchronous Android engine is
                // running. The monitor cancels the coroutine, but a blocking engine may
                // return before its next suspension point. Never report that result as
                // successful to MOLI after the native job has been cancelled.
                if (MoliEngineBridge.isNativeJobCancelled(jobId)) {
                    throw CancellationException("MOLI job $jobId was cancelled during Android execution")
                }
                currentCoroutineContext().ensureActive()
                result
            } catch (cancelled: CancellationException) {
                dispatchedResult?.let { output -> runCatching { cleanupCancelledWorkerOutput(output) } }
                throw cancelled
            } finally {
                withContext(NonCancellable) { cancellationMonitor.cancelAndJoin() }
            }
        }
    }

    /**
     * A synchronous Android adapter may finish and atomically publish an artifact
     * just as the native job is cancelled. In that narrow race the coroutine
     * boundary rejects the result, so remove only artifacts in the private
     * per-worker output directories instead of leaving an unreachable cache file.
     */
    private fun cleanupCancelledWorkerOutput(resultJson: String) {
        val outputPath = runCatching {
            JSONObject(resultJson).optString("output_path").takeIf { it.isNotBlank() }
        }.getOrNull() ?: return
        val output = runCatching { File(outputPath).canonicalFile }.getOrNull() ?: return
        val allowedRoots = listOf(
            File(appContext.cacheDir, "moli-pixel"),
            File(appContext.cacheDir, "moli-phase-two"),
            File(appContext.cacheDir, "moli-phase-three"),
            File(appContext.cacheDir, "moli-wave"),
            File(appContext.cacheDir, "moli-wave-mix"),
        ).mapNotNull { root -> runCatching { root.canonicalFile }.getOrNull() }
        if (allowedRoots.any { root -> output.parentFile == root }) {
            runCatching { output.delete() }
        }
    }

    /**
     * Analyze local source media with currently verified Android adapters.
     * Multilingual Whisper is checksum-gated; vision is consent/model gated.
     * Unverified intake models are reported as unavailable, never simulated.
     */
    suspend fun analyzeAiEditSources(
        request: com.directorx.editor.ai.AiEditRequest,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        request.validate()
        require(request.sourceAssets.size <= MAX_AI_EDIT_ANALYSIS_ASSETS) {
            "This on-device analysis pass supports up to $MAX_AI_EDIT_ANALYSIS_ASSETS source assets. Split larger projects into batches."
        }
        val capabilities = phaseOneWorkers.availability()
        fun ready(code: String): Boolean {
            if (!isWorkerAvailable(code)) return false
            if (code == "BEAT" || code == "SCENE") return true
            if (code == "SIGLIP2") {
                if (!entitlementStore.snapshot.value.allows(EntitlementFeature.PRO_AI)) return false
                return siglip2ModelPackageManager.isInstalled() &&
                    siglip2RuntimeInstaller.isModelValidated() &&
                    siglip2RuntimeInstaller.probeProvider() == "QNN_PROVIDER_READY"
            }
            return (0 until capabilities.length()).any { index ->
                val item = capabilities.optJSONObject(index)
                item?.optString("codename") == code && item.optBoolean("available", false)
            }
        }
        val analyzed = JSONArray()
        val warnings = JSONArray()
        var audioModelAssetCount = 0
        var visionModelAssetCount = 0
        request.sourceAssets.forEach { asset ->
            currentCoroutineContext().ensureActive()
            val hasAudio = asset.kind == com.directorx.editor.ai.AiEditAssetKind.AUDIO ||
                asset.kind == com.directorx.editor.ai.AiEditAssetKind.VIDEO
            val includeAudioModels = hasAudio && audioModelAssetCount < MAX_AI_EDIT_AUDIO_MODEL_ASSETS
            if (hasAudio) audioModelAssetCount++
            val hasVisual = asset.kind == com.directorx.editor.ai.AiEditAssetKind.VIDEO ||
                asset.kind == com.directorx.editor.ai.AiEditAssetKind.IMAGE
            val includeVisionModels = hasVisual && visionModelAssetCount < MAX_AI_EDIT_VISION_MODEL_ASSETS
            if (hasVisual) visionModelAssetCount++
            val uri = Uri.parse(asset.uri)
            val item = JSONObject()
                .put("assetId", asset.id)
                .put("kind", asset.kind.name)
                .put("durationMs", asset.durationMs)
            if (asset.kind == com.directorx.editor.ai.AiEditAssetKind.IMAGE) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                appContext.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                if (bounds.outWidth > 0 && bounds.outHeight > 0 &&
                    bounds.outWidth.toLong() * bounds.outHeight <= 80_000_000L) {
                    item.put("width", bounds.outWidth).put("height", bounds.outHeight)
                } else {
                    warnings.put("Image dimensions unavailable or exceed the 80-megapixel analysis limit for ${asset.id}")
                }
                if (includeVisionModels && ready("SIGLIP2")) {
                    try {
                        item.put("semanticVision", runAiEditAnalysisWorker("SIGLIP2", uri, onEvent = onEvent))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        warnings.put("SigLIP2 semantic analysis unavailable for ${asset.id}: ${failure.message ?: "QNN inference failed"}")
                    }
                }
            }
            if (asset.kind == com.directorx.editor.ai.AiEditAssetKind.VIDEO) {
                val lease = CodecInstanceBudget.acquireRetriever(appContext.contentResolver.getType(uri))
                val retriever = lease.resource
                try {
                    currentCoroutineContext().ensureActive()
                    retriever.setDataSource(appContext, uri)
                    item.put("width", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0)
                    item.put("height", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0)
                    item.put("rotationDegrees", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0)
                    currentCoroutineContext().ensureActive()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    warnings.put("Metadata probe unavailable for ${asset.id}: ${failure.message ?: "unsupported media"}")
                } finally {
                    lease.close()
                }
                if (includeVisionModels && ready("SIGLIP2")) {
                    try {
                        item.put("semanticVision", runAiEditAnalysisWorker("SIGLIP2", uri, asset.durationMs, onEvent = onEvent))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        warnings.put("SigLIP2 semantic analysis unavailable for ${asset.id}: ${failure.message ?: "QNN inference failed"}")
                    }
                }
                if (ready("SCENE")) {
                    try {
                        val scene = runAiEditAnalysisWorker("SCENE", uri, asset.durationMs, onEvent = onEvent)
                        item.put("sceneAnalysis", scene)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        warnings.put("Scene analysis unavailable for ${asset.id}: ${failure.message ?: "frame sampling failed"}")
                    }
                }
                if (includeVisionModels && ready("VISION")) {
                    try {
                        val vision = runAiEditAnalysisWorker("VISION", uri, onEvent = onEvent)
                        val sourceCrops = vision.optJSONArray("crop_windows") ?: JSONArray()
                        val crops = JSONArray()
                        for (index in 0 until sourceCrops.length()) {
                            val crop = sourceCrops.optJSONObject(index) ?: continue
                            crops.put(JSONObject().put("centerX", crop.optDouble("center_x"))
                                .put("centerY", crop.optDouble("center_y"))
                                .put("width", crop.optDouble("width")).put("height", crop.optDouble("height")))
                        }
                        item.put("visualAnalysis", JSONObject()
                            .put("engine", "consent-gated MediaPipe smart reframe")
                            .put("strategy", vision.optString("strategy"))
                            .put("frameRate", vision.optDouble("frame_rate"))
                            .put("cropWindows", crops))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        warnings.put("Visual analysis unavailable for ${asset.id}: ${failure.message ?: "analysis failed"}")
                    }
                } else {
                    warnings.put("Vision analysis skipped for ${asset.id}: model or user consent is unavailable")
                }
                            }
                if (includeVisionModels && ready("OBJECTS")) {
                    try {
                        val objects = runAiEditAnalysisWorker("OBJECTS", uri, onEvent = onEvent)
                        val sourceFrames = objects.optJSONArray("frames") ?: JSONArray()
                        val compactFrames = JSONArray()
                        val stride = maxOf(1, (sourceFrames.length() + 5) / 6)
                        var frameIndex = 0
                        while (frameIndex < sourceFrames.length() && compactFrames.length() < 6) {
                            val frame = sourceFrames.optJSONObject(frameIndex)
                            if (frame == null) {
                                frameIndex += stride
                                continue
                            }
                            val sourceDetections = frame.optJSONArray("detections") ?: JSONArray()
                            val detections = JSONArray()
                            for (index in 0 until minOf(sourceDetections.length(), 2)) {
                                val detection = sourceDetections.optJSONObject(index) ?: continue
                                detections.put(JSONObject().put("label", detection.optString("label").take(60))
                                    .put("score", detection.optDouble("score"))
                                    .put("box", JSONObject().put("left", detection.optDouble("left"))
                                        .put("top", detection.optDouble("top")).put("right", detection.optDouble("right"))
                                        .put("bottom", detection.optDouble("bottom"))))
                            }
                            compactFrames.put(JSONObject().put("timestampMs", frame.optLong("timestamp_ms"))
                                .put("detections", detections))
                            frameIndex += stride
                        }
                        item.put("objectAnalysis", JSONObject().put("engine", "EfficientDet-Lite0 INT8")
                            .put("frames", compactFrames))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        warnings.put("Object detection unavailable for ${asset.id}: ${failure.message ?: "inference failed"}")
                    }
                } else {
                    warnings.put("Object detection skipped for ${asset.id}: EfficientDet model/consent is unavailable or the per-request vision model budget was reached")
                }
                if (includeVisionModels && ready("POSE")) {
                    try {
                        val poseResult = runAiEditAnalysisWorker("POSE", uri, onEvent = onEvent)
                        val sourceFrames = poseResult.optJSONArray("frames") ?: JSONArray()
                        val compactFrames = JSONArray()
                        val stride = maxOf(1, (sourceFrames.length() + 3) / 4)
                        var frameIndex = 0
                        while (frameIndex < sourceFrames.length() && compactFrames.length() < 4) {
                            val frame = sourceFrames.optJSONObject(frameIndex)
                            if (frame == null) {
                                frameIndex += stride
                                continue
                            }
                            val sourcePoses = frame.optJSONArray("poses") ?: JSONArray()
                            val poses = JSONArray()
                            for (poseIndex in 0 until minOf(sourcePoses.length(), 1)) {
                                val sourceLandmarks = sourcePoses.optJSONArray(poseIndex) ?: continue
                                val landmarks = JSONArray()
                                for (pointIndex in 0 until minOf(sourceLandmarks.length(), 33)) {
                                    val point = sourceLandmarks.optJSONObject(pointIndex) ?: continue
                                    landmarks.put(JSONObject().put("x", point.optDouble("x"))
                                        .put("y", point.optDouble("y")).put("z", point.optDouble("z")))
                                }
                                poses.put(landmarks)
                            }
                            compactFrames.put(JSONObject().put("timestampMs", frame.optLong("timestamp_ms"))
                                .put("poses", poses))
                            frameIndex += stride
                        }
                        item.put("poseAnalysis", JSONObject().put("engine", "Pose Landmarker Lite")
                            .put("frames", compactFrames))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        warnings.put("Pose analysis unavailable for ${asset.id}: ${failure.message ?: "inference failed"}")
                    }
                } else {
                    warnings.put("Pose analysis skipped for ${asset.id}: Pose Landmarker model/consent is unavailable or the per-request vision model budget was reached")
                }
            if (asset.kind == com.directorx.editor.ai.AiEditAssetKind.AUDIO ||
                asset.kind == com.directorx.editor.ai.AiEditAssetKind.VIDEO
            ) {
                if (includeAudioModels && ready("VOX")) {
                    try {
                        val transcript = runAiEditAnalysisWorker("VOX", uri, languageCode = request.languageCode, onEvent = onEvent)
                        val sourceSegments = transcript.optJSONArray("segments") ?: JSONArray()
                        val segments = JSONArray()
                        for (index in 0 until minOf(sourceSegments.length(), MAX_AI_EDIT_TRANSCRIPT_SEGMENTS)) {
                            val segment = sourceSegments.optJSONObject(index) ?: continue
                            segments.put(JSONObject().put("startMs", segment.optLong("start_ms"))
                                .put("endMs", segment.optLong("end_ms")).put("text", segment.optString("text").take(180)))
                        }
                        item.put("speech", JSONObject()
                            .put("engine", "Whisper multilingual ONNX")
                            .put("languageScope", "explicit language selected in the AI Edit panel")
                            .put("language", transcript.optString("language", request.languageCode))
                            .put("segments", segments))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        warnings.put("Speech transcription unavailable for ${asset.id}: ${failure.message ?: "transcription failed"}")
                    }
                } else {
                    warnings.put("Speech transcription skipped for ${asset.id}: verified multilingual Whisper model is not ready or the per-request audio model budget was reached")
                }
                if (includeAudioModels && ready("VAD")) {
                    try {
                        val vad = runAiEditAnalysisWorker("VAD", uri, onEvent = onEvent)
                        val sourceIntervals = vad.optJSONArray("segments") ?: JSONArray()
                        val intervals = JSONArray()
                        for (index in 0 until minOf(sourceIntervals.length(), MAX_AI_EDIT_TRANSCRIPT_SEGMENTS)) {
                            val segment = sourceIntervals.optJSONObject(index) ?: continue
                            intervals.put(JSONObject().put("startMs", segment.optLong("start_ms"))
                                .put("endMs", segment.optLong("end_ms")))
                        }
                        item.put("speechActivity", JSONObject()
                            .put("engine", "Silero VAD ONNX; 16 kHz streaming frames")
                            .put("segments", intervals))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        warnings.put("Speech activity detection unavailable for ${asset.id}: ${failure.message ?: "VAD inference failed"}")
                    }
                } else {
                    warnings.put("Speech activity detection skipped for ${asset.id}: verified Silero VAD model is not ready or the per-request audio model budget was reached")
                }

                if (includeAudioModels && ready("YAMNET")) {
                    try {
                        val events = runAiEditAnalysisWorker("YAMNET", uri, onEvent = onEvent)
                        val sourceWindows = events.optJSONArray("windows") ?: JSONArray()
                        val compactWindows = JSONArray()
                        val stride = maxOf(1, (sourceWindows.length() + 5) / 6)
                        var index = 0
                        while (index < sourceWindows.length() && compactWindows.length() < 6) {
                            val window = sourceWindows.optJSONObject(index)
                            if (window != null) {
                                val sourceClasses = window.optJSONArray("classes") ?: JSONArray()
                                val classes = JSONArray()
                                for (classIndex in 0 until minOf(sourceClasses.length(), 2)) {
                                    val category = sourceClasses.optJSONObject(classIndex) ?: continue
                                    classes.put(JSONObject().put("label", category.optString("label").take(80))
                                        .put("score", category.optDouble("score")))
                                }
                                compactWindows.put(JSONObject().put("startMs", window.optLong("start_ms"))
                                    .put("classes", classes))
                            }
                            index += stride
                        }
                        item.put("audioEvents", JSONObject()
                            .put("engine", "YAMNet AudioSet 521-class TFLite")
                            .put("windows", compactWindows))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        warnings.put("Audio event classification unavailable for ${asset.id}: ${failure.message ?: "YAMNet inference failed"}")
                    }
                } else {
                    warnings.put("Audio event classification skipped for ${asset.id}: verified YAMNet model/class map is not ready or the per-request audio model budget was reached")
                }

                if (includeAudioModels && asset.durationMs <= MAX_AI_EDIT_RHYTHM_ANALYSIS_MS) {
                    try {
                        val rhythm = runAiEditAnalysisWorker("BEAT", uri, onEvent = onEvent)
                        val sourceBeats = rhythm.optJSONArray("beats") ?: JSONArray()
                        val beats = JSONArray()
                        for (index in 0 until minOf(sourceBeats.length(), MAX_AI_EDIT_BEATS_PER_ASSET)) {
                            val beat = sourceBeats.optJSONObject(index) ?: continue
                            beats.put(JSONObject().put("timestampMs", beat.optLong("timestamp_ms"))
                                .put("strength", beat.optDouble("strength"))
                                .put("downbeat", beat.optBoolean("downbeat")))
                        }
                        item.put("rhythm", JSONObject().put("engine", "spectral-flux onset DSP")
                            .put("bpm", rhythm.optDouble("bpm"))
                            .put("timeSignature", rhythm.optString("time_signature")).put("beats", beats))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        warnings.put("Rhythm analysis unavailable for ${asset.id}: ${failure.message ?: "audio decode or analysis failed"}")
                    }
                } else {
                    warnings.put("Rhythm analysis skipped for ${asset.id}: source exceeds the bounded five-minute DSP window or the per-request audio model budget was reached")
                }
            }
            analyzed.put(item)
        }
        // Report capability state from the live native registry and Android adapters.
        // Do not label already-integrated, consent-gated workers as unavailable merely
        // because another optional model in the intake catalogue is still blocked.
        val modelCapabilities = JSONObject()
        val unavailableSignals = JSONArray()
        listOf("VOX", "VISION", "VAD", "YAMNET", "OBJECTS", "POSE", "SIGLIP2").forEach { code ->
            val registered = isWorkerAvailable(code)
            val available = ready(code)
            modelCapabilities.put(code, JSONObject()
                .put("registered", registered)
                .put("available", available)
                .put("availability", when {
                    available -> "ready"
                    !registered -> "not_registered"
                    code == "VISION" || code == "OBJECTS" || code == "POSE" -> "model_or_consent_gated"
                    else -> "verified_model_required"
                }))
            if (!available) {
                val reason = when (code) {
                    "VOX" -> "Whisper multilingual Tiny: bundled encoder, decoder or tokenizer failed installation, checksum, or runtime readiness verification"
                    "VISION" -> "Smart reframe: MediaPipe model/consent is unavailable or the per-request vision model budget was reached"
                    "VAD" -> "Silero VAD: pinned ONNX model is not installed and verified"
                    "YAMNET" -> "YAMNet: pinned TFLite model or 521-class label map is not installed and verified"
                    "OBJECTS" -> "EfficientDet-Lite0: pinned model or current MediaPipe consent is unavailable"
                    "POSE" -> "Pose Landmarker Lite: pinned task bundle or current MediaPipe consent is unavailable"
                    "SIGLIP2" -> "SigLIP2: optional Qualcomm runtime and verified model must pass device QNN inference validation"
                    else -> "$code is unavailable"
                }
                unavailableSignals.put(reason)
            }
        }
        // WHISPER_MULTILINGUAL is the public model-family alias for the live VOX
        // worker. Derive its state from the same registry/readiness checks; never
        // report a bundled, integrated Whisper model as blocked by stale metadata.
        val whisperRegistered = isWorkerAvailable("VOX")
        val whisperReady = ready("VOX")
        modelCapabilities.put("WHISPER_MULTILINGUAL", JSONObject()
            .put("registered", whisperRegistered)
            .put("available", whisperReady)
            .put("availability", when {
                whisperReady -> "ready"
                !whisperRegistered -> "not_registered"
                else -> "verified_model_required"
            })
            .put("reason", if (whisperReady) JSONObject.NULL else
                "Bundled multilingual Whisper encoder, decoder and tokenizer must pass installation and checksum verification"))

        if (warnings.length() > MAX_AI_EDIT_WARNINGS) {
            while (warnings.length() >= MAX_AI_EDIT_WARNINGS) warnings.remove(warnings.length() - 1)
            warnings.put("Additional optional-signal warnings were summarized to keep the offline planning payload bounded")
        }
        val analysisResult = JSONObject()
            .put("schemaVersion", 1)
            .put("analysisMode", "offline_verified_adapters")
            .put("assets", analyzed)
            .put("modelCapabilities", modelCapabilities)
            .put("warnings", warnings)
            .put("unavailableSignals", unavailableSignals)
        if (analysisResult.toString().length > MAX_AI_EDIT_ANALYSIS_JSON_CHARS) {
            var removedOptionalEvidence = false
            for (field in listOf("poseAnalysis", "audioEvents", "objectAnalysis", "speechActivity", "rhythm")) {
                for (index in analyzed.length() - 1 downTo 0) {
                    if (analyzed.optJSONObject(index)?.remove(field) != null) removedOptionalEvidence = true
                    if (analysisResult.toString().length <= MAX_AI_EDIT_ANALYSIS_JSON_CHARS) break
                }
                if (analysisResult.toString().length <= MAX_AI_EDIT_ANALYSIS_JSON_CHARS) break
            }
            if (removedOptionalEvidence) warnings.put("Optional specialist-model evidence was compacted to stay within the offline Granite planning budget")
        }
        check(analysisResult.toString().length <= MAX_AI_EDIT_ANALYSIS_JSON_CHARS) {
            "Media analysis exceeds the bounded offline Granite planning budget; split the source set into smaller batches"
        }
        analysisResult
    }

    /**
     * Bounded deterministic shot-boundary evidence. Frames are sampled at a
     * maximum of 24 low-resolution points per source; this is a heuristic
     * signal for Granite, not a claim of model-based scene understanding.
     */
    private suspend fun sampleSceneChanges(
        retriever: MediaMetadataRetriever,
        durationMs: Long,
        onProgress: (Float) -> Unit = {},
    ): JSONObject {
        val maxSamples = 24
        val intervalMs = maxOf(
            500L,
            durationMs / maxSamples + if (durationMs % maxSamples == 0L) 0L else 1L,
        )
        val expectedSamples = minOf(
            maxSamples,
            ((durationMs + intervalMs - 1L) / intervalMs).toInt().coerceAtLeast(1),
        )
        val cuts = JSONArray()
        var previousLuma: IntArray? = null
        var sampledFrames = 0
        var attemptedFrames = 0
        var lastCutMs = Long.MIN_VALUE / 2
        var timestampMs = 0L
        while (timestampMs < durationMs && attemptedFrames < maxSamples) {
            attemptedFrames++
            currentCoroutineContext().ensureActive()
            val timestampUs = timestampMs.coerceAtMost(Long.MAX_VALUE / 1_000L) * 1_000L
            // API 27+ can downsample during decode. Avoid allocating a full 4K/8K
            // bitmap for every scene sample; older devices retain the bounded fallback.
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timestampUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    64,
                    36,
                )
            } else {
                retriever.getFrameAtTime(timestampUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            if (frame != null) {
                var scaled: Bitmap? = null
                try {
                    scaled = Bitmap.createScaledBitmap(frame, 64, 36, false)
                    val pixels = IntArray(64 * 36)
                    scaled.getPixels(pixels, 0, 64, 0, 0, 64, 36)
                    val luma = IntArray(pixels.size) { index ->
                        val pixel = pixels[index]
                        val red = (pixel shr 16) and 0xff
                        val green = (pixel shr 8) and 0xff
                        val blue = pixel and 0xff
                        (red * 77 + green * 150 + blue * 29) shr 8
                    }
                    previousLuma?.let { previous ->
                        val score = SceneChangeAnalyzer.meanAbsoluteDifference(previous, luma)
                        if (score >= SCENE_CHANGE_THRESHOLD && timestampMs - lastCutMs >= 750L &&
                            cuts.length() < MAX_AI_EDIT_SCENE_CUTS_PER_ASSET) {
                            cuts.put(JSONObject().put("timestampMs", timestampMs).put("differenceScore", score))
                            lastCutMs = timestampMs
                        }
                    }
                    previousLuma = luma
                    sampledFrames++
                } finally {
                    if (scaled != null && scaled !== frame) scaled.recycle()
                    frame.recycle()
                }
            }
            timestampMs += intervalMs
            onProgress((attemptedFrames.toFloat() / expectedSamples).coerceIn(0f, 1f))
        }
        onProgress(1f)
        return JSONObject()
            .put("algorithm", "bounded_low_resolution_frame_difference")
            .put("sampledFrameCount", sampledFrames)
            .put("sampleIntervalMs", intervalMs)
            .put("sceneCuts", cuts)
    }

    /** One-call Phase 2 path: local media analysis followed by Granite structured planning. */
    suspend fun createAiEditPlan(
        request: com.directorx.editor.ai.AiEditRequest,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): com.directorx.editor.ai.AiEditPlan {
        val analysis = analyzeAiEditSources(request, onEvent)
        return generateAiEditPlan(request, analysis, onEvent)
    }

    /** Complete Phase 2 planning result as an editable ProjectDocument (not yet persisted). */
    suspend fun createAiEditDocument(
        project: com.directorx.editor.model.Project,
        request: com.directorx.editor.ai.AiEditRequest,
        baseDocument: com.directorx.editor.engine.ProjectDocument? = null,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): com.directorx.editor.ai.CompiledAiEditDocument {
        val plan = createAiEditPlan(request, onEvent)
        return com.directorx.editor.ai.AiEditProjectDocumentCompiler.compile(
            project, request, plan, baseDocument = baseDocument,
        )
    }

    /** Import the pinned Granite GGUF into app-private storage after size/hash verification. */
    suspend fun installGraniteEditModel(uri: Uri): File = phaseTwoWorkers.importGraniteEditModel(uri)

    suspend fun isGraniteEditModelInstalled(): Boolean = phaseTwoWorkers.isGraniteEditModelInstalled()

    suspend fun releaseGraniteEditModel() = phaseTwoWorkers.releaseGraniteEditModel()

    /** Generate and strictly decode a plan through MOLI's native memory-admitted worker. */
    suspend fun generateAiEditPlan(
        request: com.directorx.editor.ai.AiEditRequest,
        analysis: JSONObject,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): com.directorx.editor.ai.AiEditPlan = withContext(Dispatchers.IO) {
        request.validate()
        check(isWorkerAvailable("GRANITE_EDIT")) { "MOLI Granite edit worker is not registered" }
        check(phaseTwoWorkers.isGraniteEditModelInstalled()) { "Import the verified Granite 3.3 2B model first" }
        val prompt = com.directorx.editor.ai.GraniteEditPlanDecoder.buildPrompt(request, analysis)
        val step = JSONObject().put("id", "granite-edit-plan").put("tool", "GRANITE_EDIT")
            .put("inputs", JSONObject().put("prompt", prompt).put("max_tokens", 1_536))
        val job = JSONObject().put("goal", "Generate a typed offline AI video edit plan with Granite 3.3 2B")
            .put("inputs", JSONObject()).put("steps", JSONArray().put(step))
        val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), job.toString(), onEvent))
        check(result.optBoolean("success", false)) {
            result.optString("error").ifBlank { "MOLI Granite edit planning failed" }
        }
        val completed = result.optJSONArray("steps")?.optJSONObject(0)
        check(completed?.optString("status") == "succeeded") {
            completed?.optString("error").orEmpty().ifBlank { "Granite edit planning did not complete" }
        }
        val rawPlan = completed?.optJSONObject("outputs")?.optString("raw_plan")
            ?.takeIf(String::isNotBlank) ?: throw IllegalStateException("Granite returned no plan")
        com.directorx.editor.ai.GraniteEditPlanDecoder.decode(rawPlan, request, analysis)
    }

    /** Run CHROMA through the registered MOLI Tool and return editor-ready effect descriptors. */
    suspend fun analyzeChroma(
        uri: Uri,
        mode: String = "AUTO_COLOR",
        onEvent: (MoliJobEvent) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        val safeMode = mode.trim().uppercase()
        require(safeMode in setOf("AUTO_COLOR", "AUTO_KEY", "KEY")) {
            "CHROMA mode must be AUTO_COLOR, AUTO_KEY or KEY"
        }
        check(isWorkerAvailable("CHROMA")) { "MOLI CHROMA worker is unavailable" }
        require(uri.scheme == "content" || uri.scheme == "file") {
            "CHROMA accepts only content:// or file:// media URIs"
        }
        val step = JSONObject()
            .put("id", "chroma-analysis")
            .put("tool", "CHROMA")
            .put("inputs", JSONObject().put("uri", uri.toString()).put("mode", safeMode))
        val request = JSONObject()
            .put("goal", "Analyze selected clip and return non-destructive CHROMA effect descriptors")
            .put("inputs", JSONObject())
            .put("steps", JSONArray().put(step))
            .toString()
        val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), request, onEvent))
        check(result.optBoolean("success", false)) {
            result.optString("error").ifBlank { "MOLI CHROMA analysis failed" }
        }
        val completed = result.optJSONArray("steps")?.optJSONObject(0)
        check(completed?.optString("status") == "succeeded") {
            completed?.optString("error").orEmpty().ifBlank { "MOLI CHROMA did not complete" }
        }
        val outputs = completed?.optJSONObject("outputs")
            ?: throw IllegalStateException("MOLI CHROMA returned no effect descriptors")
        check(outputs.optString("worker") == "CHROMA" && !outputs.optBoolean("rendered", false)) {
            "MOLI CHROMA returned an unexpected or already-rendered result"
        }
        outputs
    }

    private suspend fun executeWaveWorker(
        inputs: JSONObject,
        onProgress: (Float) -> Unit,
    ): JSONObject {
        require(inputs.optString("operation").equals("MIX", ignoreCase = true)) {
            "The Android WAVE host adapter accepts only the MIX operation"
        }
        val rawTracks = inputs.optJSONArray("tracks")
            ?: throw IllegalArgumentException("WAVE MIX requires a tracks array")
        require(rawTracks.length() in 1..16) { "WAVE MIX requires 1..16 tracks" }
        val tracks = buildList {
            for (index in 0 until rawTracks.length()) {
                val raw = rawTracks.optJSONObject(index)
                    ?: throw IllegalArgumentException("WAVE track $index must be an object")
                val uriText = raw.optString("uri").trim()
                require(uriText.isNotEmpty()) { "WAVE track $index requires a URI" }
                val uri = Uri.parse(uriText)
                require(uri.scheme == "content" || uri.scheme == "file") {
                    "WAVE track $index accepts only content:// or file:// URIs"
                }
                add(MoliWaveTrack(
                    uri = uri,
                    gainDb = raw.optDouble("gain_db", 0.0),
                    offsetMs = raw.optLong("offset_ms", 0L),
                ))
            }
        }
        val targetPeak = inputs.optDouble("target_peak_dbfs", -1.0)
        val output = mixAudioTracks(
            tracks = tracks,
            targetPeakDbfs = targetPeak,
            onProgress = onProgress,
        )
        return JSONObject()
            .put("worker", "WAVE")
            .put("operation", "MIX")
            .put("output_path", output.canonicalPath)
            .put("output_bytes", output.length())
            .put("sample_rate", 48_000)
            .put("channels", 2)
            .put("format", "PCM16_WAV")
            .put("track_count", tracks.size)
            .put("target_peak_dbfs", targetPeak)
    }

    /** Execute SCRIBE through MOLI and return a private SRT or WebVTT artifact. */
    suspend fun writeSubtitles(
        segments: JSONArray,
        onEvent: (MoliJobEvent) -> Unit = {},
        format: String = "SRT",
    ): File = withContext(Dispatchers.IO) {
        require(segments.length() in 1..10_000) { "SCRIBE requires 1..10000 caption segments" }
        val safeFormat = format.uppercase()
        require(safeFormat == "SRT" || safeFormat == "VTT") { "SCRIBE format must be SRT or VTT" }
        check(isWorkerAvailable("SCRIBE")) { "MOLI SCRIBE worker is unavailable" }
        val outputRoot = File(appContext.cacheDir, "moli-outputs")
        check(outputRoot.isDirectory || outputRoot.mkdirs()) {
            "Unable to create private MOLI output directory"
        }
        val output = File(outputRoot, "captions-${UUID.randomUUID()}." + safeFormat.lowercase())
        val request = JSONObject(buildScribeRequest(
            segments = segments,
            outputPath = output.canonicalPath,
            allowedRoot = outputRoot.canonicalPath,
            format = safeFormat
        ))
        try {
            val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), request.toString(), onEvent))
            check(result.optBoolean("success", false)) {
                result.optString("error").ifBlank { "MOLI SCRIBE failed" }
            }
            val stepResult = result.optJSONArray("steps")?.optJSONObject(0)
            check(stepResult?.optString("status") == "succeeded") {
                stepResult?.optString("error").orEmpty().ifBlank { "MOLI SCRIBE did not complete" }
            }
            check(output.isFile && output.length() > 0L) {
                "MOLI SCRIBE reported success without publishing a subtitle file"
            }
            output
        } catch (failure: Throwable) {
            output.delete()
            throw failure
        }
    }

    /**
     * Run the verified VOX speech recognizer and publish its timestamped output
     * through SCRIBE. This is the supported end-to-end transcript-to-subtitle path.
     */
    suspend fun transcribeAndWriteSubtitles(
        uri: Uri,
        onEvent: (MoliJobEvent) -> Unit = {},
        format: String = "SRT",
        languageCode: String = "en",
    ): File = withContext(Dispatchers.IO) {
        check(isWorkerAvailable("VOX")) { "MOLI VOX is unavailable; verify/download the Whisper model first" }
        check(isScribeAvailable()) { "MOLI SCRIBE is unavailable" }
        val transcript = phaseOneWorkers.voxTranscribe(uri, languageCode = languageCode)
        require(transcript.segments.isNotEmpty()) { "VOX did not produce any speech segments" }
        val segments = JSONArray()
        transcript.segments.forEach { segment ->
            segments.put(JSONObject()
                .put("start_ms", segment.startMs)
                .put("end_ms", segment.endMs)
                .put("text", segment.text))
        }
        writeSubtitles(segments, onEvent, format)
    }

    /**
     * Collect a short system-memory telemetry window and ask GRANITE to forecast
     * near-term pressure. Values are system-wide Android MemoryInfo readings.
     */
    suspend fun forecastCurrentMemoryPressure(
        sampleCount: Int = 8,
        sampleIntervalMs: Long = 1_000L,
        horizonMs: Long = 60_000L,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        require(sampleCount in 3..32) { "GRANITE sampleCount must be within 3..32" }
        require(sampleIntervalMs in 250L..10_000L) {
            "GRANITE sampleIntervalMs must be within 250..10000 ms"
        }
        val manager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: throw IllegalStateException("Android ActivityManager is unavailable")
        val info = ActivityManager.MemoryInfo()
        val samples = JSONArray()
        repeat(sampleCount) { index ->
            currentCoroutineContext().ensureActive()
            manager.getMemoryInfo(info)
            samples.put(JSONObject()
                .put("timestamp_ms", SystemClock.elapsedRealtime())
                .put("available_bytes", info.availMem)
                .put("total_bytes", info.totalMem))
            if (index + 1 < sampleCount) delay(sampleIntervalMs)
        }
        forecastMemoryPressure(samples, horizonMs, onEvent)
    }

    /**
     * Mix up to 16 SAF audio sources into one PCM16 stereo WAV artifact.
     * FFmpeg is used only for typed decode; summing, offsets, gains, peak
     * limiting and publication are performed by the bounded in-process mixer.
     */
    suspend fun mixAudioTracks(
        tracks: List<MoliWaveTrack>,
        targetPeakDbfs: Double = -1.0,
        onProgress: (Float) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        require(tracks.size in 1..16) { "WAVE mixing requires 1..16 audio tracks" }
        require(targetPeakDbfs.isFinite() && targetPeakDbfs in -12.0..0.0) {
            "WAVE target peak must be within -12..0 dBFS"
        }
        check(ffmpegEngine.isAvailable()) { "WAVE multitrack decode requires the verified FFmpeg runtime" }
        val root = File(appContext.cacheDir, "moli-wave-mix")
        check(root.isDirectory || root.mkdirs()) { "Unable to create private WAVE mix directory" }
        val staged = mutableListOf<File>()
        var totalDecodedBytes = 0L
        val output = File(root, "wave-mix-" + UUID.randomUUID().toString() + ".wav")
        try {
            val sources = tracks.mapIndexed { index, track ->
                require(track.uri.scheme == "content" || track.uri.scheme == "file") {
                    "WAVE track $index accepts only content:// or file:// URIs"
                }
                require(track.gainDb.isFinite() && track.gainDb in -24.0..12.0) {
                    "WAVE track $index gain must be within -24..12 dB"
                }
                require(track.offsetMs in 0L..3_600_000L) {
                    "WAVE track $index offset must be within 0..1 hour"
                }
                val decoded = File.createTempFile("wave-track-$index-", ".wav", root)
                staged += decoded
                check(ffmpegEngine.extractAudioToWav(
                    inputUri = track.uri,
                    outputFile = decoded,
                    sampleRate = 48_000,
                    channels = 2,
                    onProgress = { trackProgress ->
                        val aggregateDecodeProgress =
                            (index + trackProgress.coerceIn(0f, 1f)) / tracks.size.toFloat()
                        onProgress(0.7f * aggregateDecodeProgress)
                    },
                )) { ffmpegEngine.lastNativeFailure.value?.userMessage
                    ?: "WAVE could not decode audio track $index" }
                check(decoded.isFile && decoded.length() in 44L..MAX_WAVE_MIX_TRACK_BYTES) {
                    "WAVE decoded track $index exceeds the 256 MiB per-track staging limit"
                }
                totalDecodedBytes += decoded.length()
                check(totalDecodedBytes <= MAX_WAVE_MIX_TOTAL_STAGED_BYTES) {
                    "WAVE decoded tracks exceed the 512 MiB aggregate staging limit"
                }
                check(isValidPcm16Wave(decoded)) { "WAVE decoder returned an invalid PCM16 WAV for track $index" }
                Pcm16WavSource(decoded, track.offsetMs, track.gainDb)
            }
            val coroutineContext = currentCoroutineContext()
            Pcm16WavMixer.mix(
                sources = sources,
                output = output,
                sampleRate = 48_000,
                channels = 2,
                targetPeakDbfs = targetPeakDbfs,
                isCancelled = { !coroutineContext.isActive },
                onProgress = { mixProgress ->
                    onProgress(0.7f + 0.3f * mixProgress.coerceIn(0f, 1f))
                },
            )
            check(output.isFile && isValidPcm16Wave(output)) {
                "WAVE mixer did not publish a valid PCM16 stereo file"
            }
            output
        } catch (failure: Throwable) {
            output.delete()
            throw failure
        } finally {
            staged.forEach { it.delete() }
        }
    }

    /**
     * Execute multitrack mixing as a first-class SAGE -> WAVE MIX plan step.
     * The native WAVE Tool dispatches the bounded decode/mix operation back
     * into this Android host, then returns a validated app-private WAV artifact.
     */
    suspend fun runSageWaveMix(
        tracks: List<MoliWaveTrack>,
        targetPeakDbfs: Double = -1.0,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        require(tracks.size in 1..16) { "WAVE mixing requires 1..16 audio tracks" }
        require(targetPeakDbfs.isFinite() && targetPeakDbfs in -12.0..0.0) {
            "WAVE target peak must be within -12..0 dBFS"
        }
        tracks.forEachIndexed { index, track ->
            require(track.gainDb.isFinite() && track.gainDb in -24.0..12.0) {
                "WAVE track $index gain must be within -24..12 dB"
            }
            require(track.offsetMs in 0L..3_600_000L) {
                "WAVE track $index offset must be within 0..1 hour"
            }
            require(track.uri.scheme == "content" || track.uri.scheme == "file") {
                "WAVE track $index accepts only content:// or file:// URIs"
            }
        }
        check(ffmpegEngine.isAvailable()) { "WAVE multitrack decode requires the verified FFmpeg runtime" }
        val workerInputs = buildWaveMixWorkerInputs(tracks, targetPeakDbfs)
        val result = runSagePlan(
            goal = "mix audio tracks with bounded peak normalization",
            workerInputs = workerInputs,
            requestedWorkers = listOf("WAVE"),
            onEvent = onEvent,
        )
        val step = result.optJSONArray("steps")?.optJSONObject(0)
        check(step?.optString("status") == "succeeded") {
            step?.optString("error").orEmpty().ifBlank { "SAGE WAVE MIX did not complete" }
        }
        val outputs = step?.optJSONObject("outputs")
            ?: throw IllegalStateException("SAGE WAVE MIX returned no output descriptor")
        val root = File(appContext.cacheDir, "moli-wave-mix").canonicalFile
        val output = File(outputs.optString("output_path")).canonicalFile
        check(output.parentFile == root && output.extension.equals("wav", ignoreCase = true) &&
            output.isFile && isValidPcm16Wave(output)) {
            "SAGE WAVE MIX returned an invalid or out-of-scope PCM16 WAV artifact"
        }
        output
    }

    /** Apply bounded PCM16 gain through the concrete MOLI WAVE worker. */
    suspend fun applyWaveGain(
        uri: Uri,
        gainDb: Double,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        require(gainDb.isFinite() && gainDb in -24.0..12.0) {
            "WAVE gain must be finite and within -24..12 dB"
        }
        check(isWorkerAvailable("WAVE")) { "MOLI WAVE worker is unavailable" }
        val root = File(appContext.cacheDir, "moli-wave")
        check(root.isDirectory || root.mkdirs()) { "Unable to create private WAVE directory" }
        val input = File.createTempFile("wave-input-", ".wav", root)
        val output = File(root, "wave-" + UUID.randomUUID().toString() + ".wav")
        try {
            stageUriToPrivateFile(
                uri = uri,
                destination = input,
                maxBytes = MAX_WAVE_INPUT_BYTES,
                minBytes = 44L,
                tooLargeMessage = "WAVE input exceeds the 128 MiB processing limit",
                emptyMessage = "WAVE input is empty or truncated",
            )
            val request = buildWaveGainRequest(
                inputPath = input.canonicalPath,
                outputPath = output.canonicalPath,
                allowedRoot = root.canonicalPath,
                gainDb = gainDb
            )
            val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), request, onEvent))
            check(result.optBoolean("success", false)) {
                result.optString("error").ifBlank { "MOLI WAVE processing failed" }
            }
            val step = result.optJSONArray("steps")?.optJSONObject(0)
            check(step?.optString("status") == "succeeded") {
                step?.optString("error").orEmpty().ifBlank { "MOLI WAVE did not complete" }
            }
            check(isValidPcm16Wave(output)) {
                "MOLI WAVE reported success without producing a valid PCM16 RIFF/WAVE file"
            }
            output
        } catch (failure: Throwable) {
            output.delete()
            throw failure
        } finally {
            input.delete()
        }
    }

    /** Normalize a PCM16 WAV to a bounded peak target through WAVE. */
    suspend fun normalizeWavePeak(
        uri: Uri,
        targetPeakDbfs: Double = -1.0,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        require(targetPeakDbfs.isFinite() && targetPeakDbfs in -12.0..0.0) {
            "WAVE peak target must be finite and within -12..0 dBFS"
        }
        check(isWorkerAvailable("WAVE")) { "MOLI WAVE worker is unavailable" }
        val root = File(appContext.cacheDir, "moli-wave")
        check(root.isDirectory || root.mkdirs()) { "Unable to create private WAVE directory" }
        val input = File.createTempFile("wave-normalize-input-", ".wav", root)
        val output = File(root, "wave-normalized-" + UUID.randomUUID().toString() + ".wav")
        try {
            stageUriToPrivateFile(
                uri = uri,
                destination = input,
                maxBytes = MAX_WAVE_INPUT_BYTES,
                minBytes = 44L,
                tooLargeMessage = "WAVE input exceeds the 128 MiB processing limit",
                emptyMessage = "WAVE input is empty or truncated",
            )
            val request = buildWaveNormalizeRequest(
                inputPath = input.canonicalPath,
                outputPath = output.canonicalPath,
                allowedRoot = root.canonicalPath,
                targetPeakDbfs = targetPeakDbfs,
            )
            val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), request, onEvent))
            check(result.optBoolean("success", false)) {
                result.optString("error").ifBlank { "MOLI WAVE peak normalization failed" }
            }
            val step = result.optJSONArray("steps")?.optJSONObject(0)
            check(step?.optString("status") == "succeeded") {
                step?.optString("error").orEmpty().ifBlank { "MOLI WAVE peak normalization did not complete" }
            }
            check(isValidPcm16Wave(output)) {
                "MOLI WAVE reported success without producing a valid PCM16 RIFF/WAVE file"
            }
            output
        } catch (failure: Throwable) {
            output.delete()
            throw failure
        } finally {
            input.delete()
        }
    }

    /** Validate a completed app-private media export through MOLI FORGE. */
    suspend fun validateExportArtifact(
        file: File,
        requireVideo: Boolean = true,
        requireAudio: Boolean = false,
        minimumDurationMs: Long = 1L,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        require(file.isFile && file.length() > 0L) { "FORGE export artifact is missing or empty" }
        require(minimumDurationMs in 0L..86_400_000L) {
            "FORGE minimum duration must be within 0..24 hours"
        }
        check(isWorkerAvailable("FORGE")) {
            "MOLI FORGE is unavailable; the direct FFmpeg runtime is not linked for this ABI"
        }
        val allowedRoot = file.absoluteFile.parentFile?.canonicalPath
            ?: throw IllegalArgumentException("FORGE export artifact has no parent directory")
        val request = buildForgeRequest(
            inputPath = file.absolutePath,
            allowedRoot = allowedRoot,
            requireVideo = requireVideo,
            requireAudio = requireAudio,
            minimumDurationMs = minimumDurationMs,
        )
        val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), request, onEvent))
        check(result.optBoolean("success", false)) {
            result.optString("error").ifBlank { "MOLI FORGE rejected the export artifact" }
        }
        val step = result.optJSONArray("steps")?.optJSONObject(0)
        check(step?.optString("status") == "succeeded") {
            step?.optString("error").orEmpty().ifBlank { "MOLI FORGE did not complete" }
        }
        val outputs = step?.optJSONObject("outputs")
            ?: throw IllegalStateException("MOLI FORGE returned no validation report")
        check(outputs.optBoolean("validated", false)) {
            "MOLI FORGE did not validate the export artifact"
        }
        outputs
    }

    /** Validate staged media and build a structured OTIO timeline through MOLI ORBIT. */
    suspend fun buildTimeline(
        name: String,
        frameRate: Double,
        clips: List<MoliOrbitVideoClip>,
        audioTracks: List<MoliOrbitAudioClip> = emptyList(),
        onEvent: (MoliJobEvent) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        require(name.isNotBlank()) { "ORBIT timeline name must not be blank" }
        require(frameRate.isFinite() && frameRate in 1.0..240.0) {
            "ORBIT frame rate must be finite and within 1..240 fps"
        }
        require(clips.size in 1..128) { "ORBIT requires 1..128 video clips" }
        require(audioTracks.size <= 32) { "ORBIT accepts at most 32 audio clips" }
        check(isWorkerAvailable("ORBIT")) {
            "MOLI ORBIT is unavailable; the direct FFmpeg runtime is not linked for this ABI"
        }

        val root = File(appContext.cacheDir, "moli-orbit-${UUID.randomUUID()}")
        check(root.isDirectory || root.mkdirs()) { "Unable to create private ORBIT staging directory" }
        val stagedFiles = mutableListOf<File>()
        var totalStagedBytes = 0L
        try {
            val videoInputs = JSONArray()
            clips.forEachIndexed { index, clip ->
                require(clip.sourceStartSeconds.isFinite() && clip.sourceStartSeconds >= 0.0 &&
                    clip.durationSeconds.isFinite() && clip.durationSeconds in 0.000001..86400.0 &&
                    clip.timelineStartSeconds.isFinite() && clip.timelineStartSeconds >= 0.0 &&
                    clip.timelineStartSeconds + clip.durationSeconds <= 86400.0) {
                    "ORBIT video clip $index has an invalid source range"
                }
                val staged = File.createTempFile("orbit-video-$index-", ".media", root)
                stageUriToPrivateFile(
                    uri = clip.uri,
                    destination = staged,
                    maxBytes = MAX_ORBIT_INPUT_BYTES,
                    minBytes = 1L,
                    tooLargeMessage = "ORBIT media input exceeds the 1 GiB per-file limit",
                    emptyMessage = "ORBIT media input is empty",
                )
                stagedFiles += staged
                totalStagedBytes += staged.length()
                require(totalStagedBytes <= MAX_ORBIT_TOTAL_STAGED_BYTES) {
                    "ORBIT staged media exceeds the 2 GiB per-job limit"
                }
                videoInputs.put(JSONObject()
                    .put("input_path", staged.canonicalPath)
                    .put("reference_url", clip.uri.toString())
                    .put("start_seconds", clip.sourceStartSeconds)
                    .put("duration_seconds", clip.durationSeconds)
                    .put("timeline_start_seconds", clip.timelineStartSeconds))
            }

            val audioInputs = JSONArray()
            audioTracks.forEachIndexed { index, clip ->
                require(clip.sourceStartSeconds.isFinite() && clip.sourceStartSeconds >= 0.0 &&
                    clip.durationSeconds.isFinite() && clip.durationSeconds in 0.000001..86400.0 &&
                    clip.timelineStartSeconds.isFinite() && clip.timelineStartSeconds >= 0.0 &&
                    clip.timelineStartSeconds + clip.durationSeconds <= 86400.0) {
                    "ORBIT audio clip $index has an invalid source range or timeline position"
                }
                val staged = File.createTempFile("orbit-audio-$index-", ".media", root)
                stageUriToPrivateFile(
                    uri = clip.uri,
                    destination = staged,
                    maxBytes = MAX_ORBIT_INPUT_BYTES,
                    minBytes = 1L,
                    tooLargeMessage = "ORBIT media input exceeds the 1 GiB per-file limit",
                    emptyMessage = "ORBIT media input is empty",
                )
                totalStagedBytes += staged.length()
                require(totalStagedBytes <= MAX_ORBIT_TOTAL_STAGED_BYTES) {
                    "ORBIT staged media exceeds the 2 GiB per-job limit"
                }
                stagedFiles += staged
                audioInputs.put(JSONObject()
                    .put("input_path", staged.canonicalPath)
                    .put("reference_url", clip.uri.toString())
                    .put("start_seconds", clip.sourceStartSeconds)
                    .put("duration_seconds", clip.durationSeconds)
                    .put("timeline_start_seconds", clip.timelineStartSeconds))
            }

            val request = buildOrbitRequest(
                name = name,
                frameRate = frameRate,
                allowedRoot = root.canonicalPath,
                clips = videoInputs,
                audioTracks = audioInputs,
            )
            val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), request, onEvent))
            check(result.optBoolean("success", false)) {
                result.optString("error").ifBlank { "MOLI ORBIT failed to build the timeline" }
            }
            val step = result.optJSONArray("steps")?.optJSONObject(0)
            check(step?.optString("status") == "succeeded") {
                step?.optString("error").orEmpty().ifBlank { "MOLI ORBIT did not complete" }
            }
            val outputs = step?.optJSONObject("outputs")
                ?: throw IllegalStateException("MOLI ORBIT returned no timeline outputs")
            check(outputs.optBoolean("validated", false)) {
                "MOLI ORBIT returned an unvalidated timeline"
            }
            check(outputs.optJSONObject("otio_document") != null) {
                "MOLI ORBIT returned no OpenTimelineIO document"
            }
            outputs
        } finally {
            stagedFiles.forEach { it.delete() }
            root.deleteRecursively()
        }
    }

    suspend fun probe(
        uri: Uri,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        check(isAvailable()) {
            "MOLI LENS is not registered; the direct FFmpeg runtime is not linked for this ABI"
        }

        val stagingRoot = File(appContext.cacheDir, "moli-inputs")
        check(stagingRoot.isDirectory || stagingRoot.mkdirs()) {
            "Unable to create private MOLI staging directory"
        }
        val staged = File.createTempFile("lens-", ".media", stagingRoot)
        try {
            stageUriToPrivateFile(
                uri = uri,
                destination = staged,
                maxBytes = MAX_STAGED_MEDIA_BYTES,
                minBytes = 1L,
                tooLargeMessage = "Selected media exceeds the MOLI staging limit",
                emptyMessage = "Selected media document is empty",
            )

            val request = buildProbeRequest(staged.absolutePath, stagingRoot.canonicalPath)
            val rawResult = MoliEngineBridge.runJob(UUID.randomUUID().toString(), request, onEvent)
            val result = JSONObject(rawResult)
            check(result.optBoolean("success", false)) {
                result.optString("error").ifBlank { "MOLI LENS probe failed" }
            }
            val steps = result.optJSONArray("steps")
            val step = steps?.optJSONObject(0)
            check(step?.optString("status") == "succeeded") {
                step?.optString("error").orEmpty().ifBlank { "MOLI LENS did not complete" }
            }
            step?.optJSONObject("outputs")
                ?: throw IllegalStateException("MOLI LENS returned no probe metadata")
        } finally {
            staged.delete()
        }
    }

    /** True only when the native WAVE Tool and verified direct FFmpeg runtime are both ready. */
    fun isWaveMixAvailable(): Boolean = isWorkerAvailable("WAVE") && ffmpegEngine.isAvailable()

    /** Current Android host-adapter state; distinct from the native C++ Tool registry. */
    fun phaseOneHostWorkerCatalog(): JSONArray = phaseOneWorkers.availability()

    /** Current Android host-adapter state for the second MOLI worker group. */
    suspend fun phaseTwoHostWorkerCatalog(): JSONArray = phaseTwoWorkers.availability()

    /** Current Android host-adapter state for the final MOLI worker group. */
    fun phaseThreeHostWorkerCatalog(): JSONArray = phaseThreeWorkers.availability()

    /** Execute Phase 2 analysis and inference workers through Android adapters after native MOLI admission. */
    private suspend fun executePhaseTwoWorker(
        codename: String,
        inputs: JSONObject,
        onProgress: (Float) -> Unit = {},
    ): JSONObject = when (codename.uppercase()) {
        "SCENE" -> withContext(Dispatchers.IO) {
            val uriText = inputs.optString("uri").takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("SCENE requires a local media uri")
            val uri = Uri.parse(uriText)
            require(uri.scheme == "content" || uri.scheme == "file") {
                "SCENE accepts only local content:// or file:// media URIs"
            }
            val durationMs = inputs.optLong("duration_ms", -1L)
            require(durationMs in 1L..86_400_000L) {
                "SCENE requires a positive source duration within 24 hours"
            }
            val lease = CodecInstanceBudget.acquireRetriever(appContext.contentResolver.getType(uri))
            val retriever = lease.resource
            try {
                retriever.setDataSource(appContext, uri)
                sampleSceneChanges(retriever, durationMs, onProgress).put("worker", "SCENE")
                    .put("source_duration_ms", durationMs)
            } finally {
                lease.close()
            }
        }
        "BEAT" -> {
            val uriText = inputs.optString("uri").takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("BEAT requires a local media uri")
            val uri = Uri.parse(uriText)
            require(uri.scheme == "content" || uri.scheme == "file") {
                "BEAT accepts only local content:// or file:// media URIs"
            }
            val analysis = beatDetectionEngine.detectBeats(uri, onProgress)
            val beats = JSONArray()
            analysis.beats.take(MAX_AI_EDIT_BEATS_PER_ASSET).forEach { beat ->
                beats.put(JSONObject()
                    .put("timestamp_ms", beat.timestampMs)
                    .put("strength", beat.strength)
                    .put("downbeat", beat.isDownbeat))
            }
            JSONObject()
                .put("worker", "BEAT")
                .put("bpm", analysis.bpm)
                .put("time_signature", analysis.timeSignature)
                .put("beats", beats)
        }
        else -> phaseTwoWorkers.execute(codename, inputs, onProgress)
    }

    /** Execute CHROMA or DENOISE through the final Android host-worker adapters. */
    private suspend fun executePhaseThreeWorker(
        codename: String,
        inputs: JSONObject,
        onProgress: (Float) -> Unit = {},
    ): JSONObject = phaseThreeWorkers.execute(codename, inputs, onProgress)

    /**
     * Execute one Android-hosted Phase 1 worker using the same codename/input-object
     * convention as a MOLI step. The URI remains a SAF capability, never a raw path.
     */
    /** Run a specialist through native MOLI so MADAM's live admission wraps its memory use. */
    private suspend fun runAiEditAnalysisWorker(
        codename: String,
        uri: Uri,
        durationMs: Long? = null,
        languageCode: String? = null,
        onEvent: (MoliJobEvent) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        val worker = codename.trim().uppercase()
        require(worker in setOf("SCENE", "VISION", "VOX", "VAD", "YAMNET", "OBJECTS", "POSE", "BEAT", "SIGLIP2")) {
            "Unsupported AI analysis worker $worker"
        }
        require(uri.scheme == "content" || uri.scheme == "file") {
            "AI analysis accepts only local content:// or file:// media"
        }
        check(isWorkerAvailable(worker)) { "MOLI $worker analysis worker is unavailable" }
        val inputs = JSONObject().put("uri", uri.toString())
        if (worker == "VOX") inputs.put("language", languageCode ?: "en")
        if (worker == "VISION") inputs.put("target_aspect_ratio", 9.0 / 16.0)
        if (worker == "SIGLIP2") {
            inputs.put("queries", JSONArray().apply {
                listOf(
                    "a landscape or natural environment",
                    "an indoor room or interior",
                    "a city street or urban environment",
                    "a vehicle or transportation",
                    "an animal or wildlife",
                    "food or a meal",
                    "architecture or a building",
                    "a product or object close-up",
                    "a document, sign or visible text",
                    "a person in a general scene",
                    "water, ocean or river",
                    "plants, flowers or trees",
                ).forEach { put(it) }
            })
            if (durationMs != null && durationMs > 0L) {
                inputs.put("timestamp_ms", durationMs / 2L).put("is_video", true)
            }
        }
        if (worker == "SCENE") {
            require(durationMs != null && durationMs > 0L) { "SCENE requires a verified source duration" }
            inputs.put("duration_ms", durationMs)
        }
        val step = JSONObject().put("id", "ai-analysis-$worker").put("tool", worker).put("inputs", inputs)
        val job = JSONObject().put("goal", "Run bounded offline $worker analysis for AI editing")
            .put("inputs", JSONObject()).put("steps", JSONArray().put(step))
        val result = JSONObject(MoliEngineBridge.runJob(UUID.randomUUID().toString(), job.toString(), onEvent))
        check(result.optBoolean("success", false)) {
            result.optString("error").ifBlank { "MOLI $worker analysis failed" }
        }
        val completed = result.optJSONArray("steps")?.optJSONObject(0)
        check(completed?.optString("status") == "succeeded") {
            completed?.optString("error").orEmpty().ifBlank { "MOLI $worker analysis did not complete" }
        }
        completed?.optJSONObject("outputs")
            ?: throw IllegalStateException("MOLI $worker returned no analysis output")
    }

    /** Run the validated QNN image/text embedding model on one local image or video frame. */
    private suspend fun executeSiglip2Worker(
        inputs: JSONObject,
        onProgress: (Float) -> Unit = {},
    ): JSONObject = withContext(Dispatchers.IO) {
        check(entitlementStore.snapshot.value.allows(EntitlementFeature.PRO_AI)) {
            "SigLIP2 semantic vision analysis requires Pro."
        }
        siglip2RuntimeInstaller.withModelAccess {
            try {
        check(siglip2ModelPackageManager.isInstalled()) { "SigLIP2 model package is not installed and verified" }
        check(siglip2RuntimeInstaller.isModelValidated() &&
            siglip2RuntimeInstaller.probeProvider() == "QNN_PROVIDER_READY") {
            "SigLIP2 requires a successful on-device Qualcomm QNN inference self-test"
        }
        val uriText = inputs.optString("uri").takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("SIGLIP2 requires a local image/video uri")
        val uri = Uri.parse(uriText)
        require(uri.scheme == "content" || uri.scheme == "file") {
            "SIGLIP2 accepts only local content:// or file:// media"
        }
        val queriesJson = inputs.optJSONArray("queries")
        val queries = if (queriesJson != null) {
            (0 until queriesJson.length()).map { queriesJson.optString(it).trim() }
        } else {
            listOf(inputs.optString("text").trim())
        }.filter { it.isNotBlank() }
        require(queries.isNotEmpty() && queries.size <= 32) {
            "SIGLIP2 requires 1..32 non-empty text queries"
        }
        onProgress(0.08f)
        val timestampMs = inputs.optLong("timestamp_ms", 0L)
        require(timestampMs in 0L..86_400_000L) {
            "SIGLIP2 frame timestamp must be within 0..24 hours"
        }
        val mimeType = appContext.contentResolver.getType(uri).orEmpty()
        val bitmap = if (inputs.optBoolean("is_video") || mimeType.startsWith("video/")) {
            val lease = CodecInstanceBudget.acquireRetriever(mimeType)
            try {
                val retriever = lease.resource
                retriever.setDataSource(appContext, uri)
                val sourceWidth = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH,
                )?.toIntOrNull() ?: throw IllegalArgumentException("SIGLIP2 could not read the video width")
                val sourceHeight = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT,
                )?.toIntOrNull() ?: throw IllegalArgumentException("SIGLIP2 could not read the video height")
                require(
                    sourceWidth in 1..MAX_SIGLIP2_SOURCE_DIMENSION &&
                        sourceHeight in 1..MAX_SIGLIP2_SOURCE_DIMENSION &&
                        sourceWidth.toLong() * sourceHeight <= MAX_SIGLIP2_SOURCE_PIXELS
                ) {
                    "SIGLIP2 video frames are limited to 16 megapixels and 8192 pixels per side for safe preprocessing"
                }
                val frame = retriever.getFrameAtTime(
                    Math.multiplyExact(timestampMs, 1_000L),
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                ) ?: throw IllegalStateException("SIGLIP2 could not decode the requested video frame")
                require(
                    frame.width in 1..MAX_SIGLIP2_SOURCE_DIMENSION &&
                        frame.height in 1..MAX_SIGLIP2_SOURCE_DIMENSION &&
                        frame.width.toLong() * frame.height <= MAX_SIGLIP2_SOURCE_PIXELS
                ) {
                    frame.recycle()
                    "SIGLIP2 decoded video frame exceeds the safe preprocessing dimensions"
                }
                frame
            } finally {
                lease.close()
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            } ?: throw IllegalArgumentException("SIGLIP2 could not open the selected image")
            require(
                bounds.outWidth in 1..MAX_SIGLIP2_SOURCE_DIMENSION &&
                    bounds.outHeight in 1..MAX_SIGLIP2_SOURCE_DIMENSION &&
                    bounds.outWidth.toLong() * bounds.outHeight <= MAX_SIGLIP2_SOURCE_PIXELS
            ) {
                "SIGLIP2 images are limited to 16 megapixels and 8192 pixels per side for safe preprocessing"
            }
            // Decode at full source resolution: inSampleSize would add a second,
            // non-Pillow resampling stage before the pinned BILINEAR resize to 224×224.
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: throw IllegalArgumentException("SIGLIP2 could not decode the selected image")
        }
        try {
            onProgress(0.35f)
            val scores = siglip2RuntimeInstaller.rankTextQueries(bitmap, queries)
            require(scores.size == queries.size && scores.all { it.isFinite() }) {
                "SIGLIP2 returned invalid semantic similarity scores"
            }
            val ranked = queries.indices.sortedByDescending { scores[it] }
            val matches = JSONArray()
            ranked.forEach { index ->
                matches.put(JSONObject()
                    .put("text", queries[index])
                    .put("cosine_similarity", scores[index]))
            }
            onProgress(1f)
            JSONObject()
                .put("worker", "SIGLIP2")
                .put("model", "SigLIP2 W8A16")
                .put("backend", "Qualcomm QNN HTP")
                .put("metric", "cosine_similarity")
                .put("matches", matches)
                .put("frameTimestampMs", timestampMs)
                .put("notice", "Semantic similarity is a ranking signal, not identity recognition or a guaranteed classification.")
                } finally {
                    bitmap.recycle()
                }
            } finally {
                // The native MOLI reservation is scoped to this worker. Release
                // the QNN sessions before the native admission is returned.
                siglip2RuntimeInstaller.closeProviderSessions()
            }
        }
    }

    private suspend fun executePhaseOneWorker(
        codename: String,
        inputs: JSONObject,
        onProgress: (Float) -> Unit = {},
    ): JSONObject {
        val uriText = inputs.optString("uri").takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("$codename requires a non-empty uri")
        val uri = Uri.parse(uriText)
        require(uri.scheme == "content" || uri.scheme == "file") {
            "$codename accepts only local content:// or file:// media URIs"
        }
        return when (codename.uppercase()) {
            "PIXEL" -> {
                val result = pixelTransform(
                    uri = uri,
                    left = inputs.optDouble("left", 0.0).toFloat(),
                    top = inputs.optDouble("top", 0.0).toFloat(),
                    right = inputs.optDouble("right", 1.0).toFloat(),
                    bottom = inputs.optDouble("bottom", 1.0).toFloat(),
                    outputWidth = if (inputs.has("output_width")) inputs.optInt("output_width") else null,
                    outputHeight = if (inputs.has("output_height")) inputs.optInt("output_height") else null,
                    onProgress = onProgress,
                )
                JSONObject()
                    .put("worker", "PIXEL")
                    .put("output_path", result.output.canonicalPath)
                    .put("width", result.width)
                    .put("height", result.height)
                    .put("format", result.format)
                    .put("size_bytes", result.output.length())
            }
            "VOX" -> {
                val result = voxTranscribe(uri, onProgress, inputs.optString("language", "en"))
                val segments = JSONArray()
                result.segments.forEach { segment ->
                    segments.put(JSONObject()
                        .put("start_ms", segment.startMs)
                        .put("end_ms", segment.endMs)
                        .put("text", segment.text))
                }
                JSONObject()
                    .put("worker", "VOX")
                    .put("language", result.language)
                    .put("segments", segments)
            }
            "OBJECTS" -> {
                val frames = phaseOneWorkers.detectObjects(uri, onProgress)
                val output = JSONArray()
                frames.forEach { frame ->
                    val detections = JSONArray()
                    frame.detections.forEach { detection ->
                        detections.put(JSONObject().put("label", detection.label).put("score", detection.score)
                            .put("left", detection.left).put("top", detection.top)
                            .put("right", detection.right).put("bottom", detection.bottom))
                    }
                    output.put(JSONObject().put("timestamp_ms", frame.timestampMs).put("detections", detections))
                }
                JSONObject().put("worker", "OBJECTS").put("model", "EfficientDet-Lite0 INT8").put("frames", output)
            }
            "POSE" -> {
                val frames = phaseOneWorkers.estimatePose(uri, onProgress)
                val output = JSONArray()
                frames.forEach { frame ->
                    val poses = JSONArray()
                    frame.poses.forEach { pose ->
                        val landmarks = JSONArray()
                        pose.forEach { point ->
                            landmarks.put(JSONObject().put("x", point.x).put("y", point.y).put("z", point.z))
                        }
                        poses.put(landmarks)
                    }
                    output.put(JSONObject().put("timestamp_ms", frame.timestampMs).put("poses", poses))
                }
                JSONObject().put("worker", "POSE").put("model", "Pose Landmarker Lite").put("frames", output)
            }
            "YAMNET" -> {
                val windows = phaseOneWorkers.classifyAudio(uri, onProgress)
                val output = JSONArray()
                windows.forEach { window ->
                    val classes = JSONArray()
                    window.classes.forEach { item ->
                        classes.put(JSONObject().put("index", item.index)
                            .put("label", item.label).put("score", item.score))
                    }
                    output.put(JSONObject().put("start_ms", window.startMs).put("classes", classes))
                }
                JSONObject().put("worker", "YAMNET").put("sample_rate", 16_000)
                    .put("window_samples", 15_600).put("hop_samples", 7_680).put("windows", output)
            }
            "VAD" -> {
                val intervals = phaseOneWorkers.detectSpeech(uri, onProgress)
                val segments = JSONArray()
                intervals.forEach { segment ->
                    segments.put(JSONObject()
                        .put("start_ms", segment.startMs)
                        .put("end_ms", segment.endMs))
                }
                JSONObject()
                    .put("worker", "VAD")
                    .put("sample_rate", 16_000)
                    .put("frame_samples", 512)
                    .put("segments", segments)
            }
            "VISION" -> {
                val result = visionAnalyze(
                    uri = uri,
                    targetAspectRatio = inputs.optDouble("target_aspect_ratio", 9.0 / 16.0).toFloat(),
                    onProgress = onProgress,
                )
                val windows = JSONArray()
                result.cropWindows.forEach { window ->
                    windows.put(JSONObject()
                        .put("center_x", window.centerX)
                        .put("center_y", window.centerY)
                        .put("width", window.width)
                        .put("height", window.height))
                }
                JSONObject()
                    .put("worker", "VISION")
                    .put("frame_rate", result.frameRate)
                    .put("strategy", result.strategy)
                    .put("crop_windows", windows)
            }
            "BEAT" -> {
                val rhythm = beatDetectionEngine.detectBeats(uri)
                val beats = JSONArray()
                rhythm.beats.forEach { beat ->
                    beats.put(JSONObject()
                        .put("timestamp_ms", beat.timestampMs)
                        .put("strength", beat.strength)
                        .put("downbeat", beat.isDownbeat))
                }
                onProgress(1f)
                JSONObject().put("worker", "BEAT").put("bpm", rhythm.bpm)
                    .put("time_signature", rhythm.timeSignature).put("beats", beats)
            }
            "SCENE" -> {
                val durationMs = inputs.optLong("duration_ms", 0L)
                require(durationMs > 0L) { "SCENE requires a positive source duration" }
                val lease = CodecInstanceBudget.acquireRetriever(appContext.contentResolver.getType(uri))
                val retriever = lease.resource
                val analysis = try {
                    retriever.setDataSource(appContext, uri)
                    sampleSceneChanges(retriever, durationMs, onProgress)
                } finally {
                    lease.close()
                }
                onProgress(1f)
                JSONObject().put("worker", "SCENE").put("scene_analysis", analysis)
            }
            else -> throw IllegalArgumentException("Unsupported Phase 1 worker: $codename")
        }
    }

    /** PIXEL: bounded still-image crop/resize with private PNG publication. */
    internal suspend fun pixelTransform(
        uri: Uri,
        left: Float = 0f,
        top: Float = 0f,
        right: Float = 1f,
        bottom: Float = 1f,
        outputWidth: Int? = null,
        outputHeight: Int? = null,
        onProgress: (Float) -> Unit = {},
    ): MoliPhaseOneWorkerHost.PixelResult = phaseOneWorkers.pixelTransform(
        uri, left, top, right, bottom, outputWidth, outputHeight, onProgress
    )

    /** VOX: Whisper transcription with model readiness and timed segments. */
    internal suspend fun voxTranscribe(
        uri: Uri,
        onProgress: (Float) -> Unit = {},
        languageCode: String = "en",
    ): MoliPhaseOneWorkerHost.VoxResult =
        phaseOneWorkers.voxTranscribe(uri, onProgress, languageCode)

    /** VISION: consent-gated MediaPipe frame analysis and smoothed crop trajectory. */
    internal suspend fun visionAnalyze(
        uri: Uri,
        targetAspectRatio: Float = 9f / 16f,
        onProgress: (Float) -> Unit = {},
    ): MoliPhaseOneWorkerHost.VisionResult =
        phaseOneWorkers.visionAnalyze(uri, targetAspectRatio, onProgress)

    /**
     * Copy a SAF document into an app-private staging file with bounded I/O.
     * Cancellation is checked between reads so large cloud-backed documents do
     * not continue staging after the caller has cancelled the operation.
     */
    private suspend fun stageUriToPrivateFile(
        uri: Uri,
        destination: File,
        maxBytes: Long,
        minBytes: Long,
        tooLargeMessage: String,
        emptyMessage: String,
    ) {
        require(maxBytes > 0L && minBytes in 1L..maxBytes)
        try {
            val source = appContext.contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("Unable to open selected media document")
            var copied = 0L
            source.use { input ->
                destination.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        require(copied <= maxBytes - count) { tooLargeMessage }
                        copied += count
                        output.write(buffer, 0, count)
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            require(copied >= minBytes && destination.isFile) { emptyMessage }
        } catch (failure: Throwable) {
            destination.delete()
            throw failure
        }
    }

    companion object {
        private const val MAX_AI_EDIT_RHYTHM_ANALYSIS_MS = 5L * 60L * 1000L
        private const val MAX_WAVE_MIX_TRACK_BYTES = 256L * 1024L * 1024L
        private const val MAX_WAVE_MIX_TOTAL_STAGED_BYTES = 512L * 1024L * 1024L
        internal fun isAvailable(): Boolean = isWorkerAvailable("LENS")

        internal fun isScribeAvailable(): Boolean = isWorkerAvailable("SCRIBE")

        internal fun isWorkerAvailable(codename: String): Boolean {
            if (!MoliEngineBridge.isLoaded()) return false
            return try {
                val workers = JSONArray(MoliEngineBridge.workerCatalog() ?: "[]")
                (0 until workers.length()).any { index ->
                    val worker = workers.getJSONObject(index)
                    worker.optString("codename") == codename && worker.optBoolean("available", false)
                }
            } catch (_: Exception) {
                false
            } catch (_: LinkageError) {
                false
            }
        }

        private const val MAX_STAGED_MEDIA_BYTES = 2L * 1024L * 1024L * 1024L
        private const val MAX_WAVE_INPUT_BYTES = 128L * 1024L * 1024L

        private const val MAX_ORBIT_INPUT_BYTES = 1024L * 1024L * 1024L
        private const val MAX_ORBIT_TOTAL_STAGED_BYTES = 2L * 1024L * 1024L * 1024L

        internal fun buildForgeRequest(
            inputPath: String,
            allowedRoot: String,
            requireVideo: Boolean = true,
            requireAudio: Boolean = false,
            minimumDurationMs: Long = 1L,
        ): String {
            require(inputPath.isNotBlank() && allowedRoot.isNotBlank())
            require(minimumDurationMs in 0L..86_400_000L)
            return JSONObject()
                .put("goal", "Validate a completed media export with MOLI FORGE")
                .put("inputs", JSONObject())
                .put("steps", JSONArray().put(JSONObject()
                    .put("id", "validate-export")
                    .put("tool", "FORGE")
                    .put("inputs", JSONObject()
                        .put("input_path", inputPath)
                        .put("allowed_root", allowedRoot)
                        .put("require_video", requireVideo)
                        .put("require_audio", requireAudio)
                        .put("minimum_duration_ms", minimumDurationMs))))
                .toString()
        }

        internal fun buildOrbitRequest(
            name: String,
            frameRate: Double,
            allowedRoot: String,
            clips: JSONArray,
            audioTracks: JSONArray = JSONArray(),
        ): String {
            require(name.isNotBlank() && allowedRoot.isNotBlank())
            require(frameRate.isFinite() && frameRate in 1.0..240.0)
            require(clips.length() in 1..128 && audioTracks.length() <= 32)
            return JSONObject()
                .put("goal", "Validate media and build an OpenTimelineIO timeline with MOLI ORBIT")
                .put("inputs", JSONObject())
                .put("steps", JSONArray().put(JSONObject()
                    .put("id", "build-timeline")
                    .put("tool", "ORBIT")
                    .put("inputs", JSONObject()
                        .put("allowed_root", allowedRoot)
                        .put("name", name)
                        .put("frame_rate", frameRate)
                        .put("clips", clips)
                        .put("audio_tracks", audioTracks))))
                .toString()
        }

        /**
         * Verify the complete PCM16 RIFF/WAVE artifact before exposing it to callers.
         * The native worker is not trusted to have produced a valid file merely because
         * its job result says succeeded.
         */
        internal fun isValidPcm16Wave(file: File): Boolean = runCatching {
            if (!file.isFile || file.length() !in 44L..MAX_WAVE_INPUT_BYTES) return false
            java.io.RandomAccessFile(file, "r").use { input ->
                fun readFourCc(): String {
                    val bytes = ByteArray(4)
                    input.readFully(bytes)
                    return String(bytes, Charsets.US_ASCII)
                }
                fun readUInt16Le(): Int {
                    val low = input.readUnsignedByte()
                    val high = input.readUnsignedByte()
                    return low or (high shl 8)
                }
                fun readUInt32Le(): Long {
                    val b0 = input.readUnsignedByte().toLong()
                    val b1 = input.readUnsignedByte().toLong()
                    val b2 = input.readUnsignedByte().toLong()
                    val b3 = input.readUnsignedByte().toLong()
                    return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
                }

                val fileLength = input.length()
                if (readFourCc() != "RIFF") return false
                val riffEnd = 8L + readUInt32Le()
                if (readFourCc() != "WAVE" || riffEnd != fileLength) return false

                var offset = 12L
                var chunks = 0
                var validFormat = false
                var formatChunkSeen = false
                var dataSize = -1L
                var blockAlign = 0
                while (offset < riffEnd) {
                    if (++chunks > 1024 || riffEnd - offset < 8L) return false
                    input.seek(offset)
                    val chunkId = readFourCc()
                    val chunkSize = readUInt32Le()
                    val chunkDataStart = offset + 8L
                    val chunkEnd = chunkDataStart + chunkSize
                    val paddedEnd = chunkEnd + (chunkSize and 1L)
                    if (chunkEnd < chunkDataStart || paddedEnd > riffEnd) return false

                    when (chunkId) {
                        "fmt " -> {
                            if (formatChunkSeen || chunkSize < 16L) return false
                            formatChunkSeen = true
                            val format = readUInt16Le()
                            val channels = readUInt16Le()
                            val sampleRate = readUInt32Le()
                            val byteRate = readUInt32Le()
                            blockAlign = readUInt16Le()
                            val bitsPerSample = readUInt16Le()
                            validFormat = format == 1 &&
                                channels in 1..8 &&
                                sampleRate in 8_000L..192_000L &&
                                bitsPerSample == 16 &&
                                blockAlign == channels * 2 &&
                                byteRate == sampleRate * blockAlign
                        }
                        "data" -> {
                            if (dataSize >= 0L) return false
                            dataSize = chunkSize
                        }
                    }
                    offset = paddedEnd
                }
                offset == riffEnd && validFormat && dataSize > 0L && dataSize % blockAlign == 0L
            }
        }.getOrDefault(false)

        internal fun buildWaveMixWorkerInputs(
            tracks: List<MoliWaveTrack>,
            targetPeakDbfs: Double,
        ): JSONObject {
            require(tracks.size in 1..16) { "WAVE mixing requires 1..16 audio tracks" }
            require(targetPeakDbfs.isFinite() && targetPeakDbfs in -12.0..0.0) {
                "WAVE target peak must be within -12..0 dBFS"
            }
            val trackInputs = JSONArray().apply {
                tracks.forEachIndexed { index, track ->
                    require(track.uri.scheme == "content" || track.uri.scheme == "file") {
                        "WAVE track $index accepts only content:// or file:// URIs"
                    }
                    require(track.gainDb.isFinite() && track.gainDb in -24.0..12.0) {
                        "WAVE track $index gain must be within -24..12 dB"
                    }
                    require(track.offsetMs in 0L..3_600_000L) {
                        "WAVE track $index offset must be within 0..1 hour"
                    }
                    put(JSONObject()
                        .put("uri", track.uri.toString())
                        .put("gain_db", track.gainDb)
                        .put("offset_ms", track.offsetMs))
                }
            }
            return JSONObject().put("WAVE", JSONObject()
                .put("operation", "MIX")
                .put("tracks", trackInputs)
                .put("target_peak_dbfs", targetPeakDbfs))
        }

        internal fun buildWaveGainRequest(
            inputPath: String,
            outputPath: String,
            allowedRoot: String,
            gainDb: Double
        ): String {
            require(inputPath.isNotBlank() && outputPath.isNotBlank() && allowedRoot.isNotBlank())
            require(gainDb.isFinite() && gainDb in -24.0..12.0)
            val step = JSONObject()
                .put("id", "apply-gain")
                .put("tool", "WAVE")
                .put("inputs", JSONObject()
                    .put("allowed_root", allowedRoot)
                    .put("input_path", inputPath)
                    .put("output_path", outputPath)
                    .put("gain_db", gainDb))
            return JSONObject()
                .put("goal", "Apply bounded gain to PCM16 WAV audio")
                .put("inputs", JSONObject())
                .put("steps", JSONArray().put(step))
                .toString()
        }

        internal fun buildWaveNormalizeRequest(
            inputPath: String,
            outputPath: String,
            allowedRoot: String,
            targetPeakDbfs: Double,
        ): String {
            require(inputPath.isNotBlank() && outputPath.isNotBlank() && allowedRoot.isNotBlank())
            require(targetPeakDbfs.isFinite() && targetPeakDbfs in -12.0..0.0)
            val step = JSONObject()
                .put("id", "normalize-peak")
                .put("tool", "WAVE")
                .put("inputs", JSONObject()
                    .put("allowed_root", allowedRoot)
                    .put("input_path", inputPath)
                    .put("output_path", outputPath)
                    .put("operation", "NORMALIZE_PEAK")
                    .put("target_peak_dbfs", targetPeakDbfs))
            return JSONObject()
                .put("goal", "Normalize PCM16 WAV peak level")
                .put("inputs", JSONObject())
                .put("steps", JSONArray().put(step))
                .toString()
        }

        internal fun buildScribeSegments(captions: List<Caption>): JSONArray {
            val validCaptions = captions
                .filter { it.startTimeMs >= 0L && it.endTimeMs > it.startTimeMs && it.text.isNotBlank() }
                .sortedBy { it.startTimeMs }
            return JSONArray().apply {
                validCaptions.forEach { caption ->
                    put(
                        JSONObject()
                            .put("start_seconds", caption.startTimeMs / 1000.0)
                            .put("end_seconds", caption.endTimeMs / 1000.0)
                            .put("text", caption.text.replace("-->", "->"))
                    )
                }
            }
        }

        internal fun buildScribeRequest(segments: JSONArray, outputPath: String, allowedRoot: String, format: String = "SRT"): String {
            require(segments.length() in 1..10_000) { "SCRIBE requires 1..10000 caption segments" }
            require(outputPath.isNotBlank() && allowedRoot.isNotBlank())
            val safeFormat = format.uppercase()
            require(safeFormat == "SRT" || safeFormat == "VTT")
            require(outputPath.endsWith("." + safeFormat.lowercase()))
            val step = JSONObject()
                .put("id", "write-subtitles")
                .put("tool", "SCRIBE")
                .put("inputs", JSONObject()
                    .put("allowed_root", allowedRoot)
                    .put("output_path", outputPath)
                    .put("format", safeFormat)
                    .put("segments", segments))
            return JSONObject()
                .put("goal", "Write timestamped captions as a " + safeFormat + " subtitle artifact")
                .put("inputs", JSONObject())
                .put("steps", JSONArray().put(step))
                .toString()
        }

        internal fun buildProbeRequest(inputPath: String, allowedRoot: String): String {
            require(inputPath.isNotBlank() && allowedRoot.isNotBlank())
            val step = JSONObject()
                .put("id", "probe-media")
                .put("tool", "LENS")
                .put(
                    "inputs",
                    JSONObject()
                        .put("input_path", inputPath)
                        .put("allowed_root", allowedRoot)
                )
            return JSONObject()
                .put("goal", "Probe selected media using the Android MOLI LENS worker")
                .put("inputs", JSONObject())
                .put("steps", JSONArray().put(step))
                .toString()
        }
    }
}
