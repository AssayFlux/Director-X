import { createHash, randomBytes, createPublicKey, verify as verifySignature } from "node:crypto";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, Timestamp, getFirestore } from "firebase-admin/firestore";
import { onMessagePublished } from "firebase-functions/v2/pubsub";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { defineString } from "firebase-functions/params";
import { google } from "googleapis";
import { configuredTier, maxTier, PACKAGE_NAME, stateHasAccess, validCodeCount, validDurationDays, type PaidTier } from "./domain.js";

initializeApp();
const db = getFirestore();
const packageName = defineString("PLAY_PACKAGE_NAME", { default: PACKAGE_NAME });
const rtdnTopic = defineString("PLAY_RTDN_TOPIC", { default: "directorx-play-rtdn" });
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
  const deferredReplacement = lineItems.some((line) =>
    Boolean(line.deferredItemReplacement) || line.itemReplacement?.replacementMode === "DEFERRED");
  const eligible = lineItems.flatMap((line) => {
    const tier = configuredTier(line.productId, line.offerDetails?.basePlanId);
    const expiry = line.expiryTime;
    return tier && expiry && Number.isFinite(Date.parse(expiry)) && Date.parse(expiry) > Date.now()
      ? [{ tier, productId: line.productId!, basePlanId: line.offerDetails!.basePlanId!, expiry }]
      : [];
  });
  const tier: PaidTier | null = stateHasAccess(purchase.subscriptionState) && eligible.length
    ? (eligible.some((x) => x.tier === "PRO") ? "PRO" : "PLUS") : null;
  const expiryMs = eligible.length ? Math.max(...eligible.map((x) => Date.parse(x.expiry))) : 0;
  const expiresAt = expiryMs > 0 ? Timestamp.fromMillis(expiryMs) : null;
  const purchaseRef = db.collection("purchases").doc(tokenHash);
  const accountBindingRef = db.collection("playAccountBindings").doc(returnedAccountId);
  const linkedHash = purchase.linkedPurchaseToken ? hash(purchase.linkedPurchaseToken) : null;
  const linkedRef = linkedHash ? db.collection("purchases").doc(linkedHash) : null;
  let effectiveTier: PaidTier | null = tier;
  let effectiveExpiry = expiresAt;
  await db.runTransaction(async (tx) => {
    const prior = await tx.get(purchaseRef);
    const linkedPrior = linkedRef ? await tx.get(linkedRef) : null;
    const accountBinding = await tx.get(accountBindingRef);
    const boundUid = accountBinding.data()?.uid;
    if (returnedAccountId !== expectedAccountId) {
      if (!allowRestore || !accountBinding.exists || !(typeof boundUid === "string" || boundUid === null)) {
        throw new HttpsError("permission-denied", "This Play account binding cannot be restored to this anonymous identity.");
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
    // A replaced token must never regain access if a delayed/duplicate RTDN arrives.
    if (prior.data()?.supersededByTokenHash) {
      effectiveTier = null;
      effectiveExpiry = null;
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
      tier: effectiveTier ?? "FREE", expiresAt: effectiveExpiry,
      linkedPurchaseTokenHash: linkedHash,
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    tx.set(db.collection("entitlements").doc(`play_${tokenHash}`), {
      uid, tier: effectiveTier ?? "FREE", source: "google_play", sourceId: tokenHash,
      status: effectiveTier ? "active" : "inactive", expiresAt: effectiveExpiry,
      updatedAt: FieldValue.serverTimestamp(),
    });
    // Stable event identity makes RTDN and client retries idempotent in the audit log too.
    const eventId = `${tokenHash}_${purchase.subscriptionState ?? "UNKNOWN"}_${expiryMs}`;
    tx.set(db.collection("subscriptionEvents").doc(eventId), {
      uid, tokenHash, state: purchase.subscriptionState ?? "UNKNOWN",
      tier: effectiveTier ?? "FREE", updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
  });
  if (effectiveTier && purchase.acknowledgementState === "ACKNOWLEDGEMENT_STATE_PENDING") {
    const item = eligible.find((x) => x.tier === effectiveTier);
    if (item) await api.purchases.subscriptions.acknowledge({
      packageName: packageName.value(), subscriptionId: item.productId, token,
      requestBody: { developerPayload: "directorx-server-verified" },
    });
  }
  return { tier: effectiveTier ?? "FREE", state: purchase.subscriptionState ?? "UNKNOWN", expiresAt: effectiveExpiry?.toDate().toISOString() ?? null };
}

export const verifyPlayPurchase = onCall({ enforceAppCheck: true, maxInstances: 20 }, async (request) => {
  const uid = userUid(request);
  return verifyAndStorePurchase(requiredString(request.data?.purchaseToken, 4096), uid);
});

export const restorePlayPurchases = onCall({ enforceAppCheck: true, maxInstances: 20 }, async (request) => {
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

export const getMyEntitlements = onCall({ enforceAppCheck: true }, async (request) => {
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
  const tier = maxTier(grants.map((g) => g.tier === "PLUS" || g.tier === "PRO" ? g.tier : null));
  const tierGrants = grants.filter((g) => g.tier === tier);
  const latestExpiry = tierGrants.reduce((latest, grant) =>
    grant.expiresAt.toMillis() > latest ? grant.expiresAt.toMillis() : latest, 0);
  return {
    tier,
    expiresAt: latestExpiry > 0 ? new Date(latestExpiry).toISOString() : null,
    grants: grants.map(grantView), serverTime: now.toDate().toISOString(),
  };
});

export const createDeviceChallenge = onCall({ enforceAppCheck: true }, async (request) => {
  const uid = userUid(request);
  const challengeId = randomBytes(24).toString("base64url");
  const nonce = randomBytes(32).toString("base64url");
  await db.collection("deviceChallenges").doc(hash(challengeId)).create({
    uid, nonce, consumed: false, createdAt: FieldValue.serverTimestamp(),
    expiresAt: Timestamp.fromMillis(Date.now() + 5 * 60_000),
  });
  return { challengeId, nonce };
});

export const redeemSecretCode = onCall({ enforceAppCheck: true, maxInstances: 20 }, async (request) => {
  const uid = userUid(request);
  const code = requiredString(request.data?.code, 128).replace(/\\s+/g, "").toUpperCase();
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

export const adminGenerateSecretCodes = onCall({ enforceAppCheck: true, maxInstances: 2 }, async (request) => {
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
  const batch = db.batch();
  const codeExpiresAt = Timestamp.fromMillis(Date.now() + redeemWithinDays * 86_400_000);
  for (let i = 0; i < count; i++) {
    const code = codeValue(); codes.push(code);
    batch.create(db.collection("secretCodes").doc(hash(code)), {
      tier, durationDays, status: "active", codeExpiresAt,
      createdBy: issuer, createdAt: FieldValue.serverTimestamp(),
    });
  }
  batch.create(db.collection("adminAuditLogs").doc(), {
    action: "secret_codes_issued", issuer, tier, durationDays, count, createdAt: FieldValue.serverTimestamp(),
  });
  await batch.commit();
  return { codes, tier, durationDays, redeemWithinDays };
});

export const adminRevokeSecretCode = onCall({ enforceAppCheck: true, maxInstances: 2 }, async (request) => {
  const issuer = adminUid(request);
  const code = requiredString(request.data?.code, 128).replace(/\\s+/g, "").toUpperCase();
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

export const deleteMyAccountData = onCall({ enforceAppCheck: true, maxInstances: 5 }, async (request) => {
  const uid = userUid(request);
  const [entitlements, purchases, events, challenges, redeemedCodes, createdCodes, revokedCodes, issuedAuditLogs, redeemedAuditLogs] = await Promise.all([
    db.collection("entitlements").where("uid", "==", uid).get(),
    db.collection("purchases").where("uid", "==", uid).get(),
    db.collection("subscriptionEvents").where("uid", "==", uid).get(),
    db.collection("deviceChallenges").where("uid", "==", uid).get(),
    db.collection("secretCodes").where("uid", "==", uid).get(),
    db.collection("secretCodes").where("createdBy", "==", uid).get(),
    db.collection("secretCodes").where("revokedBy", "==", uid).get(),
    db.collection("adminAuditLogs").where("issuer", "==", uid).get(),
    db.collection("adminAuditLogs").where("uid", "==", uid).get(),
  ]);

  const deleteRefs: FirebaseFirestore.DocumentReference[] = [
    ...entitlements.docs.map((doc) => doc.ref),
    ...events.docs.map((doc) => doc.ref),
    ...challenges.docs.map((doc) => doc.ref),
    ...issuedAuditLogs.docs.map((doc) => doc.ref),
    ...redeemedAuditLogs.docs.map((doc) => doc.ref),
    db.collection("redemptionRateLimits").doc(uid),
    db.collection("customers").doc(uid),
  ];
  const accountIds = new Set<string>();
  for (const purchase of purchases.docs) {
    const accountId = purchase.data().obfuscatedAccountId;
    if (typeof accountId === "string") accountIds.add(accountId);
  }

  // Keep only pseudonymous Play token/account hashes for fraud prevention and
  // subscription restoration. Remove the raw purchase token and Firebase UID.
  for (let offset = 0; offset < purchases.docs.length; offset += 400) {
    const batch = db.batch();
    purchases.docs.slice(offset, offset + 400).forEach((doc) => batch.set(doc.ref, {
      uid: null,
      token: FieldValue.delete(),
      status: "account_deleted",
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true }));
    await batch.commit();
  }
  // A deleted customer may restore a still-active Play subscription under a
  // fresh anonymous UID; the retained binding contains no Firebase UID.
  for (let offset = 0; offset < accountIds.size; offset += 400) {
    const batch = db.batch();
    [...accountIds].slice(offset, offset + 400).forEach((accountId) => {
      batch.set(db.collection("playAccountBindings").doc(accountId), {
        uid: null, obfuscatedAccountId: accountId, updatedAt: FieldValue.serverTimestamp(),
      }, { merge: true });
    });
    await batch.commit();
  }

  const codeUpdates = new Map<string, {
    ref: FirebaseFirestore.DocumentReference;
    redeemedByDeletedUser: boolean;
    createdByDeletedUser: boolean;
    revokedByDeletedUser: boolean;
  }>();
  for (const doc of createdCodes.docs) codeUpdates.set(doc.id, {
    ref: doc.ref, redeemedByDeletedUser: false, createdByDeletedUser: true, revokedByDeletedUser: false,
  });
  for (const doc of revokedCodes.docs) {
    const prior = codeUpdates.get(doc.id);
    codeUpdates.set(doc.id, {
      ref: doc.ref, redeemedByDeletedUser: prior?.redeemedByDeletedUser ?? false,
      createdByDeletedUser: prior?.createdByDeletedUser ?? false, revokedByDeletedUser: true,
    });
  }
  for (const doc of redeemedCodes.docs) {
    const prior = codeUpdates.get(doc.id);
    codeUpdates.set(doc.id, {
      ref: doc.ref, redeemedByDeletedUser: true,
      createdByDeletedUser: prior?.createdByDeletedUser ?? false,
      revokedByDeletedUser: prior?.revokedByDeletedUser ?? false,
    });
  }
  const codeEntries = [...codeUpdates.values()];
  for (let offset = 0; offset < codeEntries.length; offset += 400) {
    const batch = db.batch();
    codeEntries.slice(offset, offset + 400).forEach(({ ref, redeemedByDeletedUser, createdByDeletedUser, revokedByDeletedUser }) => {
      const patch: Record<string, unknown> = { updatedAt: FieldValue.serverTimestamp() };
      if (createdByDeletedUser) patch.createdBy = FieldValue.delete();
      if (revokedByDeletedUser) patch.revokedBy = FieldValue.delete();
      if (redeemedByDeletedUser) {
        patch.status = "revoked";
        patch.uid = FieldValue.delete();
        patch.deviceKeyHash = FieldValue.delete();
        patch.entitlementId = FieldValue.delete();
        patch.redeemedAt = FieldValue.delete();
        patch.revokedAt = FieldValue.serverTimestamp();
      }
      batch.set(ref, patch, { merge: true });
    });
    await batch.commit();
  }

  for (let offset = 0; offset < deleteRefs.length; offset += 400) {
    const batch = db.batch();
    deleteRefs.slice(offset, offset + 400).forEach((ref) => batch.delete(ref));
    await batch.commit();
  }
  await getAuth().deleteUser(uid);
  return { deleted: true, retainedPlayFraudPreventionHashes: accountIds.size + purchases.size };
});

export const playRtdn = onMessagePublished({ topic: rtdnTopic, retry: true, maxInstances: 20 }, async (event) => {
  const encoded = event.data.message.data;
  if (!encoded) return;
  let payload: { subscriptionNotification?: { purchaseToken?: string }; voidedPurchaseNotification?: { purchaseToken?: string } };
  try { payload = JSON.parse(Buffer.from(encoded, "base64").toString("utf8")); }
  catch { throw new Error("Invalid Play RTDN payload."); }
  const token = payload.subscriptionNotification?.purchaseToken ?? payload.voidedPurchaseNotification?.purchaseToken;
  if (!token) return;
  const tokenHash = hash(token);
  const purchase = await db.collection("purchases").doc(tokenHash).get();
  if (!purchase.exists) return;
  const purchaseRecord = purchase.data();
  if (purchaseRecord?.status === "account_deleted" || typeof purchaseRecord?.uid !== "string") return;
  await verifyAndStorePurchase(token, purchaseRecord.uid, true);
});

// Initial administrator provisioning is intentionally out-of-band via the
// owner-controlled script; no public endpoint can elevate arbitrary users.
