package com.directorx.editor.engine.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayBillingRepositoryTest {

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
