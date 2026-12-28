# Alpha repository, legal-material and security audit

**Audit snapshot:** 28 December 2026  
**Repository:** https://github.com/AssayFlux/Director-X  
**Branch:** `Alpha`  
**Audited commit:** `3546fa264147d87fce0090a658ff754b20f2d627`  
**Previous commit:** `bd69a4b543e6cf891dcf0c23b3761d5910ba51b5`

This is a source-tree and repository-metadata audit, not a legal opinion, a binary/SBOM audit, a network-capture audit, or a device security certification. It records what was inspected and what remains unverified. Do not treat the presence of a notice, checksum, source mirror, or build script as permission to redistribute a component.

## 1. Current repository shape

The Alpha tree contains the Android application, Kotlin/Compose source, native C++ engine and JNI integration, backend/Firebase configuration, model catalogues and packaged model assets, upstream source trees, CI workflows, deployment material, and project documentation.

Relevant legal and provenance locations:

- `Licences/DirectorX/LICENSE` — project-authored material terms.
- `Licences/Upstream/` — copied upstream license texts and bundled third-party notices.
- `Notices/Upstream/` — project distribution notices for upstream components.
- `Acknowledgements/Upstream/` — component acknowledgements.
- `Licences/Models/`, `Notices/Models/`, `Acknowledgements/Models/` — model-specific records where present.
- `Models/` and `MADAM/models/` — model artifact catalogues and model payloads.
- `third_party/` and `.gitmodules` — vendored source and submodule declarations.
- `app/src/main/java/com/directorx/editor/engine/OpenSourceLicenses.kt` and `CapabilityRegistry.kt` — in-app dependency-notice registry.
- `app/src/main/java/com/directorx/editor/ui/settings/OpenSourceLicensesPanel.kt` — in-app open-source-license presentation.
- `app/build.gradle.kts` — Android model-asset preparation and runtime-notice generation integration.

## 2. Licensing findings

### Project license — release-blocking metadata

The project-authored license is a custom restrictive, non-commercial license. It is not an OSI-approved open-source license and must not be described as open source. The checked-in text still contains unresolved legal placeholders, including the licensor's legal identity, governing law/jurisdiction, court venue, contact address, and Schedule A ownership scope. These are rights-holder/legal-review decisions; engineering must not invent them.

The license also contains a broad contribution grant and restrictions that need qualified legal review. Confirm that the chosen terms match the intended public repository, source visibility, contribution policy, APK/AAB distribution, and commercial product model. Do not silently replace it with MIT/Apache/GPL or claim that a license upgrade has occurred without an explicit rights-holder decision.

### Third-party source and tools

The repository has separate license, notice and acknowledgement collections for upstream components, and original notices remain in upstream source trees. `.gitmodules` declares seven external submodules (ONNX, libprotobuf-mutator, Emscripten SDK, Imath, minizip-ng, pybind11 and RapidJSON); their exact checked-out commits and license files must be included in the release inventory.

The upstream catalogue includes FFmpeg, ONNX Runtime, MediaPipe, OpenCV, Open3D, OpenTimelineIO, GGML/llama.cpp, whisper.cpp, FAISS, SAM2, Real-ESRGAN, RIFE, RNNoise, XNNPACK, libplacebo, and supporting libraries/tools. The catalogue is not proof that every item is compiled, linked or shipped in a given variant. Nested and file-level exceptions remain governed by the original upstream records.

### FFmpeg

The repository preserves LGPLv2.1, LGPLv3, GPLv2 and GPLv3 texts. The exact FFmpeg configure flags, enabled components, external libraries, ABI binaries and release packaging determine the obligations. A statement that the build is LGPL-only must be tied to the exact build manifest and verified binary; a workflow file or intended profile alone is not sufficient. GPL/nonfree components must not be enabled without a separate compatibility and distribution decision. Verify source/relinking obligations and provide the corresponding source and notices for every shipped binary as required by the applicable license.

### Models and other assets

Model-weight permissions are independent of implementation/source-code permissions. Alpha's Gradle asset-preparation task explicitly copies a set of audio, vision, speech and segmentation model assets into the Android package, so the old blanket statement that all models are user-downloaded and not bundled is not accurate for this branch. Other model catalogue entries may be optional downloads or candidates; catalogue presence does not establish packaging or readiness.

