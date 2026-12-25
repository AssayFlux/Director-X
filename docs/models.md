# Director X model registry — index

This page is an index and activation policy, not evidence that a model is bundled, licensed for redistribution, or validated on a target device.

## Canonical model locations

- **Memory prediction:** `MAAM/models/GraniteTTM/` — IBM Granite TTM-R2 advisory telemetry forecaster.
- **Other application models:** use app-private runtime storage or an explicitly documented feature-owned location with its own model card and licence record; do not use `Assets/Models/` for MAAM or general-purpose model storage.
- **Android-delivered runtime models:** app-private runtime storage or an explicitly documented Android asset location; do not confuse downloaded runtime files with source-controlled shared assets.
- **Model staging:** `X/` — uploaded model artifacts and their routing map. See [X/MODEL-MAP.md](../X/MODEL-MAP.md). The application does not load from this repository folder; each owning engine downloads its pinned upstream artifact into app-private storage.
- **MAAM model tooling:** `MAAM/tools/` — export, inference, telemetry sampling and contract tests.

## Uploaded X artifacts and Android runtime owners

The uploaded X artifacts are routed to existing feature-owned downloaders and inference engines:

| Staged artifact | Runtime owner | App-private runtime location |
|---|---|---|
| Whisper `encoder_model.onnx`, `decoder_model.onnx`, `vocab.json` | `WhisperEngine` | `filesDir/whisper/` |
| `selfie_segmenter.tflite` | `SegmentationEngine` | `filesDir/mediapipe/` |
| MODNet `model_quantized.onnx` | `VideoMattingEngine` | `filesDir/models/matting/modnet-portrait-quantized.onnx` |
| Udnie `udnie-9.onnx` | `StyleTransferEngine` | `filesDir/models/style-transfer/` |
| Real-ESRGAN `real-esrgan-x4plus-128.onnx` | `UpscaleEngine` | `filesDir/models/upscale/` |
| RIFE `rife49.onnx` | `FrameInterpolationEngine` | `filesDir/models/rife/` |
| LaMa `LaMa-Dilated.onnx` | `InpaintingEngine` | `filesDir/models/inpainting/lama_dilated.onnx` |
| SAM 2.1 `encoder.onnx`, `decoder.onnx` | `TapToSegmentEngine` | `filesDir/models/sam2/` |

The owning engines already pin immutable upstream source revisions and SHA-256 checksums. They verify model bytes before inference. Staging files are not copied into the APK; this avoids shipping hundreds of MiB of opt-in model weights in every app install. The complete file/hash/source routing is in [X/MODEL-MAP.md](../X/MODEL-MAP.md).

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

A checkpoint, ONNX export, model card, CI workflow or catalogue entry alone does not establish that a model is installed, usable, safe under memory pressure, or enabled in the Android app. Keep status labels explicit: `candidate`, `exported`, `validated`, `runtime-integrated`, and `enabled`. Advance a model only with evidence for the corresponding gate.
