# Beta Documentation and Native Integration Audit

**Audit date:** 2026-12-22  
**Repository/branch:** `AssayFlux/Director-X` / `Beta`  
**Scope:** Every tracked Markdown document under `docs/`, root `BETA_PLAN.md`, and their claims compared with native-media source/workflow integration.  
**Method:** Static GitHub tree and source inspection. No Android/NDK build, Python test execution, emulator/device test, or media-fixture execution is claimed.

## 1. Executive assessment

Beta contains a substantial C++/JNI + standalone FFmpeg implementation baseline, but its documentation had drifted from repository reality. The original `BETA_PLAN.md` describes a future Rust+C++ architecture and said implementation was planning-only. The Phase 0–3 documents describe the newer C++/JNI implementation while leaving four operations and device acceptance open.

The original masterplan has been preserved and updated with a current-state reconciliation and staged delivery plan. This document is its detailed companion audit.

**Overall status: partially integrated; end-to-end acceptance is not established.** Four media operations remain unimplemented. CI source wiring has been corrected, but the cross-repository artifact secret and successful workflow evidence remain outstanding.

## 2. Documents reviewed

| Document | Subject | Audit result |
|---|---|---|
| `BETA_PLAN.md` | Original isolated Rust+C++ target architecture | Valuable long-term charter; planning-only status was stale. Updated without removing the original architecture. |
| `docs/native-media/PHASE-0-3-AUDIT-BASELINE.md` | Audit scope and commands | Consistent with C++/JNI baseline and four deferred operations. Commands are proposed checks, not evidence they passed. |
| `docs/native-media/PHASE-0-3-EXECUTION-LEDGER.md` | Current architecture and operation coverage | Useful concise ledger; correctly lists four deferred operations. |
| `docs/native-media/PHASE-0-COMPLETION-REPORT.md` | Phase 0 audit and wrapper removal | Correctly separates source changes from outstanding build/device validation. |
| `docs/native-media/PHASE-1-ARCHITECTURE.md` | Kotlin/JNI/C++ boundary | Mostly consistent; retains Media3 composition/export and names `libdirectorx_media.so`. Device/build acceptance remains open. |
| `docs/native-media/PHASE-2-NATIVE-BUILD.md` | Standalone FFmpeg runtime | Consistent with locked ABI artifacts; correctly separates runtime packaging from operation completion. |
| `docs/native-media/PHASE-3-NATIVE-OPERATIONS.md` | Operation status and deferred features | Best operation-status reference; explicitly lists the four missing operations and acceptance gates. |

No other tracked Markdown documents were present under `docs/` at the audited Beta tree. Root `BETA_PLAN.md` was reviewed separately.

## 3. Current integration findings

### 3.1 Source architecture

Observed source structure:
- Kotlin compatibility/feature layer under `app/src/main/java/com/directorx/editor/engine/`.
- Typed native API under `app/src/main/java/com/directorx/editor/nativeengine/`.
- JNI/C++ bridge at `app/src/main/cpp/jni/native_media_bridge.cpp`.
- CMake target currently named `directorx_media`, producing `libdirectorx_media.so`.
- FFmpeg lock and immutable ABI artifact manifest under `third_party/ffmpeg/`.
- No Rust workspace or Rust/C++ FFI integration was identified in the reviewed baseline.

The native path calls FFmpeg C APIs directly. FFmpegKit is not the intended runtime. Raw FFmpeg command-string execution is explicitly rejected.

### 3.2 Existing typed operations

Phase 3 reports dispatcher support for probe, stream-copy trim, subtitle extraction, concatenate, WAV extraction, PCM S16LE extraction, PCM16LE-to-M4A, editing proxy/transcode, and frame-rate normalization. These are source-level coverage claims; each still needs real-runtime execution, output checks and device regression evidence.

### 3.3 Four missing operations

The Kotlin compatibility layer has fail-closed placeholders for:
1. Reverse video/audio.
2. Image-sequence encoding.
3. Subtitle burn-in.
4. Loudness normalization.

A library/filter being present does not make an application operation implemented. Each needs typed contract, JNI declaration, C++ implementation, consumer integration, cancellation/resource policy and media-fixture tests.

### 3.4 CI and runtime delivery

Source changes now present on Beta:
- Android CI push and pull-request filters include Beta.
- Android CI invokes `scripts/guard_no_legacy_ffmpeg_api.py`.
- Native integration CI includes Beta.
- Native integration CI is configured to retrieve locked ABI artifacts from `AssayFluxIndia/Director-X`.
- ARMv7 packaging selects `ffmpeg-abi-armeabi-v7a-neon`.

**Blocking configuration:** native integration requires Actions secret `SOURCE_REPO_ARTIFACT_TOKEN` with Actions read permission on `AssayFluxIndia/Director-X`. Until configured and a workflow run passes, cross-repository retrieval is configured but unverified.

The ordinary Android QA workflow does not fetch the locked FFmpeg runtime before `:app:assembleQa`. CMake permits a diagnostic-only stub in non-Release builds when runtime inputs are absent. A green QA compile alone is not proof that FFmpeg was linked. The native integration workflow is the intended real-runtime compile gate.

