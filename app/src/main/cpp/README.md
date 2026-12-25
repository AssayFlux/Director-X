# Gamma native integration provenance

Gamma uses one shared MOLI engine core for both host and Android targets.

## Shared source of truth

- `native/moli-core/include/moli/engine/engine.hpp`: job, plan, tool, registry, planner, structured result, validation, retry, cancellation and event contracts.
- `native/moli-core/include/moli/memory/memory_manager.hpp`: memory admission and reservation primitives.
- `native/moli-core/include/moli/engine/workers.hpp`: stable 15-entry worker identity catalogue.
- `native/moli-core/src/engine.cpp` and `native/moli-core/src/memory_manager.cpp`: portable C++20 implementations compiled by both host and Android CMake targets.
- `third_party/Core/Serialization/nlohmann-json/single_include`: the canonical upstream JSON header and its licence notice.

## Platform separation

- `native/moli-host/` adds POSIX process execution, host FFmpeg/ORBIT command adapters and host packaging. It is not linked into the Android APK.
- `app/src/main/cpp/jni/` contains the Android JNI bridge and Android-specific native integrations.
- Android workers must use in-process APIs, SAF/MediaStore descriptors, bounded payloads and lifecycle-aware cancellation. They must not shell out to host commands.

The shared core's upstream provenance is MOLI branch `1cc88ab0bced227f01e4517abcb952878f86b328`. The nlohmann/json header identifies version 3.12.0.

## Current integration status

The JNI worker catalogue is descriptive; only workers with concrete Android adapters, required ABI/model assets, lifecycle and cancellation behaviour, resource limits and device acceptance tests may be reported ready. The Kotlin-to-JNI MOLI job API executes plans through the shared Engine and supports cooperative cancellation. LENS is the first concrete Android adapter and is registered only when the pinned direct FFmpeg runtime is linked; it probes staged app-private media paths. SAGE remains a planner role, not a media worker. GRANITE remains optional and advisory.

The application-facing `FFmpegEngine` has been migrated away from FFmpegKit command execution to typed direct JNI operations for the native functions currently implemented in Gamma. Those operations are still invoked through `NativeMediaBridge`; they are not yet all submitted as MOLI jobs. Therefore, direct JNI availability must not be confused with MOLI worker availability, and the descriptive 15-entry catalogue must not be treated as 15 implemented Android workers.

## Next integration gates

1. Route the typed native media operations through concrete registered MOLI Android workers so editor jobs use the shared MOLI planner, registry, resource admission, cancellation and result contracts rather than bypassing the engine.
2. Extend Android-safe worker adapters beyond LENS (including the supported FORGE, WAVE and CHROMA operations), with per-worker schemas, bounded inputs/outputs and acceptance tests.
3. Complete descriptor-backed SAF/MediaStore input and atomic output staging for MOLI-managed worker jobs; preserve descriptor lifetime through native execution.
4. Add progress/event delivery, persistent job lifecycle ownership and bounded Android memory telemetry.
5. Run device-level tests for cancellation, resource limits, malformed media, output integrity and all enabled filters across supported ABIs.
6. Add optional upstream projects individually, with pinned revisions, licence notices, ABI/model checks and runtime tests.

Native ABI builds remain manual. Do not rebuild ABI artifacts automatically on ordinary commits. A worker must remain unavailable until its required runtime assets and device acceptance tests pass.

Native ABI builds remain manual. Do not rebuild ABI artifacts automatically on ordinary commits.
