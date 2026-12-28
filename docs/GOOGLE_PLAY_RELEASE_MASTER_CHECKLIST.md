# Director X — current Alpha release master checklist

**Review date:** 28 December 2026  
**Repository:** AssayFlux/Director-X  
**Release branch:** Alpha  
**Android versionName:** `versionName = v0.1.4`  
**Google Play versionCode:** `versionCode = 5`  
**Canonical version source:** [`version.properties`](../version.properties) and [versioning policy](VERSIONING.md)  
**Decision:** **NO-GO — NOT CLEARED FOR PUBLIC DISTRIBUTION**

This is the current release-owner checklist. It supersedes older Beta/Gamma and December 12–16 status snapshots in this file's history. Historical implementation records remain available in Git history; do not use them as current verification.

The current source audit is [REPOSITORY_AUDIT_ALPHA.md](REPOSITORY_AUDIT_ALPHA.md). Commercial licensing and third-party compliance reviews are tracked in [LICENSING_STATUS.md](LICENSING_STATUS.md), model/asset decisions in [MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md](MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md), and production approval in [PRODUCTION_RELEASE_RIGHTS_GATE.md](PRODUCTION_RELEASE_RIGHTS_GATE.md).

## 1. Current decision

| Area | Current state | Release decision |
|---|---|---|
| Source engineering | SABNAM Phases 1–3 are recorded as source-engineering closeout. Runtime/device acceptance remains separate. | Partial |
| Code Quality CI | Workflow is configured for repository contracts, Android tests/compile/lint/native checks and API 35 emulator instrumentation. Check the live Alpha run for exact commit and final conclusions. | Not verified until all jobs pass |
| Project license | Draft proprietary terms are not a final app EULA; owner/legal identity and ownership scope require confirmation. This is not a source-engineering or Code Quality CI blocker. | Owner/legal evidence required for production distribution |
| Third-party software | Upstream license/notice/acknowledgement catalogues exist. Exact release SBOM, native and submodule reconciliation remains required. | **Blocked** |
| FFmpeg | Four ABI manifests record LGPL-only configuration with GPL/version3/nonfree disabled. Signed package hashes and corresponding-source/relinking obligations still need release-candidate verification. | **Blocked** |
| Models and non-code assets | 17 model/sidecar files are packaged. Multiple segmentation, TTS, voice, tokenizer, lexicon and other asset rights rows remain unresolved. | **Blocked** |
| In-app notices | Settings → Third-party notices separates software dependency notices from project terms and model/non-code asset notices. Reconcile against the exact release inventory and verify offline behavior. | Partial |
| Privacy / Play Data Safety | Source-level drafts exist; no exact signed-release network capture and final Play Console declaration evidence is recorded. | **Blocked** |
| Security | Source-level controls and deployment guidance exist; OS-enforced quotas, hostile-input isolation and independent verification remain. | **Blocked** |
| Signed AAB | Production workflow now requires the fail-closed legal approval validator before signing material is loaded or an AAB is built. | **Blocked pending approval** |
| Physical devices | API 35 emulator and representative physical-device playback, export, recovery, thermal and compatibility acceptance are not established by this documentation audit. | **Not verified** |

A green CI run is necessary for its configured checks but does not establish legal rights, privacy compliance, device acceptance or release readiness. Commercial licensing review must not block development, QA, unit tests, static analysis or Code Quality CI. The production signing/distribution gate remains separate and must validate the rights for the exact binaries and assets actually included; it must never be satisfied by fabricated approvals.

## 2. Project license and ownership

**Engineering policy:** do not make an unresolved commercial-licence document a blocker for source engineering, QA APKs, test execution or Code Quality CI. Keep the production distribution gate separate. Use upstream commercial permissions exactly as granted, retain all required credits/notices, and exclude any asset whose redistribution rights are not established from the production package. The custom Director X project terms are not a substitute for a customer-facing commercial app agreement.

- [ ] Rights holder confirms the legal person/entity that owns Director X-authored code, UI, graphics, branding and documentation.
- [ ] Rights holder approves the intended distribution model: proprietary/source-available or an explicitly selected open-source license. Current custom non-commercial terms are not OSI-approved open source.
- [ ] Resolve the legal identity, governing law, court venue, legal contact and Schedule A ownership scope in [Licences/DirectorX/LICENSE](../Licences/DirectorX/LICENSE).
- [ ] Qualified counsel reviews the contribution grant, derivative-work terms, redistribution restrictions, commercial licensing and enforceability.
- [ ] Publish the approved final terms and ensure the in-app disclosure and repository copy match.

Do not fabricate these values or silently replace the project terms with MIT, Apache-2.0, GPL or another license.

## 3. Third-party software, tools and source provenance

- [ ] Generate a fresh release-variant CycloneDX SBOM and runtime dependency report for the exact candidate commit.
- [ ] Reconcile all direct/transitive Gradle dependencies, native shared/static libraries, JNI code, vendored sources, build tools and seven declared submodules.
- [ ] Record exact submodule gitlink SHAs and preserve nested/file-level copyright, license, patent and exception notices.
- [ ] Compare the app's Settings → Third-party notices list against the SBOM; verify required full texts and source offers are available offline.
- [ ] Keep third-party acknowledgements separate from license grants and avoid implying endorsement or partnership.

