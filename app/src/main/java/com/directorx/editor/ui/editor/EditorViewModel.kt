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
import com.directorx.editor.ai.AiEditRequest
import com.directorx.editor.ai.AiEditDocumentPatchEngine
import com.directorx.editor.ai.AiEditPreviewValidator
import com.directorx.editor.ai.AiEditPreviewValidation
import com.directorx.editor.ai.AiEditAssetKind
import com.directorx.editor.ai.AiEditOutputSpec
import com.directorx.editor.ai.AiEditSourceAsset
import com.directorx.editor.ai.CompiledAiEditDocument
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
import kotlinx.coroutines.cancelAndJoin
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

private const val TIMELINE_BASE_SCALE = 0.15f
// Min zoom lowered from 0.1 → 0.01 so a ~10-minute video fits the phone viewport
// when the user taps "fit to window" or when the timeline auto-fits on first layout.
// Previously fit-zoom was clamped before it could reach a ratio that actually fit,
// which is why long clips appeared to only show a narrow window of editable content.
private const val WAVEFORM_PRELOAD_PADDING_MS = 3_000L
private const val WAVEFORM_FALLBACK_WINDOW_MS = 15_000L
private const val SUGGESTION_SNOOZE_STATE_KEY = "editingSuggestionSnoozeUntil"
private const val SUGGESTION_SNOOZE_MS = 30 * 60 * 1_000L

