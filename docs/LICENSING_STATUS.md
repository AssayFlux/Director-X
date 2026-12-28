# Licensing and third-party compliance status — Alpha

**Snapshot:** 28 December 2026  
**Current branch:** `Alpha` — use the exact SHA recorded in [REPOSITORY_AUDIT_ALPHA.md](REPOSITORY_AUDIT_ALPHA.md).  
**Status:** **REVIEW REQUIRED — NOT RELEASE CLEARANCE**

This is an engineering inventory, not legal advice or a legal opinion. A source repository, checksum, copied license, model card, generated SBOM or in-app notice does not independently establish redistribution or commercial-use rights.

## 1. Director X project-authored material

The project terms are in [Licences/DirectorX/LICENSE](../Licences/DirectorX/LICENSE). They are custom restrictive non-commercial terms, not an OSI-approved open-source license. The file is now explicitly marked **DRAFT — NOT RELEASE-READY**.

Unresolved rights-holder inputs remain:
- legal licensor/person/company identity and the correct copyright holder;
- governing law and court venue;
- contact/legal email;
- Schedule A ownership scope for Director X-authored code, assets and documentation;
- confirmation that the contribution grant, non-commercial restrictions, redistribution restrictions and branding terms reflect the intended business model.

Engineering must not invent legal identity, jurisdiction, venue, ownership or legal contact details. The rights holder must supply and approve them with qualified legal review. Do not describe Director X as open source while the current restrictive terms apply.

The in-app third-party notice screen now explicitly separates third-party software notices from Director X project terms and links to the project-terms file. It does not represent the draft as completed legal clearance.

## 2. Upstream software, tools and notices

- The upstream license catalogue contains **26 project directories** under `Licences/Upstream/`, with per-project distribution notices and acknowledgements under `Notices/Upstream/` and `Acknowledgements/Upstream/`.
- `Licences/Upstream/UPSTREAM_LICENSES.md` preserves the license texts and its 22 generic `third_party/<vendor-source>` source placeholders have been replaced with exact repository paths. Those source paths were checked against the Alpha tree.
- Preserve original upstream copyright, attribution, exceptions, patent notices and nested third-party terms in `third_party/`. The central copies do not replace original source-tree notices.
- `.gitmodules` declares seven external submodules: ONNX, libprotobuf-mutator, Emscripten SDK, Imath, minizip-ng, pybind11 and RapidJSON. [The pinned submodule inventory](../Licences/Upstream/Submodules/README.md) records the exact Alpha gitlink SHA and central license/notice copy for each. ONNX and RapidJSON also carry nested third-party terms that need release-level reconciliation.
- The upstream catalogue includes FFmpeg, ONNX Runtime, MediaPipe, OpenCV, Open3D, OpenTimelineIO, GGML/llama.cpp, whisper.cpp, FAISS, SAM2, Real-ESRGAN, RIFE, RNNoise, XNNPACK and supporting libraries/tools. Catalogue presence does not prove inclusion in a given APK/AAB.

### Resolved Gradle runtime dependency snapshot

The last available generated `releaseRuntimeClasspath` report before the latest source corrections was produced for commit `debf5a80cdb71c628eb5178365f47c461da83fbc`:

| Measure | Result |
|---|---:|
| Resolved Gradle runtime components | 284 |
| CycloneDX components including app root | 285 |
| Native components represented by that Gradle runtime-notice report | 0 |
| Missing license metadata in those 284 records | 0 |

Declared license labels in that snapshot:

| License label | Components |
|---|---:|
| Apache License 2.0 | 264 |
| Android Software Development Kit License Agreement | 14 |
| MIT License | 3 |
| BSD 3-Clause License | 2 |
| Creative Commons Zero 1.0 Universal (CC0-1.0) | 1 |

The zero native count means the Gradle runtime-notice report does not enumerate native components; it does **not** mean the application contains no native code. A new generator, `scripts/generate_runtime_dependency_inventory.py`, now renders the complete resolved runtime list into the Code Quality artifact. See [dependency inventory scope](DEPENDENCY_INVENTORY_ALPHA.md). Reconcile that report with native binaries, link inputs, submodules, vendored source and the exact release APK/AAB.

## 3. FFmpeg

The repository preserves LGPLv2.1, LGPLv3, GPLv2 and GPLv3 texts. The four checked-in ABI manifests record FFmpeg 9.1.git, source SHA `5815bd7d937b75fda5fc9233dfdaf8dae28d387e`, and the profile `LGPL-only; GPL/version3/nonfree disabled`, with six shared-library hashes per ABI. Treat this as source provenance evidence, not signed-package attestation; compare the manifest and hashes with the exact release APK/AAB. Applicable obligations still depend on the exact source revision, configure flags, enabled components, external libraries and distribution format.

