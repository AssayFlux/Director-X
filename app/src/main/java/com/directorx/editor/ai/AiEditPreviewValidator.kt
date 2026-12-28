package com.directorx.editor.ai

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.directorx.editor.engine.ProjectDocument
import com.directorx.editor.model.TrackType
import com.directorx.editor.model.effectiveTimelineEndMs
import com.directorx.editor.model.effectiveTimelineStartMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Validates the exact canonical timeline that the editor's CompositionPlayer previews
 * and the export pipeline consumes. It probes source decoders, timeline coverage and
 * audio/video timing bounds; it never renders or mutates the project.
 */
object AiEditPreviewValidator {
    fun validate(
        document: ProjectDocument,
        probeVideoFrame: (Uri, Long) -> Boolean,
        probeAudioTrack: (Uri) -> Boolean,
        checkActive: () -> Unit = {},
    ): AiEditPreviewValidation {
        val durationMs = document.project.durationMs
        val videoTracks = document.state.tracks.filter { it.type == TrackType.VIDEO }
        val audioTracks = document.state.tracks.filter { it.type == TrackType.AUDIO }
        val videoClips = videoTracks.flatMap { it.clips }
        val audioClips = audioTracks.flatMap { it.clips }
        val missing = linkedSetOf<String>()
        val warnings = mutableListOf<String>()
        val failureCategories = linkedSetOf<AiEditPreviewFailureCategory>()

        val videoDecoded = videoClips.isNotEmpty() && videoClips.all { clip ->
            checkActive()
            // Probe the beginning, middle and final in-range source positions.
            // This catches more truncated/corrupt clips than a single first-frame
            // sample, while remaining a bounded structural check (not playback QA).
            val sourceStartMs = clip.trimStartMs.coerceAtLeast(0L)
            val sourceEndMs = clip.trimEndMs.coerceAtLeast(sourceStartMs)
            val sourceSpanMs = (sourceEndMs - sourceStartMs).coerceAtLeast(0L)
            // Five evenly distributed probes catch more mid-clip corruption and
            // truncated tails while keeping allocations and decoder work bounded.
            val sampleTimesUs = listOf(
                sourceStartMs,
                sourceStartMs + sourceSpanMs / 4L,
                sourceStartMs + sourceSpanMs / 2L,
                sourceStartMs + (sourceSpanMs / 4L) * 3L + ((sourceSpanMs % 4L) * 3L) / 4L,
                (sourceEndMs - 1L).coerceAtLeast(sourceStartMs),
            ).distinct().map { it.coerceAtMost(Long.MAX_VALUE / 1_000L) * 1_000L }
            // Evaluate every bounded sample even after an earlier decode fails.
            // Collection-level all() short-circuits and would skip the final probe.
            val sampleResults = sampleTimesUs.map { timeUs ->
                checkActive()
                val sampleDecoded = try {
                    probeVideoFrame(clip.sourceUri, timeUs)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                }
                checkActive()
                sampleDecoded
            }
            val decoded = sampleResults.all { it }
            if (!decoded) missing += (clip.assetId ?: clip.id)
            decoded
        }
        val audioDecoded = audioClips.all { clip ->
            checkActive()
            val decoded = try {
                probeAudioTrack(clip.sourceUri)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            checkActive()
            if (!decoded) missing += (clip.assetId ?: clip.id)
            decoded
        }

        val intervals = videoTracks.flatMap { track ->
            track.clips.map { clip ->
                track.effectiveTimelineStartMs(clip) to track.effectiveTimelineEndMs(clip)
            }
        }.filter { it.second > it.first }.sortedBy { it.first }
        val toleranceMs = 1_000L / document.project.frameRate.coerceIn(1, 240)
        var coveredUntil = 0L
        var timelineCovered = durationMs > 0L && intervals.isNotEmpty()
        intervals.forEach { (start, end) ->
            if (start > coveredUntil + toleranceMs) timelineCovered = false
            coveredUntil = maxOf(coveredUntil, end)
        }
        if (intervals.firstOrNull()?.first?.let { it > toleranceMs } != false ||
            coveredUntil < durationMs - toleranceMs
        ) {
            timelineCovered = false
        }
        if (!timelineCovered) {
            warnings += "The video timeline contains uncovered time or does not reach the project duration."
        }
        if (videoClips.isEmpty()) {
            warnings += "The project has no video clips to preview."
            failureCategories += AiEditPreviewFailureCategory.NO_VIDEO
        }
        if (!videoDecoded) {
            warnings += "One or more video sources could not decode a preview frame."
            failureCategories += AiEditPreviewFailureCategory.VIDEO_DECODE
        }
        if (!audioDecoded) {
            warnings += "One or more audio sources could not expose a decodable audio track."
            failureCategories += AiEditPreviewFailureCategory.AUDIO_DECODE
        }
        if (missing.isNotEmpty()) failureCategories += AiEditPreviewFailureCategory.MISSING_ASSET
        if (durationMs <= 0L) failureCategories += AiEditPreviewFailureCategory.ZERO_DURATION
        if (audioClips.isEmpty()) warnings += "No separate audio clips are present; review the source audio in playback."

        val clipTimingValid = durationMs > 0L && document.state.tracks.all { track ->
            track.clips.all { clip ->
                val start = track.effectiveTimelineStartMs(clip)
                val end = track.effectiveTimelineEndMs(clip)
                start >= 0L && end > start && end <= durationMs + toleranceMs
            }
        }
        if (!clipTimingValid) {
            warnings += "One or more clip timing ranges fall outside the project duration."
            failureCategories += AiEditPreviewFailureCategory.INVALID_CLIP_TIMING
        }
        if (!timelineCovered) failureCategories += AiEditPreviewFailureCategory.TIMELINE_GAP

        return AiEditPreviewValidation(
            videoDecoded = videoDecoded,
            audioDecoded = audioDecoded,
            clipTimingValid = clipTimingValid,
            timelineCovered = timelineCovered,
            durationMs = durationMs,
            missingAssetIds = missing,
            warnings = warnings,
            failureCategories = failureCategories,
        )
    }

    fun validateLocalMedia(context: Context, document: ProjectDocument): AiEditPreviewValidation =
        validateLocalMediaInternal(context, document) {}

    /**
     * Cancellation-aware validation for interactive AI editing. Decoder calls are
     * bounded and cancellation is checked between every clip/sample so cancelling
     * an AI preview cannot silently continue into project mutation.
     */
    suspend fun validateLocalMediaCancellable(
        context: Context,
        document: ProjectDocument,
    ): AiEditPreviewValidation = withContext(Dispatchers.IO) {
        val activeContext = currentCoroutineContext()
        validateLocalMediaInternal(context, document) { activeContext.ensureActive() }
    }

    private fun validateLocalMediaInternal(
        context: Context,
        document: ProjectDocument,
        checkActive: () -> Unit,
    ): AiEditPreviewValidation = validate(
        document = document,
        probeVideoFrame = { uri, timeUs ->
            checkActive()
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                // Never allocate a full-resolution 4K/8K bitmap just to establish
                // decoder health. Small bounded samples keep validation from
                // competing with the live preview for MADAM's memory budget.
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        PREVIEW_PROBE_WIDTH,
                        PREVIEW_PROBE_HEIGHT,
                    )
                } else {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (bitmap == null) false else {
                    bitmap.recycle()
                    true
                }
            } finally {
                runCatching { retriever.release() }
            }
        },
        probeAudioTrack = { uri -> probeDecodableAudio(context, uri, checkActive) },
        checkActive = checkActive,
    )

    /**
     * Merely finding an audio MIME track is not a decode check. Feed bounded source
     * packets to Android's decoder and require at least one decoded PCM output buffer.
     */
    private fun probeDecodableAudio(context: Context, uri: Uri, checkActive: () -> Unit = {}): Boolean {
        val extractor = MediaExtractor()
        var decoder: android.media.MediaCodec? = null
        var decoderStarted = false
        try {
            extractor.setDataSource(context, uri, null)
            val audioTrack = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(android.media.MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: return false
            val format = extractor.getTrackFormat(audioTrack)
            val mime = format.getString(android.media.MediaFormat.KEY_MIME) ?: return false
            extractor.selectTrack(audioTrack)
            extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            decoder = android.media.MediaCodec.createDecoderByType(mime)
            decoder.configure(format, null, null, 0)
            decoder.start()
            decoderStarted = true

            val info = android.media.MediaCodec.BufferInfo()
            var outputEnded = false
            var decodedPcm = false
            var iterations = 0
            while (!outputEnded && !decodedPcm && iterations++ < MAX_AUDIO_DECODE_PROBE_ITERATIONS) {
                checkActive()
                val inputIndex = decoder.dequeueInputBuffer(AUDIO_DECODE_TIMEOUT_US)
                if (inputIndex >= 0) {
                    val input = decoder.getInputBuffer(inputIndex) ?: return false
                    input.clear()
                    val sampleSize = extractor.readSampleData(input, 0)
                    if (sampleSize < 0) {
                        decoder.queueInputBuffer(
                            inputIndex, 0, 0, 0L,
                            android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                        )
                    } else {
                        val presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                        decoder.queueInputBuffer(
                            inputIndex, 0, sampleSize, presentationTimeUs, extractor.sampleFlags,
                        )
                        extractor.advance()
                    }
                }

                val outputIndex = decoder.dequeueOutputBuffer(info, AUDIO_DECODE_TIMEOUT_US)
                if (outputIndex >= 0) {
                    decodedPcm = info.size > 0
                    outputEnded = info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    decoder.releaseOutputBuffer(outputIndex, false)
                } else if (outputIndex == android.media.MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED ||
                    outputIndex == android.media.MediaCodec.INFO_OUTPUT_FORMAT_CHANGED
                ) {
                    // The next dequeue call observes the newly configured output buffers/format.
                }
            }
            return decodedPcm
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        } finally {
            if (decoderStarted) runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    private const val PREVIEW_PROBE_WIDTH = 256
    private const val PREVIEW_PROBE_HEIGHT = 144
    private const val AUDIO_DECODE_TIMEOUT_US = 10_000L
    private const val MAX_AUDIO_DECODE_PROBE_ITERATIONS = 256
}
