# Firebase Backend Setup

1. Create a Firebase project and register Android package `com.directorx.editor`.
2. Enable Authentication > Anonymous.
3. Create Firestore in production mode.
4. Configure App Check using Play Integrity for production.
5. Enable Blaze billing for deployed Cloud Functions and Pub/Sub.
6. Create a Google Play Android Publisher service identity, grant minimum app-scoped Play Console permissions for subscription lookup/acknowledgement, and configure the Functions runtime identity.
7. Create an RTDN Pub/Sub topic; configure Play Console monetization notifications to publish to it.
8. Install Firebase CLI and authenticate on a trusted workstation.
9. Select the Firebase project locally using `firebase use --add`; do not commit project-specific identifiers or credentials.
10. Run `cd backend/functions && npm install && npm test`.
11. Deploy from repository root with `firebase deploy --only firestore:rules,functions`.
12. Configure function parameters `PLAY_PACKAGE_NAME=com.directorx.editor` and `PLAY_RTDN_TOPIC=<actual-topic-name>`.
13. Verify IAM, App Check and Play Console access before enabling production checkout.

No Firebase project ID, `.firebaserc`, `google-services.json`, service-account key, Play credential or secret is included in this repository.
