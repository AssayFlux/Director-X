<!-- DIRECTOR X · ASSAYFLUX · BETA -->

<p align="center">
  <img src="Assets/Director%20X%20Logo%20Original.png" alt="Director X by AssayFlux" width="520">
</p>

<p align="center">
  <strong>BETA ENGINEERING LINE · NATIVE MEDIA MIGRATION · ANDROID VIDEO EDITING</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/BRANCH-Beta-8A6BBE?style=flat-square&labelColor=302A35" alt="Beta branch">
  <img src="https://img.shields.io/badge/STATUS-Development%20%2F%20QA-BA8B48?style=flat-square&labelColor=302A35" alt="Development and QA">
  <img src="https://img.shields.io/badge/PLATFORM-Android-527D75?style=flat-square&labelColor=302A35" alt="Android">
  <img src="https://img.shields.io/badge/MIN%20ANDROID-12%20(API%2031)-456D78?style=flat-square&labelColor=302A35" alt="Minimum Android 12">
  <img src="https://img.shields.io/badge/NATIVE-C%2B%2B20%20%2B%20JNI-78649A?style=flat-square&labelColor=302A35" alt="C++20 and JNI">
</p>

<p align="center">
  <img src="https://img.shields.io/badge/MEDIA%20RUNTIME-FFmpeg%209.0.2-527C72?style=flat-square" alt="FFmpeg 9.0.2">
  <img src="https://img.shields.io/badge/ABIs-4-456D78?style=flat-square" alt="Four Android ABIs">
  <img src="https://img.shields.io/badge/DEVELOPER-AssayFlux-9B7955?style=flat-square" alt="AssayFlux">
</p>

---

## Director X Beta

**Director X Beta** is the independent engineering line for the next-generation Android media engine. It carries the Director X application while incrementally moving media-processing work into a C++20/JNI layer backed by the standalone FFmpeg 9.0.2 C libraries.

Beta is a development and validation branch—not a production-readiness claim. Its purpose is to establish a reliable native processing foundation, preserve the existing application workflows, and migrate media responsibilities in measured stages with explicit tests.

> **Branch boundary:** Work in this line targets `Beta` only. Do not merge, rebase, cherry-pick, synchronize, or open pull requests between Beta and Alpha. Beta feature branches and pull requests, when used, must target Beta.

## At a glance

| Area | Beta baseline |
|---|---|
| Android application | `:app` |
| Application ID | `com.directorx.editor` |
| Current version in Gradle | `v0.1.2` (versionCode 3) |
| Minimum / compile / target SDK | 31 / 37 / 37 |
| Android ABIs | `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` |
| Application/UI language | Kotlin, Jetpack Compose, Material 3 |
| Native language | C++20 |
| Native boundary | Typed Kotlin contracts and JNI |
| Media runtime | Standalone FFmpeg 9.0.2 C libraries |
| Build system | Gradle Kotlin DSL, Android Gradle Plugin, CMake |
| Dependency injection | Hilt |
| Persistence | Room and DataStore |
| Background work | Kotlin Coroutines and WorkManager |
| Backend integration | Firebase components; owner configuration required |

## Engineering objectives

- Keep the Android UI, lifecycle, permissions, SAF and platform integrations stable while media execution migrates.
- Make C++ the owner of FFmpeg contexts and native media-processing resources, using RAII and bounded resource policies.
- Keep Kotlin-to-native calls typed; do not expose FFmpeg command strings or native pointers to feature code.
- Reuse pinned, verified FFmpeg ABI artifacts. Do not rebuild ABI packages as a side effect of ordinary QA or native integration CI.
- Preserve observable Alpha-era product behavior through a Beta-owned behavior and parity ledger; do not import Alpha history or code as part of this branch policy.
- Keep capabilities disabled until the corresponding real-runtime and device acceptance gates pass.

## Current native media foundation

The application has a typed native-media contract under `app/src/main/java/com/directorx/editor/nativeengine/`, a JNI bridge in `app/src/main/cpp/jni/native_media_bridge.cpp`, and a CMake target named `directorx_media` that produces `libdirectorx_media.so`.

