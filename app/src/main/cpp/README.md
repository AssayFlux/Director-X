# Gamma native integration provenance

Gamma adapts the MOLI orchestration core from the MOLI branch of this repository.

## Included in the first native foundation

- `moli/engine/engine.hpp` and `moli/src/engine.cpp`: job, plan, tool, registry, planner, structured result, validation, retry, cancellation and event contracts.
- `moli/memory/memory_manager.hpp` and `moli/src/memory_manager.cpp`: memory admission and reservation primitives.
- `moli/engine/workers.hpp`: stable 15-entry worker identity catalogue.
- `third_party/nlohmann-json`: upstream JSON single-header dependency and MIT license.

The source files are adapted into Gamma's Android CMake target. Their upstream provenance is MOLI branch `1cc88ab0bced227f01e4517abcb952878f86b328`. The nlohmann/json header identifies version 3.12.0.

## Deliberately excluded

MOLI's POSIX process runner, command-backed worker adapters, Linux deployment files, CLI, Python model adapters, and non-Android packaging are not linked into the Android application. They are not Android-native worker implementations and must not be invoked as shell-based FFmpeg or AI backends.

The JNI catalogue is descriptive only. Every worker is reported unavailable until a concrete Android implementation, ABI/model assets, lifecycle and cancellation behaviour, resource limits, and device acceptance tests are complete. SAGE remains a planner role, not a media worker; GRANITE remains optional and advisory.

## Next integration gates

1. Build and load this core on all selected Android ABIs.
2. Add Android memory telemetry and bounded job lifecycle ownership.
3. Port the Beta direct-libav* runtime and typed media contracts into Gamma.
4. Implement Android descriptor-backed input/output for SAF and MediaStore.
5. Register the first in-process workers and connect typed Kotlin job submission/events.
6. Add optional upstream projects individually, with pinned revisions, license notices, ABI/model checks and runtime tests.
