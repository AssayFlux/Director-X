# Model asset packaging and runtime integration — Alpha

**Source of truth:** `app/build.gradle.kts` (`prepareBundledModelAssets`) and `app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt`. The current Alpha build is a mixed-delivery model: selected model payloads are packaged into the APK/AAB; other catalogue entries remain optional app-private downloads or gated candidates. The old statement that all large model weights are download-only is obsolete.

## Bundled Android model payloads

The Gradle task copies the following 17 payload files into the Android assets bundle. `BundledModelAssets` extracts them into app-private storage on first launch and verifies each pinned SHA-256 before reporting it as installed. The multilingual Whisper tokenizer is fetched at build time from an immutable upstream revision, then verified by exact size and SHA-256 before packaging. These are package-time/offline assets, not runtime model downloads.

| Repository asset | App-private target | SHA-256 |
|---|---|---|
| `Models/Audio/SileroVAD/model.onnx` | `models/audio/silero-vad/model.onnx` | `a4a068cd6cf1ea8355b84327595838ca748ec29a25bc91fc82e6c299ccdc5808` |
| `Models/Audio/YAMNet/lite-model_yamnet_tflite_1.tflite` | `models/audio/yamnet/model.tflite` | `141fba1cdaae842c816f28edc4937e8b4f0af4c8df21862ccc6b52dc567993c3` |
| `Models/Audio/YAMNet/yamnet_class_map.csv` | `models/audio/yamnet/yamnet_class_map.csv` | `cdf24d193e196d9e95912a2667051ae203e92a2ba09449218ccb40ef787c6df2` |
| `Models/Vision/EfficientDetLite0/efficientdet_lite0_int8.tflite` | `models/vision/efficientdet-lite0.tflite` | `0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb` |
| `Models/Vision/PoseLandmarkerLite/pose_landmarker_lite.task` | `models/vision/pose-landmarker-lite.task` | `59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a` |
| `Models/Speech/WhisperTinyMultilingual/encoder_model.onnx` | `whisper-multilingual/encoder_model.onnx` | `6642befb640f950d4a8cbbd17834d59e7e75f575b81ccf213e06b050623ab1dd` |
| `Models/Speech/WhisperTinyMultilingual/decoder_model.onnx` | `whisper-multilingual/decoder_model.onnx` | `ab79e3f2a9a3d98f159f853a3172120a38af7eb5f7863d706aa7d39c228f009e` |
| Build-fetched `WhisperTinyMultilingual/tokenizer.json` | `whisper-multilingual/tokenizer.json` | `27fc476bfe7f17299480be2273fc0608e4d5a99aba2ab5dec5374b4482d1a566` |
| `Models/Segmentation/SelfieSegmenter/SelfieSegmenter.tflite` | `mediapipe/selfie_segmenter.tflite` | `191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b` |
| `Models/Segmentation/Sam21HieraTiny/Sam2Encoder.onnx` | `models/sam2/encoder.onnx` | `4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5` |
| `Models/Segmentation/Sam21HieraTiny/Sam2Decoder.onnx` | `models/sam2/decoder.onnx` | `0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247` |
| `Models/Speech/SherpaTts/Kokoro/model.onnx` | `models/tts/kokoro/model.onnx` | `e0530c5031c03c5dc957edfc6d72582c2246e9b4566643ff67eeb03610c11641` |
| `Models/Speech/SherpaTts/Kokoro/voices.bin` | `models/tts/kokoro/voices.bin` | `a372c67b056ef0b695c375d39b99630d23fb07ad4c8d87aa32a19a62fca523ad` |
| `Models/Speech/SherpaTts/Kokoro/tokens.txt` | `models/tts/kokoro/tokens.txt` | `4f31c71282d14af4e926cd12462078fe9d20d00c589e63fe2750a8f56d6d7f7b` |
| `Models/Speech/SherpaTts/Piper/model.onnx` | `models/tts/piper/model.onnx` | `96a843df9c4da007e0fc224816cc6020fdc3482b47cb2684b8aab11fec8385ca` |
| `Models/Speech/SherpaTts/Piper/tokens.txt` | `models/tts/piper/tokens.txt` | `87c8ef66eae5473ed0cc0366b3964c736ca6c5f676c979522ea31234e47430b9` |
| `Models/Speech/SherpaTts/lexicon-en-us.txt` | `models/tts/lexicon-en-us.txt` | `8b67ae549a465eee78f92ecb74644ad90c3c58ce65f19c68baf85878a10ef73a` |

The build fails if any required payload is missing, empty or an unresolved Git LFS pointer. The runtime verifies checksums even when its install marker exists. The model registry separately validates each model's tensor/runtime contract before inference.

## Catalogue assets not included in the current bundled list

The following paths appear in the broader catalogue or historical integration table but are not in the current `prepareBundledModelAssets` include list. Treat them as optional download, app-private install or gated candidate paths according to their engine and capability state; do not claim they are included in the APK/AAB from this inventory alone.

| Catalogue asset | Runtime / destination | Current packaging note |
|---|---|---|
| `Models/Matting/ModNet/ModNetQuantized.onnx` | `VideoMattingEngine` / `filesDir/models/matting/modnet-portrait-quantized.onnx` | Not in current bundled Gradle list; model-weight rights review remains outstanding. |
| `Models/StyleTransfer/Udnie/Udnie9.onnx` | `StyleTransferEngine` / `filesDir/models/style-transfer/udnie-9.onnx` | Not in current bundled Gradle list. |
| `Models/Upscaling/RealEsrganX4Plus/RealEsrganX4Plus128.onnx` | `UpscaleEngine` / `filesDir/models/upscale/real-esrgan-x4plus-128.onnx` | Not in current bundled Gradle list. |
| `Models/Interpolation/Rife49/Rife49.onnx` | `FrameInterpolationEngine` / `filesDir/models/rife/rife49.onnx` | Not in current bundled Gradle list. |
| `Models/Inpainting/LamaDilated/LamaDilated.onnx` | `InpaintingEngine` / `filesDir/models/inpainting/lama_dilated.onnx` | Not in current bundled Gradle list; model-weight rights review remains outstanding. |
| `MADAM/models/GraniteTTM/` | MADAM Granite TTM-R2 | Excluded from Android bundled assets while the model-specific redistribution review remains open. |

## Licensing, attribution and privacy boundaries

- Model-weight, tokenizer, voice, lexicon and sidecar rights are independent of source-code licenses. A checksum proves byte identity, not redistribution permission.
- Review each exact artifact's pinned upstream revision, model card, license, commercial-use and redistribution terms, attribution and sidecar notices before release.
- YAMNet, Silero VAD, EfficientDet-Lite0, Pose Landmarker Lite and Whisper provenance records are in [incoming model assets](../Models/INCOMING_MODEL_ASSETS.md). Other bundled speech/segmentation assets require their own rights evidence.
- Granite TTM-R2 remains gated under [its model-license review](../Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md).
- Bundled models are copied from the installed app package to private app storage and verified locally; the bundled-install step does not require a model download or account. Optional model downloads remain network-enabled when users choose them.
- Do not use `raw.githubusercontent.com` URLs for Git LFS-backed model payloads; they may return LFS pointer text instead of model bytes.

## Release acceptance

This table documents the current source-level Gradle include list and runtime installer declarations. It does not prove that a particular signed APK/AAB contains these bytes. For every release candidate, inspect the exact variant's packaged assets, compare the payload hashes, reconcile all rights/attributions and archive the package hash with the SBOM and generated runtime notices.

**Status: source packaging is documented; legal redistribution clearance and signed-release/device acceptance are not asserted.**
