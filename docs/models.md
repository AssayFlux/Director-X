# Director X model registry — index

Uploaded model mapping: [X staging assets → Android runtime engines](model-assets-integration.md).

This page replaces the historical Beta/Alpha model inventory. It is an index and activation policy, not evidence that a model is bundled, licensed for redistribution, or validated on a target device.

## Canonical model locations

- **Memory prediction:** `MAAM/models/GraniteTTM/` — IBM Granite TTM-R2 advisory telemetry forecaster.
- **Other application models:** use app-private runtime storage or an explicitly documented feature-owned location with its own model card and licence record; do not use `Assets/Models/` for MAAM or general-purpose model storage.
- **Android-delivered runtime models:** app-private runtime storage or an explicitly documented Android asset location; do not confuse downloaded runtime files with source-controlled shared assets.
- **MAAM model tooling:** `MAAM/tools/` — export, inference, telemetry sampling and contract tests.

## Model activation record

Every model considered for distribution or runtime activation must have:
1. Upstream owner, source URL, immutable revision and model-card reference.
2. Exact artifact filenames, sizes and SHA-256 checksums verified against downloaded bytes.
3. Model-weight licence and redistribution/commercial-use review, separate from the source-code licence.
4. Input/output tensor contract, preprocessing/postprocessing and reference-output parity tests.
5. Runtime/provider and ABI requirements, target-device compatibility, latency and peak-memory measurements.
6. Cancellation, low-memory behavior, corruption recovery and deletion behavior.
7. A capability gate that remains disabled until all required evidence is accepted.
8. Per-model notice and acknowledgement records where required, indexed from the root legal-material directories.

## MAAM: Granite TTM-R2

Granite TTM-R2 is an optional advisory predictor for MAAM. It consumes fixed-cadence byte telemetry in the declared feature order and forecasts future values. It does not allocate memory or replace live admission checks. See [MAAM model documentation](../MAAM/models/GraniteTTM/README.md) and [MAAM subsystem policy](../MAAM/README.md).

## Important distinction

A checkpoint, ONNX export, model card, CI workflow or catalogue entry alone does not establish that the model is installed, usable, safe under memory pressure, or enabled in the Android app. Keep status labels explicit: `candidate`, `exported`, `validated`, `runtime-integrated`, and `enabled`. Advance a model only with evidence for the corresponding gate.
