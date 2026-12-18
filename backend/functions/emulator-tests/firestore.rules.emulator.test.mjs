import { readFileSync } from "node:fs";
import { initializeTestEnvironment, assertFails, assertSucceeds } from "@firebase/rules-unit-testing";
import { doc, getDoc, setDoc } from "firebase/firestore";
import test from "node:test";

const rules = readFileSync("../../firestore.rules", "utf8");
const env = await initializeTestEnvironment({
  projectId: "demo-directorx-rules",
  firestore: { rules },
});

test("Firestore emulator enforces owner-only entitlement reads and denies writes", async () => {
  try {
    await env.clearFirestore();
    await env.withSecurityRulesDisabled(async (context) => {
      await setDoc(doc(context.firestore(), "entitlements", "grant-owner"), {
        uid: "owner-user", tier: "PRO", status: "active",
      });
    });

    const owner = env.authenticatedContext("owner-user").firestore();
    const other = env.authenticatedContext("other-user").firestore();
    const anonymous = env.unauthenticatedContext().firestore();

    await assertSucceeds(getDoc(doc(owner, "entitlements", "grant-owner")));
    await assertFails(getDoc(doc(other, "entitlements", "grant-owner")));
    await assertFails(getDoc(doc(anonymous, "entitlements", "grant-owner")));
    await assertFails(setDoc(doc(owner, "entitlements", "forged"), {
      uid: "owner-user", tier: "PRO", status: "active",
    }));
  } finally {
    await env.cleanup();
  }
});

test("Firestore emulator denies client access to every billing trust collection", async () => {
  const isolated = await initializeTestEnvironment({
    projectId: "demo-directorx-sensitive",
    firestore: { rules },
  });
  try {
    const client = isolated.authenticatedContext("attacker").firestore();
    for (const collection of [
      "purchases", "playAccountBindings", "secretCodes", "deviceChallenges",
      "redemptionRateLimits", "adminAuditLogs", "subscriptionEvents", "voidedPurchaseTokens",
    ]) {
      await assertFails(getDoc(doc(client, collection, "probe")));
      await assertFails(setDoc(doc(client, collection, "probe"), { uid: "attacker" }));
    }
  } finally {
    await isolated.cleanup();
  }
});
