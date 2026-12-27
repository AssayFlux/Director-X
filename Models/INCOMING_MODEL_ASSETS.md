# Incoming model assets — Alpha integration PR

Status: staged in the canonical catalogue; **not runtime-enabled or release-approved**.

The payloads below were transferred to the repository's Git LFS storage through the temporary `upload-model-assets` branch, then referenced from this Alpha-based integration branch. SHA-256 values are the Git LFS object IDs; sizes are exact pointer-declared byte lengths.

| Destination | Intake file | Bytes | SHA-256 | Status / outstanding gate |
|---|---|---:|---|---|
| `Vision/EfficientDetLite0/efficientdet_lite0_int8.tflite` | `efficientdet_lite0_int8.tflite` | 4,602,795 | `0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb` | **Provenance verified:** byte-identical to Google's MediaPipe EfficientDet-Lite0 INT8 ObjectDetector asset (Apache-2.0), pinned GCS bucket version `/1/`; 320×320 RGB input and 90 COCO label slots embedded in TFLite metadata. Runtime adapter, graph/metadata validation and target-device tests remain. |
| `Vision/PoseLandmarkerLite/pose_landmarker_lite.task` | `pose_landmarker_lite.task` | 5,777,746 | `59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a` | **Provenance verified:** byte-identical to Google's MediaPipe Pose Landmarker Lite float16 task bundle (Apache-2.0), pinned GCS bucket version `/1/`; contains the pose detector and 33-landmark model. MediaPipe Tasks runtime adapter and target-device tests remain. |
| `Audio/YAMNet/lite-model_yamnet_tflite_1.tflite` | `lite-model_yamnet_tflite_1.tflite` | 16,096,668 | `141fba1cdaae842c816f28edc4937e8b4f0af4c8df21862ccc6b52dc567993c3` | **Provenance verified:** byte-identical to the Apache-2.0 YAMNet TFLite artifact. The 521-class AudioSet map is now included at `Audio/YAMNet/yamnet_class_map.csv` from the pinned TensorFlow Models source revision below. Runtime adapter and target-device tests remain. |
| `Audio/SileroVAD/model.onnx` | `model.onnx` | 2,243,022 | `a4a068cd6cf1ea8355b84327595838ca748ec29a25bc91fc82e6c299ccdc5808` | **Provenance verified:** exact SHA-256 match to `onnx-community/silero-vad` revision `730bca06348210595fb8cc15f28538707e58abbb` (MIT). Upstream streaming contract: inputs `input`, `state`, `sr`; outputs `output`, `stateN`; 16 kHz uses 512-sample frames + 64-sample context, 8 kHz uses 256 + 32, state `[2,1,128]`. Adapter and target-device tests remain. |
| `Vision/SigLIP2W8A16/siglip2-onnx-w8a16.zip` | `siglip2-onnx-w8a16.zip` | 1,379,668,374 | `bb6d8bf9864bd6e9f721b8148c180d690e519fd49f0c24dd023e075af18df1e7` | **Blocked:** staged ZIP source/revision and internal file list are unverified. Qualcomm's pre-exported W8A16 ONNX requires ONNX Runtime 1.30.0, QNN Execution Provider 2.5 and QAIRT 2.51; this app is on ONNX Runtime 1.28.0 and has no QNN EP integration. Qualcomm AI Hub profile results exist for Snapdragon 7 Gen 4 and Galaxy S25, but target-device runtime acceptance remains. Keep this model gated. |
| `Speech/WhisperTinyMultilingual/encoder_model.onnx` | `encoder_model.onnx` | 32,904,992 | `6642befb640f950d4a8cbbd17834d59e7e75f575b81ccf213e06b050623ab1dd` | **Provenance verified:** exact SHA-256 match to `onnx-community/whisper-tiny` revision `6d4fb5abc94227ee92e43fc5091278851eadf8a0` (OpenAI Whisper weights, MIT). Matching decoder is verified below. Multilingual tokenizer sidecar is required before activation. |
| `Speech/WhisperTinyMultilingual/decoder_model.onnx` | `decoder_model.onnx` | 118,397,483 | `ab79e3f2a9a3d98f159f853a3172120a38af7eb5f7863d706aa7d39c228f009e` | **Provenance verified:** exact SHA-256 match to the same immutable `onnx-community/whisper-tiny` revision. Required tokenizer sidecar `tokenizer.json` is 2,480,466 bytes, SHA-256 `27fc476bfe7f17299480be2273fc0608e4d5a99aba2ab5dec5374b4482d1a566`; it is not yet staged. Do not route this pair through the existing tiny.en-only decoder/tokenizer. |
| `Language/Granite3.3-2B-Instruct/granite-3.3-2b-instruct-Q4_K_M.gguf` | `granite-3.3-2b-instruct-Q4_K_M.gguf` | 1,545,303,328 | `787cd06d2daea37e4ec85ff29fbc2fff49cd370f71949a6efc57a3db7e12ca10` | **Replacement workflow prepared; pending execution:** current staged LFS SHA differs from the IBM file's publisher-reported SHA-256 `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`. The immutable source revision `5696108c96089f29893129f14ab5b1c66c32f3e2` and exact size 1,545,303,328 bytes are pinned in `.github/workflows/download-model-binaries.yml`; that manual workflow downloads, independently hashes, and promotes the corrected object through Git LFS. Do not distribute until the workflow completes and the new LFS pointer is verified on Alpha. |

## Pinned sidecar provenance

- `Audio/YAMNet/yamnet_class_map.csv` is copied from `tensorflow/models/research/audioset/yamnet/yamnet_class_map.csv` at TensorFlow Models commit `2dd332f51fda25f291331af4dca125f5fb9674d6` (source Git blob `9c07d818a6fba1a31c2950732c2fe49a16687c5a`). It maps the model's 521 AudioSet output indices to their display labels.
- The Whisper multilingual pair's tokenizer is available at the pinned ONNX Community revision as `tokenizer.json`; its exact checksum and byte length are recorded in the row above. It must be downloaded and verified or added to the model pack before multilingual transcription can be enabled.


- The multilingual Whisper ONNX pair is verified at the source level, but the active app ASR adapter still runs English-only Whisper tiny.en. Its language selection must remain disabled for non-English until the multilingual tokenizer and decoder prompt are integrated.

## Important boundaries

- No runtime registry, Gradle asset-pack module, downloader, feature capability or model activation is changed by this catalogue placement.
- The existing Whisper tiny.en files and implementation are preserved.
- Granite 3.3 2B Instruct is not MADAM's Granite TTM-R2 time-series forecaster.
- YAMNet is audio-event classification, not speech transcription or beat detection.
- Silero VAD, YAMNet, EfficientDet-Lite0, Pose Landmarker Lite and the Whisper encoder/decoder pair now have matching upstream byte digests and pinned/reference provenance. Their application runtime adapters and device acceptance are still separate gates.
- The LFS hashes verify payload identity, not upstream provenance, model metadata, license or suitability for redistribution.
- Do not ship these weights in a public Play release until the relevant provenance, licensing, runtime, performance and acceptance gates are complete.
