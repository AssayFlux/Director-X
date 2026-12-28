# Alpha repository, licensing, attribution and security audit

**Audit date:** 28 December 2026  
**Repository:** https://github.com/AssayFlux/Director-X  
**Branch:** `Alpha` only  
**Implementation baseline inspected:** `6ce0cd4eca78f1386d54db5ef74748c648996561`  
**Follow-up changes:** artifact-level model rights register, in-app third-party notice scope clarification and direct link to the rights register, plus refreshed documentation indexes on Alpha.

This is an engineering/source-tree audit. It is not a legal opinion, signed-binary/SBOM attestation, network-capture report, penetration test, or device security certification. No checksum, notice, model card or source mirror by itself grants redistribution permission.

## 1. Repository scope and legal record layout

The Alpha repository contains the Android Kotlin/Compose app, C++20 MOLI engine and JNI layer, MADAM resource management, FFmpeg shared libraries and source, Firebase/backend integration, model payloads/catalogues, vendored upstream sources, Git submodules, CI, deployment files and project documentation.

Legal/provenance collections:

- `Licences/DirectorX/LICENSE` — Director X-authored material terms.
- `docs/PROJECT_LICENSING_DECISIONS.md` — owner-provided mixed-licence, monetization, brand and platform direction.
- `Licences/Upstream/` — copied upstream license texts and original third-party notices.
- `Notices/Upstream/` — component distribution summaries.
- `Acknowledgements/Upstream/` — upstream acknowledgements.
- `Licences/Models/`, `Notices/Models/`, `Acknowledgements/Models/` — model-specific records where present.
- `Models/`, `MADAM/models/` — model payloads, sidecars and catalogue.
- `third_party/` and `.gitmodules` — vendored sources and submodule declarations.
- `app/src/main/java/com/directorx/editor/engine/OpenSourceLicenses.kt`, `CapabilityRegistry.kt` — curated and generated software-notice registry.
- `app/src/main/java/com/directorx/editor/ui/settings/OpenSourceLicensesPanel.kt` — Settings → Third-party notices panel.
- `app/build.gradle.kts` — release-runtime notice generation and bundled model asset preparation.

The central indexes are navigation aids. Preserve upstream source-tree notices, nested notices, exceptions, patent terms and file-level notices.

## 2. Project-authored licence — mixed model selected; release blocker remains

The owner has selected a mixed model: Director X-authored material is intended to remain proprietary, while each third-party component retains its own upstream licence. The intended product model is Google Play distribution with in-app purchases and subscriptions and no advertising. The owner-provided brand/founder attribution is AssayFlux™ / Md Safarujjaman. These directions are recorded in [PROJECT_LICENSING_DECISIONS.md](PROJECT_LICENSING_DECISIONS.md); they do not independently establish copyright ownership, contributor assignments, legal-entity status or trademark registration.

The checked-in project terms remain **DRAFT — NOT RELEASE-READY**. Their current body contains non-commercial restrictions and unresolved placeholders for licensor identity, governing law/jurisdiction, court venue, contact details and Schedule A ownership scope. They are not final Google Play end-user terms, commercial distribution terms or subscription terms, and must not be used as the completed app licence.

Engineering must not invent legal identity, ownership, jurisdiction, venue, contact details, contributor assignments or permissions. The actual rights holder and qualified counsel must resolve the scope of project-authored material and approve terms compatible with the intended business model. Part 1 must never narrow rights granted by MIT, Apache-2.0, BSD, zlib, LGPL, GPL, CC0 or another upstream licence.

## 3. Third-party software and tools

`.gitmodules` declares seven submodules. Exact Alpha gitlink SHAs and central license/notice copies are recorded in [the pinned submodule inventory](../Licences/Upstream/Submodules/README.md): ONNX, libprotobuf-mutator, Emscripten SDK, Imath, minizip-ng, pybind11 and RapidJSON.

1. ONNX
2. Google libprotobuf-mutator
3. Emscripten SDK (declared branch `4.0.23`)
4. Academy Software Foundation Imath
5. minizip-ng
6. pybind11
7. RapidJSON

