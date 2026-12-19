[object Object]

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
