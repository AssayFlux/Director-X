> **Gamma integration note:** The implementation details and verification status below were inherited from the Alpha source review. Gamma must independently verify callable names, Firebase rules, App Check, Android Keystore behavior and physical-device redemption/revocation before enabling administration or paid access.

> **Current status — 16 Dec 2026:** Secret-code administration is source-level functionality only until a deployed Firebase project, authorized IAM, secure admin workflow and end-to-end device tests are verified. Never commit admin credentials, private keys, code batches or user identifiers. See [current repository audit](CURRENT_STATUS.md).

# Director X Secret-Code Administration

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](CURRENT_STATUS.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Status:** Android Keystore proof, membership UI and server issuance/redemption/revocation source are implemented. Firebase deployment and physical-device security acceptance remain outstanding.

## Owner-only issuance

Only a Firebase UID with server-controlled custom claim `admin=true` can call `adminGenerateSecretCodes`. The Membership & Billing screen exposes administrator tools only when that claim is present.

- Tier: `PLUS` or `PRO`
- Duration: 1–3650 days from redemption
- Exactly one code per request
- Redemption window: 1–365 days (default 30)

Codes contain high-entropy random data. Plaintext is returned once and only its SHA-256 digest is stored. Save each code in a secure password manager and distribute privately.

## Device-bound redemption

The app generates an ECDSA P-256 key pair in Android Keystore, exports only the public key, requests `createDeviceChallenge`, signs its nonce, then calls `redeemSecretCode`. The private key never leaves Android Keystore.

The server verifies the signature and atomically consumes the challenge and code. Every entitlement refresh also requires a fresh proof from the same device key before a secret-code grant is returned. Copying the Firebase anonymous session alone does not transfer the grant.

Do not use IMEI, serial number or Android ID. Current binding is proof-of-possession using an Android Keystore key; it does not yet verify hardware attestation. Rooted/compromised devices may weaken this protection. Hardware-backed key attestation and Play Integrity device-level checks remain additional security work.

## Revocation and recovery

`adminRevokeSecretCode` marks the code revoked and revokes its associated entitlement. A redeemed code is single-use and cannot be transferred to another UID or key. Android Keystore keys may be deleted on uninstall or device reset; if the owner cannot prove possession of the original key, revoke the old code and issue a replacement.

## Provisioning the owner

1. Open Director X > Settings > Membership & Billing on the owner's device.
2. In Firebase Console > Authentication > Users, find the anonymous user created by that device and copy its UID.
3. On a trusted workstation with Application Default Credentials, run:

```sh
GOOGLE_APPLICATION_CREDENTIALS=/secure/path/admin-service-account.json \
  node backend/scripts/set-admin-claim.mjs FIREBASE_UID
```

4. Sign out and back in (or restart the app) so Firebase refreshes the ID token. The administrator panel should then appear.

Never commit the service-account credential file or plaintext codes.
