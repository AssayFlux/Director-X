package com.directorx.editor.engine.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayBillingRepositoryTest {

    @Test
    fun activeWatermarkSubscriptionBlocksPlusProTierPurchase() {
        assertEquals(
            "A watermark-free export subscription is already active on this Play account. Manage it in Google Play before changing plans.",
            subscriptionConflictMessage("directorx", listOf("watermark-free-export")),
        )
        assertEquals(
            "A watermark-free export subscription is already active on this Play account. Manage it in Google Play before changing plans.",
            subscriptionConflictMessage("directorx", listOf("directorx", "watermark-free-export")),
        )
    }

    @Test
    fun activeTierSubscriptionBlocksWatermarkOnlyPurchase() {
        assertEquals(
            "An existing Director X subscription is associated with this Play account. Manage it in Google Play before starting the watermark-only plan.",
            subscriptionConflictMessage("watermark-free-export", listOf("directorx")),
        )
    }

    @Test
    fun unrelatedOrNoOwnedSubscriptionsDoNotBlockCheckout() {
        assertNull(subscriptionConflictMessage("directorx", emptyList()))
        assertNull(subscriptionConflictMessage("watermark-free-export", emptyList()))
        assertNull(subscriptionConflictMessage("directorx", listOf("unrelated.product")))
        assertNull(subscriptionConflictMessage("watermark-free-export", listOf("unrelated.product")))
    }

    @Test
    fun directorXPlansAreMatchedByProductAndConfiguredBasePlan_notOfferId() {
        assertEquals(true, isSupportedDirectorXBasePlan("directorx", "plus-monthly"))
        assertEquals(true, isSupportedDirectorXBasePlan("directorx", "plus-yearly"))
        assertEquals(true, isSupportedDirectorXBasePlan("directorx", "pro-monthly"))
        assertEquals(true, isSupportedDirectorXBasePlan("directorx", "pro-yearly"))
        assertEquals(false, isSupportedDirectorXBasePlan("watermark-free-export", "plus-monthly"))
        assertEquals(false, isSupportedDirectorXBasePlan("directorx", "watermark-free-export"))
        assertEquals(false, isSupportedDirectorXBasePlan("other-product", "plus-monthly"))
    }

    @Test
    fun watermarkSubscriptionRequiresExactProductAndOfferTag_notSpecificBasePlanId() {
        assertEquals(true, isWatermarkFreeSubscriptionOffer("watermark-free-export", "monthly", listOf("weekly-pass")))
        assertEquals(true, isWatermarkFreeSubscriptionOffer("watermark-free-export", "any-valid-base-plan", listOf("weekly-pass")))
        assertEquals(false, isWatermarkFreeSubscriptionOffer("watermark-free-export", "monthly", emptyList()))
        assertEquals(false, isWatermarkFreeSubscriptionOffer("watermark-free-export", "monthly", listOf("other-tag")))
        assertEquals(false, isWatermarkFreeSubscriptionOffer("directorx", "watermark-free-export", listOf("weekly-pass")))
        assertEquals(false, isWatermarkFreeSubscriptionOffer("directorx", "plus-monthly", listOf("weekly-pass")))
        assertEquals(false, isWatermarkFreeSubscriptionOffer("other_product", "monthly", listOf("weekly-pass")))
    }

    @Test
    fun successfulOwnedPurchaseQueryHasNoFailure() {
        assertNull(
            billingQueryFailureMessage(
                responseCode = 0,
                okResponseCode = 0,
                debugMessage = "",
            )
        )
    }

    @Test
    fun failedOwnedPurchaseQueryIsNotTreatedAsAnEmptyPurchaseList() {
        assertEquals(
            "Service unavailable",
            billingQueryFailureMessage(
                responseCode = 2,
                okResponseCode = 0,
                debugMessage = "Service unavailable",
            )
        )
    }

    @Test
    fun failedOwnedPurchaseQueryTrimsDebugMessage() {
        assertEquals(
            "Service unavailable",
            billingQueryFailureMessage(
                responseCode = 2,
                okResponseCode = 0,
                debugMessage = "  Service unavailable  ",
            )
        )
    }

    @Test
    fun failedOwnedPurchaseQueryHasUsefulFallbackMessage() {
        assertEquals(
            "Google Play could not verify existing subscriptions (response 6).",
            billingQueryFailureMessage(
                responseCode = 6,
                okResponseCode = 0,
                debugMessage = "",
            )
        )
    }
}
