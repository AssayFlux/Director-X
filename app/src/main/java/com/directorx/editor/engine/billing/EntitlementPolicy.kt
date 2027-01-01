package com.directorx.editor.engine.billing

import android.os.SystemClock
import java.time.Instant

enum class SubscriptionTier { FREE, PLUS, PRO }

enum class SubscriptionState {
    UNKNOWN, PENDING, ACTIVE, IN_GRACE_PERIOD, CANCELED, EXPIRED, REVOKED
}

enum class EntitlementFeature {
    CORE_EDITING,
    PROJECT_MANAGEMENT,
    STANDARD_EXPORT,
    WATERMARK_FREE_EXPORT,
    FULL_HD_EXPORT,
    PREMIUM_EFFECTS,
    ADVANCED_KEYFRAMES,
    SMART_AI,
    BACKGROUND_REMOVAL,
    ADVANCED_EXPORT,
    HDR_EXPORT,
    BATCH_EXPORT,
    PREMIUM_AI_MODELS,
    PROFESSIONAL_AUDIO,
    PRO_AI
}

data class SubscriptionSnapshot(
    val state: SubscriptionState = SubscriptionState.UNKNOWN,
    val productId: String? = null,
    val expiresAt: Instant? = null,
    val verified: Boolean = false,
    val autoRenewing: Boolean = false,
    /** Tier is assigned only after the purchase verifier maps a configured product ID. */
    val tier: SubscriptionTier = SubscriptionTier.FREE,
    /** Monotonic server-derived deadline; prevents wall-clock rollback extending access in a live process. */
    val validUntilElapsedRealtimeMillis: Long? = null,
)


fun requiredSubscriptionTier(feature: EntitlementFeature): SubscriptionTier = when (feature) {
    EntitlementFeature.WATERMARK_FREE_EXPORT,
    EntitlementFeature.FULL_HD_EXPORT,
    EntitlementFeature.PREMIUM_EFFECTS,
    EntitlementFeature.ADVANCED_KEYFRAMES,
    EntitlementFeature.SMART_AI -> SubscriptionTier.PLUS

    EntitlementFeature.ADVANCED_EXPORT,
    EntitlementFeature.HDR_EXPORT,
    EntitlementFeature.BATCH_EXPORT,
    EntitlementFeature.PREMIUM_AI_MODELS,
    EntitlementFeature.PROFESSIONAL_AUDIO,
    EntitlementFeature.PRO_AI -> SubscriptionTier.PRO

    EntitlementFeature.CORE_EDITING,
    EntitlementFeature.PROJECT_MANAGEMENT,
    EntitlementFeature.STANDARD_EXPORT,
    EntitlementFeature.BACKGROUND_REMOVAL -> SubscriptionTier.FREE
}

data class RentalSnapshot(
    val expiresAt: Instant? = null,
    val verified: Boolean = false,
    /** Server-derived monotonic deadline; wall-clock rollback cannot extend a rental in a live process. */
    val validUntilElapsedRealtimeMillis: Long? = null,
) {
    fun isActive(now: Instant = Instant.now()): Boolean =
        verified && expiresAt?.isAfter(now) == true &&
            validUntilElapsedRealtimeMillis?.let { SystemClock.elapsedRealtime() < it } != false
}

