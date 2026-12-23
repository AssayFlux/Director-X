package com.directorx.editor.engine.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayBillingRepositoryTest {

    @Test
    fun checkoutIsBlockedWhenTrustedBackendIsNotConfigured() {
        assertEquals(
            "Checkout is disabled until the trusted payment-verification backend is configured.",
            billingCheckoutUnavailableMessage(backendConfigured = false),
        )
    }

    @Test
    fun checkoutIsAllowedToProceedWhenTrustedBackendIsConfigured() {
        assertNull(billingCheckoutUnavailableMessage(backendConfigured = true))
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
