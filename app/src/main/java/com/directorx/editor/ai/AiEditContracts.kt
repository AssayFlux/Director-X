package com.directorx.editor.ai

/** Versioned declarative contracts for autonomous offline editing. These types never execute commands or mutate projects. */
const val AI_EDIT_CONTRACT_VERSION = 1
const val AI_EDIT_MAX_SOURCE_ASSETS = 200
const val AI_EDIT_MAX_OPERATIONS = 1_000
const val AI_EDIT_MAX_PROMPT_CHARS = 4_000
const val AI_EDIT_MAX_TIMELINE_DURATION_MS = 24L * 60L * 60L * 1_000L

enum class AiEditAssetKind { VIDEO, AUDIO, IMAGE }

data class AiEditSourceAsset(
    val id: String,
    val fingerprint: String,
    val uri: String,
    val kind: AiEditAssetKind,
    val durationMs: Long,
)

data class AiEditOutputSpec(
    val targetDurationMs: Long,
    val width: Int,
    val height: Int,
    val frameRateNumerator: Int = 30,
    val frameRateDenominator: Int = 1,
)

data class AiEditRequest(
    val schemaVersion: Int = AI_EDIT_CONTRACT_VERSION,
    val sessionId: String,
    val projectId: String,
    val baseProjectRevision: String,
    val prompt: String,
    val sourceAssets: List<AiEditSourceAsset>,
    val output: AiEditOutputSpec,
    val languageCode: String = "en",
    val offlineRequired: Boolean = true,
) {
    fun validate() {
        require(offlineRequired) { "AI editing requires on-device offline execution" }
        require(languageCode.matches(Regex("[a-z]{2,3}"))) {
            "AI edit transcription language must be a lowercase two- or three-letter code"
        }
        require(schemaVersion == AI_EDIT_CONTRACT_VERSION) { "Unsupported AI edit request schema" }
        require(sessionId.isContractId() && projectId.isContractId() && baseProjectRevision.isContractId()) {
            "Session, project and base revision IDs are required"
        }
        require(prompt.isNotBlank() && prompt.length <= AI_EDIT_MAX_PROMPT_CHARS) {
            "Prompt is empty or exceeds the supported length"
        }
        require(sourceAssets.size in 1..AI_EDIT_MAX_SOURCE_ASSETS) { "Invalid source asset count" }
        require(sourceAssets.map { it.id }.toSet().size == sourceAssets.size) { "Source asset IDs must be unique" }
        sourceAssets.forEach { asset ->
            require(asset.id.isContractId()) { "Source asset ID is invalid" }
            require(asset.fingerprint.isNotBlank() && asset.fingerprint.length <= 256) {
                "A stable source fingerprint is required"
            }
            require(asset.uri.length <= 4_096) { "Local media URI is too long" }
            val parsedUri = try {
                java.net.URI(asset.uri)
            } catch (_: java.net.URISyntaxException) {
                throw IllegalArgumentException("Local media URI is malformed")
            }
            when (parsedUri.scheme) {
                "content" -> {
                    require(!parsedUri.rawAuthority.isNullOrBlank() &&
                        parsedUri.rawAuthority.length <= 255 &&
                        parsedUri.rawUserInfo == null &&
                        !parsedUri.path.isNullOrBlank() &&
                        parsedUri.path != "/"
                    ) { "Content URI must include a provider authority and media path" }
                }
                "file" -> {
                    val path = parsedUri.path.orEmpty()
                    require(parsedUri.rawAuthority.isNullOrEmpty() &&
                        parsedUri.rawQuery == null && parsedUri.rawFragment == null &&
                        path.startsWith("/") && path.length > 1 &&
                        path.split('/').none { it == "." || it == ".." }
                    ) { "File URI must be an absolute local path without authority or traversal segments" }
                }
                else -> throw IllegalArgumentException(
                    "Only local content:// and file:// media assets are accepted"
                )
            }
            require(asset.durationMs in 1L..AI_EDIT_MAX_TIMELINE_DURATION_MS) {
                "Source asset duration must be within the supported 24-hour editing window"
            }
        }
        require(output.targetDurationMs in 1L..AI_EDIT_MAX_TIMELINE_DURATION_MS) {
            "Target duration must be within the supported 24-hour editing window"
        }
        require(output.width in 2..8_192 && output.height in 2..8_192 &&
            output.width % 2 == 0 && output.height % 2 == 0
        ) { "Output dimensions must be even values between 2 and 8192" }
        val outputAspectRatio = output.width.toDouble() / output.height.toDouble()
        require(outputAspectRatio in 0.1..10.0) { "Output aspect ratio is outside the supported canvas range" }
        require(output.frameRateNumerator in 1..240_000 && output.frameRateDenominator in 1..10_000) {
            "Output frame rate is invalid"
        }
        val outputFrameRate = output.frameRateNumerator.toDouble() / output.frameRateDenominator.toDouble()
        require(outputFrameRate.isFinite() && outputFrameRate in 1.0..240.0) {
            "Output frame-rate ratio must be within 1..240 fps"
        }
    }
}

