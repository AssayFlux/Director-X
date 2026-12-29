package com.directorx.editor.ui.editor

import com.directorx.editor.model.Clip

/**
 * Shared compound-sequence traversal for media inventory and repair.
 * Compound containers are structural; only their leaf clips own source media.
 */
internal fun collectLeafMediaClips(clips: List<Clip>): List<Clip> =
    clips.flatMap { clip ->
        if (clip.isCompound || clip.compoundClips.isNotEmpty()) {
            collectLeafMediaClips(clip.compoundClips)
        } else {
            listOf(clip)
        }
    }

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