The four operations below have C++ implementations, JNI declarations/exports, typed dispatcher branches and feature-facing compatibility routing:

| Operation | Source-level integration | Acceptance status |
|---|---|---|
| Reverse video/audio | C++ decode/filter/encode path | Runtime/device validation pending |
| Image-sequence encoding | Ordered frame descriptors and optional audio | Runtime/device validation pending |
| Subtitle burn-in | FFmpeg subtitles/libass path | Runtime/device validation pending |
| Loudness normalization | FFmpeg loudnorm path | Runtime/device validation pending |

**Important:** These four native capability flags remain false until the retained FFmpeg runtime tests pass. Source code, JNI symbols, filter presence or a diagnostic-stub build do not prove a working packaged operation.

Other native operations are represented in the typed contract, but the broader media engine is not yet fully native. Kotlin still coordinates portions of media dispatch/job lifecycle, Android file access and SAF staging, output publication, timeline composition/rendering, audio mixing/effects/mastering, previews, proxies and export. Media3 remains part of existing application paths. See the [C++ engine migration audit](docs/native-media/CPP-ENGINE-MIGRATION-AUDIT.md) and [four-operation tracker](docs/native-media/FOUR-MISSING-FFMPEG-OPERATIONS.md).

## Architecture

```text
Android application — Kotlin
  ├── Compose UI, ViewModels and application lifecycle
  ├── Permissions, SAF, MediaStore and Android services
  └── Typed native-media requests / progress and result handling
             |
             v
       JNI boundary
             |
             v
C++20 media adapter — libdirectorx_media.so
  ├── Typed operation validation and FFmpeg resource ownership
  ├── FFmpeg libav* API integration
  ├── Decode, filter, encode, mux and probe paths
  └── RAII cleanup and structured native results
             |
             v
Pinned FFmpeg 9.0.2 shared libraries
  ├── libavutil
  ├── libavcodec
  ├── libavformat
  ├── libswresample
  ├── libswscale
  └── libavfilter
```

This describes the current C++/JNI implementation, not the future-state architecture. The repository's `BETA_PLAN.md` also records a proposed Rust control-plane target, but Rust is **not integrated** in the current native runtime. Do not describe Beta as a completed Rust+C++ engine.

## Build and test

### Requirements

- Android Studio with a compatible Android Gradle Plugin toolchain.
- JDK 21 for the repository CI configuration.
- Android SDK Platform 37 and Build Tools 37.
- Android NDK 27.3.13750724.
- CMake 3.22.1.
- Python 3.12 for repository branding and validation scripts.
- Git.

The Gradle Wrapper is included.

### Clone and select Beta

```bash
git clone https://github.com/AssayFlux/Director-X.git
cd Director-X
git switch Beta
```

Keep all work on Beta or a feature branch created from the current Beta head. Before opening a PR, verify its base is exactly `Beta`.

### Build the QA variant

```bash
./gradlew --no-daemon :app:assembleQa
```

### Run JVM unit tests and lint

```bash
./gradlew --no-daemon :app:testQaUnitTest :app:lintQa
```

### Native runtime validation

The native media validation workflow downloads the retained FFmpeg ABI artifacts from this repository's locked source run, assembles the runtime, compiles JNI for the packaged ABIs, and runs QA tests/instrumentation.

Do not treat `:app:assembleQa` alone as proof that FFmpeg is linked: CMake can use a diagnostic-only stub for non-Release builds when the native runtime is absent. Use the native integration workflow to validate the real FFmpeg runtime.

### FFmpeg ABI build policy

`.github/workflows/ffmpeg-native-build.yml` is manual-dispatch only. ABI builds are expensive and must not be triggered automatically by normal Beta pushes, PRs, QA builds or native integration validation. Reuse the retained successful artifacts unless an explicitly approved ABI rebuild is required.

### Release bundle

The protected Beta release workflow builds a signed AAB and archives its exact matching R8 mapping file. It requires owner-managed secrets in the `directorx-production-signing-v2` GitHub Environment. Never commit keystores, signing passwords, Firebase credentials or mapping files. See [Beta security hardening](docs/SECURITY_HARDENING.md).