The pinned inventory records the exact checked-out gitlink SHAs and copies the root license/notice files. Nested ONNX/RapidJSON third-party notices and each submodule's actual build/distribution role still require release-level reconciliation.

The upstream catalogue includes FFmpeg, ONNX Runtime, MediaPipe, OpenCV, Open3D, OpenTimelineIO, GGML/llama.cpp, whisper.cpp, FAISS, SAM2, Real-ESRGAN, RIFE, RNNoise, XNNPACK, libplacebo and supporting libraries/tools. Catalogue presence is not proof that every component is compiled, linked or distributed. Reconcile the exact release build graph, native link inputs, submodules and packaged files.

### Gradle runtime dependency inventory

The last captured runtime-notice snapshot (for an earlier Alpha commit) recorded 284 `releaseRuntimeClasspath` components and 285 CycloneDX components including the app root. It reported zero native components. That zero means the Gradle runtime report did not enumerate native artifacts; it does not mean the APK contains no native code. The report is historical evidence, not a fresh SBOM for the current head. Regenerate it for the exact release variant and reconcile native/JNI, static, vendored and submodule components separately.

## 4. FFmpeg license profile — manifest evidence inspected

The four checked-in ABI manifests (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) identify FFmpeg `9.1.git`, source-tree SHA `5815bd7d937b75fda5fc9233dfdaf8dae28d387e`, NDK `27.3.13750724`, Android API 31 and license profile `LGPL-only; GPL/version3/nonfree disabled`.

Each recorded configure command includes:

- `--disable-gpl`
- `--disable-version3`
- `--disable-nonfree`
- `--enable-shared` and `--disable-static`
- six enabled libraries: avutil, swresample, swscale, avcodec, avformat and avfilter.

Each ABI manifest records SHA-256 values for the six shared libraries. This is meaningful provenance evidence and is stronger than an intended build profile. It is still repository metadata: compare hashes, SONAMEs and dynamic dependencies to the exact signed APK/AAB. Provide the corresponding source, notices and LGPL relinking/source-access materials required for the distributed binary. Recheck each release candidate; do not assume later builds have the same profile.

The repository preserves LGPLv2.1, LGPLv3, GPLv2 and GPLv3 texts because upstream FFmpeg contains optional licensing paths. The checked-in manifests describe the current packaged profile, not permission to change future configuration without review.

## 5. Model and non-code assets

The Gradle `prepareBundledModelAssets` task packages 17 model/sidecar payloads, including the Whisper multilingual tokenizer fetched at build time from an immutable revision. The current bundle spans Silero VAD, YAMNet and its class map, EfficientDet-Lite0, Pose Landmarker Lite, Whisper encoder/decoder/tokenizer, SAM2 encoder/decoder, Selfie Segmenter, Kokoro TTS weights/voices/tokens, Piper TTS weights/tokens and an English lexicon.

The new [artifact-level model asset rights register](MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md) separates pinned hashes and provenance from actual rights approval. It records the evidence available and explicitly marks multiple segmentation/TTS/voice/sidecar rows as review required. Granite TTM-R2 remains separately gated under `Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md`. Granite 3.3 GGUF and other optional catalogue weights also need exact model-card and distribution review.

A checksum proves byte identity, not model-weight permission, dataset/voice rights, commercial use, derivative rights or redistribution permission. Keep any asset with unresolved rights excluded from public distribution until the exact artifact's publisher, immutable revision, license, attribution and legal approval are recorded.

## 6. In-app license and attribution surface

Settings → Third-party notices is backed by the curated capability registry plus generated release-runtime dependency notices. It displays dependency name/version, artifact, license name/text, compliance/source-offer notes and project/license URLs.

The in-app copy was clarified to state that:
- the list covers third-party software dependencies only;
- Director X-authored material uses separate custom non-commercial project terms and is not OSI-approved open source;
- model weights, voices, native libraries, fonts and media assets have separate terms;
- the project terms and artifact-level model rights register are separately linked.