private data class EditorPreviewRenderKey(
    val tracks: List<Track>,
    val trackedObjects: List<TrackedObject>,
    val exportConfig: ExportConfig,
    val projectAspectRatio: AspectRatio,
    val projectCanvasDimensions: CanvasDimensions,
    val projectFrameRate: Int,
    val projectTimelineTimebase: TimelineTimebase,
    val globalTransitions: List<GlobalTransition>,
)

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val videoEngine: VideoEngine,
    private val audioEngine: AudioEngine,
    private val aiFeatures: AiFeatures,
    private val voiceoverEngine: VoiceoverRecorderEngine,
    private val templateManager: TemplateManager,
    private val incomingDocumentImportRouter: IncomingDocumentImportRouter,
    private val proxyEngine: ProxyEngine,
    private val settingsRepo: SettingsRepository,
    private val ttsEngine: com.directorx.editor.engine.TtsEngine,
    private val effectShareEngine: com.directorx.editor.engine.EffectShareEngine,
    private val stylePackManager: com.directorx.editor.engine.StylePackManager,
    private val noiseReductionEngine: NoiseReductionEngine,
    private val beatDetectionEngine: BeatDetectionEngine,
    private val loudnessEngine: LoudnessEngine,
    private val audioMasteringEngine: com.directorx.editor.engine.AudioMasteringEngine,
    private val frameInterpolationEngine: FrameInterpolationEngine,
    private val styleTransferEngine: StyleTransferEngine,
    private val tapToSegmentEngine: TapToSegmentEngine,
    private val inpaintingEngine: InpaintingEngine,
    private val upscaleEngine: UpscaleEngine,
    private val videoMattingEngine: VideoMattingEngine,
    private val stabilizationEngine: StabilizationEngine,
    private val stabilizationProfileManager: StabilizationProfileManager,
    private val smartReframeEngine: SmartReframeEngine,
    private val editingSuggestionEngine: EditingSuggestionEngine,
    private val timelineExportCoordinator: TimelineExportCoordinator,
    private val cutAssistantEngine: com.directorx.editor.engine.CutAssistantEngine,
    private val proxyWorkflowEngine: ProxyWorkflowEngine,
    private val multiCamEngine: MultiCamEngine,
    private val mediaImportEngine: MediaImportEngine,
    private val mediaRelinkProbe: MediaRelinkProbe,
    private val mediaDiagnosticsProbe: MediaDiagnosticsProbe,
    private val metadataSidecarEngine: MetadataSidecarEngine,
    private val overlayAssetStore: OverlayAssetStore,
    // v3.69 engines (15-feature wave)
    private val textBasedEditEngine: TextBasedEditEngine,
    private val autoChapterEngine: AutoChapterEngine,
    private val talkingHeadEngine: TalkingHeadFramingEngine,
    private val karaokeCaptionEngine: KaraokeCaptionEngine,
    private val streamCopyEngine: StreamCopyExportEngine,
    private val contentIdEngine: ContentIdEngine,
    private val directPublishEngine: DirectPublishEngine,
    private val flashSafetyEngine: FlashSafetyEngine,
    private val colorBlindEngine: ColorBlindPreviewEngine,
    private val c2paExportEngine: C2paExportEngine,
    private val aiThumbnailEngine: AiThumbnailEngine,
    private val audioDescriptionEngine: AudioDescriptionEngine,
    private val stylusMidiEngine: StylusMidiEngine,
    private val captionTranslationEngine: com.directorx.editor.engine.CaptionTranslationEngine,
    private val fontRegistry: FontRegistry,
    private val lutRegistry: com.directorx.editor.engine.LutRegistry,
    private val exportIncidentStore: ExportIncidentStore,
    private val ffmpegEngine: com.directorx.editor.engine.FFmpegEngine,
    private val moliMediaOrchestrator: MoliMediaOrchestrator,
    private val editorCoordinatorSet: EditorCoordinatorSet,
    @ApplicationContext private val appContext: Context,
    private val savedStateHandle: SavedStateHandle,
    private val productHealthLedger: ProductHealthLedger,
    private val connectivityObserver: ConnectivityObserver,
    private val entitlementStore: EntitlementStore,
) : ViewModel() {

    private val documentCoordinator get() = editorCoordinatorSet.document
    private val projectTransferCoordinator get() = editorCoordinatorSet.projectTransfer
    private val backgroundJobCoordinator get() = editorCoordinatorSet.backgroundJobs
    private val playbackCoordinator get() = editorCoordinatorSet.playback

    private val projectId: String? = savedStateHandle["projectId"]
    private val expectRecovery: Boolean = savedStateHandle["expectRecovery"] ?: false
    private val replayTutorial: Boolean = savedStateHandle["replayTutorial"] ?: false
    private var suggestionSnoozedUntilMs: Map<String, Long> =
        savedStateHandle.get<java.util.HashMap<String, Long>>(SUGGESTION_SNOOZE_STATE_KEY)
            ?.toMap()
            ?: emptyMap()
    private var recoveryOpenComplete = false
    private var autoSaveBlockedByRecovery = false
    private var recoveryCommitInProgress = false
    private var latestSettings: AppSettings? = null
    private var lastAutoSaveRunning: Boolean? = null
    private var lastAutoSaveIntervalSec: Int? = null
    private val savedStateTracker = SavedStateTracker()
    @Volatile
    private var lastIssuedProjectSaveTimestamp: Long = 0L
    private var mediaRelinkProbeJob: Job? = null
    private var mediaRelinkRefreshJob: Job? = null
    private var cutAssistantReviewJob: Job? = null
    private var aiEditJob: Job? = null
    private var aiEditGeneration: Long = 0L
    @Volatile private var aiEditCommitStarted: Boolean = false
    private var pendingAiEdit: Pair<AiEditRequest, CompiledAiEditDocument>? = null
    private val projectMediaManifestCacheLock = Any()
    private var projectMediaManifestCache: CachedProjectMediaManifest? = null

    private val stateStore = EditorStateStore()
    private val _state: MutableStateFlow<EditorState> get() = stateStore.mutable
    val state: StateFlow<EditorState> get() = stateStore.state

    /** The most recently deleted checkpoint remains restorable until dismissed or replaced. */
    private val _restorableSnapshot = MutableStateFlow<ProjectSnapshot?>(null)
    val restorableSnapshot: StateFlow<ProjectSnapshot?> = _restorableSnapshot.asStateFlow()

    // Fast-path playhead flow — avoids full EditorState copy during playback
    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    val engine get() = videoEngine

    /** Live internet state used to gate model downloads and caption translation controls. */
    val networkAvailable: StateFlow<Boolean> = connectivityObserver.isOnline
    val upscaleModelState get() = aiToolsDelegate.upscaleModelState
    val upscaleDownloadProgress get() = aiToolsDelegate.upscaleDownloadProgress
    val frameInterpolationModelState get() = aiToolsDelegate.frameInterpolationModelState
    val frameInterpolationDownloadProgress get() = aiToolsDelegate.frameInterpolationDownloadProgress
    val styleModelState get() = aiToolsDelegate.styleModelState
    val styleDownloadProgress get() = aiToolsDelegate.styleDownloadProgress
    val tapSegmentModelState get() = aiToolsDelegate.tapSegmentModelState
    val mattingModelState get() = aiToolsDelegate.mattingModelState
    val mattingDownloadProgress get() = aiToolsDelegate.mattingDownloadProgress


    private val captionTranslationCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        CaptionTranslationCoordinator(
            stateFlow = _state,
            scope = viewModelScope,
            engine = captionTranslationEngine,
            networkAvailable = networkAvailable,
        )
    }

    private val autoEditCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        AutoEditCoordinator(
            stateFlow = _state,
            scope = viewModelScope,
            generateAutoEdit = { clips, musicUri, targetDurationMs, intent ->
                aiFeatures.generateAutoEdit(clips, musicUri, targetDurationMs, intent)
            },
            fingerprint = ::autoEditClipFingerprint,
            saveUndoState = ::saveUndoState,
            recalculateDuration = ::recalculateDuration,
            rebuildTimeline = ::rebuildTimeline,
            saveProject = ::saveProject,
            showToast = ::showToast,
            message = { resId, args -> text(resId, *args.toTypedArray()) },
            hidePanel = ::hidePanel,
        )
    }

    private fun text(resId: Int, vararg args: Any): String =
        appContext.getString(resId, *args)

    // --- Delegates (extracted to reduce ViewModel size) ---

    val colorGradingDelegate = ColorGradingDelegate(
        stateFlow = _state, appContext = appContext, lutRegistry = lutRegistry,
        scope = viewModelScope, saveUndoState = ::saveUndoState, showToast = ::showToast,
        pauseIfPlaying = ::pauseIfPlaying, dismissedPanelState = ::dismissedPanelState,
        getSelectedClip = ::getSelectedClip, updatePreview = ::updatePreview,
        saveProject = ::saveProject,
        entitlementSnapshotProvider = { entitlementStore.snapshot.value },
    )

    val audioMixerDelegate = AudioMixerDelegate(
        stateFlow = _state, beatDetectionEngine = beatDetectionEngine,
        loudnessEngine = loudnessEngine, audioMasteringEngine = audioMasteringEngine,
        appContext = appContext,
        scope = viewModelScope,
        saveUndoState = ::saveUndoState, showToast = ::showToast,
        pauseIfPlaying = ::pauseIfPlaying, dismissedPanelState = ::dismissedPanelState,
        refreshPreview = ::updatePreview,
        saveProject = ::saveProject,
        entitlementSnapshotProvider = { entitlementStore.snapshot.value },
    )

    val exportDelegate = ExportDelegate(
        stateFlow = _state, videoEngine = VideoEngineExportPort(videoEngine) { entitlementStore.snapshot.value.tier }, appContext = appContext,
        scope = viewModelScope, showToast = ::showToast,
        pauseIfPlaying = ::pauseIfPlaying, dismissedPanelState = ::dismissedPanelState,
        showExportSheet = ::showExportSheet,
        streamCopyEngine = streamCopyEngine,
        c2paExportEngine = c2paExportEngine,
        mediaHealthPreflight = ::analyzeMediaHealthForState,
        projectDependencyManifest = { editorState ->
            val fontFiles = fontRegistry.listImportedFonts().associate { font ->
                fontRegistry.fontFamilyKey(font.fileName) to font.file.absolutePath
            }
            ProjectDependencyManifest.collect(
                state = buildAutoSaveState(editorState),
                editorInputs = ProjectDependencyEditorInputs(
                    watermarkReference = editorState.exportConfig.watermark?.sourceUri?.toString(),
                    customFontReferencesByFamily = fontFiles,
                ),
                probe = AndroidProjectDependencyProbe(appContext) { dependency ->
                    dependency == SEGMENTATION_MODEL_DEPENDENCY &&
                        aiFeatures.segmentationEngine.isReady()
                },
            )
        },
        audioEngine = audioEngine,
        exportIncidentStore = exportIncidentStore,
        appVersion = com.directorx.editor.DirectorXApp.VERSION,
        ffmpegEngine = ffmpegEngine,
        includeDiagnosticRawErrorText = { latestSettings?.includeDiagnosticRawErrorText == true },
        projectFingerprint = ::currentProjectFingerprint,
        subscriptionTierProvider = { entitlementStore.snapshot.value.tier },
        watermarkFreeExportProvider = { entitlementStore.snapshot.value.allows(EntitlementFeature.WATERMARK_FREE_EXPORT) },
        moliSrtArtifactWriter = { captions ->
            val segments = org.json.JSONArray().apply {
                captions
                    .asSequence()
                    .filter { it.startTimeMs >= 0L && it.endTimeMs > it.startTimeMs && it.text.isNotBlank() }
                    .sortedBy { it.startTimeMs }
                    .forEach { caption ->
                        put(
                            org.json.JSONObject()
                                .put("start_seconds", caption.startTimeMs / 1000.0)
                                .put("end_seconds", caption.endTimeMs / 1000.0)
                                .put("text", caption.text)
                        )
                    }
            }
            moliMediaOrchestrator.writeSubtitles(
                segments,
                onEvent = { event ->
                    if (event.status == "running") {
                        AppLog.d(
                            "MOLI SCRIBE",
                            "job ${(event.jobProgress * 100f).toInt()}% / step ${(event.progress * 100f).toInt()}%: ${event.message}",
                        )
                    }
                },
            )
        },
        moliMediaOrchestrator = moliMediaOrchestrator,
    )

    val aiToolsDelegate = AiToolsDelegate(
        stateFlow = _state, aiFeatures = aiFeatures, templateManager = templateManager,
        frameInterpolationEngine = frameInterpolationEngine, styleTransferEngine = styleTransferEngine,
        tapToSegmentEngine = tapToSegmentEngine, inpaintingEngine = inpaintingEngine,
        upscaleEngine = upscaleEngine, videoMattingEngine = videoMattingEngine,
        stabilizationEngine = stabilizationEngine,
        stabilizationProfileManager = stabilizationProfileManager,
        appContext = appContext, scope = viewModelScope,
        saveUndoState = ::saveUndoState, showToast = ::showToast,
        getSelectedClip = ::getSelectedClip,
        getPlayheadMs = { _playheadMs.value },
        getSelectedMask = {
            val selectedMaskId = _state.value.selectedMaskId
            getSelectedClip()?.let { clip ->
                clip.masks.firstOrNull { it.id == selectedMaskId }
                    ?: clip.masks.singleOrNull()
            }
        },
        setClipTransform = { id, px, py, sx, sy, rot ->
            setClipTransform(id, positionX = px, positionY = py, scaleX = sx, scaleY = sy, rotation = rot)
        },
        rebuildPlayerTimeline = ::rebuildPlayerTimeline, saveProject = ::saveProject,
        videoEngine = videoEngine,
        recalculateDuration = ::recalculateDuration,
        settingsRepo = settingsRepo,
        recordAiUsage = ::recordAiUsage,
        productHealthLedger = productHealthLedger,
        entitlementSnapshotProvider = { entitlementStore.snapshot.value },
    )

    val clipEditingDelegate = ClipEditingDelegate(
        stateFlow = _state, videoEngine = videoEngine,
        mediaImportEngine = mediaImportEngine,
        appContext = appContext,
        scope = viewModelScope, saveUndoState = ::saveUndoState, showToast = ::showToast,
        beginGestureUndo = ::beginTimelineGestureUndo,
        markGestureMutation = ::markTimelineGestureMutation,
        finishGestureUndo = ::finishTimelineGestureUndo,
        rebuildPlayerTimeline = ::rebuildPlayerTimeline, saveProject = ::saveProject,
        refreshExtendedTrimPreview = ::refreshExtendedTrimPreview,
        seekPreviewTo = ::seekTo,
        currentPlayheadMs = { _playheadMs.value },
        updateLivePlayheadMs = { _playheadMs.value = it },
        quantizeTimeMs = ::quantizeProjectTimeMs,
        previousFrameTimeMs = ::previousProjectFrameTimeMs,
        recalculateDuration = ::recalculateDuration,
        onClipAdded = { clipId, uri ->
            val mediaVersion = _state.value.tracks
                .asSequence()
                .flatMap { it.clips.asSequence() }
                .firstOrNull { it.id == clipId }
                ?.proxyMediaVersion()
                ?: "$clipId|$uri"
            viewModelScope.launch(Dispatchers.IO) {
                // Use the registered MOLI LENS worker as the first metadata
                // probe when the direct FFmpeg runtime is available. Android's
                // metadata retriever remains the safe fallback for unsupported
                // ABIs or documents that exceed the bounded staging policy.
                val moliMetadata = if (MoliMediaOrchestrator.isAvailable()) {
                    try {
                        moliMediaOrchestrator.probe(
                            uri,
                            onEvent = { event ->
                                if (event.status == "running") {
                                    AppLog.d(
                                        "MOLI LENS",
                                        "job ${(event.jobProgress * 100f).toInt()}% / step ${(event.progress * 100f).toInt()}%: ${event.message}",
                                    )
                                }
                            },
                        )
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        AppLog.w("MOLI", "LENS import probe failed; falling back to Android metadata", failure)
                        null
                    }
                } else null
                val fallbackResolution = videoEngine.getVideoResolution(uri)
                val w = moliMetadata?.optInt("width", 0)?.takeIf { it > 0 } ?: fallbackResolution.first
                val h = moliMetadata?.optInt("height", 0)?.takeIf { it > 0 } ?: fallbackResolution.second
                if (w > 0 && h > 0) {
                    proxyWorkflowEngine.registerMedia(
                        clipId = clipId,
                        uri = uri,
                        width = w,
                        height = h,
                        mediaVersion = mediaVersion,
                    )
                    if (
                        ProxyResolutionPolicy.requiresAutomaticProxy(w, h) &&
                        _state.value.proxySettings.enabled &&
                        _state.value.proxySettings.autoGenerate
                    ) {
                        // Attach a proxy immediately for the editor while WorkManager
                        // keeps the cache-generation request resilient to process loss.
                        generateProxiesForAllClips()
                        enqueueProxyGeneration(
                            clipId = clipId,
                            sourceUri = uri,
                            width = w,
                            height = h,
                            mediaVersion = mediaVersion,
                        )
                    }
                }
            }
            // Auto-fit on first clip: when we go from empty→populated, frame the full
            // project so the user immediately sees the whole clip. Matches CapCut /
            // VN UX where importing the first asset fills the editable area.
            requestInitialFitIfNeeded()
            refreshMediaRelinkReports(openPanelOnProblems = false)
        }
    )

    val effectsDelegate = EffectsDelegate(
        stateFlow = _state, saveUndoState = ::saveUndoState, showToast = ::showToast,
        updatePreview = ::updatePreview, rebuildPlayerTimeline = ::rebuildPlayerTimeline,
        saveProject = ::saveProject, getSelectedClip = ::getSelectedClip,
        recalculateDuration = ::recalculateDuration,
        appContext = appContext
    )

    val overlayDelegate = OverlayDelegate(
        stateFlow = _state, saveUndoState = ::saveUndoState, showToast = ::showToast,
        saveProject = ::saveProject, quantizeTimeMs = ::quantizeProjectTimeMs,
        appContext = appContext
    )

    val v369Delegate = V369Delegate(
        stateFlow = _state, scope = viewModelScope, appContext = appContext,
        saveUndoState = ::saveUndoState, showToast = ::showToast,
        saveProject = ::saveProject, rebuildPlayerTimeline = ::rebuildPlayerTimeline,
        recalculateDuration = ::recalculateDuration,
        textBased = textBasedEditEngine, autoChapter = autoChapterEngine,
        talkingHead = talkingHeadEngine, karaoke = karaokeCaptionEngine,
        streamCopy = streamCopyEngine, contentId = contentIdEngine,
        publish = directPublishEngine, flashSafety = flashSafetyEngine,
        colorBlind = colorBlindEngine, thumbnail = aiThumbnailEngine,
        audioDescription = audioDescriptionEngine, stylusMidi = stylusMidiEngine,
        audioEngine = audioEngine, videoEngine = videoEngine,
        acoustIdApiKey = { latestSettings?.acoustIdApiKey }
    )

    // Whisper model state (exposed via delegate for UI binding)
    val whisperModelState get() = aiToolsDelegate.whisperModelState
    val whisperDownloadProgress get() = aiToolsDelegate.whisperDownloadProgress
    val segmentationModelState get() = aiToolsDelegate.segmentationModelState
    val segmentationDownloadProgress get() = aiToolsDelegate.segmentationDownloadProgress
    val inpaintingModelState get() = aiToolsDelegate.inpaintingModelState
    val inpaintingDownloadProgress get() = aiToolsDelegate.inpaintingDownloadProgress

    // LUT picker state (exposed via delegate)
    val showLutPicker get() = colorGradingDelegate.showLutPicker

    // Snap-to-beat / snap-to-marker (driven by user settings)
    private val _snapToBeat = MutableStateFlow(false)
    private val _snapToMarker = MutableStateFlow(true)
    val snapToBeat: Boolean get() = _snapToBeat.value
    val snapToMarker: Boolean get() = _snapToMarker.value

    // v3.69 layout-mode inputs surfaced as StateFlows so Compose can observe.
    private val _oneHandedMode = MutableStateFlow(false)
    val oneHandedMode: StateFlow<Boolean> = _oneHandedMode.asStateFlow()
    private val _desktopOverride =
        MutableStateFlow(com.directorx.editor.engine.DesktopOverride.AUTO)
    val desktopOverride: StateFlow<com.directorx.editor.engine.DesktopOverride> =
        _desktopOverride.asStateFlow()

    fun setOneHandedMode(enabled: Boolean) {
        _oneHandedMode.value = enabled
        viewModelScope.launch { settingsRepo.updateOneHandedMode(enabled) }
    }

    fun setDesktopOverride(value: com.directorx.editor.engine.DesktopOverride) {
        _desktopOverride.value = value
        viewModelScope.launch { settingsRepo.updateDesktopOverride(value) }
    }

    // Waveforms / haptics (driven by user settings)
    private val _showWaveforms = MutableStateFlow(true)
    private val _hapticsEnabled = MutableStateFlow(true)
    val showWaveforms: Boolean get() = _showWaveforms.value

    /** Settings > Haptic feedback. Timeline gestures consult this before buzzing. */
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled

    // Stored outside EditorState to avoid recomposition on every resize
    @Volatile
    private var timelineWidthPx: Float = 0f
    private data class WaveformLoadHandle(
        val identity: TimelineMediaJobIdentity,
        var job: Job? = null,
    )

    private data class ProxyGenerationRequest(
        val clipId: String,
        val sourceUri: Uri,
        val mediaVersion: String,
        val resolution: ProxyResolution,
    )

    private data class AiEditApplyResult(
        val applied: Boolean,
        val previewReady: Boolean,
        val persistenceSucceeded: Boolean,
        val previewRevision: String? = null,
    )

    private val waveformLoadJobs = java.util.concurrent.ConcurrentHashMap<String, WaveformLoadHandle>()
    private val loadedWaveformIdentities = java.util.concurrent.ConcurrentHashMap<String, TimelineMediaJobIdentity>()
    private var proxyGenerationJob: Job? = null

    private fun visibleTimelineDurationMs(state: EditorState = _state.value): Long? {
        if (timelineWidthPx <= 0f) return null
        val pixelsPerMs = (state.zoomLevel * TIMELINE_BASE_SCALE).coerceAtLeast(0.001f)
        return (timelineWidthPx / pixelsPerMs).roundToLong().coerceAtLeast(1L)
    }

    private fun maxTimelineScrollOffset(state: EditorState = _state.value): Long {
        val totalDurationMs = state.totalDurationMs.coerceAtLeast(0L)
        if (totalDurationMs == 0L) return 0L

        val visibleDurationMs = visibleTimelineDurationMs(state) ?: return totalDurationMs
        val leadOutPaddingMs = (visibleDurationMs / 4L).coerceIn(750L, 6_000L)
        val minVisibleContentMs = (visibleDurationMs - leadOutPaddingMs)
            .coerceAtLeast((visibleDurationMs / 2L).coerceAtLeast(1L))
        return (totalDurationMs - minVisibleContentMs).coerceAtLeast(0L)
    }

    private fun clampTimelineScrollOffset(offsetMs: Long, state: EditorState = _state.value): Long {
        return offsetMs.coerceIn(0L, maxTimelineScrollOffset(state))
    }

    // True until fitTimelineToWindow has been applied at least once for this session.
    // First layout with content should auto-fit so users immediately see the whole
    // project rather than having to pinch-zoom out.
    private var pendingInitialFit: Boolean = true

    fun setTimelineWidth(widthPx: Float) {
        val wasZero = timelineWidthPx <= 0f
        timelineWidthPx = widthPx
        _state.update { state ->
            val clampedScrollOffsetMs = clampTimelineScrollOffset(state.scrollOffsetMs, state)
            if (clampedScrollOffsetMs == state.scrollOffsetMs) {
                state
            } else {
                state.copy(scrollOffsetMs = clampedScrollOffsetMs)
            }
        }
        preloadVisibleWaveforms()
        // Auto-fit on first layout after content is loaded. We defer the fit until we
        // both know the timeline width AND there is actual content to frame. This
        // means opening a project goes: (1) ViewModel boots empty, (2) setTimelineWidth
        // arrives with width>0, (3) Room+autosave restore populates tracks, (4) the
        // NEXT setTimelineWidth call (or the first one if content beat layout) fires
        // the fit. A small deferred launch re-checks after the state write settles.
        if (wasZero && widthPx > 0f && pendingInitialFit && _state.value.totalDurationMs > 0L) {
            pendingInitialFit = false
            fitTimelineToWindow()
        }
    }

    internal fun requestInitialFitIfNeeded() {
        if (pendingInitialFit && timelineWidthPx > 0f && _state.value.totalDurationMs > 0L) {
            pendingInitialFit = false
            fitTimelineToWindow()
        }
    }

    init {
        val autoSaveId = projectId ?: _state.value.project.id
        exportDelegate.loadExportHistory()
        if (replayTutorial) {
            showTutorial()
        }

        // Load existing project if projectId provided, then restore auto-save
        viewModelScope.launch {
            val openResult = documentCoordinator.open(
                projectId = projectId,
                recoveryId = autoSaveId,
            )
            if (openResult.projectNotFound) {
                // Opening a project that no longer exists used to silently create a
                // blank one under the same id -- the user asked for their work and
                // got an empty timeline that looked like it. Report it instead and
                // let the caller route back to the dashboard.
                AppLog.w("EditorViewModel", "Project $projectId no longer exists; refusing to recreate it blank")
                _state.update { it.copy(projectNotFound = true) }
                recoveryOpenComplete = true
                autoSaveBlockedByRecovery = true
                showToast(text(R.string.editor_project_not_found), ToastSeverity.Error)
                return@launch
            }
            openResult.project?.let { project ->
                _state.update { it.copy(project = project) }
            }

            // Restore auto-save AFTER Room load to avoid race condition.
            // Use the schema-aware outcome path so corrupt/future files are
            // surfaced and preserved instead of being silently treated as
            // missing and overwritten by the next autosave tick.
            handleRecoveryOpenOutcome(requireNotNull(openResult.recovery))
            exportDelegate.restoreBatchExportQueue(
                com.directorx.editor.engine.BatchExportPlanContext(
                    projectId = _state.value.project.id,
                    projectFingerprint = currentProjectFingerprint(),
                )
            )
        }

        // A single render-key observer is the safety net for every editing tool.
        // Explicit tool callbacks still provide immediate/debounced refreshes; this
        // observer catches any future or legacy mutator that changes render inputs
        // but forgets to request a preview rebuild. Timeline chrome-only changes are
        // filtered out by previewRenderKey().
        viewModelScope.launch {
            _state
                .map(::previewRenderKey)
                .distinctUntilChanged()
                .collect { renderKey ->
                    if (renderKey != lastScheduledPreviewRenderKey) {
                        lastScheduledPreviewRenderKey = renderKey
                        schedulePlayerTimelineRebuild(debounceMs = 100L)
                    }
                }
        }

        viewModelScope.launch {
            _state
                .map(::dirtyTrackingKey)
                .distinctUntilChanged()
                .collectLatest {
                    if (!recoveryOpenComplete || autoSaveBlockedByRecovery) return@collectLatest
                    delay(100L)
                    val current = currentProjectFingerprint()
                    applySavedStateStatus(savedStateTracker.contentChanged(current))
                }
        }

        viewModelScope.launch {
            videoEngine.exportProgress.collect { progress ->
                _state.update { it.copyExport { export -> export.copy(progress = progress) } }
            }
        }
        viewModelScope.launch {
            videoEngine.exportState.collect { exportState ->
                _state.update { it.copyExport { export -> export.copy(state = exportState) } }
                if (exportState == ExportState.CANCELLED) {
                    showToast(text(R.string.vm_export_cancelled_toast))
                }
            }
        }
        viewModelScope.launch {
            videoEngine.exportWarningMessage.collect { warningMessage ->
                _state.update {
                    it.copyExport { export -> export.copy(warningMessage = warningMessage) }
                }
                warningMessage?.takeIf { it.isNotBlank() }?.let { message ->
                    showToast(message, ToastSeverity.Warning)
                }
            }
        }
        viewModelScope.launch {
            videoEngine.trimOptimizationDisclosure.collect { disclosure ->
                _state.update {
                    it.copyExport { export -> export.copy(trimOptimizationDisclosure = disclosure) }
                }
            }
        }

        playbackCoordinator.start(
            scope = viewModelScope,
            callbacks = EditorPlaybackCoordinator.Callbacks(
                snapshot = {
                    val state = _state.value
                    EditorPlaybackCoordinator.PlaybackSnapshot(
                        playheadMs = _playheadMs.value,
                        totalDurationMs = state.totalDurationMs,
                        scrollOffsetMs = state.scrollOffsetMs,
                        zoomLevel = state.zoomLevel,
                        timelineWidthPx = timelineWidthPx,
                        maxTimelineScrollOffsetMs = maxTimelineScrollOffset(state),
                        isPlaybackRequested = state.isPlaybackRequested,
                    )
                },
                onPlayingChanged = { playing ->
                    _state.update { it.copy(isPlaying = playing) }
                },
                onPlaybackRequestedChanged = { requested ->
                    _state.update { it.copy(isPlaybackRequested = requested) }
                },
                onPlaybackEnded = { totalMs ->
                    _playheadMs.value = totalMs
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isPlaybackRequested = false,
                            playheadMs = totalMs,
                        )
                    }
                },
                onSurfaceRecoveryPosition = { recoveryPositionMs ->
                    if (recoveryPositionMs != _playheadMs.value) {
                        _playheadMs.value = recoveryPositionMs
                        _state.update { it.copy(playheadMs = recoveryPositionMs) }
                    }
                    _state.update { it.copy(isPlaybackRequested = true) }
                },
                onPlaybackStartFailed = {
                    _state.update { it.copy(isPlaying = false, isPlaybackRequested = false) }
                    showToast(text(R.string.vm_preview_playback_failed_toast), ToastSeverity.Error)
                },
                onUnrecoverableError = { error ->
                    showToast(text(R.string.vm_preview_playback_failed_toast), ToastSeverity.Error)
                    AppLog.w("EditorViewModel", "Preview playback failed", error)
                },
                onFrame = { frame ->
                    _playheadMs.value = frame.positionMs
                    val state = _state.value
                    val playheadDriftMs = kotlin.math.abs(frame.positionMs - state.playheadMs)
                    if (frame.scrollOffsetMs != state.scrollOffsetMs || playheadDriftMs >= 200L) {
                        _state.update { current ->
                            current.copy(
                                playheadMs = frame.positionMs,
                                scrollOffsetMs = frame.scrollOffsetMs,
                            )
                        }
                    }
                },
            ),
        )

        // Apply user settings (export defaults + auto-save)
        var appliedDefaults = false
        viewModelScope.launch {
            settingsRepo.settings.collect { settings ->
                // Apply default export config from settings once on first load
                if (!appliedDefaults) {
                    appliedDefaults = true
                    val quality = when (settings.defaultExportQuality) {
                        "LOW" -> ExportQuality.LOW
                        "MEDIUM" -> ExportQuality.MEDIUM
                        else -> ExportQuality.HIGH
                    }
                    _state.update { s ->
                        s.copyExport { export ->
                            export.copy(
                                config = s.exportConfig.copy(
                                    resolution = settings.defaultResolution,
                                    frameRate = settings.defaultFrameRate,
                                    quality = quality,
                                    codec = videoCodecForSetting(settings.defaultCodec)
                                )
                            )
                        }
                    }
                }

                // v3.69 layout-mode mirrors. Kept on dedicated StateFlows so
                // Compose doesn't re-read the entire AppSettings snapshot on
                // every unrelated change.
                if (_oneHandedMode.value != settings.oneHandedMode) {
                    _oneHandedMode.value = settings.oneHandedMode
                }
                if (_desktopOverride.value != settings.desktopModeOverride) {
                    _desktopOverride.value = settings.desktopModeOverride
                }

                // Only start autosave after the schema-aware recovery open path
                // has completed. Future-schema/corrupt recovery files block
                // writes so the preserved autosave is not overwritten.
                applyAutoSaveSettings(settings)

                // Sync snap settings
                _snapToBeat.value = settings.snapToBeat
                _snapToMarker.value = settings.snapToMarker

                // Sync waveform and haptic settings
                _showWaveforms.value = settings.showWaveforms
                _hapticsEnabled.value = settings.hapticEnabled
                // The thumbnail cache used to be hard-wired to heap/8, so the size
                // control in Settings changed a stored number and nothing else.
                videoEngine.setThumbnailCacheSizeMb(settings.thumbnailCacheSizeMb)
                if (_state.value.proxySettings.resolution != settings.proxyResolution) {
                    _state.update { state ->
                        state.copy(
                            proxySettings = state.proxySettings.copy(resolution = settings.proxyResolution)
                        )
                    }
                }
                if (settings.showWaveforms) {
                    preloadVisibleWaveforms(_state.value)
                } else {
                    cancelWaveformLoads()
                }
            }
        }
    }

    private fun handleRecoveryOpenOutcome(outcome: ProjectAutoSave.LoadOutcome) {
        if (outcome is ProjectAutoSave.LoadOutcome.Loaded) {
            restoreLoadedRecovery(outcome.state, outcome.document?.project)
            _state.update { it.copy(partialRestore = outcome.report.takeIf { r -> r.isPartial }) }
        }
        autoSaveBlockedByRecovery = shouldBlockAutoSaveForRecoveryOutcome(outcome)
        recoveryOpenComplete = true
        if (autoSaveBlockedByRecovery) {
            showSaveIndicator(com.directorx.editor.model.SaveIndicatorState.ERROR)
        } else {
            applySavedStateStatus(savedStateTracker.establishBaseline(currentProjectFingerprint()))
        }
        val localizedPartialSummary = (outcome as? ProjectAutoSave.LoadOutcome.Loaded)
            ?.report
            ?.takeIf { it.isPartial }
            ?.let { partialRestoreSummary(appContext.resources, it) }
        recoveryOpenFeedbackFor(outcome, expectRecovery, localizedPartialSummary)?.let { feedback ->
            showToast(text(feedback.messageResId, *feedback.messageArgs.toTypedArray()), feedback.severity)
        }
        applyAutoSaveSettings()
        if (outcome is ProjectAutoSave.LoadOutcome.Loaded) {
            refreshMediaRelinkReports(openPanelOnProblems = true)
        }
    }

    fun keepPartialRestore() {
        val report = _state.value.partialRestore ?: return
        if (!beginRecoveryCommit()) return
        val lost = partialRestoreSummary(appContext.resources, report)
        commitRecoveredProject { showToast(text(R.string.vm_partial_restore_keep_toast, lost), ToastSeverity.Warning) }
    }

    fun restorePartialFromBackup() {
        if (_state.value.partialRestore == null) return
        if (!beginRecoveryCommit()) return
        val id = projectId ?: _state.value.project.id
        viewModelScope.launch {
            var commitHandedOff = false
            try {
                when (val outcome = documentCoordinator.loadBackupWithOutcome(id)) {
                    is ProjectAutoSave.LoadOutcome.Loaded -> {
                        restoreLoadedRecovery(outcome.state, outcome.document?.project)
                        if (outcome.report.isPartial) {
                            _state.update { it.copy(partialRestore = outcome.report) }
                            val summary = partialRestoreSummary(appContext.resources, outcome.report)
                            showToast(text(R.string.vm_partial_restore_backup_incomplete, summary), ToastSeverity.Error)
                        } else {
                            commitHandedOff = true
                            commitRecoveredProject { showToast(text(R.string.vm_partial_restore_backup_success), ToastSeverity.Info) }
                        }
                    }
                    else -> showToast(text(R.string.vm_partial_restore_backup_missing), ToastSeverity.Error)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                AppLog.e("EditorVM", "Backup recovery decision failed", e)
                showToast(text(R.string.vm_partial_restore_backup_missing), ToastSeverity.Error)
            } finally {
                if (!commitHandedOff) recoveryCommitInProgress = false
            }
        }
    }

    private fun beginRecoveryCommit(): Boolean {
        if (recoveryCommitInProgress) return false
        recoveryCommitInProgress = true
        return true
    }

    private fun commitRecoveredProject(onSuccess: () -> Unit) {
        val snapshot = _state.value
        val project = projectForSave(snapshot)
        val document = buildProjectDocument(snapshot, project)
        val fingerprint = projectStateFingerprint(project, document.state)
        val (attempt, status) = savedStateTracker.beginSave(fingerprint)
        applySavedStateStatus(status)

        viewModelScope.launch {
            try {
                val result = documentCoordinator.commitRecovered(document)
                if (result.succeeded) {
                    applySavedProjectMetadata(project)
                    _state.update { it.copy(partialRestore = null) }
                    autoSaveBlockedByRecovery = false
                    applySavedStateStatus(savedStateTracker.saveSucceeded(attempt, currentProjectFingerprint()))
                    applyAutoSaveSettings()
                    onSuccess()
                } else {
                    applySavedStateStatus(savedStateTracker.saveFailed(attempt, currentProjectFingerprint()))
                    showToast(text(R.string.vm_partial_restore_save_failed_toast), ToastSeverity.Error)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                AppLog.e("EditorVM", "Recovered project commit failed", e)
                applySavedStateStatus(savedStateTracker.saveFailed(attempt, currentProjectFingerprint()))
                showToast(text(R.string.vm_partial_restore_save_failed_toast), ToastSeverity.Error)
            } finally {
                recoveryCommitInProgress = false
            }
        }
    }

    private fun restoreLoadedRecovery(recovery: AutoSaveState, recoveredProject: Project? = null) {
        val mediaHealthReport = analyzeMediaHealthForRecovery(recovery)
        _state.update { current ->
            current.copy(
                project = recoveredProject?.takeIf { it.id == current.project.id } ?: current.project,
                tracks = ensureEditorTracks(recovery.tracks.ifEmpty { current.tracks }),
                textOverlays = recovery.textOverlays,
                imageOverlays = recovery.imageOverlays,
                timelineMarkers = recovery.timelineMarkers,
                globalTransitions = recovery.globalTransitions,
                drawingPaths = recovery.drawingPaths,
                playheadMs = recovery.playheadMs,
                chapterMarkers = recovery.chapterMarkers,
                beatMarkers = recovery.beatMarkers,
                v369 = current.v369.copy(transcript = recovery.transcript ?: current.v369.transcript),
                trackedObjects = recovery.trackedObjects.ifEmpty { current.trackedObjects },
                storyboardCards = recovery.storyboardCards.ifEmpty { current.storyboardCards },
                ai = current.ai.copy(usageLedger = recovery.aiUsageLedger),
                export = current.export.copy(
                    config = current.export.config.copy(
                        watermark = recovery.exportWatermark,
                        colorPolicy = recovery.colorPolicy,
                    )
                ),
                media = current.media.copy(
                    healthReport = mediaHealthReport,
                    mediaAssets = recovery.mediaAssets,
                ),
                totalDurationMs = recovery.tracks.maxOfOrNull { t ->
                    t.clips.maxOfOrNull { c -> t.effectiveTimelineEndMs(c) } ?: 0L
                }?.coerceAtLeast(0L) ?: 0L
            )
        }
        _playheadMs.value = recovery.playheadMs
        if (recovery.tracks.flatMap { it.clips }.isNotEmpty()) {
            rebuildPlayerTimeline()
        }
        preloadVisibleWaveforms(_state.value)
        backfillRecoveredManagedMediaAssets(recovery)
        // Restored content may have arrived AFTER the timeline laid out with
        // zero clips. In that race the first setTimelineWidth call saw an
        // empty project and skipped the fit. Fire now so the user opens a
        // restored project to the whole timeline framed, not a tiny window.
        requestInitialFitIfNeeded()
    }

    private fun backfillRecoveredManagedMediaAssets(recovery: AutoSaveState) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = backfillManagedMediaAssetSidecars(appContext, recovery)
            recovery.mediaAssets.forEach { asset ->
                writeManagedMediaAssetAnnotations(appContext, asset)
            }
            if (result.sidecarsCreated > 0) {
                invalidateProjectMediaManifestCache()
                AppLog.i(
                    "EditorViewModel",
                    "Backfilled ${result.sidecarsCreated} media asset sidecar(s) from ${result.referencesScanned} restored reference(s)"
                )
            }
            enqueueMediaHashJob()
        }
    }

    private fun enqueueMediaHashJob() {
        backgroundJobCoordinator.enqueueMediaHashJob()
    }

    private fun applyAutoSaveSettings(settings: AppSettings? = latestSettings) {
        val current = settings ?: return
        latestSettings = current
        val shouldRun = projectId != null &&
            recoveryOpenComplete &&
            !autoSaveBlockedByRecovery &&
            current.autoSaveEnabled
        val intervalSec = if (shouldRun) current.autoSaveIntervalSec else null
        if (lastAutoSaveRunning == shouldRun && lastAutoSaveIntervalSec == intervalSec) {
            return
        }

        lastAutoSaveRunning = shouldRun
        lastAutoSaveIntervalSec = intervalSec
        if (shouldRun) {
            documentCoordinator.startAutoSave(
                projectId ?: _state.value.project.id,
                intervalMs = current.autoSaveIntervalSec * 1000L,
                onSaveResult = { succeeded, request ->
                    viewModelScope.launch {
                        run {
                            val currentFingerprint = currentProjectFingerprint()
                            val attempt = request?.let {
                                SaveAttempt(it.saveToken, it.documentFingerprint)
                            }
                            if (succeeded && request != null && attempt != null) {
                                try {
                                    val status = when (request.writeDisposition) {
                                        com.directorx.editor.engine.AutoSaveWriteDisposition.WRITTEN -> {
                                            if (currentFingerprint == request.documentFingerprint) {
                                                documentCoordinator.saveDatabase(
                                                    ProjectDocumentApplicator.capture(
                                                        project = request.project,
                                                        state = request.state,
                                                    )
                                                )
                                                applySavedProjectMetadata(request.project)
                                            }
                                            savedStateTracker.saveSucceeded(attempt, currentProjectFingerprint())
                                        }
                                        com.directorx.editor.engine.AutoSaveWriteDisposition.UNCHANGED ->
                                            savedStateTracker.saveSucceeded(attempt, currentProjectFingerprint())
                                        com.directorx.editor.engine.AutoSaveWriteDisposition.SUPERSEDED ->
                                            savedStateTracker.saveFailed(attempt, currentProjectFingerprint())
                                    }
                                    applySavedStateStatus(status)
                                } catch (e: Exception) {
                                    if (e is CancellationException) throw e
                                    AppLog.e("EditorVM", "Periodic project save failed", e)
                                    applySavedStateStatus(
                                        savedStateTracker.saveFailed(attempt, currentProjectFingerprint())
                                    )
                                }
                            } else if (attempt != null) {
                                applySavedStateStatus(
                                    savedStateTracker.saveFailed(attempt, currentProjectFingerprint())
                                )
                            } else {
                                applySavedStateStatus(
                                    savedStateTracker.externalSaveFailed(currentProjectFingerprint())
                                )
                            }
                        }
                    }
                }
            ) {
                val s = _state.value
                val project = projectForSave(s)
                val state = buildAutoSaveState(s, project.id)
                val fingerprint = projectStateFingerprint(project, state)
                val (attempt, _) = savedStateTracker.beginSave(fingerprint)
                showSaveIndicator(com.directorx.editor.model.SaveIndicatorState.SAVING)
                AutoSaveRequest(
                    project = project,
                    state = state,
                    saveToken = attempt.token,
                    documentFingerprint = attempt.fingerprint,
                )
            }
        } else {
            documentCoordinator.stopAutoSave()
        }
    }

    /**
     * Request a preview rebuild without blocking the editor thread. Only the
     * newest request is allowed to commit; cancelled composition builds may finish
     * their CPU work, but cannot replace a newer edit's preview.
     */
    private var previewRebuildGeneration = 0L
    // The render key prevents tool mutations from silently leaving a stale preview.
    // UI-only track sizing/collapse/lock state is excluded from the composition identity.
    private var lastScheduledPreviewRenderKey: EditorPreviewRenderKey? = null

    private fun previewRenderKey(state: EditorState = _state.value): EditorPreviewRenderKey =
        EditorPreviewRenderKey(
            tracks = state.tracks.map { track ->
                track.copy(isLocked = false, showWaveform = false, trackHeight = 64, isCollapsed = false)
            },
            trackedObjects = state.trackedObjects,
            exportConfig = state.exportConfig.forProjectPreview(state.project),
            projectAspectRatio = state.project.aspectRatio,
            projectCanvasDimensions = state.project.canvasDimensions,
            projectFrameRate = state.project.frameRate,
            projectTimelineTimebase = state.project.timelineTimebase,
            globalTransitions = state.globalTransitions,
        )

    private fun rebuildPlayerTimeline() {
        schedulePlayerTimelineRebuild(debounceMs = 0L)
    }

    private fun schedulePlayerTimelineRebuild(debounceMs: Long) {
        lastScheduledPreviewRenderKey = previewRenderKey()
        previewRebuildJob?.cancel()
        val generation = ++previewRebuildGeneration
        previewRebuildJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            rebuildPlayerTimelineForGeneration(generation)
        }
    }

    /**
     * AI commits wait for the exact preview graph to be installed. The build is
     * still owned by the same cancellable job slot as manual edits, so a newer
     * manual edit supersedes it rather than allowing an obsolete graph to win.
     */
    private suspend fun rebuildPlayerTimelineAndAwait(): Boolean {
        lastScheduledPreviewRenderKey = previewRenderKey()
        val previousBuild = previewRebuildJob
        previousBuild?.cancel()
        previousBuild?.join()
        val generation = ++previewRebuildGeneration
        var committed = false
        val buildJob = viewModelScope.launch {
            committed = rebuildPlayerTimelineForGeneration(generation)
        }
        previewRebuildJob = buildJob
        buildJob.join()
        if (previewRebuildJob === buildJob) previewRebuildJob = null
        return committed && generation == previewRebuildGeneration
    }

    private suspend fun rebuildPlayerTimelineForGeneration(generation: Long): Boolean {
        if (generation != previewRebuildGeneration) return false
        val livePlayheadMs = _playheadMs.value
        _state.update { state ->
            normalizeTimelineState(state.copy(playheadMs = livePlayheadMs))
        }
        _playheadMs.value = _state.value.playheadMs

        // Relink reports are keyed by clip ID, but editing operations such as
        // split, duplicate, replace and relink can change IDs or source URIs.
        // Never let a report for an old clip/source hide the new clip in preview
        // or block export after the original clip has been replaced/deleted.
        val currentState = _state.value
        val currentMediaSources = buildMap<String, String> {
            fun addClipSources(clips: List<Clip>) {
                clips.forEach { clip ->
                    if (clip.isCompound) {
                        addClipSources(clip.compoundClips)
                    } else {
                        put(clip.id, clip.sourceUri.toString())
                    }
                }
            }
            currentState.tracks.forEach { track -> addClipSources(track.clips) }
            currentState.imageOverlays.forEach { overlay ->
                put(overlay.id, overlay.sourceUri.toString())
            }
        }
        val currentReports = currentState.media.relinkReports
        val reconciledReports = reconcileMediaRelinkReports(currentMediaSources, currentReports)
        if (reconciledReports != currentReports) {
            _state.update { state ->
                state.copy(media = state.media.copy(relinkReports = reconciledReports))
            }
        }
        val hasUnverifiedCurrentMedia = currentMediaSources.any { (id, sourceUri) ->
            reconciledReports[id]?.sourceUri != sourceUri
        }
        if (hasUnverifiedCurrentMedia || reconciledReports != currentReports) {
            mediaRelinkRefreshJob?.cancel()
            mediaRelinkRefreshJob = viewModelScope.launch {
                delay(350L)
                refreshMediaRelinkReports(openPanelOnProblems = false)
            }
        }

        val missingClipIds = reconciledReports
            .filter { it.value.state == MediaRelinkProbe.RelinkState.MISSING }
            .keys
        return try {
            val committed = videoEngine.prepareTimelineAsync(
                tracks = currentState.tracks,
                missingClipIds = missingClipIds,
                startPositionMs = currentState.playheadMs,
                config = currentState.exportConfig.forProjectPreview(currentState.project),
                trackedObjects = currentState.trackedObjects,
                globalTransitions = currentState.globalTransitions,
            )
            if (generation == previewRebuildGeneration && committed) {
                preloadVisibleWaveforms(_state.value)
            }
            committed && generation == previewRebuildGeneration
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // Keep the last working preview and the editable timeline. Report the
            // failed rebuild instead of silently presenting an old preview as new.
            AppLog.e(
                "EditorViewModel",
                "Preview composition rebuild failed; retaining the previous preview",
                error,
            )
            if (generation == previewRebuildGeneration) {
                showToast(
                    text(R.string.vm_preview_refresh_failed_toast),
                    ToastSeverity.Warning,
                )
            }
            false
        }
    }

    private fun preloadVisibleWaveforms(state: EditorState = _state.value) {
        if (!_showWaveforms.value) return
        val loadWindow = visibleWaveformWindow(state)
        state.tracks
            .asSequence()
            .filter { it.type == TrackType.AUDIO && it.showWaveform }
            .flatMap { it.clips.asSequence() }
            .filter { clip ->
                clip.timelineStartMs <= loadWindow.last && clip.timelineEndMs >= loadWindow.first
            }
            .forEach { clip ->
                enqueueWaveformLoad(clip)
            }
    }

    private fun visibleWaveformWindow(state: EditorState): LongRange {
        if (timelineWidthPx > 0f) {
            val pixelsPerMs = (state.zoomLevel * TIMELINE_BASE_SCALE).coerceAtLeast(0.001f)
            val visibleDurationMs = (timelineWidthPx / pixelsPerMs).roundToLong().coerceAtLeast(1L)
            val startMs = (state.scrollOffsetMs - WAVEFORM_PRELOAD_PADDING_MS).coerceAtLeast(0L)
            val endMs = state.scrollOffsetMs + visibleDurationMs + WAVEFORM_PRELOAD_PADDING_MS
            return startMs..endMs
        }

        val fallbackCenterMs = maxOf(state.scrollOffsetMs, _playheadMs.value)
        val startMs = (fallbackCenterMs - WAVEFORM_FALLBACK_WINDOW_MS).coerceAtLeast(0L)
        val endMs = fallbackCenterMs + WAVEFORM_FALLBACK_WINDOW_MS
        return startMs..endMs
    }

    private fun enqueueWaveformLoad(clip: Clip) {
        val clipId = clip.id
        val identity = clip.timelineMediaJobIdentity()
        val currentClip = _state.value.tracks
            .asSequence()
            .flatMap { it.clips.asSequence() }
            .firstOrNull { it.id == clipId }
        if (!shouldApplyMediaJobResult(identity, currentClip?.timelineMediaJobIdentity())) return

        val loadedIdentity = loadedWaveformIdentities[clipId]
        if (_state.value.waveforms.containsKey(clipId) && loadedIdentity == identity) return
        if (_state.value.waveforms.containsKey(clipId) && loadedIdentity != identity) {
            _state.update { state ->
                if (state.waveforms.containsKey(clipId)) {
                    state.copy(waveforms = state.waveforms - clipId)
                } else {
                    state
                }
            }
            loadedWaveformIdentities.remove(clipId)
        }

        val existing = waveformLoadJobs[clipId]
        if (existing?.identity == identity && existing.job?.isActive == true) return
        existing?.job?.cancel()

        val handle = WaveformLoadHandle(identity)
        waveformLoadJobs[clipId] = handle
        handle.job = viewModelScope.launch {
            try {
                val waveform = audioEngine.extractWaveform(identity.sourceUri.toUri()).toList()
                var shouldRefreshSuggestion = false
                var accepted = false
                _state.update { state ->
                    val currentIdentity = state.tracks
                        .asSequence()
                        .flatMap { it.clips.asSequence() }
                        .firstOrNull { it.id == clipId }
                        ?.timelineMediaJobIdentity()
                    if (!shouldApplyMediaJobResult(identity, currentIdentity) ||
                        state.waveforms.containsKey(clipId) && loadedWaveformIdentities[clipId] == identity
                    ) {
                        state
                    } else {
                        accepted = true
                        shouldRefreshSuggestion = state.selectedClipId == clipId
                        loadedWaveformIdentities[clipId] = identity
                        state.copy(waveforms = state.waveforms + (clipId to waveform))
                    }
                }
                if (accepted && shouldRefreshSuggestion) {
                    generateAiSuggestion(clipId)
                } else if (!accepted && waveformLoadJobs[clipId] === handle) {
                    // The timeline changed while extraction was in flight. Queue the
                    // current identity immediately so a trim/relink does not wait for
                    // another viewport event to recover its waveform.
                    preloadVisibleWaveforms(_state.value)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.w("EditorViewModel", "Waveform extraction failed for $clipId", e)
            } finally {
                waveformLoadJobs.remove(clipId, handle)
            }
        }
    }

    private fun cancelWaveformLoads(clipIds: Set<String>? = null) {
        waveformLoadJobs.forEach { (clipId, handle) ->
            if (clipIds == null || clipId in clipIds) {
                handle.job?.cancel()
                waveformLoadJobs.remove(clipId, handle)
            }
        }
    }

    private var previewRebuildJob: Job? = null
    private var extendedTrimPreviewJob: Job? = null

    private fun refreshExtendedTrimPreview() {
        if (extendedTrimPreviewJob?.isActive == true) return
        extendedTrimPreviewJob = viewModelScope.launch {
            delay(100L)
            rebuildPlayerTimeline()
            extendedTrimPreviewJob = null
        }
    }

    /** Debounce composition graph replacement during slider and gesture updates. */
    private fun updatePreview() {
        schedulePlayerTimelineRebuild(debounceMs = 100L)
    }

    /**
     * Enqueue background proxy generation via WorkManager.
     * Called after importing high-res clips when proxy editing is enabled.
     */
    fun enqueueProxyGeneration(
        clipId: String,
        sourceUri: Uri,
        width: Int,
        height: Int,
        mediaVersion: String,
    ) {
        backgroundJobCoordinator.enqueueProxyGeneration(
            clipId = clipId,
            sourceUri = sourceUri,
            width = width,
            height = height,
            mediaVersion = mediaVersion,
        )
    }

    // --- Background Media Ingest ---
    fun enqueueMediaIngest(sourceUri: Uri, mediaType: String, displayName: String) {
        backgroundJobCoordinator.enqueueMediaIngest(
            sourceUri = sourceUri,
            mediaType = mediaType,
            displayName = displayName,
            callbacks = EditorBackgroundJobCoordinator.IngestCallbacks(
                onQueued = { pending ->
                    _state.update { state ->
                        state.copyMedia { media ->
                            media.copy(pendingIngests = media.pendingIngests + pending)
                        }
                    }
                },
                onProgress = ::updateIngestProgress,
                onSucceeded = { workId, managedUri, type ->
                    removeIngest(workId)
                    val trackType = when {
                        type.startsWith("audio") -> TrackType.AUDIO
                        type.startsWith("image") -> TrackType.OVERLAY
                        else -> TrackType.VIDEO
                    }
                    addClipToTrack(managedUri, trackType)
                },
                onFailed = { workId, error ->
                    removeIngest(workId)
                    if (error != null) AppLog.w("EditorViewModel", "Media import failed: $error")
                    showToast(text(R.string.editor_import_failed_toast))
                },
                onCancelled = ::removeIngest,
            ),
        )
    }

    fun cancelMediaIngest(workId: String) {
        backgroundJobCoordinator.cancelMediaIngest(workId) {
            removeIngest(workId)
            showToast(text(R.string.vm_import_cancelled_toast))
        }
    }

    private fun updateIngestProgress(workId: String, progress: Float) {
        _state.update { state ->
            state.copyMedia { media ->
                media.copy(
                    pendingIngests = media.pendingIngests.map { ingest ->
                        if (ingest.workId == workId) ingest.copy(progress = progress) else ingest
                    }
                )
            }
        }
    }

    private fun removeIngest(workId: String) {
        _state.update { state ->
            state.copyMedia { media ->
                media.copy(pendingIngests = media.pendingIngests.filter { it.workId != workId })
            }
        }
    }

    // --- Clip Editing (delegated) ---
    fun addClipToTrack(uri: Uri, trackType: TrackType = TrackType.VIDEO) {
        setTool(EditorTool.NONE)
        clipEditingDelegate.addClipToTrack(uri, trackType)
    }
    fun addMediaSequence(items: List<SequenceMediaItem>) {
        if (items.isEmpty()) return
        setTool(EditorTool.NONE)
        clipEditingDelegate.addMediaSequence(items)
    }
    fun relinkMedia(oldUri: Uri, newUri: Uri) {
        val key = oldUri.toString()
        val snapshot = _state.value
        val hasClipReferences = snapshot.tracks.any { track ->
            collectLeafMediaClips(track.clips).any { clip -> clip.sourceUri.toString() == key }
        }
        val hasOverlayReferences = snapshot.imageOverlays.any { overlay -> overlay.sourceUri.toString() == key }
        if (hasClipReferences || !hasOverlayReferences) {
            clipEditingDelegate.relinkMedia(oldUri, newUri)
        }
        if (hasOverlayReferences) {
            relinkImageOverlayMedia(oldUri, newUri)
        }
    }

    private fun relinkImageOverlayMedia(oldUri: Uri, newUri: Uri) {
        viewModelScope.launch {
            val oldKey = oldUri.toString()
            val affected = _state.value.imageOverlays.filter { it.sourceUri.toString() == oldKey }
            if (affected.isEmpty()) return@launch
            when (val result = overlayAssetStore.importImageOverlay(newUri, affected.first().type)) {
                is OverlayAssetImportResult.Imported -> {
                    val affectedIds = affected.map { it.id }.toSet()
                    if (_state.value.imageOverlays.none { it.id in affectedIds }) return@launch
                    saveUndoState("Relink image overlay")
                    _state.update { current ->
                        current.copy(
                            imageOverlays = current.imageOverlays.map { overlay ->
                                if (overlay.id in affectedIds) {
                                    overlay.copy(sourceUri = result.uri, type = result.type)
                                } else {
                                    overlay
                                }
                            }
                        )
                    }
                    saveProject()
                    refreshMediaRelinkReports(openPanelOnProblems = false)
                    showToast(appContext.getString(R.string.media_overlay_relinked_toast))
                }
                is OverlayAssetImportResult.Rejected -> {
                    showToast(result.userMessage, ToastSeverity.Warning)
                }
            }
        }
    }
    fun selectClip(clipId: String?, trackId: String? = null) {
        clipEditingDelegate.selectClip(clipId, trackId)
        generateAiSuggestion(clipId)
    }
    fun deleteSelectedClip() = clipEditingDelegate.deleteSelectedClip()
    fun liftSelectedClip() = clipEditingDelegate.liftSelectedClip()
    fun duplicateSelectedClip() = clipEditingDelegate.duplicateSelectedClip()
    fun mergeWithNextClip() = clipEditingDelegate.mergeWithNextClip()
    fun splitClipAtPlayhead() = clipEditingDelegate.splitClipAtPlayhead()
    fun beginTrim() = clipEditingDelegate.beginTrim()
    fun trimClip(clipId: String, newTrimStartMs: Long? = null, newTrimEndMs: Long? = null) = clipEditingDelegate.trimClip(clipId, newTrimStartMs, newTrimEndMs)
    fun endTrim() {
        extendedTrimPreviewJob?.cancel()
        extendedTrimPreviewJob = null
        clipEditingDelegate.endTrim()
    }
    fun cancelTrim() {
        extendedTrimPreviewJob?.cancel()
        extendedTrimPreviewJob = null
        clipEditingDelegate.endTrim(commit = false)
    }
    fun beginSpeedChange() = clipEditingDelegate.beginSpeedChange()
    fun setClipSpeed(clipId: String, speed: Float) = clipEditingDelegate.setClipSpeed(clipId, speed)
    fun endSpeedChange() = clipEditingDelegate.endSpeedChange()
    fun setClipReversed(clipId: String, reversed: Boolean) = clipEditingDelegate.setClipReversed(clipId, reversed)
    fun reorderClip(clipId: String, targetIndex: Int) = clipEditingDelegate.reorderClip(clipId, targetIndex)
    fun moveClipToTrack(clipId: String, targetTrackId: String) = clipEditingDelegate.moveClipToTrack(clipId, targetTrackId)
    fun splitAtPlayhead() = splitClipAtPlayhead()

    fun copyClipEffects() {
        val state = _state.value
        val selectedId = state.selectedClipId ?: return
        val clip = state.tracks.flatMap { it.clips }.find { it.id == selectedId } ?: return
        if (clip.effects.isEmpty()) return
        _state.update { it.copy(copiedEffects = clip.effects) }
    }

    fun pasteClipEffects() {
        val state = _state.value
        val selectedId = state.selectedClipId ?: return
        if (state.copiedEffects.isEmpty()) return
        saveUndoState("Paste effects")
        // Generate new effect IDs OUTSIDE the _state.update {} closure so that a CAS retry
        // doesn't allocate a fresh UUID set on each attempt. Without this, intermediate
        // closure executions would mint different IDs than the final committed state — fine
        // for in-state consistency but bad for any logging/snapshot observer that captures
        // the first attempt.
        val freshEffects = state.copiedEffects.map { it.copy(id = java.util.UUID.randomUUID().toString()) }
        _state.update { s ->
            s.copy(tracks = s.tracks.map { track ->
                track.copy(clips = track.clips.map { clip ->
                    if (clip.id == selectedId) {
                        val existingTypes = clip.effects.map { it.type }.toSet()
                        val newEffects = freshEffects.filter { it.type !in existingTypes }
                        clip.copy(effects = clip.effects + newEffects)
                    } else clip
                })
            })
        }
        saveProject()
    }

    fun setClipLabel(clipId: String, label: ClipLabel) {
        saveUndoState("Change clip label")
        _state.update { state ->
            state.copy(tracks = state.tracks.map { track ->
                track.copy(clips = track.clips.map { clip ->
                    if (clip.id == clipId) clip.copy(clipLabel = label) else clip
                })
            })
        }
        rebuildTimeline()
        saveProject()
    }

    // --- Effects & Transitions (delegated) ---
    fun addEffect(clipId: String, effect: Effect) = effectsDelegate.addEffect(clipId, effect)
    fun beginEffectAdjust() = effectsDelegate.beginEffectAdjust()
    fun endEffectAdjust() = effectsDelegate.endEffectAdjust()
    fun updateEffect(clipId: String, effectId: String, params: Map<String, Float>) = effectsDelegate.updateEffect(clipId, effectId, params)
    fun toggleEffectEnabled(clipId: String, effectId: String) = effectsDelegate.toggleEffectEnabled(clipId, effectId)
    fun removeEffect(clipId: String, effectId: String) = effectsDelegate.removeEffect(clipId, effectId)
    fun copyEffects() = effectsDelegate.copyEffects()
    fun pasteEffects() = effectsDelegate.pasteEffects()
    fun setTransition(clipId: String, transition: Transition?) = effectsDelegate.setTransition(clipId, transition)
    fun beginTransitionDurationChange() = effectsDelegate.beginTransitionDurationChange()
    fun setTransitionDuration(clipId: String, durationMs: Long) = effectsDelegate.setTransitionDuration(clipId, durationMs)
    fun setTransitionEasing(clipId: String, easing: TransitionEasing) = effectsDelegate.setTransitionEasing(clipId, easing)

    // --- Fonts ---
    fun getImportedFonts(): List<Pair<String, String>> =
        fontRegistry.listImportedFonts().map { fontRegistry.fontFamilyKey(it.fileName) to it.displayName }

    fun importFont(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = fontRegistry.importFont(uri)
            if (result != null) {
                showToast(text(R.string.vm_imported_media_toast, result.displayName))
            } else {
                showToast(text(R.string.vm_invalid_font_toast))
            }
        }
    }

    // --- Overlays & Markers (delegated) ---
    fun addTextOverlay(text: TextOverlay) = overlayDelegate.addTextOverlay(text)
    fun updateTextOverlay(textOverlay: TextOverlay) = overlayDelegate.updateTextOverlay(textOverlay)
    fun removeTextOverlay(id: String) = overlayDelegate.removeTextOverlay(id)
    fun addImageOverlay(uri: Uri, type: ImageOverlayType = ImageOverlayType.STICKER) {
        viewModelScope.launch {
            when (val result = overlayAssetStore.importImageOverlay(uri, type)) {
                is OverlayAssetImportResult.Imported -> {
                    overlayDelegate.addImageOverlay(result.uri, result.type)
                    refreshMediaRelinkReports(openPanelOnProblems = false)
                }
                is OverlayAssetImportResult.Rejected -> {
                    showToast(result.userMessage, ToastSeverity.Warning)
                }
            }
        }
    }
    fun updateImageOverlay(id: String, positionX: Float? = null, positionY: Float? = null, scale: Float? = null, rotation: Float? = null, opacity: Float? = null) = overlayDelegate.updateImageOverlay(id, positionX, positionY, scale, rotation, opacity)
    fun removeImageOverlay(id: String) = overlayDelegate.removeImageOverlay(id)
    fun addTimelineMarker(label: String = "", color: MarkerColor = MarkerColor.BLUE) = overlayDelegate.addTimelineMarker(label, color)
    fun deleteTimelineMarker(id: String) = overlayDelegate.deleteTimelineMarker(id)
    fun applyCutList(text: String) = overlayDelegate.applyCutList(text)

    fun jumpToNextMarker() {
        val current = _playheadMs.value
        val next = _state.value.timelineMarkers.firstOrNull { it.timeMs > current + 50 }
        if (next != null) seekTo(next.timeMs) else showToast(text(R.string.vm_no_next_marker_toast))
    }

    fun jumpToPrevMarker() {
        val current = _playheadMs.value
        val prev = _state.value.timelineMarkers.lastOrNull { it.timeMs < current - 50 }
        if (prev != null) seekTo(prev.timeMs) else showToast(text(R.string.vm_no_prev_marker_toast))
    }

    fun addTrack(type: TrackType) {
        saveUndoState("Add track")
        _state.update { state ->
            val nextIndex = state.tracks.size
            state.copy(tracks = state.tracks + Track(type = type, index = nextIndex))
        }
        saveProject()
    }

    fun toggleTrackMute(trackId: String) {
        _state.update { state ->
            val tracks = state.tracks.map { track ->
                if (track.id == trackId) track.copy(isMuted = !track.isMuted) else track
            }
            state.copy(tracks = tracks)
        }
        rebuildPlayerTimeline()
        saveProject()
    }

    fun toggleTrackVisibility(trackId: String) {
        _state.update { state ->
            val tracks = state.tracks.map { track ->
                if (track.id == trackId) track.copy(isVisible = !track.isVisible) else track
            }
            state.copy(tracks = tracks)
        }
        rebuildPlayerTimeline()
        saveProject()
    }

    fun toggleTrackLock(trackId: String) {
        _state.update { state ->
            val tracks = state.tracks.map { track ->
                if (track.id == trackId) track.copy(isLocked = !track.isLocked) else track
            }
            state.copy(tracks = tracks)
        }
        saveProject()
    }

    // Playback
    fun togglePlayPause() = togglePlayback()
    fun togglePlayback() {
        if (playbackCoordinator.isPlaybackRequested() && !playbackCoordinator.isPlaybackEnded()) {
            playbackCoordinator.pause()
            _state.update { it.copy(isPlaying = false, isPlaybackRequested = false) }
        } else {
            val missingCount = _state.value.media.relinkReports
                .values.count { it.state == MediaRelinkProbe.RelinkState.MISSING }
            if (missingCount > 0) {
                showToast(
                    if (missingCount == 1) "1 clip source is missing — it will appear as a gap"
                    else "$missingCount clip sources are missing — they will appear as gaps",
                    ToastSeverity.Warning
                )
            }
            val currentPlayheadMs = _playheadMs.value
            val playhead = playbackStartPosition(
                playheadMs = currentPlayheadMs,
                totalDurationMs = _state.value.totalDurationMs
            )
            val restartSession = playhead != currentPlayheadMs
            if (restartSession) {
                _playheadMs.value = playhead
                _state.update { it.copy(playheadMs = playhead) }
            }
            // CompositionPlayer owns the whole absolute timeline, including gaps on
            // one sequence while another visual or audio lane remains active.
            _state.update { it.copy(isPlaybackRequested = true) }
            playbackCoordinator.playFromTimelinePosition(playhead, restartSession)
        }
    }

    fun toggleLoop() {
        val newLooping = !_state.value.isLooping
        playbackCoordinator.setLooping(newLooping)
        _state.update { it.copy(isLooping = newLooping) }
    }

    private var isScrubbing = false
    private var scrubSeekJob: kotlinx.coroutines.Job? = null

    private fun quantizeProjectTimeMs(timeMs: Long): Long =
        _state.value.project.timelineTimebase.snapMs(timeMs)

    private fun quantizeProjectDurationMs(durationMs: Long): Long {
        val sign = if (durationMs < 0L) -1L else 1L
        return sign * _state.value.project.timelineTimebase.snapMs(kotlin.math.abs(durationMs))
    }

    private fun previousProjectFrameTimeMs(boundaryMs: Long): Long {
        val timebase = _state.value.project.timelineTimebase
        val boundaryFrame = timebase.frameIndexAt(boundaryMs)
        return timebase.timeMsAt((boundaryFrame - 1L).coerceAtLeast(0L))
    }

    fun seekTo(positionMs: Long) {
        val clamped = quantizeProjectTimeInRange(positionMs, _state.value.totalDurationMs)
        _playheadMs.value = clamped
        if (isScrubbing) {
            // During scrub: debounce ExoPlayer seeks to every 80ms, skip full state copy
            scrubSeekJob?.cancel()
            scrubSeekJob = viewModelScope.launch {
                kotlinx.coroutines.delay(80)
                playbackCoordinator.seekTo(clamped)
            }
            return
        }
        playbackCoordinator.seekTo(clamped)
        _state.update { it.copy(playheadMs = clamped) }
        if (_state.value.panels.isOpen(PanelId.SCOPES)) updateScopeFrame()
    }

    private fun quantizeProjectTimeInRange(positionMs: Long, maximumMs: Long): Long {
        val timebase = _state.value.project.timelineTimebase
        val maximumFrame = timebase.frameIndexAtOrBefore(maximumMs)
        val requestedFrame = timebase.frameIndexAt(positionMs)
        return timebase.timeMsAt(requestedFrame.coerceIn(0L, maximumFrame))
    }

    /** Enable scrubbing mode during timeline drag for smoother seeking. */
    fun beginScrub() {
        isScrubbing = true
        playbackCoordinator.setScrubbingMode(true)
    }
    fun endScrub() {
        isScrubbing = false
        scrubSeekJob?.cancel()
        scrubSeekJob = null
        playbackCoordinator.setScrubbingMode(false)
        val pos = _playheadMs.value
        playbackCoordinator.seekTo(pos)
        _state.update { it.copy(playheadMs = pos) }
    }

    fun updatePlayheadPosition(positionMs: Long) {
        _playheadMs.value = positionMs
        if (!isScrubbing) {
            _state.update { it.copy(playheadMs = positionMs) }
        }
    }

    // Zoom
    fun setZoomLevel(zoom: Float) {
        _state.update { state ->
            val updatedState = state.copy(zoomLevel = TimelineToolbarPolicy.clampZoom(zoom))
            updatedState.copy(
                scrollOffsetMs = clampTimelineScrollOffset(updatedState.scrollOffsetMs, updatedState)
            )
        }
        preloadVisibleWaveforms(_state.value)
    }

    fun setScrollOffset(offsetMs: Long) {
        _state.update { state ->
            state.copy(scrollOffsetMs = clampTimelineScrollOffset(offsetMs, state))
        }
        preloadVisibleWaveforms(_state.value)
    }

    /**
     * Compute and apply the zoom level that makes the entire project duration fit
     * inside the current timeline viewport, and reset scroll to zero. Used on first
     * clip add and on project load so the user doesn't open the editor to a timeline
     * that shows only a few seconds of a long video.
     *
     * No-op when the timeline hasn't laid out yet (width=0) or there's no content.
     */
    fun fitTimelineToWindow() {
        val width = timelineWidthPx
        val state = _state.value
        val duration = state.totalDurationMs
        if (width <= 0f || duration <= 0L) return
        // 0.92 leaves ~8% headroom so the last clip doesn't butt up against the edge.
        val fit = (width / duration.toFloat() / TIMELINE_BASE_SCALE * 0.92f)
            .let(TimelineToolbarPolicy::clampZoom)
        _state.update { s -> s.copy(zoomLevel = fit, scrollOffsetMs = 0L) }
        preloadVisibleWaveforms(_state.value)
    }

    // Tool selection
    fun setTool(tool: EditorTool) {
        // Disable scrubbing mode when leaving trim tool
        if (_state.value.currentTool == EditorTool.TRIM && tool != EditorTool.TRIM) {
            playbackCoordinator.setScrubbingMode(false)
        }
        _state.update {
            it.copy(
                currentTool = tool,
                selectedTimelineRange = if (tool == EditorTool.MUTE_RANGE) {
                    it.selectedTimelineRange
                } else {
                    null
                },
            )
        }
    }

    fun beginTimelineRangeSelection() {
        pauseIfPlaying()
        _state.update {
            it.copy(
                currentTool = EditorTool.MUTE_RANGE,
                selectedTimelineRange = null,
            )
        }
    }

    fun clearTimelineRangeSelection() {
        _state.update { it.copy(selectedTimelineRange = null) }
    }

    fun updateTimelineRange(startMs: Long, endMs: Long) {
        if (_state.value.currentTool != EditorTool.MUTE_RANGE) return
        val start = minOf(startMs, endMs).coerceAtLeast(0L)
        val end = maxOf(startMs, endMs).coerceAtMost(_state.value.totalDurationMs)
        if (end <= start) return
        _state.update {
            it.copy(selectedTimelineRange = TimelineRange(start, end))
        }
    }

    /** Apply the selected interval as volume keyframes without changing clip boundaries. */
    fun muteSelectedTimelineRange() {
        val state = _state.value
        val range = state.selectedTimelineRange ?: return
        val audioClipIds = state.tracks.flatMap { track ->
            track.clips.filter { clip ->
                track.type == TrackType.AUDIO ||
                    (track.type == TrackType.VIDEO || track.type == TrackType.OVERLAY) && clipHasAudio(clip)
            }
        }.mapTo(mutableSetOf()) { it.id }
        val result = muteTimelineRange(state.tracks, range, audioClipIds)
        if (result.changedClipCount == 0) {
            showToast(text(R.string.vm_mute_range_no_audio_toast), ToastSeverity.Warning)
            return
        }

        saveUndoState("Mute range")
        _state.update {
            it.copy(
                tracks = result.tracks,
                currentTool = EditorTool.NONE,
                selectedTimelineRange = null,
            )
        }
        rebuildPlayerTimeline()
        saveProject()
        showToast(text(R.string.vm_mute_range_applied_toast, result.changedClipCount))
    }

    // Panel mutual exclusion — atomic dismiss-and-show in single state update
    private fun pauseIfPlaying() {
        if (playbackCoordinator.isPlaybackRequested()) {
            playbackCoordinator.pause()
            _state.update { it.copy(isPlaying = false, isPlaybackRequested = false) }
        }
    }

    @Volatile private var cachedClipToTrackMap: Map<String, String> = emptyMap()
    @Volatile private var cachedClipToTrackTracksIdentity: List<Track>? = null

    private fun clipToTrackMap(tracks: List<Track>): Map<String, String> {
        if (tracks === cachedClipToTrackTracksIdentity) return cachedClipToTrackMap
        val map = mutableMapOf<String, String>()
        tracks.forEach { track -> track.clips.forEach { clip -> map[clip.id] = track.id } }
        cachedClipToTrackMap = map
        cachedClipToTrackTracksIdentity = tracks
        return map
    }

    private fun normalizeSelectionState(state: EditorState, tracks: List<Track> = state.tracks): EditorState {
        val clipToTrackId = clipToTrackMap(tracks)

        val validSelectedIds = state.selectedClipIds.filter { clipToTrackId.containsKey(it) }.toSet()
        val validSelectedClipId = state.selectedClipId?.takeIf { clipToTrackId.containsKey(it) }

        val normalizedSelectedIds = when {
            validSelectedClipId != null && validSelectedIds.isEmpty() -> setOf(validSelectedClipId)
            validSelectedClipId != null && validSelectedIds.size == 1 && validSelectedClipId !in validSelectedIds -> {
                setOf(validSelectedClipId)
            }
            else -> validSelectedIds
        }
        val normalizedSelectedClipId = when {
            validSelectedClipId != null && (normalizedSelectedIds.isEmpty() || validSelectedClipId in normalizedSelectedIds) -> {
                validSelectedClipId
            }
            normalizedSelectedIds.size == 1 -> normalizedSelectedIds.first()
            else -> null
        }
        // When a clip is selected, the track follows it. Otherwise preserve an
        // existing track (header/empty-track) selection as long as that track
        // still exists, so undo/redo restores a track-only selection instead of
        // silently clearing it.
        val normalizedSelectedTrackId = normalizedSelectedClipId?.let { clipToTrackId[it] }
            ?: state.selectedTrackId?.takeIf { trackId -> tracks.any { it.id == trackId } }

        return if (
            normalizedSelectedIds == state.selectedClipIds &&
            normalizedSelectedClipId == state.selectedClipId &&
            normalizedSelectedTrackId == state.selectedTrackId
        ) {
            state
        } else {
            state.copy(
                selectedClipIds = normalizedSelectedIds,
                selectedClipId = normalizedSelectedClipId,
                selectedTrackId = normalizedSelectedTrackId
            )
        }
    }

    private fun dismissedPanelState(state: EditorState) = normalizeSelectionState(
        state.copy(
            ai = state.ai.copy(
                noiseAnalysisResult = null,
                cutAssistantReview = null
            ),
            selectedMaskId = null,
            isDrawingMode = false
        ).copyPanel { panel ->
            panel.copy(
                panels = panel.panels.closeAll(),
                selectedEffectId = null,
                editingTextOverlayId = null
            )
        }
    )

    fun dismissAllPanels() { _state.update { dismissedPanelState(it) } }

    // --- Clip update helpers ---
    private inline fun updateClipById(clipId: String, crossinline transform: (Clip) -> Clip) {
        _state.update { s ->
            s.copy(tracks = s.tracks.map { track ->
                track.copy(clips = track.clips.map { clip ->
                    if (clip.id == clipId) transform(clip) else clip
                })
            })
        }
    }

    private inline fun updateSelectedClip(crossinline transform: (Clip) -> Clip): Boolean {
        val clipId = _state.value.selectedClipId ?: return false
        updateClipById(clipId, transform)
        return true
    }

    // Generic panel show/hide — standard panels use these directly
    private fun requireAdvancedKeyframes(): Boolean {
        if (entitlementStore.snapshot.value.allows(EntitlementFeature.ADVANCED_KEYFRAMES)) return true
        showToast(text(R.string.vm_advanced_keyframes_plus_pro_required))
        return false
    }

    fun showPanel(panel: PanelId) {
        if ((panel == PanelId.KEYFRAME_EDITOR || panel == PanelId.SPEED_CURVE) &&
            !requireAdvancedKeyframes()
        ) return
        pauseIfPlaying()
        _state.update {
            dismissedPanelState(it).copyPanel { panelState ->
                panelState.copy(panels = panelState.panels.closeAll().open(panel))
            }
        }
    }
    fun hidePanel(panel: PanelId) {
        _state.update { current ->
            // A delayed close callback from an exiting panel must not close a
            // different panel that has since become active.
            if (!current.panels.isOpen(panel)) {
                current
            } else {
                current.copyPanel { panelState ->
                    panelState.copy(panels = panelState.panels.closeAll())
                }
            }
        }
    }

    // Standard panel toggles
    fun showMediaPicker() = showPanel(PanelId.MEDIA_PICKER)
    fun hideMediaPicker() = hidePanel(PanelId.MEDIA_PICKER)
    fun showEffectsPanel() = showPanel(PanelId.EFFECTS)
    fun hideEffectsPanel() = hidePanel(PanelId.EFFECTS)
    fun showTransitionPicker() = showPanel(PanelId.TRANSITION_PICKER)
    fun hideTransitionPicker() = hidePanel(PanelId.TRANSITION_PICKER)
    fun showAudioPanel() = showPanel(PanelId.AUDIO)
    fun hideAudioPanel() = hidePanel(PanelId.AUDIO)
    fun showAiToolsPanel() = showPanel(PanelId.AI_TOOLS)
    fun hideAiToolsPanel() {
        aiToolsDelegate.cancelTapToSegment()
        hidePanel(PanelId.AI_TOOLS)
    }
    fun showTransformPanel() = showPanel(PanelId.TRANSFORM)
    fun hideTransformPanel() = hidePanel(PanelId.TRANSFORM)
    fun showCropPanel() = showPanel(PanelId.CROP)
    fun hideCropPanel() = hidePanel(PanelId.CROP)
    fun showVoiceoverPanel() = showPanel(PanelId.VOICEOVER_RECORDER)

    // Non-standard panel methods (side effects beyond show/hide)
    fun showExportSheet() {
        // Publish the requested UI transition before touching playback/export engine
        // state. Those engine operations emit their own flows and must never delay
        // the editor panel becoming visible in response to the toolbar action.
        _state.update { current ->
            val defaultDisclosure = AiUsageLedger.discloseToggleDefaultOn(current.aiUsageLedger)
            dismissedPanelState(current).openExportSheet(defaultDisclosure)
        }
        pauseIfPlaying()
        videoEngine.resetExportState()
        // Playback/export engine callbacks can publish state while the toolbar
        // action is being handled. Preserve the user's explicit panel request
        // after those side effects; only reopen when a callback closed it.
        _state.update { current ->
            if (current.panels.isOpen(PanelId.EXPORT_SHEET)) {
                current
            } else {
                val defaultDisclosure = AiUsageLedger.discloseToggleDefaultOn(current.aiUsageLedger)
                dismissedPanelState(current).openExportSheet(defaultDisclosure)
            }
        }
    }
    fun hideExportSheet() {
        _state.update { s ->
            val restored = s.savedExportConfig
            s.copy(
                panel = s.panel.copy(
                    panels = s.panels.close(PanelId.EXPORT_SHEET)
                ),
                export = s.export.copy(
                    config = restored ?: s.exportConfig,
                    savedConfig = null
                )
            )
        }
    }
    fun showTextEditor() {
        pauseIfPlaying()
        _state.update {
            dismissedPanelState(it).copyPanel { panel ->
                panel.copy(
                    panels = panel.panels.closeAll().open(PanelId.TEXT_EDITOR),
                    editingTextOverlayId = null
                )
            }
        }
    }
    fun editTextOverlay(id: String) {
        pauseIfPlaying()
        _state.update {
            dismissedPanelState(it).copyPanel { panel ->
                panel.copy(
                    panels = panel.panels.closeAll().open(PanelId.TEXT_EDITOR),
                    editingTextOverlayId = id
                )
            }
        }
    }
    fun hideTextEditor() {
        _state.update {
            it.copyPanel { panel ->
                panel.copy(
                    panels = panel.panels.close(PanelId.TEXT_EDITOR),
                    editingTextOverlayId = null
                )
            }
        }
    }
    fun hideVoiceoverPanel() {
        if (_state.value.isRecordingVoiceover) stopVoiceover()
        voiceoverDurationJob?.cancel()
        hidePanel(PanelId.VOICEOVER_RECORDER)
    }
    fun selectEffect(effectId: String?) {
        _state.update { it.copyPanel { panel -> panel.copy(selectedEffectId = effectId) } }
    }
    fun clearSelectedEffect() {
        _state.update { it.copyPanel { panel -> panel.copy(selectedEffectId = null) } }
    }

    // --- Color Grading (delegated) ---
    fun showColorGrading() = colorGradingDelegate.showColorGrading()
    fun hideColorGrading() = colorGradingDelegate.hideColorGrading()
    fun beginColorGradeAdjust() = colorGradingDelegate.beginColorGradeAdjust()
    fun endColorGradeAdjust() = colorGradingDelegate.endColorGradeAdjust()
    fun updateClipColorGrade(colorGrade: ColorGrade) = colorGradingDelegate.updateClipColorGrade(colorGrade)
    // showLutPicker exposed via getter above (line 333)
    fun importLut() = colorGradingDelegate.importLut()
    fun onLutPickerDismissed() = colorGradingDelegate.onLutPickerDismissed()
    fun onLutFileSelected(uri: Uri) = colorGradingDelegate.onLutFileSelected(uri)
    fun setClipLut(lutPath: String) = colorGradingDelegate.setClipLut(lutPath)

    // --- Audio Mixer (delegated) ---
    fun showAudioMixer() = audioMixerDelegate.showAudioMixer()
    fun hideAudioMixer() = audioMixerDelegate.hideAudioMixer()
    fun beginVolumeAdjust() = audioMixerDelegate.beginVolumeAdjust()
    fun endVolumeAdjust() = audioMixerDelegate.endVolumeAdjust()
    fun setTrackVolume(trackId: String, volume: Float) = audioMixerDelegate.setTrackVolume(trackId, volume)
    fun beginPanAdjust() = audioMixerDelegate.beginPanAdjust()
    fun endPanAdjust() = audioMixerDelegate.endPanAdjust()
    fun setTrackPan(trackId: String, pan: Float) = audioMixerDelegate.setTrackPan(trackId, pan)
    fun toggleTrackSolo(trackId: String) = audioMixerDelegate.toggleTrackSolo(trackId)
    fun addTrackAudioEffect(trackId: String, type: AudioEffectType) = audioMixerDelegate.addTrackAudioEffect(trackId, type)
    fun removeTrackAudioEffect(trackId: String, effectId: String) = audioMixerDelegate.removeTrackAudioEffect(trackId, effectId)
    fun updateTrackAudioEffectParam(trackId: String, effectId: String, param: String, value: Float) = audioMixerDelegate.updateTrackAudioEffectParam(trackId, effectId, param, value)
    fun detectBeats() = audioMixerDelegate.detectBeats()

    // --- Keyframe Editor ---
    fun showKeyframeEditor() {
        if (!requireAdvancedKeyframes()) return
        val currentState = _state.value
        val selectedClipId = currentState.selectedClipId
            ?: currentState.selectedClipIds.singleOrNull()
            ?: return
        pauseIfPlaying()
        _state.update { current ->
            val clipStillExists = current.tracks.any { track ->
                track.clips.any { clip -> clip.id == selectedClipId }
            }
            if (!clipStillExists) {
                current
            } else {
                // Preserve the clip selection while switching to the clip-scoped editor.
                current.copy(
                    selectedClipId = selectedClipId,
                    selectedClipIds = current.selectedClipIds.ifEmpty { setOf(selectedClipId) },
                    selectedMaskId = null,
                    isDrawingMode = false
                ).copyPanel { panel ->
                    panel.copy(
                        panels = panel.panels.closeAll().open(PanelId.KEYFRAME_EDITOR),
                        selectedEffectId = null,
                        editingTextOverlayId = null
                    )
                }
            }
        }
    }
    fun hideKeyframeEditor() = hidePanel(PanelId.KEYFRAME_EDITOR)

    fun toggleKeyframeProperty(property: KeyframeProperty) {
        if (!requireAdvancedKeyframes()) return
        _state.update { s ->
            val current = s.activeKeyframeProperties
            val updated = if (property in current) current - property else current + property
            s.copy(activeKeyframeProperties = updated)
        }
    }

    fun updateClipKeyframes(keyframes: List<Keyframe>) {
        val clipId = _state.value.selectedClipId ?: return
        updateClipKeyframes(clipId, keyframes)
    }

    /**
     * Panel-scoped edits use the clip identity captured when the panel is
     * composed. The global selection can change while a bottom sheet is
     * animating or while timeline state is being published; it must not cause
     * an otherwise valid keyframe edit to silently target no clip.
     */
    fun updateClipKeyframes(clipId: String, keyframes: List<Keyframe>) {
        if (!requireAdvancedKeyframes()) return
        if (_state.value.tracks.none { track -> track.clips.any { it.id == clipId } }) return
        // One-shot commit path (preset gallery): a Ken Burns/Shake/Spin apply
        // is a real timeline mutation and must be individually undoable.
        saveUndoState("Edit keyframes")
        updateClipById(clipId) { it.copy(keyframes = keyframes) }
        saveProject()
    }

    // Gesture-scoped keyframe editing: one undo entry per drag that changed
    // something, one save at release. Per-pointer-frame undo pushes were
    // evicting the entire 50-entry undo stack in a single handle drag.
    fun beginKeyframeAdjust() {
        _state.value.selectedClipId?.let(::beginKeyframeAdjust)
    }

    fun beginKeyframeAdjust(clipId: String) {
        if (!requireAdvancedKeyframes()) return
        if (_state.value.tracks.none { track -> track.clips.any { it.id == clipId } }) return
        clipAdjustGestureUndo.begin("Move keyframe")
    }

    fun updateClipKeyframesDuringGesture(keyframes: List<Keyframe>) {
        val clipId = _state.value.selectedClipId ?: return
        updateClipKeyframesDuringGesture(clipId, keyframes)
    }

    fun updateClipKeyframesDuringGesture(clipId: String, keyframes: List<Keyframe>) {
        if (!requireAdvancedKeyframes()) return
        if (_state.value.tracks.none { track -> track.clips.any { it.id == clipId } }) return
        captureClipAdjustBeforeMutation("Move keyframe")
        updateClipById(clipId) { it.copy(keyframes = keyframes) }
    }

    fun endKeyframeAdjust() = finishClipAdjust("Move keyframe")

    // Handle drags in the keyframe and mask editors change a clip's own
    // settings rather than its timing, so they compare the whole track list.
    private val clipAdjustGestureUndo = GestureUndoTransaction<UndoAction> { initial, current ->
        initial.tracks == current.tracks
    }

    private fun captureClipAdjustBeforeMutation(description: String) {
        if (!clipAdjustGestureUndo.isActive(description)) return
        clipAdjustGestureUndo.captureBeforeMutation(description) { captureUndoAction(description) }
    }

    private fun finishClipAdjust(description: String) {
        val result = clipAdjustGestureUndo.finish(
            description = description,
            commit = true,
            current = { captureUndoAction(description) },
            onCommit = ::pushUndoAction,
            onCancel = ::restoreUndoAction,
        )
        if (result.committedChange) saveProject()
    }

    fun addKeyframe(property: KeyframeProperty, timeOffsetMs: Long, value: Float) {
        val clipId = _state.value.selectedClipId ?: return
        addKeyframe(clipId, property, timeOffsetMs, value)
    }

    fun addKeyframe(clipId: String, property: KeyframeProperty, timeOffsetMs: Long, value: Float) {
        if (!requireAdvancedKeyframes()) return
        if (_state.value.tracks.none { track -> track.clips.any { it.id == clipId } }) return
        saveUndoState("Add keyframe")
        val kf = Keyframe(timeOffsetMs.coerceAtLeast(0L), property, value, interpolation = KeyframeInterpolation.BEZIER)
        updateClipById(clipId) { it.copy(keyframes = it.keyframes + kf) }
        saveProject()
    }

    fun deleteKeyframe(keyframe: Keyframe) {
        val clipId = _state.value.selectedClipId ?: return
        deleteKeyframe(clipId, keyframe)
    }

    fun deleteKeyframe(clipId: String, keyframe: Keyframe) {
        if (!requireAdvancedKeyframes()) return
        if (_state.value.tracks.none { track -> track.clips.any { it.id == clipId } }) return
        saveUndoState("Delete keyframe")
        updateClipById(clipId) { clip ->
            clip.copy(keyframes = clip.keyframes.filter {
                !(it.timeOffsetMs == keyframe.timeOffsetMs && it.property == keyframe.property && it.value == keyframe.value)
            })
        }
        saveProject()
    }

    // --- Speed Curve ---
    fun showSpeedCurveEditor() = showPanel(PanelId.SPEED_CURVE)
    fun hideSpeedCurveEditor() = hidePanel(PanelId.SPEED_CURVE)

    fun setClipSpeedCurve(speedCurve: SpeedCurve?) {
        if (!requireAdvancedKeyframes()) return
        if (_state.value.selectedClipId == null) return
        saveUndoState("Speed curve")
        updateSelectedClip { it.copy(speedCurve = speedCurve) }
        rebuildPlayerTimeline()
        saveProject()
    }

    // Gesture-scoped speed-curve editing. The canvas drag previously routed
    // every pointer frame through setClipSpeedCurve — an undo push, a full
    // Media3 composition rebuild, and a Room save per frame, violating the
    // "rebuild at gesture end" contract the speed slider already follows.
    fun beginSpeedCurveAdjust() {
        if (!requireAdvancedKeyframes()) return
        if (_state.value.selectedClipId == null) return
        saveUndoState("Speed curve")
    }

    fun updateClipSpeedCurveDuringGesture(speedCurve: SpeedCurve?) {
        if (!requireAdvancedKeyframes()) return
        if (_state.value.selectedClipId == null) return
        updateSelectedClip { it.copy(speedCurve = speedCurve) }
    }

    fun endSpeedCurveAdjust() {
        rebuildPlayerTimeline()
        saveProject()
    }

    // --- Mask Editor ---
    fun showMaskEditor() = showPanel(PanelId.MASK_EDITOR)
    fun hideMaskEditor() {
        hidePanel(PanelId.MASK_EDITOR)
        _state.update { it.copy(selectedMaskId = null) }
        // Handle drags and freehand draws save when they finish; updateMask's
        // property edits are saved again here so the panel always closes clean.
        saveProject()
    }

    fun selectMask(maskId: String?) {
        _state.update { it.copy(selectedMaskId = maskId) }
    }

    fun addMask(type: MaskType) {
        if (_state.value.selectedClipId == null) return
        saveUndoState("Add mask")
        val defaultPoints = when (type) {
            MaskType.RECTANGLE -> listOf(MaskPoint(0.25f, 0.25f), MaskPoint(0.75f, 0.75f))
            MaskType.ELLIPSE -> listOf(MaskPoint(0.5f, 0.5f), MaskPoint(0.25f, 0.25f))
            MaskType.LINEAR_GRADIENT -> listOf(MaskPoint(0.5f, 0.3f), MaskPoint(0.5f, 0.7f))
            MaskType.RADIAL_GRADIENT -> listOf(MaskPoint(0.5f, 0.5f), MaskPoint(0.3f, 0.3f))
            MaskType.FREEHAND -> emptyList()
        }
        val mask = Mask(type = type, points = defaultPoints)
        updateSelectedClip { it.copy(masks = it.masks + mask) }
        _state.update { it.copy(selectedMaskId = mask.id) }
        saveProject()
    }

    fun updateMask(mask: Mask) {
        updateSelectedClip { clip ->
            clip.copy(masks = clip.masks.map { if (it.id == mask.id) mask else it })
        }
        saveProject()
    }

    fun deleteMask(maskId: String) {
        if (_state.value.selectedClipId == null) return
        saveUndoState("Delete mask")
        updateSelectedClip { it.copy(masks = it.masks.filter { m -> m.id != maskId }) }
        _state.update { it.copy(selectedMaskId = null) }
        saveProject()
    }

    fun beginMaskAdjust() {
        if (_state.value.selectedClipId == null) return
        clipAdjustGestureUndo.begin("Move mask point")
    }

    fun endMaskAdjust() = finishClipAdjust("Move mask point")

    fun updateMaskPoint(maskId: String, pointIndex: Int, x: Float, y: Float) {
        captureClipAdjustBeforeMutation("Move mask point")
        updateSelectedClip { clip ->
            clip.copy(masks = clip.masks.map { mask ->
                if (mask.id == maskId && pointIndex in mask.points.indices) {
                    mask.copy(points = mask.points.toMutableList().apply {
                        set(pointIndex, get(pointIndex).copy(x = x, y = y))
                    })
                } else mask
            })
        }
    }

    fun setFreehandMaskPoints(maskId: String, points: List<MaskPoint>) {
        if (_state.value.selectedClipId == null) return
        saveUndoState("Draw mask")
        updateSelectedClip { clip ->
            clip.copy(masks = clip.masks.map { mask ->
                if (mask.id == maskId) mask.copy(points = points) else mask
            })
        }
        saveProject()
    }

    // --- Blend Mode ---
    fun showBlendModeSelector() = showPanel(PanelId.BLEND_MODE)
    fun hideBlendModeSelector() = hidePanel(PanelId.BLEND_MODE)

    fun setClipBlendMode(blendMode: BlendMode) {
        if (_state.value.selectedClipId == null) return
        saveUndoState("Blend mode")
        updateSelectedClip { it.copy(blendMode = blendMode) }
        updatePreview()
        saveProject()
    }

    fun setTrackBlendMode(trackId: String, blendMode: BlendMode) {
        if (!TrackBlendModeCapability.isSupported(blendMode)) {
            showToast(text(R.string.vm_track_blend_unsupported_toast), ToastSeverity.Warning)
            return
        }
        saveUndoState("Track blend mode")
        _state.update { s ->
            s.copy(tracks = s.tracks.map { track ->
                if (track.id == trackId) track.copy(blendMode = blendMode) else track
            })
        }
        rebuildPlayerTimeline()
        saveProject()
    }

    fun setTrackOpacity(trackId: String, opacity: Float) {
        _state.update { s ->
            s.copy(tracks = s.tracks.map { track ->
                if (track.id == trackId) track.copy(opacity = opacity.coerceIn(0f, 1f)) else track
            })
        }
        rebuildPlayerTimeline()
        saveProject()
    }

    // --- Batch Export (delegated) ---
    fun showBatchExport() = exportDelegate.showBatchExport()
    fun hideBatchExport() = exportDelegate.hideBatchExport()
    fun addBatchExportItem(config: ExportConfig, name: String) = exportDelegate.addBatchExportItem(config, name)
    fun addBatchExportSourceCut(
        config: ExportConfig,
        sourceRange: com.directorx.editor.model.BatchExportSourceRange,
    ) = exportDelegate.addBatchExportSourceCut(config, sourceRange)
    fun removeBatchExportItem(id: String) = exportDelegate.removeBatchExportItem(id)
    fun moveBatchExportItem(id: String, targetIndex: Int) = exportDelegate.moveBatchExportItem(id, targetIndex)
    fun retryBatchExportItem(id: String) = exportDelegate.retryBatchExportItem(id)
    fun pauseBatchExport() = exportDelegate.pauseBatchExport()
    fun cancelBatchExport() = exportDelegate.cancelBatchExport()
    fun startBatchExport() = exportDelegate.startBatchExport()

    // --- Effect Keyframes ---
    fun addEffectKeyframe(effectId: String, paramName: String, timeOffsetMs: Long, value: Float) {
        if (!requireAdvancedKeyframes()) return
        if (_state.value.selectedClipId == null) return
        saveUndoState("Effect keyframe")
        updateSelectedClip { clip ->
            clip.copy(effects = clip.effects.map { effect ->
                if (effect.id == effectId) {
                    val kf = EffectKeyframe(timeOffsetMs, paramName, value)
                    effect.copy(keyframes = effect.keyframes + kf)
                } else effect
            })
        }
        saveProject()
    }

    // --- Adjustment Layers ---
    fun addAdjustmentLayer() {
        saveUndoState("Add adjustment layer")
        _state.update { s ->
            val newTrack = Track(
                type = TrackType.ADJUSTMENT,
                index = s.tracks.size
            )
            s.copy(tracks = s.tracks + newTrack)
        }
        saveProject()
    }

    // --- Captions ---
    fun addCaption(caption: Caption) {
        if (_state.value.selectedClipId == null) return
        saveUndoState("Add caption")
        updateSelectedClip { it.copy(captions = it.captions + caption) }
        saveProject()
    }

    fun updateCaption(caption: Caption) {
        saveUndoState("Edit caption")
        updateSelectedClip { clip ->
            clip.copy(captions = clip.captions.map { if (it.id == caption.id) caption else it })
        }
        saveProject()
    }

    fun removeCaption(captionId: String) {
        if (_state.value.selectedClipId == null) return
        saveUndoState("Remove caption")
        updateSelectedClip { it.copy(captions = it.captions.filter { c -> c.id != captionId }) }
        saveProject()
    }

    /** Open a bounded, non-mutating SRT/WebVTT preview for the selected clip. */
    fun previewCaptionImport(uri: Uri) {
        if (_state.value.selectedClipId == null) {
            showToast(text(R.string.caption_import_select_clip), ToastSeverity.Warning)
            return
        }
        viewModelScope.launch {
            val preview = withContext(Dispatchers.IO) {
                captionImportItem(uri)?.let { item ->
                    incomingDocumentImportRouter.preview(item)
                }
            }
            val analysis = preview?.captionImport
            if (analysis == null) {
                showToast(
                    preview?.body ?: text(R.string.caption_import_unsupported),
                    ToastSeverity.Error,
                )
                return@launch
            }
            _state.update {
                it.copyCaption { caption -> caption.copy(captionImportPreview = analysis) }
            }
        }
    }

    /** Apply the accepted preview as one undoable edit to the selected clip. */
    fun applyCaptionImport() {
        val preview = _state.value.captionImportPreview ?: return
        val clip = getSelectedClip()
        if (clip == null) {
            dismissCaptionImportPreview()
            showToast(text(R.string.caption_import_select_clip), ToastSeverity.Warning)
            return
        }
        if (!preview.isValid) {
            showToast(text(R.string.caption_import_invalid), ToastSeverity.Error)
            return
        }
        val mapping = CaptionImportEngine.mapToClip(
            preview = preview,
            clipDurationMs = clip.durationMs,
            targetOffsetMs = clip.timelineStartMs,
        )
        if (mapping.captions.isEmpty()) {
            dismissCaptionImportPreview()
            showToast(text(R.string.caption_import_no_cues_in_clip), ToastSeverity.Warning)
            return
        }
        saveUndoState("Import captions")
        updateSelectedClip { selected ->
            selected.copy(
                captions = (selected.captions + mapping.captions)
                    .sortedWith(compareBy<Caption> { it.startTimeMs }.thenBy { it.endTimeMs }),
            )
        }
        dismissCaptionImportPreview()
        saveProject()
        if (mapping.clippedCueCount > 0 || mapping.skippedCueCount > 0) {
            showToast(
                appContext.resources.getQuantityString(
                    R.plurals.caption_import_applied_partial,
                    mapping.captions.size,
                    mapping.captions.size,
                    mapping.clippedCueCount + mapping.skippedCueCount,
                ),
                ToastSeverity.Warning,
            )
        } else {
            showToast(
                appContext.resources.getQuantityString(
                    R.plurals.caption_import_applied,
                    mapping.captions.size,
                    mapping.captions.size,
                )
            )
        }
    }

    fun dismissCaptionImportPreview() {
        _state.update {
            it.copyCaption { caption -> caption.copy(captionImportPreview = null) }
        }
    }

    private fun captionImportItem(uri: Uri): IncomingDocumentItem? {
        if (uri.scheme != "content") return null
        val displayName = resolveMediaDisplayName(appContext, uri)
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment
                ?.substringAfterLast('/')
                ?.substringAfterLast('\\')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: return null
        val mimeType = runCatching { appContext.contentResolver.getType(uri) }.getOrNull()
        val kind = IncomingDocumentIntentParser.classify(displayName, mimeType)
            ?.takeIf {
                it == com.directorx.editor.engine.IncomingDocumentKind.CAPTION_SRT ||
                    it == com.directorx.editor.engine.IncomingDocumentKind.CAPTION_WEBVTT
            }
            ?: return null
        val sizeBytes = runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
                } else {
                    null
                }
            }
        }.getOrNull()
        return IncomingDocumentItem(
            uri = uri,
            kind = kind,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
        )
    }

    // --- Project Snapshots ---
    fun createSnapshot(label: String = "") {
        val s = _state.value
        val json = ProjectDocumentApplicator.encode(buildProjectDocument(s))
        val snapshot = ProjectSnapshot(
            projectId = s.project.id,
            timestamp = System.currentTimeMillis(),
            label = label.ifEmpty { "Snapshot ${s.projectSnapshots.size + 1}" },
            stateJson = json
        )
        _state.update { it.copy(projectSnapshots = it.projectSnapshots + snapshot) }
        showToast(text(R.string.vm_snapshot_saved_toast, snapshot.label))
    }

    fun restoreSnapshot(snapshotId: String) {
        val snapshot = _state.value.projectSnapshots.find { it.id == snapshotId } ?: return
        try {
            val recovery = when (val decoded = ProjectDocumentApplicator.read(snapshot.stateJson)) {
                is ProjectDocumentReadResult.Loaded -> {
                    if (decoded.report.isPartial) {
                        showToast(
                            text(R.string.vm_snapshot_incomplete_not_applied, partialRestoreSummary(appContext.resources, decoded.report)),
                            ToastSeverity.Error,
                        )
                        return
                    }
                    decoded.document.state
                }
                is ProjectDocumentReadResult.FutureSchema -> {
                    showToast(text(R.string.vm_snapshot_future_schema_toast), ToastSeverity.Error)
                    return
                }
                is ProjectDocumentReadResult.Corrupt -> {
                    throw decoded.cause
                }
            }
            saveUndoState("Restore snapshot")
            _state.update {
                it.copy(
                    tracks = recovery.tracks,
                    textOverlays = recovery.textOverlays,
                    imageOverlays = recovery.imageOverlays,
                    timelineMarkers = recovery.timelineMarkers,
                    globalTransitions = recovery.globalTransitions,
                    drawingPaths = recovery.drawingPaths,
                    playheadMs = recovery.playheadMs,
                    chapterMarkers = recovery.chapterMarkers,
                    ai = it.ai.copy(usageLedger = recovery.aiUsageLedger),
                    beatMarkers = recovery.beatMarkers,
                    trackedObjects = recovery.trackedObjects.ifEmpty { it.trackedObjects },
                    storyboardCards = recovery.storyboardCards.ifEmpty { it.storyboardCards },
                    v369 = it.v369.copy(transcript = recovery.transcript ?: it.v369.transcript),
                    export = it.export.copy(
                        config = it.export.config.copy(
                            watermark = recovery.exportWatermark,
                            colorPolicy = recovery.colorPolicy,
                        )
                    ),
                    media = it.media.copy(mediaAssets = recovery.mediaAssets),
                )
            }
            _playheadMs.value = recovery.playheadMs
            rebuildPlayerTimeline()
            saveProject()
            showToast(
                appContext.getString(
                    R.string.snapshot_restored_success,
                    snapshot.label.ifEmpty { appContext.getString(R.string.panel_snapshot_untitled) }
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            AppLog.w("EditorViewModel", "Snapshot restore failed for ${snapshot.id}", e)
            showToast(appContext.getString(R.string.snapshot_restore_failed))
        }
    }

    // --- Proxy ---
    fun setProxyEnabled(enabled: Boolean) {
        _state.update { it.copy(proxySettings = it.proxySettings.copy(enabled = enabled)) }
        if (enabled) {
            generateProxiesForAllClips()
        } else {
            backgroundJobCoordinator.cancelProxyGeneration()
            proxyGenerationJob?.cancel()
            proxyGenerationJob = null
            proxyEngine.clearProxies()
            _state.update { state ->
                state.copy(tracks = state.tracks.map { track ->
                    track.copy(clips = track.clips.map { clip -> clip.copy(proxyUri = null) })
                })
            }
            rebuildPlayerTimeline()
            saveProject()
            showToast(text(R.string.vm_proxy_disabled_toast))
        }
    }

    private fun generateProxiesForAllClips() {
        val requests = _state.value.tracks
            .flatMap { it.clips }
            .associate { clip ->
                clip.id to ProxyGenerationRequest(
                    clipId = clip.id,
                    sourceUri = clip.sourceUri,
                    mediaVersion = clip.proxyMediaVersion(),
                    resolution = _state.value.proxySettings.resolution,
                )
            }
        if (requests.isEmpty()) {
            showToast(text(R.string.vm_no_clips_for_proxy_toast))
            return
        }
        showToast(text(R.string.vm_generating_proxies_toast, requests.size))
        proxyGenerationJob?.cancel()
        lateinit var thisJob: Job
        thisJob = viewModelScope.launch {
            var generated = 0
            var editedDirectly = 0
            try {
                for (request in requests.values) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val currentClip = _state.value.tracks
                        .asSequence()
                        .flatMap { it.clips.asSequence() }
                        .firstOrNull { it.id == request.clipId }
                    if (!_state.value.proxySettings.enabled ||
                        !shouldApplyProxyResult(request.mediaVersion, currentClip?.proxyMediaVersion())
                    ) {
                        continue
                    }
                    val mediaVersion = request.mediaVersion
                    if (!proxyEngine.hasProxy(request.sourceUri, request.resolution, mediaVersion)) {
                        val plan = proxyEngine.planProxy(request.sourceUri, request.resolution)
                        if (plan is ProxyResolutionPolicy.Plan.UseSource) {
                            editedDirectly++
                        } else {
                            val proxyUri = proxyEngine.generateProxy(
                                request.sourceUri,
                                request.resolution,
                                plan,
                                mediaVersion = mediaVersion,
                            )
                            if (proxyUri != null) generated++
                        }
                    }
                }
                _state.update { state ->
                    if (!state.proxySettings.enabled) {
                        state
                    } else {
                        state.copy(tracks = state.tracks.map { track ->
                            track.copy(clips = track.clips.map { clip ->
                                val request = requests[clip.id]
                                if (request != null &&
                                    shouldApplyProxyResult(request.mediaVersion, clip.proxyMediaVersion())
                                ) {
                                    clip.copy(proxyUri = proxyEngine.getProxyUri(
                                        request.sourceUri,
                                        request.resolution,
                                        request.mediaVersion,
                                    ))
                                } else {
                                    clip
                                }
                            })
                        })
                    }
                }
                rebuildPlayerTimeline()
                saveProject()
                showToast(
                    if (editedDirectly > 0) {
                        text(R.string.vm_proxy_enabled_some_direct_toast, generated, editedDirectly)
                    } else {
                        text(R.string.vm_proxy_enabled_toast, generated)
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (proxyGenerationJob === thisJob) proxyGenerationJob = null
            }
        }
        proxyGenerationJob = thisJob
    }

    // --- Render Preview + Smart Render (delegated) ---
    fun showRenderPreview() = exportDelegate.showRenderPreview()
    fun hideRenderPreview() = exportDelegate.hideRenderPreview()
    fun renderQuickPreview() = exportDelegate.renderQuickPreview()

    // --- Project Backup ---
    fun showCloudBackup() = showPanel(PanelId.CLOUD_BACKUP)
    fun hideCloudBackup() = hidePanel(PanelId.CLOUD_BACKUP)

    private val _backupEstimatedSize = MutableStateFlow(0L)
    val backupEstimatedSize: StateFlow<Long> = _backupEstimatedSize.asStateFlow()
    private val _lastBackupTime = MutableStateFlow<Long?>(null)
    val lastBackupTime: StateFlow<Long?> = _lastBackupTime.asStateFlow()
    private val _isExportingBackup = MutableStateFlow(false)
    val isExportingBackup: StateFlow<Boolean> = _isExportingBackup.asStateFlow()
    private val _isImportingBackup = MutableStateFlow(false)
    val isImportingBackup: StateFlow<Boolean> = _isImportingBackup.asStateFlow()

    fun estimateBackupSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val size = projectTransferCoordinator.estimateBackupSize(buildAutoSaveState(_state.value))
            _backupEstimatedSize.value = size
        }
    }

    fun exportProjectBackup() {
        if (_isExportingBackup.value || _isImportingBackup.value) {
            showToast(text(R.string.vm_backup_in_progress_toast))
            return
        }
        _isExportingBackup.value = true
        viewModelScope.launch {
            try {
                val s = _state.value
                val fileName = "${sanitizedProjectFileStem(s.project.name)}.directorx"
                val savedName = projectTransferCoordinator.exportBackup(
                    document = buildProjectDocument(s),
                    fileName = fileName,
                )
                if (savedName != null) {
                    _lastBackupTime.value = System.currentTimeMillis()
                    showToast(text(R.string.vm_backup_saved_toast, savedName))
                } else {
                    showToast(text(R.string.vm_backup_export_failed_toast))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                AppLog.e("EditorViewModel", "Backup export failed", e)
                showToast(text(R.string.editor_backup_failed_toast))
            } finally {
                _isExportingBackup.value = false
            }
        }
    }

    fun importProjectBackup(uri: Uri) {
        if (_isExportingBackup.value || _isImportingBackup.value) {
            showToast(text(R.string.vm_backup_in_progress_toast))
            return
        }
        _isImportingBackup.value = true
        viewModelScope.launch {
            try {
                showToast(text(R.string.vm_importing_backup_toast))
                val result = projectTransferCoordinator.importBackup(uri)
                val state = result.document?.state ?: result.state
                if (state != null) {
                    saveUndoState("Import backup")
                    _state.update { s ->
                        dismissedPanelState(
                            recalculateDuration(
                                s.copy(
                                    tracks = ensureEditorTracks(state.tracks),
                                    textOverlays = state.textOverlays,
                                    imageOverlays = state.imageOverlays,
                                    timelineMarkers = state.timelineMarkers,
                                    globalTransitions = state.globalTransitions,
                                    chapterMarkers = state.chapterMarkers,
                                    drawingPaths = state.drawingPaths,
                                    beatMarkers = state.beatMarkers,
                                    ai = s.ai.copy(usageLedger = state.aiUsageLedger),
                                    v369 = s.v369.copy(
                                        transcript = state.transcript,
                                        selectedWordIndices = emptySet()
                                    ),
                                    trackedObjects = state.trackedObjects,
                                    storyboardCards = state.storyboardCards,
                                    playheadMs = state.playheadMs,
                                    export = s.export.copy(
                                        config = s.export.config.copy(
                                            watermark = state.exportWatermark,
                                            colorPolicy = state.colorPolicy,
                                        )
                                    ),
                                    media = s.media.copy(mediaAssets = state.mediaAssets),
                                )
                            )
                        )
                    }
                    _playheadMs.value = _state.value.playheadMs
                    rebuildPlayerTimeline()
                    saveProject()
                    val report = result.report
                    val message = when {
                        report.mediaMissing > 0 ->
                            "Backup imported — ${report.mediaMissing} media file(s) missing; relink before export"
                        report.warnings.isNotEmpty() ->
                            "Backup imported (${report.summary})"
                        else -> "Backup imported successfully"
                    }
                    if (report.mediaMissing > 0 || report.warnings.isNotEmpty() || report.projectIdCollided) {
                        _state.update {
                            it.copyMedia { media ->
                                media.copy(
                                    backupImportFeedback = BackupImportFeedback(
                                        succeeded = true,
                                        title = text(R.string.vm_archive_imported_with_notes),
                                        body = "Director X restored the timeline, but this archive needs review before you export or hand it off.",
                                        report = report
                                    )
                                )
                            }
                        }
                    }
                    showToast(message)
                } else {
                    val reason = result.errorMessage ?: result.report.summary
                    _state.update {
                        it.copyMedia { media ->
                            media.copy(
                                backupImportFeedback = BackupImportFeedback(
                                    succeeded = false,
                                    title = text(R.string.vm_archive_import_failed),
                                    body = "Director X left the current project unchanged.",
                                    report = result.report,
                                    errorMessage = reason
                                )
                            )
                        }
                    }
                    showToast(text(R.string.editor_backup_import_failed_toast))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                AppLog.e("EditorViewModel", "Backup import failed", e)
                showToast(text(R.string.editor_import_failed_toast))
            } finally {
                _isImportingBackup.value = false
            }
        }
    }
    // --- Tutorial ---
    fun showTutorial() {
        _state.update { it.copyPanel { panel -> panel.copy(panels = panel.panels.open(PanelId.TUTORIAL)) } }
    } // no dismiss — overlays other panels
    fun hideTutorial() {
        hidePanel(PanelId.TUTORIAL)
    }

    // --- Auto-save indicator ---
    @Volatile
    private var saveIndicatorJob: Job? = null
    fun showSaveIndicator(state: com.directorx.editor.model.SaveIndicatorState) {
        saveIndicatorJob?.cancel()
        _state.update { it.copy(saveIndicator = state) }
        if (state == com.directorx.editor.model.SaveIndicatorState.SAVED) {
            saveIndicatorJob = viewModelScope.launch {
                delay(2000)
                _state.update { it.copy(saveIndicator = com.directorx.editor.model.SaveIndicatorState.HIDDEN) }
            }
        }
    }

    // --- Undo History ---
    fun showUndoHistory() {
        pauseIfPlaying()
        val entries = _state.value.undoStack.mapIndexed { i, a ->
            com.directorx.editor.model.UndoHistoryEntry(i, a.description)
        }.reversed()
        _state.update {
            dismissedPanelState(it)
                .copy(undoHistoryEntries = entries)
                .copyPanel { panel ->
                    panel.copy(panels = panel.panels.closeAll().open(PanelId.UNDO_HISTORY))
                }
        }
    }
    fun hideUndoHistory() = hidePanel(PanelId.UNDO_HISTORY)
    fun jumpToUndoState(index: Int) {
        val stack = _state.value.undoStack
        if (index < 0 || index >= stack.size) return
        val target = stack[index]
        _state.update { state ->
            val restored = recalculateDuration(state.withUndoDocument(target).copy(
                undoStack = stack.take(index),
                redoStack = listOf(UndoAction(
                    "Current",
                    state.tracks,
                    state.textOverlays,
                    imageOverlays = state.imageOverlays.toList(),
                    timelineMarkers = state.timelineMarkers.toList(),
                    chapterMarkers = state.chapterMarkers.toList(),
                    drawingPaths = state.drawingPaths.toList(),
                    beatMarkers = state.beatMarkers.toList(),
                    trackedObjects = state.trackedObjects.toList(),
                    globalTransitions = state.globalTransitions.toList(),
                    storyboardCards = state.storyboardCards.toList(),
                    transcript = state.v369.transcript,
                    playheadMs = _playheadMs.value,
                    selectedClipId = state.selectedClipId,
                    selectedTrackId = state.selectedTrackId,
                    selectedClipIds = state.selectedClipIds,
                    aiUsageLedger = state.aiUsageLedger
                )) + stack.drop(index + 1)
            ))
            normalizeSelectionState(restored).copy(
                playheadMs = target.playheadMs.coerceIn(0L, restored.totalDurationMs.coerceAtLeast(0L))
            )
        }
        _playheadMs.value = _state.value.playheadMs
        rebuildTimeline()
        saveProject()
        showToast(text(R.string.vm_restored_toast, target.description))
    }

    // --- Command Palette ---
    fun showCommandPalette() = showPanel(PanelId.COMMAND_PALETTE)
    fun hideCommandPalette() = hidePanel(PanelId.COMMAND_PALETTE)

    // --- Marker List ---
    fun showMarkerList() = showPanel(PanelId.MARKER_LIST)
    fun hideMarkerList() = hidePanel(PanelId.MARKER_LIST)
    fun updateMarkerLabel(markerId: String, label: String) {
        _state.update { state ->
            state.copy(timelineMarkers = state.timelineMarkers.map {
                if (it.id == markerId) it.copy(label = label) else it
            })
        }
        saveProject()
    }

    // --- Track Header Enhancements ---
    fun toggleTrackWaveform(trackId: String) {
        _state.update { state ->
            state.copy(tracks = state.tracks.map {
                if (it.id == trackId) it.copy(showWaveform = !it.showWaveform) else it
            })
        }
        preloadVisibleWaveforms(_state.value)
        saveProject()
    }
    fun setTrackHeight(trackId: String, height: Int) {
        _state.update { state ->
            state.copy(tracks = state.tracks.map {
                if (it.id == trackId) it.copy(trackHeight = height.coerceIn(32, 120)) else it
            })
        }
        saveProject()
    }
    fun setTrackTimelineOffset(trackId: String, offsetMs: Long) {
        val clampedOffsetMs = clampTrackTimelineOffsetMs(offsetMs)
        val currentTrack = _state.value.tracks.firstOrNull { it.id == trackId } ?: return
        if (currentTrack.timelineOffsetMs == clampedOffsetMs) return
        pauseIfPlaying()
        saveUndoState("Change track sync offset")
        _state.update { state ->
            recalculateDuration(
                state.copy(
                    tracks = state.tracks.map { track ->
                        if (track.id == trackId) {
                            track.copy(timelineOffsetMs = clampedOffsetMs)
                        } else {
                            track
                        }
                    }
                )
            )
        }
        rebuildPlayerTimeline()
        saveProject()
    }
    fun setClipAudioSyncOffset(trackId: String, clipId: String, offsetMs: Long) {
        val state = _state.value
        val track = state.tracks.firstOrNull { it.id == trackId } ?: return
        if (track.type != TrackType.AUDIO) return
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return
        val quantizedOffsetMs = quantizeClipAudioSyncOffsetMs(
            value = offsetMs,
            timebase = state.project.timelineTimebase,
        )
        if (clip.audioSyncOffsetMs == quantizedOffsetMs) return
        pauseIfPlaying()
        saveUndoState("Change clip audio sync offset")
        _state.update { current ->
            recalculateDuration(
                current.copy(
                    tracks = current.tracks.map { currentTrack ->
                        if (currentTrack.id != trackId) {
                            currentTrack
                        } else {
                            currentTrack.copy(
                                clips = currentTrack.clips.map { currentClip ->
                                    if (currentClip.id == clipId) {
                                        currentClip.copy(audioSyncOffsetMs = quantizedOffsetMs)
                                    } else {
                                        currentClip
                                    }
                                }
                            )
                        }
                    }
                )
            )
        }
        rebuildPlayerTimeline()
        saveProject()
    }
    fun toggleTrackCollapsed(trackId: String) {
        _state.update { state ->
            state.copy(tracks = state.tracks.map {
                if (it.id == trackId) it.copy(isCollapsed = !it.isCollapsed) else it
            })
        }
        saveProject()
    }
    fun collapseAllTracks() {
        _state.update { state ->
            state.copy(tracks = state.tracks.map { it.copy(isCollapsed = true) })
        }
        saveProject()
    }
    fun expandAllTracks() {
        _state.update { state ->
            state.copy(tracks = state.tracks.map { it.copy(isCollapsed = false) })
        }
        saveProject()
    }

    // --- Caption Style Gallery ---
    fun showCaptionStyleGallery() = showPanel(PanelId.CAPTION_STYLE_GALLERY)
    fun hideCaptionStyleGallery() = hidePanel(PanelId.CAPTION_STYLE_GALLERY)
    fun installedCaptionStyles(): List<com.directorx.editor.model.CaptionStyleTemplate> =
        stylePackManager.listInstalledStyles()
    fun applyCaptionStyle(template: com.directorx.editor.model.CaptionStyleTemplate) {
        hideCaptionStyleGallery()
        saveUndoState("Apply caption style")
        _state.update { s ->
            s.copy(
                tracks = s.tracks.map { track ->
                    track.copy(clips = track.clips.map { clip ->
                        clip.copy(captions = clip.captions.map { caption ->
                            caption.copy(style = caption.style.copy(
                                type = template.toCaptionStyleType(),
                                fontSize = template.fontSize,
                                fontFamily = template.fontFamily,
                                color = template.textColor,
                                backgroundColor = template.backgroundColor,
                                highlightColor = template.highlightColor,
                                positionY = template.positionY,
                                outline = template.outlineWidth > 0f,
                                outlineColor = template.outlineColor,
                                outlineWidth = template.outlineWidth.coerceAtLeast(0f),
                                shadow = (template.shadowColor ushr 24) > 0
                            ))
                        })
                    })
                }
            )
        }
        saveProject()
        showToast(text(R.string.vm_caption_style_applied_toast, template.type.displayName))
    }

    // --- Beat Sync ---
    fun showBeatSync() = showPanel(PanelId.BEAT_SYNC)
    fun hideBeatSync() = hidePanel(PanelId.BEAT_SYNC)
    fun analyzeBeats() {
        val audioClip = _state.value.tracks
            .filter { it.type == TrackType.AUDIO }
            .flatMap { it.clips }
            .firstOrNull() ?: run {
            showToast(text(R.string.vm_add_audio_track_first_toast))
            return
        }
        _state.update { it.copy(isAnalyzingBeats = true) }
        viewModelScope.launch {
            try {
                // Extract waveform at reasonable resolution for beat detection
                val waveform = audioEngine.extractWaveform(audioClip.sourceUri, 4000)
                val pcm = ShortArray(waveform.size) { (waveform[it] * 32767).toInt().toShort() }
                // Waveform is mono (1 channel) at ~4000 samples, estimate effective sample rate
                val clipDurationSec = audioClip.sourceDurationMs / 1000.0
                val effectiveSampleRate = if (clipDurationSec > 0) (waveform.size / clipDurationSec).toInt().coerceAtLeast(1) else 4000
                val sourceBeats = com.directorx.editor.engine.AudioEffectsEngine.detectBeats(pcm, effectiveSampleRate, 1)
                val beats = mapSourceMarkersToTimeline(audioClip, sourceBeats)
                    .map(_state.value.project.timelineTimebase::snapMs)
                    .distinct()
                _state.update { it.copy(beatMarkers = beats, isAnalyzingBeats = false) }
                showToast(text(R.string.vm_beats_detected_toast, beats.size))
            } catch (cancelled: CancellationException) {
                _state.update { it.copy(isAnalyzingBeats = false) }
                throw cancelled
            } catch (e: Exception) {
                _state.update { it.copy(isAnalyzingBeats = false) }
                showToast(text(R.string.vm_beat_detection_failed_toast))
            }
        }
    }
    fun applyBeatSync() {
        val beats = _state.value.beatMarkers
        if (beats.isEmpty()) {
            showToast(text(R.string.vm_detect_beats_first_toast))
            return
        }
        val plannedBeats = beats.sortedDescending().filter { beat ->
            val clip = _state.value.tracks
                .filter { it.type == TrackType.VIDEO }
                .flatMap { it.clips }
                .firstOrNull { beat > it.timelineStartMs && beat < it.timelineEndMs }
                ?: return@filter false
            val splitIds = linkedSplitCandidateIds(_state.value.tracks, setOf(clip.id), beat)
            val regroupedIds = regroupedClipIdsForSplit(_state.value.tracks, splitIds, beat)
            splitIds.isNotEmpty() && _state.value.tracks.none { track ->
                track.isLocked && track.clips.any { it.id in splitIds || it.id in regroupedIds }
            }
        }
        if (plannedBeats.isEmpty()) {
            showToast(text(R.string.vm_beat_split_toast, 0))
            return
        }
        saveUndoState("Beat sync")
        var splitCount = 0
        for (beat in plannedBeats) {
            // Re-read clips each iteration since splits modify state
            val currentClips = _state.value.tracks
                .filter { it.type == TrackType.VIDEO }
                .flatMap { it.clips }
            val clip = currentClips.firstOrNull { beat > it.timelineStartMs && beat < it.timelineEndMs }
            if (clip != null) {
                if (splitClipAt(clip.id, beat).isNotEmpty()) {
                    splitCount++
                }
            }
        }
        rebuildTimeline()
        saveProject()
        showToast(text(R.string.vm_beat_split_toast, splitCount))
        hideBeatSync()
    }
    fun tapBeatMarker() {
        val currentMs = quantizeProjectTimeMs(_playheadMs.value)
        var changed = false
        _state.update { s ->
            val existing = s.beatMarkers
            val tooClose = existing.any { kotlin.math.abs(it - currentMs) < 50L }
            if (tooClose) s else {
                changed = true
                s.copy(beatMarkers = (existing + currentMs).sorted())
            }
        }
        if (changed) saveProject()
    }
    fun clearBeatMarkers() {
        if (_state.value.beatMarkers.isEmpty()) return
        // Beat markers are captured by the undo snapshot, so make this destructive
        // clear reversible like every other timeline edit instead of wiping silently.
        saveUndoState("Clear beat markers")
        _state.update { it.copy(beatMarkers = emptyList()) }
        saveProject()
    }

    // --- AI Suggestions ---
    fun dismissAiSuggestion() {
        _state.value.aiSuggestion?.id?.let { suggestionId ->
            suggestionSnoozedUntilMs = suggestionSnoozedUntilMs +
                (suggestionId to (System.currentTimeMillis() + SUGGESTION_SNOOZE_MS))
            savedStateHandle[SUGGESTION_SNOOZE_STATE_KEY] =
                java.util.HashMap(suggestionSnoozedUntilMs)
        }
        _state.update { it.copyAi { ai -> ai.copy(suggestion = null) } }
    }

    fun recordAiUsage(entry: AiUsageLedger.Entry) {
        _state.update { state ->
            state.copyAi { ai ->
                ai.copy(
                    usageLedger = AiUsageLedger.mergeOverlaps(
                        state.aiUsageLedger + entry
                    )
                )
            }
        }
        saveProject()
    }

    /**
     * Clear the per-project AI usage ledger. UndoAction already carried the ledger, so
     * this was permanent only because the snapshot was never taken.
     */
    fun clearAiUsageLedger() {
        if (_state.value.aiUsageLedger.isEmpty()) return
        saveUndoState("Clear AI usage ledger")
        _state.update { it.copyAi { ai -> ai.copy(usageLedger = emptyList()) } }
        saveProject()
        showToast(text(R.string.vm_ai_ledger_cleared_toast))
    }

    private fun generateAiSuggestion(clipId: String?) {
        if (clipId == null) {
            _state.update { it.copyAi { ai -> ai.copy(suggestion = null) } }
            return
        }
        val s = _state.value
        val clip = s.tracks.flatMap { it.clips }.firstOrNull { it.id == clipId } ?: return
        if (clipHasAudio(clip) &&
            (!s.waveforms.containsKey(clip.id) || loadedWaveformIdentities[clip.id] != clip.timelineMediaJobIdentity())
        ) {
            enqueueWaveformLoad(clip)
        }
        val engineSuggestion = editingSuggestionEngine.analyze(
            tracks = s.tracks,
            hasTranscript = s.v369.transcript != null,
            hasBeatMarkers = s.beatMarkers.isNotEmpty()
        )
        val nowMs = System.currentTimeMillis()
        val suggestion = engineSuggestion
            ?.takeIf { shouldShowEditingSuggestion(it.id, nowMs, suggestionSnoozedUntilMs) }
            ?.let {
            AiSuggestion(id = it.id, message = it.message, actionId = it.actionId)
        }
        _state.update { it.copyAi { ai -> ai.copy(suggestion = suggestion) } }
    }

    // --- Smart Reframe ---
    fun showSmartReframe() = showPanel(PanelId.SMART_REFRAME)
    fun hideSmartReframe() = hidePanel(PanelId.SMART_REFRAME)
    fun applySmartReframe(targetAspect: AspectRatio) {
        _state.update { it.copyAi { ai -> ai.copy(isReframing = true) } }
        viewModelScope.launch {
            try {
                val reframeSourceClip = getSelectedClip()?.takeIf(::clipHasVisual)
                    ?: _state.value.tracks
                        .flatMap { it.clips }
                        .firstOrNull(::clipHasVisual)

                if (reframeSourceClip != null && smartReframeEngine.isReady()) {
                    val config = SmartReframeEngine.ReframeConfig(
                        targetAspectRatio = targetAspect.toFloat()
                    )
                    val result = smartReframeEngine.analyzeForReframe(
                        reframeSourceClip.sourceUri, config
                    ) { /* progress tracked via isReframing state */ }

                    if (result != null && result.cropWindows.size >= 2) {
                        saveUndoState("Smart reframe")
                        val clipDurationMs = reframeSourceClip.durationMs
                        val intervalMs = clipDurationMs / (result.cropWindows.size - 1).coerceAtLeast(1)
                        val posKeyframes = result.cropWindows.flatMapIndexed { i, window ->
                            val timeMs = (i.toLong() * intervalMs).coerceAtMost(clipDurationMs)
                            listOf(
                                Keyframe(
                                    timeOffsetMs = timeMs,
                                    property = KeyframeProperty.POSITION_X,
                                    value = (window.centerX - 0.5f) * 2f
                                ),
                                Keyframe(
                                    timeOffsetMs = timeMs,
                                    property = KeyframeProperty.POSITION_Y,
                                    value = (0.5f - window.centerY) * 2f
                                )
                            )
                        }
                        val existingKf = reframeSourceClip.keyframes.filter {
                            it.property != KeyframeProperty.POSITION_X &&
                            it.property != KeyframeProperty.POSITION_Y
                        }
                        updateSelectedClip {
                            it.copy(keyframes = existingKf + posKeyframes)
                        }
                    }
                }

                val project = _state.value.project.copy(aspectRatio = targetAspect)
                _state.update { it.copy(
                    project = project,
                    export = it.export.copy(config = it.exportConfig.copy(aspectRatio = targetAspect)),
                    ai = it.ai.copy(isReframing = false)
                ) }
                saveProject()
                showToast(text(R.string.vm_reframed_toast, targetAspect.label))
                hideSmartReframe()
            } catch (cancelled: CancellationException) {
                _state.update { it.copyAi { ai -> ai.copy(isReframing = false) } }
                throw cancelled
            } catch (e: Exception) {
                _state.update { it.copyAi { ai -> ai.copy(isReframing = false) } }
                AppLog.e("EditorViewModel", "Smart reframe failed", e)
                showToast(text(R.string.editor_reframe_failed_toast))
            }
        }
    }

    // --- Speed Presets ---
    fun showSpeedPresets() = showPanel(PanelId.SPEED_PRESETS)
    fun hideSpeedPresets() = hidePanel(PanelId.SPEED_PRESETS)
    fun applySpeedPreset(curve: SpeedCurve) {
        if (_state.value.selectedClipId == null) return
        saveUndoState("Speed preset")
        updateSelectedClip { it.copy(speedCurve = curve) }
        rebuildTimeline()
        saveProject()
        showToast(text(R.string.vm_speed_preset_applied_toast))
        hideSpeedPresets()
    }

    // --- Auto-Edit ---
    fun showAutoEdit() {
        refreshGraniteEditModelStatus()
        showPanel(PanelId.AUTO_EDIT)
    }

    fun hideAutoEdit() {
        autoEditCoordinator.cancel()
        cancelAiEdit()
        hidePanel(PanelId.AUTO_EDIT)
    }

    fun runAutoEdit(
        intent: AutoEditIntent = AutoEditIntent.HIGHLIGHT_REEL,
        targetDurationMs: Long = 60_000L,
    ) = autoEditCoordinator.run(intent, targetDurationMs)

    fun cancelAutoEdit() = autoEditCoordinator.cancel()

    fun applyAutoEditProposal() = autoEditCoordinator.applyProposal()

    fun updateAiEditPrompt(value: String) {
        _state.update { it.copyAi { ai -> ai.copy(aiEditPrompt = value.take(4_000), aiEditError = null) } }
    }

    fun updateAiEditRevisionPrompt(value: String) {
        _state.update { it.copyAi { ai -> ai.copy(aiEditRevisionPrompt = value.take(4_000), aiEditError = null) } }
    }

    /** Re-plan against the latest canonical timeline; the commit is reduced to a minimal document patch. */
    fun reviseAiEdit(prompt: String = _state.value.ai.aiEditRevisionPrompt) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) {
            _state.update { it.copyAi { ai -> ai.copy(aiEditError = "Describe what you want changed in the current edit.") } }
            return
        }
        val project = _state.value.project
        val canvas = project.canvasDimensions
        revisePromptForNextRun(cleanPrompt)
        runAiEdit(
            prompt = cleanPrompt,
            targetDurationMs = project.durationMs.coerceAtLeast(1_000L),
            width = canvas.width,
            height = canvas.height,
        )
    }

    private fun revisePromptForNextRun(prompt: String) {
        _state.update { it.copyAi { ai -> ai.copy(aiEditRevisionPrompt = prompt) } }
    }

    /** Opens the canonical editor composition player for a user-reviewed preview. */
    fun previewAiEditInEditor() {
        val ai = _state.value.ai
        if (!ai.aiEditPreviewReady || ai.aiEditPreviewRevision != currentProjectFingerprint(_state.value)) {
            _state.update { it.copyAi { it.copy(aiEditPreviewReady = false, aiEditPreviewValidated = false, aiEditError = "The project changed after preview. Review the current timeline again before approval.") } }
            return
        }
        seekTo(0L)
        if (!_state.value.isPlaybackRequested) togglePlayback()
        hidePanel(PanelId.AUTO_EDIT)
    }

    /** Approval always hands the exact reviewed revision to the existing export pipeline. */
    fun exportApprovedAiEdit() {
        val ai = _state.value.ai
        if (!ai.aiEditPreviewReady || ai.aiEditPreviewRevision != currentProjectFingerprint(_state.value)) {
            _state.update { it.copyAi { it.copy(aiEditPreviewReady = false, aiEditPreviewValidated = false, aiEditError = "The timeline changed after preview. Review it again before exporting.") } }
            showToast(text(R.string.vm_ai_preview_stale_toast), ToastSeverity.Warning)
            return
        }
        if (!ai.aiEditPreviewValidated) {
            showToast(text(R.string.vm_ai_preview_validation_failed_toast), ToastSeverity.Warning)
            return
        }
        hidePanel(PanelId.AUTO_EDIT)
        showExportSheet()
    }

    fun refreshGraniteEditModelStatus() {
        viewModelScope.launch {
            val installed = try {
                moliMediaOrchestrator.isGraniteEditModelInstalled()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            _state.update { it.copyAi { ai -> ai.copy(aiEditModelInstalled = installed) } }
        }
    }

    fun installGraniteEditModel(uri: Uri) {
        if (_state.value.ai.aiEditModelInstalling) return
        _state.update { it.copyAi { ai -> ai.copy(aiEditModelInstalling = true, aiEditError = null) } }
        viewModelScope.launch {
            try {
                moliMediaOrchestrator.installGraniteEditModel(uri)
                _state.update { it.copyAi { ai ->
                    ai.copy(aiEditModelInstalled = true, aiEditModelInstalling = false)
                } }
                showToast(text(R.string.ai_edit_granite_installed))
            } catch (cancelled: CancellationException) {
                _state.update { it.copyAi { ai -> ai.copy(aiEditModelInstalling = false) } }
                throw cancelled
            } catch (error: Exception) {
                AppLog.e("AI Editing", "Granite model import failed", error)
                _state.update { it.copyAi { ai ->
                    ai.copy(aiEditModelInstalled = false, aiEditModelInstalling = false,
                        aiEditError = error.message ?: "Granite model import failed")
                } }
            }
        }
    }

    fun runAiEdit(prompt: String, targetDurationMs: Long, width: Int, height: Int, languageCode: String = "en") {
        if (aiEditCommitStarted) {
            showToast(text(R.string.vm_ai_commit_preview_saving_toast), ToastSeverity.Warning)
            return
        }
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank() || cleanPrompt.length > 4_000) {
            _state.update { it.copyAi { ai -> ai.copy(aiEditError = "Enter an editing brief up to 4,000 characters.") } }
            return
        }
        pauseIfPlaying()
        aiEditJob?.cancel()
        val generation = ++aiEditGeneration
        pendingAiEdit = null
        val snapshot = _state.value
        val baseDocument = buildProjectDocument(snapshot)
        val request = try {
            buildAiEditRequest(
                cleanPrompt,
                AiEditOutputSpec(
                    targetDurationMs = targetDurationMs,
                    width = width,
                    height = height,
                    frameRateNumerator = snapshot.project.frameRateNumerator.coerceAtLeast(1),
                    frameRateDenominator = snapshot.project.frameRateDenominator.coerceAtLeast(1),
                ),
                languageCode = languageCode,
            )
        } catch (error: Exception) {
            _state.update { it.copyAi { ai -> ai.copy(aiEditError = error.message ?: "AI edit request is invalid") } }
            return
        }
        _state.update { it.copyAi { ai ->
            ai.copy(
                aiEditIsRunning = true,
                aiEditProgress = 0f,
                aiEditProgressMessage = "Preparing offline analysis",
                aiEditSummary = null,
                aiEditWarnings = emptyList(),
                aiEditError = null,
                aiEditReadyToApply = false,
            )
        } }
        aiEditJob = viewModelScope.launch {
            try {
                if (!moliMediaOrchestrator.isGraniteEditModelInstalled()) {
                    _state.update { it.copyAi { ai -> ai.copy(
                        aiEditModelInstalled = false,
                        aiEditIsRunning = false,
                        aiEditProgress = 0f,
                        aiEditProgressMessage = null,
                        aiEditError = "Import the verified Granite 3.3 2B model before starting AI Editing.",
                    ) } }
                    return@launch
                }
                val compiled = moliMediaOrchestrator.createAiEditDocument(
                    project = snapshot.project,
                    request = request,
                    baseDocument = baseDocument,
                    onEvent = { event ->
                        if (generation == aiEditGeneration) {
                            val progress = maxOf(event.jobProgress, event.progress).coerceIn(0f, 1f)
                            _state.update { current -> current.copyAi { ai ->
                            ai.copy(
                                aiEditProgress = progress,
                                aiEditProgressMessage = event.message.take(160).ifBlank { "Processing offline AI edit" },
                            )
                        } } }
                    },
                )
                // Granite/native work may finish at the same moment the user
                // cancels or starts a newer request. Re-check both cancellation
                // and generation before publishing a plan into editor state.
                ensureActive()
                if (generation != aiEditGeneration) return@launch
                val live = _state.value
                val liveRevision = currentProjectFingerprint(live)
                check(live.project.id == request.projectId && liveRevision == request.baseProjectRevision) {
                    "The project changed while AI was planning. No changes were applied; run AI Editing again."
                }
                pendingAiEdit = request to compiled
                _state.update { it.copyAi { ai ->
                    ai.copy(
                        aiEditIsRunning = false,
                        aiEditProgress = 1f,
                        aiEditProgressMessage = "AI edit plan ready",
                        aiEditSummary = compiled.summary,
                        aiEditWarnings = compiled.warnings,
                        aiEditReadyToApply = true,
                    )
                } }
            } catch (cancelled: CancellationException) {
                if (generation == aiEditGeneration) {
                    _state.update { it.copyAi { ai ->
                        ai.copy(aiEditIsRunning = false, aiEditProgress = 0f, aiEditProgressMessage = null)
                    } }
                }
                throw cancelled
            } catch (error: Exception) {
                AppLog.e("AI Editing", "Offline AI edit planning failed", error)
                if (generation == aiEditGeneration) {
                    _state.update { it.copyAi { ai ->
                        ai.copy(
                            aiEditIsRunning = false,
                            aiEditProgress = 0f,
                            aiEditProgressMessage = null,
                            aiEditReadyToApply = false,
                            aiEditError = error.message ?: "Offline AI edit planning failed",
                        )
                    } }
                }
            } finally {
                if (generation == aiEditGeneration) aiEditJob = null
            }
        }
    }

    fun cancelAiEdit() {
        if (aiEditCommitStarted) {
            showToast(text(R.string.vm_ai_commit_save_pending_toast), ToastSeverity.Warning)
            return
        }
        aiEditGeneration++
        aiEditJob?.cancel()
        aiEditJob = null
        pendingAiEdit = null
        _state.update { it.copyAi { ai ->
            ai.copy(
                aiEditIsRunning = false,
                aiEditProgress = 0f,
                aiEditProgressMessage = null,
                aiEditReadyToApply = false,
                aiEditSummary = null,
                aiEditWarnings = emptyList(),
            )
        } }
    }

    fun applyAiEditToTimeline() {
        val pending = pendingAiEdit ?: return
        val (request, compiled) = pending
        val live = _state.value
        val liveRevision = currentProjectFingerprint(live)
        if (live.project.id != request.projectId || liveRevision != request.baseProjectRevision) {
            pendingAiEdit = null
            _state.update { it.copyAi { ai -> ai.copy(aiEditReadyToApply = false,
                aiEditError = "The project changed after planning. Generate a fresh AI edit.") } }
            return
        }
        pendingAiEdit = null
        val wasRevision = live.ai.aiEditPreviewReady
        val generation = ++aiEditGeneration
        _state.update { it.copyAi { ai ->
            ai.copy(
                aiEditIsRunning = true,
                aiEditProgress = 0f,
                aiEditProgressMessage = "Applying validated timeline patch",
                aiEditReadyToApply = false,
                aiEditError = null,
            )
        } }
        aiEditJob = viewModelScope.launch {
            try {
                val validation = try {
                    AiEditPreviewValidator.validateLocalMediaCancellable(appContext, compiled.document)
                } catch (cancelled: CancellationException) {
                    // runCatching must not turn a user cancellation into a validation
                    // failure: doing so would continue and apply a plan the user cancelled.
                    throw cancelled
                } catch (failure: Exception) {
                    AiEditPreviewValidation(
                        videoDecoded = false,
                        audioDecoded = false,
                        clipTimingValid = false,
                        timelineCovered = false,
                        durationMs = compiled.document.project.durationMs,
                        warnings = listOf("Preview validation failed: ${failure.message ?: failure.javaClass.simpleName}"),
                    )
                }
                if (generation != aiEditGeneration) return@launch
                aiEditCommitStarted = true
                val applyResult = try {
                    applyAiEditDocument(compiled, request.baseProjectRevision)
                } finally {
                    aiEditCommitStarted = false
                }
                // applyAiEditDocument finishes an already-committed transaction
                // under NonCancellable. A newer AI request/cancel may have started
                // while preview and persistence drained; never let this old job
                // overwrite that newer session's UI state.
                if (generation != aiEditGeneration) return@launch
                val applied = applyResult.applied
                val previewReady = applyResult.previewReady
                val appliedRevision = applyResult.previewRevision
                val combinedWarnings = compiled.warnings + validation.warnings +
                    if (applied && !applyResult.persistenceSucceeded) listOf("The edit is applied, but its save could not be confirmed. Keep the project open and retry saving.") else emptyList()
                _state.update { it.copyAi { ai ->
                    ai.copy(
                        aiEditIsRunning = false,
                        aiEditProgress = 1f,
                        aiEditProgressMessage = "Timeline update complete",
                        aiEditReadyToApply = false,
                        aiEditPreviewReady = applied && previewReady,
                        aiEditPreviewValidated = applied && previewReady && validation.isExportEligible,
                        aiEditPreviewRevision = appliedRevision,
                        aiEditRevisionCount = if (applied && wasRevision) ai.aiEditRevisionCount + 1 else if (applied) 0 else ai.aiEditRevisionCount,
                        aiEditRevisionPrompt = if (applied) "" else ai.aiEditRevisionPrompt,
                        aiEditSummary = compiled.summary,
                        aiEditWarnings = combinedWarnings,
                        aiEditError = when {
                            !applied -> "The generated timeline could not be committed."
                            !previewReady -> "The AI edits were applied, but the preview could not be refreshed. Your timeline remains editable; try rebuilding the preview."
                            !validation.isExportEligible -> "The timeline is editable, but preview validation did not pass. Review it in Manual Editing before export."
                            else -> null
                        },
                    )
                } }
            } catch (cancelled: CancellationException) {
                if (generation == aiEditGeneration) {
                    _state.update { it.copyAi { ai ->
                        ai.copy(aiEditIsRunning = false, aiEditProgress = 0f, aiEditProgressMessage = null)
                    } }
                }
                throw cancelled
            } catch (failure: Exception) {
                if (generation == aiEditGeneration) {
                    AppLog.e("AI Editing", "AI edit application failed", failure)
                    _state.update { it.copyAi { ai ->
                        ai.copy(
                            aiEditIsRunning = false,
                            aiEditProgress = 0f,
                            aiEditProgressMessage = null,
                            aiEditReadyToApply = false,
                            aiEditError = failure.message ?: "AI edit application failed; inspect the current timeline before retrying.",
                        )
                    } }
                }
            } finally {
                if (generation == aiEditGeneration) aiEditJob = null
            }
        }
    }

    // --- TTS ---
    fun showTts() {
        pauseIfPlaying()
        if (!ttsEngine.isAvailable()) {
            ttsEngine.initialize {
                _state.update { it.copyAi { ai -> ai.copy(isTtsAvailable = true) } }
            }
        }
        _state.update {
            val dismissed = dismissedPanelState(it)
            dismissed.copy(
                panel = dismissed.panel.copy(
                    panels = dismissed.panels.closeAll().open(PanelId.TTS)
                ),
                ai = dismissed.ai.copy(isTtsAvailable = ttsEngine.isAvailable())
            )
        }
    }
    fun hideTts() { ttsEngine.stopPreview(); hidePanel(PanelId.TTS) }

    fun synthesizeTts(text: String, style: com.directorx.editor.engine.TtsEngine.VoiceStyle) {
        _state.update { it.copyAi { ai -> ai.copy(isSynthesizingTts = true) } }
        viewModelScope.launch {
            val file = ttsEngine.synthesize(text, style)
            _state.update { it.copyAi { ai -> ai.copy(isSynthesizingTts = false) } }
            if (file != null) {
                val uri = android.net.Uri.fromFile(file)
                // Query actual duration from the generated audio file
                val durationMs = videoEngine.getVideoDuration(uri).takeIf { it > 0 } ?: 3000L
                saveUndoState("Add TTS voice")
                // Helper now performs rebuildPlayerTimeline() + saveProject() internally.
                addClipToTrack(
                    uri = uri,
                    durationMs = durationMs,
                    trackType = TrackType.AUDIO,
                    aiUsageKind = AiUsageLedger.EffectKind.TTS_LOCAL,
                    aiUsageModelName = "Android TextToSpeech ${style.name.lowercase()}"
                )
                showToast(text(R.string.vm_tts_added_toast))
                hideTts()
            } else {
                showToast(text(R.string.vm_tts_failed_toast))
            }
        }
    }

    fun previewTts(text: String, style: com.directorx.editor.engine.TtsEngine.VoiceStyle) {
        pauseIfPlaying()
        viewModelScope.launch { ttsEngine.preview(text, style) }
    }

    fun stopTtsPreview() { ttsEngine.stopPreview() }

    // --- Effect Previews ---
    private val _effectPreviews = MutableStateFlow<Map<com.directorx.editor.model.EffectType, android.graphics.Bitmap>>(emptyMap())
    val effectPreviews: StateFlow<Map<com.directorx.editor.model.EffectType, android.graphics.Bitmap>> = _effectPreviews.asStateFlow()

    fun generateEffectPreviews() {
        val clip = getSelectedClip() ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val sourceFrame = videoEngine.extractThumbnail(clip.sourceUri, clip.trimStartMs * 1000L, 80, 45)
                ?: return@launch
            val previews = mutableMapOf<com.directorx.editor.model.EffectType, android.graphics.Bitmap>()
            for (effectType in EffectPreviewRenderer.PREVIEWABLE_EFFECTS) {
                val preview = EffectPreviewRenderer.renderPreview(sourceFrame, effectType)
                if (preview != null) previews[effectType] = preview
            }
            _effectPreviews.value = previews
        }
    }

    // --- Effect Library ---
    fun showEffectLibrary() = showPanel(PanelId.EFFECT_LIBRARY)
    fun hideEffectLibrary() = hidePanel(PanelId.EFFECT_LIBRARY)

    fun exportClipEffectsToUri(destination: Uri) {
        val clip = getSelectedClip() ?: run {
            showToast(text(R.string.panel_effect_library_select_clip_hint))
            return
        }
        viewModelScope.launch {
            val file = effectShareEngine.exportEffects(
                "exported_effects",
                clip.effects,
                clip.colorGrade,
                clip.audioEffects,
            )
            val copied = file?.let { exportedFile ->
                try {
                    withContext(Dispatchers.IO) {
                        val output = appContext.contentResolver.openOutputStream(destination, "wt")
                            ?: throw IllegalStateException("Unable to open the selected destination.")
                        output.use { stream ->
                            exportedFile.inputStream().use { input -> input.copyTo(stream) }
                        }
                        exportedFile.delete()
                        true
                    }
                } catch (error: Exception) {
                    AppLog.e("EditorViewModel", "Failed to save exported effect pack", error)
                    false
                }
            } ?: false
            if (copied) {
                val displayName = destination.lastPathSegment
                    ?.substringAfterLast(':')
                    ?.substringAfterLast('/')
                    ?.takeIf { it.isNotBlank() }
                    ?: "exported_effects.ncfx"
                showToast(text(R.string.vm_effects_exported_toast, displayName))
            } else {
                showToast(text(R.string.vm_effects_export_failed_toast))
            }
        }
    }

    fun importEffects(uri: android.net.Uri) {
        val targetClipId = _state.value.selectedClipId
        if (targetClipId == null) {
            showToast(text(R.string.panel_effect_library_select_clip_hint))
            return
        }
        viewModelScope.launch {
            val imported = effectShareEngine.importEffects(uri)
            if (imported != null) {
                val current = _state.value
                val targetStillExists = current.tracks.any { track ->
                    track.clips.any { clip -> clip.id == targetClipId }
                }
                if (current.selectedClipId != targetClipId || !targetStillExists) {
                    showToast(text(R.string.vm_effect_pack_clip_changed_toast))
                    return@launch
                }
                saveUndoState("Import effects")
                updateSelectedClip { clip ->
                    clip.copy(
                        effects = clip.effects + imported.effects,
                        audioEffects = clip.audioEffects + imported.audioEffects,
                        colorGrade = imported.colorGrade ?: clip.colorGrade
                    )
                }
                saveProject()
                showToast(text(R.string.vm_effects_imported_toast, imported.name))
                updatePreview()
            } else {
                showToast(text(R.string.vm_effects_import_invalid_toast))
            }
        }
    }

    // --- Noise Reduction ---
    fun showNoiseReduction() = showPanel(PanelId.NOISE_REDUCTION)
    fun hideNoiseReduction() {
        hidePanel(PanelId.NOISE_REDUCTION)
        _state.update { it.copyAi { ai -> ai.copy(noiseAnalysisResult = null) } }
    }

    // --- Sticker Picker ---
    fun showStickerPicker() = showPanel(PanelId.STICKER_PICKER)
    fun hideStickerPicker() = hidePanel(PanelId.STICKER_PICKER)

    // --- Drawing Overlay ---
    fun showDrawingMode() {
        pauseIfPlaying()
        _state.update {
            dismissedPanelState(it)
                .copy(isDrawingMode = true)
                .copyPanel { panel ->
                    panel.copy(panels = panel.panels.closeAll().open(PanelId.DRAWING))
                }
        }
    }
    fun hideDrawingMode() {
        _state.update {
            it.copy(isDrawingMode = false)
                .copyPanel { panel -> panel.copy(panels = panel.panels.close(PanelId.DRAWING)) }
        }
    }
    fun addDrawingPath(path: com.directorx.editor.model.DrawingPath) {
        _state.update { it.copy(drawingPaths = it.drawingPaths + path) }
        saveProject()
    }
    fun clearDrawing() {
        saveUndoState("Clear drawing")
        _state.update { it.copy(drawingPaths = emptyList()) }
        saveProject()
    }
    fun undoLastPath() {
        if (_state.value.drawingPaths.isEmpty()) return
        saveUndoState("Undo drawing path")
        _state.update { it.copy(drawingPaths = it.drawingPaths.dropLast(1)) }
        saveProject()
    }
    fun setDrawingColor(color: Long) {
        _state.update { it.copy(drawingColor = color) }
    }
    fun setDrawingStrokeWidth(width: Float) {
        _state.update { it.copy(drawingStrokeWidth = width) }
    }

    // --- Multi-Cam ---
    fun showMultiCam() = showPanel(PanelId.MULTI_CAM)
    fun hideMultiCam() = hidePanel(PanelId.MULTI_CAM)
    fun switchMultiCamAngle(clipId: String) {
        val s = _state.value
        val videoTracks = s.tracks.filter { it.type == TrackType.VIDEO }
        if (videoTracks.isEmpty()) return
        val primaryTrack = videoTracks.first()
        val sourceTrack = videoTracks.find { track -> track.clips.any { it.id == clipId } } ?: return
        if (sourceTrack.id == primaryTrack.id) {
            selectClip(clipId, primaryTrack.id)
            return
        }
        val clip = sourceTrack.clips.find { it.id == clipId } ?: return
        saveUndoState("Switch multi-cam angle")
        _state.update { st ->
            val updatedTracks = st.tracks.map { track ->
                when (track.id) {
                    primaryTrack.id -> track.copy(clips = listOf(clip) + track.clips)
                    sourceTrack.id -> track.copy(clips = track.clips.filter { it.id != clipId })
                    else -> track
                }
            }
            recalculateDuration(
                st.copy(
                    tracks = updatedTracks,
                    selectedClipIds = setOf(clipId),
                    selectedClipId = clipId,
                    selectedTrackId = primaryTrack.id
                )
            )
        }
        rebuildPlayerTimeline()
        saveProject()
    }

    fun analyzeAndReduceNoise() {
        val clip = getSelectedClip() ?: return
        if (!clipHasAudio(clip)) {
            showToast(text(R.string.vm_no_audio_to_analyze_toast))
            return
        }
        _state.update {
            it.copyAi { ai ->
                ai.copy(
                    isAnalyzingNoise = true,
                    noiseAnalysisProgress = 0f,
                    noiseAnalysisResult = null
                )
            }
        }
        viewModelScope.launch {
            try {
                // Step 1: measure the source. A null profile means the audio could
                // not be measured — report that instead of guessing an SNR.
                val noiseProfile = noiseReductionEngine.analyzeNoise(clip.sourceUri) { progress ->
                    _state.update { current ->
                        current.copyAi { ai -> ai.copy(noiseAnalysisProgress = (progress * 0.2f).coerceIn(0f, 0.2f)) }
                    }
                }
                if (noiseProfile == null) {
                    _state.update {
                        it.copyAi { ai -> ai.copy(isAnalyzingNoise = false, noiseAnalysisProgress = 0f, noiseAnalysisResult = null) }
                    }
                    showToast(text(R.string.vm_noise_analysis_failed_toast))
                    return@launch
                }
                val analysisText = "Detected ${noiseProfile.type} noise, SNR: ${noiseProfile.estimatedSnrDb.toInt()} dB" +
                    (noiseProfile.dominantFreqHz?.let { " @ ${it.toInt()} Hz" } ?: "")
                _state.update { it.copyAi { ai -> ai.copy(noiseAnalysisResult = analysisText) } }
                showToast(analysisText)

                // Step 2: Apply noise reduction via NoiseReductionEngine
                val mode = when {
                    noiseProfile.estimatedSnrDb < 10f -> NoiseReductionEngine.NoiseReductionMode.AGGRESSIVE
                    noiseProfile.estimatedSnrDb < 20f -> NoiseReductionEngine.NoiseReductionMode.MODERATE
                    noiseProfile.estimatedSnrDb < 30f -> NoiseReductionEngine.NoiseReductionMode.LIGHT
                    else -> NoiseReductionEngine.NoiseReductionMode.OFF
                }

                if (mode == NoiseReductionEngine.NoiseReductionMode.OFF) {
                    _state.update { it.copyAi { ai -> ai.copy(isAnalyzingNoise = false, noiseAnalysisProgress = 0f) } }
                    showToast(text(R.string.vm_audio_clean_toast))
                    return@launch
                }

                val result = noiseReductionEngine.processAudio(clip.sourceUri, mode) { progress ->
                    _state.update { current ->
                        current.copyAi { ai ->
                            ai.copy(noiseAnalysisProgress = (0.2f + progress.coerceIn(0f, 1f) * 0.8f).coerceIn(0f, 1f))
                        }
                    }
                }
                val appliedFile = result.outputFile
                    .takeIf { result.outcome == NoiseReductionEngine.NoiseReductionOutcome.APPLIED }
                if (appliedFile == null) {
                    // NO_OP, UNAVAILABLE, or FAILED. The clip keeps its original
                    // source, no undo entry is pushed, and the reported text is
                    // the engine's own account of what happened.
                    _state.update {
                        it.copyAi { ai ->
                            ai.copy(
                                isAnalyzingNoise = false,
                                noiseAnalysisProgress = 0f,
                                noiseAnalysisResult = "$analysisText — ${result.detail}"
                            )
                        }
                    }
                    showToast(result.detail)
                    return@launch
                }

                saveUndoState("Noise reduction")
                val processedUri = android.net.Uri.fromFile(appliedFile)
                _state.update { s ->
                    s.copy(
                        ai = s.ai.copy(
                            isAnalyzingNoise = false,
                            noiseAnalysisProgress = 0f,
                            noiseAnalysisResult = "$analysisText — applied ${mode.displayName} (${result.detail})"
                        ),
                        tracks = s.tracks.map { track ->
                            track.copy(clips = track.clips.map { c ->
                                if (c.id == clip.id) {
                                    c.copy(sourceUri = processedUri)
                                } else c
                            })
                        }
                    )
                }
                saveProject()
                showToast(text(R.string.vm_noise_reduction_applied_toast, mode.displayName))
            } catch (cancelled: CancellationException) {
                _state.update {
                    it.copyAi { ai ->
                        ai.copy(
                            isAnalyzingNoise = false,
                            noiseAnalysisProgress = 0f,
                            noiseAnalysisResult = null
                        )
                    }
                }
                throw cancelled
            } catch (e: Exception) {
                _state.update {
                    it.copyAi { ai ->
                        ai.copy(
                            isAnalyzingNoise = false,
                            noiseAnalysisResult = null
                        )
                    }
                }
                showToast(text(R.string.vm_noise_analysis_failed_toast))
            }
        }
    }

    // Helper: add clip to a track by type (used by TTS / voiceover).
    private fun addClipToTrack(
        uri: android.net.Uri,
        durationMs: Long,
        trackType: TrackType,
        aiUsageKind: AiUsageLedger.EffectKind? = null,
        aiUsageModelName: String? = null
    ) {
        // Refuse degenerate inputs that would otherwise violate Clip's `trimEndMs <= sourceDurationMs`
        // invariant the moment the user touched the new clip (e.g., a TTS file reporting 0 ms).
        if (durationMs <= 0L) {
            com.directorx.editor.engine.AppLog.w("EditorViewModel", "addClipToTrack ignored: non-positive durationMs=$durationMs for ${uri.redacted()}")
            return
        }
        val currentTracks = _state.value.tracks
        val track = currentTracks.firstOrNull { it.type == trackType }
            ?: Track(type = trackType, index = currentTracks.size)
        val timelineStart = track.clips.maxOfOrNull { it.timelineEndMs } ?: 0L
        val clipId = UUID.randomUUID().toString()
        val clip = Clip(
            id = clipId,
            sourceUri = uri,
            sourceDurationMs = durationMs,
            timelineStartMs = timelineStart,
            trimEndMs = durationMs
        )
        _state.update { s ->
            val baseTracks = if (s.tracks.any { it.id == track.id }) {
                s.tracks
            } else {
                s.tracks + track
            }
            s.copy(
                tracks = baseTracks.map { t ->
                    if (t.id == track.id) t.copy(clips = t.clips + clip) else t
                },
                ai = s.ai.copy(
                    usageLedger = if (aiUsageKind != null) {
                        AiUsageLedger.mergeOverlaps(
                            s.aiUsageLedger + AiUsageRecordFactory.forClip(
                                clip = clip,
                                effectKind = aiUsageKind,
                                modelName = aiUsageModelName.orEmpty()
                            )
                        )
                    } else {
                        s.aiUsageLedger
                    }
                )
            )
        }
        // Rebuild the preview so the new TTS / voiceover clip is audible immediately, and
        // persist so an app crash or quick background-then-kill doesn't lose the clip
        // (auto-save is on a 30s timer; without this call, the user would have to wait
        // for the next tick before the new audio is durable).
        rebuildPlayerTimeline()
        saveProject()
    }

    // --- Editor Mode ---
    fun toggleEditorMode() {
        _state.update { it.copy(
            editorMode = if (it.editorMode == EditorMode.EASY) EditorMode.PRO else EditorMode.EASY
        ) }
    }

    // --- Timeline Collapse ---
    fun toggleTimelineCollapse() {
        _state.update { it.copy(isTimelineCollapsed = !it.isTimelineCollapsed) }
    }

    // --- Split Preview Comparison ---
    fun toggleSplitPreview() {
        _state.update { it.copy(isSplitPreviewEnabled = !it.isSplitPreviewEnabled) }
    }

    // Helper for beat sync splitting
    private fun splitClipAt(clipId: String, positionMs: Long): Map<String, String> {
        val initialState = _state.value
        val splitPositionMs = initialState.project.timelineTimebase.snapMs(positionMs)
        val clipIdsToSplit = linkedSplitCandidateIds(initialState.tracks, setOf(clipId), splitPositionMs)
        if (clipIdsToSplit.isEmpty()) return emptyMap()
        val regroupedClipIds = regroupedClipIdsForSplit(initialState.tracks, clipIdsToSplit, splitPositionMs)
        if (initialState.tracks.any { track ->
                track.isLocked && track.clips.any { it.id in clipIdsToSplit || it.id in regroupedClipIds }
            }
        ) return emptyMap()
        val candidates = clipIdsToSplit.mapNotNull { candidateId ->
            initialState.tracks.findClipLocation(candidateId)?.clip
        }
        if (candidates.size != clipIdsToSplit.size) return emptyMap()

        val newIdsByOldId = candidates.associate { it.id to java.util.UUID.randomUUID().toString() }
        val newGroupIdsByOldId = candidates.mapNotNull { it.groupId }.distinct()
            .associateWith { java.util.UUID.randomUUID().toString() }
        val newTrackedObjectIdsByClipId = newIdsByOldId.mapValues { (oldClipId, _) ->
            initialState.trackedObjects
                .filter { it.sourceClipId == oldClipId }
                .associate { it.id to java.util.UUID.randomUUID().toString() }
        }
        val splitTrackedObjects = newIdsByOldId.flatMap { (oldClipId, newClipId) ->
            val idMap = newTrackedObjectIdsByClipId[oldClipId].orEmpty()
            initialState.trackedObjects
                .filter { it.sourceClipId == oldClipId }
                .map { tracked ->
                    tracked.copy(id = idMap.getValue(tracked.id), sourceClipId = newClipId)
                }
        }

        _state.update { s ->
            val tracks = s.tracks.map { track ->
                val boundaryCorrections = mutableListOf<Pair<String, Long>>()
                track.copy(clips = buildList {
                    track.clips.forEach { clip ->
                        val newId = newIdsByOldId[clip.id]
                        if (newId == null) {
                            val rightGroupId = clip.groupId?.let { newGroupIdsByOldId[it] }
                            add(
                                if (rightGroupId != null && clip.timelineStartMs >= splitPositionMs) {
                                    clip.copy(groupId = rightGroupId)
                                } else clip
                            )
                        } else {
                            val split = splitTimelineClip(
                                clip = clip,
                                playheadMs = splitPositionMs,
                                newClipId = newId,
                                newLinkedClipId = clip.linkedClipId?.let { newIdsByOldId[it] ?: it },
                                rightGroupId = clip.groupId?.let { newGroupIdsByOldId[it] },
                                rightTrackedObjectIds = newTrackedObjectIdsByClipId[clip.id].orEmpty(),
                                idFactory = { java.util.UUID.randomUUID().toString() }
                            )
                            if (split == null) add(clip) else {
                                add(split.left)
                                add(split.right)
                                boundaryCorrections += split.right.id to
                                    (split.right.timelineEndMs - clip.timelineEndMs)
                            }
                        }
                    }
                }).let { updatedTrack ->
                    boundaryCorrections.fold(updatedTrack) { currentTrack, (rightId, correctionMs) ->
                        shiftFollowingClipsPreservingGaps(
                            track = currentTrack,
                            afterClipId = rightId,
                            correctionMs = correctionMs,
                        )
                    }
                }
            }
            val waveforms = newIdsByOldId.entries.fold(s.waveforms) { acc, (oldId, newId) ->
                acc[oldId]?.let { waveform -> acc + (newId to waveform) } ?: acc
            }
            s.copy(
                tracks = tracks,
                waveforms = waveforms,
                trackedObjects = s.trackedObjects + splitTrackedObjects
            )
        }
        return newIdsByOldId
    }

    private fun rebuildTimeline() {
        rebuildPlayerTimeline()
    }

    // --- Cut Assistant (review proposed silences + filler-word cuts) ---

    /**
     * Generate a non-destructive review of silences and filler words across
     * every video/audio clip currently on the timeline. Stores the result in
     * `state.cutAssistantReview` for the UI to render. The timeline is not
     * mutated until [applyAcceptedCuts] is called.
     */
    fun proposeCutsForReview(config: SilenceDetectionEngine.AutoCutConfig = SilenceDetectionEngine.AutoCutConfig()) {
        cutAssistantReviewJob?.cancel()
        val initialAudioClips = _state.value.tracks
            .filter { it.type == TrackType.VIDEO || it.type == TrackType.AUDIO }
            .flatMap { it.clips }
            .filter { it.sourceDurationMs > 0L }
        if (initialAudioClips.isEmpty()) {
            showToast(text(R.string.vm_cut_add_clip_first_toast))
            return
        }
        // Capture only the ids we plan to scan — by the time the IO scan returns
        // some of those clips may have been deleted, trimmed, or replaced. The
        // post-scan filter below re-validates against the live state so we never
        // hand the engine a stale Track snapshot.
        val targetClipIds = initialAudioClips.map { it.id }.toSet()
        cutAssistantReviewJob = viewModelScope.launch {
            showToast(text(R.string.vm_cut_scanning_toast, initialAudioClips.size))
            try {
                val perClipAudio = withContext(Dispatchers.IO) {
                    initialAudioClips.associate { clip ->
                        val targetCount = ((clip.sourceDurationMs / 50L)
                            .coerceIn(200L, 10_000L)).toInt()
                        val waveform = audioEngine.extractWaveform(clip.sourceUri, targetCount)
                        val sampleRate = if (clip.sourceDurationMs > 0L) {
                            (waveform.size * 1000L / clip.sourceDurationMs).coerceAtLeast(1L).toInt()
                        } else 20
                        clip.id to com.directorx.editor.engine.CutAssistantEngine.ClipAudio(
                            clipId = clip.id,
                            waveform = waveform,
                            sampleRate = sampleRate,
                            words = perClipWordsFor(clip.id, _state.value)
                        )
                    }
                }
                // Re-read live tracks AFTER the IO scan completes — clips may have
                // been mutated while we were busy. Filter both sides so the engine
                // only sees clips that still exist in both the scan and the live
                // state (and whose key invariants haven't drifted).
                val liveTracks = _state.value.tracks
                val liveClipIds = liveTracks.flatMap { it.clips }.map { it.id }.toSet()
                val validIds = targetClipIds intersect liveClipIds intersect perClipAudio.keys
                if (validIds.isEmpty()) {
                    showToast(text(R.string.vm_cut_source_missing_toast))
                    return@launch
                }
                val filteredTracks = liveTracks.map { track ->
                    track.copy(clips = track.clips.filter { it.id in validIds })
                }
                val filteredAudio = perClipAudio.filterKeys { it in validIds }
                val review = cutAssistantEngine.review(filteredTracks, filteredAudio, config).acceptAll()
                _state.update {
                    it.copy(ai = it.ai.copy(cutAssistantReview = review))
                        .copyPanel { panel -> panel.copy(panels = panel.panels.closeAll()) }
                }
                showToast(
                    if (review.proposals.isEmpty()) "Cut Assistant: nothing to trim"
                    else "Cut Assistant: ${review.proposals.size} proposed cut(s)"
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("CutAssistant", "review failed", e)
                showToast(text(R.string.editor_cut_assistant_failed_toast))
            }
        }
    }

    fun toggleCutProposal(id: String) {
        _state.update { s ->
            s.copyAi { ai -> ai.copy(cutAssistantReview = s.cutAssistantReview?.toggle(id)) }
        }
    }

    fun acceptAllCutProposals() {
        _state.update { s ->
            s.copyAi { ai -> ai.copy(cutAssistantReview = s.cutAssistantReview?.acceptAll()) }
        }
    }

    fun rejectAllCutProposals() {
        _state.update { s ->
            s.copyAi { ai -> ai.copy(cutAssistantReview = s.cutAssistantReview?.rejectAll()) }
        }
    }

    fun dismissCutAssistantReview() {
        _state.update { it.copyAi { ai -> ai.copy(cutAssistantReview = null) } }
    }

    /**
     * Apply every accepted proposal as a single undoable batch. Operations are
     * processed latest-first so each split's right-hand neighbours stay at
     * stable positions while we work backwards through the timeline.
     */
    fun applyAcceptedCuts() {
        val review = _state.value.cutAssistantReview ?: return
        val ops = cutAssistantEngine.planAcceptedOperations(review)
        if (ops.isEmpty()) {
            showToast(text(R.string.vm_cut_none_selected_toast))
            return
        }
        val applicableOps = ops.filter { op ->
            when (op) {
                is com.directorx.editor.engine.CutAssistantEngine.CutOperation.RippleDelete -> {
                    val state = _state.value
                    val splitIds = linkedClipIds(state.tracks, op.clipId)
                    val groupedIds = regroupedClipIdsForSplit(state.tracks, splitIds, op.timelineStartMs)
                    canDeleteTimelineRangeAtomically(
                        tracks = state.tracks,
                        clipId = op.clipId,
                        startMs = op.timelineStartMs,
                        endMs = op.timelineEndMs
                    ) && state.tracks.none { track ->
                        track.isLocked && track.clips.any { it.id in splitIds || it.id in groupedIds }
                    }
                }
            }
        }
        if (applicableOps.isEmpty()) {
            showToast(text(R.string.vm_cut_no_change_toast))
            return
        }
        saveUndoState("Apply Cut Assistant")
        var appliedSecondsReclaimed = 0L
        var appliedCount = 0
        applicableOps.forEach { op ->
            when (op) {
                is com.directorx.editor.engine.CutAssistantEngine.CutOperation.RippleDelete -> {
                    val originalClip = _state.value.tracks
                        .flatMap { it.clips }
                        .firstOrNull { it.id == op.clipId } ?: return@forEach
                    val firstSplitIds = splitClipAt(op.clipId, op.timelineStartMs)
                    // The middle+tail slice is the new id created by the first split.
                    val rightHalfId = firstSplitIds[op.clipId]
                        ?: return@forEach
                    val secondSplitIds = splitClipAt(rightHalfId, op.timelineEndMs)
                    val tailId = secondSplitIds[rightHalfId] ?: return@forEach
                    _state.update { s ->
                        val middleClipIds = expandTimelineEditClipIds(s.tracks, setOf(rightHalfId))
                        val markerRippleRanges = s.tracks
                            .firstOrNull { track -> track.clips.any { it.id == rightHalfId } }
                            ?.clips
                            ?.filter { it.id in middleClipIds }
                            ?.map { it.timelineStartMs to it.timelineEndMs }
                            .orEmpty()
                        val deletedSpanMs = s.tracks
                            .flatMap { it.clips }
                            .filter { it.id in middleClipIds }
                            .maxOfOrNull { it.durationMs }
                            ?: return@update s
                        appliedSecondsReclaimed += deletedSpanMs
                        appliedCount++
                        val timebase = s.project.timelineTimebase
                        s.copy(
                            tracks = rippleDeleteClips(s.tracks, middleClipIds, timebase),
                            waveforms = s.waveforms - middleClipIds,
                            trackedObjects = s.trackedObjects.filterNot {
                                it.sourceClipId in middleClipIds
                            },
                            timelineMarkers = s.timelineMarkers.mapNotNull { marker ->
                                rippleTimelinePosition(marker.timeMs, markerRippleRanges, timebase)
                                    ?.let { marker.copy(timeMs = it) }
                            },
                            chapterMarkers = s.chapterMarkers.mapNotNull { marker ->
                                rippleTimelinePosition(marker.timeMs, markerRippleRanges, timebase)
                                    ?.let { marker.copy(timeMs = it) }
                            },
                            beatMarkers = s.beatMarkers.mapNotNull { markerMs ->
                                rippleTimelinePosition(markerMs, markerRippleRanges, timebase)
                            }
                        )
                    }
                    AppLog.d(
                        "CutAssistant",
                        "Applied ${op.reason} cut ${op.timelineStartMs}..${op.timelineEndMs} on ${originalClip.id} (rightHalf=$rightHalfId, tail=$tailId)"
                    )
                }
            }
        }
        _state.update { s ->
            recalculateDuration(s.copyAi { ai -> ai.copy(cutAssistantReview = null) })
        }
        rebuildPlayerTimeline()
        saveProject()
        if (appliedCount == 0) {
            showToast(text(R.string.vm_cut_no_change_toast))
        } else {
            showToast(text(R.string.vm_cut_applied_toast, appliedCount, appliedSecondsReclaimed / 1000))
        }
    }

    private fun perClipWordsFor(
        clipId: String,
        state: EditorState
    ): List<com.directorx.editor.engine.whisper.SherpaAsrEngine.WordTimestamp> {
        val transcript = state.v369.transcript ?: return emptyList()
        if (transcript.clipId != clipId) return emptyList()
        return transcript.words.map { w ->
            com.directorx.editor.engine.whisper.SherpaAsrEngine.WordTimestamp(
                word = w.text,
                startTimeMs = w.startMs,
                endTimeMs = w.endMs,
                confidence = w.confidence
            )
        }
    }

    // --- Tracked objects (object-aware editing scaffold) ---

    /**
     * Insert or update a tracked object. Persisted via AutoSaveState so the
     * track survives app restart even before SAM 2 / MediaPipe are wired up
     * (manual placements still ride this same surface).
     */
    fun upsertTrackedObject(obj: com.directorx.editor.model.TrackedObject) {
        saveUndoState("Update tracked object")
        _state.update { s ->
            val existingIdx = s.trackedObjects.indexOfFirst { it.id == obj.id }
            val nextList = if (existingIdx >= 0) {
                s.trackedObjects.toMutableList().also { it[existingIdx] = obj }
            } else {
                s.trackedObjects + obj
            }
            s.copy(trackedObjects = nextList)
        }
        saveProject()
    }

    fun removeTrackedObject(id: String) {
        if (_state.value.trackedObjects.none { it.id == id }) return
        saveUndoState("Remove tracked object")
        _state.update { s ->
            s.copy(trackedObjects = s.trackedObjects.filterNot { it.id == id })
        }
        saveProject()
    }

    fun setTrackedObjectEnabled(id: String, enabled: Boolean) {
        _state.update { s ->
            s.copy(trackedObjects = s.trackedObjects.map { obj ->
                if (obj.id == id) obj.copy(isEnabled = enabled) else obj
            })
        }
        updatePreview()
        saveProject()
    }

    fun applyTrackedMosaicToObject(trackedObjectId: String) {
        val state = _state.value
        val trackedObject = state.trackedObjects.firstOrNull { it.id == trackedObjectId }
        if (trackedObject == null || !trackedObject.isEnabled || trackedObject.keyframes.isEmpty()) {
            showToast(text(R.string.vm_no_tracked_data_toast))
            return
        }

        val sourceClip = state.tracks
            .asSequence()
            .flatMap { it.clips.asSequence() }
            .firstOrNull { it.id == trackedObject.sourceClipId }
        if (sourceClip == null) {
            showToast(text(R.string.vm_tracked_clip_missing_toast))
            return
        }

        val alreadyApplied = sourceClip.effects.any {
            it.type == EffectType.TRACKED_MOSAIC && it.targetTrackedObjectId == trackedObject.id
        }
        if (alreadyApplied) {
            showToast(text(R.string.vm_tracked_mosaic_exists_toast))
            return
        }

        val effect = Effect(
            type = EffectType.TRACKED_MOSAIC,
            params = EffectType.defaultParams(EffectType.TRACKED_MOSAIC),
            targetTrackedObjectId = trackedObject.id
        )

        saveUndoState("Apply tracked mosaic")
        updateClipById(sourceClip.id) { clip ->
            clip.copy(effects = clip.effects + effect)
        }
        _state.update {
            it.copy(
                selectedClipId = sourceClip.id
            ).copyPanel { panel -> panel.copy(selectedEffectId = effect.id) }
        }
        updatePreview()
        saveProject()
        showToast(text(R.string.vm_tracked_mosaic_applied_toast, trackedObject.label))
    }

    // --- Storyboard ---

    fun showStoryboard() {
        pauseIfPlaying()
        _state.update { it.copyPanel { p -> p.copy(panels = p.panels.open(PanelId.STORYBOARD)) } }
    }

    fun hideStoryboard() {
        _state.update { it.copyPanel { p -> p.copy(panels = p.panels.close(PanelId.STORYBOARD)) } }
    }

    fun addStoryboardCard(shotText: String) {
        saveUndoState("Add storyboard card")
        _state.update { s ->
            val nextOrdinal = (s.storyboardCards.maxOfOrNull { it.ordinal } ?: -1) + 1
            s.copy(storyboardCards = s.storyboardCards + com.directorx.editor.model.StoryboardCard(
                ordinal = nextOrdinal,
                shotText = shotText
            ))
        }
        saveProject()
    }

    fun updateStoryboardCard(cardId: String, shotText: String? = null, status: com.directorx.editor.model.StoryboardCardStatus? = null, targetDurationMs: Long? = null) {
        _state.update { s ->
            s.copy(storyboardCards = s.storyboardCards.map { card ->
                if (card.id == cardId) card.copy(
                    shotText = shotText ?: card.shotText,
                    status = status ?: card.status,
                    targetDurationMs = targetDurationMs ?: card.targetDurationMs
                ) else card
            })
        }
        saveProject()
    }

    fun removeStoryboardCard(cardId: String) {
        if (_state.value.storyboardCards.none { it.id == cardId }) return
        saveUndoState("Remove storyboard card")
        _state.update { s ->
            s.copy(storyboardCards = s.storyboardCards.filterNot { it.id == cardId })
        }
        saveProject()
    }

    fun reorderStoryboardCards(fromIndex: Int, toIndex: Int) {
        _state.update { s ->
            val cards = s.storyboardCards.toMutableList()
            if (fromIndex !in cards.indices || toIndex !in cards.indices) return@update s
            val moved = cards.removeAt(fromIndex)
            cards.add(toIndex, moved)
            s.copy(storyboardCards = cards.mapIndexed { i, c -> c.copy(ordinal = i) })
        }
        saveProject()
    }

    // --- Multi-Cam Sync ---
    fun syncMultiCamClips() {
        val syncEligibleClips = _state.value.tracks
            .filter { it.type == TrackType.VIDEO }
            .flatMap { it.clips }
            .filter(::clipSupportsAudioSync)
        if (syncEligibleClips.size < 2) {
            showToast(text(R.string.vm_need_multicam_clips_toast))
            return
        }
        viewModelScope.launch {
            showToast(text(R.string.vm_syncing_clips_toast))
            try {
                val uris = syncEligibleClips.map { it.sourceUri }
                val referenceUri = uris.first()
                val otherUris = uris.drop(1)
                val results = withContext(Dispatchers.IO) {
                    multiCamEngine.syncMultipleClips(referenceUri, otherUris)
                }
                if (results.isNotEmpty()) {
                    saveUndoState("Multi-cam sync")
                    // Build offset list: first clip stays at 0, rest get offsets from sync results
                    val offsets = listOf(0L) + results.map { it.offsetMs }
                    // Build clip-id-to-offset map using the same order as syncEligibleClips
                    val clipIds = syncEligibleClips.map { it.id }
                    val offsetMap = clipIds.zip(offsets).toMap()
                    _state.update { s ->
                        s.copy(tracks = s.tracks.map { track ->
                            if (track.type == TrackType.VIDEO) {
                                track.copy(clips = track.clips.map { clip ->
                                    val offset = offsetMap[clip.id] ?: 0L
                                    clip.copy(timelineStartMs = (clip.timelineStartMs + offset).coerceAtLeast(0L))
                                })
                            } else track
                        })
                    }
                    rebuildTimeline()
                    saveProject()
                    showToast(text(R.string.vm_synced_clips_toast, offsets.size))
                } else {
                    showToast(text(R.string.vm_sync_failed_toast))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                AppLog.e("EditorViewModel", "Multi-cam sync failed", e)
                showToast(text(R.string.editor_multicam_sync_failed_toast))
            }
        }
    }

    fun applySpeakerAutoSwitch(
        speakerTurns: List<SpeakerSwitchPlanner.SpeakerTurn>,
        speakerToAngle: Map<String, Int> = emptyMap(),
        minDwellMs: Long = 2000L
    ) {
        val videoTracks = _state.value.tracks.filter { it.type == TrackType.VIDEO && it.isVisible }
        if (videoTracks.size < 2) {
            showToast(text(R.string.multicam_need_synced_tracks_toast))
            return
        }
        if (speakerTurns.isEmpty()) {
            showToast(text(R.string.multicam_no_speaker_turns_toast))
            return
        }

        val angles = videoTracks.mapIndexed { i, _ ->
            val assignedSpeaker = speakerToAngle.entries.firstOrNull { it.value == i }?.key
            SpeakerSwitchPlanner.Angle(angleIndex = i, assignedSpeakerId = assignedSpeaker)
        }
        val policy = SpeakerSwitchPlanner.SwitchPolicy(minDwellMs = minDwellMs)
        val plan = SpeakerSwitchPlanner.plan(speakerTurns, angles, policy)

        if (plan.cuts.isEmpty()) {
            showToast(text(R.string.multicam_no_switches_toast))
            return
        }

        val primaryTrack = videoTracks.first()
        val primaryClips = primaryTrack.clips.sortedBy { it.timelineStartMs }
        if (primaryClips.isEmpty()) return

        val newClips = mutableListOf<Clip>()
        for ((i, cut) in plan.cuts.withIndex()) {
            val nextCutMs = if (i + 1 < plan.cuts.size) plan.cuts[i + 1].timelineMs else
                primaryClips.maxOf { it.timelineEndMs }
            val sourceTrack = videoTracks.getOrNull(cut.angleIndex) ?: continue
            val sourceClip = sourceTrack.clips.firstOrNull {
                it.timelineStartMs <= cut.timelineMs && it.timelineEndMs > cut.timelineMs
            } ?: continue
            val sourceStartMs = sourceClip.trimStartMs
            val sourceEndMs = sourceClip.trimEndMs
            if (sourceEndMs <= sourceStartMs) continue

            // A one-millisecond floor keeps short source clips valid; the old
            // fixed 100 ms coerceIn bounds could throw when a source was shorter.
            val trimStart = (cut.timelineMs - sourceClip.timelineStartMs + sourceStartMs)
                .coerceIn(sourceStartMs, sourceEndMs - 1L)
            val trimEnd = ((nextCutMs - sourceClip.timelineStartMs) + sourceStartMs)
                .coerceIn(trimStart + 1L, sourceEndMs)

            newClips += sourceClip.copy(
                id = java.util.UUID.randomUUID().toString(),
                timelineStartMs = cut.timelineMs,
                trimStartMs = trimStart,
                trimEndMs = trimEnd
            )
        }

        if (newClips.isEmpty()) return
        saveUndoState("Speaker auto-switch")

        _state.update { s ->
            val updatedTracks = s.tracks.map { track ->
                if (track.id == primaryTrack.id) {
                    track.copy(clips = newClips.sortedBy { it.timelineStartMs })
                } else track
            }
            recalculateDuration(s.copy(tracks = updatedTracks))
        }
        rebuildPlayerTimeline()
        saveProject()
        showToast(text(R.string.multicam_applied_switches_toast, plan.cuts.size))
    }

    // --- Slip/Slide Edit ---
    private var isSlipEditActive = false
    private var isSlideEditActive = false
    private var slipEditStartTracks: List<Track>? = null
    private var slideEditStartTracks: List<Track>? = null
    private val timelineGestureUndo = GestureUndoTransaction<UndoAction> { initial, current ->
        hasSameClipTiming(initial.tracks, current.tracks)
    }

    fun beginSlipEdit() {
        if (isSlipEditActive) return
        if (!beginTimelineGestureUndo("Slip edit")) return
        isSlipEditActive = true
        slipEditStartTracks = _state.value.tracks
        // Freeze the player while the user drags so we don't rebuild it on every
        // pixel of motion. `setScrubbingMode(true)` lets ExoPlayer skip the expensive
        // seek+decode work; the actual timeline rebuild happens in endSlipEdit.
        playbackCoordinator.setScrubbingMode(true)
    }

    fun endSlipEdit() = finishSlipEdit(commit = true)

    fun cancelSlipEdit() = finishSlipEdit(commit = false)

    private fun finishSlipEdit(commit: Boolean) {
        if (!isSlipEditActive) return
        isSlipEditActive = false
        val finish = finishTimelineGestureUndo("Slip edit", commit)
        slipEditStartTracks = null
        playbackCoordinator.setScrubbingMode(false)
        if (finish.hadMutation) {
            rebuildPlayerTimeline()
            saveProject()
        }
    }

    fun beginSlideEdit() {
        if (isSlideEditActive) return
        if (!beginTimelineGestureUndo("Slide edit")) return
        isSlideEditActive = true
        slideEditStartTracks = _state.value.tracks
        playbackCoordinator.setScrubbingMode(true)
    }

    fun endSlideEdit() = finishSlideEdit(commit = true)

    fun cancelSlideEdit() = finishSlideEdit(commit = false)

    private fun finishSlideEdit(commit: Boolean) {
        if (!isSlideEditActive) return
        isSlideEditActive = false
        val finish = finishTimelineGestureUndo("Slide edit", commit)
        slideEditStartTracks = null
        playbackCoordinator.setScrubbingMode(false)
        if (finish.hadMutation) {
            rebuildPlayerTimeline()
            saveProject()
        }
    }

    fun slipClip(clipId: String, slipAmountMs: Long) {
        if (quantizeProjectDurationMs(slipAmountMs) == 0L) return
        val baseTracks = slipEditStartTracks ?: _state.value.tracks
        val linkedIds = linkedClipIds(baseTracks, clipId)
        if (baseTracks.any { track ->
                track.isLocked && track.clips.any { it.id in linkedIds }
            }
        ) {
            return
        }
        val candidateTracks = slipLinkedClipsOnTimeline(
            baseTracks,
            linkedIds,
            slipAmountMs,
            _state.value.project.timelineTimebase,
        )
        if (hasSameClipTiming(candidateTracks, baseTracks)) return
        markTimelineGestureMutation("Slip edit")
        _state.update { it.copy(tracks = candidateTracks) }
        // Intentionally NOT calling rebuildPlayerTimeline() here. Slip-drag fires
        // this method at touch-event rate (60–120 Hz); rebuilding ExoPlayer's
        // MediaItem set on every tick was the root cause of the "clunky" timeline.
        // Rebuild happens once in endSlipEdit() instead. ScrubbingMode in
        // beginSlipEdit() already suppresses intermediate decode work.
    }

    fun slideClip(clipId: String, slideAmountMs: Long) {
        if (quantizeProjectDurationMs(slideAmountMs) == 0L) return
        val tracks = slideEditStartTracks ?: _state.value.tracks
        val candidateTracks = planSlideTracks(tracks, clipId, slideAmountMs, _state.value.project.timelineTimebase)
        if (hasSameClipTiming(candidateTracks, tracks)) return
        markTimelineGestureMutation("Slide edit")
        _state.update { it.copy(tracks = candidateTracks) }
        // Deferred to endSlideEdit() to avoid per-frame player rebuilds during drag.
        // Same perf fix as slipClip — see comment there.
    }


    // --- Export ---
    fun cancelExport() = exportDelegate.cancelExport()
    fun resumeExport(entry: com.directorx.editor.engine.ExportHistoryEntry) = exportDelegate.resumeExport(entry)
    fun confirmPendingExport() = exportDelegate.confirmPendingExport()
    fun dismissPendingExport() = exportDelegate.dismissPendingExport()

    // --- Media Manager ---
    fun showMediaManager() {
        _state.update {
            it.copyMedia { media ->
                media.copy(metadataSidecarExport = MetadataSidecarExportUiState())
            }
        }
        refreshMediaRelinkReports(openPanelOnProblems = false)
        showPanel(PanelId.MEDIA_MANAGER)
    }
    fun hideMediaManager() = hidePanel(PanelId.MEDIA_MANAGER)

    fun updateMediaAssetMetadata(
        uri: Uri,
        notes: String,
        tags: List<String>,
    ) {
        val normalizedNotes = normalizeMediaAssetNotes(notes)
        val normalizedTags = normalizeMediaAssetTags(tags)
        var updatedAsset: ProjectMediaAsset? = null
        _state.update { current ->
            val uriString = uri.toString()
            val existing = current.media.mediaAssets.firstOrNull { asset ->
                asset.managedUri == uriString || asset.originalUri == uriString
            }
            val base = existing ?: ProjectMediaAsset(
                assetId = uriString,
                managedUri = uriString,
                originalUri = uriString,
                displayName = uri.lastPathSegment,
                mediaType = "video",
                mimeType = null,
                sizeBytes = 0L,
                durationMs = null,
                width = null,
                height = null,
                quickFingerprint = null,
                importStatus = "external",
                lastVerifiedAtEpochMs = System.currentTimeMillis(),
            )
            val next = base.copy(notes = normalizedNotes, tags = normalizedTags)
            updatedAsset = next
            current.copyMedia { media ->
                media.copy(
                    mediaAssets = (media.mediaAssets.filterNot { asset ->
                        asset.managedUri == uriString || asset.originalUri == uriString
                    } + next).distinctBy { it.assetId }
                )
            }
        }
        updatedAsset?.let { asset ->
            viewModelScope.launch(Dispatchers.IO) {
                val sidecarUpdated = writeManagedMediaAssetAnnotations(appContext, asset)
                if (!sidecarUpdated && Uri.parse(asset.managedUri).scheme == "file") {
                    _state.update { current ->
                        current.copy(toastMessage = "Project annotations were saved, but the media sidecar could not be updated.")
                    }
                }
            }
        }
        saveProject()
    }

    fun exportMetadataSidecar(
        uri: Uri,
        track: MetadataSidecarTrack,
        format: MetadataSidecarFormat,
    ) {
        val current = _state.value.media.metadataSidecarExport
        if (current.isExporting) return
        _state.update {
            it.copyMedia { media ->
                media.copy(
                    metadataSidecarExport = MetadataSidecarExportUiState(isExporting = true, progress = 0f)
                )
            }
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                metadataSidecarEngine.export(uri, track, format) { progress ->
                    _state.update { current ->
                        current.copyMedia { media ->
                            media.copy(
                                metadataSidecarExport = media.metadataSidecarExport.copy(
                                    isExporting = true,
                                    progress = progress.coerceIn(0f, 1f),
                                )
                            )
                        }
                    }
                }
            }
            val next = when (result) {
                is MetadataSidecarExportResult.Success -> {
                    val file = result.file
                    MetadataSidecarExportUiState(
                        file = MetadataSidecarExportFile(
                            path = file.absolutePath,
                            fileName = file.name,
                            sizeBytes = file.length(),
                            format = result.format,
                        ),
                        message = appContext.getString(
                            R.string.vm_metadata_sidecar_exported,
                            file.name,
                        ),
                    )
                }
                is MetadataSidecarExportResult.Unsupported ->
                    MetadataSidecarExportUiState(errorMessage = result.reason)
                is MetadataSidecarExportResult.Failed ->
                    MetadataSidecarExportUiState(errorMessage = result.reason)
            }
            _state.update {
                it.copyMedia { media -> media.copy(metadataSidecarExport = next) }
            }
        }
    }

    fun dismissMetadataSidecarExport() {
        _state.update {
            it.copyMedia { media ->
                media.copy(metadataSidecarExport = MetadataSidecarExportUiState())
            }
        }
    }

    fun reportMetadataSidecarShareFailure() {
        _state.update {
            it.copyMedia { media ->
                media.copy(
                    metadataSidecarExport = media.metadataSidecarExport.copy(
                        message = null,
                        errorMessage = appContext.getString(R.string.vm_metadata_sidecar_share_failed),
                    )
                )
            }
        }
    }

    private fun refreshMediaRelinkReports(openPanelOnProblems: Boolean) {
        val tracks = _state.value.tracks
        val imageOverlays = _state.value.imageOverlays
        if (tracks.flatMap { it.clips }.isEmpty() && imageOverlays.isEmpty()) {
            mediaRelinkProbeJob?.cancel()
            val healthReport = analyzeMediaHealthForState(_state.value, emptyList())
            _state.update { state ->
                state.copyMedia { media ->
                    media.copy(
                        relinkReports = emptyMap(),
                        diagnostics = emptyMap(),
                        healthReport = healthReport
                    )
                }
            }
            return
        }

        mediaRelinkProbeJob?.cancel()
        mediaRelinkProbeJob = viewModelScope.launch {
            val previousMissingIds = _state.value.media.relinkReports
                .filterValues { it.state == MediaRelinkProbe.RelinkState.MISSING }
                .keys
            val reports = mediaRelinkProbe.probeClips(tracks) + mediaRelinkProbe.probeImageOverlays(imageOverlays)
            val diagnostics = mediaDiagnosticsProbe.probeTracks(tracks, imageOverlays)

            // A probe may finish after the user has already edited/relinked media.
            // Discard that stale result instead of reintroducing old missing IDs.
            val latestState = _state.value
            if (latestState.tracks != tracks || latestState.imageOverlays != imageOverlays) {
                mediaRelinkRefreshJob?.cancel()
                mediaRelinkRefreshJob = viewModelScope.launch {
                    delay(250L)
                    refreshMediaRelinkReports(openPanelOnProblems = false)
                }
                return@launch
            }
            val healthReport = analyzeMediaHealthForState(latestState, diagnostics.values)
            val missingCount = reports.values.count { it.state == MediaRelinkProbe.RelinkState.MISSING }
            val unknownCount = reports.values.count { it.state == MediaRelinkProbe.RelinkState.UNKNOWN }
            val healthBlockingCount = healthReport.blockingCount
            val healthWarningCount = healthReport.warningCount
            _state.update { state ->
                state.copy(
                    media = state.media.copy(
                        relinkReports = reports,
                        diagnostics = diagnostics,
                        healthReport = healthReport
                    )
                )
                    .copyPanel { panel ->
                        panel.copy(
                            panels = if (
                                openPanelOnProblems &&
                                missingCount + unknownCount + healthBlockingCount + healthWarningCount > 0
                            ) {
                                panel.panels.open(PanelId.MEDIA_MANAGER)
                            } else {
                                panel.panels
                            }
                        )
                    }
            }
            val missingIds = reports
                .filterValues { it.state == MediaRelinkProbe.RelinkState.MISSING }
                .keys
            if (missingIds != previousMissingIds) {
                rebuildPlayerTimeline()
            }
            if (openPanelOnProblems) {
                val toastParts = mediaRelinkOpenToast(
                    missingCount = missingCount,
                    unknownCount = unknownCount,
                    healthBlockingCount = healthBlockingCount,
                    healthWarningCount = healthWarningCount
                )
                if (toastParts.isNotEmpty()) {
                    val renderedParts = toastParts.map { part ->
                        appContext.resources.getQuantityString(part.quantityResId, part.count, part.count)
                    }
                    val joined = renderedParts.drop(1).withIndex().fold(renderedParts.first()) { current, indexedNext ->
                        val next = indexedNext.value
                        text(
                            if (indexedNext.index == renderedParts.lastIndex - 1) {
                                R.string.vm_media_list_and
                            } else {
                                R.string.vm_media_list_comma
                            },
                            current,
                            next,
                        )
                    }
                    showToast(text(R.string.vm_media_check_toast, joined), ToastSeverity.Warning)
                }
            }
        }
    }

    fun jumpToClip(clipId: String) {
        val clip = _state.value.tracks.flatMap { it.clips }.find { it.id == clipId } ?: return
        val trackId = _state.value.tracks.find { it.clips.any { c -> c.id == clipId } }?.id
        seekTo(clip.timelineStartMs)
        selectClip(clipId, trackId)
        hideMediaManager()
    }

    fun jumpToSyncFrame(clipId: String, direction: SyncFrameDirection) {
        val snapshot = _state.value
        val clip = snapshot.tracks.flatMap { it.clips }.find { it.id == clipId } ?: return
        val trackId = snapshot.tracks.find { it.clips.any { candidate -> candidate.id == clipId } }?.id
        val relativePlayheadMs = (_playheadMs.value - clip.timelineStartMs)
            .coerceIn(0L, clip.durationMs.coerceAtLeast(0L))
        val sourceTargetMs = clip.timelineOffsetToSourceMs(relativePlayheadMs)
        viewModelScope.launch(Dispatchers.IO) {
            val sourceSyncMs = mediaDiagnosticsProbe.findNearestSyncFrame(
                uri = clip.sourceUri,
                targetMs = sourceTargetMs,
                direction = direction,
            )
            if (sourceSyncMs == null) {
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    showToast(text(R.string.vm_no_sync_frame_toast), ToastSeverity.Warning)
                }
                return@launch
            }
            val timelineOffsetMs = clip.sourceTimeToTimelineOffsetMs(sourceSyncMs)
            if (timelineOffsetMs == null) {
                withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    showToast(text(R.string.vm_no_sync_frame_toast), ToastSeverity.Warning)
                }
                return@launch
            }
            val timelinePositionMs = clip.timelineStartMs + timelineOffsetMs
            withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                seekTo(timelinePositionMs)
                selectClip(clipId, trackId)
                hideMediaManager()
            }
        }
    }

    fun removeUnusedMedia() {
        val usedUris = _state.value.tracks.flatMap { it.clips }.map { it.sourceUri.toString() }.toSet()
        // In Director X, all media is referenced by clips — there's no separate media pool.
        // "Unused" means tracks with zero clips. Remove empty non-default tracks.
        val defaultTrackCount = 2 // VIDEO + AUDIO
        val currentTracks = _state.value.tracks
        if (currentTracks.size <= defaultTrackCount) {
            showToast(text(R.string.vm_no_unused_tracks_toast))
            return
        }
        saveUndoState("Remove unused tracks")
        val kept = currentTracks.filter { it.clips.isNotEmpty() || it.index < defaultTrackCount }
            .mapIndexed { i, t -> t.copy(index = i) }
        _state.update { recalculateDuration(it.copy(tracks = kept)) }
        val removed = currentTracks.size - kept.size
        showToast(text(R.string.vm_removed_tracks_toast, removed))
        saveProject()
    }

    fun getMissingSources(): List<Uri> {
        val missingClipIds = _state.value.media.relinkReports
            .filter { it.value.state == MediaRelinkProbe.RelinkState.MISSING }
            .keys
        return _state.value.tracks
            .flatMap { track -> collectLeafMediaClips(track.clips) }
            .filter { it.id in missingClipIds }
            .map { it.sourceUri }
            .distinct()
    }

    // --- Audio Normalization (delegated) ---
    fun showAudioNorm() = audioMixerDelegate.showAudioNorm()
    fun hideAudioNorm() = audioMixerDelegate.hideAudioNorm()
    fun normalizeAudio(targetLufs: Float) = audioMixerDelegate.normalizeAudio(targetLufs)
    fun normalizeAllClips(targetLufs: Float) = audioMixerDelegate.normalizeAllClips(targetLufs)

    // --- Color Match ---
    fun colorMatchToReference(referenceClipId: String) {
        val targetClipId = _state.value.selectedClipId ?: return

        viewModelScope.launch {
            val refClip = _state.value.tracks.flatMap { it.clips }.find { it.id == referenceClipId }
            val targetClip = _state.value.tracks.flatMap { it.clips }.find { it.id == targetClipId }
            if (refClip == null || targetClip == null) {
                showToast(text(R.string.vm_clip_no_longer_exists_toast))
                return@launch
            }
            showToast(text(R.string.vm_analyzing_colors_toast))
            // Frame analysis uses a blocking MediaMetadataRetriever — keep it off the
            // main thread so the UI doesn't ANR on long/large source files.
            val (refStats, targetStats) = withContext(Dispatchers.IO) {
                val ref = com.directorx.editor.engine.ColorMatchEngine.analyzeFrame(
                    appContext, refClip.sourceUri, refClip.trimStartMs + refClip.durationMs / 2
                )
                val target = com.directorx.editor.engine.ColorMatchEngine.analyzeFrame(
                    appContext, targetClip.sourceUri, targetClip.trimStartMs + targetClip.durationMs / 2
                )
                ref to target
            }

            if (refStats != null && targetStats != null) {
                // Apply to the clip captured when the action started, not whatever is
                // selected now — selection can change during the async analysis above.
                if (_state.value.tracks.flatMap { it.clips }.none { it.id == targetClipId }) {
                    showToast(text(R.string.vm_clip_no_longer_exists_toast))
                    return@launch
                }
                saveUndoState("Color match")
                val grade = com.directorx.editor.engine.ColorMatchEngine.generateColorMatch(refStats, targetStats)
                updateClipById(targetClipId) { it.copy(colorGrade = grade) }
                updatePreview()
                saveProject()
                showToast(text(R.string.vm_color_matched_toast))
            } else {
                showToast(text(R.string.vm_color_analysis_failed_toast))
            }
        }
    }

    // --- Compound Clips ---
    fun createCompoundClip() {
        val selectedIds = _state.value.selectedClipIds
        if (selectedIds.size < 2) {
            showToast(text(R.string.vm_compound_select_clips_toast))
            return
        }
        saveUndoState("Create compound clip")

        _state.update { s ->
            val allClips = s.tracks.flatMap { it.clips }
            val selectedClips = allClips.filter { it.id in selectedIds }.sortedBy { it.timelineStartMs }
            if (selectedClips.isEmpty()) return@update s
            val selectedTrackIds = s.tracks
                .filter { track -> track.clips.any { it.id in selectedIds } }
                .map { it.id }
            val compoundTrackId = when {
                s.selectedTrackId != null && s.selectedTrackId in selectedTrackIds -> s.selectedTrackId
                else -> s.tracks
                    .filter { it.id in selectedTrackIds }
                    .minByOrNull { it.index }
                    ?.id
            } ?: return@update s

            val compoundStart = selectedClips.minOf { it.timelineStartMs }
            val compoundEnd = selectedClips.maxOf { it.timelineEndMs }

            // Create compound clip containing the selected clips
            val compoundDurationMs = compoundEnd - compoundStart
            val firstClip = selectedClips.first()
            val compoundClip = firstClip.copy(
                id = java.util.UUID.randomUUID().toString(),
                timelineStartMs = compoundStart,
                sourceDurationMs = compoundDurationMs,
                trimStartMs = 0L,
                trimEndMs = compoundDurationMs,
                speed = 1f,
                isCompound = true,
                compoundClips = selectedClips.map { it.copy() }
            )

            // Remove original clips and insert compound
            val tracks = s.tracks.map { track ->
                val remainingClips = track.clips.filter { it.id !in selectedIds }
                if (track.id == compoundTrackId) {
                    track.copy(clips = (remainingClips + compoundClip).sortedBy { it.timelineStartMs })
                } else {
                    track.copy(clips = remainingClips)
                }
            }

            recalculateDuration(s.copy(
                tracks = tracks,
                selectedClipIds = setOf(compoundClip.id),
                selectedClipId = compoundClip.id,
                selectedTrackId = compoundTrackId
            ))
        }
        rebuildPlayerTimeline()
        saveProject()
        showToast(text(R.string.vm_compound_created_toast))
    }

    // --- Text Templates ---
    fun showTextTemplates() = showPanel(PanelId.TEXT_TEMPLATES)
    fun hideTextTemplates() = hidePanel(PanelId.TEXT_TEMPLATES)

    fun applyTextTemplate(template: com.directorx.editor.model.TextTemplate) {
        saveUndoState("Apply text template")
        val playhead = _state.value.playheadMs
        template.layers.forEachIndexed { index, layer ->
            val overlay = layer.copy(
                id = UUID.randomUUID().toString(),
                startTimeMs = playhead + index * 100L,
                endTimeMs = playhead + template.durationMs + index * 100L
            )
            _state.update { s -> s.copy(textOverlays = s.textOverlays + overlay) }
        }
        saveProject()
        hideTextTemplates()
        showToast(text(R.string.vm_template_applied_toast, template.name))
    }

    // --- Project Archive ---
    fun exportProjectArchive() {
        viewModelScope.launch {
            showToast(text(R.string.vm_exporting_archive_toast))
            try {
                val s = _state.value
                val file = projectTransferCoordinator.exportArchive(
                    document = buildProjectDocument(s),
                    projectName = s.project.name,
                )
                showToast(
                    if (file != null) {
                        text(R.string.vm_backup_saved_toast, file.name)
                    } else {
                        text(R.string.vm_backup_export_failed_toast)
                    }
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                AppLog.e("EditorViewModel", "Project archive export failed", e)
                showToast(text(R.string.editor_archive_export_failed_toast))
            }
        }
    }

    /** Open a read-only timeline interchange preview from the editor's Exchange panel. */
    fun previewTimelineExchangeImport(uri: Uri, mediaRelocation: Map<String, Uri> = emptyMap()) {
        if (uri.scheme != "content") {
            showToast(text(R.string.vm_timeline_import_choose_readable), ToastSeverity.Warning)
            return
        }
        viewModelScope.launch {
            val item = timelineImportItem(uri)
            if (item == null) {
                showToast(text(R.string.vm_timeline_import_unsupported), ToastSeverity.Warning)
                return@launch
            }
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val preview = runCatching {
                withContext(Dispatchers.IO) { incomingDocumentImportRouter.preview(item, mediaRelocation) }
            }.getOrElse { error ->
                AppLog.e("EditorViewModel", "Timeline import preview failed", error)
                showToast(text(R.string.vm_timeline_import_preview_failed), ToastSeverity.Error)
                return@launch
            }
            val format = when (item.kind) {
                IncomingDocumentKind.TIMELINE_OTIO -> TimelineExchangeEngine.TimelineExchangeFormat.OTIO
                IncomingDocumentKind.TIMELINE_FCPXML -> TimelineExchangeEngine.TimelineExchangeFormat.FCPXML
                IncomingDocumentKind.TIMELINE_EDL -> TimelineExchangeEngine.TimelineExchangeFormat.EDL_CMX3600
                IncomingDocumentKind.EDIT_DECISION_JSON -> TimelineExchangeEngine.TimelineExchangeFormat.EDIT_DECISION_JSON
                else -> return@launch
            }
            val issues = buildList {
                preview.details.forEach { detail ->
                    add(TimelineExchangeValidator.Issue(
                        severity = TimelineExchangeValidator.Severity.INFO,
                        path = item.displayName,
                        message = detail,
                    ))
                }
                preview.warnings.forEach { warning ->
                    add(TimelineExchangeValidator.Issue(
                        severity = TimelineExchangeValidator.Severity.WARNING,
                        path = item.displayName,
                        message = warning,
                    ))
                }
                if (preview.status != IncomingDocumentImportStatus.READY) {
                    add(TimelineExchangeValidator.Issue(
                        severity = TimelineExchangeValidator.Severity.ERROR,
                        path = item.displayName,
                        message = preview.body,
                    ))
                }
            }
            val canParse = preview.status == IncomingDocumentImportStatus.READY
            _state.update { state ->
                state.copyMedia { media ->
                    media.copy(
                        timelineExchangeFeedback = TimelineExchangeFeedback(
                            succeeded = canParse,
                            title = preview.title,
                            body = preview.body + when {
                                preview.timelineImport?.readyForAtomicCommit == true -> "\n\nReview the report, then choose Apply to replace this project's timeline as one undoable edit."
                                preview.timelineImport?.unresolvedMediaUris?.isNotEmpty() == true -> "\n\nRelink each missing source to a local media file before applying. No project data has been changed."
                                else -> "\n\nNo project data has been changed. Resolve the reported issues before importing."
                            },
                            outputFileName = null,
                            timelineImport = preview.timelineImport,
                            timelineImportSource = item,
                            timelineImportRelocations = mediaRelocation,
                            report = TimelineExchangeValidator.Report(
                                format = format,
                                direction = TimelineExchangeValidator.Direction.IMPORT,
                                issues = issues,
                            ),
                        ),
                    )
                }
            }
        }
    }

    private fun timelineImportItem(uri: Uri): IncomingDocumentItem? {
        val displayName = resolveMediaDisplayName(appContext, uri)
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.trim()?.takeIf { it.isNotBlank() }
            ?: return null
        val kind = IncomingDocumentIntentParser.classify(displayName, null)
            ?.takeIf {
                it == IncomingDocumentKind.TIMELINE_OTIO ||
                    it == IncomingDocumentKind.TIMELINE_FCPXML ||
                    it == IncomingDocumentKind.TIMELINE_EDL ||
                    it == IncomingDocumentKind.EDIT_DECISION_JSON
            }
            ?: return null
        val sizeBytes = runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
                } else null
            }
        }.getOrNull()
        return IncomingDocumentItem(
            uri = uri,
            kind = kind,
            displayName = displayName,
            mimeType = runCatching { appContext.contentResolver.getType(uri) }.getOrNull(),
            sizeBytes = sizeBytes,
        )
    }

    fun exportToOtio() = exportTimeline(TimelineExportCoordinator.Format.OTIO)

    fun exportToFcpxml() = exportTimeline(TimelineExportCoordinator.Format.FCPXML)

    fun exportToEdl() = exportTimeline(TimelineExportCoordinator.Format.EDL)

    fun exportToEditDecisionJson() = exportTimeline(TimelineExportCoordinator.Format.EDIT_DECISION_JSON)

    private fun exportTimeline(format: TimelineExportCoordinator.Format) {
        viewModelScope.launch {
            val s = _state.value
            try {
                val videoTracks = s.tracks.filter { it.type == TrackType.VIDEO }
                val audioTracks = s.tracks.filter { it.type == TrackType.AUDIO }
                if (format == TimelineExportCoordinator.Format.OTIO &&
                    videoTracks.size == 1 &&
                    audioTracks.size <= 1 &&
                    withContext(Dispatchers.IO) { MoliMediaOrchestrator.isWorkerAvailable("ORBIT") }) {
                    val videoClips = videoTracks.single().clips
                        .sortedBy { it.timelineStartMs }
                        .map { clip ->
                            MoliOrbitVideoClip(
                                uri = clip.sourceUri,
                                sourceStartSeconds = clip.trimStartMs / 1000.0,
                                durationSeconds = (clip.trimEndMs - clip.trimStartMs) / 1000.0,
                                timelineStartSeconds = clip.timelineStartMs.coerceAtLeast(0L) / 1000.0,
                            )
                        }
                    val audioClips = audioTracks
                        .flatMap { it.clips }
                        .sortedBy { it.timelineStartMs }
                        .map { clip ->
                            MoliOrbitAudioClip(
                                uri = clip.sourceUri,
                                sourceStartSeconds = clip.trimStartMs / 1000.0,
                                durationSeconds = (clip.trimEndMs - clip.trimStartMs) / 1000.0,
                                timelineStartSeconds = clip.timelineStartMs.coerceAtLeast(0L) / 1000.0,
                            )
                        }
                    if (videoClips.isNotEmpty() && videoClips.size <= 128 && audioClips.size <= 32 &&
                        s.tracks.count { it.type == TrackType.VIDEO } == 1 &&
                        s.tracks.count { it.type == TrackType.AUDIO } <= 1) {
                        try {
                            moliMediaOrchestrator.buildTimeline(
                                name = s.project.name,
                                frameRate = s.exportConfig.frameRate.toDouble(),
                                clips = videoClips,
                                audioTracks = audioClips,
                                onEvent = { event ->
                                    if (event.status == "running") {
                                        AppLog.d(
                                            "MOLI ORBIT",
                                            "job ${(event.jobProgress * 100f).toInt()}% / step ${(event.progress * 100f).toInt()}%: ${event.message}",
                                        )
                                    }
                                },
                            )
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            AppLog.w(
                                "MOLI ORBIT",
                                "Timeline preflight was unavailable; retaining the full-fidelity Kotlin OTIO exporter",
                                failure
                            )
                        } catch (failure: LinkageError) {
                            AppLog.w(
                                "MOLI ORBIT",
                                "Native ORBIT linkage failed; retaining the full-fidelity Kotlin OTIO exporter",
                                failure
                            )
                        }
                    }
                }
                val result = timelineExportCoordinator.export(
                    TimelineExportCoordinator.Request(
                        format = format,
                        tracks = s.tracks,
                        textOverlays = s.textOverlays,
                        projectName = s.project.name,
                        frameRate = s.exportConfig.frameRate,
                        outputDirectory = java.io.File(
                            appContext.getExternalFilesDir(null),
                            "exports",
                        ),
                        timelineMarkers = s.timelineMarkers,
                        timebase = s.project.timelineTimebase,
                    )
                )
                withContext(Dispatchers.Main) { publishTimelineExportResult(result) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                AppLog.e("EditorViewModel", "${format.name} export failed", e)
                withContext(Dispatchers.Main) {
                    showToast(
                        text(
                            when (format) {
                                TimelineExportCoordinator.Format.OTIO -> R.string.editor_otio_export_failed_toast
                                TimelineExportCoordinator.Format.FCPXML -> R.string.editor_fcpxml_export_failed_toast
                                TimelineExportCoordinator.Format.EDL -> R.string.editor_edl_export_failed_toast
                                TimelineExportCoordinator.Format.EDIT_DECISION_JSON ->
                                    R.string.editor_edit_decision_json_export_failed_toast
                            }
                        )
                    )
                }
            }
        }
    }

    private fun publishTimelineExportResult(result: TimelineExportCoordinator.Result) {
        val outputFile = result.outputFile
        val formatName = result.format.name
        if (result.blocked) {
            val first = result.report.errors.first()
            _state.update {
                it.copyMedia { media ->
                    media.copy(
                        timelineExchangeFeedback = TimelineExchangeFeedback(
                            succeeded = false,
                            title = text(R.string.vm_timeline_export_blocked, formatName),
                            body = "Director X found a timeline issue that would make the handoff unreliable.",
                            outputFileName = null,
                            report = result.report,
                        )
                    )
                }
            }
            showToast(
                text(
                    when (result.format) {
                        TimelineExportCoordinator.Format.OTIO -> R.string.vm_otio_blocked_toast
                        TimelineExportCoordinator.Format.FCPXML -> R.string.vm_fcpxml_blocked_toast
                        TimelineExportCoordinator.Format.EDL -> R.string.vm_edl_blocked_toast
                        TimelineExportCoordinator.Format.EDIT_DECISION_JSON ->
                            R.string.vm_edit_decision_json_blocked_toast
                    },
                    first.path,
                    first.message,
                )
            )
            return
        }

        val file = requireNotNull(outputFile)
        _state.update {
            it.copyMedia { media ->
                media.copy(
                    timelineExchangeFeedback = TimelineExchangeFeedback(
                        succeeded = true,
                        title = if (result.report.issues.isEmpty()) "$formatName exported" else "$formatName exported with notes",
                        body = if (result.report.issues.isEmpty()) {
                            "Your timeline file is ready. Save a copy to a location you choose or share it with another app."
                        } else {
                            "The file was written, but the receiving editor may need manual cleanup."
                        },
                        outputFileName = file.name,
                        report = result.report,
                        outputFilePath = file.absolutePath,
                    )
                )
            }
        }
        val tail = if (result.report.warnings.isNotEmpty()) " (${result.report.summary})" else ""
        showToast(
            text(
                when (result.format) {
                    TimelineExportCoordinator.Format.OTIO -> R.string.vm_otio_exported_toast
                    TimelineExportCoordinator.Format.FCPXML -> R.string.vm_fcpxml_exported_toast
                    TimelineExportCoordinator.Format.EDL -> R.string.vm_edl_exported_toast
                    TimelineExportCoordinator.Format.EDIT_DECISION_JSON ->
                        R.string.vm_edit_decision_json_exported_toast
                },
                file.name,
                tail,
            )
        )
    }

    /**
     * Run the SAGE -> WAVE MIX pipeline, retain the result in durable app storage,
     * place it on the editor's audio timeline, and publish a Gallery-visible copy.
     * The timeline references the app-private durable copy so cache cleanup cannot
     * invalidate the project. MediaStore publication is best-effort after import.
     */
    val isMoliWaveMixAvailable: Boolean get() = moliMediaOrchestrator.isWaveMixAvailable()

    fun mixMoliAudioTracksIntoTimeline(
        tracks: List<MoliWaveTrack>,
        targetPeakDbfs: Double = -1.0,
    ) {
        if (tracks.isEmpty()) {
            showToast(text(R.string.vm_add_audio_source_before_mixing))
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isMoliWaveMixing = true, moliWaveMixProgress = 0f) }
            var cacheArtifact: File? = null
            var durableArtifact: File? = null
            try {
                val mixed = moliMediaOrchestrator.runSageWaveMix(
                    tracks = tracks,
                    targetPeakDbfs = targetPeakDbfs,
                    onEvent = { event ->
                        if (event.status == "running") {
                            val progress = event.jobProgress.coerceIn(0f, 1f)
                            _state.update { it.copy(moliWaveMixProgress = progress) }
                            AppLog.d(
                                "MOLI WAVE",
                                "job ${(progress * 100f).toInt()}% / step ${(event.progress * 100f).toInt()}%: ${event.message}",
                            )
                        }
                    },
                )
                cacheArtifact = mixed
                val destination = withContext(Dispatchers.IO) {
                    val durableRoot = File(appContext.filesDir, "moli-audio")
                    check(durableRoot.isDirectory || durableRoot.mkdirs()) {
                        "Unable to create durable MOLI audio storage"
                    }
                    val target = File(durableRoot, "moli-mix-${UUID.randomUUID()}.wav")
                    val staging = File(durableRoot, ".${target.name}.partial")
                    try {
                        java.io.FileOutputStream(staging).use { output ->
                            mixed.inputStream().use { input -> input.copyTo(output, 64 * 1024) }
                            output.fd.sync()
                        }
                        check(staging.isFile && staging.length() in 44L..(128L * 1024L * 1024L) &&
                            staging.renameTo(target)) {
                            "Unable to atomically retain the completed WAVE mix"
                        }
                    } finally {
                        staging.delete()
                    }
                    target
                }
                durableArtifact = destination
                // Use the worker's validated PCM frame count rather than relying on
                // device-specific WAV metadata probing; the import still creates an
                // undoable AUDIO clip, rebuilds playback, and autosaves.
                val pcmDataBytes = destination.length() - 44L
                check(pcmDataBytes > 0L && pcmDataBytes % 4L == 0L) {
                    "Generated WAVE file has an invalid PCM16 stereo data length"
                }
                val durationMs = (pcmDataBytes / 4L) * 1_000L / 48_000L
                check(clipEditingDelegate.addPcmAudioClipAwait(
                    Uri.fromFile(destination), durationMs
                )) { "The editor rejected the generated WAVE audio file" }
                withContext(Dispatchers.IO) { mixed.delete() }
                cacheArtifact = null
                showToast(text(R.string.vm_moli_wave_mix_added))
                try {
                    val published = withContext(Dispatchers.IO) {
                        saveExportedFileToMediaStore(appContext, destination)
                    }
                    showToast(published)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (publicationFailure: Exception) {
                    AppLog.w(
                        "MOLI WAVE",
                        "Timeline mix is safe in the project, but MediaStore publication failed",
                        publicationFailure,
                    )
                    showToast(text(R.string.vm_mix_added_gallery_copy_failed))
                }
            } catch (cancelled: CancellationException) {
                cacheArtifact?.delete()
                throw cancelled
            } catch (failure: Exception) {
                cacheArtifact?.delete()
                durableArtifact?.delete()
                AppLog.e("MOLI WAVE", "End-to-end audio mix failed", failure)
                showToast(
                    failure.message?.takeIf { it.isNotBlank() }
                        ?: "MOLI WAVE could not complete the audio mix."
                )
            } finally {
                _state.update { it.copy(isMoliWaveMixing = false, moliWaveMixProgress = 0f) }
            }
        }
    }

    // --- Linked A/V ---
    fun unlinkAudioVideo() {
        val selectedClipId = _state.value.selectedClipId ?: return
        val linkedIds = linkedClipIds(_state.value.tracks, selectedClipId)
        if (_state.value.tracks.any { track ->
                track.isLocked && track.clips.any { it.id in linkedIds }
            }
        ) {
            showToast(text(R.string.vm_track_locked_toast))
            return
        }
        saveUndoState("Unlink A/V")
        _state.update { state ->
            state.copy(tracks = state.tracks.map { track ->
                track.copy(clips = track.clips.map { clip ->
                    if (clip.id in linkedIds) clip.copy(linkedClipId = null) else clip
                })
            })
        }
        saveProject()
        showToast(text(R.string.vm_av_unlinked_toast))
    }

    // --- Captions ---
    fun showCaptionEditor() {
        showPanel(PanelId.CAPTION_EDITOR)
        _state.value.captionTranslationTargetLang?.let(::runCaptionTranslation)
    }
    fun hideCaptionEditor() = hidePanel(PanelId.CAPTION_EDITOR)

    fun generateAutoCaption() {
        val clipId = _state.value.selectedClipId ?: return
        viewModelScope.launch {
            showToast(text(R.string.vm_generating_captions_toast))
            runAiTool("auto_captions")
        }
    }

    // --- Chapter Markers ---
    fun showChapterMarkers() = showPanel(PanelId.CHAPTER_MARKERS)
    fun hideChapterMarkers() = hidePanel(PanelId.CHAPTER_MARKERS)

    fun addChapterMarker(marker: ChapterMarker) {
        saveUndoState("Add chapter")
        val totalDuration = _state.value.totalDurationMs
        val clampedMarker = marker.copy(timeMs = quantizeProjectTimeInRange(marker.timeMs, totalDuration))
        _state.update { s ->
            val updated = (s.chapterMarkers + clampedMarker).sortedBy { it.timeMs }
            s.copy(chapterMarkers = updated)
        }
        saveProject()
        showToast(text(R.string.vm_chapter_added_toast, formatTime(clampedMarker.timeMs)))
    }

    fun updateChapterMarker(index: Int, marker: ChapterMarker) {
        saveUndoState("Update chapter")
        val totalDuration = _state.value.totalDurationMs
        val clampedMarker = marker.copy(timeMs = quantizeProjectTimeInRange(marker.timeMs, totalDuration))
        _state.update { s ->
            if (index in s.chapterMarkers.indices) {
                val updated = s.chapterMarkers.toMutableList()
                updated[index] = clampedMarker
                s.copy(chapterMarkers = updated.sortedBy { it.timeMs })
            } else s
        }
        saveProject()
    }

    fun deleteChapterMarker(index: Int) {
        saveUndoState("Delete chapter")
        _state.update { s ->
            if (index in s.chapterMarkers.indices) {
                s.copy(chapterMarkers = s.chapterMarkers.toMutableList().also { it.removeAt(index) })
            } else s
        }
        saveProject()
    }

    private fun formatTime(ms: Long): String {
        val s = ms / 1000
        val m = s / 60
        return "%d:%02d".format(m, s % 60)
    }

    // --- Global Transitions ---

    fun addGlobalTransition(type: GlobalTransitionType) {
        saveUndoState("Add global transition")
        val totalDuration = _state.value.totalDurationMs
        val anchorMs = when (type) {
            GlobalTransitionType.FADE_FROM_BLACK, GlobalTransitionType.FADE_FROM_WHITE -> 0L
            GlobalTransitionType.FADE_TO_BLACK, GlobalTransitionType.FADE_TO_WHITE ->
                (totalDuration - 1000L).coerceAtLeast(0L)
        }
        val transition = GlobalTransition(
            type = type,
            durationMs = 1000L,
            timelineAnchorMs = anchorMs
        )
        _state.update { s ->
            s.copy(globalTransitions = s.globalTransitions + transition)
        }
        saveProject()
        showToast(type.displayName)
    }

    fun removeGlobalTransition(id: String) {
        saveUndoState("Remove global transition")
        _state.update { s ->
            s.copy(globalTransitions = s.globalTransitions.filter { it.id != id })
        }
        saveProject()
    }

    fun updateGlobalTransitionDuration(id: String, durationMs: Long) {
        val clamped = durationMs.coerceIn(100L, 5000L)
        _state.update { s ->
            s.copy(globalTransitions = s.globalTransitions.map {
                if (it.id == id) it.copy(durationMs = clamped) else it
            })
        }
        saveProject()
    }

    // --- Snapshot History ---
    fun showSnapshotHistory() = showPanel(PanelId.SNAPSHOT_HISTORY)
    fun hideSnapshotHistory() = hidePanel(PanelId.SNAPSHOT_HISTORY)

    /** Delete a checkpoint while keeping the latest deletion available for restoration. */
    fun deleteSnapshot(snapshotId: String) {
        val deletion = deleteSnapshotFromState(_state.value, snapshotId) ?: return
        _state.value = deletion.state
        _restorableSnapshot.value = deletion.deleted
        saveProject()
        showToast(text(R.string.vm_snapshot_deleted_toast, deletion.deleted.label))
    }

    /** Restore the latest deleted checkpoint, matching the single-item template restore affordance. */
    fun restoreDeletedSnapshot() {
        val snapshot = _restorableSnapshot.value ?: return
        if (_state.value.projectSnapshots.none { it.id == snapshot.id }) {
            _state.update { it.copy(projectSnapshots = it.projectSnapshots + snapshot) }
            saveProject()
            showToast(text(R.string.vm_snapshot_restored_toast, snapshot.label))
        }
        _restorableSnapshot.value = null
    }

    /** Drop the one-shot restore offer without changing the project. */
    fun dismissSnapshotRestore() {
        _restorableSnapshot.value = null
    }

    // --- Multi-select ---
    fun toggleClipMultiSelect(clipId: String) {
        _state.update { s ->
            val current = if (s.selectedClipIds.isEmpty()) {
                s.selectedClipId?.let(::setOf) ?: emptySet()
            } else {
                s.selectedClipIds
            }
            val updated = when {
                current.size == 1 && clipId in current -> current
                clipId in current -> current - clipId
                else -> current + clipId
            }
            val soleSelectedClipId = updated.singleOrNull()
            val soleSelectedTrackId = soleSelectedClipId?.let { selectedId ->
                s.tracks.firstOrNull { track -> track.clips.any { clip -> clip.id == selectedId } }?.id
            }
            s.copy(
                selectedClipIds = updated,
                selectedClipId = if (updated.size == 1) soleSelectedClipId else null,
                selectedTrackId = if (updated.size == 1) soleSelectedTrackId else null
            )
        }
    }

    fun clearMultiSelect() {
        _state.update { s ->
            val selectedClipEntries = s.tracks.flatMap { track ->
                track.clips
                    .filter { clip -> clip.id in s.selectedClipIds }
                    .map { clip -> track.id to clip }
            }
            val activeSelection = s.selectedClipId
                ?.let { selectedId ->
                    selectedClipEntries.firstOrNull { (_, clip) -> clip.id == selectedId }
                }
                ?: selectedClipEntries.firstOrNull { (_, clip) ->
                    _playheadMs.value in clip.timelineStartMs until clip.timelineEndMs
                }
                ?: selectedClipEntries.minByOrNull { (_, clip) ->
                    kotlin.math.abs(clip.timelineStartMs - _playheadMs.value)
                }
            val activeClipId = activeSelection?.second?.id
            val activeTrackId = activeSelection?.first
            s.copy(
                selectedClipIds = activeClipId?.let(::setOf) ?: emptySet(),
                selectedClipId = activeClipId,
                selectedTrackId = activeTrackId
            )
        }
    }

    fun groupSelectedClips() {
        val ids = _state.value.selectedClipIds
        if (ids.size < 2) { showToast(text(R.string.vm_select_clips_to_group_toast)); return }
        val groupId = java.util.UUID.randomUUID().toString()
        saveUndoState("Group clips")
        _state.update { s ->
            s.copy(tracks = s.tracks.map { track ->
                track.copy(clips = track.clips.map { clip ->
                    if (clip.id in ids) clip.copy(groupId = groupId) else clip
                })
            })
        }
        saveProject()
        showToast(text(R.string.vm_clips_grouped_toast, ids.size))
    }

    fun ungroupSelectedClips() {
        val ids = _state.value.selectedClipIds
        val hasGroupedSelection = _state.value.tracks
            .flatMap { it.clips }
            .any { it.id in ids && it.groupId != null }
        if (!hasGroupedSelection) {
            showToast(text(R.string.vm_select_grouped_clips_to_ungroup_toast))
            return
        }
        saveUndoState("Ungroup clips")
        _state.update { s ->
            s.copy(tracks = s.tracks.map { track ->
                track.copy(clips = track.clips.map { clip ->
                    if (clip.id in ids) clip.copy(groupId = null) else clip
                })
            })
        }
        saveProject()
        showToast(text(R.string.vm_clips_ungrouped_toast))
    }

    fun deleteMultiSelectedClips() {
        clipEditingDelegate.deleteSelectedClip()
    }

    /**
     * Analyze the selected clip with the registered MOLI CHROMA worker and
     * commit its returned descriptors as one undoable editor transaction.
     */
    fun analyzeSelectedClipWithMoliChroma(mode: String = "AUTO_COLOR") {
        val initial = _state.value
        val clipId = initial.selectedClipId ?: initial.selectedClipIds.singleOrNull()
        if (clipId == null) {
            showToast(text(R.string.vm_no_clips_selected_toast))
            return
        }
        val location = initial.tracks.firstNotNullOfOrNull { track ->
            track.clips.firstOrNull { it.id == clipId }?.let { track to it }
        }
        if (location == null) {
            showToast(text(R.string.ai_clip_missing_toast))
            return
        }
        if (location.first.isLocked) {
            showToast(text(R.string.vm_unlock_track_before_chroma))
            return
        }
        val sourceUri = location.second.sourceUri
        val safeMode = mode.trim().uppercase()
        if (safeMode !in setOf("AUTO_COLOR", "AUTO_KEY")) {
            showToast(text(R.string.chroma_supported_operations))
            return
        }
        viewModelScope.launch {
            try {
                val outputs = moliMediaOrchestrator.analyzeChroma(
                    uri = sourceUri,
                    mode = safeMode,
                    onEvent = { event ->
                        if (event.status == "running") {
                            AppLog.d(
                                "MOLI CHROMA",
                                "job ${(event.jobProgress * 100f).toInt()}% / step ${(event.progress * 100f).toInt()}%: ${event.message}",
                            )
                        }
                    },
                )
                val effects = MoliEditorResultMapper.chromaEffects(outputs)
                if (effects.isEmpty()) {
                    showToast(text(R.string.chroma_no_correction))
                    return@launch
                }
                val live = _state.value
                val liveLocation = live.tracks.firstNotNullOfOrNull { track ->
                    track.clips.firstOrNull { it.id == clipId }?.let { track to it }
                }
                if (liveLocation == null || liveLocation.first.isLocked ||
                    liveLocation.second.sourceUri != sourceUri) {
                    showToast(text(R.string.chroma_stale_clip))
                    return@launch
                }
                val effectTypes = effects.map { it.type }.toSet()
                saveUndoState("Apply MOLI CHROMA analysis")
                _state.update { state ->
                    state.copy(tracks = state.tracks.map { track ->
                        track.copy(clips = track.clips.map { clip ->
                            if (clip.id != clipId) clip else clip.copy(
                                effects = clip.effects.filterNot { it.type in effectTypes } + effects
                            )
                        })
                    })
                }
                rebuildPlayerTimeline()
                saveProject()
                showToast(text(R.string.chroma_effects_applied, effects.size))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLog.w("MOLI CHROMA", "Analysis or editor commit failed", failure)
                showToast(text(R.string.chroma_analysis_failed))
            }
        }
    }

    fun applyEffectToSelectedClips(effect: Effect) {
        val ids = _state.value.selectedClipIds
        if (ids.isEmpty()) { showToast(text(R.string.vm_no_clips_selected_toast)); return }
        saveUndoState("Apply ${effect.type.name} to ${ids.size} clips")
        _state.update { s ->
            s.copy(tracks = s.tracks.map { track ->
                track.copy(clips = track.clips.map { clip ->
                    if (clip.id in ids && clip.effects.none { it.type == effect.type }) {
                        clip.copy(effects = clip.effects + effect.copy(
                            id = java.util.UUID.randomUUID().toString()
                        ))
                    } else clip
                })
            })
        }
        rebuildPlayerTimeline()
        saveProject()
        showToast(text(R.string.vm_multi_effect_applied_toast, effect.type.name, ids.size))
    }

    fun applySpeedToSelectedClips(speed: Float) {
        val ids = _state.value.selectedClipIds
        if (ids.isEmpty()) { showToast(text(R.string.vm_no_clips_selected_toast)); return }
        val clampedSpeed = speed.coerceIn(0.1f, 100f)
        saveUndoState("Set speed ${clampedSpeed}x on ${ids.size} clips")
        _state.update { s ->
            s.copy(tracks = s.tracks.map { track ->
                track.copy(clips = track.clips.map { clip ->
                    if (clip.id in ids) clip.copy(speed = clampedSpeed) else clip
                })
            })
        }
        rebuildPlayerTimeline()
        saveProject()
        showToast(text(R.string.vm_multi_speed_applied_toast, clampedSpeed, ids.size))
    }

    fun applyVolumeToSelectedClips(volume: Float) {
        val ids = _state.value.selectedClipIds
        if (ids.isEmpty()) { showToast(text(R.string.vm_no_clips_selected_toast)); return }
        val clampedVolume = volume.coerceIn(0f, 3f)
        saveUndoState("Set volume on ${ids.size} clips")
        _state.update { s ->
            s.copy(tracks = s.tracks.map { track ->
                track.copy(clips = track.clips.map { clip ->
                    if (clip.id in ids) clip.copy(volume = clampedVolume) else clip
                })
            })
        }
        saveProject()
        showToast(text(R.string.vm_multi_volume_applied_toast, ids.size))
    }

    fun copyEffectsToSelectedClips() {
        val state = _state.value
        val sourceEffects = state.copiedEffects
        if (sourceEffects.isEmpty()) { showToast(text(R.string.effects_none_copied_toast)); return }
        val ids = state.selectedClipIds
        if (ids.isEmpty()) { showToast(text(R.string.vm_no_clips_selected_toast)); return }
        saveUndoState("Paste effects to ${ids.size} clips")
        _state.update { s ->
            s.copy(tracks = s.tracks.map { track ->
                track.copy(clips = track.clips.map { clip ->
                    if (clip.id in ids) {
                        val existingTypes = clip.effects.map { it.type }.toSet()
                        val newEffects = sourceEffects
                            .filter { it.type !in existingTypes }
                            .map { it.copy(id = java.util.UUID.randomUUID().toString()) }
                        clip.copy(effects = clip.effects + newEffects)
                    } else clip
                })
            })
        }
        rebuildPlayerTimeline()
        saveProject()
        showToast(text(R.string.vm_multi_effects_pasted_toast, ids.size))
    }

    // --- Subtitle Export ---
    fun exportSubtitles(format: SubtitleFormat) {
        val captions = _state.value.tracks.flatMap { it.clips }.flatMap { clip ->
            clip.captions.map { c -> c.copy(
                startTimeMs = c.startTimeMs + clip.timelineStartMs,
                endTimeMs = c.endTimeMs + clip.timelineStartMs
            ) }
        }
        if (captions.isEmpty()) {
            showToast(text(R.string.vm_no_captions_to_export_toast))
            return
        }
        viewModelScope.launch {
            val dir = java.io.File(appContext.getExternalFilesDir(null), "subtitles")
            if (!dir.isDirectory && !dir.mkdirs()) {
                showToast(text(R.string.vm_subtitle_export_failed_toast))
                return@launch
            }
            val file = java.io.File(
                dir,
                "${sanitizedProjectFileStem(_state.value.project.name)}.${format.extension}"
            )
            val success = if (
                format == SubtitleFormat.SRT &&
                MoliMediaOrchestrator.isScribeAvailable()
            ) {
                val segments = MoliMediaOrchestrator.buildScribeSegments(captions)
                if (segments.length() == 0) {
                    false
                } else {
                    var scribeOutput: File? = null
                    try {
                        scribeOutput = moliMediaOrchestrator.writeSubtitles(segments)
                        com.directorx.editor.engine.writeUtf8TextAtomically(file, scribeOutput.readText(Charsets.UTF_8))
                        true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Throwable) {
                        AppLog.w("MOLI", "SCRIBE subtitle export failed; using the compatible subtitle exporter", failure)
                        SubtitleExporter.export(captions, format, file)
                    } finally {
                        scribeOutput?.delete()
                    }
                }
            } else {
                SubtitleExporter.export(captions, format, file)
            }
            if (success) {
                showToast(text(R.string.vm_subtitle_exported_toast, file.name))
            } else {
                showToast(text(R.string.vm_subtitle_export_failed_toast))
            }
        }
    }

    // --- PiP ---
    fun applyPipPreset(preset: com.directorx.editor.ui.editor.PipPreset) {
        if (_state.value.selectedClipId == null) return
        saveUndoState("PiP preset")
        updateSelectedClip { it.copy(positionX = preset.posX, positionY = preset.posY, scaleX = preset.scaleX, scaleY = preset.scaleY) }
        rebuildPlayerTimeline()
        saveProject()
    }

    fun showPipPresets() = showPanel(PanelId.PIP_PRESETS)
    fun hidePipPresets() = hidePanel(PanelId.PIP_PRESETS)

    fun showChromaKey() {
        val clipId = _state.value.selectedClipId ?: return
        val clip = _state.value.tracks.asSequence()
            .flatMap { it.clips.asSequence() }
            .firstOrNull { it.id == clipId } ?: return
        if (clip.effects.none { it.type == EffectType.CHROMA_KEY }) {
            addEffect(
                clipId,
                Effect(
                    type = EffectType.CHROMA_KEY,
                    params = EffectType.defaultParams(EffectType.CHROMA_KEY),
                ),
            )
        }
        showPanel(PanelId.CHROMA_KEY)
    }

    /**
     * Resolve the effect from the current editor state for every parameter event.
     * Do not retain a panel-composition snapshot: the selected clip/effect can
     * change while a slider gesture is active or while the sheet is animating.
     */
    fun updateChromaKeyParams(params: Map<String, Float>) {
        val current = _state.value
        val clipId = current.selectedClipId ?: return
        var effect = current.tracks.asSequence()
            .flatMap { it.clips.asSequence() }
            .firstOrNull { it.id == clipId }
            ?.effects
            ?.firstOrNull { it.type == EffectType.CHROMA_KEY }

        if (effect == null) {
            addEffect(
                clipId,
                Effect(
                    type = EffectType.CHROMA_KEY,
                    params = EffectType.defaultParams(EffectType.CHROMA_KEY),
                ),
            )
            effect = _state.value.tracks.asSequence()
                .flatMap { it.clips.asSequence() }
                .firstOrNull { it.id == clipId }
                ?.effects
                ?.firstOrNull { it.type == EffectType.CHROMA_KEY }
        }

        effect?.let { updateEffect(clipId, it.id, params) }
    }

    fun hideChromaKey() = hidePanel(PanelId.CHROMA_KEY)

    // --- v3.69 features hub ---
    fun showV369Features() = showPanel(PanelId.V369_FEATURES)
    fun hideV369Features() = hidePanel(PanelId.V369_FEATURES)

    // --- Video Scopes ---
    private val _scopeFrame = MutableStateFlow<android.graphics.Bitmap?>(null)
    val scopeFrame: StateFlow<android.graphics.Bitmap?> = _scopeFrame.asStateFlow()

    fun toggleScopes() {
        val willShow = !_state.value.panels.isOpen(PanelId.SCOPES)
        _state.update {
            it.copyPanel { panel ->
                panel.copy(
                    panels = if (willShow) {
                        panel.panels.open(PanelId.SCOPES)
                    } else {
                        panel.panels.close(PanelId.SCOPES)
                    }
                )
            }
        }
        if (willShow) updateScopeFrame()
    }

    fun updateScopeFrame() {
        val clip = getSelectedClip() ?: _state.value.tracks
            .flatMap { it.clips }.firstOrNull() ?: return
        val relativeOffset = _state.value.playheadMs - clip.timelineStartMs
        val playheadInClip = clip.timelineOffsetToSourceMs(relativeOffset)
        viewModelScope.launch(Dispatchers.IO) {
            val frame = videoEngine.extractThumbnail(
                clip.sourceUri, playheadInClip * 1000, 256, 144
            )
            _scopeFrame.value = frame
        }
    }

    fun setScopeType(type: com.directorx.editor.ui.editor.ScopeType) {
        _state.update { it.copy(activeScopeType = type) }
    }

    // --- Transform overlay ---
    fun setClipAnchor(x: Float, y: Float) {
        updateSelectedClip { it.copy(anchorX = x, anchorY = y) }
    }

    // --- Auto-ducking ---
    fun autoDuck() {
        val s = _state.value
        val musicTracks = s.tracks.filter { it.type == TrackType.AUDIO }
        val voiceTracks = s.tracks.filter { it.type == TrackType.VIDEO && !it.isMuted }

        if (musicTracks.isEmpty() || voiceTracks.isEmpty()) {
            showToast(text(R.string.vm_need_voice_music_ducking_toast))
            return
        }

        viewModelScope.launch {
            showToast(text(R.string.vm_analyzing_speech_toast))
            try {
                val voiceClip = voiceTracks
                    .flatMap { it.clips }
                    .firstOrNull(::clipHasAudio)

                if (voiceClip == null) {
                    showToast(text(R.string.vm_need_video_audio_ducking_toast))
                    return@launch
                }

                val waveform = withContext(Dispatchers.IO) {
                    audioEngine.extractWaveform(voiceClip.sourceUri, 44100)
                }
                val pcm = ShortArray(waveform.size) { (waveform[it] * 32767).toInt().toShort() }
                val speechRegions = withContext(Dispatchers.Default) {
                    com.directorx.editor.engine.AudioEffectsEngine.detectSpeechRegions(pcm, 44100, 1)
                }

                if (speechRegions.isEmpty()) {
                    showToast(text(R.string.vm_no_speech_detected_toast))
                    return@launch
                }

                saveUndoState("Auto duck")

                // Create volume keyframes on music tracks
                _state.update { state ->
                    state.copy(tracks = state.tracks.map { track ->
                        if (track.type == TrackType.AUDIO) {
                            track.copy(clips = track.clips.map { clip ->
                                val duckKeyframes = mutableListOf<com.directorx.editor.model.Keyframe>()
                                for ((start, end) in speechRegions) {
                                    duckKeyframes.addAll(
                                        com.directorx.editor.engine.KeyframeEngine.createVolumeDuck(
                                            startMs = start, endMs = end,
                                            normalVolume = clip.volume, duckVolume = clip.volume * 0.15f
                                        )
                                    )
                                }
                                clip.copy(keyframes = clip.keyframes + duckKeyframes)
                            })
                        } else track
                    })
                }
                saveProject()
                showToast(text(R.string.vm_ducking_applied_toast, speechRegions.size))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                AppLog.e("EditorViewModel", "Auto-duck failed", e)
                showToast(text(R.string.editor_auto_duck_failed_toast))
            }
        }
    }

    // Voiceover recording
    @Volatile
    private var voiceoverDurationJob: Job? = null

    fun startVoiceover() {
        pauseIfPlaying()
        ttsEngine.stopPreview()
        val file = voiceoverEngine.startRecording()
        if (file == null) {
            showToast(text(R.string.vm_mic_access_failed_toast))
            return
        }
        _state.update { it.copy(isRecordingVoiceover = true, voiceoverDurationMs = 0L) }
        voiceoverDurationJob = viewModelScope.launch {
            while (isActive) {
                delay(100)
                _state.update { it.copy(voiceoverDurationMs = voiceoverEngine.getRecordingDurationMs()) }
            }
        }
    }

    fun stopVoiceover() {
        voiceoverDurationJob?.cancel()
        val uri = voiceoverEngine.stopRecording()
        _state.update { it.copy(isRecordingVoiceover = false) }
        if (uri != null) {
            addClipToTrack(uri, TrackType.AUDIO)
            showToast(text(R.string.vm_voiceover_added_toast))
        } else {
            showToast(text(R.string.vm_voiceover_failed_toast))
        }
    }

    fun setClipVolume(clipId: String, volume: Float) {
        val safeVolume = safeEditorFloat(volume, 1f, 0f, 2f)
        updateClipById(clipId) { it.copy(volume = safeVolume) }
        // saveProject() deferred to endVolumeChange() — slider fires this 60 Hz.
    }

    fun beginVolumeChange() {
        saveUndoState("Change volume")
    }

    fun endVolumeChange() {
        rebuildPlayerTimeline()
        saveProject()
    }

    fun beginTransformChange() {
        saveUndoState("Transform clip")
    }

    fun endTransformChange() {
        rebuildPlayerTimeline()
        saveProject()
    }

    fun setClipTransform(clipId: String, positionX: Float? = null, positionY: Float? = null,
                         scaleX: Float? = null, scaleY: Float? = null, rotation: Float? = null) {
        updateClipById(clipId) { clip ->
            clip.copy(
                positionX = safeEditorFloat(positionX ?: clip.positionX, clip.positionX, -10f, 10f),
                positionY = safeEditorFloat(positionY ?: clip.positionY, clip.positionY, -10f, 10f),
                scaleX = safeEditorFloat(scaleX ?: clip.scaleX, clip.scaleX, 0.1f, 5f),
                scaleY = safeEditorFloat(scaleY ?: clip.scaleY, clip.scaleY, 0.1f, 5f),
                rotation = safeEditorFloat(rotation ?: clip.rotation, clip.rotation, -3600f, 3600f)
            )
        }
        updatePreview()
        // saveProject() deferred to endTransformChange() — preview pinch/drag fires
        // this method at touch-event rate. beginTransformChange + endTransformChange
        // bracket the gesture.
    }

    fun toggleClipFlipHorizontal(clipId: String) {
        toggleClipFlip(clipId, horizontal = true)
    }

    fun toggleClipFlipVertical(clipId: String) {
        toggleClipFlip(clipId, horizontal = false)
    }

    private fun toggleClipFlip(clipId: String, horizontal: Boolean) {
        val clip = _state.value.tracks.asSequence()
            .flatMap { it.clips.asSequence() }
            .firstOrNull { it.id == clipId }
            ?: return
        saveUndoState(if (horizontal) "Flip clip horizontally" else "Flip clip vertically")
        updateClipById(clipId) { current ->
            if (horizontal) {
                current.copy(flipHorizontal = !current.flipHorizontal)
            } else {
                current.copy(flipVertical = !current.flipVertical)
            }
        }
        rebuildPlayerTimeline()
        saveProject()
    }

    fun resetClipTransform(clipId: String) {
        saveUndoState("Reset transform")
        updateClipById(clipId) {
            it.copy(
                positionX = 0f,
                positionY = 0f,
                scaleX = 1f,
                scaleY = 1f,
                flipHorizontal = false,
                flipVertical = false,
                rotation = 0f,
            )
        }
        saveProject()
    }

    fun beginOpacityChange() {
        saveUndoState("Adjust opacity")
    }

    fun endOpacityChange() {
        rebuildPlayerTimeline()
        saveProject()
    }

    fun setClipOpacity(clipId: String, opacity: Float) {
        updateClipById(clipId) { it.copy(opacity = opacity.coerceIn(0f, 1f)) }
        updatePreview()
        // saveProject() deferred to endOpacityChange() — slider-driven, see above.
    }

    fun beginFadeAdjust() {
        saveUndoState("Adjust fade")
    }

    fun endFadeAdjust() {
        saveProject()
    }

    fun setClipFadeIn(clipId: String, fadeInMs: Long) {
        updateClipById(clipId) { clip ->
            val maxFade = (clip.durationMs - clip.fadeOutMs).coerceAtLeast(0L)
            clip.copy(fadeInMs = fadeInMs.coerceIn(0L, maxFade))
        }
        // saveProject() deferred to endFadeAdjust().
    }

    fun setClipFadeOut(clipId: String, fadeOutMs: Long) {
        updateClipById(clipId) { clip ->
            val maxFade = (clip.durationMs - clip.fadeInMs).coerceAtLeast(0L)
            clip.copy(fadeOutMs = fadeOutMs.coerceIn(0L, maxFade))
        }
        // saveProject() deferred to endFadeAdjust().
    }

    // Export
    fun updateExportConfig(config: ExportConfig) {
        val colorPolicyChanged = config.colorPolicy != _state.value.exportConfig.colorPolicy
        _state.update { it.copyExport { export -> export.copy(config = config) } }
        // The preview renders with the same Media3 HDR mode as the export.
        if (colorPolicyChanged) rebuildPlayerTimeline()
    }

    fun startExport(outputDir: File) = exportDelegate.startExport(outputDir)
    fun getShareIntent(): Intent? = exportDelegate.getShareIntent()
    fun saveToGallery() = exportDelegate.saveToGallery()

    // Undo/Redo
    fun undo() {
        val undoStack = _state.value.undoStack
        if (undoStack.isEmpty()) return

        val action = undoStack.last()
        val currentAction = UndoAction(
            "Redo",
            _state.value.tracks.map { it.copy() },
            _state.value.textOverlays.toList(),
            imageOverlays = _state.value.imageOverlays.toList(),
            timelineMarkers = _state.value.timelineMarkers.toList(),
            chapterMarkers = _state.value.chapterMarkers.toList(),
            drawingPaths = _state.value.drawingPaths.toList(),
            beatMarkers = _state.value.beatMarkers.toList(),
            trackedObjects = _state.value.trackedObjects.toList(),
            globalTransitions = _state.value.globalTransitions.toList(),
            storyboardCards = _state.value.storyboardCards.toList(),
            transcript = _state.value.v369.transcript,
            playheadMs = _playheadMs.value,
            selectedClipId = _state.value.selectedClipId,
            selectedTrackId = _state.value.selectedTrackId,
            selectedClipIds = _state.value.selectedClipIds,
            aiUsageLedger = _state.value.aiUsageLedger,
            project = _state.value.project
        )

        _state.update {
            val restored = recalculateDuration(it.withUndoDocument(action).copy(
                project = action.project ?: it.project,
                undoStack = undoStack.dropLast(1),
                redoStack = (it.redoStack + currentAction).takeLast(50)
            ))
            // Clamp the restored playhead to the restored timeline duration so
            // undoing a "delete last clip" doesn't leave the playhead dangling
            // past the new timeline end.
            val clampedPlayhead = action.playheadMs
                .coerceIn(0L, restored.totalDurationMs.coerceAtLeast(0L))
            dismissedPanelState(restored).copy(
                currentTool = EditorTool.NONE,
                playheadMs = clampedPlayhead
            )
        }
        _playheadMs.value = _state.value.playheadMs
        rebuildPlayerTimeline()
        saveProject()
    }

    fun redo() {
        val redoStack = _state.value.redoStack
        if (redoStack.isEmpty()) return

        val action = redoStack.last()
        val currentAction = UndoAction(
            "Undo",
            _state.value.tracks.map { it.copy() },
            _state.value.textOverlays.toList(),
            imageOverlays = _state.value.imageOverlays.toList(),
            timelineMarkers = _state.value.timelineMarkers.toList(),
            chapterMarkers = _state.value.chapterMarkers.toList(),
            drawingPaths = _state.value.drawingPaths.toList(),
            beatMarkers = _state.value.beatMarkers.toList(),
            trackedObjects = _state.value.trackedObjects.toList(),
            globalTransitions = _state.value.globalTransitions.toList(),
            storyboardCards = _state.value.storyboardCards.toList(),
            transcript = _state.value.v369.transcript,
            playheadMs = _playheadMs.value,
            selectedClipId = _state.value.selectedClipId,
            selectedTrackId = _state.value.selectedTrackId,
            selectedClipIds = _state.value.selectedClipIds,
            aiUsageLedger = _state.value.aiUsageLedger,
            project = _state.value.project
        )

        _state.update {
            val restored = recalculateDuration(it.withUndoDocument(action).copy(
                project = action.project ?: it.project,
                redoStack = redoStack.dropLast(1),
                undoStack = (it.undoStack + currentAction).takeLast(50)
            ))
            val clampedPlayhead = action.playheadMs
                .coerceIn(0L, restored.totalDurationMs.coerceAtLeast(0L))
            dismissedPanelState(restored).copy(
                currentTool = EditorTool.NONE,
                playheadMs = clampedPlayhead
            )
        }
        _playheadMs.value = _state.value.playheadMs
        rebuildPlayerTimeline()
        saveProject()
    }

    @Volatile
    private var toastJob: Job? = null

    fun showToast(message: String) {
        showToast(message, inferSeverity(message))
    }

    fun showToast(message: String, severity: ToastSeverity) {
        toastJob?.cancel()
        _state.update { it.copy(toastMessage = message, toastSeverity = severity) }
        // Errors deserve more reading time than info; success/warning use the standard window.
        val durationMs = when (severity) {
            ToastSeverity.Error -> 4500L
            ToastSeverity.Warning -> 3500L
            else -> 2800L
        }
        toastJob = viewModelScope.launch {
            delay(durationMs)
            _state.update { it.copy(toastMessage = null) }
        }
    }

    // --- Favorite/Recent Effects ---

    fun toggleEffectFavorite(effectType: EffectType) {
        viewModelScope.launch { settingsRepo.toggleFavoriteEffect(effectType.name) }
    }

    fun trackEffectUsage(effectType: EffectType) {
        viewModelScope.launch { settingsRepo.addRecentEffect(effectType.name) }
    }

    private fun clipHasVisual(clip: Clip): Boolean = videoEngine.hasVisualTrack(clip.sourceUri)

    private fun clipHasAudio(clip: Clip): Boolean = videoEngine.hasAudioTrack(clip.sourceUri)

    private fun clipSupportsAudioSync(clip: Clip): Boolean {
        return videoEngine.isMotionVideo(clip.sourceUri) && videoEngine.hasAudioTrack(clip.sourceUri)
    }

    fun getSelectedClip(): Clip? {
        val clipId = _state.value.selectedClipId ?: return null
        return _state.value.tracks.flatMap { it.clips }.firstOrNull { it.id == clipId }
    }

    fun getSelectedTrack(): Track? {
        val trackId = _state.value.selectedTrackId ?: return null
        return _state.value.tracks.firstOrNull { it.id == trackId }
    }

    fun captureFrame() {
        val clip = getSelectedClip() ?: _state.value.tracks.flatMap { it.clips }.firstOrNull() ?: return
        viewModelScope.launch {
            try {
                val config = _state.value.exportConfig
                val format = if (config.captureFormat == FrameCaptureFormat.JPEG)
                    android.graphics.Bitmap.CompressFormat.JPEG else android.graphics.Bitmap.CompressFormat.PNG
                val quality = if (config.captureFormat == FrameCaptureFormat.JPEG) 90 else 100
                val ext = config.captureFormat.extension
                val captureTimeUs = _playheadMs.value * 1000
                val outputDirectory = java.io.File(appContext.filesDir, FRAME_CAPTURE_DIR_NAME)
                val storageReady = ExportStoragePreflight {
                    ExportStoragePolicy.check(
                        request = ExportStoragePolicy.request(
                            durationMs = 0L,
                            config = config.copy(captureFrameOnly = true),
                            tracks = _state.value.tracks,
                        ),
                        outputDirectory = outputDirectory,
                        cacheDirectory = appContext.cacheDir,
                    )
                }.run(
                    onBlocked = { storageCheck ->
                        val message = appContext.exportStorageFailureMessage(
                            requireNotNull(storageCheck.failure)
                        )
                        _state.update {
                            it.copyExport { export ->
                                export.copy(state = ExportState.ERROR, errorMessage = message)
                            }
                        }
                        showToast(message)
                    },
                    onReady = {},
                )
                if (!storageReady) return@launch
                val file = withContext(Dispatchers.IO) {
                    val bitmap = videoEngine.extractThumbnail(clip.sourceUri, captureTimeUs)
                        ?: throw IllegalStateException("No frame available at the current timestamp")
                    val outputFiles = createFrameCaptureOutputFiles(appContext, ext)
                    try {
                        outputFiles.partialFile.outputStream().use { output ->
                            if (!bitmap.compress(format, quality, output)) {
                                throw IllegalStateException("Frame encoder returned no data")
                            }
                        }
                        finalizeFrameOutputFile(outputFiles.partialFile, outputFiles.outputFile)
                            ?: throw IllegalStateException("Frame capture output was empty")
                    } catch (e: Exception) {
                        cleanupFrameOutputFiles(outputFiles.partialFile, outputFiles.outputFile)
                        throw e
                    } finally {
                        bitmap.recycle()
                    }
                }
                _state.update {
                    it.copyExport { export ->
                        export.copy(
                            lastExportedFilePath = file.absolutePath,
                            state = ExportState.COMPLETE,
                            errorMessage = null
                        )
                    }
                }
                showToast(text(R.string.vm_frame_saved_toast, file.name))
            } catch (cancelled: CancellationException) {
                _state.update {
                    it.copyExport { export ->
                        export.copy(
                            state = ExportState.CANCELLED,
                            errorMessage = null,
                            lastExportedFilePath = null,
                        )
                    }
                }
                throw cancelled
            } catch (e: Exception) {
                AppLog.w("EditorVM", "Frame capture failed", e)
                _state.update {
                    it.copyExport { export ->
                        export.copy(
                            state = ExportState.ERROR,
                            errorMessage = "Frame capture failed. Try another timestamp or source clip."
                        )
                    }
                }
                showToast(text(R.string.vm_frame_capture_failed_toast))
            }
        }
    }

    // Project persistence
    private fun buildProjectDocument(
        state: EditorState = _state.value,
        project: Project = state.project,
    ): ProjectDocument {
        val mediaAssets = projectMediaAssetsFor(state)
        val tracks = attachMediaAssetIdsToTracks(state.tracks, mediaAssets)
        return ProjectDocumentApplicator.capture(
            project = project,
            state = AutoSaveState(
                projectId = project.id,
                tracks = tracks,
                textOverlays = state.textOverlays,
                imageOverlays = state.imageOverlays,
                timelineMarkers = state.timelineMarkers,
                playheadMs = state.playheadMs,
                chapterMarkers = state.chapterMarkers,
                drawingPaths = state.drawingPaths,
                beatMarkers = state.beatMarkers,
                transcript = state.v369.transcript,
                trackedObjects = state.trackedObjects,
                aiUsageLedger = state.aiUsageLedger,
                mediaAssets = mediaAssets,
                storyboardCards = state.storyboardCards,
                globalTransitions = state.globalTransitions,
                exportWatermark = state.exportConfig.watermark,
                colorPolicy = state.exportConfig.colorPolicy,
            )
        )
    }

    private fun buildAutoSaveState(
        state: EditorState = _state.value,
        projectId: String = state.project.id
    ): AutoSaveState = buildProjectDocument(
        state = state,
        project = state.project.copy(id = projectId),
    ).state

    private fun dirtyTrackingKey(state: EditorState): AutoSaveState = AutoSaveState(
        projectId = state.project.id,
        timestamp = 0L,
        tracks = state.tracks,
        textOverlays = state.textOverlays,
        imageOverlays = state.imageOverlays,
        timelineMarkers = state.timelineMarkers,
        playheadMs = 0L,
        chapterMarkers = state.chapterMarkers,
        drawingPaths = state.drawingPaths,
        beatMarkers = state.beatMarkers,
        transcript = state.v369.transcript,
        trackedObjects = state.trackedObjects,
        aiUsageLedger = state.aiUsageLedger,
        mediaAssets = state.media.mediaAssets,
        storyboardCards = state.storyboardCards,
        globalTransitions = state.globalTransitions,
        exportWatermark = state.exportConfig.watermark,
        colorPolicy = state.exportConfig.colorPolicy,
    )

    private fun currentProjectFingerprint(state: EditorState = _state.value): String =
        projectStateFingerprint(state.project, buildAutoSaveState(state))

    private fun applySavedStateStatus(status: SavedStateStatus) {
        _state.update { state ->
            if (state.isProjectDirty == status.isDirty) state
            else state.copy(isProjectDirty = status.isDirty)
        }
        if (_state.value.saveIndicator != status.indicator) {
            showSaveIndicator(status.indicator)
        }
    }

    private fun projectMediaAssetsFor(state: EditorState): List<ProjectMediaAsset> {
        val cacheKey = mediaManifestCacheKey(state.tracks, state.imageOverlays)
        val generated = synchronized(projectMediaManifestCacheLock) {
            val cached = projectMediaManifestCache
            if (cached?.key == cacheKey) {
                cached.mediaAssets
            } else {
                buildProjectMediaAssets(appContext, state.tracks, state.imageOverlays).also { mediaAssets ->
                    projectMediaManifestCache = CachedProjectMediaManifest(
                        key = cacheKey,
                        mediaAssets = mediaAssets
                    )
                }
            }
        }
        val stored = state.media.mediaAssets
        if (stored.isEmpty()) return generated

        val merged = generated.map { current ->
            val saved = stored.firstOrNull { candidate ->
                candidate.assetId == current.assetId ||
                    candidate.managedUri == current.managedUri ||
                    candidate.originalUri == current.originalUri
            }
            if (saved == null) current else current.copy(
                notes = normalizeMediaAssetNotes(saved.notes),
                tags = normalizeMediaAssetTags(saved.tags),
            )
        }
        val unused = stored.filterNot { saved ->
            generated.any { current ->
                current.assetId == saved.assetId ||
                    current.managedUri == saved.managedUri ||
                    current.originalUri == saved.originalUri
            }
        }
        return merged + unused
    }

    private fun invalidateProjectMediaManifestCache() {
        synchronized(projectMediaManifestCacheLock) {
            projectMediaManifestCache = null
        }
    }

    private fun analyzeMediaHealthForState(
        state: EditorState = _state.value,
        diagnostics: Collection<com.directorx.editor.engine.MediaDiagnostic> = state.media.diagnostics.values,
    ) = MediaHealth.analyze(buildAutoSaveState(state), diagnostics.toList())

    private fun analyzeMediaHealthForRecovery(recovery: AutoSaveState) =
        MediaHealth.analyze(recovery)

    private fun sanitizedProjectFileStem(name: String): String {
        return sanitizeFileName(name, fallback = "Director X")
    }

    fun saveProject() {
        val snapshot = _state.value
        // Stamp the immutable snapshot before dispatching the coroutine. A delayed
        // save job must not receive a newer revision timestamp than a later edit.
        val project = projectForSave(snapshot)
        viewModelScope.launch { persistProjectSnapshot(snapshot, project) }
    }

    /** AI commits await this path so the editor does not report a completed apply before persistence responds. */
    private suspend fun saveProjectAndAwait(): Boolean {
        val snapshot = _state.value
        return persistProjectSnapshot(snapshot, projectForSave(snapshot))
    }

    private suspend fun persistProjectSnapshot(snapshot: EditorState, project: Project): Boolean {
        val document = buildProjectDocument(snapshot, project)
        val fingerprint = projectStateFingerprint(project, document.state)
        val (attempt, status) = savedStateTracker.beginSave(fingerprint)
        applySavedStateStatus(status)

        return try {
            val result = documentCoordinator.save(
                document = document,
                persistenceAllowed = recoveryOpenComplete && !autoSaveBlockedByRecovery,
            )
            if (result.databaseSaved) applySavedProjectMetadata(project)

            // Credit only this exact snapshot; later manual edits remain dirty.
            if (result.succeeded) {
                applySavedStateStatus(
                    savedStateTracker.saveSucceeded(attempt, currentProjectFingerprint())
                )
            } else {
                applySavedStateStatus(
                    savedStateTracker.saveFailed(attempt, currentProjectFingerprint())
                )
            }
            result.succeeded
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            AppLog.e("EditorVM", "Project save failed", e)
            applySavedStateStatus(
                savedStateTracker.saveFailed(attempt, currentProjectFingerprint())
            )
            false
        }
    }

    @Synchronized
    private fun projectForSave(state: EditorState): Project {
        val firstClipUri = state.tracks
            .filter { it.type == TrackType.VIDEO }
            .flatMap { it.clips }
            .firstOrNull()?.sourceUri?.toString()
        val previousRevision = maxOf(state.project.updatedAt, lastIssuedProjectSaveTimestamp)
        val nextRevisionTimestamp = if (previousRevision == Long.MAX_VALUE) {
            Long.MAX_VALUE
        } else {
            maxOf(System.currentTimeMillis(), previousRevision + 1L)
        }
        lastIssuedProjectSaveTimestamp = nextRevisionTimestamp
        return state.project.copy(
            // Stamp at snapshot creation and keep the revision clock strictly
            // increasing across same-millisecond and delayed save coroutines.
            updatedAt = nextRevisionTimestamp,
            durationMs = state.totalDurationMs,
            thumbnailUri = firstClipUri,
        )
    }

    private fun applySavedProjectMetadata(project: Project) {
        _state.update { current ->
            if (project.updatedAt < current.project.updatedAt) {
                current
            } else {
                current.copy(
                    project = current.project.copy(
                        updatedAt = project.updatedAt,
                        durationMs = project.durationMs,
                        thumbnailUri = project.thumbnailUri,
                    )
                )
            }
        }
    }

    fun renameProject(name: String) {
        val normalizedName = name.trim().ifBlank { "Untitled" }
        _state.update { it.copy(project = it.project.copy(name = normalizedName)) }
        saveProject()
    }

    fun showScratchpad() {
        pauseIfPlaying()
        _state.update {
            dismissedPanelState(it).copyPanel { panel ->
                panel.copy(panels = panel.panels.closeAll().open(PanelId.SCRATCHPAD))
            }
        }
    }

    fun hideScratchpad() {
        _state.update {
            it.copyPanel { panel -> panel.copy(panels = panel.panels.close(PanelId.SCRATCHPAD)) }
        }
    }

    fun showProjectInspector() = showPanel(PanelId.PROJECT_INSPECTOR)
    fun hideProjectInspector() = hidePanel(PanelId.PROJECT_INSPECTOR)

    fun collectProjectInspectorData(): ProjectInspectorData {
        val s = _state.value
        val allClips = s.tracks.flatMap { it.clips }
        val storageInfo = documentCoordinator.getStorageInfo(s.project.id)
        val missingCount = s.media.relinkReports
            .values.count { it.state == com.directorx.editor.engine.MediaRelinkProbe.RelinkState.MISSING }
        return ProjectInspectorData(
            projectName = s.project.name,
            clipCount = allClips.size,
            videoTrackCount = s.tracks.count { it.type == com.directorx.editor.model.TrackType.VIDEO },
            audioTrackCount = s.tracks.count { it.type == com.directorx.editor.model.TrackType.AUDIO },
            overlayTrackCount = s.tracks.count {
                it.type == com.directorx.editor.model.TrackType.OVERLAY ||
                    it.type == com.directorx.editor.model.TrackType.TEXT
            },
            textOverlayCount = s.textOverlays.size,
            totalDurationMs = s.totalDurationMs,
            autoSaveSizeBytes = storageInfo.autoSaveSizeBytes,
            autoSaveLastModifiedMs = storageInfo.autoSaveLastModifiedMs,
            missingMediaCount = missingCount,
            exportResolution = s.exportConfig.resolution.name,
            exportCodec = s.exportConfig.codec.name,
            exportFrameRate = s.exportConfig.frameRate,
            dbSchemaVersion = 9,
            backupFileCount = storageInfo.backupFileCount,
            effectCount = allClips.sumOf { it.effects.size },
            keyframeCount = allClips.sumOf { it.keyframes.size }
        )
    }

    fun updateProjectNotes(notes: String) {
        _state.update { it.copy(project = it.project.copy(notes = notes)) }
        saveProject()
    }

    /**
     * Clears the bulk-undo prompt after the user interacts with it (taps
     * Undo or dismisses) or after the UI auto-dismiss timer elapses. Safe
     * to call when the prompt is already null.
     */
    fun dismissBulkUndoPrompt() {
        val current = _state.value.bulkUndoPrompt ?: return
        _state.update { if (it.bulkUndoPrompt?.id == current.id) it.copy(bulkUndoPrompt = null) else it }
    }

    fun updateProjectAspect(aspect: AspectRatio) {
        _state.update { it.copy(project = it.project.copy(aspectRatio = aspect)) }
        saveProject()
        showToast(text(R.string.vm_aspect_ratio_toast, aspect.label))
    }

    private fun captureUndoAction(description: String): UndoAction {
        val state = _state.value
        return UndoAction(
            description = description,
            tracks = state.tracks.map { it.copy() },
            textOverlays = state.textOverlays.toList(),
            imageOverlays = state.imageOverlays.toList(),
            timelineMarkers = state.timelineMarkers.toList(),
            chapterMarkers = state.chapterMarkers.toList(),
            drawingPaths = state.drawingPaths.toList(),
            beatMarkers = state.beatMarkers.toList(),
            trackedObjects = state.trackedObjects.toList(),
            globalTransitions = state.globalTransitions.toList(),
            storyboardCards = state.storyboardCards.toList(),
            transcript = state.v369.transcript,
            playheadMs = _playheadMs.value,
            selectedClipId = state.selectedClipId,
            selectedTrackId = state.selectedTrackId,
            selectedClipIds = state.selectedClipIds,
            aiUsageLedger = state.aiUsageLedger,
            project = state.project,
        )
    }

    private fun pushUndoAction(action: UndoAction) {
        _state.update { state ->
            state.copy(
                undoStack = (state.undoStack + action).takeLast(50),
                redoStack = emptyList(),
            )
        }
    }

    private fun restoreUndoAction(action: UndoAction) {
        _state.update { state ->
            val restored = recalculateDuration(state.withUndoDocument(action))
            restored.copy(
                project = action.project ?: state.project,
                playheadMs = action.playheadMs.coerceIn(
                    0L,
                    restored.totalDurationMs.coerceAtLeast(0L),
                )
            )
        }
        _playheadMs.value = _state.value.playheadMs
    }

    private fun beginTimelineGestureUndo(description: String): Boolean =
        timelineGestureUndo.begin(description)

    private fun markTimelineGestureMutation(description: String) {
        timelineGestureUndo.captureBeforeMutation(description) {
            captureUndoAction(description)
        }
    }

    private fun finishTimelineGestureUndo(
        description: String,
        commit: Boolean,
    ): GestureFinishResult = timelineGestureUndo.finish(
        description = description,
        commit = commit,
        current = { captureUndoAction(description) },
        onCommit = ::pushUndoAction,
        onCancel = ::restoreUndoAction,
    )

    private fun saveUndoState(description: String) {
        pushUndoAction(captureUndoAction(description))
    }

    // AI Tools
    fun downloadWhisperModel() = aiToolsDelegate.downloadWhisperModel()
    fun deleteWhisperModel() = aiToolsDelegate.deleteWhisperModel()
    fun saveAsTemplate(name: String) = aiToolsDelegate.saveAsTemplate(name)

    fun exportTemplate(templateId: String) {
        viewModelScope.launch {
            try {
                val exportResult = withContext(Dispatchers.IO) {
                    val template = templateManager.getTemplate(templateId) ?: return@withContext null
                    val dir = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "templates").apply { mkdirs() }
                    val sanitized = sanitizeFileName(template.name, fallback = "template")
                    val outputFile = File(dir, "$sanitized.directorx-template")
                    val success = templateManager.exportTemplateToFile(template.id, outputFile)
                    if (!success) return@withContext null
                    template to outputFile
                }
                if (exportResult != null) {
                    val (_, outputFile) = exportResult
                    showToast(text(R.string.vm_template_exported_toast, outputFile.name))
                    val uri = runCatching {
                        androidx.core.content.FileProvider.getUriForFile(
                            appContext,
                            "${appContext.packageName}.fileprovider",
                            outputFile
                        )
                    }.getOrElse { error ->
                        AppLog.w("EditorViewModel", "Template export FileProvider handoff failed", error)
                        showToast(appContext.getString(R.string.editor_share_location_failed))
                        return@launch
                    }
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    appContext.startActivity(
                        Intent.createChooser(shareIntent, "Share Template")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } else {
                    showToast(text(R.string.vm_template_export_failed_toast))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                AppLog.e("EditorViewModel", "Template export failed", e)
                showToast(text(R.string.project_template_export_failed))
            }
        }
    }

    fun importTemplate(uri: Uri) {
        viewModelScope.launch {
            try {
                val template = templateManager.importTemplateFromUri(uri)
                if (template != null) {
                    showToast(text(R.string.vm_template_imported_toast, template.name))
                } else {
                    showToast(text(R.string.vm_template_import_failed_toast))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                AppLog.e("EditorViewModel", "Template import failed", e)
                showToast(text(R.string.editor_import_failed_toast))
            }
        }
    }

    fun downloadUpscaleModel() = aiToolsDelegate.downloadUpscaleModel()
    fun cancelUpscaleModelDownload() = aiToolsDelegate.cancelUpscaleModelDownload()
    fun deleteUpscaleModel() = aiToolsDelegate.deleteUpscaleModel()
    fun downloadFrameInterpolationModel() = aiToolsDelegate.downloadFrameInterpolationModel()
    fun cancelFrameInterpolationModelDownload() = aiToolsDelegate.cancelFrameInterpolationModelDownload()
    fun deleteFrameInterpolationModel() = aiToolsDelegate.deleteFrameInterpolationModel()
    fun downloadStyleTransferModel() = aiToolsDelegate.downloadStyleTransferModel()
    fun cancelStyleTransferModelDownload() = aiToolsDelegate.cancelStyleTransferModelDownload()
    fun deleteStyleTransferModel() = aiToolsDelegate.deleteStyleTransferModel()
    fun downloadMattingModel() = aiToolsDelegate.downloadMattingModel()
    fun cancelMattingModelDownload() = aiToolsDelegate.cancelMattingModelDownload()
    fun completeTapToSegment(x: Float, y: Float) = aiToolsDelegate.completeTapToSegment(x, y)
    fun cancelTapToSegment() = aiToolsDelegate.cancelTapToSegment()
    fun downloadSegmentationModel() = aiToolsDelegate.downloadSegmentationModel()
    fun deleteSegmentationModel() = aiToolsDelegate.deleteSegmentationModel()
    fun downloadInpaintingModel() = aiToolsDelegate.downloadInpaintingModel()
    fun deleteInpaintingModel() = aiToolsDelegate.deleteInpaintingModel()

    fun runAiTool(toolId: String) = aiToolsDelegate.runAiTool(toolId)
    fun runAiToolAfterRequirement(toolId: String) = aiToolsDelegate.runAiToolAfterRequirement(toolId)
    fun cancelAiTool() = aiToolsDelegate.cancelAiTool()
    fun applyStabilizationPreview() = aiToolsDelegate.applyStabilizationPreview()
    fun dismissStabilizationPreview() = aiToolsDelegate.dismissStabilizationPreview()
    fun previewStabilizationProfile(uri: Uri) = aiToolsDelegate.previewStabilizationProfile(uri)
    fun applyStabilizationProfileImport() = aiToolsDelegate.applyStabilizationProfileImport()
    fun dismissStabilizationProfileImport() = aiToolsDelegate.dismissStabilizationProfileImport()
    fun exportStabilizationProfile() = aiToolsDelegate.exportStabilizationProfile()

    fun dismissAiRequirementPrompt() {
        val current = _state.value.aiRequirementPrompt ?: return
        _state.update {
            if (it.aiRequirementPrompt?.id == current.id) {
                it.copyAi { ai -> ai.copy(requirementPrompt = null) }
            } else {
                it
            }
        }
    }

    /**
     * Show the registry-backed AI requirement sheet. Silently no-ops when no
     * registry entry exists — `aiRequirementPrompt` remains the generic
     * fallback for those unknown IDs.
     */
    fun showAiModelRequirement(toolId: String) = aiToolsDelegate.showAiModelRequirement(toolId)

    fun dismissAiModelRequirement() {
        _state.update { it.copyAi { ai -> ai.copy(modelRequirement = null) } }
    }

    fun captionTranslationTargets(): List<String> =
        captionTranslationCoordinator.targets()

    fun captionTranslationPossible(): Boolean =
        captionTranslationCoordinator.isPossible()

    fun runCaptionTranslation(targetLang: String) =
        captionTranslationCoordinator.runTranslation(targetLang)

    fun setCaptionTranslationTarget(targetLang: String) =
        captionTranslationCoordinator.setTarget(targetLang)

    fun applyCaptionTranslationEdit(rowIndex: Int, newTargetText: String) =
        captionTranslationCoordinator.applyUserEdit(rowIndex, newTargetText)

    fun regenerateCaptionTranslation(rowIndex: Int) =
        captionTranslationCoordinator.regenerate(rowIndex)

    // --- Tier C.13 compound navigation orchestrator ---
    //
    // Live nav stack is held here as a mutable companion. The immutable
    // EditorState carries the depth + breadcrumb-text signals the UI reads
    // (PredictiveBackHandler predicate + CompoundNavBreadcrumb chip).

    private val compoundNavStack = com.directorx.editor.engine.CompoundNavStack()

    fun openCompoundClip(clipId: String): Boolean {
        val state = _state.value
        val clip = state.tracks
            .flatMap { it.clips }
            .firstOrNull { it.id == clipId } ?: return false
        if (!compoundNavStack.canPush(clip)) return false
        compoundNavStack.push(clip)
        publishCompoundNavState(clearSelection = true)
        return true
    }

    fun exitCompoundLevel() {
        if (compoundNavStack.isAtRoot) return
        compoundNavStack.pop()
        publishCompoundNavState()
    }

    private fun publishCompoundNavState(clearSelection: Boolean = false) {
        val text = compoundNavStack.formatBreadcrumb(
            rootLabel = appContext.getString(R.string.compound_breadcrumb_root),
            separator = " " + appContext.getString(R.string.compound_breadcrumb_separator) + " ",
        )
        _state.update {
            it.copy(
                compound = it.compound.copy(
                    depth = compoundNavStack.depth,
                    breadcrumbText = text,
                ),
                selectedClipId = if (clearSelection) null else it.selectedClipId,
                selectedTrackId = if (clearSelection) null else it.selectedTrackId,
                selectedClipIds = if (clearSelection) emptySet() else it.selectedClipIds,
                currentTool = if (clearSelection) EditorTool.NONE else it.currentTool,
            )
        }
    }

    fun dismissBackupImportFeedback() {
        _state.update { it.copyMedia { media -> media.copy(backupImportFeedback = null) } }
    }

    fun dismissTimelineExchangeFeedback() {
        _state.update { it.copyMedia { media -> media.copy(timelineExchangeFeedback = null) } }
    }

    /** Relink the next missing source in the currently previewed interchange document. */
    fun relinkTimelineExchangeImportMedia(replacementUri: Uri) {
        val feedback = _state.value.timelineExchangeFeedback ?: return
        val sourceItem = feedback.timelineImportSource ?: return
        val missingSource = feedback.timelineImport?.unresolvedMediaUris?.firstOrNull() ?: return
        if (replacementUri.scheme != "content") {
            showToast(text(R.string.vm_timeline_relink_invalid_source), ToastSeverity.Warning)
            return
        }
        val persistedPermission = runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                replacementUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        if (persistedPermission.isFailure) {
            showToast(text(R.string.vm_timeline_relink_permission_failed), ToastSeverity.Warning)
            return
        }
        val previouslyRelinkedSources = feedback.timelineImportRelocations
            .filterValues { it.toString() == missingSource }
            .keys
        val relocations = if (previouslyRelinkedSources.isEmpty()) {
            feedback.timelineImportRelocations + (missingSource to replacementUri)
        } else {
            feedback.timelineImportRelocations + previouslyRelinkedSources.associateWith { replacementUri }
        }
        previewTimelineExchangeImport(sourceItem.uri, relocations)
    }

    /**
     * Build the canonical source set from the active editor timeline. Prefer the
     * media manifest's SHA-256 quick fingerprint; the deterministic metadata
     * fallback is used only for older projects without a sidecar fingerprint.
     */
    fun buildAiEditRequest(prompt: String, output: AiEditOutputSpec, languageCode: String = "en"): AiEditRequest {
        val snapshot = _state.value
        val manifest = projectMediaAssetsFor(snapshot).associateBy { it.assetId }
        val assets = snapshot.tracks.flatMap { track ->
            val kind = when (track.type) {
                TrackType.VIDEO -> AiEditAssetKind.VIDEO
                TrackType.AUDIO -> AiEditAssetKind.AUDIO
                else -> null
            } ?: return@flatMap emptyList()
            track.clips.map { clip ->
                val manifestAsset = clip.assetId?.let(manifest::get)
                val uri = clip.sourceUri.toString()
                val stableId = (clip.assetId ?: clip.id)
                    .replace(Regex("[^A-Za-z0-9_-]"), "_").take(80)
                val id = "${stableId}_${track.type.name.lowercase()}"
                val fingerprint = manifestAsset?.quickFingerprint?.takeIf { it.isNotBlank() }
                    ?: sha256AiSourceIdentity(uri, clip.sourceDurationMs, manifestAsset?.sizeBytes ?: -1L)
                AiEditSourceAsset(
                    id = id,
                    fingerprint = fingerprint,
                    uri = uri,
                    kind = kind,
                    durationMs = clip.sourceDurationMs,
                )
            }
        }.distinctBy { it.id }
        return AiEditRequest(
            sessionId = java.util.UUID.randomUUID().toString(),
            projectId = snapshot.project.id,
            baseProjectRevision = currentProjectFingerprint(snapshot),
            prompt = prompt,
            sourceAssets = assets,
            output = output,
            languageCode = languageCode,
        ).also { it.validate() }
    }

    private fun sha256AiSourceIdentity(uri: String, durationMs: Long, sizeBytes: Long): String {
        val value = "$uri|$durationMs|$sizeBytes".toByteArray(Charsets.UTF_8)
        return java.security.MessageDigest.getInstance("SHA-256")
            .digest(value).joinToString("") { "%02x".format(it) }
    }

    fun currentAiEditProjectRevision(): String = currentProjectFingerprint(_state.value)

    suspend fun createAiEditDocument(request: AiEditRequest): CompiledAiEditDocument {
        val snapshot = _state.value
        require(request.projectId == snapshot.project.id) { "AI edit request targets another project" }
        require(request.baseProjectRevision == currentProjectFingerprint(snapshot)) {
            "Project changed before AI editing started; refresh the source selection"
        }
        return moliMediaOrchestrator.createAiEditDocument(snapshot.project, request)
    }

    private suspend fun applyAiEditDocument(
        compiled: CompiledAiEditDocument,
        expectedProjectRevision: String,
    ): AiEditApplyResult {
        val before = _state.value
        if (compiled.document.project.id != before.project.id ||
            expectedProjectRevision.isBlank() ||
            currentProjectFingerprint(before) != expectedProjectRevision ||
            compiled.document.state.tracks.none { it.type == TrackType.VIDEO && it.clips.isNotEmpty() }
        ) {
            showToast(text(R.string.ai_edit_stale_or_empty), ToastSeverity.Warning)
            return AiEditApplyResult(applied = false, previewReady = false, persistenceSucceeded = false)
        }
        runCatching { ProjectDocumentApplicator.encode(compiled.document) }.getOrElse {
            showToast(text(R.string.ai_edit_document_invalid, it.message ?: text(R.string.unknown_error)), ToastSeverity.Error)
            return AiEditApplyResult(applied = false, previewReady = false, persistenceSucceeded = false)
        }

        val currentDocument = buildProjectDocument(before)
        val patchedDocument = try {
            val patch = AiEditDocumentPatchEngine.diff(
                base = currentDocument,
                target = compiled.document,
                baseProjectRevision = expectedProjectRevision,
            )
            AiEditDocumentPatchEngine.apply(currentDocument, patch, expectedProjectRevision)
                .also { ProjectDocumentApplicator.encode(it) }
        } catch (error: Exception) {
            showToast(text(R.string.ai_edit_document_invalid, error.message ?: text(R.string.unknown_error)), ToastSeverity.Error)
            return AiEditApplyResult(applied = false, previewReady = false, persistenceSucceeded = false)
        }
        val imported = patchedDocument.state
        val importedTracks = ensureEditorTracks(imported.tracks)
        val firstTrack = importedTracks.firstOrNull { it.clips.isNotEmpty() } ?: importedTracks.firstOrNull()
        val firstClip = firstTrack?.clips?.firstOrNull()
        // Capture the pre-AI state, but append it to undo history in the same
        // atomic StateFlow update as the project mutation. If a manual edit wins
        // the race, the revision check rejects this commit without deleting that
        // manual edit's most-recent undo entry.
        val undoBeforeCommit = captureUndoAction("AI edit")
        var committedRevision: String? = null
        try {
            _state.update { current ->
                check(current.project.id == patchedDocument.project.id &&
                    currentProjectFingerprint(current) == expectedProjectRevision) {
                    "Project changed before the AI timeline could be committed"
                }
                val committed = recalculateDuration(current.copy(
                    project = patchedDocument.project.copy(
                        id = current.project.id,
                        name = current.project.name,
                        createdAt = current.project.createdAt,
                        version = maxOf(current.project.version + 1, patchedDocument.project.version),
                    ),
                    tracks = importedTracks,
                    textOverlays = imported.textOverlays,
                    timelineMarkers = imported.timelineMarkers,
                    playheadMs = imported.playheadMs,
                    selectedTrackId = firstTrack?.id,
                    selectedClipId = firstClip?.id,
                    selectedClipIds = firstClip?.let { setOf(it.id) }.orEmpty(),
                )).copy(
                    undoStack = (current.undoStack + undoBeforeCommit).takeLast(50),
                    redoStack = emptyList(),
                )
                // Bind preview approval to this exact atomic project revision,
                // never to a later manual edit that races with preview rebuild.
                committedRevision = currentProjectFingerprint(committed)
                committed
            }
        } catch (error: Exception) {
            // No undo rollback is needed: the undo entry and project mutation
            // are committed together, so a rejected stale edit leaves history
            // exactly as it was before this attempt.
            showToast(error.message ?: "AI edit could not be committed.", ToastSeverity.Warning)
            return AiEditApplyResult(applied = false, previewReady = false, persistenceSucceeded = false)
        }
        _playheadMs.value = _state.value.playheadMs
        // The timeline mutation is now committed in memory. Finish preview
        // installation and launch persistence even if the user cancels the
        // surrounding AI planning job at this boundary; otherwise the editor
        // could contain an applied edit while reporting the operation cancelled.
        var previewReady = false
        var persistenceSucceeded = false
        try {
            withContext(kotlinx.coroutines.NonCancellable) {
                val rebuilt = rebuildPlayerTimelineAndAwait()
                // A manual edit may arrive while the preview is being built. Keep
                // the committed revision as the approval token and refuse to mark
                // a newer project revision preview-ready on the strength of this build.
                previewReady = rebuilt && currentProjectFingerprint(_state.value) == committedRevision
                persistenceSucceeded = saveProjectAndAwait()
            }
        } catch (_: CancellationException) {
            // NonCancellable cleanup has completed; preserve the committed edit.
        }
        compiled.warnings.forEach { showToast(it, ToastSeverity.Warning) }
        if (!previewReady) {
            showToast(
                text(R.string.vm_ai_applied_preview_failed_toast),
                ToastSeverity.Warning,
            )
        } else if (!persistenceSucceeded) {
            showToast(
                text(R.string.vm_ai_applied_save_unconfirmed_toast),
                ToastSeverity.Warning,
            )
        } else {
            showToast(text(R.string.ai_edit_applied), ToastSeverity.Success)
        }
        return AiEditApplyResult(
            applied = true,
            previewReady = previewReady,
            persistenceSucceeded = persistenceSucceeded,
            previewRevision = committedRevision,
        )
    }

    fun applyTimelineExchangeImport(result: TimelineImportEngine.ImportResult) {
        if (!result.readyForAtomicCommit) {
            showToast(text(R.string.vm_timeline_import_not_ready), ToastSeverity.Warning)
            return
        }
        val before = _state.value
        val document = result.toProjectDocument(
            targetProject = before.project,
            playheadMs = before.playheadMs,
        )
        if (document == null) {
            showToast(text(R.string.vm_timeline_import_document_failed), ToastSeverity.Error)
            return
        }
        val importedState = document.state
        val importedTracks = ensureEditorTracks(importedState.tracks)
        val firstTrack = importedTracks.firstOrNull { it.clips.isNotEmpty() } ?: importedTracks.firstOrNull()
        val firstClip = firstTrack?.clips?.firstOrNull()
        saveUndoState("Import timeline")
        _state.update { current ->
            recalculateDuration(
                current.copy(
                    tracks = importedTracks,
                    textOverlays = importedState.textOverlays,
                    timelineMarkers = importedState.timelineMarkers,
                    playheadMs = importedState.playheadMs,
                    selectedTrackId = firstTrack?.id,
                    selectedClipId = firstClip?.id,
                    selectedClipIds = firstClip?.let { setOf(it.id) }.orEmpty(),
                )
            ).copyMedia { media -> media.copy(timelineExchangeFeedback = null) }
        }
        rebuildPlayerTimeline()
        saveProject()
        showToast(text(R.string.vm_timeline_import_applied_toast))
    }

    /** Share the last successfully generated interchange file through Android's chooser. */
    fun shareTimelineExchangeExport() {
        val feedback = _state.value.timelineExchangeFeedback
        val file = feedback?.outputFilePath?.let(::File)?.takeIf { it.isFile }
        if (file == null) {
            showToast(text(R.string.vm_timeline_export_unavailable))
            return
        }
        runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                file,
            )
            val mimeType = timelineExchangeMimeType(file.extension)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = android.content.ClipData.newUri(appContext.contentResolver, file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            appContext.startActivity(
                Intent.createChooser(sendIntent, appContext.getString(R.string.vm_timeline_export_share_chooser))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { error ->
            AppLog.e("EditorViewModel", "Timeline export share failed", error)
            showToast(text(R.string.vm_timeline_export_share_failed))
        }
    }

    /** Copy the generated interchange document to a user-selected SAF destination. */
    fun saveTimelineExchangeExport(destination: Uri) {
        val feedback = _state.value.timelineExchangeFeedback
        val source = feedback?.outputFilePath?.let(::File)?.takeIf { it.isFile }
        if (source == null) {
            showToast(text(R.string.vm_timeline_export_unavailable))
            return
        }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val target = appContext.contentResolver.openOutputStream(destination, "wt")
                        ?: error("Unable to open the selected destination")
                    target.buffered().use { output ->
                        source.inputStream().buffered().use { input -> input.copyTo(output) }
                    }
                }
            }
            result.onSuccess {
                showToast(text(R.string.vm_timeline_export_saved, source.name))
            }.onFailure { error ->
                AppLog.e("EditorViewModel", "Timeline export save-copy failed", error)
                showToast(text(R.string.vm_timeline_export_save_failed))
            }
        }
    }

    private fun timelineExchangeMimeType(extension: String): String = when (extension.lowercase()) {
        "otio", "json" -> "application/json"
        "fcpxml", "xml" -> "application/xml"
        "edl" -> "text/plain"
        else -> "application/octet-stream"
    }

    fun insertFreezeFrame() {
        val clip = getSelectedClip() ?: return
        val playheadMs = _state.value.playheadMs
        if (playheadMs < clip.timelineStartMs || playheadMs >= clip.timelineEndMs) {
            showToast(text(R.string.vm_move_playhead_toast))
            return
        }

        val relativeMs = playheadMs - clip.timelineStartMs
        val sourceTimeMs = clip.timelineOffsetToSourceMs(relativeMs)
        val captureFormat = _state.value.exportConfig.captureFormat

        viewModelScope.launch {
            showToast(text(R.string.vm_extracting_frame_toast))
            val frameFile = withContext(Dispatchers.IO) {
                videoEngine.extractFrameToFile(clip.sourceUri, sourceTimeMs, captureFormat)
            }
            if (frameFile == null) {
                showToast(text(R.string.vm_frame_extract_failed_toast))
                return@launch
            }

            val frameUri = Uri.fromFile(frameFile)
            val freezeDurationMs = 2000L

            saveUndoState("Freeze frame")

            // Pre-mint UUIDs OUTSIDE the _state.update {} closure so a CAS retry doesn't
            // allocate fresh IDs on every attempt and produce ID drift relative to anything
            // that observed the in-flight intermediate state.
            val freezeClipId = UUID.randomUUID().toString()
            val secondHalfId = UUID.randomUUID().toString()
            // Split at playhead, then insert freeze frame between halves
            _state.update { s ->
                val tracks = s.tracks.map { track ->
                    val clipIndex = track.clips.indexOfFirst { it.id == clip.id }
                    if (clipIndex < 0) return@map track

                    val c = track.clips[clipIndex]
                    val relativeForClip = playheadMs - c.timelineStartMs
                    val splitInSource = c.timelineOffsetToSourceMs(relativeForClip)
                    if (splitInSource <= c.trimStartMs || splitInSource >= c.trimEndMs) return@map track
                    val trimRange = (c.trimEndMs - c.trimStartMs).coerceAtLeast(0L)
                    val splitFraction = if (trimRange > 0L) {
                        ((splitInSource - c.trimStartMs).toFloat() / trimRange.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }

                    val firstHalf = c.copy(
                        trimEndMs = splitInSource,
                        speedCurve = c.speedCurve?.restrictTo(0f, splitFraction, trimRange)
                    )
                    val freezeClip = Clip(
                        id = freezeClipId,
                        sourceUri = frameUri,
                        sourceDurationMs = freezeDurationMs,
                        timelineStartMs = firstHalf.timelineEndMs,
                        trimStartMs = 0L,
                        trimEndMs = freezeDurationMs
                    )
                    val secondHalf = c.copy(
                        id = secondHalfId,
                        timelineStartMs = freezeClip.timelineEndMs,
                        trimStartMs = splitInSource,
                        speedCurve = c.speedCurve?.restrictTo(splitFraction, 1f, trimRange)
                    )

                    // Shift subsequent clips
                    val shift = freezeDurationMs
                    val newClips = buildList {
                        addAll(track.clips.subList(0, clipIndex))
                        add(firstHalf)
                        add(freezeClip)
                        add(secondHalf)
                        addAll(track.clips.subList(clipIndex + 1, track.clips.size).map { cl ->
                            cl.copy(timelineStartMs = cl.timelineStartMs + shift)
                        })
                    }
                    track.copy(clips = newClips)
                }
                recalculateDuration(s.copy(tracks = tracks))
            }
            rebuildPlayerTimeline()
            saveProject()
            showToast(text(R.string.vm_freeze_frame_inserted_toast))
        }
    }

    private fun recalculateDuration(state: EditorState): EditorState {
        return normalizeTimelineState(state)
    }

    private fun normalizeTimelineState(state: EditorState): EditorState {
        val normalizedTracks = state.tracks.map { track ->
            track.copy(clips = track.clips.sortedBy { it.timelineStartMs })
        }
        val totalDuration = normalizedTracks.maxOfOrNull { t ->
            t.clips.maxOfOrNull { clip -> t.effectiveTimelineEndMs(clip) } ?: 0L
        }?.coerceAtLeast(0L) ?: 0L
        val normalizedState = normalizeSelectionState(
            state.copy(
                tracks = normalizedTracks,
                totalDurationMs = totalDuration
            ),
            normalizedTracks
        )
        val clampedPlayheadMs = normalizedState.playheadMs.coerceIn(0L, totalDuration)
        val clampedScrollOffsetMs = clampTimelineScrollOffset(
            offsetMs = normalizedState.scrollOffsetMs,
            state = normalizedState
        )
        return normalizedState.copy(
            playheadMs = clampedPlayheadMs,
            scrollOffsetMs = clampedScrollOffsetMs
        )
    }

    private fun canSplitClipAtPosition(clip: Clip, positionMs: Long): Boolean {
        if (positionMs <= clip.timelineStartMs || positionMs >= clip.timelineEndMs) return false
        val sourcePos = splitPointInSource(clip, positionMs)
        return sourcePos - clip.trimStartMs >= MIN_TIMELINE_CLIP_DURATION_MS &&
            clip.trimEndMs - sourcePos >= MIN_TIMELINE_CLIP_DURATION_MS
    }

    private fun splitPointInSource(clip: Clip, positionMs: Long): Long {
        val relativePos = positionMs - clip.timelineStartMs
        return clip.timelineOffsetToSourceMs(relativePos)
    }

    override fun onCleared() {
        super.onCleared()
        saveIndicatorJob?.cancel()
        toastJob?.cancel()
        playbackCoordinator.stop()
        aiToolsDelegate.cancelAiTool()
        documentCoordinator.stopAutoSave()
        backgroundJobCoordinator.removeObservers()
        voiceoverDurationJob?.cancel()
        voiceoverEngine.release()
        ttsEngine.stopPreview()
        // Guarantee scrubbing-mode is reset regardless of whether a begin-X()
        // had a matching end-X(). If the activity dies mid-trim / mid-scrub (OS
        // kill, uncaught exception in the drag handler), a stale scrubbing flag
        // would otherwise persist on the singleton VideoEngine and affect the
        // next project opened in this process.
        playbackCoordinator.setScrubbingMode(false)
        // Only reset export state if no export is actively running — the ExportService
        // observes the same state flows and needs to see the terminal state to stop itself.
        if (videoEngine.exportState.value != ExportState.EXPORTING) {
            videoEngine.resetExportState()
        }
        cancelWaveformLoads()
        proxyGenerationJob?.cancel()
        proxyGenerationJob = null
        audioEngine.clearWaveformCache()
        // DON'T call videoEngine.release() or ttsEngine.release() — they're @Singletons
    }
}

private fun safeEditorFloat(value: Float, fallback: Float, min: Float, max: Float): Float {
    val safeFallback = if (fallback.isFinite()) fallback.coerceIn(min, max) else min
    return if (value.isFinite()) value.coerceIn(min, max) else safeFallback
}

private data class CachedProjectMediaManifest(
    val key: String,
    val mediaAssets: List<ProjectMediaAsset>
)
