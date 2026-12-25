# Director X Model Library

Canonical source-controlled model catalogue and artifact location for Gamma. Model weights are stored here for provenance and distribution; Android does **not** package these large files into the APK. Runtime engines continue to install verified downloads into feature-owned app-private storage.

## Model packages

| Model | Repository package | Runtime consumer | Runtime storage |
|---|---|---|---|
| Whisper tiny.en | `Speech/WhisperTinyEn/` | `WhisperEngine` | `filesDir/whisper/` |
| SAM 2.1 Hiera Tiny | `Segmentation/Sam21HieraTiny/` | `TapToSegmentEngine` | `filesDir/models/sam2/` |
| MediaPipe Selfie Segmenter | `Segmentation/SelfieSegmenter/` | `SegmentationEngine` | `filesDir/mediapipe/` |
| MODNet | `Matting/ModNet/` | `VideoMattingEngine` | `filesDir/models/matting/` |
| Udnie | `StyleTransfer/Udnie/` | `StyleTransferEngine` | `filesDir/models/style-transfer/` |
| Real-ESRGAN x4plus | `Upscaling/RealEsrganX4Plus/` | `UpscaleEngine` | `filesDir/models/upscale/` |
| RIFE 4.9 | `Interpolation/Rife49/` | `FrameInterpolationEngine` | `filesDir/models/rife/` |
| LaMa-Dilated | `Inpainting/LaMaDilated/` | `InpaintingEngine` | `filesDir/models/inpainting/` |

Each package contains `Source.txt` and `Sha256Sums.txt`. The checksum manifests retain the verified SHA-256 values while using the new PascalCase artifact filenames.

## Runtime integrity and activation

- The app continues to use its existing explicit download flows, byte-size limits, SHA-256 checks, ONNX/TFLite session contracts and feature-owned app-private storage.
- The runtime engines still reference the immutable historical mirror commit `9e0feff637913ff4483393923aba959485dafccf` under its original `X/` paths. That immutable commit is intentionally retained so this repository reorganization does not invalidate already-pinned download URLs. The canonical, renamed source-controlled packages are in this directory.
- A matching checksum proves byte identity only. Tensor-contract parity, provider compatibility, device performance, memory behavior and model-weight licensing remain separate acceptance gates.
- The uploaded Whisper `vocab.json` is intentionally excluded because its size and SHA-256 do not match the revision pinned by `WhisperEngine`; the engine fetches and verifies the correct vocabulary independently.
- MODNet and LaMa retain outstanding redistribution/commercial licensing review gates.

## MAAM separation

Granite TTM-R2 remains exclusively under `MAAM/models/GraniteTTM/`. It is a MAAM telemetry forecaster and is not part of this editor model library.
