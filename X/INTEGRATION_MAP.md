# X model staging → Director X runtime map

X/ is a review/staging area only. These large model files must **not** be copied into app/src/main/assets or the APK: the app already downloads them on explicit user action, verifies SHA-256, and installs them into app-private storage through ModelDownloadManager.

## Verified model-to-worker mapping

| Staged file | Worker / engine | App-private runtime destination | SHA-256 |
|---|---|---|---|
| encoder_model.onnx | Auto Captions — WhisperEngine | filesDir/whisper/encoder_model.onnx | 8c361b9430a5ef6619ee64b7fe06c725df19f36d508cc8b847064b34a888a3fe |
| decoder_model.onnx | Auto Captions — WhisperEngine | filesDir/whisper/decoder_model.onnx | 14f1d425a4821feeba77cf93eeeaf812ca816f2e3fec382b4f0fa93d29de710e |
| selfie_segmenter.tflite | Remove Background — SegmentationEngine | filesDir/mediapipe/selfie_segmenter.tflite | 191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b |
| model_quantized.onnx | AI Background / HD matting — VideoMattingEngine | filesDir/models/matting/modnet-portrait-quantized.onnx | 92e49898c3e05a6d7a944fc67a8cb87c4aad754ffb6ebd949528c7d1105fee3a |
| LaMa-Dilated.onnx | Object Remove — InpaintingEngine | filesDir/models/inpainting/lama_dilated.onnx | 6f9e1d401eb67a63fb1be6c0cf3283d800bf4c20656028f96b044fedc382d762 |
| real-esrgan-x4plus-128.onnx | Video Upscale — UpscaleEngine | filesDir/models/upscale/real-esrgan-x4plus-128.onnx | 6a6f4a3d58553d40fdd443d9e5f4b2deb9b52bef1ec2947700fc2167ac876c7d |
| rife49.onnx | Frame Interpolation — FrameInterpolationEngine | filesDir/models/rife/rife49.onnx | 76e4cef9ab42fa7dd4e8f6e4aba47462051e3faa969e4bca6479784fbab0ac6f |
| udnie-9.onnx | Neural Style — StyleTransferEngine | filesDir/models/style-transfer/udnie-9.onnx | 8656b6ce7dec8f22ee13c2d557d6b67bd6f550dde88d0f2e7c9972aeb765cc0d |
| encoder.onnx | Tap to Segment — TapToSegmentEngine | filesDir/models/sam2/encoder.onnx | 4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5 |
| decoder.onnx | Tap to Segment — TapToSegmentEngine | filesDir/models/sam2/decoder.onnx | 0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247 |

The staged filenames for MODNet and LaMa intentionally differ from the app-private destination filenames. Their engine download requests already map the upstream artifacts to the correct destination names.

## Whisper vocabulary rejected

The uploaded vocab.json does **not** match the checksum pinned by WhisperEngine for the encoder/decoder revision:

- Uploaded file: 963,278 bytes; SHA-256 55db18cc55abee713d3d9228cf6473dcbfbb2297e5da26ef1717577285227c9a.
- Required pinned file: 999,186 bytes; SHA-256 f6bd25a65e4e63ca31360e9fb11c7e4f9a391a78385d640acd814092dd6eee4f.

It must not be installed beside these encoder/decoder files. WhisperEngine will fetch the vocabulary from the pinned upstream revision and fail closed if its checksum does not match. The mismatched upload is excluded from this PR.

## Activation and validation boundary

The Gamma code already wires these engines into the editor's model download/state callbacks through AiToolsDelegate and EditorViewModel. Downloads use explicit user action and SHA-256 checks before inference. This mapping documents the destination contract; it does not claim device acceptance. ONNX graph/provider compatibility, tensor parity, peak memory, performance, and physical-device tests remain required before enabling release claims. Review each model's weight licence and notices independently; in particular, the Qualcomm LaMa export needs its separate terms/NOTICE review.
