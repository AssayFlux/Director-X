> **Live task baseline — 18 Dec 2026:** The active integration branch is `Alpha`, audited at `06ed7835a661910e31d79e44b49d433be66dc2fe` before the documentation-only refresh. Read [the current repository audit](docs/REPOSITORY_AUDIT_2026-12-18.md) and [engineering status](docs/ENGINEERING_STATUS.md) before work. Do not assume a Beta branch exists. Preserve FFmpeg native promotion artifacts and do not modify licence, security, certificate, signing, or key records unless the owner explicitly authorizes that exact protected scope. Never report pending or partial CI as success.

# Agent Instructions — Director X

> **Owner authorization (18 December 2026):** The current request authorizes a documentation audit/refresh on `Alpha` only. Keep implementation changes out of this documentation task. The documentation refresh must not alter licence, security, certificate, signing, keystore, or FFmpeg native-promotion files. For future source changes, use focused review and exact-head CI; never bypass failing checks.


## Project identity
- Android-first, non-linear video editor maintained by AssayFlux.
- Application ID / namespace: `com.directorx.editor`.
- Primary development branch: `Alpha` (capital A).
- Kotlin + Jetpack Compose, Gradle Kotlin DSL, Android Gradle Plugin, Hilt/KSP.
- The app module is `:app`; macrobenchmark/baseline profile module is `:baselineprofile`.
- Read `README.md`, relevant module/build files, and the owning source/tests before changing behavior.

## Non-negotiable repository and design protection
- This project is the hyphenated repository `AssayFlux/Director-X`. Never confuse it with the separate `AssayFlux/DirectorX` rewrite repository.
- Treat `Alpha` as protected integration target and read-only for direct commits. The current owner authorization permits source changes, documentation refresh and stage integration, but changes must be made on focused branches and merged through reviewed PRs.
- Base integration/fix branches on the exact current `Alpha` SHA. Keep independent stage implementation work isolated; use an integration branch only when reconciling compatible stage changes for Alpha.
- Merge only when the PR is mergeable, the exact candidate has passed required JVM, static/supply-chain, QA APK, API 35, API 36 and API 37 checks, and the diff has been reviewed. Never auto-merge a failing or pending candidate.
- Keep the existing app design, visual language, layouts, theme, and navigation intact. **No major redesign or broad visual changes.** Prefer behavior, architecture, correctness, accessibility and reliability improvements without changing appearance. If a visual change is genuinely required, propose the smallest possible change, explain why, and wait for owner approval before implementing it.
- Preserve current user-facing behavior and project compatibility unless a requested feature explicitly requires a change. Do not remove, simplify, or replace existing functionality to make tests pass.
- Before any modification, inspect the current branch and exact head SHA, read this file and the relevant stage plan/README, inspect the affected implementation and tests, review related history and CI evidence, and write down the precise scope and risks. Do not edit first and investigate later.
- Keep each requested change narrowly scoped. Do not reformat or modify unrelated files.
- Never overwrite user work or force-push. Inspect the current branch/head and target file before writing.
- Commit only reviewed files, with a clear message. Report the exact branch, base SHA, resulting commit SHA, changed paths, tests and verification evidence.
- Do not claim a change is committed or verified unless GitHub confirms the commit and the relevant test/CI result is visible.

## Build and test discipline
- Use the checked-in Gradle wrapper (`./gradlew`); do not substitute a system Gradle.
- JVM QA tests: `./gradlew --no-daemon :app:testQaUnitTest`.
- API 35 instrumentation: `./gradlew --no-daemon :app:connectedQaAndroidTest` on an API 35 Google APIs x86_64 emulator.
- API 37 managed-device baseline: `python3 scripts/run_api37_qa.py --timeout-seconds 3300 --report-dir app/build/reports/connected-qa`.
  - This runner invokes `:app:directorXApi37QaAndroidTest`, requires JDK 21, and classifies the resulting JUnit XML against an explicit expected-test manifest.
  - A green result from the API 37 classifier is not a substitute for the separately configured Stage 4 macrobenchmark.
- QA APK assembly: `./gradlew --no-daemon :app:verifyFfmpegKitAar :app:assembleQa`.
- Full CI definition: `.github/workflows/android-full-ci.yml`. Code quality workflow: `.github/workflows/code-quality.yml`.
- Preserve the separate API 35 and API 37 acceptance gates. Do not merge them, disable them, skip tests, weaken assertions, alter expected-test manifests merely to obtain green CI, or relabel product regressions as emulator issues without evidence.
- For a failure, inspect the exact failing job, step, test XML/logcat, and artifacts for the same commit SHA. Reproduce the smallest relevant test before editing. Distinguish app defects, emulator/device limitations, infrastructure/network failures, and missing evidence.
- After a fix, run the narrow regression test and the relevant full gate; report exact commands, commit SHA, workflow run links/status, and any unverified checks. Never describe static inspection as an executed test.

