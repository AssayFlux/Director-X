package com.directorx.editor.engine

import com.directorx.editor.model.EffectType

/** Runtime rules shared by the preview composition builder and its tests. */
internal object PreviewRenderPolicy {
    /** Clip transitions are part of the live composition as well as the export render. */
    fun includesTransitions(previewMode: Boolean): Boolean = true

    /** MediaPipe background removal runs in both preview and export. */
    @Suppress("UNUSED_PARAMETER")
    fun includesEffect(effectType: EffectType, previewMode: Boolean): Boolean = true
}

/** A preview player with a failed decoder is just as unusable as an ended compositor. */
internal fun shouldReplacePreviewPlayer(graphInputEnded: Boolean, playerHasError: Boolean): Boolean =
    graphInputEnded || playerHasError
