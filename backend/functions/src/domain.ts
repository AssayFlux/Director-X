export type PaidTier = "PLUS" | "PRO";
export const PACKAGE_NAME = "com.directorx.editor";
export const PRODUCTS: Readonly<Record<string, Readonly<Record<string, PaidTier>>>> = {
  directorx_plus: { monthly: "PLUS", yearly: "PLUS" },
  directorx_pro: { monthly: "PRO", yearly: "PRO" },
};
export function configuredTier(productId: unknown, basePlanId: unknown): PaidTier | null {
  if (typeof productId !== "string" || typeof basePlanId !== "string") return null;
  return PRODUCTS[productId]?.[basePlanId] ?? null;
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
  return typeof value === "number" && Number.isInteger(value) && value >= 1 && value <= 100;
}
