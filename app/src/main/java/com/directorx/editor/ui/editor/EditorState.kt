package com.directorx.editor.ui.editor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import com.directorx.editor.engine.AppLog
import com.directorx.editor.nativeengine.MoliMediaOrchestrator
import com.directorx.editor.nativeengine.MoliOrbitAudioClip
import com.directorx.editor.nativeengine.MoliWaveTrack
import com.directorx.editor.nativeengine.MoliOrbitVideoClip
import com.directorx.editor.nativeengine.MoliEditorResultMapper
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.directorx.editor.R
import com.directorx.editor.ai.AiFeatures
import com.directorx.editor.ai.AutoEditIntent
import com.directorx.editor.ai.AutoEditResult
import com.directorx.editor.engine.AiUsageLedger
import com.directorx.editor.engine.AppSettings
import com.directorx.editor.engine.AudioEngine
import com.directorx.editor.engine.AutoSaveState
import com.directorx.editor.engine.AutoSaveRequest
import com.directorx.editor.engine.projectStateFingerprint
import com.directorx.editor.engine.ExportIncidentStore
import com.directorx.editor.engine.ExportState
import com.directorx.editor.engine.ExportStoragePolicy
import com.directorx.editor.engine.ExportStoragePreflight
import com.directorx.editor.engine.FRAME_CAPTURE_DIR_NAME
import com.directorx.editor.engine.exportStorageFailureMessage
import com.directorx.editor.engine.FontRegistry
import com.directorx.editor.engine.ProjectAutoSave
import com.directorx.editor.engine.ProductHealthLedger
import com.directorx.editor.engine.ProjectArchive
import com.directorx.editor.engine.ProjectDocument
import com.directorx.editor.engine.ProjectDocumentApplicator
import com.directorx.editor.engine.ProjectDocumentReadResult
import com.directorx.editor.engine.AndroidProjectDependencyProbe
import com.directorx.editor.engine.ProjectDependencyEditorInputs
import com.directorx.editor.engine.ProjectDependencyManifest
import com.directorx.editor.engine.SEGMENTATION_MODEL_DEPENDENCY
import com.directorx.editor.engine.ProxyEngine
import com.directorx.editor.engine.ProxyResolutionPolicy
import com.directorx.editor.engine.SettingsRepository
import com.directorx.editor.engine.SmartRenderEngine
import com.directorx.editor.engine.SpeakerSwitchPlanner
import com.directorx.editor.engine.SubtitleExporter
import com.directorx.editor.engine.CaptionImportEngine
import com.directorx.editor.engine.ConnectivityObserver
import com.directorx.editor.engine.IncomingDocumentImportRouter
import com.directorx.editor.engine.IncomingDocumentIntentParser
import com.directorx.editor.engine.IncomingDocumentItem
import com.directorx.editor.engine.IncomingDocumentKind
import com.directorx.editor.engine.IncomingDocumentImportStatus
import com.directorx.editor.engine.TimelineExchangeEngine
import com.directorx.editor.engine.TimelineImportEngine
import com.directorx.editor.engine.TextBasedEditEngine
import com.directorx.editor.engine.AutoChapterEngine
import com.directorx.editor.engine.TalkingHeadFramingEngine
import com.directorx.editor.engine.KaraokeCaptionEngine
import com.directorx.editor.engine.StreamCopyExportEngine
import com.directorx.editor.engine.ContentIdEngine
import com.directorx.editor.engine.DirectPublishEngine
import com.directorx.editor.engine.FlashSafetyEngine
import com.directorx.editor.engine.ColorBlindPreviewEngine
import com.directorx.editor.engine.AiThumbnailEngine
import com.directorx.editor.engine.AudioDescriptionEngine
import com.directorx.editor.engine.C2paExportEngine
import com.directorx.editor.engine.StylusMidiEngine
import com.directorx.editor.engine.BeatDetectionEngine
import com.directorx.editor.engine.cleanupFrameOutputFiles
import com.directorx.editor.engine.createFrameCaptureOutputFiles
import com.directorx.editor.engine.finalizeFrameOutputFile
import com.directorx.editor.engine.LoudnessEngine
import com.directorx.editor.engine.NoiseReductionEngine
import com.directorx.editor.engine.FrameInterpolationEngine
import com.directorx.editor.engine.InpaintingEngine
import com.directorx.editor.engine.UpscaleEngine
import com.directorx.editor.engine.VideoMattingEngine
import com.directorx.editor.engine.StabilizationEngine
import com.directorx.editor.engine.StabilizationProfileManager
import com.directorx.editor.engine.StyleTransferEngine
import com.directorx.editor.engine.TapToSegmentEngine
import com.directorx.editor.engine.SmartReframeEngine
import com.directorx.editor.engine.TimelineExportCoordinator
import com.directorx.editor.engine.TrackBlendModeCapability
import com.directorx.editor.engine.TimelineExchangeValidator
import com.directorx.editor.engine.SilenceDetectionEngine
import com.directorx.editor.engine.ProxyWorkflowEngine
import com.directorx.editor.engine.MultiCamEngine
import com.directorx.editor.engine.MediaImportEngine
import com.directorx.editor.engine.MediaHealth
import com.directorx.editor.engine.MediaDiagnosticsProbe
import com.directorx.editor.engine.MediaRelinkProbe
import com.directorx.editor.engine.Media3TrimOptimizationPolicy
import com.directorx.editor.engine.MetadataSidecarEngine
import com.directorx.editor.engine.MetadataSidecarExportResult
import com.directorx.editor.engine.MetadataSidecarFormat
import com.directorx.editor.engine.MetadataSidecarTrack
import com.directorx.editor.engine.SyncFrameDirection
import com.directorx.editor.engine.TimelineMediaJobIdentity
import com.directorx.editor.engine.shouldApplyMediaJobResult
import com.directorx.editor.engine.shouldApplyProxyResult
import com.directorx.editor.engine.proxyMediaVersion
import com.directorx.editor.engine.timelineMediaJobIdentity
import com.directorx.editor.engine.OverlayAssetImportResult
import com.directorx.editor.engine.OverlayAssetStore
import com.directorx.editor.engine.ProjectMediaAsset
import com.directorx.editor.engine.normalizeMediaAssetNotes
import com.directorx.editor.engine.normalizeMediaAssetTags
import com.directorx.editor.engine.writeManagedMediaAssetAnnotations
import com.directorx.editor.engine.VideoEngine
import com.directorx.editor.engine.billing.EntitlementStore
import com.directorx.editor.engine.billing.EntitlementFeature
import com.directorx.editor.engine.VoiceoverRecorderEngine
import com.directorx.editor.engine.TemplateManager
import com.directorx.editor.engine.attachMediaAssetIdsToTracks
import com.directorx.editor.engine.backfillManagedMediaAssetSidecars
import com.directorx.editor.engine.buildProjectMediaAssets
import com.directorx.editor.engine.sanitizeFileName
import com.directorx.editor.engine.resolveMediaDisplayName
import com.directorx.editor.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.directorx.editor.engine.EditingSuggestionEngine
import com.directorx.editor.engine.EffectPreviewRenderer
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToLong
import com.directorx.editor.engine.redacted

