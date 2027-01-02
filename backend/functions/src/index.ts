import { createHash, randomBytes, createPublicKey, verify as verifySignature } from "node:crypto";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, Timestamp, getFirestore } from "firebase-admin/firestore";
import { deleteAccountDataForUid } from "./accountDeletion.js";
import { onMessagePublished } from "firebase-functions/v2/pubsub";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { defineString } from "firebase-functions/params";
import { google } from "googleapis";
import { configuredTier, isWatermarkFreeSubscription, isSupportedWatermarkRentalOption, isVoidedPurchaseToken, maxTier, nextRateLimitWindow, PACKAGE_NAME, parsePlayRtdnPayload, stateHasAccess, validCodeCount, validDurationDays, normalizeSecretCode, type PaidTier } from "./domain.js";

initializeApp();
const db = getFirestore();
const packageName = defineString("PLAY_PACKAGE_NAME", { default: PACKAGE_NAME });
const rtdnTopic = defineString("PLAY_RTDN_TOPIC", { default: "directorx-play-rtdn" });
const FUNCTION_REGION = "us-central1";
const PLAY_SCOPE = "https://www.googleapis.com/auth/androidpublisher";
const hash = (value: string) => createHash("sha256").update(value, "utf8").digest("hex");
function userUid(req: { auth?: { uid: string; token: Record<string, unknown> } | null }): string {
  if (!req.auth?.uid) throw new HttpsError("unauthenticated", "Sign in to continue.");
  return req.auth.uid;
}
function adminUid(req: { auth?: { uid: string; token: Record<string, unknown> } | null }): string {
  const uid = userUid(req);
  if (req.auth?.token.admin !== true) throw new HttpsError("permission-denied", "Administrator access is required.");
  return uid;
}
function requiredString(value: unknown, max: number): string {
  if (typeof value !== "string" || value.trim().length < 1 || value.length > max) {
    throw new HttpsError("invalid-argument", "A required value is invalid.");
  }
  return value.trim();
}
async function playApi() {
  const auth = new google.auth.GoogleAuth({ scopes: [PLAY_SCOPE] });
  return google.androidpublisher({ version: "v3", auth });
}
function codeValue() { return randomBytes(18).toString("base64url").toUpperCase(); }
function grantView(g: FirebaseFirestore.DocumentData) {
  return { tier: g.tier, source: g.source, status: g.status, expiresAt: g.expiresAt?.toDate?.().toISOString?.() ?? null };
}

