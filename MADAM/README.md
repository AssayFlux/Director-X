# MADAM — memory and resource governance

MADAM is Director X's subsystem for memory telemetry, deterministic admission/allocation policy, pressure response, cache trimming, diagnostics and optional advisory forecasting.

## Ownership
- `models/GraniteTTM/`: Granite TTM-R2 model and inference contract.
- `tools/`: model export, inference, telemetry sampling and contract tests.
- `native/`: portable memory snapshots, governor, admission and reservation code.
- `platform/android/`: Android memory budgets, cache policy, trim dispatch and process-exit diagnostics.
- `tests/`: native and Android policy tests.

## Safety contract
1. Live OS measurements and deterministic policy remain authoritative.
2. Forecasts are advisory; they cannot raise memory limits, approve work or bypass admission.
3. Missing/invalid forecasts fall back to conservative deterministic budgets.
4. Telemetry is bounded and must avoid user media content.
5. Model weights require exact provenance, checksums, licence review and device acceptance.
6. Resource reservations and model sessions must be released on completion, failure and cancellation.

Granite TTM-R2 is a memory/resource forecaster, not the Granite 3.3 2B SABNAM planner. Redistribution rights for its weights remain separately gated in `Licences/Models/GraniteTTM/`.

See [system architecture](../docs/SYSTEM_ARCHITECTURE.md) and [models and assets](../docs/MEDIA_MODELS_AND_ASSETS.md).
