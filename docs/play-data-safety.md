# Director X — Google Play Data Safety worksheet

**Status: engineering worksheet only — not a verified Play Console declaration.**  
**Scope:** source-visible Alpha manifest, app integrations and documented data flows.

Reconcile this worksheet against the exact signed APK/AAB, merged manifest, resolved SDK inventory, deployed backend, observed network traffic and current Play Console form. Do not submit draft answers as verified facts.

## Data categories requiring verification

- **Project content (clips, overlays, timelines, captions):** user-selected and user-created media/project data. Local processing is intended for editing workflows. Verify backup, external-provider and sharing behavior.
- **Media metadata (durations, codecs, dimensions):** extracted locally for editing and media management.
- **Downloaded ML models (Whisper, MediaPipe):** selected assets are bundled in the current app package; other catalogue assets may be user-initiated downloads. Verify actual network and storage behavior.
- **Diagnostic logs and export-incident summaries (redacted):** local diagnostic/process records and user-initiated diagnostic bundles. Verify any SDK upload.
- **Crash records (fatal exception breadcrumbs):** source-visible crash/process diagnostics. Verify exact crash reporting providers and upload behavior.
- **Cloud generative video calls (consent-gated):** conditional only if a provider and feature are configured in the submitted build. Identify provider, content, purpose and retention before enabling.
- **AI usage ledger (per-project disclosure history):** local project/disclosure history; it does not prove that no other SDK telemetry is transmitted.

## Membership and account flows

The Alpha source contains Firebase anonymous identity, Play subscription verification/restore and secret-code device binding. Verify deployed Firebase configuration and real Play license-tester flows before declaring these categories.

Potential data includes Firebase UID, Play purchase token during verification, product/base-plan identifiers, verified entitlement and expiry, obfuscated account ID, token hashes, device public-key hashes, short-lived challenge signatures and App Check/Play Integrity signals. Google Play handles payment credentials; the documented backend flow does not receive full card/bank details.

The intended account deletion flow removes UID-linked backend records and raw purchase tokens. Pseudonymous purchase-token/account hashes may be retained for replay prevention and purchase restoration; revoked secret-code hashes may remain to prevent reuse. Account deletion does not cancel a Play subscription. Confirm deployed retention and deletion behavior.

## Main manifest permissions

The current main manifest contains:
- `android.permission.RECORD_AUDIO`
- `android.permission.FOREGROUND_SERVICE`
- `android.permission.FOREGROUND_SERVICE_MEDIA_PROCESSING`
- `android.permission.FOREGROUND_SERVICE_DATA_SYNC` (max SDK 34)
- `android.permission.POST_NOTIFICATIONS`
- `android.permission.VIBRATE`
- `android.permission.INTERNET`
- `android.permission.ACCESS_NETWORK_STATE`

The main manifest declares an optional camera hardware feature but does not request CAMERA. It does not declare READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_AUDIO or MANAGE_EXTERNAL_STORAGE. Verify picker/URI-grant behavior and the merged manifest.

## Streaming variant permissions

The separate streaming manifest declares:
- `android.permission.NEARBY_WIFI_DEVICES`
- `android.permission.ACCESS_LOCAL_NETWORK`

These belong to the optional streaming variant and must not appear in the normal release merged manifest unless the product decision changes.

## SDK, network and retention review

For the exact release, export the resolved runtime SDK graph; identify each data recipient and purpose; capture traffic for install, media import, editing, model download, diagnostics, membership, code redemption and deletion; verify MediaPipe metrics consent; verify update-check flags; record retention/deletion; and reconcile the Play Console form with measured behavior.

This worksheet is not a substitute for a public privacy policy, deployed account-deletion mechanism, backend configuration evidence or owner/legal approval. The production approval record remains blocked until privacy and Data Safety are verified for the exact release.
