package com.directorx.editor.nativeengine

import com.directorx.editor.model.Effect
import com.directorx.editor.model.EffectType
import org.json.JSONObject

/**
 * Converts MOLI CHROMA's non-destructive result contract into the editor's
 * persisted Effect model. Unknown effect types/parameters fail closed so a
 * worker response can never inject an unsupported render operation.
 */
internal object MoliEditorResultMapper {
    private val supportedChromaEffects = setOf(
        EffectType.BRIGHTNESS,
        EffectType.CONTRAST,
        EffectType.SATURATION,
        EffectType.TEMPERATURE,
        EffectType.CHROMA_KEY,
    )

    fun chromaEffects(outputs: JSONObject): List<Effect> {
        require(outputs.optString("worker") == "CHROMA") {
            "Expected a MOLI CHROMA result"
        }
        require(!outputs.optBoolean("rendered", false)) {
            "CHROMA descriptors must be applied by the editor, not re-imported as rendered media"
        }
        val descriptors = outputs.optJSONArray("effects") ?: return emptyList()
        require(descriptors.length() <= supportedChromaEffects.size) {
            "CHROMA returned too many effect descriptors"
        }
        return buildList {
            for (index in 0 until descriptors.length()) {
                val descriptor = descriptors.optJSONObject(index)
                    ?: throw IllegalArgumentException("CHROMA effect descriptor $index is not an object")
                val typeName = descriptor.optString("type")
                val type = runCatching { EffectType.valueOf(typeName) }.getOrNull()
                    ?: throw IllegalArgumentException("CHROMA returned an unknown effect type: $typeName")
                require(type in supportedChromaEffects) {
                    "CHROMA is not allowed to create ${type.name} effects"
                }
                val supplied = descriptor.optJSONObject("params")
                    ?: throw IllegalArgumentException("CHROMA ${type.name} descriptor is missing params")
                val defaults = EffectType.defaultParams(type)
                val ranges = EffectType.paramRangesForType(type)
                val params = defaults.toMutableMap()
                val keys = supplied.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    require(key in defaults) { "CHROMA ${type.name} supplied unsupported parameter $key" }
                    val raw = supplied.optDouble(key, Double.NaN)
                    require(raw.isFinite()) { "CHROMA ${type.name} parameter $key must be finite" }
                    val value = raw.toFloat()
                    val range = ranges[key]
                    params[key] = if (range != null) value.coerceIn(range.min, range.max) else value
                }
                add(Effect(type = type, params = params))
            }
        }
    }
}
