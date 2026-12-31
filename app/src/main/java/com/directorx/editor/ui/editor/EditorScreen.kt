@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.directorx.editor.ui.editor

import com.directorx.editor.ui.theme.DirectorXAccents
import com.directorx.editor.ui.theme.LocalDirectorXColors

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag as semanticsTestTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.Intent
import android.net.Uri
import com.directorx.editor.engine.AppLog
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import com.directorx.editor.engine.ExportState
import com.directorx.editor.model.*
import com.directorx.editor.ui.DirectorXTestTags
import com.directorx.editor.ui.theme.DirectorXDialogIcon
import com.directorx.editor.ui.theme.DirectorXChromeIconButton
import com.directorx.editor.ui.theme.DirectorXPrimaryButton
import com.directorx.editor.ui.theme.DirectorXSecondaryButton
import com.directorx.editor.ui.theme.Radius
import com.directorx.editor.ui.theme.Spacing
import com.directorx.editor.ui.theme.TouchTarget
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.directorx.editor.R
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect

private const val EXPORT_NOTIFICATION_PERMISSION_PREFS = "export_notification_permission"
private const val EXPORT_NOTIFICATION_PERMISSION_HANDLED = "handled"

internal fun previewClipForDisplay(
    clips: List<Clip>,
    positionMs: Long,
    totalDurationMs: Long
): Clip? {
    return clips.firstOrNull { positionMs in it.timelineStartMs until it.timelineEndMs }
        ?: clips.firstOrNull {
            totalDurationMs > 0L &&
                positionMs == totalDurationMs &&
                it.timelineEndMs == totalDurationMs
        }
}

