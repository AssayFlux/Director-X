package com.directorx.editor.engine

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import com.directorx.editor.nativeengine.NativeMediaBridge
import com.directorx.editor.nativeengine.MoliEngineBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

internal fun isSupportedEditingProxyMimeType(mimeType: String?): Boolean =
    mimeType == "video/avc" || mimeType == "video/hevc"

/** Pure legacy argument planner retained for source-compatible unit tests only. */
internal fun buildEditingProxyArguments(
    inputPath: String,
    outputPath: String,
    targetHeight: Int,
    videoEncoder: String,
    includeAudio: Boolean,
): List<String> {
    val height = (targetHeight.coerceIn(ProxyResolutionPolicy.MIN_PROXY_HEIGHT, 2160) / 2) * 2
    require(height >= ProxyResolutionPolicy.MIN_PROXY_HEIGHT)
    require(inputPath.isNotBlank() && outputPath.isNotBlank() && videoEncoder.isNotBlank())
    return buildList {
        addAll(listOf("-y", "-i", inputPath, "-map", "0:v:0"))
        if (includeAudio) addAll(listOf("-map", "0:a:0?"))
        addAll(listOf("-vf", "scale=-2:$height:flags=lanczos"))
        addAll(listOf("-c:v", videoEncoder, "-pix_fmt", "yuv420p"))
        if (includeAudio) addAll(listOf("-c:a", "aac", "-b:a", "128k"))
        addAll(listOf("-movflags", "+faststart", outputPath))
    }
}

enum class NativeMediaFailureCategory {
    RESOURCE_LIMIT,
    CANCELLED,
    INVALID_INPUT,
    INPUT_UNAVAILABLE,
    PERMISSION_DENIED,
    UNSUPPORTED_MEDIA,
    UNSUPPORTED_OPERATION,
    MEDIA_PROCESSING,
    RUNTIME_ERROR,
    UNKNOWN,
}

data class NativeMediaFailure(
    val category: NativeMediaFailureCategory,
    val nativeErrorCode: Int? = null,
    val detail: String? = null,
) {
    /** Stable user-facing wording; raw FFmpeg diagnostics remain available for support logs. */
    val userMessage: String
        get() = when (category) {
            NativeMediaFailureCategory.RESOURCE_LIMIT -> "Not enough memory or storage to complete this media operation."
            NativeMediaFailureCategory.CANCELLED -> "The media operation was cancelled."
            NativeMediaFailureCategory.INVALID_INPUT -> "The selected media or operation settings are invalid."
            NativeMediaFailureCategory.INPUT_UNAVAILABLE -> "The selected media file is unavailable or cannot be read."
            NativeMediaFailureCategory.PERMISSION_DENIED -> "Director X does not have permission to read or write the selected media."
            NativeMediaFailureCategory.UNSUPPORTED_MEDIA -> "This media format or codec is not supported by the current device runtime."
            NativeMediaFailureCategory.UNSUPPORTED_OPERATION -> "This media operation is not supported by the current runtime."
            NativeMediaFailureCategory.MEDIA_PROCESSING -> "The media operation could not be completed."
            NativeMediaFailureCategory.RUNTIME_ERROR -> "The media engine could not start or complete the operation."
            NativeMediaFailureCategory.UNKNOWN -> "An unexpected media error occurred."
        }
}

/**
 * Android FFmpeg facade backed exclusively by Gamma's direct libav* JNI API.
 * Media is passed as typed operations; no command shell or FFmpegKit runtime
 * is used. Content URIs are opened as file descriptors and kept alive until
 * the synchronous native operation returns.
 */
