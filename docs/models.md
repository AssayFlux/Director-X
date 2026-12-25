# Director X model registry

This page is the canonical index for application model artifacts in the Gamma branch. The repository catalogue is **not** an Android assets directory: large model weights are not packaged into the APK. Runtime engines download accepted artifacts into feature-owned app-private storage and verify SHA-256 before activation.

## Canonical locations

- **Application model artifact catalogue:** `Models/<Capability>/<ModelName>/`.
- **Temporary upload staging:** `X/` — documentation and handoff only; no accepted model weights remain here.
- **Android runtime installation:** feature-owned app-private storage under `Context.filesDir`.
- **MAAM memory prediction:** `MAAM/models/GraniteTTM/` — separate IBM Granite TTM-R2 advisory forecaster. It is not part of the application model catalogue.
- **MAAM model tooling:** `MAAM/tools/`.

See [the model catalogue README](../Models/README.md) and [the X handoff map](../X/INTEGRATION_MAP.md).

## Model catalogue → runtime integrations

The eight model packages below are stored in the repository catalogue using PascalCase directory and artifact names. Runtime filenames are deliberately retained where required by existing engine contracts; catalogue names and app-private runtime names do not need to be identical.

| Catalogue artifact | Runtime engine / capability | App-private destination |
|---|---|---|
| `Models/Speech/WhisperTinyEn/WhisperEncoder.onnx`, `WhisperDecoder.onnx` | `WhisperEngine` — Auto Captions | `filesDir/whisper/` |
| `Models/Segmentation/Sam21HieraTiny/Sam2Encoder.onnx`, `Sam2Decoder.onnx` | `TapToSegmentEngine` — tap-to-segment | `filesDir/models/sam2/` |
| `Models/Segmentation/SelfieSegmenter/SelfieSegmenter.tflite` | `SegmentationEngine` — Remove Background | `filesDir/mediapipe/` |
| `Models/Matting/ModNet/ModNetQuantized.onnx` | `VideoMattingEngine` — portrait matting / AI Background | `filesDir/models/matting/` |
| `Models/StyleTransfer/Udnie/Udnie9.onnx` | `StyleTransferEngine` — Udnie style transfer | `filesDir/models/style-transfer/` |
| `Models/Upscaling/RealEsrganX4Plus/RealEsrganX4Plus128.onnx` | `UpscaleEngine` — x4 upscale | `filesDir/models/upscale/` |
| `Models/Interpolation/Rife49/Rife49.onnx` | `FrameInterpolationEngine` — frame interpolation | `filesDir/models/rife/` |
| `Models/Inpainting/LamaDilated/LamaDilated.onnx` | `InpaintingEngine` — object removal | `filesDir/models/inpainting/` |

Each model directory contains `Source.txt` and `Sha256Sums.txt`. The catalogue's `Models/.gitattributes` applies Git LFS to supported model-weight extensions. A Git LFS pointer is not model data; consumers must receive the actual object bytes.

## Integrity, downloads and activation

- Runtime engines retain their explicit download flow, pinned SHA-256 values, byte-size bounds, cancellation behavior and inference/session contracts.
- Engine artifact URLs reference the immutable model snapshot commit `9a23c7e7f914516295d05f695714e4c9eaa8f55c`; do not silently replace these with branch-relative URLs.
- Downloaded artifacts are installed under app-private storage only after integrity checks. Do not copy these large weights into `app/src/main/assets` or `res/raw`.
- The uploaded Whisper `vocab.json` was excluded because it does not match the engine's pinned vocabulary. `WhisperEngine` fetches the correct vocabulary from its pinned upstream revision and verifies its SHA-256 independently.
- Granite TTM-R2 remains under `MAAM/models/GraniteTTM/`; it is a MAAM advisory telemetry forecaster, not an editor effect or worker-admission authority.

A matching checksum proves byte identity with the pinned artifact. It does **not** prove tensor-contract parity, device performance, legal redistribution rights, or physical-device acceptance. MODNet and LaMa model-weight redistribution/commercial-use reviews remain release gates.

## Model activation record

Before enabling any model, record:

1. Upstream owner, source URL, immutable revision and model-card reference.
2. Exact artifact filenames, byte sizes and SHA-256 values verified against downloaded bytes.
3. Model-weight licence and redistribution/commercial-use review, separate from the source-code licence.
4. Input/output tensor contract, preprocessing/postprocessing and reference-output parity tests.
5. Runtime provider and ABI requirements, target-device compatibility, latency and peak-memory measurements.
6. Cancellation, low-memory behavior, corruption recovery and deletion behavior.
7. A capability gate that remains disabled until required evidence is accepted.

Use explicit lifecycle labels: `candidate`, `exported`, `validated`, `runtime-integrated` and `enabled`. A file's presence in this catalogue does not by itself mean that it is installed, validated or enabled.
