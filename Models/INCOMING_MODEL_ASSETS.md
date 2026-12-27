# Incoming model assets — Alpha integration PR

Status: staged in the canonical catalogue; **not runtime-enabled or release-approved**.

The payloads below were transferred to the repository's Git LFS storage through the temporary `upload-model-assets` branch, then referenced from this Alpha-based integration branch. SHA-256 values are the Git LFS object IDs; sizes are exact pointer-declared byte lengths.

| Destination | Intake file | Bytes | SHA-256 | Status / outstanding gate |
|---|---|---:|---|---|
| `Vision/EfficientDetLite0/efficientdet_lite0_int8.tflite` | `efficientdet_lite0_int8.tflite` | 4,602,795 | `0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb` | Verify source/revision, labels, input/output tensor contract, license and device tests. |
| `Vision/PoseLandmarkerLite/pose_landmarker_lite.task` | `pose_landmarker_lite.task` | 5,777,746 | `59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a` | Verify task bundle contents, source/revision, license, MediaPipe task compatibility and device tests. |
| `Audio/YAMNet/lite-model_yamnet_tflite_1.tflite` | `lite-model_yamnet_tflite_1.tflite` | 16,096,668 | `141fba1cdaae842c816f28edc4937e8b4f0af4c8df21862ccc6b52dc567993c3` | Verify source/revision, class map, sample-rate/window contract, license and device tests. |
| `Audio/SileroVAD/model.onnx` | `model.onnx` | 2,243,022 | `a4a068cd6cf1ea8355b84327595838ca748ec29a25bc91fc82e6c299ccdc5808` | User identifies this payload as Silero VAD. Verify upstream source/revision, ONNX graph metadata, input/output names and shapes, sample-rate/state contract, license and device tests before runtime activation. |
| `Vision/SigLIP2W8A16/siglip2-onnx-w8a16.zip` | `siglip2-onnx-w8a16.zip` | 1,379,668,374 | `bb6d8bf9864bd6e9f721b8148c180d690e519fd49f0c24dd023e075af18df1e7` | Inspect archive; enumerate image/text encoders, tokenizer and processor files; verify source/license and Qualcomm export compatibility with app ONNX Runtime. Qualcomm AI Hub currently lists SigLIP2 as unsupported on its Mobile chipset catalogue; do not assume QNN acceleration or advertise mobile support until target-device acceptance passes. |
| `Speech/WhisperTinyMultilingual/encoder_model.onnx` | `encoder_model.onnx` | 32,904,992 | `6642befb640f950d4a8cbbd17834d59e7e75f575b81ccf213e06b050623ab1dd` | Verify matching decoder revision, multilingual tokenizer/vocabulary, generation config, license and runtime contract. |
| `Speech/WhisperTinyMultilingual/decoder_model.onnx` | `decoder_model.onnx` | 118,397,483 | `ab79e3f2a9a3d98f159f853a3172120a38af7eb5f7863d706aa7d39c228f009e` | Same paired-model gate; do not route through the existing tiny.en-only decoder/tokenizer. |
| `Language/Granite3.3-2B-Instruct/granite-3.3-2b-instruct-Q4_K_M.gguf` | `granite-3.3-2b-instruct-Q4_K_M.gguf` | 1,545,303,328 | `787cd06d2daea37e4ec85ff29fbc2fff49cd370f71949a6efc57a3db7e12ca10` | **Blocked:** staged LFS SHA differs from the publisher-reported SHA-256 `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`. The selected upstream file is pinned to immutable revision `5696108c96089f29893129f14ab5b1c66c32f3e2`; the importer rejects the staged payload. Replace the LFS object with independently verified official bytes before distribution. |

## Important boundaries

- No runtime registry, Gradle asset-pack module, downloader, feature capability or model activation is changed by this catalogue placement.
- The existing Whisper tiny.en files and implementation are preserved.
- Granite 3.3 2B Instruct is not MADAM's Granite TTM-R2 time-series forecaster.
- YAMNet is audio-event classification, not speech transcription or beat detection.
- The Silero VAD path reflects the owner's identification of the uploaded file; its graph contract and upstream provenance still require verification before runtime activation.
- The LFS hashes verify payload identity, not upstream provenance, model metadata, license or suitability for redistribution.
- Do not ship these weights in a public Play release until the relevant provenance, licensing, runtime, performance and acceptance gates are complete.
