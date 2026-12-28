package com.directorx.editor.ai

import android.net.Uri
import com.directorx.editor.engine.ProjectDocumentApplicator
import com.directorx.editor.model.Clip
import com.directorx.editor.model.Project
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.coroutines.CancellationException
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AiEditPreviewValidatorTest {
    private fun clip(id: String, start: Long, end: Long, uri: String = "content://media/video/$id") =
        Clip(
            id = id,
            assetId = id,
            sourceUri = Uri.parse(uri),
            sourceDurationMs = end,
            timelineStartMs = start,
            trimStartMs = 0L,
            trimEndMs = end,
        )

    @Test
    fun continuousDecodedVideoWithoutSeparateAudioHasValidClipTiming() {
        val project = Project(id = "project-1", durationMs = 5_000L)
        val document = ProjectDocumentApplicator.fromTimelineExchange(
            project,
            listOf(Track(id = "video", type = TrackType.VIDEO, index = 0, clips = listOf(clip("v1", 0L, 5_000L)))),
        )

        val report = AiEditPreviewValidator.validate(document, { _, _ -> true }, { true })

        assertTrue(report.videoDecoded)
        assertTrue(report.audioDecoded)
        assertTrue(report.clipTimingValid)
        assertTrue(report.timelineCovered)
        assertTrue(report.isExportEligible)
    }

    @Test
    fun samplesBeginningMiddleAndFinalSourcePositionsForEachVideoClip() {
        val project = Project(id = "project-1", durationMs = 5_000L)
        val document = ProjectDocumentApplicator.fromTimelineExchange(
            project,
            listOf(Track(id = "video", type = TrackType.VIDEO, index = 0, clips = listOf(clip("v1", 0L, 5_000L)))),
        )
        val sampledTimesUs = linkedSetOf<Long>()

        val report = AiEditPreviewValidator.validate(
            document,
            { _, timeUs ->
                sampledTimesUs += timeUs
                timeUs != 2_500_000L
            },
            { true },
        )

        assertEquals(setOf(0L, 1_250_000L, 2_500_000L, 3_750_000L, 4_999_000L), sampledTimesUs)
        assertFalse(report.videoDecoded)
        assertFalse(report.isExportEligible)
    }

    @Test(expected = CancellationException::class)
    fun cancellationDuringFrameSamplingIsNotConvertedIntoAValidationFailure() {
        val project = Project(id = "project-1", durationMs = 5_000L)
        val document = ProjectDocumentApplicator.fromTimelineExchange(
            project,
            listOf(Track(id = "video", type = TrackType.VIDEO, index = 0, clips = listOf(clip("v1", 0L, 5_000L)))),
        )
        var checks = 0

        AiEditPreviewValidator.validate(
            document = document,
            probeVideoFrame = { _, _ -> true },
            probeAudioTrack = { true },
            checkActive = {
                checks++
                if (checks == 3) throw CancellationException("AI preview cancelled")
            },
        )
    }

    @Test(expected = CancellationException::class)
    fun cancellationDuringAudioDecodeIsNotConvertedIntoAValidationFailure() {
        val project = Project(id = "project-1", durationMs = 5_000L)
        val video = Track(
            id = "video",
            type = TrackType.VIDEO,
            index = 0,
            clips = listOf(clip("v1", 0L, 5_000L)),
        )
        val audio = Track(
            id = "audio",
            type = TrackType.AUDIO,
            index = 1,
            clips = listOf(clip("a1", 0L, 5_000L, "content://media/audio/a1")),
        )
        val document = ProjectDocumentApplicator.fromTimelineExchange(project, listOf(video, audio))

        AiEditPreviewValidator.validate(
            document = document,
            probeVideoFrame = { _, _ -> true },
            probeAudioTrack = { throw CancellationException("AI preview cancelled during audio decode") },
        )
    }

    @Test
    fun decoderFailureBlocksPreviewApprovalAndNamesMissingAsset() {
        val project = Project(id = "project-1", durationMs = 5_000L)
        val document = ProjectDocumentApplicator.fromTimelineExchange(
            project,
            listOf(Track(id = "video", type = TrackType.VIDEO, index = 0, clips = listOf(clip("missing-video", 0L, 5_000L)))),
        )

        val report = AiEditPreviewValidator.validate(document, { _, _ -> false }, { true })

        assertFalse(report.videoDecoded)
        assertFalse(report.isExportEligible)
        assertTrue("missing-video" in report.missingAssetIds)
    }

    @Test
    fun uncoveredTimelineAndUndecodableAudioBlockApproval() {
        val project = Project(id = "project-1", durationMs = 5_000L)
        val video = Track(
            id = "video",
            type = TrackType.VIDEO,
            index = 0,
            clips = listOf(clip("v1", 0L, 2_000L), clip("v2", 3_000L, 2_000L)),
        )
        val audio = Track(
            id = "audio",
            type = TrackType.AUDIO,
            index = 1,
            clips = listOf(clip("a1", 0L, 5_000L, "content://media/audio/a1")),
        )
        val document = ProjectDocumentApplicator.fromTimelineExchange(project, listOf(video, audio))

        val report = AiEditPreviewValidator.validate(document, { _, _ -> true }, { false })

        assertFalse(report.timelineCovered)
        // A timeline gap is a coverage problem, not malformed clip timing.
        assertTrue(report.clipTimingValid)
        assertFalse(report.audioDecoded)
        assertFalse(report.isExportEligible)
        assertTrue("a1" in report.missingAssetIds)
    }

    @Test
    fun clipExtendingPastProjectDurationBlocksApproval() {
        val project = Project(id = "project-1", durationMs = 5_000L)
        val document = ProjectDocumentApplicator.fromTimelineExchange(
            project,
            listOf(Track(id = "video", type = TrackType.VIDEO, index = 0, clips = listOf(clip("overrun", 0L, 6_000L)))),
        )

        val report = AiEditPreviewValidator.validate(document, { _, _ -> true }, { true })

        assertTrue(report.videoDecoded)
        assertFalse(report.clipTimingValid)
        assertFalse(report.isExportEligible)
    }
}
