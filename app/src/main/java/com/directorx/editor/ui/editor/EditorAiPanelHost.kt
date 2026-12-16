package com.directorx.editor.ui.editor

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.directorx.editor.engine.InpaintingModelState
import com.directorx.editor.engine.UpscaleModelState
import com.directorx.editor.engine.FrameInterpolationModelState
import com.directorx.editor.engine.StyleTransferEngine
import com.directorx.editor.engine.TapSegmentModelState
import com.directorx.editor.engine.segmentation.SegmentationModelState
import com.directorx.editor.engine.whisper.WhisperModelState

@Composable
fun BoxScope.EditorAiPanelHost(
    state: EditorState,
    viewModel: EditorViewModel,
    whisperModelState: WhisperModelState,
    whisperDownloadProgress: Float,
    segmentationModelState: SegmentationModelState,
    segmentationDownloadProgress: Float,
    inpaintingModelState: InpaintingModelState,
    inpaintingDownloadProgress: Float,
    upscaleModelState: UpscaleModelState,
    upscaleDownloadProgress: Float,
    frameInterpolationModelState: FrameInterpolationModelState,
    frameInterpolationDownloadProgress: Float,
    styleModelState: StyleTransferEngine.StyleModelState,
    styleDownloadProgress: Float,
    tapSegmentModelState: TapSegmentModelState,
    tapSegmentDownloadProgress: Float,
    tapSegmentMode: Boolean,
    networkAvailable: Boolean,
) {
    val stabilizationProfileImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let(viewModel::previewStabilizationProfile)
    }
    BottomSheetSlot(
        visible = state.panels.isOpen(PanelId.AI_TOOLS),
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        AiToolsPanel(
            hasSelectedClip = state.selectedClipId != null,
            onToolSelected = { toolId ->
                if (toolId == "cut_assistant") {
                    viewModel.proposeCutsForReview()
                } else {
                    viewModel.runAiTool(toolId)
                }
            },
            onDisabledToolTapped = { toolName -> viewModel.showToast("Select a clip to use $toolName") },
            onCancelProcessing = viewModel::cancelAiTool,
            onClose = viewModel::hideAiToolsPanel,
            processingTool = state.aiProcessingTool,
            processingProgress = state.aiProcessingProgress,
            stabilizationPreview = state.stabilizationPreview,
            onApplyStabilizationPreview = viewModel::applyStabilizationPreview,
            onDismissStabilizationPreview = viewModel::dismissStabilizationPreview,
            stabilizationProfileImportPreview = state.stabilizationProfileImportPreview,
            onImportStabilizationProfile = {
                stabilizationProfileImportLauncher.launch(arrayOf("application/json", "*/*"))
            },
            onExportStabilizationProfile = viewModel::exportStabilizationProfile,
            onApplyStabilizationProfileImport = viewModel::applyStabilizationProfileImport,
            onDismissStabilizationProfileImport = viewModel::dismissStabilizationProfileImport,
            whisperModelState = whisperModelState,
            whisperDownloadProgress = whisperDownloadProgress,
            onDownloadWhisper = viewModel::downloadWhisperModel,
            onDeleteWhisper = viewModel::deleteWhisperModel,
            segmentationModelState = segmentationModelState,
            segmentationDownloadProgress = segmentationDownloadProgress,
            onDownloadSegmentation = viewModel::downloadSegmentationModel,
            onDeleteSegmentation = viewModel::deleteSegmentationModel,
            inpaintingModelState = inpaintingModelState,
            inpaintingDownloadProgress = inpaintingDownloadProgress,
            onDownloadInpainting = viewModel::downloadInpaintingModel,
            onDeleteInpainting = viewModel::deleteInpaintingModel,
            upscaleModelState = upscaleModelState,
            upscaleDownloadProgress = upscaleDownloadProgress,
            onDownloadUpscale = viewModel::downloadUpscaleModel,
            onDeleteUpscale = viewModel::deleteUpscaleModel,
            onCancelUpscaleDownload = viewModel::cancelUpscaleModelDownload,
            frameInterpolationModelState = frameInterpolationModelState,
            frameInterpolationDownloadProgress = frameInterpolationDownloadProgress,
            onDownloadFrameInterpolation = viewModel::downloadFrameInterpolationModel,
            onDeleteFrameInterpolation = viewModel::deleteFrameInterpolationModel,
            onCancelFrameInterpolationDownload = viewModel::cancelFrameInterpolationModelDownload,
            styleModelState = styleModelState,
            styleDownloadProgress = styleDownloadProgress,
            onDownloadStyleTransfer = viewModel::downloadStyleTransferModel,
            onDeleteStyleTransfer = viewModel::deleteStyleTransferModel,
            onCancelStyleTransferDownload = viewModel::cancelStyleTransferModelDownload,
            tapSegmentModelState = tapSegmentModelState,
            tapSegmentDownloadProgress = tapSegmentDownloadProgress,
            onDownloadTapSegment = viewModel::downloadTapSegmentModel,
            onDeleteTapSegment = viewModel::deleteTapSegmentModel,
            onCancelTapSegmentDownload = viewModel::cancelTapSegmentModelDownload,
            tapSegmentMode = tapSegmentMode,
            onCancelTapSegment = viewModel::cancelTapToSegment,
            networkAvailable = networkAvailable,
        )
    }

    BottomSheetSlot(
        visible = state.cutAssistantReview != null,
        modifier = Modifier.align(Alignment.BottomCenter)
    ) {
        state.cutAssistantReview?.let { review ->
            CutAssistantReviewPanel(
                review = review,
                tracks = state.tracks,
                onToggleProposal = viewModel::toggleCutProposal,
                onAcceptAll = viewModel::acceptAllCutProposals,
                onRejectAll = viewModel::rejectAllCutProposals,
                onApply = viewModel::applyAcceptedCuts,
                onReanalyze = viewModel::proposeCutsForReview,
                onClose = viewModel::dismissCutAssistantReview
            )
        }
    }
}
