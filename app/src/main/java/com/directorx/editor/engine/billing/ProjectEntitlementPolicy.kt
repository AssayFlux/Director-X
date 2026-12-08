package com.directorx.editor.engine.billing

import com.directorx.editor.model.Clip
import com.directorx.editor.model.EffectType
import com.directorx.editor.model.Track

/**
 * Central gate for project effects whose execution is paid-tier functionality.
 *
 * Preview intentionally omits BG_REMOVAL via PreviewRenderPolicy. Export must
 * still inspect the persisted project tree because an imported project can
 * contain the effect without going through the gated AI action.
 */
object ProjectEntitlementPolicy {

    fun requiredFeatureForEffect(effectType: EffectType): EntitlementFeature? = when (effectType) {
        EffectType.BG_REMOVAL -> EntitlementFeature.BACKGROUND_REMOVAL
        else -> null
    }

    fun firstUnavailableFeature(
        tracks: List<Track>,
        tier: SubscriptionTier,
    ): EntitlementFeature? {
        val entitlements = EntitlementSnapshot()
        return tracks.asSequence()
            .flatMap { it.clips.asSequence() }
            .mapNotNull { firstUnavailableFeature(it, tier, entitlements) }
            .firstOrNull()
    }

    private fun firstUnavailableFeature(
        clip: Clip,
        tier: SubscriptionTier,
        entitlements: EntitlementSnapshot,
    ): EntitlementFeature? {
        val unavailable = clip.effects.asSequence()
            .filter { it.enabled }
            .mapNotNull { requiredFeatureForEffect(it.type) }
            .firstOrNull { !entitlements.allows(it, tier) }
        if (unavailable != null) return unavailable

        return clip.compoundClips.asSequence()
            .mapNotNull { firstUnavailableFeature(it, tier, entitlements) }
            .firstOrNull()
    }
}
