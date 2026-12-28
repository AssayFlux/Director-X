package com.directorx.editor.ui.editor

import com.directorx.editor.engine.ExportState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportSheetStateTest {

    @Test
    fun openingExportSheetReplacesOtherPanelsAndResetsTransientExportState() {
        val initial = EditorState()
            .copyPanel { panel ->
                panel.copy(panels = panel.panels.open(PanelId.MEDIA_PICKER))
            }
            .copyExport { export ->
                export.copy(
                    state = ExportState.ERROR,
                    progress = 0.65f,
                    errorMessage = "Previous export failed",
                    warningMessage = "Previous warning",
                )
            }

        val opened = initial.openExportSheet(defaultDisclosure = true)

        assertEquals(setOf(PanelId.EXPORT_SHEET), opened.panels.openPanels)
        assertEquals(ExportState.IDLE, opened.exportState)
        assertEquals(0f, opened.exportProgress, 0f)
        assertEquals(null, opened.exportErrorMessage)
        assertEquals(null, opened.exportWarningMessage)
        assertTrue(opened.exportConfig.discloseAiUse)
        assertTrue(opened.exportConfig.writeAiUseSidecar)
    }

    @Test
    fun openingExportSheetWithoutDisclosureDefaultPreservesSidecarPreference() {
        val initial = EditorState().copyExport { export ->
            export.copy(
                config = export.config.copy(
                    discloseAiUse = true,
                    writeAiUseSidecar = false,
                )
            )
        }

        val opened = initial.openExportSheet(defaultDisclosure = false)

        assertEquals(setOf(PanelId.EXPORT_SHEET), opened.panels.openPanels)
        assertFalse(opened.exportConfig.discloseAiUse)
        assertFalse(opened.exportConfig.writeAiUseSidecar)
    }
}
