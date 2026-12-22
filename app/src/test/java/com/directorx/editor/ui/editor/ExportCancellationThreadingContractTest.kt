package com.directorx.editor.ui.editor

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExportCancellationThreadingContractTest {
    @Test
    fun editorCancellationDispatchesTransformerTeardownToIo() {
        val source = locate("app/src/main/java/com/directorx/editor/ui/editor/ExportDelegate.kt").readText()
        val method = source.substringAfter("fun cancelExport()")
            .substringBefore("private suspend fun awaitExportSettled")
        assertTrue(method.contains("scope.launch(Dispatchers.IO)"))
        assertTrue(method.indexOf("scope.launch(Dispatchers.IO)") < method.indexOf("videoEngine.cancelExport"))
        assertTrue(method.contains("videoJobToCancel?.cancel()"))
        assertTrue(method.contains("settleResumePartial"))
    }

    @Test
    fun serviceCancellationAndTimeoutDispatchBlockingTeardownToIo() {
        val source = locate("app/src/main/java/com/directorx/editor/engine/ExportService.kt").readText()
        val startCommand = source.substringAfter("override fun onStartCommand")
            .substringBefore("latestOutputPath")
        assertTrue(startCommand.contains("serviceScope.launch(Dispatchers.IO)"))
        assertTrue(startCommand.indexOf("serviceScope.launch(Dispatchers.IO)") < startCommand.indexOf("videoEngine.cancelExport()"))

        val timeout = source.substringAfter("private fun handleForegroundServiceTimeout")
            .substringBefore("private fun startObservingExport")
        assertTrue(timeout.contains("serviceScope.launch(Dispatchers.IO)"))
        assertTrue(timeout.indexOf("serviceScope.launch(Dispatchers.IO)") < timeout.indexOf("videoEngine.failExportDueToForegroundServiceTimeout"))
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
