package com.directorx.editor.engine

import com.directorx.editor.model.EffectType
import org.junit.Assert.assertTrue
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
