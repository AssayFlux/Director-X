<!-- DIRECTOR X · ASSAYFLUX -->

<p align="center">
  <img src="Assets/Branding/Splash Screen.png" alt="Splash Screen" width="300">
</p>

<p align="center">
  <strong>CREATIVE VIDEO EDITING · MOBILE WORKFLOW · PRECISION CONTROL</strong>
</p>

<p align="center">
  <a href="https://github.com/AssayFlux/Director-X/releases"><img src="https://img.shields.io/badge/RELEASE-v0.1.4-527D75?style=flat-square&labelColor=302A35" alt="Release v0.1.4"></a>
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

**SABNAM** is the collective name for Director X's complete offline AI-driven editing workflow: media analysis, structured planning, canonical timeline editing, preview, natural-language revision and manual takeover. Granite, MOLI, MADAM and specialist models keep their individual technical identities as components of SABNAM. See [the SABNAM architecture and phase record](docs/SABNAM.md).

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
- **MADAM memory safety** — Memory Allocation, Diagnostics, Automation & Adaptive Management combines live telemetry, advisory demand forecasting and deterministic admission/reclamation. Forecasts never override live OS measurements or safety limits.
- **Clear AI boundaries** — distinguish optional model-backed processing from ordinary editing tools.
- **Responsible dependencies** — keep third-party software, model and asset obligations visible.

## Tech Stack

| Area | Technology |
|---|---|
| Language | Kotlin 2.4.10 |
| Video | AndroidX Media3 1.11.1 (playback, effects, Transformer and muxing) |
| Speech-to-Text | ONNX Runtime 1.28.0 |
| Noise Reduction | Android DeepFilterNet 0.0.8 |
| Segmentation | MediaPipe 1.0.0 |
| Animated Titles | Lottie Compose 6.7.1 |
| Startup performance | AndroidX Benchmark 1.5.0-beta01 |
| Database | Room 3.0.1 |
| Native orchestration engine | **MOLI C++20 core**, built with CMake and exposed to Kotlin through JNI |
| Native memory management | MADAM C++ memory admission/governor subsystem |
| Optional native media runtime | Upstream FFmpeg 9.1 libav* C API, linked in-process when the verified ABI package is present |
| User interface | Jetpack Compose and Material 3 |
| Dependency injection | Hilt 2.60.1 |
| Asynchronous work | Kotlin Coroutines and WorkManager |
| Backend services | Firebase components for configured membership and related services |
| Build system | Gradle Kotlin DSL + CMake |

**Engine clarification:** MOLI is Director X's native C++20 orchestration engine, not a branding-only module or merely the WAVE audio feature. Alpha compiles the shared engine core and MADAM memory subsystem into `moli_engine`, links the JNI library `libdirectorx_moli.so`, and loads it through `MoliEngineBridge`. MOLI owns typed job/plan execution, ToolRegistry dispatch, cancellation/progress plumbing and memory admission. Android-specific work is hosted by Kotlin adapters attached by the Hilt `MoliMediaOrchestrator`; Media3 and Android platform APIs remain part of the application media stack.

The current MOLI catalogue contains 22 identities: 15 Android-hosted Kotlin workers (PIXEL, VOX, VISION, VAD, YAMNET, OBJECTS, POSE, TRACK, FLOW, UPSCALE, CHROMA, DENOISE, BEAT, SCENE and GRANITE_EDIT), six native workers (LENS, ORBIT, FORGE, WAVE, SCRIBE and GRANITE), and SAGE as a planner role rather than a media Tool. A catalogue entry is not proof of runtime availability; dispatcher attachment, model readiness, FFmpeg ABI readiness and device acceptance are separate gates. See [the Android MOLI integration notes](app/src/main/cpp/README.md).

