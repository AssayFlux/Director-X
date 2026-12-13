import { applicationDefault, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";
import { deleteAccountDataForUid } from "../functions/lib/accountDeletion.js";

const uid = process.argv[2]?.trim();
if (!uid || uid.length > 128) {
  console.error("Usage: node backend/scripts/delete-account.mjs FIREBASE_UID");
  process.exit(2);
}

initializeApp({ credential: applicationDefault() });
const result = await deleteAccountDataForUid(uid, getFirestore(), getAuth());
console.log(JSON.stringify(result));
