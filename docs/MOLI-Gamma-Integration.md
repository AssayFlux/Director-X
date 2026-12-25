# MOLI integration into Director X Gamma

Gamma is the integration/testing branch. Alpha, Beta and MOLI remain the authoritative working source branches; this branch is being reorganized to host Alpha's application experience and MOLI's engine/upstream toolchain.

## Repository layout

- Alpha application, Compose UI/UX, navigation, branding, signing certificates and important release/privacy documents remain in the Android app and root documentation.
- Shared MOLI orchestration contracts and memory management live in `native/moli-core`.
- Android JNI entry points live in `app/src/main/cpp/jni`; Android CMake builds the shared MOLI core and the Android-specific media bridge.
- Host-only process execution and command adapters live in `native/moli-host`; host tests live in `tests/moli`.
- MOLI upstream projects live once under `third_party/`; application/model assets live under `Assets/MOLI/`; notices are retained under `LICENSES/MOLI/`.
- MOLI workflows, scripts, deployment configuration and documentation remain in their respective root locations.

## Current integration boundary

- The Android MOLI JNI bridge currently exposes engine diagnostics and a descriptive worker catalogue. It does not yet expose typed job submission, cancellation, progress/events or results to Kotlin, and it has no concrete Android worker registrations.
- The Android media JNI bridge contains direct libav* operation implementations, but the configured per-ABI FFmpeg shared libraries and matching generated headers are not present in the current Gamma tree. CMake therefore selects the diagnostic-only media stub.
- The Kotlin media layer still contains FFmpegKit imports/call sites. The FFmpegKit AAR dependency, Gradle checksum/provenance wiring, FFmpegKit capability entry, source-offer resource and FFmpegKit-specific build scripts/workflow have been removed from Gamma. Those Kotlin call sites are migration debt, not proof of a working direct-native path.
- RIFE is a separate upstream tool and must be integrated as its own worker/runtime; it is not supplied by FFmpeg.
- Upstream source presence does not mean a tool is built for Android, packaged, registered or available.

## Next integration work

1. Connect Kotlin to MOLI through typed job submission, cancellation, events/progress and structured results.
2. Register Android-safe in-process workers only after their native/model dependencies and lifecycle contracts exist.
3. Promote direct FFmpeg only after ABI libraries, generated headers, provenance, licensing profile and operation parity are verified.
4. Migrate the Kotlin media call sites away from FFmpegKit to the direct native API and MOLI workers.
5. Keep each worker unavailable until initialization, resource limits, cancellation, error mapping and acceptance tests pass.

This document describes source layout and known integration gaps; it does not claim a successful Android build, device test or worker acceptance.