Direct upstream FFmpeg 9.1 is vendored under `third_party/Media/Codecs/FFmpeg/`. Its six shared libraries, configured headers and schema-2 manifests are present for the four configured Android ABIs. CMake checks package provenance, ABI, hashes, SONAMEs and required headers before enabling FFmpeg-dependent paths. This source/package evidence does not establish that the current Alpha revision builds, that libraries load on supported devices, or that every editor media operation is accepted. The Android Code Quality workflow is the current repository verification path; inspect the run for the exact commit before claiming a successful build or test. Physical-device playback, media integrity and preview/export parity remain separate acceptance gates.

### Native engine integration

```text
Android app (Kotlin / Compose)
  ├── Media3 preview and export coordination
  ├── MoliMediaOrchestrator (Android worker host)
  └── MoliEngineBridge (JNI)
       └── moli_engine
            ├── MOLI C++20 job / ToolRegistry core
            ├── MADAM memory admission and governor
            └── typed native media workers
```

FFmpeg is an optional native media-processing dependency used by selected workers, not the MOLI engine itself. Keep arbitrary shell/FFmpeg command execution out of model output and editor call sites. Model-generated edits must pass typed allowlists and canonical ProjectDocument revision/transaction boundaries.
## Runtime capability registry

The tables below are generated from `scripts/capability_registry.json`; runtime and public status are kept in sync by the repository parity test.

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
| Sherpa-ONNX Android | v2.0.4 | Offline Kokoro and Piper ONNX inference runtime |
| SAM 2.1 Hiera Tiny ONNX | SAM 2.1 | Bundled point-prompt tap-to-segment model; image mode only |
| Kokoro English TTS model | kokoro-int8-en-v0_19 | Bundled English Kokoro synthesis model and speaker embeddings |
| Piper Lessac English voice | vits-piper-en_US-lessac-medium-int8 | Bundled English Piper VITS voice model |
| Whisper tiny multilingual ONNX | onnx-community/whisper-tiny@6d4fb5a | Bundled multilingual speech recognition encoder/decoder; pinned tokenizer is checksum-verified on download |
| MediaPipe Selfie Segmenter model | Selfie Segmenter | Bundled on-device background removal model |
| IBM Granite TTM-R2 ONNX | granite-timeseries-ttm-r2@5b53f7d | Bundled optional on-device memory trend forecasting model and manifest |
| TensorFlow Lite | 2.17.0 | On-device YAMNet 521-class audio event classification runtime |
<!-- capability-registry:dependencies:end -->

## Architecture

Director X combines a Kotlin Android application with the MOLI C++20 orchestration core, JNI worker adapters, Media3 and a separately gated FFmpeg runtime. The tree below lists representative Kotlin application sources relative to `app/src/main/java/com/directorx/editor/`. Native C++ implementation and build files live under `app/src/main/cpp/`, `engine/` and `MADAM/native/`.

