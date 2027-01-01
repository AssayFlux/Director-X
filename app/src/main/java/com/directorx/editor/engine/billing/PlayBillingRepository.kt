package com.directorx.editor.engine.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import android.os.SystemClock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Returns null only for a successful Play query. A failed query must never be
 * interpreted as an empty owned-purchase list: doing so could start a second
 * subscription while the customer's existing ownership is unknown.
 */
internal fun billingQueryFailureMessage(
    responseCode: Int,
    okResponseCode: Int,
    debugMessage: String,
): String? = if (responseCode == okResponseCode) {
    null
} else {
    debugMessage.ifBlank { "Google Play could not verify existing subscriptions (response $responseCode)." }
}

/**
 * Play rent purchase options are not exposed to every account/region.
 * A normal one-time buy option is safe because the backend still grants only
 * a server-timed 72-hour watermark-free entitlement and consumes it after expiry.
 */
internal fun isSupportedWatermarkRentalOffer(
    productId: String,
    purchaseOptionId: String?,
    rentalPeriod: String?,
    rentalExpirationPeriod: String?,
): Boolean = productId == "watermark_free_export" && when (purchaseOptionId) {
    "rent" -> rentalPeriod == "PT72H" && rentalExpirationPeriod == null
    "buy" -> rentalPeriod == null && rentalExpirationPeriod == null
    else -> false
}

data class BillingOffer(
    val productId: String,
    val basePlanId: String,
    val formattedPrice: String,
    internal val details: ProductDetails,
    internal val offerToken: String,
)

data class BillingWatermarkOffer(
    val productId: String,
    val basePlanId: String,
    val formattedPrice: String,
    internal val details: ProductDetails,
    internal val offerToken: String,
)

data class BillingRentalOffer(
    val productId: String,
    val purchaseOptionId: String,
    val formattedPrice: String,
    val rentalPeriod: String,
    internal val details: ProductDetails,
    internal val offerToken: String,
)

data class MembershipState(
    val tier: SubscriptionTier = SubscriptionTier.FREE,
    val expiresAt: String? = null,
    val offers: List<BillingOffer> = emptyList(),
    val watermarkOffer: BillingWatermarkOffer? = null,
    val rentalOffer: BillingRentalOffer? = null,
    val rentalExpiresAt: String? = null,
    val watermarkFreeExport: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val backendConfigured: Boolean = false,
    val isAdmin: Boolean = false,
    val issuedCodes: List<String> = emptyList(),
    val customerUid: String? = null,
)

