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
import kotlinx.coroutines.CancellationException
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

internal fun isWatermarkFreeSubscriptionOffer(
    productId: String,
    basePlanId: String,
    offerTags: List<String>,
    recurringBillingPeriod: String?,
): Boolean =
    productId == "watermark-free-export" &&
        basePlanId.isNotBlank() &&
        "weekly-pass" in offerTags &&
        recurringBillingPeriod == "P1M"

internal fun isSupportedDirectorXBasePlan(productId: String, basePlanId: String): Boolean =
    productId == "directorx" && basePlanId in setOf("plus-monthly", "plus-yearly", "pro-monthly", "pro-yearly")

internal fun subscriptionConflictMessage(requestedProductId: String, ownedProductIds: Collection<String>): String? {
    val supportedOwnedProducts = ownedProductIds.filter {
        it == "directorx" || it == "watermark-free-export"
    }.toSet()
    return when (requestedProductId) {
        "directorx" -> if ("watermark-free-export" in supportedOwnedProducts) {
            "A watermark-free export subscription is already active on this Play account. Manage it in Google Play before changing plans."
        } else null
        "watermark-free-export" -> if (supportedOwnedProducts.isNotEmpty()) {
            "An existing Director X subscription is associated with this Play account. Manage it in Google Play before starting the watermark-only plan."
        } else null
        else -> null
    }
}

