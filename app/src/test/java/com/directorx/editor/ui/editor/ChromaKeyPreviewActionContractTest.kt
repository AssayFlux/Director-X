package com.directorx.editor.ui.editor

import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class ChromaKeyPreviewActionContractTest {
    @Test
    fun unsupportedAlphaMattePreviewIsNotPresentedAsAnAction() {
        val panel = locate("app/src/main/java/com/directorx/editor/ui/editor/PipPresetsPanel.kt").readText()
        val host = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorClipAdjustmentPanelHost.kt").readText()
        assertFalse(panel.contains("onShowAlphaMatte"))
        assertFalse(panel.contains("panel_chroma_key_alpha_matte"))
        assertFalse(host.contains("onShowAlphaMatte"))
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
