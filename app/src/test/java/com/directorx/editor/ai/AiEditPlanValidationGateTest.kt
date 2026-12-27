package com.directorx.editor.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEditPlanValidationGateTest {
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

    private fun plan() = AiEditPlan(
        planId = "plan-1",
        sessionId = request.sessionId,
        baseProjectRevision = request.baseProjectRevision,
        sourceFingerprint = AiEditSourceFingerprint.compute(request.sourceAssets),
        operations = listOf(
            AiEditOperation.PlaceClip("place-1", "video-1", 1_000L, 8_000L, 0L),
            AiEditOperation.SetAudioGain("gain-1", "audio-1", 0L, 30_000L, -6f),
        ),
        summary = "A short cinematic montage with background audio",
        confidence = 0.85f,
    )

    @Test fun `source fingerprint is stable across input ordering`() {
        assertEquals(
            AiEditSourceFingerprint.compute(request.sourceAssets),
            AiEditSourceFingerprint.compute(request.sourceAssets.reversed()),
        )
    }

    @Test fun `source fingerprint changes when media identity changes`() {
        val changed = request.sourceAssets.map {
            if (it.id == "video-1") it.copy(fingerprint = "sha256:changed") else it
        }
        assertNotEquals(
            AiEditSourceFingerprint.compute(request.sourceAssets),
            AiEditSourceFingerprint.compute(changed),
        )
    }

    @Test fun `first pass returns validated mutation token`() {
        val validated = AiEditPlanValidationGate.validateForMutation(request, plan(), "revision-7")
        assertEquals("plan-1", validated.plan.planId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `first pass rejects stale current project revision`() {
        AiEditPlanValidationGate.validateForMutation(request, plan(), "revision-8")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `first pass rejects a plan for a different source set`() {
        AiEditPlanValidationGate.validateForMutation(
            request,
            plan().copy(sourceFingerprint = "sha256:wrong-source"),
            "revision-7",
        )
    }

    @Test fun `revision patch uses the same operation validation path`() {
        val patch = AiEditPatch(
            patchId = "patch-1",
            sessionId = request.sessionId,
            baseProjectRevision = request.baseProjectRevision,
            operations = listOf(AiEditOperation.AddCaption("caption-1", "Hello", 0L, 2_000L)),
        )
        val validated = AiEditPlanValidationGate.validatePatchForMutation(request, patch, "revision-7")
        assertTrue(validated.patch.operations.single() is AiEditOperation.AddCaption)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `revision patch rejects operation with invalid timeline range`() {
        val patch = AiEditPatch(
            patchId = "patch-2",
            sessionId = request.sessionId,
            baseProjectRevision = request.baseProjectRevision,
            operations = listOf(AiEditOperation.AddCaption("caption-2", "Hello", 0L, 40_000L)),
        )
        AiEditPlanValidationGate.validatePatchForMutation(request, patch, "revision-7")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `revision patch rejects another session`() {
        val patch = AiEditPatch(
            patchId = "patch-3",
            sessionId = "other-session",
            baseProjectRevision = request.baseProjectRevision,
            operations = listOf(AiEditOperation.AddCaption("caption-3", "Hello", 0L, 2_000L)),
        )
        AiEditPlanValidationGate.validatePatchForMutation(request, patch, "revision-7")
    }
}
