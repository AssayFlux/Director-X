package com.directorx.editor.ui.editor

import com.directorx.editor.ui.theme.LocalDirectorXColors
import android.graphics.Bitmap
import android.os.Build
import android.view.SurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import coil3.compose.SubcomposeAsyncImage
import com.directorx.editor.R
import com.directorx.editor.ui.DirectorXTestTags
import com.directorx.editor.engine.Android15MediaPolicy
import com.directorx.editor.engine.VideoEngine
import com.directorx.editor.model.AspectRatio
import com.directorx.editor.model.Clip
import com.directorx.editor.model.ImageOverlay
import com.directorx.editor.model.TextAlignment
import com.directorx.editor.model.TextOverlay
import com.directorx.editor.ui.theme.DirectorXChromeIconButton
import com.directorx.editor.ui.theme.DirectorXPrimaryButton
import com.directorx.editor.ui.theme.Radius
import com.directorx.editor.ui.theme.TouchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PREVIEW_ACCESSIBILITY_PAN_PX = 25f

@Composable
internal fun Modifier.previewTransformAccessibilityModifier(
    canTransformPreview: Boolean,
    positionX: Float,
    positionY: Float,
    scaleX: Float,
    scaleY: Float,
    rotation: Float,
    onPreviewTransformStarted: () -> Unit,
    onPreviewTransformEnded: () -> Unit,
    onPreviewTransformChanged: (dx: Float, dy: Float, scaleChange: Float, rotationChange: Float) -> Unit,
): Modifier {
    val accessibilityState = if (canTransformPreview) {
        stringResource(
            R.string.preview_accessibility_state,
            positionX,
            positionY,
            scaleX,
            scaleY,
            rotation,
        )
    } else {
        stringResource(R.string.preview_accessibility_unavailable)
    }
    fun runAccessibilityTransform(
        dx: Float = 0f,
        dy: Float = 0f,
        scaleChange: Float = 1f,
        rotationChange: Float = 0f,
    ): Boolean {
        if (!canTransformPreview) return false
        onPreviewTransformStarted()
        onPreviewTransformChanged(dx, dy, scaleChange, rotationChange)
        onPreviewTransformEnded()
        return true
    }
    val accessibilityActions = if (canTransformPreview) {
        listOf(
            CustomAccessibilityAction(stringResource(R.string.accessibility_move_left)) {
                runAccessibilityTransform(dx = -PREVIEW_ACCESSIBILITY_PAN_PX)
            },
            CustomAccessibilityAction(stringResource(R.string.accessibility_move_right)) {
                runAccessibilityTransform(dx = PREVIEW_ACCESSIBILITY_PAN_PX)
            },
            CustomAccessibilityAction(stringResource(R.string.accessibility_move_up)) {
                runAccessibilityTransform(dy = -PREVIEW_ACCESSIBILITY_PAN_PX)
            },
            CustomAccessibilityAction(stringResource(R.string.accessibility_move_down)) {
                runAccessibilityTransform(dy = PREVIEW_ACCESSIBILITY_PAN_PX)
            },
            CustomAccessibilityAction(stringResource(R.string.accessibility_zoom_in)) {
                runAccessibilityTransform(scaleChange = 1.1f)
            },
            CustomAccessibilityAction(stringResource(R.string.accessibility_zoom_out)) {
                runAccessibilityTransform(scaleChange = 0.9f)
            },
            CustomAccessibilityAction(stringResource(R.string.accessibility_rotate_counterclockwise)) {
                runAccessibilityTransform(rotationChange = -5f)
            },
            CustomAccessibilityAction(stringResource(R.string.accessibility_rotate_clockwise)) {
                runAccessibilityTransform(rotationChange = 5f)
            },
        )
    } else {
        emptyList()
    }

    return semantics {
        stateDescription = accessibilityState
        customActions = accessibilityActions
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PreviewPanel(
    engine: VideoEngine,
    playheadMs: Long,
    totalDurationMs: Long,
    isPlaying: Boolean,
    isPlaybackRequested: Boolean,
    modifier: Modifier = Modifier,
    isLooping: Boolean = false,
    aspectRatio: AspectRatio = AspectRatio.RATIO_16_9,
    canvasWidth: Int? = null,
    canvasHeight: Int? = null,
    frameRate: Int = 30,
    onTogglePlayback: () -> Unit,
    onToggleLoop: () -> Unit = {},
    onSeek: (Long) -> Unit,
    onPlayerViewReady: (PlayerView) -> Unit = {},
    selectedClipId: String? = null,
    currentTimelineClip: Clip? = null,
    nextTimelineClip: Clip? = null,
    imageOverlays: List<ImageOverlay> = emptyList(),
    textOverlays: List<TextOverlay> = emptyList(),
    onOpenMediaManager: () -> Unit = {},
    onAddMedia: () -> Unit = {},
    jumpToContentMs: Long? = null,
    onJumpToContent: (Long) -> Unit = {},
    onPreviewTransformStarted: () -> Unit = {},
    onPreviewTransformEnded: () -> Unit = {},
    onPreviewTransformChanged: (dx: Float, dy: Float, scaleChange: Float, rotationChange: Float) -> Unit = { _, _, _, _ -> },
    onTapToSegment: ((Float, Float) -> Unit)? = null,
    showScopesButton: Boolean = false,
    onToggleScopes: () -> Unit = {},
    showCompositionGuides: Boolean = false,
    onToggleCompositionGuides: () -> Unit = {},
    isFullscreenPreview: Boolean = false,
    onToggleFullscreenPreview: () -> Unit = {},
    isSplitPreviewEnabled: Boolean = false,
    onToggleSplitPreview: () -> Unit = {},
    hasActiveEffects: Boolean = false
) {
    val semanticColors = LocalDirectorXColors.current
    val canTransformPreview = selectedClipId != null && currentTimelineClip?.id == selectedClipId
    val showGapState = totalDurationMs > 0L && currentTimelineClip == null && !isPlaying
    val showGapPlaybackFrame = totalDurationMs > 0L && currentTimelineClip == null && isPlaying
    val activeImageOverlays = remember(imageOverlays, playheadMs) {
        imageOverlays.filter { overlay ->
            playheadMs >= overlay.startTimeMs && playheadMs <= overlay.endTimeMs
        }
    }
    val activeTextOverlays = remember(textOverlays, playheadMs) {
        activePreviewTextOverlays(textOverlays, playheadMs)
    }
    val previewAccessibilityModifier = Modifier.previewTransformAccessibilityModifier(
        canTransformPreview = canTransformPreview,
        positionX = currentTimelineClip?.positionX ?: 0f,
        positionY = currentTimelineClip?.positionY ?: 0f,
        scaleX = currentTimelineClip?.scaleX ?: 1f,
        scaleY = currentTimelineClip?.scaleY ?: 1f,
        rotation = currentTimelineClip?.rotation ?: 0f,
        onPreviewTransformStarted = onPreviewTransformStarted,
        onPreviewTransformEnded = onPreviewTransformEnded,
        onPreviewTransformChanged = onPreviewTransformChanged,
    )

    val frameDurationMs = remember(frameRate) {
        (1_000L / frameRate.coerceAtLeast(1)).coerceAtLeast(1L)
    }
    val desiredPreviewHdrHeadroom = Android15MediaPolicy.desiredHdrHeadroom(
        sdkInt = Build.VERSION.SDK_INT,
        hasHdrContent = currentTimelineClip?.sourceColorMetadata?.hasHdr == true,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(semanticColors.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            colors = CardDefaults.cardColors(containerColor = semanticColors.onAccent),
            border = androidx.compose.foundation.BorderStroke(1.dp, semanticColors.cardStroke.copy(alpha = 0.72f)),
            shape = RoundedCornerShape(0.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(semanticColors.onAccent)
            ) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // The project canvas ratio is authoritative for both empty and
                    // populated timelines. The empty-state card adapts inside this frame;
                    // it must not silently replace the project's aspect ratio with the pane.
                    val previewRatio = previewCanvasAspectRatio(
                        canvasWidth = canvasWidth,
                        canvasHeight = canvasHeight,
                        fallbackAspectRatio = aspectRatio.toFloat(),
                    )
                    // Fit the project canvas to the *current measured preview pane*.
                    // The helper chooses the largest ratio-preserving rectangle; the
                    // surrounding BoxWithConstraints centres it on both axes. This makes
                    // vertical timeline resizing change the visible frame whenever height
                    // is the limiting dimension, without stretching or cropping the canvas.
                    val fittedFrame = fitPreviewFrame(
                        availableWidth = maxWidth,
                        availableHeight = maxHeight,
                        aspectRatio = previewRatio,
                    )
                    val frameWidth = fittedFrame.width
                    val frameHeight = fittedFrame.height.coerceAtLeast(1.dp)

                    Box(
                        modifier = Modifier
                            .size(frameWidth, frameHeight)
                            .clip(RoundedCornerShape(Radius.xs))
                            .background(semanticColors.onAccent)
                            .then(
                                // `awaitEachGesture` lets us bracket each gesture so we can
                                // fire `onPreviewTransformEnded` when the user lifts their
                                // fingers. `detectTransformGestures` has no end hook, so
                                // previously the VM had no way to know the drag was over
                                // and had to call saveProject on every tick instead.
                                if (canTransformPreview) Modifier.pointerInput(selectedClipId) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        // Track start with a gesture-LOCAL flag so the
                                        // begin/end bracket always pairs. A shared,
                                        // selection-keyed flag could be reset mid-gesture
                                        // (selection change during the drag), making this
                                        // `finally` skip onPreviewTransformEnded() — leaving
                                        // an orphaned undo state and an unsaved edit.
                                        var startedHere = false
                                        try {
                                            do {
                                                val event = awaitPointerEvent()
                                                val canceled = event.changes.any { it.isConsumed }
                                                if (canceled) break
                                                val zoomChange = event.calculateZoom()
                                                val rotationChange = event.calculateRotation()
                                                val panChange = event.calculatePan()
                                                if (zoomChange != 1f || rotationChange != 0f ||
                                                    panChange != Offset.Zero) {
                                                    if (!startedHere) {
                                                        startedHere = true
                                                        onPreviewTransformStarted()
                                                    }
                                                    val (normalizedDx, normalizedDy) =
                                                        transformOverlayPanToNormalizedDelta(
                                                            pan = panChange,
                                                            width = size.width.toFloat(),
                                                            height = size.height.toFloat(),
                                                        )
                                                    onPreviewTransformChanged(
                                                        normalizedDx,
                                                        normalizedDy,
                                                        zoomChange,
                                                        rotationChange,
                                                    )
                                                    event.changes.forEach { it.consume() }
                                                }
                                            } while (event.changes.any { it.pressed })
                                        } finally {
                                            if (startedHere) onPreviewTransformEnded()
                                        }
                                    }
                                } else Modifier
                            )
                            .then(
                                if (onTapToSegment != null) Modifier.pointerInput(onTapToSegment) {
                                    detectTapGestures { offset ->
                                        val width = size.width.coerceAtLeast(1).toFloat()
                                        val height = size.height.coerceAtLeast(1).toFloat()
                                        onTapToSegment(
                                            (offset.x / width).coerceIn(0f, 1f),
                                            (offset.y / height).coerceIn(0f, 1f)
                                        )
                                    }
                                } else Modifier
                            )
                            .then(previewAccessibilityModifier),
                        contentAlignment = Alignment.Center
                    ) {
                        if (onTapToSegment != null) {
                            Surface(
                                modifier = Modifier.align(Alignment.TopCenter).padding(8.dp),
                                color = semanticColors.surface.copy(alpha = 0.94f),
                                contentColor = semanticColors.text,
                                shape = RoundedCornerShape(Radius.lg),
                                tonalElevation = 4.dp
                            ) {
                                Text(
                                    text = stringResource(R.string.ai_tap_segment_mode_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                        var isBuffering by remember { mutableStateOf(false) }
                        var hasPlaybackError by remember { mutableStateOf(false) }
                        // The engine replaces a player whose compositor has ended (issue #54),
                        // so the listener and the PlayerView follow the current instance.
                        val playerGeneration by engine.previewPlayerGeneration.collectAsState()
                        // A blank project has no preview composition or PlayerView. Do not
                        // allocate a CompositionPlayer (and its playback thread/codec lease)
                        // just to register a listener; the first non-empty timeline creates it.
                        val previewPlayer = remember(engine, playerGeneration, totalDurationMs > 0L) {
                            if (totalDurationMs > 0L) engine.getPlayer() else null
                        }
                        var transientDecoderFailureCount by remember(previewPlayer) { mutableIntStateOf(0) }
                        DisposableEffect(previewPlayer) {
                            // Capture the player reference once; reuse on dispose to avoid
                            // attaching/removing on different player instances if engine state changes.
                            val capturedPlayer = previewPlayer ?: return@DisposableEffect onDispose {}
                            hasPlaybackError = false
                            val listener = object : Player.Listener {
                                override fun onPlaybackStateChanged(state: Int) {
                                    isBuffering = state == Player.STATE_BUFFERING
                                    if (state == Player.STATE_READY) {
                                        hasPlaybackError = false
                                        transientDecoderFailureCount = 0
                                    }
                                }

                                override fun onPlayerError(error: PlaybackException) {
                                    isBuffering = false
                                    if (isRetryablePreviewDecoderErrorCode(error.errorCode)) {
                                        // The coordinator rebuilds the preview once. Avoid flashing
                                        // the broken-media card for that first recoverable attempt;
                                        // a second identical failure is shown as a real error.
                                        hasPlaybackError = transientDecoderFailureCount > 0
                                        transientDecoderFailureCount++
                                    } else {
                                        hasPlaybackError = !isRecoverablePreviewRuntimeFailure(error)
                                    }
                                }
                            }
                            capturedPlayer.addListener(listener)
                            onDispose {
                                try { capturedPlayer.removeListener(listener) } catch (_: Exception) { /* player released */ }
                            }
                        }

                        // Keep one PlayerView mounted for the lifetime of a non-empty preview.
                        // Removing it for a timeline gap, still image, or transient error destroys
                        // its SurfaceView while the hardware codec is active. An empty project has
                        // no decoder/surface to preserve, so do not mount Android controls there.
                        if (totalDurationMs > 0L && previewPlayer != null) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        useController = false
                                        // The outer Compose frame is already fitted to the project's
                                        // canvas ratio. Fit the decoded composition inside that frame;
                                        // never let Media3 crop/zoom its video surface when the pane resizes.
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        // PlayerView's SurfaceView can escape Compose AndroidView
                                        // clipping on Android 14+ unless this Media3 workaround
                                        // synchronizes its surface bounds with the Compose host.
                                        setEnableComposeSurfaceSyncWorkaround(true)
                                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                                        onPlayerViewReady(this)
                                    }
                                },
                                update = { playerView ->
                                    if (playerView.player !== previewPlayer) playerView.player = previewPlayer
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                        (playerView.videoSurfaceView as? SurfaceView)
                                            ?.setDesiredHdrHeadroom(desiredPreviewHdrHeadroom)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        when {
                            hasPlaybackError -> {
                                PreviewPlaybackErrorState(onOpenMediaManager = onOpenMediaManager)
                            }

                            showGapState -> {
                                PreviewGapState(
                                    nextClipStartMs = nextTimelineClip?.timelineStartMs,
                                    jumpToContentMs = jumpToContentMs,
                                    onJumpToContent = onJumpToContent
                                )
                            }

                            showGapPlaybackFrame -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(semanticColors.onAccent)
                                )
                            }

                            else -> Unit
                        }

                        if (!hasPlaybackError) {
                            activeImageOverlays.forEach { overlay ->
                                PreviewImageOverlay(
                                    overlay = overlay,
                                    frameWidth = frameWidth,
                                    frameHeight = frameHeight,
                                )
                            }
                            activeTextOverlays.forEach { overlay ->
                                PreviewTextOverlay(
                                    overlay = overlay,
                                    frameWidth = frameWidth,
                                    frameHeight = frameHeight,
                                )
                            }

                            if (showCompositionGuides && totalDurationMs > 0 && !showGapState) {
                                CompositionGuidesOverlay()
                            }

                            if (isSplitPreviewEnabled && hasActiveEffects && currentTimelineClip != null && !showGapState) {
                                SplitPreviewOverlay(
                                    engine = engine,
                                    clip = currentTimelineClip,
                                    playheadMs = playheadMs,
                                    frameWidthDp = frameWidth,
                                    frameHeightDp = frameHeight,
                                )
                            }
                        }

                        if (totalDurationMs > 0 && !showGapState) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DirectorXChromeIconButton(
                                    icon = if (isFullscreenPreview) {
                                        Icons.Default.FullscreenExit
                                    } else {
                                        Icons.Default.Fullscreen
                                    },
                                    contentDescription = stringResource(
                                        if (isFullscreenPreview) {
                                            R.string.preview_exit_fullscreen
                                        } else {
                                            R.string.preview_enter_fullscreen
                                        }
                                    ),
                                    onClick = onToggleFullscreenPreview,
                                    tint = semanticColors.subtext.copy(alpha = 0.9f),
                                    containerColor = semanticColors.background.copy(alpha = 0.72f),
                                    borderColor = semanticColors.cardStroke,
                                    shape = RoundedCornerShape(Radius.md),
                                )
                                if (showScopesButton) {
                                    DirectorXChromeIconButton(
                                        icon = Icons.Default.Insights,
                                        contentDescription = stringResource(R.string.preview_scopes),
                                        onClick = onToggleScopes,
                                        tint = semanticColors.subtext.copy(alpha = 0.9f),
                                        containerColor = semanticColors.background.copy(alpha = 0.72f),
                                        borderColor = semanticColors.cardStroke,
                                        shape = RoundedCornerShape(Radius.md)
                                    )
                                }
                                DirectorXChromeIconButton(
                                    icon = Icons.Default.GridOn,
                                    contentDescription = stringResource(R.string.preview_composition_guides),
                                    onClick = onToggleCompositionGuides,
                                    tint = if (showCompositionGuides) semanticColors.accent else semanticColors.subtext.copy(alpha = 0.9f),
                                    containerColor = if (showCompositionGuides) semanticColors.accent.copy(alpha = 0.22f) else semanticColors.background.copy(alpha = 0.72f),
                                    borderColor = if (showCompositionGuides) semanticColors.accent.copy(alpha = 0.6f) else semanticColors.cardStroke,
                                    shape = RoundedCornerShape(Radius.md),
                                )
                                if (hasActiveEffects) {
                                    DirectorXChromeIconButton(
                                        icon = Icons.Default.Compare,
                                        contentDescription = stringResource(R.string.preview_compare),
                                        onClick = onToggleSplitPreview,
                                        tint = if (isSplitPreviewEnabled) semanticColors.accentSecondary else semanticColors.subtext.copy(alpha = 0.9f),
                                        containerColor = if (isSplitPreviewEnabled) semanticColors.accentSecondary.copy(alpha = 0.3f) else semanticColors.background.copy(alpha = 0.72f),
                                        borderColor = if (isSplitPreviewEnabled) semanticColors.accentSecondary.copy(alpha = 0.6f) else semanticColors.cardStroke,
                                        shape = RoundedCornerShape(Radius.md),
                                    )
                                }
                            }
                        }

                        if (isBuffering && isPlaybackRequested && totalDurationMs > 0 && !showGapState) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(36.dp),
                                color = semanticColors.accent,
                                strokeWidth = 3.dp
                            )
                        }

                        if (totalDurationMs > 0L && !showGapState) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp),
                                color = semanticColors.background.copy(alpha = 0.82f),
                                shape = RoundedCornerShape(Radius.sm),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    semanticColors.cardStroke.copy(alpha = 0.82f),
                                ),
                            ) {
                                Text(
                                    text = "${formatTimecode(playheadMs)} / ${formatTimecode(totalDurationMs)}",
                                    color = semanticColors.text,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                )
                            }
                        }

                        if (!isPlaying && totalDurationMs == 0L) {
                            Card(
                                modifier = Modifier
                                    .widthIn(max = 360.dp)
                                    .fillMaxWidth(0.94f),
                                colors = CardDefaults.cardColors(containerColor = semanticColors.panel.copy(alpha = 0.92f)),
                                border = androidx.compose.foundation.BorderStroke(1.dp, semanticColors.cardStroke.copy(alpha = 0.9f)),
                                shape = RoundedCornerShape(Radius.xl)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Surface(
                                        color = semanticColors.accent.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(Radius.md),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, semanticColors.accent.copy(alpha = 0.22f))
                                    ) {
                                        Icon(
                                            Icons.Default.VideoLibrary,
                                            contentDescription = stringResource(R.string.cd_preview_empty),
                                            tint = semanticColors.accent,
                                            modifier = Modifier
                                                .padding(6.dp)
                                                .size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        stringResource(R.string.editor_empty_title),
                                        color = semanticColors.text,
                                        style = MaterialTheme.typography.labelLarge,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        stringResource(R.string.editor_empty_body),
                                        color = semanticColors.subtext,
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    DirectorXPrimaryButton(
                                        text = stringResource(R.string.editor_add_media),
                                        onClick = onAddMedia,
                                        icon = Icons.Default.Add,
                                        compact = false,
                                        // The button's internal clickable node must be large enough; an outer
                                        // height modifier alone does not enlarge Material's action semantics.
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 24.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .requiredHeight(72.dp)
                                            .testTag(DirectorXTestTags.EDITOR_EMPTY_ADD_MEDIA)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = semanticColors.cardStroke.copy(alpha = 0.72f))

        Surface(
            color = semanticColors.background,
            shape = RoundedCornerShape(0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compactControls = maxWidth < 360.dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (compactControls) 0.dp else 8.dp, vertical = 4.dp)
                        // Apply the minimum after padding so the full 48dp target
                        // remains inside the preview transport row at large text scales.
                        .requiredHeight(72.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val loopContentDescription = stringResource(
                        if (isLooping) R.string.preview_disable_loop else R.string.preview_enable_loop
                    )
                    // Make the full reserved slot the actual clickable semantics node.
                    // Wrapping a smaller clickable child in a larger Box does not enlarge
                    // the accessibility hit target reported by Android's validator.
                    Box(
                        modifier = Modifier
                            .requiredSize(width = 64.dp, height = 72.dp)
                            .clickable(
                                role = androidx.compose.ui.semantics.Role.Button,
                                onClick = onToggleLoop,
                            )
                            .semantics {
                                contentDescription = loopContentDescription
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            modifier = Modifier.size(TouchTarget.minimum),
                            color = if (isLooping) {
                                semanticColors.accent.copy(alpha = 0.14f)
                            } else {
                                Color.Transparent
                            },
                            shape = RoundedCornerShape(Radius.sm),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                Color.Transparent,
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Repeat,
                                    contentDescription = null,
                                    tint = if (isLooping) semanticColors.accent else semanticColors.subtext,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                    if (!compactControls) Spacer(modifier = Modifier.weight(1f))
                DirectorXChromeIconButton(
                    icon = Icons.Default.SkipPrevious,
                    contentDescription = stringResource(R.string.preview_previous_frame),
                    onClick = { onSeek((playheadMs - frameDurationMs).coerceAtLeast(0L)) },
                    tint = semanticColors.text,
                    containerColor = Color.Transparent,
                    borderColor = Color.Transparent,
                    shape = RoundedCornerShape(Radius.sm),
                    size = TouchTarget.minimum,
                    iconSize = 20.dp,
                )
                DirectorXChromeIconButton(
                    icon = if (isPlaybackRequested) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaybackRequested) {
                        stringResource(R.string.preview_pause)
                    } else {
                        stringResource(R.string.preview_play)
                    },
                    onClick = onTogglePlayback,
                    tint = semanticColors.onAccent,
                    containerColor = semanticColors.accent,
                    borderColor = semanticColors.accent.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(Radius.sm),
                    size = TouchTarget.minimum,
                    iconSize = 22.dp,
                )
                DirectorXChromeIconButton(
                    icon = Icons.Default.SkipNext,
                    contentDescription = stringResource(R.string.preview_next_frame),
                    onClick = { onSeek((playheadMs + frameDurationMs).coerceAtMost(totalDurationMs)) },
                    tint = semanticColors.text,
                    containerColor = Color.Transparent,
                    borderColor = Color.Transparent,
                    shape = RoundedCornerShape(Radius.sm),
                    size = TouchTarget.minimum,
                    iconSize = 20.dp,
                )
                    if (!compactControls) {
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "${formatTimecode(playheadMs)} / ${formatTimecode(totalDurationMs)}",
                            color = semanticColors.subtext,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.PreviewImageOverlay(
    overlay: ImageOverlay,
    frameWidth: androidx.compose.ui.unit.Dp,
    frameHeight: androidx.compose.ui.unit.Dp,
) {
    val semanticColors = LocalDirectorXColors.current
    val safeScale = overlay.scale.takeIf { it.isFinite() }?.coerceIn(0.01f, 2f) ?: 0.3f
    val width = frameWidth * safeScale
    val density = LocalDensity.current
    val frameWidthPx = with(density) { frameWidth.toPx() }
    val frameHeightPx = with(density) { frameHeight.toPx() }
    SubcomposeAsyncImage(
        model = overlay.sourceUri,
        contentDescription = stringResource(R.string.cd_preview_image_overlay),
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .align(Alignment.Center)
            .width(width)
            .heightIn(max = frameHeight)
            .graphicsLayer {
                translationX = overlay.positionX.takeIf { it.isFinite() }?.coerceIn(-5f, 5f)
                    ?.let { it * frameWidthPx / 2f } ?: 0f
                translationY = overlay.positionY.takeIf { it.isFinite() }?.coerceIn(-5f, 5f)
                    ?.let { it * frameHeightPx / 2f } ?: 0f
                rotationZ = overlay.rotation.takeIf { it.isFinite() } ?: 0f
                alpha = overlay.opacity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            },
        loading = {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = semanticColors.accentTertiary,
                    strokeWidth = 2.dp,
                )
            }
        },
        error = {
            Surface(
                color = semanticColors.background.copy(alpha = 0.72f),
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, semanticColors.cardStroke),
            ) {
                Icon(
                    Icons.Default.BrokenImage,
                    contentDescription = stringResource(R.string.cd_preview_image_overlay_missing),
                    tint = semanticColors.accentTertiary,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp),
                )
            }
        },
    )
}

@Composable
private fun PreviewGapState(
    nextClipStartMs: Long?,
    jumpToContentMs: Long?,
    onJumpToContent: (Long) -> Unit
) {
    val semanticColors = LocalDirectorXColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = semanticColors.panel.copy(alpha = 0.9f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, semanticColors.cardStroke.copy(alpha = 0.9f)),
        shape = RoundedCornerShape(Radius.xl)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                color = semanticColors.accentTertiary.copy(alpha = 0.14f),
                shape = CircleShape,
                border = androidx.compose.foundation.BorderStroke(1.dp, semanticColors.accentTertiary.copy(alpha = 0.22f))
            ) {
                Icon(
                    Icons.Default.Timeline,
                    contentDescription = stringResource(R.string.preview_gap_title),
                    tint = semanticColors.accentTertiary,
                    modifier = Modifier
                        .padding(16.dp)
                        .size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.preview_gap_title),
                color = semanticColors.text,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (nextClipStartMs != null) {
                    stringResource(R.string.preview_resume_at, formatTimecode(nextClipStartMs))
                } else {
                    stringResource(R.string.preview_gap_body)
                },
                color = semanticColors.subtext,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            if (jumpToContentMs != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { onJumpToContent(jumpToContentMs) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semanticColors.accentTertiary,
                        contentColor = semanticColors.background
                    ),
                    shape = RoundedCornerShape(Radius.xl)
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.preview_jump_to_content))
                }
            }
        }
    }
}

