# Media, models and asset distribution

## 1. Source-of-truth locations

- `Models/`: model catalogue, selected payloads, source records and checksums.
- `MADAM/models/`: MADAM-specific forecasting model and inference contract.
- `Assets/`: shared branding, visual resources, fonts and presets.
- `app/src/main/assets/` and generated build locations: Android runtime assets and packaged payloads.
- `third_party/`: upstream software source mirrors; not the model catalogue.

## 2. Current Android model packaging

The Alpha Gradle asset-preparation task declares a mixed set of bundled model payloads and sidecars. The reviewed build script declares 17 packaged files, including Silero VAD, YAMNet and its class map, EfficientDet Lite0, Pose Landmarker Lite, Whisper encoder/decoder/tokenizer, SAM2 encoder/decoder, Selfie Segmenter, Kokoro and Piper assets.

The exact release variant and final APK/AAB contents are authoritative. Re-check `app/build.gradle.kts` and inspect the produced artifact for every release. Do not use the future offline-pack target design as evidence that every catalogue model is bundled today.

## 3. Integrity and provenance

For every model and sidecar record exact filename, byte length and SHA-256; immutable upstream repository and revision; original model card/source URL; conversion steps and tool versions; weight/sidecar-specific licence terms; required copyright/attribution; runtime format and tensor contract; supported ABI/device; peak memory, latency and quality acceptance.

A checksum establishes byte identity only. It does not establish origin, ownership, commercial-use rights or redistribution permission.

## 4. Readiness states

Track each asset independently through: catalogued → source pinned → payload present → checksum verified → provenance reviewed → rights reviewed → runtime loadable → inference tested → device/quality accepted → release enabled.

A model runtime library licence does not automatically cover model weights, converted weights, tokenizer files, voices, lexicons, class maps or datasets.

## 5. Distribution policy

The intended product direction is offline-first after installation/provisioning. That goal does not override third-party rights or platform delivery constraints. Assets with unresolved redistribution or commercial-use terms must remain excluded from public release packages until written clearance is recorded.

The Play AAB and offline sideload package may have different packaging mechanics. Both must use a manifest with exact versions, hashes, runtime contracts and capability state. Do not promise zero-network installation from Google Play; first delivery depends on the store transfer.

## 6. Media handling

Work only with user-selected or explicitly authorized media. Preserve stable source identity and detect missing/moved media. Keep staging private, bounded and cancellation-aware. Validate file type/content, dimensions, duration and resource estimates before expensive processing. Do not overwrite originals. Publish completed output atomically only after validation. Report unsupported codecs or corrupt media clearly; do not silently substitute content.

## 7. Provenance and rights records

See the [model payload provenance and intake records](../Models/MODEL_PROVENANCE_AND_INTAKE.md) for immutable source references, payload sizes and hashes. See the [artifact-level rights register](MODEL_ASSET_RIGHTS_REGISTER.md) for the current distribution review and unresolved decisions.

## 8. Rights and release gate

See per-artifact records in `Models/`, `Licences/Models/`, `Notices/Models/` and `Acknowledgements/Models/`. The production legal approval JSON remains blocked until all required approvals are supported by evidence.
