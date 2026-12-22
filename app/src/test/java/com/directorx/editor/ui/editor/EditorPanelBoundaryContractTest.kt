package com.directorx.editor.ui.editor

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EditorPanelBoundaryContractTest {
    @Test
    fun bottomSheetsAreConstrainedAndClippedToPreserveThePreviewViewport() {
        val source = locate("app/src/main/java/com/directorx/editor/ui/editor/BottomSheetSlot.kt").readText()
        assertTrue(source.contains("EditorPanelBoundaryPolicy.heightDp("))
        assertTrue(source.contains(".heightIn(max = sheetHeightDp.dp)"))
        assertTrue(source.contains(".clipToBounds()"))
        assertTrue(source.contains("editor-bottom-sheet-boundary"))
        assertTrue(source.contains("editor-bottom-sheet-resize-handle"))
        assertTrue(source.contains("detectDragGestures"))
        assertTrue(source.contains("rememberSaveable"))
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
