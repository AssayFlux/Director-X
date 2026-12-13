package com.directorx.editor.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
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
import androidx.compose.animation.core.tween
import com.directorx.editor.ui.theme.Motion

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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = EditorPanelBoundaryPolicy.maxHeightDp(maxHeight.value.toInt()).dp)
                    .clipToBounds()
                    .testTag("editor-bottom-sheet-boundary")
            ) {
                content()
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
