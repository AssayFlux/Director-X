# X model staging → Director X runtime map

The model files in this directory are a version-pinned download mirror, not APK assets. Engines download files into app-private storage on explicit user action and verify SHA-256 before inference.

| Artifact in X/ | Worker / engine | App-private runtime destination | SHA-256 |
|---|---|---|---|
| whisper-tiny-en/encoder_model.onnx | Auto Captions — WhisperEngine | filesDir/whisper/encoder_model.onnx | 8c361b9430a5ef6619ee64b7fe06c725df19f36d508cc8b847064b34a888a3fe |
| whisper-tiny-en/decoder_model.onnx | Auto Captions — WhisperEngine | filesDir/whisper/decoder_model.onnx | 14f1d425a4821feeba77cf93eeeaf812ca816f2e3fec382b4f0fa93d29de710e |
| sam2.1-hiera-tiny/encoder.onnx | Tap to Segment — TapToSegmentEngine | filesDir/models/sam2/encoder.onnx | 4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5 |
| sam2.1-hiera-tiny/decoder.onnx | Tap to Segment — TapToSegmentEngine | filesDir/models/sam2/decoder.onnx | 0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247 |
| selfie-segmenter/selfie_segmenter.tflite | Remove Background — SegmentationEngine | filesDir/mediapipe/selfie_segmenter.tflite | 191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b |
| modnet/model_quantized.onnx | AI Background / HD matting — VideoMattingEngine | filesDir/models/matting/modnet-portrait-quantized.onnx | 92e49898c3e05a6d7a944fc67a8cb87c4aad754ffb6ebd949528c7d1105fee3a |
| lama-dilated/LaMa-Dilated.onnx | Object Remove — InpaintingEngine | filesDir/models/inpainting/lama_dilated.onnx | 6f9e1d401eb67a63fb1be6c0cf3283d800bf4c20656028f96b044fedc382d762 |
| real-esrgan-x4plus/real-esrgan-x4plus-128.onnx | Video Upscale — UpscaleEngine | filesDir/models/upscale/real-esrgan-x4plus-128.onnx | 6a6f4a3d58553d40fdd443d9e5f4b2deb9b52bef1ec2947700fc2167ac876c7d |
| rife-4.9/rife49.onnx | Frame Interpolation — FrameInterpolationEngine | filesDir/models/rife/rife49.onnx | 76e4cef9ab42fa7dd4e8f6e4aba47462051e3faa969e4bca6479784fbab0ac6f |
| udnie/udnie-9.onnx | Neural Style — StyleTransferEngine | filesDir/models/style-transfer/udnie-9.onnx | 8656b6ce7dec8f22ee13c2d557d6b67bd6f550dde88d0f2e7c9972aeb765cc0d |

## Whisper vocabulary exception

The uploaded `vocab.json` was 963,278 bytes with SHA-256 `55db18cc55abee713d3d9228cf6473dcbfbb2297e5da26ef1717577285227c9a`; the WhisperEngine-pinned vocabulary is 999,186 bytes with SHA-256 `f6bd25a65e4e63ca31360e9fb11c7e4f9a391a78385d640acd814092dd6eee4f`. It is excluded from the mirror. WhisperEngine fetches the required vocabulary from the pinned upstream revision and verifies its digest.

## Activation boundary

The app retains explicit user-initiated downloads, size limits, checksum verification and ONNX/TFLite inference contracts. Physical-device acceptance, tensor parity/performance and model-weight licensing review remain required; LaMa and MODNet have separate redistribution/commercial review gates.
