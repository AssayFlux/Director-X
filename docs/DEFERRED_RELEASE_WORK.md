# Deferred Release Work — Current Gates

**Updated:** 16 December 2026  
**Current work branch:** `Beta` (Alpha remains unchanged)  
**Live status:** [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md)  
**Decision:** **NO-GO**

This document is the current owner/deployment checklist. Historical details and earlier run outcomes are retained in the dated readiness reports and must not be interpreted as current results. See [the current repository audit](REPOSITORY_AUDIT_2026-12-16.md).

## 1. CI and source acceptance

- [ ] Complete exact-head JVM tests, QA APK/native alignment, static/supply-chain/lint, API 35, API 36 and API 37 on Beta.
- [ ] Resolve every failure without disabling, filtering or weakening the acceptance suite.
- [ ] Complete the remaining Stage 1 overlap audit and physical-device media/preview acceptance.

Beta run [#1302](https://github.com/AssayFlux/Director-X/actions/runs/49797390823) exposed six missing `videoMattingEngine` arguments in Android instrumentation fixtures and missing Android 17 audio-hardening README wording. The six fixtures and README wording were corrected in subsequent Beta commits. The latest run for each new exact head must be checked before claiming success.

## 2. AI and model completion

Source-integrated, model-gated capabilities are listed in the generated README registry and `scripts/capability_registry.json`. For AI Green Screen, the approved stack is MediaPipe + Kotlin and MODNet ONNX Runtime + Kotlin. C++/JNI and Rust/JNI are not requirements. Remaining AI Green Screen work includes exact graph/reference parity, edge-quality tuning, preview/export parity, Pro entitlement verification, commercial artifact review, and physical-device 1080p/4K performance/thermal acceptance. RVM remains excluded. Additional learned styles, SAM video propagation, Moonshine v2 ASR, Kokoro/Piper/XTTS speech generation/voice cloning, Demucs source separation, cloud generative video, lip synchronization and offline translation remain planned/incomplete.

For every model: verify upstream origin, exact revision, license/weight terms, commercial rights, redistribution constraints, checksum, architecture/runtime compatibility, download size, memory/performance, offline behavior, cancellation, integrity validation and user consent. Never invent a URL/checksum or commit restricted weights.

## 3. Stage 4 — interoperability and provenance

- [ ] OTIO import/export round-trip real projects through at least one external NLE; validate timing, tracks, transitions, effects, text/overlays, audio and media relinking.
- [ ] Test batch export across app process death, storage exhaustion, cancellation, partial output and resume.
- [ ] Replace draft/unsigned C2PA path with real manifest signing, MP4 binding and independent verification only after library, certificate and licensing review.
- [ ] Do not describe C2PA as signed/verifiable until external verification passes.

## 4. Stage 5 — Billing and security

- [ ] Deploy Firebase Functions, Firestore rules/indexes, Auth, App Check and server-side purchase verification.
- [ ] Configure Play Console subscription products, base plans, prices, service-account IAM and RTDN Pub/Sub.
- [ ] Run Play license-tester flows for pending, active, grace, canceled, expired, revoked, refunded, chargeback, restore, reinstall, process death, account/device change and offline states.
- [ ] Verify server-authoritative entitlements at UI, engine, imported project, preview, export and background-work boundaries.
- [ ] Keep paid features unavailable/fail-closed until live verification is complete.

## 5. Stage 6 — privacy, signing and release

- [ ] Protect Alpha and release refs with required checks and least-privilege workflow permissions.
- [ ] Validate production upload keystore custody, registered upload certificate and Play App Signing configuration.
- [ ] Produce a signed AAB from the exact release SHA; record SHA-256 and certificate fingerprints.
- [ ] Validate bundle-derived APK splits, ELF/ZIP alignment and startup on 16 KB and standard-page devices.
- [ ] Independently authenticate FFmpeg upstream provenance and retain SBOM/native notices/source offer.
- [ ] Reconcile merged manifest, resolved SDK graph, observed network traffic, privacy policy and Play Data Safety declarations.
- [ ] Resolve root LICENSE legal placeholders with owner/legal approval.
- [ ] Complete Play listing, content rating, audience, app access, internal testing, pre-launch report and staged rollout.

## 6. Owner-controlled tasks

Firebase project identifiers/configuration, service-account IAM, Play Console products and account history, upload keystore and passwords, legal identity/ownership/jurisdiction, privacy/legal approval and store listing are not safely inferable from repository source. Keep secrets and private records outside this repository. The root LICENSE must not be completed using guessed legal details.

## Release decision

**NO-GO until all applicable gates are evidenced.** A merged PR, source implementation, pending CI run, QA APK, or successful Firebase-only check does not authorize publication or paid-feature activation.
