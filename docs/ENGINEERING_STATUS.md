# Director X Engineering Status

**Status snapshot:** 11 December 2026  
**Repository:** `AssayFlux/Director-X`  
**Branch:** `Alpha`  
**Audited commit:** `38cf7530dbbb19e6368a51465d0a00a0db25441a`

This document records public source and GitHub Actions evidence. It is not a security certification, physical-device acceptance report, Play Console review or legal opinion. A source implementation does not prove runtime acceptance.

## Current verification status

| Area | Status | Evidence / action |
|---|---|---|
| Repository identity | Reviewed | Public repo; Alpha head is 38cf7530. |
| Kotlin QA compilation | **Failed — blocker** | CodeQL run 48783290377 failed at `:app:compileQaKotlin` in `TimelineToolbar.kt`: unresolved `Icons.Default.SelectAll` and `Icons.AutoMirrored.Filled.VolumeOff`. |
| CodeQL Python | **Pass** | Python CodeQL job succeeded in run 48783290377. |
| CodeQL Java/Kotlin | **Failed** | QA compilation failed before compiled-language analysis could complete. |
| Android full verification | **Failed / incomplete** | Run 48783290434 failed. Static/supply-chain and QA package jobs were still in progress at audit time; JVM, API 35 instrumentation and API 37 managed-device jobs were skipped because workflow conditions make them manual-only. |
| JVM unit tests | **Not run on latest push** | Job is guarded by `github.event_name == 'workflow_dispatch'`. |
| API 35 instrumentation / Room migration | **Not run on latest push** | Job is manual-only. Earlier reports must not be represented as current pass evidence. |
| API 37 managed-device / macrobenchmark | **Not run on latest push** | Job is manual-only. |
| QA APK assembly | In latest run | QA packaging job was running at audit time; no successful final result established in this snapshot. |
| Signed release AAB | **Failed / unverified** | Run 48783288080 concluded failure; job detail/logs were not available in the audit response. No verified AAB/checksum from this candidate. |
| Privacy and network behavior | Source review only | No release-variant device capture or final merged-manifest reconciliation. |
| Billing | **Not production-complete** | In-memory fail-closed entitlement projection; no verified Play Billing lifecycle. |
| Licensing | **Incomplete** | Root LICENSE contains legal placeholders; model/native release obligations require owner review. |
| Play Console listing/declarations | Not verified | No evidence of completed Console submission, testing track or declarations. |

### Current run links

- [Alpha commit](https://github.com/AssayFlux/Director-X/commit/38cf7530dbbb19e6368a51465d0a00a0db25441a)
- [Android full verification #48783290434](https://github.com/AssayFlux/Director-X/actions/runs/48783290434)
- [Code quality #48783290377](https://github.com/AssayFlux/Director-X/actions/runs/48783290377)
- [Release AAB #48783288080](https://github.com/AssayFlux/Director-X/actions/runs/48783288080)

## Immediate engineering blockers

1. Fix the two unresolved icon references in `app/src/main/java/com/directorx/editor/ui/editor/TimelineToolbar.kt`. Confirm valid symbols against the exact Compose Material Icons dependencies; do not guess a replacement icon without compiling.
2. Restore JVM, API 35 and API 37 jobs as required CI acceptance gates. The current manual-only conditions are a verification gap, not a pass.
3. Run all mandatory suites against one exact Alpha SHA and retain reports.
4. Diagnose the failed AAB workflow from a new run with accessible job logs; verify signing, Gradle release compilation, bundle signature and checksum.
5. Continue physical-device and functional acceptance, especially preview/export parity, audio effect refresh, transitions, import/recovery, accessibility and large fonts.

## Product capability status

The README and `docs/models.md` are the capability source of truth. Current documented working paths include multi-track editing, project persistence, export, English Whisper tiny.en captions, MediaPipe selfie segmentation, LaMa inpainting (after model download), stabilization, smart reframe, scene detection, histogram-based auto color, template motion tracking and DeepFilterNet denoise. Each still requires release-device acceptance.

Planned/not integrated: RobustVideoMatting AI green screen, Real-ESRGAN upscaling, RIFE interpolation, AnimeGAN/Fast NST style transfer, SAM/MobileSAM tap-to-segment, future Moonshine/Sherpa ASR and Kokoro Pro TTS. Do not advertise these as shipped features.

The Plus/Pro tier policy is not a production billing system. Do not advertise paid purchasing/unlocking as available until Play Billing, server-side verification, restore, acknowledgement, expiry, refund/revocation and all-path enforcement are implemented and tested.

## Owner-controlled facts

- Gradle currently declares package `com.directorx.editor`, versionCode `1`, versionName `v0.1.0`. The owner must verify package history and the highest version code in Play Console.
- `app/release-signing-identity.json` records a pinned signing identity. Its alias/subject must be compared to the actual upload key and Play Console upload certificate. An alias string alone does not prove whether a key is a debug key.
- Play App Signing status, upload-key custody and recovery cannot be inferred from public repository files.
- Store listing, content rating, target audience, app access, Data Safety and other Console declarations require owner-side completion.

## Release decision

**NO-GO for Google Play submission on commit 38cf7530.** The current QA compile failure, skipped acceptance jobs, failed/unverified AAB, incomplete paid billing path (if paid tiers are offered), privacy verification and licensing placeholders remain release blockers. See [Google Play Release Master Checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md) for the complete evidence-based gate.
