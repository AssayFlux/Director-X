package com.directorx.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingIncomingShareLifecycleContractTest {
    @Test
    fun activityPersistsBeforeAsyncWorkAndRestoresBeforeLaunchIntentReplayDecision() {
        val source = locate("app/src/main/java/com/directorx/editor/MainActivity.kt").readText()
        val restore = source.indexOf("pendingIncomingShareStore.load()")
        val launchDecision = source.indexOf("shouldProcessLaunchIntent(savedInstanceState, intent)")
        val save = source.indexOf("pendingIncomingShareStore.save(intent, shareId)")
        val async = source.indexOf("launchIncomingIntentWork {", save)
        assertTrue("durable record must load before launch-intent replay is decided", restore >= 0 && restore < launchDecision)
        assertTrue("share must be saved before provider parsing suspends", save >= 0 && async > save)
        val grant = source.indexOf("persistIncomingUriGrants(intent, incomingIntentUris(intent))")
        assertTrue("durable record must be committed before provider grants", grant > save)
        assertTrue("persistable URI grants must be attempted before asynchronous work", grant < async)
    }

    @Test
    fun pendingShareIsConsumedOnlyAfterMediaOrDocumentCommitOrExplicitDismissal() {
        val activity = locate("app/src/main/java/com/directorx/editor/MainActivity.kt").readText()
        val projects = locate("app/src/main/java/com/directorx/editor/ui/projects/ProjectListScreen.kt").readText()
        val viewModel = locate("app/src/main/java/com/directorx/editor/ui/projects/ProjectListViewModel.kt").readText()
        assertTrue(activity.contains("onPendingImportCommitted = {\n                                    consumeCurrentPendingShare()"))
        assertTrue(activity.contains("onPendingDocumentCommitted = {\n                                    consumeCurrentPendingShare()"))
        assertTrue(activity.contains("onPendingDocumentDismissed = {\n                                    pendingIncomingDocuments = emptyList()\n                                    consumeCurrentPendingShare()"))
        assertTrue(activity.contains("private fun consumeCurrentPendingShare()"))
        assertTrue(activity.contains("pendingIncomingShareStore.delete()"))
        assertTrue(activity.contains("showIncomingShareAlreadyPending()"))
        assertTrue(activity.contains("sameIncomingShare(intent, activeRecord.intent)"))
        assertTrue(activity.contains("handleIncomingMediaIntent(intent, activeIncomingShareRecordId)"))
        assertTrue(activity.contains("incoming_share_retry_hint"))
        assertTrue(projects.contains("onCommitted = onPendingImportCommitted"))
        assertTrue(projects.contains("onPendingDocumentCommitted"))
        val alreadyCreatedBlock = viewModel
            .substringAfter("if (alreadyCreated != null) {")
            .substringBefore("\n                }")
        val alreadyCreatedCallback = alreadyCreatedBlock.indexOf("onCreated(alreadyCreated.id)")
        val alreadyCommittedCallback = alreadyCreatedBlock.indexOf("onCommitted()")
        assertTrue(alreadyCreatedCallback >= 0)
        assertTrue(alreadyCommittedCallback > alreadyCreatedCallback)
        assertTrue(viewModel.contains("if (created) {"))
        assertTrue(viewModel.contains("onCreated(project.id)\n                    onCommitted()"))
    }

    @Test
    fun durableStoreUsesAtomicSyncAndBoundsUntrustedIntentPayload() {
        val source = locate("app/src/main/java/com/directorx/editor/PendingIncomingShareStore.kt").readText()
        assertTrue(source.contains("AtomicFile"))
        assertTrue(source.contains("stream.fd.sync()"))
        assertTrue(source.contains("file.finishWrite(stream)"))
        assertTrue(source.contains("MAX_RECORD_BYTES = 64 * 1024"))
        assertTrue(source.contains("MAX_URI_COUNT = 64"))
        assertTrue(source.contains("SUPPORTED_ACTIONS"))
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
