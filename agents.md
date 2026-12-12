# Agent Instructions — Director X

## Project identity
- Android-first, non-linear video editor maintained by AssayFlux.
- Application ID / namespace: `com.directorx.editor`.
- Primary development branch: `Alpha` (capital A).
- Kotlin + Jetpack Compose, Gradle Kotlin DSL, Android Gradle Plugin, Hilt/KSP.
- The app module is `:app`; macrobenchmark/baseline profile module is `:baselineprofile`.
- Read `README.md`, relevant module/build files, and the owning source/tests before changing behavior.

## Git and change discipline
- Work directly on the existing `Alpha` branch unless the owner explicitly instructs otherwise.
- Do not create branches, temporary branches, worktrees, pull requests, or unrelated commits.
- Keep each requested change narrowly scoped. Do not reformat or modify unrelated files.
- Never overwrite user work or force-push. Inspect the current branch/head and target file before writing.
- Commit only the requested, reviewed files, with a clear message. Report the exact branch, commit SHA, and changed paths.
- Do not claim a change is committed unless GitHub confirms the commit.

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