@Composable
fun EditorScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    viewModel: EditorViewModel = hiltViewModel()
) {
    val semanticColors = LocalDirectorXColors.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playheadState = viewModel.playheadMs.collectAsStateWithLifecycle()
    val playheadMs by playheadState
    val playheadMsProvider: () -> Long = { playheadState.value }
    val oneHandedMode by viewModel.oneHandedMode.collectAsStateWithLifecycle()
    val desktopOverride by viewModel.desktopOverride.collectAsStateWithLifecycle()
    val layoutMode = rememberLayoutMode(oneHandedMode, desktopOverride)
    val isTabletopPosture = LocalTabletopPosture.current
    val whisperState by viewModel.whisperModelState.collectAsStateWithLifecycle()
    val whisperProgress by viewModel.whisperDownloadProgress.collectAsStateWithLifecycle()
    val segmentationState by viewModel.segmentationModelState.collectAsStateWithLifecycle()
    val segmentationProgress by viewModel.segmentationDownloadProgress.collectAsStateWithLifecycle()
    val inpaintingState by viewModel.inpaintingModelState.collectAsStateWithLifecycle()
    val inpaintingProgress by viewModel.inpaintingDownloadProgress.collectAsStateWithLifecycle()
    val upscaleState by viewModel.upscaleModelState.collectAsStateWithLifecycle()
    val upscaleProgress by viewModel.upscaleDownloadProgress.collectAsStateWithLifecycle()
    val frameInterpolationState by viewModel.frameInterpolationModelState.collectAsStateWithLifecycle()
    val frameInterpolationProgress by viewModel.frameInterpolationDownloadProgress.collectAsStateWithLifecycle()
    val styleModelState by viewModel.styleModelState.collectAsStateWithLifecycle()
    val styleDownloadProgress by viewModel.styleDownloadProgress.collectAsStateWithLifecycle()
    val tapSegmentModelState by viewModel.tapSegmentModelState.collectAsStateWithLifecycle()
    val networkAvailable by viewModel.networkAvailable.collectAsStateWithLifecycle()
    val scopeFrame by viewModel.scopeFrame.collectAsStateWithLifecycle()
    val showLutPicker by viewModel.showLutPicker.collectAsStateWithLifecycle()
    val autoSaveTopPadding by animateDpAsState(
        targetValue = if (state.exportState == ExportState.EXPORTING) 120.dp else 48.dp,
        label = "autoSaveOverlayOffset"
    )
    val context = LocalContext.current
    val audioMicPermissionRequired = stringResource(R.string.audio_mic_permission_required)
    val exportNotificationPermissionFallback = stringResource(
        R.string.export_notification_permission_fallback
    )
    val selectClipEffects = stringResource(R.string.editor_select_clip_effects)
    val selectClipColorGrade = stringResource(R.string.editor_select_clip_color_grade)
    val selectClipKeyframes = stringResource(R.string.editor_select_clip_keyframes)
    val selectClipMasks = stringResource(R.string.editor_select_clip_masks)
    val selectClipBlendMode = stringResource(R.string.editor_select_clip_blend_mode)
    val selectClipPip = stringResource(R.string.editor_select_clip_pip)
    val selectClipChromaKey = stringResource(R.string.editor_select_clip_chroma_key)
    val selectClipCaptions = stringResource(R.string.editor_select_clip_captions)
    val selectClipNormalize = stringResource(R.string.editor_select_clip_normalize)
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceover()
        } else {
            viewModel.showToast(audioMicPermissionRequired)
        }
    }

    // LUT file picker
    val lutPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onLutFileSelected(uri)
        } else {
            viewModel.onLutPickerDismissed()
        }
    }
    var pendingRelinkUri by remember { mutableStateOf<Uri?>(null) }
    var pendingBulkRelinkQueue by remember { mutableStateOf(emptyList<Uri>()) }
    val mediaRelinkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val oldUri = pendingRelinkUri
        pendingRelinkUri = null
        if (uri != null && oldUri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: SecurityException) {
                AppLog.w("EditorScreen", "Could not persist relink media permission", e)
            }
            viewModel.relinkMedia(oldUri, uri)
        }
        if (uri == null) {
            pendingBulkRelinkQueue = emptyList()
        }
    }

    LaunchedEffect(pendingRelinkUri, pendingBulkRelinkQueue) {
        if (pendingRelinkUri == null && pendingBulkRelinkQueue.isNotEmpty()) {
            val next = pendingBulkRelinkQueue.first()
            pendingBulkRelinkQueue = pendingBulkRelinkQueue.drop(1)
            pendingRelinkUri = next
            mediaRelinkLauncher.launch(arrayOf("video/*", "audio/*", "image/*"))
        }
    }

    // Sticker image import — direct Photo Picker (ImageOnly) so users don't have
    // to navigate the full MediaPicker just for a single overlay image. Selected
    // Photos compatibility is automatic with PickVisualMedia on API 33+.
    val stickerImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.addImageOverlay(uri, com.directorx.editor.model.ImageOverlayType.STICKER)
        }
    }
    val exportNotificationPrefs = remember(context) {
        context.getSharedPreferences(EXPORT_NOTIFICATION_PERMISSION_PREFS, Context.MODE_PRIVATE)
    }
    var pendingNotificationExportDir by remember { mutableStateOf<File?>(null) }
    var showExportNotificationPermissionDialog by remember { mutableStateOf(false) }

    fun markExportNotificationPromptHandled() {
        exportNotificationPrefs.edit()
            .putBoolean(EXPORT_NOTIFICATION_PERMISSION_HANDLED, true)
            .apply()
    }

    fun startPendingNotificationExport(showFallbackMessage: Boolean) {
        val outputDir = pendingNotificationExportDir ?: return
        pendingNotificationExportDir = null
        if (showFallbackMessage) {
            viewModel.showToast(exportNotificationPermissionFallback)
        }
        viewModel.startExport(outputDir)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        markExportNotificationPromptHandled()
        startPendingNotificationExport(showFallbackMessage = !granted)
    }

    fun startExportWithNotificationPermission(outputDir: File) {
        val notificationPermissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        val decision = decideExportNotificationPermission(
            sdkInt = Build.VERSION.SDK_INT,
            notificationPermissionGranted = notificationPermissionGranted,
            promptAlreadyHandled = exportNotificationPrefs.getBoolean(
                EXPORT_NOTIFICATION_PERMISSION_HANDLED,
                false
            )
        )

        if (decision.shouldPrompt) {
            pendingNotificationExportDir = outputDir
            showExportNotificationPermissionDialog = true
        } else {
            viewModel.startExport(outputDir)
        }
    }

    LaunchedEffect(showLutPicker) {
        if (showLutPicker) {
            lutPickerLauncher.launch(arrayOf("*/*"))
        }
    }

    // Reset picker visibility when the user changes clip selection so a previously
    // open label picker doesn't reappear over a newly selected (or deselected) clip.
    var showClipLabelPicker by remember(state.selectedClipId, state.selectedClipIds) { mutableStateOf(false) }

    // Radial menu state
    var showRadialMenu by remember { mutableStateOf(false) }
    var showClipOrganiser by rememberSaveable { mutableStateOf(false) }
    var radialMenuPosition by remember { mutableStateOf(Offset.Zero) }
    var isToolPanelExpanded by remember { mutableStateOf(false) }
    var showCompositionGuides by remember { mutableStateOf(false) }
    var isTimelineEditGestureActive by remember { mutableStateOf(false) }
    var isImmersivePreview by rememberSaveable { mutableStateOf(false) }
    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }
    var predictiveBackSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    val focusRequester = remember { FocusRequester() }

    val hasOpenPanel = state.panels.hasOpenPanel || state.selectedEffectId != null || state.editingTextOverlayId != null || state.ai.cutAssistantReview != null
    val isTutorialOpen = state.panels.isOpen(PanelId.TUTORIAL)
    val hasClipSelection = state.selectedClipIds.isNotEmpty()
    // A restored single-item multi-selection may have no primary ID. Keep that
    // clip active so clip-scoped tools and keyboard actions remain available.
    val primarySelectedClipId = state.selectedClipId ?: state.selectedClipIds.singleOrNull()
    val isClipMode = primarySelectedClipId != null
    val configuration = LocalConfiguration.current
    val adaptiveLayoutDecision = remember(
        configuration.screenWidthDp,
        configuration.screenHeightDp,
        layoutMode,
        isTabletopPosture
    ) {
        AdaptiveEditorLayoutPolicy.decide(
            widthDp = configuration.screenWidthDp,
            heightDp = configuration.screenHeightDp,
            isTabletop = isTabletopPosture,
            desktopLike = layoutMode == LayoutMode.DESKTOP
        )
    }
    val screenHeightDp = configuration.screenHeightDp
    val isCompactEditorHeight = adaptiveLayoutDecision.compactTimeline || screenHeightDp < 820
    // Preview-first sizing keeps frame-dependent edits from starving the video
    // behind tall timelines, expanded tool rails, or active edge/slide drags.
    val isTrimToolActive = state.currentTool == EditorTool.TRIM
    val previewFirstLayout = remember(
        adaptiveLayoutDecision.paneMode,
        screenHeightDp,
        configuration.fontScale,
        isCompactEditorHeight,
        isClipMode,
        state.currentTool,
        state.panel.panels.openPanels,
        state.selectedEffectId,
        isToolPanelExpanded,
        isTimelineEditGestureActive
    ) {
        PreviewFirstEditorLayoutPolicy.decide(
            paneMode = adaptiveLayoutDecision.paneMode,
            screenHeightDp = screenHeightDp,
            compactEditorHeight = isCompactEditorHeight,
            clipSelected = isClipMode,
            currentTool = state.currentTool,
            openPanels = state.panel.panels.openPanels,
            selectedEffectActive = state.selectedEffectId != null,
            bottomToolPanelExpanded = isToolPanelExpanded,
            timelineEditGestureActive = isTimelineEditGestureActive,
            fontScale = configuration.fontScale
        )
    }
    val isTrimInteractionActive = isTrimToolActive || isTimelineEditGestureActive
    val previewMinHeight = previewFirstLayout.previewMinHeightDp.dp
    val timelineMinHeight = previewFirstLayout.timelineMinHeightDp.dp
    val timelineMaxHeight = previewFirstLayout.timelineMaxHeightDp.dp
    val defaultTimelineHeightDp = (timelineMinHeight.value + timelineMaxHeight.value) / 2f
    var isTimelineResizeLocked by rememberSaveable { mutableStateOf(false) }
    var preferredTimelineHeightDp by rememberSaveable(
        timelineMinHeight.value,
        timelineMaxHeight.value,
    ) {
        mutableFloatStateOf(defaultTimelineHeightDp)
    }
    val preferredTimelineHeight = preferredTimelineHeightDp.dp.coerceIn(
        timelineMinHeight,
        timelineMaxHeight,
    )
    val useEmbeddedExportPane = state.panels.isOpen(PanelId.EXPORT_SHEET) &&
        adaptiveLayoutDecision.preferEmbeddedExportPane
    val embeddedExportPaneWidth = when {
        configuration.screenWidthDp >= 1280 -> 500.dp
        configuration.screenWidthDp >= 1120 -> 460.dp
        else -> 420.dp
    }

    val allClips by remember(state.tracks) {
        derivedStateOf { state.tracks.flatMap { it.clips } }
    }
    val selectedClip by remember(allClips, primarySelectedClipId) {
        derivedStateOf {
            primarySelectedClipId?.let { id -> allClips.find { it.id == id } }
        }
    }
    val allCaptions by remember(allClips) {
        derivedStateOf {
            allClips.flatMap { clip ->
                clip.captions.map { caption ->
                    caption.copy(
                        startTimeMs = caption.startTimeMs + clip.timelineStartMs,
                        endTimeMs = caption.endTimeMs + clip.timelineStartMs
                    )
                }
            }
        }
    }
    val previewVisualClips by remember(state.tracks) {
        derivedStateOf {
            state.tracks
                .sortedByDescending { it.index }
                .filter {
                    (it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY) &&
                        it.isVisible &&
                        it.clips.isNotEmpty()
                }
                .flatMap { track -> track.clips.sortedBy { it.timelineStartMs } }
        }
    }
    val hasHdrPreviewContent = previewVisualClips.any { clip ->
        clip.sourceColorMetadata.hasHdr
    }
    val previewClipAtPlayhead by remember(previewVisualClips, state.totalDurationMs) {
        derivedStateOf {
            previewClipForDisplay(previewVisualClips, playheadMs, state.totalDurationMs)
        }
    }
    val nextPreviewClip by remember(previewVisualClips) {
        derivedStateOf { previewVisualClips.filter { it.timelineStartMs > playheadMs }.minByOrNull { it.timelineStartMs } }
    }
    val previewRecoveryTargetMs by remember(previewClipAtPlayhead, nextPreviewClip, previewVisualClips) {
        derivedStateOf {
            when {
                nextPreviewClip != null -> nextPreviewClip?.timelineStartMs
                previewClipAtPlayhead != null -> previewClipAtPlayhead?.timelineStartMs
                previewVisualClips.isNotEmpty() -> previewVisualClips.maxOf { it.timelineStartMs }
                else -> null
            }
        }
    }

    val canConsumeEditorBack = isImmersivePreview ||
        hasOpenPanel ||
        state.currentTool != EditorTool.NONE ||
        hasClipSelection ||
        isClipMode ||
        state.compoundNavDepth > 0

    fun consumeEditorBack() {
        when {
            isImmersivePreview -> {
                isImmersivePreview = false
                showRadialMenu = false
            }
            hasOpenPanel -> viewModel.dismissAllPanels()
            state.currentTool != EditorTool.NONE -> viewModel.setTool(EditorTool.NONE)
            state.selectedClipIds.size > 1 -> viewModel.clearMultiSelect()
            primarySelectedClipId != null -> viewModel.selectClip(null)
            // Tier C.13 — predictive back pops one compound nesting level
            // when no other in-context action consumes the gesture. Root
            // (depth 0) falls through to the system back-to-home animation
            // because the predictive handler's `enabled` predicate stops gating it.
            state.compoundNavDepth > 0 -> viewModel.exitCompoundLevel()
        }
    }

    PredictiveBackHandler(enabled = canConsumeEditorBack) { progress ->
        try {
            progress.collect { event ->
                predictiveBackProgress = event.progress.coerceIn(0f, 1f)
                predictiveBackSwipeEdge = event.swipeEdge
            }
            consumeEditorBack()
        } catch (_: CancellationException) {
            // The gesture was cancelled before commit; editor state has not changed.
        } finally {
            predictiveBackProgress = 0f
        }
    }

    ImmersivePreviewSystemUi(isImmersive = isImmersivePreview)
    Android15HdrHeadroomWindow(hasHdrContent = hasHdrPreviewContent)

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(primarySelectedClipId) {
        if (primarySelectedClipId == null) showClipLabelPicker = false
    }

    // The requested project is not in the database. It used to be recreated blank under
    // the same id, so the user saw an empty timeline where their work had been and no
    // explanation. There is one way out of this dialog: back to the projects list.
    if (state.projectNotFound) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.editor_project_not_found_title)) },
            text = { Text(stringResource(R.string.editor_project_not_found)) },
            confirmButton = {
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.editor_project_not_found_back))
                }
            }
        )
    }

    // The project opened, but not all of it came back. Saving is paused until the user
    // picks, because the alternative is an autosave quietly writing the truncation over
    // the only file that still has the missing pieces. There is no dismiss action.
    state.partialRestore?.let { report ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.partial_restore_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.partial_restore_message,
                        partialRestoreBulletList(LocalContext.current.resources, report)
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.restorePartialFromBackup() }) {
                    Text(stringResource(R.string.partial_restore_use_backup))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.keepPartialRestore() }) {
                    Text(stringResource(R.string.partial_restore_keep))
                }
            }
        )
    }

    if (showExportNotificationPermissionDialog) {
        AlertDialog(
            onDismissRequest = {
                showExportNotificationPermissionDialog = false
                markExportNotificationPromptHandled()
                startPendingNotificationExport(showFallbackMessage = true)
            },
            title = { Text(stringResource(R.string.export_notification_permission_title)) },
            text = { Text(stringResource(R.string.export_notification_permission_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExportNotificationPermissionDialog = false
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                ) {
                    Text(stringResource(R.string.export_notification_permission_allow))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExportNotificationPermissionDialog = false
                        markExportNotificationPromptHandled()
                        startPendingNotificationExport(showFallbackMessage = true)
                    }
                ) {
                    Text(stringResource(R.string.export_notification_permission_not_now))
                }
            }
        )
    }

    fun nudgeSelectedClip(deltaMs: Long): Boolean {
        val selectedClipId = primarySelectedClipId ?: return false
        viewModel.beginSlideEdit()
        viewModel.slideClip(selectedClipId, deltaMs)
        viewModel.endSlideEdit()
        return true
    }

    val hapticsEnabled by viewModel.hapticsEnabled.collectAsStateWithLifecycle()
    CompositionLocalProvider(
        LocalLayoutMode provides layoutMode,
        com.directorx.editor.ui.theme.LocalHapticsEnabled provides hapticsEnabled,
    ) {
    Box(modifier = Modifier
        .fillMaxSize()
        .semantics {
            semanticsTestTag = DirectorXTestTags.EDITOR_SCREEN
            this[DirectorXTestTags.OPEN_PANEL_IDS] = state.panels.openPanels.map { it.name }.toSet()
        }
        .background(semanticColors.surfaceBase)
        .graphicsLayer {
            val direction = if (predictiveBackSwipeEdge == BackEventCompat.EDGE_RIGHT) {
                1f
            } else {
                -1f
            }
            translationX = direction * size.width * 0.06f * predictiveBackProgress
            scaleX = 1f - predictiveBackProgress * 0.025f
            scaleY = 1f - predictiveBackProgress * 0.025f
            alpha = 1f - predictiveBackProgress * 0.04f
        }
        .focusRequester(focusRequester)
        .focusable()
        .onKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) {
                when {
                    // Space = play/pause
                    event.key == Key.Spacebar -> { viewModel.togglePlayPause(); true }
                    // Shift+Delete/Backspace = lift clip (remove, leave the gap)
                    (event.key == Key.Delete || event.key == Key.Backspace) && event.isShiftPressed -> {
                        if (primarySelectedClipId != null) {
                            viewModel.liftSelectedClip()
                            true
                        } else false
                    }
                    // Delete/Backspace = ripple delete clip (remove, close the gap)
                    event.key == Key.Delete || event.key == Key.Backspace -> {
                        if (primarySelectedClipId != null) {
                            viewModel.deleteSelectedClip()
                            true
                        } else false
                    }
                    // M = add marker
                    event.key == Key.M && !event.isCtrlPressed -> { viewModel.addTimelineMarker(); true }
                    // Z = undo (Ctrl+Z)
                    event.key == Key.Z && event.isCtrlPressed && !event.isShiftPressed -> { viewModel.undo(); true }
                    // Shift+Z or Ctrl+Y = redo
                    (event.key == Key.Z && event.isCtrlPressed && event.isShiftPressed) ||
                    (event.key == Key.Y && event.isCtrlPressed) -> { viewModel.redo(); true }
                    // Shift+Arrow = nudge selected clip by 100 ms; Ctrl+Shift = 1 second.
                    event.key == Key.DirectionLeft && event.isShiftPressed && primarySelectedClipId != null -> {
                        nudgeSelectedClip(if (event.isCtrlPressed) -1000L else -100L)
                    }
                    event.key == Key.DirectionRight && event.isShiftPressed && primarySelectedClipId != null -> {
                        nudgeSelectedClip(if (event.isCtrlPressed) 1000L else 100L)
                    }
                    // Left arrow = seek back 1s
                    event.key == Key.DirectionLeft && !event.isCtrlPressed -> {
                        viewModel.seekTo((playheadMs - 1000).coerceAtLeast(0))
                        true
                    }
                    // Right arrow = seek forward 1s
                    event.key == Key.DirectionRight && !event.isCtrlPressed -> {
                        viewModel.seekTo(playheadMs + 1000)
                        true
                    }
                    // Ctrl+Left = seek back 5s
                    event.key == Key.DirectionLeft && event.isCtrlPressed -> {
                        viewModel.seekTo((playheadMs - 5000).coerceAtLeast(0))
                        true
                    }
                    // Ctrl+Right = seek forward 5s
                    event.key == Key.DirectionRight && event.isCtrlPressed -> {
                        viewModel.seekTo(playheadMs + 5000)
                        true
                    }
                    // + or = key = zoom in
                    event.key == Key.Equals || event.key == Key.NumPadAdd -> {
                        viewModel.setZoomLevel((state.zoomLevel * 1.33f).coerceAtMost(10f))
                        true
                    }
                    // - key = zoom out
                    event.key == Key.Minus || event.key == Key.NumPadSubtract -> {
                        viewModel.setZoomLevel((state.zoomLevel * 0.75f).coerceAtLeast(0.1f))
                        true
                    }
                    // S = split at playhead
                    event.key == Key.S && !event.isCtrlPressed -> {
                        viewModel.splitAtPlayhead()
                        true
                    }
                    // Ctrl+S = save project
                    event.key == Key.S && event.isCtrlPressed -> {
                        viewModel.saveProject()
                        true
                    }
                    // C = copy effects
                    event.key == Key.C && event.isCtrlPressed -> {
                        viewModel.copyClipEffects()
                        true
                    }
                    // V = paste effects
                    event.key == Key.V && event.isCtrlPressed -> {
                        viewModel.pasteClipEffects()
                        true
                    }
                    else -> false
                }
            } else false
        }
    ) {
        // Landscape desktop Project drawer is a true overlay: the editor column
        // always measures at full width and is never padded or resized for it.
        var isDesktopSidebarOpen by rememberSaveable { mutableStateOf(false) }
        var isDesktopSidebarOnRight by rememberSaveable { mutableStateOf(false) }
        val isLandscapeDesktop = layoutMode == LayoutMode.DESKTOP &&
            configuration.screenWidthDp > configuration.screenHeightDp &&
            !isImmersivePreview
        val compactDesktop = configuration.screenWidthDp < 600
        val desktopSidebarWidth = minOf(260.dp, configuration.screenWidthDp.dp * 0.82f)
        if (isLandscapeDesktop) {
            AnimatedVisibility(
                visible = isDesktopSidebarOpen,
                enter = slideInHorizontally(
                    initialOffsetX = { width -> if (isDesktopSidebarOnRight) width else -width }
                ) + fadeIn(),
                exit = slideOutHorizontally(
                    targetOffsetX = { width -> if (isDesktopSidebarOnRight) width else -width }
                ) + fadeOut(),
                modifier = Modifier
                    .align(if (isDesktopSidebarOnRight) Alignment.TopEnd else Alignment.TopStart)
                    .zIndex(4f)
            ) {
                DesktopSidebar(
                    viewModel = viewModel,
                    compact = compactDesktop,
                    sidebarWidth = desktopSidebarWidth,
                    isOnRight = isDesktopSidebarOnRight,
                    onClose = { isDesktopSidebarOpen = false },
                    onToggleEdge = { isDesktopSidebarOnRight = !isDesktopSidebarOnRight }
                )
            }
            if (!isDesktopSidebarOpen) {
                Box(
                    modifier = Modifier
                        .align(if (isDesktopSidebarOnRight) Alignment.CenterEnd else Alignment.CenterStart)
                        .zIndex(3f)
                        .requiredWidth(64.dp)
                        .height(88.dp)
                        .clip(CircleShape)
                        .clickable { isDesktopSidebarOpen = true }
                        .semantics {
                            contentDescription = "Open Project sidebar"
                            semanticsTestTag = "editor-desktop-sidebar-edge-handle"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(56.dp)
                            .clip(CircleShape)
                            .background(semanticColors.accent)
                    )
                }
            }
        }
        val editorOnAction: (String) -> Unit = { actionId ->
            when (actionId) {
                "edit" -> viewModel.showMediaPicker()
                "audio_add" -> viewModel.showMediaPicker()
                "audio_tool" -> viewModel.showAudioPanel()
                "speed" -> viewModel.showSpeedCurveEditor()
                "transform" -> viewModel.showTransformPanel()
                "effects" -> viewModel.showEffectsPanel()
                "effects_disabled" -> viewModel.showToast(selectClipEffects)
                "transition" -> viewModel.showTransitionPicker()
                "aspect" -> viewModel.showCropPanel()
                "back" -> {
                    viewModel.dismissAllPanels()
                    viewModel.selectClip(null)
                    viewModel.setTool(EditorTool.NONE)
                }
                "add_text" -> viewModel.showTextEditor()
                "split" -> { viewModel.splitClipAtPlayhead(); viewModel.setTool(EditorTool.NONE) }
                "trim" -> { viewModel.setTool(EditorTool.TRIM); viewModel.dismissAllPanels() }
                "merge" -> viewModel.mergeWithNextClip()
                "duplicate" -> viewModel.duplicateSelectedClip()
                "freeze" -> { viewModel.insertFreezeFrame(); viewModel.setTool(EditorTool.NONE) }
                "copy_fx" -> viewModel.copyEffects()
                "paste_fx" -> viewModel.pasteEffects()
                "color_grade" -> viewModel.showColorGrading()
                "color_grade_disabled" -> viewModel.showToast(selectClipColorGrade)
                "keyframes" -> viewModel.showKeyframeEditor()
                "keyframes_disabled" -> viewModel.showToast(selectClipKeyframes)
                "masks" -> viewModel.showMaskEditor()
                "masks_disabled" -> viewModel.showToast(selectClipMasks)
                "blend_mode" -> viewModel.showBlendModeSelector()
                "blend_mode_disabled" -> viewModel.showToast(selectClipBlendMode)
                "pip" -> viewModel.showPipPresets()
                "pip_disabled" -> viewModel.showToast(selectClipPip)
                "chroma_key" -> viewModel.showChromaKey()
                "chroma_key_disabled" -> viewModel.showToast(selectClipChromaKey)
                "auto_duck" -> viewModel.autoDuck()
                "scopes" -> viewModel.toggleScopes()
                "audio_mixer" -> viewModel.showAudioMixer()
                "beat_detect" -> viewModel.detectBeats()
                "adjustment_layer" -> viewModel.addAdjustmentLayer()
                "snapshot" -> viewModel.createSnapshot()
                "captions" -> {
                    if (primarySelectedClipId != null) viewModel.showCaptionEditor()
                    else viewModel.showToast(selectClipCaptions)
                }
                "captions_disabled" -> viewModel.showToast(selectClipCaptions)
                "chapters" -> viewModel.showChapterMarkers()
                "history" -> viewModel.showSnapshotHistory()
                "export_srt" -> viewModel.exportSubtitles(SubtitleFormat.SRT)
                "export_vtt" -> viewModel.exportSubtitles(SubtitleFormat.VTT)
                "text_templates" -> viewModel.showTextTemplates()
                "media_manager" -> viewModel.showMediaManager()
                "audio_norm" -> viewModel.showAudioNorm()
                "audio_norm_disabled" -> viewModel.showToast(selectClipNormalize)
                "compound" -> viewModel.createCompoundClip()
                "render_preview" -> viewModel.showRenderPreview()
                "cloud_backup" -> viewModel.showCloudBackup()
                "archive" -> viewModel.exportProjectArchive()
                "group" -> viewModel.groupSelectedClips()
                "ungroup" -> viewModel.ungroupSelectedClips()
                "unlink_av" -> viewModel.unlinkAudioVideo()
                "multi_delete" -> viewModel.deleteMultiSelectedClips()
                "multi_paste_fx" -> viewModel.copyEffectsToSelectedClips()
                "batch_export" -> viewModel.showBatchExport()
                "proxy_toggle" -> viewModel.setProxyEnabled(!state.proxySettings.enabled)
                "beat_sync" -> viewModel.showBeatSync()
                "auto_edit" -> viewModel.showAutoEdit()
                "storyboard" -> viewModel.showStoryboard()
                "smart_reframe" -> viewModel.showSmartReframe()
                "caption_styles" -> viewModel.showCaptionStyleGallery()
                "speed_presets" -> viewModel.showSpeedPresets()
                "filler_removal" -> viewModel.proposeCutsForReview()
                "tts" -> viewModel.showTts()
                "stickers" -> viewModel.showStickerPicker()
                "noise_reduction" -> viewModel.showNoiseReduction()
                "effect_library" -> viewModel.showEffectLibrary()
                "undo_history" -> viewModel.showUndoHistory()
                "draw" -> viewModel.showDrawingMode()
                "label" -> showClipLabelPicker = true
                "transcript_edit" -> viewModel.showPanel(PanelId.TEXT_BASED_EDIT)
                "multi_cam" -> viewModel.showMultiCam()
                "marker_list" -> viewModel.showMarkerList()
                "project_inspector" -> viewModel.showProjectInspector()
                "ai_hub" -> viewModel.showAiToolsPanel()
                "cut_assistant" -> viewModel.proposeCutsForReview()
                "auto_captions" -> viewModel.runAiTool("auto_captions")
                "scene_detect" -> viewModel.runAiTool("scene_detect")
                "smart_crop" -> viewModel.runAiTool("smart_crop")
                "auto_color" -> viewModel.runAiTool("auto_color")
                "stabilize" -> viewModel.runAiTool("stabilize")
                "denoise" -> viewModel.runAiTool("denoise")
                "remove_bg" -> viewModel.runAiTool("remove_bg")
                "track_motion" -> viewModel.runAiTool("track_motion")
                "style_transfer" -> viewModel.runAiTool("style_transfer")
                "face_track" -> viewModel.runAiTool("face_track")
                "upscale" -> viewModel.runAiTool("upscale")
                "frame_interp" -> viewModel.runAiTool("frame_interp")
                "object_remove" -> viewModel.runAiTool("object_remove")
                "video_upscale" -> viewModel.runAiTool("video_upscale")
                "ai_background" -> viewModel.runAiTool("ai_background")
                "ai_stabilize" -> viewModel.runAiTool("ai_stabilize")
                "ai_style_transfer" -> viewModel.runAiTool("ai_style_transfer")
                "bg_replace" -> viewModel.runAiTool("bg_replace")
                "command_palette", "search" -> viewModel.showCommandPalette()
                "add_media" -> viewModel.showMediaPicker()
                "export" -> viewModel.showExportSheet()
                "undo" -> viewModel.undo()
                "redo" -> viewModel.redo()
                else -> AppLog.w("EditorScreen", "Unknown action: $actionId")
            }
        }
        val hasClips = state.tracks.any { it.clips.isNotEmpty() }
        val scaledToolbarHeight = maxOf(
            68.dp,
            with(LocalDensity.current) { 31.sp.toDp() } + 8.dp
        )
        // Empty-state title/body/button line heights scale with the user's font
        // setting. Reserve enough height for the card before deciding whether the
        // editor needs a scroll container.
        val emptyPreviewContentHeight = with(LocalDensity.current) {
            maxOf(
                220.dp,
                94.dp + 74.sp.toDp() + maxOf(64.dp, 16.sp.toDp() + 24.dp)
            )
        }
        val requiredPreviewHeight = if (hasClips) {
            maxOf(240.dp, previewMinHeight)
        } else {
            emptyPreviewContentHeight
        }
        val resizedPreviewHeight = resizedPreviewHeight(
            basePreviewHeight = requiredPreviewHeight,
            baseTimelineHeight = defaultTimelineHeightDp.dp,
            selectedTimelineHeight = preferredTimelineHeight,
            previewMinHeight = previewMinHeight,
        )
        val scaledTabBarHeight = maxOf(
            64.dp,
            with(LocalDensity.current) { 24.sp.toDp() } + 30.dp
        )
        val scaledActionRowHeight = with(LocalDensity.current) {
            maxOf(62.dp, 19.dp + 3.dp + 10.sp.toDp() + 16.dp)
        }
        // These optional rows are rendered between the preview and timeline.
        // Include their scaled heights so they cannot push the timeline/tool rail
        // outside the viewport without enabling the editor's scroll container.
        val scaledMultiSelectActionHeight = if (state.selectedClipIds.size > 1) {
            with(LocalDensity.current) {
                28.sp.toDp() + maxOf(48.dp, 14.sp.toDp() + 16.dp) * 2 + 44.dp
            }
        } else {
            0.dp
        }
        val scaledCompoundBreadcrumbHeight = if (state.compoundNavDepth > 0) {
            with(LocalDensity.current) { maxOf(48.dp, 16.sp.toDp() + 24.dp) }
        } else {
            0.dp
        }
        val optionalEditorChromeSpacing = when {
            scaledMultiSelectActionHeight > 0.dp && scaledCompoundBreadcrumbHeight > 0.dp -> 16.dp
            scaledMultiSelectActionHeight > 0.dp || scaledCompoundBreadcrumbHeight > 0.dp -> 8.dp
            else -> 0.dp
        }
        val effectiveBottomToolPanelExpanded =
            isToolPanelExpanded && !previewFirstLayout.lockBottomToolArea
        val measuredBottomToolRailHeight = previewFirstLayout.bottomToolRailHeightDp.dp +
            (scaledTabBarHeight - 64.dp).coerceAtLeast(0.dp) +
            if (effectiveBottomToolPanelExpanded) {
                (scaledActionRowHeight - 62.dp).coerceAtLeast(0.dp)
            } else {
                0.dp
            }
        // Reserve the preview minimum plus the timeline's full allowed height,
        // scaled toolbar/rail, and system-inset margin. Scroll before the weighted
        // preview can be squeezed below its intended size by a tall timeline.
        val minimumEditorContentHeight = scaledToolbarHeight +
            requiredPreviewHeight +
            scaledMultiSelectActionHeight +
            scaledCompoundBreadcrumbHeight +
            optionalEditorChromeSpacing +
            timelineMaxHeight +
            40.dp + // Dedicated, touch-friendly timeline resize grip.
            measuredBottomToolRailHeight +
            // The decor root can include system bars; reserve an additional
            // inset margin so short API 35/36 windows switch to the scroll layout
            // before clipping the 48dp timeline action row.
            64.dp
        // Configuration.screenHeightDp may not reflect the actual root window
        // height in split-screen and edge-to-edge configurations. Measure the
        // attached decor root so scrolling engages before child hit targets clip.
        val measuredWindowHeightDp = with(LocalDensity.current) {
            LocalView.current.rootView.height.toDp()
        }
        // Decor-root height can include system bars on edge-to-edge devices.
        // Configuration height follows the actual resizable app window; use the
        // smaller measurement so the weighted preview never steals the timeline's
        // 48dp action row from a constrained content viewport.
        val configurationWindowHeightDp = configuration.screenHeightDp.dp
        val availableEditorHeight = if (measuredWindowHeightDp > 0.dp) {
            minOf(measuredWindowHeightDp, configurationWindowHeightDp)
        } else {
            configurationWindowHeightDp
        }
        val scrollEditorContent = shouldScrollEditorContent(
            immersivePreview = isImmersivePreview,
            availableEditorHeight = availableEditorHeight,
            minimumEditorContentHeight = minimumEditorContentHeight,
            fontScale = configuration.fontScale,
            // Phone layouts have a short timeline action row at risk of being
            // measured under a clipped ancestor even when the decor root looks
            // tall enough. Keep the vertical scroll affordance on compact windows.
            isPhoneWindow = configuration.screenWidthDp < 600,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                // At large font scales or short window heights, keep the editor's
                // preview, timeline, and tool rail reachable without relying on a
                // weighted child measured under unbounded scroll constraints.
                .then(if (scrollEditorContent) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(
                    end = if (!isImmersivePreview && useEmbeddedExportPane) {
                        embeddedExportPaneWidth
                    } else {
                        0.dp
                    }
                )
                .then(if (isTutorialOpen) Modifier.clearAndSetSemantics { } else Modifier)
        ) {
            val editConfidenceStatus = remember(
                state.undoStack.size,
                state.redoStack.size,
                state.projectSnapshots.size,
                state.saveIndicator,
                state.isProjectDirty,
            ) {
                editConfidenceStatusFor(
                    undoableEdits = state.undoStack.size,
                    redoableEdits = state.redoStack.size,
                    restorePoints = state.projectSnapshots.size,
                    saveIndicator = state.saveIndicator,
                    isDirty = state.isProjectDirty,
                )
            }

            if (!isImmersivePreview) {
                // Compact creator bar: project identity, persistence state, history, and export.
                EditorTopBar(
                    projectName = state.project.name,
                    onRename = viewModel::renameProject,
                    onBack = onBack,
                    onUndo = viewModel::undo,
                    onRedo = viewModel::redo,
                    canUndo = state.undoStack.isNotEmpty(),
                    canRedo = state.redoStack.isNotEmpty(),
                    selectedClipId = primarySelectedClipId,
                    onDelete = viewModel::deleteSelectedClip,
                    onDuplicateClip = viewModel::duplicateSelectedClip,
                    onSplitClip = viewModel::splitClipAtPlayhead,
                    onAddMedia = viewModel::showMediaPicker,
                    onAddTrack = viewModel::addTrack,
                    onExport = viewModel::showExportSheet,
                    onSaveTemplate = viewModel::saveAsTemplate,
                    editorMode = state.editorMode,
                    onToggleEditorMode = viewModel::toggleEditorMode,
                    onOpenScratchpad = viewModel::showScratchpad,
                    onOpenV369Features = viewModel::showV369Features,
                    onSearch = viewModel::showCommandPalette,
                    editConfidenceStatus = editConfidenceStatus,
                    onOpenHistory = viewModel::showUndoHistory,
                    onOpenSnapshots = viewModel::showSnapshotHistory,
                    onApplyCutList = { viewModel.applyCutList(it) },
                )


            }

            // Preview panel with long-press radial menu. When the measured height
            // budget fits, it is the only flexible slot and absorbs the space left by
            // the timeline and tool rail. Short/large-text windows use a fixed scroll
            // slot so none of those controls are compressed or clipped.
            Box(
                modifier = editorPreviewModifier(
                    immersivePreview = isImmersivePreview,
                    previewMinHeight = previewMinHeight,
                    scrollable = scrollEditorContent,
                    scrollableHeight = if (scrollEditorContent) resizedPreviewHeight else requiredPreviewHeight,
                )
                    .testTag(DirectorXTestTags.EDITOR_PREVIEW_PANEL)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = { offset ->
                                if (!isImmersivePreview) {
                                    radialMenuPosition = offset
                                    showRadialMenu = true
                                }
                            }
                        )
                    }
            ) {
                PreviewPanel(
                    engine = viewModel.engine,
                    playheadMs = playheadMs,
                    totalDurationMs = state.totalDurationMs,
                    isPlaying = state.isPlaying,
                    isPlaybackRequested = state.isPlaybackRequested,
                    isLooping = state.isLooping,
                    aspectRatio = state.project.aspectRatio,
                    canvasWidth = state.project.canvasDimensions.width,
                    canvasHeight = state.project.canvasDimensions.height,
                    frameRate = state.project.frameRate,
                    onTogglePlayback = viewModel::togglePlayback,
                    onToggleLoop = viewModel::toggleLoop,
                    onSeek = viewModel::seekTo,
                    selectedClipId = primarySelectedClipId,
                    currentTimelineClip = previewClipAtPlayhead,
                    nextTimelineClip = nextPreviewClip,
                    imageOverlays = state.imageOverlays,
                    textOverlays = state.textOverlays,
                    onOpenMediaManager = viewModel::showMediaManager,
                    onAddMedia = viewModel::showMediaPicker,
                    jumpToContentMs = previewRecoveryTargetMs,
                    onJumpToContent = viewModel::seekTo,
                    onPreviewTransformStarted = { viewModel.beginTransformChange() },
                    onPreviewTransformEnded = { viewModel.endTransformChange() },
                    onTapToSegment = if (state.ai.tapSegmentMode) viewModel::completeTapToSegment else null,
                    onPreviewTransformChanged = { dx, dy, scaleChange, rotationChange ->
                        val clip = selectedClip ?: return@PreviewPanel
                        viewModel.setClipTransform(
                            clipId = clip.id,
                            positionX = (clip.positionX + dx).coerceIn(-1f, 1f),
                            positionY = (clip.positionY + dy).coerceIn(-1f, 1f),
                            scaleX = (clip.scaleX * scaleChange),
                            scaleY = (clip.scaleY * scaleChange),
                            rotation = clip.rotation + rotationChange
                        )
                    },
                    showScopesButton = true,
                    onToggleScopes = viewModel::toggleScopes,
                    showCompositionGuides = showCompositionGuides,
                    onToggleCompositionGuides = { showCompositionGuides = !showCompositionGuides },
                    isFullscreenPreview = isImmersivePreview,
                    onToggleFullscreenPreview = {
                        isImmersivePreview = !isImmersivePreview
                        showRadialMenu = false
                    },
                    isSplitPreviewEnabled = state.isSplitPreviewEnabled,
                    onToggleSplitPreview = viewModel::toggleSplitPreview,
                    hasActiveEffects = selectedClip?.effects?.any { it.enabled } == true ||
                        selectedClip?.colorGrade != null ||
                        selectedClip?.flipHorizontal == true || selectedClip?.flipVertical == true,
                    modifier = Modifier.fillMaxSize()
                )

                if (!isImmersivePreview) {
                    FilledTonalIconButton(
                        onClick = { showClipOrganiser = !showClipOrganiser },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).testTag("editor-open-clip-organiser")
                    ) {
                        Icon(Icons.Default.ViewModule, contentDescription = "Organise clips")
                    }
                }
                if (!isImmersivePreview && showClipOrganiser) {
                    ClipOrganisePanel(
                        tracks = orderedTimelineTracks(state.tracks),
                        selectedClipId = primarySelectedClipId,
                        onSelectClip = { track, clip ->
                            viewModel.selectClip(clip.id, track.id)
                            viewModel.seekTo(track.effectiveTimelineStartMs(clip).coerceAtLeast(0L))
                        },
                        onAuditionClip = { track, clip ->
                            viewModel.selectClip(clip.id, track.id)
                            viewModel.seekTo(track.effectiveTimelineStartMs(clip).coerceAtLeast(0L))
                            if (!state.isPlaying) viewModel.togglePlayback()
                        },
                        onMoveClip = { clip, targetTrack ->
                            viewModel.moveClipToTrack(clip.id, targetTrack.id)
                            viewModel.selectClip(clip.id, targetTrack.id)
                        },
                        onDismiss = { showClipOrganiser = false },
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                    )
                }
                if (!isImmersivePreview && showRadialMenu) {
                    RadialActionMenu(
                        position = radialMenuPosition,
                        hasClipSelected = isClipMode,
                        hasOpenableCompoundClipSelected = selectedClip?.isCompound == true,
                        onAction = { actionId ->
                            showRadialMenu = false
                            when (actionId) {
                                "open_compound" -> selectedClip?.id?.let { viewModel.openCompoundClip(it) }
                                "add_media" -> viewModel.showMediaPicker()
                                "add_text" -> viewModel.showTextEditor()
                                "add_audio" -> viewModel.showMediaPicker()
                                "record" -> viewModel.showVoiceoverPanel()
                                "snapshot" -> viewModel.createSnapshot()
                                "split" -> viewModel.splitClipAtPlayhead()
                                "duplicate" -> viewModel.duplicateSelectedClip()
                                "effects" -> viewModel.showEffectsPanel()
                                "speed" -> viewModel.showSpeedCurveEditor()
                                "transform" -> viewModel.showTransformPanel()
                                "delete" -> viewModel.deleteSelectedClip()
                            }
                        },
                        onDismiss = { showRadialMenu = false }
                    )
                }
            }

            if (!isImmersivePreview) {
                // Multi-select actions wrap independently of the selection summary.
                // This keeps Delete, Paste Effects, and Cancel usable at large text
                // scales instead of squeezing them into one horizontal line.
                if (state.selectedClipIds.size > 1) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        color = Color.Transparent,
                        shape = RoundedCornerShape(Radius.xl),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            DirectorXAccents.Peach.copy(alpha = 0.2f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.editor_selection),
                                    color = DirectorXAccents.Peach,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Text(
                                    text = stringResource(
                                        R.string.editor_selected_count,
                                        state.selectedClipIds.size
                                    ),
                                    color = semanticColors.text,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = DirectorXAccents.Red.copy(alpha = 0.14f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        DirectorXAccents.Red.copy(alpha = 0.2f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = TouchTarget.minimum)
                                            .clickable(onClick = viewModel::deleteMultiSelectedClips)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.editor_delete_selected),
                                            tint = DirectorXAccents.Red,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.editor_delete),
                                            color = DirectorXAccents.Red,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                                if (state.copiedEffects.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = DirectorXAccents.Mauve.copy(alpha = 0.14f),
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            DirectorXAccents.Mauve.copy(alpha = 0.2f)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = TouchTarget.minimum)
                                                .clickable(onClick = viewModel::copyEffectsToSelectedClips)
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Default.ContentPaste,
                                                contentDescription = stringResource(R.string.tool_paste_effects),
                                                tint = DirectorXAccents.Mauve,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.editor_paste_fx),
                                                color = DirectorXAccents.Mauve,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = semanticColors.surfaceLow.copy(alpha = 0.7f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        semanticColors.cardStroke
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = TouchTarget.minimum)
                                            .clickable(onClick = viewModel::clearMultiSelect)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.editor_cancel),
                                            color = semanticColors.subtext,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.compoundNavDepth > 0) {
                    CompoundNavBreadcrumb(
                        breadcrumbText = state.compoundBreadcrumbText,
                        onExit = viewModel::exitCompoundLevel,
                    )
                }

                val shouldShowTimeline = !state.isTimelineCollapsed ||
                    isClipMode ||
                    isTrimInteractionActive ||
                    state.currentTool == EditorTool.MUTE_RANGE

                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                // Timeline — wraps its track stack between min/max bounds so
                // the tool rail below stays snug against the timeline content.
                if (shouldShowTimeline && timelineMaxHeight > timelineMinHeight && !isTimelineResizeLocked) {
                    val resizeDensity = LocalDensity.current
                    val resizeTimelineLabel = stringResource(R.string.editor_timeline_resize_handle_cd)
                    val increaseTimelineLabel = stringResource(R.string.editor_timeline_resize_increase)
                    val decreaseTimelineLabel = stringResource(R.string.editor_timeline_resize_decrease)
                    val timelineResizeStateDescription = stringResource(
                        R.string.editor_timeline_resize_height,
                        preferredTimelineHeightDp.toInt(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .semantics {
                                contentDescription = resizeTimelineLabel
                                stateDescription = timelineResizeStateDescription
                                customActions = listOf(
                                    CustomAccessibilityAction(increaseTimelineLabel) {
                                        val next = (preferredTimelineHeightDp + 32f)
                                            .coerceAtMost(timelineMaxHeight.value)
                                        if (next == preferredTimelineHeightDp) {
                                            false
                                        } else {
                                            preferredTimelineHeightDp = next
                                            true
                                        }
                                    },
                                    CustomAccessibilityAction(decreaseTimelineLabel) {
                                        val next = (preferredTimelineHeightDp - 32f)
                                            .coerceAtLeast(timelineMinHeight.value)
                                        if (next == preferredTimelineHeightDp) {
                                            false
                                        } else {
                                            preferredTimelineHeightDp = next
                                            true
                                        }
                                    },
                                )
                            }
                            .testTag("editor-timeline-resize-handle")
                            .pointerInput(timelineMinHeight, timelineMaxHeight, isTimelineResizeLocked) {
                                detectVerticalDragGestures(
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        val deltaDp = with(resizeDensity) { dragAmount.toDp().value }
                                        preferredTimelineHeightDp = (
                                            preferredTimelineHeightDp + deltaDp
                                        ).coerceIn(timelineMinHeight.value, timelineMaxHeight.value)
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 52.dp, height = 5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(semanticColors.subtext.copy(alpha = 0.65f))
                        )
                    }
                }
                if (shouldShowTimeline) {
                    Timeline(
                        tracks = orderedTimelineTracks(state.tracks),
                        textOverlays = state.textOverlays,
                        playheadMs = playheadMs,
                        totalDurationMs = state.totalDurationMs,
                        playheadMsProvider = playheadMsProvider,
                        zoomLevel = state.zoomLevel,
                        scrollOffsetMs = state.scrollOffsetMs,
                        selectedClipId = primarySelectedClipId,
                        isTrimMode = state.currentTool == EditorTool.TRIM,
                        trackStackScrollable = true,
                        isTimelineResizeLocked = isTimelineResizeLocked,
                        onToggleTimelineResizeLock = { isTimelineResizeLocked = !isTimelineResizeLocked },
                        selectedTimelineRange = state.selectedTimelineRange,
                        isRangeSelectionMode = state.currentTool == EditorTool.MUTE_RANGE,
                        onBeginRangeSelection = viewModel::beginTimelineRangeSelection,
                        onRangeSelectionStarted = viewModel::clearTimelineRangeSelection,
                        onRangeSelectionChanged = viewModel::updateTimelineRange,
                        onCancelRangeSelection = { viewModel.setTool(EditorTool.NONE) },
                        onMuteTimelineRange = viewModel::muteSelectedTimelineRange,
                        waveforms = if (viewModel.showWaveforms) state.waveforms else emptyMap(),
                        onClipSelected = viewModel::selectClip,
                        onTextOverlaySelected = viewModel::editTextOverlay,
                        onAddTextOverlay = viewModel::showTextEditor,
                        onPlayheadMoved = viewModel::seekTo,
                        onZoomChanged = viewModel::setZoomLevel,
                        onScrollChanged = viewModel::setScrollOffset,
                        onTrimChanged = viewModel::trimClip,
                        onTrimDragStarted = {
                            isTimelineEditGestureActive = true
                            viewModel.beginTrim()
                        },
                        onTrimDragEnded = {
                            viewModel.endTrim()
                            isTimelineEditGestureActive = false
                        },
                        onTrimDragCanceled = {
                            viewModel.cancelTrim()
                            isTimelineEditGestureActive = false
                        },
                        onTimelineWidthChanged = viewModel::setTimelineWidth,
                        onToggleTrackMute = viewModel::toggleTrackMute,
                        onToggleTrackVisible = viewModel::toggleTrackVisibility,
                        onToggleTrackLock = viewModel::toggleTrackLock,
                        beatMarkers = state.beatMarkers,
                        selectedClipIds = state.selectedClipIds,
                        snapToBeat = viewModel.snapToBeat,
                        snapToMarker = viewModel.snapToMarker,
                        markers = state.timelineMarkers,
                        onAddMarker = { viewModel.addTimelineMarker() },
                        onMarkerTapped = { marker -> viewModel.seekTo(marker.timeMs) },
                        onClipLongPress = viewModel::toggleClipMultiSelect,
                        onOpenCompoundClip = viewModel::openCompoundClip,
                        onSlideClip = viewModel::slideClip,
                        onSlipClip = viewModel::slipClip,
                        onSlideEditStarted = {
                            isTimelineEditGestureActive = true
                            viewModel.beginSlideEdit()
                        },
                        onSlideEditEnded = {
                            viewModel.endSlideEdit()
                            isTimelineEditGestureActive = false
                        },
                        onSlideEditCanceled = {
                            viewModel.cancelSlideEdit()
                            isTimelineEditGestureActive = false
                        },
                        onSlipEditStarted = {
                            isTimelineEditGestureActive = true
                            viewModel.beginSlipEdit()
                        },
                        onSlipEditEnded = {
                            viewModel.endSlipEdit()
                            isTimelineEditGestureActive = false
                        },
                        onSlipEditCanceled = {
                            viewModel.cancelSlipEdit()
                            isTimelineEditGestureActive = false
                        },
                        onToggleTrackCollapsed = viewModel::toggleTrackCollapsed,
                        onToggleTrackWaveform = viewModel::toggleTrackWaveform,
                        onCollapseAllTracks = viewModel::collapseAllTracks,
                        onExpandAllTracks = viewModel::expandAllTracks,
                        onSetTrackHeight = viewModel::setTrackHeight,
                        frameDurationMs = state.project.timelineTimebase.timeMsAt(1L).coerceAtLeast(1L),
                        onSetTrackTimelineOffset = viewModel::setTrackTimelineOffset,
                        onSetClipAudioSyncOffset = viewModel::setClipAudioSyncOffset,
                        onScrubStart = viewModel::beginScrub,
                        onScrubEnd = viewModel::endScrub,
                        onSplitAtPlayhead = viewModel::splitClipAtPlayhead,
                        onDeleteSelectedClip = viewModel::deleteSelectedClip,
                        missingClipIds = remember(state.media.relinkReports) {
                            state.media.relinkReports
                                .filter { it.value.isMissing }
                                .keys
                        },
                        engine = viewModel.engine,
                        modifier = Modifier.editorTimelineModifier(
                            timelineMinHeight = timelineMinHeight,
                            timelineMaxHeight = timelineMaxHeight,
                            scrollable = scrollEditorContent,
                            preferredHeight = preferredTimelineHeight,
                        )
                    )
                }
                BottomToolArea(
                    selectedClipId = primarySelectedClipId,
                    hasCopiedEffects = state.copiedEffects.isNotEmpty(),
                    textOverlays = state.textOverlays,
                    onEditTextOverlay = { id -> viewModel.editTextOverlay(id) },
                    editorMode = state.editorMode,
                    compactLocked = previewFirstLayout.lockBottomToolArea,
                    onExpandedChange = { expanded ->
                        isToolPanelExpanded = expanded
                    },
                    onDeleteTextOverlay = { id ->
                        viewModel.removeTextOverlay(id)
                    },
                    onAction = editorOnAction
                )
                }
            }
        }

        // Share the chosen split across every editing tool and restore it after recreation.
        val editorSheetHeightFraction = rememberSaveable {
            mutableFloatStateOf(EditorPanelBoundaryPolicy.INITIAL_HEIGHT_FRACTION)
        }
        CompositionLocalProvider(
            LocalEditorSheetHeightFraction provides editorSheetHeightFraction,
        ) {
        // Bottom sheets / overlays
        if (!isImmersivePreview) EditorPrimaryPanelHost(
            state = state,
            viewModel = viewModel,
            selectedClip = selectedClip,
            playheadMs = playheadMs,
            useEmbeddedExportPane = useEmbeddedExportPane,
            embeddedExportPaneWidth = embeddedExportPaneWidth,
            context = context,
            onStartExportRequested = ::startExportWithNotificationPermission,
            onStartVoiceoverRecording = {
                if (ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                ) {
                    viewModel.startVoiceover()
                } else {
                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        )

        if (!isImmersivePreview) EditorAiPanelHost(
            state = state,
            viewModel = viewModel,
            whisperModelState = whisperState,
            whisperDownloadProgress = whisperProgress,
            segmentationModelState = segmentationState,
            segmentationDownloadProgress = segmentationProgress,
            inpaintingModelState = inpaintingState,
            inpaintingDownloadProgress = inpaintingProgress,
            upscaleModelState = upscaleState,
            upscaleDownloadProgress = upscaleProgress,
            frameInterpolationModelState = frameInterpolationState,
            frameInterpolationDownloadProgress = frameInterpolationProgress,
            styleModelState = styleModelState,
            styleDownloadProgress = styleDownloadProgress,
            tapSegmentModelState = tapSegmentModelState,
            tapSegmentMode = state.ai.tapSegmentMode,
            networkAvailable = networkAvailable,
        )

        if (!isImmersivePreview) EditorClipAdjustmentPanelHost(
            state = state,
            viewModel = viewModel,
            selectedClip = selectedClip,
            playheadMs = playheadMs,
            context = context,
            networkAvailable = networkAvailable,
        )

        if (!isImmersivePreview) EditorUtilityPanelHost(
            state = state,
            viewModel = viewModel,
            selectedClip = selectedClip,
            playheadMs = playheadMs,
            context = context,
            onRelinkMedia = { uri ->
                pendingRelinkUri = uri
                mediaRelinkLauncher.launch(arrayOf("video/*", "audio/*", "image/*"))
            },
            onBulkRelinkMissing = {
                val missingSources = viewModel.getMissingSources()
                if (missingSources.isNotEmpty()) {
                    pendingRelinkUri = missingSources.first()
                    pendingBulkRelinkQueue = missingSources.drop(1)
                    mediaRelinkLauncher.launch(arrayOf("video/*", "audio/*", "image/*"))
                }
            },
            onImportStickerFromGallery = {
                stickerImageLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onAction = editorOnAction
        )

        if (!isImmersivePreview) EditorOverlayHost(
            state = state,
            viewModel = viewModel,
            selectedClip = selectedClip,
            allCaptions = allCaptions,
            playheadMs = playheadMs,
            scopeFrame = scopeFrame,
            showClipLabelPicker = showClipLabelPicker,
            onClipLabelPickerDismiss = { showClipLabelPicker = false },
            useEmbeddedExportPane = useEmbeddedExportPane,
            embeddedExportPaneWidth = embeddedExportPaneWidth,
            autoSaveTopPadding = autoSaveTopPadding,
            isTutorialOpen = isTutorialOpen
        )
        }
    }
    }
}

