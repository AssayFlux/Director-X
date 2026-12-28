# Model and non-code asset rights register — Alpha

**Source baseline:** `Alpha` at `6ce0cd4eca78f1386d54db5ef74748c648996561`  
**Review date:** 28 December 2026  
**Decision:** **NOT CLEARED FOR PUBLIC REDISTRIBUTION**

This register enumerates the Android model payloads in `app/build.gradle.kts:prepareBundledModelAssets`, including the tokenizer fetched during the build. It separates byte-integrity/provenance evidence from rights approval. A matching SHA-256 proves identity only. Do not treat a runtime integration, local model readiness, model-card link, or upstream software license as permission to redistribute model weights.

## Android package payloads

| Payload / family | Integrity and provenance evidence in Alpha | Rights / attribution status | Release disposition |
|---|---|---|---|
| Silero VAD `model.onnx` | SHA-256 `a4a068cd6cf1ea8355b84327595838ca748ec29a25bc91fc82e6c299ccdc5808`; exact match to `onnx-community/silero-vad` revision `730bca06348210595fb8cc15f28538707e58abbb`. | Incoming asset record identifies MIT. Preserve exact model/source attribution and license; verify pinned upstream model card and terms before shipping. | Provenance recorded; release rights sign-off still required. |
| YAMNet `lite-model_yamnet_tflite_1.tflite` | SHA-256 `141fba1cdaae842c816f28edc4937e8b4f0af4c8df21862ccc6b52dc567993c3`; incoming asset record identifies the Apache-2.0 TFLite artifact. | Preserve upstream Apache-2.0 copyright/license and model attribution. | Provenance recorded; include full notice and verify final bundle. |
| YAMNet `yamnet_class_map.csv` | SHA-256 `cdf24d193e196d9e95912a2667051ae203e92a2ba09449218ccb40ef787c6df2`; TensorFlow Models revision `2dd332f51fda25f291331af4dca125f5fb9674d6`. | Sidecar is a separately copied data file. Verify the exact upstream license and required attribution, not just the model's license. | Separate sidecar review required. |
| EfficientDet-Lite0 INT8 | SHA-256 `0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb`; incoming asset record identifies Google's pinned MediaPipe asset and Apache-2.0. | Preserve Google/MediaPipe upstream attribution and Apache-2.0 notice. | Provenance recorded; verify final package notice. |
| Pose Landmarker Lite task bundle | SHA-256 `59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a`; incoming asset record identifies Google's pinned MediaPipe task bundle and Apache-2.0. | Preserve Google/MediaPipe upstream attribution and Apache-2.0 notice. | Provenance recorded; verify final package notice. |
| Whisper multilingual encoder | SHA-256 `6642befb640f950d4a8cbbd17834d59e7e75f575b81ccf213e06b050623ab1dd`; pinned `onnx-community/whisper-tiny` revision `6d4fb5abc94227ee92e43fc5091278851eadf8a0`. | Incoming asset record identifies OpenAI Whisper weights and MIT. Preserve the exact upstream license/attribution and any ONNX conversion notices. | Provenance recorded; verify package notice. |
| Whisper multilingual decoder | SHA-256 `ab79e3f2a9a3d98f159f853a3172120a38af7eb5f7863d706aa7d39c228f009e`; same pinned revision as encoder. | Same family as encoder, but confirm the pinned model card and redistribution terms for this exact file. | Provenance recorded; verify package notice. |
| Whisper tokenizer JSON | 2,480,466 bytes; SHA-256 `27fc476bfe7f17299480be2273fc0608e4d5a99aba2ab5dec5374b4482d1a566`; fetched at build time from the immutable Whisper revision. | Treat tokenizer as a separate model sidecar. Verify the source repository's license and attribution are covered in the distribution. | Integrity pinned; separate sidecar review required. |
| SAM 2 Hiera Tiny encoder | SHA-256 `4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5`. | Exact checkpoint provenance, weight license, and redistribution/commercial-use terms must be attached to this artifact. Do not infer from SAM2 source-code license alone. | **Rights review required.** |
| SAM 2 Hiera Tiny decoder | SHA-256 `0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247`. | Same model family but separately verify both files and the pinned checkpoint/model card. | **Rights review required.** |
| MediaPipe Selfie Segmenter TFLite | SHA-256 `191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b`. | Exact source revision, license and redistribution permission are not fully evidenced in the reviewed intake table. | **Rights review required.** |
| Kokoro TTS ONNX weights | SHA-256 `e0530c5031c03c5dc957edfc6d72582c2246e9b4566643ff67eeb03610c11641`. | Identify exact model publisher/revision, weight license, voice/dataset rights and commercial redistribution terms. | **Rights review required.** |
| Kokoro `voices.bin` | SHA-256 `a372c67b056ef0b695c375d39b99630d23fb07ad4c8d87aa32a19a62fca523ad`. | Voice packs may carry speaker, dataset, performer or separate model terms. Verify each included voice and its redistribution scope. | **Rights review required.** |
| Kokoro `tokens.txt` | SHA-256 `4f31c71282d14af4e926cd12462078fe9d20d00c589e63fe2750a8f56d6d7f7b`. | Verify tokenizer/sidecar provenance and the license applicable to this exact file. | **Rights review required.** |
| Piper TTS ONNX weights | SHA-256 `96a843df9c4da007e0fc224816cc6020fdc3482b47cb2684b8aab11fec8385ca`. | Identify exact voice/model name, publisher, dataset/voice license, model license and commercial redistribution terms. | **Rights review required.** |
| Piper `tokens.txt` | SHA-256 `87c8ef66eae5473ed0cc0366b3964c736ca6c5f676c979522ea31234e47430b9`. | Verify exact sidecar source and license coverage. | **Rights review required.** |
| English US lexicon | SHA-256 `8b67ae549a465eee78f92ecb74644ad90c3c58ce65f19c68baf85878a10ef73a`. | Identify source dictionary/lexicon, attribution, database rights and license. | **Rights review required.** |

