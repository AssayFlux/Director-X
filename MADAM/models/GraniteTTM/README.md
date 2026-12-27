# Granite TTM-R2 — MADAM resource forecaster

Granite TTM-R2 is an **advisory resource-telemetry forecaster**. It estimates future telemetry; it does not schedule workers, allocate memory, or replace deterministic memory admission.

- Model card: https://huggingface.co/ibm-granite/granite-timeseries-ttm-r2
- Source: https://github.com/ibm-granite/granite-tsfm
- Pinned revision: `5b53f7d55d58e6af41957533437d6a1c86c59b61`
- Expected checkpoint SHA-256: `a706726a7eb01bbcb42994b7dcb3c06ea9557898dbae8d480eb04fe8ccb89710`

The checked-in file is the pinned Safetensors source checkpoint, not a deployable ONNX graph. The manual `.github/workflows/granite-ttm-export.yml` workflow exports and validates an ONNX artifact, then publishes it as a short-retention Actions artifact; it does not commit the generated binary or put model weights into the APK.

Android MADAM has an ONNX Runtime adapter at `MADAM/platform/android/.../GraniteTtmForecaster.kt`. It accepts an owner-selected ONNX file and its manifest, verifies the pinned IBM revision, checkpoint digest, exact three-channel contract, export validation flags and ONNX SHA-256, then installs the pair in app-private storage. When installed, the app samples aggregate OS memory counters at a bounded cadence and keeps only the model-sized history window in RAM. The app startup sampler is inert when no verified model is installed. The model and manifest are intentionally excluded from APK/AAB model assets while redistribution rights remain under review.

Input order is exactly `total_bytes`, `available_bytes`, `process_bytes`; values are bytes and rows are chronological. Forecast output is advisory only. Native MADAM live telemetry and deterministic admission remain authoritative; missing model, invalid telemetry, checksum mismatch or inference failure must not block processing.

Model-weight redistribution and commercial-use rights remain under review in `Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md`. Do not bundle or automatically distribute the checkpoint or ONNX export in an APK/release until that review is resolved and target-device latency, peak-memory and forecast-error acceptance have passed.
