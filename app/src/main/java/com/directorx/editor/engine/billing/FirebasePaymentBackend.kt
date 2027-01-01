package com.directorx.editor.engine.billing

import android.content.Context
import com.directorx.editor.BuildConfig
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class ServerEntitlement(
    val tier: SubscriptionTier,
    val expiresAt: String?,
    val serverTime: String?,
    val watermarkFreeExport: Boolean,
    val rentalExpiresAt: String?,
)

@Singleton
class FirebasePaymentBackend @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val app: FirebaseApp? = FirebaseApp.getApps(context).firstOrNull()
    private val auth: FirebaseAuth? = app?.let { FirebaseAuth.getInstance(it) }
    private val anonymousAuthMutex = Mutex()
    @Volatile private var accountDeleted = false
    private val functions: FirebaseFunctions? = app?.let {
        FirebaseFunctions.getInstance(it, BuildConfig.FIREBASE_FUNCTIONS_REGION)
    }

    val isConfigured: Boolean get() = auth != null && functions != null
    val isAccountDeleted: Boolean get() = accountDeleted

    suspend fun ensureAnonymousUid(): String = withContext(Dispatchers.IO) {
        if (accountDeleted) error("This anonymous account was deleted. Restart Director X to create a fresh identity.")
        val firebaseAuth = auth ?: error("Firebase payment services are not configured for this build.")
        anonymousAuthMutex.withLock {
            val user = firebaseAuth.currentUser
                ?: Tasks.await(firebaseAuth.signInAnonymously()).user
                ?: error("Anonymous Firebase sign-in did not return a customer identity.")
            // A cached UID alone does not prove that callable requests can authenticate.
            val token = Tasks.await(user.getIdToken(false)).token
            if (token.isNullOrBlank()) {
                error("Firebase signed in but did not provide an ID token. Check Firebase Authentication configuration.")
            }
            if (firebaseAuth.currentUser?.uid != user.uid) {
                error("Firebase customer identity changed during authentication. Retry the subscription page.")
            }
            user.uid
        }
    }

    suspend fun obfuscatedAccountId(uid: String): String = withContext(Dispatchers.Default) {
        MessageDigest.getInstance("SHA-256")
            .digest("directorx:$uid".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    suspend fun preparePlayPurchaseAccount(): Map<*, *> = call(
        "preparePlayPurchaseAccount",
        emptyMap(),
    )

    suspend fun verifyPurchase(purchaseToken: String): Map<*, *> = call(
        "verifyPlayPurchase",
        mapOf("purchaseToken" to purchaseToken),
    )

    suspend fun restorePurchases(purchaseTokens: List<String>): Map<*, *> = call(
        "restorePlayPurchases",
        mapOf("purchaseTokens" to purchaseTokens),
    )

    suspend fun getEntitlements(
        devicePublicKeyPem: String? = null,
        challengeId: String? = null,
        signature: String? = null,
    ): ServerEntitlement {
        val proof = if (devicePublicKeyPem != null && challengeId != null && signature != null) {
            mapOf(
                "devicePublicKeyPem" to devicePublicKeyPem,
                "challengeId" to challengeId,
                "signature" to signature,
            )
        } else emptyMap()
        val result = call("getMyEntitlements", proof)
        val tier = when (result["tier"] as? String) {
            "PLUS" -> SubscriptionTier.PLUS
            "PRO" -> SubscriptionTier.PRO
            else -> SubscriptionTier.FREE
        }
        return ServerEntitlement(
            tier = tier,
            expiresAt = result["expiresAt"] as? String,
            serverTime = result["serverTime"] as? String,
            watermarkFreeExport = result["watermarkFreeExport"] as? Boolean ?: (tier >= SubscriptionTier.PLUS),
            rentalExpiresAt = result["rentalExpiresAt"] as? String,
        )
    }

    suspend fun verifyWatermarkRental(purchaseToken: String, allowRestore: Boolean = false): Map<*, *> = call(
        "verifyWatermarkFreeRental",
        mapOf("purchaseToken" to purchaseToken, "allowRestore" to allowRestore),
    )

    suspend fun prepareWatermarkRentalRepurchase(): Boolean {
        val result = call("prepareWatermarkRentalRepurchase", emptyMap())
        return result["activeRental"] as? Boolean ?: false
    }

    suspend fun createDeviceChallenge(): Map<*, *> =
        call("createDeviceChallenge", emptyMap<String, Any>())

    suspend fun redeemSecretCode(
        code: String,
        devicePublicKeyPem: String,
        challengeId: String,
        signature: String,
    ): Map<*, *> = call(
        "redeemSecretCode",
        mapOf(
            "code" to code,
            "devicePublicKeyPem" to devicePublicKeyPem,
            "challengeId" to challengeId,
            "signature" to signature,
        ),
    )

    suspend fun isAdministrator(): Boolean = withContext(Dispatchers.IO) {
        val current = auth?.currentUser ?: return@withContext false
        val token = Tasks.await(current.getIdToken(false)).claims
        token["admin"] == true
    }

    suspend fun generateSecretCodes(
        tier: String,
        durationDays: Int,
        count: Int,
    ): List<String> {
        val result = call(
            "adminGenerateSecretCodes",
            mapOf("tier" to tier, "durationDays" to durationDays, "count" to count),
        )
        return (result["codes"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
    }

    suspend fun revokeSecretCode(code: String) {
        call("adminRevokeSecretCode", mapOf("code" to code))
    }

    suspend fun deleteMyAccountData() {
        call("deleteMyAccountData", emptyMap())
        auth?.signOut()
        accountDeleted = true
    }

    private suspend fun call(name: String, data: Map<String, Any>): Map<*, *> =
        withContext(Dispatchers.IO) {
            val firebaseFunctions = functions
                ?: error("Firebase payment services are not configured for this build.")
            ensureAnonymousUid()
            val result = Tasks.await(firebaseFunctions.getHttpsCallable(name).call(data)).data
            result as? Map<*, *> ?: error("Payment service returned an invalid response.")
        }
}
