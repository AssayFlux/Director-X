# Gamma integration architecture and migration baseline

## Objective

Gamma is the product integration branch: preserve the Alpha-derived Director X experience, use MOLI as the central C++ job orchestration engine, and integrate upstream worker projects through explicit platform adapters. This document is a migration baseline, not a claim that the full product is integrated.

## Ownership and source of truth

| Domain | Current source of truth | Target responsibility |
|---|---|---|
| Android app and Alpha UI | `app/src/main` | `directorx/ui`, `directorx/application`, `directorx/editor` contracts |
| MOLI engine | `moli/include`, `moli/src` | Job planning/execution, events, retries, cancellation and memory admission |
| Android JNI | `app/src/main/cpp/jni` | Narrow typed bridge to MOLI and native workers |
| Native media | `app/src/main/cpp` | Typed libav* operations and safe descriptor I/O |
| Upstream projects | `moli/third_party` | Selectively built worker backends, not blanket APK dependencies |
| Model assets | model-specific source locations | Versioned, licensed and verified runtime assets |

The new directories establish boundaries only. Existing implementation is not moved or duplicated until a migration includes callers, dependency injection, tests and build changes.

## MOLI Android reality check

The current Android CMake target compiles only `moli/src/engine.cpp` and `moli/src/memory_manager.cpp`. It deliberately excludes `process_runner.cpp`, `backend_workers.cpp`, `ffmpeg_workers.cpp` and `orbit_worker.cpp`, because the upstream worker bootstrap relies on POSIX process/command adapters and is not an Android in-process worker implementation.

The JNI bridge constructs a process-lifetime `ToolRegistry` and `Engine`, reports metadata and enumerates the worker catalogue. It does not yet submit jobs, execute plans, cancel jobs or register Android workers. The registry currently has zero Android worker adapters. Catalogue entries are not proof of runtime availability.

## Upstream project policy

The 25 project directories under `moli/third_party` are a source catalogue. Presence does not mean build, link, package or runtime readiness. Each enabled worker needs a pinned revision, per-ABI build recipe, transitive dependency and license review, runtime/model requirements, resource budget, health check, capability state and acceptance tests. Developer-only dependencies stay out of production APKs unless a concrete need is approved.

FFmpeg remains a native media dependency. Keep FFmpegKitNext until every current call site has migrated to typed native operations and parity tests pass. Do not rebuild ABI artifacts automatically; retain the latest verified passing artifacts and run ABI builds only when required.

## Ordered implementation gates

1. Restore a deterministic Android build and diagnose the exact Gradle setup failure.
2. Define versioned typed JNI job request/result/event contracts, payload limits, error mapping and lifecycle.
3. Inject Android-specific memory telemetry; do not assume host `/proc` telemetry is sufficient.
4. Register a real in-process media worker behind a MOLI `Tool`, with descriptor-safe inputs and atomic outputs.
5. Expose submit, observe, cancel and result retrieval with bounded execution and safe shutdown.
6. Route one real Alpha-derived workflow through the application layer into MOLI, then expand feature by feature.
7. Enable upstream backends independently; advertise only `ready` workers after initialization and self-tests.
8. Remove FFmpegKit only after all callers migrate and operation parity is demonstrated; remove AAR, checksums, licenses and Gradle references together.
9. Qualify with unit, native, Android instrumentation, ABI, page-size, license/provenance and end-to-end tests.

## Branch and safety constraints

All implementation changes are isolated to Gamma. Alpha, Beta and MOLI are reference baselines and must not be modified. Do not report a worker, ABI, build or feature as passing without test evidence.