internal fun billingQueryFailureMessage(
    responseCode: Int,
    okResponseCode: Int,
    debugMessage: String,
): String? {
    if (responseCode == okResponseCode) return null
    return debugMessage.trim().takeIf { it.isNotEmpty() }
        ?: "Google Play could not verify existing subscriptions (response $responseCode)."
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

data class MembershipState(
    val tier: SubscriptionTier = SubscriptionTier.FREE,
    val expiresAt: String? = null,
    val offers: List<BillingOffer> = emptyList(),
    val watermarkOffer: BillingWatermarkOffer? = null,
    val rentalExpiresAt: String? = null,
    val watermarkFreeExport: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val backendConfigured: Boolean = false,
    val backendAvailable: Boolean? = null,
    val backendMessage: String? = null,
    val playBillingAvailable: Boolean? = null,
    val playBillingMessage: String? = null,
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
    private val checkoutMutex = Mutex()
    private val supportedProductIds = setOf("directorx", "watermark-free-export")
    private val state = MutableStateFlow(MembershipState(backendConfigured = backend.isConfigured))
    val membershipState: StateFlow<MembershipState> = state.asStateFlow()

    private val purchaseListener = PurchasesUpdatedListener { result, purchases ->
        when {
            result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null ->
                purchases.forEach { purchase ->
                    scope.launch {
                        if (purchase.productsList.any { it.productId in supportedProductIds }) {
                            processPurchase(purchase)
                        } else if (purchase.productsList.any { it.productId == "watermark_free_export" }) {
                            processRentalPurchase(purchase)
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
        state.value = state.value.copy(
            busy = true,
            isError = false,
            message = null,
            backendConfigured = backend.isConfigured,
            backendAvailable = null,
            backendMessage = null,
            playBillingMessage = null,
        )

        // Firebase entitlement verification and Play product discovery are
        // independent services. A Firebase setup/auth outage must not hide
        // subscription products that Google Play can still return.
        var backendFailure: String? = null
        if (backend.isConfigured) {
            try {
                val customerUid = backend.ensureAnonymousUid()
                state.value = state.value.copy(customerUid = customerUid)
                val admin = backend.isAdministrator()
                refreshServerEntitlements()
                state.value = state.value.copy(
                    isAdmin = admin,
                    backendConfigured = true,
                    backendAvailable = true,
                    backendMessage = null,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                backendFailure = error.message ?: "Firebase could not refresh membership."
                state.value = state.value.copy(backendAvailable = false, backendMessage = backendFailure)
            }
        } else {
            backendFailure =
                "Firebase payment services are not configured. Google Play offers may be shown, but purchases cannot be verified."
            state.value = state.value.copy(backendAvailable = false, backendMessage = backendFailure)
        }

        // Product discovery is deliberately self-contained: loadOffers records
        // its own Play connection/query status and never throws backend failures.
        loadOffers()
        val billingFailure = state.value.playBillingMessage

        // Existing purchase verification needs Firebase. Keep its failure separate
        // from product discovery so valid Play offers remain visible.
        var purchaseQueryFailure: String? = null
        if (backend.isConfigured) {
            try {
                refreshPlayPurchases()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // A failed Play-owned-purchase query is not a Firebase outage,
                // and does not invalidate successful product discovery.
                purchaseQueryFailure = error.message ?: "Could not refresh Google Play purchase status."
            }
            try {
                refreshServerEntitlements()
                // A successful follow-up clears a transient first-attempt failure.
                backendFailure = null
                state.value = state.value.copy(backendAvailable = true, backendMessage = null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                backendFailure = error.message ?: "Could not refresh Firebase entitlements."
                state.value = state.value.copy(backendAvailable = false, backendMessage = backendFailure)
            }
        }

        val message = backendFailure ?: billingFailure ?: purchaseQueryFailure ?: state.value.message
        val hasError = backendFailure != null || billingFailure != null ||
            purchaseQueryFailure != null || state.value.isError
        state.value = state.value.copy(
            busy = false,
            backendConfigured = backend.isConfigured,
            message = message,
            isError = hasError,
        )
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
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            state.value = state.value.copy(busy = false, isError = true, message = error.message ?: "Account deletion failed.")
            return false
        }
    }

    suspend fun loadOffers() {
        state.value = state.value.copy(busy = true, playBillingMessage = null)
        try {
            ensureConnected()
            val subscriptionParams = QueryProductDetailsParams.newBuilder()
                .setProductList(listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId("directorx")
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build(),
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId("watermark-free-export")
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
                    // Keep eligible Play offers even when offerId is non-null.
                    // Their offer tokens are required to launch the configured offer.
                    if (!isSupportedDirectorXBasePlan(details.productId, basePlan)) {
                        return@mapNotNull null
                    }
                    BillingOffer(
                        productId = details.productId,
                        basePlanId = basePlan,
                        formattedPrice = offer.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice.orEmpty(),
                        details = details,
                        offerToken = offer.offerToken,
                    )
                }
            }.distinctBy { it.productId to it.basePlanId }

            // The watermark-only subscription is a separate Play product and never
            // enters the Plus/Pro tier mapping.
            val watermarkOffer = subscriptionDetails.flatMap { details ->
                details.subscriptionOfferDetails.orEmpty().mapNotNull { offer ->
                    val recurringBillingPeriod =
                        offer.pricingPhases.pricingPhaseList.lastOrNull()?.billingPeriod
                    if (!isWatermarkFreeSubscriptionOffer(
                            details.productId,
                            offer.basePlanId,
                            offer.offerTags,
                            recurringBillingPeriod,
                        )
                    ) {
                        return@mapNotNull null
                    }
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
                playBillingAvailable = true,
                playBillingMessage = null,
                busy = false,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            state.value = state.value.copy(
                offers = emptyList(),
                watermarkOffer = null,
                playBillingAvailable = false,
                playBillingMessage = error.message ?: "Could not load Google Play payment options.",
                busy = false,
                isError = true,
                message = error.message ?: "Could not load Google Play payment options.",
            )
        }
    }

    suspend fun purchase(activity: Activity, productId: String, basePlanId: String) =
        checkoutMutex.withLock {
        if (state.value.busy) return@withLock
        try {
            ensureConnected()
            val uid = backend.ensureAnonymousUid()
            backend.preparePlayPurchaseAccount()
            // Replacement mode depends on the currently verified tier. Refresh it
            // immediately before comparing the requested plan with the owned plan.
            refreshServerEntitlements()
            // Re-query immediately before checkout: Google warns against using stale ProductDetails.
            loadOffers()
            val offer = state.value.offers.firstOrNull { it.productId == productId && it.basePlanId == basePlanId }
                ?: error("This subscription plan is not currently available in Google Play.")
            val queriedSubscriptions = queryOwnedPurchases().filter { purchase ->
                purchase.purchaseState != Purchase.PurchaseState.UNSPECIFIED_STATE &&
                    purchase.productsList.any { product -> product.productId in supportedProductIds }
            }
            if (queriedSubscriptions.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
                error("A Google Play subscription payment is still pending. Complete or cancel it before starting another subscription.")
            }
            val allOwnedSubscriptions = queriedSubscriptions.filter {
                it.purchaseState == Purchase.PurchaseState.PURCHASED
            }
            subscriptionConflictMessage(
                requestedProductId = productId,
                ownedProductIds = allOwnedSubscriptions.flatMap { purchase -> purchase.productsList.map { it.productId } },
            )?.let(::error)
            val owned = allOwnedSubscriptions.filter { purchase ->
                purchase.productsList.any { it.productId == "directorx" }
            }
            if (owned.size > 1) {
                error("More than one Director X subscription is associated with this Play account. Manage existing subscriptions in Google Play before purchasing again.")
            }
            val current = owned.singleOrNull()
            if (current != null) {
                // Rebind/verify the currently owned Play token before selecting
                // immediate-upgrade versus deferred-downgrade replacement behavior.
                backend.restorePurchases(listOf(current.purchaseToken))
                refreshServerEntitlements()
            }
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
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            state.value = state.value.copy(busy = false, isError = true, message = error.message ?: "Purchase could not start.")
        }
    }

 
    suspend fun purchaseWatermarkFreeSubscription(activity: Activity) =
        checkoutMutex.withLock {
        if (state.value.busy) return@withLock
        try {
            ensureConnected()
            val uid = backend.ensureAnonymousUid()
            backend.preparePlayPurchaseAccount()
            refreshServerEntitlements()
            if (state.value.tier != SubscriptionTier.FREE || state.value.watermarkFreeExport) {
                error("Watermark-free export is already active on this account.")
            }
            loadOffers()
            val offer = state.value.watermarkOffer
                ?: error("The monthly watermark-free export plan is not currently available in Google Play.")
            val queriedSubscriptions = queryOwnedPurchases().filter { purchase ->
                purchase.purchaseState != Purchase.PurchaseState.UNSPECIFIED_STATE &&
                    purchase.productsList.any { it.productId in supportedProductIds }
            }
            if (queriedSubscriptions.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
                error("A Google Play subscription payment is still pending. Complete or cancel it before starting the watermark-free plan.")
            }
            val owned = queriedSubscriptions.filter {
                it.purchaseState == Purchase.PurchaseState.PURCHASED
            }
            subscriptionConflictMessage(
                requestedProductId = "watermark-free-export",
                ownedProductIds = owned.flatMap { purchase -> purchase.productsList.map { it.productId } },
            )?.let(::error)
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
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            state.value = state.value.copy(busy = false, isError = true, message = error.message ?: "Watermark-free subscription could not start.")
        }
    }

    suspend fun restore() {
        try {
            ensureConnected()
            refreshPlayPurchases()
            refreshServerEntitlements()
            state.value = state.value.copy(message = "Membership restoration checked with Google Play.", busy = false, isError = false)
        } catch (cancelled: CancellationException) {
            throw cancelled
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
        } catch (cancelled: CancellationException) {
            throw cancelled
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
        } catch (cancelled: CancellationException) {
            throw cancelled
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
        } catch (cancelled: CancellationException) {
            throw cancelled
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
                    else continuation.resumeWithException(IllegalStateException(failure.toString()))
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
                        continuation.resumeWithException(IllegalStateException(failure.toString()))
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
                } catch (cancelled: CancellationException) {
                    throw cancelled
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
                message = "Previous one-time pass payment is pending. Watermark-free export activates after Google confirms payment.",
                isError = false,
            )
            Purchase.PurchaseState.PURCHASED -> try {
                val verification = backend.verifyWatermarkRental(purchase.purchaseToken, allowAccountRestore)
                val rentalActive = verification["watermarkFreeExport"] as? Boolean == true
                refreshServerEntitlements()
                state.value = state.value.copy(
                    busy = false,
                    message = if (rentalActive) "Your previous watermark-free pass is verified."
                        else "The previous watermark-free pass has expired. The monthly plan is available from the export offer.",
                    isError = false,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                state.value = state.value.copy(
                    busy = false,
                    isError = true,
                    message = error.message ?: "Previous pass verification is pending. Restore purchases to retry.",
                )
            }
            else -> state.value = state.value.copy(busy = false, message = "Previous one-time pass purchase is not complete.")
        }
    }

    private suspend fun refreshServerEntitlements() {
        val server = try {
            val pem = deviceKey.publicKeyPem()
            val challenge = backend.createDeviceChallenge()
            val challengeId = challenge["challengeId"] as? String ?: error("Invalid device challenge.")
            val nonce = challenge["nonce"] as? String ?: error("Invalid device challenge.")
            backend.getEntitlements(pem, challengeId, deviceKey.signChallenge(nonce))
        } catch (cancelled: CancellationException) {
            throw cancelled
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