@Composable
private fun PreviewUnavailableState() {
    val semanticColors = LocalDirectorXColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = semanticColors.panel.copy(alpha = 0.9f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, semanticColors.cardStroke.copy(alpha = 0.9f)),
        shape = RoundedCornerShape(Radius.xl)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                color = semanticColors.accentTertiary.copy(alpha = 0.14f),
                shape = CircleShape,
                border = androidx.compose.foundation.BorderStroke(1.dp, semanticColors.accentTertiary.copy(alpha = 0.22f))
            ) {
                Icon(
                    Icons.Default.BrokenImage,
                    contentDescription = stringResource(R.string.preview_unavailable_title),
                    tint = semanticColors.accentTertiary,
                    modifier = Modifier
                        .padding(16.dp)
                        .size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.preview_unavailable_title),
                color = semanticColors.text,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.preview_unavailable_body),
                color = semanticColors.subtext,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PreviewPlaybackErrorState(onOpenMediaManager: () -> Unit) {
    val semanticColors = LocalDirectorXColors.current
    Card(
        modifier = Modifier.padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = semanticColors.panel.copy(alpha = 0.96f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, semanticColors.danger.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(Radius.xl),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                Icons.Default.BrokenImage,
                contentDescription = null,
                tint = semanticColors.danger,
                modifier = Modifier.size(26.dp),
            )
            Text(
                text = stringResource(R.string.preview_playback_error_title),
                color = semanticColors.text,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.preview_playback_error_body),
                color = semanticColors.subtext,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onOpenMediaManager,
                colors = ButtonDefaults.buttonColors(
                    containerColor = semanticColors.accent,
                    contentColor = semanticColors.background,
                ),
                shape = RoundedCornerShape(Radius.xl),
            ) {
                Text(stringResource(R.string.preview_open_media_manager))
            }
        }
    }
}

