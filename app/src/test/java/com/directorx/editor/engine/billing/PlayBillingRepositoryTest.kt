package com.directorx.editor.engine.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayBillingRepositoryTest {

    @Test
    fun acceptsOnlyExact72HourPlayRentalOption() {
        assertEquals(true, isSupportedWatermarkRentalOffer("watermark_free_export", "rent", "PT72H", null))
        assertEquals(false, isSupportedWatermarkRentalOffer("watermark_free_export", "rent", "P3D", null))
        assertEquals(false, isSupportedWatermarkRentalOffer("watermark_free_export", "rent", "PT72H", "P1D"))
        assertEquals(false, isSupportedWatermarkRentalOffer("other_product", "rent", "PT72H", null))
    }

    @Test
    fun acceptsStandardPlayBuyOptionAsServerTimed72HourPassFallback() {
        assertEquals(true, isSupportedWatermarkRentalOffer("watermark_free_export", "buy", null, null))
        assertEquals(false, isSupportedWatermarkRentalOffer("watermark_free_export", "buy", "PT72H", null))
        assertEquals(false, isSupportedWatermarkRentalOffer("watermark_free_export", "unknown", null, null))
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
