# Licensing and attribution status — Gamma

**Status: REVIEW REQUIRED — not release clearance.** This document is a technical register, not legal advice or a legal opinion. Do not infer ownership, redistribution rights, or commercial permission from the presence of source files or copied licence texts.

## 1. Root Director X licence

The root LICENSE is a custom AssayFlux terms document and still contains unresolved owner, jurisdiction, venue, contact, and ownership-schedule placeholders. Do not fill these by inference. The owner and qualified legal reviewer must approve the licensor identity, scope of owned material, governing law, venue, contact, and all terms before the document is relied upon for distribution.

The custom root terms do not govern third-party components and must not be represented as replacing their licences.

## 2. Upstream application attribution

Director X incorporates portions of ClearCut (formerly NovaCut), by SysAdminDoc, under the MIT License. Preserve the exact copyright and permission notice in UPSTREAM-LICENSE-MIT.txt and all applicable original notices.

## 3. Director X engine upstream catalogue

The engine integration catalogue identifies 25 upstream projects. Their source mirrors and copied upstream notices are not proof that every project is compiled, linked, packaged, or licensed for every intended use. Review each project independently, including nested third-party dependencies, per-file exceptions, models, datasets, and assets. See LICENSES/Upstream/UPSTREAM_LICENSES.md and ACKNOWLEDGMENTS.md.

## 4. FFmpeg source and Android runtime

Gamma contains FFmpeg source at third_party/Media/Codecs/FFmpeg/. The checked-in RELEASE file says 9.1.git. The upstream LICENSE.md describes the default FFmpeg codebase as generally LGPL-2.1-or-later and identifies optional GPL components. The copied LGPL/GPL texts are retained under LICENSES/Upstream/FFmpeg/.

The intended architecture is direct FFmpeg libav* integration through JNI, not FFmpegKit. This migration is not complete merely because the upstream source is present. Before shipping, verify:
- exact upstream source revision and source provenance;
- reviewed configure flags and enabled/disabled components;
- external libraries and their licence compatibility;
- built shared libraries and configured headers for every shipped Android ABI;
- binary hashes, build logs, reproducibility/provenance, and corresponding source;
- LGPL relinking/source-access obligations for the exact distributed binary;
- operation-level native tests and app-level feature parity.

Do not enable GPL or nonfree options without a separately approved licence and distribution decision. Do not describe the native media worker as available while CMake selects its diagnostic-only stub.

## 5. Runtime dependencies, models, and assets

Generate and inspect runtime open-source notices from the exact release dependency graph. Reconcile native binaries against their build manifests and model assets against their model cards, source licences, and redistribution terms. A checksum proves byte identity, not a right to redistribute or use commercially.

## 6. Release approval gates

1. Resolve root licence placeholders with owner/legal approval.
2. Confirm ownership and contributor permissions for original Director X material.
3. Verify all upstream notices and nested dependency licences.
4. Complete direct FFmpeg Android builds and source/relinking compliance review.
5. Generate and inspect release-variant runtime notices.
6. Review models, datasets, fonts, icons, media, and store assets.
7. Record qualified legal approval against the exact release commit.

**Release gate: BLOCKED pending the checks above.**