## Other model artifacts not in the 17-file Android bundle

- **Granite 3.3 2B Instruct GGUF:** `Models/Language/Granite3.3-2B-Instruct/granite-3.3-2b-instruct-Q4_K_M.gguf`; SHA-256 `ac71e9e32c0bea919b409c5918f69ca74339854b0319c5065e4e9fb6d95c4852`; pinned IBM publisher revision `5696108c96089f29893129f14ab5b1c66c32f3e2`. It is not listed in the Gradle bundled asset include list. Verify the model card/license and distribution method before enabling downloads or shipping it.
- **Granite TTM-R2:** `MADAM/models/GraniteTTM/model.safetensors`; SHA-256 `a706726a7eb01bbcb42994b7dcb3c06ea9557898dbae8d480eb04fe8ccb89710`; pinned model-card revision `5b53f7d55d58e6af41957533437d6a1c86c59b61`. The existing model-specific review is explicitly open. Keep excluded from Android packaging and public redistribution until the review is completed.
- **SigLIP2 W8A16:** incoming record states that source/revision and internal ZIP file list are unverified and the QNN/QAIRT runtime requirements do not match the current app integration. Keep gated; do not ship.

Other optional catalogue weights (including Real-ESRGAN, RIFE, Udnie, ModNet and LaMa) are not in the current 17-file Android bundle. Each still needs exact artifact provenance and a model-weight license review before any public download/redistribution offer.


## Preliminary public-source licence checks — 28 December 2026

**Review method:** public publisher/model-card pages were checked on the date above. These are source-review notes, not legal opinions or proof that the exact Alpha binary was downloaded from the cited revision. Where Alpha's asset intake does not pin the exact source commit or converted-file provenance, the release status remains unresolved.

