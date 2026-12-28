> **Current Alpha source note — 28 December 2026:** Selected model payloads are bundled into the Android package and extracted to app-private storage; other catalogue models may remain optional downloads. This replaces older blanket wording below that described all ML models as downloaded. This remains an engineering worksheet, not a verified Play Console declaration. Reconcile against the exact release merged manifest, resolved SDK graph, deployed backend and observed network traffic before submission.

> **Engineering worksheet — not a final Play declaration:** The live source/CI baseline is recorded in [REPOSITORY_AUDIT_ALPHA.md](REPOSITORY_AUDIT_ALPHA.md). Complete this worksheet only from the exact release merged manifest, resolved SDK inventory, observed device network traffic and owner/legal review. Do not submit draft answers as verified facts.

# Director X — Google Play Data Safety engineering worksheet

> **Current audit note — 28 December 2026:** The current repository audit is [REPOSITORY_AUDIT_ALPHA.md](REPOSITORY_AUDIT_ALPHA.md). Older source SHA and workflow references retained elsewhere in this document are historical and must not be read as verification of the current Alpha state.


**Status:** ENGINEERING REFERENCE ONLY — not a completed Play Console declaration. Updated 28 December 2026 for current Alpha model packaging, Firebase anonymous identity, Play subscriptions, secret codes and account deletion; no release network capture or deployed-backend verification has been added.  
**Audit date:** 28 December 2026  
**Source review baseline:** use the exact audited Alpha commit in [REPOSITORY_AUDIT_ALPHA.md](REPOSITORY_AUDIT_ALPHA.md); earlier SHA references are historical.

This worksheet is a source-level inventory, not a legal declaration or verified network audit. Reconcile it against the exact release merged manifest, resolved runtime SDKs, device network captures, provider contracts and the current Play Console form. Do not copy answers into Play Console without that verification.

## 1. Source-visible data categories

The current source manifest is `app/src/main/AndroidManifest.xml` on Alpha `ac334ea02c2fea30d426940ae15043c61dba3143`. It declares RECORD_AUDIO, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PROCESSING, FOREGROUND_SERVICE_DATA_SYNC (maxSdk 34), POST_NOTIFICATIONS, VIBRATE, INTERNET and ACCESS_NETWORK_STATE. It does not declare CAMERA, READ_MEDIA_IMAGES/VIDEO/AUDIO or MANAGE_EXTERNAL_STORAGE. The camera hardware feature is optional; feature declaration is not a camera permission. This remains source-manifest evidence only; inspect the merged release manifest.

The in-app Privacy dashboard and current source documentation describe the following. Collection/sharing behavior differs by category and must be confirmed in the release build.

- **Project content:** user-selected/user-created clips, overlays, timelines and captions; primarily app-private local storage. Backup behavior differs for project DB/autosave versus imported source media. Archive export is the supported project-transfer path.
- **Media metadata:** durations, codecs, dimensions and clip metadata extracted locally.
- **Bundled and downloaded models:** selected model payloads ship in the app and are extracted into app-private storage with checksum verification; other catalogue models may be installed by user-initiated network downloads. Bundled payloads are removed by uninstalling or clearing app storage; optional downloads can be removed through AI Models settings.
- **Preferences/templates/effect packs:** local app or project storage.
- **Diagnostics/crash/process history:** retained locally; diagnostic bundles are user-initiated and may contain app/device state. Users should inspect before sharing.
- **AI usage ledger:** local project/disclosure history; does not itself send media to a provider.
- **MediaPipe task metrics:** documented as off by default and consent-gated. If enabled, SDK may send anonymous task/performance metrics through Google Play Services DataTransport (app ID/version, task/mode, invocation/drop counts, latency and initialization errors). Input media frames/pixels are documented as remaining on device. Verify on-device.
- **Cloud generative calls:** dashboard category is conditional on a provider being configured and the feature enabled. Disclose provider, exact content and purpose before a call. Do not declare as active unless present in submitted build.
- **Update check:** normal Gradle flag is currently false. When enabled in a build, request to public GitHub Releases API compares version tags and transmits ordinary request metadata; no media/project content is intended to be sent.
- **Sentry/Glean:** current source documentation says these are not integrated. Recheck resolved SDK graph before submission.

## 1A. Membership and account data — new source integration

The following data flows are now represented in Alpha source. They must be verified against the deployed Firebase project and a real Play license-tester purchase before entering Play Console answers.

