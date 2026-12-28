package com.directorx.editor.ai

import kotlinx.coroutines.CancellationException

/**
 * Current authoritative project state. The reader must derive this from the
 * active ProjectDocument/editor store, not from AI-generated content.
 */
data class AiEditProjectSnapshot(
    val projectId: String,
    val revision: String,
    val sourceAssets: List<AiEditSourceAsset>,
) {
    fun validate(request: AiEditRequest) {
        require(projectId == request.projectId) { "AI edit request targets another project" }
        require(revision == request.baseProjectRevision) { "Project revision is stale" }
        require(AiEditSourceFingerprint.compute(sourceAssets) ==
            AiEditSourceFingerprint.compute(request.sourceAssets)) {
            "Project source media changed while AI editing was in progress"
        }
    }
}

fun interface AiEditProjectReader {
    fun read(request: AiEditRequest): AiEditProjectSnapshot
}

/** MADAM must return a lease only after its live resource admission succeeds. */
fun interface AiEditResourceAdmission {
    fun acquire(capability: AiEditCapabilityDescriptor): AiEditResourceLease?
}

fun interface AiEditResourceLease : AutoCloseable {
    override fun close()
}

/**
 * MOLI's implementation must accept only validated tokens and commit all
 * operations atomically against expectedProjectRevision. No raw LLM output,
 * command strings, or arbitrary filesystem paths cross this boundary.
 */
fun interface MoliAiEditMutationPort {
    fun applyAtomically(
        validatedPlan: ValidatedAiEditPlan,
        expectedProjectRevision: String,
    ): String
}

sealed interface AiEditExecutionResult {
    data class Applied(
        val newProjectRevision: String,
        val resourceReleaseWarning: String? = null,
    ) : AiEditExecutionResult
    data class Rejected(val reason: String) : AiEditExecutionResult
}

/**
 * Phase-1 orchestration seam: authoritative project/source validation, typed
 * plan validation, MADAM admission, a final stale-state check, then MOLI.
 */
class AiEditExecutionGate(
    private val projectReader: AiEditProjectReader,
    private val madam: AiEditResourceAdmission,
    private val moli: MoliAiEditMutationPort,
) {
    fun execute(
        request: AiEditRequest,
        plan: AiEditPlan,
        capability: AiEditCapabilityDescriptor,
    ): AiEditExecutionResult {
        val initial = try {
            request.validate()
            capability.validate()
            projectReader.read(request).also { it.validate(request) }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            return AiEditExecutionResult.Rejected(error.message ?: "Project or request validation failed")
        }

        val validated = try {
            AiEditPlanValidationGate.validateForMutation(request, plan, initial.revision)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            return AiEditExecutionResult.Rejected(error.message ?: "AI plan validation failed")
        }

        val lease = try {
            madam.acquire(capability)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            return AiEditExecutionResult.Rejected(error.message ?: "MADAM resource admission failed")
        } ?: return AiEditExecutionResult.Rejected("MADAM denied the requested resource reservation")

        // Always release MADAM admission, including when a fatal Error (for
        // example, an allocation failure) escapes the worker. Cancellation is
        // propagated, but the finally block still returns the resource lease.
        var releaseError: Throwable? = null
        val executionResult = try {
            // Re-read after resource admission to prevent applying against a
            // project or media set that changed while resources were acquired.
            val latest = projectReader.read(request)
            latest.validate(request)
            require(latest.revision == initial.revision) {
                "Project revision changed before the AI plan could be applied"
            }
            val latestValidated = AiEditPlanValidationGate.validateForMutation(
                request, plan, latest.revision,
            )
            val committedRevision = moli.applyAtomically(latestValidated, latest.revision)
            require(committedRevision.isNotBlank() && committedRevision != latest.revision) {
                "MOLI returned an invalid or unchanged committed project revision"
            }
            AiEditExecutionResult.Applied(committedRevision)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            AiEditExecutionResult.Rejected(error.message ?: "MOLI rejected the AI edit transaction")
        } finally {
            releaseError = runCatching { lease.close() }.exceptionOrNull()
        }

        // A lease cleanup failure must never escape after a successful atomic
        // commit: doing so would make the caller believe the edit failed even
        // though the project has already changed.
        return when (executionResult) {
            is AiEditExecutionResult.Applied -> executionResult.copy(
                resourceReleaseWarning = releaseError?.message ?: releaseError?.javaClass?.simpleName,
            )
            is AiEditExecutionResult.Rejected -> if (releaseError == null) {
                executionResult
            } else {
                executionResult.copy(
                    reason = "${executionResult.reason}; resource lease release failed: " +
                        (releaseError.message ?: releaseError.javaClass.simpleName),
                )
            }
        }
    }
}
