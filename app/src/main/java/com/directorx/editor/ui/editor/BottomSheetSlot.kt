package com.directorx.editor.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.animation.core.tween
import com.directorx.editor.ui.theme.Motion

val LocalEditorSheetHeightFraction = compositionLocalOf<MutableFloatState?> { null }

@Composable
fun BottomSheetSlot(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = tween(Motion.DurationMedium, easing = Motion.DecelerateEasing),
            initialOffsetY = { it / 3 }
        ) + fadeIn(
            animationSpec = tween(Motion.DurationStandard, easing = Motion.DecelerateEasing)
        ),
        exit = slideOutVertically(
            animationSpec = tween(Motion.DurationFast, easing = Motion.AccelerateEasing),
            targetOffsetY = { it / 4 }
        ) + fadeOut(
            animationSpec = tween(Motion.DurationFast, easing = Motion.AccelerateEasing)
        ),
        modifier = modifier
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            val availableHeightDp = maxHeight.value.toInt().coerceAtLeast(1)
            val localHeightFraction = rememberSaveable {
                mutableFloatStateOf(EditorPanelBoundaryPolicy.INITIAL_HEIGHT_FRACTION)
            }
            val heightFractionState = LocalEditorSheetHeightFraction.current ?: localHeightFraction
            val sheetHeightDp = EditorPanelBoundaryPolicy.heightDp(
                availableHeightDp = availableHeightDp,
                heightFraction = heightFractionState.floatValue,
            )
            val density = LocalDensity.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = sheetHeightDp.dp)
                    .clipToBounds()
                    .testTag("editor-bottom-sheet-boundary")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(EditorPanelBoundaryPolicy.RESIZE_HANDLE_HEIGHT_DP.dp)
                        .pointerInput(availableHeightDp) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val dragDp = with(density) { dragAmount.y.toDp().value }
                                heightFractionState.floatValue = EditorPanelBoundaryPolicy.clampFraction(
                                    heightFractionState.floatValue - dragDp / availableHeightDp,
                                )
                            }
                        }
                        .semantics {
                            contentDescription = "Resize editor options panel"
                            stateDescription = "Panel height ${sheetHeightDp}dp"
                        }
                        .testTag("editor-bottom-sheet-resize-handle"),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 40.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(
                            max = (sheetHeightDp - EditorPanelBoundaryPolicy.RESIZE_HANDLE_HEIGHT_DP)
                                .coerceAtLeast(1).dp,
                        )
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun SidePanelSlot(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(
            animationSpec = tween(Motion.DurationMedium, easing = Motion.DecelerateEasing),
            initialOffsetX = { it / 3 }
        ) + fadeIn(
            animationSpec = tween(Motion.DurationStandard, easing = Motion.DecelerateEasing)
        ),
        exit = slideOutHorizontally(
            animationSpec = tween(Motion.DurationFast, easing = Motion.AccelerateEasing),
            targetOffsetX = { it / 4 }
        ) + fadeOut(
            animationSpec = tween(Motion.DurationFast, easing = Motion.AccelerateEasing)
        ),
        modifier = modifier
    ) {
        content()
    }
}
