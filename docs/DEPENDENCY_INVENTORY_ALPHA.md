# Resolved dependency inventory — Alpha

The Code Quality workflow generates a complete Markdown inventory from the Gradle `releaseRuntimeClasspath` notice registry. The generator is `scripts/generate_runtime_dependency_inventory.py`; CI writes the output to:

`app/build/reports/runtime-notices/DEPENDENCY_INVENTORY.md`

The JSON source is `app/build/reports/runtime-notices/runtime-notices.json`. Both are included in the workflow's diagnostic artifact when generated. The report is tied to the exact commit shown inside it.

## Last available runtime snapshot

The latest captured runtime-notice report before the current verification fixes was generated for commit `debf5a80cdb71c628eb5178365f47c461da83fbc`:

- Release configuration: `releaseRuntimeClasspath`
- Resolved Gradle runtime components: **284**
- CycloneDX SBOM components including the app root: **285**
- Native components represented by the runtime-notice report: **0**
- License metadata missing from those 284 records: **0**

| Declared license | Components |
|---|---:|
| Apache License 2.0 | 264 |
| Android Software Development Kit License Agreement | 14 |
| MIT License | 3 |
| BSD 3-Clause License | 2 |
| Creative Commons Zero 1.0 Universal (CC0-1.0) | 1 |

The zero native-component count means this Gradle report does not enumerate native components; it does **not** mean the APK contains no native code. Director X uses native/JNI code and must reconcile native binaries, static link inputs, submodules and vendored source separately.

## Scope and release requirements

This inventory covers resolved Gradle runtime dependencies only. It does not cover:
- native/static/dynamic libraries or vendored source;
- Git submodules and build-time tools;
- FFmpeg build flags, external codecs or ABI-specific binaries;
- model weights, tokenizers, voices, lexicons or converted model files;
- fonts, icons, images, video/audio samples or datasets.

Use it with [Licensing status](LICENSING_STATUS.md), [model notices](AI_MODEL_NOTICES.md), [incoming model provenance](../Models/INCOMING_MODEL_ASSETS.md), and the [repository audit](REPOSITORY_AUDIT_ALPHA.md). The generated inventory and its license URLs are evidence for review, not a legal clearance or proof that all distribution obligations are met.
