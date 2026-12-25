<!-- DIRECTOR X · ASSAYFLUX -->

<p align="center">
  <img src="Assets/Branding/Splash Screen.png" alt="Splash Screen" width="520">
</p>

<p align="center">
  <strong>CREATIVE VIDEO EDITING · MOBILE WORKFLOW · PRECISION CONTROL</strong>
</p>

<p align="center">
  <a href="https://github.com/AssayFlux/Director-X/releases"><img src="https://img.shields.io/badge/RELEASE-v0.1.2-527D75?style=flat-square&labelColor=302A35" alt="Release v0.1.2"></a>
  <a href="https://github.com/AssayFlux/Director-X"><img src="https://img.shields.io/badge/PLATFORM-Android-527D75?style=flat-square&labelColor=302A35" alt="Android"></a>
  <a href="https://developer.android.com/about/versions/12"><img src="https://img.shields.io/badge/MIN%20ANDROID-12%20(API%2031)-456D78?style=flat-square&labelColor=302A35" alt="Minimum Android 12"></a>
  <a href="https://kotlinlang.org/"><img src="https://img.shields.io/badge/BUILT%20WITH-Kotlin-78649A?style=flat-square&labelColor=302A35" alt="Kotlin"></a>
  <a href="https://github.com/AssayFlux/Director-X/stargazers"><img src="https://img.shields.io/github/stars/AssayFlux/Director-X?style=flat-square&label=STARS&labelColor=45372D&color=C69B58" alt="GitHub stars"></a>
  <a href="https://github.com/AssayFlux/Director-X/issues"><img src="https://img.shields.io/github/issues/AssayFlux/Director-X?style=flat-square&label=ISSUES&labelColor=49344B&color=A98AB8" alt="GitHub issues"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/EDITOR-Multitrack%20Timeline-456D78?style=flat-square" alt="Multitrack timeline">
  <img src="https://img.shields.io/badge/ENGINE-MOLI%20C%2B%2B20-78649A?style=flat-square" alt="MOLI C++20 engine">
  <img src="https://img.shields.io/badge/MEDIA-Media3%20%2B%20FFmpeg%20JNI-456D78?style=flat-square" alt="Media3 and FFmpeg JNI">
  <img src="https://img.shields.io/badge/AI-Optional%20On--Device%20Models-527C72?style=flat-square" alt="Optional on-device AI">
  <img src="https://img.shields.io/badge/DEVELOPER-AssayFlux-9B7955?style=flat-square" alt="AssayFlux">
</p>

<p align="center">
  <img src="https://cdn.simpleicons.org/android/3DDC84" alt="Android" height="28">&nbsp;&nbsp;
  <img src="https://cdn.simpleicons.org/kotlin/7F52FF" alt="Kotlin" height="28">&nbsp;&nbsp;
  <img src="https://cdn.simpleicons.org/jetpackcompose/4285F4" alt="Jetpack Compose" height="28">&nbsp;&nbsp;
  <img src="https://cdn.simpleicons.org/gradle/02303A" alt="Gradle" height="28">&nbsp;&nbsp;
  <img src="https://cdn.simpleicons.org/ffmpeg/007808" alt="FFmpeg" height="28">&nbsp;&nbsp;
  <img src="https://cdn.simpleicons.org/onnx/005CED" alt="ONNX Runtime" height="28">&nbsp;&nbsp;
  <img src="https://cdn.simpleicons.org/firebase/FFCA28" alt="Firebase" height="28">&nbsp;&nbsp;
  <img src="https://cdn.simpleicons.org/python/3776AB" alt="Python" height="28">&nbsp;&nbsp;
  <img src="https://cdn.simpleicons.org/githubactions/2088FF" alt="GitHub Actions" height="28">&nbsp;&nbsp;
  <img src="https://cdn.simpleicons.org/nixos/5277C3" alt="Nix" height="28">&nbsp;&nbsp;
  <img src="https://cdn.simpleicons.org/lottiefiles/00DDB3" alt="Lottie" height="28">&nbsp;&nbsp;
</p>

---

## Director X

