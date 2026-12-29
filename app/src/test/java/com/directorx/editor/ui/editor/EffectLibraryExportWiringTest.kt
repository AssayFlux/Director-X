package com.directorx.editor.ui.editor

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EffectLibraryExportWiringTest {
    @Test
    fun exportActionUsesSavePickerAndWritesTheSelectedEffectPack() {
        val host = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorUtilityPanelHost.kt").readText()
        assertTrue(host.contains("val effectPackExportLauncher = rememberLauncherForActivityResult("))
        assertTrue(host.contains("ActivityResultContracts.CreateDocument(\"application/octet-stream\")"))
        assertTrue(host.contains("uri?.let(viewModel::exportClipEffectsToUri)"))
        assertTrue(host.contains("effectPackExportLauncher.launch(\"exported_effects.ncfx\")"))

        val viewModel = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorViewModel.kt").readText()
        assertTrue(viewModel.contains("fun exportClipEffectsToUri(destination: Uri)"))
        assertTrue(viewModel.contains("appContext.contentResolver.openOutputStream(destination, \"wt\")"))
        assertTrue(viewModel.contains("exportedFile.inputStream().use"))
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
