> **Gamma branch note:** The audit rows and run IDs below describe the historical Alpha release baseline, not the current Gamma integration branch. Gamma is not release-cleared by this checklist. Before a Gamma release, reconcile every item against the exact Gamma commit, workflow refs, merged manifest, signed AAB, backend deployment and device acceptance evidence. Do not dispatch an Alpha-only production workflow from Gamma.

# Director X — Google Play release master checklist

> **Live status — 16 December 2026:** This is the release-owner checklist, not a current CI report. Current Beta engineering and verification state is tracked in [Beta completion status](CURRENT_STATUS.md). The current Alpha app identity is `versionName = v0.1.4` / `versionCode = 5`, loaded from the repository-root `version.properties`; production release remains NO-GO until all applicable gates below are evidenced.


**Audit snapshot:** 12 December 2026; monetization follow-up 13 December 2026  
**Repository:** `AssayFlux/Director-X`  
**Branch audited:** `Alpha`  
**Historical compile-failure commit:** `00e4a5b5a66b31e860f5bc3696a81dc859605aec`  
**Historical audited source:** `ac334ea02c2fea30d426940ae15043c61dba3143`; see the latest `Alpha` commit for subsequent monetization work.  
**Current decision:** **NOT READY FOR GOOGLE PLAY SUBMISSION**

This is the public engineering release checklist. It contains no signing secrets, private account information or credentials. It is not legal advice, a Play Console declaration, or proof that any test passed. Check every item against the exact candidate commit and artifact.

## 1. Current release decision

The current Alpha revision is not release-cleared. Latest evidence is [acceptance run 48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987). The earlier owner-directed test deferral is superseded: the suites ran and failed as detailed in [Release Readiness Audit](CURRENT_STATUS.md). See the [source-linked issue register](CURRENT_STATUS.md).

| Gate | Current evidence | Decision |
|---|---|---|
| JVM / static / QA APK | JVM, CodeQL, repository policy, native advisory and QA APK 16 KB alignment checks passed in run 48985898987. | **PARTIAL PASS** |
| API 35 / API 37 acceptance | API 35: 57 tests / 6 failures. API 37: 52 passed / 10 failed / 1 known-assumption. | **FAILED** |
| CodeQL | Java/Kotlin and Python CodeQL passed in run 48985898987. | **PASS** |
| Release AAB | Optional signed-AAB job was skipped in run 48985898987. | **NOT BUILT** |
| Signed release artifact | No AAB from run 48985898987; owner-supplied local artifact/hash must be separately recorded and verified. | **NOT VERIFIED IN CI** |
| Play App Signing / upload identity | Repository records a certificate/alias that needs owner-side comparison with Play Console | **OWNER ACTION REQUIRED** |
| Version code | `version.properties` declares code 5 / name v0.1.4; verify code 5 is unused in every Play track and inspect the final AAB | **OWNER ACTION REQUIRED** |
| Billing and paid entitlements | Android BillingClient, anonymous Firebase client, server verification/RTDN and secret-code source are present; Firebase deployment and live purchase lifecycle are not evidenced | **BLOCKED if Plus/Pro are sold or unlocked** |
| Privacy / Data Safety | Source-level worksheet exists; no exact-release network capture or final Play declaration evidence | **BLOCKED** |
| Licensing | Root LICENSE still contains owner/legal placeholders; native/model obligations need release-variant reconciliation | **BLOCKED** |
| Store listing / declarations | Fastlane English metadata exists; no evidence of completed Play Console listing, rating, audience, app access or policy forms | **OWNER ACTION REQUIRED** |
| Device acceptance | API 35 and API 37 suites executed and failed; physical-device acceptance remains outstanding. | **FAILED / NOT VERIFIED** |