Granite TTM-R2 has an explicit review-required record at `Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md`. The review must be completed against the pinned model card and checkpoint before redistribution. The same artifact-by-artifact review is required for every bundled or downloadable model, tokenizer, voice, lexicon, dataset, font, icon, sample media and converted/exported model. Checksums establish byte identity, not rights.

## 3. In-app license and attribution surface

Alpha contains an in-app open-source-license panel. It renders a sorted list sourced from the curated capability registry plus generated runtime dependency notices. The panel displays component name/version, artifact coordinate, license name/text, compliance note, source-offer text, project URL and license URL.

This is a useful foundation, but it does not by itself prove that:
- every shipped Java/Kotlin, native, static, dynamic, transitive and submodule component is represented;
- all required full license texts and copyright notices are available offline in the app;
- the runtime dependency graph matches the exact release variant;
- model-weight, font, icon, media and dataset notices are covered;
- source-offer links and LGPL relinking/source obligations are satisfied.

The release process must compare the generated runtime inventory with the exact release APK/AAB contents, native libraries and SBOM, and must test that the in-app license screen is reachable and readable offline. Keep the original upstream notices alongside the in-app summary.

## 4. Security and privacy findings

The repository has security guidance for the MOLI engine and deployment isolation. The documented controls include allowlisted absolute executables, no shell invocation, minimal child environment, bounded captured output, timeout/cancellation, process-group termination, private staging and memory admission. The documents also identify important remaining controls: hard OS-enforced CPU/RAM/disk/file-descriptor/process limits, hostile-input isolation, race-resistant file opening, descriptor inheritance hardening, fuzz/fault-injection coverage and downstream package-consumer verification.

The deployment isolation profile is operator configuration, not an automatically active sandbox. Do not claim hostile-input or multi-tenant isolation until the service is deployed with tested OS/container quotas.

The privacy policy and Play Data Safety worksheet are drafts/source-level engineering references. They explicitly require reconciliation against the exact release manifest, resolved SDK graph, deployed Firebase backend, network capture and Play Console declaration. They are not proof of actual production data flows or a published privacy policy. Verify account deletion, retention, purchase-token handling, optional metrics consent, cloud provider disclosures and public policy URL against the release build and deployed services.

## 5. Current verification snapshot

At the audited commit, the GitHub Actions workflow **Director X | Code Quality** run [52236380878](https://github.com/AssayFlux/Director-X/actions/runs/52236380878) was still in progress when inspected:

- Repository contracts and Python tests: **passed**.
- Android tests, compilation, lint and native contracts: **in progress**.
- Android API 35 emulator instrumentation: **in progress**.

The preceding run for commit `bd69a4b543e6cf891dcf0c23b3761d5910ba51b5` was cancelled. Do not record the current commit as fully tested until all jobs complete successfully. CI results are tied to their exact commit and do not constitute legal clearance or device-wide acceptance.

## 6. Required closure actions

1. Rights holder and qualified counsel resolve all project-license placeholders, contribution terms, ownership scope, governing law and contact details.
2. Decide and document whether Director X is proprietary source-available or intended to be open source; the current non-commercial terms are not open source.
3. Generate a release-variant SBOM and reconcile all direct/transitive/native/submodule components against original licenses and notices.
4. Verify FFmpeg configure output, external libraries, ABI artifacts, source availability and LGPL/GPL obligations for the exact package.
5. Complete a model/asset rights register for every packaged and downloadable artifact, including weights and sidecars.
6. Verify the in-app license surface against the release SBOM, including offline full-text access and source-offer requirements.
7. Reconcile privacy policy and Play Data Safety disclosures against the exact signed release and observed network behavior.
8. Complete security tests and deployment-boundary validation; do not represent operator guidance as active isolation.
9. Wait for all current Alpha code-quality jobs and run release-specific checks on the final commit.
10. Record final approvals against the exact release commit and package hashes.

**Overall result: NOT CLEARED FOR PUBLIC RELEASE.** The legal placeholders and model/dependency/release reconciliation are unresolved. This audit is a corrective inventory and a release gate, not a claim that all third-party rights have been secured.
