# X staging model-to-runtime map

This directory is a staging and provenance area. **The app does not load models directly from the repository's `X/` directory.** Android engines download the corresponding immutable upstream artifact into app-private storage, verify its SHA-256, and only then create an inference session.

Do not copy these large files into APK assets or `Assets/Models`: the current runtime deliberately keeps model storage outside the APK so users opt in to downloads and can remove models to reclaim storage.

## Uploaded artifact routing

| Staged file | Runtime engine / capability | App-private destination | Expected SHA-256 |
|---|---|---|---|
| `encoder_model.onnx` | `WhisperEngine` / Auto Captions | `filesDir/whisper/encoder_model.onnx` | `8c361b9430a5ef6619ee64b7fe06c725df19f36d508cc8b847064b34a888a3fe` |
| `decoder_model.onnx` | `WhisperEngine` / Auto Captions | `filesDir/whisper/decoder_model.onnx` | `14f1d425a4821feeba77cf93eeeaf812ca816f2e3fec382b4f0fa93d29de710e` |
| `vocab.json` | `WhisperEngine` / Auto Captions | `filesDir/whisper/vocab.json` | `f6bd25a65e4e63ca31360e9fb11c7e4f9a391a78385d640acd814092dd6eee4f` |
| `selfie_segmenter.tflite` | `SegmentationEngine` / Remove Background | `filesDir/mediapipe/selfie_segmenter.tflite` | `191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b` |
| `model_quantized.onnx` | `VideoMattingEngine` / HD Background | `filesDir/models/matting/modnet-portrait-quantized.onnx` | `92e49898c3e05a6d7a944fc67a8cb87c4aad754ffb6ebd949528c7d1105fee3a` |
| `udnie-9.onnx` | `StyleTransferEngine` / Udnie style | `filesDir/models/style-transfer/udnie-9.onnx` | `8656b6ce7dec8f22ee13c2d557d6b67bd6f550dde88d0f2e7c9972aeb765cc0d` |
| `real-esrgan-x4plus-128.onnx` | `UpscaleEngine` / x4 upscale | `filesDir/models/upscale/real-esrgan-x4plus-128.onnx` | `6a6f4a3d58553d40fdd443d9e5f4b2deb9b52bef1ec2947700fc2167ac876c7d` |
| `rife49.onnx` | `FrameInterpolationEngine` / frame interpolation | `filesDir/models/rife/rife49.onnx` | `76e4cef9ab42fa7dd4e8f6e4aba47462051e3faa969e4bca6479784fbab0ac6f` |
| `LaMa-Dilated.onnx` | `InpaintingEngine` / Object Removal | `filesDir/models/inpainting/lama_dilated.onnx` | `6f9e1d401eb67a63fb1be6c0cf3283d800bf4c20656028f96b044fedc382d762` |
| `encoder.onnx` | `TapToSegmentEngine` / SAM 2.1 image encoder | `filesDir/models/sam2/encoder.onnx` | `4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5` |
| `decoder.onnx` | `TapToSegmentEngine` / SAM 2.1 prompt decoder | `filesDir/models/sam2/decoder.onnx` | `0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247` |

## Runtime activation rules

- The engine owns the runtime filename and destination; staged filenames may differ (MODNet and LaMa).
- Model downloads are explicit and user initiated. Do not silently download these weights at app startup.
- A model is not ready because a file exists. The engine must validate the expected size and SHA-256 before loading it.
- ONNX files must be opened through the existing `OnnxSessionFactory`; the MediaPipe TFLite model must be opened through the existing MediaPipe Tasks path.
- Keep cancellation, low-memory guards, provider fallback, session disposal, and capability gating in the owning engine.
- Physical-device inference, memory/latency measurements, and end-to-end export acceptance remain release gates; source wiring alone is not proof of device readiness.

## Provenance and licensing

The immutable upstream URLs, model revisions, checksums, sizes, and license notes are maintained in the owning engine constants and the legal notices under `Licences/`, `Notices/`, and `Acknowledgements/`. Review model-weight redistribution terms independently from source-code licenses before repackaging or redistributing weights.

## Not included in this upload

Granite TTM-R2 is not among the files uploaded to this directory. Its separate MAAM checkpoint/export and model-weight license review remain governed by `MAAM/models/GraniteTTM/` and `Licences/Models/GraniteTTM/`.
