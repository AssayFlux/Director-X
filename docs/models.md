# Director X model registry

This page is the index and activation policy for Director X model artifacts. The canonical repository-side catalogue is `Models/`; `X/` is upload staging only.

## Canonical catalogue

Model directories and filenames use PascalCase. Each model directory contains provenance and checksum records.

| Capability | Catalogue directory | Model artifacts |
|---|---|---|
| Speech recognition | `Models/Speech/WhisperTinyEn/` | `WhisperEncoder.onnx`, `WhisperDecoder.onnx` |
| Promptable segmentation | `Models/Segmentation/Sam21HieraTiny/` | `Sam2Encoder.onnx`, `Sam2Decoder.onnx` |
| Person segmentation | `Models/Segmentation/SelfieSegmenter/` | `SelfieSegmenter.tflite` |
| Portrait matting | `Models/Matting/ModNet/` | `ModNetQuantized.onnx` |
| Style transfer | `Models/StyleTransfer/Udnie/` | `Udnie9.onnx` |
| Upscaling | `Models/Upscaling/RealEsrganX4Plus/` | `RealEsrganX4Plus128.onnx` |
| Frame interpolation | `Models/Interpolation/Rife49/` | `Rife49.onnx` |
| Inpainting | `Models/Inpainting/LamaDilated/` | `LamaDilated.onnx` |

See [the detailed catalogue and runtime map](model-assets-integration.md), [the catalogue README](../Models/README.md), and [the X staging integration map](../X/INTEGRATION_MAP.md).

## Runtime and storage policy

- Model weights are not copied into `app/src/main/assets` or `res/raw` and are not bundled into the APK.
- Each Android engine downloads its pinned upstream artifact into its feature-owned app-private `Context.filesDir` location.
- The engine verifies the pinned SHA-256 and applicable size/format constraints before activation.
- Git LFS catalogue copies are provenance/review mirrors; their presence in Git does not install them on a device. Do not replace pinned upstream download URLs with GitHub/LFS URLs without a separately reviewed distribution change.
- The uploaded Whisper `vocab.json` was rejected because it did not match the pinned revision. `WhisperEngine` fetches and verifies the correct vocabulary itself.

## Model acceptance gates

A checksum match proves byte identity with a pinned artifact; it does not prove tensor-contract parity, device performance, licensing approval for redistribution, or physical-device acceptance. Keep capability gates disabled until the following evidence is recorded:

1. Upstream owner, source URL, immutable revision and model-card reference.
2. Exact artifact names, sizes and SHA-256 checksums verified against downloaded bytes.
3. Model-weight licence and redistribution/commercial-use review, separate from source-code licensing.
4. Input/output tensor contract, preprocessing/postprocessing and reference-output parity tests.
5. Runtime/provider and ABI requirements, target-device compatibility, latency and peak-memory measurements.
6. Cancellation, low-memory behavior, corruption recovery and deletion behavior.
7. Required legal notices and acknowledgements.

Use explicit lifecycle states: `candidate`, `exported`, `validated`, `runtime-integrated`, and `enabled`. A catalogue entry alone does not establish that a model is usable or enabled.

## MAAM: Granite TTM-R2

Granite TTM-R2 is a separate optional advisory telemetry predictor owned by MAAM. Keep it under `MAAM/models/GraniteTTM/`; it must not be wired into editor effects or worker admission decisions. See [MAAM model documentation](../MAAM/models/GraniteTTM/README.md) and [MAAM subsystem policy](../MAAM/README.md).

Model-weight redistribution review and physical-device acceptance remain independent release gates, including for MODNet and LaMa.
