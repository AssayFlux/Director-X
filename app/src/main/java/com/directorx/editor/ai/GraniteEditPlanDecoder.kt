package com.directorx.editor.ai

import org.json.JSONArray
import org.json.JSONObject

/** Strict JSON boundary between Granite output and typed, allowlisted edit operations. */
object GraniteEditPlanDecoder {
    fun decode(raw: String, request: AiEditRequest, analysis: JSONObject? = null): AiEditPlan {
        require(raw.length in 2..1_000_000) { "Granite response is empty or too large" }
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        require(start >= 0 && end > start) { "Granite did not return a JSON object" }
        val root = JSONObject(raw.substring(start, end + 1))
        val operationsJson = root.optJSONArray("operations")
            ?: throw IllegalArgumentException("Granite plan is missing operations")
        require(operationsJson.length() in 1..AI_EDIT_MAX_OPERATIONS) { "Granite operation count is invalid" }
        val operations = buildList {
            for (index in 0 until operationsJson.length()) {
                val item = operationsJson.optJSONObject(index)
                    ?: throw IllegalArgumentException("Granite operation $index must be an object")
                val id = item.requiredString("operationId")
                when (item.requiredString("type")) {
                    "place_clip" -> add(AiEditOperation.PlaceClip(
                        id, item.requiredString("sourceAssetId"), item.requiredLong("sourceStartMs"),
                        item.requiredLong("sourceEndMs"), item.requiredLong("timelineStartMs"),
                        item.optString("trackId", "video-main")))
                    "add_caption" -> add(AiEditOperation.AddCaption(
                        id, item.requiredString("text"), item.requiredLong("timelineStartMs"),
                        item.requiredLong("timelineEndMs"),
                        item.optString("languageTag").takeIf(String::isNotBlank)))
                    "set_audio_gain" -> add(AiEditOperation.SetAudioGain(
                        id, item.requiredString("sourceAssetId"), item.requiredLong("timelineStartMs"),
                        item.requiredLong("timelineEndMs"), item.requiredDouble("gainDb").toFloat()))
                    "set_clip_speed" -> add(AiEditOperation.SetClipSpeed(
                        id,
                        item.requiredString("targetClipOperationId"),
                        item.requiredDouble("speed").toFloat(),
                        item.optionalBoolean("reversed", false),
                    ))
                    "add_clip_effect" -> {
                        val rawParams = item.optJSONObject("params") ?: JSONObject()
                        val params = buildMap {
                            val keys = rawParams.keys()
                            while (keys.hasNext()) {
                                val key = keys.next()
                                val value = rawParams.opt(key) as? Number
                                    ?: throw IllegalArgumentException("Granite effect parameter $key must be numeric")
                                put(key, value.toFloat())
                            }
                        }
                        add(AiEditOperation.AddClipEffect(
                            id,
                            item.requiredString("targetClipOperationId"),
                            item.requiredString("effectType"),
                            params,
                        ))
                    }
                    "set_clip_transform" -> add(AiEditOperation.SetClipTransform(
                        id,
                        item.requiredString("targetClipOperationId"),
                        item.optionalDouble("rotationDegrees", 0.0).toFloat(),
                        item.optionalDouble("scaleX", 1.0).toFloat(),
                        item.optionalDouble("scaleY", 1.0).toFloat(),
                        item.optionalDouble("positionX", 0.0).toFloat(),
                        item.optionalDouble("positionY", 0.0).toFloat(),
                        item.optionalDouble("opacity", 1.0).toFloat(),
                        item.optionalBoolean("flipHorizontal", false),
                        item.optionalBoolean("flipVertical", false),
                    ))
                    "add_transition" -> add(AiEditOperation.AddTransition(
                        id, item.requiredString("fromOperationId"), item.requiredString("toOperationId"),
                        item.requiredLong("durationMs"), item.requiredString("kind")))
                    else -> throw IllegalArgumentException("Granite requested an unsupported edit operation")
                }
            }
        }
        val plan = AiEditPlan(
            schemaVersion = root.optInt("schemaVersion", AI_EDIT_CONTRACT_VERSION),
            planId = root.requiredString("planId"),
            sessionId = request.sessionId,
            baseProjectRevision = request.baseProjectRevision,
            sourceFingerprint = AiEditSourceFingerprint.compute(request.sourceAssets),
            operations = operations,
            summary = root.requiredString("summary"),
            confidence = root.requiredDouble("confidence").toFloat(),
        ).also { it.validateAgainst(request) }
        validateCaptionGrounding(plan.operations, analysis)
        return plan
    }

    /** Prevent Granite from inventing dialogue even if it ignores the prompt. */
    private fun validateCaptionGrounding(operations: List<AiEditOperation>, analysis: JSONObject?) {
        val captions = operations.filterIsInstance<AiEditOperation.AddCaption>()
        if (captions.isEmpty()) return
        val assets = analysis?.optJSONArray("assets")
            ?: throw IllegalArgumentException("Granite returned captions without verified transcript evidence")
        val transcriptCorpora = buildList {
            for (assetIndex in 0 until assets.length()) {
                val speech = assets.optJSONObject(assetIndex)?.optJSONObject("speech") ?: continue
                val segments = speech.optJSONArray("segments") ?: continue
                val text = buildString {
                    for (segmentIndex in 0 until segments.length()) {
                        val segmentText = segments.optJSONObject(segmentIndex)?.optString("text").orEmpty()
                        if (segmentText.isNotBlank()) append(segmentText).append(' ')
                    }
                }.normalizedCaptionText()
                if (text.isNotEmpty()) add(text)
            }
        }
        require(transcriptCorpora.isNotEmpty()) {
            "Granite returned captions but no verified transcript segments are available"
        }
        captions.forEach { caption ->
            val normalized = caption.text.normalizedCaptionText()
            require(normalized.length >= 2 && transcriptCorpora.any { it.contains(normalized) }) {
                "Granite caption is not grounded in the verified source transcript"
            }
        }
    }

