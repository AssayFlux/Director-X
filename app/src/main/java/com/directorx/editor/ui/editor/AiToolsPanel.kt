package com.directorx.editor.ui.editor

import com.directorx.editor.ui.theme.DirectorXAccentRole
import com.directorx.editor.ui.theme.resolveColor
import com.directorx.editor.ui.theme.LocalDirectorXColors
import com.directorx.editor.ui.theme.LocalUiCustomization
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.directorx.editor.R
import com.directorx.editor.engine.InpaintingModelState
import com.directorx.editor.engine.UpscaleModelState
import com.directorx.editor.engine.FrameInterpolationModelState
import com.directorx.editor.engine.StyleTransferEngine
import com.directorx.editor.engine.TapToSegmentEngine
import com.directorx.editor.engine.TapSegmentModelState
import com.directorx.editor.engine.StabilizationProfileValidation
import com.directorx.editor.engine.segmentation.SegmentationModelState
import com.directorx.editor.engine.whisper.WhisperModelState
import com.directorx.editor.ui.theme.DirectorXDialogIcon
import com.directorx.editor.ui.theme.DirectorXPrimaryButton
import com.directorx.editor.ui.theme.DirectorXSecondaryButton
import com.directorx.editor.ui.theme.Radius
import kotlin.math.roundToInt

data class AiToolConfig(
    val id: String,
    @StringRes val nameResId: Int,
    @StringRes val descriptionResId: Int,
    val icon: ImageVector,
    val accentRole: DirectorXAccentRole,
    val requiresClip: Boolean = true,
    @StringRes val readinessResId: Int = R.string.ai_tool_status_ready,
    @StringRes val readinessHintResId: Int = R.string.ai_tool_ready_hint,
    val readinessAccentRole: DirectorXAccentRole = DirectorXAccentRole.GREEN
)

val aiTools = listOf(
    AiToolConfig(
        "cut_assistant",
        R.string.ai_tool_cut_assistant,
        R.string.ai_tool_cut_assistant_desc,
        Icons.Default.ContentCut,
        DirectorXAccentRole.PEACH,
        requiresClip = false,
        readinessResId = R.string.ai_tool_status_review,
        readinessHintResId = R.string.ai_tool_hint_review,
        readinessAccentRole = DirectorXAccentRole.PEACH
    ),
    AiToolConfig(
        "auto_captions",
        R.string.ai_tool_auto_captions,
        R.string.ai_tool_auto_captions_desc,
        Icons.Default.ClosedCaption,
        DirectorXAccentRole.BLUE,
        readinessResId = R.string.ai_tool_status_whisper,
        readinessHintResId = R.string.ai_tool_hint_whisper_optional,
        readinessAccentRole = DirectorXAccentRole.BLUE
    ),
    AiToolConfig(
        "remove_bg",
        R.string.ai_tool_remove_bg,
        R.string.ai_tool_remove_bg_desc,
        Icons.Default.Wallpaper,
        DirectorXAccentRole.GREEN,
        readinessResId = R.string.ai_tool_status_fallback,
        readinessHintResId = R.string.ai_tool_hint_segmentation_fallback,
        readinessAccentRole = DirectorXAccentRole.TEAL
    ),
    AiToolConfig(
        "bg_replace",
        R.string.tool_replace_bg,
        R.string.ai_tool_bg_replace_desc,
        Icons.Default.PhotoFilter,
        DirectorXAccentRole.LAVENDER,
        readinessResId = R.string.ai_tool_status_model_gated,
        readinessHintResId = R.string.ai_tool_hint_model_required,
        readinessAccentRole = DirectorXAccentRole.PEACH
    ),
    AiToolConfig(
        "scene_detect",
        R.string.ai_tool_scene_detect,
        R.string.ai_tool_scene_detect_desc,
        Icons.Default.ContentCut,
        DirectorXAccentRole.PEACH
    ),
    AiToolConfig(
        "track_motion",
        R.string.ai_tool_track_motion,
        R.string.ai_tool_track_motion_desc,
        Icons.Default.GpsFixed,
        DirectorXAccentRole.MAUVE
    ),
    AiToolConfig(
        "face_track",
        R.string.tool_face_track,
        R.string.ai_tool_face_track_desc,
        Icons.Default.Face,
        DirectorXAccentRole.MAUVE
    ),
    AiToolConfig(
        "smart_crop",
        R.string.ai_tool_smart_crop,
        R.string.ai_tool_smart_crop_desc,
        Icons.Default.Crop,
        DirectorXAccentRole.TEAL
    ),
    AiToolConfig(
        "auto_color",
        R.string.ai_tool_auto_color,
        R.string.ai_tool_auto_color_desc,
        Icons.Default.Palette,
        DirectorXAccentRole.YELLOW
    ),
    AiToolConfig(
        "stabilize",
        R.string.ai_tool_stabilize,
        R.string.ai_tool_stabilize_desc,
        Icons.Default.Straighten,
        DirectorXAccentRole.SAPPHIRE
    ),
    AiToolConfig(
        "denoise",
        R.string.ai_tool_denoise,
        R.string.ai_tool_denoise_desc,
        Icons.AutoMirrored.Filled.VolumeOff,
        DirectorXAccentRole.FLAMINGO
    ),
    AiToolConfig(
        "video_upscale",
        R.string.ai_tool_ai_upscale,
        R.string.ai_tool_ai_upscale_desc,
        Icons.Default.ZoomIn,
        DirectorXAccentRole.ROSEWATER,
        readinessResId = R.string.ai_tool_status_model_gated,
        readinessHintResId = R.string.ai_tool_hint_model_required,
        readinessAccentRole = DirectorXAccentRole.PEACH
    ),
    AiToolConfig(
        "frame_interp",
        R.string.tool_frame_interp,
        R.string.ai_tool_frame_interp_desc,
        Icons.Default.SlowMotionVideo,
        DirectorXAccentRole.SKY,
        readinessResId = R.string.ai_tool_status_model_gated,
        readinessHintResId = R.string.ai_tool_hint_model_required,
        readinessAccentRole = DirectorXAccentRole.PEACH
    ),
    AiToolConfig(
        "ai_background",
        R.string.ai_tool_ai_background,
        R.string.ai_tool_ai_background_desc,
        Icons.Default.PhotoFilter,
        DirectorXAccentRole.LAVENDER,
        readinessResId = R.string.ai_tool_status_model_gated,
        readinessHintResId = R.string.ai_tool_hint_model_required,
        readinessAccentRole = DirectorXAccentRole.PEACH
    ),
    AiToolConfig(
        "ai_stabilize",
        R.string.ai_tool_ai_stabilize,
        R.string.ai_tool_ai_stabilize_desc,
        Icons.Default.Straighten,
        DirectorXAccentRole.SKY,
        readinessResId = R.string.ai_tool_status_ready,
        readinessHintResId = R.string.ai_tool_hint_stabilize_local,
        readinessAccentRole = DirectorXAccentRole.TEAL
    ),
    AiToolConfig(
        "ai_style_transfer",
        R.string.ai_tool_style_transfer,
        R.string.ai_tool_style_transfer_desc,
        Icons.Default.Style,
        DirectorXAccentRole.MAROON,
        readinessResId = R.string.ai_tool_status_model_gated,
        readinessHintResId = R.string.ai_tool_hint_model_required,
        readinessAccentRole = DirectorXAccentRole.PEACH
    ),
    AiToolConfig(
        "tap_segment",
        R.string.ai_tool_tap_segment,
        R.string.ai_tool_tap_segment_desc,
        Icons.Default.TouchApp,
        DirectorXAccentRole.TEAL,
        readinessResId = R.string.ai_tool_status_model_gated,
        readinessHintResId = R.string.ai_tool_hint_model_required,
        readinessAccentRole = DirectorXAccentRole.PEACH
    )
)

