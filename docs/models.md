> **Current status — 16 Dec 2026:** The generated capability registry (`scripts/capability_registry.json`) is the source of truth for shipped engine reachability and model gates. This catalogue may contain candidate/planned models; candidate URLs or metadata do not mean weights are bundled, licensed for commercial redistribution, or device-validated. Verify each model's upstream revision, checksum, runtime, weight license and commercial terms before enabling it. See [current repository audit](REPOSITORY_AUDIT_2026-12-16.md).

# Director X: Model Registry

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


Authoritative list of every ML model and native AAR that Director X may fetch or bundle. Pairs with the [ModelDownloadManager](../app/src/main/java/com/directorx/editor/engine/ModelDownloadManager.kt) and is the single reference for F-Droid `NonFreeNet` audits, license review, reproducible build verification, and 16 KB page-size compliance tracking.

**Documentation review:** 2026-12-12 (Alpha source/documentation reconciliation). Historical model hashes and source pins are retained from the last documented inventory; remote bytes were not downloaded or re-hashed during this audit. Runtime activation requirements are recorded in the AI tool activation gate matrix below. The 7 December QA package evidence is not evidence that the current 12 December Alpha candidate passed release packaging or that every remote model hash is valid. Current source sets `checksumRequired = true` for active downloaded models and CI passed the vendored native AAR hash/advisory checks; remote model bytes were not re-downloaded in this audit. QA APK 16 KB alignment passed, but the exact signed release AAB and every delivered split still require validation. Re-run native alignment and exact model checksum verification for the release artifact.

---

## 1. Active models (shipped or scaffolded with download path)

