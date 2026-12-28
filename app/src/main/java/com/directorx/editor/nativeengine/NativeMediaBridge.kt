package com.directorx.editor.nativeengine

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

private const val MAX_STAGED_PROBE_BYTES = 2L * 1024L * 1024L * 1024L

/** JNI boundary. Feature code depends on NativeMediaEngine contracts, never this object. */
internal object NativeMediaBridge {
    private val libraryLoaded: Boolean = runCatching {
        System.loadLibrary("directorx_media")
        true
    }.getOrDefault(false)
    external fun nativeBuildInfo(): String
    external fun nativeFilterCapabilities(): String
    external fun nativeCreateJob(): Long
    external fun nativeCancelJob(jobId: Long): Boolean
    external fun nativeReleaseJob(jobId: Long): Boolean
    external fun nativeGetJobProgress(jobId: Long): Float
    external fun nativeProbeFile(jobId: Long, absolutePath: String): String
    external fun nativeProbeFd(jobId: Long, fileDescriptor: Int): String
    external fun nativeStreamCopyTrim(jobId: Long, inputPath: String, outputPath: String, startMs: Long, endMs: Long): String
    external fun nativeExtractSubtitleTrack(jobId: Long, inputPath: String, outputPath: String, streamIndex: Int): String
    external fun nativeConcatenate(jobId: Long, inputPaths: Array<String>, outputPath: String): String
    external fun nativeExtractAudioWav(jobId: Long, inputPath: String, outputPath: String, sampleRate: Int, channels: Int): String
    external fun nativeExtractAudioPcm16le(jobId: Long, inputPath: String, outputPath: String, sampleRate: Int, channels: Int): String
    external fun nativeEncodePcm16leToM4a(jobId: Long, inputPath: String, outputPath: String, sampleRate: Int, channels: Int, bitrate: Int): String
    external fun nativeTranscodeVideo(jobId: Long, inputPath: String, outputPath: String, targetHeight: Int, targetFps: Int): String
    external fun nativeReverseClip(jobId: Long, inputPath: String, outputPath: String, startMs: Long, endMs: Long, playbackSpeed: Double, includeAudio: Boolean): String
    external fun nativeEncodeImageSequence(jobId: Long, framePaths: Array<String>, frameTimesMs: LongArray, width: Int, height: Int, frameRate: Int, audioPath: String?, audioOffsetMs: Long, audioDurationMs: Long, outputPath: String): String
    external fun nativeBurnSubtitles(jobId: Long, inputPath: String, subtitlePath: String, outputPath: String, fontsDirectory: String): String
    external fun nativeNormalizeLoudness(jobId: Long, inputPath: String, outputPath: String, targetLufs: Double, truePeakDb: Double): String

    fun diagnostics(): String = nativeBuildInfo()

    /**
     * Execute one typed native operation off the main thread. Cancellation is
     * forwarded to the C++ job before its resources are released.
     */
    suspend fun runJob(operation: (Long) -> String, onProgress: (Float) -> Unit = {}): Boolean =
        withContext(Dispatchers.IO) {
            if (!isFfmpegLinked()) return@withContext false
            val jobId = try {
                nativeCreateJob()
            } catch (failure: Throwable) {
                throw failure
            }
            if (jobId <= 0L) return@withContext false

            // The native call owns SAF staging paths and job resources until it
            // returns. Keep the worker independent of the caller Job, signal native
            // cancellation, and join completion before allowing the caller to
            // unwind/delete any inputs or outputs.
            val completion = CompletableDeferred<Result<Boolean>>()
            val worker = Thread({
                val outcome = try {
                    val response = JSONObject(operation(jobId))
                    val success = response.optBoolean("success", false)
                    if (success) runCatching { onProgress(1f) }
                    Result.success(success)
                } catch (failure: Throwable) {
                    Result.failure(failure)
                } finally {
                    runCatching { nativeReleaseJob(jobId) }
                }
                completion.complete(outcome)
            }, "DirectorX-NativeMedia-$jobId").apply { isDaemon = true }

            try {
                worker.start()
            } catch (failure: Throwable) {
                runCatching { nativeReleaseJob(jobId) }
                throw failure
            }

            try {
                withContext(Dispatchers.IO) {
                    var lastProgress = 0f
                    while (!completion.isCompleted) {
                        currentCoroutineContext().ensureActive()
                        val nativeProgress = runCatching { nativeGetJobProgress(jobId) }.getOrDefault(lastProgress)
                        if (nativeProgress.isFinite()) {
                            val boundedProgress = nativeProgress.coerceIn(0f, 0.99f)
                            if (boundedProgress > lastProgress) {
                                lastProgress = boundedProgress
                                runCatching { onProgress(boundedProgress) }
                            }
                        }
                        if (!completion.isCompleted) delay(40L)
                    }
                    completion.await().getOrThrow()
                }
            } catch (cancelled: CancellationException) {
                runCatching { nativeCancelJob(jobId) }
                withContext(NonCancellable) {
                    // Do not return while native code still owns caller resources.
                    completion.await()
                }
                throw cancelled
            }
        }


    fun reverseClip(jobId: Long, inputPath: String, outputPath: String, startMs: Long, endMs: Long, playbackSpeed: Double, includeAudio: Boolean): String {
        require(inputPath.isNotBlank() && outputPath.isNotBlank() && startMs >= 0L && endMs > startMs)
        require(playbackSpeed.isFinite() && playbackSpeed in 0.125..8.0)
        return nativeReverseClip(jobId, inputPath, outputPath, startMs, endMs, playbackSpeed, includeAudio)
    }