async function bindPlayAccountUid(uid: string): Promise<string> {
  const obfuscatedAccountId = hash(`directorx:${uid}`).slice(0, 64);
  const ref = db.collection("playAccountBindings").doc(obfuscatedAccountId);
  await db.runTransaction(async (tx) => {
    const prior = await tx.get(ref);
    if (prior.exists && prior.data()?.uid !== uid) {
      throw new HttpsError("already-exists", "This Play account identifier is already bound to another Director X account.");
    }
    tx.set(ref, {
      uid, obfuscatedAccountId, preparedForPurchase: true,
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
  });
  return obfuscatedAccountId;
}

export const preparePlayPurchaseAccount = onCall({ region: FUNCTION_REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
  const uid = userUid(request);
  return { obfuscatedAccountId: await bindPlayAccountUid(uid) };
});

async function verifyAndStorePurchase(token: string, uid: string, allowRestore = false) {
  if (token.length < 20 || token.length > 4096) throw new HttpsError("invalid-argument", "Purchase token is malformed.");
  const tokenHash = hash(token);
  const api = await playApi();
  const response = await api.purchases.subscriptionsv2.get({ packageName: packageName.value(), token });
  const purchase = response.data;
  const expectedAccountId = hash(`directorx:${uid}`).slice(0, 64);
  const returnedAccountId = purchase.externalAccountIdentifiers?.obfuscatedExternalAccountId ?? null;
  if (!returnedAccountId) {
    throw new HttpsError("permission-denied", "Google Play did not return the required obfuscated customer identifier.");
  }
  if (returnedAccountId !== expectedAccountId && !allowRestore) {
    throw new HttpsError("permission-denied", "The Play purchase is not bound to this customer identity. Use purchase restoration if this is a previous installation.");
  }
  const lineItems = purchase.lineItems ?? [];
  // Treat Play's live subscription catalogue as authoritative for the watermark
  // plan cadence. A client-side P1M filter alone must not let a differently
  // configured or accidentally tagged annual base plan grant the monthly add-on.
  const monthlyWatermarkBasePlanIds = new Set<string>();
  if (lineItems.some((line) => line.productId === "watermark-free-export")) {
    const watermarkCatalogue = await api.monetization.subscriptions.get({
      packageName: packageName.value(),
      productId: "watermark-free-export",
    });
    for (const basePlan of watermarkCatalogue.data.basePlans ?? []) {
      const basePlanId = basePlan.basePlanId;
      if (typeof basePlanId === "string" &&
          basePlan.autoRenewingBasePlanType?.billingPeriodDuration === "P1M") {
        monthlyWatermarkBasePlanIds.add(basePlanId);
      }
    }
  }
  const deferredReplacement = lineItems.some((line) =>
    Boolean(line.deferredItemReplacement) || line.itemReplacement?.replacementMode === "DEFERRED");
  const configuredItems = lineItems.flatMap((line) => {
    const basePlanId = line.offerDetails?.basePlanId;
    const tier = configuredTier(line.productId, basePlanId);
    const watermarkFree = isWatermarkFreeSubscription(
      line.productId, basePlanId, line.offerDetails?.offerTags, monthlyWatermarkBasePlanIds,
    );
    const expiry = line.expiryTime;
    const expiryMs = expiry ? Date.parse(expiry) : Number.NaN;
    return (tier !== null || watermarkFree) && typeof line.productId === "string" &&
      typeof basePlanId === "string" && Number.isFinite(expiryMs)
      ? [{ tier, watermarkFree, productId: line.productId, basePlanId, expiry, expiryMs }]
      : [];
  });
  if (configuredItems.length === 0) {
    throw new HttpsError("permission-denied", "This purchase does not contain a configured Director X subscription product and base plan.");
  }
  const eligible = configuredItems.filter((item) => item.expiryMs > Date.now());
  const hasAccess = stateHasAccess(purchase.subscriptionState);
  const tierItems = eligible.filter((item) => item.tier !== null);
  const watermarkItems = eligible.filter((item) => item.watermarkFree);
  const tier: PaidTier | null = hasAccess && tierItems.length
    ? (tierItems.some((x) => x.tier === "PRO") ? "PRO" : "PLUS") : null;
  const expiryMs = tierItems.length ? Math.max(...tierItems.map((x) => x.expiryMs)) : 0;
  const expiresAt = expiryMs > 0 ? Timestamp.fromMillis(expiryMs) : null;
  const watermarkExpiryMs = hasAccess && watermarkItems.length
    ? Math.max(...watermarkItems.map((x) => x.expiryMs)) : 0;
  const watermarkFreeExportExpiresAt = watermarkExpiryMs > 0
    ? Timestamp.fromMillis(watermarkExpiryMs) : null;
  const purchaseRef = db.collection("purchases").doc(tokenHash);
  const voidedTokenRef = db.collection("voidedPurchaseTokens").doc(tokenHash);
  const accountBindingRef = db.collection("playAccountBindings").doc(returnedAccountId);
  const linkedHash = purchase.linkedPurchaseToken ? hash(purchase.linkedPurchaseToken) : null;
  const linkedRef = linkedHash ? db.collection("purchases").doc(linkedHash) : null;
  let effectiveTier: PaidTier | null = tier;
  let effectiveExpiry = expiresAt;
  let effectiveWatermarkFreeExport = watermarkFreeExportExpiresAt !== null;
  await db.runTransaction(async (tx) => {
    const prior = await tx.get(purchaseRef);
    const voidedToken = await tx.get(voidedTokenRef);
    const linkedPrior = linkedRef ? await tx.get(linkedRef) : null;
    const accountBinding = await tx.get(accountBindingRef);
    const boundUid = accountBinding.data()?.uid;
    // A terminal void tombstone wins over any delayed client restore or RTDN
    // refresh. Return a Free result without rebinding the token to a new UID.
    if (prior.data()?.status === "account_deleted") {
      throw new HttpsError("permission-denied", "This purchase was permanently unlinked when its Director X account was deleted.");
    }
    if (isVoidedPurchaseToken(voidedToken.exists, prior.data()?.voidedAt)) {
      effectiveTier = null;
      effectiveExpiry = null;
      effectiveWatermarkFreeExport = false;
      return;
    }
    if (returnedAccountId !== expectedAccountId) {
      const priorOwner = prior.data()?.uid;
      if (!allowRestore || !accountBinding.exists || typeof priorOwner !== "string" ||
          boundUid !== priorOwner || prior.data()?.obfuscatedAccountId !== returnedAccountId) {
        throw new HttpsError("permission-denied", "This Play purchase is not bound to a previously verified Director X account.");
      }
    } else if (accountBinding.exists && boundUid !== uid) {
      throw new HttpsError("already-exists", "This Play account identifier is already associated with another customer.");
    }
    if (prior.exists && prior.data()?.uid !== uid) {
      const priorAccountId = prior.data()?.obfuscatedAccountId;
      if (!allowRestore || priorAccountId !== returnedAccountId || boundUid !== prior.data()?.uid) {
        throw new HttpsError("already-exists", "This purchase is already associated with another customer identity.");
      }
    }
    // Replaced and voided tokens are terminal. A delayed duplicate RTDN or
    // client restore must never revive a refunded/revoked subscription.
    // A replaced token is terminal even if a delayed/duplicate RTDN arrives.
    if (prior.data()?.supersededByTokenHash) {
      effectiveTier = null;
      effectiveExpiry = null;
      effectiveWatermarkFreeExport = false;
    }
    if (linkedRef && linkedPrior?.exists) {
      const linkedOwner = linkedPrior.data()?.uid;
      if (linkedOwner !== uid &&
          (!allowRestore || !returnedAccountId || linkedPrior.data()?.obfuscatedAccountId !== returnedAccountId)) {
        throw new HttpsError("already-exists", "The linked purchase belongs to another customer identity.");
      }
      const linkedPatch: Record<string, unknown> = { updatedAt: FieldValue.serverTimestamp() };
      if (linkedOwner !== uid) linkedPatch.uid = uid;
      if (!deferredReplacement) linkedPatch.supersededByTokenHash = tokenHash;
      tx.set(linkedRef, linkedPatch, { merge: true });
      const oldGrantPatch: Record<string, unknown> = { updatedAt: FieldValue.serverTimestamp() };
      if (linkedOwner !== uid) oldGrantPatch.uid = uid;
      if (!deferredReplacement) oldGrantPatch.status = "replaced";
      tx.set(db.collection("entitlements").doc(`play_${linkedHash}`), oldGrantPatch, { merge: true });
    }
    tx.set(accountBindingRef, {
      uid, obfuscatedAccountId: returnedAccountId, updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    tx.set(purchaseRef, {
      uid, token, packageName: packageName.value(),
      obfuscatedAccountId: returnedAccountId,
      productIds: eligible.map((x) => x.productId),basePlanIds: eligible.map((x) => x.basePlanId),
      subscriptionState: purchase.subscriptionState ?? "UNKNOWN",
      acknowledgementState: purchase.acknowledgementState ?? "UNKNOWN",
      status: "active",
      tier: effectiveTier ?? "FREE", expiresAt: effectiveExpiry,
      watermarkFreeExport: effectiveWatermarkFreeExport,
      watermarkFreeExportExpiresAt: effectiveWatermarkFreeExport ? watermarkFreeExportExpiresAt : null,
      linkedPurchaseTokenHash: linkedHash,
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    tx.set(db.collection("entitlements").doc(`play_${tokenHash}`), {
      uid, tier: effectiveTier ?? "FREE", source: "google_play", sourceId: tokenHash,
      status: effectiveTier || effectiveWatermarkFreeExport ? "active" : "inactive",
      expiresAt: effectiveExpiry ?? (effectiveWatermarkFreeExport ? watermarkFreeExportExpiresAt : null),
      watermarkFreeExport: effectiveWatermarkFreeExport,
      watermarkFreeExportExpiresAt: effectiveWatermarkFreeExport ? watermarkFreeExportExpiresAt : null,
      updatedAt: FieldValue.serverTimestamp(),
    });
    // Stable event identity makes RTDN and client retries idempotent in the audit log too.
    const eventId = `${tokenHash}_${purchase.subscriptionState ?? "UNKNOWN"}_${expiryMs}`;
    tx.set(db.collection("subscriptionEvents").doc(eventId), {
      uid, tokenHash, state: purchase.subscriptionState ?? "UNKNOWN",
      tier: effectiveTier ?? "FREE", updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
  });
  if ((effectiveTier || effectiveWatermarkFreeExport) &&
      purchase.acknowledgementState !== "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED") {
    const item = eligible.find((x) => x.tier === effectiveTier) ??
      eligible.find((x) => x.watermarkFree);
    if (item) await api.purchases.subscriptions.acknowledge({
      packageName: packageName.value(), subscriptionId: item.productId, token,
      requestBody: { developerPayload: "directorx-server-verified" },
    });
  }
  return {
    tier: effectiveTier ?? "FREE",
    state: purchase.subscriptionState ?? "UNKNOWN",
    expiresAt: effectiveExpiry?.toDate().toISOString() ?? null,
    watermarkFreeExport: effectiveWatermarkFreeExport,
    watermarkFreeExportExpiresAt: effectiveWatermarkFreeExport ? watermarkFreeExportExpiresAt?.toDate().toISOString() ?? null : null,
  };
}


const WATERMARK_RENTAL_PRODUCT = "watermark_free_export";
const WATERMARK_RENTAL_OPTION = "rent";
const WATERMARK_RENTAL_MILLIS = 72 * 60 * 60 * 1000;

/**
 * Verify a Google Play rent purchase using ProductPurchaseV2. The rental clock
 * starts at Google's purchaseCompletionTime (not the device clock). We keep
 * the purchase unconsumed for the 72-hour entitlement window so Play can
 * restore it on reinstall; after expiry the backend consumes it to permit
 * another rental. Acknowledge immediately after the entitlement is recorded.
 */
async function verifyAndStoreWatermarkRental(token: string, uid: string, allowRestore = false) {
  if (token.length < 20 || token.length > 4096) throw new HttpsError("invalid-argument", "Rental purchase token is malformed.");
  const tokenHash = hash(token);
  const api = await playApi();
  // Read the live Play catalogue too: do not grant 72 hours if the active
  // purchase option was changed, paused, or given a delayed expiration window.
  const catalogue = await api.monetization.onetimeproducts.get({
    packageName: packageName.value(), productId: WATERMARK_RENTAL_PRODUCT,
  });
  const response = await api.purchases.productsv2.getproductpurchasev2({
    packageName: packageName.value(), token,
  });
  const purchase = response.data;
  if (purchase.purchaseStateContext?.purchaseState !== "PURCHASED") {
    throw new HttpsError("failed-precondition", "The Google Play rental payment is not completed.");
  }
  const line = (purchase.productLineItem ?? []).find((item) => {
    const optionId = item.productOfferDetails?.purchaseOptionId;
    return item.productId === WATERMARK_RENTAL_PRODUCT &&
      (optionId === WATERMARK_RENTAL_OPTION
        ? Boolean(item.productOfferDetails?.rentOfferDetails)
        : optionId === "buy" && !item.productOfferDetails?.rentOfferDetails);
  });
  if (!line) throw new HttpsError("permission-denied", "This purchase is not the configured 72-hour watermark-free pass.");
  const purchaseOptionId = line.productOfferDetails?.purchaseOptionId;
  const configuredOption = (catalogue.data.purchaseOptions ?? []).find(
    (option) => option.purchaseOptionId === purchaseOptionId,
  );
  const rentalPeriod = configuredOption?.rentOption?.rentalPeriod ?? null;
  const expirationPeriod = configuredOption?.rentOption?.expirationPeriod ?? null;
  if (configuredOption?.state !== "ACTIVE" ||
      !isSupportedWatermarkRentalOption(purchaseOptionId, rentalPeriod, expirationPeriod) ||
      (purchaseOptionId === "buy" && !configuredOption.buyOption)) {
    throw new HttpsError("failed-precondition", "The Play Console must have an active 72-hour rent option or an active one-time buy option for watermark_free_export.");
  }
  const expectedAccountId = hash(`directorx:${uid}`).slice(0, 64);
  const returnedAccountId = purchase.obfuscatedExternalAccountId ?? null;
  if (!returnedAccountId) {
    throw new HttpsError("permission-denied", "Google Play did not return the required obfuscated customer identifier.");
  }
  if (returnedAccountId !== expectedAccountId && !allowRestore) {
    throw new HttpsError("permission-denied", "The rental is not bound to this Director X customer identity.");
  }
  const completedAtMs = purchase.purchaseCompletionTime ? Date.parse(purchase.purchaseCompletionTime) : Number.NaN;
  if (!Number.isFinite(completedAtMs) || completedAtMs <= 0 || completedAtMs > Date.now() + 5 * 60_000) {
    throw new HttpsError("failed-precondition", "Google Play has not supplied a valid completed rental timestamp.");
  }
  const startedAt = Timestamp.fromMillis(completedAtMs);
  const expiresAt = Timestamp.fromMillis(completedAtMs + WATERMARK_RENTAL_MILLIS);
  const purchaseRef = db.collection("purchases").doc(tokenHash);
  const voidedRef = db.collection("voidedPurchaseTokens").doc(tokenHash);
  const bindingRef = db.collection("playAccountBindings").doc(returnedAccountId);
  const rentalLockRef = db.collection("rentalLocks").doc(uid);
  let granted = false;
  await db.runTransaction(async (tx) => {
    const [prior, voided, binding, rentalLock] = await Promise.all([
      tx.get(purchaseRef), tx.get(voidedRef), tx.get(bindingRef), tx.get(rentalLockRef),
    ]);
    if (prior.data()?.status === "account_deleted") {
      throw new HttpsError("permission-denied", "This rental was permanently unlinked when its Director X account was deleted.");
    }
    if (voided.exists || prior.data()?.voidedAt) {
      throw new HttpsError("permission-denied", "This rental purchase has been refunded or revoked.");
    }
    const boundUid = binding.data()?.uid;
    if (returnedAccountId !== expectedAccountId) {
      const priorOwner = prior.data()?.uid;
      if (!allowRestore || !binding.exists || typeof priorOwner !== "string" ||
          boundUid !== priorOwner || prior.data()?.obfuscatedAccountId !== returnedAccountId) {
        throw new HttpsError("permission-denied", "This rental is not bound to a previously verified Director X account.");
      }
    } else if (binding.exists && boundUid !== uid) {
      throw new HttpsError("already-exists", "This Google Play account is already associated with another Director X account.");
    }
    if (prior.exists && prior.data()?.uid !== uid) {
      if (!allowRestore || prior.data()?.obfuscatedAccountId !== returnedAccountId || boundUid !== prior.data()?.uid) {
        throw new HttpsError("already-exists", "This rental purchase is already associated with another customer.");
      }
    }
    const status = expiresAt.toMillis() > Date.now() ? "active" : "expired";
    const lockedTokenHash = rentalLock.data()?.tokenHash;
    const lockExpiry = rentalLock.data()?.expiresAt;
    if (status === "active" && rentalLock.exists &&
        lockedTokenHash !== tokenHash &&
        lockExpiry instanceof Timestamp && lockExpiry.toMillis() > Date.now()) {
      throw new HttpsError("failed-precondition", "Another 72-hour rental is already active on this Director X account.");
    }
    tx.set(bindingRef, { uid, obfuscatedAccountId: returnedAccountId, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    tx.set(purchaseRef, {
      uid, token, packageName: packageName.value(), obfuscatedAccountId: returnedAccountId,
      productIds: [WATERMARK_RENTAL_PRODUCT], purchaseOptionId,
      productType: "INAPP", status, startedAt, expiresAt,
      purchaseCompletionTime: purchase.purchaseCompletionTime,
      acknowledgementState: purchase.acknowledgementState ?? "UNKNOWN",
      consumptionState: line.productOfferDetails?.consumptionState ?? "CONSUMPTION_STATE_UNSPECIFIED",
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    tx.set(db.collection("entitlements").doc(`rental_${tokenHash}`), {
      uid, tier: "FREE", source: "google_play_rental", sourceId: tokenHash,
      status, startedAt, expiresAt, updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    if (status === "active") {
      tx.set(rentalLockRef, { uid, tokenHash, expiresAt, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    } else if (lockedTokenHash === tokenHash) {
      tx.delete(rentalLockRef);
    }
    granted = status === "active";
  });
  if (expiresAt.toMillis() <= Date.now()) {
    await consumeWatermarkRentalToken(token);
    await db.runTransaction(async (tx) => {
      const lock = await tx.get(rentalLockRef);
      tx.set(purchaseRef, { status: "consumed", consumptionState: "CONSUMPTION_STATE_CONSUMED", updatedAt: FieldValue.serverTimestamp() }, { merge: true });
      tx.set(db.collection("entitlements").doc(`rental_${tokenHash}`), {
        status: "expired", consumedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
      }, { merge: true });
      if (lock.data()?.tokenHash === tokenHash) tx.delete(rentalLockRef);
    });
  } else if (purchase.acknowledgementState !== "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED") {
    await api.purchases.products.acknowledge({
      packageName: packageName.value(), productId: WATERMARK_RENTAL_PRODUCT, token,
      requestBody: { developerPayload: "directorx-rental-server-verified" },
    });
  }
  return {
    watermarkFreeExport: granted,
    rentalExpiresAt: expiresAt.toDate().toISOString(),
    serverTime: new Date().toISOString(),
  };
}

async function consumeWatermarkRentalToken(token: string): Promise<void> {
  const api = await playApi();
  const current = await api.purchases.productsv2.getproductpurchasev2({
    packageName: packageName.value(), token,
  });
  const currentLine = (current.data.productLineItem ?? []).find((item) =>
    item.productId === WATERMARK_RENTAL_PRODUCT &&
    (item.productOfferDetails?.purchaseOptionId === WATERMARK_RENTAL_OPTION ||
      item.productOfferDetails?.purchaseOptionId === "buy"));
  if (!currentLine || current.data.purchaseStateContext?.purchaseState !== "PURCHASED") {
    throw new HttpsError("failed-precondition", "The rental is no longer in a consumable purchased state.");
  }
  if (currentLine.productOfferDetails?.consumptionState === "CONSUMPTION_STATE_CONSUMED") return;
  try {
    await api.purchases.products.consume({
      packageName: packageName.value(), productId: WATERMARK_RENTAL_PRODUCT, token,
    });
  } catch (error) {
    // A previous request may have succeeded while its Firestore write failed.
    // Re-read Play before treating a repeated consume response as a failure.
    const after = await api.purchases.productsv2.getproductpurchasev2({
      packageName: packageName.value(), token,
    });
    const afterLine = (after.data.productLineItem ?? []).find((item) =>
      item.productId === WATERMARK_RENTAL_PRODUCT &&
      (item.productOfferDetails?.purchaseOptionId === WATERMARK_RENTAL_OPTION ||
        item.productOfferDetails?.purchaseOptionId === "buy"));
    if (afterLine?.productOfferDetails?.consumptionState !== "CONSUMPTION_STATE_CONSUMED") throw error;
  }
}

async function consumeExpiredWatermarkRentals(uid: string): Promise<number> {
  const now = Timestamp.now();
  const customerGrants = await db.collection("entitlements")
    .where("uid", "==", uid)
    .limit(100).get();
  const expired = {
    docs: customerGrants.docs.filter((doc) => {
      const grant = doc.data();
      return grant.source === "google_play_rental" && grant.status === "active" &&
        grant.expiresAt instanceof Timestamp && grant.expiresAt.toMillis() <= now.toMillis();
    }).slice(0, 20),
    get empty() { return this.docs.length === 0; },
  };
  if (expired.empty) return 0;
  let consumed = 0;
  for (const grant of expired.docs) {
    const tokenHash = grant.data().sourceId;
    if (typeof tokenHash !== "string") continue;
    const purchaseRef = db.collection("purchases").doc(tokenHash);
    const purchase = await purchaseRef.get();
    const token = purchase.data()?.token;
    if (typeof token !== "string" || purchase.data()?.status === "account_deleted") continue;
    await consumeWatermarkRentalToken(token);
    const rentalLockRef = db.collection("rentalLocks").doc(uid);
    await db.runTransaction(async (tx) => {
      const [fresh, lock] = await Promise.all([tx.get(purchaseRef), tx.get(rentalLockRef)]);
      if (fresh.exists && fresh.data()?.uid === uid) {
        tx.set(purchaseRef, { status: "consumed", consumptionState: "CONSUMPTION_STATE_CONSUMED", updatedAt: FieldValue.serverTimestamp() }, { merge: true });
        tx.set(grant.ref, { status: "expired", consumedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp() }, { merge: true });
        if (lock.data()?.tokenHash === tokenHash) tx.delete(rentalLockRef);
      }
    });
    consumed++;
  }
  return consumed;
}

export const verifyWatermarkFreeRental = onCall({ region: FUNCTION_REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
  const uid = userUid(request);
  const result = await verifyAndStoreWatermarkRental(
    requiredString(request.data?.purchaseToken, 4096), uid, request.data?.allowRestore === true,
  );
  return { ...result, consumedExpiredRentals: await consumeExpiredWatermarkRentals(uid) };
});

export const prepareWatermarkRentalRepurchase = onCall({ region: FUNCTION_REGION, enforceAppCheck: true, maxInstances: 10 }, async (request) => {
  const uid = userUid(request);
  const consumed = await consumeExpiredWatermarkRentals(uid);
  const [customerGrants, rentalLock] = await Promise.all([
    db.collection("entitlements").where("uid", "==", uid).limit(100).get(),
    db.collection("rentalLocks").doc(uid).get(),
  ]);
  const lockExpiry = rentalLock.data()?.expiresAt;
  const activeRental = (lockExpiry instanceof Timestamp && lockExpiry.toMillis() > Date.now()) ||
    customerGrants.docs.some((doc) => {
      const grant = doc.data();
      return grant.source === "google_play_rental" && grant.status === "active" &&
        grant.expiresAt instanceof Timestamp && grant.expiresAt.toMillis() > Date.now();
    });
  return { consumedExpiredRentals: consumed, activeRental };
});

export const verifyPlayPurchase = onCall({ region: FUNCTION_REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
  const uid = userUid(request);
  return verifyAndStorePurchase(requiredString(request.data?.purchaseToken, 4096), uid);
});

export const restorePlayPurchases = onCall({ region: FUNCTION_REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
  const uid = userUid(request);
  const input = request.data?.purchaseTokens;
  if (!Array.isArray(input) || input.length > 20) throw new HttpsError("invalid-argument", "Invalid restore request.");
  const tokens = [...new Set(input.map((v) => requiredString(v, 4096)))];
  const purchases = [];
  for (const token of tokens) purchases.push(await verifyAndStorePurchase(token, uid, true));
  return { purchases, tier: maxTier(purchases.map((p) => p.tier === "PLUS" || p.tier === "PRO" ? p.tier : null)) };
});

async function verifyDeviceProof(
  uid: string,
  publicKeyPem: unknown,
  challengeId: unknown,
  signature: unknown,
): Promise<string | null> {
  try {
    const pem = requiredString(publicKeyPem, 4096);
    const challenge = requiredString(challengeId, 128);
    const signed = requiredString(signature, 2048);
    const key = createPublicKey(pem);
    if (key.asymmetricKeyType !== "ec" || key.asymmetricKeyDetails?.namedCurve !== "prime256v1") return null;
    const challengeRef = db.collection("deviceChallenges").doc(hash(challenge));
    const snapshot = await challengeRef.get();
    if (!snapshot.exists || snapshot.data()?.uid !== uid) return null;
    const record = snapshot.data()!;
    if (record.consumed || !(record.expiresAt instanceof Timestamp) || record.expiresAt.toMillis() <= Date.now()) return null;
    if (!verifySignature("sha256", Buffer.from(record.nonce, "utf8"), key, Buffer.from(signed, "base64"))) return null;
    await db.runTransaction(async (tx) => {
      const fresh = await tx.get(challengeRef);
      const value = fresh.data();
      if (!fresh.exists || value?.uid !== uid || value.consumed ||
          !(value.expiresAt instanceof Timestamp) || value.expiresAt.toMillis() <= Date.now()) {
        throw new Error("Device challenge expired or already consumed.");
      }
      tx.update(challengeRef, { consumed: true });
    });
    return hash(key.export({ type: "spki", format: "der" }).toString("base64"));
  } catch {
    // Invalid device proof withholds code grants but must not block independently
    // verified Google Play subscription grants.
    return null;
  }
}

export const getMyEntitlements = onCall({ region: FUNCTION_REGION, enforceAppCheck: true }, async (request) => {
  const uid = userUid(request);
  const snapshot = await db.collection("entitlements").where("uid", "==", uid).get();
  const deviceKeyHash = await verifyDeviceProof(
    uid,
    request.data?.devicePublicKeyPem,
    request.data?.challengeId,
    request.data?.signature,
  );
  const now = Timestamp.now();
  const grants = snapshot.docs.map((d) => d.data()).filter((g) =>
    g.status === "active" && g.expiresAt instanceof Timestamp && g.expiresAt.toMillis() > now.toMillis() &&
    (g.source !== "secret_code" || (deviceKeyHash !== null && g.deviceKeyHash === deviceKeyHash)));
  const subscriptionGrants = grants.filter((g) => g.source !== "google_play_rental");
  const tier = maxTier(subscriptionGrants.map((g) => g.tier === "PLUS" || g.tier === "PRO" ? g.tier : null));
  const tierGrants = subscriptionGrants.filter((g) => (g.tier === "PLUS" || g.tier === "PRO") && g.tier === tier);
  const latestExpiry = tierGrants.reduce((latest, grant) =>
    grant.expiresAt.toMillis() > latest ? grant.expiresAt.toMillis() : latest, 0);
  const rental = grants
    .filter((g) => g.source === "google_play_rental")
    .sort((a, b) => b.expiresAt.toMillis() - a.expiresAt.toMillis())[0];
  const watermarkSubscription = grants
    .filter((g) => g.watermarkFreeExport === true &&
      g.watermarkFreeExportExpiresAt instanceof Timestamp &&
      g.watermarkFreeExportExpiresAt.toMillis() > now.toMillis())
    .sort((a, b) => b.watermarkFreeExportExpiresAt.toMillis() - a.watermarkFreeExportExpiresAt.toMillis())[0];
  const watermarkFreeExport = tier !== "FREE" || Boolean(rental) || Boolean(watermarkSubscription);
  const watermarkFreeExportExpiry = watermarkSubscription?.watermarkFreeExportExpiresAt ??
    rental?.expiresAt ?? null;
  return {
    tier,
    expiresAt: latestExpiry > 0 ? new Date(latestExpiry).toISOString() : null,
    watermarkFreeExport,
    rentalExpiresAt: watermarkFreeExportExpiry?.toDate?.().toISOString?.() ?? null,
    grants: grants.map(grantView), serverTime: now.toDate().toISOString(),
  };
});

export const createDeviceChallenge = onCall({ region: FUNCTION_REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
  const uid = userUid(request);
  const nowMs = Date.now();
  const challengeId = randomBytes(24).toString("base64url");
  const nonce = randomBytes(32).toString("base64url");
  const challengeRef = db.collection("deviceChallenges").doc(hash(challengeId));
  const rateRef = db.collection("redemptionRateLimits").doc(uid);
  await db.runTransaction(async (tx) => {
    const rate = await tx.get(rateRef);
    const prior = rate.data();
    const windowStart = prior?.challengeWindowStart instanceof Timestamp
      ? prior.challengeWindowStart.toMillis() : null;
    const next = nextRateLimitWindow(windowStart, Number(prior?.challengeCount ?? 0), nowMs, 5 * 60_000, 30);
    if (!next) throw new HttpsError("resource-exhausted", "Too many device challenges. Try again in a few minutes.");
    tx.set(rateRef, {
      challengeWindowStart: Timestamp.fromMillis(next.windowStartMs),
      challengeCount: next.count,
      expiresAt: Timestamp.fromMillis(nowMs + 2 * 86_400_000),
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    tx.create(challengeRef, {
      uid, nonce, consumed: false, createdAt: FieldValue.serverTimestamp(),
      expiresAt: Timestamp.fromMillis(nowMs + 5 * 60_000),
    });
  });
  return { challengeId, nonce };
});

export const redeemSecretCode = onCall({ region: FUNCTION_REGION, enforceAppCheck: true, maxInstances: 20 }, async (request) => {
  const uid = userUid(request);
  const code = normalizeSecretCode(requiredString(request.data?.code, 128));
  const pem = requiredString(request.data?.devicePublicKeyPem, 4096);
  const challengeId = requiredString(request.data?.challengeId, 128);
  const signature = requiredString(request.data?.signature, 2048);
  let key: ReturnType<typeof createPublicKey>;
  try { key = createPublicKey(pem); } catch { throw new HttpsError("invalid-argument", "Device public key is invalid."); }
  if (key.asymmetricKeyType !== "ec" || key.asymmetricKeyDetails?.namedCurve !== "prime256v1") {
    throw new HttpsError("invalid-argument", "Device key must use P-256 ECDSA.");
  }
  const challengeRef = db.collection("deviceChallenges").doc(hash(challengeId));
  const challengeSnap = await challengeRef.get();
  if (!challengeSnap.exists || challengeSnap.data()?.uid !== uid) throw new HttpsError("permission-denied", "Device challenge is invalid.");
  const challenge = challengeSnap.data()!;
  if (challenge.consumed || !(challenge.expiresAt instanceof Timestamp) || challenge.expiresAt.toMillis() <= Date.now()) {
    throw new HttpsError("deadline-exceeded", "Device challenge expired. Try again.");
  }
  if (!verifySignature("sha256", Buffer.from(challenge.nonce, "utf8"), key, Buffer.from(signature, "base64"))) {
    throw new HttpsError("permission-denied", "Device proof could not be verified.");
  }
  // Count signed redemption attempts separately so failed guesses cannot roll
  // back the rate-limit counter by aborting the later redemption transaction.
  const rateRef = db.collection("redemptionRateLimits").doc(uid);
  await db.runTransaction(async (tx) => {
    const rate = await tx.get(rateRef);
    const nowMs = Date.now();
    const prior = rate.data();
    const windowStart = prior?.windowStart instanceof Timestamp ? prior.windowStart.toMillis() : 0;
    const withinWindow = windowStart > 0 && nowMs - windowStart < 60 * 60_000;
    const attempts = withinWindow ? Number(prior?.attempts ?? 0) : 0;
    if (attempts >= 10) throw new HttpsError("resource-exhausted", "Too many code attempts. Try again later.");
    tx.set(rateRef, {
      windowStart: withinWindow ? prior!.windowStart : Timestamp.fromMillis(nowMs),
      attempts: attempts + 1,
      expiresAt: Timestamp.fromMillis(nowMs + 2 * 86_400_000),
      updatedAt: FieldValue.serverTimestamp(),
    });
  });
  const codeHash = hash(code);
  const codeRef = db.collection("secretCodes").doc(codeHash);
  const deviceKeyHash = hash(key.export({ type: "spki", format: "der" }).toString("base64"));
  let result: { tier: PaidTier; expiresAt: string } | null = null;
  await db.runTransaction(async (tx) => {
    const [codeSnap, freshChallenge] = await Promise.all([tx.get(codeRef), tx.get(challengeRef)]);
    if (!codeSnap.exists || !freshChallenge.exists) throw new HttpsError("not-found", "Secret code is invalid.");
    const record = codeSnap.data()!;
    const challengeData = freshChallenge.data()!;
    if (challengeData.consumed || challengeData.uid !== uid ||
        !(challengeData.expiresAt instanceof Timestamp) || challengeData.expiresAt.toMillis() <= Date.now()) {
      throw new HttpsError("deadline-exceeded", "Device challenge expired. Try again.");
    }
    if (record.status === "redeemed") {
      if (record.uid === uid && record.deviceKeyHash === deviceKeyHash && record.entitlementId) {
        const existing = await tx.get(db.collection("entitlements").doc(record.entitlementId));
        if (existing.exists && existing.data()?.status === "active") {
          const grant = existing.data()!;
          result = { tier: grant.tier, expiresAt: grant.expiresAt.toDate().toISOString() };
          tx.update(challengeRef, { consumed: true });
          return;
        }
      }
      throw new HttpsError("already-exists", "This code has already been redeemed.");
    }
    if (record.status !== "active" || !(record.codeExpiresAt instanceof Timestamp) || record.codeExpiresAt.toMillis() <= Date.now()) {
      throw new HttpsError("failed-precondition", "Secret code is expired or revoked.");
    }
    const expiry = Timestamp.fromMillis(Date.now() + record.durationDays * 86_400_000);
    const entitlementId = `code_${codeHash}`;
    tx.create(db.collection("entitlements").doc(entitlementId), {
      uid, tier: record.tier, source: "secret_code", sourceId: codeHash,
      status: "active", expiresAt: expiry, deviceKeyHash, createdAt: FieldValue.serverTimestamp(),
    });
    tx.update(codeRef, { status: "redeemed", uid, deviceKeyHash, entitlementId, redeemedAt: FieldValue.serverTimestamp() });
    tx.update(challengeRef, { consumed: true });
    tx.create(db.collection("adminAuditLogs").doc(), {
      action: "secret_code_redeemed", codeHash, uid, deviceKeyHash, createdAt: FieldValue.serverTimestamp(),
    });
    result = { tier: record.tier, expiresAt: expiry.toDate().toISOString() };
  });
  if (!result) throw new HttpsError("internal", "Redemption did not complete.");
  return result;
});

export const adminGenerateSecretCodes = onCall({ region: FUNCTION_REGION, enforceAppCheck: true, maxInstances: 2 }, async (request) => {
  const issuer = adminUid(request);
  const tier = request.data?.tier;
  const durationDays = request.data?.durationDays;
  const count = request.data?.count ?? 1;
  const redeemWithinDays = request.data?.redeemWithinDays ?? 30;
  if (tier !== "PLUS" && tier !== "PRO") throw new HttpsError("invalid-argument", "Tier must be PLUS or PRO.");
  if (!validDurationDays(durationDays) || !validCodeCount(count) || !validDurationDays(redeemWithinDays) || redeemWithinDays > 365) {
    throw new HttpsError("invalid-argument", "Issue exactly one code per request; duration must be 1–3650 days and redemption window 1–365 days.");
  }
  const codes: string[] = [];
  const codeExpiresAt = Timestamp.fromMillis(Date.now() + redeemWithinDays * 86_400_000);
  const codeRefs = Array.from({ length: count }, () => {
    const code = codeValue();
    codes.push(code);
    return { code, ref: db.collection("secretCodes").doc(hash(code)) };
  });
  const adminRateRef = db.collection("redemptionRateLimits").doc(issuer);
  const nowMs = Date.now();
  await db.runTransaction(async (tx) => {
    const rate = await tx.get(adminRateRef);
    const prior = rate.data();
    const windowStart = prior?.adminWindowStart instanceof Timestamp
      ? prior.adminWindowStart.toMillis() : null;
    const next = nextRateLimitWindow(windowStart, Number(prior?.adminCount ?? 0), nowMs, 24 * 60 * 60_000, 20);
    if (!next) throw new HttpsError("resource-exhausted", "Administrator code issuance limit reached. Try again tomorrow.");
    tx.set(adminRateRef, {
      adminWindowStart: Timestamp.fromMillis(next.windowStartMs),
      adminCount: next.count,
      expiresAt: Timestamp.fromMillis(nowMs + 2 * 86_400_000),
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    for (const { ref } of codeRefs) {
      tx.create(ref, {
        tier, durationDays, status: "active", codeExpiresAt,
        createdBy: issuer, createdAt: FieldValue.serverTimestamp(),
      });
    }
    tx.create(db.collection("adminAuditLogs").doc(), {
      action: "secret_codes_issued", issuer, tier, durationDays, count, createdAt: FieldValue.serverTimestamp(),
    });
  });
  return { codes, tier, durationDays, redeemWithinDays };
});

export const adminRevokeSecretCode = onCall({ region: FUNCTION_REGION, enforceAppCheck: true, maxInstances: 2 }, async (request) => {
  const issuer = adminUid(request);
  const code = normalizeSecretCode(requiredString(request.data?.code, 128));
  const ref = db.collection("secretCodes").doc(hash(code));
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) throw new HttpsError("not-found", "Secret code was not found.");
    const record = snap.data()!;
    tx.update(ref, { status: "revoked", revokedBy: issuer, revokedAt: FieldValue.serverTimestamp() });
    if (record.entitlementId) tx.set(db.collection("entitlements").doc(record.entitlementId), {
      status: "revoked", revokedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    tx.create(db.collection("adminAuditLogs").doc(), {
      action: "secret_code_revoked", issuer, codeHash: hash(code), createdAt: FieldValue.serverTimestamp(),
    });
  });
  return { revoked: true };
});

export const deleteMyAccountData = onCall({ region: FUNCTION_REGION, enforceAppCheck: true, maxInstances: 5 }, async (request) => {
  const uid = userUid(request);
  return deleteAccountDataForUid(uid, db, getAuth());
});

async function revokeVoidedPurchase(tokenHash: string, uid: string): Promise<void> {
  const purchaseRef = db.collection("purchases").doc(tokenHash);
  await db.runTransaction(async (tx) => {
    const rentalLockRef = db.collection("rentalLocks").doc(uid);
    const [purchase, rentalLock] = await Promise.all([tx.get(purchaseRef), tx.get(rentalLockRef)]);
    const eventId = `${tokenHash}_VOIDED`;
    // Tombstone first, even if account deletion raced this transaction or the
    // purchase record no longer belongs to the current customer UID.
    tx.set(db.collection("voidedPurchaseTokens").doc(tokenHash), {
      packageName: packageName.value(), voidedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    if (!purchase.exists || purchase.data()?.uid !== uid ||
        purchase.data()?.status === "account_deleted") return;
    if (rentalLock.data()?.tokenHash === tokenHash) tx.delete(rentalLockRef);
    tx.set(purchaseRef, {
      status: "voided",
      tier: "FREE",
      expiresAt: null,
      voidedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    tx.set(db.collection("entitlements").doc(`play_${tokenHash}`), {
      uid, tier: "FREE", source: "google_play", sourceId: tokenHash,
      status: "revoked", expiresAt: null,
      revokedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    tx.set(db.collection("entitlements").doc(`rental_${tokenHash}`), {
      uid, tier: "FREE", source: "google_play_rental", sourceId: tokenHash,
      status: "revoked", expiresAt: null,
      revokedAt: FieldValue.serverTimestamp(), updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    tx.set(db.collection("subscriptionEvents").doc(eventId), {
      uid, tokenHash, state: "VOIDED", tier: "FREE",
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
  });
}

export const playRtdn = onMessagePublished({ region: FUNCTION_REGION, topic: rtdnTopic, retry: true, maxInstances: 20 }, async (event) => {
  const encoded = event.data.message.data;
  if (!encoded) return;
  let payload: unknown;
  try { payload = JSON.parse(Buffer.from(encoded, "base64").toString("utf8")); }
  catch { throw new Error("Invalid Play RTDN payload."); }
  const action = parsePlayRtdnPayload(payload, packageName.value());
  if (action.kind === "ignore") return;
  const token = action.purchaseToken;
  const tokenHash = hash(token);
  const purchase = await db.collection("purchases").doc(tokenHash).get();
  if (action.kind === "one_time") {
    const record = purchase.data();
    if (record?.status === "account_deleted") return;
    const api = await playApi();
    const latest = await api.purchases.productsv2.getproductpurchasev2({ packageName: packageName.value(), token });
    if (record && (!Array.isArray(record.productIds) || !record.productIds.includes(WATERMARK_RENTAL_PRODUCT))) return;
    const obfuscatedAccountId = latest.data.obfuscatedExternalAccountId;
    if (!obfuscatedAccountId) return;
    const binding = await db.collection("playAccountBindings").doc(obfuscatedAccountId).get();
    const uid = record?.uid ?? binding.data()?.uid;
    if (typeof uid !== "string" || (binding.exists && binding.data()?.uid !== uid)) return;
    if (latest.data.purchaseStateContext?.purchaseState === "CANCELLED") {
      if (record) await revokeVoidedPurchase(tokenHash, uid);
    } else if (latest.data.purchaseStateContext?.purchaseState === "PURCHASED") {
      await verifyAndStoreWatermarkRental(token, uid, true);
    }
    return;
  }
  if (action.kind === "voided") {
    const purchaseRecord = purchase.data();
    if (!purchase.exists || purchaseRecord?.status === "account_deleted" ||
        typeof purchaseRecord?.uid !== "string") {
      // Keep a pseudonymous tombstone even when RTDN arrives before the first
      // client verification or after account deletion. A later token replay
      // must not be able to create a fresh entitlement.
      await db.collection("voidedPurchaseTokens").doc(tokenHash).set({
        packageName: packageName.value(), voidedAt: FieldValue.serverTimestamp(),
      }, { merge: true });
    } else {
      await revokeVoidedPurchase(tokenHash, purchaseRecord.uid);
    }
    return;
  }
  const purchaseRecord = purchase.data();
  if (purchaseRecord?.status === "account_deleted") return;
  let uid = purchaseRecord?.uid;
  if (typeof uid !== "string") {
    const api = await playApi();
    const latest = await api.purchases.subscriptionsv2.get({ packageName: packageName.value(), token });
    const obfuscatedAccountId = latest.data.externalAccountIdentifiers?.obfuscatedExternalAccountId;
    if (!obfuscatedAccountId) return;
    const binding = await db.collection("playAccountBindings").doc(obfuscatedAccountId).get();
    uid = binding.data()?.uid;
  }
  if (typeof uid !== "string") return;
  await verifyAndStorePurchase(token, uid, true);
});

// Initial administrator provisioning is intentionally out-of-band via the
// owner-controlled script; no public endpoint can elevate arbitrary users.
