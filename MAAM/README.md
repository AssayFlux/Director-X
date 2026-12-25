# MAAM — Memory Allocation, Assessment & Management

MAAM is Director X's unified memory subsystem: memory telemetry, resource forecasting, deterministic admission and allocation, memory-pressure response, cache trimming, diagnostics, and platform integration.

- **Assessment:** sample process/system memory and detect pressure.
- **Prediction:** forecast near-term demand; predictions are advisory only.
- **Allocation:** enforce deterministic budgets and admission decisions.
- **Management:** coordinate reclamation, cache trimming, limits, and recovery.
- **Integration:** expose platform-safe interfaces to the app and central engine.

## Safety invariants

1. Live OS measurements and deterministic policy remain authoritative.
2. Missing, invalid, late, or low-confidence forecasts never prevent normal operation or approve unsafe work.
3. Forecasts cannot raise memory limits, bypass admission, or change worker permissions.
4. Models require pinned provenance, checksums, model-card/licence review, validated runtime format, and target-device tests.
5. Keep telemetry bounded and avoid collecting user content.

The Granite TTM-R2 checkpoint and documentation are consolidated here. Existing engine and Android memory-management source is still being audited for safe relocation; its current source locations remain authoritative until code, package, build, and test references are migrated together.
