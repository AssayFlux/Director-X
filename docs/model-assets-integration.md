# Model Library — Android Runtime Integration

The source-controlled model artifacts live under `Assets/Models/<Capability>/<ModelName>/`. Directories and filename stems use PascalCase. Git LFS stores the large ONNX/TFLite artifacts. These files are provenance/review copies, not APK assets and not the Android runtime source: engines continue downloading their immutable upstream artifacts through `ModelDownloadManager`, verify SHA-256 and install into app-private storage.

| Model library artifact | Feature / engine | App-private runtime destination | SHA-256 |
|---|---|---|---|
| `Assets/Models/Speech/WhisperTinyEn/EncoderModel.onnx` and `DecoderModel.onnx` | Auto Captions — `WhisperEngine` | `filesDir/whisper/` | Encoder `8c361b9430a5ef6619ee64b7fe06c725df19f36d508cc8b847064b34a888a3fe`; decoder `14f1d425a4821feeba77cf93eeeaf812ca816f2e3fec382b4f0fa93d29de710e` |
| `Assets/Models/Segmentation/Sam21HieraTiny/Encoder.onnx` and `Decoder.onnx` | Tap to Segment — `TapToSegmentEngine` | `filesDir/models/sam2/` | Encoder `4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5`; decoder `0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247` |
| `Assets/Models/Segmentation/SelfieSegmenter/SelfieSegmenter.tflite` | Remove Background — `SegmentationEngine` | `filesDir/mediapipe/selfie_segmenter.tflite` | `191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290e4a4038226658b` |
| `Assets/Models/Matting/Modnet/ModelQuantized.onnx` | AI Background — `VideoMattingEngine` | `filesDir/models/matting/modnet-portrait-quantized.onnx` | `92e49898c3e05a6d7a944fc67a8cb87c4aad754ffb6ebd949528c7d1105fee3a` |
| `Assets/Models/StyleTransfer/Udnie/Udnie9.onnx` | AI Style — `StyleTransferEngine` | `filesDir/models/style-transfer/udnie-9.onnx` | `8656b6ce7dec8f22ee13c2d557d6b67bd6f550dde88d0f2e7c9972aeb765cc0d` |
| `Assets/Models/Upscaling/RealEsrganX4Plus/RealEsrganX4Plus128.onnx` | AI Upscale — `UpscaleEngine` | `filesDir/models/upscale/real-esrgan-x4plus-128.onnx` | `6a6f4a3d58553d40fdd443d9e5f4b2deb9b52bef1ec2947700fc2167ac876c7d` |
| `Assets/Models/Interpolation/Rife49/Rife49.onnx` | Frame Interpolation — `FrameInterpolationEngine` | `filesDir/models/rife/rife49.onnx` | `76e4cef9ab42fa7dd4e8f6e4aba47462051e3faa969e4bca6479784fbab0ac6f` |
| `Assets/Models/Inpainting/LamaDilated/LamaDilated.onnx` | Object Remove — `InpaintingEngine` | `filesDir/models/inpainting/lama_dilated.onnx` | `6f9e1d401eb67a63fb1be6c0cf3283d800bf4c20656028f96b044fedc382d762` |

## Runtime and acceptance policy

- Keep large weights out of `app/src/main/assets` and `res/raw`; Android runtime copies belong in app-private storage.
- Engines retain their pinned upstream URLs, runtime filenames, byte-size limits, SHA-256 checks, tensor contracts and explicit download gates. This relocation does not redirect downloads to GitHub raw/LFS.
- The uploaded Whisper `vocab.json` did not match the engine-pinned vocabulary size/hash. `WhisperEngine` fetches and verifies the correct vocabulary independently; it is intentionally not mirrored here.
- MODNet and LaMa retain outstanding redistribution/commercial review gates. A checksum match is not licensing approval or device acceptance.
- Granite TTM-R2 remains under `MAAM/models/GraniteTTM/` and is not part of this model library.
- Repository model presence does not mean a feature is enabled or physically validated. Keep capability gates until Android build, tensor-contract, memory, latency and device tests pass.
