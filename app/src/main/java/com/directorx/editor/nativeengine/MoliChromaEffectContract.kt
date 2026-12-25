package com.directorx.editor.nativeengine

import org.json.JSONObject

/**
 * Stable JSON contract between MOLI's CHROMA worker and Director X's existing
 * EffectBuilder/Media3 clip-effect pipeline. This describes an effect; it does
 * not claim that a video has already been rendered.
 */
internal object MoliChromaEffectContract {
    fun build(inputs: JSONObject): JSONObject {
        fun bounded(key: String, default: Double, min: Double, max: Double): Double {
            val value = inputs.optDouble(key, default)
            require(value.isFinite() && value in min..max) {
                "CHROMA $key must be within $min..$max"
            }
            return value
        }

        val params = JSONObject()
            .put("keyR", bounded("key_r", 0.0, 0.0, 1.0))
            .put("keyG", bounded("key_g", 1.0, 0.0, 1.0))
            .put("keyB", bounded("key_b", 0.0, 0.0, 1.0))
            .put("similarity", bounded("similarity", 0.4, 0.0, 1.0))
            .put("smoothness", bounded("smoothness", 0.1, 0.0, 0.5))
            .put("spill", bounded("spill", 0.1, 0.0, 1.0))

        return JSONObject()
            .put("worker", "CHROMA")
            .put("effect_type", "CHROMA_KEY")
            .put("effect_scope", "clip_effect_descriptor")
            .put("renderer", "EffectBuilder.CHROMA_KEY")
            .put("rendered", false)
            .put("params", params)
    }
}