@Singleton
class FFmpegEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val _lastNativeFailure = MutableStateFlow<NativeMediaFailure?>(null)
    /** Most recent typed native failure; null means no failure is currently recorded. */
    val lastNativeFailure: StateFlow<NativeMediaFailure?> = _lastNativeFailure.asStateFlow()

    /** Prefer the typed native failure category over a generic caller fallback. */
    fun failureMessageOr(fallback: String): String =
        _lastNativeFailure.value?.userMessage?.takeIf { it.isNotBlank() } ?: fallback

    fun clearLastNativeFailure() {
        _lastNativeFailure.value = null
    }

    /** Raw CLI strings have no safe equivalent in the typed libav* bridge. */
    suspend fun execute(command: String, onProgress: (Float) -> Unit = {}): Int {
        AppLog.w(TAG, "Rejected legacy FFmpeg command-string execution; use a typed native media operation")
        return -1
    }

    suspend fun extractAudioToWav(
        inputUri: String,
        outputFile: File,
        sampleRate: Int = 16000,
        channels: Int = 1,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        val violation = validateInputPath(inputUri, "extractAudioToWav")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        outputFile.parentFile?.mkdirs()
        runNative(MEMORY_AUDIO_BYTES, onProgress) { id ->
            NativeMediaBridge.extractAudioWav(
                id, inputUri, outputFile.absolutePath,
                sampleRate.coerceIn(8000, 192000), channels.coerceIn(1, 8)
            )
        }
    }

    suspend fun extractAudioToWav(
        inputUri: Uri,
        outputFile: File,
        sampleRate: Int = 16000,
        channels: Int = 1,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        val violation = NativeProcessingPolicy.validateVideoUri(context, inputUri, "extractAudioToWav")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        outputFile.parentFile?.mkdirs()
        withReadablePath(inputUri) { path ->
            runNative(MEMORY_AUDIO_BYTES, onProgress) { id ->
                NativeMediaBridge.extractAudioWav(
                    id, path, outputFile.absolutePath,
                    sampleRate.coerceIn(8000, 192000), channels.coerceIn(1, 8)
                )
            }
        }
    }

    suspend fun createEditingProxy(
        inputUri: Uri,
        outputFile: File,
        targetHeight: Int,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        val violation = NativeProcessingPolicy.validateVideoUri(context, inputUri, "createEditingProxy")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        val mime = readVideoMimeType(inputUri)
        if (!isSupportedEditingProxyMimeType(mime)) {
            AppLog.w(TAG, "Skipping native proxy fallback for unsupported source codec: ${mime ?: "unknown"}")
            return@withContext false
        }
        val height = (targetHeight.coerceIn(ProxyResolutionPolicy.MIN_PROXY_HEIGHT, 2160) / 2) * 2
        if (height < ProxyResolutionPolicy.MIN_PROXY_HEIGHT) return@withContext false
        outputFile.parentFile?.mkdirs()
        val fps = readVideoFrameRate(inputUri)
        withReadablePath(inputUri) { path ->
            runNative(MEMORY_VIDEO_PROXY_BYTES, onProgress) { id ->
                NativeMediaBridge.transcodeVideo(id, path, outputFile.absolutePath, height, fps)
            }
        }
    }

    suspend fun reverseClipToFile(
        inputUri: Uri,
        outputFile: File,
        trimStartMs: Long = 0L,
        trimEndMs: Long = Long.MAX_VALUE,
        hasAudio: Boolean = true,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        val violation = NativeProcessingPolicy.validateVideoUri(context, inputUri, "reverseClipToFile")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        if (trimStartMs < 0L || trimEndMs <= trimStartMs) return@withContext false
        outputFile.parentFile?.mkdirs()
        withReadablePath(inputUri) { path ->
            // The native reverse implementation enforces a 256 MiB working-set
            // ceiling; reserve that same ceiling, not the generic 512 MiB
            // heavy-video estimate, which can be denied on mid-range devices.
            runNative(MEMORY_VIDEO_REVERSE_BYTES, onProgress) { id ->
                NativeMediaBridge.reverseClip(
                    id, path, outputFile.absolutePath, trimStartMs, trimEndMs, 1.0, hasAudio
                )
            }
        }
    }

    suspend fun normalizeVideoFrameRate(
        inputUri: Uri,
        outputFile: File,
        frameRate: Int,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        val violation = NativeProcessingPolicy.validateVideoUri(context, inputUri, "normalizeVideoFrameRate")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        outputFile.parentFile?.mkdirs()
        withReadablePath(inputUri) { path ->
            runNative(MEMORY_VIDEO_PROXY_BYTES, onProgress) { id ->
                NativeMediaBridge.transcodeVideo(
                    id, path, outputFile.absolutePath, 0, frameRate.coerceIn(1, 120)
                )
            }
        }
    }

    suspend fun extractAudioToPcm16le(
        inputUri: Uri,
        outputFile: File,
        sampleRate: Int,
        channels: Int = 1,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        val violation = NativeProcessingPolicy.validateVideoUri(context, inputUri, "extractAudioToPcm16le")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        outputFile.parentFile?.mkdirs()
        withReadablePath(inputUri) { path ->
            runNative(MEMORY_AUDIO_BYTES, onProgress) { id ->
                NativeMediaBridge.extractAudioPcm16le(
                    id, path, outputFile.absolutePath,
                    sampleRate.coerceIn(8000, 192000), channels.coerceIn(1, 8)
                )
            }
        }
    }

    suspend fun encodePcm16leToM4a(
        inputFile: File,
        outputFile: File,
        sampleRate: Int,
        channels: Int = 1,
        bitrate: String = "128k",
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        if (!inputFile.isFile || inputFile.length() <= 0L) return@withContext false
        val violation = NativeProcessingPolicy.validateAudioFile(inputFile, "encodePcm16leToM4a")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        outputFile.parentFile?.mkdirs()
        runNative(MEMORY_AUDIO_BYTES, onProgress) { id ->
            NativeMediaBridge.encodePcm16leToM4a(
                id, inputFile.absolutePath, outputFile.absolutePath,
                sampleRate.coerceIn(8000, 192000), channels.coerceIn(1, 8), parseBitrate(bitrate)
            )
        }
    }

    suspend fun burnSubtitles(
        inputFile: File,
        subtitleFile: File,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        val videoViolation = NativeProcessingPolicy.validateVideoFile(inputFile, "burnSubtitles")
        if (videoViolation != null) return@withContext NativeProcessingPolicy.logAndReject(videoViolation)
        val subtitleViolation = NativeProcessingPolicy.validateSubtitleFile(subtitleFile, "burnSubtitles")
        if (subtitleViolation != null) return@withContext NativeProcessingPolicy.logAndReject(subtitleViolation)
        outputFile.parentFile?.mkdirs()
        runNative(MEMORY_VIDEO_HEAVY_BYTES, onProgress) { id ->
            NativeMediaBridge.burnSubtitles(
                id, inputFile.absolutePath, subtitleFile.absolutePath,
                outputFile.absolutePath, CaptionFontFallbackPolicy.ANDROID_SYSTEM_FONT_DIRECTORY
            )
        }
    }

    suspend fun extractSubtitleTrack(
        inputUri: Uri,
        trackIndex: Int,
        format: MetadataSidecarFormat,
        outputFile: File,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        if (trackIndex < 0 || format !in setOf(MetadataSidecarFormat.VTT, MetadataSidecarFormat.SRT)) {
            return@withContext false
        }
        val expectedExtension = when (format) {
            MetadataSidecarFormat.SRT -> "srt"
            MetadataSidecarFormat.VTT -> "vtt"
            else -> return@withContext false
        }
        if (!outputFile.extension.equals(expectedExtension, ignoreCase = true)) {
            AppLog.w(TAG, "Subtitle sidecar output extension does not match the requested format")
            return@withContext false
        }
        val violation = NativeProcessingPolicy.validateVideoUri(context, inputUri, "extractSubtitleTrack")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        outputFile.parentFile?.mkdirs()
        withReadablePath(inputUri) { path ->
            runNative(MEMORY_SUBTITLE_BYTES, onProgress) { id ->
                NativeMediaBridge.extractSubtitleTrack(id, path, outputFile.absolutePath, trackIndex)
            }
        } && outputFile.isFile && outputFile.length() > 0L
    }

    suspend fun normalizeLoudness(
        inputFile: File,
        outputFile: File,
        targetLufs: Float = -14f,
        truePeakDb: Float = -1f,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        val violation = NativeProcessingPolicy.validateVideoFile(inputFile, "normalizeLoudness")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        outputFile.parentFile?.mkdirs()
        runNative(MEMORY_AUDIO_HEAVY_BYTES, onProgress) { id ->
            NativeMediaBridge.normalizeLoudness(
                id, inputFile.absolutePath, outputFile.absolutePath,
                targetLufs.toDouble(), truePeakDb.toDouble()
            )
        }
    }

    fun isAvailable(): Boolean = NativeMediaBridge.isFfmpegLinked() && MoliEngineBridge.isLoaded()

    /**
     * Reports optional filter support from the bundled FFmpeg build. The base
     * runtime can be present while license-sensitive filters (for example
     * libass-backed subtitles) are intentionally omitted from an ABI package.
     */
    fun supportsFilter(name: String): Boolean {
        if (name.isBlank() || !isAvailable()) return false
        return runCatching {
            NativeMediaBridge.filterCapabilities()
                .optJSONObject("filters")
                ?.optBoolean(name, false) == true
        }.getOrDefault(false)
    }

    enum class H264Encoder(val ffmpegName: String, val isGpl: Boolean) {
        MEDIACODEC("h264_mediacodec", isGpl = false),
        X264("libx264", isGpl = true),
        MPEG4("mpeg4", isGpl = false),
    }

    /** Gamma's direct native transcode path currently uses the LGPL MPEG-4 encoder. */
    suspend fun preferredIntermediateEncoder(): H264Encoder = H264Encoder.MPEG4

    internal fun encoderAttempts(preferred: H264Encoder): List<H264Encoder> =
        listOf(preferred, H264Encoder.MPEG4).distinct()

    internal fun intermediateQualityArgs(encoder: H264Encoder): List<String> = when (encoder) {
        H264Encoder.X264 -> listOf("-preset", "fast", "-crf", "18")
        H264Encoder.MEDIACODEC -> listOf("-b:v", "20M")
        H264Encoder.MPEG4 -> listOf("-b:v", "24M")
    }

    suspend fun streamCopyTrim(
        inputUri: Uri,
        startMs: Long,
        endMs: Long,
        outputPath: String,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        if (endMs <= startMs) return@withContext false
        val violation = NativeProcessingPolicy.validateVideoUri(context, inputUri, "streamCopyTrim")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        withReadablePath(inputUri) { path ->
            runNative(MEMORY_STREAM_COPY_BYTES, onProgress) { id ->
                NativeMediaBridge.streamCopyTrim(id, path, outputPath, startMs, endMs)
            }
        }
    }

    suspend fun concat(
        inputFiles: List<File>,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        if (inputFiles.size < 2) return@withContext false
        for (file in inputFiles) {
            val violation = NativeProcessingPolicy.validateVideoFile(file, "concat")
            if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        }
        outputFile.parentFile?.mkdirs()
        runNative(MEMORY_CONCAT_BYTES, onProgress) { id ->
            NativeMediaBridge.concatenate(
                id, inputFiles.map(File::getAbsolutePath).toTypedArray(), outputFile.absolutePath
            )
        }
    }

    suspend fun encodeImageSequenceWithAudio(
        inputUri: Uri,
        framePattern: String,
        fps: Int,
        outputFile: File,
        onProgress: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        clearLastNativeFailure()
        val violation = NativeProcessingPolicy.validateVideoUri(context, inputUri, "encodeImageSequenceWithAudio")
        if (violation != null) return@withContext NativeProcessingPolicy.logAndReject(violation)
        if (framePattern.isBlank()) return@withContext false
        val frames = resolveFramePattern(framePattern)
        if (frames.isEmpty()) return@withContext false
        val safeFps = fps.coerceIn(1, 120)
        val bounds = BitmapFactory.Options().also {
            it.inJustDecodeBounds = true
            BitmapFactory.decodeFile(frames.first().absolutePath, it)
        }
        val width = (bounds.outWidth / 2) * 2
        val height = (bounds.outHeight / 2) * 2
        if (width <= 0 || height <= 0) return@withContext false
        val times = LongArray(frames.size) { index -> index.toLong() * 1000L / safeFps }
        outputFile.parentFile?.mkdirs()
        val encode: suspend (String) -> Boolean = { audioPath ->
            runNative(MEMORY_IMAGE_SEQUENCE_BYTES, onProgress) { id ->
                NativeMediaBridge.encodeImageSequence(
                    id,
                    frames.map(File::getAbsolutePath).toTypedArray(),
                    times,
                    width,
                    height,
                    safeFps,
                    audioPath.takeIf(String::isNotBlank),
                    0L,
                    -1L,
                    outputFile.absolutePath
                )
            }
        }
        if (hasUsableTrack(inputUri, "audio/")) withReadablePath(inputUri, encode) else encode("")
    }

    private suspend fun runNative(
        memoryEstimateBytes: Long,
        onProgress: (Float) -> Unit = {},
        operation: (Long) -> String
    ): Boolean {
        require(memoryEstimateBytes > 0L) { "MADAM memory estimate must be positive" }
        _lastNativeFailure.value = null
        if (!isAvailable()) {
            _lastNativeFailure.value = NativeMediaFailure(
                NativeMediaFailureCategory.UNSUPPORTED_OPERATION,
                detail = "Direct FFmpeg runtime is unavailable for this Android ABI",
            )
            AppLog.w(TAG, "Direct FFmpeg runtime is unavailable for this Android ABI")
            return false
        }
        val jobId = runCatching { NativeMediaBridge.nativeCreateJob() }.getOrDefault(0L)
        if (jobId <= 0L) {
            _lastNativeFailure.value = NativeMediaFailure(
                NativeMediaFailureCategory.RUNTIME_ERROR,
                detail = "Unable to allocate a native media job",
            )
            return false
        }

        val reservationId = "ffmpeg-native-$jobId"
        val admissionFailure = try {
            MoliEngineBridge.acquireExternalMemory(reservationId, memoryEstimateBytes)
        } catch (failure: Throwable) {
            runCatching { NativeMediaBridge.nativeReleaseJob(jobId) }
            _lastNativeFailure.value = NativeMediaFailure(
                NativeMediaFailureCategory.RUNTIME_ERROR,
                detail = failure.message ?: "MADAM memory admission is unavailable",
            )
            return false
        }
        if (admissionFailure.isNotBlank()) {
            runCatching { NativeMediaBridge.nativeReleaseJob(jobId) }
            _lastNativeFailure.value = NativeMediaFailure(
                NativeMediaFailureCategory.RESOURCE_LIMIT,
                detail = admissionFailure,
            )
            return false
        }
        var memoryReservationReleased = false
        fun releaseMemoryReservation() {
            if (memoryReservationReleased) return
            memoryReservationReleased = true
            runCatching { MoliEngineBridge.releaseExternalMemory(reservationId) }
        }

        // The worker is deliberately independent of the caller Job. On caller
        // cancellation we signal native cancellation, then join the operation
        // before returning. This keeps SAF file descriptors and staged inputs
        // alive until FFmpeg has stopped using them.
        val completion = CompletableDeferred<Result<Boolean>>()
        val progressLock = Any()
        var lastReportedProgress = -1f
        val reportProgress: (Float) -> Unit = { value ->
            val bounded = value.coerceIn(0f, 1f)
            synchronized(progressLock) {
                if (bounded > lastReportedProgress) {
                    lastReportedProgress = bounded
                    onProgress(bounded)
                }
            }
        }
        val worker = try {
            Thread({
                val outcome = try {
                    runCatching { reportProgress(0f) }
                    val response = JSONObject(operation(jobId))
                    val success = response.optBoolean("success", false)
                    if (!success) {
                        val categoryName = response.optString("failure", "MEDIA_PROCESSING").uppercase()
                        val category = NativeMediaFailureCategory.values()
                            .firstOrNull { it.name == categoryName }
                            ?: NativeMediaFailureCategory.UNKNOWN
                        val detail = response.optString("error").takeIf { it.isNotBlank() }
                        _lastNativeFailure.value = NativeMediaFailure(
                            category = category,
                            nativeErrorCode = response.optInt("errorCode").takeIf { response.has("errorCode") },
                            detail = detail,
                        )
                        AppLog.w(TAG, "Native FFmpeg operation failed: ${detail ?: category.name}")
                    } else {
                        _lastNativeFailure.value = null
                        runCatching { reportProgress(1f) }
                    }
                    Result.success(success)
                } catch (failure: Throwable) {
                    Result.failure(failure)
                }
                runCatching { NativeMediaBridge.nativeReleaseJob(jobId) }
                completion.complete(outcome)
            }, "DirectorX-NativeMedia-$jobId").apply { isDaemon = true }
        } catch (failure: Throwable) {
            runCatching { NativeMediaBridge.nativeReleaseJob(jobId) }
            releaseMemoryReservation()
            _lastNativeFailure.value = NativeMediaFailure(
                NativeMediaFailureCategory.RUNTIME_ERROR,
                detail = failure.message ?: failure.javaClass.simpleName,
            )
            throw failure
        }
        var workerStarted = false
        return try {
            coroutineScope {
            val progressPoller = launch(Dispatchers.IO) {
                var lastProgress = 0f
                while (isActive) {
                    val nativeProgress = runCatching {
                        NativeMediaBridge.nativeGetJobProgress(jobId)
                    }.getOrDefault(-1f)
                    if (nativeProgress < 0f) break
                    val progress = nativeProgress.coerceIn(0f, 0.99f)
                    if (progress > lastProgress) {
                        lastProgress = progress
                        runCatching { reportProgress(progress) }
                    }
                    delay(100L)
                }
            }
            try {
                currentCoroutineContext().ensureActive()
                worker.start()
                workerStarted = true
                completion.await().getOrThrow()
            } catch (cancelled: CancellationException) {
                if (workerStarted) {
                    runCatching { NativeMediaBridge.nativeCancelJob(jobId) }
                    withContext(NonCancellable) {
                        runCatching { completion.await().getOrThrow() }
                    }
                } else {
                    runCatching { NativeMediaBridge.nativeReleaseJob(jobId) }
                }
                throw cancelled
            } catch (error: Exception) {
                _lastNativeFailure.value = NativeMediaFailure(
                    NativeMediaFailureCategory.RUNTIME_ERROR,
                    detail = error.message ?: error.javaClass.simpleName,
                )
                AppLog.w(TAG, "Native FFmpeg operation raised an exception", error)
                false
            } catch (error: LinkageError) {
                _lastNativeFailure.value = NativeMediaFailure(
                    NativeMediaFailureCategory.RUNTIME_ERROR,
                    detail = error.message ?: error.javaClass.simpleName,
                )
                AppLog.e(TAG, "Native FFmpeg runtime linkage failed", error)
                false
            } finally {
                progressPoller.cancel()
            }
            }
        } finally {
            withContext(NonCancellable) {
                // This outer drain covers cancellation before the coroutineScope
                // body starts and any exceptional exit after the native thread starts.
                if (workerStarted && !completion.isCompleted) {
                    runCatching { NativeMediaBridge.nativeCancelJob(jobId) }
                    runCatching { completion.await().getOrThrow() }
                } else if (!workerStarted) {
                    runCatching { NativeMediaBridge.nativeReleaseJob(jobId) }
                }
                releaseMemoryReservation()
            }
        }
    }

    private suspend fun withReadablePath(
        uri: Uri,
        operation: suspend (String) -> Boolean
    ): Boolean {
        val scheme = uri.scheme?.lowercase()
        if (scheme == "file") return operation(uri.path ?: return false)
        if (scheme == null) {
            val path = uri.path ?: uri.toString()
            if (File(path).isFile) return operation(path)
        }
        return try {
            val descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: return false
            val isRegularFile = try {
                val mode = Os.fstat(descriptor.fileDescriptor).st_mode
                (mode and OsConstants.S_IFMT) == OsConstants.S_IFREG
            } catch (_: ErrnoException) {
                false
            }
            if (descriptor.statSize > 0L && isRegularFile) {
                descriptor.use { operation("/proc/self/fd/${it.fd}") }
            } else {
                // Some document providers return pipe-backed descriptors. FFmpeg
                // demuxers and filters need seeking, so stage those streams to a
                // bounded private file before entering the native C API.
                val staged = File.createTempFile("directorx-native-input-", ".media", context.cacheDir)
                try {
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                        staged.outputStream().buffered().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var copied = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                if (count == 0) continue
                                copied += count
                                require(copied <= MAX_STAGED_MEDIA_BYTES) {
                                    "Selected media exceeds the native staging limit"
                                }
                                output.write(buffer, 0, count)
                            }
                            require(copied > 0L) { "Selected media document is empty" }
                        }
                    }
                    currentCoroutineContext().ensureActive()
                    operation(staged.absolutePath)
                } finally {
                    runCatching { descriptor.close() }
                    staged.delete()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            AppLog.w(TAG, "Could not open or stage media URI for the native FFmpeg API", error)
            false
        }
    }

    private fun resolveFramePattern(pattern: String): List<File> {
        val template = File(pattern)
        val parent = template.parentFile ?: return emptyList()
        val marker = Regex("^(.*)%0?\\d*d(.*)$").matchEntire(template.name) ?: return emptyList()
        val prefix = marker.groupValues[1]
        val suffix = marker.groupValues[2]
        val frameRegex = Regex("^${Regex.escape(prefix)}(\\d+)${Regex.escape(suffix)}$")
        return parent.listFiles().orEmpty().mapNotNull { file ->
            val match = frameRegex.matchEntire(file.name) ?: return@mapNotNull null
            val index = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            if (file.isFile && file.length() > 0L) index to file else null
        }.sortedBy { it.first }.map { it.second }
    }

    private fun parseBitrate(value: String): Int {
        val match = Regex("^\\s*(\\d+)\\s*([kKmM]?)\\s*$").matchEntire(value) ?: return 128_000
        val amount = match.groupValues[1].toLongOrNull() ?: return 128_000
        val multiplier = when (match.groupValues[2].lowercase()) {
            "k" -> 1_000L
            "m" -> 1_000_000L
            else -> 1L
        }
        return (amount * multiplier).coerceIn(32_000L, 512_000L).toInt()
    }

    private fun hasUsableTrack(inputUri: Uri, mimePrefix: String): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, inputUri, null)
            extractor.hasUsableTrack(mimePrefix)
        } catch (error: Exception) {
            AppLog.w(TAG, "Could not inspect source track ${mimePrefix.trimEnd('/')}", error)
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun MediaExtractor.hasUsableTrack(mimePrefix: String): Boolean {
        for (index in 0 until trackCount) {
            val format = getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (!mime.startsWith(mimePrefix)) continue
            selectTrack(index)
            return try {
                sampleTime >= 0L || runCatching {
                    format.getLong(MediaFormat.KEY_DURATION) > 0L
                }.getOrDefault(false)
            } finally {
                unselectTrack(index)
            }
        }
        return false
    }

    private fun readVideoMimeType(uri: Uri): String? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            (0 until extractor.trackCount).asSequence().mapNotNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
                    ?.takeIf { it.startsWith("video/") }
            }.firstOrNull()
        } catch (error: Exception) {
            AppLog.w(TAG, "Could not inspect proxy source codec: ${error.javaClass.simpleName}")
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun readVideoFrameRate(uri: Uri): Int {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            (0 until extractor.trackCount).firstNotNullOfOrNull { index ->
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (!mime.startsWith("video/") || !format.containsKey(MediaFormat.KEY_FRAME_RATE)) null
                else format.getInteger(MediaFormat.KEY_FRAME_RATE).coerceIn(1, 120)
            } ?: 30
        } catch (_: Exception) {
            30
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun validateInputPath(
        inputUri: String,
        operation: String
    ): NativeProcessingPolicy.PolicyViolation? {
        val inputFile = File(inputUri)
        return if (inputFile.isFile) NativeProcessingPolicy.validateVideoFile(inputFile, operation)
        else NativeProcessingPolicy.validateVideoPath(inputUri, operation)
    }

    internal fun escapeFilterPath(path: String): String = Companion.escapeFilterPath(path)
    internal fun escapeConcatPath(path: String): String = Companion.escapeConcatPath(path)
    internal fun msToSeconds(ms: Long): String = Companion.msToSeconds(ms)

    companion object {
        internal const val TAG = "FFmpegEngine"
        internal const val MAX_STAGED_MEDIA_BYTES = 2L * 1024L * 1024L * 1024L
        internal const val MEMORY_AUDIO_BYTES = 128L * 1024L * 1024L
        internal const val MEMORY_AUDIO_HEAVY_BYTES = 256L * 1024L * 1024L
        internal const val MEMORY_VIDEO_PROXY_BYTES = 384L * 1024L * 1024L
        internal const val MEMORY_VIDEO_HEAVY_BYTES = 512L * 1024L * 1024L
        internal const val MEMORY_VIDEO_REVERSE_BYTES = 256L * 1024L * 1024L
        internal const val MEMORY_SUBTITLE_BYTES = 96L * 1024L * 1024L
        internal const val MEMORY_STREAM_COPY_BYTES = 128L * 1024L * 1024L
        internal const val MEMORY_CONCAT_BYTES = 256L * 1024L * 1024L
        internal const val MEMORY_IMAGE_SEQUENCE_BYTES = 512L * 1024L * 1024L

        fun escapeFilterPath(path: String): String = path
            .replace("\\", "\\\\")
            .replace(":", "\\:")
            .replace("'", "\\'")
            .replace("[", "\\[")
            .replace("]", "\\]")
            .replace(",", "\\,")
            .replace(";", "\\;")

        fun subtitleFilter(subtitlePath: String): String =
            "subtitles=${escapeFilterPath(subtitlePath)}:" +
                "fontsdir=${escapeFilterPath(CaptionFontFallbackPolicy.ANDROID_SYSTEM_FONT_DIRECTORY)}"

        fun escapeConcatPath(path: String): String = path.replace("'", "'\\''")

        fun msToSeconds(ms: Long): String = String.format(Locale.US, "%.3f", ms / 1000.0)

        fun buildAtempoChain(speed: Float): String {
            val parts = mutableListOf<String>()
            var remaining = speed.toDouble().coerceIn(0.25, 16.0)
            while (remaining > 2.0) {
                parts.add("atempo=2.0")
                remaining /= 2.0
            }
            while (remaining < 0.5) {
                parts.add("atempo=0.5")
                remaining /= 0.5
            }
            parts.add("atempo=${String.format(Locale.US, "%.4f", remaining)}")
            return parts.joinToString(",")
        }
    }
}
