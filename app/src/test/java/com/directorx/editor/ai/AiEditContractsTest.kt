package com.directorx.editor.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEditContractsTest {
    private val request = AiEditRequest(
        sessionId = "session-1",
        projectId = "project-1",
        baseProjectRevision = "revision-7",
        prompt = "Create a cinematic 30-second travel montage",
        sourceAssets = listOf(
            AiEditSourceAsset("video-1", "sha256:video1", "content://media/video/1", AiEditAssetKind.VIDEO, 20_000L),
            AiEditSourceAsset("audio-1", "sha256:audio1", "content://media/audio/1", AiEditAssetKind.AUDIO, 60_000L),
        ),
        output = AiEditOutputSpec(30_000L, 1920, 1080),
    )

    @Test fun `request accepts local media`() {
        request.validate()
        assertTrue(request.offlineRequired)
    }

    @Test fun `request accepts explicit multilingual transcription language`() {
        request.copy(languageCode = "es").validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects malformed transcription language`() {
        request.copy(languageCode = "ES-419").validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects non-offline execution`() {
        request.copy(offlineRequired = false).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects remote URIs`() {
        request.copy(sourceAssets = listOf(request.sourceAssets.first().copy(uri = "https://example.invalid/video"))).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects malformed local URI`() {
        request.copy(sourceAssets = listOf(request.sourceAssets.first().copy(uri = "content:///video/1"))).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects incomplete local URI`() {
        request.copy(sourceAssets = listOf(request.sourceAssets.first().copy(uri = "file://"))).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects file URI authority`() {
        request.copy(sourceAssets = listOf(request.sourceAssets.first().copy(uri = "file://localhost/video.mp4"))).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects file URI traversal segments`() {
        request.copy(sourceAssets = listOf(request.sourceAssets.first().copy(uri = "file:///storage/../private/video.mp4"))).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects content URI without media path`() {
        request.copy(sourceAssets = listOf(request.sourceAssets.first().copy(uri = "content://media"))).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects odd output dimensions`() {
        request.copy(output = request.output.copy(width = 1919)).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects unsupported output aspect ratio`() {
        request.copy(output = request.output.copy(width = 8192, height = 2)).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun `request rejects duplicate asset IDs`() {
        request.copy(sourceAssets = request.sourceAssets + request.sourceAssets.first()).validate()
    }

    @Test fun `plan validates known media and ranges`() {
        validPlan().validateAgainst(request)
        assertEquals(2, validPlan().operations.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `plan rejects source range beyond media duration`() {
        validPlan().copy(operations = listOf(
            AiEditOperation.PlaceClip("place-1", "video-1", 0L, 25_000L, 0L)
        )).validateAgainst(request)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `plan rejects stale project revision`() {
        validPlan().copy(baseProjectRevision = "revision-6").validateAgainst(request)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `plan rejects audio operation on video source`() {
        validPlan().copy(operations = listOf(
            AiEditOperation.SetAudioGain("gain-1", "video-1", 0L, 10_000L, -3f)
        )).validateAgainst(request)
    }

    @Test fun `patch checks base revision before application`() {
        val patch = AiEditPatch(
            patchId = "patch-1",
            sessionId = "session-1",
            baseProjectRevision = "revision-7",
            operations = listOf(AiEditOperation.AddCaption("caption-1", "Hello", 0L, 2_000L)),
        )
        patch.validateFor("revision-7")
        assertFalse(runCatching { patch.validateFor("revision-8") }.isSuccess)
    }

    @Test fun `preview requires all validation gates before export`() {
        val valid = AiEditPreviewValidation(true, true, true, true, 30_000L)
        assertTrue(valid.isExportEligible)
        assertFalse(valid.copy(clipTimingValid = false).isExportEligible)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `capability rejects negative resource estimates`() {
        AiEditCapabilityDescriptor("vision.scene-analysis", setOf("siglip2"), -1L, 0L, true).validate()
    }

    private fun validPlan() = AiEditPlan(
        planId = "plan-1",
        sessionId = request.sessionId,
        baseProjectRevision = request.baseProjectRevision,
        sourceFingerprint = "sha256:source-set",
        operations = listOf(
            AiEditOperation.PlaceClip("place-1", "video-1", 1_000L, 8_000L, 0L),
            AiEditOperation.SetAudioGain("gain-1", "audio-1", 0L, 30_000L, -6f),
        ),
        summary = "A short cinematic montage with background audio",
        confidence = 0.85f,
    )
}
