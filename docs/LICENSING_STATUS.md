# Licensing and attribution status — Gamma

**Status: REVIEW REQUIRED — not release clearance.** This is a technical register, not legal advice or a legal opinion. Do not infer ownership, redistribution rights, or commercial permission from the presence of source files or copied licence texts.

## 1. Director X licence

`Licences/DirectorX/LICENSE` is the project-level licence document for Director X-authored material. Any owner, jurisdiction, venue, contact, ownership-schedule or other legal placeholders must be resolved by the rights holder and qualified legal reviewer; do not fill them by inference. The Director X licence does not replace or override third-party terms.

## 2. Central legal-material layout

- `Licences/Upstream/<project>/` — upstream software licence texts, copyright files and bundled third-party notices.
- `Licences/Models/<model>/` — model-weight licence reviews and model-specific rights assessments.
- `Notices/Upstream/<project>/NOTICE.md` — separate distribution notice for each upstream tool.
- `Acknowledgements/Upstream/<project>/ACKNOWLEDGEMENT.md` — separate thanks and AssayFlux integration credit for each upstream tool.
- `Notices/DirectorX/` and `Acknowledgements/DirectorX/` — project-level notice and acknowledgement.

ClearCut's inherited MIT permission/copyright text is retained under `Licences/Upstream/ClearCut/`. Preserve it with all copies or substantial portions of covered upstream code. Do not collapse separate upstream legal records into one generic notice.

## 3. Upstream application and engine attribution

The engine catalogue identifies 25 upstream tool projects. Their source mirrors and copied licence texts do not prove that every project is compiled, linked, packaged, or licensed for every intended use. Review each project independently, including nested dependencies, per-file exceptions, model weights, datasets and assets. The individual records are indexed in `Licences/README.md`, `Notices/README.md` and `Acknowledgements/README.md`.

## 4. FFmpeg source and Android runtime

Gamma contains FFmpeg 9.1 source at `third_party/Media/Codecs/FFmpeg/`. Its own upstream licence texts are retained under `Licences/Upstream/FFmpeg/`. The intended architecture is direct FFmpeg libav* integration through JNI, not FFmpegKit. A Gamma-only workflow has now built and promoted the four Android ABI packages using an LGPL-only, offline, no-autodetect profile. Each package includes configured headers, exact loader SONAME filenames and a schema-2 hash/provenance manifest. This confirms the technical build and promotion only; legal review of FFmpeg obligations and third-party codec/patent exposure is still required before distribution.

Before shipping, verify:
- exact upstream source revision and source provenance;
- reviewed configure flags and enabled/disabled components;
- external libraries and their licence compatibility;
- built shared libraries and configured headers for every shipped Android ABI;
- binary hashes, build logs, reproducibility/provenance and corresponding source;
- LGPL relinking/source-access obligations for the exact distributed binary;
- operation-level native tests and app-level feature parity.

Do not enable GPL or nonfree options without a separately approved licence and distribution decision. Do not describe a native media worker as available while CMake selects a diagnostic-only stub.

## 5. MADAM model and other runtime assets

The Granite TTM-R2 checkpoint is stored under `MADAM/models/GraniteTTM/`, not under `Assets/Models/`. Its source-code licence must not be assumed to grant rights to redistribute model weights. The model-specific review under `Licences/Models/GraniteTTM/` remains **review required** until the exact pinned model-card terms, redistribution rights and commercial-use permissions are verified. Checkpoint checksums establish byte identity, not legal permission.

Generate and inspect runtime open-source notices from the exact release dependency graph. Reconcile native binaries against build manifests and model assets against their model cards, source licences and redistribution terms.

## 6. Release approval gates

1. Resolve placeholders in `Licences/DirectorX/LICENSE` with owner/legal approval.
2. Confirm ownership and contributor permissions for original Director X material.
3. Verify every upstream licence, notice and nested dependency.
4. Complete direct FFmpeg Android builds and source/relinking compliance review.
5. Generate and inspect release-variant runtime notices.
6. Review models, datasets, fonts, icons, media and store assets.
7. Record qualified legal approval against the exact release commit.

**Release gate: BLOCKED pending the checks above.**