| ID | File | Source URL | SHA-256 pinned | Size | License | NDK aligned for 16 KB? | Used by |
|---|---|---|---|---|---|---|---|
| `whisper.tiny.en.onnx` | `encoder_model.onnx`, `decoder_model.onnx`, `vocab.json` | `https://huggingface.co/onnx-community/whisper-tiny.en/resolve/2575352d61be1bf7225cf8f8b268a4678025fc58/onnx/...` + `/vocab.json` | `encoder_model.onnx`: `8c361b9430a5ef6619ee64b7fe06c725df19f36d508cc8b847064b34a888a3fe`; `decoder_model.onnx`: `14f1d425a4821feeba77cf93eeeaf812ca816f2e3fec382b4f0fa93d29de710e`; `vocab.json`: `f6bd25a65e4e63ca31360e9fb11c7e4f9a391a78385d640acd814092dd6eee4f` | 145.2 MiB total (32,904,992 + 118,395,947 + 999,186 bytes) | MIT (model: Apache-2.0 upstream) | n/a (pure ONNX, no native) | [`WhisperEngine.kt`](../app/src/main/java/com/directorx/editor/engine/whisper/WhisperEngine.kt) |
| `modnet.portrait.quantized.onnx` | `modnet-portrait-quantized.onnx` | `https://huggingface.co/Xenova/modnet/resolve/fa2fa546052fba4c08921230a26cc69a333fca12/onnx/model_quantized.onnx` | `92e49898c3e05a6d7a944fc67a8cb87c4aad754ffb6ebd949528c7d1105fee3a` | ~6.63 MiB (minimum 6,000,000; hard ceiling 7,000,000 bytes) | Apache-2.0 upstream MODNet/Xenova export; preserve notices | n/a (ONNX Runtime Android AAR; native alignment tracked below) | [`VideoMattingEngine.kt`](../app/src/main/java/com/directorx/editor/engine/VideoMattingEngine.kt) |
| `selfie_segmenter.tflite` | `selfie_segmenter.tflite` | `https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite?generation=1683436453600523` | `191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b` | 249,537 bytes (~244 KiB) | Apache-2.0 (Google MediaPipe) | n/a (TFLite via MediaPipe AAR; AAR alignment tracked below) | [`SegmentationEngine.kt`](../app/src/main/java/com/directorx/editor/engine/segmentation/SegmentationEngine.kt) |
| `blaze_face_short_range.tflite` | `blaze_face_short_range.tflite` | `https://storage.googleapis.com/mediapipe-models/face_detector/blaze_face_short_range/float16/latest/blaze_face_short_range.tflite?generation=1682480001393569` | `b4578f35940bf5a1a655214a1cce5cab13eba73c1297cd78e1a04c2380b0152f` | 229,746 bytes (~224 KiB) | Apache-2.0 (Google MediaPipe) | n/a (TFLite via MediaPipe AAR; AAR alignment tracked below) | [`SmartReframeEngine.kt`](../app/src/main/java/com/directorx/editor/engine/SmartReframeEngine.kt) |
| `lama_dilated.onnx` | `lama_dilated.onnx` | `https://huggingface.co/qualcomm/LaMa-Dilated/resolve/ab898502c9bd764a50eb2719a309694b43eae658/LaMa-Dilated.onnx` (Qualcomm AI Hub export of [advimman/lama](https://github.com/advimman/lama)) | `6f9e1d401eb67a63fb1be6c0cf3283d800bf4c20656028f96b044fedc382d762` | 182,781,794 bytes (~174.3 MiB) | Original implementation Apache-2.0; Qualcomm HF metadata: `other`: review NOTICE before release | n/a (ONNX) | [`InpaintingEngine.kt`](../app/src/main/java/com/directorx/editor/engine/InpaintingEngine.kt) |
| `real_esrgan.x4plus_128.onnx` | `real-esrgan-x4plus-128.onnx` | `https://huggingface.co/bukuroo/RealESRGAN-ONNX/resolve/a1f365e2ef85ca5d4c66325e76bc7e26374c9642/real-esrgan-x4plus-128.onnx` | `6a6f4a3d58553d40fdd443d9e5f4b2deb9b52bef1ec2947700fc2167ac876c7d` | 67,160,311 bytes | BSD-3-Clause | n/a (ONNX) | [`UpscaleEngine.kt`](../app/src/main/java/com/directorx/editor/engine/UpscaleEngine.kt) |
| `rife.4.9.onnx` | `rife49.onnx` | `https://huggingface.co/edgetools/rife/resolve/18dcfbe2c349d5922e353708153581d2039c576c/rife49.onnx` | `76e4cef9ab42fa7dd4e8f6e4aba47462051e3faa969e4bca6479784fbab0ac6f` | 21,458,882 bytes (~20.5 MiB) | MIT (model export) | n/a (ONNX) | [`FrameInterpolationEngine.kt`](../app/src/main/java/com/directorx/editor/engine/FrameInterpolationEngine.kt) |
| `fast_nst.udnie_9.onnx` | `udnie-9.onnx` | `https://huggingface.co/onnxmodelzoo/udnie-9/resolve/ab74109f694dc8117f5e39a8571ac53bf83618f6/udnie-9.onnx` | `8656b6ce7dec8f22ee13c2d557d6b67bd6f550dde88d0f2e7c9972aeb765cc0d` | 6,728,029 bytes | BSD-3-Clause (model weights; see ONNX Model Zoo / PyTorch example license) | n/a (ONNX) | [`StyleTransferEngine.kt`](../app/src/main/java/com/directorx/editor/engine/StyleTransferEngine.kt) |
| `sam2.1.hiera_tiny.encoder_decoder` | `encoder.onnx` + `decoder.onnx` | `https://huggingface.co/cstr/sam2.1-hiera-tiny-ONNX/resolve/faf41b83f58802f81d241f941bc71490799871bc/` | encoder: `4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5`; decoder: `0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247` | 130,129,714 bytes total | Apache-2.0 | n/a (ONNX) | [`TapToSegmentEngine.kt`](../app/src/main/java/com/directorx/editor/engine/TapToSegmentEngine.kt) |
| `deep_filter_mobile_model` | `res/raw/deep_filter_mobile_model` bundled inside `io.github.kaleyravideo:android-deepfilternet:0.0.8` | `https://repo.maven.apache.org/maven2/io/github/kaleyravideo/android-deepfilternet/0.0.8/android-deepfilternet-0.0.8.aar` (tag `v0.0.8`, commit `42ea9b786babf7d67008a81cf25257b4735e4127`) | model file: `5600b6857117ecc7cf460b8ec4841963bfa6d718921d424d42dea5d3d37a8c32`; AAR: `6566a208fe476a71b20558f92d93a1c0db49fd93b36fcdaea17a10260189d167` | 7,984,565 bytes (~7.6 MiB) model; 26,947,678 bytes AAR | Apache-2.0 for Kaleyra AAR; upstream DeepFilterNet code/weights are MIT or Apache-2.0 at user option | n/a for model bytes; native AAR alignment tracked below | [`NoiseReductionEngine.kt`](../app/src/main/java/com/directorx/editor/engine/NoiseReductionEngine.kt) |

## Kokoro Pro voice generation — integration gate

**Status: NOT INTEGRATED.** Director X currently uses Android system TextToSpeech. No Kokoro inference adapter, Kotlin G2P frontend, Kokoro model/voice download registration, Pro execution gate, or Android synthesis acceptance test is shipped.

### Preferred investigation path (not yet approved for production)

The most promising low-duplication route is to use the ONNX Runtime already bundled by Director X (`onnxruntime-android:1.28.0`) rather than add a second TTS runtime:

| Component | Candidate pin | Published size | License / conditions | Status |
|---|---|---:|---|---|
| Kokoro ONNX model | `onnx-community/Kokoro-82M-v1.0-ONNX`, repository commit `4685882`, file `onnx/model_q8f16.onnx` | 86 MB | Apache-2.0 model card | Candidate; exact file SHA-256 and Android graph compatibility still to verify |
| English voice assets | Same repository commit, individual `voices/*.bin` files | ~522 KB per voice | Review the upstream model/voice notices and attribution before shipping | Candidate; start with a small English voice set and download voices on demand |
| English G2P frontend | Leokani G2P 1.3.0, source commit `df8bc119c0b45bc8bf885b1f5f8a6c19f3dee82c`, micro variant | ~10.2 MB across five files | Code: MIT. ONNX weights, lexicon and goldens: CC BY 4.0; attribution required: “Leokani G2P by Milliwatt Labs (milliwattlabs.com)” | Candidate; Kotlin port and exact golden parity are not yet tested |

The ONNX Community model page documents the `model_q8f16.onnx` variant, 24 kHz output, a 512-token context with up to 510 phoneme tokens, and separate voice embeddings. The English ONNX conversion currently exposes 28 English voices. The original Kokoro v1.0 model describes a broader eight-language, 54-voice set, but that must not be confused with the currently inspected English ONNX conversion. Initial integration should therefore be explicitly English-only; Android system TTS remains the fallback for other languages until their G2P, voice assets and quality are independently validated.

Leokani is a possible way to avoid bundling eSpeak-NG for English. Its upstream-published evaluation reports strong held-out sentence agreement, but also weaker results for rare words, names and numbers. Those figures are upstream claims, not Director X acceptance evidence. Port its normalizer, dictionary, number handling and ONNX inference to Kotlin; reproduce its published golden tests before using it in production.

### Wrapper not selected

The inspected community `kokoro-android` wrapper is not the default integration choice:
- Its published README documents an arm64-only Android binary, which does not cover the repository's full emulator/device ABI matrix.
- Its phonemizer includes eSpeak-NG, whose separate GPL-3.0 licensing needs careful compatibility review against this repository's custom licensing terms.
- Its README describes the Pro binary as a separate distribution, so the public AAR must not be mistaken for a redistributable Pro package.
- Its ONNX Runtime dependency is older than Director X's pinned runtime and requires an explicit compatibility test.

Do not add this wrapper, its Pro binary, or an eSpeak-NG native library to Director X without a documented license decision and ABI/runtime verification.

### Required implementation and acceptance evidence

1. Pin the exact model and voice files, download them on demand, and verify full SHA-256 digests before activation. Do not bundle the 86 MB model in Free or Plus APKs.
2. Port the selected English G2P frontend to Kotlin and reproduce the upstream golden corpus. Add explicit tests for numbers, dates, emails, punctuation, long text, uncommon names and the 510-token boundary.
3. Implement a dedicated `KokoroTtsEngine` on the existing ONNX Runtime. Validate input tensor names/shapes, voice style-vector indexing, output sample rate, WAV encoding and deterministic cleanup against the exact pinned graph.
4. Keep inference off the UI thread. Add cancellation, progress, serialization of concurrent synthesis, low-memory handling, corrupted/missing-file recovery, offline operation and model/voice deletion tests.
5. Add voice selection and preview to the existing TTS panel. Keep Android system TTS as the fallback for unsupported languages and devices.
6. Add a dedicated Pro entitlement for Kokoro and enforce it at both the UI entry point and engine invocation. While Billing is deferred, production installs remain fail-closed as Free; QA entitlement grants must be test-only.
7. Verify real synthesis on representative arm64 devices, memory/thermal behaviour, output duration and audio quality. Test the actual audio clip insertion and subsequent project save/reopen/export path.
8. Add all model, voice, G2P, dictionary and third-party notices to the model registry and generated OSS notices.

Until every gate above passes, describe Kokoro Pro TTS as planned/not integrated, not as an available feature.
## 2. Native AARs (bundled or planned): 16 KB compliance gates

Every native AAR shipped with Director X must pass the repository's 16 KB page-size checks. Verify ELF segment alignment with `python scripts/check_16kb_alignment.py app/build/outputs/apk/qa/app-arm64-v8a-qa.apk` and APK packaging with SDK Build Tools `zipalign -c -P 16 -v 4 <apk>` before each release. The local release artifact gate repeats these checks for every packaged ABI.

| AAR | Status | Source | 16 KB aligned? | License | Notes |
|---|---|---|---|---|---|
| `onnxruntime-android:1.28.0` | Bundled today | Microsoft / Maven Central | ✅ Verified 2026-10-05 with `scripts/check_16kb_alignment.py` and `zipalign -P 16` on the arm64-v8a and x86_64 APKs. | MIT | 1.28.0 fixes a silent encoder miscompute on Snapdragon 8 Elite Gen 5 and adds 0.9 to 1.5 MB per ABI. 1.29.0 and 1.30.0 add 3.8 to 6.2 MB per ABI, over the 2 MiB per-ABI budget, so they stay held. Re-verify on every ORT bump. |
| `mediapipe-tasks-vision:1.0.0` | Bundled today | Google / Maven Central | ✅ The current QA package passes `scripts/check_16kb_alignment.py` and `zipalign -P 16`. | Apache-2.0 | Provides `libmediapipe_tasks_jni.so`; re-run the native package gate on every MediaPipe update. |
| `lottie-compose:6.7.1` | Bundled today | Airbnb / Maven Central | n/a (pure Kotlin) | Apache-2.0 | Version-pinned in the catalog and covered by the dependency freshness probe. |
| `media3-effect-lottie:1.11.1` | Bundled today | `androidx.media3:media3-effect-lottie:1.11.1` from Google Maven | n/a (pure Kotlin; no native libraries) | Apache-2.0 | Used by `Media3LottieTextureOverlay` for non-HDR finite-window title overlays, with the legacy shader retained for HDR and over-long windows. |
| `sherpa-onnx-1.13.2.aar` | Targeted (A.1) | [GitHub release asset](https://github.com/k2-fsa/sherpa-onnx/releases) | ⚠ Verify per AAR release: Sherpa-ONNX 1.12.28+ targets NDK r27. | Apache-2.0 | Distributed via GitHub release assets, not Maven Central. Must be vendored into `app/libs/` or fetched via PAD. |
| `ffmpeg-kit-next-9.0.2.aar` / FFmpeg 9.0.2 | Active source-pinned native dep | Vendored build from `arthenica/ffmpeg-kit-next@9f04bf1e3c97def70b98e198cb80a57b43ef5b45`; exact recipe and component revisions in `third_party/ffmpeg-kit-next/native-lock.json` | Five Android build targets; 16 KB LOAD alignment verified for arm64-v8a and x86_64 | LGPL-3.0-or-later build; x264 is not included and the GPL build flag is disabled; source/advisory reconciliation recorded 2026-11-21; native binary reachability verification remains required | The recorded artifact is 62,703,876-byte AAR with SHA-256 `44e96b4cb4a1b35e7a38d8cdc1a9707aaae17fffd83cee7f1da56663bd87b2f6`; CI generates native SBOMs and checks resolved advisory floors. The advisory reconciliation is not an independent binary security certification. |
| `android-deepfilternet:0.0.8` | Active native dep (A.2 / R6.6) | `io.github.kaleyravideo:android-deepfilternet:0.0.8` (Maven Central) | ✅ AAR preflight verified 2026-05-17: arm64-v8a and x86_64 `libdf.so` pass `scripts/check_16kb_alignment.py`; debug APK re-verified after integration with 32 OK, 40 skipped, 0 misaligned. | Apache-2.0 | Bundled-model variant includes `res/raw/deep_filter_mobile_model` (~7.6 MiB), `NativeDeepFilterNet`, 48 kHz mono PCM API, and `libdf.so` for arm64-v8a / armeabi-v7a / x86 / x86_64. |
| `librife.so` + RIFE v4.6 NCNN model | Planned (A.4) | [`nihui/rife-ncnn-vulkan`](https://github.com/nihui/rife-ncnn-vulkan) | ⚠ Self-build with NDK r28+ required | MIT (model: paper authors) | Vulkan-only; arm64-v8a only. ABI split required. |
| `com.google.oboe:oboe:1.9.0` | Planned (A.10) | Maven Central | ⚠ Verify on first integration: arm64 native blob ~700 KB | Apache-2.0 | High-quality sinc resampler for 44.1↔48 kHz mixing. Scaffold + reflection probe + output-frame estimator land 2026-05; runtime path waits for the dep wiring. |

### Still-image HDR metadata tracked outside model downloads

Ultra HDR and ISO 21496-1 gain-map metadata are media-format capabilities, not
ML models, but they affect export confidence and source compatibility. Android
14 introduced `Bitmap.hasGainmap()` for Ultra HDR detection; Android 15 can
encode/decode ISO 21496-1 metadata for JPEG `Bitmap` objects; Android 16 adds
`Gainmap.getGainmapDirection()` so apps can distinguish the legacy SDR-base +
HDR-gainmap direction from the HDR-base + SDR-gainmap direction.

| Variant | Android evidence | Director X status |
|---|---|---|
| Ultra HDR v1 / SDR base + HDR gain map | `Gainmap.GAINMAP_DIRECTION_SDR_TO_HDR` means applying the gainmap to an SDR base produces HDR. Older Android 14/15 gainmap images are treated as this direction when the direction API is unavailable. | `MediaImportEngine` records `SourceHdrFormat.ULTRA_HDR_GAIN_MAP`; ExportSheet shows the Ultra HDR source chip through color confidence. |
| ISO 21496-1 v2-style HDR base + SDR gain map | Android 16 `Gainmap.GAINMAP_DIRECTION_HDR_TO_SDR` means the base image is HDR and applying the gainmap produces SDR. | R6.12a records `SourceHdrFormat.ULTRA_HDR_HDR_BASE_GAIN_MAP` during import and persists it through autosave via the existing `hdrFormats` list. |
| HEIC/JPEG still-frame export with gain map | Android's Ultra HDR format guidance says apps that encode/decode JPEG files with gain maps should support both Ultra HDR v1 and ISO 21496-1 metadata and prefer ISO metadata when both are present. | R6.12b remains open. Frame capture currently exports ordinary stills; gain-map HEIC/JPEG writing needs a dedicated encode path and device/API tests. |

## 3. Targeted future models (Round 5 / 6 plans)

These models are *named in the roadmap* but not yet fetched at runtime. They get their own row in §1 when they ship.

| Roadmap ID | Model | Source | Approx. size | Tier policy |
|---|---|---|---|---|
| A.1 / R6.8 | Moonshine v2 Tiny EN (Sherpa-ONNX) | https://github.com/k2-fsa/sherpa-onnx/releases | ~33 MB | Default English ASR; Sherpa-ONNX target. |
| A.1 / R6.8 | Whisper Tiny multilingual (Sherpa-ONNX bundle) | https://github.com/k2-fsa/sherpa-onnx/releases | ~100 MB | Default multilingual fallback. |
| A.1 / R6.8 | Whisper Large V3 Turbo (ONNX) | https://huggingface.co/onnx-community/whisper-large-v3-turbo | ~800 MB (FP16) | Premium-tier multilingual; gated on ≥6 GB RAM + premium-models setting (codified as `SherpaAsrEngine.ModelVariant.WHISPER_LARGE_V3_TURBO_MULTILINGUAL` with `requiresPremiumTier = true`, `minimumRamMb = 6_144`). |
| A.6 | MODNet portrait matting (quantized ONNX) | https://huggingface.co/Xenova/modnet/resolve/fa2fa546052fba4c08921230a26cc69a333fca12/onnx/model_quantized.onnx | `92e49898c3e05a6d7a944fc67a8cb87c4aad754ffb6ebd949528c7d1105fee3a` | ~6.63 MiB (re-verify exact bytes before activation) | Apache-2.0 upstream MODNet/Xenova export; retain attribution and notices. Explicit download; pending runtime/parity/device validation. |
| A.5 | Real-ESRGAN x4plus ONNX (FP32 candidate) | https://huggingface.co/thisismert/real-esrgan-onnx/resolve/238b42ef61dcf2cd2c8b3632208ae29b847f194d/onnx/RealESRGAN_x4plus.onnx (export of official x4plus weights; upstream source release v0.1.0) | 67.1 MB (published rounded size) | Candidate only; model card declares BSD-3-Clause. The model card publishes hashes for the source `.pth` weights, not for this ONNX export; no verified ONNX SHA-256 is currently recorded. Independently download and hash the exact ONNX file before activation. Input `input` float32 NCHW RGB 0..1; output `output` float32 RGB at 4x. Must independently download/re-hash and validate graph/runtime before moving to §1. |
| A.7 / R6.4 | SAM 2.1 Hiera Tiny ONNX | https://huggingface.co/onnx-community/sam2.1-hiera-tiny-ONNX | ~160 MB model + 96 MB state cache | Premium-tier; ≥6 GB RAM. SAM 3 / SAM 3.1 is a watch item only (R6.4); upstream has no Tiny ONNX export yet. |
| A.7 fallback | MobileSAM ONNX | https://github.com/ChaoningZhang/MobileSAM | ~10 MB model + 24 MB state cache | Small-device fallback. |
| A.8 | Piper TTS voices (via Sherpa-ONNX) | https://github.com/rhasspy/piper | 15 to 65 MB per voice | Per-voice opt-in download. |
| A.11 | AnimeGANv2 + Fast Neural Style Transfer | https://github.com/TachibanaYoshino/AnimeGANv2 + https://github.com/yakhyo/fast-neural-style-transfer | 6 to 9 MB per style | Per-style opt-in. |
| A.4 | RIFE v4.6 NCNN model | https://github.com/nihui/rife-ncnn-vulkan | ~7 to 10 MB | Pairs with `librife.so` (see §2). |
| C.1 | Demucs htdemucs (audio stem separation) | https://github.com/facebookresearch/demucs | ~80 MB | STFT pre/post pipeline is the non-trivial part; see R6.5 note in ROADMAP. |
| C.5 / R6.7 | MADLAD-400 3B (Q4, mobile) | https://huggingface.co/google/madlad400-3b-mt | ~1.5 GB (Q4) | 419 languages; replaces NLLB-200 target. |
| C.5 / R6.7 | Mozilla Bergamot models | https://browser.mt/ | varies (~100 MB per pair) | Per-language-pair download; Firefox offline translation models. |

## 4. Planned cloud-only providers (not currently integrated)

The following table is a requirements and roadmap inventory, **not a list of working cloud integrations**. `GenerativeVideoPolicy.kt` and `HybridAiRouter` define policy/routing contracts, but no production cloud provider adapter is currently registered. The router therefore has no cloud implementation to execute. Do not advertise these entries as available features until a real adapter, settings consent flow, privacy review, error/offline handling, and integration tests are implemented.

The on-device model/engine rows elsewhere in this document (for example Whisper transcription, MediaPipe segmentation, ONNX inference, and DeepFilterNet audio denoising) describe separate local engine integrations. They are not evidence that a pluggable `OnDeviceAiProvider` implementation is registered in `HybridAiRouter`.

Each future provider must disclose destination, upload size, retention policy, and collect explicit consent before any cloud call.

| Provider | Use case | Tier | Notes |
|---|---|---|---|
| Wan 2.2 | Text-to-video / image-to-video | Generative (R5.2d) | Server-side only. |
| HunyuanVideo | Text-to-video | Generative (R5.2d) | Server-side only. |
| VideoCrafter2 | Text-to-video | Generative (R5.2d) | Server-side only. |
| MuseTalk / LatentSync | Lip-sync (supersedes Wav2Lip) | Generative (R6.18) | Diffusion-based, GPU-heavy. Licenses CC-BY-NC for MuseTalk. |
| ProPainter | Long-span object removal beyond LaMa | A.12 | Self-hostable; requires server. |

## 5. Anti-Feature posture (F-Droid `NonFreeNet`)

Director X's F-Droid build (R5.6b) must declare `NonFreeNet` for any model fetched from a non-free CDN. Today, Hugging Face, GitHub release assets, MediaPipe `storage.googleapis.com`, and Sonatype are all acceptable. Vendor-locked endpoints (Qualcomm AI Hub model assets behind login, Apple model distribution) trigger `NonFreeNet` and must be opt-in or removed from the F-Droid track.

| Source domain | F-Droid status |
|---|---|
| `huggingface.co` | OK (open-license model hosting; verify model license per row) |
| `github.com/.../releases/download/` | OK |
| `storage.googleapis.com/mediapipe-models/` | OK (open redistribution per Google MediaPipe terms) |
| `central.sonatype.com` / Maven Central | OK |
| Qualcomm AI Hub (login-walled) | **NonFreeNet**: gate to opt-in only |

## 6. AI tool activation gate matrix

This matrix is the implementer-facing gate between `AiToolRequirements` and the
model registry above. A tool may show `MODEL_DOWNLOAD_REQUIRED` or `READY` only
when it maps to a §1 active model/dependency row and the runtime/build path has
an explicit checksum behavior. Planned rows in §2/§3 stay
`DEPENDENCY_MISSING` until exact bytes, SHA-256 pins, license posture, delivery
mode, and F-Droid posture are recorded here and in code.

| Tool ID | Registry source | Delivery mode | F-Droid posture | Runtime checksum behavior | Activation status |
|---|---|---|---|---|---|
| `auto_captions` | §1 `whisper.tiny.en.onnx` | Explicit `ModelDownloadManager` download from Hugging Face revision `2575352d61be1bf7225cf8f8b268a4678025fc58` | OK | `checksumRequired = true` for encoder, decoder, and vocab; SHA-256 pins in §1 | `MODEL_DOWNLOAD_REQUIRED` |
| `remove_bg` | §1 `selfie_segmenter.tflite` | Explicit `ModelDownloadManager` download from MediaPipe GCS generation `1683436453600523` | OK | `checksumRequired = true`; SHA-256 pin in §1 | `MODEL_DOWNLOAD_REQUIRED` |
| `object_remove` | §1 `lama_dilated.onnx` | Explicit `ModelDownloadManager` download from the public Qualcomm Hugging Face revision | OK with NOTICE/license review | `checksumRequired = true`; SHA-256 pin in §1 | `MODEL_DOWNLOAD_REQUIRED` |
| `denoise` | §1 `deep_filter_mobile_model` plus §2 `android-deepfilternet:0.0.8` | Bundled Maven AAR dependency | OK | Model-file and AAR SHA-256 pins documented in §1; build/release artifact checks cover packaged bytes | `READY` |
| `ai_background` | §1 `modnet.portrait.quantized.onnx` | Explicit `ModelDownloadManager` download from Xenova repository revision `fa2fa546052fba4c08921230a26cc69a333fca12` | Apache-2.0; preserve MODNet and Xenova notices | `checksumRequired = true`; exact SHA-256 in §1; ONNX input/output names and 512×512 NCHW tensor contract checked at session/inference time; physical-device acceptance remains a release gate | `MODEL_DOWNLOAD_REQUIRED` |
| `ai_stabilize` | Built-in Director X offline motion analysis; no downloaded model or native AAR | Built in | OK | Not applicable. The tool uses platform frame extraction and app code. | `READY` |
| `ai_style_transfer` | §1 `fast_nst.udnie_9.onnx` | Explicit download; Udnie style only | OK (BSD-3-Clause model weights) | Mandatory SHA-256 verified before ONNX load | `MODEL_DOWNLOAD_REQUIRED` |
| `video_upscale` | §1 `real_esrgan.x4plus_128.onnx` | Explicit download | OK (BSD-3-Clause) | Mandatory SHA-256 verified before ONNX load | `MODEL_DOWNLOAD_REQUIRED` |
| `frame_interp` | §1 `rife.4.9.onnx` | Explicit download; ONNX Runtime CPU/XNNPACK | OK with model attribution notice | Mandatory SHA-256 verified before ONNX load | `MODEL_DOWNLOAD_REQUIRED` |
| `tap_segment` | §1 `sam2.1.hiera_tiny.encoder_decoder` | Explicit download of encoder + decoder | OK (Apache-2.0) | Mandatory SHA-256 verified for both graphs before ONNX load; app uses sampled image-mode SAM masks plus block-matching keyframes, not SAM2 video memory | `MODEL_DOWNLOAD_REQUIRED` |
| `stem_separation` | §3 Demucs planning row | Dependency not bundled | OK with model-weight review | Blocked until htdemucs export bytes, SHA-256, and STFT pre/post runtime path are documented | `DEPENDENCY_MISSING` |
| `voice_clone` | §3 Sherpa-ONNX / voice-clone planning row | Dependency not bundled | Review required for voice model terms and consent copy | Blocked until model bytes, SHA-256, consent gate, and runtime enrollment path are documented | `DEPENDENCY_MISSING` |
| `tts_offline` | §3 Piper/Sherpa planning row | Dependency not bundled | Review required per voice because Piper is MIT but eSpeak voice stack has GPL considerations | Blocked until each voice pair has source locator, SHA-256, and license disclosure | `DEPENDENCY_MISSING` |
| `caption_translate` | §3 MADLAD-400 / Bergamot planning rows | Dependency not bundled | OK with license review and per-language download disclosure | Blocked until chosen model/pair bytes, SHA-256, size, and delivery mode are pinned | `DEPENDENCY_MISSING` |
| `generative_video` | §4 cloud-only providers | Cloud only | NonFreeNet / opt-in only | Not applicable to local checksum; provider, destination, upload size, and retention disclosure are required before any call | `DEPENDENCY_MISSING` |
| `lip_sync` | §4 cloud-only providers | Cloud only | NonFreeNet / opt-in only | Not applicable to local checksum; provider/license review and explicit upload consent are required before any call | `DEPENDENCY_MISSING` |

## 7. Reproducible build pin requirements

For reproducibility (R5.6c), every entry above with a download URL must also record:
- **Source URL** (column 2)
- **SHA-256 of the exact bytes we will load** (column 4)
- **Approximate size** for the user disclosure sheet (column 5)
- **License** for the LICENSE/NOTICE shipping requirement (column 6)

The previous 2026-08-23 review recorded every §1 active model row has an exact source locator and SHA-256 pin that is also wired through `ModelDownloadManager.ModelFile(checksumRequired = true)` or a documented build-artifact checksum path. `app/src/test/java/com/directorx/editor/engine/ModelRegistryDocumentationTest.kt` fails the JVM test suite if §1 reintroduces `TBD` checksum placeholders, malformed SHA-256 values, floating active URLs, or an AI tool gate matrix that omits a registered tool.

Future rows in §3 remain planning targets only. They must move into §1 with a public source locator, exact SHA-256, size disclosure, license posture, PAD/F-Droid decision, and runtime checksum wiring before any corresponding Tier A engine activates.
