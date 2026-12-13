# Director X — Google Play release master checklist

**Audit date:** 13 December 2026  
**Repository:** `AssayFlux/Director-X`  
**Baseline audited:** `Alpha`  
**Follow-up candidate:** draft [PR #28](https://github.com/AssayFlux/Director-X/pull/28), branch `fix/api35-compose-accessibility-2026-12-13-final`  
**Follow-up candidate head:** `f02a2f4b20c5bf63c1547b2ce3bfbc695c313d5a`  
**Historical compile-failure commit:** `00e4a5b5a66b31e860f5bc3696a81dc859605aec`  
**Latest audited source:** `ac334ea02c2fea30d426940ae15043c61dba3143`  
**Current decision:** **NOT READY FOR GOOGLE PLAY SUBMISSION**

This is the public engineering release checklist. It contains no signing secrets, private account information or credentials. It is not legal advice, a Play Console declaration, or proof that any test passed. Check every item against the exact candidate commit and artifact.

## 1. Current release decision

The current Alpha revision is not release-cleared. Historical baseline evidence is [acceptance run 48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987). Follow-up candidate evidence: [run 49043584235](https://github.com/AssayFlux/Director-X/actions/runs/49043584235) (device jobs stopped at test compilation due a missing import, now corrected); [run 49044445298](https://github.com/AssayFlux/Director-X/actions/runs/49044445298) is running against the corrected PR #28 code. The earlier owner-directed test deferral is superseded: the suites ran and failed as detailed in [Release Readiness Audit](RELEASE_READINESS_AUDIT_2026-12-12.md). See the [source-linked issue register](AUDIT_ISSUE_REGISTER.md).

| Gate | Current evidence | Decision |
|---|---|---|
| JVM / static / QA APK | JVM, CodeQL, repository policy, native advisory and QA APK 16 KB alignment checks passed in run 48985898987. | **PARTIAL PASS** |
| API 35 / API 37 acceptance | API 35: 57 tests / 6 failures. API 37: 52 passed / 10 failed / 1 known-assumption. | **FAILED** |
| CodeQL | Java/Kotlin and Python CodeQL passed in run 48985898987. | **PASS** |
| Release AAB | Optional signed-AAB job was skipped in run 48985898987. | **NOT BUILT** |
| Signed release artifact | No AAB from run 48985898987; owner-supplied local artifact/hash must be separately recorded and verified. | **NOT VERIFIED IN CI** |
| Play App Signing / upload identity | Repository records a certificate/alias that needs owner-side comparison with Play Console | **OWNER ACTION REQUIRED** |
| Version code | Gradle currently declares code 1 / name v0.1.0; Play Console history is unavailable to this audit | **OWNER ACTION REQUIRED** |
| Billing and paid entitlements | No production Play Billing purchase verification/lifecycle | **BLOCKED if Plus/Pro are sold or unlocked** |
| Privacy / Data Safety | Source-level worksheet exists; no exact-release network capture or final Play declaration evidence | **BLOCKED** |
| Licensing | Root LICENSE still contains owner/legal placeholders; native/model obligations need release-variant reconciliation | **BLOCKED** |
| Store listing / declarations | Fastlane English metadata exists; no evidence of completed Play Console listing, rating, audience, app access or policy forms | **OWNER ACTION REQUIRED** |
| Device acceptance | API 35 and API 37 suites executed and failed; physical-device acceptance remains outstanding. | **FAILED / NOT VERIFIED** |

Latest evidence:
- [Audited source ac334ea0](https://github.com/AssayFlux/Director-X/commit/ac334ea02c2fea30d426940ae15043c61dba3143)
- [Acceptance run 48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987)
- [Release readiness audit](RELEASE_READINESS_AUDIT_2026-12-12.md)
- [Audit issue register](AUDIT_ISSUE_REGISTER.md)



## 1A. 13 December follow-up candidate status — PR #28

The Alpha baseline remains **NOT READY FOR GOOGLE PLAY SUBMISSION**. PR #28 is a draft and is not merged. It contains the JVM allowlist fix, modal accessibility semantics, a large-text preview sizing correction that preserves 48dp transport controls, a clean-runner Kotlin Compose plugin resolution mapping, explicit QA clip-selection/entitlement assertions, and a SurfaceTexture/PixelCopy API 37 decoder-test mitigation.

| Follow-up item | Evidence | Current decision |
|---|---|---|
| JVM suite | Passed in run 49043584235; full suite passed again in prior run 48998276140. | **PASS on tested candidate; recheck final PR #28 head** |
| API 35 / API 37 | Run 49043584235 stopped both device jobs during `compileQaAndroidTestKotlin` because the test source lacked `performScrollToNode`; corrected in PR #28. Run 49044445298 is now running with the import corrected. | **PENDING — no new device pass yet** |
| API 37 clean dependency resolution | Compose plugin implementation resolved and managed-device QA command started in run 49043584235 before test compilation stopped. | **MITIGATION VERIFIED; device suite pending** |
| QA APK / native alignment, CodeQL, repository policy | Passed in run 49043584235. | **PASS on earlier candidate; recheck final PR #28 head** |
| Signed Play AAB | Optional signed-AAB job skipped in runs 48998276140 and 49043584235. | **NOT BUILT / NOT VERIFIED** |
| Play Console, billing, privacy, legal, signing, store listing | No new owner-side evidence supplied or verified. | **OWNER ACTION REQUIRED / BLOCKED as listed below** |

The final candidate also addresses the prior API 37 goldfish H.264 decoder test failure by moving the test output from `ImageReader` to `SurfaceTexture` + `PixelCopy`; this change is not yet verified. Do not mark the release ready until run 49044445298 (or a later run on the final PR #28 head) executes and passes the full API 35 and API 37 suites and all owner-controlled release gates are completed.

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

Known capability boundary: the current project documentation marks AI green screen/RVM, Real-ESRGAN upscaling, RIFE interpolation, style transfer, SAM/MobileSAM tap-to-segment, future Moonshine/Sherpa ASR and Kokoro Pro TTS as planned/not integrated. Do not advertise them as available.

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

Current Gradle values: package `com.directorx.editor`, `versionCode = 1`, `versionName = v0.1.0`. These values are not proof of what Play Console has already accepted.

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

The source contains tier policy and an in-memory, fail-closed entitlement projection. That is not a production purchase system.

If Plus/Pro are to be sold or paid features unlocked in the Play build:
- [ ] Define Play product IDs, subscription base plans/offers, regional availability, prices and entitlement mapping.
- [ ] Integrate the current supported Play Billing library.
- [ ] Implement trusted purchase-token verification, acknowledgement, restore/re-query and idempotent event handling.
- [ ] Handle pending, active, grace, canceled, expired, revoked, refunded, chargeback, account-change, offline and process-restart states.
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
- [ ] Preserve ClearCut MIT copyright/permission notice for inherited portions and accurately identify the exact upstream revision. The root LICENSE copyright line now matches upstream; `ACKNOWLEDGMENTS.md` was added as an attribution index.
- [ ] Reconcile root LICENSE, NOTICE, UPSTREAM-LICENSE-MIT.txt, generated runtime notices, dependency graph and model registry.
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

A release is authorized only when every mandatory gate above is either completed with evidence or explicitly marked not applicable with an owner-approved reason. A successful build alone is not publication approval. The current decision remains NO-GO; use the [12 December audit](RELEASE_READINESS_AUDIT_2026-12-12.md) for the current gate status.

**Current decision: NO-GO.** In run 48985898987, JVM, CodeQL, repository policy, native advisory and QA APK alignment passed, but API 35 recorded 6 failures and API 37 recorded 10 failures plus 1 known-assumption. The optional signed-AAB job was skipped. Signing workflow security, release AAB validation, version history, billing if paid tiers are offered, privacy verification, licensing placeholders and owner-controlled Play Console evidence remain unresolved.
