package com.directorx.editor.nativeengine

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class MoliPhaseThreeWorkerHostTest {
    @Test
    fun chromaDefaultsMatchEditorChromaKeyDefaults() {
        val params = MoliPhaseThreeWorkerHost.buildChromaParams(JSONObject())
        assertEquals(0.0, params.getDouble("keyR"), 0.0)
        assertEquals(1.0, params.getDouble("keyG"), 0.0)
        assertEquals(0.0, params.getDouble("keyB"), 0.0)
        assertEquals(0.4, params.getDouble("similarity"), 0.0)
        assertEquals(0.1, params.getDouble("smoothness"), 0.0)
        assertEquals(0.1, params.getDouble("spill"), 0.0)
    }

    @Test
    fun chromaParametersAreMappedToEffectBuilderNames() {
        val params = MoliPhaseThreeWorkerHost.buildChromaParams(
            JSONObject().put("key_r", 0.12).put("key_g", 0.82).put("key_b", 0.24)
                .put("similarity", 0.63).put("smoothness", 0.2).put("spill", 0.45)
        )
        assertEquals(0.12, params.getDouble("keyR"), 0.0)
        assertEquals(0.82, params.getDouble("keyG"), 0.0)
        assertEquals(0.24, params.getDouble("keyB"), 0.0)
        assertEquals(0.63, params.getDouble("similarity"), 0.0)
        assertEquals(0.2, params.getDouble("smoothness"), 0.0)
        assertEquals(0.45, params.getDouble("spill"), 0.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun chromaRejectsOutOfRangeSimilarity() {
        MoliPhaseThreeWorkerHost.buildChromaParams(JSONObject().put("similarity", 1.01))
    }

    @Test(expected = IllegalArgumentException::class)
    fun chromaRejectsOutOfRangeSpill() {
        MoliPhaseThreeWorkerHost.buildChromaParams(JSONObject().put("spill", -0.01))
    }

    @Test(expected = IllegalArgumentException::class)
    fun chromaRejectsOutOfRangeSmoothness() {
        MoliPhaseThreeWorkerHost.buildChromaParams(JSONObject().put("smoothness", 0.51))
    }
}
