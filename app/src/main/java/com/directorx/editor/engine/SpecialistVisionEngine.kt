package com.directorx.editor.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

 data class ObjectDetection(
    val label: String,
    val score: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)
data class ObjectDetectionFrame(val timestampMs: Long, val detections: List<ObjectDetection>)
data class PoseLandmark(val x: Float, val y: Float, val z: Float)
data class PoseLandmarkFrame(val timestampMs: Long, val poses: List<List<PoseLandmark>>)

/**
 * Consent-gated MediaPipe adapters for the pinned EfficientDet-Lite0 and Pose
 * Landmarker Lite assets. Frames are sampled and resized before inference;
 * task instances are serialized and closed on consent revocation or MADAM trim.
 */
@Singleton
class SpecialistVisionEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaPipeGate: MediaPipeUsageGate,
    memoryTrimRegistry: MemoryTrimRegistry,
) {
    private val taskLock = Any()
    private val analysisMutex = Mutex()
    private val lifecycleScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val taskReleaseScheduled = AtomicBoolean(false)
    @Volatile private var objectDetector: ObjectDetector? = null
    @Volatile private var poseLandmarker: PoseLandmarker? = null

    init {
        // Revocation immediately gates all new inference; release the active
        // task on the IO lifecycle scope after any in-flight frame has returned.
        mediaPipeGate.registerRevocationHandler(::scheduleTaskRelease)
        memoryTrimRegistry.register(MemoryTrimAction.UNLOAD_LARGE_MODELS, "model.specialistMediaPipeTasks") {
            if (!analysisMutex.tryLock()) {
                scheduleTaskRelease()
            } else {
                try {
                    closeTasks()
                } finally {
                    analysisMutex.unlock()
                }
            }
        }
    }

    companion object {
        const val EFFICIENTDET_SHA256 = "0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb"
        const val POSE_SHA256 = "59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a"
        private const val OBJECT_MODEL_PATH = "models/vision/efficientdet-lite0.tflite"
        private const val POSE_MODEL_PATH = "models/vision/pose-landmarker-lite.task"
        private const val OBJECT_MODEL_MIN_BYTES = 4_000_000L
        private const val POSE_MODEL_MIN_BYTES = 5_000_000L
        private const val MAX_VIDEO_DURATION_MS = 10 * 60 * 1000L
        private const val MAX_SAMPLED_FRAMES = 24
        private const val MAX_FRAME_EDGE = 640
        private val IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif", "avif"
        )
    }

    fun isObjectModelReady(): Boolean = verifyModel(OBJECT_MODEL_PATH, OBJECT_MODEL_MIN_BYTES, EFFICIENTDET_SHA256)
    fun isPoseModelReady(): Boolean = verifyModel(POSE_MODEL_PATH, POSE_MODEL_MIN_BYTES, POSE_SHA256)
    fun isObjectAvailable(): Boolean = mediaPipeGate.isConsented() && isObjectModelReady()
    fun isPoseAvailable(): Boolean = mediaPipeGate.isConsented() && isPoseModelReady()
    fun isAvailable(): Boolean = isObjectAvailable() && isPoseAvailable()

    suspend fun detectObjects(uri: Uri, onProgress: (Float) -> Unit = {}): List<ObjectDetectionFrame> =
        analysisMutex.withLock {
        check(mediaPipeGate.isConsented()) { "MediaPipe object detection requires current user consent" }
        check(isObjectModelReady()) { "EfficientDet-Lite0 is missing or failed SHA-256 verification" }
        processFrames(uri, onProgress) { bitmap, timestamp ->
            currentCoroutineContext().ensureActive()
            val result = synchronized(taskLock) {
                check(mediaPipeGate.isConsented()) { "MediaPipe consent was revoked during object detection" }
                getOrCreateObjectDetector().detect(BitmapImageBuilder(bitmap).build())
            }
            check(mediaPipeGate.isConsented()) { "MediaPipe consent was revoked during object detection" }
            val detections = result.detections().mapNotNull { detection ->
                val category = detection.categories().maxByOrNull { it.score() } ?: return@mapNotNull null
                val score = category.score()
                if (!score.isFinite()) return@mapNotNull null
                val box = detection.boundingBox()
                ObjectDetection(
                    label = category.categoryName().ifBlank { "object-${category.index()}" },
                    score = score.coerceIn(0f, 1f),
                    left = (box.left / bitmap.width).coerceIn(0f, 1f),
                    top = (box.top / bitmap.height).coerceIn(0f, 1f),
                    right = (box.right / bitmap.width).coerceIn(0f, 1f),
                    bottom = (box.bottom / bitmap.height).coerceIn(0f, 1f),
                )
            }
            ObjectDetectionFrame(timestamp, detections)
        }
    }

    suspend fun estimatePose(uri: Uri, onProgress: (Float) -> Unit = {}): List<PoseLandmarkFrame> =
        analysisMutex.withLock {
        check(mediaPipeGate.isConsented()) { "MediaPipe pose detection requires current user consent" }
        check(isPoseModelReady()) { "Pose Landmarker Lite is missing or failed SHA-256 verification" }
        processFrames(uri, onProgress) { bitmap, timestamp ->
            currentCoroutineContext().ensureActive()
            val result = synchronized(taskLock) {
                check(mediaPipeGate.isConsented()) { "MediaPipe consent was revoked during pose detection" }
                getOrCreatePoseLandmarker().detect(BitmapImageBuilder(bitmap).build())
            }
            check(mediaPipeGate.isConsented()) { "MediaPipe consent was revoked during pose detection" }
            val poses = result.landmarks().take(4).map { landmarks ->
                landmarks.take(33).map { landmark ->
                    PoseLandmark(
                        x = landmark.x().takeIf { it.isFinite() }?.coerceIn(-1f, 2f) ?: 0f,
                        y = landmark.y().takeIf { it.isFinite() }?.coerceIn(-1f, 2f) ?: 0f,
                        z = landmark.z().takeIf { it.isFinite() } ?: 0f,
                    )
                }
            }
            PoseLandmarkFrame(timestamp, poses)
        }
    }

    private suspend fun <T> processFrames(
        uri: Uri,
        onProgress: (Float) -> Unit,
        process: suspend (Bitmap, Long) -> T,
    ): List<T> = withContext(Dispatchers.IO) {
        require(uri.scheme == "content" || uri.scheme == "file") {
            "MediaPipe vision workers accept only local content:// or file:// media URIs"
        }
        val mime = context.contentResolver.getType(uri).orEmpty()
        // ContentResolver commonly returns null for file:// URIs. Do not route
        // local JPEG/PNG/WebP stills into MediaMetadataRetriever merely because
        // the provider did not supply a MIME type.
        val extension = uri.lastPathSegment.orEmpty()
            .substringAfterLast('.', missingDelimiterValue = "")
            .lowercase()
        val isImage = mime.startsWith("image/") || extension in IMAGE_EXTENSIONS
        val results = mutableListOf<T>()
        if (isImage) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                ?: throw IllegalArgumentException("Unable to open selected image")
            require(bounds.outWidth > 0 && bounds.outHeight > 0 &&
                bounds.outWidth.toLong() * bounds.outHeight <= 80_000_000L) {
                "Selected image is invalid or exceeds the 80-megapixel decode limit"
            }
            val sample = calculateSampleSize(bounds.outWidth, bounds.outHeight)
            val bitmap = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: throw IllegalArgumentException("Unable to decode selected image")
            try {
                currentCoroutineContext().ensureActive()
                results += process(bitmap, 0L)
                onProgress(1f)
            } finally {
                bitmap.recycle()
            }
            return@withContext results
        }

        val lease = CodecInstanceBudget.acquireRetriever(context.contentResolver.getType(uri))
        val retriever = lease.resource
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: throw IllegalArgumentException("Unable to read video duration")
            require(durationMs in 1L..MAX_VIDEO_DURATION_MS) {
                "MediaPipe specialist analysis is limited to ten-minute video sources"
            }
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            require(width > 0 && height > 0) { "Selected media has no video stream" }
            val scale = min(1f, MAX_FRAME_EDGE.toFloat() / maxOf(width, height))
            val frameWidth = (width * scale).roundToInt().coerceAtLeast(1)
            val frameHeight = (height * scale).roundToInt().coerceAtLeast(1)
            val sampleCount = min(MAX_SAMPLED_FRAMES, maxOf(1, ceil(durationMs / 1_000.0).toInt()))
            for (index in 0 until sampleCount) {
                currentCoroutineContext().ensureActive()
                val timestampMs = if (sampleCount == 1) 0L else durationMs * index / sampleCount
                val frame = retriever.getScaledFrameAtTime(
                    timestampMs * 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    frameWidth,
                    frameHeight,
                ) ?: continue
                try {
                    results += process(frame, timestampMs)
                } finally {
                    frame.recycle()
                }
                onProgress((index + 1f) / sampleCount)
            }
            results
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            lease.close()
        }
    }

    private fun getOrCreateObjectDetector(): ObjectDetector {
        objectDetector?.let { return it }
        check(mediaPipeGate.isConsented()) { "MediaPipe consent is required before task construction" }
        val file = File(context.filesDir, OBJECT_MODEL_PATH)
        val bytes = file.readBytes()
        val base = BaseOptions.builder().setModelAssetBuffer(ByteBuffer.wrap(bytes)).build()
        val options = ObjectDetector.ObjectDetectorOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.IMAGE)
            .setScoreThreshold(0.25f)
            .setMaxResults(20)
            .build()
        return ObjectDetector.createFromOptions(context, options).also { objectDetector = it }
    }

    private fun getOrCreatePoseLandmarker(): PoseLandmarker {
        poseLandmarker?.let { return it }
        check(mediaPipeGate.isConsented()) { "MediaPipe consent is required before task construction" }
        val file = File(context.filesDir, POSE_MODEL_PATH)
        val bytes = file.readBytes()
        val base = BaseOptions.builder().setModelAssetBuffer(ByteBuffer.wrap(bytes)).build()
        val options = PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.IMAGE)
            .setNumPoses(4)
            .build()
        return PoseLandmarker.createFromOptions(context, options).also { poseLandmarker = it }
    }

    private fun scheduleTaskRelease() {
        if (!taskReleaseScheduled.compareAndSet(false, true)) return
        lifecycleScope.launch {
            try {
                analysisMutex.withLock { closeTasks() }
            } finally {
                taskReleaseScheduled.set(false)
            }
        }
    }

    private fun closeTasks() {
        synchronized(taskLock) {
            runCatching { objectDetector?.close() }
            runCatching { poseLandmarker?.close() }
            objectDetector = null
            poseLandmarker = null
        }
    }

    private fun verifyModel(path: String, minBytes: Long, expectedSha: String): Boolean {
        val file = File(context.filesDir, path)
        if (!file.isFile || file.length() < minBytes) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) } == expectedSha
    }

    private fun calculateSampleSize(width: Int, height: Int): Int {
        var sample = 1
        while (width / sample > MAX_FRAME_EDGE || height / sample > MAX_FRAME_EDGE) sample *= 2
        return sample
    }
}
