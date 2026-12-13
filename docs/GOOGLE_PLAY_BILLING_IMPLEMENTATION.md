# Director X Google Play Billing

**Status: Android and server source integration implemented; not live or release-ready.** Firebase deployment/configuration, Play Console products and RTDN, full entitlement-boundary audit, and end-to-end license-tester acceptance remain outstanding.

## Locked product configuration

- Package: `com.directorx.editor`
- Subscription products: `directorx_plus`, `directorx_pro`
- Base plans on each: `monthly`, `yearly`
- Price and regional availability are configured in Play Console, never hardcoded in the app.
- Google Play processes customer payments; the merchant payments profile controls payout destination and payout timing.

## Purchase trust flow

1. Android queries Play product details and launches official Play checkout.
2. Android sends the purchase token to callable function `verifyPlayPurchase`.
3. Backend authenticates the Firebase UID, enforces App Check and calls `purchases.subscriptionsv2.get`.
4. New purchases must match the Play obfuscated account ID to SHA-256(`directorx:<Firebase UID>`). Restore can rebind a verified token to a fresh anonymous UID after reinstall; an already-recorded token can move only when the stored Play account identifier matches.
5. It grants only ACTIVE, IN_GRACE_PERIOD, or unexpired CANCELED states; pending, paused, on-hold, expired and unknown states grant Free.
6. Token ownership and entitlement writes are transactional; a token claimed by another UID is rejected.
7. A valid unacknowledged purchase is acknowledged only after the server grant is persisted.
8. RTDN is treated only as a signal; the backend re-fetches the authoritative subscription record.
9. App refreshes `getMyEntitlements`; the client callback itself never unlocks paid features.

## Entitlements

Play subscription grants and secret-code grants are separate records. Highest active, unexpired tier wins (Pro > Plus > Free). Expiry comes from Play or server time. Secret-code grants are returned only when a fresh server challenge is signed by the device's Android Keystore key on every entitlement refresh. Firestore rules deny client writes to all entitlement, purchase-token, secret-code and audit collections.

## Firebase deployment

1. Create Firebase project; register package `com.directorx.editor`.
2. Enable Authentication > Anonymous.
3. Create Firestore database and deploy `firestore.rules`.
4. Configure App Check with Play Integrity for production.
5. Enable Blaze billing for Cloud Functions and Pub/Sub.
6. Grant the deployed Functions runtime service account the minimum Android Publisher permissions needed to read and acknowledge subscriptions. Invite it in Play Console with app-scoped access.
7. Create a Pub/Sub topic and configure Play Console RTDN to publish to it. Set `PLAY_RTDN_TOPIC` to its exact name.
8. Deploy with Firebase CLI from a trusted workstation. The repository intentionally has no project ID, `.firebaserc`, Firebase client config or private service-account credential.
9. Create the four subscription/base-plan combinations exactly as configured above; configure local prices and availability.
10. Add license testers and verify the full lifecycle on an internal testing track.

## Outstanding Android work

- Integrate Billing Library 9.2.1 and Firebase Android BoM 35.3.0.
- Configure Firebase app with owner-generated `google-services.json` and anonymous sign-in.
- Configure Play Integrity App Check in production; use debug App Check provider only in controlled development.
- Set `BillingFlowParams.setObfuscatedAccountId` to SHA-256(`directorx:<Firebase UID>`) before checkout; backend requires this value.
- Implement product query, base-plan offer token selection, purchase launch, pending state, purchase-token submission, restore/re-query, and subscription status refresh.
- Merge server grants with existing feature policy and enforce them at every editor/engine/export/background boundary.
- Backend state mapping, linked-token replacement, grace/hold/expiry/refund revocation, and process-restart refresh are implemented in source; validate each with real Play license-tester lifecycle scenarios.
- Remove all QA-only grant pathways from production builds.
- Run Play license-tester end-to-end tests and the repository's separate API35/API37 acceptance gates.

Do not advertise Plus/Pro as purchasable until these client and deployment gates pass.
