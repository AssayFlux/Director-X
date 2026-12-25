# Director X Firebase backend setup

> **Branch applicability:** This operational guide is retained from the Alpha application/backend implementation. Gamma has not independently verified the deployed Firebase project, IAM, Play Console linkage, RTDN delivery or production data. Treat every cloud-console step as owner action and verify it against the exact Gamma release candidate before enabling paid access.

## 19 December 2026 — subscription and rental backend requirements

The billing branch includes callable functions `verifyWatermarkFreeRental` and `prepareWatermarkRentalRepurchase` in addition to subscription verification. The Functions runtime identity must be authorized in Play Console for the app's Android Publisher API operations used by the code:
- Read subscription purchases (`purchases.subscriptionsv2.get`).
- Acknowledge subscription purchases.
- Read one-time purchases (`purchases.productsv2.getproductpurchasev2`).
- Acknowledge active rental purchases.
- Consume expired rental purchases so a subsequent 72-hour rental can be purchased.

Configure Play RTDN for **subscriptions, voided purchases, and all one-time products**. The one-time product notification handler treats RTDN as a signal and re-fetches the purchase from the Developer API before updating an existing customer-bound rental record. The client verification call binds the initial rental to the Firebase anonymous UID; RTDN alone must never invent a customer mapping.

The 72-hour rental is computed from Google's `purchaseCompletionTime`, not the device clock. The server records a distinct `google_play_rental` entitlement; it never upgrades the customer's subscription tier. Active rental tokens are acknowledged and retained during the rental period for Play-owned purchase restoration, then consumed after expiry. A failed consume remains retryable when the customer next opens the membership screen or attempts another rental.

Owner-only deployment steps remain mandatory: enable the Google Play Android Developer API, invite the Functions runtime service identity in Play Console, configure Pub/Sub publisher IAM, deploy the Functions/Firestore rules, and send test RTDN messages. Repository source cannot prove these external settings.


The Android client calls `preparePlayPurchaseAccount` before opening subscription or rental checkout. This creates the server-side mapping from the Firebase UID to the obfuscated Play account ID before any RTDN can arrive. Consequently, the RTDN handler can resolve a first purchase even if the Android purchase callback is delayed or lost. The handler still re-fetches the purchase from the Android Publisher API and verifies the exact product/token before granting access.

For rentals, the backend additionally reads the live product using `monetization.onetimeproducts.get` and refuses to grant access unless the `rent` option is ACTIVE, its rental period is exactly `PT72H`, and it has no separate expiration period. The Functions runtime identity therefore needs Android Publisher API access for both the monetization catalogue read and purchase lifecycle endpoints.
