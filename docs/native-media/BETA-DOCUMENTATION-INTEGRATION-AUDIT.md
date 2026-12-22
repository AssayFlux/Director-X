# Beta Documentation and Native Integration Audit

**Audit date:** 2026-12-22  
**Repository/branch:** `AssayFlux/Director-X` / `Beta`  
**Scope:** Every tracked Markdown document under `docs/`, the root `BETA_PLAN.md`, and their claims compared with the current native-media integration files.  
**Method:** GitHub repository-tree and source-file inspection. No Android/NDK build, Python test suite, emulator test, physical-device test, or media-fixture execution was performed for this audit.

## 1. Executive assessment

Beta contains a substantial native C++/JNI + standalone FFmpeg implementation baseline, but its documentation had drifted from the actual repository state. The original `BETA_PLAN.md` described a future Rust+C++ architecture and said implementation was planning-only. The Phase 0–3 documents describe the newer C++/JNI implementation, while explicitly leaving four operations and device acceptance open.

The original masterplan has now been preserved and updated with a clearly separated current-state reconciliation and staged execution plan. This audit document is the companion record.

**Overall status: partially integrated; end-to-end acceptance is not established.** The four missing media operations remain missing. CI wiring has been corrected in source, but the cross-repository artifact secret and successful workflow evidence are still outstanding.

## 2. Documents reviewed

| Document | Main subject | Audit result |
|---|---|---|
| `BETA_PLAN.md` | Original isolated Rust+C++ target architecture | Valuable long-term charter; original planning-only status was stale and contradicted current source. Updated with current-state and execution-plan sections without removing the original architecture. |
| `docs/native-media/PHASE-0-3-AUDIT-BASELINE.md` | Repository audit scope and commands | Consistent with the C++/JNI baseline and four deferred operations. Commands are proposed verification, not proof they have passed. |
| `docs/native-media/PHASE-0-3-EXECUTION-LEDGER.md` | Current architecture and operation coverage | Useful concise ledger. Explicitly lists all four deferred operations. Needs updates after each verified gate. |
| `docs/native-media/PHASE-0-COMPLETION-REPORT.md` | Phase 0 repository audit and wrapper removal | Correctly distinguishes delivered source changes from outstanding builds/device validation. “Completion” refers to Phase 0 audit work, not native engine completion. |
| `docs/native-media/PHASE-1-ARCHITECTURE.md` | Kotlin/JNI/C++ boundary | Mostly consistent with current implementation; says Media3 retains preview/final composition/export and names `libdirectorx_media.so`. Its build/device acceptance item remains unchecked. |
| `docs/native-media/PHASE-2-NATIVE-BUILD.md` | Standalone FFmpeg runtime | Consistent with locked ABI artifacts and the C runtime approach. It correctly separates runtime packaging from operation completion and device validation. |
| `docs/native-media/PHASE-3-NATIVE-OPERATIONS.md` | Native operations and deferred features | Best current operation-status reference. Lists supported dispatcher operations and the exact four missing operations. Acceptance gates remain open. |

No other tracked Markdown files were present under `docs/` at the audited Beta tree. The root `BETA_PLAN.md` was reviewed separately.

## 3. Integration findings

### 3.1 Current source architecture

Observed source structure:
- Kotlin compatibility/feature layer under `app/src/main/java/com/directorx/editor/engine/`.
- Typed native-engine API under `app/src/main/java/com/directorx/editor/nativeengine/`.
- JNI/C++ bridge under `app/src/main/cpp/jni/native_media_bridge.cpp`.
- CMake target currently named `directorx_media`, producing `libdirectorx_media.so`.
- FFmpeg runtime lock and immutable ABI artifact manifest under `third_party/ffmpeg/`.
- No Rust workspace or Rust/C++ FFI implementation was identified in the reviewed current baseline.

The existing native path calls FFmpeg C APIs directly. FFmpegKit is not the intended runtime. Raw FFmpeg command-string execution is explicitly rejected by the compatibility engine.

### 3.2 Supported operation declarations

The Phase 3 document reports typed dispatch for:
- Probe
- Stream-copy trim
- Subtitle extraction
- Concatenate
- WAV extraction
- PCM S16LE extraction
- PCM16LE-to-M4A encoding
- Editing proxy/transcode
- Frame-rate normalization

These are source-level coverage statements. Each still requires ABI-linked execution, output checks and device regression evidence.

### 3.3 Four missing operations

The Kotlin compatibility layer has explicit fail-closed placeholders for:
1. Reverse video/audio.
2. Image-sequence encoding.
3. Subtitle burn-in.
4. Loudness normalization.

The four operations are not implemented merely because libavfilter or a relevant filter is included in a build. Each requires a typed contract, JNI declaration, C++ implementation, consumer integration, cancellation/resource policy and media-fixture tests.

### 3.4 CI and runtime delivery

The following source changes are present on Beta:
- Android CI push and pull-request filters include Beta.
- Android CI calls the existing `scripts/guard_no_legacy_ffmpeg_api.py`.
- Native integration CI includes Beta.
- Native integration CI is configured to retrieve locked ABI artifacts from `AssayFluxIndia/Director-X`.
- ARMv7 packaging selects `ffmpeg-abi-armeabi-v7a-neon`.

**Blocking configuration:** native integration requires the repository Actions secret `SOURCE_REPO_ARTIFACT_TOKEN`, with permission to read Actions artifacts in `AssayFluxIndia/Director-X`. Until the secret is configured and the workflow passes, artifact retrieval is configured but unverified.

