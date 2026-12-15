import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import test from "node:test";

// Static source guard only. Deployment acceptance must still evaluate these
// rules in the Firebase Emulator and the production project.
const rules = await readFile(resolve(process.cwd(), "../../firestore.rules"), "utf8");

test("Firestore rules deny all client writes to billing trust collections", () => {
  for (const collection of [
    "purchases",
    "playAccountBindings",
    "secretCodes",
    "deviceChallenges",
    "redemptionRateLimits",
    "adminAuditLogs",
    "subscriptionEvents",
  ]) {
    assert.match(
      rules,
      new RegExp(`match \\\/${collection}\\/\\{document=\\*\\*\\}\\s*\\{\\s*allow read, write: if false;`),
      `client access must remain denied for ${collection}`,
    );
  }
});

test("entitlements are readable only by their owning authenticated customer", () => {
  assert.match(
    rules,
    /match \/entitlements\/\{grantId\}\s*\{\s*allow get, list: if signedIn\(\) && resource\.data\.uid == request\.auth\.uid;/,
  );
  assert.match(rules, /allow create, update, delete: if false;/);
});

test("Firestore rules retain a final deny-by-default catch-all", () => {
  assert.match(rules, /match \/\{document=\*\*\} \{ allow read, write: if false; \}/);
});
