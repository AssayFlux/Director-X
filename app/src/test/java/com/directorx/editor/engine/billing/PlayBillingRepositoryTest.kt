package com.directorx.editor.engine.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayBillingRepositoryTest {

    @Test
    fun acceptsOnlyExactWatermarkFreeSubscriptionBasePlan() {
        assertEquals(true, isWatermarkFreeSubscriptionOffer("directorx", "watermark-free-export"))
        assertEquals(false, isWatermarkFreeSubscriptionOffer("directorx", "plus-monthly"))
        assertEquals(false, isWatermarkFreeSubscriptionOffer("directorx", "pro-monthly"))
        assertEquals(false, isWatermarkFreeSubscriptionOffer("other_product", "watermark-free-export"))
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