## CI workflows

| Workflow | Purpose | Trigger |
|---|---|---|
| `Beta — Android and Native CI` | QA compile, JVM tests, lint and Firebase backend checks | Beta push, Beta PR, manual |
| `Beta — Native media operations validation` | Reuse locked FFmpeg artifacts, compile JNI and run native tests | Relevant Beta changes, manual |
| `Beta Architecture and Branch Policy` | Enforce Beta-only PR target and change-range policy | Beta push and PR |
| `Beta — Build FFmpeg 9.0.2 for Android ABIs` | Explicit ABI build/package workflow | Manual only |
| `Beta — Signed release bundle and R8 mapping` | Signed release AAB and matching mapping archive | Relevant Beta release changes |

A workflow's existence is not evidence of a passing run. Check the exact commit SHA, job steps, artifacts and test reports before treating a gate as passed.

## Security and release discipline

- Release builds enable R8 minification and resource shrinking; keep rules are intentionally narrow.
- The release signing identity is checked by the Gradle verification task.
- Firebase client configuration compiled into the app is extractable and is not a server secret.
- Firebase App Check client setup does not by itself prove backend enforcement or server-side authorization.
- Purchase entitlement decisions and privileged authorization must remain server-authoritative.
- Retain the exact R8 mapping file paired with each published AAB.
- See [SECURITY_HARDENING.md](docs/SECURITY_HARDENING.md) for signing, App Check, mapping and runtime QA requirements.

## Documentation

| Document | Purpose |
|---|---|
| [Beta masterplan](BETA_PLAN.md) | Branch charter, target architecture and staged delivery plan |
| [Documentation and integration audit](docs/native-media/BETA-DOCUMENTATION-INTEGRATION-AUDIT.md) | Reconciliation of Beta documents, source and CI |
| [C++ engine migration audit](docs/native-media/CPP-ENGINE-MIGRATION-AUDIT.md) | Current Kotlin/C++ boundary and migration sequence |
| [Four native operations](docs/native-media/FOUR-MISSING-FFMPEG-OPERATIONS.md) | Implementation map and acceptance gates |
| [FFmpeg ABI build guide](docs/native-media/FFMPEG-LOCAL-ABI-BUILD.md) | Locked FFmpeg runtime and artifact process |
| [Security hardening](docs/SECURITY_HARDENING.md) | R8, signing, App Check and release checks |

## Current blockers — do not mark complete prematurely

1. **CI runner provisioning:** The latest Beta workflow runs failed with empty job-step lists. No build/test command was shown to have executed; resolve runner provisioning before interpreting these as source-code failures or passing validation.
2. **Native runtime acceptance:** Execute the real FFmpeg 9.0.2 instrumentation suite and verify output streams, timing, cancellation, memory bounds, repeated-run cleanup and all packaged ABIs.
3. **Kotlin orchestration:** Move media job semantics and dispatch into the native engine incrementally while keeping Android-only services in Kotlin.
4. **SAF destination support:** Some typed operations still require file-path destinations; define and test a consistent descriptor/SAF output contract.
5. **Timeline and audio migration:** Timeline render graph, transitions/effects, audio mixing/mastering, previews and export remain partly Kotlin/Media3-owned.
6. **Device matrix:** Verify ABI loading, 16 KB page compatibility, codec/device behavior, real media fixtures, memory pressure and cancellation on supported Android devices.
7. **Backend production gates:** Confirm App Check enforcement and production billing/purchase verification on the backend before production release.
8. **Future architecture decision:** Rust is a documented target proposal only. An architecture decision and incremental integration are required before claiming Rust ownership.

## Product and release status

Beta is an engineering and QA line. The presence of screens, source implementations, workflow definitions or dependency declarations does not establish production readiness. Do not claim a feature is complete until its build, runtime, device, security and product acceptance criteria are evidenced for the exact Beta commit.

---

**Director X by AssayFlux**  
*Create with control. Edit with intention. Build with evidence.*