| Alpha asset | Public source evidence checked on 2026-12-28 | What this supports | Remaining gap / disposition |
|---|---|---|---|
| SAM 2.1 Hiera Tiny encoder and decoder | Meta's official SAM 2 announcement states that SAM 2 code and weights are released under Apache-2.0 and separately states SA-V dataset is CC BY 4.0: https://ai.meta.com/blog/segment-anything-2-video/ | Strong upstream evidence that official SAM 2 weights are Apache-2.0. The announcement also distinguishes model weights from the training dataset licence. | Alpha's two ONNX files still need exact checkpoint revision, conversion source/toolchain and file-to-checkpoint mapping. Confirm the SAM 2.1 checkpoint is covered by the same licence and preserve any applicable notices. Keep release review open until conversion provenance is recorded. |
| Kokoro TTS ONNX weights | Official publisher model card identifies `hexgrad/Kokoro-82M` as Apache-2.0 and explicitly describes Apache-licensed weights for production/personal use: https://huggingface.co/hexgrad/Kokoro-82M | Strong public evidence for the official Kokoro base model weights. | Alpha's quantized ONNX filename/hash must be mapped to a pinned publisher revision and conversion. The model card lists voice packs and training-data attribution separately. Do not automatically apply the base model licence to `voices.bin`, `tokens.txt`, phonemizer dependencies or any separately packaged voice data. Those remain separate reviews. |
| Piper Lessac medium ONNX voice | The `rhasspy/piper-voices` repository page identifies MIT metadata for the voice repository: https://huggingface.co/rhasspy/piper-voices/tree/main/en/en_US/lessac/medium. Its Lessac MODEL_CARD separately points to the Blizzard 2013 dataset and a distinct dataset licence: https://huggingface.co/rhasspy/piper-voices/blob/refs/pr/31/en/en_US/lessac/medium/MODEL_CARD | Evidence that the repository declares MIT and that the voice's training dataset has a separate licence reference. | The Alpha voice file is not pinned to an immutable repository commit in this register. The linked dataset licence must be examined for commercial redistribution and any voice-specific restrictions. Repository MIT metadata alone does not clear the trained voice. Keep release review open. |
| MediaPipe Selfie Segmenter TFLite | Google's MediaPipe Selfie Segmentation model card identifies the authors and Apache License 2.0: https://storage.googleapis.com/mediapipe-assets/Model%20Card%20MediaPipe%20Selfie%20Segmentation.pdf. The official MediaPipe source tree is the referenced original model licence location: https://github.com/google-ai-edge/mediapipe/blob/master/LICENSE | Good evidence that the official Google MediaPipe model is associated with Apache-2.0. | Alpha's exact TFLite SHA still needs a pinned Google source revision and evidence that this exact payload is the corresponding official model artifact, not a third-party repackaging. Preserve model author attribution and Apache notice. Keep package-level reconciliation open. |

### Public repository exposure — separate from Play Store release

The owner states that this repository is currently public. Model payloads checked into the public Git tree are therefore publicly accessible from the repository itself, independently of whether the signed AAB release workflow is blocked. The production AAB gate does not prevent visitors from cloning or downloading files already present in a public repository.

For any asset whose source licence or redistribution scope is unresolved, this is an existing exposure to assess, not a future-only Play Store risk. Preserve the working copy as requested, but do not describe public-repository availability as rights-cleared. The rights holder must decide whether to obtain written permission or restrict/remove the affected payloads from public repository history and future public refs. A later visibility change or deletion from the latest tree cannot recall existing clones, forks, caches or downloads and does not revoke rights already granted.

### Additional caution

- A publisher's licence label or announcement is a valuable lead, but the exact distributed file must be matched to that publisher's version/revision.
- Quantization, ONNX conversion, repackaging and voice/sidecar extraction do not automatically change or erase upstream licence obligations.
- For Piper Lessac, the voice model card points to a distinct training dataset licence. Do not infer the dataset or trained-voice redistribution scope from the repository-level MIT label.
- For Kokoro, the base model card supports Apache-2.0 for the model weights, but the exact Alpha `voices.bin`, token file and inference/phonemizer dependency graph still need separate review.
- These public-source checks do not close any release gate. The exact release package and its contents must still be reconciled.

## Required evidence to close each row

For every file, attach all of the following to its own record:

1. Canonical publisher/source URL and immutable revision or object version.
2. Exact filename, byte size and SHA-256 for the file actually distributed.
3. Exact model card and weight license text at that revision (not only the source-code repository license).
4. Commercial-use, redistribution, derivative/conversion and hosted-service restrictions.
5. Required copyright, author, dataset, voice/speaker and attribution notices.
6. Sidecar, tokenizer, lexicon, label-map and bundled dataset terms.
7. Whether it is bundled, fetched at build time, downloaded by the app, or only a disabled candidate.
8. Rights-holder approval and legal reviewer/date for the intended distribution model.

**Release gate:** Do not enable distribution of any row marked rights review required. Keep the model disabled or exclude its payload until evidence is complete. No blanket model redistribution permission is asserted by this register.
