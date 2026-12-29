package com.directorx.editor.ui.editor

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EffectLibraryImportWiringTest {
    @Test
    fun importActionOpensDocumentPickerAndRoutesSelectedUriToViewModel() {
        val host = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorUtilityPanelHost.kt").readText()
        assertTrue(host.contains("val effectPackImportLauncher = rememberLauncherForActivityResult("))
        assertTrue(host.contains("ActivityResultContracts.OpenDocument()"))
        assertTrue(host.contains("uri?.let(viewModel::importEffects)"))
        assertTrue(host.contains("effectPackImportLauncher.launch(arrayOf("))
        assertTrue(host.contains("\"application/json\""))
        assertTrue(host.contains("\"application/octet-stream\""))
    }

    @Test
    fun importActionRequiresASelectedClip() {
        val panel = locate("app/src/main/java/com/directorx/editor/ui/editor/EffectLibraryPanel.kt").readText()
        val importCard = panel.substringAfter("title = stringResource(R.string.panel_effect_library_import)")
            .substringBefore("modifier = Modifier.width(cardWidth)")
        assertTrue(importCard.contains("enabled = hasClipSelected"))
        assertTrue(importCard.contains("panel_effect_library_select_clip_hint"))
        val viewModel = locate("app/src/main/java/com/directorx/editor/ui/editor/EditorViewModel.kt").readText()
        assertTrue(viewModel.contains("val targetClipId = _state.value.selectedClipId"))
        assertTrue(viewModel.contains("current.selectedClipId != targetClipId || !targetStillExists"))
        assertTrue(viewModel.contains("audioEffects = clip.audioEffects + imported.audioEffects"))
        assertTrue(viewModel.contains("if (_state.value.selectedClipId == null)"))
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
