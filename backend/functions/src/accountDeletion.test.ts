import assert from "node:assert/strict";
import test from "node:test";
import type { Auth } from "firebase-admin/auth";
import type { Firestore } from "firebase-admin/firestore";
import { deleteAccountDataForUid } from "./accountDeletion.js";

type FakeDoc = { id: string; data: Record<string, unknown> };
type Write = { operation: "set" | "delete"; collection: string; id: string; data?: Record<string, unknown> };

function fakeServices(rows: Record<string, FakeDoc[]>) {
  const writes: Write[] = [];
  const ref = (collection: string, id: string) => ({ collection, id });
  const db = {
    collection(name: string) {
      return {
        where(field: string, _operator: string, value: unknown) {
          return {
            async get() {
              const docs = (rows[name] ?? [])
                .filter((entry) => entry.data[field] === value)
                .map((entry) => ({
                  id: entry.id,
                  ref: ref(name, entry.id),
                  data: () => entry.data,
                }));
              return { docs };
            },
          };
        },
        doc(id: string) {
          return ref(name, id);
        },
      };
    },
    batch() {
      return {
        set(documentRef: { collection: string; id: string }, data: Record<string, unknown>) {
          writes.push({ operation: "set", ...documentRef, data });
        },
        delete(documentRef: { collection: string; id: string }) {
          writes.push({ operation: "delete", ...documentRef });
        },
        async commit() {},
      };
    },
  } as unknown as Firestore;
  const deletedUids: string[] = [];
  const auth = {
    async deleteUser(uid: string) { deletedUids.push(uid); },
  } as unknown as Auth;
  return { db, auth, writes, deletedUids };
}

test("deleting an administrator revokes codes they issued and the grants created from them", async () => {
  const services = fakeServices({
    secretCodes: [{
      id: "code-hash",
      data: {
        createdBy: "deleted-admin",
        uid: "different-redeemer",
        status: "redeemed",
        entitlementId: "code_grant_hash",
      },
    }],
    adminAuditLogs: [{
      id: "issued-audit",
      data: { issuer: "deleted-admin", action: "secret_codes_issued" },
    }],
  });

  await deleteAccountDataForUid("deleted-admin", services.db, services.auth);

  const codeWrite = services.writes.find((w) => w.operation === "set" && w.collection === "secretCodes");
  const grantWrite = services.writes.find((w) => w.operation === "set" && w.collection === "entitlements");
  assert.equal(codeWrite?.data?.status, "revoked");
  assert.equal(grantWrite?.id, "code_grant_hash");
  assert.equal(grantWrite?.data?.status, "revoked");
  const auditWrite = services.writes.find((w) => w.operation === "set" && w.collection === "adminAuditLogs");
  assert.notEqual(auditWrite?.data?.issuer, "deleted-admin");
  assert.equal(typeof auditWrite?.data?.issuerHash, "string");
  assert.deepEqual(services.deletedUids, ["deleted-admin"]);
});

test("deleting a redeemer revokes their code and removes their entitlement", async () => {
  const services = fakeServices({
    entitlements: [{ id: "code_grant_hash", data: { uid: "deleted-user" } }],
    secretCodes: [{
      id: "code-hash",
      data: { uid: "deleted-user", status: "redeemed", entitlementId: "code_grant_hash" },
    }],
  });

  await deleteAccountDataForUid("deleted-user", services.db, services.auth);

  const codeWrite = services.writes.find((w) => w.operation === "set" && w.collection === "secretCodes");
  const grantDelete = services.writes.find((w) => w.operation === "delete" && w.collection === "entitlements");
  assert.equal(codeWrite?.data?.status, "revoked");
  assert.equal(grantDelete?.id, "code_grant_hash");
  assert.deepEqual(services.deletedUids, ["deleted-user"]);
});
