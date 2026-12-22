package com.directorx.editor

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PendingIncomingShareRecoveryContractTest {
    @Test
    fun activityPersistsUnresolvedIntentAndResolvedUrisAcrossRecreation() {
        val source = locate("app/src/main/java/com/directorx/editor/MainActivity.kt").readText()
        assertTrue(source.contains("outState.putParcelable(KEY_PENDING_INTENT, pendingIncomingIntent)"))
        assertTrue(source.contains("KEY_PENDING_MEDIA_URIS"))
        assertTrue(source.contains("KEY_PENDING_DOCUMENT_URIS"))
        assertTrue(source.contains("restorePendingLaunchState(savedInstanceState)"))
        assertTrue(source.contains("takePersistableUriPermission"))
    }

    @Test
    fun failedMediaImportRemainsPendingAndCanBeRetried() {
        val screen = locate("app/src/main/java/com/directorx/editor/ui/projects/ProjectListScreen.kt").readText()
        val effect = screen.substringAfter("LaunchedEffect(pendingImportItems, pendingImportId, pendingImportRetryToken)")
            .substringBefore("LaunchedEffect(pendingDocumentItems)")
        assertTrue(effect.contains("viewModel.createProjectFromImports"))
        assertTrue(effect.contains("if (succeeded) onPendingImportHandled() else onPendingImportFailed()"))
        assertTrue(screen.contains("onClick = onRetryPendingImport"))
        assertTrue(screen.contains("pendingImportRetryToken"))

        val viewModel = locate("app/src/main/java/com/directorx/editor/ui/projects/ProjectListViewModel.kt").readText()
        val import = viewModel.substringAfter("fun createProjectFromImports(")
            .substringBefore("private data class ImportedIncomingMedia")
        assertTrue(import.contains("var importSucceeded = false"))
        assertTrue(import.contains("onFinished(importSucceeded)"))
        assertTrue(import.contains("if (!importSucceeded)"))
    }

    @Test
    fun retryUsesStableProjectIdAndOpensAnAlreadyCommittedImport() {
        val viewModel = locate("app/src/main/java/com/directorx/editor/ui/projects/ProjectListViewModel.kt").readText()
        val import = viewModel.substringAfter("fun createProjectFromImports(")
            .substringBefore("private data class ImportedIncomingMedia")
        assertTrue(import.contains("val stableProjectId = idempotencyId"))
        assertTrue(import.contains("projectDao.getProject(id)"))
        assertTrue(import.contains("onCreated(alreadyCreated.id)"))
        assertTrue(import.contains("id = stableProjectId ?: UUID.randomUUID().toString()"))
        assertTrue(import.contains("onFinished(importSucceeded)"))
    }

    private fun locate(relativePath: String): File {
        var current = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        repeat(8) {
            val candidate = File(current, relativePath)
            if (candidate.isFile) return candidate
            current = current.parentFile ?: return@repeat
        }
        error("Could not locate $relativePath")
    }
}