### 3.5 Packaging helper

`scripts/test_ffmpeg_native_runtime.py` imported `scripts/package_ffmpeg_native_runtime.py`, which was missing. The helper module has now been added with ELF identity, LOAD segment alignment and ARMv7 NEON library-name validation. This source repair is not validated until the Python tests run.

## 4. Documentation inconsistencies

1. **Rust status:** masterplan describes Rust as target control plane; current native code is C++/JNI. The plan now marks Rust as not integrated and requires an ADR before implementation.
2. **Library identity:** Phase 1/current CMake use `libdirectorx_media.so`; target masterplan used `libdirectorx_native.so`. Current artifact name is authoritative unless a coordinated rename is approved.
3. **Media3/export boundary:** Phase 1/3 retains Media3 for existing preview and final composition/export. Broader target plan proposes Rust export orchestration. Preserve current Media3 behavior until a separately approved, parity-tested migration.
4. **Phase completion:** Phase documents describe delivered phase work but retain unchecked acceptance gates; they are not proof of device readiness.
5. **Runtime availability:** CMake source configuration or stub-capable QA build is not equivalent to linking the locked FFmpeg payloads for all ABIs.
6. **Filter availability:** a filter capability check is not proof an application operation is implemented.

These conflicts are reconciled in Sections 27–29 of `BETA_PLAN.md`. Original target architecture and Beta isolation charter are retained.

## 5. Required delivery sequence

### Gate 0 — Baseline
- Keep development on Beta; record exact commit SHA.
- Keep Alpha independent: no merge, rebase, cherry-pick or synchronization.
- Run repository audit and verify the source tree.

### Gate 1 — CI and runtime supply chain
- Configure `SOURCE_REPO_ARTIFACT_TOKEN` with source-repository Actions read access.
- Run native integration and verify artifact IDs, checksums, ABI coverage and ARMv7 NEON selection.
- Make native-enabled QA fail if it builds the diagnostic stub.
- Run Android QA assembly, unit tests, lint, migration guard and native packaging tests.

### Gate 2 — JNI/runtime correctness
- Verify Kotlin declarations against native JNI exports.
- Load the real runtime on all four ABIs.
- Verify DT_NEEDED closure, SONAMEs, symbols and 16 KB page alignment.
- Test SAF descriptors, Unicode/non-BMP paths, cancellation, lifecycle and cleanup.

### Gate 3 — Four missing operations
- Reverse video/audio with bounded frame/audio spooling, timestamp correctness and A/V sync.
- Image-sequence encoding with ordered frame descriptors, rational PTS, gap/duplicate policy and optional audio mapping.
- Subtitle burn-in with libass/subtitles capability, ASS/SSA styling, font fallback and audio preservation.
- EBU R128 loudness normalization with defined integrated LUFS, true-peak, LRA, silence and pass strategy.
- Each operation needs typed Kotlin/JNI/C++ implementation, cancellation, bounded resources, temporary output/atomic publish and deterministic fixture tests.

### Gate 4 — Feature parity
- Audit every compatibility-engine consumer.
- Test VFR, non-zero timestamps, B-frames, audio sync, rotation, odd dimensions, HDR/10-bit, codec availability, malformed inputs, large files and cancellation races.
- Verify SAF input/output and output metadata.
- Preserve Media3 paths unless a separate migration is accepted.

### Gate 5 — Rust architecture decision
- Do not add Rust merely to satisfy a diagram. Record an ADR with measurable value and migration cost.
- If approved, add canonical versioned C ABI and Rust workspace incrementally.
- Keep FFmpeg contexts and buffers owned by C++ behind opaque handles.

### Gate 6 — Acceptance
- Run full unit, instrumentation and device matrix.
- Verify memory, cancellation, stress, thermal, packaging, licensing and SBOM gates.
- Publish exact commit SHA and workflow links in final acceptance report.

## 6. Completion evidence required

A completion report must include:
- Exact Beta commit SHA.
- Successful Android CI and native integration workflow runs.
- Confirmation real FFmpeg—not diagnostic stub—was linked for all four ABIs.
- Artifact IDs and SHA-256 verification.
- Python packaging/runtime test results.
- Android unit and instrumentation test results.
- Device/ABI matrix, operations tested and fixture IDs.
- Output validation for timestamps, A/V sync, metadata and playable output.
- Four deferred-operation test evidence.
- Licensing, notices, source-offer and SBOM evidence.

## 7. Audit limitations

This is a static documentation/source audit. No build or test result is implied. No secret was read or created. No external source artifact was downloaded. An authorized repository maintainer must configure the cross-repository credential.

## 8. Change record

- Updated `BETA_PLAN.md` on Beta to distinguish target architecture from current C++/JNI implementation, reconcile contradictions and add staged execution gates.
- Added this detailed audit on Beta.
- CI, artifact retrieval and packaging-helper source fixes are recorded in the Beta plan; runtime success remains pending CI evidence.
