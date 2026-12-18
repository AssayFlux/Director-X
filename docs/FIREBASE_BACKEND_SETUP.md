> **Current status — 16 Dec 2026:** Firebase Functions/Firestore/Auth/App Check integration source exists in Alpha, and backend policy/type checks passed in PR run #1229. No live Firebase deployment or production IAM/App Check/RTDN acceptance is established by that result. Follow the owner-controlled deployment checklist in [Deferred Release Work](CURRENT_STATUS.md).

# Firebase Backend Setup — Director X

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](CURRENT_STATUS.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Status:** configuration guide for the source integration. No Firebase project is connected or deployed by this repository.

## 1. Firebase project

1. Create a Firebase project and register Android package `com.directorx.editor`.
2. Enable Authentication > Sign-in method > Anonymous.
3. Create a Firestore database in production mode.
4. Deploy the checked-in Firestore rules and TTL configuration.
5. Upgrade the project to Blaze billing for Cloud Functions and Pub/Sub.
6. Enable the Google Play Android Developer API in the linked Google Cloud project.

## 2. App Check and Android configuration

1. Register the release app in Firebase App Check and configure Play Integrity.
2. The release source uses `PlayIntegrityAppCheckProviderFactory`; debug, QA and streaming builds use the debug provider.
3. Run a debug build once, copy the App Check debug token from Logcat, and register it under Firebase Console > App Check > Apps > Debug tokens. Never use a debug token in production.
4. Firebase is initialized through the app's manual `FirebaseOptions` path. The Google Services Gradle plugin is intentionally not applied, so a checked-in `google-services.json` is not required. Supply the current Android App ID, API key, and project ID to the production build through the owner-controlled Gradle properties or environment variables; do not restore stale project configuration or add a second Firebase initialization path.

Optional owner/CI overrides may still be supplied through `~/.gradle/gradle.properties` (never commit this file); these override the checked-in public client configuration:

```properties
directorxFirebaseAppId=1:YOUR_PROJECT_NUMBER:android:YOUR_APP_ID
directorxFirebaseApiKey=YOUR_FIREBASE_ANDROID_API_KEY
directorxFirebaseProjectId=YOUR_FIREBASE_PROJECT_ID
directorxFirebaseFunctionsRegion=us-central1
```

Equivalent environment variables are `DIRECTORX_FIREBASE_APP_ID`, `DIRECTORX_FIREBASE_API_KEY`, `DIRECTORX_FIREBASE_PROJECT_ID`, and `DIRECTORX_FIREBASE_FUNCTIONS_REGION`. The checked-in callable and RTDN functions are pinned to `us-central1`; keep the client region set to `us-central1` unless the backend region is deliberately changed in the same reviewed deployment. These are public Firebase client configuration values, not service-account credentials. Restrict the API key to the Android package and signing certificates. Production release/build/bundle tasks fail when the required values are missing.

## 3. Google Play API and RTDN

1. Create a dedicated service identity for the deployed Cloud Functions runtime.
2. Grant the minimum Android Publisher permissions needed to read subscription status and acknowledge purchases.
3. Invite that service account in Play Console with app-scoped access. Do not put its private key in GitHub or the APK.
4. Create a Pub/Sub topic for Play Real-time Developer Notifications.
5. Configure Play Console Monetization > Monetization setup > Real-time developer notifications to publish to that topic.
6. Grant the Google Play developer notifications publisher identity permission to publish to the topic.
7. Configure `PLAY_PACKAGE_NAME=com.directorx.editor` and `PLAY_RTDN_TOPIC=<actual-topic-name>` for Functions.

## 4. Deploy

1. Install Firebase CLI and authenticate on a trusted workstation with an identity authorized for the intended Firebase project.
2. Set `DIRECTORX_FIREBASE_PROJECT_ID` to the exact new Firebase project ID in that workstation's shell. Confirm it matches the production app configuration; never rely on a stale default project alias.
3. Run `cd backend/functions && npm ci && npm test`.
4. From `backend/functions`, run `DIRECTORX_FIREBASE_PROJECT_ID=<new-project-id> npm run deploy`. The deploy script requires the explicit project ID and deploys Firestore rules, indexes, and Functions together.
5. Confirm Functions are deployed in the configured region, App Check enforcement is active, Pub/Sub IAM is correct, and Firestore TTL is enabled for `deviceChallenges.expiresAt` and `redemptionRateLimits.expiresAt`.

## 5. Owner-only secret-code administrator

1. Install Director X on the owner's device and open Membership & Billing once to create its anonymous Firebase identity.
2. In Firebase Console > Authentication > Users, locate that device's anonymous user and copy its UID.
3. On a trusted workstation with Firebase Admin Application Default Credentials, run:

```sh
GOOGLE_APPLICATION_CREDENTIALS=/secure/path/admin-service-account.json \
  node backend/scripts/set-admin-claim.mjs FIREBASE_UID
```

4. Sign out/in or restart the app to refresh the custom claim. The Membership screen then displays the owner-only code issuance and revocation controls.
5. The owner can issue exactly one code per request. Plaintext is shown once; save it securely before leaving the screen.

Do not commit Firebase project credentials, service-account JSON, private keys, purchase tokens, or generated secret codes.
