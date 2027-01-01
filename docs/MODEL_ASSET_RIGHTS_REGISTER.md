# Model and non-code asset rights register

**Branch:** `Alpha`  
**Reviewed source baseline:** `3937312022de0800ae15b9b3fe7074698499f38f`  
**Owner confirmation:** The project owner has confirmed that the listed assets are authorized for Director X use. This register remains an engineering provenance, integrity and attribution inventory; it is not a separate release-approval gate.

This is an artifact-level provenance and integrity register. The Android bundle is configured in `app/build.gradle.kts` and currently contains 17 model/sidecar payload files. The source build manifest and final signed package must be reconciled for each release. A checksum proves byte identity, not provenance. The project owner's authorization is the basis for including these assets in Director X; preserve the source, licence and attribution records listed below.

## Android bundled payloads

| Asset | SHA-256 | Source/provenance and attribution notes |
|---|---|---|
| Silero VAD `model.onnx` | `a4a068cd6cf1ea8355b84327595838ca748ec29a25bc91fc82e6c299ccdc5808` | Intake record maps to `onnx-community/silero-vad` revision `730bca06348210595fb8cc15f28538707e58abbb` and identifies MIT. Verify exact model card, file mapping and attribution before distribution. |
| YAMNet TFLite | `141fba1cdaae842c816f28edc4937e8b4f0af4c8df21862ccc6b52dc567993c3` | Intake identifies Apache-2.0 TensorFlow model artifact. Preserve copyright and licence notice; verify exact release package. |
| YAMNet class map CSV | `cdf24d193e196d9e95912a2667051ae203e92a2ba09449218ccb40ef787c6df2` | TensorFlow Models revision `2dd332f51fda25f291331af4dca125f5fb9674d6`. Sidecar data needs its own source/licence/attribution check. |
| EfficientDet-Lite0 INT8 | `0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb` | Incoming record maps to Google's pinned MediaPipe asset and Apache-2.0. Verify exact artifact mapping and include attribution. |
| Pose Landmarker Lite task bundle | `59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a` | Incoming record maps to Google's pinned MediaPipe task bundle and Apache-2.0. Verify exact artifact mapping and include attribution. |
| Whisper multilingual encoder | `6642befb640f950d4a8cbbd17834d59e7e75f575b81ccf213e06b050623ab1dd` | Pinned ONNX-community revision `6d4fb5abc94227ee92e43fc5091278851eadf8a0`; upstream Whisper weights are identified as MIT. Verify conversion mapping and notices. |
| Whisper multilingual decoder | `ab79e3f2a9a3d98f159f853a3172120a38af7eb5f7863d706aa7d39c228f009e` | Same pinned revision as encoder. Verify exact file mapping and terms for converted artifact. |
| Whisper tokenizer JSON | `27fc476bfe7f17299480be2273fc0608e4d5a99aba2ab5dec5374b4482d1a566` | Build-fetched from immutable revision; 2,480,466 bytes. Treat as a separate sidecar and include required attribution. |
| SAM 2 Hiera Tiny encoder | `4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5` | Exact checkpoint/revision and ONNX conversion mapping need evidence. Source-code licence alone is insufficient. Owner authorization confirmed; retain exact source and attribution records. |
| SAM 2 Hiera Tiny decoder | `0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247` | Same family; verify exact checkpoint, conversion and weight terms. Owner authorization confirmed; retain exact source and attribution records. |
| MediaPipe Selfie Segmenter TFLite | `191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b` | Exact source revision and file-to-upstream mapping are not fully evidenced. Owner authorization confirmed; retain exact source and attribution records. |
| Kokoro ONNX weights | `e0530c5031c03c5dc957edfc6d72582c2246e9b4566643ff67eeb03610c11641` | Public base model card identifies Apache-2.0, but exact ONNX conversion/revision must be matched. Owner authorization confirmed; retain exact source and attribution records. |
| Kokoro `voices.bin` | `a372c67b056ef0b695c375d39b99630d23fb07ad4c8d87aa32a19a62fca523ad` | Voice/speaker and training-data terms may be separate from base model. Owner authorization confirmed; retain exact source and attribution records. |
| Kokoro `tokens.txt` | `4f31c71282d14af4e926cd12462078fe9d20d00c589e63fe2750a8f56d6d7f7b` | Sidecar source and applicable licence need separate evidence. Owner authorization confirmed; retain exact source and attribution records. |
| Piper Lessac ONNX voice | `96a843df9c4da007e0fc224816cc6020fdc3482b47cb2684b8aab11fec8385ca` | Repository MIT metadata does not settle voice/dataset rights. Pin exact voice revision and review the separate dataset licence. Owner authorization confirmed; retain exact source and attribution records. |
| Piper `tokens.txt` | `87c8ef66eae5473ed0cc0366b3964c736ca6c5f676c979522ea31234e47430b9` | Exact source and licence coverage need evidence. Owner authorization confirmed; retain exact source and attribution records. |
| English US lexicon | `8b67ae549a465eee78f92ecb74644ad90c3c58ce65f19c68baf85878a10ef73a` | Identify source dictionary/lexicon, attribution and database rights. Owner authorization confirmed; retain exact source and attribution records. |

## Other model artifacts

