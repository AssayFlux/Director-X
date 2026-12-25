package com.directorx.editor.ui.editor

import android.net.Uri
import com.directorx.editor.model.Clip
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
class MoliWaveMixPlannerTest {
    private fun clip(
        startMs: Long = 0L,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 5_000L,
        volume: Float = 1f,
        sourceDurationMs: Long = 5_000L,
    ) = Clip(
        sourceUri = Uri.parse("content://media/audio/1"),
        sourceDurationMs = sourceDurationMs,
        timelineStartMs = startMs,
        trimStartMs = trimStartMs,
        trimEndMs = trimEndMs,
        volume = volume,
    )

    @Test
    fun `plans audible clips with timeline offsets and gain`() {
        val tracks = listOf(
            Track(type = TrackType.AUDIO, index = 0, clips = listOf(clip(startMs = 2_000L)), volume = 0.5f),
            Track(type = TrackType.AUDIO, index = 1, clips = listOf(clip(startMs = 5_000L))),
        )
        val plan = MoliWaveMixPlanner.plan(tracks)
        assertTrue(plan.isAvailable)
        assertEquals(2, plan.inputs.size)
        assertEquals(0L, plan.inputs[0].offsetMs)
        assertEquals(3_000L, plan.inputs[1].offsetMs)
        assertEquals(-6.0206, plan.inputs[0].gainDb, 0.01)
    }

    @Test
    fun `honors mute and solo routing`() {
        val audible = Track(type = TrackType.AUDIO, index = 0, clips = listOf(clip()))
        val muted = Track(type = TrackType.AUDIO, index = 1, clips = listOf(clip()), isMuted = true)
        val solo = Track(type = TrackType.AUDIO, index = 2, clips = listOf(clip()), isSolo = true)
        val plan = MoliWaveMixPlanner.plan(listOf(audible, muted, solo))
        assertTrue(plan.isAvailable)
        assertEquals(1, plan.inputs.size)
        assertEquals(solo.clips.single().sourceUri, plan.inputs.single().uri)
    }

    @Test
    fun `refuses trimmed or processed clips instead of silently changing timing`() {
        val trimmed = Track(type = TrackType.AUDIO, index = 0, clips = listOf(
            clip(trimStartMs = 100L)
        ))
        val plan = MoliWaveMixPlanner.plan(listOf(trimmed))
        assertFalse(plan.isAvailable)
        assertEquals(MoliWaveMixPlan.Reason.UNSUPPORTED_TIMELINE_FEATURES, plan.unavailableReason)
    }

    @Test
    fun `refuses a bounce larger than the PCM output cap before decoding`() {
        val longClip = clip(trimEndMs = 800_000L, sourceDurationMs = 800_000L)
        val plan = MoliWaveMixPlanner.plan(listOf(
            Track(type = TrackType.AUDIO, index = 0, clips = listOf(longClip))
        ))
        assertFalse(plan.isAvailable)
        assertEquals(MoliWaveMixPlan.Reason.OUTPUT_TOO_LONG, plan.unavailableReason)
    }
    @Test
    fun `refuses non SAF and non file source URIs`() {
        val invalid = clip().copy(sourceUri = Uri.parse("https://example.com/audio.wav"))
        val plan = MoliWaveMixPlanner.plan(listOf(
            Track(type = TrackType.AUDIO, index = 0, clips = listOf(invalid))
        ))
        assertFalse(plan.isAvailable)
        assertEquals(MoliWaveMixPlan.Reason.UNSUPPORTED_TIMELINE_FEATURES, plan.unavailableReason)
    }
    @Test
    fun `refuses aggregate decoded staging above 512 MiB`() {
        val clips = (0 until 10).map { clip(sourceDurationMs = 300_000L, trimEndMs = 300_000L) }
        val plan = MoliWaveMixPlanner.plan(listOf(
            Track(type = TrackType.AUDIO, index = 0, clips = clips)
        ))
        assertFalse(plan.isAvailable)
        assertEquals(MoliWaveMixPlan.Reason.STAGING_TOO_LARGE, plan.unavailableReason)
    }
    @Test
    fun `refuses more than sixteen clips`() {
        val track = Track(type = TrackType.AUDIO, index = 0, clips = (0..16).map { clip(startMs = it * 5_000L) })
        assertEquals(MoliWaveMixPlan.Reason.TOO_MANY_CLIPS, MoliWaveMixPlanner.plan(listOf(track)).unavailableReason)
    }
}
