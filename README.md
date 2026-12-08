# Director X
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

## AI and media capabilities

<!-- capability-registry:ai-tools:begin -->
| Tool | Engine | On-Device? |
|------|--------|------------|
| **Auto Captions** | ONNX Runtime Whisper tiny.en (English; multilingual Sherpa/Whisper path gated) | Yes |
| **Background Removal** | MediaPipe Selfie Segmentation (on-device; complete Pro entitlement enforcement remains pending) | Yes (engine; release gate pending) |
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

## Project status

The current privacy disclosure is [docs/privacy-policy.md](docs/privacy-policy.md). The [model registry](docs/models.md) records model pins and integration gates; the [Play Data Safety worksheet](docs/play-data-safety.md) is an engineering reference, not a submitted declaration. Current release blockers and verification evidence are tracked in [Engineering Status](docs/ENGINEERING_STATUS.md). Build and verification workflows are maintained in `.github/workflows/`.

**Latest reviewed Alpha CI evidence (7 December 2026):** code-quality/security analysis, JVM tests, static/supply-chain checks, lint, and QA APK packaging passed. The full Android verification run did not pass: API 35 instrumentation and API 37 managed-device acceptance failed, and the dependent macrobenchmark step was skipped. See the [recorded workflow run](https://github.com/AssayFlux/Director-X/actions/runs/47732759751) and Engineering Status for scope. This is evidence for that commit, not a claim about a later candidate.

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
