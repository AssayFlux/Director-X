# MAAM — Memory Allocation, Assessment & Management

MAAM is Director X's single owner for memory telemetry, resource forecasting, deterministic admission and allocation, memory-pressure response, cache trimming, diagnostics, and platform integration.

## Canonical layout

- `models/GraniteTTM/` — pinned Granite TTM-R2 checkpoint and model-specific inference contract.
- `native/include/`, `native/src/` — portable C++ memory snapshots, governor, admission controller and reservations.
- `platform/android/src/main/java/` — Android memory budgets, cache policies, trim dispatch, process-exit memory diagnostics.
- `prediction/` — model feature extraction, export, inference adapters and calibration.
- `monitoring/` — process/device telemetry and pressure signals.
- `allocation/` — deterministic budgets, admission control and reservations.
- `management/` — trimming, reclamation, cache policies and recovery.
- `tests/native/`, `tests/android/` — policy, model and integration tests.
- `docs/` — MAAM design, model cards, operational and validation records.

## Android source integration

Android sources are included in the existing app module through explicit Gradle source directories. Their Kotlin package is temporarily retained as `com.directorx.editor.engine` to preserve the established dependency-injection graph and call sites; path ownership is MAAM. This package compatibility does not create a second memory manager. New MAAM APIs should use the MAAM package boundary.

## Native integration

The portable memory governor and its public header are compiled by both the Android JNI build and the host engine build from this directory. The engine's orchestration and worker execution code remains in `engine/core/`; it consumes MAAM's memory admission API rather than owning a duplicate.

## Safety invariants

1. Live OS measurements and deterministic policy remain authoritative.
2. Missing, invalid, late, or low-confidence forecasts never prevent normal operation or approve unsafe work.
3. Forecasts cannot raise memory limits, bypass admission, or change worker permissions.
4. Models require pinned provenance, checksums, model-card/licence review, validated runtime format, and target-device tests.
5. Keep telemetry bounded and avoid collecting user content.
6. On prediction failure, fall back to conservative deterministic budgets; never fail open.

Granite TTM-R2 is advisory only. It predicts telemetry; it does not allocate memory, schedule workers, or replace deterministic admission. Model-weight redistribution rights remain subject to `../Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md`.
