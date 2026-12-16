package com.directorx.editor.ui.projects

import com.directorx.editor.model.AspectRatio
import com.directorx.editor.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectTemplateSelectionContractTest {
    @Test
    fun allTenBuiltInTemplatesHaveStableUniqueIdentities() {
        assertEquals(10, projectTemplates.size)
        assertEquals(10, projectTemplates.map { it.id }.toSet().size)
        assertTrue(projectTemplates.all { it.id.isNotBlank() })
    }

    @Test
    fun formatTemplatesKeepTheirOwnCanvasAndTrackPresets() {
        val byId = projectTemplates.associateBy { it.id }

        assertEquals(AspectRatio.RATIO_9_16, byId.getValue("short_tiktok").aspectRatio)
        assertEquals(AspectRatio.RATIO_9_16, byId.getValue("short_reel").aspectRatio)
        assertEquals(AspectRatio.RATIO_21_9, byId.getValue("cinematic").aspectRatio)
        assertEquals(AspectRatio.RATIO_1_1, byId.getValue("square_social").aspectRatio)
        assertEquals(AspectRatio.CUSTOM, byId.getValue("custom_canvas").aspectRatio)

        assertEquals(
            listOf(TrackType.VIDEO, TrackType.VIDEO, TrackType.AUDIO, TrackType.TEXT),
            byId.getValue("vlog").tracks
        )
        assertEquals(
            listOf(TrackType.VIDEO, TrackType.OVERLAY, TrackType.AUDIO, TrackType.TEXT),
            byId.getValue("tutorial").tracks
        )
        assertNotEquals(byId.getValue("short_tiktok").tracks, byId.getValue("short_reel").tracks)
    }

    @Test
    fun eachBuildCardPassesTheCardItRendersToTheSelectionCallback() {
        // The LazyVerticalGrid is keyed by template.id and captures the current
        // item in its click closure. This guards against regressions where every
        // Build action accidentally forwards one shared/first template.
        val source = ProjectTemplateSheetSource.read()
        assertTrue(source.contains("items(projectTemplates, key = { it.id })"))
        assertTrue(source.contains("onClick = { templateName -> onTemplateSelected(template, templateName) }"))
    }
}
