# Build, test, CI and release

## 1. Build identity

**Current release identity snapshot:** `versionName = v0.1.4`; `versionCode = 5`. These values must match root `version.properties` at the release commit.



The root `version.properties` file is the canonical Android version source. Current checked-in values at the documentation refresh baseline are `versionName=v0.1.4` and `versionCode=5`. Confirm the file before every release; never reuse a Play version code.

The Android project uses Gradle Kotlin DSL and the JDK/Android SDK configured by the repository workflow. Use the wrapper and CI-defined toolchain rather than guessing local versions.

## 2. Local development

Typical commands from the repository root:

```sh
./gradlew :app:assembleDebug
./gradlew :app:testQaUnitTest
./gradlew :app:lintQa
```

Native/host tests, repository contracts and instrumentation are defined by their respective build and workflow configuration. Check the current workflow before selecting a task or assuming a variant name.

## 3. CI interpretation

A workflow is green only when required jobs and matrix shards complete successfully. A cancelled run is not a pass. A skipped instrumentation job is not device acceptance. A successful unit-test job does not establish full playback, codec compatibility, export quality or performance.

When investigating failure: identify branch, commit and run; read failed job steps/logs; find the first actionable failure; fix the cause and add regression coverage; run focused verification only when authorized; start one consolidated CI run after grouped changes; record URL, commit, job conclusions and cancelled/skipped work.

## 4. Dependabot and Gradle verification

Dependabot monitors GitHub Actions, Gradle (including the version catalog), backend npm dependencies, and the Python dependency directories under `scripts` and `MADAM/tools`. Do not merge a dependency PR solely because the update bot opened it or because non-Android jobs pass.

Gradle dependency verification is intentionally strict. New artifacts and versions must be added to `gradle/verification-metadata.xml` through the trusted `.github/workflows/refresh-gradle-verification.yml` workflow; never disable verification or copy hashes from an untrusted PR log. For a Gradle Dependabot PR, manually run **Director X | Refresh Gradle dependency verification** with that PR's head branch selected. Review the resulting checksum-only commit on the same branch, then require the complete Code Quality workflow to pass on the updated PR head. Inspect the Gradle failure log if a build still fails: a missing checksum is a verification hold, while a compilation/test failure is a compatibility issue that must be fixed or the update declined.

Review major-version upgrades (especially AGP, Kotlin, TypeScript, Node typings and native inference runtimes) separately for toolchain/API compatibility. Keep the current known-good dependency version when an update cannot pass the full relevant checks. Record each PR's final decision and test evidence; do not bulk-merge failed, pending or skipped checks.

**Held toolchain/runtime upgrades:** the reviewed release baseline remains AGP `9.4.1` with Kotlin Gradle Plugin `2.4.10`, ONNX Runtime `1.28.0`, and Qualcomm QNN Runtime `2.51.0` (QNN EP `2.7.0`). Dependabot PRs #142 (AGP), #129 (ONNX Runtime) and #141 (QNN Runtime) were merged, but their candidate versions AGP `9.5.3`, ONNX Runtime `1.32.0` and QNN Runtime `2.53.0` have been reverted from the Alpha release baseline pending compatibility evidence. They are not accepted for release merely because dependency resolution or compilation succeeds. The AGP/Kotlin compatibility pair requires a coordinated probe; ONNX `1.32.0` remains held in `scripts/dependency_freshness_snapshot.json` pending per-ABI size/alignment and Whisper/inpainting compatibility evidence; QNN `2.53.0` is not the version in the verified SigLIP2 model contract or installer validation fingerprint. Keep the SigLIP2 `model-contract.json`, source provenance, generated capability registry and installer fingerprint aligned with the reviewed runtime pair. Update these pins only after the candidate compatibility evidence and supported-device inference checks pass.

## 5. Release workflow

The current repository release workflow is `.github/workflows/release-aab.yml`; verify its current contents before use. It validates signing identity and required release configuration before producing an Android App Bundle.

Verify exact source commit; signing certificate fingerprint; protected environment and secrets (including `DIRECTORX_FIREBASE_FUNCTIONS_REGION`, which must match the deployed callable region); Firebase configuration where required; package/application ID, version, ABIs; model/asset contents and hashes; dependency/native notices and SBOM scope; AAB signature and SHA-256; and install, launch, editing, save/recovery, playback and export on target devices.

Never commit a private keystore, private key, password or API secret.

## 6. Release validation

The production workflow does not require a separate legal-approval JSON record. It continues to verify signing identity, Firebase configuration, Play Billing integration, packaged model payloads, mappings and native symbols. Required third-party licence notices and attribution files remain part of the shipped project and are not removed by this workflow change.