sealed interface AiEditOperation {
    val operationId: String

    data class PlaceClip(
        override val operationId: String,
        val sourceAssetId: String,
        val sourceStartMs: Long,
        val sourceEndMs: Long,
        val timelineStartMs: Long,
        val trackId: String = "video-main",
    ) : AiEditOperation

    data class AddCaption(
        override val operationId: String,
        val text: String,
        val timelineStartMs: Long,
        val timelineEndMs: Long,
        val languageTag: String? = null,
    ) : AiEditOperation

    data class SetAudioGain(
        override val operationId: String,
        val sourceAssetId: String,
        val timelineStartMs: Long,
        val timelineEndMs: Long,
        val gainDb: Float,
    ) : AiEditOperation

    /** Change playback rate and direction of an already placed video clip. */
    data class SetClipSpeed(
        override val operationId: String,
        val targetClipOperationId: String,
        val speed: Float,
        val reversed: Boolean = false,
    ) : AiEditOperation

    /** Add a bounded, allowlisted editor effect to an already placed video clip. */
    data class AddClipEffect(
        override val operationId: String,
        val targetClipOperationId: String,
        val effectType: String,
        val params: Map<String, Float> = emptyMap(),
    ) : AiEditOperation

    /** Set the clip's geometric presentation without changing its source media. */
    data class SetClipTransform(
        override val operationId: String,
        val targetClipOperationId: String,
        val rotationDegrees: Float = 0f,
        val scaleX: Float = 1f,
        val scaleY: Float = 1f,
        val positionX: Float = 0f,
        val positionY: Float = 0f,
        val opacity: Float = 1f,
        val flipHorizontal: Boolean = false,
        val flipVertical: Boolean = false,
    ) : AiEditOperation

    data class AddTransition(
        override val operationId: String,
        val fromOperationId: String,
        val toOperationId: String,
        val durationMs: Long,
        val kind: String,
    ) : AiEditOperation
}

