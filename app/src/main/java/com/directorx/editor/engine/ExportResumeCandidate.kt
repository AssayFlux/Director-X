package com.directorx.editor.engine

import java.io.File

/**
 * The durable-history checks that must all pass before Media3 is allowed to
 * resume a partial MP4. Kept separate from UI/service orchestration so every
 * rejection boundary can be exercised without starting a codec.
 */
internal object ExportResumeCandidate {
    enum class Rejection {
        NONE,
        STATUS_NOT_RESUMABLE,
        PARTIAL_FILE_MISSING,
        COMPOSITION_UNSUPPORTED,
        PROJECT_CHANGED,
        CONFIGURATION_CHANGED,
        FILE_NOT_OWNED,
        PARTIAL_FILE_INVALID,
    }

    data class Decision(
        val eligible: Boolean,
        val rejection: Rejection,
    )

    fun evaluate(
        entry: ExportHistoryEntry,
        currentProjectId: String,
        currentProjectFingerprint: String,
        currentConfigFingerprint: String,
        composition: ExportResumePolicy.Decision?,
        partialFile: File?,
        isOwnedFile: (File) -> Boolean,
    ): Decision {
        if (!entry.status.keepsResumablePartial) {
            return Decision(false, Rejection.STATUS_NOT_RESUMABLE)
        }
        val file = partialFile ?: return Decision(false, Rejection.PARTIAL_FILE_MISSING)
        val recordedPath = entry.resumePartialPath
            ?.let { runCatching { File(it).canonicalFile }.getOrNull() }
            ?: return Decision(false, Rejection.PARTIAL_FILE_MISSING)
        val candidatePath = runCatching { file.canonicalFile }.getOrNull()
            ?: return Decision(false, Rejection.PARTIAL_FILE_INVALID)
        if (recordedPath != candidatePath) {
            return Decision(false, Rejection.PARTIAL_FILE_INVALID)
        }
        if (composition?.eligible != true) {
            return Decision(false, Rejection.COMPOSITION_UNSUPPORTED)
        }
        if (
            entry.projectId != currentProjectId ||
            entry.resumeProjectFingerprint != currentProjectFingerprint
        ) {
            return Decision(false, Rejection.PROJECT_CHANGED)
        }
        if (entry.resumeConfigFingerprint != currentConfigFingerprint) {
            return Decision(false, Rejection.CONFIGURATION_CHANGED)
        }
        if (!isOwnedFile(file)) {
            return Decision(false, Rejection.FILE_NOT_OWNED)
        }
        if (!file.isFile || file.length() <= 0L) {
            return Decision(false, Rejection.PARTIAL_FILE_INVALID)
        }
        return Decision(true, Rejection.NONE)
    }
}
