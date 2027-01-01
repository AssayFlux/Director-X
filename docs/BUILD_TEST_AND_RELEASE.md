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

## 4. Release workflow

The current repository release workflow is `.github/workflows/release-aab.yml`; verify its current contents before use. It validates signing identity and required release configuration before producing an Android App Bundle.

Verify exact source commit; signing certificate fingerprint; protected environment and secrets; Firebase configuration where required; package/application ID, version, ABIs; model/asset contents and hashes; dependency/native notices and SBOM scope; AAB signature and SHA-256; and install, launch, editing, save/recovery, playback and export on target devices.

Never commit a private keystore, private key, password or API secret.

## 5. Release validation

The production workflow does not require a separate legal-approval JSON record. It continues to verify signing identity, Firebase configuration, Play Billing integration, packaged model payloads, mappings and native symbols. Required third-party licence notices and attribution files remain part of the shipped project and are not removed by this workflow change.

## 6. Verification record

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
- HTTP range resume and user-controlled pause remain pending until a resumable partial-file protocol is implemented and tested.
