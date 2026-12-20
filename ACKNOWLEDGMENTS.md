# Director X — Acknowledgments and third-party attribution

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](docs/REPOSITORY_AUDIT_2026-12-16.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. Full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; Firebase backend policy/type checks passed, while the other six jobs remain in progress. Historical statements below remain historical and are not results for this SHA.


This file is a navigation and attribution record. It is not a complete bill of materials, a legal opinion, or confirmation that every asset is cleared for redistribution. The exact release dependency graph and packaged notices must be reviewed for each release.

## Upstream project

Director X is derived in part from **ClearCut** (formerly NovaCut), by **SysAdminDoc**:
https://github.com/SysAdminDoc/ClearCut

The upstream MIT copyright and permission notice is reproduced in [UPSTREAM-LICENSE-MIT.txt](UPSTREAM-LICENSE-MIT.txt). Preserve it with all copies or substantial portions of covered upstream code. Director X's own license does not replace or narrow the rights granted by the upstream MIT license.

## Third-party software and native components

See [NOTICE](NOTICE) for the project-level inventory and release obligations. In particular:

- FFmpegKitNext 9.0.2 / FFmpeg 9.0.2 and bundled native components: see `third_party/ffmpeg-kit-next/native-lock.json`, the adjacent license texts, and `app/src/main/res/raw/ffmpeg_kit_next_source_offer.txt`.
- Android libraries and transitive dependencies: inspect the generated runtime open-source notices for the exact release variant.
- DeepFilterNet and other native/model components: verify the exact shipped artifacts, notices, model cards and redistribution terms before release.

## Models, fonts, icons and media assets

Model weights, voice assets, fonts, icons, textures, sample media and generated assets can carry licenses different from the source code that loads them. Their presence in the repository or app does not establish permission for commercial redistribution. Maintain a release-specific asset inventory and verify each upstream license and attribution.

## Release requirement

Do not treat this file as release clearance. Generate and inspect the exact release notices, reconcile them against the dependency graph and native lock, confirm corresponding-source/source-offer obligations, and obtain owner/legal approval before publishing. The current legal review status is tracked in [docs/LICENSING_STATUS.md](docs/LICENSING_STATUS.md).
