export type PaidTier = "PLUS" | "PRO";
export const PACKAGE_NAME = "com.directorx.editor";
export const PRODUCTS: Readonly<Record<string, Readonly<Record<string, PaidTier>>>> = {
  directorx: {
    "plus-monthly": "PLUS",
    "plus-yearly": "PLUS",
    "pro-monthly": "PRO",
    "pro-yearly": "PRO",
  },
};
export function isWatermarkFreeSubscription(
  productId: unknown,
  basePlanId: unknown,
  offerTags: unknown,
  monthlyBasePlanIds: ReadonlySet<string>,
): boolean {
  return productId === "watermark-free-export" &&
    typeof basePlanId === "string" && basePlanId.trim().length > 0 &&
    monthlyBasePlanIds.has(basePlanId) &&
    Array.isArray(offerTags) && offerTags.includes("weekly-pass");
}

export function configuredTier(productId: unknown, basePlanId: unknown): PaidTier | null {
  if (typeof productId !== "string" || typeof basePlanId !== "string") return null;
  return PRODUCTS[productId]?.[basePlanId] ?? null;
}

/** Play rent options can be unavailable; a normal buy option is server-timed to 72 hours. */
export function isSupportedWatermarkRentalOption(
  purchaseOptionId: unknown,
  rentalPeriod: unknown,
  expirationPeriod: unknown,
): boolean {
  if (expirationPeriod !== null && expirationPeriod !== undefined && expirationPeriod !== "") return false;
  if (purchaseOptionId === "rent") return rentalPeriod === "PT72H";
  if (purchaseOptionId === "buy") return rentalPeriod === null || rentalPeriod === undefined || rentalPeriod === "";
  return false;
}
export function stateHasAccess(state: unknown): boolean {
  return state === "SUBSCRIPTION_STATE_ACTIVE" ||
    state === "SUBSCRIPTION_STATE_IN_GRACE_PERIOD" ||
    state === "SUBSCRIPTION_STATE_CANCELED";
}
export function maxTier(tiers: readonly (PaidTier | null)[]): PaidTier | "FREE" {
  return tiers.includes("PRO") ? "PRO" : tiers.includes("PLUS") ? "PLUS" : "FREE";
}
export function validDurationDays(value: unknown): value is number {
  return typeof value === "number" && Number.isInteger(value) && value >= 1 && value <= 3650;
}
export function validCodeCount(value: unknown): value is number {
  return value === 1;
}

export type PlayRtdnAction =
  | { kind: "subscription"; purchaseToken: string }
  | { kind: "one_time"; purchaseToken: string }
  | { kind: "voided"; purchaseToken: string }
  | { kind: "ignore" };

/**
 * RTDN is a signal, not an entitlement source. Validate the app identity and
 * distinguish voided purchases so a refund/revocation cannot be re-granted by
 * a later, delayed subscription notification.
 */
export function parsePlayRtdnPayload(
  payload: unknown,
  expectedPackageName: string,
): PlayRtdnAction {
  if (!payload || typeof payload !== "object" || Array.isArray(payload)) return { kind: "ignore" };
  const value = payload as {
    packageName?: unknown;
    subscriptionNotification?: { purchaseToken?: unknown } | null;
    oneTimeProductNotification?: { purchaseToken?: unknown; notificationType?: unknown } | null;
    voidedPurchaseNotification?: { purchaseToken?: unknown } | null;
  };
  if (value.packageName !== expectedPackageName) return { kind: "ignore" };
  const voidedToken = value.voidedPurchaseNotification?.purchaseToken;
  if (typeof voidedToken === "string" && voidedToken.length >= 20 && voidedToken.length <= 4096) {
    return { kind: "voided", purchaseToken: voidedToken };
  }
  const oneTimeToken = value.oneTimeProductNotification?.purchaseToken;
  if (typeof oneTimeToken === "string" && oneTimeToken.length >= 20 && oneTimeToken.length <= 4096) {
    return { kind: "one_time", purchaseToken: oneTimeToken };
  }
  const subscriptionToken = value.subscriptionNotification?.purchaseToken;
  if (typeof subscriptionToken === "string" && subscriptionToken.length >= 20 && subscriptionToken.length <= 4096) {
    return { kind: "subscription", purchaseToken: subscriptionToken };
  }
  return { kind: "ignore" };
}

export function nextRateLimitWindow(
  currentStartMs: number | null,
  currentCount: number,
  nowMs: number,
  windowMs: number,
  limit: number,
): { windowStartMs: number; count: number } | null {
  if (![currentCount, nowMs, windowMs, limit].every(Number.isFinite) ||
      currentCount < 0 || windowMs <= 0 || limit < 1) return null;
  // A backwards server-clock adjustment must not reset a live limiter.
  if (currentStartMs !== null && Number.isFinite(currentStartMs) && nowMs < currentStartMs) return null;
  const active = currentStartMs !== null && Number.isFinite(currentStartMs) &&
    nowMs - currentStartMs < windowMs;
  const count = active ? currentCount + 1 : 1;
  if (count > limit) return null;
  return { windowStartMs: active ? currentStartMs! : nowMs, count };
}

export function isVoidedPurchaseToken(
  tombstoneExists: boolean,
  priorVoidedAt: unknown,
): boolean {
  return tombstoneExists || (priorVoidedAt !== null && priorVoidedAt !== undefined);
}

export function normalizeSecretCode(value: string): string {
  return value.replace(/\s+/g, "").toUpperCase();
}
