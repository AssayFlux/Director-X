# Gamma — Director X integration status

**Branch:** `Gamma`  
**Purpose:** unified application integration and testing workspace  
**Status:** integration work in progress — not a release candidate

Gamma is one Director X Android application. It combines Alpha's application experience and UI/UX with the AssayFlux MOLI orchestration engine as an internal subsystem. MOLI is not a second app or a parallel product tree. Alpha, Beta and MOLI remain the separate authoritative working branches and must not be modified by Gamma integration work.

## Canonical repository layout

- Android application, Compose UI/UX, navigation, branding and platform services: `app/`.
- Portable orchestration engine and memory manager: `engine/core/`.
- Host-only POSIX runtime and command-backed workers: `engine/host/`.
- Android JNI and native platform adapters: `app/src/main/cpp/jni/` and `app/src/main/cpp/core/`.
- Engine host tests and package consumer: `tests/engine/`.
- Engine development and model tools: `tools/engine/`.
- Host-only deployment configuration: `deploy/engine/`.
- First-party visual and model assets: `Assets/Branding/` and `Assets/Models/`.
- Mirrored upstream source trees: `third_party/`; vendor licence texts: `Licences/Upstream/`.
- Product and engineering documentation: `docs/architecture/`, `docs/integrations/`, `docs/development/`, `docs/security/`, and the existing product/release documents.

The 25 upstream projects remain independent vendor source trees. Their presence does not mean they are all built, packaged, registered, or ready as Android workers.

## Current Android integration boundaries

1. The Android JNI bridge currently exposes engine diagnostics and a descriptive worker catalogue. A complete typed job submit/cancel/event/progress/result lifecycle still needs to be connected to Kotlin.
2. The Android worker registry does not yet establish that all catalogue entries have concrete Android adapters. A worker must not be reported ready until its adapter, dependencies, initialization, health checks and acceptance tests pass.
3. The host runtime uses POSIX process execution and command-backed adapters. These are host-only and must not be linked into the Android APK.
4. The direct upstream FFmpeg source is vendored under `third_party/Media/Codecs/FFmpeg/`. The Android media JNI target requires six per-ABI libav* libraries and configured headers. Without them, CMake selects a diagnostic-only stub.
5. Kotlin `FFmpegEngine.kt` still contains FFmpegKit imports/call sites. These are migration debt; retain the application functionality while replacing each operation with direct JNI or Android platform APIs and MOLI worker lifecycle integration.
6. RIFE, SAM2, Real-ESRGAN, Whisper and other upstream projects require their own adapters and runtime checks. FFmpeg does not supply those workers.

## Preservation and build policy

- Preserve Alpha's UI/UX, app identity, certificates, signing records, privacy/legal/release documents and user-data compatibility.
- Preserve upstream source, nested notices, licences, model cards and asset provenance.
- Do not treat host worker binaries or Python adapters as Android runtime components.
- Do not run ABI builds automatically. Retain the latest verified passing artifacts; ABI builds remain manual.
- Do not modify Alpha, Beta or MOLI branches.

## Remaining integration sequence

1. Finish the typed Kotlin/JNI job lifecycle: submission, cancellation, lifecycle events, progress and structured results.
2. Add concrete Android-safe worker registrations and capability reporting based on actual runtime readiness.
3. Migrate FFmpeg Kotlin callers to direct JNI/Android APIs and verify operation parity before removing the remaining wrapper references.
4. Integrate upstream workers incrementally with pinned revisions, per-platform build definitions, notices, resource limits and acceptance tests.
5. Validate Android packaging and device behavior after the integration layer is complete.

No Android build, ABI build, emulator test, device acceptance or release approval is claimed by this status record.