## Android compatibility and implementation
- `compileSdk` and `targetSdk` are currently 37; `minSdk` is 26. Confirm current configuration before relying on these values.
- Treat API 35 and API 37 as distinct runtime environments. Check behavior changes, permissions, media/codec behavior, scoped storage, foreground-service rules, edge-to-edge/window insets, and emulator-specific limitations against the actual failing evidence.
- Keep Android framework access behind appropriate platform/version checks where required. Prefer existing project policies and abstractions over adding parallel implementations.
- Preserve privacy, data minimization, explicit user consent, and fail-closed behavior for security/entitlement boundaries.
- Do not add credentials, signing keys, secrets, private certificates, or local machine paths to source control.

## Code quality and documentation
- Follow the existing package structure, naming, formatting, dependency-injection patterns, and Compose/UI conventions.
- Add or update focused tests for behavior changes. Keep instrumentation tests deterministic and clean up app/device state.
- Do not invent capabilities or mark planned/partial functionality as complete. Keep README and capability claims aligned with implemented and verified behavior.
- Preserve licenses, notices, attribution, native dependency provenance, and supply-chain verification requirements.
- Before finishing, inspect the complete diff for scope, correctness, generated files, secrets, and accidental binary changes.

## Owner-defined stage sequence and completion gates

The owner has authorized completion and Alpha integration of all outstanding stage work. Use the following current project stage map; source presence, a merged PR or a stage report does not equal acceptance.

### Stage 1 — Core reliability
- Incoming-share durability, retry/idempotency and Activity/process-death recovery.
- Editor/player lifecycle recovery, accessibility/touch targets, navigation and preview reliability.
- JVM and API 35/36/37 acceptance.

### Stage 2 — AI engine integration
- For AI Green Screen, use MediaPipe + Kotlin for standard segmentation and MODNet ONNX Runtime + Kotlin for HD portrait matting.
- C++/JNI and Rust/JNI are not planned deliverables or completion requirements; only reconsider after measured profiling.
- Wire supported AI engines through the app's existing capability registry, model manager and dependency-injection architecture.
- Keep unavailable models fail-closed; verify source, weights, checksum, runtime, license and device resource limits.
- Complete video upscaling, frame interpolation, style transfer and tap-to-segment acceptance; do not claim planned engines as implemented.

### Stage 3 — Partly implemented capability completion
- Complete the remaining feature paths and connect UI, ViewModel, engine, model download, persistence and export.
- Test cancellation, errors, resource limits, recovery and output correctness for every exposed capability.

### Stage 4 — Professional editing and interoperability
- Complete OTIO import/export and representative external-editor project round trips.
- Complete batch export, resume and crash/process-death recovery.
- Complete C2PA signing, MP4 binding and independent verification; draft/unsigned metadata is not completion.

### Stage 5 — Billing and security
- Complete Play Billing lifecycle, Firebase production security rules and RTDN.
- Enforce server-authoritative entitlements at UI, API, imported-project, preview, export and background-work boundaries.
- Complete account deletion, abuse protection and purchase lifecycle acceptance.

### Stage 6 — Release readiness, privacy and compliance
- Audit SDK inventory, merged manifest and actual network behavior.
- Reconcile Play Data Safety and privacy disclosures with the exact release build.
- Review third-party, native, model and weight licenses, notices, attribution and redistribution rights.
- Complete release workflow protections and supply-chain evidence.

### Stage 7 — Editor reliability and production release acceptance
- Complete editor lifecycle, accessibility, project recovery and device compatibility.
- Produce and verify the signed production AAB and every bundle-derived APK split, including 16 KB alignment.
- Verify signing identity, checksums, provenance, clean install/upgrade, media import, project open/save, preview and export on supported devices.

### Stage execution and integration rules
- Do not silently invent or expand scope. Read the current stage report and source before implementation.
- Keep stage-specific implementation isolated; integrate compatible work into Alpha through review PRs.
- Stage completion requires implementation, focused tests, documentation/registry updates and evidence on one exact commit SHA.
- Never weaken, skip or delete failing acceptance gates to obtain a green build.
- Keep unavailable or legally blocked capabilities fail-closed. Never bypass licensing, security, privacy, signing, entitlement or provenance gates.
