# MAAM — Memory Allocation, Assessment & Management

MAAM is Director X's single owner for memory telemetry, resource forecasting, deterministic admission and allocation, memory-pressure response, cache trimming, diagnostics, and platform integration.

- **Assessment:** sample process/system memory and detect pressure.
- **Prediction:** forecast near-term demand; predictions are advisory only.
- **Allocation:** enforce deterministic budgets and admission decisions.
- **Management:** coordinate reclamation, cache trimming, limits, and recovery.
- **Integration:** expose platform-safe interfaces to the app and central engine.

## Canonical layout

- `models/GraniteTTM/` — pinned Granite TTM-R2 checkpoint and inference documentation.
- `prediction/` — model adapters, feature extraction, calibration and confidence handling.
- `monitoring/` — process/device telemetry and pressure signals.
- `allocation/` — deterministic budgets, admission control and reservations.
- `management/` — trimming, reclamation, cache policies and recovery.
- `platform/android/` — Android-specific memory APIs and lifecycle integration.
- `tests/` — policy, model, integration and device acceptance tests.
- `docs/` — MAAM design, model cards, operational and validation records.

## Existing Android implementation inventory

Gamma currently has memory-specific implementation files under `app/src/main/java/com/directorx/editor/engine/`, including:

- `AudioDecodeBudget.kt`
- `CodecInstanceBudget.kt`
- `ProcessExitRecorder.kt`
- `MemoryTrimBreadcrumbStore.kt`
- `MemoryTrimDispatcher.kt`
- `MemoryTrimPolicy.kt`
- `MemoryTrimRegistry.kt`
- `ThumbnailCachePolicy.kt`
- `ThumbnailStripPolicy.kt`

These files are still in the Android app source tree. They must be migrated into the MAAM-owned Android source package/module together with every import, dependency-injection binding, test, build source-set and call site. Do not simply move files outside Gradle's source set or break the existing engine. Mixed-purpose workers and engines should call MAAM APIs rather than be moved wholesale.

## Safety invariants

1. Live OS measurements and deterministic policy remain authoritative.
2. Missing, invalid, late, or low-confidence forecasts never prevent normal operation or approve unsafe work.
3. Forecasts cannot raise memory limits, bypass admission, or change worker permissions.
4. Models require pinned provenance, checksums, model-card/licence review, validated runtime format, and target-device tests.
5. Keep telemetry bounded and avoid collecting user content.
6. On prediction failure, fall back to conservative deterministic budgets; never fail open.

The Granite TTM-R2 checkpoint and its inference documentation are stored under `models/GraniteTTM/`. Model-weight redistribution rights remain subject to the separate review in `../Licences/Models/GraniteTTM/`.
