package com.directorx.editor.ai

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.directorx.editor.engine.ProjectDocument
import com.directorx.editor.model.TrackType
import com.directorx.editor.model.effectiveTimelineEndMs
import com.directorx.editor.model.effectiveTimelineStartMs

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
    ): AiEditPreviewValidation {
        val durationMs = document.project.durationMs
        val videoTracks = document.state.tracks.filter { it.type == TrackType.VIDEO }
        val audioTracks = document.state.tracks.filter { it.type == TrackType.AUDIO }
        val videoClips = videoTracks.flatMap { it.clips }
        val audioClips = audioTracks.flatMap { it.clips }
        val missing = linkedSetOf<String>()
        val warnings = mutableListOf<String>()

        val videoDecoded = videoClips.isNotEmpty() && videoClips.all { clip ->
            val decoded = runCatching {
                probeVideoFrame(clip.sourceUri, clip.trimStartMs * 1_000L)
            }.getOrDefault(false)
            if (!decoded) missing += (clip.assetId ?: clip.id)
            decoded
        }
        val audioDecoded = audioClips.all { clip ->
            val decoded = runCatching { probeAudioTrack(clip.sourceUri) }.getOrDefault(false)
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
        if (videoClips.isEmpty()) warnings += "The project has no video clips to preview."
        if (!videoDecoded) warnings += "One or more video sources could not decode a preview frame."
        if (!audioDecoded) warnings += "One or more audio sources could not expose a decodable audio track."
        if (audioClips.isEmpty()) warnings += "No separate audio clips are present; review the source audio in playback."

        val clipTimingValid = durationMs > 0L && document.state.tracks.all { track ->
            track.clips.all { clip ->
                val start = track.effectiveTimelineStartMs(clip)
                val end = track.effectiveTimelineEndMs(clip)
                start >= 0L && end > start && end <= durationMs + toleranceMs
            }
        }
        if (!clipTimingValid) warnings += "One or more clip timing ranges fall outside the project duration."

        return AiEditPreviewValidation(
            videoDecoded = videoDecoded,
            audioDecoded = audioDecoded,
            clipTimingValid = clipTimingValid,
            timelineCovered = timelineCovered,
            durationMs = durationMs,
            missingAssetIds = missing,
            warnings = warnings,
        )
    }

    fun validateLocalMedia(context: Context, document: ProjectDocument): AiEditPreviewValidation =
        validate(
            document = document,
            probeVideoFrame = { uri, timeUs ->
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val bitmap = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (bitmap == null) {
                        false
                    } else {
                        bitmap.recycle()
                        true
                    }
                } finally {
                    runCatching { retriever.release() }
                }
            },
            probeAudioTrack = { uri ->
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(context, uri, null)
                    (0 until extractor.trackCount).any { index ->
                        extractor.getTrackFormat(index).getString(android.media.MediaFormat.KEY_MIME)
                            ?.startsWith("audio/") == true
                    }
                } finally {
                    runCatching { extractor.release() }
                }
            },
        )
}
