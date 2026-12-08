# Director X Engineering Status

**Status snapshot:** 8 December 2026  
**Repository:** `AssayFlux/Director-X`  
**Branch in scope:** `Alpha`  
**Reviewed Alpha commit:** `8de077661478b0319fb241d703eb52b7dd336508`

This document records source and hosted-CI evidence reviewed for Alpha. It is not a security certification or physical-device acceptance report. A source file, UI control, static validator, or workflow definition does not prove that the corresponding runtime path passed.

## Current verification status

| Area | Status | Evidence / next action |
|---|---|---|
| Repository inventory | Reviewed | The Alpha tree contains 900 tracked files at the reviewed commit, including 735 Kotlin and 38 Python files. |
| Static analysis and supply-chain checks | **Pass for reviewed commit** | The 7 December 2026 code-quality/security workflow passed. The Android full-verification static/supply-chain job also passed, including repository/Python regression checks, release metadata validators, native SBOM/provenance checks, dependency advisory floors, and Android lint. |
| JVM unit tests | **Pass for reviewed commit** | The QA JVM test job completed successfully on 7 December 2026. |
| QA APK assembly and native alignment | **Pass for reviewed commit** | QA APK assembly, FFmpegKitNext AAR verification, packaged native-library alignment checks, and checksum generation completed successfully. This does not certify a production-signed release artifact. |
| Android API 35 instrumentation and Room migration tests | **Failed — investigate** | The hosted instrumentation job failed at the API 35 emulator test step. Reports were uploaded. Inspect the run artifacts and test XML/logcat before classifying the cause or changing tests. |
| Android API 37 managed-device acceptance | **Failed — investigate** | The API 37 baseline step failed. The Stage 4 startup/editor macrobenchmark was skipped as a consequence. Reports were uploaded. Inspect the managed-device report and runner output before assigning a root cause. |
| OpenTimelineIO | Partial verification | The CI environment installs the pinned requirements and runs the OTIO self-test. Real Director X export/import interoperability on representative project files remains to be accepted. |
| Privacy / network behaviour | Source review only | The privacy and Data Safety documents describe intended/source-visible behaviour. A device network capture and exact release merged-manifest/SDK reconciliation remain outstanding. |
| Release version-code monotonicity | **Release blocker — owner confirmation required** | Gradle currently declares `versionCode = 1` and `versionName = "v0.1.0"`. Confirm the highest version code in the target Play Console application before changing either value. The repository's historical release metadata must be reconciled with the current application identity. |
| Release signing identity and custody | **Release blocker — owner confirmation required** | `app/release-signing-identity.json` records SHA-256 `76cf4c647590f1dc17b37175b9dd65cac6d0a1e7ffff6a86f8ea8a29f67f75f6`, alias `androiddebugkey`, and subject `CN=Android Debug`. The file describes a self-signed key and says Play App Signing is not used. Verify these assertions against Play Console and the actual historical keystore; do not infer key safety from the alias alone. |
| Pro purchase and entitlement lifecycle | **Not implemented — release blocker** | No connected Play Billing purchase verifier is present in the documented implementation. `EntitlementStore` is an in-memory, fail-closed projection; verified purchase grants, expiry, revocation and offline policy remain incomplete. |
| Pro background-removal enforcement | **Incomplete — release blocker** | MediaPipe Selfie Segmentation is integrated, but enforcement must cover user actions, imported projects, direct effect application, preview, export and background jobs. |
| Kokoro Pro TTS | **Not integrated — release blocker if advertised** | Plus TTS uses Android system TextToSpeech. Kokoro-82M adapter, model/voice lifecycle, packaging exclusions and device acceptance are not complete. |

## Hosted CI evidence reviewed

