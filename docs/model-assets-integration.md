# Uploaded model assets — runtime integration map

This document maps the files uploaded under `X/` to the Android feature engines. **Do not copy these large binaries into the APK or `src/main/assets`.** The Android engines use `ModelDownloadManager` to download the pinned upstream artifact, verify its SHA-256, and install it into app-private storage. This is the correct runtime location: it avoids inflating every APK and keeps model lifecycle, storage budgeting, checksum validation, and deletion under the engine.

The files under `X/` are a staging/verification copy. Their Git LFS pointer OIDs were compared with the checksum constants in the corresponding engines where available. Runtime downloads remain pinned to the upstream revisions already present in code; this avoids making app availability depend on GitHub LFS.

## Mapping

| Uploaded file | Feature / engine | App-private runtime destination | Verification / status |
|---|---|---|---|
| `encoder_model.onnx` | Auto Captions — `WhisperEngine` | `filesDir/whisper/encoder_model.onnx` | LFS SHA matches `ENCODER_SHA256`; pinned upstream revision and runtime checksum validation |
| `decoder_model.onnx` | Auto Captions — `WhisperEngine` | `filesDir/whisper/decoder_model.onnx` | LFS SHA matches `DECODER_SHA256`; pinned upstream revision and runtime checksum validation |
| `vocab.json` | Auto Captions — `WhisperEngine` | `filesDir/whisper/vocab.json` | Engine pins `VOCAB_SHA256`; app verifies after download. Upload-side SHA-256 was not independently recomputed in this review |
| `selfie_segmenter.tflite` | Remove Background — `SegmentationEngine` | `filesDir/mediapipe/selfie_segmenter.tflite` | LFS SHA matches `MODEL_SHA256`; runtime checksum validation |
| `model_quantized.onnx` | AI Background — `VideoMattingEngine` (MODNet) | `filesDir/models/matting/modnet-portrait-quantized.onnx` | LFS SHA matches `TARGET_MODEL_SHA256`; engine stores under its canonical filename |
| `udnie-9.onnx` | AI Style — `StyleTransferEngine` | `filesDir/models/style-transfer/udnie-9.onnx` | LFS SHA matches `UDNIE_MODEL_SHA256`; runtime checksum validation |
| `real-esrgan-x4plus-128.onnx` | AI Upscale — `UpscaleEngine` | `filesDir/models/upscale/real-esrgan-x4plus-128.onnx` | LFS SHA matches `MODEL_SHA256`; runtime checksum validation |
| `rife49.onnx` | Frame Interpolation — `FrameInterpolationEngine` | `filesDir/models/rife/rife49.onnx` | LFS SHA matches `MODEL_SHA256`; runtime checksum validation |
| `LaMa-Dilated.onnx` | Object Remove — `InpaintingEngine` | `filesDir/models/inpainting/lama_dilated.onnx` | LFS SHA and declared size match engine constants; engine stores under canonical lowercase filename |
| `encoder.onnx` | Tap to Segment — `TapToSegmentEngine` (SAM 2.1 Hiera Tiny) | `filesDir/models/sam2/encoder.onnx` | LFS SHA and exact byte count match engine constants |
| `decoder.onnx` | Tap to Segment — `TapToSegmentEngine` (SAM 2.1 Hiera Tiny) | `filesDir/models/sam2/decoder.onnx` | LFS SHA and exact byte count match engine constants |

## Important integration notes

- The Android engines already contain the corresponding inference paths, preprocessing/postprocessing, pinned source revisions, target filenames, and SHA-256 gates. A model is not considered ready until the engine's checksum and size checks pass.
- These files are **not loaded directly from the repository's `X/` directory**. They are downloaded from the pinned upstream URLs by the existing model-download flow and written to the app-private destinations above. This is intentional and avoids relying on a public Git LFS mirror at runtime.
- MODNet's uploaded filename is generic (`model_quantized.onnx`); `VideoMattingEngine` installs it as `modnet-portrait-quantized.onnx`. LaMa is installed as `lama_dilated.onnx`.
- Granite TTM-R2 was not part of this upload. Its existing checkpoint and tooling remain under `MAAM/models/GraniteTTM/`; it is a separate advisory telemetry model, not an Android video-effect model.
- DeepFilterNet is supplied by the existing Android dependency/AAR; no additional Denoise model was uploaded or needed here.
- An uploaded model file or matching checksum does not replace device inference acceptance. Each engine still requires Android build, ONNX/TFLite runtime, tensor-contract, memory, and device-performance validation before being described as device-validated.