| Candidate Play category | Data handled | Purpose | Current source behavior |
|---|---|---|---|
| Personal info — User IDs | Firebase anonymous UID | Associate subscription and entitlement with an anonymous customer | Collected by Firebase Auth; no visible login |
| Financial info — Purchase history | Play purchase token, product/base plan, verified subscription state and expiry | Verify, restore and manage paid entitlement | Raw token sent to backend and stored server-side until account deletion |
| Device or other IDs | Obfuscated Firebase UID hash, purchase-token hash, Android Keystore public-key hash | Replay prevention, restore and single-device secret-code binding | Pseudonymous hashes stored server-side |
| App activity — Other app interactions | Subscription verification, restore, code redemption/revocation events | Deliver and secure membership | Server-side event records; UID-linked history deleted on account deletion |
| App integrity/security | Firebase App Check / Play Integrity attestation | Protect callable backend operations | Processed by Google services; no advertising use |

Director X does not receive card number, bank-account details or full payment credentials; Google Play handles payment credentials. Firebase/Google services process anonymous authentication, App Check and backend storage. No advertising SDK or ads use is part of this membership integration.

### Account deletion and retained hashes

An in-app Settings → Membership & Billing action deletes the Firebase Auth user, UID-linked entitlements, challenges, rate-limit records, subscription event history and UID-linked code associations. It revokes codes redeemed by the deleted UID and removes the raw Play purchase token. Pseudonymous purchase-token and obfuscated account hashes may be retained to prevent replay and support a later Play restore; revoked secret-code hashes may remain to prevent reuse. The user can request removal of retained purchase hashes, which permanently disables restoration of those purchases in Director X.

Account deletion does not cancel a Google Play subscription. The app must clearly direct the user to cancel through Google Play. Local project files remain on device. A public account-deletion page and its stable URL must be published and entered in Play Console.

## 2. Source manifest permissions to reconcile

The normal app manifest declares:
- RECORD_AUDIO — user-invoked audio recording/voiceover.
- FOREGROUND_SERVICE and FOREGROUND_SERVICE_MEDIA_PROCESSING — foreground media processing.
- FOREGROUND_SERVICE_DATA_SYNC capped at API 34 — documented compatibility fallback.
- POST_NOTIFICATIONS — foreground-work notifications where Android requires it.
- VIBRATE — haptics.
- INTERNET and ACCESS_NETWORK_STATE — optional downloads and enabled network features.
- Optional camera feature declaration; GLES 3 required.

The optional local-network streaming source set has additional nearby-device/local-network permissions. Normal Gradle configuration currently sets `LOCAL_NETWORK_STREAMING_ENABLED=false`; inspect the actual release merged manifest to confirm the optional source set is absent.

Permission presence does not by itself prove collection or sharing. Inspect merged manifest and runtime behavior.

## 3. Processing, sharing, retention and deletion

Source documentation describes core editing, model inference, metadata extraction and project storage as local. User-selected media must not be silently uploaded. Model downloads and update checks use network access. Consent-enabled MediaPipe metrics are the documented exception. Any configured cloud provider must be disclosed before content is sent.

Local records may persist until users delete the project/model, clear app storage or uninstall, subject to Android backup and exported copies. External provider retention is governed by provider terms and must be described before activation.

## 4. Required release verification

- [ ] Install exact release candidate on a clean device.
- [ ] Capture network traffic for install/first launch, ordinary editing, import/export, model download, diagnostics, metrics consent off/on, update check and each enabled provider.
- [ ] Identify endpoints, SDKs, data categories, purpose, sharing recipients, retention and deletion behavior.
- [ ] Verify no media, project, thumbnail or diagnostic content is transmitted without user action and disclosure.
- [ ] Inspect release merged manifest, packaged permissions and resolved runtime SDK inventory.
- [ ] Verify encryption in transit for every network endpoint.
- [ ] Reconcile collection/sharing answers with Google's current Data Safety definitions and each SDK/provider's documentation.
- [ ] Complete and submit the Play Console Data Safety form; retain the approved answer set privately.
- [ ] Re-run this review whenever permissions, SDKs, providers, model delivery or diagnostics change.

**Current status: NOT VERIFIED FOR PLAY SUBMISSION.** No deployed Firebase project, real Play license-tester lifecycle, account-deletion exercise, exact-release device traffic capture, final merged-manifest review or submitted Play declaration was evidenced in this audit. API 35/37 instrumentation failures are recorded in [the 12 December audit](RELEASE_READINESS_AUDIT_2026-12-12.md).

Official guidance: https://support.google.com/googleplay/android-developer/answer/10787469  
Related: [Privacy notice](privacy-policy.md) · [Release master checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md)