- **Android full verification:** [run 47732759751](https://github.com/AssayFlux/Director-X/actions/runs/47732759751), Alpha commit `8de077661478b0319fb241d703eb52b7dd336508`, 7 December 2026. Static/supply-chain, JVM and QA packaging jobs passed; API 35 instrumentation and API 37 managed-device jobs failed.
- **Code quality and security analysis:** [run 47857965767](https://github.com/AssayFlux/Director-X/actions/runs/47857965767), same Alpha commit, 7 December 2026. Workflow conclusion: success.
- A workflow's existence is not evidence of a passing run. Re-check the run associated with each candidate commit and retain its reports/artifacts.

The failed Android jobs are recorded as failures, but their root causes are not asserted here because the detailed test reports have not yet been reviewed. Do not label them flaky or infrastructure-only without evidence.

## Capability status and public claims

Keep the README and generated capability registry aligned with implementation:

- **Available on-device paths:** Whisper tiny.en captions (English model path), MediaPipe selfie segmentation engine, LaMa inpainting subject to explicit model download, offline stabilization, smart reframe, scene detection, auto color, motion tracking, and DeepFilterNet audio denoise with its documented fallback.
- **Planned / not available:** RobustVideoMatting AI green screen, Real-ESRGAN upscaling, RIFE frame interpolation, AnimeGAN/Fast NST style transfer, SAM 2.1/MobileSAM tap-to-segment, and the future Sherpa-ONNX Moonshine v2 ASR path.
- **Not integrated:** Kokoro-82M Pro TTS.
- **Commercial gate incomplete:** the background-removal engine exists, but full Pro entitlement enforcement and verified paid entitlement publication are not complete. Do not present paid access as operational.

The normal app configuration currently sets update-check and local-network-streaming availability to false; the QA timeline harness is enabled only in the QA build type. Re-check these values against the exact release variant before making distribution claims.

## Security, privacy and release acceptance still required

- Inspect the uploaded API 35 and API 37 reports and fix the underlying failures; do not weaken or delete meaningful tests to obtain a green run.
- Exercise ZIP, XML, JSON and media import paths with malformed, oversized and adversarial fixtures on Android instrumentation.
- Run 16 KB ELF alignment and APK/AAB size checks against the exact candidate artifacts for every shipped ABI.
- Inspect the merged manifest and resolved runtime SDK inventory for the exact release variant.
- Observe network traffic with optional MediaPipe metrics consent disabled and enabled; verify that media, projects and diagnostics are not transmitted without the disclosed user action.
- Reconcile those observations with `docs/privacy-policy.md` and `docs/play-data-safety.md` before Play submission.
- Verify release signing identity and custody against trusted Play Console records and a separately secured keystore copy.
- Confirm the Play Console version-code history before producing a release.
- Complete verified billing, entitlement expiry/revocation/offline behaviour, and premium-feature enforcement across preview/export/background execution.
- Complete Kokoro integration and device acceptance before claiming availability; otherwise keep it explicitly not integrated.
- Validate actual OpenTimelineIO exports/imports using representative Director X projects.

## Release decision

**Not release-cleared.** The hosted Android acceptance jobs failed, commercial entitlement enforcement is incomplete, and signing/version-code facts still require owner-side verification. A successful static workflow, JVM suite or QA APK build does not override these blockers.

---

## Release signing: verification and recovery procedure

1. In Play Console, identify whether Play App Signing is enabled and record the app-signing certificate and upload certificate fingerprints separately.
2. Obtain the historical keystore through the owner's trusted secret-storage process. Never commit the keystore, passwords, or their path.
3. Inspect the keystore certificate with `keytool -list -v` and compare its SHA-256 digest with the pinned fingerprint above and the relevant Play Console certificate.
4. Confirm who can access the private key, where encrypted backups are held, and how access is recovered. Record custodians and the last successful recovery test in the private release runbook, not in this public repository.
5. Keep `app/release-signing-identity.json` and the Gradle fingerprint gate unchanged unless a deliberate, Play-supported signing-key migration has been approved and its user-update implications are understood.

The certificate fingerprint is public identity metadata. The private keystore and credentials are secrets and must remain outside Git.

## Version-code procedure

The current source value is `versionCode = 1`; the supplied audit cannot determine the previous maximum Play version code. Before producing a Play upload:

1. Read the maximum version code across all tracks and uploaded artifacts for `com.directorx.editor` in Play Console.
2. Set `versionCode` to a literal integer strictly greater than that maximum.
3. Run `scripts/validate_version_consistency.py` and the full Android release pipeline.
4. Record the chosen value and the Play Console evidence in the private release record.

Do not use the example version code from the audit report.

## Planned capabilities — not current availability claims

The following remain explicitly planned in the product capability registry and public README: AI Green Screen / RobustVideoMatting, Video Upscaling / Real-ESRGAN, Frame Interpolation / RIFE, Style Transfer / AnimeGAN/Fast NST, Tap-to-Segment / SAM 2.1 or MobileSAM, and the future Sherpa-ONNX Moonshine v2 ASR path. Keep them labelled Planned until model integration, runtime gating, tests and device acceptance are complete.

The normal build also disables the update-check and local-network-streaming flags; the QA timeline harness is enabled only in the QA variant. Cloud generative AI remains conditional on provider configuration and consent.

## Security and privacy acceptance still required

- Exercise incoming ZIP, XML, JSON and media import paths with malformed, oversized and adversarial fixtures on Android instrumentation.
- Run 16 KB ELF alignment and APK/AAB size checks on the exact candidate artifact, not only on source AARs.
- Inspect the merged manifest and SDK inventory for the exact release variant.
- Observe network traffic with optional metrics consent both disabled and enabled; verify media, projects and diagnostics are not transmitted without the disclosed user action.
- Reconcile the observations with `docs/privacy-policy.md` and `docs/play-data-safety.md` before Play submission.

## Director X Plus / Pro AI voice and background-removal integration gate

**Current implementation status (2026-12-03, Beta audit):**

- Plus TTS is Android's built-in `TextToSpeech` through `TtsEngine`; it remains model-free.
- Kokoro-82M Pro TTS is **not integrated**. The exact published Android wrapper artifact, model-graph compatibility, voice loading, and APK asset-exclusion path are not verified. Do not advertise it as available.
- MediaPipe Selfie Segmentation is already integrated and downloads a checksum-verified model. The `remove_bg` tool can fall back to chroma-key analysis when MediaPipe is unavailable.
- The entitlement policy currently has no connected Play Billing client or purchase verifier. `EntitlementStore` is an in-memory, fail-closed projection. Therefore real paid users cannot currently receive a verified Pro grant from the app.
- Moving a tool into the Pro policy is not sufficient by itself: the render/export pipeline must also reject Pro-only effects in imported projects and direct effect/render requests when the verified entitlement is absent. Preview, export, and background job paths require explicit coverage and tests before the feature can be called protected.

**Release blockers:** implement and test verified Play Billing entitlement publication; gate the complete background-removal action and all effect application/render/export paths; finish Kokoro adapter + download/voice lifecycle; add tests for entitlement expiry/revocation and offline behavior; update generated OSS notices from the exact release dependency graph; and run full hosted Android CI plus physical-device synthesis/export acceptance.

## CI and release evidence

The repository's `.github/workflows/android-full-ci.yml` defines static/supply-chain, lint, JVM, emulator instrumentation, API 37 managed-device and QA packaging jobs. A workflow being defined is not a pass: check the run for the candidate commit and retain its test reports and APK artifacts. The audit's inability to reach Gradle was an environment limitation, not proof that those CI jobs fail.

## Release decision

**Not release-cleared** until the version-code and signing-custody questions above are resolved and a complete hosted Android CI plus exact-artifact verification run passes.
