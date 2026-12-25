# Director X shared orchestration core

This directory is the single source of truth for the portable orchestration engine and memory manager.

- `include/moli/engine/`: job, plan, tool registry, event and worker-catalogue contracts.
- `include/moli/memory/`: memory telemetry, admission and queue contracts.
- `src/engine.cpp`: shared C++20 orchestration implementation.
- `src/memory_manager.cpp`: shared memory admission implementation with Linux and Android telemetry branches.

Both `engine/host` and the Android app's `app/src/main/cpp/CMakeLists.txt` compile these same sources. Host-only POSIX process runners and command-backed workers remain in `engine/host`; Android-specific adapters remain in the app's JNI/native integration layer.

Upstream dependencies are centralized at repository-root `third_party/`. The shared core consumes the pinned nlohmann-json headers from `third_party/Core/Serialization/nlohmann-json/single_include`.
