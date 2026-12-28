package com.directorx.editor.engine

import com.directorx.editor.model.EffectType
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewRenderPolicyTest {
    @Test
    fun transitionsAreIncludedInBothLivePreviewAndExport() {
        assertTrue(PreviewRenderPolicy.includesTransitions(previewMode = true))
        assertTrue(PreviewRenderPolicy.includesTransitions(previewMode = false))
    }

    @Test
    fun visualEffectsRemainIncludedInLivePreviewAndExport() {
        EffectType.values().forEach { effectType ->
            assertTrue(
                "Effect $effectType must remain represented in preview",
                PreviewRenderPolicy.includesEffect(effectType, previewMode = true),
            )
            assertTrue(
                "Effect $effectType must remain represented in export",
                PreviewRenderPolicy.includesEffect(effectType, previewMode = false),
            )
        }
    }
}

    @Test
    fun previewRasterIsBoundedAndPreservesProjectCanvasOrientation() {
        assertEquals(1_280 to 720, fitPreviewOutputDimensions(5_312, 2_988))
        assertEquals(404 to 720, fitPreviewOutputDimensions(1_080, 1_920))
        assertEquals(720 to 720, fitPreviewOutputDimensions(2_048, 2_048))
        assertEquals(1_280 to 320, fitPreviewOutputDimensions(8_192, 2_048))
        assertEquals(640 to 360, fitPreviewOutputDimensions(640, 360))
    }

    @Test
    fun previewRasterRejectsInvalidDimensions() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            fitPreviewOutputDimensions(0, 720)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            fitPreviewOutputDimensions(1_920, 1_080, maxWidth = 1, maxHeight = 720)
        }
    }
