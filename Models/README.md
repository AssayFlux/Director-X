# Director X model catalogue

This directory holds the repository-side model catalogue, selected payloads and provenance records. Catalogue presence does not mean an asset is packaged, runtime-loadable, legally cleared or enabled.

## Catalogue families

Current paths include speech (Whisper), language (Granite 3.3 2B), audio (YAMNet/Silero), vision (EfficientDet/Pose), segmentation (SAM2/Selfie Segmenter), matting (MODNet), style transfer (Udnie), upscaling (Real-ESRGAN), interpolation (RIFE) and inpainting (LaMa).

Exact model names, files, source revisions and checksums are recorded alongside the assets. Treat each weight and sidecar separately.

See [model payload provenance and intake records](MODEL_PROVENANCE_AND_INTAKE.md) and the [artifact-level rights register](../docs/MODEL_ASSET_RIGHTS_REGISTER.md) for current source, checksum and release-review evidence.

## Enablement requirements

Before enabling or distributing an asset, record immutable upstream source/revision, complete payload inventory, SHA-256, weight/sidecar-specific terms, attribution, preprocessing/postprocessing, tensor contract, runtime/delegate compatibility, memory budget and target-device tests.

A checksum proves byte identity only. A source-code licence does not automatically cover model weights, tokenizer files, voices, lexicons, class maps or datasets.

Current Android packaging is defined by `app/build.gradle.kts` and verified against the built artifact. See [models and assets](../docs/MEDIA_MODELS_AND_ASSETS.md).
