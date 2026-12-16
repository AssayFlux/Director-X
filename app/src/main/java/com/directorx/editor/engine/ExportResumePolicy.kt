package com.directorx.editor.engine

import com.directorx.editor.model.EffectType
import com.directorx.editor.model.AudioCodec
import com.directorx.editor.model.ExportConfig
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType

/**
 * Conservative gate for Media3's partial-MP4 resume API.
 *
 * A partial file is only meaningful when the composition can be rebuilt from
 * the same single, gap-free A/V source. Keeping this policy pure makes the
 * boundary testable without a Transformer or a device codec.
 */
object ExportResumePolicy {
    enum class Reason {
        ELIGIBLE,
        NOT_MP4,
        NOT_SINGLE_AV_SEQUENCE,
        TIMELINE_NOT_CONTINUOUS,
        SPECIAL_EXPORT,
        OVERLAYS_OR_AUTOMATION,
        SPEED_CHANGE,
        UNSUPPORTED_AUDIO_CODEC,
        CLIP_OR_TRACK_PROCESSING,
    }

    data class Decision(
        val eligible: Boolean,
        val reason: Reason,
    )

    fun evaluate(
        tracks: List<Track>,
        config: ExportConfig,
        outputExtension: String = "mp4",
        textOverlayCount: Int = 0,
        imageOverlayCount: Int = 0,
        trackedObjectCount: Int = 0,
        globalTransitionCount: Int = 0,
    ): Decision {
        if (!outputExtension.equals("mp4", ignoreCase = true) || config.transparentBackground) {
            return Decision(false, Reason.NOT_MP4)
        }
        if (config.exportAudioOnly || config.exportStemsOnly || config.exportAsGif ||
            config.captureFrameOnly || config.exportAsContactSheet
        ) {
            return Decision(false, Reason.SPECIAL_EXPORT)
        }
        if (config.subtitleFormat != null || config.burnSubtitles || config.watermark != null ||
            config.timelineRange != null || config.chapters.isNotEmpty()
        ) {
            return Decision(false, Reason.SPECIAL_EXPORT)
        }
        if (config.audioCodec != AudioCodec.AAC) {
            return Decision(false, Reason.UNSUPPORTED_AUDIO_CODEC)
        }
        if (textOverlayCount > 0 || imageOverlayCount > 0 || trackedObjectCount > 0 ||
            globalTransitionCount > 0
        ) {
            return Decision(false, Reason.OVERLAYS_OR_AUTOMATION)
        }

        val clips = tracks.flatMap { it.clips }
        val visualTracks = tracks.filter { it.clips.isNotEmpty() }
        if (clips.size != 1 || visualTracks.size != 1 || visualTracks.single().type != TrackType.VIDEO) {
            return Decision(false, Reason.NOT_SINGLE_AV_SEQUENCE)
        }
        val track = visualTracks.single()
        val clip = clips.single()
        if (clip.timelineStartMs != 0L || clip.durationMs <= 0L || clip.isCompound ||
            clip.compoundClips.isNotEmpty()
        ) {
            return Decision(false, Reason.TIMELINE_NOT_CONTINUOUS)
        }
        if (track.pan != 0f || track.audioEffects.any { it.enabled } ||
            clip.audioEffects.any { it.enabled }
        ) {
            return Decision(false, Reason.OVERLAYS_OR_AUTOMATION)
        }
        // Media3 resume is only safe when the composition can be rebuilt byte-for-byte.
        // A single clip can still carry transforms, transitions, grades, masks, or
        // automation that change the generated sequence; never resume it as a plain
        // source item and silently lose those edits.
        if (
            track.timelineOffsetMs != 0L ||
            track.opacity != 1f ||
            track.blendMode != com.directorx.editor.model.BlendMode.NORMAL ||
            !track.isVisible ||
            track.isMuted ||
            track.volume != 1f ||
            clip.headTransition != null ||
            clip.tailTransition != null ||
            clip.opacity != 1f ||
            clip.rotation != 0f ||
            clip.scaleX != 1f ||
            clip.scaleY != 1f ||
            clip.flipHorizontal ||
            clip.flipVertical ||
            clip.positionX != 0f ||
            clip.positionY != 0f ||
            clip.anchorX != 0.5f ||
            clip.anchorY != 0.5f ||
            clip.fadeInMs != 0L ||
            clip.fadeOutMs != 0L ||
            clip.keyframes.isNotEmpty() ||
            clip.blendMode != com.directorx.editor.model.BlendMode.NORMAL ||
            clip.colorGrade != null ||
            clip.masks.isNotEmpty() ||
            clip.captions.isNotEmpty() ||
            clip.motionTrackingData != null ||
            clip.stabilizationData != null ||
            clip.audioSyncOffsetMs != 0L ||
            clip.volume != 1f
        ) {
            return Decision(false, Reason.CLIP_OR_TRACK_PROCESSING)
        }
        if (clip.speed != 1f || clip.speedCurve != null || clip.isReversed ||
            clip.effects.any { it.enabled && it.type in setOf(EffectType.SPEED, EffectType.REVERSE) }
        ) {
            return Decision(false, Reason.SPEED_CHANGE)
        }
        if (clip.effects.any { it.enabled }) {
            return Decision(false, Reason.CLIP_OR_TRACK_PROCESSING)
        }
        return Decision(true, Reason.ELIGIBLE)
    }
}
