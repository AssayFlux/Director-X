# Licensing and Attribution Status

**Snapshot:** 8 December 2026  
**Branch:** Alpha  
**Status:** Incomplete; owner-specific legal fields require confirmation.

This is a technical inventory, not legal advice or a legal opinion. Do not treat the current repository license template as a completed commercial-release license.

## 1. Root Director X license template

`LICENSE` is a custom AssayFlux licensing document, not a standard permissive open-source license. It currently contains unresolved template fields:

- `[LEGAL NAME OR "AssayFlux"]` — legal licensor name.
- `[STATE / COUNTRY]` — governing law.
- `[CITY, STATE / COUNTRY]` — dispute forum.
- `[YOUR EMAIL]` — commercial licensing contact.
- `[LIST THE FOLDERS AND FILES YOU WROTE...]` — Schedule A description of Original Work.
- `[PASTE THE EXACT COPYRIGHT LINE FROM CLEARCUT'S LICENSE FILE]` — upstream copyright line.

The upstream ClearCut repository currently identifies its MIT notice as `Copyright (c) 2026 SysAdminDoc`; the checked-in `UPSTREAM-LICENSE-MIT.txt` already contains that line. Confirm that the upstream version used by this repository is the same before replacing the placeholder.

Do not guess the licensor's legal name, contact address, governing law, dispute venue or ownership of inherited code. The owner must provide or approve those details.

## 2. Third-party notice consistency

- `NOTICE` exists and documents FFmpegKitNext/FFmpeg, DeepFilterNet and upstream attribution.
- `UPSTREAM-LICENSE-MIT.txt` exists and contains the ClearCut MIT notice.
- `LICENSE` refers readers to `ACKNOWLEDGMENTS.md`, but no file with that exact name exists in the Alpha tree. Either add the intended acknowledgements file or update the reference to the actual `NOTICE`/license files.
- The root `LICENSE` contains a placeholder for the ClearCut copyright line even though the checked-in upstream MIT file contains a candidate exact line.
- Runtime generated open-source notices must be produced and reviewed for the exact release variant.

## 3. Native and model licensing gates

- FFmpegKitNext/FFmpeg are recorded as LGPL-3.0-or-later in `NOTICE` and `third_party/ffmpeg-kit-next/native-lock.json`. Preserve the required notices, corresponding source and source-offer materials for every distributed build.
- The DeepFilterNet wrapper and model retain their own Apache-2.0/MIT notices; verify the exact resolved artifacts before release.
- LaMa-Dilated's Qualcomm model metadata is recorded as `other` in `docs/models.md`; review the exact upstream terms and NOTICE before advertising or distributing it.
- Kokoro must not be integrated through an eSpeak-NG/GPL-3.0 Android wrapper unless the owner approves a compatible licensing strategy. The current investigation documents an English ONNX + Leokani G2P candidate and its Apache-2.0, MIT and CC BY 4.0 attribution requirements in `docs/models.md`.

## 4. Owner acceptance required before commercial distribution

1. Confirm the person/entity that owns and licenses the Director X Original Work and that all contributors assigned or licensed their contributions appropriately.
2. Replace every legal placeholder in `LICENSE`; do not infer private legal details from repository metadata.
3. Confirm the exact upstream ClearCut revision and preserve its original MIT copyright/permission notice.
4. Reconcile `LICENSE`, `NOTICE`, `UPSTREAM-LICENSE-MIT.txt`, runtime OSS notices, model registry and the actual release dependency graph.
5. Verify LGPL source-offer compliance and every model/voice asset's license and attribution.
6. Record the owner-approved licensing decision and exact release commit in the private release record.

Billing, Google Play Console, security and privacy work are tracked separately in `docs/DEFERRED_RELEASE_WORK.md`.