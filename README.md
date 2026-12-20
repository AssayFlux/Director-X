<!-- DIRECTOR X · ASSAYFLUX -->

<p align="center">
  <img src="Assets/Director%20X%20Logo%20Original.png" alt="Director X by AssayFlux" width="520">
</p>

<p align="center">
  <strong>CREATIVE VIDEO EDITING · MOBILE WORKFLOW · PRECISION CONTROL</strong>
</p>

<p align="center">
  <a href="https://github.com/AssayFlux/Director-X/releases"><img src="https://img.shields.io/badge/RELEASE-v0.1.1-527D75?style=flat-square&labelColor=302A35" alt="Release v0.1.1"></a>
  <a href="https://github.com/AssayFlux/Director-X"><img src="https://img.shields.io/badge/PLATFORM-Android-527D75?style=flat-square&labelColor=302A35" alt="Android"></a>
  <a href="https://developer.android.com/about/versions/oreo"><img src="https://img.shields.io/badge/MIN%20ANDROID-8.0%20(API%2026)-456D78?style=flat-square&labelColor=302A35" alt="Minimum Android 8.0"></a>
  <a href="https://kotlinlang.org/"><img src="https://img.shields.io/badge/BUILT%20WITH-Kotlin-78649A?style=flat-square&labelColor=302A35" alt="Kotlin"></a>
  <a href="https://github.com/AssayFlux/Director-X/stargazers"><img src="https://img.shields.io/github/stars/AssayFlux/Director-X?style=flat-square&label=STARS&labelColor=45372D&color=C69B58" alt="GitHub stars"></a>
  <a href="https://github.com/AssayFlux/Director-X/issues"><img src="https://img.shields.io/github/issues/AssayFlux/Director-X?style=flat-square&label=ISSUES&labelColor=49344B&color=A98AB8" alt="GitHub issues"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/EDITOR-Multitrack%20Timeline-456D78?style=flat-square" alt="Multitrack timeline">
  <img src="https://img.shields.io/badge/RENDERING-Media3%20%2B%20FFmpeg-78649A?style=flat-square" alt="Media3 and FFmpeg">
  <img src="https://img.shields.io/badge/AI-Optional%20On--Device%20Models-527C72?style=flat-square" alt="Optional on-device AI">
  <img src="https://img.shields.io/badge/DEVELOPER-AssayFlux-9B7955?style=flat-square" alt="AssayFlux">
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

With FFmpeg-backed paths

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
- Project archive export and import for transfer or backup
- Managed project media and proxy-cache controls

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
- Media3 Transformer and FFmpeg-backed processing paths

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

## The Director X toolbox

Explore the editing and intelligent-processing tools available in the codebase. Each icon is a quick visual cue; the description explains what the tool does.

### AI and smart tools

<table>
<tr>
<td width="50%" valign="top">

**🎙️ Auto Captions**  
Transcribes speech and creates editable captions. The current bundled Whisper path is English-focused; additional language paths are gated.

**🪄 Background Removal**  
Separates a person or subject from the background for cleaner compositions and overlays.

**🟩 AI Portrait Matting**  
Produces a refined portrait/green-screen mask using an on-device matting model.

**🧹 Object Removal**  
Removes unwanted objects from still frames or video using editable masks and inpainting.

**✨ Video Upscaling**  
Enhances video frames with an AI upscaling model for higher-resolution output.

**🎞️ Frame Interpolation**  
Generates intermediate frames to create smoother slow-motion footage.

**🎨 Style Transfer**  
Applies an artistic visual style to images and video.

**🫳 Tap-to-Segment**  
Selects a subject from a point prompt and creates an editable mask.

</td>
<td width="50%" valign="top">

**📹 Stabilization**  
Analyses motion and applies a shared preview/export transform to reduce unwanted camera shake.

**🎯 Smart Reframe**  
Detects a face and adjusts the crop path to keep the subject in frame.

**🎬 Scene Detection**  
Finds scene changes and supports automatic splitting of footage.

**🌈 Auto Color**  
Analyses image levels and adjusts brightness, contrast, saturation and temperature.

**📱 HDR Capability Check**  
Checks whether the device's media codec advertises the required HDR editing capabilities.

**🧲 Motion Tracking**  
Tracks a selected visual region and generates position keyframes.

**🔇 Audio Denoise**  
Reduces background noise in voice recordings with an on-device processing path.

</td>
</tr>
</table>

### Availability guide

| Indicator | Meaning |
|---|---|
| ✅ **Ready path** | The tool has a reachable implementation and does not require a separate model download for its listed core path. |
| ⬇️ **Model required** | Download the relevant model before using the feature. |
| ⚠️ **Validation pending** | Implementation exists, but device acceptance or another release check is still pending. |