data class EntitlementSnapshot(
    val subscription: SubscriptionSnapshot = SubscriptionSnapshot(),
    val rental: RentalSnapshot = RentalSnapshot(),
) {
    fun tierAt(now: Instant = Instant.now()): SubscriptionTier {
        val sub = subscription
        if (!sub.verified || sub.expiresAt?.isAfter(now) != true) return SubscriptionTier.FREE
        if (sub.validUntilElapsedRealtimeMillis?.let { SystemClock.elapsedRealtime() >= it } == true) return SubscriptionTier.FREE
        if (sub.state !in setOf(
                SubscriptionState.ACTIVE,
                SubscriptionState.IN_GRACE_PERIOD,
                SubscriptionState.CANCELED,
            )
        ) return SubscriptionTier.FREE
        return sub.tier
    }

    val tier: SubscriptionTier get() = tierAt()
    val isPro: Boolean get() = tier == SubscriptionTier.PRO
    val isPlus: Boolean get() = tier >= SubscriptionTier.PLUS
    val hasActiveRental: Boolean get() = rental.isActive()
    val hasVerifiedGrant: Boolean get() = subscription.verified || rental.verified

    fun allows(feature: EntitlementFeature): Boolean = allows(feature, tier)

    fun allows(feature: EntitlementFeature, tier: SubscriptionTier): Boolean = when (feature) {
        EntitlementFeature.CORE_EDITING,
        EntitlementFeature.PROJECT_MANAGEMENT,
        EntitlementFeature.STANDARD_EXPORT,
        EntitlementFeature.BACKGROUND_REMOVAL -> true

        EntitlementFeature.WATERMARK_FREE_EXPORT -> tier >= SubscriptionTier.PLUS || hasActiveRental

        EntitlementFeature.FULL_HD_EXPORT,
        EntitlementFeature.PREMIUM_EFFECTS,
        EntitlementFeature.ADVANCED_KEYFRAMES,
        EntitlementFeature.SMART_AI -> tier >= SubscriptionTier.PLUS

        EntitlementFeature.ADVANCED_EXPORT,
        EntitlementFeature.HDR_EXPORT,
        EntitlementFeature.BATCH_EXPORT,
        EntitlementFeature.PREMIUM_AI_MODELS,
        EntitlementFeature.PROFESSIONAL_AUDIO,
        EntitlementFeature.PRO_AI -> tier >= SubscriptionTier.PRO
    }
}

/**
 * Product identifiers are supplied by the Play Console release configuration.
 * No guessed product IDs or purchase credentials are embedded in the application.
 */
data class BillingProductConfig(
    val subscriptionProductId: String,
    val basePlanId: String? = null,
) {
    init {
        require(subscriptionProductId.isNotBlank()) {
            "A Play Console subscription product ID must be configured."
        }
    }
}

/**
 * Single source of truth for dispatched editor AI tools. Basic local analysis stays Free,
 * lighter creator tools are Plus with per-invocation source-duration caps, and all
 * high-end model workflows are Pro. Optional model downloads remain a separate setup action.
 */
object AiToolEntitlementPolicy {
    private val plusTools = setOf(
        "auto_captions", "style_transfer", "face_track", "smart_reframe",
    )
    private val proTools = setOf(
        "upscale", "frame_interp", "object_remove", "video_upscale", "ai_background", "ai_style_transfer", "bg_replace", "tap_segment",
    )
    private val freeTools = setOf(
        "scene_detect", "smart_crop", "auto_color", "stabilize", "ai_stabilize",
        "denoise", "track_motion", "remove_bg",
    )

    val supportedToolIds: Set<String> = plusTools + proTools + freeTools

    /**
     * Plus includes the lighter advanced tools, but bounds expensive source processing
     * per invocation. Pro has no subscription-level duration cap; device/engine safety
     * limits still apply. Free basic tools are not quota-limited by this policy.
     */
    fun maximumInputDurationMs(toolId: String, tier: SubscriptionTier): Long? {
        if (tier != SubscriptionTier.PLUS || toolId !in plusTools) return null
        return when (toolId) {
            "auto_captions" -> 10 * 60_000L
            "style_transfer" -> 2 * 60_000L
            "face_track" -> 5 * 60_000L
            "smart_reframe" -> 10 * 60_000L
            else -> null
        }
    }

    /** Unknown IDs are not Free: callers must reject them before dispatch. */
    fun isSupportedTool(toolId: String): Boolean = toolId in supportedToolIds

    fun requiredEntitlement(toolId: String): EntitlementFeature? = when (toolId) {
        in plusTools -> EntitlementFeature.SMART_AI
        in proTools -> EntitlementFeature.PRO_AI
        in freeTools -> null
        else -> null
    }
}