data class AiEditPlan(
    val schemaVersion: Int = AI_EDIT_CONTRACT_VERSION,
    val planId: String,
    val sessionId: String,
    val baseProjectRevision: String,
    val sourceFingerprint: String,
    val operations: List<AiEditOperation>,
    val summary: String,
    val confidence: Float,
) {
    fun validateAgainst(request: AiEditRequest) {
        request.validate()
        require(schemaVersion == AI_EDIT_CONTRACT_VERSION) { "Unsupported AI edit plan schema" }
        require(planId.isContractId() && sessionId == request.sessionId) { "Plan identity does not match request" }
        require(baseProjectRevision == request.baseProjectRevision) { "Plan targets a stale project revision" }
        require(sourceFingerprint.isNotBlank()) { "Source-set fingerprint is required" }
        require(summary.isNotBlank() && summary.length <= 2_000) { "Plan summary is missing or too long" }
        require(confidence.isFinite() && confidence in 0f..1f) { "Plan confidence must be within 0..1" }
        require(operations.isNotEmpty() && operations.size <= AI_EDIT_MAX_OPERATIONS) { "Invalid operation count" }
        require(operations.map { it.operationId }.all(String::isContractId)) { "Operation IDs are required" }
        require(operations.map { it.operationId }.toSet().size == operations.size) { "Operation IDs must be unique" }

        val assets = request.sourceAssets.associateBy { it.id }
        val clipOperationIds = operations.filterIsInstance<AiEditOperation.PlaceClip>()
            .map { it.operationId }.toSet()
        val speedTargets = operations.filterIsInstance<AiEditOperation.SetClipSpeed>()
            .map { it.targetClipOperationId }
        require(speedTargets.toSet().size == speedTargets.size) {
            "A placed clip can receive only one AI speed operation"
        }
        val speedByTarget = operations.filterIsInstance<AiEditOperation.SetClipSpeed>()
            .associateBy { it.targetClipOperationId }
        val transformTargets = operations.filterIsInstance<AiEditOperation.SetClipTransform>()
            .map { it.targetClipOperationId }
        require(transformTargets.toSet().size == transformTargets.size) {
            "A placed clip can receive only one AI transform operation"
        }
        operations.forEach { operation ->
            when (operation) {
                is AiEditOperation.PlaceClip -> {
                    val asset = assets[operation.sourceAssetId]
                        ?: throw IllegalArgumentException("Unknown video source asset")
                    require(asset.kind == AiEditAssetKind.VIDEO) { "PlaceClip requires a video source" }
                    require(operation.sourceStartMs >= 0L && operation.sourceEndMs > operation.sourceStartMs &&
                        operation.sourceEndMs <= asset.durationMs) { "Clip source range is invalid" }
                    val sourceDurationMs = operation.sourceEndMs - operation.sourceStartMs
                    val playbackSpeed = speedByTarget[operation.operationId]?.speed ?: 1f
                    val clipDurationMs = (sourceDurationMs.toDouble() / playbackSpeed.toDouble()).toLong()
                    require(operation.timelineStartMs >= 0L && clipDurationMs > 0L &&
                        operation.timelineStartMs <= request.output.targetDurationMs - clipDurationMs &&
                        operation.trackId.isContractId()
                    ) {
                        "Clip timeline position exceeds the requested output or its track ID is invalid"
                    }
                }
                is AiEditOperation.AddCaption -> {
                    require(operation.text.isNotBlank() && operation.text.length <= 10_000) { "Caption text is invalid" }
                    require(operation.timelineStartMs >= 0L &&
                        operation.timelineEndMs > operation.timelineStartMs &&
                        operation.timelineEndMs <= request.output.targetDurationMs) { "Caption time range is invalid" }
                }
                is AiEditOperation.SetAudioGain -> {
                    val asset = assets[operation.sourceAssetId]
                        ?: throw IllegalArgumentException("Unknown audio source asset")
                    require(asset.kind == AiEditAssetKind.AUDIO) { "SetAudioGain requires an audio source" }
                    require(operation.timelineStartMs >= 0L &&
                        operation.timelineEndMs > operation.timelineStartMs &&
                        operation.timelineEndMs <= request.output.targetDurationMs) { "Audio gain time range is invalid" }
                    require(operation.gainDb.isFinite() && operation.gainDb in -60f..24f) { "Audio gain is outside -60..24 dB" }
                }
                is AiEditOperation.SetClipSpeed -> {
                    require(operation.targetClipOperationId in clipOperationIds) {
                        "Clip speed must target a placed video clip"
                    }
                    require(operation.speed.isFinite() && operation.speed in 0.25f..4f) {
                        "AI clip speed must be within 0.25x..4x"
                    }
                    val placement = operations.filterIsInstance<AiEditOperation.PlaceClip>()
                        .single { it.operationId == operation.targetClipOperationId }
                    val sourceDuration = placement.sourceEndMs - placement.sourceStartMs
                    val timelineDuration = (sourceDuration.toDouble() / operation.speed.toDouble()).toLong()
                    require(timelineDuration > 0L &&
                        placement.timelineStartMs <= request.output.targetDurationMs - timelineDuration) {
                        "Clip speed places the resulting clip outside the requested output duration"
                    }
                }
                is AiEditOperation.AddClipEffect -> {
                    require(operation.targetClipOperationId in clipOperationIds) {
                        "Clip effect must target a placed video clip"
                    }
                    val type = com.directorx.editor.model.EffectType.values()
                        .firstOrNull { it.name == operation.effectType }
                        ?: throw IllegalArgumentException("AI requested an unknown clip effect")
                    require(type in ALLOWED_AI_EFFECT_TYPES) {
                        "AI requested a clip effect that is not enabled for autonomous editing"
                    }
                    val defaults = com.directorx.editor.model.EffectType.defaultParams(type)
                    val ranges = com.directorx.editor.model.EffectType.paramRangesForType(type)
                    require(operation.params.keys.all { it in defaults.keys }) {
                        "AI clip effect contains an unsupported parameter"
                    }
                    operation.params.forEach { (name, value) ->
                        val range = ranges[name]
                            ?: throw IllegalArgumentException("AI clip effect parameter has no validated range")
                        require(value.isFinite() && value in range.min..range.max) {
                            "AI clip effect parameter $name is outside its supported range"
                        }
                    }
                }
                is AiEditOperation.SetClipTransform -> {
                    require(operation.targetClipOperationId in clipOperationIds) {
                        "Clip transform must target a placed video clip"
                    }
                    require(operation.rotationDegrees.isFinite() && operation.rotationDegrees in -3_600f..3_600f &&
                        operation.scaleX.isFinite() && operation.scaleX in 0.1f..10f &&
                        operation.scaleY.isFinite() && operation.scaleY in 0.1f..10f &&
                        operation.positionX.isFinite() && operation.positionX in -2f..2f &&
                        operation.positionY.isFinite() && operation.positionY in -2f..2f &&
                        operation.opacity.isFinite() && operation.opacity in 0f..1f) {
                        "AI clip transform contains values outside the supported bounds"
                    }
                }
                is AiEditOperation.AddTransition -> {
                    require(operation.fromOperationId in clipOperationIds && operation.toOperationId in clipOperationIds) {
                        "Transition endpoints must reference placed video clips"
                    }
                    require(operation.fromOperationId != operation.toOperationId) { "Transition endpoints must differ" }
                    require(operation.durationMs in 1L..10_000L) { "Transition duration is invalid" }
                    require(operation.kind in ALLOWED_TRANSITIONS) { "Transition kind is not allowlisted" }
                }
            }
        }
    }

    private companion object {
        val ALLOWED_TRANSITIONS = setOf("CUT", "CROSS_DISSOLVE", "FADE", "WIPE")
        val ALLOWED_AI_EFFECT_TYPES = setOf(
            com.directorx.editor.model.EffectType.BRIGHTNESS,
            com.directorx.editor.model.EffectType.CONTRAST,
            com.directorx.editor.model.EffectType.SATURATION,
            com.directorx.editor.model.EffectType.TEMPERATURE,
            com.directorx.editor.model.EffectType.EXPOSURE,
            com.directorx.editor.model.EffectType.GRAYSCALE,
            com.directorx.editor.model.EffectType.SEPIA,
            com.directorx.editor.model.EffectType.VIGNETTE,
            com.directorx.editor.model.EffectType.GAUSSIAN_BLUR,
            com.directorx.editor.model.EffectType.SHARPEN,
            com.directorx.editor.model.EffectType.CHROMA_KEY,
        )
    }
}

