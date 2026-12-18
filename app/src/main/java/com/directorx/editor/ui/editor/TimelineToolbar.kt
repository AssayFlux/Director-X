package com.directorx.editor.ui.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.directorx.editor.R
import com.directorx.editor.model.TimelineRange
import com.directorx.editor.ui.DirectorXTestTags
import com.directorx.editor.ui.theme.TouchTarget

internal const val TIMELINE_TOOLBAR_MIN_ZOOM = 0.01f
internal const val TIMELINE_TOOLBAR_MAX_ZOOM = 10f

internal object TimelineToolbarPolicy {
    fun clampZoom(zoomLevel: Float): Float =
        if (zoomLevel.isFinite()) {
            zoomLevel.coerceIn(TIMELINE_TOOLBAR_MIN_ZOOM, TIMELINE_TOOLBAR_MAX_ZOOM)
        } else {
            TIMELINE_TOOLBAR_MIN_ZOOM
        }

    fun zoomOut(zoomLevel: Float): Float =
        clampZoom(clampZoom(zoomLevel) * 0.75f)

    fun zoomIn(zoomLevel: Float): Float =
        clampZoom(clampZoom(zoomLevel) * 1.33f)
}

@Composable
internal fun TimelineToolbarControls(
    compact: Boolean,
    zoomLevel: Float,
    fitZoomLevel: Float,
    canSplitAtPlayhead: Boolean,
    selectedClipId: String?,
    selectedTimelineRange: TimelineRange?,
    isRangeSelectionMode: Boolean,
    isTimelineResizeLocked: Boolean,
    onToggleTimelineResizeLock: () -> Unit,
    onZoomChanged: (Float) -> Unit,
    onScrollChanged: (Long) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onDeleteSelectedClip: () -> Unit,
    onBeginRangeSelection: () -> Unit,
    onCancelRangeSelection: () -> Unit,
    onMuteTimelineRange: () -> Unit,
    onAddMarker: () -> Unit,
    onCollapseAllTracks: () -> Unit,
    onExpandAllTracks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var moreMenuExpanded by remember { mutableStateOf(false) }
    Row(
        // Keep the action hit regions fully visible even when the timeline is
        // measured inside a short compact-editor constraint.
        modifier = modifier
            // A horizontal-scroll viewport narrower than one 48dp action clips
            // the clickable semantics node even though each button is sized 48dp.
            .requiredWidthIn(min = TouchTarget.minimum)
            // Reserve enough vertical room in the parent as well as the icon hitboxes.
            // Some API 35 accessibility snapshots clipped these actions to the 18dp
            // label-height portion of the timeline header row.
            .requiredHeight(56.dp)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimelineToolbarButton(
            icon = Icons.Default.Remove,
            contentDescription = stringResource(R.string.cd_zoom_out),
            compact = compact,
            onClick = { onZoomChanged(TimelineToolbarPolicy.zoomOut(zoomLevel)) },
        )
        TimelineToolbarButton(
            icon = Icons.Default.FitScreen,
            contentDescription = stringResource(R.string.cd_fit_timeline),
            compact = compact,
            onClick = {
                onZoomChanged(fitZoomLevel)
                onScrollChanged(0L)
            },
        )
        TimelineToolbarButton(
            icon = Icons.Default.Add,
            contentDescription = stringResource(R.string.cd_zoom_in),
            compact = compact,
            onClick = { onZoomChanged(TimelineToolbarPolicy.zoomIn(zoomLevel)) },
        )
        if (!compact) {
            TimelineToolbarButton(
                icon = Icons.Default.SelectAll,
                contentDescription = stringResource(
                    if (isRangeSelectionMode) {
                        R.string.timeline_cancel_range_selection
                    } else {
                        R.string.timeline_select_range
                    },
                ),
                compact = compact,
                highlight = isRangeSelectionMode,
                onClick = if (isRangeSelectionMode) onCancelRangeSelection else onBeginRangeSelection,
            )
            if (selectedTimelineRange != null) {
                TimelineToolbarButton(
                    icon = Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = stringResource(R.string.timeline_mute_range),
                    compact = compact,
                    highlight = true,
                    onClick = onMuteTimelineRange,
                )
            }
        }
        TimelineToolbarButton(
            icon = Icons.Default.ContentCut,
            contentDescription = stringResource(R.string.cd_split_at_playhead),
            compact = compact,
            highlight = true,
            enabled = canSplitAtPlayhead,
            testTag = DirectorXTestTags.TIMELINE_SPLIT,
            onClick = onSplitAtPlayhead,
        )
        if (selectedClipId != null) {
            TimelineToolbarButton(
                icon = Icons.Default.Delete,
                contentDescription = stringResource(R.string.timeline_clip_action_delete),
                compact = compact,
                highlight = true,
                destructive = true,
                testTag = DirectorXTestTags.TIMELINE_DELETE,
                onClick = onDeleteSelectedClip,
            )
        }
        TimelineToolbarButton(
            icon = Icons.Default.MoreHoriz,
            contentDescription = stringResource(R.string.timeline_more_actions),
            compact = compact,
            onClick = { moreMenuExpanded = true },
        )
        TimelineToolbarOverflowMenu(
            expanded = moreMenuExpanded,
            compact = compact,
            isRangeSelectionMode = isRangeSelectionMode,
            hasSelectedRange = selectedTimelineRange != null,
            isTimelineResizeLocked = isTimelineResizeLocked,
            onToggleTimelineResizeLock = onToggleTimelineResizeLock,
            onDismiss = { moreMenuExpanded = false },
            onBeginRangeSelection = onBeginRangeSelection,
            onCancelRangeSelection = onCancelRangeSelection,
            onMuteTimelineRange = onMuteTimelineRange,
            onAddMarker = onAddMarker,
            onCollapseAllTracks = onCollapseAllTracks,
            onExpandAllTracks = onExpandAllTracks,
        )
    }
}