**Director X** is an Android video-editing application developed by **AssayFlux**. It brings project organisation, timeline editing, visual treatments, audio tools and export controls into a single mobile workspace.

The project is built around a simple idea: serious creative work should feel deliberate and capable on a phone. Director X combines a native Android interface with media-processing components, project-aware editing tools and optional machine-learning features.

<table>
<tr>
<td width="50%" valign="top">

### The purpose

Give creators a focused environment to shape video projects—from importing media and arranging a timeline to refining the picture, working with sound and producing an export.

</td>
<td width="50%" valign="top">

### The approach

**Create with control. Edit with intention. Export with confidence.**

The editor is designed around project continuity, responsive controls and explicit export choices rather than a one-tap-only workflow.

</td>
</tr>
</table>

## At a glance

<table>
<tr>
<td width="25%" align="center" valign="top">

### Android

**Native app**

Built for Android devices

</td>
<td width="25%" align="center" valign="top">

### Kotlin

**Application language**

Jetpack Compose interface

</td>
<td width="25%" align="center" valign="top">

### Media3

**Media pipeline**

FFmpeg paths are ABI-gated

</td>
<td width="25%" align="center" valign="top">

### AssayFlux

**Developer**

Where Creativity Meets Engineering

</td>
</tr>
</table>

## Editing capabilities

Director X brings together a broad set of editing surfaces. The availability and performance of individual tools can depend on the device, media format, build configuration and any required model downloads.

<table>
<tr>
<td width="50%" valign="top">

### Project workspace

- Create and manage editing projects
- Reopen and continue previous work
- Project templates
- Automatic project saving and recovery support
- Project archive export and import for local transfer
- Managed project media and proxy-cache controls

**Archive Transfer** is a user-initiated local export/import path for moving project state; it does not provide cloud sync. Android automatic cloud backup is separate and excludes imported/generated media. The project archive is saved under `Downloads/Director X`.

</td>
<td width="50%" valign="top">

### Timeline editing

- Multi-track timeline workspace
- Clip selection, trimming and arrangement
- Timeline navigation and snapping controls
- Preview playback
- Undo and editing-history support
- Keyframe and motion-oriented controls
- Adaptive editor layout

</td>
</tr>
<tr>
<td width="50%" valign="top">

### Visual tools

- Video effects and transitions
- Colour grading and LUT workflows
- Text, caption and image overlays
- Stickers and animated overlays
- Drawing and mask-oriented tools
- Transform, motion-path and reframing controls
- Speed and curve-based editing tools

</td>
<td width="50%" valign="top">

### Audio and captions

- Audio mixing and track-level controls
- MOLI-managed WAVE PCM16 gain and multitrack mix workflows, with FFmpeg-backed decode where the verified runtime is available
- Audio effects and noise-reduction tools
- Waveform support
- Beat-aware editing tools
- Caption editing and styling
- Speech and transcript-oriented workflows
- Text-to-speech and voice-related tools where supported

</td>
</tr>
<tr>
<td width="50%" valign="top">

### Export and delivery

- Configurable resolution and frame rate
- Codec and quality choices
- Export progress and notification support
- Batch-export workflow
- Media preflight and output checks
- Media3 Transformer; FFmpeg-backed processing only when the verified ABI runtime is promoted

</td>
<td width="50%" valign="top">

### Workflow and usability

- Easy and Pro editor modes
- Appearance customization
- Project storage visibility
- Optional proxy workflows
- Tutorial replay
- Diagnostics and privacy controls
- Import from Android media pickers and supported share intents

</td>
</tr>
</table>

## Optional AI-assisted tools

Director X includes integration points for machine-learning-assisted editing and media processing. Some capabilities use optional models that users may need to download before use.

Examples of model-backed or AI-assisted areas in the codebase include:

- Speech recognition and transcript workflows
- Subject segmentation and green-screen-oriented processing
- Frame interpolation for slow-motion workflows
- Audio enhancement and noise reduction
- Smart reframing and editing suggestions
- AI-assisted editing panels and utilities

