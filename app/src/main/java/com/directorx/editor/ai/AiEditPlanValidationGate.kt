package com.directorx.editor.ai

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest

/**
 * Stable identity for the exact local source set used to create a plan.
 * Sorting by asset ID makes the digest independent of picker/order changes.
 */
object AiEditSourceFingerprint {
    fun compute(assets: List<AiEditSourceAsset>): String {
        require(assets.isNotEmpty()) { "At least one source asset is required" }
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeInt(AI_EDIT_CONTRACT_VERSION)
            assets.sortedBy { it.id }.forEach { asset ->
                output.writeUTF(asset.id)
                output.writeUTF(asset.kind.name)
                output.writeUTF(asset.uri)
                output.writeLong(asset.durationMs)
                output.writeUTF(asset.fingerprint)
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())
        return "sha256:" + digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}

/**
 * Capability token proving that request, source set, operations and project
 * revision passed the Phase 1 validation boundary. Mutation APIs should accept
 * this token rather than raw model output.
 */
data class ValidatedAiEditPlan internal constructor(
    val request: AiEditRequest,
    val plan: AiEditPlan,
)

data class ValidatedAiEditPatch internal constructor(
    val request: AiEditRequest,
    val patch: AiEditPatch,
)

/**
 * The last deterministic gate before a caller is allowed to hand an AI plan to
 * a project mutation transaction. It deliberately does not mutate projects,
 * invoke FFmpeg, or execute model-produced commands.
 */
object AiEditPlanValidationGate {
    fun validateForMutation(
        request: AiEditRequest,
        plan: AiEditPlan,
        currentProjectRevision: String,
    ): ValidatedAiEditPlan {
        request.validate()
        require(currentProjectRevision == request.baseProjectRevision) {
            "Project changed while AI editing was in progress; regenerate against the latest revision"
        }
        plan.validateAgainst(request)
        require(plan.sourceFingerprint == AiEditSourceFingerprint.compute(request.sourceAssets)) {
            "Plan source fingerprint does not match the selected local media"
        }
        return ValidatedAiEditPlan(request, plan)
    }

    fun validatePatchForMutation(
        request: AiEditRequest,
        patch: AiEditPatch,
        currentProjectRevision: String,
    ): ValidatedAiEditPatch {
        request.validate()
        require(currentProjectRevision == request.baseProjectRevision) {
            "Project changed while AI revision was in progress; regenerate against the latest revision"
        }
        require(patch.sessionId == request.sessionId) { "Patch belongs to another AI edit session" }
        patch.validateFor(currentProjectRevision)
        // Reuse the complete operation validator so patches cannot introduce a
        // weaker validation path than first-pass plans.
        val patchPlan = AiEditPlan(
            planId = patch.patchId,
            sessionId = patch.sessionId,
            baseProjectRevision = patch.baseProjectRevision,
            sourceFingerprint = AiEditSourceFingerprint.compute(request.sourceAssets),
            operations = patch.operations,
            summary = "Validated revision patch",
            confidence = 1f,
        )
        patchPlan.validateAgainst(request)
        return ValidatedAiEditPatch(request, patch)
    }
}
