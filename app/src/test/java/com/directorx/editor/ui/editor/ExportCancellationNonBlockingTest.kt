package com.directorx.editor.ui.editor

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.directorx.editor.engine.ExportFailureCause
import com.directorx.editor.engine.ExportState
import com.directorx.editor.model.ExportConfig
import java.io.File
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith

@RunWith(RobolectricTestRunner::class)
class ExportCancellationNonBlockingTest {
    @Test
    fun editorCancellationReturnsWhileTransformerTerminationIsStillBlocked() {
        val enteredTermination = CountDownLatch(1)
        val releaseTermination = CountDownLatch(1)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ownedDir = File(context.cacheDir, "directorx-resume-cancel-test").apply { mkdirs() }
        val outputFile = File(ownedDir, "resumed-output.partial").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val sourcePartial = File(ownedDir, "source-partial.mp4").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val port = Proxy.newProxyInstance(
            VideoExportPort::class.java.classLoader,
            arrayOf(VideoExportPort::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "cancelExport" -> {
                    enteredTermination.countDown()
                    check(releaseTermination.await(5, TimeUnit.SECONDS))
                    outputFile
                }
                "getExportFailureCause" -> MutableStateFlow<ExportFailureCause?>(null)
                "isReverseRenderAvailable" -> false
                else -> null
            }
        } as VideoExportPort
        val state = MutableStateFlow(EditorState())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val delegate = ExportDelegate(
            stateFlow = state,
            videoEngine = port,
            appContext = context,
            scope = scope,
            showToast = {},
            pauseIfPlaying = {},
            dismissedPanelState = { it },
            showExportSheet = {},
        )

        val session = ActiveResumeSession(
            outputFile = outputFile,
            eligible = true,
            config = ExportConfig(),
            projectFingerprint = "project-fingerprint",
            configFingerprint = "config-fingerprint",
            sourcePartialFile = sourcePartial,
        )
        ExportDelegate::class.java.getDeclaredField("activeResumeSession").apply {
            isAccessible = true
            set(delegate, session)
        }

        try {
            val startedAt = System.nanoTime()
            delegate.cancelExport()
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)

            assertTrue("UI cancellation must return without waiting for Transformer.cancel()", elapsedMs < 500L)
            assertTrue("IO teardown should start asynchronously", enteredTermination.await(2, TimeUnit.SECONDS))
            assertEquals(ExportState.CANCELLED, state.value.exportState)
            assertTrue("writer-owned output must remain while Transformer termination is blocked", outputFile.exists())
            assertTrue("source partial must not be deleted while Transformer termination is blocked", sourcePartial.exists())

            releaseTermination.countDown()
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
            while (sourcePartial.exists() && System.nanoTime() < deadline) {
                Thread.sleep(10L)
            }
            assertTrue("completed output must remain as the resumable partial", outputFile.exists())
            assertTrue("superseded source partial is removed only after termination completes", !sourcePartial.exists())
        } finally {
            releaseTermination.countDown()
            scope.cancel()
            ownedDir.deleteRecursively()
        }
    }
}