fun formatTimecode(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}

internal fun activePreviewTextOverlays(overlays: List<TextOverlay>, playheadMs: Long): List<TextOverlay> {
    return overlays.filter { overlay ->
        playheadMs >= overlay.startTimeMs && playheadMs < overlay.endTimeMs
    }
}

@Composable
private fun BoxScope.PreviewTextOverlay(
    overlay: TextOverlay,
    frameWidth: androidx.compose.ui.unit.Dp,
    frameHeight: androidx.compose.ui.unit.Dp,
) {
    val density = LocalDensity.current
    val frameWidthPx = with(density) { frameWidth.toPx() }
    val frameHeightPx = with(density) { frameHeight.toPx() }
    val previewFontSize = (overlay.fontSize * frameHeight.value / 1_080f)
        .coerceIn(10f, 72f)
    val horizontal = (overlay.positionX.coerceIn(0f, 1f) - 0.5f) * frameWidthPx
    val vertical = (overlay.positionY.coerceIn(0f, 1f) - 0.5f) * frameHeightPx
    val fontFamily = when (overlay.fontFamily.lowercase()) {
        "serif" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        "cursive" -> FontFamily.Cursive
        else -> FontFamily.SansSerif
    }
    val textAlign = when (overlay.alignment) {
        TextAlignment.LEFT -> TextAlign.Left
        TextAlignment.RIGHT -> TextAlign.Right
        TextAlignment.CENTER -> TextAlign.Center
    }

    Text(
        text = overlay.text,
        color = Color(overlay.color),
        textAlign = textAlign,
        fontFamily = fontFamily,
        fontWeight = if (overlay.bold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (overlay.italic) FontStyle.Italic else FontStyle.Normal,
        fontSize = previewFontSize.sp,
        letterSpacing = (overlay.letterSpacing * previewFontSize / 48f).sp,
        lineHeight = (previewFontSize * overlay.lineHeight.coerceIn(0.8f, 3f)).sp,
        style = TextStyle(
            shadow = Shadow(
                color = Color(overlay.shadowColor),
                offset = Offset(overlay.shadowOffsetX, overlay.shadowOffsetY),
                blurRadius = overlay.shadowBlur.coerceAtLeast(0f),
            ),
            textDecoration = TextDecoration.None,
        ),
        modifier = Modifier
            .align(Alignment.Center)
            .graphicsLayer {
                translationX = horizontal
                translationY = vertical
                rotationZ = overlay.rotation
                scaleX = overlay.scaleX.coerceAtLeast(0.01f)
                scaleY = overlay.scaleY.coerceAtLeast(0.01f)
            }
            .background(Color(overlay.backgroundColor), RoundedCornerShape(Radius.xs))
            .padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

fun formatTimestamp(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    val millis = (ms % 1000) / 10

    return if (hours > 0) {
        "%d:%02d:%02d.%02d".format(hours, minutes, seconds, millis)
    } else {
        "%02d:%02d.%02d".format(minutes, seconds, millis)
    }
}

@Composable
private fun CompositionGuidesOverlay() {
    val semanticColors = LocalDirectorXColors.current
    val guideColor = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.3f)
    val safeZoneColor = semanticColors.warning.copy(alpha = 0.25f)
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Rule of thirds
        val thirdX1 = w / 3f
        val thirdX2 = w * 2f / 3f
        val thirdY1 = h / 3f
        val thirdY2 = h * 2f / 3f
        drawLine(guideColor, Offset(thirdX1, 0f), Offset(thirdX1, h), strokeWidth = 1f)
        drawLine(guideColor, Offset(thirdX2, 0f), Offset(thirdX2, h), strokeWidth = 1f)
        drawLine(guideColor, Offset(0f, thirdY1), Offset(w, thirdY1), strokeWidth = 1f)
        drawLine(guideColor, Offset(0f, thirdY2), Offset(w, thirdY2), strokeWidth = 1f)

        // Title safe zone (80% inner area)
        val titleInset = 0.1f
        drawRect(
            safeZoneColor,
            topLeft = Offset(w * titleInset, h * titleInset),
            size = androidx.compose.ui.geometry.Size(w * (1 - 2 * titleInset), h * (1 - 2 * titleInset)),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f)
        )

        // Action safe zone (90% inner area)
        val actionInset = 0.05f
        drawRect(
            guideColor.copy(alpha = 0.15f),
            topLeft = Offset(w * actionInset, h * actionInset),
            size = androidx.compose.ui.geometry.Size(w * (1 - 2 * actionInset), h * (1 - 2 * actionInset)),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f)
        )

        // Center crosshair
        val cx = w / 2f
        val cy = h / 2f
        val crossSize = minOf(w, h) * 0.02f
        drawLine(guideColor, Offset(cx - crossSize, cy), Offset(cx + crossSize, cy), strokeWidth = 1f)
        drawLine(guideColor, Offset(cx, cy - crossSize), Offset(cx, cy + crossSize), strokeWidth = 1f)
    }
}

