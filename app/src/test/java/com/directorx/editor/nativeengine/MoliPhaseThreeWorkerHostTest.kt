package com.directorx.editor.nativeengine

import com.directorx.editor.ai.ColorCorrection
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoliPhaseThreeWorkerHostTest {
    @Test
    fun chromaMapsAutoCorrectionToMedia3EffectDescriptors() {
        val result = chromaWorkerResult(
            ColorCorrection(
                brightness = 0.12f,
                contrast = 1.2f,
                saturation = 1.3f,
                temperature = -0.2f,
                confidence = 0.9f,
            )
        )
        assertEquals("CHROMA", result.getString("worker"))
        assertEquals("Media3 EffectBuilder", result.getString("renderer"))
        assertFalse(result.getBoolean("rendered"))
        assertEquals("clip_effect_descriptors", result.getString("effect_scope"))
        val effects: JSONArray = result.getJSONArray("effects")
        assertEquals(4, effects.length())
        assertEquals("BRIGHTNESS", effects.getJSONObject(0).getString("type"))
        assertEquals(0.12, effects.getJSONObject(0).getJSONObject("params").getDouble("value"), 0.0001)
        assertEquals("CONTRAST", effects.getJSONObject(1).getString("type"))
        assertEquals("SATURATION", effects.getJSONObject(2).getString("type"))
        assertEquals("TEMPERATURE", effects.getJSONObject(3).getString("type"))
    }

    @Test
    fun chromaOmitsNoOpEffects() {
        val result = chromaWorkerResult(ColorCorrection(confidence = 0.95f))
        assertFalse(result.getBoolean("changed"))
        assertEquals(0, result.getJSONArray("effects").length())
    }

    @Test(expected = IllegalArgumentException::class)
    fun chromaRejectsLowConfidenceAnalysis() {
        chromaWorkerResult(ColorCorrection(confidence = 0.09f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun chromaRejectsNonFiniteConfidence() {
        chromaWorkerResult(ColorCorrection(confidence = Float.NaN))
    }

    @Test
    fun chromaClampsUntrustedEffectValuesToRendererRanges() {
        val result = chromaWorkerResult(
            ColorCorrection(
                brightness = 8f,
                contrast = 9f,
                saturation = -2f,
                temperature = -9f,
                confidence = 1f,
            )
        )
        val effects = result.getJSONArray("effects")
        assertTrue(effects.getJSONObject(0).getJSONObject("params").getDouble("value") <= 0.5)
        assertTrue(effects.getJSONObject(1).getJSONObject("params").getDouble("value") <= 2.5)
        assertTrue(effects.getJSONObject(2).getJSONObject("params").getDouble("value") >= 0.5)
        assertTrue(effects.getJSONObject(3).getJSONObject("params").getDouble("value") >= -1.0)
    }
}