data class EditorState(
    val project: Project = Project(),
    val tracks: List<Track> = listOf(
        Track(type = TrackType.TEXT, index = 0, trackHeight = 48, isCollapsed = true),
        Track(type = TrackType.VIDEO, index = 1),
        Track(type = TrackType.AUDIO, index = 2)
    ),
    val selectedClipId: String? = null,
    val selectedTrackId: String? = null,
    val playheadMs: Long = 0L,
    /** Transient project-time selection used by range-based timeline commands. */
    val selectedTimelineRange: TimelineRange? = null,
    val isPlaying: Boolean = false,
    val isPlaybackRequested: Boolean = false,
    val zoomLevel: Float = 1f,
    val scrollOffsetMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val currentTool: EditorTool = EditorTool.NONE,
    // Storage slices migrated out of the flat state constructor. Read-only
    // compatibility accessors below preserve existing UI reads while mutation
    // call sites move to nested domain state.
    val panel: EditorPanelState = EditorPanelState(),
    val export: EditorExportDomainState = EditorExportDomainState(),
    val textOverlays: List<TextOverlay> = emptyList(),
    val imageOverlays: List<ImageOverlay> = emptyList(),
    val timelineMarkers: List<TimelineMarker> = emptyList(),
    val globalTransitions: List<GlobalTransition> = emptyList(),
    val waveforms: Map<String, List<Float>> = emptyMap(),
    val undoStack: List<UndoAction> = emptyList(),
    val redoStack: List<UndoAction> = emptyList(),
    val toastMessage: String? = null,
    val toastSeverity: ToastSeverity = ToastSeverity.Info,
    // Set when a recent burst of destructive operations (≥3 deletes in 10s)
    // trips the bulk-change guard. The UI layer uses the nonce to render a
    // one-shot action snackbar ("N clips deleted — Undo"). Null when no
    // banner is pending or after the user interacts with it.
    val bulkUndoPrompt: BulkUndoPrompt? = null,
    val ai: EditorAiState = EditorAiState(),
    val caption: EditorCaptionState = EditorCaptionState(),
    val compound: EditorCompoundState = EditorCompoundState(),
    val copiedEffects: List<Effect> = emptyList(),
    val isRecordingVoiceover: Boolean = false,
    val voiceoverDurationMs: Long = 0L,
    val isLooping: Boolean = false,
    val activeScopeType: com.directorx.editor.ui.editor.ScopeType = com.directorx.editor.ui.editor.ScopeType.HISTOGRAM,
    // Chapter markers
    val chapterMarkers: List<ChapterMarker> = emptyList(),
    // Multi-select
    val selectedClipIds: Set<String> = emptySet(),
    // Mask state
    val selectedMaskId: String? = null,
    // Keyframe state
    val activeKeyframeProperties: Set<KeyframeProperty> = setOf(
        KeyframeProperty.POSITION_X, KeyframeProperty.POSITION_Y,
        KeyframeProperty.SCALE_X, KeyframeProperty.SCALE_Y,
        KeyframeProperty.OPACITY
    ),
    // Audio mixer state
    val vuLevels: Map<String, Pair<Float, Float>> = emptyMap(),
    // Beat markers
    val beatMarkers: List<Long> = emptyList(),
    // Project snapshots
    val projectSnapshots: List<ProjectSnapshot> = emptyList(),
    // Proxy
    val proxySettings: ProxySettings = ProxySettings(),
    // Auto-save indicator
    val saveIndicator: com.directorx.editor.model.SaveIndicatorState = com.directorx.editor.model.SaveIndicatorState.HIDDEN,
    val isProjectDirty: Boolean = false,
    // Undo history
    val undoHistoryEntries: List<com.directorx.editor.model.UndoHistoryEntry> = emptyList(),
    // Beat sync
    val isAnalyzingBeats: Boolean = false,
    val isMoliWaveMixing: Boolean = false,
    val moliWaveMixProgress: Float = 0f,
    // Editor mode
    val editorMode: EditorMode = EditorMode.PRO,
    // Timeline collapsed
    val isTimelineCollapsed: Boolean = false,
    // Split-screen before/after comparison
    val isSplitPreviewEnabled: Boolean = false,
    // Drawing overlay
    val drawingPaths: List<com.directorx.editor.model.DrawingPath> = emptyList(),
    val isDrawingMode: Boolean = false,
    val drawingColor: Long = 0xFFF38BA8L,
    val drawingStrokeWidth: Float = 4f,
    // v3.69 feature-wave state
    val v369: V369State = V369State(),
    // v3.71 object-aware editing scaffolding. The list lives in editor state so
    // the timeline can light up tracked-subject lanes the moment a tracker
    // populates them; persistence flows through AutoSaveState.trackedObjects.
    val trackedObjects: List<com.directorx.editor.model.TrackedObject> = emptyList(),
    val storyboardCards: List<com.directorx.editor.model.StoryboardCard> = emptyList(),
    /**
     * Set when the project on screen is not the project on disk: the restore dropped
     * elements. Autosave stays blocked while this is non-null, because the next write
     * would make the truncation permanent. Cleared by an explicit user decision.
     */
    val partialRestore: com.directorx.editor.engine.ProjectRestoreReport? = null,
    /**
     * The requested project is not in the database. The editor used to create a blank
     * project under the same id, which read as "your work is gone" with no explanation.
     */
    val projectNotFound: Boolean = false,
    val media: EditorMediaState = EditorMediaState()
) {
    val panels: PanelVisibility get() = panel.panels
    val selectedEffectId: String? get() = panel.selectedEffectId
    val editingTextOverlayId: String? get() = panel.editingTextOverlayId
    val exportConfig: ExportConfig get() = export.config
    val exportProgress: Float get() = export.progress
    val exportState: ExportState get() = export.state
    val lastExportedFilePath: String? get() = export.lastExportedFilePath
    val exportErrorMessage: String? get() = export.errorMessage
    val exportWarningMessage: String? get() = export.warningMessage
    val trimOptimizationDisclosure: Media3TrimOptimizationPolicy.Disclosure?
        get() = export.trimOptimizationDisclosure
    val exportStartTime: Long get() = export.startTime
    val renderSegments: List<SmartRenderEngine.RenderSegment> get() = export.renderSegments
    val renderSummary: SmartRenderEngine.SmartRenderSummary? get() = export.renderSummary
    val batchExportQueue: List<BatchExportItem> get() = export.batchQueue
    val savedExportConfig: ExportConfig? get() = export.savedConfig
    val exportHistory: List<com.directorx.editor.engine.ExportHistoryEntry> get() = export.history
    val aiRequirementPrompt: AiRequirementPrompt? get() = ai.requirementPrompt
    val aiModelRequirement: com.directorx.editor.engine.AiToolRequirements.ToolRequirement?
        get() = ai.modelRequirement
    val aiProcessingTool: String? get() = ai.processingTool
    val aiProcessingProgress: Float get() = ai.processingProgress
    val stabilizationPreview: StabilizationPreview? get() = ai.stabilizationPreview
    val stabilizationProfileImportPreview: com.directorx.editor.engine.StabilizationProfileValidation?
        get() = ai.stabilizationProfileImportPreview
    val aiSuggestion: AiSuggestion? get() = ai.suggestion
    val aiUsageLedger: List<AiUsageLedger.Entry> get() = ai.usageLedger
    val cutAssistantReview: com.directorx.editor.engine.CutAssistantEngine.ReviewSet?
        get() = ai.cutAssistantReview
    val autoEditProposal: AutoEditResult? get() = ai.autoEditProposal
    val isReframing: Boolean get() = ai.isReframing
    val isAutoEditing: Boolean get() = ai.isAutoEditing
    val isSynthesizingTts: Boolean get() = ai.isSynthesizingTts
    val isTtsAvailable: Boolean get() = ai.isTtsAvailable
    val isAnalyzingNoise: Boolean get() = ai.isAnalyzingNoise
    val noiseAnalysisResult: String? get() = ai.noiseAnalysisResult
    val backupImportFeedback: BackupImportFeedback? get() = media.backupImportFeedback
    val timelineExchangeFeedback: TimelineExchangeFeedback? get() = media.timelineExchangeFeedback
    val mediaRelinkReports: Map<String, MediaRelinkProbe.ClipRelinkReport> get() = media.relinkReports
    val compoundNavDepth: Int get() = compound.depth
    val compoundBreadcrumbText: String get() = compound.breadcrumbText
    val captionTranslationRows: List<com.directorx.editor.engine.CaptionTranslationEngine.EditorRow>
        get() = caption.translationRows
    val captionTranslationSourceLang: String get() = caption.sourceLang
    val captionTranslationTargetLang: String? get() = caption.targetLang
    val captionTranslationQuality: com.directorx.editor.engine.CaptionTranslationEngine.LanguagePairQuality?
        get() = caption.quality
    val captionTranslationVariant: com.directorx.editor.engine.CaptionTranslationEngine.ModelVariant
        get() = caption.variant
    val captionTranslationUnavailable: Boolean get() = caption.translationUnavailable
    val captionTranslationOffline: Boolean get() = caption.translationOffline
    val captionImportPreview: CaptionImportEngine.Preview? get() = caption.captionImportPreview
}

