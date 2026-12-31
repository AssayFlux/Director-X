package com.directorx.editor.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.directorx.editor.model.Clip
import com.directorx.editor.model.Track
import com.directorx.editor.model.TrackType
import kotlin.math.roundToInt

private data class OrganiseTile(val track: Track, val clip: Clip, val label: String)

internal fun organiseMediaKind(track: Track, clip: Clip, mimeType: String? = null): String? {
    if (track.type == TrackType.AUDIO) return "A"
    val path = clip.sourceUri.lastPathSegment.orEmpty().substringBefore("?").lowercase()
    val extension = path.substringAfterLast(".", "")
    return when {
        mimeType?.startsWith("video/") == true -> "V"
        mimeType?.startsWith("audio/") == true -> "A"
        mimeType?.startsWith("image/") == true -> "I"
        extension in setOf("mp4", "mkv", "mov", "webm", "3gp", "m4v") -> "V"
        extension in setOf("mp3", "m4a", "aac", "wav", "ogg", "flac") -> "A"
        extension in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "avif") -> "I"
        track.type == TrackType.VIDEO -> "V"
        else -> null
    }
}

@Composable
internal fun ClipOrganisePanel(
    tracks: List<Track>,
    selectedClipId: String?,
    onSelectClip: (Track, Clip) -> Unit,
    onAuditionClip: (Track, Clip) -> Unit,
    onMoveClip: (Clip, Track) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var collapsed by remember { mutableStateOf(false) }
    var draggedClipId by remember { mutableStateOf<String?>(null) }
    var dragPositionInRoot by remember { mutableStateOf<Offset?>(null) }
    val tileBounds = remember { mutableStateMapOf<String, Rect>() }
    val targetTrackBounds = remember { mutableStateMapOf<String, Rect>() }
    val context = LocalContext.current
    val tiles = remember(tracks, context) {
        val entries = tracks.sortedBy { it.index }.flatMap { track ->
            track.clips.mapNotNull { clip ->
                val mimeType = runCatching { context.contentResolver.getType(clip.sourceUri) }.getOrNull()
                organiseMediaKind(track, clip, mimeType)?.let { kind -> Triple(track, clip, kind) }
            }
        }
        val kindTracks = entries.map { it.first to it.third }.distinctBy { it.first.id to it.second }
            .groupBy({ it.second }, { it.first })
            .mapValues { (_, values) -> values.distinctBy { it.id }.sortedBy { it.index } }
        val trackNumbers = entries.map { (track, _, kind) ->
            (track.id to kind) to ((kindTracks[kind]?.indexOfFirst { it.id == track.id } ?: 0) + 1)
        }.toMap()
        val sourceIds = entries.associate { (_, clip, _) -> clip.id to (clip.organisationSourceId ?: clip.id) }
        val sourceOrder = entries.groupBy { sourceIds.getValue(it.second.id) }
            .mapValues { (_, group) -> group.minOf { it.second.timelineStartMs } }
            .entries.sortedBy { it.value }.mapIndexed { index, entry -> entry.key to (index + 1) }.toMap()
        val segmentOrder = entries.groupBy { sourceIds.getValue(it.second.id) }.flatMap { (_, group) ->
            group.sortedWith(compareBy<Triple<Track, Clip, String>> { it.second.trimStartMs }
                .thenBy { it.second.timelineStartMs }.thenBy { it.second.id })
                .mapIndexed { index, item -> item.second.id to (index + 1) }
        }.toMap()
        entries.map { (track, clip, kind) ->
            val trackNumber = trackNumbers.getValue(track.id to kind)
            val prefix = kind
            val sourceNumber = sourceOrder.getValue(sourceIds.getValue(clip.id))
            OrganiseTile(track, clip, "$prefix$trackNumber/$sourceNumber.${segmentOrder.getValue(clip.id)}")
        }
    }
    Card(
        modifier = modifier.offset { IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt()) }
            .widthIn(max = 360.dp).fillMaxWidth(0.92f),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().pointerInput(Unit) {
                    detectDragGestures { change, amount ->
                        change.consume()
                        dragOffset = Offset(dragOffset.x + amount.x, dragOffset.y + amount.y)
                    }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Organise", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("${tiles.size} clips", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                IconButton(onClick = { collapsed = !collapsed }, modifier = Modifier.size(36.dp)) {
                    Icon(if (collapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess, contentDescription = if (collapsed) "Expand organiser" else "Minimise organiser")
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close organiser")
                }
            }
            if (!collapsed && tiles.isEmpty()) {
                Text("No video, audio or image clips on the timeline.", style = MaterialTheme.typography.bodySmall)
            } else if (!collapsed) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(tiles, key = { it.clip.id }) { tile ->
                        var moveMenuOpen by remember(tile.clip.id) { mutableStateOf(false) }
                        Surface(
                            modifier = Modifier.width(76.dp).height(74.dp).onGloballyPositioned { tileBounds[tile.clip.id] = it.boundsInRoot() }.pointerInput(tile.clip.id) { detectDragGesturesAfterLongPress(onDragStart = { draggedClipId = tile.clip.id }, onDrag = { change, _ -> change.consume(); dragPositionInRoot = tileBounds[tile.clip.id]?.let { bounds -> Offset(bounds.left + change.position.x, bounds.top + change.position.y) } }, onDragEnd = { val point = dragPositionInRoot; val target = point?.let { p -> tracks.firstOrNull { it.id != tile.track.id && targetTrackBounds[it.id]?.contains(p) == true } }; if (target != null) onMoveClip(tile.clip, target); draggedClipId = null; dragPositionInRoot = null }, onDragCancel = { draggedClipId = null; dragPositionInRoot = null }) }.pointerInput(tile.clip.id) { detectTapGestures(onLongPress = { moveMenuOpen = true }) }.clickable { onSelectClip(tile.track, tile.clip) },
                            shape = RoundedCornerShape(10.dp),
                            color = when { tile.clip.id == draggedClipId -> MaterialTheme.colorScheme.tertiaryContainer; tile.clip.id == selectedClipId -> MaterialTheme.colorScheme.primaryContainer; else -> MaterialTheme.colorScheme.surfaceVariant },
                            tonalElevation = 2.dp,
                        ) {
                            Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(tile.label, style = MaterialTheme.typography.labelMedium)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { onAuditionClip(tile.track, tile.clip) }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Preview or play ${tile.label}")
                                    }
                                    Box {
                                        TextButton(onClick = { moveMenuOpen = true }, contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)) {
                                            Text("Move", style = MaterialTheme.typography.labelSmall)
                                        }
                                        DropdownMenu(expanded = moveMenuOpen, onDismissRequest = { moveMenuOpen = false }) {
                                            val compatibleTypes = when (tile.label.firstOrNull()?.toString()) {
                                                "A" -> setOf(TrackType.AUDIO)
                                                "V" -> setOf(TrackType.VIDEO, TrackType.OVERLAY)
                                                "I" -> setOf(TrackType.VIDEO, TrackType.OVERLAY)
                                                else -> emptySet()
                                            }
                                            tracks.filter { it.id != tile.track.id && it.type in compatibleTypes }.forEach { target ->
                                                DropdownMenuItem(
                                                    text = { Text("${target.type.name.lowercase().replaceFirstChar { it.uppercase() }} ${target.index + 1}") },
                                                    onClick = { moveMenuOpen = false; onMoveClip(tile.clip, target) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        tracks.sortedBy { it.index }.forEach { target ->
                            val highlighted = draggedClipId != null &&
                                dragPositionInRoot?.let { targetTrackBounds[target.id]?.contains(it) } == true
                            Surface(
                                modifier = Modifier.onGloballyPositioned { targetTrackBounds[target.id] = it.boundsInRoot() },
                                shape = RoundedCornerShape(8.dp),
                                color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    "Drop on ${target.type.name.lowercase().replaceFirstChar { it.uppercase() }} ${target.index + 1}",
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
            }
            if (!collapsed) Text("Tap to preview · ▶ to audition · Hold and drag a tile onto a track target to move it, or use Move. Drag the header to reposition.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
