# Director X Secret-Code Administration

**Status: server-side issuance/redemption/revocation foundation only. Client key integration and deployment are not complete.**

## Issuance

Only a Firebase UID with server-controlled custom claim `admin=true` can call `adminGenerateSecretCodes`.

- Tier: `PLUS` or `PRO`
- Duration: 1–3650 days from redemption
- Count: exactly one
- Redemption window: 1–365 days (default 30)

Codes contain high-entropy random data. Plaintext is returned once and only its SHA-256 digest is stored. Keep returned codes in a secure password manager and distribute privately.

## Device-bound redemption

The app must generate an ECDSA P-256 key pair in Android Keystore, export only the public key, request `createDeviceChallenge`, sign its nonce, then call `redeemSecretCode`. The private key must never leave Android Keystore. The server verifies the signature and atomically consumes the challenge and code. Every entitlement refresh also requires a fresh proof from that same Android Keystore key before a secret-code grant is returned. A redeemed code cannot be used by another UID or key, and copying the Firebase session alone does not transfer the grant.

Do not use IMEI, serial number or Android ID. This is proof-of-possession binding, not proof of hardware-backed storage. Add Android key attestation and Play Integrity verification before treating it as strong anti-cloning protection.

## Revocation and administration

`adminRevokeSecretCode` marks the code revoked and revokes its associated active entitlement. Initial admin claim is provisioned out-of-band using `backend/scripts/set-admin-claim.mjs` on a trusted workstation with Application Default Credentials. Never commit the credential file.
