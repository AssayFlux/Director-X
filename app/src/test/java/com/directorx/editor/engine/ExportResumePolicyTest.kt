package com.directorx.editor.engine

import android.net.FakeUri
import com.directorx.editor.model.Clip
import com.directorx.editor.model.Effect
import com.directorx.editor.model.EffectType
import com.directorx.editor.model.ExportConfig
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import com.directorx.editor.model.Transition
import com.directorx.editor.model.TransitionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportResumePolicyTest {
    @Test
    fun acceptsOneGapFreeEmbeddedAvClip() {
        val decision = ExportResumePolicy.evaluate(
            tracks = listOf(track(clip = clip())),
            config = ExportConfig(),
        )

        assertTrue(decision.eligible)
        assertEquals(ExportResumePolicy.Reason.ELIGIBLE, decision.reason)
    }

    @Test
    fun rejectsGapsAndAdditionalSequences() {
        val gap = ExportResumePolicy.evaluate(
            tracks = listOf(track(clip = clip(timelineStartMs = 100L))),
            config = ExportConfig(),
        )
        val secondSequence = ExportResumePolicy.evaluate(
            tracks = listOf(
                track(clip = clip()),
                Track(type = TrackType.AUDIO, index = 1, clips = listOf(clip(id = "audio"))),
            ),
            config = ExportConfig(),
        )

        assertEquals(ExportResumePolicy.Reason.TIMELINE_NOT_CONTINUOUS, gap.reason)
        assertEquals(ExportResumePolicy.Reason.NOT_SINGLE_AV_SEQUENCE, secondSequence.reason)
    }

    @Test
    fun rejectsNonMp4SpecialAndSpeedChangingExports() {
        val webm = ExportResumePolicy.evaluate(
            tracks = listOf(track(clip())),
            config = ExportConfig(transparentBackground = true),
            outputExtension = "webm",
        )
        val speed = ExportResumePolicy.evaluate(
            tracks = listOf(track(clip(speed = 2f))),
            config = ExportConfig(),
        )
        val speedEffect = ExportResumePolicy.evaluate(
            tracks = listOf(
                track(
                    clip = clip(
                        effects = listOf(Effect(type = EffectType.SPEED, enabled = true)),
                    )
                )
            ),
            config = ExportConfig(),
        )

        assertEquals(ExportResumePolicy.Reason.NOT_MP4, webm.reason)
        assertEquals(ExportResumePolicy.Reason.SPEED_CHANGE, speed.reason)
        assertEquals(ExportResumePolicy.Reason.SPEED_CHANGE, speedEffect.reason)
    }

    @Test
    fun rejectsSingleClipCompositionsWithTransitionsTransformsOrAutomation() {
        val transition = ExportResumePolicy.evaluate(
            tracks = listOf(track(clip().copy(
                headTransition = Transition(type = TransitionType.DISSOLVE, durationMs = 250L),
            ))),
            config = ExportConfig(),
        )
        val transform = ExportResumePolicy.evaluate(
            tracks = listOf(track(clip().copy(rotation = 90f))),
            config = ExportConfig(),
        )
        val keyframed = ExportResumePolicy.evaluate(
            tracks = listOf(track(clip().copy(fadeInMs = 500L))),
            config = ExportConfig(),
        )
        val offsetTrack = ExportResumePolicy.evaluate(
            tracks = listOf(track(clip()).copy(timelineOffsetMs = 100L)),
            config = ExportConfig(),
        )
        val enabledEffect = ExportResumePolicy.evaluate(
            tracks = listOf(
                track(clip().copy(
                    effects = listOf(Effect(type = EffectType.BRIGHTNESS, enabled = true))
                ))
            ),
            config = ExportConfig(),
        )
        val effectKeyframes = ExportResumePolicy.evaluate(
            tracks = listOf(
                track(clip().copy(
                    effects = listOf(
                        Effect(
                            type = EffectType.BRIGHTNESS,
                            enabled = true,
                            keyframes = listOf(
                                com.directorx.editor.model.EffectKeyframe(100L, "value", 0.5f)
                            ),
                        )
                    )
                ))
            ),
            config = ExportConfig(),
        )

        assertEquals(ExportResumePolicy.Reason.CLIP_OR_TRACK_PROCESSING, transition.reason)
        assertEquals(ExportResumePolicy.Reason.CLIP_OR_TRACK_PROCESSING, transform.reason)
        assertEquals(ExportResumePolicy.Reason.CLIP_OR_TRACK_PROCESSING, keyframed.reason)
        assertEquals(ExportResumePolicy.Reason.CLIP_OR_TRACK_PROCESSING, offsetTrack.reason)
        assertEquals(ExportResumePolicy.Reason.CLIP_OR_TRACK_PROCESSING, enabledEffect.reason)
        assertEquals(ExportResumePolicy.Reason.CLIP_OR_TRACK_PROCESSING, effectKeyframes.reason)
    }

    private fun track(clip: Clip) = Track(type = TrackType.VIDEO, index = 0, clips = listOf(clip))

    private fun clip(
        id: String = "video",
        timelineStartMs: Long = 0L,
        speed: Float = 1f,
        effects: List<Effect> = emptyList(),
    ) = Clip(
        id = id,
        sourceUri = FakeUri,
        sourceDurationMs = 10_000L,
        timelineStartMs = timelineStartMs,
        trimEndMs = 10_000L,
        speed = speed,
        effects = effects,
    )
}
