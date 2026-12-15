package com.directorx.editor.engine

import com.directorx.editor.model.ExportConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ExportResumeCandidateTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun entry(
        status: ExportHistoryStatus = ExportHistoryStatus.INTERRUPTED,
        projectId: String = "project-a",
        projectFingerprint: String = "project-fingerprint",
        configFingerprint: String = exportConfigFingerprint(ExportConfig()),
    ) = ExportHistoryEntry(
        id = "history-1",
        projectId = projectId,
        projectName = "Project",
        status = status,
        startedAtEpochMs = 1L,
        finishedAtEpochMs = 2L,
        elapsedMs = 1L,
        outputPath = null,
        outputName = null,
        outputBytes = null,
        codecLabel = "H.264",
        resolutionLabel = "1080p",
        frameRate = 30,
        timelineDurationMs = 1_000L,
        resumePartialPath = null,
        resumeProjectFingerprint = projectFingerprint,
        resumeConfigFingerprint = configFingerprint,
    )

    private fun eligibleComposition() = ExportResumePolicy.Decision(
        eligible = true,
        reason = ExportResumePolicy.Reason.ELIGIBLE,
    )

    private fun evaluate(
        history: ExportHistoryEntry = entry(),
        file: File? = temp.newFile("partial.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) },
        composition: ExportResumePolicy.Decision? = eligibleComposition(),
        projectId: String = "project-a",
        projectFingerprint: String = "project-fingerprint",
        configFingerprint: String = exportConfigFingerprint(ExportConfig()),
        owned: (File) -> Boolean = { it.canonicalFile.parentFile == temp.root.canonicalFile },
    ) = ExportResumeCandidate.evaluate(
        entry = history,
        currentProjectId = projectId,
        currentProjectFingerprint = projectFingerprint,
        currentConfigFingerprint = configFingerprint,
        composition = composition,
        partialFile = file,
        isOwnedFile = owned,
    )

    @Test
    fun acceptsOnlyMatchingOwnedNonEmptyPartialAndSupportedComposition() {
        val result = evaluate()
        assertTrue(result.eligible)
        assertEquals(ExportResumeCandidate.Rejection.NONE, result.rejection)
    }

    @Test
    fun rejectsCompletedOrBlockedHistoryRows() {
        val completed = evaluate(history = entry(status = ExportHistoryStatus.COMPLETE))
        val blocked = evaluate(history = entry(status = ExportHistoryStatus.BLOCKED))
        assertFalse(completed.eligible)
        assertEquals(ExportResumeCandidate.Rejection.STATUS_NOT_RESUMABLE, completed.rejection)
        assertFalse(blocked.eligible)
        assertEquals(ExportResumeCandidate.Rejection.STATUS_NOT_RESUMABLE, blocked.rejection)
    }

    @Test
    fun rejectsMissingOrUnsupportedPartial() {
        val missing = evaluate(file = null)
        val unsupported = evaluate(
            composition = ExportResumePolicy.Decision(
                eligible = false,
                reason = ExportResumePolicy.Reason.CLIP_OR_TRACK_PROCESSING,
            )
        )
        assertEquals(ExportResumeCandidate.Rejection.PARTIAL_FILE_MISSING, missing.rejection)
        assertEquals(ExportResumeCandidate.Rejection.COMPOSITION_UNSUPPORTED, unsupported.rejection)
    }

    @Test
    fun rejectsProjectAndConfigurationDriftIndependently() {
        val project = evaluate(projectFingerprint = "new-project-fingerprint")
        val config = evaluate(configFingerprint = "new-config-fingerprint")
        assertEquals(ExportResumeCandidate.Rejection.PROJECT_CHANGED, project.rejection)
        assertEquals(ExportResumeCandidate.Rejection.CONFIGURATION_CHANGED, config.rejection)
    }

    @Test
    fun rejectsUnownedAndEmptyPartialFiles() {
        val unowned = evaluate(owned = { false })
        val emptyFile = temp.newFile("empty.mp4")
        val empty = evaluate(file = emptyFile)
        assertEquals(ExportResumeCandidate.Rejection.FILE_NOT_OWNED, unowned.rejection)
        assertEquals(ExportResumeCandidate.Rejection.PARTIAL_FILE_INVALID, empty.rejection)
    }
}