/**
 * State bag for the v3.69 15-feature wave. Lives as a nested block to keep the
 * top-level EditorState from ballooning; individual features pull what they
 * need via `state.v369.xxx`. All fields default to an empty/neutral value so
 * existing code paths keep working when the features are not in use.
 */
@androidx.compose.runtime.Immutable
data class V369State(
    val transcript: com.directorx.editor.model.Transcript? = null,
    val selectedWordIndices: Set<Int> = emptySet(),
    val chapterCandidates: List<com.directorx.editor.engine.AutoChapterEngine.ChapterCandidate> = emptyList(),
    val flashWarnings: List<com.directorx.editor.engine.FlashSafetyEngine.Warning> = emptyList(),
    val thumbnailCandidates: List<com.directorx.editor.engine.AiThumbnailEngine.Candidate> = emptyList(),
    val colorBlindMode: com.directorx.editor.engine.ColorBlindPreviewEngine.Mode =
        com.directorx.editor.engine.ColorBlindPreviewEngine.Mode.OFF,
    val karaokeStyle: com.directorx.editor.engine.KaraokeCaptionEngine.KaraokeStyle =
        com.directorx.editor.engine.KaraokeCaptionEngine.KaraokeStyle.MRBEAST,
    val streamCopyEligibility: com.directorx.editor.engine.StreamCopyExportEngine.Eligibility? = null,
    val contentIdResult: com.directorx.editor.engine.ContentIdEngine.Match? = null,
    val isAnalyzingFlashes: Boolean = false,
    val isScoringThumbnails: Boolean = false,
    val isTrackingFaces: Boolean = false,
    val isGeneratingChapters: Boolean = false
)

