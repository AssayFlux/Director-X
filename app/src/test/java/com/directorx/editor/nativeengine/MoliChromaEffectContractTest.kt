package com.directorx.editor.nativeengine

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MoliChromaEffectContractTest {
    @Test
    fun defaultDescriptorMatchesExistingClipEffectRendererContract() {
        val result = MoliChromaEffectContract.build(JSONObject())
        assertEquals("CHROMA", result.getString("worker"))
        assertEquals("CHROMA_KEY", result.getString("effect_type"))
        assertEquals("clip_effect_descriptor", result.getString("effect_scope"))
        assertEquals("EffectBuilder.CHROMA_KEY", result.getString("renderer"))
        assertFalse(result.getBoolean("rendered"))
        val params = result.getJSONObject("params")
        assertEquals(0.0, params.getDouble("keyR"), 0.0)
        assertEquals(1.0, params.getDouble("keyG"), 0.0)
        assertEquals(0.0, params.getDouble("keyB"), 0.0)
        assertEquals(0.4, params.getDouble("similarity"), 0.0)
        assertEquals(0.1, params.getDouble("smoothness"), 0.0)
        assertEquals(0.1, params.getDouble("spill"), 0.0)
    }

    @Test
    fun customKeyAndMatteControlsArePreserved() {
        val result = MoliChromaEffectContract.build(
            JSONObject().put("key_r", 0.2).put("key_g", 0.7).put("key_b", 0.3)
                .put("similarity", 0.65).put("smoothness", 0.2).put("spill", 0.8)
        )
        val params = result.getJSONObject("params")
        assertEquals(0.2, params.getDouble("keyR"), 0.0)
        assertEquals(0.7, params.getDouble("keyG"), 0.0)
        assertEquals(0.3, params.getDouble("keyB"), 0.0)
        assertEquals(0.65, params.getDouble("similarity"), 0.0)
        assertEquals(0.2, params.getDouble("smoothness"), 0.0)
        assertEquals(0.8, params.getDouble("spill"), 0.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSimilarityOutsideRendererRange() {
        MoliChromaEffectContract.build(JSONObject().put("similarity", 1.01))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNegativeSpillSuppression() {
        MoliChromaEffectContract.build(JSONObject().put("spill", -0.01))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSmoothnessAboveShaderRange() {
        MoliChromaEffectContract.build(JSONObject().put("smoothness", 0.51))
    }
}
