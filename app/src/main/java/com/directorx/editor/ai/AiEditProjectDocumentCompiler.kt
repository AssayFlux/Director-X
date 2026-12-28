package com.directorx.editor.ai

import android.net.Uri
import com.directorx.editor.engine.ProjectDocument
import com.directorx.editor.engine.ProjectDocumentApplicator
import com.directorx.editor.model.AspectRatio
import com.directorx.editor.model.Clip
import com.directorx.editor.model.Effect
import com.directorx.editor.model.EffectType
import com.directorx.editor.model.Effect
import com.directorx.editor.model.EffectType
import com.directorx.editor.model.Project
import com.directorx.editor.model.TextOverlay
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import com.directorx.editor.model.Transition
import com.directorx.editor.model.TransitionType
import kotlin.math.pow
import kotlin.math.roundToInt

data class CompiledAiEditDocument(
    val document: ProjectDocument,
    val summary: String,
    val warnings: List<String>,
)

/** Pure compiler from validated AI operations to the canonical editable ProjectDocument. */
object AiEditProjectDocumentCompiler {
    fun compile(
        project: Project,
        request: AiEditRequest,
        plan: AiEditPlan,
        baseDocument: ProjectDocument? = null,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): CompiledAiEditDocument {
        require(project.id == request.projectId) { "AI plan targets another project" }
        val validatedPlan = AiEditPlanValidationGate.validateForMutation(
            request = request,
            plan = plan,
            currentProjectRevision = request.baseProjectRevision,
        )
        val safePlan = validatedPlan.plan
        val assets = request.sourceAssets.associateBy { it.id }
        val placeOperations = safePlan.operations.filterIsInstance<AiEditOperation.PlaceClip>()
        require(placeOperations.isNotEmpty()) { "A video edit plan must place at least one video clip" }
        val warnings = mutableListOf<String>()
        val clipsByOperation = linkedMapOf<String, Clip>()

        val speedOperations = safePlan.operations.filterIsInstance<AiEditOperation.SetClipSpeed>()
            .associateBy { it.targetClipOperationId }
        val transformOperations = safePlan.operations.filterIsInstance<AiEditOperation.SetClipTransform>()
            .associateBy { it.targetClipOperationId }
        placeOperations.forEach { operation ->
            val asset = assets.getValue(operation.sourceAssetId)
            val speed = speedOperations[operation.operationId]
            val transform = transformOperations[operation.operationId]
            clipsByOperation[operation.operationId] = Clip(
                id = operation.operationId,
                assetId = asset.id,
                sourceUri = Uri.parse(asset.uri),
                sourceDurationMs = asset.durationMs,
                timelineStartMs = operation.timelineStartMs,
                trimStartMs = operation.sourceStartMs,
                trimEndMs = operation.sourceEndMs,
                speed = speed?.speed ?: 1f,
                isReversed = speed?.reversed ?: false,
                rotation = transform?.rotationDegrees ?: 0f,
                scaleX = transform?.scaleX ?: 1f,
                scaleY = transform?.scaleY ?: 1f,
                positionX = transform?.positionX ?: 0f,
                positionY = transform?.positionY ?: 0f,
                opacity = transform?.opacity ?: 1f,
                flipHorizontal = transform?.flipHorizontal ?: false,
                flipVertical = transform?.flipVertical ?: false,
            )
        }

        safePlan.operations.filterIsInstance<AiEditOperation.AddClipEffect>().forEach { operation ->
            val target = clipsByOperation[operation.targetClipOperationId]
                ?: throw IllegalArgumentException("AI clip effect target is missing")
            val type = EffectType.valueOf(operation.effectType)
            val params = EffectType.defaultParams(type) + operation.params
            clipsByOperation[operation.targetClipOperationId] = target.copy(
                effects = target.effects + Effect(
                    id = operation.operationId,
                    type = type,
                    params = params,
                )
            )
        }

        // Speed changes alter timeline duration. Check the compiled Clip duration,
        // not the unmodified source range, so AI cannot silently create overlaps.
        placeOperations.groupBy { it.trackId }.forEach { (trackId, operations) ->
            val sorted = operations.sortedBy { it.timelineStartMs }
            sorted.zipWithNext().forEach { (left, right) ->
                val leftClip = clipsByOperation.getValue(left.operationId)
                val leftEnd = left.timelineStartMs + leftClip.durationMs
                require(leftEnd <= right.timelineStartMs) {
                    "Granite placed overlapping clips on track $trackId after speed adjustments; replan before compilation"
                }
            }
        }

        // Apply clip-level operations to canonical clip objects before validating
        // final timeline adjacency. These operations were previously validated
        // but silently dropped by the compiler.
        safePlan.operations.filterIsInstance<AiEditOperation.SetClipSpeed>().forEach { operation ->
            val clip = clipsByOperation[operation.targetClipOperationId]
                ?: throw IllegalArgumentException("Clip speed target is missing during compilation")
            clipsByOperation[operation.targetClipOperationId] = clip.copy(
                speed = operation.speed,
                isReversed = operation.reversed,
            )
        }
        safePlan.operations.filterIsInstance<AiEditOperation.AddClipEffect>().forEach { operation ->
            val clip = clipsByOperation[operation.targetClipOperationId]
                ?: throw IllegalArgumentException("Clip effect target is missing during compilation")
            val effectType = EffectType.valueOf(operation.effectType)
            val effect = Effect(id = operation.operationId, type = effectType, params = operation.params.toMap())
            clipsByOperation[operation.targetClipOperationId] = clip.copy(effects = clip.effects + effect)
        }
        placeOperations.groupBy { it.trackId }.forEach { (trackId, operations) ->
            val sorted = operations.sortedBy { it.timelineStartMs }
            sorted.zipWithNext().forEach { (left, right) ->
                val leftClip = clipsByOperation.getValue(left.operationId)
                require(leftClip.timelineEndMs <= right.timelineStartMs) {
                    "Clip speed creates an overlap on track $trackId; replan before compilation"
                }
            }
        }
        plan.operations.filterIsInstance<AiEditOperation.AddTransition>().forEach { operation ->
            val fromPlacement = placeOperations.singleOrNull { it.operationId == operation.fromOperationId }
                ?: throw IllegalArgumentException("Transition source placement is missing")
            val toPlacement = placeOperations.singleOrNull { it.operationId == operation.toOperationId }
                ?: throw IllegalArgumentException("Transition target placement is missing")
            require(fromPlacement.trackId == toPlacement.trackId) {
                "Transitions must connect clips on the same timeline track"
            }
            val orderedTrack = placeOperations.filter { it.trackId == fromPlacement.trackId }
                .sortedBy { it.timelineStartMs }
            val fromIndex = orderedTrack.indexOfFirst { it.operationId == operation.fromOperationId }
            require(fromIndex >= 0 && orderedTrack.getOrNull(fromIndex + 1)?.operationId == operation.toOperationId) {
                "Transitions must connect adjacent clips in timeline order"
            }
            val from = clipsByOperation[operation.fromOperationId]
                ?: throw IllegalArgumentException("Transition source clip is missing")
            val to = clipsByOperation[operation.toOperationId]
                ?: throw IllegalArgumentException("Transition target clip is missing")
            require(fromPlacement.timelineStartMs + from.durationMs == toPlacement.timelineStartMs) {
                "Transitions cannot bridge timeline gaps or overlapping clips after speed adjustments"
            }
            require(operation.durationMs <= minOf(from.durationMs, to.durationMs)) {
                "Transition duration exceeds one of its adjacent clips"
            }
            require(from.tailTransition == null && to.headTransition == null) {
                "A clip edge cannot receive multiple AI transitions"
            }
            val type = when (operation.kind) {
                "CUT" -> null
                "CROSS_DISSOLVE" -> TransitionType.DISSOLVE
                "FADE" -> TransitionType.FADE_BLACK
                "WIPE" -> TransitionType.WIPE_LEFT
                else -> throw IllegalArgumentException("Unsupported transition kind")
            } ?: return@forEach
            clipsByOperation[operation.fromOperationId] = from.copy(
                tailTransition = Transition(type, operation.durationMs),
            )
            clipsByOperation[operation.toOperationId] = to.copy(
                headTransition = Transition(type, operation.durationMs),
            )
        }

        val tracks = placeOperations.map { it.trackId }.distinct().sorted().mapIndexed { index, trackId ->
            Track(
                id = trackId,
                type = TrackType.VIDEO,
                index = index,
                clips = placeOperations.filter { it.trackId == trackId }
                    .map { clipsByOperation.getValue(it.operationId) }
                    .sortedWith(compareBy<Clip> { it.timelineStartMs }.thenBy { it.id }),
            )
        }.toMutableList()

        val audioClips = plan.operations.filterIsInstance<AiEditOperation.SetAudioGain>().map { operation ->
            val asset = assets.getValue(operation.sourceAssetId)
            val requestedDuration = operation.timelineEndMs - operation.timelineStartMs
            val sourceDuration = minOf(requestedDuration, asset.durationMs)
            if (sourceDuration < requestedDuration) {
                warnings += "Audio source ${asset.id} is shorter than its requested gain range; the clip was shortened."
            }
            val requestedGain = 10.0.pow(operation.gainDb.toDouble() / 20.0).toFloat()
            val boundedGain = requestedGain.coerceIn(0f, 2f)
            if (boundedGain != requestedGain) {
                warnings += "Audio gain for ${asset.id} was limited to the editor's supported 0..2 clip-volume range."
            }
            Clip(
                id = operation.operationId,
                assetId = asset.id,
                sourceUri = Uri.parse(asset.uri),
                sourceDurationMs = asset.durationMs,
                timelineStartMs = operation.timelineStartMs,
                trimStartMs = 0L,
                trimEndMs = sourceDuration,
                volume = boundedGain,
            )
        }
        if (audioClips.isNotEmpty()) {
            tracks += Track(
                id = "audio-main",
                type = TrackType.AUDIO,
                index = tracks.size,
                clips = audioClips.sortedWith(compareBy<Clip> { it.timelineStartMs }.thenBy { it.id }),
            )
        }

        val overlays = plan.operations.filterIsInstance<AiEditOperation.AddCaption>().map { caption ->
            TextOverlay(
                id = caption.operationId,
                text = caption.text,
                startTimeMs = caption.timelineStartMs,
                endTimeMs = caption.timelineEndMs,
            )
        }
        val output = request.output
        val durationMs = output.targetDurationMs
        val integerFrameRate = (output.frameRateNumerator.toDouble() /
            output.frameRateDenominator.toDouble()).roundToInt().coerceIn(1, 240)
        val updatedProject = project.copy(
            aspectRatio = AspectRatio.CUSTOM,
            customWidth = output.width,
            customHeight = output.height,
            frameRate = integerFrameRate,
            frameRateNumerator = output.frameRateNumerator,
            frameRateDenominator = output.frameRateDenominator,
            durationMs = durationMs,
            updatedAt = nowEpochMs,
            version = project.version + 1,
        )
        val generatedDocument = ProjectDocumentApplicator.fromTimelineExchange(
            project = updatedProject,
            tracks = tracks,
            textOverlays = overlays,
        )
        // Preserve the project's media-bin manifest and other document metadata.
        // The AI edit replaces the timeline, not the user's imported-asset catalogue.
        val preservedState = baseDocument?.takeIf { it.project.id == project.id }?.state?.copy(
            projectId = project.id,
            tracks = tracks,
            textOverlays = overlays,
            playheadMs = 0L,
        ) ?: generatedDocument.state
        val document = ProjectDocumentApplicator.capture(updatedProject, preservedState)
        return CompiledAiEditDocument(document, safePlan.summary, warnings)
    }
}
