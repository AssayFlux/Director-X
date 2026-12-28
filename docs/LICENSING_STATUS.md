# Licensing and third-party compliance status — Alpha

**Snapshot:** 28 December 2026  
**Audited Alpha commit:** `3546fa264147d87fce0090a658ff754b20f2d627`  
**Status:** **REVIEW REQUIRED — NOT RELEASE CLEARANCE**

This is an engineering inventory, not legal advice or a legal opinion. A source repository, checksum, copied license, model card, or in-app notice does not independently establish redistribution or commercial-use rights.

## Project-authored material

The project terms are in [Licences/DirectorX/LICENSE](../Licences/DirectorX/LICENSE). They are custom restrictive non-commercial terms, not an OSI-approved open-source license. The current text still contains unresolved placeholders for legal licensor identity, governing law, court venue, contact details and Schedule A ownership scope. The contribution grant and other restrictions also require rights-holder/legal review. Do not publish a claim that Director X is open source while these terms remain in force.

Engineering cannot fill legal identity, venue, ownership or contact details by inference. The rights holder must provide and approve them.

## Third-party software

- [Upstream license texts](../Licences/Upstream/README.md) preserve individual upstream license files.
- [Distribution notices](../Notices/README.md) and [acknowledgements](../Acknowledgements/README.md) are separate records.
- Original source-tree notices under `third_party/` remain authoritative, including nested and file-specific terms.
- `.gitmodules` declares seven submodules. Record each exact submodule commit and its license/notice inventory in the release SBOM.
- The upstream catalogue is not proof that every dependency is present in the final binary. Compare the exact release dependency graph, native link map and packaged files.

## FFmpeg

The repository preserves LGPLv2.1/LGPLv3 and GPLv2/GPLv3 texts. The applicable obligations depend on exact source revision, configure flags, enabled components, external libraries and shipped ABI binaries. Validate the final build manifest and binary, preserve required notices, provide corresponding source and satisfy relinking/source-access obligations where applicable. Do not enable GPL or nonfree components without an explicit review and distribution decision.

## Models, tokenizer and voice assets

Model weights and sidecars have terms separate from source code. The current Gradle task packages selected assets from `Models/Audio`, `Models/Vision`, `Models/Speech` and `Models/Segmentation` into the Android app. Therefore the previous generic description of all models as download-only is not valid for Alpha.

Granite TTM-R2 has a model-specific **review required** record under `Licences/Models/GraniteTTM/`. Each bundled and downloadable model must have a pinned source/revision, artifact hash, model card, exact weight license, redistribution/commercial-use assessment, required attribution, and packaging decision. Include tokenizers, voice binaries, lexicons, class maps and converted exports in the same review. A SHA-256 match proves identity, not permission.

## In-app license information

The app contains an open-source-license screen backed by a curated capability registry and generated runtime dependency notices. It presents dependency name/version, artifact, license, license text, compliance/source-offer notes and project/license URLs.

Before release, compare that screen with the exact signed variant's SBOM and native packaged libraries. Confirm that all required full texts are available offline and that source-offer and relinking requirements are satisfied. Model, font, icon, media and dataset notices need separate coverage; do not assume the runtime dependency panel includes them.

## Release blockers

1. Resolve and approve all placeholders and terms in the project license.
2. Confirm intended proprietary/source-available/open-source distribution model.
3. Reconcile all direct, transitive, native and submodule dependencies to exact release artifacts.
4. Verify FFmpeg build profile and distribution obligations.
5. Complete rights review for every packaged/downloadable model and non-code asset.
6. Verify in-app notice completeness and offline accessibility against the release SBOM.
7. Obtain qualified legal approval against the exact release commit and package hashes.

**Decision:** No blanket redistribution or commercial-use clearance is asserted. Do not mark the release legally cleared until every applicable gate above is evidenced and approved.
