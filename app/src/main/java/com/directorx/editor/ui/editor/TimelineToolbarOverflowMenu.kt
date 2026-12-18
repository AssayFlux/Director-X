package com.directorx.editor.ui.editor

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import com.directorx.editor.R

/**
 * Owns the secondary timeline actions independently from the primary toolbar row.
 * Keeping the compact-only range actions here avoids growing the main toolbar owner.
 */
@Composable
internal fun TimelineToolbarOverflowMenu(
    expanded: Boolean,
    compact: Boolean,
    isRangeSelectionMode: Boolean,
    hasSelectedRange: Boolean,
    isTimelineResizeLocked: Boolean,
    onToggleTimelineResizeLock: () -> Unit,
    onDismiss: () -> Unit,
    onBeginRangeSelection: () -> Unit,
    onCancelRangeSelection: () -> Unit,
    onMuteTimelineRange: () -> Unit,
    onAddMarker: () -> Unit,
    onCollapseAllTracks: () -> Unit,
    onExpandAllTracks: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        if (compact) {
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (isRangeSelectionMode) {
                                R.string.timeline_cancel_range_selection
                            } else {
                                R.string.timeline_select_range
                            },
                        ),
                    )
                },
                leadingIcon = { Icon(Icons.Default.SelectAll, contentDescription = null) },
                onClick = {
                    onDismiss()
                    if (isRangeSelectionMode) onCancelRangeSelection() else onBeginRangeSelection()
                },
            )
            if (hasSelectedRange) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.timeline_mute_range)) },
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null)
                    },
                    onClick = {
                        onDismiss()
                        onMuteTimelineRange()
                    },
                )
            }
        }
        DropdownMenuItem(
            text = { Text(if (isTimelineResizeLocked) "Unlock timeline resizing" else "Lock timeline resizing") },
            leadingIcon = {
                Icon(
                    if (isTimelineResizeLocked) Icons.Default.LockOpen else Icons.Default.Lock,
                    contentDescription = null,
                )
            },
            modifier = androidx.compose.ui.Modifier.testTag("timeline-resize-lock"),
            onClick = {
                onDismiss()
                onToggleTimelineResizeLock()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.cd_add_marker)) },
            leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null) },
            onClick = {
                onDismiss()
                onAddMarker()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.collapse_all_tracks)) },
            leadingIcon = { Icon(Icons.Default.UnfoldLess, contentDescription = null) },
            onClick = {
                onDismiss()
                onCollapseAllTracks()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.expand_all_tracks)) },
            leadingIcon = { Icon(Icons.Default.UnfoldMore, contentDescription = null) },
            onClick = {
                onDismiss()
                onExpandAllTracks()
            },
        )
    }
}
