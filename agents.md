> **Live repository baseline — 16 Dec 2026:** Alpha includes source integrations for Stages 1–7 (Stage 1 PR #53; Stage 2 #41; Stage 3 #42; Stage 4–7 PRs #50–#52). This does not mean all stages are accepted or release-complete. PR #53's exact CI failed at a Kotlin callback mismatch in `ProjectListScreen.kt`; the current follow-up work must pass JVM, QA APK, static/lint and API35/36/37 checks before it is considered stable. Use `docs/REPOSITORY_AUDIT_2026-12-16.md` as the current source-of-truth status. Do not rely on historical branch or PR closure state.

# Agent Instructions — Director X

> **Owner-authorized exception (16 December 2026):** The owner explicitly authorized a documentation-only audit refresh directly on `Alpha`. No source-code or workflow changes, branch creation, or merges are authorized by that exception.


## Project identity
- Android-first, non-linear video editor maintained by AssayFlux.
- Application ID / namespace: `com.directorx.editor`.
- Primary development branch: `Alpha` (capital A).
- Kotlin + Jetpack Compose, Gradle Kotlin DSL, Android Gradle Plugin, Hilt/KSP.
- The app module is `:app`; macrobenchmark/baseline profile module is `:baselineprofile`.
- Read `README.md`, relevant module/build files, and the owning source/tests before changing behavior.

## Non-negotiable repository and design protection
- This project is the hyphenated repository `AssayFlux/Director-X`. Never confuse it with the separate `AssayFlux/DirectorX` rewrite repository.
- Treat `Alpha` as read-only by default. Modify or commit to it only when the owner explicitly authorizes a specific Alpha operation. The 16 December 2026 owner authorization applies only to this documentation-only audit refresh; it does not authorize source-code changes, branch creation, rebasing, force-pushes, or merges.
- All stage work must happen on its own clearly named branch (for example, `stage-3/implementation`, `stage-4/professional-editing`). Base a new stage branch on the latest explicitly approved predecessor-stage branch/commit, not on `Alpha`, unless the owner explicitly specifies a different base.
- Keep each stage isolated. Do not fold unrelated stage work into another stage branch. Do not merge any stage branch or PR without explicit owner approval.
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

The owner has explicitly defined the following stage scopes. Treat these as binding project instructions and consult them before planning or changing code.

### Stage 4 — Professional editing and interoperability
- Complete OpenTimelineIO (OTIO) import and export.
- Verify project round-trip compatibility, including representative projects and media dependencies.
- Complete batch export, resume, and crash/interruption recovery.
- Complete C2PA provenance integration and verification.

### Stage 5 — Billing and security
- Complete the Play Billing lifecycle.
- Complete Firebase production security rules and Real-time Developer Notifications (RTDN).
- Enforce entitlements consistently across UI, APIs, project files, background work, preview, and export.
- Complete account deletion and abuse protection.

### Stage 6 — Privacy and compliance
- Audit SDK inventory and actual network behavior.
- Reconcile the Google Play Data Safety declaration with observed behavior and the exact release dependency/manifest graph.
- Review model and third-party licenses, notices, attribution, redistribution and commercial-use terms.

### Stage 7 — Production release acceptance
- Produce and verify the signed production Android App Bundle (AAB).
- Verify 16 KB native ELF/package alignment for every shipped ABI and native dependency.
- Verify clean install, upgrade/install behavior, media import, project open/save, preview and export on supported devices.
- Verify release provenance, signing identity, checksums and required Play internal testing evidence.

### Return to Stage 1 — Final hardening
After Stages 2–7 have been completed, return to Stage 1 for final hardening. Resolve all accumulated regressions and verify incoming-share durability, accessibility, lifecycle behavior, device compatibility, and full CI acceptance. Do not treat this final pass as a substitute for the stage-specific acceptance gates.

### Stage execution rules
- Do not silently invent or expand a stage's scope. If a stage's definition is missing or ambiguous, inspect repository documentation and ask the owner one focused clarification before implementing it.
- Stage 4–7 work must remain on their own stage branches. The final Stage 1 hardening pass must also be isolated on a dedicated branch.
- Stage completion requires implementation, tests, documentation/registry updates, and evidence on one exact commit SHA. A plan, stub, compile, or green partial test suite is not completion.
- Keep unavailable or legally blocked capabilities fail-closed. Never bypass licensing, security, privacy, signing, entitlement, or provenance gates to obtain a passing build.
