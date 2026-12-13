import assert from "node:assert/strict";
import test from "node:test";
import { configuredTier, maxTier, stateHasAccess, validCodeCount, validDurationDays } from "./domain.js";

test("only exact Play product/base-plan pairs map to tiers", () => {
  assert.equal(configuredTier("directorx_plus","monthly"),"PLUS");
  assert.equal(configuredTier("directorx_plus","yearly"),"PLUS");
  assert.equal(configuredTier("directorx_pro","monthly"),"PRO");
  assert.equal(configuredTier("directorx_pro","yearly"),"PRO");
  assert.equal(configuredTier("directorx_pro","weekly"),null);
  assert.equal(configuredTier("unknown","monthly"),null);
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
  assert.equal(validCodeCount(100),true); assert.equal(validCodeCount(101),false);
});