| Artifact | Integrity/provenance record | Disposition |
|---|---|---|
| Granite 3.3 2B Instruct GGUF | SHA-256 `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`; publisher revision `5696108c96089f29893129f14ab5b1c66c32f3e2`. | Enabled as a separate owner-imported optional package with pinned size/SHA-256 validation and llama.cpp CPU inference. Not part of the 17-file base AAB; preserve the upstream model notice. |
| Granite TTM-R2 | SHA-256 `a706726a7eb01bbcb42994b7dcb3c06ea9557898dbae8d480eb04fe8ccb89710`; pinned model-card revision `5b53f7d55d58e6af41957533437d6a1c86c59b61`. | Enabled as an owner-supplied optional ONNX import. Runtime validates the export manifest and digest; model remains outside public auto-download and the base AAB. Forecasts are advisory only; preserve IBM notices. |
| MODNet, LaMa, RIFE, Real-ESRGAN and Udnie | Source and checksum records are stored beside selected artifacts and verified by their downloaders before activation. | Enabled as separate optional packages, not part of the 17-file base bundle. Preserve the upstream model/repository notices recorded for each artifact. |
| SigLIP2 W8A16 | Official Qualcomm AI Hub S3 release v0.70.0; 1,379,668,374 bytes; SHA-256 `bc0706bfc4b4f3f05e3d9d2aa362bf72ef181e5b01979792904423e1503bbe69`; exact URL and member hashes in `Models/Vision/SigLIP2W8A16/source.json`. | Official archive independently downloaded and all 8 ZIP entries decompressed/hashed successfully. Former LFS copy SHA-256 `bb6d8bf9864bd6e9f721b8148c180d690e519fd49f0c24dd023e075af18df1e7` was corrupt and removed from Alpha. Qualcomm's pre-exported W8A16 ONNX profile uses ONNX Runtime 1.30.0, QNN EP 2.5.0 and QAIRT 2.51.0; app uses ORT 1.28.0 and has no QNN EP integration. **Keep runtime/download blocked** pending compatibility, preprocessing/tokenizer and device acceptance. |

## Public-source licence checks — 28 December 2026

These are preliminary source-page observations, not legal opinions and not proof that the exact Alpha binaries were obtained from the cited revisions. Where the exact converted-file provenance is missing, the rights decision remains open.

| Asset family | Public source evidence | What it supports | Remaining gap |
|---|---|---|---|
| SAM 2.1 Hiera Tiny | Meta's [official SAM 2 announcement](https://ai.meta.com/blog/segment-anything-2-video/) states that SAM 2 code and weights are Apache-2.0 and distinguishes the SA-V dataset under CC BY 4.0. | Strong evidence for official SAM 2 model weights. | Map both Alpha ONNX files to the exact checkpoint/revision and conversion toolchain. Confirm that the exact SAM 2.1 checkpoint is covered and preserve notices. |
| Kokoro TTS | The [official Kokoro-82M model card](https://huggingface.co/hexgrad/Kokoro-82M) identifies Apache-2.0 for the base model weights and discusses voice packs separately. | Evidence for the official base weights. | Map the quantized ONNX file to a pinned publisher revision. Review `voices.bin`, `tokens.txt`, phonemizer dependencies and training-data attribution separately. |
| Piper Lessac medium | The [Piper voices repository](https://huggingface.co/rhasspy/piper-voices/tree/main/en/en_US/lessac/medium) identifies MIT repository metadata; its [Lessac model card](https://huggingface.co/rhasspy/piper-voices/blob/refs/pr/31/en/en_US/lessac/medium/MODEL_CARD) points to the Blizzard 2013 dataset under separate terms. | Evidence that repository metadata and dataset terms are distinct. | Pin the exact voice revision and review the dataset licence and trained-voice redistribution scope. Repository MIT metadata alone does not clear the voice. |
| MediaPipe Selfie Segmenter | Google's [MediaPipe Selfie Segmentation model card](https://storage.googleapis.com/mediapipe-assets/Model%20Card%20MediaPipe%20Selfie%20Segmentation.pdf) identifies Apache-2.0; the [MediaPipe source licence](https://github.com/google-ai-edge/mediapipe/blob/master/LICENSE) is separately available. | Evidence for the official model family. | Match the exact Alpha TFLite hash to a pinned Google source revision and prove that it is the corresponding official artifact. |

A publisher licence label is a lead, not proof that a converted or repackaged file is the same artifact. Quantization, ONNX conversion, voice extraction and sidecar packaging do not erase upstream obligations.

## Required evidence for every asset

1. Canonical publisher/source URL and immutable revision or object version.
2. Exact distributed filename, byte size and SHA-256.
3. Model card and exact weight-specific licence text.
4. Commercial-use, redistribution, derivative/conversion and other restrictions.
5. Separate tokenizer, vocabulary, voice, dataset, lexicon and label-map terms.
6. Required copyright, author, dataset, speaker and attribution notices.
7. Packaging mode: bundled, build-fetched, user-downloaded or excluded.
8. Written rights-holder permission where terms are unclear.
9. Qualified reviewer, review date and decision.

## Public repository exposure

The repository is public. Model payloads committed to public Git/LFS history may be downloaded independently of the Google Play release workflow. The production AAB workflow is not a gate on public repository access. Changing visibility or deleting files from the latest tree cannot recall existing clones, forks, caches or downloads.

**Packaging rule:** this register is not a CI/AAB approval gate. The project owner has confirmed authorization for Director X use. Keep exact source/revision and checksum records, and preserve applicable upstream copyright, licence and attribution notices in the distributed package. Assets not currently included in the 17-file Android bundle remain excluded unless separately enabled by engineering.