**Important:** A tool appearing in the codebase does not mean every model is bundled, every feature is enabled in every build, or every device can run it at full quality. Model availability, hardware requirements, language coverage and licensing are feature-specific. Consult [AI model notices](docs/AI_MODEL_NOTICES.md) and the [model catalogue](docs/models.md) before relying on a particular model.

## Product principles

- **Project continuity** — preserve the work behind an edit, not just the final rendered file.
- **Creator control** — expose meaningful timeline, picture, sound and export choices.
- **Device-aware processing** — account for codec support, memory, processing capacity and model requirements.
- **MAAM memory safety** — Memory Allocation, Analytics & Management combines live telemetry, advisory demand forecasting and deterministic admission/reclamation. Forecasts never override live OS measurements or safety limits.
- **Clear AI boundaries** — distinguish optional model-backed processing from ordinary editing tools.
- **Responsible dependencies** — keep third-party software, model and asset obligations visible.

## Tech Stack

| Area | Technology |
|---|---|
| Application language | Kotlin 2.4.10 |
| Native orchestration engine | MOLI C++20 core, built as `moli_engine` and exposed through `directorx_moli` JNI |
| Media pipeline | AndroidX Media3 1.11.1 plus direct FFmpeg 9.1 C API through JNI |
| Speech-to-Text | ONNX Runtime 1.28.0 |
| Noise Reduction | Android DeepFilterNet 0.0.8 |
| Segmentation | MediaPipe 1.0.0 |
| Animated Titles | Lottie Compose 6.7.1 |
| Startup performance | AndroidX Benchmark 1.5.0-beta01 |
| Database | Room 3.0.1 |
| User interface | Jetpack Compose and Material 3 |
| Native media runtime | Direct upstream FFmpeg 9.1 C API via JNI; four ABI packages promoted; application/QA verification currently blocked before Gradle execution |
| Dependency injection | Hilt 2.60.1 |
| Asynchronous work | Kotlin Coroutines and WorkManager |
| Backend services | Firebase components for configured membership and related services |
| Build system | Gradle Kotlin DSL |

The exact native libraries, model files and runtime dependencies are versioned and maintained in the repository. Direct upstream FFmpeg 9.1 source is vendored under `third_party/Media/Codecs/FFmpeg/`. Gamma's CMake gate enables FFmpeg-backed code per ABI only when all six shared libraries, loader SONAME files, configured headers and the schema-2 SHA-256 provenance manifest pass validation. The four ABI packages have been promoted, but the latest Gamma Android verification run failed during Android SDK/NDK installation, before Gradle tests or APK packaging ran. Third-party components retain their own licenses and notices.

## MOLI native engine

**MOLI is Director X's native C++ orchestration engine on Android.** This is implemented in Gamma's build and source wiring:

