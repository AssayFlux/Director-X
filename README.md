# Director X

![Release](https://img.shields.io/badge/RELEASE-v0.1.4-527D75?style=flat-square)

**Current repository version:** `v0.1.4`  
**Google Play version code:** `5`


**Director X** is an Android video-editing application developed by **AssayFlux™**. It combines a native editing workspace, a project-based multitrack timeline, media management, visual and audio tools, and optional on-device AI assistance.

> **Development status:** Alpha. Repository source and CI results do not by themselves establish production readiness, legal clearance, full device compatibility or export quality.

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

## Architecture

- **Android application:** Kotlin, Jetpack Compose and Android platform services in `app/`.
- **MOLI:** portable C++20 orchestration core in `engine/core/`, with Android JNI integration in `app/src/main/cpp/`.
- **MADAM:** memory telemetry, deterministic admission, resource policy and advisory forecasting.
- **Media pipeline:** Android Media3 playback; FFmpeg source and ABI promotion work are present, while direct libav JNI promotion remains gated per ABI.
- **SABNAM:** user-facing AI editing workflow; it does not replace the canonical editor or individual model identities.

See [system architecture](docs/SYSTEM_ARCHITECTURE.md).

## Build identity

The Android version source of truth is `version.properties`. Current repository values: `versionName=v0.1.4`, `versionCode=5`. Minimum Android version is configured in Gradle; do not infer it from this README.

## Documentation

Start with the [documentation index](docs/README.md). The [Alpha Upgradation Plan](docs/ALPHA_UPGRADATION_PLAN.md) is intentionally retained as the project roadmap. Other first-party documentation has been consolidated into a fresh, maintained set.

| Guide | Purpose |
|---|---|
| [Product and workflows](docs/USER_FEATURES_AND_WORKFLOWS.md) | Feature scope and user workflows |
| [System architecture](docs/SYSTEM_ARCHITECTURE.md) | App, engine, media and subsystem boundaries |
| [SABNAM AI editing](docs/SABNAM_AI_EDITING.md) | Safe AI-assisted editing contract |
| [Models and media assets](docs/MEDIA_MODELS_AND_ASSETS.md) | Asset packaging, model readiness and provenance |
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

Director X-authored material and third-party components have separate rights. Third-party licences, notices, acknowledgements, submodule records and model provenance are retained in the repository. The project-authored licence and production legal approval remain subject to the unresolved owner/reviewer evidence recorded in the machine-readable release gate. See [licensing and attribution](docs/LICENSING_ATTRIBUTION_AND_NOTICES.md). This README is not a licence grant or legal advice.

## Development

The active engineering branch is `Alpha`. Read [engineering operations](docs/ENGINEERING_OPERATIONS.md) and [build and verification](docs/BUILD_TEST_AND_RELEASE.md) before changing source. Never claim a build, test, device run or release passed without the corresponding evidence.

## Android 17 audio hardening smoke check

**Target SDK:** 37. On an Android 17/API 37 test device or emulator, run the audio-hardening smoke scenario using `adb shell cmd audio set-hardening throw` where the platform image supports that command. Confirm the app's `AudioHardening` handling is observable and safe; test **TTS preview**, **voiceover** recording/playback and a normal video **export**. Verify audio focus is granted before preview/recording begins, errors are surfaced without crashing the editor, and no background export service unexpectedly captures audio. Restore the device's default audio-hardening mode after the test.

## Links

- [Source repository](https://github.com/AssayFlux/Director-X)
- [Issues](https://github.com/AssayFlux/Director-X/issues)
- [Releases](https://github.com/AssayFlux/Director-X/releases)