@Composable
private fun BoxScope.SplitPreviewOverlay(
    engine: VideoEngine,
    clip: Clip,
    playheadMs: Long,
    frameWidthDp: androidx.compose.ui.unit.Dp,
    frameHeightDp: androidx.compose.ui.unit.Dp,
) {
    val semanticColors = LocalDirectorXColors.current
    val density = LocalDensity.current
    val frameWidthPx = with(density) { frameWidthDp.toPx() }
    val frameHeightPx = with(density) { frameHeightDp.toPx() }

    var wipePosition by remember { mutableFloatStateOf(0.5f) }
    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val sourceUri = clip.sourceUri
    val timelineOffsetMs = (playheadMs - clip.timelineStartMs)
        .coerceIn(0L, clip.durationMs.coerceAtLeast(0L))
    val sourceTimeUs = clip.timelineOffsetToSourceMs(timelineOffsetMs) * 1000L

    LaunchedEffect(sourceUri, sourceTimeUs / 100_000) {
        originalBitmap = withContext(Dispatchers.IO) {
            engine.extractThumbnail(
                sourceUri,
                sourceTimeUs,
                frameWidthPx.toInt().coerceAtLeast(64),
                frameHeightPx.toInt().coerceAtLeast(36)
            )
        }
    }

    val bmp = originalBitmap
    if (bmp != null && !bmp.isRecycled) {
        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        wipePosition = (change.position.x / size.width).coerceIn(0.05f, 0.95f)
                    }
                }
        ) {
            val wipeX = size.width * wipePosition
            clipRect(right = wipeX) {
                drawImage(
                    imageBitmap,
                    srcSize = IntSize(bmp.width, bmp.height),
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                )
            }

            drawLine(
                color = semanticColors.text,
                start = Offset(wipeX, 0f),
                end = Offset(wipeX, size.height),
                strokeWidth = 3f
            )

            val handleRadius = 10f
            drawCircle(
                color = semanticColors.text,
                radius = handleRadius,
                center = Offset(wipeX, size.height / 2f)
            )
            drawCircle(
                color = semanticColors.onAccent,
                radius = handleRadius - 3f,
                center = Offset(wipeX, size.height / 2f)
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                color = semanticColors.background.copy(alpha = 0.72f),
                shape = RoundedCornerShape(6.dp),
            ) {
                Text(
                    stringResource(R.string.preview_compare_original),
                    color = semanticColors.accentSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Surface(
                color = semanticColors.background.copy(alpha = 0.72f),
                shape = RoundedCornerShape(6.dp),
            ) {
                Text(
                    stringResource(R.string.preview_compare_edited),
                    color = semanticColors.accentTertiary,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Slider(
            value = wipePosition,
            onValueChange = { wipePosition = it.coerceIn(0.05f, 0.95f) },
            valueRange = 0.05f..0.95f,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 48.dp, vertical = 0.dp)
                .height(24.dp),
            colors = SliderDefaults.colors(
                thumbColor = semanticColors.text,
                activeTrackColor = semanticColors.accentSecondary.copy(alpha = 0.5f),
                inactiveTrackColor = semanticColors.accentTertiary.copy(alpha = 0.5f)
            )
        )
    }
}
