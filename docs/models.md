# Model registry and activation evidence

This document is the maintained compatibility entry point for model-registry contracts. The detailed packaging, asset provenance and distribution rules are in [Media, models and asset distribution](MEDIA_MODELS_AND_ASSETS.md), [the model rights register](MODEL_ASSET_RIGHTS_REGISTER.md), and [the base/optional bundle delivery matrix](MODEL_BUNDLE_AND_DELIVERY_MATRIX.md), and [the repository model provenance records](../Models/MODEL_PROVENANCE_AND_INTAKE.md).

## Canonical model locations

- `Models/` is the repository model catalogue and payload/provenance area.
- `MADAM/models/GraniteTTM/` is the canonical MADAM Granite TTM model location and contains MADAM-specific forecasting artefacts.
- `app/src/main/assets/` and Gradle-generated asset locations contain only the Android payloads declared by the active build configuration.
- Runtime declarations and model activation logic live in `app/src/main/java/com/directorx/editor/engine/`, including `AiToolRequirements`, checksum-pinned `ModelFile` declarations and `BundledModelAssets`.

A catalogue entry or source file is not evidence that a model is bundled, installed, runtime-integrated, enabled or accepted on a target device. A candidate model may be documented before packaging or runtime integration. These states must remain distinct.

## Model activation record

Every model proposed for runtime activation must have an evidence record covering:

1. **Immutable revision** — exact upstream repository and immutable revision, not a moving branch or tag.
2. **SHA-256** — payload and sidecar checksums, verified before use and after download where applicable.
3. **Model-weight licence** — weight-specific licence and redistribution/commercial-use evidence, separate from the runtime library licence.
4. **Input/output tensor contract** — names, types, dimensions, preprocessing, postprocessing and supported runtime operators.
5. **Target-device compatibility** — Android/API level, ABI, accelerator/CPU fallback, memory, thermal and latency evidence.
6. **Capability gate** — explicit provisioning, integrity, runtime initialization, consent (where applicable), inference and release-enable conditions.

A successful checksum proves byte identity only. It does not prove ownership, provenance, commercial-use permission or redistribution rights. A model's presence in this catalogue does not establish that the model is installed.

## Readiness vocabulary

Use these states independently: candidate → source pinned → payload present → checksum verified → provenance reviewed → rights reviewed → runtime-integrated → inference tested → device/quality accepted → enabled.

Do not mark a model runtime-integrated until its runtime declaration, model file, checksum policy and capability gate are connected in source. Do not mark it enabled until the intended release channel has passed the required rights and device acceptance checks.

## Current release posture

The project owner has confirmed authorization for the listed assets. Preserve accurate third-party licence and attribution notices. The exact base-AAB manifest and optional-package manifest are separate; see [MODEL_BUNDLE_AND_DELIVERY_MATRIX.md](MODEL_BUNDLE_AND_DELIVERY_MATRIX.md). Do not infer that all catalogue assets are packaged or runtime-enabled.