/** Revision patches must be checked against the current project before any mutation. */
data class AiEditPatch(
    val schemaVersion: Int = AI_EDIT_CONTRACT_VERSION,
    val patchId: String,
    val sessionId: String,
    val baseProjectRevision: String,
    val operations: List<AiEditOperation>,
) {
    fun validateFor(currentProjectRevision: String) {
        require(schemaVersion == AI_EDIT_CONTRACT_VERSION) { "Unsupported AI edit patch schema" }
        require(patchId.isContractId() && sessionId.isContractId() && baseProjectRevision.isContractId()) {
            "Patch identity and base revision are required"
        }
        require(baseProjectRevision == currentProjectRevision) { "Stale AI edit patch; rebase before applying" }
        require(operations.isNotEmpty() && operations.size <= AI_EDIT_MAX_OPERATIONS) { "Invalid patch operation count" }
        require(operations.map { it.operationId }.all(String::isContractId)) { "Patch operation IDs are required" }
        require(operations.map { it.operationId }.toSet().size == operations.size) { "Patch operation IDs must be unique" }
    }
}

enum class AiEditSessionState {
    QUEUED, INGESTING, ANALYSING, PLANNING, WAITING_FOR_RESOURCES, APPLYING,
    PREVIEW_RENDERING, PREVIEW_READY, REVISION_PENDING, EXPORTING, COMPLETED, CANCELLED, FAILED,
}

/** Resource hints are submitted to MADAM; live measurements and native admission remain authoritative. */
data class AiEditCapabilityDescriptor(
    val capabilityId: String,
    val requiredModelIds: Set<String>,
    val estimatedPeakMemoryBytes: Long,
    val estimatedScratchBytes: Long,
    val supportsCancellation: Boolean,
) {
    fun validate() {
        require(capabilityId.isContractId()) { "Capability ID is required" }
        require(requiredModelIds.all(String::isContractId)) { "Model IDs must be valid" }
        require(estimatedPeakMemoryBytes >= 0L && estimatedScratchBytes >= 0L) { "Resource estimates cannot be negative" }
    }
}

enum class AiEditPreviewFailureCategory {
    NO_VIDEO, VIDEO_DECODE, AUDIO_DECODE, MISSING_ASSET,
    ZERO_DURATION, TIMELINE_GAP, INVALID_CLIP_TIMING,
}

data class AiEditPreviewValidation(
    val videoDecoded: Boolean,
    val audioDecoded: Boolean,
    val clipTimingValid: Boolean,
    val timelineCovered: Boolean,
    val durationMs: Long,
    val missingAssetIds: Set<String> = emptySet(),
    val warnings: List<String> = emptyList(),
    /** Stable machine-readable reasons; warning prose remains presentation-only. */
    val failureCategories: Set<AiEditPreviewFailureCategory> = emptySet(),
) {
    val isExportEligible: Boolean
        get() = videoDecoded && audioDecoded && clipTimingValid &&
            timelineCovered && durationMs > 0L && missingAssetIds.isEmpty()
}

private fun String.isContractId(): Boolean = isNotBlank() && length <= 128 && none(Char::isWhitespace)
