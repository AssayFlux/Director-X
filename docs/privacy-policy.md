# Director X Privacy Notice

**Status: pre-release draft — not approved for publication.**  
**Product:** Director X for Android  
**Developer name shown in the app:** AssayFlux  
**Application ID:** `com.directorx.editor`  
**Privacy contact:** assayflux@gmail.com

This notice describes source-visible Alpha behavior. It is not a verified statement about a signed release. Before publication, verify the exact APK/AAB, merged manifest, resolved SDK graph, deployed Firebase services, observed network traffic, backup behavior and deletion paths. The owner must approve the final text and publish it at a stable public URL.

## Media and project content

Director X processes video, audio, images, timelines, captions, overlays, project metadata, thumbnails and exports selected or created by the user. Local editing workflows process media on-device where the relevant feature supports it. Project databases, autosave/recovery state, generated media, proxies, temporary files and model assets may be stored in app-managed storage.

Android backup rules may treat project metadata differently from imported source media. Users can use the in-app project archive/export workflow to transfer a project. Exported or shared copies are outside the app's control.

## Media metadata and model assets

The app extracts media duration, codec, dimensions and related metadata for editing. The current Alpha build configuration packages selected model/sidecar payloads into the Android application and extracts them to app-private storage with checksum verification. Other catalogue models may be optional user-initiated downloads. Downloading requires network access; extraction of bundled assets does not require a model-host request.

Model processing is intended to run locally when the exact model and runtime are installed and supported. Feature availability, language coverage and device requirements vary. A model file's presence does not mean the feature is enabled or supported on every device.

## Diagnostics and AI/network services

Preferences and editing settings are stored locally. Source code includes diagnostic/process history and crash-related records. A diagnostic bundle may contain app/device state and is user-initiated; inspect it before sharing. The exact release SDK graph and network behavior must be checked; this notice does not claim that no SDK collects diagnostics or performance data.

The source includes a consent-gated MediaPipe task-metrics category. If enabled in the submitted build, Google Play Services/DataTransport may process anonymous task/performance metrics such as app/version, task/mode, invocation counts, latency and initialization errors. The intended metrics flow does not send media frames or pixels; verify with release-build network capture.

Cloud generative AI is conditional on a provider being configured and enabled. If present, Director X must identify the provider and exact content sent before user consent. Provider retention/deletion terms apply. Optional update checks and model downloads may contact their respective network services. Verify the exact release flags and SDK providers.

## Membership and account data

When membership is used, the app may create a Firebase Authentication anonymous identity. The Firebase UID associates the customer with server-side entitlements. For subscription purchase or restore, the app sends a Google Play purchase token and product/base-plan information to the Director X backend for verification with the Google Play Developer API. The backend may store verified entitlement state, expiry, token hashes and obfuscated account identifiers for access, restore and replay prevention.

Google Play processes payment credentials. The documented Director X verification flow does not receive full card or bank-account details. Firebase Authentication, App Check, Cloud Functions and Firestore are used by source integration; production deployment and retention must be verified.

The source also includes secret-code redemption using a server challenge and a device public key. The private key is intended to remain in Android Keystore. Backend hashes and entitlement state must be verified against the deployed service before publication.

## Deletion and retention

The source provides an in-app account/server-data deletion workflow under Settings → Membership & Billing. Its intended behavior removes the Firebase anonymous user and UID-linked entitlement, challenge, rate-limit and event records, revokes relevant code associations and removes raw purchase tokens from the backend.

Pseudonymous purchase-token/account hashes may be retained to prevent replay and support restoration of an active Google Play purchase. Revoked secret-code hashes may remain to prevent reuse. Users may request removal of retained purchase hashes; this can permanently prevent restoration of the associated purchase through Director X.

Deleting a Director X account does not cancel a Google Play subscription. Cancel it through Google Play. Local projects and media remain on the device unless separately deleted. Clearing app storage or uninstalling removes app-private data subject to Android backup behavior and copies exported/shared elsewhere.

If the app cannot be opened, users may request deletion by contacting assayflux@gmail.com. Do not email purchase tokens, secret codes or private keys. The developer must monitor this contact and publish a stable account-deletion URL before Play submission.

## Permissions

The current main manifest declares RECORD_AUDIO, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PROCESSING, FOREGROUND_SERVICE_DATA_SYNC (max SDK 34), POST_NOTIFICATIONS, VIBRATE, INTERNET and ACCESS_NETWORK_STATE. The camera hardware feature is optional; the main manifest does not declare CAMERA. It does not declare broad READ_MEDIA_* or MANAGE_EXTERNAL_STORAGE permissions. The separate streaming variant declares NEARBY_WIFI_DEVICES and ACCESS_LOCAL_NETWORK and is not the normal release variant. Verify the merged manifest and runtime prompts of the exact submitted build.

## Contact and publication

Privacy questions and data-deletion requests: **assayflux@gmail.com**.

This is a draft. Do not submit it as the final Play privacy policy until the owner has verified the exact release build, network traffic, SDK providers, Firebase/Play configuration, backup/deletion behavior and retention periods, and approved the final text.
