# Director X model registry — index

## Canonical model locations

- **MAAM memory prediction:** `MAAM/models/GraniteTTM/` — IBM Granite TTM-R2 advisory telemetry forecaster.
- **Application model artifacts:** root `models/`, organized by feature family and model name.
- **Runtime installation:** feature-owned app-private storage under Android `Context.filesDir`; large model weights are not packaged in APK assets.
- **MAAM model tooling:** `MAAM/tools/`.

## Model artifact catalog → Android runtime integrations

The repository model catalog is a version-pinned artifact mirror. Engines download files into app-private storage on explicit user action and verify SHA-256 before activation. Root `models/` is not a runtime filesystem path and does not imply that a model is installed or enabled.

| Catalog artifact | Runtime engine | App-private destination |
|---|---|---|
| `models/Speech/WhisperTinyEn/EncoderModel.onnx`, `DecoderModel.onnx` | `WhisperEngine` — Auto Captions | `filesDir/whisper/` |
| `models/Segmentation/Sam21HieraTiny/Encoder.onnx`, `Decoder.onnx` | `TapToSegmentEngine` — Tap to Segment | `filesDir/models/sam2/` |
| `models/Matting/ModNet/ModelQuantized.onnx` | `VideoMattingEngine` — AI Background / HD matting | `filesDir/models/matting/` |
| `models/Segmentation/SelfieSegmenter/SelfieSegmenter.tflite` | `SegmentationEngine` — Remove Background | `filesDir/mediapipe/` |
| `models/StyleTransfer/Udnie/Udnie9.onnx` | `StyleTransferEngine` — Udnie style | `filesDir/models/style-transfer/` |
| `models/Upscaling/RealEsrganX4Plus/RealEsrganX4Plus128.onnx` | `UpscaleEngine` — x4 upscale | `filesDir/models/upscale/` |
| `models/Interpolation/Rife49/Rife49.onnx` | `FrameInterpolationEngine` — frame interpolation | `filesDir/models/rife/` |
| `models/Inpainting/LaMaDilated/LaMaDilated.onnx` | `InpaintingEngine` — Object Remove | `filesDir/models/inpainting/` |

Each model directory contains `Source.txt` and `Sha256Sums.txt`. Model artifact filenames use PascalCase; runtime-installed filenames remain feature-owned and may differ. Root `.gitattributes` tracks ONNX and TFLite model artifacts through Git LFS.

## Integrity and activation policy

- Engine URLs pin the immutable model snapshot commit and retain their SHA-256 and byte-size checks.
- Git LFS pointer files are not model data; the configured LFS filter and download endpoint must return the actual model bytes.
- The uploaded Whisper vocabulary was rejected: it is 963,278 bytes with SHA-256 `55db18cc55abee713d3d9228cf6473dcbfbb2297e5da26ef1717577285227c9a`; WhisperEngine expects 999,186 bytes with SHA-256 `f6bd25a65e4e63ca31360e9fb11c7e4f9a391a78385d640acd814092dd6eee4f`. The engine fetches the correct vocabulary from the matching pinned upstream revision.
- Model checksum identity does not prove tensor-contract parity, device performance, legal redistribution rights, or physical-device acceptance. LaMa and MODNet redistribution/commercial review remains a release gate.
- Keep explicit user-initiated downloads, size limits, checksum verification, cancellation handling, and inference/session contracts in force.
- A model is not enabled merely because its weights or metadata exist in the repository. Use status labels `candidate`, `exported`, `validated`, `runtime-integrated`, and `enabled`.

## MAAM: Granite TTM-R2

Granite TTM-R2 is an optional advisory predictor for MAAM. It consumes fixed-cadence byte telemetry in the declared feature order and forecasts future values. It does not allocate memory or replace live admission checks. See [MAAM model documentation](../MAAM/models/GraniteTTM/README.md) and [MAAM subsystem policy](../MAAM/README.md).
