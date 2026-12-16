# Director X

> **Current release status — 16 December 2026:** NO-GO for Google Play publication. Alpha has a documentation-only refresh after audited application-source baseline `71161c5c`. Source verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still running: Firebase backend policy/type checks passed; JVM, API 35, API 36, API 37, static/lint, and QA APK/native-alignment jobs are not yet complete. The documentation-only commit triggered a separate pending workflow [49720287218](https://github.com/AssayFlux/Director-X/actions/runs/49720287218); it is not counted as a test pass. No result is inferred from an in-progress or pending job. See [current repository audit](docs/REPOSITORY_AUDIT_2026-12-16.md), [engineering status](docs/ENGINEERING_STATUS.md), and [release checklist](docs/GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md).
<p align="center">
  <img src="Assets/Director X Logo .svg" alt="Director X — AssayFlux" width="400">
</p>

**Designed by AssayFlux**  
Android-first, non-linear video editor.

- Application ID: `com.directorx.editor`
- Release version: `v0.1.0`
- Android version code: `001`
- Primary development branch: `Alpha`

Director X provides a multi-track editing workflow with preview, project persistence, media management, effects, audio tools, proxy media, custom canvas dimensions, and export.

## Audited implementation inventory — 16 December 2026

This inventory is based on the Alpha source tree, runtime capability registry, build configuration, checked-in tests and currently visible GitHub Actions evidence. "Implemented in source" does not mean production-ready, available on every device, or accepted by end-to-end tests. Model-gated features require their model and runtime prerequisites. External services require deployment and owner-side configuration.

### Implemented in source

| Area | What is present in Alpha | Qualification |
|---|---|---|
| Editing and timeline | Multi-track project timeline, clip editing, trimming, splitting, timing/speed controls, transitions, keyframes, undo/history, markers and timeline navigation | Runtime behavior still subject to API/device acceptance |
| Projects and media | Room project database (schema v11), migration chain 1→11, project persistence/autosave/recovery, archive transfer, media asset manifests, relinking, import and proxy workflows | Migration instrumentation and real project restore must pass on the candidate |
| Preview and rendering | Preview composition/player, Media3-based rendering paths, FFmpegKitNext integration, output verification, export history and interruption/recovery policy components | Do not infer all formats/codecs/devices or crash recovery are accepted |
| Effects and visuals | Effect system, color grading/LUT support, transforms, masks, drawing, overlays, text/title templates, stickers/Lottie overlays and blend-mode policies | Individual effect parity and export fidelity require device/project tests |
| Audio | Audio mixing/effects, voiceover recording, loudness/beat/silence analysis, pan/volume processing and DeepFilterNet noise-reduction path with fallback | Exact device performance and bundled native/model acceptance remain separate |
| AI and analysis | Scene detection, auto color, motion tracking, smart reframe and stabilization; object removal through LaMa-Dilated | See model gates below; do not equate registry availability with every model already installed |
| Privacy and diagnostics | Privacy dashboard, consent policy, diagnostic export, crash/process-exit records and redacted logging | Exact-release traffic and Data Safety declarations are not verified |
| Backend source | Firebase Functions, Firestore rules, anonymous identity, purchase verification/RTDN source, account-deletion and secret-code flows | Source exists; deployment and live service acceptance are not established |

### AI capability registry

The checked-in registry currently records these statuses:

| Capability | Registry status | Actual qualification |
|---|---|---|
| Auto Captions | Available / model-gated | Whisper tiny.en English path; multilingual path remains gated |
| Background Removal | Available / model-gated | MediaPipe Selfie Segmentation; paid entitlement and production acceptance remain separate gates |
| Object Removal | Available / model-gated | LaMa-Dilated; explicit model download and runtime resource requirements |
| Stabilization | Available | Offline motion analysis; shared preview/export transforms in source |
| Smart Reframe | Available | BlazeFace detection and crop strategies |
| Scene Detection | Available | Frame-difference analysis and auto-split path |
| Auto Color | Available | Histogram-based adjustments |
| HDR Encoder Feature Gate | Available | Capability detection only; not a claim of universal HDR editing/export |
| Motion Tracking | Available | Template matching and position keyframe generation |
| Audio Denoise | Available | DeepFilterNet path with spectral-gate fallback |
| AI Green Screen | Planned | RVM integration and model/license gates unmet |
| Video Upscaling | Planned | Real-ESRGAN inference integration not present |
| Frame Interpolation | Planned | RIFE/NCNN integration not present |
| Style Transfer | Planned | Learned AnimeGANv2/Fast NST models not integrated; Pencil Sketch is a separate model-free preset |
| Tap-to-Segment | Planned | SAM 2.1/MobileSAM not integrated |

### Partly implemented / not yet accepted

| Capability or release area | Present | Remaining work |
|---|---|---|
| OTIO interchange | Kotlin adapter, supported schema objects, metadata and import/export paths | Representative real-project round trips, media relinking and external NLE/version validation |
| Batch export and recovery | Batch plan, export persistence/resume and interruption-related components | End-to-end crash/process-death acceptance on representative projects and devices |
| C2PA provenance | C2PA export engine/source | Validate manifests/signatures and verify provenance on exported artifacts; no release acceptance evidence |
| Pro/Plus billing | BillingClient, Firebase backend source, token verification, acknowledgement, RTDN re-query and secret-code source | Firebase deployment, Play products/base plans, IAM/App Check/RTDN, license-tester lifecycle, all entitlement boundaries |
| Background-removal entitlement | Dedicated policy and project/export checks in source | Verify every direct, imported-project, preview, export and background-job entry point in production configuration |
| Privacy/Data Safety | Source disclosures, privacy dashboard and worksheet | Exact merged manifest/SDK review, network capture, provider review, approved published policy and completed Play declaration |
| Android release | API 35/36 emulator and API 37 managed-device workflows, static/supply-chain and QA package gates | Current run completion, all failures resolved, production-signed AAB validation, install/upgrade and Play internal testing |

### Planned or not integrated

RVM AI Green Screen, Real-ESRGAN video upscaling, RIFE frame interpolation, learned style transfer, SAM/MobileSAM tap-to-segment, Kokoro Pro TTS, and Moonshine v2 ASR remain planned or unintegrated. Existing stubs, target dependency metadata, screenshots or UI affordances do not change that status.

## Build and platform configuration

- Application ID: `com.directorx.editor`
- `minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`
- Version: `v0.1.0`, version code `1` (must be checked against Play Console history)
- Required Android acceptance targets: API 35, API 36 and API 37; API 33/34 are not in the current required matrix.
- Runtime dependencies and capability descriptions are generated from `scripts/capability_registry.json`; do not hand-edit generated README registry tables.

## Release blockers and evidence boundary

1. Alpha is not protected by GitHub branch protection; the repository instructions require protection, but the live branch endpoint reported `protected: false`.
2. Current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is in progress. Firebase backend policy/type checks passed. The JVM, API 35, API 36, API 37, static/lint, and QA APK/native-alignment jobs had not completed at the time of this audit.
3. No successful production-signed AAB tied to this Alpha SHA, AAB checksum, Play upload, or Play internal-track acceptance was evidenced.
4. Root `LICENSE` still contains owner/legal placeholders. Do not invent legal identity, ownership schedule, jurisdiction or contact details.
5. Firebase/Play Billing source is not equivalent to a deployed backend or live subscription service. Plus/Pro must not be represented as live for sale.
6. Privacy and Data Safety remain engineering drafts pending exact-release observation and owner/legal approval.
7. API 35/36/37 acceptance must be established on the exact candidate SHA; an in-progress run is not a pass.

## Stage integration boundary

Alpha currently includes the Stage 2 and Stage 3 integrations represented by PRs #41 and #42. It does not contain the complete seven-stage program. Stage 1 PR #40 and Stage 6 PR #47 were closed without merge; Stage 4 PR #43 was also closed without merge. Stage 5 and Stage 7 changes were integrated into other stage branches, not directly into Alpha. Do not infer their presence in Alpha from those branch-to-branch merges. The owner must explicitly authorize any future merge or source integration.

## Audit method and limits

Reviewed the complete Git tree (1,082 entries; not truncated), repository instructions, README, capability registry, build and dependency configuration, Android workflows, stage 2/3 engineering records, release/security/privacy/licensing documents, database migration source/test, and current Actions run/check/job metadata. Source/test file presence is not a substitute for executing tests. This was a GitHub source and metadata audit; no local Android emulator, physical device, Firebase project, Play Console, network capture, private signing keystore or production AAB was available for independent execution/inspection.


## Generated capability registry

This machine-checked table is generated from `scripts/capability_registry.json` and is validated against the runtime capability registry.

<!-- capability-registry:ai-tools:begin -->
| Tool | Engine | On-Device? |
|------|--------|------------|
| **Auto Captions** | ONNX Runtime Whisper tiny.en (English; multilingual Sherpa/Whisper path gated) | Yes |
| **Background Removal** | MediaPipe Selfie Segmentation (~1-7MB, ~30fps) | Yes |
| **AI Green Screen** | Planned: RobustVideoMatting requires model integration | Planned |
| **Object Removal** | LaMa-Dilated inpainting with rectangle, ellipse, and freehand mask rendering for stills and motion clips | Yes (explicit ~174 MB model download) |
| **Video Upscaling** | Real-ESRGAN x4plus ONNX tiled frame inference and audio-aware video export; device acceptance pending | Yes (explicit 67 MB model download; device validation pending) |
| **Frame Interpolation** | RIFE v4.9 ONNX frame-pair inference and audio-aware video export; device acceptance pending | Yes (explicit 21 MB model download; device validation pending) |
| **Style Transfer** | Udnie Fast Neural Style ONNX image and video inference; model notice review and device acceptance pending | Yes (explicit 6.7 MB model download; license review pending) |
| **Stabilization** | Built-in offline motion analysis with bounded translation search and shared preview/export transforms | Yes |
| **Smart Reframe** | MediaPipe BlazeFace detection, EMA-smoothed crop trajectory, 3 strategies (stationary/pan/track) | Yes |
| **Tap-to-Segment** | SAM 2.1 Hiera Tiny image-mode point prompts and editable FREEHAND masks; video propagation and device acceptance pending | Yes (explicit 130 MB encoder/decoder download; image mode only) |
| **Scene Detection** | Content-aware frame difference analysis with auto-split | Yes |
| **Auto Color** | Histogram-based brightness/contrast/saturation/temperature | Yes |
| **HDR Encoder Feature Gate** | MediaCodecInfo.CodecCapabilities FEATURE_HdrEditing / FEATURE_HlgEditing | Yes |
| **Motion Tracking** | Template matching with position keyframe generation | Yes |
| **Audio Denoise** | DeepFilterNet 3 with spectral-gate fallback | Yes |
<!-- capability-registry:ai-tools:end -->

## Runtime dependencies

<!-- capability-registry:dependencies:begin -->
| Dependency | Version | Purpose |
|-----------|---------|---------|
| ONNX Runtime | 1.28.0 | Whisper ASR and LaMa inpainting |
| MediaPipe | 1.0.0 | Selfie segmentation and smart reframe |
| Lottie Compose | 6.7.1 | Animated title templates |
| OkHttp | 5.5.0 | Model downloads and future opt-in provider calls |
| Media3 | 1.11.1 | Transformer, ExoPlayer, effects, and muxing |
| Coil Compose | 3.5.0 | Image and video thumbnails |
| Hilt / Dagger | 2.60.1 | Dependency injection |
| Android DeepFilterNet | 0.0.8 | On-device voiceover noise reduction |
| FFmpegKitNext / FFmpeg | 9.0.2 (FFmpeg 9.0.2) | LGPL FFmpeg paths not covered by Media3 Transformer |
| AndroidX Benchmark/ProfileInstaller | 1.5.0-beta01 / 1.4.1 | Baseline profile generation and installation |
| Sherpa-ONNX | 1.13.2 target | Future native Moonshine v2 ASR path (target) |
| SAM 2.1 ONNX | Targeted | Future tracked-mask path; MobileSAM fallback (target) |
<!-- capability-registry:dependencies:end -->

## Tech Stack

| Area | Version / implementation |
|---|---|
| Language | Kotlin 2.4.10 |
| Video | Media3 1.11.1 |
| Speech-to-Text | ONNX Runtime 1.28.0 |
| Noise Reduction | Android DeepFilterNet 0.0.8 |
| Segmentation | MediaPipe Tasks Vision 1.0.0 |
| Animated Titles | Lottie Compose 6.7.1 |
| Startup performance | AndroidX Benchmark 1.5.0-beta01 |
| Database | Room 3.0.1 |

## Architecture

The following is a representative source map, not an exhaustive API or feature-availability promise. Entries are checked-in Kotlin source paths under `app/src/main/java/com/directorx/editor`.

```text
├── engine/AiDisclosurePolicy.kt
├── engine/AiThumbnailEngine.kt
├── engine/AiToolRequirements.kt
├── engine/AiUsageLedger.kt
├── engine/Android15MediaPolicy.kt
├── engine/AndroidProjectDependencyProbe.kt
├── engine/AppLog.kt
├── engine/AppModule.kt
├── engine/AppVersion.kt
├── engine/AtomicFiles.kt
├── engine/AudioDecodeBudget.kt
├── engine/AudioDescriptionEngine.kt
├── engine/AudioEffectsAudioProcessor.kt
├── engine/AudioEffectsEngine.kt
├── engine/AudioEngine.kt
├── engine/AudioFocusPolicy.kt
├── engine/AudioMasteringEngine.kt
├── engine/AutoChapterEngine.kt
├── engine/BatchExportPlanStore.kt
├── engine/BeatDetectionEngine.kt
├── engine/BidiTextPolicy.kt
├── engine/BoundedIo.kt
├── engine/C2paExportEngine.kt
├── engine/CapabilityRegistry.kt
├── engine/CapabilityRegistryGenerated.kt
├── engine/CaptionFontFallbackPolicy.kt
├── engine/CaptionImportEngine.kt
├── engine/CaptionTextLayoutPolicy.kt
├── engine/CaptionTranslationEngine.kt
├── engine/CodecInstanceBudget.kt
├── engine/ColorBlindGlEffect.kt
└── engine/ColorBlindPreviewEngine.kt
```

## Archive Transfer

Projects can be moved between devices using an explicit local archive export/import flow. This is a local file-based transfer flow, not an online backup or synchronization service. The archive includes app-managed source media and project dependencies. Android automatic cloud backup is separate and intentionally excludes imported/generated media, custom fonts, and LUTs to stay within its per-app size limit; use the archive export or device-to-device transfer when those files must move with the project.

## Project status and release readiness

The current privacy disclosure is [docs/privacy-policy.md](docs/privacy-policy.md). The Android and server-side billing/secret-code source integration is documented in [Google Play Billing Implementation](docs/GOOGLE_PLAY_BILLING_IMPLEMENTATION.md), [Firebase Backend Setup](docs/FIREBASE_BACKEND_SETUP.md), and [Secret-Code Administration](docs/SECRET_CODE_ADMIN_GUIDE.md). The integration is not live until the owner deploys Firebase, configures the Play subscription group/products/RTDN, publishes the account-deletion URL, and completes end-to-end license-tester and deletion acceptance. The [Stage 2 AI engine integration record](docs/STAGE_2_AI_ENGINE_INTEGRATION.md) tracks the RVM, Real-ESRGAN, RIFE, and style-transfer activation gates. The [model registry](docs/models.md) records model pins and integration gates; the [Play Data Safety worksheet](docs/play-data-safety.md) is an engineering reference, not a submitted declaration. [Deferred Play Console, billing, security and privacy work](docs/DEFERRED_RELEASE_WORK.md) is intentionally outside the current first-version engineering phase and remains a prerequisite to public Play release. [Licensing placeholders and third-party attribution gates](docs/LICENSING_STATUS.md) are tracked separately. Current release blockers and verification evidence are tracked in [Engineering Status](docs/ENGINEERING_STATUS.md) and the [Google Play Release Master Checklist](docs/GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md). Build and verification workflows are maintained in `.github/workflows/`.

**Latest Alpha release status (11 December 2026, source commit `0cbe4b1448162e781354c694e4c55e2feb7dbaf3`): NOT RELEASE-READY.** Missing timeline toolbar icon imports were corrected and the custom-canvas validation helper message now matches the implemented 1:10–10:1 bounds. Android full verification [run 48788433323](https://github.com/AssayFlux/Director-X/actions/runs/48788433323) and CodeQL [run 48788433304](https://github.com/AssayFlux/Director-X/actions/runs/48788433304) were pending at the audit snapshot. The product owner explicitly deferred JVM unit tests, API 35 instrumentation/Room migration tests and API 37 managed-device acceptance for this phase; these jobs are skipped, not passed. The AAB workflow is manual-dispatch-only, so push-created zero-job runs did not build a bundle. No signed AAB/checksum, upload-key verification, final privacy/Data Safety evidence or legal clearance has been established. See [Engineering Status](docs/ENGINEERING_STATUS.md), [Release Master Checklist](docs/GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md), [AAB workflow guide](docs/PLAY_STORE_AAB_RELEASE.md), and [Deferred Release Work](docs/DEFERRED_RELEASE_WORK.md).

Do not infer feature acceptance from the presence of a UI control or implementation class. Automated verification and physical-device acceptance are separate gates. App version name and version code are maintained in Gradle; this README intentionally does not duplicate them.

## Android 17 audio hardening smoke check

- Target SDK: 37 (Android 17).
- Android 17 audio hardening: on a supported test device, run `adb shell cmd audio set-hardening throw`.
- Exercise TTS preview, voiceover, and export while observing `AudioHardening` diagnostics. The export foreground service must remain a media-processing service and must not request microphone or media-playback foreground-service types.

## Build and verification

The `android-full-ci.yml` workflow runs Android lint, JVM tests, managed-device instrumentation, native supply-chain checks, and QA APK packaging. The `code-quality.yml` workflow runs code-quality and security analysis. QA APKs are temporary validation artifacts, not production releases. Production release signing remains a controlled maintainer operation.

## Branding and assets

The supplied files in `Assets/` are the approved design sources:
- `Assets/Director X Launcher Icon.png` — Android launcher and Play listing icon source.
- `Assets/Director X Logo .svg` — splash screen, Compose logo, and export watermark source.
- `Assets/Director X Logo .png` — raster logo master retained for compatible placements.
- `Assets/Author's Signature.svg` — About-screen signature.

Android adaptive/legacy launcher resources are generated from the selected PNG; splash and in-app brand artwork are rasterized from the SVG at build time.

The dashboard and Settings surfaces may use the approved texture. The editing workspace is outside the current UI redesign scope. Preserve the existing theme choices and icon language.

## Compatibility and notices

The application identity is Director X. Required third-party licences, copyright notices, upstream attribution, and compatibility metadata remain intact where legally or technically required. These are not product branding.

### Package identity and upgrade policy

The application ID is `com.directorx.editor`. Changing the package identity requires a **new install with an explicit export/import path**; it is not an in-place rename. The signing certificate and project/archive compatibility contracts must be preserved.

## Maintenance

Changes must preserve project/archive compatibility, database migrations, original-media export, and explicit device capability checks. Do not claim 5.3K, 8K, HDR, or device acceptance without reproducible evidence.