**Model-gated tools:** Auto Captions, Background Removal, AI Portrait Matting, Object Removal, Video Upscaling, Frame Interpolation, Style Transfer and Tap-to-Segment require their relevant model assets. Video Upscaling and Frame Interpolation also have device-acceptance work pending; Style Transfer has model-notice/licensing review pending. Stabilization, Smart Reframe, Scene Detection, Auto Color, HDR Capability Check, Motion Tracking and Audio Denoise have reachable on-device paths.

**Important:** These entries describe capabilities registered in the repository, not a guarantee that every feature is enabled in every build or performs identically on every device. Model downloads, hardware support, language coverage, licensing and device validation vary by feature. Check [AI model notices](docs/AI_MODEL_NOTICES.md) and the [model catalogue](docs/models.md) before relying on a particular model.

## Product principles

- **Project continuity** — preserve the work behind an edit, not just the final rendered file.
- **Creator control** — expose meaningful timeline, picture, sound and export choices.
- **Device-aware processing** — account for codec support, memory, processing capacity and model requirements.
- **Clear AI boundaries** — distinguish optional model-backed processing from ordinary editing tools.
- **Responsible dependencies** — keep third-party software, model and asset obligations visible.

## Technology

| Area | Technology |
|---|---|
| Application | Kotlin |
| User interface | Jetpack Compose and Material 3 |
| Media playback and export | AndroidX Media3 |
| Additional media processing | FFmpegKitNext / FFmpeg |
| Dependency injection | Hilt |
| Asynchronous work | Kotlin Coroutines and WorkManager |
| On-device inference | ONNX Runtime and MediaPipe integrations |
| Backend services | Firebase components for configured membership and related services |
| Build system | Gradle Kotlin DSL |

The exact native libraries, model files and runtime dependencies are versioned and maintained in the repository. Third-party components retain their own licenses and notices.

## Architecture overview

Director X is organised as a native Android application with separate UI, media, project and processing responsibilities.

- **UI layer** — project screens, editor panels, media picker, export surfaces and settings.
- **Editor coordination** — timeline state, preview, editing panels, background jobs and project interactions.
- **Media engines** — audio, video, effects, captions, overlays, colour and export processing.
- **Project services** — persistence, autosave, recovery, media management and project archives.
- **Model integrations** — optional on-device inference and model lifecycle management.
- **Platform services** — Android media access, notifications, storage, lifecycle and configured backend integrations.

Repository layout:

```text
Director-X/
├── app/                 # Android application and source code
├── backend/             # Backend functions and operational scripts
├── baselineprofile/     # Android baseline profile module
├── Assets/              # Project brand and author assets
├── branding/            # Branding configuration
├── docs/                # Setup, release, privacy and model documentation
├── fastlane/            # Store metadata
├── scripts/             # Validation and build-support scripts
├── signing/             # Signing-related project records
├── third_party/         # Pinned third-party native components
├── ACKNOWLEDGMENTS.md   # Attribution navigation
├── LICENSE              # AssayFlux terms and third-party license notes
└── NOTICE               # Third-party notices
```

## Build from source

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
| [Acknowledgments](ACKNOWLEDGMENTS.md) | Upstream and third-party attribution index |

## Privacy and data handling

Project media and core editing workflows are designed primarily for on-device use. Optional model downloads, configured membership services and other network-enabled features have their own data and service requirements.

The repository's privacy document is a **draft**, not proof that a public policy has been approved or that a release build's network behavior has been independently audited. Review the [privacy documentation](docs/privacy-policy.md) and [Play Data Safety records](docs/play-data-safety.md) against the exact build before distribution.

## Project status

**Current repository version:** `v0.1.1`  
**Android version code:** `2`  
**Application ID:** `com.directorx.editor`  
**Minimum Android version:** Android 8.0 (API 26)

Director X is under active development. Feature maturity, device compatibility, model availability and release readiness should be assessed against the exact source revision and build being used. A successful build alone is not a substitute for the full test, device-acceptance, security, privacy, licensing and release checks.

## Licensing and third-party software

The root [LICENSE](LICENSE) contains AssayFlux terms for the project's original work and separate treatment of third-party components. It should be read together with [NOTICE](NOTICE), [UPSTREAM-LICENSE-MIT.txt](UPSTREAM-LICENSE-MIT.txt), [ACKNOWLEDGMENTS.md](ACKNOWLEDGMENTS.md) and the [licensing status register](docs/LICENSING_STATUS.md).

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

Director X includes upstream and third-party software. Their authors and license terms are recorded in [ACKNOWLEDGMENTS.md](ACKNOWLEDGMENTS.md), [NOTICE](NOTICE) and the relevant component records.

---

<p align="center">
  <strong>DIRECTOR X</strong><br>
  <em>Where Creativity Meets Engineering</em><br>
  Built by <a href="https://github.com/AssayFlux">AssayFlux</a>
</p>
