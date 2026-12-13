package com.directorx.editor.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ChromaKeyDefaultsTest {
    @Test
    fun defaultEffectContainsGreenKeyAndAllAdjustableParameters() {
        assertEquals(
            mapOf(
                "similarity" to 0.4f,
                "smoothness" to 0.1f,
                "spill" to 0.1f,
                "keyR" to 0f,
                "keyG" to 1f,
                "keyB" to 0f,
            ),
            EffectType.defaultParams(EffectType.CHROMA_KEY),
        )
    }
}