- `app/build.gradle.kts` enables Android `externalNativeBuild` with CMake, pins NDK `27.3.13750724`, and keeps the four-ABI matrix (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`). `app/src/main/cpp/CMakeLists.txt` builds the C++20 `moli_engine` static library from `engine/core/src/engine.cpp` and `MAAM/native/src/memory_manager.cpp`, then links it into `libdirectorx_moli.so`.
- `MoliEngineBridge.kt` loads `directorx_moli` and crosses JNI for engine diagnostics, worker discovery, job submission, progress events and cooperative cancellation.
- `moli_bridge.cpp` constructs the process-wide C++ `Engine` and `ToolRegistry`. The native core owns plan validation, tool lookup/dispatch, job lifecycle, progress events and cooperative cancellation; MAAM supplies the native memory admission controller. SAGE is a deterministic local planner (not an LLM and not backed by llama.cpp); GRANITE is an advisory linear-trend memory forecaster, not IBM Granite TTM-R2.
- Android-specific workers are hosted by Kotlin: PIXEL, VOX, VISION, TRACK, FLOW, UPSCALE, CHROMA and DENOISE are registered native MOLI Tool adapters that dispatch through JNI into existing Android processing engines. Native WAVE handles PCM16 gain/normalization and WAV publication; its MIX operation dispatches into the Kotlin Android mixer for bounded media decode and mixing. SCRIBE is a native subtitle-writing Tool and can consume the preceding VOX transcript output.
- LENS, ORBIT and FORGE are native C++ workers backed by FFmpeg. They are registered only when the per-ABI FFmpeg runtime passes CMake's provenance, hash, SONAME and header checks.

This means **the orchestration engine is MOLI C++**, while the Android application/UI, SAF/platform integration and several feature implementations remain Kotlin. The native registry has 11 concrete Tools when FFmpeg is unavailable and up to 14 when the three FFmpeg-backed Tools are enabled; SAGE is a planner, not a Tool, so it is not included in those counts. It would be inaccurate to say that every media operation is implemented in C++ or that Media3 has been removed. `directorx_media` is a separate FFmpeg JNI library for typed native media operations; it is not the MOLI orchestration core.

| Layer | Gamma implementation |
|---|---|
| Application and UI | Kotlin, Jetpack Compose |
| Native orchestration | MOLI C++20 (`moli_engine` → `directorx_moli`) |
| Planner and job control | Native SAGE planner, C++ ToolRegistry/Engine, native cancellation and event reporting |
| Android worker adapters | Kotlin engines invoked by registered MOLI JNI Tools |
| Native media workers | FFmpeg-backed LENS / ORBIT / FORGE, conditional on verified ABI runtime |
| Other media pipeline | AndroidX Media3 plus dedicated FFmpeg JNI operations |

**Verification boundary:** source and CMake wiring confirm the native MOLI integration is present. The latest Gamma Android verification run did not reach Gradle compilation, tests or APK packaging: its Android SDK/NDK installation step failed. Therefore this source audit does not claim a successful fresh QA APK or device-level runtime acceptance.

## Runtime capability registry

The tables below are generated from `scripts/capability_registry.json`; runtime and public status are kept in sync by the repository parity test.

<!-- capability-registry:ai-tools:begin -->
| Tool | Engine | On-Device? |
|------|--------|------------|
| **Auto Captions** | ONNX Runtime Whisper tiny.en (English; multilingual Sherpa/Whisper path gated) | Yes |
| **Background Removal** | MediaPipe Selfie Segmentation (Free preview/export) + MODNet quantized ONNX (Pro portrait matting) | Yes |
| **AI Background / HD Portrait Matting** | MODNet quantized ONNX via ONNX Runtime Android; XNNPACK with CPU fallback | Yes |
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

<!-- capability-registry:dependencies:begin -->
| Dependency | Version | Purpose |
|-----------|---------|---------|
| ONNX Runtime | 1.28.0 | Whisper ASR, LaMa inpainting, and MODNet portrait matting |
| MediaPipe | 1.0.0 | Selfie segmentation and smart reframe |
| Lottie Compose | 6.7.1 | Animated title templates |
| OkHttp | 5.5.0 | Model downloads and future opt-in provider calls |
| Media3 | 1.11.1 | Transformer, ExoPlayer, effects, and muxing |
| Coil Compose | 3.5.0 | Image and video thumbnails |
| Hilt / Dagger | 2.60.1 | Dependency injection |
| Android DeepFilterNet | 0.0.8 | On-device voiceover noise reduction |
| AndroidX Benchmark/ProfileInstaller | 1.5.0-beta01 / 1.4.1 | Baseline profile generation and installation |
| Sherpa-ONNX | 1.13.2 target | Future native Moonshine v2 ASR path (target) |
| SAM 2.1 ONNX | Targeted | Future tracked-mask path; MobileSAM fallback (target) |
<!-- capability-registry:dependencies:end -->

## Architecture

Director X combines a Kotlin Android application with the MOLI C++20 orchestration core, JNI worker adapters, Media3 and a separately gated FFmpeg runtime. The tree below lists representative production source files; it is not a complete inventory.

```text
Director X application source
├── engine/core/                       # Portable MOLI C++20 orchestration core
├── MAAM/native/                       # Native memory manager used by MOLI
├── app/src/main/cpp/
│   ├── CMakeLists.txt                 # moli_engine + JNI shared libraries
│   └── jni/
│       ├── moli_bridge.cpp             # MOLI Engine, ToolRegistry and Android adapters
│       └── native_media_bridge.cpp     # Separate FFmpeg media JNI bridge
├── app/src/main/java/com/directorx/editor/nativeengine/
│   ├── MoliEngineBridge.kt             # MOLI JNI entry point
│   ├── MoliMediaOrchestrator.kt         # SAGE plans and Android worker dispatch
│   └── NativeMediaBridge.kt             # Typed FFmpeg JNI entry point
├── PendingIncomingShareStore.kt
├── engine/
│   ├── AiToolRequirements.kt
│   ├── CapabilityRegistry.kt
│   ├── CapabilityRegistryGenerated.kt
│   ├── AudioEngine.kt
│   ├── AudioMasteringEngine.kt
│   ├── BeatDetectionEngine.kt
│   ├── CaptionImportEngine.kt
│   ├── CaptionTranslationEngine.kt
│   ├── VideoMattingEngine.kt
│   ├── ModelDownloadManager.kt
│   ├── IncomingDocumentImportRouter.kt
│   ├── TimelineImportEngine.kt
│   ├── InpaintingEngine.kt
│   ├── UpscaleEngine.kt
│   ├── FrameInterpolationEngine.kt
│   ├── StyleTransferEngine.kt
│   ├── TapToSegmentEngine.kt
│   ├── NoiseReductionEngine.kt
│   ├── StabilizationEngine.kt
│   ├── EncoderCapabilityProbe.kt
│   ├── segmentation/
│   │   └── SegmentationEngine.kt
│   ├── TimelineExportCoordinator.kt
│   ├── ProjectArchive.kt
│   ├── TemplateManager.kt
│   ├── ExportService.kt
│   ├── SmartReframeEngine.kt
│   ├── AudioFocusPolicy.kt
│   └── AutoChapterEngine.kt
└── ui/
    ├── editor/
    │   ├── EditorScreen.kt
    │   ├── EditorViewModel.kt
    │   ├── AiToolsPanel.kt
    │   └── Timeline.kt
    ├── export/
    │   └── ExportSheet.kt
    ├── projects/
    │   ├── ProjectListScreen.kt
    │   └── ProjectListViewModel.kt
    ├── theme/
    │   ├── Theme.kt
    │   └── AppChrome.kt
    └── settings/
        └── SettingsScreen.kt
```

- **UI layer** — project screens, editor panels, media picker, export surfaces and settings.
- **Editor coordination** — timeline state, preview, editing panels, background jobs and project interactions.
- **Media engines** — audio, video, effects, captions, overlays, colour and export processing.
- **Project services** — persistence, autosave, recovery, media management and project archives.
- **Model integrations** — optional on-device inference and model lifecycle management.
- **Platform services** — Android media access, notifications, storage, lifecycle and configured backend integrations.

## Native media runtime and ABI builds

Gamma uses the upstream FFmpeg 9.1 source tree through a direct in-process libav* JNI bridge. The build profile is deliberately offline and LGPL-only: GPL, version-3 and nonfree options are disabled, as are autodetection and network support. The pinned toolchain is Android NDK `27.3.13750724`, with Android API 26 as the native minimum.

| Android ABI | FFmpeg build | Application packaging |
|---|---|---|
| `arm64-v8a` | Built and manifest-verified | Promoted to Gamma |
| `armeabi-v7a` | Built and manifest-verified | Promoted to Gamma |
| `x86` | Built and manifest-verified (inline asm disabled for PIC safety) | Promoted to Gamma |
| `x86_64` | Built and manifest-verified | Promoted to Gamma |

Each ABI package contains `libavutil`, `libswresample`, `libswscale`, `libavcodec`, `libavformat` and `libavfilter`, plus the exact SONAME filenames required by Android's dynamic loader (major-versioned when emitted upstream). The build also retains configured public headers and a manifest binding the binaries to the exact FFmpeg source-tree object, NDK/API, LGPL-only configure policy, library hashes and SONAMEs. CMake rejects incomplete, mismatched or unverified packages rather than silently enabling a partial runtime.

### Gamma-only GitHub Actions workflows

Both workflows are push-triggered only for scoped paths on `Gamma`; neither runs on Alpha, Beta or pull requests. The FFmpeg pipeline starts when its workflow, build script or CMake gate changes, then promotes the verified four-ABI set and runs Android verification. The separate Android verification workflow covers subsequent Gamma application/JNI/test changes.

1. **Gamma - FFmpeg Android ABI promotion** (`.github/workflows/gamma-ffmpeg-abi.yml`) builds all four ABIs in parallel, validates ELF architecture, 16 KB LOAD alignment, dependency closure, loader SONAMEs and provenance, then promotes the complete package to Gamma in one commit.
2. **Gamma - Android native and application verification** (`.github/workflows/gamma-android-verify.yml`) verifies all four promoted packages, runs `:app:testQaUnitTest`, and builds `:app:assembleDebug` across the configured ABI matrix.

The Gamma FFmpeg workflow previously built and promoted all four ABI packages in run [#9](https://github.com/AssayFlux/Director-X/actions/runs/51763343468); promotion commit `bc059f6ad` passed the source/NDK/API/hash/SONAME provenance checks. The latest Android verification run [#21](https://github.com/AssayFlux/Director-X/actions/runs/51782115688) failed at **Install Android SDK and pinned NDK**. QA unit tests, lint, APK packaging and native-payload verification were skipped, so a fresh QA APK is not yet verified. Device acceptance also remains pending.

### Local FFmpeg build

Use a clean checkout and the pinned NDK. Build each ABI separately:

```bash
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.3.13750724"
export ANDROID_API_LEVEL=26
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
  bash scripts/build_ffmpeg_android.sh "$abi"
done
./gradlew :app:testQaUnitTest :app:assembleDebug
```

Do not fabricate manifests or copy libraries from another FFmpeg build. Review [FFmpeg licensing and distribution obligations](docs/LICENSING_STATUS.md) before shipping binaries; a successful technical build is not legal release clearance.
## Build from source

### Package identity and upgrade policy

The Android application ID is `com.directorx.editor`. Android uses this identifier to distinguish installed applications; changing it does not create an in-place update of the existing installation.

Any future application-ID change must be treated as a **new install with an explicit export/import path**. Users must be given a supported way to export projects from the existing installation and import them into the new one; app-private data must never be assumed to migrate automatically. Keep the established release-signing certificate for updates to the existing application ID. Namespace refactoring must preserve the registered manifest, provider, shortcut and archive-import contracts.

### Requirements

- Android Studio with a compatible Android Gradle Plugin 9.4.1 toolchain
- JDK 17 or the JDK version required by the installed Android Gradle Plugin
- Android SDK Platform 37
- Android NDK 27.3.13750724 for native build tasks
- Git

The repository includes the Gradle Wrapper, so a separate Gradle installation is not required.

### Clone

```bash
git clone https://github.com/AssayFlux/Director-X.git
cd Director-X
```

### Build a debug APK

On macOS or Linux:

```bash
./gradlew :app:assembleDebug
```

On Windows:

```bat
gradlew.bat :app:assembleDebug
```

The debug APK, when the build succeeds, is normally written under:

```text
app/build/outputs/apk/debug/
```

### Production builds

Production release tasks require owner-controlled Firebase configuration and release-signing credentials. Supply the required Firebase values through Gradle properties or environment variables; provide the approved signing identity through the repository's documented signing configuration.

Do not commit API keys, keystores, passwords or private signing material. Follow [Firebase backend setup](docs/FIREBASE_BACKEND_SETUP.md), [Android signing records](docs/ANDROID_UPLOAD_SIGNING_KEY_RECORD.md) and the [Play Store AAB release guide](docs/PLAY_STORE_AAB_RELEASE.md).

## Documentation

| Resource | Description |
|---|---|
| [AI model notices](docs/AI_MODEL_NOTICES.md) | Model-specific notices and usage considerations |
| [Model catalogue](docs/models.md) | Model inventory and integration notes |
| [Privacy policy draft](docs/privacy-policy.md) | Project privacy documentation; publication status must be checked |
| [Play Data Safety](docs/play-data-safety.md) | Data-safety documentation |
| [Firebase backend setup](docs/FIREBASE_BACKEND_SETUP.md) | Backend configuration guidance |
| [Google Play Billing](docs/GOOGLE_PLAY_BILLING_IMPLEMENTATION.md) | Membership and billing implementation notes |
| [Play release checklist](docs/GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md) | Release preparation and owner acceptance gates |
| [AAB release guide](docs/PLAY_STORE_AAB_RELEASE.md) | Production bundle workflow |
| [Licensing status](docs/LICENSING_STATUS.md) | Licensing and attribution review register |
| [MAAM](MAAM/README.md) | Memory Allocation, Analytics & Management subsystem and model safety contract |
| [Licences](Licences/README.md) | Central third-party software and model licence collection |
| [Notices](Notices/README.md) | Project and per-upstream distribution notices |
| [Acknowledgements](Acknowledgements/README.md) | Per-project thanks and AssayFlux integration credits |

## Privacy and data handling

Project media and core editing workflows are designed primarily for on-device use. Optional model downloads, configured membership services and other network-enabled features have their own data and service requirements.

The repository's privacy document is a **draft**, not proof that a public policy has been approved or that a release build's network behavior has been independently audited. Review the [privacy documentation](docs/privacy-policy.md) and [Play Data Safety records](docs/play-data-safety.md) against the exact build before distribution.

### Android 17 audio hardening smoke test

**Target SDK:** 37 (Android 17). Validate visible audio features separately from background export processing.

On an Android 17 test device, enable strict audio-service hardening:

```bash
adb shell cmd audio set-hardening throw
```

Then exercise **TTS preview**, **voiceover** recording, and **export** independently. Confirm that preview and voiceover request audio focus before starting, that export continues without microphone or media-playback foreground-service privileges, and that no unexpected service/API exception occurs. Inspect logcat for the `AudioHardening` tag and record the device/API level and test result. Restore the device's normal hardening setting after the test.

## Project status

**Current repository version:** `v0.1.2`  
**Android version code:** `3`  
**Application ID:** `com.directorx.editor`  
**Minimum Android version:** Android 12 (API 31); compile/target SDK: API 37 (Android 17)

Director X is under active development. Feature maturity, device compatibility, model availability and release readiness should be assessed against the exact source revision and build being used. A successful build alone is not a substitute for the full test, device-acceptance, security, privacy, licensing and release checks.

## Licensing and third-party software

The [Director X licence](Licences/DirectorX/LICENSE) applies only to Director X material as described in that document. Third-party software licence texts and model licence reviews are collected under [Licences/](Licences/README.md). Project and per-component distribution notices are under [Notices/](Notices/README.md); individual upstream acknowledgements and AssayFlux integration credits are under [Acknowledgements/](Acknowledgements/README.md). ClearCut's inherited MIT notice is retained under `Licences/Upstream/ClearCut/`. Read these records together with the [licensing status register](docs/LICENSING_STATUS.md).

Third-party libraries, native binaries, models, fonts and media assets may carry independent terms. Their presence in this repository does not by itself establish permission for redistribution or commercial use. Verify the exact component and release artifact before redistribution. Do not treat this README as legal advice or release clearance.

## Contributing

Before proposing a change:

1. Check the existing implementation and relevant documentation.
2. Keep changes focused and preserve project, media and export compatibility.
3. Do not remove or replace third-party notices, native provenance records, signing records or security controls.
4. Add or update tests for behavior changes.
5. Describe the affected device/API levels and any model or native-library requirements.

Open an [issue](https://github.com/AssayFlux/Director-X/issues) for bugs or proposals. Pull requests should explain the problem, the implementation and the evidence used to verify the change.

## Acknowledgments

Director X thanks the authors and maintainers of its upstream tools. Each upstream project has its own acknowledgement and notice under `Acknowledgements/Upstream/` and `Notices/Upstream/`; applicable licence texts remain under `Licences/Upstream/`.

---

<p align="center">
  <strong>DIRECTOR X</strong><br>
  <em>Where Creativity Meets Engineering</em><br>
  Built by <a href="https://github.com/AssayFlux">AssayFlux</a>
</p>