The panel is not yet proof that every native/static/JNI/submodule/model/asset notice is displayed offline. It also does not prove that source-offer/relinking requirements are satisfied. Compare the exact signed variant's dependency graph, CycloneDX SBOM, JNI libraries, native link map, model files and original notices. Test the screen's reachability, links and required offline texts on the release build.

## 7. Security and privacy

The MOLI engine documentation records executable allowlists, absolute paths, no shell invocation, a minimal child environment, bounded output, timeout/cancellation, process-group termination, private staging, memory admission and selected regression tests. These reduce risk but do not provide complete isolation.

Outstanding security controls include hard OS-enforced CPU/RAM/disk/process/descriptor quotas, hostile-input sandboxing, race-resistant file opening, inherited descriptor closure, registry immutability or synchronization, fault injection, fuzzing, ThreadSanitizer where supported, and a verified downstream CMake package-consumer build. The deployment isolation profile is operator configuration, not an automatically active sandbox. Do not claim hostile-input or multi-tenant isolation until deployment quotas are installed and tested.

The privacy policy and Play Data Safety worksheet remain engineering drafts. They require reconciliation against the exact release merged manifest, resolved SDK graph, deployed Firebase backend, network capture, retention/deletion behavior, provider disclosures and Play Console answers. They are not proof of actual production data flows or a published privacy policy.

## 8. Verification snapshot

The latest inspected Code Quality workflow attempt for the implementation baseline was cancelled before all three jobs completed. Several earlier attempts were also cancelled when subsequent Alpha pushes superseded them. No successful end-to-end result is established by those cancelled runs.

The workflow has three independent jobs: repository contracts/Python tests, Android compilation/tests/lint/native contracts, and Android API 35 emulator instrumentation. Only a completed successful run on the final Alpha head is evidence for those configured checks. CI does not establish legal clearance, real-device compatibility, performance/thermal acceptance, production backend behavior or security certification.

## 9. Required closure gates

1. Rights holder/counsel resolve and approve every project-license placeholder and contribution/ownership term.
2. Confirm the intended proprietary/source-available/open-source distribution model.
3. Generate a current release-variant SBOM and reconcile Gradle, native, static, vendored and seven submodule components.
4. Compare all four FFmpeg ABI manifests and binary hashes to the signed package; provide required source/relinking material.
5. Complete the model rights register for every bundled and downloadable model, tokenizer, voice, lexicon and sidecar; disable unresolved assets for distribution.
6. Reconcile in-app notices with the exact SBOM and packaged native/model files; verify offline access and source offers.
7. Reconcile privacy policy and Data Safety declarations with release manifest, SDKs, deployed backend and network captures.
8. Complete security tests and deployment-boundary validation; do not represent operator guidance as active isolation.
9. Complete all Code Quality jobs on the final Alpha commit and run release-specific package checks.
10. Record rights-holder/legal approval against the exact source commit, signed package hashes and distribution channel.

**Overall result: NOT CLEARED FOR PUBLIC RELEASE.** The engineering documentation and in-app disclosures have been improved, but legal placeholders, model/asset rights, native dependency reconciliation, privacy/security validation and final CI evidence remain open. This audit is a corrective inventory, not legal clearance.


## 10. Production release gate hardening — follow-up

A fail-closed production legal/redistribution validator is now maintained at `scripts/validate_release_legal_approval.py`. The signed AAB workflow invokes it before preparing the production signing keystore or building the bundle. The Code Quality workflow runs its self-tests.

The initial machine-readable record at [RELEASE_LEGAL_APPROVAL.json](RELEASE_LEGAL_APPROVAL.json) is intentionally **BLOCKED**. The gate requires:
- removal and legal approval of project-license placeholders;
- no unresolved model/asset rights reviews, including Granite TTM-R2;
- an affirmative rights-holder and qualified legal-review record;
- explicit approval of upstream software/SBOM, FFmpeg, model/non-code assets, in-app notices, privacy/Data Safety and security;
- an approval record bound to the exact reviewed source parent commit.

This change does not grant rights or mark any artifact approved. It prevents the signed production workflow from proceeding while the current known legal and asset-rights blockers remain. QA and Code Quality builds are not treated as production distribution approval.
