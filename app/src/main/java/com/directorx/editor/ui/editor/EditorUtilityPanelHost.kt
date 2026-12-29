package com.directorx.editor.ui.editor

import com.directorx.editor.ui.theme.DirectorXAccents
import com.directorx.editor.ui.theme.LocalDirectorXColors
import com.directorx.editor.ui.theme.LocalUiCustomization
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.directorx.editor.R
import com.directorx.editor.ui.DirectorXTestTags
import com.directorx.editor.model.BatchExportSourceRange
import com.directorx.editor.model.Clip
import com.directorx.editor.model.ImageOverlayType
import com.directorx.editor.model.TrackType
import com.directorx.editor.ui.export.BatchExportPanel
import com.directorx.editor.ui.theme.DirectorXDialogIcon
import com.directorx.editor.ui.theme.DirectorXPrimaryButton
import com.directorx.editor.ui.theme.DirectorXSecondaryButton
import com.directorx.editor.ui.theme.Radius
import java.io.File

@Composable
fun BoxScope.EditorUtilityPanelHost(
    state: EditorState,
    viewModel: EditorViewModel,
    selectedClip: Clip?,
    playheadMs: Long,
    context: Context,
    onRelinkMedia: (Uri) -> Unit,
    onBulkRelinkMissing: () -> Unit,
    onImportStickerFromGallery: () -> Unit,
    onAction: (String) -> Unit = {}
) {
    val semanticColors = LocalDirectorXColors.current
    val restorableSnapshot by viewModel.restorableSnapshot.collectAsStateWithLifecycle()
    val timelineExportSaveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let(viewModel::saveTimelineExchangeExport)
    }
    val timelineImportRelinkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(viewModel::relinkTimelineExchangeImportMedia)
    }
    val graniteModelImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::installGraniteEditModel) }
    val effectPackImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importEffects) }
    val effectPackExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri -> uri?.let(viewModel::exportClipEffectsToUri) }

    // Reconcile persisted model state whenever the autonomous editing panel opens.
    // This also covers models imported before the current editor session.
    LaunchedEffect(state.panels.isOpen(PanelId.AUTO_EDIT)) {
        if (state.panels.isOpen(PanelId.AUTO_EDIT)) viewModel.refreshGraniteEditModelStatus()
    }

    restorableSnapshot?.let { snapshot ->
        AlertDialog(
            onDismissRequest = viewModel::dismissSnapshotRestore,
            icon = {
                DirectorXDialogIcon(
                    icon = Icons.Default.Restore,
                    accent = DirectorXAccents.Green
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.snapshot_deleted_title),
                    color = semanticColors.text,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.snapshot_deleted_body,
                        snapshot.label.ifEmpty { stringResource(R.string.panel_snapshot_untitled) }
                    ),
                    color = semanticColors.subtext,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                DirectorXPrimaryButton(
                    text = stringResource(R.string.snapshot_restore_confirm),
                    onClick = viewModel::restoreDeletedSnapshot,
                    icon = Icons.Default.Restore
                )
            },
            dismissButton = {
                DirectorXSecondaryButton(
                    text = stringResource(R.string.panel_snapshot_cancel),
                    onClick = viewModel::dismissSnapshotRestore
                )
            },
            containerColor = semanticColors.panelHighest,
            titleContentColor = semanticColors.text,
            textContentColor = semanticColors.subtext,
            shape = RoundedCornerShape(LocalUiCustomization.current.dialogRadiusDp.dp)
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.SCRATCHPAD),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        ScratchpadSheet(
            initialNotes = state.project.notes,
            projectName = state.project.name,
            onNotesChanged = viewModel::updateProjectNotes,
            onClose = viewModel::hideScratchpad
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.CHAPTER_MARKERS),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        ChapterMarkerPanel(
            chapters = state.chapterMarkers,
            playheadMs = playheadMs,
            onAddChapter = viewModel::addChapterMarker,
            onUpdateChapter = viewModel::updateChapterMarker,
            onDeleteChapter = viewModel::deleteChapterMarker,
            onJumpTo = viewModel::seekTo,
            onClose = viewModel::hideChapterMarkers
        )
    }

    state.aiModelRequirement?.let { req ->
        AiModelRequirementSheet(
            requirement = req,
            onDismiss = viewModel::dismissAiModelRequirement,
            onDownload = { requirement ->
                viewModel.dismissAiModelRequirement()
                viewModel.showAiToolsPanel()
                when (requirement.tool.toolId) {
                    "auto_captions" -> viewModel.downloadWhisperModel()
                    "remove_bg" -> viewModel.downloadSegmentationModel()
                    "object_remove" -> viewModel.downloadInpaintingModel()
                    "video_upscale" -> viewModel.downloadUpscaleModel()
                    "frame_interp" -> viewModel.downloadFrameInterpolationModel()
                    "ai_style_transfer" -> viewModel.downloadStyleTransferModel()
                    "ai_background" -> viewModel.downloadMattingModel()
                }
            },
            onRun = { requirement ->
                viewModel.dismissAiModelRequirement()
                viewModel.runAiToolAfterRequirement(requirement.tool.toolId)
            },
            onReviewModels = {
                viewModel.dismissAiModelRequirement()
                viewModel.showAiToolsPanel()
            },
        )
    }

    state.aiRequirementPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = viewModel::dismissAiRequirementPrompt,
            icon = {
                DirectorXDialogIcon(
                    icon = Icons.Default.Download,
                    accent = DirectorXAccents.Mauve
                )
            },
            title = {
                Text(
                    text = prompt.title,
                    color = semanticColors.text,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = prompt.body,
                        color = semanticColors.subtext,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AiRequirementInfoChip(
                            label = stringResource(R.string.ai_requirement_model_label),
                            value = prompt.modelName,
                            accent = DirectorXAccents.Mauve,
                            modifier = Modifier.weight(1f)
                        )
                        AiRequirementInfoChip(
                            label = stringResource(R.string.ai_requirement_size_label),
                            value = prompt.estimatedSize,
                            accent = DirectorXAccents.Blue,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                DirectorXPrimaryButton(
                    text = prompt.actionLabel,
                    onClick = {
                        viewModel.dismissAiRequirementPrompt()
                        viewModel.showAiToolsPanel()
                    },
                    icon = Icons.Default.AutoAwesome
                )
            },
            dismissButton = {
                DirectorXSecondaryButton(
                    text = stringResource(R.string.ai_requirement_not_now),
                    onClick = viewModel::dismissAiRequirementPrompt,
                    icon = Icons.Default.Close
                )
            },
            containerColor = semanticColors.panelHighest,
            titleContentColor = semanticColors.text,
            textContentColor = semanticColors.subtext,
            shape = RoundedCornerShape(LocalUiCustomization.current.dialogRadiusDp.dp)
        )
    }

    state.export.pendingConfirmation?.let { request ->
        ExportConfirmationDialog(
            request = request,
            onConfirm = viewModel::confirmPendingExport,
            onDismiss = viewModel::dismissPendingExport
        )
    }

    state.backupImportFeedback?.let { feedback ->
        BackupImportReportDialog(
            feedback = feedback,
            onDismiss = viewModel::dismissBackupImportFeedback
        )
    }

    state.timelineExchangeFeedback?.let { feedback ->
        TimelineExchangeReportDialog(
            feedback = feedback,
            onDismiss = viewModel::dismissTimelineExchangeFeedback,
            onShare = viewModel::shareTimelineExchangeExport,
            onApplyImport = { feedback.timelineImport?.let(viewModel::applyTimelineExchangeImport) },
            onRelinkMedia = { timelineImportRelinkLauncher.launch(arrayOf("*/*")) },
            onSaveCopy = {
                timelineExportSaveLauncher.launch(
                    feedback.outputFileName ?: "Director-X-Timeline.${feedback.report.format.extension.removePrefix(".")}"
                )
            }
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.SNAPSHOT_HISTORY),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        SnapshotHistoryPanel(
            snapshots = state.projectSnapshots,
            onCreateSnapshot = viewModel::createSnapshot,
            onRestoreSnapshot = viewModel::restoreSnapshot,
            onDeleteSnapshot = viewModel::deleteSnapshot,
            onClose = viewModel::hideSnapshotHistory
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.MEDIA_MANAGER),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        MediaManagerPanel(
            tracks = state.tracks,
            imageOverlays = state.imageOverlays,
            persistedMediaAssets = state.media.mediaAssets,
            relinkReports = state.mediaRelinkReports,
            mediaHealthReport = state.media.healthReport,
            metadataSidecarExport = state.media.metadataSidecarExport,
            onJumpToClip = viewModel::jumpToClip,
            onJumpToSyncFrame = viewModel::jumpToSyncFrame,
            onRelinkMedia = onRelinkMedia,
            onBulkRelinkMissing = onBulkRelinkMissing,
            onRemoveUnused = viewModel::removeUnusedMedia,
            onUpdateAssetMetadata = viewModel::updateMediaAssetMetadata,
            onExportMetadataSidecar = viewModel::exportMetadataSidecar,
            onShareMetadataSidecar = { export ->
                shareMetadataSidecar(
                    context = context,
                    export = export,
                    onFailure = viewModel::reportMetadataSidecarShareFailure,
                )
            },
            onDismissMetadataSidecarExport = viewModel::dismissMetadataSidecarExport,
            onClose = viewModel::hideMediaManager,
            modifier = Modifier.testTag(DirectorXTestTags.MEDIA_MANAGER_PANEL),
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.AUDIO_NORM),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        AudioNormPanel(
            currentVolume = selectedClip?.volume ?: 1f,
            onNormalize = viewModel::normalizeAudio,
            onNormalizeAll = viewModel::normalizeAllClips,
            hasSelectedClip = selectedClip != null,
            onClose = viewModel::hideAudioNorm
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.RENDER_PREVIEW),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        state.renderSummary?.let { summary ->
            RenderPreviewSheet(
                segments = state.renderSegments,
                summary = summary,
                onRenderPreview = viewModel::renderQuickPreview,
                onRenderFull = {
                    viewModel.hideRenderPreview()
                    viewModel.showExportSheet()
                },
                onClose = viewModel::hideRenderPreview
            )
        }
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.BATCH_EXPORT),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        val batchSourceCuts = state.tracks
            .filter { track -> track.type == TrackType.VIDEO || track.type == TrackType.OVERLAY }
            .sortedBy { track -> track.index }
            .flatMap { track ->
                track.clips
                    .sortedBy { clip -> clip.timelineStartMs }
                    .mapNotNull { clip -> BatchExportSourceRange.fromClip(clip, track.type) }
            }
        BatchExportPanel(
            queue = state.batchExportQueue,
            defaultConfig = state.exportConfig,
            sourceCuts = batchSourceCuts,
            onAddItem = viewModel::addBatchExportItem,
            onAddSourceCut = viewModel::addBatchExportSourceCut,
            onRemoveItem = viewModel::removeBatchExportItem,
            onMoveItem = viewModel::moveBatchExportItem,
            onRetryItem = viewModel::retryBatchExportItem,
            onPauseBatch = viewModel::pauseBatchExport,
            onCancelBatch = viewModel::cancelBatchExport,
            onStartBatch = viewModel::startBatchExport,
            onClose = viewModel::hideBatchExport,
            modifier = Modifier.testTag(DirectorXTestTags.BATCH_EXPORT_PANEL),
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.BEAT_SYNC),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        BeatSyncPanel(
            beatMarkers = state.beatMarkers,
            totalDurationMs = state.totalDurationMs,
            isAnalyzing = state.isAnalyzingBeats,
            isPlaying = state.isPlaying,
            onAnalyze = viewModel::analyzeBeats,
            onTapBeat = viewModel::tapBeatMarker,
            onClearBeats = viewModel::clearBeatMarkers,
            onApplyBeatSync = viewModel::applyBeatSync,
            onClose = viewModel::hideBeatSync
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.CAPTION_STYLE_GALLERY),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        CaptionStyleGallery(
            onStyleSelected = viewModel::applyCaptionStyle,
            onClose = viewModel::hideCaptionStyleGallery,
            installedStyles = remember { viewModel.installedCaptionStyles() },
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.SPEED_PRESETS),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        SpeedPresetsPanel(
            onPresetSelected = viewModel::applySpeedPreset,
            onClose = viewModel::hideSpeedPresets
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.SMART_REFRAME),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        SmartReframePanel(
            currentAspect = state.project.aspectRatio,
            isProcessing = state.isReframing,
            onReframe = viewModel::applySmartReframe,
            onClose = viewModel::hideSmartReframe
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.UNDO_HISTORY),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        UndoHistoryPanel(
            currentIndex = state.undoStack.size,
            entries = state.undoHistoryEntries,
            onJumpTo = viewModel::jumpToUndoState,
            onClose = viewModel::hideUndoHistory
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.MARKER_LIST),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        MarkerListPanel(
            markers = state.timelineMarkers,
            onJumpTo = { viewModel.seekTo(it) },
            onDelete = viewModel::deleteTimelineMarker,
            onUpdateLabel = viewModel::updateMarkerLabel,
            onClose = viewModel::hideMarkerList
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.COMMAND_PALETTE),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        CommandPaletteSheet(
            hasSelectedClip = state.selectedClipId != null,
            onAction = onAction,
            onDismiss = viewModel::hideCommandPalette
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.TTS),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        TtsPanel(
            isAvailable = state.isTtsAvailable,
            isSynthesizing = state.isSynthesizingTts,
            onSynthesize = viewModel::synthesizeTts,
            onPreview = viewModel::previewTts,
            onStopPreview = viewModel::stopTtsPreview,
            onClose = viewModel::hideTts
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.AUTO_EDIT),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        AutoEditPanel(
            clipCount = state.tracks.filter { it.type == TrackType.VIDEO }.flatMap { it.clips }.size,
            hasAudio = state.tracks.any { it.type == TrackType.AUDIO && it.clips.isNotEmpty() },
            isProcessing = state.isAutoEditing,
            proposal = state.autoEditProposal,
            onGenerate = viewModel::runAutoEdit,
            onCancel = viewModel::cancelAutoEdit,
            onApply = viewModel::applyAutoEditProposal,
            aiEditPrompt = state.ai.aiEditPrompt,
            aiEditModelInstalled = state.ai.aiEditModelInstalled,
            aiEditModelInstalling = state.ai.aiEditModelInstalling,
            aiEditIsRunning = state.ai.aiEditIsRunning,
            aiEditProgress = state.ai.aiEditProgress,
            aiEditProgressMessage = state.ai.aiEditProgressMessage,
            aiEditSummary = state.ai.aiEditSummary,
            aiEditWarnings = state.ai.aiEditWarnings,
            aiEditError = state.ai.aiEditError,
            aiEditReadyToApply = state.ai.aiEditReadyToApply,
            aiEditPreviewReady = state.ai.aiEditPreviewReady,
            aiEditPreviewValidated = state.ai.aiEditPreviewValidated,
            aiEditRevisionCount = state.ai.aiEditRevisionCount,
            aiEditRevisionPrompt = state.ai.aiEditRevisionPrompt,
            onAiEditPromptChange = viewModel::updateAiEditPrompt,
            onAiEditRevisionPromptChange = viewModel::updateAiEditRevisionPrompt,
            onReviseAiEdit = viewModel::reviseAiEdit,
            onPreviewAiEditInEditor = viewModel::previewAiEditInEditor,
            onExportApprovedAiEdit = viewModel::exportApprovedAiEdit,
            onInstallGraniteModel = { graniteModelImportLauncher.launch(arrayOf("*/*")) },
            onRunAiEdit = viewModel::runAiEdit,
            onCancelAiEdit = viewModel::cancelAiEdit,
            onApplyAiEdit = viewModel::applyAiEditToTimeline,
            onClose = viewModel::hideAutoEdit
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.STORYBOARD),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        StoryboardPanel(
            cards = state.storyboardCards,
            onAddCard = viewModel::addStoryboardCard,
            onUpdateCard = viewModel::updateStoryboardCard,
            onRemoveCard = viewModel::removeStoryboardCard,
            onClose = viewModel::hideStoryboard
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.NOISE_REDUCTION),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        NoiseReductionPanel(
            isAnalyzing = state.isAnalyzingNoise,
            analysisResult = state.noiseAnalysisResult,
            progress = state.ai.noiseAnalysisProgress,
            onAnalyze = viewModel::analyzeAndReduceNoise,
            onClose = viewModel::hideNoiseReduction
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.EFFECT_LIBRARY),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        EffectLibraryPanel(
            hasClipSelected = state.selectedClipId != null,
            hasCopiedEffects = state.copiedEffects.isNotEmpty(),
            onExportEffects = { effectPackExportLauncher.launch("exported_effects.ncfx") },
            onImportEffects = {
                effectPackImportLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
            },
            onCopyEffects = viewModel::copyEffects,
            onPasteEffects = viewModel::pasteEffects,
            onClose = viewModel::hideEffectLibrary
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.STICKER_PICKER),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        StickerPickerPanel(
            onStickerSelected = { uri ->
                viewModel.addImageOverlay(uri, ImageOverlayType.STICKER)
                viewModel.hideStickerPicker()
            },
            onImportFromGallery = {
                viewModel.hideStickerPicker()
                onImportStickerFromGallery()
            },
            onClose = viewModel::hideStickerPicker
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.DRAWING),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        DrawingOverlayPanel(
            drawingColor = state.drawingColor,
            drawingStrokeWidth = state.drawingStrokeWidth,
            onColorChanged = viewModel::setDrawingColor,
            onStrokeWidthChanged = viewModel::setDrawingStrokeWidth,
            onUndo = viewModel::undoLastPath,
            onClear = viewModel::clearDrawing,
            onDone = viewModel::hideDrawingMode
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.MULTI_CAM),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        MultiCamPanel(
            tracks = state.tracks,
            selectedClipId = state.selectedClipId,
            onAngleSelected = viewModel::switchMultiCamAngle,
            onSyncClips = viewModel::syncMultiCamClips,
            onClose = viewModel::hideMultiCam
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.V369_FEATURES),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        V369FeaturesPanel(
            viewModel = viewModel,
            onDismiss = viewModel::hideV369Features
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.CLOUD_BACKUP),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        val lastBackupTime by viewModel.lastBackupTime.collectAsStateWithLifecycle()
        val backupSize by viewModel.backupEstimatedSize.collectAsStateWithLifecycle()
        val isExportingBackup by viewModel.isExportingBackup.collectAsStateWithLifecycle()
        val isImportingBackup by viewModel.isImportingBackup.collectAsStateWithLifecycle()
        var pendingBackupImportUri by remember { mutableStateOf<Uri?>(null) }

        LaunchedEffect(Unit) { viewModel.estimateBackupSize() }

        val backupImportLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) pendingBackupImportUri = uri
        }

        CloudBackupPanel(
            lastBackupTime = lastBackupTime,
            estimatedSizeBytes = backupSize,
            isExporting = isExportingBackup,
            isImporting = isImportingBackup,
            onExportBackup = viewModel::exportProjectBackup,
            onImportBackup = { backupImportLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
            onClose = viewModel::hideCloudBackup
        )

        pendingBackupImportUri?.let { importUri ->
            AlertDialog(
                onDismissRequest = { pendingBackupImportUri = null },
                icon = {
                    DirectorXDialogIcon(
                        icon = Icons.Default.Restore,
                        accent = DirectorXAccents.Blue
                    )
                },
                title = {
                    Text(
                        text = stringResource(R.string.panel_cloud_backup_import_confirm_title),
                        color = semanticColors.text,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.panel_cloud_backup_import_confirm_body),
                        color = semanticColors.subtext,
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    DirectorXPrimaryButton(
                        text = stringResource(R.string.panel_cloud_backup_import_confirm_action),
                        onClick = {
                            pendingBackupImportUri = null
                            viewModel.importProjectBackup(importUri)
                        },
                        icon = Icons.Default.Restore
                    )
                },
                dismissButton = {
                    DirectorXSecondaryButton(
                        text = stringResource(R.string.editor_cancel),
                        onClick = { pendingBackupImportUri = null },
                        icon = Icons.Default.Close
                    )
                },
                containerColor = semanticColors.panelHighest,
                titleContentColor = semanticColors.text,
                textContentColor = semanticColors.subtext,
                shape = RoundedCornerShape(LocalUiCustomization.current.dialogRadiusDp.dp)
            )
        }
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.TEXT_TEMPLATES),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        TextTemplateGallery(
            playheadMs = playheadMs,
            onTemplateSelected = { template -> viewModel.applyTextTemplate(template) },
            onClose = viewModel::hideTextTemplates
        )
    }

    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.PROJECT_INSPECTOR),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        ProjectInspectorPanel(
            data = viewModel.collectProjectInspectorData(),
            onClose = viewModel::hideProjectInspector
        )
    }
}

private fun shareMetadataSidecar(
    context: Context,
    export: MetadataSidecarExportFile,
    onFailure: () -> Unit,
) {
    val file = File(export.path)
    if (!file.isFile) {
        onFailure()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = export.format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(
                shareIntent,
                context.getString(R.string.media_sidecar_share_chooser),
            )
        )
    }.onFailure { onFailure() }
}