@Singleton
class PlayBillingRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val backend: FirebasePaymentBackend,
    private val entitlementStore: EntitlementStore,
    private val deviceKey: SecretCodeDeviceKey,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectionMutex = Mutex()
    private val supportedProductIds = setOf("directorx")
    private val state = MutableStateFlow(MembershipState(backendConfigured = backend.isConfigured))
    val membershipState: StateFlow<MembershipState> = state.asStateFlow()

    private val purchaseListener = PurchasesUpdatedListener { result, purchases ->
        when {
            result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null ->
                purchases.forEach { purchase ->
                    scope.launch {
                        if (purchase.productsList.any { it.productId == "watermark_free_export" }) {
                            processRentalPurchase(purchase)
                        } else {
                            processPurchase(purchase)
                        }
                    }
                }
            result.responseCode == BillingClient.BillingResponseCode.USER_CANCELED ->
                state.value = state.value.copy(busy = false, message = "Purchase cancelled.")
            result.responseCode != BillingClient.BillingResponseCode.OK ->
                state.value = state.value.copy(
                    busy = false,
                    isError = true,
                    message = result.debugMessage.ifBlank { "Google Play could not complete the purchase." },
                )
        }
    }

    private val billingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(purchaseListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
        )
        .enableAutoServiceReconnection()
        .build()

    suspend fun refresh() {
        if (backend.isAccountDeleted) return
        if (!backend.isConfigured) {
            state.value = state.value.copy(
                backendConfigured = false,
                message = "Payments are not configured for this build.",
                isError = true,
            )
            return
        }
        state.value = state.value.copy(busy = true, isError = false, message = null)
        try {
            val customerUid = backend.ensureAnonymousUid()
            state.value = state.value.copy(customerUid = customerUid)
            val admin = backend.isAdministrator()
            refreshServerEntitlements()
            state.value = state.value.copy(isAdmin = admin, backendConfigured = true, busy = false)
            if (billingClient.isReady) {
                refreshPlayPurchases()
                loadOffers()
            } else {
                connect()
            }
        } catch (error: Exception) {
            state.value = state.value.copy(
                busy = false,
                isError = true,
                message = error.message ?: "Could not refresh membership.",
            )
        }
    }

    suspend fun deleteAccount(): Boolean {
        try {
            state.value = state.value.copy(busy = true, isError = false, message = null)
            backend.deleteMyAccountData()
            entitlementStore.clear()
            state.value = MembershipState(
                backendConfigured = backend.isConfigured,
                message = "Account and associated server data deleted. Local projects remain on this device. Cancel any active Google Play subscription separately.",
            )
            return true
        } catch (error: Exception) {
            state.value = state.value.copy(busy = false, isError = true, message = error.message ?: "Account deletion failed.")
            return false
        }
    }

    suspend fun loadOffers() {
        if (!backend.isConfigured) return
        try {
            ensureConnected()
            val subscriptionParams = QueryProductDetailsParams.newBuilder()
                .setProductList(listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId("directorx")
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                )).build()
            val subscriptionDetails = suspendCancellableCoroutine { continuation ->
                billingClient.queryProductDetailsAsync(subscriptionParams) { result, query ->
                    if (continuation.isActive) {
                        if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                            continuation.resume(query.productDetailsList)
                        } else {
                            continuation.resumeWithException(IllegalStateException(
                                result.debugMessage.ifBlank { "Google Play could not load subscription plans." }
                            ))
                        }
                    }
                }
            }
            val offers = subscriptionDetails.flatMap { details ->
                details.subscriptionOfferDetails.orEmpty().mapNotNull { offer ->
                    val basePlan = offer.basePlanId
                    if (details.productId != "directorx" ||
                        basePlan !in setOf("plus-monthly", "plus-yearly", "pro-monthly", "pro-yearly") ||
                        offer.offerId != null
                    ) return@mapNotNull null
                    BillingOffer(
                        productId = details.productId,
                        basePlanId = basePlan,
                        formattedPrice = offer.pricingPhases.pricingPhaseList.firstOrNull()?.formattedPrice.orEmpty(),
                        details = details,
                        offerToken = offer.offerToken,
                    )
                }
            }.distinctBy { it.productId to it.basePlanId }

            // The watermark-only base plan shares the directorx subscription product,
            // but is deliberately excluded from Plus/Pro tier offers.
            val watermarkOffer = subscriptionDetails.flatMap { details ->
                details.subscriptionOfferDetails.orEmpty().mapNotNull { offer ->
                    if (details.productId != "directorx" ||
                        offer.basePlanId != "watermark-free-export" ||
                        offer.offerId != null
                    ) return@mapNotNull null
                    BillingWatermarkOffer(
                        productId = details.productId,
                        basePlanId = offer.basePlanId,
                        formattedPrice = offer.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice.orEmpty(),
                        details = details,
                        offerToken = offer.offerToken,
                    )
                }
            }.firstOrNull()

            state.value = state.value.copy(
                offers = offers,
                watermarkOffer = watermarkOffer,
                rentalOffer = null,
            )
        } catch (error: Exception) {
            state.value = state.value.copy(
                isError = true,
                message = error.message ?: "Could not load Google Play payment options.",
            )
        }
    }

    suspend fun purchase(activity: Activity, productId: String, basePlanId: String) {
        try {
            ensureConnected()
            val uid = backend.ensureAnonymousUid()
            backend.preparePlayPurchaseAccount()
            // Re-query immediately before checkout: Google warns against using stale ProductDetails.
            loadOffers()
            val offer = state.value.offers.firstOrNull { it.productId == productId && it.basePlanId == basePlanId }
                ?: error("This subscription plan is not currently available in Google Play.")
            val owned = queryOwnedPurchases().filter { purchase ->
                purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                    purchase.productsList.any { it.productId in supportedProductIds }
            }
            if (owned.size > 1) {
                error("More than one Director X subscription is associated with this Play account. Manage existing subscriptions in Google Play before purchasing again.")
            }
            val current = owned.singleOrNull()
            val oldProductId = current?.productsList?.firstOrNull { it.productId == "directorx" }?.productId
            if (current != null && oldProductId == null) {
                error("Your existing Play subscription could not be mapped to Director X. Manage it in Google Play before purchasing.")
            }

            val productParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(offer.details)
                .setOfferToken(offer.offerToken)
            val flowBuilder = BillingFlowParams.newBuilder()
                .setObfuscatedAccountId(backend.obfuscatedAccountId(uid))
            if (current != null && oldProductId != null) {
                val currentTier = state.value.tier
                val targetTier = if (basePlanId.startsWith("pro-")) SubscriptionTier.PRO else SubscriptionTier.PLUS
                val replacementMode = if (targetTier.ordinal > currentTier.ordinal) {
                    SubscriptionProductReplacementParams.ReplacementMode.WITH_TIME_PRORATION
                } else {
                    SubscriptionProductReplacementParams.ReplacementMode.DEFERRED
                }
                productParamsBuilder.setSubscriptionProductReplacementParams(
                    SubscriptionProductReplacementParams.newBuilder()
                        .setOldProductId(oldProductId)
                        .setReplacementMode(replacementMode)
                        .build()
                )
                flowBuilder.setSubscriptionUpdateParams(
                    BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                        .setOldPurchaseToken(current.purchaseToken)
                        .build()
                )
            }
            val params = flowBuilder
                .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
                .build()
            val result = billingClient.launchBillingFlow(activity, params)
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                state.value = state.value.copy(
                    isError = true,
                    message = result.debugMessage.ifBlank { "Google Play could not open checkout." },
                )
            } else {
                state.value = state.value.copy(busy = true, isError = false, message = "Complete checkout in Google Play.")
            }
        } catch (error: Exception) {
            state.value = state.value.copy(busy = false, isError = true, message = error.message ?: "Purchase could not start.")
        }
    }

 
    suspend fun purchaseWatermarkFreeSubscription(activity: Activity) {
        try {
            ensureConnected()
            val uid = backend.ensureAnonymousUid()
            backend.preparePlayPurchaseAccount()
            refreshServerEntitlements()
            if (state.value.tier != SubscriptionTier.FREE) {
                error("Watermark-free export is already included with your Plus or Pro membership.")
            }
            loadOffers()
            val offer = state.value.watermarkOffer
                ?: error("The monthly watermark-free export plan is not currently available in Google Play.")
            val owned = queryOwnedPurchases().filter { purchase ->
                purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                    purchase.productsList.any { it.productId == "directorx" }
            }
            if (owned.isNotEmpty()) {
                error("An existing Director X subscription is associated with this Play account. Manage it in Google Play instead of replacing it with the watermark-only plan.")
            }
            val params = BillingFlowParams.newBuilder()
                .setObfuscatedAccountId(backend.obfuscatedAccountId(uid))
                .setProductDetailsParamsList(listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(offer.details)
                        .setOfferToken(offer.offerToken)
                        .build()
                )).build()
            val result = billingClient.launchBillingFlow(activity, params)
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                state.value = state.value.copy(isError = true, message = result.debugMessage.ifBlank { "Google Play could not open checkout." })
            } else {
                state.value = state.value.copy(busy = true, isError = false, message = "Complete the monthly watermark-free subscription checkout in Google Play.")
            }
        } catch (error: Exception) {
            state.value = state.value.copy(busy = false, isError = true, message = error.message ?: "Watermark-free subscription could not start.")
        }
    }

    suspend fun purchaseWatermarkRental(activity: Activity) {
        try {
            ensureConnected()
            val uid = backend.ensureAnonymousUid()
            backend.preparePlayPurchaseAccount()
            // Reconcile any Play-owned rental before offering another one. This
            // closes the gap where a purchase callback was missed or the app
            // was reinstalled before the backend recorded the rental.
            val previouslyOwned = queryOwnedOneTimePurchases()
                .filter { it.productsList.any { product -> product.productId == "watermark_free_export" } }
            previouslyOwned.forEach { processRentalPurchase(it, allowAccountRestore = true) }
            if (previouslyOwned.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
                error("A watermark-free rental payment is still pending in Google Play.")
            }
            val activeRental = backend.prepareWatermarkRentalRepurchase()
            if (activeRental) {
                refreshServerEntitlements()
                error("Your watermark-free rental is already active. You can rent again after it expires.")
            }
            val stillOwned = queryOwnedOneTimePurchases()
                .any { it.purchaseState == Purchase.PurchaseState.PURCHASED &&
                    it.productsList.any { product -> product.productId == "watermark_free_export" } }
            if (stillOwned) {
                error("Google Play still reports an earlier rental as owned. Restore purchases or retry after its expiry has been processed.")
            }
            loadOffers()
            val offer = state.value.rentalOffer
                ?: error("The 72-hour watermark-free rental is not currently available in Google Play.")
            val params = BillingFlowParams.newBuilder()
                .setObfuscatedAccountId(backend.obfuscatedAccountId(uid))
                .setProductDetailsParamsList(listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(offer.details)
                        .setOfferToken(offer.offerToken)
                        .build()
                )).build()
            val result = billingClient.launchBillingFlow(activity, params)
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                state.value = state.value.copy(isError = true, message = result.debugMessage.ifBlank { "Google Play could not open rental checkout." })
            } else {
                state.value = state.value.copy(busy = true, isError = false, message = "Complete the 72-hour rental purchase in Google Play.")
            }
        } catch (error: Exception) {
            state.value = state.value.copy(busy = false, isError = true, message = error.message ?: "Rental purchase could not start.")
        }
    }

    suspend fun restore() {
        try {
            ensureConnected()
            refreshPlayPurchases()
            refreshServerEntitlements()
            state.value = state.value.copy(message = "Membership restoration checked with Google Play.", busy = false, isError = false)
        } catch (error: Exception) {
            state.value = state.value.copy(busy = false, isError = true, message = error.message ?: "Could not restore purchases.")
        }
    }

    suspend fun redeemCode(code: String): Boolean {
        try {
            if (code.isBlank()) error("Enter a secret code.")
            state.value = state.value.copy(busy = true, message = null, isError = false)
            val publicKey = deviceKey.publicKeyPem()
            val challenge = backend.createDeviceChallenge()
            val challengeId = challenge["challengeId"] as? String ?: error("Invalid device challenge.")
            val nonce = challenge["nonce"] as? String ?: error("Invalid device challenge.")
            backend.redeemSecretCode(code.trim(), publicKey, challengeId, deviceKey.signChallenge(nonce))
            refreshServerEntitlements()
            state.value = state.value.copy(busy = false, message = "Secret code redeemed successfully.", isError = false)
            return true
        } catch (error: Exception) {
            state.value = state.value.copy(busy = false, isError = true, message = error.message ?: "Code redemption failed.")
            return false
        }
    }

    suspend fun generateCodes(tier: String, durationDays: Int, count: Int) {
        try {
            state.value = state.value.copy(busy = true, message = null, isError = false)
            val codes = backend.generateSecretCodes(tier, durationDays, count)
            state.value = state.value.copy(busy = false, issuedCodes = codes, message = "Codes generated. Copy and store them securely; they are shown only once.")
        } catch (error: Exception) {
            state.value = state.value.copy(busy = false, isError = true, message = error.message ?: "Code generation failed.")
        }
    }

    suspend fun revokeCode(code: String): Boolean {
        try {
            backend.revokeSecretCode(code)
            state.value = state.value.copy(message = "Secret code revoked.", isError = false)
            refreshServerEntitlements()
            return true
        } catch (error: Exception) {
            state.value = state.value.copy(isError = true, message = error.message ?: "Code revocation failed.")
            return false
        }
    }

    private suspend fun connect() {
        ensureConnected()
        refreshPlayPurchases()
        loadOffers()
    }

    private suspend fun ensureConnected() = connectionMutex.withLock {
        if (billingClient.isReady) return@withLock
        val result = suspendCancellableCoroutine { continuation ->
            billingClient.startConnection(object : com.android.billingclient.api.BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (continuation.isActive) continuation.resume(result)
                }
                override fun onBillingServiceDisconnected() = Unit
            })
        }
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            error(result.debugMessage.ifBlank { "Google Play Billing is unavailable." })
        }
    }

    private suspend fun queryOwnedOneTimePurchases(): List<Purchase> {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        return suspendCancellableCoroutine { continuation ->
            billingClient.queryPurchasesAsync(params) { result, items ->
                if (continuation.isActive) {
                    val failure = billingQueryFailureMessage(
                        responseCode = result.responseCode,
                        okResponseCode = BillingClient.BillingResponseCode.OK,
                        debugMessage = result.debugMessage,
                    )
                    if (failure == null) continuation.resume(items)
                    else continuation.resumeWithException(IllegalStateException(failure))
                }
            }
        }
    }

    private suspend fun queryOwnedPurchases(): List<Purchase> {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .includeSuspendedSubscriptions(true)
            .build()
        return suspendCancellableCoroutine { continuation ->
            billingClient.queryPurchasesAsync(params) { result, items ->
                if (continuation.isActive) {
                    val failure = billingQueryFailureMessage(
                        responseCode = result.responseCode,
                        okResponseCode = BillingClient.BillingResponseCode.OK,
                        debugMessage = result.debugMessage,
                    )
                    if (failure == null) {
                        continuation.resume(items)
                    } else {
                        continuation.resumeWithException(IllegalStateException(failure))
                    }
                }
            }
        }
    }

    private suspend fun refreshPlayPurchases() {
        // Also recovers subscriptions after app reinstall: Play re-supplies the
        // token and the backend verifies it before rebinding the anonymous UID.
        queryOwnedPurchases()
            .filter { purchase -> purchase.productsList.any { it.productId in supportedProductIds } }
            .forEach { processPurchase(it, allowAccountRestore = true) }
        queryOwnedOneTimePurchases()
            .filter { purchase -> purchase.productsList.any { it.productId == "watermark_free_export" } }
            .forEach { processRentalPurchase(it, allowAccountRestore = true) }
    }

    private suspend fun processPurchase(purchase: Purchase, allowAccountRestore: Boolean = false) {
        if (purchase.productsList.none { it.productId in supportedProductIds }) return
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PENDING -> {
                state.value = state.value.copy(
                    busy = false,
                    message = "Payment is pending. Premium access will activate after Google confirms payment.",
                    isError = false,
                )
            }
            Purchase.PurchaseState.PURCHASED -> {
                try {
                    if (allowAccountRestore) backend.restorePurchases(listOf(purchase.purchaseToken))
                    else backend.verifyPurchase(purchase.purchaseToken)
                    refreshServerEntitlements()
                    state.value = state.value.copy(
                        busy = false,
                        message = "Google Play purchase verified.",
                        isError = false,
                    )
                } catch (error: Exception) {
                    state.value = state.value.copy(
                        busy = false,
                        isError = true,
                        message = error.message ?: "Purchase verification is pending. Restore purchases to retry.",
                    )
                }
            }
            else -> state.value = state.value.copy(busy = false, message = "Purchase is not complete.")
        }
    }

    private suspend fun processRentalPurchase(purchase: Purchase, allowAccountRestore: Boolean = false) {
        if (!purchase.productsList.any { it.productId == "watermark_free_export" }) return
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PENDING -> state.value = state.value.copy(
                busy = false,
                message = "Rental payment is pending. Watermark-free export activates after Google confirms payment.",
                isError = false,
            )
            Purchase.PurchaseState.PURCHASED -> try {
                val verification = backend.verifyWatermarkRental(purchase.purchaseToken, allowAccountRestore)
                val rentalActive = verification["watermarkFreeExport"] as? Boolean == true
                refreshServerEntitlements()
                state.value = state.value.copy(
                    busy = false,
                    message = if (rentalActive) "Your 72-hour watermark-free rental is verified."
                        else "The previous watermark-free rental has expired. You can rent again.",
                    isError = false,
                )
            } catch (error: Exception) {
                state.value = state.value.copy(
                    busy = false,
                    isError = true,
                    message = error.message ?: "Rental verification is pending. Restore purchases to retry.",
                )
            }
            else -> state.value = state.value.copy(busy = false, message = "Rental purchase is not complete.")
        }
    }

    private suspend fun refreshServerEntitlements() {
        val server = try {
            val pem = deviceKey.publicKeyPem()
            val challenge = backend.createDeviceChallenge()
            val challengeId = challenge["challengeId"] as? String ?: error("Invalid device challenge.")
            val nonce = challenge["nonce"] as? String ?: error("Invalid device challenge.")
            backend.getEntitlements(pem, challengeId, deviceKey.signChallenge(nonce))
        } catch (_: Exception) {
            // Play subscription grants remain restorable if the local device key
            // is unavailable; secret-code grants are withheld by the backend.
            backend.getEntitlements()
        }
        val serverTime = server.serverTime?.let(Instant::parse)
            ?: error("Membership service did not return trusted server time.")
        val subscriptionExpiry = server.expiresAt?.let(Instant::parse)
        val subscriptionRemaining = subscriptionExpiry?.let { Duration.between(serverTime, it).toMillis() } ?: 0L
        val rentalExpiry = server.rentalExpiresAt?.let(Instant::parse)
        val rentalRemaining = if (server.watermarkFreeExport && rentalExpiry != null) {
            Duration.between(serverTime, rentalExpiry).toMillis()
        } else 0L
        val subscription = if (server.tier != SubscriptionTier.FREE && subscriptionExpiry != null && subscriptionRemaining > 0L) {
            SubscriptionSnapshot(
                state = SubscriptionState.ACTIVE,
                productId = "server_entitlement",
                expiresAt = subscriptionExpiry,
                verified = true,
                autoRenewing = false,
                tier = server.tier,
                validUntilElapsedRealtimeMillis = SystemClock.elapsedRealtime() + subscriptionRemaining,
            )
        } else SubscriptionSnapshot()
        val rental = if (rentalExpiry != null && rentalRemaining > 0L) {
            RentalSnapshot(
                expiresAt = rentalExpiry,
                verified = true,
                validUntilElapsedRealtimeMillis = SystemClock.elapsedRealtime() + rentalRemaining,
            )
        } else RentalSnapshot()
        if (!subscription.verified && !rental.verified) {
            entitlementStore.clear()
            state.value = state.value.copy(
                tier = SubscriptionTier.FREE,
                expiresAt = null,
                rentalExpiresAt = null,
                watermarkFreeExport = false,
            )
            return
        }
        entitlementStore.publishVerifiedSnapshot(EntitlementSnapshot(subscription = subscription, rental = rental))
        state.value = state.value.copy(
            tier = server.tier,
            expiresAt = subscriptionExpiry?.toString(),
            rentalExpiresAt = rentalExpiry?.takeIf { rental.verified }?.toString(),
            watermarkFreeExport = server.watermarkFreeExport,
        )
    }
}
