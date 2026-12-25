package com.directorx.editor.ui.editor

import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import com.directorx.editor.model.effectiveTimelineStartMs
import com.directorx.editor.nativeengine.MoliWaveTrack
import kotlin.math.abs
import kotlin.math.log10

internal data class MoliWaveMixPlan(
    val inputs: List<MoliWaveTrack>,
    val unavailableReason: Reason? = null,
) {
    val isAvailable: Boolean get() = unavailableReason == null && inputs.size in 1..16

    enum class Reason {
        NO_AUDIO_CLIPS,
        UNSUPPORTED_TIMELINE_FEATURES,
        GAIN_OR_OFFSET_OUT_OF_RANGE,
        TOO_MANY_CLIPS,
        NO_AUDIBLE_AUDIO,
        OUTPUT_TOO_LONG,
        STAGING_TOO_LARGE,
    }
}

/** Pure, testable mapping from the audible editor audio lanes to WAVE inputs. */
internal object MoliWaveMixPlanner {
    fun plan(tracks: List<Track>): MoliWaveMixPlan {
        val audioTracks = tracks.filter { it.type == TrackType.AUDIO }
        if (audioTracks.isEmpty()) return unavailable(MoliWaveMixPlan.Reason.NO_AUDIO_CLIPS)
        val hasSoloTrack = audioTracks.any { it.isSolo && !it.isMuted }
        val audibleTracks = audioTracks.filter { !it.isMuted && (!hasSoloTrack || it.isSolo) }
        val sourceClips = audibleTracks.flatMap { track -> track.clips.map { track to it } }
        if (sourceClips.isEmpty()) return unavailable(MoliWaveMixPlan.Reason.NO_AUDIO_CLIPS)
        if (sourceClips.size > 16) return unavailable(MoliWaveMixPlan.Reason.TOO_MANY_CLIPS)

        val unsupported = audibleTracks.any { track ->
            abs(track.pan) > 0.001f || track.audioEffects.isNotEmpty() ||
                track.clips.any { clip ->
                    clip.sourceUri.scheme !in setOf("content", "file") || clip.durationMs <= 0L ||
                clip.trimStartMs != 0L || clip.trimEndMs != clip.sourceDurationMs ||
                        clip.speed != 1f || clip.speedCurve != null || clip.isReversed ||
                        clip.fadeInMs > 0L || clip.fadeOutMs > 0L || clip.audioEffects.isNotEmpty()
                }
        }
        if (unsupported) return unavailable(MoliWaveMixPlan.Reason.UNSUPPORTED_TIMELINE_FEATURES)

        val firstTimelineMs = sourceClips.minOf { (track, clip) ->
            track.effectiveTimelineStartMs(clip)
        }
        val inputs = ArrayList<MoliWaveTrack>(sourceClips.size)
        val maximumFrames = (128L * 1024L * 1024L - 44L) / 4L
        val maximumDurationMs = maximumFrames * 1_000L / 48_000L
        val maximumStagedBytes = 512L * 1024L * 1024L
        var estimatedStagedBytes = 0L
        for ((track, clip) in sourceClips) {
            val multiplier = track.volume.toDouble() * clip.volume.toDouble()
            if (multiplier <= 0.0) continue
            val gainDb = 20.0 * log10(multiplier)
            val offsetMs = track.effectiveTimelineStartMs(clip) - firstTimelineMs
            if (!gainDb.isFinite() || gainDb !in -24.0..12.0 ||
                offsetMs !in 0L..3_600_000L) {
                return unavailable(MoliWaveMixPlan.Reason.GAIN_OR_OFFSET_OUT_OF_RANGE)
            }
            if (offsetMs > maximumDurationMs || clip.durationMs > maximumDurationMs - offsetMs) {
                return unavailable(MoliWaveMixPlan.Reason.OUTPUT_TOO_LONG)
            }
            if (clip.sourceDurationMs > (maximumStagedBytes - 44L) / 192L) {
                return unavailable(MoliWaveMixPlan.Reason.STAGING_TOO_LARGE)
            }
            val decodedBytes = clip.sourceDurationMs * 192L + 44L
            if (decodedBytes > maximumStagedBytes - estimatedStagedBytes) {
                return unavailable(MoliWaveMixPlan.Reason.STAGING_TOO_LARGE)
            }
            estimatedStagedBytes += decodedBytes
            inputs += MoliWaveTrack(clip.sourceUri, gainDb, offsetMs)
        }
        if (inputs.isEmpty()) return unavailable(MoliWaveMixPlan.Reason.NO_AUDIBLE_AUDIO)
        if (inputs.size > 16) return unavailable(MoliWaveMixPlan.Reason.TOO_MANY_CLIPS)
        return MoliWaveMixPlan(inputs)
    }

    private fun unavailable(reason: MoliWaveMixPlan.Reason) =
        MoliWaveMixPlan(emptyList(), reason)
}
