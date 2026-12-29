package com.directorx.editor.ui.editor

import com.directorx.editor.engine.MediaRelinkProbe
import com.directorx.editor.model.Clip
import java.util.Locale

enum class MediaBinFilter {
    ALL,
    MISSING,
    RELINK_NEEDED,
    USED,
    UNUSED,
    TAGGED,
}

enum class MediaBinSort {
    STATUS,
    NAME,
    SIZE,
    DURATION,
    USAGE,
}

data class MediaBinQuery(
    val search: String = "",
    val filter: MediaBinFilter = MediaBinFilter.ALL,
    val sort: MediaBinSort = MediaBinSort.STATUS,
)

enum class MediaScanIssueKind {
    PROVIDER_FAILURE,
    SKIPPED,
}

data class MediaScanIssue(
    val assetId: String,
    val fileName: String,
    val kind: MediaScanIssueKind,
)

data class MediaScanResult(
    val assets: List<MediaAsset> = emptyList(),
    val issues: List<MediaScanIssue> = emptyList(),
) {
    val providerFailureCount: Int
        get() = issues.count { it.kind == MediaScanIssueKind.PROVIDER_FAILURE }

    val skippedCount: Int
        get() = issues.count { it.kind == MediaScanIssueKind.SKIPPED }

    val hasPartialResults: Boolean
        get() = issues.isNotEmpty()
}

enum class MediaScanStatus {
    IDLE,
    SCANNING,
    READY,
    READY_WITH_PARTIAL_RESULTS,
    FAILED,
    CANCELLED,
}

sealed interface MediaScanState {
    val result: MediaScanResult

    data object Idle : MediaScanState {
        override val result: MediaScanResult = MediaScanResult()
    }

    data class Scanning(
        override val result: MediaScanResult = MediaScanResult(),
    ) : MediaScanState

    data class Ready(
        override val result: MediaScanResult,
    ) : MediaScanState

    data class Failed(
        override val result: MediaScanResult,
    ) : MediaScanState

    data class Cancelled(
        override val result: MediaScanResult,
    ) : MediaScanState
}

internal fun MediaScanState.status(): MediaScanStatus = when (this) {
    MediaScanState.Idle -> MediaScanStatus.IDLE
    is MediaScanState.Scanning -> MediaScanStatus.SCANNING
    is MediaScanState.Ready -> if (result.hasPartialResults) {
        MediaScanStatus.READY_WITH_PARTIAL_RESULTS
    } else {
        MediaScanStatus.READY
    }
    is MediaScanState.Failed -> MediaScanStatus.FAILED
    is MediaScanState.Cancelled -> MediaScanStatus.CANCELLED
}

internal fun nextMediaScanGeneration(current: Long): Long =
    if (current == Long.MAX_VALUE) 1L else current + 1L

/**
 * Returns only source-bearing clips. Compound containers are timeline structure,
 * not independent media assets; their children are the actual media references.
 */
internal fun collectLeafMediaClips(clips: List<Clip>): List<Clip> =
    clips.flatMap { clip ->
        if (clip.isCompound || clip.compoundClips.isNotEmpty()) {
            collectLeafMediaClips(clip.compoundClips)
        } else {
            listOf(clip)
        }
    }

/** Rewrites source-bearing clips without changing compound-container metadata. */
internal fun mapLeafMediaClips(
    clips: List<Clip>,
    transform: (Clip) -> Clip,
): List<Clip> = clips.map { clip ->
    if (clip.isCompound || clip.compoundClips.isNotEmpty()) {
        clip.copy(compoundClips = mapLeafMediaClips(clip.compoundClips, transform))
    } else {
        transform(clip)
    }
}

/**
 * Conservative system tags derived only from facts already known to the editor.
 * These intentionally avoid semantic guesses such as "interview" or "B-roll".
 */
internal fun generatedMediaAssetTags(
    mediaType: String,
    accessible: Boolean,
    usageCount: Int,
    mimeType: String?,
): List<String> = buildList {
    val normalizedType = mediaType.trim().lowercase(Locale.ROOT)
        .takeIf { it in setOf("video", "audio", "image") } ?: "media"
    add(normalizedType)
    add(if (usageCount > 0) "used" else "unused")
    add(if (accessible) "available" else "missing")
    mimeType?.substringAfter('/', "")?.substringBefore(';')
        ?.lowercase(Locale.ROOT)
        ?.takeIf { it.isNotBlank() && it.length <= 24 }
        ?.let(::add)
}.distinct()

internal fun filterAndSortMediaAssets(
    assets: List<MediaAsset>,
    query: MediaBinQuery,
): List<MediaAsset> {
    val search = query.search.trim().lowercase(Locale.ROOT)
    val filtered = assets.asSequence()
        .filter { asset ->
            search.isBlank() || listOf(
                asset.fileName,
                asset.uri.toString(),
                asset.notes,
                asset.autoNotes,
                asset.tags.joinToString(" "),
                asset.autoTags.joinToString(" "),
            ).any { value -> value.lowercase(Locale.ROOT).contains(search) }
        }
        .filter { asset ->
            when (query.filter) {
                MediaBinFilter.ALL -> true
                MediaBinFilter.MISSING -> !asset.isAccessible
                MediaBinFilter.RELINK_NEEDED ->
                    asset.relinkState != MediaRelinkProbe.RelinkState.OK
                MediaBinFilter.USED -> asset.usedInClipIds.isNotEmpty()
                MediaBinFilter.UNUSED -> asset.usedInClipIds.isEmpty()
                MediaBinFilter.TAGGED -> asset.tags.isNotEmpty() || asset.autoTags.isNotEmpty()
            }
        }
        .toList()

    val statusRank = { asset: MediaAsset ->
        when (asset.relinkState) {
            MediaRelinkProbe.RelinkState.MISSING -> 0
            MediaRelinkProbe.RelinkState.UNKNOWN -> 1
            MediaRelinkProbe.RelinkState.OK -> 2
        }
    }
    val comparator = when (query.sort) {
        MediaBinSort.STATUS -> compareBy<MediaAsset> { statusRank(it) }
            .thenByDescending { it.usedInClipIds.size }
        MediaBinSort.NAME -> compareBy<MediaAsset> { it.fileName.lowercase(Locale.ROOT) }
        MediaBinSort.SIZE -> compareByDescending<MediaAsset> { it.fileSize }
        MediaBinSort.DURATION -> compareByDescending<MediaAsset> { it.durationMs }
        MediaBinSort.USAGE -> compareByDescending<MediaAsset> { it.usedInClipIds.size }
    }
    return filtered.sortedWith(comparator.thenBy { it.assetId })
}
