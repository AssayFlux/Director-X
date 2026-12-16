> **Current status — 16 Dec 2026:** This is a licensing review register, not legal approval. Root `LICENSE` still contains owner/legal placeholders; do not invent or fill legal identity, jurisdiction or ownership terms. Model weights, native binaries and FFmpeg source-offer obligations require release-specific review. See [current repository audit](REPOSITORY_AUDIT_2026-12-16.md).

# Licensing and Attribution Status

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Audit date:** 12 December 2026  
**Current source snapshot:** `ac334ea02c2fea30d426940ae15043c61dba3143`  
**Branch:** Alpha  
**Status:** INCOMPLETE — owner/legal approval required before commercial Google Play distribution. Only the exact upstream ClearCut copyright line was populated from the upstream LICENSE; all owner/legal placeholders remain unchanged.

This is a technical inventory, not legal advice or a legal opinion. The 12 December source review confirms that the root LICENSE placeholders remain unresolved, the FFmpegKitNext/FFmpeg LGPL obligations need exact artifact/source-offer reconciliation, and model/asset rights remain owner/legal gates. See [current release audit](RELEASE_READINESS_AUDIT_2026-12-12.md). The root LICENSE is a custom AssayFlux terms document, not a standard permissive open-source license.

## 1. Root Director X license

The current root `LICENSE` still contains unresolved placeholders, including:
- `[LEGAL NAME OR "AssayFlux"]`
- `[STATE / COUNTRY]`
- `[CITY, STATE / COUNTRY]`
- `[YOUR EMAIL]`
- `[LIST THE FOLDERS AND FILES YOU WROTE...]`

Do not guess the licensor's legal name, ownership schedule, governing law, venue or contact. The owner and qualified legal reviewer must approve every field before the custom license is presented as final or relied upon for commercial distribution.

## 2. Upstream ClearCut attribution

- The root LICENSE now carries the exact upstream line `Copyright (c) 2026 SysAdminDoc`, verified against `SysAdminDoc/ClearCut`'s LICENSE.

- `UPSTREAM-LICENSE-MIT.txt` contains the MIT notice with `Copyright (c) 2026 SysAdminDoc`.
- Director X contains inherited upstream source; retain the upstream copyright and permission notice for all covered portions.
- Record the exact upstream revision and a source-level attribution inventory. Do not imply AssayFlux owns upstream contributions.
- Verify whether any upstream files carry additional notices beyond the root MIT license.

## 3. Third-party and generated notices

- `NOTICE` documents FFmpegKitNext/FFmpeg, DeepFilterNet and upstream attribution.
- Runtime generated open-source notices must be produced and reviewed for the exact release variant.
- `ACKNOWLEDGMENTS.md` now exists and provides an attribution index. It explicitly does not claim complete bill-of-materials or redistribution clearance.
- Reconcile root LICENSE, NOTICE, UPSTREAM-LICENSE-MIT.txt, dependency graph, native lock, model registry and packaged runtime notices.

## 4. Native and model licensing gates

- FFmpegKitNext/FFmpeg are recorded as LGPL-3.0-or-later in NOTICE/native lock. Verify the exact shipped binary, all component licenses, corresponding source and applicable written-offer/access obligations for the distribution.
- DeepFilterNet wrapper and upstream code/model have their own Apache-2.0/MIT terms; verify exact resolved artifacts and notices.
- LaMa-Dilated's Qualcomm model metadata is recorded as `other` in docs/models.md. Review exact model-card and upstream terms before redistribution or commercial availability.
- MediaPipe, ONNX Runtime, Whisper, BlazeFace, fonts, icons and all transitive dependencies need exact release-variant notice reconciliation.
- Kokoro is not integrated; if considered later, review model, voice and G2P code/data terms separately. Do not introduce GPL components without an approved compatibility strategy.

## 5. Owner acceptance required

1. Confirm legal owner/licensor and rights to commercialize the app and its assets.
2. Replace every placeholder in LICENSE only with approved details.
3. Confirm contributor agreements/permissions and upstream attribution.
4. Generate and inspect runtime OSS notices for the exact release AAB.
5. Verify LGPL corresponding-source/source-offer compliance.
6. Verify model/voice datasets, weights, fonts, images and store assets.
7. Obtain qualified legal review and record approval privately against the exact release commit.

**Release gate: BLOCKED.** Do not treat the current LICENSE template or this inventory as final legal clearance. See [Google Play Release Master Checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md).
