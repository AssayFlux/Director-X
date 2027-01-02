# Director X

![Release](https://img.shields.io/badge/RELEASE-v0.1.4-527D75?style=flat-square)

**Current repository version:** `v0.1.4`  
**Google Play version code:** `5`


**Director X** is an Android video-editing application developed by **AssayFlux™**. It combines a native editing workspace, a project-based multitrack timeline, media management, visual and audio tools, and optional on-device AI assistance.

> **Development status:** Alpha. Repository source and CI results do not by themselves establish production readiness, full device compatibility or export quality.

## Product principles

- Keep the project document as the authoritative, editable source of truth.
- Make manual editing and AI-assisted editing operate on the same project state.
- Preserve user control: AI changes must be reviewable, undoable and manually editable.
- Keep preview and export behavior consistent; never silently export.
- Treat model presence, runtime readiness, quality acceptance and redistribution permission as separate gates.
- Preserve third-party licence terms, notices, attribution and provenance.

## Main capabilities

- Project creation, reopening and persistence.
- Multitrack timeline editing and project-aware preview.
- Media import, organisation, missing-source detection and relinking.
- Video, image, audio, text/overlay and effect workflows.
- Keyframes, colour tools, audio mixing and export verification foundations.
- Timeline interchange foundations for Director X JSON, OTIO, FCPXML and EDL; format fidelity varies and must be checked per project.
- SABNAM, the constrained AI-assisted editing workflow, with analysis/planning/application stages and manual takeover.

Feature availability depends on the exact build, platform, assets and readiness state. See [the feature and workflow guide](docs/USER_FEATURES_AND_WORKFLOWS.md).

Optional large AI models are delivered separately from the base Android app. Users can opt in from **Settings → AI & Project Storage**, review package size and network requirements, and track the download queue, per-package progress, speed and ETA. Packages are verified before use and can be removed to reclaim storage. Interrupted model transfers retain bounded partial files and resume only when the source supplies a strong ETag or Last-Modified validator and honors HTTPS `Range`/`If-Range` requests with a matching `Content-Range`; unsupported ranges, stale validators and invalid responses safely restart from byte zero. Complete files are length- and checksum-verified before atomic installation. User-controlled pause is not currently supported; cancel and retry remain available. SigLIP2 model installation and Qualcomm runtime/provider readiness are reported separately.

## Architecture

```text
├── MainActivity.kt
├── DirectorXApp.kt
├── engine/
│   ├── AudioEngine.kt
│   ├── AudioEffectsEngine.kt
│   ├── AudioMasteringEngine.kt
│   ├── ExportService.kt
│   ├── FFmpegEngine.kt
│   ├── MediaImportEngine.kt
│   ├── ModelDownloadManager.kt
│   ├── MultiCamEngine.kt
│   ├── ProjectDocument.kt
│   ├── ProjectPersistenceCoordinator.kt
│   ├── ProxyWorkflowEngine.kt
│   ├── SmartReframeEngine.kt
│   ├── StabilizationEngine.kt
│   ├── TimelineExchangeEngine.kt
│   ├── TimelineImportEngine.kt
│   ├── TtsEngine.kt
│   ├── VideoEngine.kt
│   ├── ai/
│   │   ├── AiProviderRouter.kt
│   │   └── HybridAiRouter.kt
│   ├── billing/
│   │   ├── PlayBillingRepository.kt
│   │   └── FirebasePaymentBackend.kt
│   ├── whisper/
│   │   ├── WhisperEngine.kt
│   │   └── SherpaAsrEngine.kt
│   └── segmentation/
│       └── SegmentationEngine.kt
├── ai/
├── model/
├── nativeengine/
└── ui/
```

- **Android application:** Kotlin, Jetpack Compose and Android platform services in `app/`.
- **MOLI:** portable C++20 orchestration core in `engine/core/`, with Android JNI integration in `app/src/main/cpp/`.
- **MADAM:** memory telemetry, deterministic admission, resource policy and advisory forecasting.
- **Media pipeline:** Android Media3 playback; FFmpeg source and ABI promotion work are present, while direct libav JNI promotion remains gated per ABI.
- **SABNAM:** user-facing AI editing workflow; it does not replace the canonical editor or individual model identities.

See [system architecture](docs/SYSTEM_ARCHITECTURE.md).

## Tech Stack

Versions below are read from the Gradle version catalog. They describe configured dependency versions, not independent compatibility or device-acceptance claims.

| Area | Technology and catalog version |
|---|---|
| Language | Kotlin 2.4.10 |
| Video | AndroidX Media3 1.11.1 |
| Speech-to-Text | ONNX Runtime 1.32.0 |
| Noise Reduction | Android DeepFilterNet 0.0.8 |
| Segmentation | MediaPipe 1.0.0 |
| Animated Titles | Lottie Compose 6.7.1 |
| Startup performance | AndroidX Benchmark 1.5.0-beta01 |
| Database | Room 3.0.1 |

## Build identity

The Android version source of truth is `version.properties`. Current repository values: `versionName=v0.1.4`, `versionCode=5`. Minimum Android version is configured in Gradle; do not infer it from this README.

## Archive Transfer

Archive Transfer exports and imports a project archive; it is not a cloud-sync or cloud-backup service. Android automatic cloud backup is separate from Archive Transfer and is governed by Android/platform backup behavior. Archive Transfer excludes imported/generated media; users must keep and relink the required source media when moving a project between devices. This local archive workflow provides no remote synchronisation capability.

## Documentation

Start with the [documentation index](docs/README.md). The [Alpha Upgradation Plan](docs/ALPHA_UPGRADATION_PLAN.md) is intentionally retained as the project roadmap. Other first-party documentation has been consolidated into a fresh, maintained set.

| Guide | Purpose |
|---|---|
| [Product and workflows](docs/USER_FEATURES_AND_WORKFLOWS.md) | Feature scope and user workflows |
| [System architecture](docs/SYSTEM_ARCHITECTURE.md) | App, engine, media and subsystem boundaries |
| [SABNAM AI editing](docs/SABNAM_AI_EDITING.md) | Safe AI-assisted editing contract |
| [Models and media assets](docs/MEDIA_MODELS_AND_ASSETS.md) | Asset packaging, model readiness and provenance |
| [Model registry and activation](docs/models.md) | Canonical model locations and activation evidence |
| [Model rights register](docs/MODEL_ASSET_RIGHTS_REGISTER.md) | Artifact-level redistribution review |
| [Billing and backend](docs/BILLING_AND_BACKEND.md) | Play Billing and Firebase deployment requirements |
| [Privacy policy](docs/privacy-policy.md) and [Data Safety worksheet](docs/play-data-safety.md) | Pre-release privacy drafts and verification checklist |
| [Licensing and attribution](docs/LICENSING_ATTRIBUTION_AND_NOTICES.md) | Project terms and third-party obligations |
| [Security and privacy](docs/SECURITY_PRIVACY_AND_DATA.md) | Data handling, security boundaries and open work |
| [Build, test and release](docs/BUILD_TEST_AND_RELEASE.md) | Build and CI verification workflow |
| [Engineering operations](docs/ENGINEERING_OPERATIONS.md) | Contribution, versioning and maintenance |

### Package identity and upgrade policy

The Android application ID and namespace are `com.directorx.editor`. Existing users of the previous application identity must follow the documented **new install with an explicit export/import path** migration policy. Do not silently change package identity or claim an in-place update path where the Android signing/package identity prevents it.

## Licensing

The project owner has confirmed that the project assets are authorized for Director X use; third-party licence texts, notices, acknowledgements, submodule records and model provenance remain preserved. The AAB workflow does not require a separate legal-approval record. See [licensing and attribution](docs/LICENSING_ATTRIBUTION_AND_NOTICES.md) for packaging and attribution practices.

## Development

The active engineering branch is `Alpha`. Read [engineering operations](docs/ENGINEERING_OPERATIONS.md) and [build and verification](docs/BUILD_TEST_AND_RELEASE.md) before changing source. Never claim a build, test, device run or release passed without the corresponding evidence.

## Capability registry

The following tables are generated from `scripts/capability_registry.json`. They describe registered tool/runtime paths and notice inventory, not the Android package asset manifest or universal device acceptance. Model-gated tools still require provisioning, integrity checks, runtime initialization and device acceptance; package inclusion is determined by Gradle asset configuration.

### AI tools

<!-- capability-registry:ai-tools:begin -->
| Tool | Engine | On-Device? |
|------|--------|------------|
| **Auto Captions** | ONNX Runtime multilingual Whisper tiny speech recognition; bundled encoder/decoder and pinned tokenizer, explicit language-token prompt | Yes (encoder, decoder and tokenizer bundled with pinned digest verification) |
| **Background Removal** | MediaPipe Selfie Segmenter bundled TFLite inference for background removal; MODNet remains a separate Pro portrait-matting path | Yes (Selfie Segmenter bundled; no manual download) |
| **AI Background / HD Portrait Matting** | MODNet quantized ONNX via ONNX Runtime Android; XNNPACK with CPU fallback | Yes |
| **Object Removal** | LaMa-Dilated inpainting with rectangle, ellipse, and freehand mask rendering for stills and motion clips | Yes (explicit ~174 MB model download) |
| **Video Upscaling** | Real-ESRGAN x4plus ONNX tiled frame inference and audio-aware video export; device acceptance pending | Yes (explicit 67 MB model download; device validation pending) |
| **Frame Interpolation** | RIFE v4.9 ONNX frame-pair inference and audio-aware video export; device acceptance pending | Yes (explicit 21 MB model download; device validation pending) |
| **Style Transfer** | Udnie Fast Neural Style ONNX image and video inference; model notice review and device acceptance pending | Yes (explicit 6.7 MB model download; license review pending) |
| **Stabilization** | Built-in offline motion analysis with bounded translation search and shared preview/export transforms | Yes |
| **Smart Reframe** | MediaPipe BlazeFace detection, EMA-smoothed crop trajectory, 3 strategies (stationary/pan/track) | Yes |
| **Tap-to-Segment** | SAM 2.1 Hiera Tiny image-mode point prompts and editable FREEHAND masks; encoder/decoder are bundled and verified automatically; video memory propagation is not included | Yes (bundled; image-mode point prompts; no manual download) |
| **Scene Detection** | Content-aware frame difference analysis with auto-split | Yes |
| **Auto Color** | Histogram-based brightness/contrast/saturation/temperature | Yes |
| **HDR Encoder Feature Gate** | MediaCodecInfo.CodecCapabilities FEATURE_HdrEditing / FEATURE_HlgEditing | Yes |
| **Motion Tracking** | Template matching with position keyframe generation | Yes |
| **Audio Denoise** | DeepFilterNet 3 with spectral-gate fallback | Yes |
| **Offline Text-to-Speech** | Kokoro English and Piper Lessac VITS through Sherpa-ONNX; bundled ONNX inference, phoneme lexicon and WAV output | Yes (bundled English voices; offline after installation) |
| **Granite TTM-R2 Memory Forecasting** | IBM Granite TTM-R2 ONNX with its manifest, SHA-256 validation and local ONNX Runtime inference; advisory only | Yes (ONNX model and manifest bundled; no manual import) |
<!-- capability-registry:ai-tools:end -->

### Runtime dependencies

<!-- capability-registry:dependencies:begin -->
| Dependency | Version | Purpose |
|-----------|---------|---------|
| ONNX Runtime | 1.32.0 | Whisper ASR, LaMa inpainting, and MODNet portrait matting |
| MediaPipe | 1.0.0 | Selfie segmentation and smart reframe |
| Lottie Compose | 6.7.1 | Animated title templates |
| OkHttp | 5.5.0 | Model downloads and future opt-in provider calls |
| Media3 | 1.11.1 | Transformer, ExoPlayer, effects, and muxing |
| Coil Compose | 3.5.0 | Image and video thumbnails |
| Hilt / Dagger | 2.60.1 | Dependency injection |
| Android DeepFilterNet | 0.0.8 | On-device voiceover noise reduction |
| AndroidX Benchmark/ProfileInstaller | 1.5.0-beta01 / 1.4.1 | Baseline profile generation and installation |
| Sherpa-ONNX Android | v2.0.4 | Offline Kokoro and Piper ONNX inference runtime |
| SAM 2.1 Hiera Tiny ONNX | SAM 2.1 | Bundled point-prompt tap-to-segment model; image mode only |
| Kokoro English TTS model | kokoro-int8-en-v0_19 | Bundled English Kokoro synthesis model and speaker embeddings |
| Piper Lessac English voice | vits-piper-en_US-lessac-medium-int8 | Bundled English Piper VITS voice model |
| Whisper tiny multilingual ONNX | onnx-community/whisper-tiny@6d4fb5a | Bundled multilingual speech recognition encoder/decoder; pinned tokenizer is checksum-verified on download |
| MediaPipe Selfie Segmenter model | Selfie Segmenter | Bundled on-device background removal model |
| IBM Granite TTM-R2 ONNX | granite-timeseries-ttm-r2@5b53f7d | Bundled optional on-device memory trend forecasting model and manifest |
| TensorFlow Lite | 2.17.0 | On-device YAMNet 521-class audio event classification runtime |
| FFmpeg Android native runtime | 9.1.git | Video processing, filter graph and subtitle burning |
| libass subtitle renderer | 0.17.4 | ASS/SSA subtitle parsing, shaping and rendering for FFmpeg subtitles filter |
| FreeType subtitle font engine | 2.13.3 | Font rasterization for libass subtitle rendering |
| FriBidi subtitle text layout | 1.0.16 | Unicode bidirectional text layout for libass subtitle rendering |
| HarfBuzz subtitle shaping engine | 10.2.0 | Complex-script shaping for libass subtitle rendering |
| Google Play Feature Delivery | 2.1.0 | On-demand installation of the optional Qualcomm SigLIP2 runtime feature |
| Qualcomm ONNX Runtime QNN Execution Provider | 2.7.0 | Optional Qualcomm QNN plugin for SigLIP2 W8A16 vision-language inference (optional on-demand) |
| Qualcomm AI Runtime SDK | 2.53.0 | Optional Qualcomm HTP/NPU runtime for SigLIP2 W8A16 (optional on-demand; Qualcomm AI Hub Model License acceptance required) |
| DJL Hugging Face Tokenizers | 0.40.0 | Optional offline tokenizer implementation and pinned 16 KB ARM64 native library for SigLIP2 text embeddings (optional on-demand) |
<!-- capability-registry:dependencies:end -->

## Android 17 audio hardening smoke check

**Target SDK:** 37. On an Android 17/API 37 test device or emulator, run the audio-hardening smoke scenario using `adb shell cmd audio set-hardening throw` where the platform image supports that command. Confirm the app's `AudioHardening` handling is observable and safe; test **TTS preview**, **voiceover** recording/playback and a normal video **export**. Verify audio focus is granted before preview/recording begins, errors are surfaced without crashing the editor, and no background export service unexpectedly captures audio. Restore the device's default audio-hardening mode after the test.

## Links

- [Source repository](https://github.com/AssayFlux/Director-X)
- [Issues](https://github.com/AssayFlux/Director-X/issues)
- [Releases](https://github.com/AssayFlux/Director-X/releases)
