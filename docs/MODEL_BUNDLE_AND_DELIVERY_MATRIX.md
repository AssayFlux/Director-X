# Model bundle and delivery matrix

**Branch:** Alpha  
**Policy:** Keep the verified 17-payload base Android bundle unchanged. Every other model artifact is delivered, if/when enabled, as its own optional model package (or a tightly coupled package for one model's required weights and sidecars). Never add the remaining catalogue to the base AAB by default.

This matrix distinguishes three independent facts:
- **Base AAB** means the payload is explicitly copied by `prepareBundledModelAssets` and checked by `BundledModelAssets`.
- **Optional package** means it is excluded from the base AAB and must be downloaded/imported only after an explicit user action and a size/storage disclosure.
- **Runtime status** says whether the app has a connected inference adapter. A model being in an optional package does not make an unintegrated model usable.

## Base AAB — retained unchanged

The current Gradle manifest contains these 17 payload files:

| Model family | Packaged payloads | Delivery |
|---|---|---|
| Silero VAD | `Audio/SileroVAD/model.onnx` | Base AAB |
| YAMNet | TFLite weights + `yamnet_class_map.csv` | Base AAB |
| EfficientDet-Lite0 | INT8 TFLite detector | Base AAB |
| Pose Landmarker Lite | MediaPipe `.task` bundle | Base AAB |
| Whisper Tiny multilingual | encoder + decoder + pinned tokenizer JSON | Base AAB |
| Selfie Segmenter | TFLite model | Base AAB |
| SAM 2.1 Hiera Tiny | ONNX encoder + decoder | Base AAB |
| Kokoro TTS | ONNX weights + voices + tokens | Base AAB |
| Piper Lessac | ONNX voice + tokens + English lexicon | Base AAB |

The base set is exactly 17 model/sidecar payload files. The app also ships DeepFilterNet as a bundled native AAR/runtime dependency (not one of those 17 loose model files); its tool registry marks it `BUNDLED_DEPENDENCY`. The build verifies non-empty payloads, rejects Git LFS pointer files, and checks pinned SHA-256 digests. Do not add optional model payloads to this list merely because their files exist in `Models/`.

## Optional separate packages — excluded from base AAB

| Model | Current repository artifact / approximate size | Runtime and delivery status |
|---|---|---|
| LaMa-Dilated | `Models/Inpainting/LamaDilated/LamaDilated.onnx`, about 174–183 MB | Runtime engine and checksum-pinned explicit downloader already exist. Keep optional; expose through AI & Project Storage as well as the editor tool. |
| Udnie Fast Neural Style Transfer | `Models/StyleTransfer/Udnie/Udnie9.onnx`, 6.73 MB | Runtime engine and checksum-pinned explicit downloader already exist. Keep optional; expose through AI & Project Storage as well as the editor tool. |
| RIFE v4.9 | `Models/Interpolation/Rife49/Rife49.onnx`, about 21.5 MB | Optional package; use existing frame-interpolation engine/downloader. |
| Real-ESRGAN x4plus | `Models/Upscaling/RealEsrganX4Plus/RealEsrganX4Plus128.onnx`, about 67.2 MB | Optional package; use existing upscaling engine/downloader. |
| MODNet | `Models/Matting/ModNet/ModNetQuantized.onnx` | Optional package; use existing matting engine/downloader. |
| Whisper Tiny English | `Models/Speech/WhisperTinyEn/` encoder, decoder and vocabulary | Not needed as a separate package: the bundled multilingual Whisper runtime already supports English. Keep tiny.en artifacts outside the base AAB and do not expose a duplicate download until a real use case requires a dedicated runtime selector. |
| Granite 3.3 2B Instruct Q4_K_M | `Models/Language/Granite3.3-2B-Instruct/` GGUF, about 1.55 GB | Separate optional local import is now connected in AI & Project Storage. The importer enforces the pinned byte ceiling and SHA-256, stages safely, and exposes remove/status controls. It is never silently downloaded or included in the base AAB; target-device inference and prompt-quality acceptance remain. |
| SigLIP2 W8A16 | Official Qualcomm v0.70.0 archive + pinned tokenizer JSON; contract in `Models/Vision/SigLIP2W8A16/model-contract.json`. | Archive, graph I/O, uint16 quantization, embedded image normalization and multilingual tokenizer source parity verified. Model files/tokenizer are a separate download; QNN runtime + DJL tokenizer live in an on-demand Play feature. **Activation remains gated** until app-level tokenizer parity and physical Snapdragon QNN session tests pass. |
| Granite TTM-R2 | `MADAM/models/GraniteTTM/` | Android ONNX adapter, advisory telemetry sampler, AI & Project Storage import/remove controls and native deterministic fallback are connected. Owner supplies the ONNX export and manifest; the adapter validates revision, graph contract and digest before inference. No automatic download or AAB packaging. Forecast-quality and physical-device acceptance remain. |

The LaMa, Udnie, RIFE, Real-ESRGAN and MODNet engines support separate, checksum-verified downloads through AI & Project Storage. Granite 3.3 supports explicit local GGUF import and llama.cpp CPU inference; Granite TTM-R2 supports owner-supplied ONNX/manifest import and advisory inference with deterministic fallback. Whisper Tiny English is redundant with the bundled multilingual Whisper runtime. Settings is the central place to inspect, import/download, cancel/retry and remove optional packages, while editor tools may retain contextual shortcuts to the same engine state.

## Hard rules for optional packages

1. A package is not listed as **available to download** unless its exact immutable source, file inventory, byte limits, SHA-256 values and weight/sidecar notices are recorded.
2. Show the exact download size and required free-space estimate before starting. Require a user confirmation; respect the Wi-Fi-only preference.
3. Download into app-private storage, use HTTPS, enforce a hard byte ceiling, verify SHA-256 before publishing, and support cancellation/retry without accepting partial files.
4. A model is **ready** only after its runtime's checksum and tensor-contract validation succeeds. File existence alone is not readiness.
5. Removing an optional package must not remove base-AAB assets or project media. Report the actual bytes freed.
6. Do not silently fetch optional packages at app startup, during project open, or as a side effect of enabling an unrelated setting.
7. Keep the current 17 base payloads and their hashes stable unless a separately reviewed change explicitly alters the base bundle.
8. Model licences/notices remain packaged or presented with the relevant optional package; owner authorization does not replace third-party attribution obligations.

## SigLIP2 integration gate

SigLIP2 is not a drop-in ONNX file. The official Qualcomm v0.70.0 ZIP is now pinned by immutable URL, size and SHA-256 in `Models/Vision/SigLIP2W8A16/source.json`; CI independently downloads and validates all eight archive entries. The previous corrupt Git LFS object was removed. Alpha now pins ONNX Runtime 1.30.0 and stages the Qualcomm QNN plugin, QNN runtime, and DJL tokenizer in the `siglip2runtime` Play on-demand dynamic feature (not the base app runtime graph). The feature currently provides dependency isolation, device probing and a tokenizer entry point, but it does not yet download/extract the 1.4 GB model package, create image/text ONNX sessions, implement image preprocessing and embedding similarity, or pass physical Snapdragon inference acceptance. Keep SigLIP2 classified as **BLOCKED** and do not expose a download/activation control until those end-to-end paths are implemented and tested.

## Verification ownership

- Base payload list and hashes: `app/build.gradle.kts`.
- Base extraction/readiness: `BundledModelAssets.kt`.
- Optional download safety: `ModelDownloadManager.kt` and each engine's pinned model declaration.
- Tool-to-model mapping: `AiToolRequirements.kt`.
- Provenance and rights evidence: `Models/MODEL_PROVENANCE_AND_INTAKE.md` and `docs/MODEL_ASSET_RIGHTS_REGISTER.md`.
- Release checks must inspect the final signed AAB, not infer package contents from repository paths.