## 7. Verification record

For every verification claim, record commit SHA and branch; workflow URL and run ID; job and matrix shard; conclusion (success, failure, cancelled, skipped or in progress); test count and failure summary; device model, Android version, ABI and scenario for device claims; artifact name, SHA-256 and signing certificate for release claims.

Do not write “all CI passed” if any required job was cancelled, skipped or not run.


### Optional AI package download acceptance

- Confirm all six IDs in `ModelPackageRegistry` resolve to the shared worker and unique WorkManager names.
- Verify Wi-Fi-only requests wait for an unmetered network; unrestricted requests require a connected network.
- Verify Settings restores queued/running WorkManager progress after process recreation.
- Verify progress shows byte estimates, percentage, speed and ETA and that foreground notifications are displayed.
- Cancel each package and confirm staging files are cleaned and verified final files are not published.
- Retry a failed package and confirm checksum verification runs before installation.
- Confirm the base AAB excludes the five optional model weights and SigLIP2 model payload.
- HTTP Range resume is implemented for shared model downloads and SigLIP2 components only when a strong ETag or Last-Modified validator is persisted for the exact source URL. Verify `Range`/`If-Range`, 206/Content-Range validation, 200/416 restart behavior, validator changes, interrupted process recovery, checksum rejection and atomic publication. User-controlled pause remains unimplemented.

## Phase 3 — Settings, documentation and release acceptance

### Settings package lifecycle

The AI & Project Storage screen is the central control surface for optional model packages. Each package must expose its actual state, not a generic enabled flag:

1. **Unavailable** — explain why a download/runtime cannot be offered; do not present a working download action.
2. **Not installed** — show the model identity, source/licence summary, expected transfer size and required free-space estimate before the user starts.
3. **Queued / waiting for network** — show that WorkManager has accepted the request and which network constraint is blocking it.
4. **Downloading** — show a persistent progress bar, transferred bytes versus total bytes, percentage, current throughput and ETA when measurable. Foreground notification remains visible for long transfers.
5. **Verifying / installing** — do not call a package ready until checksum, file inventory and runtime-specific validation have passed.
6. **Ready** — show installed bytes and the separate runtime/provider readiness state.
7. **Failed / canceled** — show a recoverable message and allow retry; do not publish partial staging files.
8. **Removed** — report bytes actually freed and refresh storage accounting.

WorkManager unique work names are package-scoped. Canceling one package must not cancel another package. Revoking optional-download consent cancels queued/running optional package work; it does not delete installed packages or bundled assets. Process recreation must restore work state from WorkManager rather than from a ViewModel-only job.

### Release acceptance checklist

- [ ] Android :app:testQaUnitTest, :app:compileQaKotlin, :siglip2runtime:compileQaKotlin, :siglip2runtime:lintAnalyzeQa, advisory-floor verification and :app:lintQa pass on the same Alpha commit.
- [ ] Repository contract/Python tests and Firebase Functions TypeScript build/tests pass on that commit.
- [ ] All six optional package IDs map to one unique WorkManager request and the expected runtime-specific installer.
- [ ] Wi-Fi-only and unrestricted network constraints are verified; consent revocation cancels work without deleting installed packages.
- [ ] Download, process recreation, cancellation, retry, checksum failure and atomic installation are exercised on an Android device/emulator.
- [ ] Settings displays transferred bytes/total, percentage, speed and ETA; storage accounting includes optional installed model files and reports actual removal.
- [ ] The signed production AAB is inspected to prove optional LaMa, Udnie, RIFE, Real-ESRGAN, MODNet and SigLIP2 payloads are not in the base bundle; preserve the verified 17-payload base set.
- [ ] SigLIP2 QNN provider/model self-test and model/tokenizer parity pass on supported Snapdragon hardware. Emulator-only success is not physical-device acceptance.
- [ ] Play internal-track tests cover each Plus/Pro plan and the separate watermark-only product, including purchase, restore, pending payment, cancellation, refund/void and expiry.
- [ ] Firebase deployment evidence covers Functions, Firestore rules, App Check, Android Publisher IAM and RTDN delivery.
- [ ] Archive the exact commit SHA, CI run URL, artifact hashes/signing identity and device evidence. A skipped emulator or device job is not a pass.

### Known protocol limitation

WorkManager persists scheduling and observable progress. The shared model downloader and SigLIP2 component downloader persist bounded partial files plus exact-URL validator metadata. They resume with `Range`/`If-Range` only when the origin supplies a usable validator and returns a valid matching range; otherwise they restart safely. Full-file pinned SHA-256 validation remains the activation gate. Dedicated network/process-recreation acceptance tests are still required before release. User-controlled pause is not implemented.
