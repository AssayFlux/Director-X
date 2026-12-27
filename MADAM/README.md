# MADAM — Memory Allocation, Diagnostics, Automation & Adaptive Management

MADAM is Director X's single owner for memory telemetry and predictive analytics, deterministic admission and allocation, memory-pressure response, cache trimming, diagnostics, and platform integration.

## Canonical layout

- `models/GraniteTTM/` — pinned Granite TTM-R2 checkpoint and inference contract.
- `tools/` — model export, inference, telemetry sampling, requirements and contract tests.
- `native/include/moli/memory/` and `native/src/` — portable C++ memory snapshot, governor, admission controller and reservations.
- `native/tests/` — native memory-governor tests.
- `platform/android/src/main/java/com/directorx/editor/engine/` — Android memory budgets, cache policies, trim dispatch and process-exit diagnostics.
- `tests/android/src/test/java/com/directorx/editor/engine/` — JVM tests for MADAM Android policies and diagnostics.

## Android source integration

Android sources are included in the existing app module through explicit Gradle source directories. Their Kotlin package is temporarily retained as `com.directorx.editor.engine` to preserve the established dependency-injection graph and call sites; path ownership is MADAM. This package compatibility does not create a second memory manager.

## Native integration

The portable memory governor and its public header are compiled by both the Android JNI build and the host engine build from this directory. The engine's orchestration and worker execution code remains in `engine/core/`; it consumes MADAM's memory admission API rather than owning a duplicate.

## Safety invariants

1. Live OS measurements and deterministic policy remain authoritative.
2. Missing, invalid, late, or low-confidence forecasts never prevent normal operation or approve unsafe work.
3. Forecasts cannot raise memory limits, bypass admission, or change worker permissions.
4. Models require pinned provenance, checksums, model-card/licence review, validated runtime format, and target-device tests.
5. Keep telemetry bounded and avoid collecting user content.
6. On prediction failure, fall back to conservative deterministic budgets; never fail open.

Granite TTM-R2 has an optional Android ONNX Runtime adapter and bounded in-memory telemetry sampler. The existing native GRANITE trend estimator remains the fallback when the TTM-R2 export is not installed or telemetry does not match its contract. Both are advisory only: neither allocates memory, schedules workers, nor replaces deterministic admission. Model-weight redistribution rights remain subject to `../Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md`; do not bundle model weights in releases until approved.
