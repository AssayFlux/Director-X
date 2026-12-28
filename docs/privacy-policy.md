 > **Current Alpha source note — 28 December 2026:** Selected model payloads are bundled into the Android package and extracted into app-private storage on first launch; other catalogue models may remain optional downloads. This replaces older blanket wording below that described all ML models as downloaded. This document remains an unpublished draft and the exact release build, SDK graph, deployed backend, network behavior and deletion paths still require verification.

> **Publication status — draft:** This repository copy is not evidence that a public privacy-policy URL is live or that the policy has been reconciled against the exact release build and observed network traffic. Obtain owner/legal approval and verify the deployed URL before Play submission. See [current Alpha repository audit](REPOSITORY_AUDIT_ALPHA.md).

# Director X Privacy Notice

> **Current audit note — 28 December 2026:** The current repository audit is [REPOSITORY_AUDIT_ALPHA.md](REPOSITORY_AUDIT_ALPHA.md). Older source SHA and workflow references retained elsewhere in this document are historical and must not be read as verification of the current Alpha state.


**Product:** Director X  
**Developer name shown in app:** AssayFlux  
**Application ID:** `com.directorx.editor`  
**Last source review:** 28 December 2026  
**Status:** DRAFT — not approved or verified for publication. The exact release merged manifest, SDK graph and network behavior have not been audited on a signed release artifact.

This notice describes the data handling represented by the reviewed Director X Alpha source and project documentation, including anonymous Firebase identity, Google Play subscriptions and secret-code access. It is not a device network-traffic audit or a guarantee about optional build variants. Before publishing, the developer must verify the exact release build, all SDKs and providers, and the Play Console Data Safety answers. Publish this notice at a stable, publicly accessible URL and keep it consistent with the submitted app.

## Project media and local data

Video, audio, image, project, timeline, caption, thumbnail and export data selected or created by the user are processed for editing features. Core editing and project processing are designed to run on the device. Project databases and autosave documents may be included in Android backup, while imported source media and some generated dependencies may be excluded. Use the in-app project archive export/import flow to move a project with its app-managed media and dependencies.

## Media metadata and model assets

Media durations, codecs, dimensions and related clip metadata are extracted locally for editing. The current Alpha Gradle packaging task includes selected audio, vision, speech and segmentation payloads in the APK/AAB; the app copies these bundled files into app-private storage and verifies their pinned SHA-256 digests locally. Bundled model installation does not require a model-download request or user account. Other catalogue models may remain optional downloads; those require a network connection when the user chooses to install them and can be removed through Settings → AI Models. Bundled payloads are removed by uninstalling Director X or clearing its app storage. Verify the exact release variant and packaged APK/AAB before publication.

## Diagnostics and preferences

App preferences, project recovery reports, crash breadcrumbs, process-exit history and diagnostic records are documented as local. Diagnostic bundles are user-initiated and may contain app/device state. Review a bundle before sharing it. Raw encoder text and heap-dump inclusion have separate settings controls. The app should not silently upload diagnostic bundles; verify this on the exact release build.

## AI and network features

AI processing that uses an installed on-device model processes input media locally. Model availability and language coverage depend on the installed model and build. Some models require optional network downloads.

The Privacy dashboard documents a MediaPipe metrics category that is off by default and consent-gated. If enabled, the MediaPipe Tasks SDK may send anonymous task/performance metrics through Google Play Services DataTransport, such as app ID/version, task/mode, invocation/drop counts, latency and initialization errors. Input media frames and pixels are documented as remaining on device. Consent can be revoked in Settings → Privacy. This behavior must be confirmed by network capture.

Cloud generative features are conditional: if a provider is configured and enabled in a build, the app must identify the provider and content sent before the user consents to each call. Provider retention and deletion are governed by that provider's terms. Do not assume such a feature is enabled in every build.

The optional update check is disabled by the normal build flag reviewed for this notice. If enabled in a build, Director X requests the public GitHub Releases API to compare version tags. It does not need project media to perform that check; the remote service receives ordinary request metadata.

Current project documentation says Sentry and Glean telemetry providers are not integrated. Recheck the exact release SDK inventory before publication.

## Anonymous identity, subscriptions and secret codes

Director X creates a Firebase Authentication anonymous user identity when the connected membership service is used. There is no visible email/password sign-in. The anonymous Firebase UID is used to associate a customer's Play subscription and server-side entitlement records.

When a customer buys or restores a subscription, the app sends the Google Play purchase token, product/base-plan information and an obfuscated customer identifier to the Director X Firebase backend. The backend verifies the token with the Google Play Developer API and stores the verified subscription state, product, expiry and a token hash to prevent replay. Google Play processes the payment and holds the customer's payment method; Director X does not receive or store card numbers, bank-account details or full billing credentials.

