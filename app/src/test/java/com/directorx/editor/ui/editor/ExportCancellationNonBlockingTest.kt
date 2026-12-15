package com.directorx.editor.ui.editor

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.directorx.editor.engine.ExportFailureCause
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
        val port = Proxy.newProxyInstance(
            VideoExportPort::class.java.classLoader,
            arrayOf(VideoExportPort::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "cancelExport" -> {
                    enteredTermination.countDown()
                    check(releaseTermination.await(5, TimeUnit.SECONDS))
                    null
                }
                "getExportFailureCause" -> MutableStateFlow<ExportFailureCause?>(null)
                "isReverseRenderAvailable" -> false
                else -> null
            }
        } as VideoExportPort
        val state = MutableStateFlow(EditorState())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val context = ApplicationProvider.getApplicationContext<Context>()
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

        try {
            val startedAt = System.nanoTime()
            delegate.cancelExport()
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)

            assertTrue("UI cancellation must return without waiting for Transformer.cancel()", elapsedMs < 500L)
            assertTrue("IO teardown should start asynchronously", enteredTermination.await(2, TimeUnit.SECONDS))
            assertEquals(ExportState.CANCELLED, state.value.exportState)
        } finally {
            releaseTermination.countDown()
            scope.cancel()
        }
    }
}
