package com.directorx.editor.ui.editor

import com.directorx.editor.engine.AutoSaveState
import com.directorx.editor.engine.ProjectAutoSave
import com.directorx.editor.model.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AutoSaveRecoveryTest {

    @Test
    fun recoveryOpenFeedback_blocksWritesForFutureSchemaAndCorruptAutosaves() {
        val future = ProjectAutoSave.LoadOutcome.FutureSchema(
            fileVersion = AutoSaveState.FORMAT_VERSION + 1,
            supportedVersion = AutoSaveState.FORMAT_VERSION
        )
        val corrupt = ProjectAutoSave.LoadOutcome.Corrupt(IllegalStateException("bad json"))

        assertTrue(shouldBlockAutoSaveForRecoveryOutcome(future))
        assertTrue(shouldBlockAutoSaveForRecoveryOutcome(corrupt))
        assertEquals(ToastSeverity.Error, recoveryOpenFeedbackFor(future, expectedRecovery = false)?.severity)
        assertEquals(ToastSeverity.Error, recoveryOpenFeedbackFor(corrupt, expectedRecovery = false)?.severity)
    }

    @Test
    fun recoveryOpenFeedback_onlyShowsNotFoundForExpectedRecoveryOpen() {
        assertNull(recoveryOpenFeedbackFor(ProjectAutoSave.LoadOutcome.NotFound, expectedRecovery = false))

        val feedback = recoveryOpenFeedbackFor(
            ProjectAutoSave.LoadOutcome.NotFound,
            expectedRecovery = true
        )
        assertEquals(ToastSeverity.Warning, feedback?.severity)
        assertFalse(shouldBlockAutoSaveForRecoveryOutcome(ProjectAutoSave.LoadOutcome.NotFound))
    }

    @Test
    fun extractedEditorPolicies_keepDefaultsAndFeedbackDeterministic() {
        assertTrue(shouldShowEditingSuggestion("first-run", nowMs = 10L, snoozedUntilMs = emptyMap()))
        assertFalse(
            shouldShowEditingSuggestion(
                "first-run",
                nowMs = 10L,
                snoozedUntilMs = mapOf("first-run" to 11L)
            )
        )

        assertEquals(VideoCodec.HEVC, videoCodecForSetting("hevc"))
        assertEquals(VideoCodec.H264, videoCodecForSetting("unsupported"))

        val relinkParts = mediaRelinkOpenToast(
            missingCount = 2,
            unknownCount = 0,
            healthBlockingCount = 1,
            healthWarningCount = 0
        )
        assertEquals(listOf(2, 1), relinkParts.map { it.count })
    }

    @Test
    fun loadedAutosaves_haveNoBlockingRecoveryDialog() {
        val viewModel = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorViewModel.kt").readText()
        val utilityPanels = locate(
            "app/src/main/java/com/directorx/editor/ui/editor/EditorUtilityPanelHost.kt"
        ).readText()

        assertFalse(viewModel.contains("RECOVERY_DIALOG"))
        assertFalse(viewModel.contains("shouldShowRecoveryDialog"))
        assertFalse(utilityPanels.contains("recovery_title"))
    }

    @Test
    fun saveIndicatorReflectsCompletedPersistenceInsteadOfAStartupTimer() {
        val viewModel = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorViewModel.kt").readText()
        val autoSave = locate("app/src/main/java/com/directorx/editor/engine/ProjectAutoSave.kt").readText()

        assertTrue(autoSave.contains("onSaveResult(true, request.copy(writeDisposition = disposition))"))
        assertTrue(autoSave.contains("onSaveResult(false, request)"))
        assertTrue(viewModel.contains("onSaveResult = { succeeded, request ->"))
        assertTrue(viewModel.contains("savedStateTracker.saveSucceeded(attempt, currentProjectFingerprint())"))
        assertFalse(viewModel.contains("delay(500)\n                    showSaveIndicator"))
    }

    private fun locate(relativePath: String): File {
        return listOf(File(relativePath), File("../$relativePath"))
            .firstOrNull(File::exists)
            ?: error("$relativePath not found")
    }
}
