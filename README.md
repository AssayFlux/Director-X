# Director X

> **Release status — 12 December 2026:** NO-GO for Google Play publication. The latest Alpha acceptance run (`ac334ea02c2fea30d426940ae15043c61dba3143`) passed JVM, CodeQL, repository policy and QA APK alignment checks, but API 35 and API 37 instrumentation still have confirmed failures. The signed AAB job was skipped. See the [release readiness audit](docs/RELEASE_READINESS_AUDIT_2026-12-12.md) and [audit issue register](docs/AUDIT_ISSUE_REGISTER.md).
<p align="center">
  <img src="Assets/Director-X Logo.svg" alt="Director X — AssayFlux" width="400">
</p>

**Designed by AssayFlux**  
Android-first, non-linear video editor.

- Application ID: `com.directorx.editor`
- Release version: `v0.1.0`
- Android version code: `001`
- Primary development branch: `Alpha`

Director X provides a multi-track editing workflow with preview, project persistence, media management, effects, audio tools, proxy media, custom canvas dimensions, and export.

## Capability status

The lists below distinguish implementation status from release acceptance. **Implemented** means the corresponding source/engine path is present; it does not mean every device, input format, or release build has passed acceptance testing. **Partly implemented** means a meaningful component exists but an important integration, enforcement, interoperability, or verification step remains. **Planning** means the capability is not currently available as a complete integrated feature.

### Implemented

| Capability | Current implementation / limitation |
|---|---|
| Auto Captions | ONNX Runtime Whisper tiny.en, English model path; multilingual Sherpa/Whisper path remains gated |
| Object Removal | LaMa-Dilated inpainting for stills and motion clips, with rectangle, ellipse and freehand masks; explicit ~174 MB model download |
| Stabilization | Offline motion analysis with bounded translation search and shared preview/export transforms |
| Smart Reframe | MediaPipe BlazeFace detection, EMA-smoothed crop trajectory and stationary/pan/track strategies |
| Scene Detection | Content-aware frame-difference analysis with auto-split |
| Auto Color | Histogram-based brightness, contrast, saturation and temperature adjustments |
| HDR Encoder Feature Gate | Detects platform HDR editing/HLG capability; this is a capability gate, not a claim that every HDR workflow is supported |
| Motion Tracking | Template matching with position keyframe generation |
| Audio Denoise | DeepFilterNet 3 with spectral-gate fallback |

### Partly implemented

| Capability / area | Implemented portion | Remaining work |
|---|---|---|
| Background Removal | MediaPipe Selfie Segmentation engine is integrated on-device; Stage 5 adds fail-closed gates for AI dispatch, imported/nested project effects, preview and export | Production Firebase/Play deployment and full device acceptance remain outstanding |
| Pro purchases and entitlements | Android Play Billing client, anonymous Firebase identity/App Check, server purchase verification/RTDN, transactional ownership, terminal voided-token tombstones, bounded abuse controls, account deletion and administrator secret-code source integration; Stage 5 extends export checks to imported color grades, keyframes, speed curves and professional mastering chains | Firebase production deployment, Play Console product/base-plan/RTDN setup, real license-tester lifecycle and account-deletion policy acceptance remain outstanding; not live for sale |
| OpenTimelineIO | Pinned CI self-test is present | Validate real Director X project export/import interoperability using representative projects |
| Privacy and Data Safety | Source-level disclosures and engineering worksheet are maintained | Device network capture, release merged-manifest/SDK reconciliation and completion of the Play Console declaration |
| Android release verification | Static checks, JVM tests and QA APK packaging passed for the reviewed CI commit | Resolve failed API 35 instrumentation and API 37 managed-device acceptance; rerun and complete macrobenchmark |

### Planning / not yet integrated

| Capability | Planned work |
|---|---|
| AI Green Screen | Integrate RobustVideoMatting and its model lifecycle |
| Video Upscaling | Planned — integrate Real-ESRGAN |
| Frame Interpolation | Integrate RIFE v4.6 and the required NCNN dependency |
| Style Transfer | Planned — integrate AnimeGANv2 and Fast NST |
| Tap-to-Segment | Planned — integrate SAM 2.1 Hiera Tiny with a MobileSAM fallback |
| Kokoro-82M Pro TTS | Integrate the model, adapter, voice/model lifecycle and device acceptance; current Plus TTS uses Android system TextToSpeech |
| Moonshine v2 ASR | Future Sherpa-ONNX native ASR path; not the current captions implementation |


## Generated capability registry

This machine-checked table is generated from `scripts/capability_registry.json` and is validated against the runtime capability registry.

<!-- capability-registry:ai-tools:begin -->
| Tool | Engine | On-Device? |
|------|--------|------------|
| **Auto Captions** | ONNX Runtime Whisper tiny.en (English; multilingual Sherpa/Whisper path gated) | Yes |
| **Background Removal** | MediaPipe Selfie Segmentation (~1-7MB, ~30fps) | Yes |
| **AI Green Screen** | Planned: RobustVideoMatting requires model integration | Planned |
| **Object Removal** | LaMa-Dilated inpainting with rectangle, ellipse, and freehand mask rendering for stills and motion clips | Yes (explicit ~174 MB model download) |
| **Video Upscaling** | Planned: Real-ESRGAN requires model integration | Planned |
| **Frame Interpolation** | Planned: RIFE v4.6 requires the NCNN dependency | Planned |
| **Style Transfer** | Planned: AnimeGANv2 and Fast NST require model integration | Planned |
| **Stabilization** | Built-in offline motion analysis with bounded translation search and shared preview/export transforms | Yes |
| **Smart Reframe** | MediaPipe BlazeFace detection, EMA-smoothed crop trajectory, 3 strategies (stationary/pan/track) | Yes |
| **Tap-to-Segment** | Planned: SAM 2.1 Hiera Tiny with a MobileSAM fallback | Planned |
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
- `Assets/Director-X Logo.svg`
- `Assets/UI Design Texture.svg`

The dashboard and Settings surfaces may use the approved texture. The editing workspace is outside the current UI redesign scope. Preserve the existing theme choices and icon language.

## Compatibility and notices

The application identity is Director X. Required third-party licences, copyright notices, upstream attribution, and compatibility metadata remain intact where legally or technically required. These are not product branding.

### Package identity and upgrade policy

The application ID is `com.directorx.editor`. Changing the package identity requires a **new install with an explicit export/import path**; it is not an in-place rename. The signing certificate and project/archive compatibility contracts must be preserved.

## Maintenance

Changes must preserve project/archive compatibility, database migrations, original-media export, and explicit device capability checks. Do not claim 5.3K, 8K, HDR, or device acceptance without reproducible evidence.
