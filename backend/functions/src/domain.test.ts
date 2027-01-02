import assert from "node:assert/strict";
import test from "node:test";
import { configuredTier, isWatermarkFreeSubscription, maxTier, stateHasAccess, validCodeCount, validDurationDays } from "./domain.js";

test("only exact Play product/base-plan pairs map to tiers", () => {
  assert.equal(configuredTier("directorx","plus-monthly"),"PLUS");
  assert.equal(configuredTier("directorx","plus-yearly"),"PLUS");
  assert.equal(configuredTier("directorx","pro-monthly"),"PRO");
  assert.equal(configuredTier("directorx","pro-yearly"),"PRO");
  assert.equal(configuredTier("directorx","weekly"),null);
  assert.equal(configuredTier("directorx_plus","monthly"),null);
  assert.equal(configuredTier("directorx_pro","yearly"),null);
  assert.equal(configuredTier("unknown","monthly"),null);
});
test("watermark-only monthly subscription is distinct from Plus and Pro tiers", () => {
  assert.equal(isWatermarkFreeSubscription("watermark-free-export", "monthly", ["weekly-pass"], new Set(["monthly"])), true);
  assert.equal(isWatermarkFreeSubscription("watermark-free-export", "", ["weekly-pass"], new Set(["monthly"])), false);
  assert.equal(isWatermarkFreeSubscription("directorx", "plus-monthly", ["weekly-pass"], new Set(["plus-monthly"])), false);
  assert.equal(isWatermarkFreeSubscription("directorx", "pro-monthly", ["weekly-pass"], new Set(["pro-monthly"])), false);
  assert.equal(isWatermarkFreeSubscription("directorx", "monthly", ["weekly-pass"], new Set(["monthly"])), false);
  assert.equal(isWatermarkFreeSubscription("watermark-free-export", "monthly", ["other-tag"], new Set(["monthly"])), false);
  assert.equal(isWatermarkFreeSubscription("watermark-free-export", "annual", ["weekly-pass"], new Set(["monthly"])), false);
  assert.equal(configuredTier("watermark-free-export", "monthly"), null);
});

test("72-hour pass accepts exact Play rent option or normal buy fallback only", async () => {
  const { isSupportedWatermarkRentalOption } = await import("./domain.js");
  assert.equal(isSupportedWatermarkRentalOption("rent", "PT72H", null), true);
  assert.equal(isSupportedWatermarkRentalOption("rent", "P3D", null), false);
  assert.equal(isSupportedWatermarkRentalOption("rent", "PT72H", "P1D"), false);
  assert.equal(isSupportedWatermarkRentalOption("buy", null, null), true);
  assert.equal(isSupportedWatermarkRentalOption("buy", "PT72H", null), false);
  assert.equal(isSupportedWatermarkRentalOption("other", null, null), false);
});

test("only active, grace and canceled states can retain access", () => {
  assert.equal(stateHasAccess("SUBSCRIPTION_STATE_ACTIVE"),true);
  assert.equal(stateHasAccess("SUBSCRIPTION_STATE_IN_GRACE_PERIOD"),true);
  assert.equal(stateHasAccess("SUBSCRIPTION_STATE_CANCELED"),true);
  for (const state of ["SUBSCRIPTION_STATE_PENDING","SUBSCRIPTION_STATE_ON_HOLD","SUBSCRIPTION_STATE_PAUSED","SUBSCRIPTION_STATE_EXPIRED","UNKNOWN"]) {
    assert.equal(stateHasAccess(state),false);
  }
});
test("highest live grant wins", () => {
  assert.equal(maxTier([]),"FREE");
  assert.equal(maxTier(["PLUS",null]),"PLUS");
  assert.equal(maxTier(["PLUS","PRO"]),"PRO");
});
test("code issuance limits are bounded", () => {
  assert.equal(validDurationDays(1),true); assert.equal(validDurationDays(3650),true);
  assert.equal(validDurationDays(0),false); assert.equal(validDurationDays(3651),false);
  assert.equal(validCodeCount(1),true); assert.equal(validCodeCount(2),false);
});

test("RTDN rejects other packages and malformed notifications", async () => {
  const { parsePlayRtdnPayload } = await import("./domain.js");
  assert.deepEqual(parsePlayRtdnPayload({ packageName: "other.app", subscriptionNotification: { purchaseToken: "x".repeat(30) } }, "com.directorx.editor"), { kind: "ignore" });
  assert.deepEqual(parsePlayRtdnPayload({ packageName: "com.directorx.editor" }, "com.directorx.editor"), { kind: "ignore" });
  assert.deepEqual(parsePlayRtdnPayload(null, "com.directorx.editor"), { kind: "ignore" });
});

test("RTDN recognizes one-time product purchase notifications", async () => {
  const { parsePlayRtdnPayload } = await import("./domain.js");
  const token = "r".repeat(30);
  assert.deepEqual(parsePlayRtdnPayload({
    packageName: "com.directorx.editor",
    oneTimeProductNotification: { notificationType: 1, purchaseToken: token, sku: "watermark_free_export" },
  }, "com.directorx.editor"), { kind: "one_time", purchaseToken: token });
});

test("RTDN distinguishes voided purchases from subscription state refreshes", async () => {
  const { parsePlayRtdnPayload } = await import("./domain.js");
  const token = "p".repeat(30);
  assert.deepEqual(parsePlayRtdnPayload({ packageName: "com.directorx.editor", subscriptionNotification: { purchaseToken: token } }, "com.directorx.editor"), { kind: "subscription", purchaseToken: token });
  assert.deepEqual(parsePlayRtdnPayload({ packageName: "com.directorx.editor", voidedPurchaseNotification: { purchaseToken: token } }, "com.directorx.editor"), { kind: "voided", purchaseToken: token });
  assert.deepEqual(parsePlayRtdnPayload({ packageName: "com.directorx.editor", voidedPurchaseNotification: { purchaseToken: "short" } }, "com.directorx.editor"), { kind: "ignore" });
});

test("device challenge rate-limit windows are bounded and reset after expiry", async () => {
  const { nextRateLimitWindow } = await import("./domain.js");
  assert.deepEqual(nextRateLimitWindow(null, 0, 1_000, 300_000, 30), { windowStartMs: 1_000, count: 1 });
  assert.deepEqual(nextRateLimitWindow(1_000, 29, 2_000, 300_000, 30), { windowStartMs: 1_000, count: 30 });
  assert.equal(nextRateLimitWindow(1_000, 30, 2_000, 300_000, 30), null);
  assert.deepEqual(nextRateLimitWindow(1_000, 30, 301_000, 300_000, 30), { windowStartMs: 301_000, count: 1 });
  assert.equal(nextRateLimitWindow(1_000, 0, 900, 300_000, 30), null);
});

test("voided-token tombstones remain terminal across retries and restore", async () => {
  const { isVoidedPurchaseToken } = await import("./domain.js");
  assert.equal(isVoidedPurchaseToken(false, null), false);
  assert.equal(isVoidedPurchaseToken(false, undefined), false);
  assert.equal(isVoidedPurchaseToken(true, null), true);
  assert.equal(isVoidedPurchaseToken(false, { seconds: 1 }), true);
});

test("secret-code normalization removes pasted whitespace and ignores case", async () => {
  const { normalizeSecretCode } = await import("./domain.js");
  assert.equal(normalizeSecretCode(" dx-AB12  CD34\nEF56 "), "DX-AB12CD34EF56");
});
