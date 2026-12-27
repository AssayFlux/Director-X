# Granite TTM-R2 memory forecasting

Granite TTM-R2 is an optional, on-device memory-pressure forecasting model used by MADAM. It is advisory only: live Android memory readings and the deterministic native MADAM admission controller remain authoritative.

## Build the model export

1. Open **Actions → Director X | Granite TTM-R2 Export** on the `Alpha` branch.
2. Select **Run workflow**. This workflow is intentionally manual-only.
3. Wait for the `Export pinned Granite checkpoint to ONNX` job to pass.
4. Download the `directorx-granite-ttm-r2-onnx-<run-id>` artifact from that run and extract it. It contains:
   - `model.onnx`
   - `model.onnx.manifest.json`

The export job verifies the pinned checkpoint SHA-256, ONNX structure, ONNX Runtime CPU execution, PyTorch parity, and the final ONNX SHA-256 before uploading the artifact. Artifacts expire after seven days; retain a verified copy if it is needed later.

## Install in Director X

1. Open **Settings → Local AI storage**.
2. Under **Granite TTM-R2 memory forecasting**, select the extracted `model.onnx`.
3. Select its matching `model.onnx.manifest.json`.
4. Tap **Verify and install model**.

The app copies both files into app-private storage and validates the model identity, feature and tensor contract, export validation flags, size limit, and ONNX SHA-256 before enabling inference. A failed installation is rejected and the optional model remains unavailable.

## Runtime policy

The adapter samples bounded, in-memory system telemetry and forecasts the three channels `total_bytes`, `available_bytes`, and `process_bytes`. It does not persist telemetry. If the model is absent, invalid, incompatible, or inference fails, MADAM continues using its existing native forecaster and deterministic resource admission. Granite forecasts must never grant worker permissions, bypass hard limits, or override live OS measurements.
