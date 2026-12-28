# Director X model registry

The canonical repository-side model catalogue is `Models/`. It stores version-pinned artifacts and provenance. Director X supports two offline delivery modes: selected model assets embedded in the Play application package, and a separately transferred, checksum-verified offline model pack for complete sideload provisioning. The app must never require an upstream model host for a feature advertised as offline-ready. The exact release packaging contract and remaining implementation gates are documented in [offline-model-pack.md](offline-model-pack.md).

Do not infer that a catalogue entry is installed or integrated. Catalogue presence does not establish that the model is installed or enabled. Only verified runtime assets with an activation record, a matching tensor contract, a cleared model-weight licence, and device acceptance may be marked ready. Existing explicit HTTP download flows are optional online conveniences only; they are not the provisioning path for the complete offline pack.

## Canonical model locations

The canonical repository-side location for each model family is the model catalogue directory below. MADAM-owned Granite TTM-R2 remains at `MADAM/models/GraniteTTM/`; it is a separate advisory telemetry model and is not an editor effect model.

## Catalogue layout

| Model | Catalogue directory | Runtime engine | App-private runtime destination |
|---|---|---|---|
| Whisper tiny multilingual | `Models/Speech/WhisperTinyMultilingual/` | `WhisperEngine` | `filesDir/whisper-multilingual/` |
| SAM 2.1 Hiera Tiny | `Models/Segmentation/Sam21HieraTiny/` | `TapToSegmentEngine` | `filesDir/models/sam2/` |
| MediaPipe Selfie Segmenter | `Models/Segmentation/SelfieSegmenter/` | `SegmentationEngine` | `filesDir/mediapipe/` |
| MODNet | `Models/Matting/ModNet/` | `VideoMattingEngine` | `filesDir/models/matting/` |
| Udnie | `Models/StyleTransfer/Udnie/` | `StyleTransferEngine` | `filesDir/models/style-transfer/` |
| Real-ESRGAN x4plus | `Models/Upscaling/RealEsrganX4Plus/` | `UpscaleEngine` | `filesDir/models/upscale/` |
| RIFE 4.9 | `Models/Interpolation/Rife49/` | `FrameInterpolationEngine` | `filesDir/models/rife/` |
| LaMa-Dilated | `Models/Inpainting/LamaDilated/` | `InpaintingEngine` | `filesDir/models/inpainting/` |

Each model directory contains `Source.txt` and `Sha256Sums.txt`. Model files use PascalCase names while retaining their original `.onnx` or `.tflite` format. The runtime engine may intentionally save a downloaded file under a different feature-local filename; that does not change the catalogue artifact name.

## Runtime integrity policy

- Every model payload must be pinned to an immutable revision and checked against expected SHA-256 and size limits before activation.
- GitHub raw URLs for Git LFS-backed files return pointer text unless the LFS media endpoint is explicitly used. The application must never treat an LFS pointer as model bytes.
- A catalogue copy is for provenance and review; its presence does not automatically install a model on a device.
- Local offline-pack import must use the hardened, transactional contract in `docs/offline-model-pack.md`. Do not silently fall back to HTTP when a local pack is missing or invalid.

## Whisper tokenizer delivery

The multilingual encoder and decoder are bundled from the pinned LFS artifacts. Their matching `tokenizer.json` sidecar is 2,480,466 bytes with SHA-256 `27fc476bfe7f17299480be2273fc0608e4d5a99aba2ab5dec5374b4482d1a566`; The Android asset-preparation Gradle task fetches it from the same immutable Hugging Face revision, verifies the exact byte count and digest, and bundles it beside the encoder/decoder. The runtime downloader retains the same pinned URL as a recovery path.

## Model activation record

A model catalogue entry is a candidate until its activation record contains all of the following evidence: immutable revision, SHA-256, model-weight licence, input/output tensor contract, target-device compatibility, and capability gate. Catalogue presence is not evidence that a model is bundled, installed, runtime-integrated, or enabled.

## Separate MADAM model

Granite TTM-R2 remains owned by MADAM under `MADAM/models/GraniteTTM/`. It is an advisory telemetry forecaster, not an editor effect model, and must not be wired into editor worker admission or effect execution.

## Release gates

A checksum match proves byte identity only. Before enabling or claiming production acceptance, each model still requires:
1. Model-weight licence and redistribution/commercial-use review, separate from source-code licensing.
2. Input/output tensor-contract and preprocessing/postprocessing parity tests.
3. ONNX/TFLite provider and ABI compatibility on supported Android devices.
4. Peak-memory, latency, cancellation, low-memory and corruption-recovery tests.
5. Physical-device acceptance and model-specific notices/attributions.

MODNet and LaMa retain outstanding redistribution/commercial review gates. Do not label any model device-validated or release-enabled without recorded evidence.
