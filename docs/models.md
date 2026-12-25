# Director X model registry

The canonical repository-side model catalogue is `Models/`. It stores version-pinned artifacts and provenance; it is **not** an Android assets directory. Runtime engines download models into feature-owned app-private storage and verify SHA-256 before inference. Do not package these weights in the APK or copy them into `app/src/main/assets` or `res/raw`.

## Canonical model locations

The canonical repository-side location for each model family is the model catalogue directory below. MAAM-owned Granite TTM-R2 remains at `MAAM/models/GraniteTTM/`; it is a separate advisory telemetry model and is not an editor effect model.

## Catalogue layout

| Model | Catalogue directory | Runtime engine | App-private runtime destination |
|---|---|---|---|
| Whisper tiny.en | `Models/Speech/WhisperTinyEn/` | `WhisperEngine` | `filesDir/whisper/` |
| SAM 2.1 Hiera Tiny | `Models/Segmentation/Sam21HieraTiny/` | `TapToSegmentEngine` | `filesDir/models/sam2/` |
| MediaPipe Selfie Segmenter | `Models/Segmentation/SelfieSegmenter/` | `SegmentationEngine` | `filesDir/mediapipe/` |
| MODNet | `Models/Matting/ModNet/` | `VideoMattingEngine` | `filesDir/models/matting/` |
| Udnie | `Models/StyleTransfer/Udnie/` | `StyleTransferEngine` | `filesDir/models/style-transfer/` |
| Real-ESRGAN x4plus | `Models/Upscaling/RealEsrganX4Plus/` | `UpscaleEngine` | `filesDir/models/upscale/` |
| RIFE 4.9 | `Models/Interpolation/Rife49/` | `FrameInterpolationEngine` | `filesDir/models/rife/` |
| LaMa-Dilated | `Models/Inpainting/LamaDilated/` | `InpaintingEngine` | `filesDir/models/inpainting/` |

Each model directory contains `Source.txt` and `Sha256Sums.txt`. Model files use PascalCase names while retaining their original `.onnx` or `.tflite` format. The runtime engine may intentionally save a downloaded file under a different feature-local filename; that does not change the catalogue artifact name.

## Runtime download and integrity policy

- Engines download from the model owner's pinned upstream revision (or immutable source URL), not from GitHub's raw view of this repository's LFS files.
- GitHub raw URLs for Git LFS-backed files return pointer text unless the LFS media endpoint is explicitly used. The application must never treat an LFS pointer as model bytes.
- Every download is checked against its expected SHA-256 and size limits before the model can be activated.
- Keep explicit user download flows, cancellation, app-private storage, cleanup and existing ONNX/TFLite session contracts.
- A catalogue copy is for provenance and review; its presence does not automatically install a model on a device.

## Whisper vocabulary exception

The uploaded `vocab.json` was excluded because it does not match the vocabulary pinned for the encoder/decoder revision. `WhisperEngine` downloads the vocabulary from the matching pinned Hugging Face revision and verifies its expected SHA-256 before activation. Do not restore the mismatched upload.

## Model activation record

A model catalogue entry is a candidate until its activation record contains all of the following evidence: immutable revision, SHA-256, Model-weight licence, Input/output tensor contract, target-device compatibility, and capability gate. Catalogue presence is not evidence that a model is bundled and does not establish that the model is installed, runtime-integrated, or enabled.

## Separate MAAM model

Granite TTM-R2 remains owned by MAAM under `MAAM/models/GraniteTTM/`. It is an advisory telemetry forecaster, not an editor effect model, and must not be wired into editor worker admission or effect execution.

## Release gates

A checksum match proves byte identity only. Before enabling or claiming production acceptance, each model still requires:
1. Model-weight licence and redistribution/commercial-use review, separate from source-code licensing.
2. Input/output tensor-contract and preprocessing/postprocessing parity tests.
3. ONNX/TFLite provider and ABI compatibility on supported Android devices.
4. Peak-memory, latency, cancellation, low-memory and corruption-recovery tests.
5. Physical-device acceptance and model-specific notices/attributions.

MODNet and LaMa retain outstanding redistribution/commercial review gates. Do not label any model device-validated or release-enabled without recorded evidence.
