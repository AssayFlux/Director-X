# Director X — Google Play Data Safety engineering worksheet

**Status:** ENGINEERING REFERENCE ONLY — not a completed Play Console declaration. Source review baseline updated 12 December 2026; no release network capture or merged-manifest verification has been added.  
**Audit date:** 12 December 2026  
**Source review baseline:** `ac334ea02c2fea30d426940ae15043c61dba3143`

This worksheet is a source-level inventory, not a legal declaration or verified network audit. Reconcile it against the exact release merged manifest, resolved runtime SDKs, device network captures, provider contracts and the current Play Console form. Do not copy answers into Play Console without that verification.

## 1. Source-visible data categories

The current source manifest is `app/src/main/AndroidManifest.xml` on Alpha `ac334ea02c2fea30d426940ae15043c61dba3143`. It declares RECORD_AUDIO, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PROCESSING, FOREGROUND_SERVICE_DATA_SYNC (maxSdk 34), POST_NOTIFICATIONS, VIBRATE, INTERNET and ACCESS_NETWORK_STATE. It does not declare CAMERA, READ_MEDIA_IMAGES/VIDEO/AUDIO or MANAGE_EXTERNAL_STORAGE. The camera hardware feature is optional; feature declaration is not a camera permission. This remains source-manifest evidence only; inspect the merged release manifest.

The in-app Privacy dashboard and current source documentation describe the following. Collection/sharing behavior differs by category and must be confirmed in the release build.

- **Project content:** user-selected/user-created clips, overlays, timelines and captions; primarily app-private local storage. Backup behavior differs for project DB/autosave versus imported source media. Archive export is the supported project-transfer path.
- **Media metadata:** durations, codecs, dimensions and clip metadata extracted locally.
- **Downloaded models:** optional ML model files stored locally and removable through AI Models settings.
- **Preferences/templates/effect packs:** local app or project storage.
- **Diagnostics/crash/process history:** retained locally; diagnostic bundles are user-initiated and may contain app/device state. Users should inspect before sharing.
- **AI usage ledger:** local project/disclosure history; does not itself send media to a provider.
- **MediaPipe task metrics:** documented as off by default and consent-gated. If enabled, SDK may send anonymous task/performance metrics through Google Play Services DataTransport (app ID/version, task/mode, invocation/drop counts, latency and initialization errors). Input media frames/pixels are documented as remaining on device. Verify on-device.
- **Cloud generative calls:** dashboard category is conditional on a provider being configured and the feature enabled. Disclose provider, exact content and purpose before a call. Do not declare as active unless present in submitted build.
- **Update check:** normal Gradle flag is currently false. When enabled in a build, request to public GitHub Releases API compares version tags and transmits ordinary request metadata; no media/project content is intended to be sent.
- **Sentry/Glean:** current source documentation says these are not integrated. Recheck resolved SDK graph before submission.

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

**Current status: NOT VERIFIED FOR PLAY SUBMISSION.** No exact-release device traffic capture, final merged-manifest review or submitted Play declaration was evidenced in this audit. API 35/37 instrumentation failures are recorded in [the 12 December audit](RELEASE_READINESS_AUDIT_2026-12-12.md).

Official guidance: https://support.google.com/googleplay/android-developer/answer/10787469  
Related: [Privacy notice](privacy-policy.md) · [Release master checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md)
