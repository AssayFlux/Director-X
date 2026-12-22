package com.directorx.editor.engine.billing

import com.directorx.editor.model.Clip
import com.directorx.editor.model.EffectType
import com.directorx.editor.model.Track
import com.directorx.editor.engine.isMasteringPresetEffectChain

/**
 * Central gate for project effects whose execution is paid-tier functionality.
 * Standard MediaPipe BG_REMOVAL is available to every tier; any future premium
 * matting quality must be gated separately at the export configuration boundary.
 */
object ProjectEntitlementPolicy {

    fun requiredFeatureForEffect(
        effectType: EffectType,
        params: Map<String, Float> = emptyMap(),
    ): EntitlementFeature? = when {
        effectType == EffectType.BG_REMOVAL &&
            (params["matting_model"] ?: 0f) >= 0.5f -> EntitlementFeature.PRO_AI
        else -> null
    }

    fun firstUnavailableAudioFeature(
        tracks: List<Track>,
        tier: SubscriptionTier,
    ): EntitlementFeature? {
        return if (tracks.any { isMasteringPresetEffectChain(it.audioEffects) } &&
            !EntitlementSnapshot().allows(EntitlementFeature.PROFESSIONAL_AUDIO, tier)
        ) EntitlementFeature.PROFESSIONAL_AUDIO else null
    }

    fun firstUnavailableFeature(
        tracks: List<Track>,
        tier: SubscriptionTier,
    ): EntitlementFeature? {
        val entitlements = EntitlementSnapshot()
        firstUnavailableAudioFeature(tracks, tier)?.let { return it }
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
            .mapNotNull { requiredFeatureForEffect(it.type, it.params) }
            .firstOrNull { !entitlements.allows(it, tier) }
        if (unavailable != null) return unavailable

        // These edits are stored in the project document, not merely exposed
        // by the Plus UI. Imported/legacy projects must not bypass their tier
        // gates when sent directly to the export engine.
        if (clip.colorGrade != null && !entitlements.allows(EntitlementFeature.PREMIUM_EFFECTS, tier)) {
            return EntitlementFeature.PREMIUM_EFFECTS
        }
        if ((clip.keyframes.isNotEmpty() || clip.speedCurve != null ||
                clip.effects.any { it.enabled && it.keyframes.isNotEmpty() }) &&
            !entitlements.allows(EntitlementFeature.ADVANCED_KEYFRAMES, tier)
        ) {
            return EntitlementFeature.ADVANCED_KEYFRAMES
        }

        return clip.compoundClips.asSequence()
            .mapNotNull { firstUnavailableFeature(it, tier, entitlements) }
            .firstOrNull()
    }
}
