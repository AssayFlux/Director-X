# Gamma — Director X integration status

**Branch:** `Gamma`  
**Purpose:** unified application integration and validation  
**Status:** integration work in progress; not a release candidate

Director X is one Android application. Alpha supplies the application experience and UI/UX baseline. AssayFlux MOLI supplies the internal orchestration-engine lineage and worker contracts. MOLI is not a second app or a parallel product tree. Gamma integration work must not modify Alpha, Beta or MOLI.

## Canonical repository responsibilities

| Responsibility | Canonical location |
|---|---|
| Android app, Compose UI/UX, navigation and platform services | `app/` |
| Portable orchestration engine | `engine/core/` |
| Host-only POSIX runtime and command adapters | `engine/host/` |
| Android JNI and native platform adapters | `app/src/main/cpp/` |
| Engine tests and package consumer | `tests/engine/` and `MAAM/native/tests/` |
| Shared brand and visual assets | `Assets/` |
| Native memory governor and admission | `MAAM/native/` |
| Android memory budgets, cache policies and trim dispatch | `MAAM/platform/android/` |
| Memory prediction model and model tooling | `MAAM/models/` and `MAAM/tools/` |
| MAAM policy and integration tests | `MAAM/tests/` |
| Upstream source snapshots | `third_party/` |
| Product and engineering documentation | `docs/` |
| Upstream licence texts | `Licences/Upstream/` |
| Per-tool notices | `Notices/Upstream/<tool>/` |
| Per-tool acknowledgements | `Acknowledgements/Upstream/<tool>/` |

Android runtime assets under `app/src/main/assets/` and Android resources under `app/src/main/res/` remain in the app module. They are not duplicates of the repository-level shared `Assets/` directory.

## Engine and Android integration status

1. The Android JNI bridge currently exposes engine diagnostics and a descriptive worker catalogue. A complete typed submit/cancel/event/progress/result lifecycle still needs to be connected to Kotlin.
2. A catalogue entry is not proof of an available Android worker. Each worker needs a concrete Android adapter, dependencies, initialization/health checks, resource policy and acceptance tests before it can be reported ready.
3. The host runtime uses POSIX process execution and command-backed adapters. These are host-only and must not be linked into the Android APK.
4. Direct FFmpeg source is vendored under `third_party/Media/Codecs/FFmpeg/`. The Android media target requires six per-ABI libav* libraries and configured headers. If they are absent, CMake selects a diagnostic-only stub.
5. Kotlin `FFmpegEngine.kt` still contains legacy FFmpegKit imports/call sites. These remain migration debt; do not claim direct JNI parity until each operation is migrated and tested.
6. Upstream projects in `third_party/` are independently licensed source mirrors. Their presence does not prove they compile, package or run on Android.

## MAAM memory safety boundary

MAAM is the single subsystem for memory telemetry, forecasting, admission/allocation policy, pressure response, reclamation and platform integration. The Granite TTM-R2 model is advisory. Live OS telemetry and deterministic admission policy remain authoritative. A missing, invalid or low-confidence prediction must never block normal operation, raise a memory budget or approve unsafe work.

MAAM owns the native memory governor, Android memory budgets and trimming policies, process-exit memory diagnostics, Granite telemetry tooling, model artifacts and focused tests. The native CMake targets and Android Gradle source sets include MAAM-owned source roots; the Kotlin package namespace remains compatible with existing app call sites.

## Preservation and build policy

- Preserve Alpha UI/UX, app identity, signing records, privacy/legal/release content and user-data compatibility.
- Preserve upstream source, model cards, checksums, notices, licences and provenance.
- Keep host worker binaries, POSIX adapters and Python deployment tooling out of Android runtime packaging.
- Do not run ABI builds automatically. Retain the latest verified passing artifacts; ABI builds remain manual.
- Do not modify Alpha, Beta or MOLI branches.
- Do not claim a build, test, device acceptance or release gate passed unless its run and artifacts were inspected.

## Remaining integration sequence

1. Complete the typed Kotlin/JNI job lifecycle: submission, cancellation, lifecycle events, progress and structured results.
2. Add concrete Android-safe worker registrations and readiness-based capability reporting.
3. Migrate FFmpeg Kotlin callers to direct JNI/Android APIs and verify operation parity.
4. Wire MAAM policies to all relevant Android media and worker admission points; verify backpressure and low-memory recovery.
5. Integrate upstream workers incrementally with pinned revisions, platform build definitions, licence review, resource limits and acceptance tests.
6. Validate Android packaging and real-device behavior.

No Android build, ABI build, emulator test, device acceptance or release approval is claimed by this status record.