Before release:
- inspect the actual configure output and build manifest;
- identify GPL/nonfree components and do not enable them without explicit compatibility/distribution approval;
- preserve the exact license and copyright notices for enabled components;
- satisfy applicable source availability, relinking and corresponding-source obligations for shipped binaries;
- archive the release source offer and binary/source hashes.

Do not claim an LGPL-only build from an intended profile or workflow file alone.

## 4. Model weights, tokenizer, voice and asset rights

The current Gradle build packages **17 model/sidecar payload files** into Android assets and `BundledModelAssets` extracts them into app-private storage with pinned SHA-256 verification. The full file/target/hash list is in [model asset packaging](model-assets-integration.md); artifact-level provenance and legal review are tracked in the [model asset rights register](MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md). Other catalogue entries may remain optional downloads or gated candidates.

Model weights and sidecars have terms separate from implementation source code. The 17-file bundle includes audio, vision, speech and segmentation assets; voice binaries, token files, lexicons and class maps must be reviewed as separate artifacts. A checksum proves byte identity, not rights.

- YAMNet's checked-in class-map digest was corrected to the value verified by `ModelRegistryDocumentationTest`: `cdf24d193e196d9e95912a2667051ae203e92a2ba09449218ccb40ef787c6df2`.
- Granite TTM-R2 remains **review required** under `Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md`; it is excluded from the bundled Android asset list.
- MODNet and LaMa model-weight redistribution/commercial review remains outstanding.
- Other bundled and downloadable assets need artifact-specific source revision, model card, license, redistribution/commercial-use decision, attribution and packaging evidence.

No blanket model redistribution permission is asserted.

## 5. In-app license and attribution surface

The Settings → Third-party notices screen displays curated and generated third-party software notices, including dependency/artifact identity, version, license text, compliance/source-offer information and source/license URLs where available.

The screen now clarifies:
- the list covers third-party software notices only;
- native libraries, model weights and non-code assets are not enumerated by this list;
- Director X-authored material is governed by separate project terms, linked separately.

Before release, compare the in-app list with the exact signed variant's generated runtime inventory and native packaged libraries. Confirm all required full license texts, copyright notices, source offers and relinking instructions are available in the distribution. Add separate model, font, icon, media and dataset notices as required. Do not infer completeness from the screen count.

## 6. Security and privacy documentation

The [security index](security/README.md) records source-level process controls and outstanding OS/deployment requirements. Operator isolation guidance is not proof that hard CPU/RAM/disk/file-descriptor/process limits or hostile-input sandboxing are active.

The [privacy notice](privacy-policy.md) and [Play Data Safety worksheet](play-data-safety.md) are still drafts. They now describe bundled and optional-download model delivery, but they are not verified against the exact signed release, deployed Firebase backend, network capture or Play Console declaration. Verify account deletion, purchase restoration, retention, metrics consent, provider disclosure, merged permissions and network endpoints before publication.

## 7. Release blockers and closure evidence

1. Rights holder supplies and approves all project-license legal fields and terms.
2. Confirm the intended proprietary/source-available/open-source distribution model.
3. Generate and archive the exact release variant SBOM/runtime inventory and reconcile it with packaged native code and submodules.
4. Verify FFmpeg build profile and source/relinking obligations for every shipped ABI.
5. Complete artifact-level rights and attribution review for all 17 bundled payloads and all enabled/downloadable models and non-code assets.
6. Verify offline full-text license/notice access and source-offer requirements in the signed app.
7. Reconcile privacy and Play Data Safety declarations against the signed release and observed network behavior.
8. Obtain qualified legal approval against the exact release commit, APK/AAB hashes and distribution channel.

**Decision:** No blanket redistribution or commercial-use clearance is asserted. Director X is **not legally cleared for public release** until the rights-holder and artifact-specific gates above are evidenced and approved.


## 8. Production release enforcement

The signed AAB workflow now runs `scripts/validate_release_legal_approval.py` before signing material is loaded or a production bundle is built. Its self-tests run in Code Quality. The checked-in [approval record](RELEASE_LEGAL_APPROVAL.json) deliberately remains **BLOCKED** until the rights holder and qualified reviewers provide real evidence. The validator checks unresolved project-license placeholders, model/asset review statuses, approval fields, required compliance domains and the reviewed source-parent SHA.

This is a preventive engineering control, not a substitute for legal review. It does not convert unresolved components into approved components, and it does not block non-production QA builds.
