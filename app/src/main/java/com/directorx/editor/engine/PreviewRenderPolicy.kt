package com.directorx.editor.engine

import com.directorx.editor.model.EffectType

/** Runtime rules shared by the preview composition builder and its tests. */
internal object PreviewRenderPolicy {
    /** Single-input transitions are an export effect, not a live-preview effect. */
    fun includesTransitions(previewMode: Boolean): Boolean = !previewMode

    /** Background removal is intentionally omitted from the interactive preview. */
    fun includesEffect(effectType: EffectType, previewMode: Boolean): Boolean =
        !previewMode || effectType != EffectType.BG_REMOVAL
}

/** A preview player with a failed decoder is just as unusable as an ended compositor. */
internal fun shouldReplacePreviewPlayer(graphInputEnded: Boolean, playerHasError: Boolean): Boolean =
    graphInputEnded || playerHasError