private enum class AiModelRemovalTarget {
    WHISPER,
    SEGMENTATION,
    INPAINTING,
    UPSCALE,
    FRAME_INTERPOLATION,
    STYLE_TRANSFER,
    TAP_SEGMENT
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiToolsPanel(
    hasSelectedClip: Boolean,
    onToolSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    onDisabledToolTapped: (String) -> Unit = {},
    onCancelProcessing: () -> Unit = {},
    onClose: () -> Unit,
    processingTool: String? = null,
    processingProgress: Float = 0f,
    stabilizationPreview: StabilizationPreview? = null,
    onApplyStabilizationPreview: () -> Unit = {},
    onDismissStabilizationPreview: () -> Unit = {},
    stabilizationProfileImportPreview: StabilizationProfileValidation? = null,
    onImportStabilizationProfile: () -> Unit = {},
    onExportStabilizationProfile: () -> Unit = {},
    onApplyStabilizationProfileImport: () -> Unit = {},
    onDismissStabilizationProfileImport: () -> Unit = {},
    whisperModelState: WhisperModelState = WhisperModelState.NOT_DOWNLOADED,
    whisperDownloadProgress: Float = 0f,
    onDownloadWhisper: () -> Unit = {},
    onDeleteWhisper: () -> Unit = {},
    segmentationModelState: SegmentationModelState = SegmentationModelState.NOT_DOWNLOADED,
    segmentationDownloadProgress: Float = 0f,
    onDownloadSegmentation: () -> Unit = {},
    onDeleteSegmentation: () -> Unit = {},
    inpaintingModelState: InpaintingModelState = InpaintingModelState.NOT_DOWNLOADED,
    inpaintingDownloadProgress: Float = 0f,
    onDownloadInpainting: () -> Unit = {},
    onDeleteInpainting: () -> Unit = {},
    upscaleModelState: UpscaleModelState = UpscaleModelState.NOT_DOWNLOADED,
    upscaleDownloadProgress: Float = 0f,
    onDownloadUpscale: () -> Unit = {},
    onDeleteUpscale: () -> Unit = {},
    onCancelUpscaleDownload: () -> Unit = {},
    frameInterpolationModelState: FrameInterpolationModelState = FrameInterpolationModelState.NOT_DOWNLOADED,
    frameInterpolationDownloadProgress: Float = 0f,
    onDownloadFrameInterpolation: () -> Unit = {},
    onDeleteFrameInterpolation: () -> Unit = {},
    onCancelFrameInterpolationDownload: () -> Unit = {},
    styleModelState: StyleTransferEngine.StyleModelState = StyleTransferEngine.StyleModelState.NOT_DOWNLOADED,
    styleDownloadProgress: Float = 0f,
    onDownloadStyleTransfer: () -> Unit = {},
    onDeleteStyleTransfer: () -> Unit = {},
    onCancelStyleTransferDownload: () -> Unit = {},
    tapSegmentModelState: TapSegmentModelState = TapSegmentModelState.NOT_DOWNLOADED,
    tapSegmentDownloadProgress: Float = 0f,
    onDownloadTapSegment: () -> Unit = {},
    onDeleteTapSegment: () -> Unit = {},
    onCancelTapSegmentDownload: () -> Unit = {},
    tapSegmentMode: Boolean = false,
    onCancelTapSegment: () -> Unit = {},
    networkAvailable: Boolean = true,
) {
    val semanticColors = LocalDirectorXColors.current
    val readyTools = aiTools.filter { !it.requiresClip || hasSelectedClip }
    val lockedTools = aiTools.filter { it.requiresClip && !hasSelectedClip }
    var pendingModelRemoval by remember { mutableStateOf<AiModelRemovalTarget?>(null) }

    PremiumEditorPanel(
        title = stringResource(R.string.ai_tools_title),
        subtitle = "Stage on-device assists, model downloads, and clip-aware magic.",
        icon = Icons.Default.AutoAwesome,
        accent = DirectorXAccentRole.MAUVE.resolveColor(),
        onClose = onClose,
        modifier = modifier,
        scrollable = true
    ) {
        PremiumPanelCard(accent = DirectorXAccentRole.MAUVE.resolveColor()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Creative stack",
                        style = MaterialTheme.typography.titleMedium,
                        color = semanticColors.text
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (hasSelectedClip) {
                            "Your selected clip is ready for captioning, cleanup, reframing, and enhancement."
                        } else {
                            "Most tools unlock once a clip is selected, so the panel explains what is ready now and what needs media."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = semanticColors.subtext
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PremiumPanelPill(
                        text = "${readyTools.size} ready",
                        accent = DirectorXAccentRole.MAUVE.resolveColor()
                    )
                    PremiumPanelPill(
                        text = if (hasSelectedClip) {
                            stringResource(R.string.ai_tools_clip_selected)
                        } else {
                            stringResource(R.string.ai_tools_awaiting_clip)
                        },
                        accent = if (hasSelectedClip) DirectorXAccentRole.GREEN.resolveColor() else DirectorXAccentRole.PEACH.resolveColor()
                    )
                    PremiumPanelPill(
                        text = stringResource(R.string.ai_on_device),
                        accent = DirectorXAccentRole.BLUE.resolveColor()
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        PremiumPanelCard(accent = DirectorXAccentRole.SAPPHIRE.resolveColor()) {
            Text(
                text = stringResource(R.string.ai_stabilization_profiles_title),
                style = MaterialTheme.typography.titleMedium,
                color = semanticColors.text,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.ai_stabilization_profiles_description),
                style = MaterialTheme.typography.bodyMedium,
                color = semanticColors.subtext,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DirectorXSecondaryButton(
                    text = stringResource(R.string.ai_stabilization_profile_import),
                    onClick = onImportStabilizationProfile,
                    icon = Icons.Default.Download,
                    modifier = Modifier.weight(1f),
                )
                DirectorXSecondaryButton(
                    text = stringResource(R.string.ai_stabilization_profile_export),
                    onClick = onExportStabilizationProfile,
                    icon = Icons.Default.Upload,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        ModelStatusCard(
            accent = modelAccent(whisperModelState),
            icon = Icons.Default.RecordVoiceOver,
            title = when (whisperModelState) {
                WhisperModelState.READY -> stringResource(R.string.ai_whisper_ready)
                WhisperModelState.DOWNLOADING -> stringResource(R.string.ai_downloading_model)
                WhisperModelState.ERROR -> stringResource(R.string.ai_download_failed)
                else -> stringResource(R.string.ai_whisper_size)
            },
            description = when (whisperModelState) {
                WhisperModelState.READY -> stringResource(R.string.ai_whisper_active)
                WhisperModelState.NOT_DOWNLOADED -> stringResource(R.string.ai_whisper_description)
                WhisperModelState.ERROR -> "Retry to restore captioning, voice analysis, and speech-driven tools."
                WhisperModelState.DOWNLOADING -> "Downloading the speech-to-text model for on-device transcription."
            },
            progress = if (whisperModelState == WhisperModelState.DOWNLOADING) whisperDownloadProgress else null,
            primaryActionLabel = when (whisperModelState) {
                WhisperModelState.NOT_DOWNLOADED, WhisperModelState.ERROR -> stringResource(R.string.get)
                else -> null
            },
            onPrimaryAction = when (whisperModelState) {
                WhisperModelState.NOT_DOWNLOADED, WhisperModelState.ERROR -> onDownloadWhisper
                else -> null
            },
            networkAvailable = networkAvailable,
            secondaryActionLabel = if (whisperModelState == WhisperModelState.READY) {
                stringResource(R.string.ai_model_remove_action)
            } else {
                null
            },
            onSecondaryAction = if (whisperModelState == WhisperModelState.READY) {
                { pendingModelRemoval = AiModelRemovalTarget.WHISPER }
            } else {
                null
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        ModelStatusCard(
            accent = segmentationAccent(segmentationModelState),
            icon = Icons.Default.PersonOff,
            title = when (segmentationModelState) {
                SegmentationModelState.READY -> stringResource(R.string.ai_segmentation_ready)
                SegmentationModelState.DOWNLOADING -> stringResource(R.string.ai_downloading_model)
                SegmentationModelState.ERROR -> stringResource(R.string.ai_download_failed)
                else -> stringResource(R.string.ai_segmentation_size)
            },
            description = when (segmentationModelState) {
                SegmentationModelState.READY -> "Background-aware tools are armed for matte extraction and smart composites."
                SegmentationModelState.NOT_DOWNLOADED -> stringResource(R.string.ai_segmentation_description)
                SegmentationModelState.ERROR -> "Retry to restore background removal and AI compositing tools."
                SegmentationModelState.DOWNLOADING -> "Downloading the segmentation model for on-device background isolation."
            },
            progress = if (segmentationModelState == SegmentationModelState.DOWNLOADING) segmentationDownloadProgress else null,
            primaryActionLabel = when (segmentationModelState) {
                SegmentationModelState.NOT_DOWNLOADED, SegmentationModelState.ERROR -> stringResource(R.string.get)
                else -> null
            },
            onPrimaryAction = when (segmentationModelState) {
                SegmentationModelState.NOT_DOWNLOADED, SegmentationModelState.ERROR -> onDownloadSegmentation
                else -> null
            },
            networkAvailable = networkAvailable,
            secondaryActionLabel = if (segmentationModelState == SegmentationModelState.READY) {
                stringResource(R.string.ai_model_remove_action)
            } else {
                null
            },
            onSecondaryAction = if (segmentationModelState == SegmentationModelState.READY) {
                { pendingModelRemoval = AiModelRemovalTarget.SEGMENTATION }
            } else {
                null
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        ModelStatusCard(
            accent = inpaintingAccent(inpaintingModelState),
            icon = Icons.Default.AutoAwesome,
            title = when (inpaintingModelState) {
                InpaintingModelState.READY -> stringResource(R.string.ai_inpainting_ready)
                InpaintingModelState.DOWNLOADING -> stringResource(R.string.ai_downloading_model)
                InpaintingModelState.ERROR -> stringResource(R.string.ai_download_failed)
                InpaintingModelState.NOT_DOWNLOADED -> stringResource(R.string.ai_inpainting_size)
            },
            description = when (inpaintingModelState) {
                InpaintingModelState.READY -> stringResource(R.string.ai_inpainting_description)
                InpaintingModelState.NOT_DOWNLOADED -> stringResource(R.string.ai_inpainting_description)
                InpaintingModelState.ERROR -> stringResource(R.string.ai_model_download_failed_toast)
                InpaintingModelState.DOWNLOADING -> stringResource(R.string.ai_inpainting_description)
            },
            progress = if (inpaintingModelState == InpaintingModelState.DOWNLOADING) {
                inpaintingDownloadProgress
            } else {
                null
            },
            primaryActionLabel = when (inpaintingModelState) {
                InpaintingModelState.NOT_DOWNLOADED, InpaintingModelState.ERROR -> stringResource(R.string.get)
                else -> null
            },
            onPrimaryAction = when (inpaintingModelState) {
                InpaintingModelState.NOT_DOWNLOADED, InpaintingModelState.ERROR -> onDownloadInpainting
                else -> null
            },
            networkAvailable = networkAvailable,
            secondaryActionLabel = if (inpaintingModelState == InpaintingModelState.READY) {
                stringResource(R.string.ai_model_remove_action)
            } else {
                null
            },
            onSecondaryAction = if (inpaintingModelState == InpaintingModelState.READY) {
                { pendingModelRemoval = AiModelRemovalTarget.INPAINTING }
            } else {
                null
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        ModelStatusCard(
            accent = DirectorXAccentRole.ROSEWATER.resolveColor(),
            icon = Icons.Default.ZoomIn,
            title = when (upscaleModelState) {
                UpscaleModelState.READY -> "Real-ESRGAN model ready"
                UpscaleModelState.DOWNLOADING -> stringResource(R.string.ai_downloading_model)
                UpscaleModelState.ERROR -> stringResource(R.string.ai_download_failed)
                UpscaleModelState.NOT_DOWNLOADED -> "Real-ESRGAN x4 model · about 67 MB"
            },
            description = when (upscaleModelState) {
                UpscaleModelState.READY -> "BSD-3-Clause model. Video frame processing and audio-aware AAC export are wired; device validation is pending. Real-ESRGAN may synthesize plausible details."
                UpscaleModelState.DOWNLOADING -> "Downloading and verifying the optional upscaling model."
                UpscaleModelState.ERROR -> stringResource(R.string.ai_model_download_failed_toast)
                UpscaleModelState.NOT_DOWNLOADED -> "Optional on-device 4× frame enhancement model."
            },
            progress = if (upscaleModelState == UpscaleModelState.DOWNLOADING) upscaleDownloadProgress else null,
            primaryActionLabel = if (upscaleModelState == UpscaleModelState.NOT_DOWNLOADED || upscaleModelState == UpscaleModelState.ERROR) stringResource(R.string.get) else null,
            onPrimaryAction = if (upscaleModelState == UpscaleModelState.NOT_DOWNLOADED || upscaleModelState == UpscaleModelState.ERROR) onDownloadUpscale else null,
            networkAvailable = networkAvailable,
            secondaryActionLabel = when (upscaleModelState) {
                UpscaleModelState.DOWNLOADING -> stringResource(R.string.cancel)
                UpscaleModelState.READY -> if (processingTool == "video_upscale" || processingTool == "upscale") null else stringResource(R.string.ai_model_remove_action)
                else -> null
            },
            onSecondaryAction = when (upscaleModelState) {
                UpscaleModelState.DOWNLOADING -> onCancelUpscaleDownload
                UpscaleModelState.READY -> if (processingTool == "video_upscale" || processingTool == "upscale") null else { { pendingModelRemoval = AiModelRemovalTarget.UPSCALE } }
                else -> null
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        ModelStatusCard(
            accent = DirectorXAccentRole.BLUE.resolveColor(),
            icon = Icons.Default.SlowMotionVideo,
            title = when (frameInterpolationModelState) {
                FrameInterpolationModelState.READY -> "RIFE 4.9 model ready"
                FrameInterpolationModelState.DOWNLOADING -> stringResource(R.string.ai_downloading_model)
                FrameInterpolationModelState.ERROR -> stringResource(R.string.ai_download_failed)
                FrameInterpolationModelState.NOT_DOWNLOADED -> "RIFE 4.9 model · about 22 MB"
            },
            description = when (frameInterpolationModelState) {
                FrameInterpolationModelState.READY -> "MIT model. RIFE frame generation and audio-aware AAC export are wired; device validation is pending."
                FrameInterpolationModelState.DOWNLOADING -> "Downloading and verifying the optional interpolation model."
                FrameInterpolationModelState.ERROR -> stringResource(R.string.ai_model_download_failed_toast)
                FrameInterpolationModelState.NOT_DOWNLOADED -> "Optional on-device frame interpolation model."
            },
            progress = if (frameInterpolationModelState == FrameInterpolationModelState.DOWNLOADING) frameInterpolationDownloadProgress else null,
            primaryActionLabel = if (frameInterpolationModelState == FrameInterpolationModelState.NOT_DOWNLOADED || frameInterpolationModelState == FrameInterpolationModelState.ERROR) stringResource(R.string.get) else null,
            onPrimaryAction = if (frameInterpolationModelState == FrameInterpolationModelState.NOT_DOWNLOADED || frameInterpolationModelState == FrameInterpolationModelState.ERROR) onDownloadFrameInterpolation else null,
            networkAvailable = networkAvailable,
            secondaryActionLabel = when (frameInterpolationModelState) {
                FrameInterpolationModelState.DOWNLOADING -> stringResource(R.string.cancel)
                FrameInterpolationModelState.READY -> if (processingTool == "frame_interp") null else stringResource(R.string.ai_model_remove_action)
                else -> null
            },
            onSecondaryAction = when (frameInterpolationModelState) {
                FrameInterpolationModelState.DOWNLOADING -> onCancelFrameInterpolationDownload
                FrameInterpolationModelState.READY -> if (processingTool == "frame_interp") null else { { pendingModelRemoval = AiModelRemovalTarget.FRAME_INTERPOLATION } }
                else -> null
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        ModelStatusCard(
            accent = DirectorXAccentRole.MAROON.resolveColor(),
            icon = Icons.Default.Style,
            title = when (styleModelState) {
                StyleTransferEngine.StyleModelState.READY -> "Udnie neural style model ready"
                StyleTransferEngine.StyleModelState.DOWNLOADING -> stringResource(R.string.ai_downloading_model)
                StyleTransferEngine.StyleModelState.ERROR -> stringResource(R.string.ai_download_failed)
                StyleTransferEngine.StyleModelState.NOT_DOWNLOADED -> "Udnie neural style model · about 7 MB"
            },
            description = when (styleModelState) {
                StyleTransferEngine.StyleModelState.READY -> "Udnie Fast NST model installed. Model README carries BSD-3-Clause; repository metadata says Apache-2.0. Preserve both notices."
                StyleTransferEngine.StyleModelState.DOWNLOADING -> "Downloading and verifying the optional Udnie style model."
                StyleTransferEngine.StyleModelState.ERROR -> stringResource(R.string.ai_model_download_failed_toast)
                StyleTransferEngine.StyleModelState.NOT_DOWNLOADED -> "Optional Fast Neural Style Transfer model. Other neural styles remain unavailable until separately verified."
            },
            progress = if (styleModelState == StyleTransferEngine.StyleModelState.DOWNLOADING) styleDownloadProgress else null,
            primaryActionLabel = if (styleModelState == StyleTransferEngine.StyleModelState.NOT_DOWNLOADED || styleModelState == StyleTransferEngine.StyleModelState.ERROR) stringResource(R.string.get) else null,
            onPrimaryAction = if (styleModelState == StyleTransferEngine.StyleModelState.NOT_DOWNLOADED || styleModelState == StyleTransferEngine.StyleModelState.ERROR) onDownloadStyleTransfer else null,
            networkAvailable = networkAvailable,
            secondaryActionLabel = when (styleModelState) {
                StyleTransferEngine.StyleModelState.DOWNLOADING -> stringResource(R.string.cancel)
                StyleTransferEngine.StyleModelState.READY -> if (processingTool == "ai_style_transfer") null else stringResource(R.string.ai_model_remove_action)
                else -> null
            },
            onSecondaryAction = when (styleModelState) {
                StyleTransferEngine.StyleModelState.DOWNLOADING -> onCancelStyleTransferDownload
                StyleTransferEngine.StyleModelState.READY -> if (processingTool == "ai_style_transfer") null else { { pendingModelRemoval = AiModelRemovalTarget.STYLE_TRANSFER } }
                else -> null
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        ModelStatusCard(
            accent = DirectorXAccentRole.TEAL.resolveColor(),
            icon = Icons.Default.TouchApp,
            title = when (tapSegmentModelState) {
                TapSegmentModelState.READY -> "SAM 2.1 object selection ready"
                TapSegmentModelState.DOWNLOADING -> stringResource(R.string.ai_downloading_model)
                TapSegmentModelState.ERROR -> stringResource(R.string.ai_download_failed)
                TapSegmentModelState.NOT_DOWNLOADED -> "SAM 2.1 object selection · about 124 MB"
            },
            description = when (tapSegmentModelState) {
                TapSegmentModelState.READY -> "Apache-2.0 SAM 2.1 image model installed. Video clips use sampled per-frame SAM masks plus lightweight motion tracking; SAM2 video memory is not included."
                TapSegmentModelState.DOWNLOADING -> "Downloading and verifying the SAM 2.1 encoder and decoder."
                TapSegmentModelState.ERROR -> stringResource(R.string.ai_model_download_failed_toast)
                TapSegmentModelState.NOT_DOWNLOADED -> "Optional point-prompt object segmentation. Video clips use sampled per-frame masks and lightweight motion tracking, not SAM2 video-memory propagation."
            },
            progress = if (tapSegmentModelState == TapSegmentModelState.DOWNLOADING) tapSegmentDownloadProgress else null,
            primaryActionLabel = if (tapSegmentModelState == TapSegmentModelState.NOT_DOWNLOADED || tapSegmentModelState == TapSegmentModelState.ERROR) stringResource(R.string.get) else null,
            onPrimaryAction = if (tapSegmentModelState == TapSegmentModelState.NOT_DOWNLOADED || tapSegmentModelState == TapSegmentModelState.ERROR) onDownloadTapSegment else null,
            networkAvailable = networkAvailable,
            secondaryActionLabel = when (tapSegmentModelState) {
                TapSegmentModelState.DOWNLOADING -> stringResource(R.string.cancel)
                TapSegmentModelState.READY -> if (tapSegmentMode || processingTool == "tap_segment") null else stringResource(R.string.ai_model_remove_action)
                else -> null
            },
            onSecondaryAction = when (tapSegmentModelState) {
                TapSegmentModelState.DOWNLOADING -> onCancelTapSegmentDownload
                TapSegmentModelState.READY -> if (tapSegmentMode || processingTool == "tap_segment") null else { { pendingModelRemoval = AiModelRemovalTarget.TAP_SEGMENT } }
                else -> null
            }
        )

        if (tapSegmentMode) {
            Spacer(modifier = Modifier.height(8.dp))
            ModelStatusCard(
                accent = DirectorXAccentRole.TEAL.resolveColor(),
                icon = Icons.Default.TouchApp,
                title = stringResource(R.string.ai_tap_segment_mode_title),
                description = stringResource(R.string.ai_tap_segment_mode_description),
                progress = null,
                primaryActionLabel = stringResource(R.string.cancel),
                onPrimaryAction = onCancelTapSegment,
                secondaryActionLabel = null,
                onSecondaryAction = null,
                networkAvailable = networkAvailable
            )
        }

        if (processingTool != null) {
            Spacer(modifier = Modifier.height(12.dp))

            val processingLabel = stringResource(
                R.string.ai_processing_format,
                aiTools.find { it.id == processingTool }?.let { stringResource(it.nameResId) } ?: processingTool
            )
            val normalizedProgress = processingProgress.coerceIn(0f, 1f)

            PremiumPanelCard(
                accent = DirectorXAccentRole.MAUVE.resolveColor(),
                modifier = Modifier.semantics {
                    liveRegion = LiveRegionMode.Polite
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (normalizedProgress > 0f) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Processing now",
                                style = MaterialTheme.typography.titleSmall,
                                color = semanticColors.text
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = processingLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = semanticColors.subtext
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { normalizedProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(Radius.sm)),
                                color = DirectorXAccentRole.MAUVE.resolveColor(),
                                trackColor = semanticColors.surface
                            )
                        }
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = DirectorXAccentRole.MAUVE.resolveColor(),
                            strokeWidth = 2.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Processing now",
                                style = MaterialTheme.typography.titleSmall,
                                color = semanticColors.text
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = processingLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = semanticColors.subtext
                            )
                        }
                    }
                    DirectorXSecondaryButton(
                        text = stringResource(R.string.cancel),
                        onClick = onCancelProcessing,
                        contentColor = DirectorXAccentRole.RED.resolveColor(),
                        icon = Icons.Default.Close,
                        modifier = Modifier.widthIn(min = 112.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        AiToolSection(
            title = stringResource(R.string.ai_tools_ready_now),
            description = stringResource(R.string.ai_tools_ready_now_description),
            accent = DirectorXAccentRole.BLUE.resolveColor(),
            tools = readyTools,
            toolsEnabled = true,
            processingTool = processingTool,
            onToolSelected = onToolSelected,
            onDisabledToolTapped = onDisabledToolTapped
        )

        if (lockedTools.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            AiToolSection(
                title = stringResource(R.string.ai_tools_needs_clip),
                description = stringResource(R.string.ai_tools_needs_clip_description),
                accent = DirectorXAccentRole.PEACH.resolveColor(),
                tools = lockedTools,
                toolsEnabled = false,
                processingTool = processingTool,
                onToolSelected = onToolSelected,
                onDisabledToolTapped = onDisabledToolTapped
            )
        }
    }

    pendingModelRemoval?.let { target ->
        AiModelRemovalConfirmDialog(
            target = target,
            onDismissRequest = { pendingModelRemoval = null },
            onConfirm = {
                when (target) {
                    AiModelRemovalTarget.WHISPER -> onDeleteWhisper()
                    AiModelRemovalTarget.SEGMENTATION -> onDeleteSegmentation()
                    AiModelRemovalTarget.INPAINTING -> onDeleteInpainting()
                    AiModelRemovalTarget.UPSCALE -> onDeleteUpscale()
                    AiModelRemovalTarget.FRAME_INTERPOLATION -> onDeleteFrameInterpolation()
                    AiModelRemovalTarget.STYLE_TRANSFER -> onDeleteStyleTransfer()
                    AiModelRemovalTarget.TAP_SEGMENT -> onDeleteTapSegment()
                }
                pendingModelRemoval = null
            }
        )
    }

    stabilizationPreview?.let { preview ->
        StabilizationPreviewDialog(
            preview = preview,
            onDismissRequest = onDismissStabilizationPreview,
            onApply = onApplyStabilizationPreview,
        )
    }

    stabilizationProfileImportPreview?.let { validation ->
        StabilizationProfileImportDialog(
            validation = validation,
            onDismissRequest = onDismissStabilizationProfileImport,
            onApply = onApplyStabilizationProfileImport,
        )
    }
}

@Composable
private fun StabilizationPreviewDialog(
    preview: StabilizationPreview,
    onDismissRequest: () -> Unit,
    onApply: () -> Unit,
) {
    val semanticColors = LocalDirectorXColors.current
    val motionData = preview.motionData
    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            DirectorXDialogIcon(
                icon = Icons.Default.Straighten,
                accent = DirectorXAccentRole.SAPPHIRE.resolveColor(),
            )
        },
        title = {
            Text(
                text = stringResource(R.string.ai_stabilization_preview_title),
                color = semanticColors.text,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = pluralStringResource(
                    R.plurals.ai_stabilization_preview_body,
                    motionData.frameCount,
                    preview.sourceName,
                    motionData.frameCount,
                    motionData.averageShakeMagnitude * 100f,
                    (motionData.recommendedCropScale - 1f) * 100f,
                ),
                color = semanticColors.subtext,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            DirectorXPrimaryButton(
                text = stringResource(R.string.ai_stabilization_preview_apply),
                onClick = onApply,
                icon = Icons.Default.Straighten,
            )
        },
        dismissButton = {
            DirectorXSecondaryButton(
                text = stringResource(R.string.ai_stabilization_preview_cancel),
                onClick = onDismissRequest,
            )
        },
        containerColor = semanticColors.panelHighest,
        titleContentColor = semanticColors.text,
        textContentColor = semanticColors.subtext,
        shape = RoundedCornerShape(LocalUiCustomization.current.dialogRadiusDp.dp),
    )
}

@Composable
private fun StabilizationProfileImportDialog(
    validation: StabilizationProfileValidation,
    onDismissRequest: () -> Unit,
    onApply: () -> Unit,
) {
    val semanticColors = LocalDirectorXColors.current
    val profile = validation.profile
    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            DirectorXDialogIcon(
                icon = Icons.Default.Straighten,
                accent = if (profile != null) DirectorXAccentRole.SAPPHIRE.resolveColor() else DirectorXAccentRole.RED.resolveColor(),
            )
        },
        title = {
            Text(
                text = stringResource(
                    if (profile != null) {
                        R.string.ai_stabilization_profile_preview_title
                    } else {
                        R.string.ai_stabilization_profile_import_failed
                    },
                ),
                color = semanticColors.text,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (profile != null) {
                        stringResource(
                            R.string.ai_stabilization_profile_preview_body,
                            profile.name,
                            profile.lens.name,
                            profile.motion.algorithm,
                            profile.cropScale,
                            profile.syncOffsetMs,
                        )
                    } else {
                        validation.warnings.firstOrNull()
                            ?: stringResource(R.string.ai_stabilization_profile_import_failed)
                    },
                    color = semanticColors.subtext,
                    style = MaterialTheme.typography.bodyMedium,
                )
                validation.warnings.forEach { warning ->
                    Text(
                        text = warning,
                        color = DirectorXAccentRole.PEACH.resolveColor(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    text = stringResource(R.string.ai_stabilization_profile_reason_code, validation.reasonCode),
                    color = semanticColors.subtext,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        },
        confirmButton = {
            if (profile != null) {
                DirectorXPrimaryButton(
                    text = stringResource(R.string.ai_stabilization_profile_activate),
                    onClick = onApply,
                    icon = Icons.Default.Straighten,
                )
            } else {
                DirectorXSecondaryButton(
                    text = stringResource(R.string.cancel),
                    onClick = onDismissRequest,
                )
            }
        },
        dismissButton = if (profile != null) {
            {
                DirectorXSecondaryButton(
                    text = stringResource(R.string.cancel),
                    onClick = onDismissRequest,
                )
            }
        } else {
            null
        },
        containerColor = semanticColors.panelHighest,
        titleContentColor = semanticColors.text,
        textContentColor = semanticColors.subtext,
        shape = RoundedCornerShape(LocalUiCustomization.current.dialogRadiusDp.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiToolSection(
    title: String,
    description: String,
    accent: Color,
    tools: List<AiToolConfig>,
    toolsEnabled: Boolean,
    processingTool: String?,
    onToolSelected: (String) -> Unit,
    onDisabledToolTapped: (String) -> Unit
) {
    val semanticColors = LocalDirectorXColors.current
    PremiumPanelCard(accent = accent) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = semanticColors.text
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = semanticColors.subtext
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            tools.forEach { tool ->
                val isProcessing = processingTool == tool.id
                val toolLabel = stringResource(tool.nameResId)
                AiToolCard(
                    tool = tool,
                    isEnabled = toolsEnabled,
                    isProcessing = isProcessing,
                    onClick = {
                        when {
                            isProcessing -> Unit
                            !toolsEnabled -> onDisabledToolTapped(toolLabel)
                            else -> onToolSelected(tool.id)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AiModelRemovalConfirmDialog(
    target: AiModelRemovalTarget,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit
) {
    val semanticColors = LocalDirectorXColors.current
    val title = when (target) {
        AiModelRemovalTarget.WHISPER -> stringResource(R.string.ai_remove_whisper_title)
        AiModelRemovalTarget.SEGMENTATION -> stringResource(R.string.ai_remove_segmentation_title)
        AiModelRemovalTarget.INPAINTING -> stringResource(R.string.ai_remove_inpainting_title)
        AiModelRemovalTarget.UPSCALE -> "Remove upscaling model?"
        AiModelRemovalTarget.FRAME_INTERPOLATION -> "Remove frame interpolation model?"
        AiModelRemovalTarget.STYLE_TRANSFER -> "Remove neural style model?"
        AiModelRemovalTarget.TAP_SEGMENT -> "Remove SAM 2.1 object-selection model?"
    }
    val body = when (target) {
        AiModelRemovalTarget.WHISPER -> stringResource(R.string.ai_remove_whisper_message)
        AiModelRemovalTarget.SEGMENTATION -> stringResource(R.string.ai_remove_segmentation_message)
        AiModelRemovalTarget.INPAINTING -> stringResource(R.string.ai_remove_inpainting_message)
        AiModelRemovalTarget.UPSCALE -> "The Real-ESRGAN model will be deleted from this device. You can download it again later."
        AiModelRemovalTarget.FRAME_INTERPOLATION -> "The RIFE model will be deleted from this device. You can download it again later."
        AiModelRemovalTarget.STYLE_TRANSFER -> "The Udnie neural style model will be deleted from this device. You can download it again later."
        AiModelRemovalTarget.TAP_SEGMENT -> "The SAM 2.1 encoder and decoder will be deleted from this device. You can download them again later."
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            DirectorXDialogIcon(
                icon = Icons.Default.Delete,
                accent = DirectorXAccentRole.RED.resolveColor()
            )
        },
        title = {
            Text(
                text = title,
                color = semanticColors.text,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = body,
                color = semanticColors.subtext,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            DirectorXSecondaryButton(
                text = stringResource(R.string.ai_model_remove_confirm),
                onClick = onConfirm,
                icon = Icons.Default.Delete,
                contentColor = DirectorXAccentRole.RED.resolveColor()
            )
        },
        dismissButton = {
            DirectorXSecondaryButton(
                text = stringResource(R.string.cancel),
                onClick = onDismissRequest
            )
        },
        containerColor = semanticColors.panelHighest,
        titleContentColor = semanticColors.text,
        textContentColor = semanticColors.subtext,
        shape = RoundedCornerShape(LocalUiCustomization.current.dialogRadiusDp.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelStatusCard(
    accent: Color,
    icon: ImageVector,
    title: String,
    description: String,
    progress: Float?,
    primaryActionLabel: String?,
    onPrimaryAction: (() -> Unit)?,
    secondaryActionLabel: String?,
    onSecondaryAction: (() -> Unit)?,
    networkAvailable: Boolean,
) {
    val semanticColors = LocalDirectorXColors.current
    val hasPrimaryAction = primaryActionLabel != null && onPrimaryAction != null
    val hasSecondaryAction = secondaryActionLabel != null && onSecondaryAction != null
    val displayDescription = if (!networkAvailable && hasPrimaryAction) {
        "$description ${stringResource(R.string.ai_model_offline_description)}"
    } else {
        description
    }

    PremiumPanelCard(accent = accent) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(Radius.lg),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.22f))
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = semanticColors.text
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = displayDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = semanticColors.subtext
                )
            }
        }

        if (progress != null) {
            val normalizedProgress = progress.coerceIn(0f, 1f)
            val progressPercent = (normalizedProgress * 100).roundToInt()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.ai_model_download_progress),
                    style = MaterialTheme.typography.labelMedium,
                    color = semanticColors.subtext
                )
                Text(
                    text = stringResource(R.string.ai_model_download_percent, progressPercent),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
            }

            LinearProgressIndicator(
                progress = { normalizedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(Radius.sm)),
                color = accent,
                trackColor = semanticColors.surface
            )
        }

        if (hasPrimaryAction || hasSecondaryAction) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasPrimaryAction) {
                    DirectorXPrimaryButton(
                        text = primaryActionLabel,
                        onClick = onPrimaryAction,
                        icon = Icons.Default.Download,
                        modifier = Modifier.widthIn(min = 112.dp),
                        enabled = networkAvailable,
                    )
                }

                if (hasSecondaryAction) {
                    DirectorXSecondaryButton(
                        text = secondaryActionLabel,
                        onClick = onSecondaryAction,
                        contentColor = DirectorXAccentRole.RED.resolveColor(),
                        icon = Icons.Default.Delete,
                        modifier = Modifier.widthIn(min = 112.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AiToolCard(
    tool: AiToolConfig,
    isEnabled: Boolean,
    isProcessing: Boolean,
    onClick: () -> Unit
) {
    val semanticColors = LocalDirectorXColors.current
    val toolLabel = stringResource(tool.nameResId)
    Surface(
        modifier = Modifier
            .width(176.dp)
            .height(196.dp)
            .alpha(if (isEnabled) 1f else 0.92f)
            .semantics { contentDescription = toolLabel }
            .clickable(enabled = !isProcessing, onClick = onClick),
        color = if (isEnabled) semanticColors.panelHighest else semanticColors.panelRaised.copy(alpha = 0.85f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            when {
                isProcessing -> tool.accentRole.resolveColor().copy(alpha = 0.55f)
                isEnabled -> semanticColors.cardStrokeStrong
                else -> semanticColors.cardStroke
            }
        )
    ) {
        Box(
            modifier = Modifier.background(
                MaterialTheme.colorScheme.surfaceContainerHigh
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        color = tool.accentRole.resolveColor().copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, tool.accentRole.resolveColor().copy(alpha = 0.2f))
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = tool.accentRole.resolveColor(),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = stringResource(tool.nameResId),
                                    tint = if (isEnabled) tool.accentRole.resolveColor() else semanticColors.surfaceHigh,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    PremiumPanelPill(
                        text = when {
                            isProcessing -> stringResource(R.string.ai_tool_status_running)
                            isEnabled -> stringResource(tool.readinessResId)
                            else -> stringResource(R.string.ai_tool_status_clip_required)
                        },
                        accent = when {
                            isProcessing -> tool.accentRole.resolveColor()
                            isEnabled -> tool.readinessAccentRole.resolveColor()
                            else -> DirectorXAccentRole.PEACH.resolveColor()
                        }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(tool.nameResId),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isEnabled) semanticColors.text else semanticColors.subtext
                    )
                    Text(
                        text = stringResource(tool.descriptionResId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isEnabled) semanticColors.subtext else semanticColors.overlayStrong,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = if (isEnabled) {
                        stringResource(tool.readinessHintResId)
                    } else {
                        stringResource(R.string.ai_tool_locked_hint)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isEnabled) tool.accentRole.resolveColor() else semanticColors.overlayStrong,
                    textAlign = TextAlign.Start
                )
            }
        }
    }
}

@Composable
private fun modelAccent(state: WhisperModelState): Color {
    val semanticColors = LocalDirectorXColors.current
    return when (state) {
        WhisperModelState.READY -> DirectorXAccentRole.BLUE.resolveColor()
        WhisperModelState.DOWNLOADING -> DirectorXAccentRole.YELLOW.resolveColor()
        WhisperModelState.ERROR -> DirectorXAccentRole.RED.resolveColor()
        WhisperModelState.NOT_DOWNLOADED -> semanticColors.surfaceHigh
    }
}

@Composable
private fun segmentationAccent(state: SegmentationModelState): Color {
    val semanticColors = LocalDirectorXColors.current
    return when (state) {
        SegmentationModelState.READY -> DirectorXAccentRole.GREEN.resolveColor()
        SegmentationModelState.DOWNLOADING -> DirectorXAccentRole.YELLOW.resolveColor()
        SegmentationModelState.ERROR -> DirectorXAccentRole.RED.resolveColor()
        SegmentationModelState.NOT_DOWNLOADED -> semanticColors.surfaceHigh
    }
}

@Composable
private fun inpaintingAccent(state: InpaintingModelState): Color {
    val semanticColors = LocalDirectorXColors.current
    return when (state) {
        InpaintingModelState.READY -> DirectorXAccentRole.MAUVE.resolveColor()
        InpaintingModelState.DOWNLOADING -> DirectorXAccentRole.YELLOW.resolveColor()
        InpaintingModelState.ERROR -> DirectorXAccentRole.RED.resolveColor()
        InpaintingModelState.NOT_DOWNLOADED -> semanticColors.surfaceHigh
    }
}