```text
Director X application source
├── PendingIncomingShareStore.kt
├── engine/
│   ├── AiToolRequirements.kt
│   ├── CapabilityRegistry.kt
│   ├── AudioEngine.kt
│   ├── AudioMasteringEngine.kt
│   ├── BeatDetectionEngine.kt
│   ├── CaptionImportEngine.kt
│   ├── VideoMattingEngine.kt
│   ├── ModelDownloadManager.kt
│   ├── IncomingDocumentImportRouter.kt
│   ├── InpaintingEngine.kt
│   ├── UpscaleEngine.kt
│   ├── FrameInterpolationEngine.kt
│   ├── StyleTransferEngine.kt
│   ├── TapToSegmentEngine.kt
│   ├── NoiseReductionEngine.kt
│   ├── StabilizationEngine.kt
│   ├── EncoderCapabilityProbe.kt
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

- **UI layer** — Kotlin/Compose project screens, editor panels, media picker, export surfaces and settings.
- **MOLI native orchestration** — C++20 job planner/executor, ToolRegistry, input validation, bounded retries, cancellation, progress events and memory-admission integration.
- **Android worker host** — Kotlin adapters execute Android/SAF/Media3/model work when dispatched from native MOLI; host attachment and model/runtime readiness are explicit availability gates.
- **Media stack** — Media3 is the Android playback/effects/export framework; optional FFmpeg C libraries provide selected in-process decode/probe/mix/validation operations.
- **Project services** — persistence, autosave, recovery, media management and project archives.
- **Model integrations** — optional on-device inference and model lifecycle management.
- **Platform services** — Android media access, notifications, storage, lifecycle and configured backend integrations.

### MOLI native engine integration (Alpha)

Alpha compiles the shared MOLI C++20 engine core and MADAM memory subsystem into `moli_engine`, links the JNI library `libdirectorx_moli.so`, and loads it through `MoliEngineBridge`. MOLI owns typed job/plan execution, ToolRegistry dispatch, cancellation/progress plumbing and memory admission. Android-specific work is hosted by Kotlin adapters attached by the Hilt `MoliMediaOrchestrator`.

The current MOLI catalogue contains 22 identities: 15 Android-hosted Kotlin workers (PIXEL, VOX, VISION, VAD, YAMNET, OBJECTS, POSE, TRACK, FLOW, UPSCALE, CHROMA, DENOISE, BEAT, SCENE and GRANITE_EDIT), six native workers (LENS, ORBIT, FORGE, WAVE, SCRIBE and GRANITE), and SAGE as a planner role rather than a media Tool. Catalogue presence is not runtime readiness; dispatcher attachment, model readiness, FFmpeg ABI readiness and device acceptance are separate gates. See [the Android MOLI integration notes](app/src/main/cpp/README.md).

### Native media runtime and ABI builds

Direct upstream FFmpeg 9.1 is vendored under `third_party/Media/Codecs/FFmpeg/`. Six shared libraries, configured headers and schema-2 manifests are present for `arm64-v8a`, `armeabi-v7a`, `x86` and `x86_64`. CMake validates package provenance, ABI, hashes, SONAMEs and required headers before enabling FFmpeg-dependent paths. Presence of these artifacts does not establish a successful current build, device load, or acceptance of every media operation.

Do not restore FFmpegKit command execution or bypass typed NativeMediaBridge validation. Keep SAF staging bounded and cancellation-aware. Native workers and model payloads must remain fail-closed when their runtime assets are missing, invalid or unverified.

### Code quality and release workflows

- `.github/workflows/code-quality.yml` is the Alpha repository verification workflow. It includes repository contracts, Python/MADAM checks, Android unit/compile/lint gates and instrumentation. It fetches Git LFS objects, and the Gradle model-copy task rejects unresolved LFS pointer files.
- `.github/workflows/qa-apk.yml` handles QA APK packaging.
- `.github/workflows/release-aab.yml` handles release AAB packaging.
- A green CI run is specific to its exact commit and does not prove physical-device playback, model performance, thermal behavior, preview/export parity or release qualification. Do not claim success without inspecting the corresponding run.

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
| [Model asset rights register](docs/MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md) | Artifact-level rights, provenance and release gates for bundled and optional models |
| [Model asset packaging](docs/model-assets-integration.md) | Current bundled payload manifest and optional-download boundaries |
| [Model catalogue](docs/models.md) | Model inventory and integration notes |
| [Privacy policy draft](docs/privacy-policy.md) | Project privacy documentation; publication status must be checked |
| [Play Data Safety](docs/play-data-safety.md) | Data-safety documentation |
| [Firebase backend setup](docs/FIREBASE_BACKEND_SETUP.md) | Backend configuration guidance |
| [Google Play Billing](docs/GOOGLE_PLAY_BILLING_IMPLEMENTATION.md) | Membership and billing implementation notes |
| [Play release checklist](docs/GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md) | Release preparation and owner acceptance gates |
| [AAB release guide](docs/PLAY_STORE_AAB_RELEASE.md) | Production bundle workflow |
| [Alpha repository audit](docs/REPOSITORY_AUDIT_ALPHA.md) | Current repository, licensing, model, security and verification audit |
| [Licensing status](docs/LICENSING_STATUS.md) | Current licensing blockers and release evidence requirements |
| [Project licensing decisions](docs/PROJECT_LICENSING_DECISIONS.md) | Owner-provided mixed-licence, brand, monetization and platform direction |
| [Production release rights gate](docs/PRODUCTION_RELEASE_RIGHTS_GATE.md) | Fail-closed legal and redistribution approval before signed production packaging |
| [Dependency inventory](docs/DEPENDENCY_INVENTORY_ALPHA.md) | CI-generated resolved runtime dependency inventory |
| [SABNAM](docs/SABNAM.md) | AI editing tool identity and engineering architecture |
| [Version control](docs/VERSIONING.md) | Canonical Android and Google Play version maintenance |
| [MADAM](MADAM/README.md) | Memory Allocation, Diagnostics, Automation & Adaptive Management subsystem and model safety contract |
| [Licences](Licences/README.md) | Central third-party software and model licence collection |
| [Notices](Notices/README.md) | Project and per-upstream distribution notices |
| [Acknowledgements](Acknowledgements/README.md) | Per-project thanks and AssayFlux integration credits |

## Privacy and data handling

Project media and core editing workflows are designed primarily for on-device use. Selected model payloads are bundled in the app and installed locally; other catalogue models may be optional downloads. Configured membership services and other network-enabled features have their own data and service requirements.

The repository's privacy document is a **draft**, not proof that a public policy has been approved or that a release build's network behavior has been independently audited. Review the [privacy documentation](docs/privacy-policy.md) and [Play Data Safety records](docs/play-data-safety.md) against the exact build before distribution.

### Android 17 audio hardening smoke test

**Target SDK:** 37 (Android 17). Validate visible audio features separately from background export processing.

On an Android 17 test device, enable strict audio-service hardening:

```bash
adb shell cmd audio set-hardening throw
```

Then exercise **TTS preview**, **voiceover** recording, and **export** independently. Confirm that preview and voiceover request audio focus before starting, that export continues without microphone or media-playback foreground-service privileges, and that no unexpected service/API exception occurs. Inspect logcat for the `AudioHardening` tag and record the device/API level and test result. Restore the device's normal hardening setting after the test.

## Project status

**Current repository version:** `v0.1.4`  
**Google Play version code:** `5`  
**Version source:** [`version.properties`](version.properties) · [Versioning policy](docs/VERSIONING.md)  
**Application ID:** `com.directorx.editor`  
**Minimum Android version:** Android 12 (API 31); compile/target SDK: API 37 (Android 17)

Director X is under active development. Feature maturity, device compatibility, model availability and release readiness should be assessed against the exact source revision and build being used. A successful build alone is not a substitute for the full test, device-acceptance, security, privacy, licensing and release checks.

## Licensing and third-party software

The [Director X project terms](Licences/DirectorX/LICENSE) are a **draft** for the intended mixed model: Director X-authored material is intended to remain proprietary, while third-party components retain their own licences. The terms are not final and contain unresolved rights-holder and legal placeholders; they are not a completed commercial app, subscription or Google Play end-user agreement. The owner-provided brand/founder attribution is AssayFlux™ / Md Safarujjaman. Copyright ownership, contributor rights and legal-entity status have not yet been independently established. See [project licensing decisions](docs/PROJECT_LICENSING_DECISIONS.md) and the [current Alpha licensing register](docs/LICENSING_STATUS.md).

Third-party software licence texts and model licence reviews are collected under [Licences/](Licences/README.md). Project and per-component distribution notices are under [Notices/](Notices/README.md); individual upstream acknowledgements and AssayFlux integration credits are under [Acknowledgements/](Acknowledgements/README.md). ClearCut's inherited MIT notice is retained under `Licences/Upstream/ClearCut/`.

The intended first distribution channel is Google Play, with in-app purchases and subscriptions and no advertising. This is a product direction, not release approval. Third-party libraries, native binaries, models, tokenizers, voices, fonts and media assets may carry independent terms. Alpha's Gradle packaging task includes selected model assets in the app; a checksum proves byte identity, not legal permission. Assets with unresolved rights may remain in development but must be excluded or gated from public/commercial release until their exact licence and redistribution scope are evidenced. See the dated [model asset rights register](docs/MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md). Do not treat this README as legal advice or release clearance.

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