data class AiSuggestion(
    val id: String,
    val message: String,
    val actionId: String
)

enum class EditorMode(val label: String) {
    EASY("Easy"), PRO("Pro")
}

enum class EditorTool(val displayName: String) {
    NONE(""),
    TRIM("Trim"),
    SPLIT("Split"),
    SPEED("Speed"),
    EFFECTS("Effects"),
    TEXT("Text"),
    AUDIO("Audio"),
    TRANSITION("Transition"),
    TRANSFORM("Transform"),
    CROP("Crop"),
    MUTE_RANGE("Mute range"),
    AI("AI"),
    FREEZE_FRAME("Freeze"),
    EXPORT("Export")
}

data class UndoAction(
    val description: String,
    val tracks: List<Track>,
    val textOverlays: List<TextOverlay>,
    val imageOverlays: List<ImageOverlay> = emptyList(),
    val timelineMarkers: List<TimelineMarker> = emptyList(),
    val chapterMarkers: List<ChapterMarker> = emptyList(),
    val drawingPaths: List<com.directorx.editor.model.DrawingPath> = emptyList(),
    val beatMarkers: List<Long> = emptyList(),
    val trackedObjects: List<com.directorx.editor.model.TrackedObject> = emptyList(),
    val globalTransitions: List<GlobalTransition> = emptyList(),
    val storyboardCards: List<StoryboardCard> = emptyList(),
    val transcript: Transcript? = null,
    val playheadMs: Long = 0L,
    val selectedClipId: String? = null,
    val selectedTrackId: String? = null,
    val selectedClipIds: Set<String> = emptySet(),
    val aiUsageLedger: List<AiUsageLedger.Entry> = emptyList(),
    /** Project-level output settings participate in the same undo transaction as AI timeline edits. */
    val project: Project? = null
)