The backend uses Firebase Authentication, Firebase App Check, Cloud Functions and Firestore. App Check uses Play Integrity for release builds. Google services process the authentication, app-integrity and subscription-verification requests required to provide membership and prevent fraud.

For secret-code redemption, the app sends the one-time code, a device public key and a signature over a short-lived server challenge. The private key remains in Android Keystore. The backend stores a hash of the device public key and a hash of the secret code, not the plaintext code or private key. The public key and signed challenge are used to bind the code entitlement to the same device key.

The categories of data processed for these functions include:
- Anonymous user ID (Firebase UID).
- Google Play purchase token during verification, product and base-plan identifiers, subscription state and expiry.
- Obfuscated customer/account identifier and purchase-token hash for replay prevention and restoration.
- Device public-key hash and short-lived signed challenge for secret-code device binding.
- Secret-code hash, tier, expiry and redemption/revocation state.
- App Check / Play Integrity attestation data required to protect backend calls.

These records are used for subscription delivery, restore, fraud prevention, entitlement enforcement and security. They are not used for advertising. Google Play handles payment credentials separately.

### Account and server-data deletion

Users can open Settings → Membership & Billing → Delete account and server data. This deletes the Firebase anonymous user, entitlement records, device challenges, rate-limit records, subscription event history and UID-linked secret-code associations. Redeemed secret codes are revoked. Raw Google Play purchase tokens are deleted from Director X's backend.

To prevent token replay and permit restoration of a still-active Play subscription after reinstall, the backend may retain pseudonymous purchase-token hashes and obfuscated Play-account hashes with no Firebase UID. Secret-code hashes may also remain in revoked/issued records to prevent reuse. These retained hashes do not contain the raw purchase token, Firebase UID, device private key or plaintext code. A user may contact the developer to request removal of retained pseudonymous purchase hashes; doing so permanently prevents restoration of the associated purchase through Director X.

Deleting the Director X account does **not** cancel a Google Play subscription. Customers must cancel any active subscription in Google Play. Local projects and media remain on the device and are not deleted by server-account deletion.

If the app cannot be opened, users can request deletion using the public account-deletion page or by emailing assayflux@gmail.com with the anonymous account ID displayed in Membership & Billing. Do not email a purchase token, secret code or private key. The developer must publish the account-deletion page at a stable public URL and monitor deletion requests.

## Permissions

The current source manifest declares RECORD_AUDIO for user-invoked recording; FOREGROUND_SERVICE and FOREGROUND_SERVICE_MEDIA_PROCESSING for media processing; FOREGROUND_SERVICE_DATA_SYNC capped at API 34 for compatibility; POST_NOTIFICATIONS where required; VIBRATE; INTERNET; and ACCESS_NETWORK_STATE. The camera hardware feature is optional but the source manifest does not request CAMERA. It does not request READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_AUDIO or MANAGE_EXTERNAL_STORAGE. Optional local-network streaming build variants may add nearby-device/local-network permissions and are disabled in the normal release configuration. The exact release merged manifest and runtime permission prompts must be checked before submission.

## Sharing, retention and deletion

Source documentation describes user-selected source media as not silently uploaded. Users control export and sharing of projects and diagnostic bundles. Local project data, preferences, models and diagnostics may be removed through relevant in-app controls; clearing app storage or uninstalling removes app-private data subject to Android backup copies and files exported/shared elsewhere. Deleting a project does not delete copies already exported or shared.

If the user explicitly invokes a configured external AI provider, that provider may process the content identified in the consent step. Requests to delete provider-held data must be directed to the provider under its published terms. Provider retention must be reviewed before enabling an integration.

## Contact

Privacy questions and data-deletion requests: **assayflux@gmail.com**. The developer must monitor this address and handle requests under applicable law and the actual retention practices.

## Publication conditions

This draft was updated for the 13 December 2026 membership, billing and account-deletion source changes. It remains unverified until the exact release build, deployed Firebase project, published deletion URL and real network behavior are audited.

This notice is not ready to be treated as final until:
1. The exact production release merged manifest and SDK inventory are reviewed.
2. Network traffic is captured for ordinary use, downloads, diagnostics, metrics consent off/on and each enabled provider.
3. Actual collection, sharing, retention and deletion behavior is reconciled with this text.
4. The responsible legal entity/contact is confirmed by the developer.
5. This notice is published at a stable public URL and the same URL is entered in Play Console.
6. Play Data Safety answers are completed from observed behavior, not inferred from this draft.
7. The account-deletion page is published and its stable URL is entered in Play Console.
8. Account deletion, subscription restore after deletion, and the separate Play cancellation path are tested end to end.

Related: [Play Data Safety worksheet](play-data-safety.md) · [Release master checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md)