Latest evidence:
- [Audited source ac334ea0](https://github.com/AssayFlux/Director-X/commit/ac334ea02c2fea30d426940ae15043c61dba3143)
- [Acceptance run 48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987)
- [Release readiness audit](CURRENT_STATUS.md)
- [Audit issue register](CURRENT_STATUS.md)

## 2. Engineering and functional acceptance

- [x] Add the missing `SelectAll` and mirrored `VolumeOff` imports in `TimelineToolbar.kt`; QA compilation passed in run 48985898987.
- [ ] JVM, API 35 instrumentation/Room migration, and API 37 managed-device suites must complete successfully on the current Alpha candidate; these are now enabled in normal CI.
- [ ] Run all mandatory tests on the same candidate SHA; retain XML, logcat, benchmark and test reports.
- [ ] Resolve all test failures or document an explicitly approved, evidence-backed platform limitation. Do not delete, skip, weaken or reclassify tests solely to obtain green CI.
- [ ] Verify import, edit, save, close/reopen, recovery, archive export/import and project migration using representative projects.
- [ ] Verify timeline operations, undo/redo, trim/split, transitions, titles, overlays, audio mixing, effects, captions, proxy media and export.
- [ ] Verify preview/export parity for transitions, backgrounds, audio effects, colour, transforms, HDR and captions.
- [ ] Test interrupted, resumed, canceled, low-storage, low-memory, thermal and process-death export cases on supported physical devices.
- [ ] Test large fonts, accessibility services, contrast, RTL, pseudo-locales, touch target sizes, rotation, multi-window and supported screen sizes.
- [ ] Verify every user-visible AI feature end-to-end on real devices, including model download, checksum, offline use, cancellation, deletion, failure and fallback. Keep planned/unavailable features out of store claims.
- [ ] Validate supported media formats, codecs, frame rates, resolutions, HDR paths and device/ABI matrix.
- [ ] Run performance, startup, memory, battery, thermal and export-duration benchmarks on representative physical devices.

Known capability boundary: the current project documentation marks AI green screen/MODNet HD matting, Real-ESRGAN upscaling, RIFE interpolation, style transfer, SAM/MobileSAM tap-to-segment, future Moonshine/Sherpa ASR and Kokoro Pro TTS as planned/not integrated. Do not advertise them as available.

## 3. Build, package and Android policy

- [ ] Resolve compilation errors and require QA and release variants to compile from the exact release commit.
- [ ] Confirm `applicationId = com.directorx.editor`; do not change package identity for an update to an existing listing.
- [ ] Confirm target API and all current Google Play target-API requirements at submission time.
- [ ] Confirm minSdk, supported ABIs, device exclusions and feature declarations match the intended audience.
- [ ] Inspect the **release merged manifest**, not only the source manifest; reconcile permissions, exported components, intent filters, backup rules, foreground-service types and SDK-added permissions.
- [ ] Run Android lint and resolve release-relevant warnings.
- [ ] Verify 16 KB page-size alignment for every packaged native library and every shipped ABI in the actual release AAB/APKs.
- [ ] Verify native libraries, duplicate classes, ABI splits and bundletool per-device download size; keep the base module below 500 MB and cumulative compressed install-time payload below 4 GB, and record the >200 MB mobile-data warning if applicable.
- [ ] Generate dependency and native SBOMs, provenance, checksums, license notices and vulnerability/advisory reports for the exact artifact.
- [ ] Confirm no debug flags, QA harnesses, test endpoints, local-network streaming or unintended update checks are enabled in the release variant.
- [ ] Confirm backup/restore and data-extraction behavior is intentional and disclosed.

## 4. Signing and version identity — owner-controlled

Current release identity from `version.properties`: package `com.directorx.editor`, `versionCode = 5`, `versionName = v0.1.4`. Verify code 5 is greater than every version code already uploaded to every Play track and confirm the uploaded AAB carries these exact values.

- [ ] In Play Console, confirm whether Play App Signing is enabled.
- [ ] Record the Play app-signing certificate and upload certificate fingerprints separately.
- [ ] Compare the expected upload key with `app/release-signing-identity.json` and the actual keystore using trusted local tooling.
- [ ] Confirm key custody, access control, encrypted backups and recovery procedure. Keep the keystore and passwords out of Git, issues, public documents and build artifacts.
- [ ] Confirm the maximum version code already uploaded to every Play track; choose a strictly greater integer.
- [ ] Keep the application ID unchanged for an existing listing.
- [ ] Build from a reviewed, immutable Alpha commit and record commit SHA, workflow run, artifact SHA-256, signing certificate and version values in a private release record.
- [ ] Verify AAB signature and bundle contents with Android tooling; a workflow name or a QA APK is not release evidence.

Do not replace or regenerate a signing key based only on an alias name. Resolve the actual Play Console certificate relationship first.

## 5. Billing and product tiers

The source now contains the Play Billing client, anonymous Firebase identity/App Check, backend purchase verification/acknowledgement/RTDN, secret-code issuance/redemption/revocation and a fail-closed entitlement projection. Source code is not proof of a deployed or tested production payment system.

If Plus/Pro are to be sold or paid features unlocked in the Play build:
- [ ] Align source product mapping to the actual Play Console catalogue: `directorx` with `plus-monthly`, `plus-yearly`, `pro-monthly`, `pro-yearly`. Initial client/backend mapping work is in `billing-catalog-integration`; it is not yet fully verified.
- [ ] Re-test subscription purchase launch, same-product base-plan replacement, restore/re-query and server verification against the exact single-product catalogue.
- [ ] Update server verification and RTDN processing for the exact single-product base-plan catalogue; complete automated and license-tester validation.
- [x] Implement source state handling for pending, active, grace, canceled, paused/on-hold, expiry, replacement and revocation; validate against real Play lifecycle events before release.
- [ ] Implement `watermark_free_export` Rent checkout, server verification through the Play one-time product purchase API, trusted 72-hour entitlement expiry, secure consumption/re-purchase, and one-time-product RTDN handling.
- [ ] Add a separate rental entitlement so Free users can export without watermark only while the 72-hour pass is active; do not grant Plus/Pro from a rental.
- [ ] Deploy Firebase and configure Play Console API access, RTDN Pub/Sub (including one-time product notifications) and App Check.
- [ ] Enforce entitlement at UI, direct engine entry points, imported projects, preview, export and background jobs.
- [ ] Test purchase, cancellation, refund, expiry, reinstall, device migration and network failure using Play license testers.
- [ ] Ensure no client-only, hard-coded or QA entitlement can unlock production features.

If billing is intentionally deferred for the first free release, remove/disable any misleading purchase or paid-unlock path in the production build and clearly document the available feature set. Do not imply Plus/Pro are purchasable until the full lifecycle works.

## 6. Privacy, Data Safety and security

- [ ] Host a publicly accessible privacy policy URL that matches the exact release build and identifies the responsible developer/contact.
- [ ] Reconcile every runtime SDK, permission, data category, purpose, collection, sharing recipient, retention and deletion path.
- [ ] Capture network traffic on a clean release build for normal editing, model downloads, diagnostics, metrics consent off/on, update checks and any configured provider.
- [ ] Confirm source media, project files, thumbnails and diagnostics are not transmitted without a clear user action and disclosure.
- [ ] Complete the Play Console Data Safety form from observed behavior and SDK/provider documentation; do not copy answers from the engineering worksheet without verification.
- [ ] Complete account deletion requirements if the app creates accounts; if no account system exists, state that accurately in Play Console.
- [ ] Review child-directed/target-audience status, ads declaration, content rating, app access and sensitive-permission declarations.
- [ ] Run a threat model and adversarial tests for ZIP/archive, XML, JSON, media parsers, content URIs, exported activities, deep links, backup/restore and file sharing.
- [ ] Verify TLS, cleartext restrictions, logging/redaction, diagnostics, storage protections and dependency/native binary security.
- [ ] Resolve all relevant Play pre-launch report, policy, security and crash issues.

## 7. Licensing, attribution and intellectual property

- [ ] Replace every legal placeholder in root `LICENSE` only after the rights holder supplies/approves the legal entity, jurisdiction, contact and ownership schedule.
- [ ] Confirm chain of title for original code, design, logos, fonts, music, screenshots, models, voices and contributor submissions.
- [ ] Preserve ClearCut MIT copyright/permission notice for inherited portions and accurately identify the exact upstream revision. The root LICENSE copyright line now matches upstream; `Acknowledgements/README.md` was added as an attribution index.
- [ ] Reconcile root LICENSE, `Notices/DirectorX/NOTICE.md`, `Licences/Upstream/ClearCut/UPSTREAM-LICENSE-MIT.txt`, generated runtime notices, dependency graph and model registry.
- [ ] Review all model/voice licenses and attribution; Qualcomm LaMa model metadata currently requires a separate terms review.
- [ ] Meet FFmpegKitNext/FFmpeg LGPL obligations for the exact shipped build, including corresponding source and source-offer/access obligations where applicable.
- [ ] Verify DeepFilterNet and all native AAR notices.
- [ ] Ensure store assets and app branding do not infringe third-party marks or imply upstream endorsement.
- [ ] Obtain qualified legal review of the custom commercial license and Play distribution rights.

## 8. Google Play Console listing and submission

- [ ] Verify developer account ownership, identity verification, payments profile (if applicable), and authorized user access.
- [ ] Complete app name, short/full descriptions, icon, feature graphic, phone/tablet screenshots and any required video assets.
- [ ] Ensure every screenshot and marketing claim depicts the actual submitted build and working features.
- [ ] Complete app category, contact email, website, privacy-policy URL, content rating questionnaire, target audience and ads declaration.
- [ ] Complete app access instructions for reviewers; provide test credentials only if the app actually requires login.
- [ ] Complete Data Safety, permissions declarations and any foreground-service or sensitive API declarations required by the current Play Console.
- [ ] Upload the AAB to internal testing first; review Play's device catalogue, pre-launch report, crashes, ANRs and policy warnings.
- [ ] Test fresh install and update from the previous production version, if one exists.
- [ ] Promote through the appropriate closed/open testing and production stages, respecting any account-specific testing requirements shown by Play Console.
- [ ] Use staged rollout and a documented rollback/halt decision.

## 9. Release evidence pack

For every candidate, preserve privately:
- source commit SHA and branch/tag;
- successful mandatory CI run links and test artifacts;
- release AAB and SHA-256;
- AAB signature and certificate fingerprints;
- version code/name and Play Console track;
- merged manifest, SDK inventory, SBOM, native alignment and vulnerability reports;
- license/notice/source-offer verification;
- privacy network-capture results and approved Data Safety answers;
- device test matrix and pre-launch report;
- store listing version, reviewer access and rollout approval.

Never store passwords, keystores, purchase tokens, personal account data or private legal records in this public repository.

## 10. Audit findings opened 12 December 2026

- [ ] [#12 — Protect signed AAB refs and signing secrets](https://github.com/AssayFlux/Director-X/issues/12).
- [ ] [#13 — Restore 48dp touch targets in constrained layouts](https://github.com/AssayFlux/Director-X/issues/13).
- [ ] [#14 — Enforce autosave and backup size limits](https://github.com/AssayFlux/Director-X/issues/14).
- [ ] [#15 — Make export cancellation non-blocking](https://github.com/AssayFlux/Director-X/issues/15).
- [ ] [#16 — Fix keyframe editor open/close state](https://github.com/AssayFlux/Director-X/issues/16).
- [ ] [#17 — Resolve trim/undo and import/relaunch acceptance failures](https://github.com/AssayFlux/Director-X/issues/17).
- [ ] [#18 — Validate the actual release AAB and all 16 KB splits](https://github.com/AssayFlux/Director-X/issues/18).
- [ ] [#19 — Authenticate FFmpeg upstream build provenance](https://github.com/AssayFlux/Director-X/issues/19).
- [ ] [#20 — Persist incoming shares safely across Activity recreation](https://github.com/AssayFlux/Director-X/issues/20).
- [ ] [#22 — Verify AAB per-device download size and correct outdated Play size-limit comment](https://github.com/AssayFlux/Director-X/issues/22).

## 11. Release authorization

A release is authorized only when every mandatory gate above is either completed with evidence or explicitly marked not applicable with an owner-approved reason. A successful build alone is not publication approval. The current decision remains NO-GO; use the [12 December audit](CURRENT_STATUS.md) for the current gate status.

**Current decision: NO-GO.** In run 48985898987, JVM, CodeQL, repository policy, native advisory and QA APK alignment passed, but API 35 recorded 6 failures and API 37 recorded 10 failures plus 1 known-assumption. The optional signed-AAB job was skipped. Signing workflow security, release AAB validation, version history, billing if paid tiers are offered, privacy verification, licensing placeholders and owner-controlled Play Console evidence remain unresolved.


## 12. Monetization follow-up — 13 December 2026

The Android membership UI, BillingClient purchase/restore/plan replacement source, anonymous Firebase Auth and App Check initialization, Cloud Functions purchase verification/acknowledgement/RTDN, server-authoritative entitlement refresh, and owner-only one-at-a-time secret-code tools have since been added to Alpha. Backend policy tests pass in the latest Firebase Backend Checks run.

This does **not** clear the release gate. Firebase credentials/configuration and deployment, Play Console subscription group/products/base plans/prices, Android Publisher permissions, RTDN Pub/Sub, App Check registration, physical-device code-key acceptance and real Play license-tester lifecycle tests are still owner/deployment actions. The complete Android QA/JVM/API35/API37 pipeline must pass on the final candidate SHA. Keep the decision **NO-GO** until evidence is attached.


## 13. Anonymous account deletion — mandatory Play policy gate

- [ ] Test Settings → Membership & Billing → Delete account and server data against a deployed Firebase project.
- [ ] Verify Firebase Auth user deletion, entitlement cleanup, secret-code revocation/association cleanup, challenge/rate-limit cleanup, purchase-token redaction and pseudonymous restore-hash retention.
- [ ] Verify an active Play subscription remains managed by Google Play and can be restored to a fresh anonymous UID after account deletion.
- [ ] Publish `public/account-deletion.html` at a stable public URL (GitHub Pages or the developer's website).
- [ ] Enter that URL in Play Console's account-deletion field and include it in the store/privacy declarations.
- [ ] Monitor `assayflux@gmail.com` for external deletion requests and use the documented administrator deletion script when the user cannot access the app.
- [ ] Complete Data Safety answers for anonymous user IDs, purchase history, pseudonymous device/account identifiers, App Check and deletion/retention from actual network and backend evidence.

Account deletion does not cancel Google Play billing. The in-app confirmation warns users to cancel through Play separately. Local project files remain on device.