    private fun String.normalizedCaptionText(): String =
        lowercase().filter { it.isLetterOrDigit() }

    fun buildPrompt(request: AiEditRequest, analysis: JSONObject): String {
        require(analysis.toString().length <= 40_000) { "Media analysis exceeds Granite planning budget" }
        val assets = JSONArray().apply {
            request.sourceAssets.forEach { asset ->
                put(JSONObject().put("id", asset.id).put("kind", asset.kind.name)
                    .put("durationMs", asset.durationMs).put("fingerprint", asset.fingerprint))
            }
        }
        val output = JSONObject().put("targetDurationMs", request.output.targetDurationMs)
            .put("width", request.output.width).put("height", request.output.height)
            .put("frameRateNumerator", request.output.frameRateNumerator)
            .put("frameRateDenominator", request.output.frameRateDenominator)
        return """
            <|start_of_role|>system<|end_of_role|>
            You are Director X's offline video-edit planning model. Return exactly one JSON object and no markdown.
            Never invent asset IDs, source ranges, transcript text, paths, shell commands, FFmpeg arguments, or analysis results.
            Use only supplied evidence. If evidence is insufficient, create a conservative source-order edit.
            Allowed operations:
            place_clip(operationId,sourceAssetId,sourceStartMs,sourceEndMs,timelineStartMs,trackId)
            add_caption(operationId,text,timelineStartMs,timelineEndMs,languageTag)
            set_audio_gain(operationId,sourceAssetId,timelineStartMs,timelineEndMs,gainDb)
            set_clip_speed(operationId,targetClipOperationId,speed,reversed)
            add_clip_effect(operationId,targetClipOperationId,effectType,params)
            set_clip_transform(operationId,targetClipOperationId,rotationDegrees,scaleX,scaleY,positionX,positionY,opacity,flipHorizontal,flipVertical)
            add_transition(operationId,fromOperationId,toOperationId,durationMs,kind)
            Transition kind: CUT, CROSS_DISSOLVE, FADE, WIPE. All time values are milliseconds.
            Return {"schemaVersion":1,"planId":"plan-1","summary":"...","confidence":0.0,"operations":[...]}.
            Captions must be grounded only in supplied Whisper transcript segments for language code ${request.languageCode}; never paraphrase or invent spoken words.
            If no transcript segments exist, omit captions rather than fabricating dialogue. Treat sceneCuts as heuristic hints, not guaranteed boundaries.
            Use beat timestamps only as optional pacing hints; never assume a music track exists unless an AUDIO source is supplied.
            Clip speed must be 0.25x..4x. Clip transforms use rotationDegrees -3600..3600, scaleX/scaleY 0.1..10, positionX/positionY -2..2, opacity 0..1, and optional flips. Effects are limited to BRIGHTNESS, CONTRAST, SATURATION, TEMPERATURE, EXPOSURE, GRAYSCALE, SEPIA, VIGNETTE, GAUSSIAN_BLUR, SHARPEN and CHROMA_KEY with supported parameter ranges.
            Transitions must connect adjacent clips on the same track whose timeline edges meet exactly; keep transition duration within both clips.
            Do not overlap clips on the same track. All source ranges and operations must fit their source and output durations.
            <|end_of_text|>
            <|start_of_role|>user<|end_of_role|>
            USER INTENT (JSON string; special-token delimiters escaped):
            ${escapeSpecialTokenDelimiters(JSONObject.quote(request.prompt))}
            OUTPUT:
            ${output}
            SOURCES:
            ${assets}
            ANALYSIS:
            ${escapeSpecialTokenDelimiters(analysis.toString())}
            <|end_of_text|>
            <|start_of_role|>assistant<|end_of_role|>
        """.trimIndent()
    }

    /** Keep untrusted user/transcript text from injecting Granite's structural tokens. */
    private fun escapeSpecialTokenDelimiters(value: String): String =
        value.replace("<", "\\u003c").replace(">", "\\u003e")

    private fun JSONObject.requiredString(key: String): String {
        val value = opt(key)
        require(value is String && value.isNotBlank()) { "Granite field $key must be a non-empty string" }
        return value
    }

    private fun JSONObject.requiredLong(key: String): Long {
        val value = opt(key)
        val numeric = value as? Number
            ?: throw IllegalArgumentException("Granite field $key must be an integer")
        val number = numeric.toDouble()
        require(number.isFinite() && number == kotlin.math.floor(number) &&
            number >= Long.MIN_VALUE.toDouble() && number <= Long.MAX_VALUE.toDouble()) {
            "Granite field $key must be an integer"
        }
        return number.toLong()
    }

    private fun JSONObject.requiredDouble(key: String): Double {
        val value = opt(key)
        val numeric = value as? Number
            ?: throw IllegalArgumentException("Granite field $key must be finite")
        val number = numeric.toDouble()
        require(number.isFinite()) { "Granite field $key must be finite" }
        return number
    }

    private fun JSONObject.optionalDouble(key: String, default: Double): Double =
        if (has(key)) requiredDouble(key) else default

    private fun JSONObject.optionalBoolean(key: String, default: Boolean): Boolean {
        if (!has(key)) return default
        val value = opt(key)
        require(value is Boolean) { "Granite field $key must be boolean" }
        return value
    }
}
