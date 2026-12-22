// Run only on a trusted owner workstation with Application Default Credentials.
// Never commit service-account JSON or execute this script in untrusted CI.
import { applicationDefault, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
const uid = process.argv[2];
if (!uid || !/^[A-Za-z0-9:_-]{1,128}$/.test(uid)) {
  throw new Error("Usage: GOOGLE_APPLICATION_CREDENTIALS=/secure/path/key.json node backend/scripts/set-admin-claim.mjs FIREBASE_UID");
}
initializeApp({ credential: applicationDefault() });
const auth = getAuth();
const user = await auth.getUser(uid);
await auth.setCustomUserClaims(uid, { ...(user.customClaims ?? {}), admin: true });
process.stdout.write(`Admin claim granted to ${uid}. Sign out and back in to refresh the ID token.\n`);
