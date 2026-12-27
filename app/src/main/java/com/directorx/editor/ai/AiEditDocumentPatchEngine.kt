package com.directorx.editor.ai

import com.directorx.editor.engine.ProjectDocument
import com.directorx.editor.engine.ProjectDocumentApplicator
import com.directorx.editor.model.Project
import com.directorx.editor.model.TextOverlay
import com.directorx.editor.model.Track
import java.util.UUID

/**
 * A minimal, revision-bound change set between two canonical project documents.
 * Only changed tracks and overlays cross the commit boundary; untouched tracks,
 * media-bin entries, markers, notes and editor metadata remain owned by the base.
 */
data class AiEditDocumentPatch(
    val schemaVersion: Int = AI_EDIT_CONTRACT_VERSION,
    val patchId: String,
    val projectId: String,
    val baseProjectRevision: String,
    val project: Project,
    val upsertTracks: List<Track>,
    val removeTrackIds: Set<String>,
    val upsertTextOverlays: List<TextOverlay>,
    val removeTextOverlayIds: Set<String>,
    val playheadMs: Long = 0L,
) {
    fun validate(currentProjectRevision: String) {
        require(schemaVersion == AI_EDIT_CONTRACT_VERSION) { "Unsupported AI document patch schema" }
        require(patchId.isContractId() && projectId.isContractId() &&
            baseProjectRevision.isContractId()) { "AI document patch identity is invalid" }
        require(baseProjectRevision == currentProjectRevision) {
            "AI revision patch is stale; regenerate it against the current project"
        }
        require(project.id == projectId) { "AI revision patch targets another project" }
        require(upsertTracks.size <= MAX_PATCH_TRACKS && removeTrackIds.size <= MAX_PATCH_TRACKS) {
            "AI revision patch changes too many tracks"
        }
        require(upsertTextOverlays.size <= MAX_PATCH_OVERLAYS &&
            removeTextOverlayIds.size <= MAX_PATCH_OVERLAYS) {
            "AI revision patch changes too many overlays"
        }
        require(upsertTracks.all { it.id.isContractId() } &&
            upsertTracks.map { it.id }.toSet().size == upsertTracks.size) {
            "AI revision patch contains invalid or duplicate track IDs"
        }
        require(removeTrackIds.all(String::isContractId) &&
            removeTrackIds.intersect(upsertTracks.map { it.id }.toSet()).isEmpty()) {
            "AI revision patch has conflicting track operations"
        }
        require(upsertTextOverlays.all { it.id.isContractId() } &&
            upsertTextOverlays.map { it.id }.toSet().size == upsertTextOverlays.size) {
            "AI revision patch contains invalid or duplicate overlay IDs"
        }
        require(removeTextOverlayIds.all(String::isContractId) &&
            removeTextOverlayIds.intersect(upsertTextOverlays.map { it.id }.toSet()).isEmpty()) {
            "AI revision patch has conflicting overlay operations"
        }
        require(playheadMs >= 0L) { "AI revision patch playhead cannot be negative" }
    }

    private companion object {
        const val MAX_PATCH_TRACKS = 64
        const val MAX_PATCH_OVERLAYS = 2_000
    }
}

object AiEditDocumentPatchEngine {
    /** Derive a minimal canonical patch from Granite's revised document. */
    fun diff(
        base: ProjectDocument,
        target: ProjectDocument,
        baseProjectRevision: String,
        patchId: String = "patch-${UUID.randomUUID()}",
    ): AiEditDocumentPatch {
        require(base.project.id == target.project.id) { "Cannot revise a different project" }
        require(baseProjectRevision.isNotBlank()) { "Base project revision is required" }

        val beforeTracks = base.state.tracks.associateBy { it.id }
        val afterTracks = target.state.tracks.associateBy { it.id }
        val upsertTracks = afterTracks.values.filter { beforeTracks[it.id] != it }
        val removeTrackIds = beforeTracks.keys - afterTracks.keys

        val beforeOverlays = base.state.textOverlays.associateBy { it.id }
        val afterOverlays = target.state.textOverlays.associateBy { it.id }
        val upsertOverlays = afterOverlays.values.filter { beforeOverlays[it.id] != it }
        val removeOverlayIds = beforeOverlays.keys - afterOverlays.keys

        return AiEditDocumentPatch(
            patchId = patchId,
            projectId = base.project.id,
            baseProjectRevision = baseProjectRevision,
            project = target.project,
            upsertTracks = upsertTracks,
            removeTrackIds = removeTrackIds,
            upsertTextOverlays = upsertOverlays,
            removeTextOverlayIds = removeOverlayIds,
            playheadMs = target.state.playheadMs,
        ).also { it.validate(baseProjectRevision) }
    }

    /** Apply only the changed entities after checking the authoritative revision. */
    fun apply(
        base: ProjectDocument,
        patch: AiEditDocumentPatch,
        currentProjectRevision: String,
    ): ProjectDocument {
        patch.validate(currentProjectRevision)
        require(base.project.id == patch.projectId) { "AI revision patch project no longer exists" }

        val tracks = (base.state.tracks.associateBy { it.id } - patch.removeTrackIds)
            .toMutableMap()
            .apply { patch.upsertTracks.forEach { put(it.id, it) } }
            .values
            .sortedBy { it.index }
            .mapIndexed { index, track -> track.copy(index = index) }

        val overlays = (base.state.textOverlays.associateBy { it.id } - patch.removeTextOverlayIds)
            .toMutableMap()
            .apply { patch.upsertTextOverlays.forEach { put(it.id, it) } }
            .values
            .sortedWith(compareBy<TextOverlay> { it.startTimeMs }.thenBy { it.id })

        val project = patch.project.copy(
            id = base.project.id,
            name = base.project.name,
            createdAt = base.project.createdAt,
            notes = base.project.notes,
            thumbnailUri = base.project.thumbnailUri,
            templateId = base.project.templateId,
            proxyEnabled = base.project.proxyEnabled,
            deletedAtEpochMs = base.project.deletedAtEpochMs,
            version = maxOf(base.project.version + 1, patch.project.version),
        )
        val state = base.state.copy(
            projectId = base.project.id,
            tracks = tracks,
            textOverlays = overlays,
            playheadMs = patch.playheadMs.coerceAtMost(project.durationMs.coerceAtLeast(0L)),
        )
        return ProjectDocumentApplicator.capture(project, state)
    }

    private fun String.isContractId(): Boolean =
        isNotBlank() && length <= 128 && none(Char::isWhitespace)
}
