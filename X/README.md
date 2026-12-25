# AI model artifacts (Gamma)

Version-pinned repository mirror for model files consumed by Director X. Android does not bundle these weights into the APK: each engine downloads its model into feature-owned app-private storage and verifies SHA-256 before enabling inference.

| Model | Runtime engine | Runtime destination |
|---|---|---|
| Whisper tiny.en | WhisperEngine | `filesDir/whisper/` |
| SAM 2.1 Hiera Tiny | TapToSegmentEngine | `filesDir/models/sam2/` |
| MODNet | VideoMattingEngine | `filesDir/models/matting/` |
| MediaPipe Selfie Segmenter | SegmentationEngine | `filesDir/mediapipe/` |
| Udnie | StyleTransferEngine | `filesDir/models/style-transfer/` |
| Real-ESRGAN x4plus | UpscaleEngine | `filesDir/models/upscale/` |
| RIFE 4.9 | FrameInterpolationEngine | `filesDir/models/rife/` |
| LaMa-Dilated | InpaintingEngine | `filesDir/models/inpainting/` |

Each model folder contains upstream provenance and SHA-256 manifest. Model presence alone does not waive tensor-contract, device-performance, or legal acceptance gates.