    fun encodeImageSequence(jobId: Long, framePaths: Array<String>, frameTimesMs: LongArray, width: Int, height: Int, frameRate: Int, audioPath: String?, audioOffsetMs: Long, audioDurationMs: Long, outputPath: String): String {
        require(framePaths.isNotEmpty() && framePaths.size == frameTimesMs.size && framePaths.all { it.isNotBlank() })
        require(width in 1..8192 && height in 1..8192 && frameRate in 1..120 && audioOffsetMs >= 0L && audioDurationMs >= -1L)
        require(outputPath.isNotBlank())
        return nativeEncodeImageSequence(jobId, framePaths, frameTimesMs, width, height, frameRate, audioPath, audioOffsetMs, audioDurationMs, outputPath)
    }

    fun burnSubtitles(jobId: Long, inputPath: String, subtitlePath: String, outputPath: String, fontsDirectory: String): String {
        require(inputPath.isNotBlank() && subtitlePath.isNotBlank() && outputPath.isNotBlank() && fontsDirectory.isNotBlank())
        return nativeBurnSubtitles(jobId, inputPath, subtitlePath, outputPath, fontsDirectory)
    }

    fun normalizeLoudness(jobId: Long, inputPath: String, outputPath: String, targetLufs: Double, truePeakDb: Double): String {
        require(inputPath.isNotBlank() && outputPath.isNotBlank())
        require(targetLufs.isFinite() && targetLufs in -36.0..-5.0 && truePeakDb.isFinite() && truePeakDb in -9.0..0.0)
        return nativeNormalizeLoudness(jobId, inputPath, outputPath, targetLufs, truePeakDb)
    }

    fun filterCapabilities(): org.json.JSONObject = org.json.JSONObject(nativeFilterCapabilities())

    fun encodePcm16leToM4a(jobId: Long, inputPath: String, outputPath: String, sampleRate: Int, channels: Int, bitrate: Int): String {
        require(inputPath.isNotBlank() && outputPath.isNotBlank())
        require(sampleRate in 8_000..192_000 && channels in 1..8)
        require(bitrate in 32_000..512_000)
        return nativeEncodePcm16leToM4a(jobId, inputPath, outputPath, sampleRate, channels, bitrate)
    }

    fun transcodeVideo(jobId: Long, inputPath: String, outputPath: String, targetHeight: Int, targetFps: Int): String {
        require(inputPath.isNotBlank() && outputPath.isNotBlank())
        require(targetHeight == 0 || targetHeight in 144..2160)
        require(targetFps in 1..120)
        return nativeTranscodeVideo(jobId, inputPath, outputPath, targetHeight, targetFps)
    }

    fun extractAudioPcm16le(jobId: Long, inputPath: String, outputPath: String, sampleRate: Int, channels: Int): String {
        require(inputPath.isNotBlank() && outputPath.isNotBlank())
        require(sampleRate in 8_000..192_000 && channels in 1..8)
        return nativeExtractAudioPcm16le(jobId, inputPath, outputPath, sampleRate, channels)
    }

    fun extractAudioWav(jobId: Long, inputPath: String, outputPath: String, sampleRate: Int, channels: Int): String {
        require(inputPath.isNotBlank() && outputPath.isNotBlank())
        require(sampleRate in 8_000..192_000 && channels in 1..8)
        return nativeExtractAudioWav(jobId, inputPath, outputPath, sampleRate, channels)
    }

    fun concatenate(jobId: Long, inputPaths: Array<String>, outputPath: String): String {
        require(inputPaths.size >= 2 && inputPaths.all { it.isNotBlank() } && outputPath.isNotBlank())
        return nativeConcatenate(jobId, inputPaths, outputPath)
    }

    fun extractSubtitleTrack(jobId: Long, inputPath: String, outputPath: String, streamIndex: Int = -1): String {
        require(inputPath.isNotBlank() && outputPath.isNotBlank())
        require(streamIndex >= -1)
        return nativeExtractSubtitleTrack(jobId, inputPath, outputPath, streamIndex)
    }

    fun isFfmpegLinked(): Boolean = libraryLoaded &&
        runCatching { diagnostics().contains("ffmpeg=c-api-linked") }.getOrDefault(false)

    fun probeFile(jobId: Long, absolutePath: String): String {
        require(absolutePath.isNotBlank()) { "Media path must not be blank" }
        return nativeProbeFile(jobId, absolutePath)
    }

    fun streamCopyTrim(jobId: Long, inputPath: String, outputPath: String, startMs: Long, endMs: Long): String {
        require(inputPath.isNotBlank() && outputPath.isNotBlank())
        require(startMs >= 0L && endMs > startMs)
        return nativeStreamCopyTrim(jobId, inputPath, outputPath, startMs, endMs)
    }

    /**
     * Stage SAF content before probing. Document providers may expose pipe-backed
     * or non-seekable descriptors; FFmpeg's custom AVIO probe requires reliable
     * seeking. Android owns URI access and staging, while native C++ owns probing.
     */
    fun probeContentUri(context: Context, uri: Uri, jobId: Long): String {
        require(uri.scheme == "content" || uri.scheme == "file") {
            "Native media probe accepts only local content:// or file:// URIs"
        }
        val staged = java.io.File.createTempFile("directorx-native-probe-", ".media", context.cacheDir)
        try {
            val source = context.contentResolver.openInputStream(uri)
                ?: throw IllegalArgumentException("Unable to open media document")
            source.use { input ->
                staged.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        require(copied <= MAX_STAGED_PROBE_BYTES - count) {
                            "Selected media exceeds the native probe staging limit"
                        }
                        copied += count
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (!staged.isFile || staged.length() <= 0L) {
                throw IllegalArgumentException("Selected media document is empty")
            }
            return nativeProbeFile(jobId, staged.absolutePath)
        } finally {
            staged.delete()
        }
    }
}
