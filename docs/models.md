# Director X model registry — index

Uploaded model mapping: [Models catalogue → Android runtime engines](model-assets-integration.md).

This page replaces the historical Beta/Alpha model inventory. It is an index and activation policy, not evidence that a model is bundled, licensed for redistribution, or validated on a target device.

## Canonical model locations

- **Memory prediction:** `MAAM/models/GraniteTTM/` — IBM Granite TTM-R2 advisory telemetry forecaster.
- **Other application models:** use app-private runtime storage or an explicitly documented feature-owned location with its own model card and licence record; do not use `Assets/Models/` for MAAM or general-purpose model storage.
- **Android-delivered runtime models:** app-private runtime storage or an explicitly documented Android asset location; do not confuse downloaded runtime files with source-controlled shared assets.
- **MAAM model tooling:** `MAAM/tools/` — export, inference, telemetry sampling and contract tests.

## Uploaded Models catalogue artifacts → Android runtime integrations

The files uploaded under `Models/` are source handoff artifacts, not APK assets. The Android engines below already own download, checksum verification, app-private installation and inference. The canonical runtime destinations are under `Context.filesDir`; do not copy these large files into `app/src/main/assets` or `res/raw`, which would inflate every APK and bypass the download manager's integrity and storage controls.

| Staged artifact | Runtime integration | App-private destination | Verification |
| --- | --- | --- | --- |
| `encoder_model.onnx`, `decoder_model.onnx`, `vocab.json` | `whisper/WhisperEngine.kt` — Auto Captions | `filesDir/whisper/` | Encoder and decoder staged SHA-256 values match the engine pins. The engine also pins and verifies the vocabulary checksum before activation. |
| `selfie_segmenter.tflite` | `segmentation/SegmentationEngine.kt` — Remove Background | `filesDir/mediapipe/selfie_segmenter.tflite` | Staged SHA-256 matches the engine pin. |
| `model_quantized.onnx` | `VideoMattingEngine.kt` — MODNet portrait matting / AI Background | `filesDir/models/matting/modnet-portrait-quantized.onnx` | Staged SHA-256 matches `TARGET_MODEL_SHA256`. |
| `udnie-9.onnx` | `StyleTransferEngine.kt` — Udnie style | `filesDir/models/style-transfer/udnie-9.onnx` | Staged SHA-256 matches the engine pin. |
| `real-esrgan-x4plus-128.onnx` | `UpscaleEngine.kt` — x4 upscale | `filesDir/models/upscale/real-esrgan-x4plus-128.onnx` | Staged SHA-256 matches the engine pin. |
| `rife49.onnx` | `FrameInterpolationEngine.kt` — frame interpolation | `filesDir/models/rife/rife49.onnx` | Staged SHA-256 matches the engine pin. |
| `LaMa-Dilated.onnx` | `InpaintingEngine.kt` — Object Remove | `filesDir/models/inpainting/lama_dilated.onnx` | Staged SHA-256 and byte size match the engine pin. |
| `encoder.onnx`, `decoder.onnx` | `TapToSegmentEngine.kt` — SAM 2.1 tap-to-segment | `filesDir/models/sam2/` | Both staged SHA-256 values and byte sizes match the engine pins. |

### Runtime behavior and staging policy

- These engines fetch their pinned upstream artifacts through `ModelDownloadManager`, verify SHA-256 before activation, and keep model files in app-private storage. The staged copies are useful for review and provenance; they are not automatically installed on a device merely because they exist in the Git repository.
- The matching staged checksums for the binary models were compared with the corresponding engine constants. Whisper's vocabulary is validated by `WhisperEngine` at download/install time; retain that checksum gate.
- Do not replace pinned upstream URLs with GitHub raw/LFS URLs without an explicit, tested distribution decision. Git LFS pointer text is not model data, and repository hosting is not a substitute for the engine's verified download flow.
- `Models/` does not contain a Granite TTM-R2 checkpoint. Granite remains a separate MAAM advisory forecaster and must not be wired into an editor effect or worker admission decision.
- A model's checksum match establishes byte identity with the pinned artifact, not tensor-contract parity, device performance, licensing approval for redistribution, or physical-device acceptance. Those remain separate release gates.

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


## Gamma model artifact mirror

The model files uploaded for Gamma are organized under `Models/<category>/<ModelName>/`. The Android application does not package these weights into the APK: each engine downloads the model into its feature-owned app-private directory and verifies the pinned SHA-256 before inference. Engine URLs point to the immutable artifact commit `5399ea35dee230faa409481b08dc5614fabf80c4`.

| Artifact directory | Runtime engine | App-private runtime destination |
|---|---|---|
| `Models/whisper-tiny-en/` | `WhisperEngine` | `filesDir/whisper/` |
| `Models/sam2.1-hiera-tiny/` | `TapToSegmentEngine` | `filesDir/models/sam2/` |
| `Models/modnet/` | `VideoMattingEngine` | `filesDir/models/matting/` |
| `Models/selfie-segmenter/` | `SegmentationEngine` | `filesDir/mediapipe/` |
| `Models/udnie/` | `StyleTransferEngine` | `filesDir/models/style-transfer/` |
| `Models/real-esrgan-x4plus/` | `UpscaleEngine` | `filesDir/models/upscale/` |
| `Models/rife-4.9/` | `FrameInterpolationEngine` | `filesDir/models/rife/` |
| `Models/lama-dilated/` | `InpaintingEngine` | `filesDir/models/inpainting/` |

Each artifact directory contains its upstream source/revision and SHA-256 manifest. Existing per-engine checksums, minimum/maximum byte limits, ONNX/TFLite session contracts, and user-initiated download gates remain in force. The uploaded Whisper vocabulary was rejected: it is 963,278 bytes with SHA-256 55db18cc55abee713d3d9228cf6473dcbfbb2297e5da26ef1717577285227c9a, while WhisperEngine requires 999,186 bytes with SHA-256 f6bd25a65e4e63ca31360e9fb11c7e4f9a391a78385d640acd814092dd6eee4f. The engine therefore fetches vocab.json from the matching pinned upstream revision; only the encoder and decoder are mirrored. Model-file presence does not waive physical-device acceptance or model-weight licensing review; LaMa and MODNet have outstanding redistribution/commercial review gates.
