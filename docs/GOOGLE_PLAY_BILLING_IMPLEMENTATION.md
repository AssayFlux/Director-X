> **Gamma integration note:** This document records the Alpha billing implementation and historical verification state. It is not proof that billing is configured or operational in Gamma. Keep paid entitlements fail-closed until the exact Gamma build, deployed Firebase backend, Play Console products, IAM, RTDN and license-tester lifecycle are verified.

> **Current status — 16 Dec 2026:** BillingClient and server-side purchase-verification source are integrated in Alpha; this is not a live subscription service. Play Console products/base plans, Firebase deployment, Android Publisher IAM, RTDN and full license-tester lifecycle tests remain outstanding. Keep paid entitlements fail-closed until verified. See [current repository audit](CURRENT_STATUS.md).

# Director X Google Play Billing

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](CURRENT_STATUS.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Status: Android and server source integration implemented; not live or release-ready.** Firebase deployment/configuration, Play Console products and RTDN, full entitlement-boundary audit, and end-to-end license-tester acceptance remain outstanding.

## Locked product configuration

- Package: `com.directorx.editor`
- Subscription product: `directorx`.
- Base plans: `plus-monthly`, `plus-yearly`, `pro-monthly`, and `pro-yearly`; all are auto-renewing.
- One-time product: `watermark_free_export`, Rent purchase option, 72-hour rental.
- Plus/Pro tier is derived from the exact base-plan ID; there are not separate Plus and Pro subscription product IDs.
- No promotional offer IDs are currently used by the client; it selects the base-plan offer with no offer ID.
- Prices, tax handling and regional availability are configured in Play Console, never hardcoded in the app.
- Google Play processes customer payments; the merchant payments profile controls payout destination and payout timing.

## Purchase trust flow

1. Android queries Play product details and launches official Play checkout.
2. The client sets `BillingFlowParams.setObfuscatedAccountId` to SHA-256(`directorx:<Firebase UID>`).
3. Android sends the purchase token to callable function `verifyPlayPurchase`.
4. Backend authenticates the Firebase UID, enforces App Check and calls `purchases.subscriptionsv2.get`.
5. New purchases must match the Play obfuscated account ID to the current Firebase UID. Restore can rebind a verified Play token to a fresh anonymous UID after reinstall; an already-recorded token can move only when its stored Play account identifier matches.
6. It matches exact product/base-plan allowlists and grants only ACTIVE, IN_GRACE_PERIOD, or unexpired CANCELED states. Pending, paused, on-hold, expired and unknown states grant Free.
7. Token ownership and entitlement writes are transactional; token replay across unrelated customer identities is rejected.
8. A valid unacknowledged purchase is acknowledged only after the server grant is persisted.
9. RTDN is only a signal; the backend re-fetches the authoritative subscription record. Duplicate events are idempotent.
10. The app refreshes `getMyEntitlements` on app foreground; a client purchase callback alone never unlocks paid features.

## Upgrades, downgrades and restore

- Plus-to-Pro replacement uses Play's time-proration mode.
- Pro-to-Plus replacement is deferred until the paid Pro period ends.
- Deferred replacements retain the existing Pro grant until the transition becomes effective.
- Same-product monthly/yearly changes and cancellation are managed in Google Play.
- Reinstall restoration queries Play-owned subscription tokens and re-verifies them server-side. A changed anonymous UID is rebound only through the restore path and Play token checks.

## Entitlements and promotional codes

Play subscription grants and secret-code grants are separate records. Highest active, unexpired tier wins (Pro > Plus > Free). Expiry is derived from Play or server time. Secret-code grants are returned only when a fresh server challenge is signed by the device's Android Keystore key on every entitlement refresh. Firestore rules deny client writes to all entitlement, purchase-token, secret-code and audit collections.

## Firebase and Play Console deployment

1. Follow [Firebase Backend Setup](FIREBASE_BACKEND_SETUP.md).
2. Confirm the single `directorx` subscription and four exact active auto-renewing base plans in Play Console.
3. Confirm the `watermark_free_export` Rent purchase option is active with the 72-hour rental period and intended regional pricing.
4. Configure country availability, tax treatment and local price rounding in Play Console.
5. Grant the deployed Functions runtime service account the minimum Android Publisher permissions needed to read and acknowledge subscriptions; invite it in Play Console with app-scoped access.
6. Create the Pub/Sub RTDN topic, grant publisher IAM and set `PLAY_RTDN_TOPIC`.
7. Deploy Firestore rules, TTL policy and Functions.
8. Add license testers and verify purchase, pending, renewal, grace, hold, cancellation, refund/revocation, upgrade, deferred downgrade, restore and reinstall on an internal testing track.

## Remaining acceptance work

- Firebase project creation, Gradle client configuration, App Check registration and backend deployment.
- Publish the account-deletion page and enter its stable URL in Play Console; test the in-app deletion function and restore behavior after deletion.
- Full audit of every paid-feature entry point: UI, direct engine APIs, imported projects, preview, export and background jobs. The Stage 5 branch adds explicit export checks for imported color grades, keyframes, speed curves, background removal and professional mastering chains.
- Verify no QA-only entitlement path can unlock production features.
- Physical-device and Play license-tester lifecycle tests; no live purchase has been run from this repository session.
- Verify subscription management and payout settings in the owner's Play Console payments profile.
- Hardware key attestation for secret-code device binding.
- Complete JVM, API35/API37, release signing, AAB and Play policy gates.

Do not advertise Plus/Pro as purchasable until these client and deployment gates pass.


## 19 December 2026 — catalogue alignment follow-up

The Android client and Firebase domain mapping are being aligned to the owner-provided Play Console catalogue: one subscription product `directorx` with `plus-monthly`, `plus-yearly`, `pro-monthly`, and `pro-yearly`, plus the separate `watermark_free_export` 72-hour Rent product. This source change does not establish rental checkout, rental expiry/consumption, backend product verification, RTDN handling, or live Firebase deployment; those remain blocked until implemented and tested against the exact Play Billing Library API and Play Developer API response contracts.


## 19 December 2026 — payment-readiness implementation on `billing-catalog-integration`

The owner-reported Play Console catalogue is one subscription product `directorx` with four active auto-renewing base plans, plus `watermark_free_export` with active `rent` purchase option (`PT72H`). Catalogue state is owner-reported and is not independently proven by this repository.

The billing branch now contains source changes for:
- One `directorx` subscription product and the exact four base-plan IDs.
- Separate INAPP query and purchase launch for `watermark_free_export`, requiring the returned `rent` purchase option and a 72-hour ISO-8601 duration.
- Server verification with `purchases.productsv2.getproductpurchasev2`, product/option validation, Play completion timestamp, Firebase customer binding, replay/void checks, and a separate 72-hour rental entitlement.
- Server acknowledgement after successful verification; the rental token is retained for restoration during its active window and consumed after expiry to enable a subsequent rental.
- One-time product RTDN parsing and void/refund revocation.
- Rental-only watermark-free export: a rental does not raise the subscription tier, unlock Plus/Pro features, or change export quality limits.
- Brand watermark enforcement in the Transformer path and stream-copy bypass prevention.
- Membership UI for the 72-hour rental and rental entitlement policy tests.

**Not yet certified payment-ready:** this branch has not yet passed its exact-SHA Android/backend CI, been deployed to Firebase, been tested with a Play license tester, or been installed from an internal-track AAB. Do not merge or publish based solely on source edits. Confirm the RTDN topic subscribes to all one-time product notifications and voided purchases, and confirm the Functions runtime service account has Android Publisher access for both subscriptions and one-time product verification/acknowledgement/consumption.
