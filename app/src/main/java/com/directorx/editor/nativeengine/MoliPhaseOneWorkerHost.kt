package com.directorx.editor.nativeengine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.directorx.editor.engine.SmartReframeEngine
import com.directorx.editor.engine.SileroVadEngine
import com.directorx.editor.engine.SpeechActivitySegment
import com.directorx.editor.engine.YamnetAudioWindow
import com.directorx.editor.engine.YamnetEngine
import com.directorx.editor.engine.SpecialistVisionEngine
import com.directorx.editor.engine.ObjectDetectionFrame
import com.directorx.editor.engine.PoseLandmarkFrame
import com.directorx.editor.engine.whisper.WhisperModelState
import com.directorx.editor.engine.whisper.WhisperEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android host-side implementations for image, speech, vision and audio-analysis MOLI capabilities.
 *
 * These adapters deliberately stay in Kotlin: Android SAF, MediaPipe Tasks and
 * ONNX Runtime are owned by the Android process. JNI-registered C++ Tool adapters
 * dispatch native MOLI plan steps into these implementations.
 */
@Singleton
internal class MoliPhaseOneWorkerHost @Inject constructor(
    @ApplicationContext context: Context,
    private val whisper: WhisperEngine,
    private val vision: SmartReframeEngine,
    private val sileroVad: SileroVadEngine,
    private val yamnet: YamnetEngine,
    private val specialistVision: SpecialistVisionEngine,
) {
    private val appContext = context.applicationContext

    data class PixelResult(
        val output: File,
        val width: Int,
        val height: Int,
        val format: String = "png",
    )

    data class VoxResult(
        val segments: List<Segment>,
        val language: String = "en",
    ) {
        data class Segment(val startMs: Long, val endMs: Long, val text: String)
    }

    data class VisionResult(
        val frameRate: Float,
        val strategy: String,
        val cropWindows: List<CropWindow>,
    ) {
        data class CropWindow(
            val centerX: Float,
            val centerY: Float,
            val width: Float,
            val height: Float,
        )
    }

    fun availability(): JSONArray = JSONArray().put(
        capability("PIXEL", true, "Android Bitmap decode, bounded crop/resize and PNG output")
    ).put(
        capability("VOX", whisper.refreshModelState() == WhisperModelState.READY, "Whisper multilingual ONNX transcription; bundled encoder, decoder and checksum-verified tokenizer with explicit language selection")
    ).put(
        capability("VISION", vision.isAvailable(), "MediaPipe BlazeFace analysis; verified model and consent required")
    ).put(
        capability("VAD", sileroVad.isModelReady(), "Silero VAD ONNX streaming inference; pinned SHA-256 model required")
    ).put(
        capability("YAMNET", yamnet.isModelReady(), "YAMNet TFLite audio-event classification; verified 521-class model and labels required")
    ).put(
        capability("OBJECTS", specialistVision.isObjectAvailable(), "EfficientDet-Lite0 object detection; current MediaPipe consent and pinned model required")
    ).put(
        capability("POSE", specialistVision.isPoseAvailable(), "Pose Landmarker Lite landmarks; current MediaPipe consent and pinned task bundle required")
    )

    /**
     * Decode and crop/resize a still image from a SAF URI.
     * Coordinates are normalized [0,1] against the decoded image.
     */
    suspend fun pixelTransform(
        uri: Uri,
        left: Float = 0f,
        top: Float = 0f,
        right: Float = 1f,
        bottom: Float = 1f,
        outputWidth: Int? = null,
        outputHeight: Int? = null,
        onProgress: (Float) -> Unit = {},
    ): PixelResult = withContext(Dispatchers.IO) {
        require(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite())
        require(left >= 0f && top >= 0f && right <= 1f && bottom <= 1f && right > left && bottom > top) {
            "PIXEL crop bounds must be normalized, ordered values inside [0,1]"
        }
        require((outputWidth == null) == (outputHeight == null)) {
            "PIXEL outputWidth and outputHeight must be supplied together"
        }
        if (outputWidth != null && outputHeight != null) {
            require(outputWidth in 1..8192 && outputHeight in 1..8192 &&
                outputWidth.toLong() * outputHeight <= MAX_OUTPUT_PIXELS) {
                "PIXEL output dimensions exceed the bounded image budget"
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: throw IllegalArgumentException("PIXEL could not open the selected image")
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "PIXEL input is not a decodable image" }
        require(bounds.outWidth.toLong() * bounds.outHeight <= MAX_SOURCE_PIXELS) {
            "PIXEL source exceeds the 40-megapixel processing limit"
        }
        currentCoroutineContext().ensureActive()
        onProgress(0.1f)

        val sampleSize = calculateSampleSize(bounds.outWidth, bounds.outHeight, MAX_DECODE_PIXELS)
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = appContext.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        } ?: throw IllegalArgumentException("PIXEL failed to decode the selected image")
        var transformed: Bitmap? = null
        try {
            currentCoroutineContext().ensureActive()
            val x0 = (decoded.width * left).toInt().coerceIn(0, decoded.width - 1)
            val y0 = (decoded.height * top).toInt().coerceIn(0, decoded.height - 1)
            val x1 = (decoded.width * right).toInt().coerceIn(x0 + 1, decoded.width)
            val y1 = (decoded.height * bottom).toInt().coerceIn(y0 + 1, decoded.height)
            val cropped = Bitmap.createBitmap(decoded, x0, y0, x1 - x0, y1 - y0)
            transformed = try {
                if (outputWidth != null && outputHeight != null &&
                    (cropped.width != outputWidth || cropped.height != outputHeight)) {
                    Bitmap.createScaledBitmap(cropped, outputWidth, outputHeight, true).also {
                        if (it !== cropped) cropped.recycle()
                    }
                } else {
                    cropped
                }
            } catch (failure: Throwable) {
                // If scaling fails, the crop is not yet owned by the outer
                // cleanup path; release it explicitly before propagating.
                cropped.recycle()
                throw failure
            }
            onProgress(0.7f)
            currentCoroutineContext().ensureActive()

            val root = File(appContext.cacheDir, "moli-pixel")
            check(root.isDirectory || root.mkdirs()) { "PIXEL output directory is unavailable" }
            val destination = File(root, "pixel-${UUID.randomUUID()}.png")
            val staging = File(root, ".${destination.name}.partial")
            try {
                FileOutputStream(staging).use { fileStream ->
                    val stream = fileStream.buffered()
                    check(transformed!!.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        "PIXEL failed to encode the PNG output"
                    }
                    stream.flush()
                    fileStream.fd.sync()
                }
                currentCoroutineContext().ensureActive()
                check(staging.isFile && staging.length() > 0L && staging.renameTo(destination)) {
                    "PIXEL could not atomically publish its PNG output"
                }
                onProgress(1f)
                PixelResult(destination, transformed!!.width, transformed!!.height)
            } finally {
                staging.delete()
            }
        } finally {
            transformed?.recycle()
            decoded.recycle()
        }
    }

    /** Run the verified multilingual Whisper engine with an explicit language code and return timestamped transcript segments. */
    suspend fun voxTranscribe(
        uri: Uri,
        onProgress: (Float) -> Unit = {},
        languageCode: String = "en",
    ): VoxResult = withContext(Dispatchers.IO) {
        check(whisper.isReady()) { "VOX multilingual Whisper model is not ready; download and verify it first" }
        val segments = whisper.transcribe(uri, onProgress, languageCode)
        currentCoroutineContext().ensureActive()
        VoxResult(segments.map {
            VoxResult.Segment(it.startMs, it.endMs, it.text)
        }, language = languageCode.lowercase())
    }

    /** Run streaming Silero VAD on local audio and return speech activity intervals. */
    suspend fun detectSpeech(uri: Uri, onProgress: (Float) -> Unit = {}): List<SpeechActivitySegment> =
        sileroVad.detectSpeech(uri, onProgress)

    /** Classify local audio windows with the verified YAMNet 521-class AudioSet model. */
    suspend fun classifyAudio(uri: Uri, onProgress: (Float) -> Unit = {}): List<YamnetAudioWindow> =
        yamnet.classify(uri, onProgress)

    /** Run consent-gated EfficientDet-Lite0 over bounded local media frames. */
    suspend fun detectObjects(uri: Uri, onProgress: (Float) -> Unit = {}): List<ObjectDetectionFrame> =
        specialistVision.detectObjects(uri, onProgress)

    /** Run consent-gated Pose Landmarker Lite over bounded local media frames. */
    suspend fun estimatePose(uri: Uri, onProgress: (Float) -> Unit = {}): List<PoseLandmarkFrame> =
        specialistVision.estimatePose(uri, onProgress)

    /** Analyze a video using the existing consent-gated MediaPipe reframe detector. */
    suspend fun visionAnalyze(
        uri: Uri,
        targetAspectRatio: Float = 9f / 16f,
        onProgress: (Float) -> Unit = {},
    ): VisionResult = withContext(Dispatchers.Default) {
        require(targetAspectRatio.isFinite() && targetAspectRatio in 0.2f..5f) {
            "VISION target aspect ratio must be within 0.2..5.0"
        }
        check(vision.isAvailable()) {
            "VISION model is not ready or MediaPipe consent has not been granted"
        }
        val result = vision.analyzeForReframe(
            uri = uri,
            config = SmartReframeEngine.ReframeConfig(targetAspectRatio = targetAspectRatio),
            onProgress = onProgress,
        ) ?: throw IllegalStateException("VISION could not analyze the selected video")
        currentCoroutineContext().ensureActive()
        VisionResult(
            frameRate = result.frameRate,
            strategy = result.strategy.name,
            cropWindows = result.cropWindows.map {
                VisionResult.CropWindow(it.centerX, it.centerY, it.width, it.height)
            },
        )
    }

    private fun calculateSampleSize(width: Int, height: Int, maxPixels: Long): Int {
        var sample = 1
        while (width.toLong() / sample * (height.toLong() / sample) > maxPixels &&
            sample <= (1 shl 14)) {
            sample *= 2
        }
        return sample
    }

    private fun capability(code: String, ready: Boolean, backend: String) = JSONObject()
        .put("codename", code)
        .put("kind", "android_host_adapter")
        .put("registered", true)
        .put("available", ready)
        .put("availability", if (ready) "ready" else "model_or_consent_gated")
        .put("backend", backend)

    private companion object {
        const val MAX_SOURCE_PIXELS = 40_000_000L
        const val MAX_DECODE_PIXELS = 12_000_000L
        const val MAX_OUTPUT_PIXELS = 24_000_000L
    }
}
