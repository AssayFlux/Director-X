package com.directorx.editor.nativeengine

import com.directorx.editor.ai.ColorCorrection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MoliPhaseThreeWorkerContractTest {
    @Test
    fun chromaReturnsOnlyMeaningfulExistingEditorEffects() {
        val result = chromaWorkerResult(
            ColorCorrection(
                brightness = 0.12f,
                contrast = 1.3f,
                saturation = 1.1f,
                temperature = -0.2f,
                confidence = 0.9f,
            )
        )

        assertEquals("CHROMA", result.getString("worker"))
        assertEquals("five_frame_rgb_histogram", result.getString("analysis"))
        assertEquals("clip_effect_descriptors", result.getString("effect_scope"))
        assertEquals("Media3 EffectBuilder", result.getString("renderer"))
        assertFalse(result.getBoolean("rendered"))
        assertTrue(result.getBoolean("changed"))

        val effects = result.getJSONArray("effects")
        assertEquals(4, effects.length())
        assertEquals("BRIGHTNESS", effects.getJSONObject(0).getString("type"))
        assertEquals(0.12, effects.getJSONObject(0).getJSONObject("params").getDouble("value"), 1e-5)
        assertEquals("CONTRAST", effects.getJSONObject(1).getString("type"))
        assertEquals("SATURATION", effects.getJSONObject(2).getString("type"))
        assertEquals("TEMPERATURE", effects.getJSONObject(3).getString("type"))
    }

    @Test
    fun chromaReportsNoChangeForNeutralAnalysis() {
        val result = chromaWorkerResult(ColorCorrection(confidence = 0.8f))

        assertFalse(result.getBoolean("changed"))
        assertEquals(0, result.getJSONArray("effects").length())
    }

    @Test(expected = IllegalArgumentException::class)
    fun chromaRejectsUnreliableAnalysis() {
        chromaWorkerResult(ColorCorrection(confidence = 0.05f))
    }

    @Test
    fun chromaClampsOutOfRangeParametersToEffectBuilderContract() {
        val result = chromaWorkerResult(
            ColorCorrection(
                brightness = 8f,
                contrast = -3f,
                saturation = Float.NaN,
                temperature = -9f,
                confidence = 1f,
            )
        )
        val effects = result.getJSONArray("effects")
        assertEquals(3, effects.length())
        assertEquals(0.5, effects.getJSONObject(0).getJSONObject("params").getDouble("value"), 1e-5)
        assertEquals(0.5, effects.getJSONObject(1).getJSONObject("params").getDouble("value"), 1e-5)
        assertEquals(-1.0, effects.getJSONObject(2).getJSONObject("params").getDouble("value"), 1e-5)
    }
}
