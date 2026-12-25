# Model Library → Director X Runtime Map

Artifacts formerly staged in `X/` now live under `Assets/Models/<Capability>/<ModelName>/`. They are Git LFS provenance/review copies, not APK assets. Android engines continue downloading immutable upstream artifacts through `ModelDownloadManager`, verifying SHA-256 and installing into app-private storage.

| Model library artifact | Worker / engine | App-private runtime destination |
|---|---|---|
| `Assets/Models/Speech/WhisperTinyEn/EncoderModel.onnx`, `DecoderModel.onnx` | Auto Captions — `WhisperEngine` | `filesDir/whisper/` |
| `Assets/Models/Segmentation/Sam21HieraTiny/Encoder.onnx`, `Decoder.onnx` | Tap to Segment — `TapToSegmentEngine` | `filesDir/models/sam2/` |
| `Assets/Models/Segmentation/SelfieSegmenter/SelfieSegmenter.tflite` | Remove Background — `SegmentationEngine` | `filesDir/mediapipe/` |
| `Assets/Models/Matting/Modnet/ModelQuantized.onnx` | AI Background — `VideoMattingEngine` | `filesDir/models/matting/` |
| `Assets/Models/StyleTransfer/Udnie/Udnie9.onnx` | Neural Style — `StyleTransferEngine` | `filesDir/models/style-transfer/` |
| `Assets/Models/Upscaling/RealEsrganX4Plus/RealEsrganX4Plus128.onnx` | Video Upscale — `UpscaleEngine` | `filesDir/models/upscale/` |
| `Assets/Models/Interpolation/Rife49/Rife49.onnx` | Frame Interpolation — `FrameInterpolationEngine` | `filesDir/models/rife/` |
| `Assets/Models/Inpainting/LamaDilated/LamaDilated.onnx` | Object Remove — `InpaintingEngine` | `filesDir/models/inpainting/` |

The uploaded Whisper vocabulary is intentionally excluded because its digest/size did not match the engine pin; the engine downloads the correct revision. Granite TTM-R2 remains under `MAAM/models/GraniteTTM/`. Licensing review and physical-device acceptance remain separate gates.