@Composable
private fun EditorTopBar(
    projectName: String,
    onRename: (String) -> Unit,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    selectedClipId: String?,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onDuplicateClip: () -> Unit,
    onSplitClip: () -> Unit,
    onAddMedia: () -> Unit,
    onAddTrack: (TrackType) -> Unit,
    onExport: () -> Unit,
    onSaveTemplate: (String) -> Unit = {},
    editorMode: EditorMode = EditorMode.PRO,
    onToggleEditorMode: () -> Unit = {},
    onOpenScratchpad: () -> Unit = {},
    onOpenV369Features: () -> Unit = {},
    onSearch: () -> Unit = {},
    editConfidenceStatus: EditConfidenceStatus,
    onOpenHistory: () -> Unit,
    onOpenSnapshots: () -> Unit,
    onApplyCutList: (String) -> Unit = {},
) {
    val semanticColors = LocalDirectorXColors.current
    var showOverflow by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showCutListDialog by remember { mutableStateOf(false) }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var showAddTrackMenu by remember { mutableStateOf(false) }
    if (showSaveTemplateDialog) {
        var templateName by remember(projectName) { mutableStateOf("$projectName Template") }
        val trimmedTemplateName = templateName.trim()
        val canSaveTemplate = trimmedTemplateName.isNotBlank()
        AlertDialog(
            onDismissRequest = { showSaveTemplateDialog = false },
            icon = {
                DirectorXDialogIcon(
                    icon = Icons.Default.Save,
                    accent = DirectorXAccents.Mauve
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.editor_save_as_template),
                    color = semanticColors.text,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                OutlinedTextField(
                    value = templateName,
                    onValueChange = { templateName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(Radius.lg),
                    label = { Text(stringResource(R.string.editor_template_name)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = semanticColors.text,
                        unfocusedTextColor = semanticColors.text,
                        cursorColor = DirectorXAccents.Mauve,
                        focusedBorderColor = DirectorXAccents.Mauve,
                        unfocusedBorderColor = semanticColors.cardStroke,
                        focusedLabelColor = DirectorXAccents.Mauve,
                        unfocusedLabelColor = semanticColors.subtext,
                        focusedContainerColor = semanticColors.panelRaised,
                        unfocusedContainerColor = semanticColors.panelRaised
                    )
                )
            },
            confirmButton = {
                DirectorXPrimaryButton(
                    text = stringResource(R.string.editor_save),
                    onClick = {
                        onSaveTemplate(trimmedTemplateName)
                        showSaveTemplateDialog = false
                    },
                    enabled = canSaveTemplate,
                    icon = Icons.Default.Check
                )
            },
            dismissButton = {
                DirectorXSecondaryButton(
                    text = stringResource(R.string.editor_cancel),
                    onClick = { showSaveTemplateDialog = false }
                )
            },
            containerColor = semanticColors.panelHighest,
            titleContentColor = semanticColors.text,
            textContentColor = semanticColors.subtext,
            shape = RoundedCornerShape(Radius.xxl)
        )
    }

    if (showRenameDialog) {
        var nameText by remember(projectName) { mutableStateOf(projectName) }
        val trimmedNameText = nameText.trim()
        val canSubmitRename = trimmedNameText.isNotBlank() && trimmedNameText != projectName
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            icon = {
                DirectorXDialogIcon(
                    icon = Icons.Default.Edit,
                    accent = DirectorXAccents.Rosewater
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.editor_rename_project),
                    color = semanticColors.text,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(Radius.lg),
                    label = { Text(stringResource(R.string.projects_rename_hint)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = semanticColors.text,
                        unfocusedTextColor = semanticColors.text,
                        cursorColor = DirectorXAccents.Mauve,
                        focusedBorderColor = DirectorXAccents.Mauve,
                        // Normalized to match the editor's other input borders so the rename
                        // dialog feels like part of the same surface system rather than a fork.
                        unfocusedBorderColor = semanticColors.cardStroke,
                        focusedLabelColor = DirectorXAccents.Mauve,
                        unfocusedLabelColor = semanticColors.subtext,
                        focusedContainerColor = semanticColors.panelRaised,
                        unfocusedContainerColor = semanticColors.panelRaised
                    )
                )
            },
            confirmButton = {
                DirectorXPrimaryButton(
                    text = stringResource(R.string.editor_save),
                    onClick = {
                        onRename(trimmedNameText)
                        showRenameDialog = false
                    },
                    enabled = canSubmitRename,
                    icon = Icons.Default.Check
                )
            },
            dismissButton = {
                DirectorXSecondaryButton(
                    text = stringResource(R.string.editor_cancel),
                    onClick = { showRenameDialog = false }
                )
            },
            containerColor = semanticColors.panelHighest,
            titleContentColor = semanticColors.text,
            textContentColor = semanticColors.subtext,
            shape = RoundedCornerShape(Radius.xxl)
        )
    }

    if (showCutListDialog) {
        var cutListText by remember { mutableStateOf("") }
        val canImport = cutListText.isNotBlank()
        AlertDialog(
            onDismissRequest = { showCutListDialog = false },
            icon = {
                DirectorXDialogIcon(
                    icon = Icons.Default.ContentPaste,
                    accent = DirectorXAccents.Peach
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.cut_list_paste_title),
                    color = semanticColors.text,
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                OutlinedTextField(
                    value = cutListText,
                    onValueChange = { cutListText = it },
                    singleLine = false,
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(Radius.lg),
                    label = { Text(stringResource(R.string.cut_list_paste_hint)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = semanticColors.text,
                        unfocusedTextColor = semanticColors.text,
                        cursorColor = DirectorXAccents.Peach,
                        focusedBorderColor = DirectorXAccents.Peach,
                        unfocusedBorderColor = semanticColors.cardStroke,
                        focusedLabelColor = DirectorXAccents.Peach,
                        unfocusedLabelColor = semanticColors.subtext,
                        focusedContainerColor = semanticColors.panelRaised,
                        unfocusedContainerColor = semanticColors.panelRaised
                    )
                )
            },
            confirmButton = {
                DirectorXPrimaryButton(
                    text = stringResource(R.string.cut_list_paste_apply),
                    onClick = {
                        onApplyCutList(cutListText)
                        showCutListDialog = false
                    },
                    enabled = canImport,
                    icon = Icons.Default.Check
                )
            },
            dismissButton = {
                DirectorXSecondaryButton(
                    text = stringResource(R.string.editor_cancel),
                    onClick = { showCutListDialog = false }
                )
            },
            containerColor = semanticColors.panelHighest,
            titleContentColor = semanticColors.text,
            textContentColor = semanticColors.subtext,
            shape = RoundedCornerShape(Radius.xxl)
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val layoutMode = LocalLayoutMode.current
        val isCompactBar = when (layoutMode) {
            LayoutMode.ONE_HANDED -> true
            LayoutMode.DESKTOP -> maxWidth < 600.dp
            LayoutMode.PHONE -> maxWidth < 430.dp
        }
        val toolbarTouchTarget = if (layoutMode == LayoutMode.DESKTOP) 68.dp else {
            TouchTarget.minimum
        }
        val baseToolbarHeight = if (layoutMode == LayoutMode.DESKTOP) 68.dp else if (isCompactBar) {
            64.dp
        } else {
            68.dp
        }
        // The project title (18sp line height) and save/mode line (13sp) stack
        // vertically. Scale the bar with the user's font setting instead of
        // clipping either line inside a fixed 64–68dp container.
        val scaledTextStackHeight = with(LocalDensity.current) { 31.sp.toDp() }
        val toolbarHeight = maxOf(baseToolbarHeight, scaledTextStackHeight + 8.dp)

        Surface(
            color = semanticColors.background,
            modifier = Modifier
                .fillMaxWidth()
                .height(toolbarHeight)
                .testTag(DirectorXTestTags.EDITOR_TOP_BAR)
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(semanticColors.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isCompactBar) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(Radius.md)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(if (layoutMode == LayoutMode.DESKTOP) 68.dp else if (isCompactBar) 60.dp else 68.dp)
                            .testTag(DirectorXTestTags.EDITOR_BACK)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = semanticColors.text,
                            modifier = Modifier.size(if (isCompactBar) 18.dp else 20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(if (isCompactBar) 8.dp else 10.dp))

                val modeLabel = if (editorMode == EditorMode.PRO) {
                    stringResource(R.string.settings_mode_pro)
                } else {
                    stringResource(R.string.settings_mode_easy)
                }
                val modeChipDescription = stringResource(R.string.editor_mode_chip_cd, modeLabel)
                val saveLabel = when {
                    editConfidenceStatus.saveIndicator == SaveIndicatorState.ERROR ->
                        stringResource(R.string.autosave_failed)
                    editConfidenceStatus.saveIndicator == SaveIndicatorState.SAVING ->
                        stringResource(R.string.autosave_saving)
                    editConfidenceStatus.isDirty -> stringResource(R.string.autosave_unsaved)
                    editConfidenceStatus.saveIndicator == SaveIndicatorState.SAVED ->
                        stringResource(R.string.autosave_saved)
                    else -> stringResource(R.string.edit_confidence_autosave_ready)
                }
                val saveAccent = when {
                    editConfidenceStatus.saveIndicator == SaveIndicatorState.ERROR -> DirectorXAccents.Red
                    editConfidenceStatus.saveIndicator == SaveIndicatorState.SAVING -> DirectorXAccents.Sapphire
                    editConfidenceStatus.isDirty -> DirectorXAccents.Peach
                    else -> DirectorXAccents.Green
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (layoutMode == LayoutMode.DESKTOP && isCompactBar) {
                                Modifier
                            } else {
                                Modifier
                                    .requiredSizeIn(minWidth = TouchTarget.minimum, minHeight = TouchTarget.minimum)
                                    .clickable(onClick = onToggleEditorMode)
                                    .semantics { contentDescription = modeChipDescription }
                            }
                        ),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = projectName,
                        color = semanticColors.text,
                        style = MaterialTheme.typography.titleMedium.copy(lineHeight = 18.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = when {
                                editConfidenceStatus.saveNeedsAttention -> Icons.Default.Warning
                                editConfidenceStatus.isDirty -> Icons.Default.Edit
                                else -> Icons.Default.CheckCircle
                            },
                            contentDescription = null,
                            tint = saveAccent,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "$saveLabel  •  $modeLabel",
                            color = saveAccent,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (!isCompactBar) {
                    Surface(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(Radius.md)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onUndo,
                                enabled = canUndo,
                                modifier = Modifier
                                    .size(toolbarTouchTarget)
                                    .testTag(DirectorXTestTags.EDITOR_UNDO)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = stringResource(R.string.editor_undo),
                                    tint = if (canUndo) semanticColors.text else semanticColors.surfaceHigh,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onRedo,
                                enabled = canRedo,
                                modifier = Modifier
                                    .size(toolbarTouchTarget)
                                    .testTag(DirectorXTestTags.EDITOR_REDO)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Redo,
                                    contentDescription = stringResource(R.string.editor_redo),
                                    tint = if (canRedo) semanticColors.text else semanticColors.surfaceHigh,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Box {
                    Surface(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(Radius.md)
                    ) {
                        IconButton(
                            onClick = { showOverflow = true },
                            modifier = Modifier
                                .size(toolbarTouchTarget)
                                .testTag(DirectorXTestTags.EDITOR_OVERFLOW)
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.editor_more),
                                tint = semanticColors.text,
                                modifier = Modifier.size(if (isCompactBar) 18.dp else 20.dp)
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showOverflow,
                        onDismissRequest = { showOverflow = false },
                        containerColor = semanticColors.panelHighest
                    ) {
                        if (isCompactBar) {
                            DropdownMenuItem(
                                text = { Text(modeChipDescription) },
                                onClick = {
                                    showOverflow = false
                                    onToggleEditorMode()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Tune, contentDescription = null)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_undo)) },
                                onClick = {
                                    showOverflow = false
                                    onUndo()
                                },
                                modifier = Modifier.testTag(DirectorXTestTags.EDITOR_OVERFLOW_UNDO),
                                enabled = canUndo,
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = null,
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_redo)) },
                                onClick = {
                                    showOverflow = false
                                    onRedo()
                                },
                                modifier = Modifier.testTag(DirectorXTestTags.EDITOR_OVERFLOW_REDO),
                                enabled = canRedo,
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Redo,
                                        contentDescription = null,
                                    )
                                },
                            )
                        }
                        if (selectedClipId != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_delete), color = DirectorXAccents.Red) },
                                onClick = {
                                    showOverflow = false
                                    onDelete()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = DirectorXAccents.Red)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tool_duplicate)) },
                                onClick = {
                                    showOverflow = false
                                    onDuplicateClip()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.tool_duplicate))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tool_split)) },
                                onClick = {
                                    showOverflow = false
                                    onSplitClip()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.ContentCut, contentDescription = stringResource(R.string.tool_split))
                                }
                            )
                        } else {
                            if (isCompactBar) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tool_search)) },
                                    onClick = {
                                        showOverflow = false
                                        onSearch()
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.tool_search))
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_add_media)) },
                                onClick = {
                                    showOverflow = false
                                    onAddMedia()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.editor_add_media_cd))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_add_track)) },
                                onClick = {
                                    showOverflow = false
                                    showAddTrackMenu = true
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.VideoLibrary, contentDescription = stringResource(R.string.editor_add_track_cd))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_rename_project)) },
                                onClick = {
                                    showOverflow = false
                                    showRenameDialog = true
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.editor_rename_project_cd))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_save_as_template)) },
                                onClick = {
                                    showOverflow = false
                                    showSaveTemplateDialog = true
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.SaveAs, contentDescription = stringResource(R.string.editor_save_as_template_cd))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.scratchpad_menu_label)) },
                                onClick = {
                                    showOverflow = false
                                    onOpenScratchpad()
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Notes,
                                        contentDescription = stringResource(R.string.scratchpad_menu_label)
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.v369_features_label)) },
                                onClick = {
                                    showOverflow = false
                                    onOpenV369Features()
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = stringResource(R.string.v369_features_label),
                                        tint = DirectorXAccents.Mauve
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.cut_list_paste_title)) },
                                onClick = {
                                    showOverflow = false
                                    showCutListDialog = true
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.ContentPaste,
                                        contentDescription = stringResource(R.string.cut_list_paste_title)
                                    )
                                }
                            )
                        }
                        if (editConfidenceStatus.hasUndoHistory) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tool_version_history)) },
                                onClick = {
                                    showOverflow = false
                                    onOpenHistory()
                                },
                                modifier = Modifier.testTag(DirectorXTestTags.EDITOR_VERSION_HISTORY),
                                leadingIcon = {
                                    Icon(Icons.Default.History, contentDescription = null, tint = DirectorXAccents.Mauve)
                                },
                            )
                        }
                        if (editConfidenceStatus.hasRestorePoints) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.panel_snapshot_history_title)) },
                                onClick = {
                                    showOverflow = false
                                    onOpenSnapshots()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Restore, contentDescription = null, tint = DirectorXAccents.Green)
                                },
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showAddTrackMenu,
                        onDismissRequest = { showAddTrackMenu = false },
                        containerColor = semanticColors.panelHighest
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.editor_video_track)) },
                            onClick = { showAddTrackMenu = false; onAddTrack(TrackType.VIDEO) },
                            leadingIcon = { Icon(Icons.Default.Videocam, contentDescription = stringResource(R.string.editor_video_track_cd)) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.editor_audio_track)) },
                            onClick = { showAddTrackMenu = false; onAddTrack(TrackType.AUDIO) },
                            leadingIcon = { Icon(Icons.Default.MusicNote, contentDescription = stringResource(R.string.editor_audio_track_cd)) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.editor_overlay_track)) },
                            onClick = { showAddTrackMenu = false; onAddTrack(TrackType.OVERLAY) },
                            leadingIcon = { Icon(Icons.Default.Layers, contentDescription = stringResource(R.string.editor_overlay_track_cd)) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.editor_text_track)) },
                            onClick = { showAddTrackMenu = false; onAddTrack(TrackType.TEXT) },
                            leadingIcon = { Icon(Icons.Default.TextFields, contentDescription = stringResource(R.string.editor_text_track_cd)) }
                        )
                    }
                }

                if (!isCompactBar) {
                    IconButton(
                        onClick = onSearch,
                        modifier = Modifier.size(TouchTarget.minimum)
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = stringResource(R.string.tool_search),
                            modifier = Modifier.size(19.dp),
                            tint = semanticColors.subtextStrong
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))
                }

                Button(
                    onClick = onExport,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DirectorXAccents.Sky,
                        contentColor = semanticColors.background
                    ),
                    shape = RoundedCornerShape(Radius.md),
                    contentPadding = PaddingValues(horizontal = if (isCompactBar) 12.dp else 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(if (layoutMode == LayoutMode.DESKTOP) 68.dp else if (isCompactBar) 60.dp else TouchTarget.minimum)
                        .testTag(DirectorXTestTags.EDITOR_EXPORT)
                ) {
                    Icon(
                        Icons.Default.Upload,
                        contentDescription = null,
                        modifier = Modifier.size(if (isCompactBar) 16.dp else 17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.editor_export), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
}