internal data class SnapshotDeletionResult(
    val state: EditorState,
    val deleted: ProjectSnapshot,
)

/** Pure state transition used by the editor and its recoverability tests. */
internal fun deleteSnapshotFromState(
    state: EditorState,
    snapshotId: String,
): SnapshotDeletionResult? {
    val snapshot = state.projectSnapshots.firstOrNull { it.id == snapshotId } ?: return null
    return SnapshotDeletionResult(
        state = state.copy(
            projectSnapshots = state.projectSnapshots.filterNot { it.id == snapshotId }
        ),
        deleted = snapshot,
    )
}

/**
 * Restore only document-edit fields from an undo action. Project snapshots are
 * deliberate metadata owned by the live editor state, so undoing an edit must
 * leave them untouched.
 */
internal fun EditorState.withUndoDocument(action: UndoAction): EditorState = copy(
    tracks = action.tracks,
    textOverlays = action.textOverlays,
    imageOverlays = action.imageOverlays,
    timelineMarkers = action.timelineMarkers,
    chapterMarkers = action.chapterMarkers,
    drawingPaths = action.drawingPaths,
    beatMarkers = action.beatMarkers,
    trackedObjects = action.trackedObjects,
    globalTransitions = action.globalTransitions,
    storyboardCards = action.storyboardCards,
    v369 = v369.copy(transcript = action.transcript),
    selectedClipId = action.selectedClipId,
    selectedTrackId = action.selectedTrackId,
    selectedClipIds = action.selectedClipIds,
    ai = ai.copy(usageLedger = action.aiUsageLedger)
)

/**
 * One-shot banner data raised when the ClipEditingDelegate bulk-change
 * tracker spots an unusual burst of destructive operations. The UI uses
 * `id` (a nonce) to key an ephemeral Snackbar; re-emitting with a new id
 * re-shows the banner even when `count` and `undoLabel` happen to match a
 * previous event. Null-ing the field on the state clears the banner.
 */
data class BulkUndoPrompt(
    val id: Long,
    val count: Int,
    val windowMs: Long
)

data class AiRequirementPrompt(
    val id: Long = SystemClock.uptimeMillis(),
    val title: String,
    val body: String,
    val modelName: String,
    val estimatedSize: String,
    val actionLabel: String
)

data class BackupImportFeedback(
    val succeeded: Boolean,
    val title: String,
    val body: String,
    val report: ProjectArchive.ImportReport,
    val errorMessage: String? = null
)

data class TimelineExchangeFeedback(
    val succeeded: Boolean,
    val title: String,
    val body: String,
    val outputFileName: String?,
    val report: TimelineExchangeValidator.Report,
    val outputFilePath: String? = null,
    val timelineImport: TimelineImportEngine.ImportResult? = null,
    val timelineImportSource: IncomingDocumentItem? = null,
    val timelineImportRelocations: Map<String, Uri> = emptyMap(),
)
