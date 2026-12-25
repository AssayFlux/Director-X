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

The JNI worker catalogue is descriptive; only workers with concrete Android adapters, required ABI/model assets, lifecycle and cancellation behaviour, resource limits and device acceptance tests may be reported ready. SAGE remains a planner role, not a media worker. GRANITE remains optional and advisory.

## Next integration gates

1. Add Android memory telemetry and bounded job lifecycle ownership.
2. Port the Beta direct-libav* runtime and typed media contracts into Gamma.
3. Implement Android descriptor-backed input/output for SAF and MediaStore.
4. Register in-process workers and connect typed Kotlin job submission/events.
5. Add optional upstream projects individually, with pinned revisions, licence notices, ABI/model checks and runtime tests.

Native ABI builds remain manual. Do not rebuild ABI artifacts automatically on ordinary commits.
