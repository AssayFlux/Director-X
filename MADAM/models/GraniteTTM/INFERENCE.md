# Granite TTM-R2 inference contract

The exact feature order is `total_bytes`, `available_bytes`, `process_bytes`; values are finite byte counts and rows are chronological, oldest first. The exported manifest must repeat these names in this order. Reject reordered or differently named inputs.

The UTF-8 JSON request must contain exactly the context rows declared by the validated export manifest. Each row has three finite numeric values. Never infer context length or forecast horizon from abbreviated examples.

The inference utility is maintained at `MADAM/tools/granite_infer.py`. Validate checksum, manifest, tensor names/dimensions, feature order, request size, finite float32 values, and output shape. If validation or inference fails, return an unavailable forecast and continue deterministic memory management.

Sample at fixed cadence; validate forecast quality, latency, and peak resident memory on target devices. Keep telemetry bounded. Never use forecasts to increase limits, approve work, change worker permissions, or bypass live admission checks.