The last captured Gradle runtime inventory is historical and omits native components. It is not a complete release SBOM.

## 4. FFmpeg and native distribution

- [ ] Verify source revision, configure output, enabled components, external libraries and all ABI binaries for the exact release candidate.
- [ ] Compare each ABI's six shared-library hashes and dynamic dependencies with the checked-in manifests.
- [ ] Confirm GPL/version3/nonfree components remain disabled unless separately reviewed and approved.
- [ ] Provide applicable LGPL corresponding source, notices, relinking materials and source-access offer for the exact distributed binaries.
- [ ] Archive source and binary hashes and test the final APK/AAB, including 16 KB page alignment.

## 5. Models and other assets

- [ ] Complete the artifact-level rights register for every bundled or downloadable model, tokenizer, voice pack, lexicon, class map, dataset, font, icon, sample media and converted export.
- [ ] Confirm exact publisher, immutable revision, artifact hash, weight/asset license, commercial-use and redistribution terms, attribution and sidecar obligations.
- [ ] Resolve Granite TTM-R2, SAM2, Selfie Segmenter, Kokoro, Piper and all other rows currently marked review required.
- [ ] Exclude unresolved assets from a production distribution or obtain documented rights-holder permission before enabling them.
- [ ] Verify the final package contains only the intended, cleared assets and that the model notice/acknowledgement surfaces match.

A checksum proves byte identity, not permission. A source-code license does not automatically license model weights, voice data or datasets.

## 6. In-app legal and product disclosures

- [ ] Verify Settings → About identifies **AI Editing Tool — SABNAM**.
- [ ] Verify Settings → Third-party notices displays dependency name/version, artifact, license text, required compliance/source-offer notes and source/license URLs.
- [ ] Verify project terms are clearly distinguished from third-party software licenses.
- [ ] Verify model weights, native libraries and other non-code assets are clearly disclosed as separate rights categories.
- [ ] Test the notice surface and all required license texts offline in the exact release build.
- [ ] Ensure no draft terms are represented as final legal clearance.

## 7. Privacy, data safety and security

- [ ] Audit the exact release merged manifest and resolved SDK graph.
- [ ] Capture and review device network traffic for first launch, editing, model installation, metrics consent, billing, account deletion and diagnostics.
- [ ] Verify Firebase configuration, backend deployment, retention, deletion, purchase-token handling and provider disclosures.
- [ ] Complete and publish an approved privacy notice at a stable public URL.
- [ ] Complete Play Data Safety answers from observed release behavior, not source assumptions.
- [ ] Validate process isolation, resource quotas, file permissions, descriptor inheritance, hostile-media handling, cancellation and resource exhaustion.
- [ ] Run fuzzing/fault injection and deployment-boundary tests; retain evidence.

Do not claim security certification or active sandboxing based only on operator guidance.

## 8. Build, test and device acceptance

- [ ] All Code Quality jobs pass on the exact final Alpha commit: repository/Python tests, Android tests/compilation/lint/native contracts and API 35 instrumentation.
- [ ] Run QA APK packaging and verify package identity, signatures where applicable, ABI contents and 16 KB alignment.
- [ ] Build and inspect the signed release AAB only after the legal approval gate passes.
- [ ] Record the source SHA, workflow run, AAB SHA-256, signing certificate fingerprint, version code/name and SBOM.
- [ ] Verify editor import/edit/save/reopen/recovery/archive flows and manual/AI editing continuity.
- [ ] Verify preview/export parity, timeline resizing/aspect ratio/centering, audio-video sync and representative codecs.
- [ ] Run physical-device compatibility, memory, battery, thermal, interruption and long-export acceptance.
- [ ] Resolve all test failures without deleting, skipping or weakening tests merely to obtain a green run.

## 9. Production release approval gate

The signed AAB workflow runs [validate_release_legal_approval.py](../scripts/validate_release_legal_approval.py) before loading production signing material or packaging. Its self-tests are part of Code Quality.

The checked-in [RELEASE_LEGAL_APPROVAL.json](RELEASE_LEGAL_APPROVAL.json) is intentionally **BLOCKED**. It must only be completed by the rights holder and qualified reviewers with supporting evidence. It binds the approval to the exact reviewed source parent commit. Do not change it to approved merely to make a workflow pass.

## 10. Owner decisions still required

Engineering can preserve notices, generate inventories, implement fail-closed gates and verify source behavior. It cannot decide or invent:

- the actual legal owner and ownership scope;
- the chosen project license and commercial-use permissions;
- jurisdiction, venue and legal contact;
- whether every third-party model/voice/dataset may be redistributed commercially;
- counsel's approval or the identity/date/reference of the legal reviewer;
- production privacy declarations that depend on the deployed backend and observed network traffic.

**Final release decision:** NO-GO until every applicable row above has evidence, the approval record is valid, all required CI/device checks pass, and the rights holder signs off on the exact release candidate.
