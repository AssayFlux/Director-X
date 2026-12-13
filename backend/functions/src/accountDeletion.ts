import type { Auth } from "firebase-admin/auth";
import { FieldValue, type DocumentReference, type Firestore } from "firebase-admin/firestore";

export async function deleteAccountDataForUid(uid: string, db: Firestore, auth: Auth): Promise<{ deleted: true; retainedPlayFraudPreventionHashes: number }> {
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

  const deleteRefs: DocumentReference[] = [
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
  await auth.deleteUser(uid);
  return { deleted: true, retainedPlayFraudPreventionHashes: accountIds.size + purchases.size };
}

