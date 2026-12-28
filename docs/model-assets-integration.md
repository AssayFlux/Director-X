# Model catalogue and Android runtime integration

The canonical model artifact catalogue is `Models/`; `X/` is upload staging/documentation only. Large model weights are not APK assets. The Android engines download from pinned upstream model-owner URLs, verify SHA-256 and byte limits, then install into app-private storage through the existing download flow.

| Catalogue artifact | Runtime engine | App-private destination | SHA-256 |
|---|---|---|---|
| `Models/Speech/WhisperTinyMultilingual/encoder_model.onnx` | `WhisperEngine` | `filesDir/whisper-multilingual/encoder_model.onnx` | `6642befb640f950d4a8cbbd17834d59e7e75f575b81ccf213e06b050623ab1dd` |
| `Models/Speech/WhisperTinyMultilingual/decoder_model.onnx` | `WhisperEngine` | `filesDir/whisper-multilingual/decoder_model.onnx` | `ab79e3f2a9a3d98f159f853a3172120a38af7eb5f7863d706aa7d39c228f009e` |
| `tokenizer.json` at the pinned `onnx-community/whisper-tiny` revision | `WhisperEngine` | `filesDir/whisper-multilingual/tokenizer.json` | `27fc476bfe7f17299480be2273fc0608e4d5a99aba2ab5dec5374b4482d1a566` (downloaded on demand) |
| `Models/Segmentation/Sam21HieraTiny/Sam2Encoder.onnx` | `TapToSegmentEngine` | `filesDir/models/sam2/encoder.onnx` | `4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5` |
| `Models/Segmentation/Sam21HieraTiny/Sam2Decoder.onnx` | `TapToSegmentEngine` | `filesDir/models/sam2/decoder.onnx` | `0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247` |
| `Models/Segmentation/SelfieSegmenter/SelfieSegmenter.tflite` | `SegmentationEngine` | `filesDir/mediapipe/selfie_segmenter.tflite` | `191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290e4a4038226658b` |
| `Models/Matting/ModNet/ModNetQuantized.onnx` | `VideoMattingEngine` | `filesDir/models/matting/modnet-portrait-quantized.onnx` | `92e49898c3e05a6d7a944fc67a8cb87c4aad754ffb6ebd949528c7d1105fee3a` |
| `Models/StyleTransfer/Udnie/Udnie9.onnx` | `StyleTransferEngine` | `filesDir/models/style-transfer/udnie-9.onnx` | `8656b6ce7dec8f22ee13c2d557d6b67bd6f550dde88d0f2e7c9972aeb765cc0d` |
| `Models/Upscaling/RealEsrganX4Plus/RealEsrganX4Plus128.onnx` | `UpscaleEngine` | `filesDir/models/upscale/real-esrgan-x4plus-128.onnx` | `6a6f4a3d58553d40fdd443d9e5f4b2deb9b52bef1ec2947700fc2167ac876c7d` |
| `Models/Interpolation/Rife49/Rife49.onnx` | `FrameInterpolationEngine` | `filesDir/models/rife/rife49.onnx` | `76e4cef9ab42fa7dd2e8f6e4aba47462051e3faa969e4bca6479784fbab0ac6f` |
| `Models/Inpainting/LamaDilated/LamaDilated.onnx` | `InpaintingEngine` | `filesDir/models/inpainting/lama_dilated.onnx` | `6f9e1d401eb67a63fb1be6c0cf3283d800bf4c20656028f96b044fedc382d762` |

The multilingual encoder and decoder are bundled from the pinned LFS payloads. The matching 2,480,466-byte tokenizer sidecar is fetched by the Android asset-preparation Gradle task from the same immutable upstream revision, verified by exact byte count and SHA-256, and bundled for offline VOX use. Runtime download remains a checksum-pinned recovery path. The runtime accepts an explicit language code (default `en`) and builds the multilingual language/task prompt.

**Important:** do not use `raw.githubusercontent.com` URLs for these LFS-backed catalogue files as model download sources. Those URLs return Git LFS pointer text, not the model payload. Runtime downloads must use the pinned upstream URLs in the engines and must pass the existing SHA-256/size checks.

Granite TTM-R2 is not part of this catalogue; it remains under `MADAM/models/GraniteTTM/`. MODNet and LaMa model-weight redistribution/commercial licensing review remains outstanding. Matching checksums do not establish tensor parity, performance, device acceptance or licence approval.
