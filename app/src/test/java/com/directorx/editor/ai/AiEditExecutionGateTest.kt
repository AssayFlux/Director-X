package com.directorx.editor.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEditExecutionGateTest {
    private val request = AiEditRequest(
        sessionId = "session-1", projectId = "project-1", baseProjectRevision = "revision-1",
        prompt = "Create a cinematic edit",
        sourceAssets = listOf(AiEditSourceAsset(
            "video-1", "sha256:video-1", "content://media/video/1",
            AiEditAssetKind.VIDEO, 20_000L,
        )),
        output = AiEditOutputSpec(10_000L, 1920, 1080),
    )
    private val plan = AiEditPlan(
        planId = "plan-1", sessionId = request.sessionId,
        baseProjectRevision = request.baseProjectRevision,
        sourceFingerprint = AiEditSourceFingerprint.compute(request.sourceAssets),
        operations = listOf(AiEditOperation.PlaceClip("place-1", "video-1", 0L, 8_000L, 0L)),
        summary = "Select the strongest opening shot", confidence = 0.9f,
    )
    private val capability = AiEditCapabilityDescriptor("ai-edit.compose", setOf("granite"), 1L, 1L, true)

    private fun snapshot(revision: String = "revision-1", assets: List<AiEditSourceAsset> = request.sourceAssets) =
        AiEditProjectSnapshot(request.projectId, revision, assets)

    @Test fun validPlanIsAdmittedAndAppliedAtomically() {
        var applied = 0
        var released = 0
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader { snapshot() },
            madam = AiEditResourceAdmission { AiEditResourceLease { released++ } },
            moli = MoliAiEditMutationPort { token, expectedRevision ->
                assertEquals("plan-1", token.plan.planId)
                assertEquals("revision-1", expectedRevision)
                applied++
                "revision-2"
            },
        )
        assertEquals(AiEditExecutionResult.Applied("revision-2"), gate.execute(request, plan, capability))
        assertEquals(1, applied)
        assertEquals(1, released)
    }

    @Test fun staleRevisionNeverReachesMoli() {
        var applied = false
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader { snapshot("revision-2") },
            madam = AiEditResourceAdmission { AiEditResourceLease {} },
            moli = MoliAiEditMutationPort { _, _ -> applied = true; "revision-3" },
        )
        assertTrue(gate.execute(request, plan, capability) is AiEditExecutionResult.Rejected)
        assertFalse(applied)
    }

    @Test fun changedSourceMediaNeverReachesMoli() {
        var applied = false
        val changed = request.sourceAssets.map { it.copy(fingerprint = "sha256:changed") }
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader { snapshot(assets = changed) },
            madam = AiEditResourceAdmission { AiEditResourceLease {} },
            moli = MoliAiEditMutationPort { _, _ -> applied = true; "revision-2" },
        )
        assertTrue(gate.execute(request, plan, capability) is AiEditExecutionResult.Rejected)
        assertFalse(applied)
    }

    @Test fun madamDenialNeverReachesMoli() {
        var applied = false
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader { snapshot() },
            madam = AiEditResourceAdmission { null },
            moli = MoliAiEditMutationPort { _, _ -> applied = true; "revision-2" },
        )
        assertTrue(gate.execute(request, plan, capability) is AiEditExecutionResult.Rejected)
        assertFalse(applied)
    }

    @Test fun revisionRaceAfterAdmissionNeverReachesMoli() {
        var reads = 0
        var applied = false
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader {
                reads++
                snapshot(if (reads == 1) "revision-1" else "revision-2")
            },
            madam = AiEditResourceAdmission { AiEditResourceLease {} },
            moli = MoliAiEditMutationPort { _, _ -> applied = true; "revision-3" },
        )
        assertTrue(gate.execute(request, plan, capability) is AiEditExecutionResult.Rejected)
        assertFalse(applied)
    }

    @Test fun invalidPlanNeverRequestsMadamResourcesOrReachesMoli() {
        var admissionRequested = false
        var applied = false
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader { snapshot() },
            madam = AiEditResourceAdmission { admissionRequested = true; AiEditResourceLease {} },
            moli = MoliAiEditMutationPort { _, _ -> applied = true; "revision-2" },
        )
        val invalid = plan.copy(sourceFingerprint = "sha256:wrong-source")
        assertTrue(gate.execute(request, invalid, capability) is AiEditExecutionResult.Rejected)
        assertFalse(admissionRequested)
        assertFalse(applied)
    }

    @Test fun sourceMediaChangedAfterAdmissionNeverReachesMoliAndReleasesLease() {
        var reads = 0
        var applied = false
        var released = false
        val changed = request.sourceAssets.map { it.copy(fingerprint = "sha256:changed") }
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader {
                reads++
                snapshot(assets = if (reads == 1) request.sourceAssets else changed)
            },
            madam = AiEditResourceAdmission { AiEditResourceLease { released = true } },
            moli = MoliAiEditMutationPort { _, _ -> applied = true; "revision-2" },
        )
        assertTrue(gate.execute(request, plan, capability) is AiEditExecutionResult.Rejected)
        assertFalse(applied)
        assertTrue(released)
    }

    @Test fun nonOfflineRequestNeverRequestsMadamResourcesOrReachesMoli() {
        var admissionRequested = false
        var applied = false
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader { snapshot() },
            madam = AiEditResourceAdmission { admissionRequested = true; AiEditResourceLease {} },
            moli = MoliAiEditMutationPort { _, _ -> applied = true; "revision-2" },
        )
        assertTrue(gate.execute(request.copy(offlineRequired = false), plan, capability) is AiEditExecutionResult.Rejected)
        assertFalse(admissionRequested)
        assertFalse(applied)
    }

    @Test fun moliFailureStillReleasesMadamLease() {
        var released = false
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader { snapshot() },
            madam = AiEditResourceAdmission { AiEditResourceLease { released = true } },
            moli = MoliAiEditMutationPort { _, _ -> error("transaction failed") },
        )
        assertTrue(gate.execute(request, plan, capability) is AiEditExecutionResult.Rejected)
        assertTrue(released)
    }

    @Test fun successfulCommitRemainsAppliedWhenLeaseCleanupFails() {
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader { snapshot() },
            madam = AiEditResourceAdmission {
                AiEditResourceLease { error("native lease cleanup failed") }
            },
            moli = MoliAiEditMutationPort { _, _ -> "revision-2" },
        )
        val result = gate.execute(request, plan, capability)
        assertTrue(result is AiEditExecutionResult.Applied)
        assertEquals("revision-2", (result as AiEditExecutionResult.Applied).newProjectRevision)
        assertEquals("native lease cleanup failed", result.resourceReleaseWarning)
    }

    @Test fun invalidMoliRevisionIsNotReportedAsSuccessful() {
        val gate = AiEditExecutionGate(
            projectReader = AiEditProjectReader { snapshot() },
            madam = AiEditResourceAdmission { AiEditResourceLease {} },
            moli = MoliAiEditMutationPort { _, _ -> "revision-1" },
        )
        assertTrue(gate.execute(request, plan, capability) is AiEditExecutionResult.Rejected)
    }
}
