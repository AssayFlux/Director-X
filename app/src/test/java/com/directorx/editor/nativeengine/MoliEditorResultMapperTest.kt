package com.directorx.editor.nativeengine

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.directorx.editor.model.EffectType

@RunWith(RobolectricTestRunner::class)
class MoliEditorResultMapperTest {
    @Test
    fun chromaKeyDescriptorMapsToPersistedEditorEffectWithShaderBounds() {
        val outputs = JSONObject()
            .put("worker", "CHROMA")
            .put("rendered", false)
            .put("effects", JSONArray().put(
                JSONObject()
                    .put("type", "CHROMA_KEY")
                    .put("params", JSONObject()
                        .put("keyR", 0.2)
                        .put("keyG", 1.4)
                        .put("keyB", -0.2)
                        .put("similarity", 2.0)
                        .put("smoothness", 0.8)
                        .put("spill", 1.2)
                    )
            ))

        val effect = MoliEditorResultMapper.chromaEffects(outputs).single()

        assertEquals(EffectType.CHROMA_KEY, effect.type)
        assertEquals(0.2f, effect.params.getValue("keyR"), 0.0001f)
        assertEquals(1f, effect.params.getValue("keyG"), 0.0001f)
        assertEquals(0f, effect.params.getValue("keyB"), 0.0001f)
        assertEquals(1f, effect.params.getValue("similarity"), 0.0001f)
        assertEquals(0.5f, effect.params.getValue("smoothness"), 0.0001f)
        assertEquals(1f, effect.params.getValue("spill"), 0.0001f)
    }

    @Test
    fun rejectsUnsupportedEffectsAndRenderedArtifacts() {
        val unsupported = JSONObject()
            .put("worker", "CHROMA")
            .put("rendered", false)
            .put("effects", JSONArray().put(
                JSONObject().put("type", "INVERT").put("params", JSONObject())
            ))
        assertThrows(IllegalArgumentException::class.java) {
            MoliEditorResultMapper.chromaEffects(unsupported)
        }

        val rendered = JSONObject().put("worker", "CHROMA").put("rendered", true)
        assertThrows(IllegalArgumentException::class.java) {
            MoliEditorResultMapper.chromaEffects(rendered)
        }
    }
}