The normal Android QA workflow does not fetch the locked FFmpeg runtime before building. CMake allows a diagnostic-only stub for non-Release configurations when FFmpeg inputs are absent. Therefore a green QA compile by itself must not be interpreted as proof that the real FFmpeg runtime was linked. The native integration workflow is the intended real-runtime compile gate.

### 3.5 Packaging test helper

The existing `scripts/test_ffmpeg_native_runtime.py` imported `scripts/package_ffmpeg_native_runtime.py`, but that module was missing from the audited tree. A helper module has been added on Beta with ELF identity, LOAD segment alignment and ARMv7 NEON library-name validation functions. This source repair remains unverified until the Python test suite executes successfully.

## 4. Documentation inconsistencies to control

1. **Rust status:** `BETA_PLAN.md` describes Rust as the target control plane; current native code is C++/JNI. The plan now explicitly labels Rust as not yet integrated and requires an ADR before implementation.
2. **Native library name:** Phase 1 and current CMake use `libdirectorx_media.so`; the original target plan used `libdirectorx_native.so`. Current artifact name is authoritative unless a coordinated rename is approved.
3. **Media3/export boundary:** Phase 1/3 keeps Media3 responsible for existing preview and final composition/export. The broader masterplan proposes Rust export orchestration. Preserve current Media3 behavior until an explicit migration is designed and parity-tested.
4. **Phase completion:** Phase 0/1/2/3 documents describe work completed in those phases but retain unchecked acceptance gates. They must not be read as proof of device-ready completion.
5. **Runtime availability:** source-level CMake configuration and a stub-capable QA build are not equivalent to linking the locked FFmpeg payloads for all ABIs.
6. **Filter availability:** a library/filter capability check is not proof that an application operation is implemented or usable.

These conflicts are reconciled in Sections 27–29 of `BETA_PLAN.md`. The original target architecture and Beta isolation charter are retained.

## 5. Required delivery sequence

### Gate 0 — Baseline
- Preserve Beta-only development and record exact commit SHA.
- Keep Alpha independent; no merge, rebase, cherry-pick or synchronization.
- Run the repository audit and verify the source tree.

### Gate 1 — CI/runtime supply chain
- Add `SOURCE_REPO_ARTIFACT_TOKEN` to Beta repository Actions secrets.
- Run native integration and verify each locked artifact ID, checksum, ABI and ARMv7 NEON variant.
- Make native-enabled QA fail if it builds the diagnostic stub.
- Run Android QA assembly, unit tests, lint, FFmpeg migration guard and native runtime packaging tests.

### Gate 2 — JNI and runtime correctness
- Verify Kotlin JNI declarations against native exports.
- Load the real runtime on all four ABIs.
- Verify DT_NEEDED closure, SONAMEs, symbols and 16 KB page alignment.
- Test SAF descriptors, Unicode/non-BMP paths, cancellation, lifecycle and resource cleanup.

### Gate 3 — Four missing operations
- Implement reverse video/audio.
- Implement image-sequence encoding with optional audio and explicit timestamps.
- Implement subtitle burn-in with libass/subtitles capability and font fallback.
- Implement EBU R128 loudness normalization with explicit target semantics.
- Add typed contracts, JNI/C++ implementation, cancellation, bounded resource use, atomic output and deterministic regression fixtures for each.

### Gate 4 — Feature parity
- Audit all consumers of the compatibility engine.
- Validate VFR, non-zero timestamps, B-frames, audio sync, rotation, odd dimensions, HDR/10-bit, codec availability, malformed inputs and large-file behavior.
- Verify SAF input/output behavior and output metadata.
- Preserve Media3 paths unless a separately accepted migration replaces them.

### Gate 5 — Architecture decision
- Decide whether/when to integrate Rust based on an ADR and measurable value.
- If approved, add canonical versioned C ABI and move control-plane responsibilities incrementally.
- Keep FFmpeg contexts and buffers owned by C++.

### Gate 6 — Acceptance
- Run full unit, instrumentation and device matrix.
- Verify memory, cancellation, stress, thermal, packaging, license and SBOM gates.
- Publish workflow links and exact commit SHA with the final acceptance report.

## 6. Evidence required before declaring completion

A completion report must include:
- Exact Beta commit SHA.
- Successful Android CI run and native integration workflow run.
- Confirmation that the real FFmpeg runtime—not the diagnostic stub—was linked for all four ABIs.
- Artifact IDs and SHA-256 verification.
- Python packaging/runtime test results.
- Android unit and instrumentation test results.
- Device/ABI matrix with tested operations and media fixture IDs.
- Output validation for audio/video timestamps, sync, metadata and playable output.
- Four deferred-operation test evidence.
- Licensing, notices, source-offer and SBOM evidence.

## 7. Audit limitations

This was a static repository/documentation audit. No build or test result is implied. No secret was read or created. No external source repository artifact was downloaded. The cross-repository credential must be configured by an authorized repository maintainer.

## 8. Change record

- `BETA_PLAN.md` updated to distinguish target architecture from the current C++/JNI baseline, preserve the original plan, reconcile contradictions and add an ordered execution roadmap.
- This document added as the detailed documentation/integration audit.
- CI, artifact retrieval and packaging-helper source fixes are recorded in the Beta plan; their runtime success remains pending CI evidence.
