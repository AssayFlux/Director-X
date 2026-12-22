# Director-X Beta — Isolated Rust + C++ Native Engine Masterplan

**Document status:** Architecture and delivery masterplan  
**Target branch:** `Beta` only  
**Implementation status:** Partial C++/JNI + standalone FFmpeg runtime implementation exists; Rust control plane, four media operations, feature parity, and device validation remain incomplete  
**Target architecture:** Kotlin Android shell + C++ JNI/platform/FFmpeg adapter + Rust engine core + FFmpeg shared libraries
**Current implementation baseline:** Kotlin + C++ JNI + standalone FFmpeg C libraries; Rust is not yet integrated  
**Branch relationship:** Permanently independent from `Alpha`; no merge, pull request, rebase, cherry-pick, synchronization or shared-history transfer

---

## 0. Executive decision

Director-X Beta is an independent engineering line for a new native media engine. It is not an upgrade branch, staging branch, release branch or integration branch for Alpha. Beta has its own root history and must remain a separate product-development line.

The target engine uses three distinct execution layers:

1. **Kotlin** remains the Android application layer: UI, lifecycle, permissions, MediaStore, Storage Access Framework (SAF), Android services and user-facing workflows.
2. **Rust** owns the engine's safety-critical orchestration and data model: project validation, timeline model, render-graph planning, scheduling, cancellation, bounded queues, resource policy and export coordination.
3. **C++** provides the narrow Android JNI façade, platform-specific native adapters and the FFmpeg integration layer. It owns FFmpeg contexts and other C/C++ resources through RAII and exposes a small C ABI to Rust.

**FFmpeg is a C library family**, not a C++ engine. C++ adapters call its libav* APIs directly. Rust does not independently manipulate FFmpeg contexts in the initial architecture. This avoids two competing FFmpeg ownership systems.

### Target shared-library strategy

Start with one Director-X shared library, `libdirectorx_native.so`, containing the JNI façade, C++ adapters and statically linked Rust core. Package only the FFmpeg shared libraries actually required by the selected build configuration and their complete transitive dependencies.

The expected FFmpeg family is:

- `libavutil.so`
- `libavcodec.so`
- `libavformat.so`
- `libswresample.so`
- `libswscale.so`
- `libavfilter.so` only if the selected filter graph requires it

This is not a fixed library-count requirement. The final package must be derived from the pinned FFmpeg configuration, linker output and runtime dependency closure. Do not split every internal module into its own .so. Rust crates and C++ components can remain independently testable source modules while being linked into one runtime library.

---

## 1. Non-negotiable branch isolation charter

### 1.1 Permanent separation

- `Beta` is an independent line with its own root commit history.
- Do not merge, rebase, cherry-pick, synchronize or transplant commits between `Beta` and `Alpha`.
- Do not create a pull request from Beta to Alpha or from Alpha to Beta.
- Do not use Alpha as a base, remote tracking source, dependency, build input or source of copied commits.
- Do not change the repository default branch, release branch or Alpha branch while working on Beta.
- Do not make Beta a prerequisite for building or releasing Alpha.
- Do not make Alpha a prerequisite for building or releasing Beta.
- Do not rewrite Beta's root history after implementation begins.
- Any future exchange of ideas or code requires a separate, explicit architectural decision and a deliberate manual reimplementation/transfer review. It is not part of this plan.

### 1.2 What “non-mergeable” means operationally

Git hosting platforms may permit an administrator to force unrelated histories together. Therefore, documentation alone cannot make a branch mathematically impossible to merge. The intended guarantee is:

1. Keep Beta's history rooted independently, with no common ancestor with Alpha.
2. Never open cross-branch pull requests.
3. Never use merge, rebase, cherry-pick or synchronization commands between them.
4. If repository administration permits, add ruleset/branch controls that reject cross-line pull requests and restrict force pushes/deletions without preventing normal Beta development.
5. Add CI checks that fail if a Beta workflow is asked to integrate Alpha, or if a proposed Beta change contains a forbidden cross-line merge.
6. Review branch ancestry and repository rules periodically.

Do not claim that a hosting-side ruleset exists until it has been configured and verified. Do not change default-branch or release settings to enforce this policy.

### 1.3 Beta-only change rule

All implementation commits, documentation changes, CI workflows, releases and issue references for this native-engine line target Beta only. No PR is required to Alpha. Beta's own PRs, if later used for collaboration, must target Beta itself and must not import Alpha history.

---

## 2. Scope and explicit exclusions

### 2.1 In scope

- Rust + C++ native engine architecture.
- Android NDK, CMake, Ninja and Cargo build integration.
- JNI boundary between Kotlin and native runtime.
- A stable, versioned C ABI between Rust and C++.
- Direct FFmpeg libav* API integration.
- FFmpeg source/build provenance, dependency closure and licensing records.
- SAF/content URI and file-descriptor handling.
- Media probing, demuxing, decoding, filtering, scaling, resampling, mixing, encoding and muxing.
- Timeline model, render graph and deterministic execution.
- CPU processing first; hardware acceleration only after backend-specific validation.
- Resource ownership, bounded memory, cancellation and recovery.
- Native testing, fuzzing, profiling, device testing and release validation.
- Project compatibility and migration evidence.

### 2.2 Out of scope unless separately approved

- AI/ML redesign, migration or new model runtimes.
- CPython embedding or Python-based AI.
- Changes to Alpha or cross-branch integration.
- Unrelated UI redesign, product features or backend changes.
- New project-file formats or destructive user-data migrations.
- Removing the existing Kotlin processing path before native parity is proven.
- Claiming hardware acceleration without verified backend selection.
- Building an unrestricted plugin ABI before there is a demonstrated use case.

Existing AI/ML components remain untouched. This plan does not authorize their removal or migration.

---

## 3. Architecture and responsibility boundaries

### 3.1 Runtime topology

```text
Android application (Kotlin)
  ├── UI, lifecycle, permissions, SAF, MediaStore
  └── JNI calls
        |
        v
C++ JNI façade — libdirectorx_native.so
  ├── JNI argument validation and thread attachment
  ├── C ABI adapter / opaque native handles
  ├── Android file-descriptor and platform adapters
  └── FFmpeg adapter layer (libav* API)
        ^                         |
        | C ABI                   | owned FFmpeg contexts
        v                         v
Rust engine core              FFmpeg shared libraries
  ├── engine/session model       ├── libavutil
  ├── project validation        ├── libavcodec
  ├── timeline and time model   ├── libavformat
  ├── render-graph planning     ├── libswresample
  ├── scheduler and queues     ├── libswscale
  ├── memory/resource policy   └── libavfilter (if required)
  ├── export orchestration
  └── cancellation/state
```

The diagram describes responsibility, not a requirement that every box be a separate shared library.

### 3.2 Rust responsibilities

Rust is the engine control plane and owns:

- Engine and session state machines.
- Validated project representation.
- Timeline data model and rational time calculations.
- Render-graph construction, validation and dependency planning.
- Job scheduling and bounded work queues.
- Cancellation propagation and progress aggregation.
- Resource budgets and memory-pressure policy.
- Export orchestration and output validation.
- Structured internal errors and diagnostic context.
- Safe parsing of project metadata and untrusted configuration.

Rust must not directly free C++ allocations or FFmpeg objects. Those resources remain behind C++-owned opaque handles.

### 3.3 C++ responsibilities

C++ is the platform/media adapter layer and owns:

- JNI entry points and JNI reference lifecycle.
- Android NDK interfaces that require C/C++ integration.
- FFmpeg contexts, packets, frames, filter graphs and I/O contexts.
- Custom AVIO adapters for file descriptors or controlled input/output streams.
- Media codec and format adapter implementations.
- Platform hardware-backend adapters, if later enabled.
- RAII wrappers and deterministic destruction for all C++/FFmpeg resources.

C++ must not become a second project/timeline scheduler. It receives validated operations or render tasks from Rust and reports structured results.

### 3.4 Kotlin responsibilities

Kotlin remains responsible for:

- User interface and editor interactions.
- Android application lifecycle and process recreation.
- Permission requests and persisted URI grants.
- SAF picker integration and content URI access.
- Opening and duplicating file descriptors safely.
- Foreground service/notification policy where required.
- Passing validated native requests and receiving progress/events.
- Maintaining user-visible state and compatibility with existing app flows.

Do not pass a raw path assumption for every content URI. Android-selected media may only be accessible through a granted URI or file descriptor.

### 3.5 Single ownership rule

Every resource must have exactly one authoritative owner. Other layers may borrow it only under a documented lifetime contract. No shared mutable resource may be independently destroyed by Rust, C++ and Kotlin.

---

## 4. Native library and linking policy

### 4.1 Initial packaging model

Preferred initial model:

- `libdirectorx_native.so`: JNI + C++ adapters + linked Rust core.
- FFmpeg shared libraries: only those required by the configured feature set and dependency closure.
- Android system libraries: dynamically provided by the OS and not copied into the APK.

Build Rust as a static library for the Android target and link it into the C++ shared library initially. Keep Rust crates modular. Do not create `librust_core.so` solely to separate languages.

### 4.2 Optional future split

A separate shared library may be introduced only when a measured or operational requirement justifies it, such as independent loading, a genuine optional backend, or a separately versioned component. Candidate future modules include GPU backend or plugin host. They are not required for the first engine.

### 4.3 Required library inventory

For each ABI, generate and retain:

- Packaged .so file list.
- ELF class and machine architecture.
- SONAME and DT_NEEDED dependency list.
- Minimum Android API compatibility.
- Exported symbol list.
- Build ID and debug-symbol mapping.
- SHA-256 checksums.
- License and source provenance.
- 16 KB page-size compatibility evidence.
- APK/AAB packaging and split-install evidence.

The final FFmpeg set must be discovered from the exact pinned build, not copied from a generic list. Do not package libraries that are unused, unavailable for the ABI, or incompatible with the selected Android API baseline.

---

## 5. Rust/C++/JNI interface contract

### 5.1 Boundary design

Use a narrow C ABI with:

- Opaque handles.
- Fixed-width integer types.
- Explicit structure size and ABI version fields.
- Explicit ownership and release functions.
- Caller-provided output buffers or documented allocation/free pairs.
- Stable error codes.
- Explicit cancellation and callback registration.
- No language-specific containers or object layouts.

Do not expose Rust `String`, `Vec`, references, traits, enums with unspecified layout, C++ classes, exceptions, or FFmpeg structs across the boundary.

### 5.2 Error and exception rules

- No C++ exception may cross a C ABI or JNI boundary. Catch exceptions inside C++ and translate them to error codes.
- No Rust panic may unwind into C++ or JNI. Define and test the panic strategy; use explicit error returns for expected failures.
- Do not use panics/exceptions for ordinary control flow.
- Error messages must be bounded, sanitized and safe to display/log.
- Include operation context and a stable machine-readable error category.
- Preserve the underlying FFmpeg error code for diagnostics without leaking sensitive file paths.

### 5.3 Callback rules

- Callbacks must have documented thread, ordering and lifetime guarantees.
- Never invoke Kotlin UI work from a decoder/worker thread.
- Attach/detach native threads to the JVM correctly when JNI callbacks are required.
- Do not hold engine locks while invoking external callbacks.
- Callback registration must be revoked before session destruction.
- Prevent callbacks from reaching a destroyed session or stale JNI global reference.
- Coalesce progress events to avoid flooding the UI.

### 5.4 Handle safety

- Validate null, stale, duplicate and wrong-type handles.
- Prefer generation-tagged handles or an internal registry to detect use-after-destroy.
- Make destroy operations idempotent where practical.
- Reject calls after shutdown.
- Do not trust pointers or sizes received from JNI/FFI.
- Define concurrent-call behavior for every public function.

### 5.5 Interface versioning

Every public native interface must expose an API version and capability query. Structure evolution must use size/version fields or new functions; never silently reinterpret an old structure layout. Kotlin and native runtime must fail clearly on incompatible versions.

---

## 6. Rust workspace design

Use a Cargo workspace with narrowly scoped crates. Keep dependencies minimal and pinned through the lockfile.

Proposed crates:

| Crate | Responsibility |
|---|---|
| `dx-types` | Shared validated types, IDs, rational time and enums |
| `dx-errors` | Stable internal error taxonomy and diagnostic context |
| `dx-project` | Project model, schema validation and serialization |
| `dx-timeline` | Tracks, clips, trims, timing and synchronization model |
| `dx-render-graph` | Graph construction, validation and dependency analysis |
| `dx-scheduler` | Job planning, bounded queues, backpressure and cancellation |
| `dx-memory` | Resource budgets, accounting and buffer-pool policy |
| `dx-engine` | Engine/session state machine and orchestration |
| `dx-export` | Export planning, progress aggregation and output verification |
| `dx-ffi` | C ABI exports and safe wrappers around foreign handles |

Crate boundaries are logical source boundaries, not shared-library boundaries.

### Rust implementation rules

- Prefer safe Rust; every `unsafe` block requires a local safety explanation and review.
- Keep unsafe code concentrated in the FFI/foreign-buffer boundary.
- Use checked arithmetic for sizes, offsets, timestamps and allocation calculations.
- Avoid unbounded channels and unbounded task creation.
- Avoid holding locks during media processing or callbacks.
- Use explicit cancellation tokens and cooperative shutdown.
- Pin dependencies and review transitive dependency changes.
- Do not add asynchronous runtime complexity until a concrete requirement exists.
- Define panic behavior for release and test builds; no unwind may cross FFI.
- Add property tests for time calculations, timeline invariants and graph validation.

---

## 7. C++ module design

Proposed internal modules:

- `jni/`: JNI entry points, reference management and Kotlin callbacks.
- `abi/`: C ABI implementation and Rust-callable declarations.
- `ffmpeg/format/`: demuxing, muxing and custom AVIO.
- `ffmpeg/codec/`: decoder/encoder contexts and packet/frame flow.
- `ffmpeg/filter/`: filter graph setup and execution.
- `ffmpeg/audio/`: resampling, channel mapping and audio processing.
- `ffmpeg/video/`: scaling, pixel formats and frame conversion.
- `platform/android/`: file descriptors, API-specific adapters and platform capability detection.
- `diagnostics/`: native logging, crash symbols and metrics.
- `tests/`: C++ unit and integration tests.

### C++ implementation rules

- Use RAII wrappers for every FFmpeg allocation and Android native resource.
- Check every FFmpeg return code and distinguish EOF, EAGAIN, cancellation and fatal errors.
- Follow FFmpeg send/receive and flush/drain protocols correctly.
- Never assume one packet produces one frame or one frame produces one packet.
- Respect stream time bases and timestamp discontinuities.
- Avoid hidden global mutable state.
- Keep exported symbols minimal and visibility hidden by default.
- Do not use raw owning pointers without a documented reason.
- Do not let C++ own Rust objects directly; use opaque C ABI handles.
- Add sanitizers to host-native test builds where supported.

---

## 8. Media pipeline design

### 8.1 Probe and input

- Open only authorized sources.
- Support SAF descriptors and custom AVIO where needed.
- Apply bounded probe sizes and timeouts.
- Inspect container, streams, codecs, dimensions, frame rates, sample rates, channel layouts and duration.
- Treat metadata as untrusted.
- Handle absent, incorrect and changing duration/timestamp information.

### 8.2 Demux and packet flow

- Demux into bounded packet queues.
- Preserve stream identity and packet timestamps.
- Handle interleaving, discontinuities, corrupt packets and end-of-file.
- Apply backpressure when downstream stages are slower.
- Ensure cancellation can interrupt blocking I/O safely.

### 8.3 Decode

- Support delayed frames and decoder draining.
- Handle variable frame rate and missing timestamps.
- Track pixel and sample formats explicitly.
- Avoid unnecessary frame copies.
- Enforce resolution, channel, sample-rate and memory limits.
- Test corrupt and truncated inputs.

### 8.4 Video processing

- Define canonical internal frame metadata.
- Keep timestamp/time-base values rational.
- Support scaling, crop, pixel-format conversion and filter execution.
- Specify color range, colorspace, transfer characteristics and chroma handling.
- Avoid accidental color shifts during conversion.
- Ensure deterministic frame ordering.
- Keep CPU processing as the baseline before introducing hardware paths.

### 8.5 Audio processing

- Define sample format, sample rate, channel layout and timestamp contracts.
- Support resampling and channel mapping.
- Mix tracks with deterministic gain and clipping policy.
- Handle gaps, overlaps, silence and discontinuities.
- Preserve synchronization with the timeline clock.
- Test drift over long-duration projects.

### 8.6 Encode and mux

- Validate output settings before starting.
- Configure encoder time bases and supported pixel/sample formats.
- Handle encoder delay, flushing and delayed packets.
- Rescale timestamps correctly between stream and codec time bases.
- Write container metadata and finalize trailers.
- Write to a temporary destination where possible, then commit/rename only when the output is complete and valid.
- Do not report success until output validation succeeds.

---

## 9. Timeline and render-graph contract

### 9.1 Time model

- Use rational time and explicit time bases as the source of truth.
- Avoid floating point for authoritative clip boundaries and frame scheduling.
- Define rounding rules for frame boundaries.
- Define behavior for variable frame-rate inputs and constant-frame-rate output.
- Test overflow, negative values, zero denominators and extreme durations.

### 9.2 Timeline semantics

Specify and test:

- Track ordering and compositing priority.
- Clip start/end and source in/out points.
- Trim, split, move, ripple and gap semantics.
- Overlap and transition semantics.
- Audio/video synchronization.
- Frame-boundary rounding.
- Missing media and relink behavior.
- Project save/load compatibility.

### 9.3 Render graph

- Validate graph acyclicity and resource dependencies.
- Separate graph planning from backend execution.
- Define deterministic ordering for nodes with equivalent dependencies.
- Propagate cancellation and errors through dependent nodes.
- Bound in-flight frames and buffers.
- Make graph execution observable and reproducible.

---

## 10. Memory, concurrency and performance

### Memory policy

- Define per-session and global memory budgets.
- Bound packet, frame, audio and task queues.
- Use backpressure rather than unbounded buffering.
- Reuse buffers only with explicit ownership and synchronization.
- Release large resources promptly on cancellation and backgrounding.
- Avoid duplicate full-resolution frame copies.
- Record peak memory by pipeline stage.
- Define behavior under Android memory pressure.

### Concurrency policy

- One authoritative scheduler: Rust.
- C++ may use FFmpeg-internal threads and narrowly scoped I/O helpers, but must not schedule project/timeline jobs independently.
- Kotlin dispatches user commands and lifecycle events; it is not a media worker scheduler.
- Define lock ordering and avoid nested cross-language locks.
- Never call across the ABI while holding locks that the callback path may reacquire.
- Every worker has a bounded lifetime and cancellation path.
- Shutdown order: stop accepting work → cancel → join workers → release C++/FFmpeg resources → invalidate handles → notify Kotlin completion.

### Benchmark policy

Measure:

- Probe latency.
- Decode throughput.
- Render throughput.
- Audio processing throughput.
- Export wall time.
- Peak RSS/PSS and native heap.
- Allocation count and buffer reuse.
- CPU utilization and thread count.
- Battery/energy proxy metrics where measurable.
- Thermal throttling behavior.
- Preview latency and dropped frames.
- Cancellation-to-cleanup latency.

Do not set arbitrary universal performance promises. Establish baseline measurements first, then set per-device-class acceptance thresholds. Correctness and stability take priority over a benchmark win.

---

## 11. Android storage, lifecycle and security

### Storage and SAF

- Kotlin obtains URI permissions and opens the selected content.
- Pass a duplicated/owned file descriptor or a controlled native I/O abstraction.
- Define descriptor ownership and close behavior.
- Do not assume a content URI maps to a filesystem path.
- Support seekable and non-seekable sources explicitly; reject unsupported operations clearly.
- Handle permission revocation, descriptor failure and process recreation.
- Avoid logging full content URIs or private paths.

### Lifecycle

- Native work must not depend on an Activity remaining alive.
- Sessions must survive expected UI recreation or be safely cancelled/recreated according to product behavior.
- Define background execution and foreground-service requirements separately.
- Shutdown must stop new work, request cancellation, join workers, release FFmpeg resources and invalidate handles.
- Avoid blocking the Android main thread during shutdown.

### Threat model

Treat as untrusted:

- Imported media files and metadata.
- Project files and serialized settings.
- Content providers and URI metadata.
- Codec/container parameters.
- JNI/FFI inputs.
- Third-party libraries and build artifacts.

Controls:

- Input and dimension limits.
- Checked size arithmetic.
- Bounded allocations and queues.
- Strict schema validation.
- Path/URI authorization.
- Fuzzing of parsers and boundary functions.
- Dependency and license review.
- Sanitized diagnostics.
- No arbitrary shell command execution from project data.
- No unsafe deserialization of native object layouts.

Rust reduces classes of memory-safety errors in Rust-owned code. It does not make FFmpeg, C++, JNI or the complete application automatically memory-safe.

---

## 12. Hardware acceleration strategy

CPU processing is the correctness baseline. Hardware acceleration is a separately validated backend, not an assumed feature.

- Define a backend capability interface.
- Detect actual device and codec support at runtime.
- Distinguish hardware decode, hardware encode and hardware filtering; one does not imply the others.
- Validate input/output formats and surface/buffer interoperability.
- Handle device-specific failures and fallback explicitly.
- Report the backend actually selected for each stage.
- Compare output correctness and performance against CPU baseline.
- Test thermal behavior, memory pressure and device fragmentation.
- Never silently claim acceleration or silently change output quality.

Initial hardware work should be limited to a narrow, testable path after the CPU pipeline is stable.

---

## 13. FFmpeg provenance, licensing and supply chain

Before integrating any FFmpeg binary:

- Pin an exact source revision or verified distribution.
- Record source URL, commit/tag, checksums and build recipe.
- Record configure flags and enabled/disabled components.
- Record all linked libraries and their licenses.
- Preserve required notices and corresponding source obligations.
- Review the exact licensing implications of enabled components and build options.
- Perform codec patent/legal review for intended distribution territories and use.
- Do not assume an existing AAR is safe for direct linking without inspecting headers, symbols, ABI, build flags and dependency closure.
- Do not mix libraries from incompatible FFmpeg builds.
- Generate an SBOM or equivalent dependency inventory.
- Scan and review dependency updates before adoption.

Licensing approval is a release gate, not an afterthought.

---

## 14. Build system and reproducibility

### Toolchain policy

Pin and document:

- Android Gradle Plugin and Gradle wrapper compatible with the app.
- Android NDK revision.
- CMake and Ninja versions.
- Rust toolchain and target triples.
- C/C++ language standard and compiler flags.
- FFmpeg revision and configure options.
- Third-party dependency revisions.
- Build environment/container image where practical.

Do not upgrade all toolchains at once. Change one major dependency at a time and record compatibility evidence.

### Build outputs

For each supported ABI, build and validate:

- Rust static library.
- C++ objects and JNI façade.
- `libdirectorx_native.so`.
- Required FFmpeg .so dependencies.
- Debug symbols and mapping files.
- APK/AAB package and split metadata.

### ABI policy

Determine supported ABIs from the actual application baseline and target-device requirements. Evaluate at least `arm64-v8a`; retain `armeabi-v7a` only if the product's minimum-device policy requires it. Build `x86_64` when emulator or test coverage requires it. Never assume all dependencies support all ABIs.

### 16 KB page-size readiness

Validate every packaged native ELF and all native dependencies for 16 KB page-size compatibility, including ELF segment alignment and runtime behavior on a 16 KB page-size environment. A single incompatible transitive library can invalidate the package. Record actual tool output and device/emulator test evidence.

---

## 15. Test and verification strategy

No phase is complete because it compiles. Each phase requires automated tests, device evidence and a recorded result.

### 15.1 Rust tests

- Unit tests for state machines and validation.
- Property tests for rational time, clip ranges and timeline invariants.
- Fuzz tests for project parsing and graph validation.
- Concurrency tests for scheduler cancellation and shutdown.
- Checked-arithmetic and boundary-value tests.

### 15.2 C++ tests

- RAII destruction and error-path tests.
- FFmpeg return-code and flush/drain tests.
- Custom AVIO and descriptor lifetime tests.
- Format/codec adapter tests.
- Sanitizer-enabled host tests where supported.
- Tests for exceptions never crossing the ABI.

### 15.3 FFI/JNI tests

- Null, invalid, stale and duplicate handle tests.
- Version mismatch tests.
- Buffer ownership and lifetime tests.
- Callback-after-destroy prevention.
- Repeated create/start/cancel/destroy loops.
- Concurrent API-call tests.
- JVM thread attach/detach and reference cleanup tests.

### 15.4 Media regression corpus

Maintain legally distributable, checksummed fixtures for:

- Common containers and codecs.
- Different resolutions and frame rates.
- Variable frame-rate video.
- Different audio sample rates and channel layouts.
- Multiple streams and tracks.
- Long-duration media.
- Missing or unusual timestamps.
- Corrupt and truncated inputs.
- Large dimensions and hostile metadata.
- SAF sources and non-path inputs.

For each fixture record expected probe metadata, output stream properties, duration/timestamp tolerances and visual/audio regression criteria.

### 15.5 Device and stress tests

- Repeated preview and export.
- Long-running multi-track export.
- Low-memory devices.
- Background/foreground transitions.
- Rotation and Activity recreation.
- Permission revocation.
- Storage exhaustion.
- Thermal throttling.
- Cancellation at each pipeline stage.
- App process death and recovery behavior.
- APK/AAB split install and upgrade.

### 15.6 Quality gates

A release candidate must have:

- No known critical/high native memory-safety or lifecycle defects.
- No reproducible crash in required workflows.
- No unbounded queue/allocation behavior.
- No unresolved project compatibility regression.
- No unexplained output corruption or A/V drift.
- All supported ABI builds passing.
- Dependency/license inventory complete.
- 16 KB validation complete.
- Performance results compared with baseline.
- Crash symbols and diagnostic mapping retained.

---

## 16. CI/CD plan for Beta

All workflows must be created on Beta and operate only on Beta.

Recommended workflow set:

1. **Rust quality:** rustfmt check, Clippy, unit/property tests.
2. **C++ quality:** compiler warnings, static analysis and native unit tests.
3. **Native ABI build:** build each approved Android ABI.
4. **FFmpeg provenance:** verify pinned source, checksums, configure flags and license inventory.
5. **JNI/FFI tests:** interface, ownership, lifecycle and callback tests.
6. **Media regression:** probe/decode/filter/encode/mux fixtures.
7. **Security:** dependency audit, secret scan, static analysis and fuzz smoke tests.
8. **Packaging:** APK/AAB inspection, dependency closure, symbols and 16 KB checks.
9. **Device QA:** install, import, preview, edit, export, cancel and recovery.
10. **Benchmark:** record comparable performance and memory results.

### CI safety rules

- Workflow triggers and checkout refs must explicitly target Beta.
- Do not checkout, fetch or merge Alpha.
- Do not use Alpha artifacts or caches as Beta build inputs.
- Use isolated cache keys that include Beta/toolchain/dependency identity.
- Do not publish releases or artifacts as Alpha releases.
- A cross-line PR or merge commit must fail a dedicated policy check.
- CI status must be based on actual tests; do not use placeholder success jobs.

---

## 17. Phased delivery plan and exit gates

### Phase 0 — Repository and application baseline

**Work**
- Inspect the actual Beta repository state and record its independent root.
- Inventory the current application and all media-processing entry points available for the planned migration.
- Record FFmpegKit usage, commands, flags, codecs, filters and output profiles.
- Map Media3/MediaCodec responsibilities.
- Record project schema and compatibility behavior.
- Define device/ABI/API support from evidence.
- Create golden fixtures and baseline benchmark procedure.
- Identify licensing and dependency constraints.

**Deliverables**
- Baseline inventory.
- Kotlin-to-native migration matrix.
- Media compatibility matrix.
- Golden fixture manifest.
- Initial threat model.
- Baseline performance report.

**Exit gate:** every intended migration has a known caller, behavior, test and compatibility requirement. No implementation assumption remains unrecorded.

### Phase 1 — Architecture decision and toolchain proof

**Work**
- Approve Rust/C++/Kotlin ownership boundaries.
- Define C ABI and JNI contracts.
- Pin toolchains.
- Build a minimal Rust static library and C++ JNI shared library.
- Load it on every initially supported ABI.
- Verify symbols and dependency closure.

**Deliverables**
- Architecture decision records.
- Toolchain lock document.
- Minimal native proof-of-load.
- ABI build report.

**Exit gate:** reproducible device load on approved ABIs; no media functionality claimed yet.

### Phase 2 — Lifecycle and FFI foundation

**Work**
- Implement engine/session handles.
- Implement version/capability query.
- Implement errors, cancellation and progress.
- Implement callback lifetime management.
- Implement descriptor ownership contract.
- Add repeated lifecycle and concurrency tests.

**Exit gate:** no leaks/crashes in lifecycle stress tests; stale handles and version mismatch fail safely.

### Phase 3 — FFmpeg distribution and probe path

**Work**
- Pin and build/inspect FFmpeg.
- Produce dependency and licensing inventory.
- Link direct libav* APIs.
- Implement controlled input and custom AVIO as needed.
- Implement probe and stream metadata.
- Validate all packaged dependencies and 16 KB alignment.

**Exit gate:** probe representative fixtures on real devices for every supported ABI, with verified dependency and license records.

### Phase 4 — Single-stream decode and encode

**Work**
- Demux and packet flow.
- Video decode and encode.
- Audio decode and encode.
- Resampling/scaling.
- Timestamp mapping.
- Flush/drain and mux.
- Cancellation and bounded queues.

**Exit gate:** deterministic, validated audio/video transcodes with correct timestamps and no resource leaks.

### Phase 5 — Rust project/timeline/scheduler core

**Work**
- Project model and validation.
- Rational timeline model.
- Track/clip semantics.
- Render-graph planner.
- Bounded scheduler and cancellation.
- Resource budgets.

**Exit gate:** timeline and graph tests pass independently of UI and media backend.

### Phase 6 — Multi-track render pipeline

**Work**
- Connect graph execution to C++/FFmpeg adapters.
- Implement ordering, trim, gaps, overlaps and synchronization.
- Add effects/transitions/compositing in a defined priority order.
- Add audio mixing and long-duration drift tests.
- Validate golden projects.

**Exit gate:** representative multi-track projects render with documented timing and output parity.

### Phase 7 — Android application integration

**Work**
- Integrate Kotlin/JNI lifecycle.
- Integrate SAF and MediaStore access.
- Migrate one operation at a time.
- Retain the old processing path temporarily where it exists.
- Add parity and rollback controls.
- Do not silently fall back; report selected processing backend.

**Exit gate:** migrated workflows pass UI, compatibility, device and regression tests.

### Phase 8 — Optimization and optional hardware backend

**Work**
- Profile actual bottlenecks.
- Optimize queues, buffer reuse and thread scheduling.
- Add one hardware backend at a time.
- Validate capability detection and fallback.
- Test low-memory and thermal conditions.

**Exit gate:** measurable improvement without correctness, stability or compatibility regression.

### Phase 9 — Release hardening

**Work**
- Complete ABI/device matrix.
- Complete security/fuzz/stress suite.
- Complete licensing and SBOM.
- Complete 16 KB and APK/AAB checks.
- Validate symbols and crash reporting.
- Complete import/preview/edit/save/export acceptance.

**Exit gate:** signed-off release evidence for every supported ABI and required workflow. Compilation alone is never sufficient.

---

## 18. Migration policy

- Migrate incrementally, not through a one-shot rewrite.
- Preserve observable behavior and project compatibility.
- For each operation, document old behavior, native equivalent, test fixtures and known differences.
- Compare outputs using metadata, timestamps, visual checks and audio checks appropriate to the operation.
- Keep temporary fallback behavior explicit and observable.
- Never silently route a failed native operation to a different backend.
- Remove the old implementation only after all callers are migrated, parity is demonstrated and a separate removal review is approved.
- Do not change user data or project formats without explicit approval.

---

## 19. Documentation and decision records

Maintain these documents on Beta as implementation begins:

- `BETA_PLAN.md` — this masterplan and its current status.
- `docs/ARCHITECTURE_DECISIONS.md` — accepted/rejected decisions and rationale.
- `docs/RUST_CPP_BOUNDARY.md` — ABI, ownership and callback contracts.
- `docs/MEMORY_MODEL.md` — resource ownership, budgets and queue limits.
- `docs/MEDIA_COMPATIBILITY.md` — supported formats and behavior.
- `docs/FFMPEG_PROVENANCE_AND_LICENSES.md` — exact source/build/license inventory.
- `docs/BUILD_MATRIX.md` — toolchains, ABIs and build evidence.
- `docs/THREAT_MODEL.md` — assets, trust boundaries and mitigations.
- `docs/TEST_STRATEGY.md` — fixtures, regression and acceptance criteria.
- `docs/BENCHMARKS.md` — baseline and measured results.
- `docs/BRANCH_ISOLATION.md` — permanent Beta/Alpha separation rules.

Record each material architectural decision with context, options, decision, consequences and date. Supersede decisions explicitly; do not silently overwrite the reasoning.

---

## 20. Risks and mitigations

| Risk | Mitigation |
|---|---|
| Rust/C++ ownership mismatch | Opaque handles, explicit ownership, FFI tests |
| FFmpeg ABI/build mismatch | One pinned build family per ABI; dependency closure checks |
| Excessive shared libraries | One main runtime .so; split only for proven need |
| Memory spikes | Bounded queues, budgets, backpressure and stress tests |
| Timestamp drift | Rational time bases and long-duration A/V tests |
| JNI lifecycle crashes | Handle registry, callback revocation and lifecycle stress tests |
| SAF path assumptions | Descriptor/custom AVIO design and permission tests |
| Device fragmentation | ABI/device matrix and capability detection |
| Hardware backend instability | CPU baseline, explicit backend reporting and tested fallback |
| Licensing exposure | Exact build configuration review and release gate |
| Toolchain drift | Pinned versions and reproducible CI |
| Accidental branch coupling | Orphan history, Beta-only workflows and isolation checks |
| Premature Kotlin removal | Operation-by-operation parity and separate removal gate |

---

## 21. Definition of done

Beta's native engine is not complete until all applicable items below have evidence:

- [ ] Beta remains an independent root-history line with no Alpha ancestry.
- [ ] No cross-line PR, merge, rebase, cherry-pick or synchronization has occurred.
- [ ] Rust/C++/Kotlin responsibilities are documented and enforced in code review.
- [ ] C ABI and JNI contracts are versioned and tested.
- [ ] Every native resource has explicit ownership and cleanup.
- [ ] Rust unsafe code is isolated and reviewed.
- [ ] FFmpeg is called through direct libav* APIs, not used as the final command-execution architecture.
- [ ] Exact FFmpeg source, build flags, checksums, dependencies and licenses are recorded.
- [ ] All supported ABI builds and runtime loads pass.
- [ ] SAF/content URI handling is tested without assuming filesystem paths.
- [ ] Probe, decode, filter, audio, encode and mux flows pass regression tests.
- [ ] Timeline/render graph produces validated multi-track output.
- [ ] Cancellation, error recovery and repeated lifecycle tests pass.
- [ ] Memory use is bounded and measured under stress.
- [ ] Security/fuzz tests cover parsers and FFI boundaries.
- [ ] Project compatibility is demonstrated.
- [ ] Hardware acceleration is reported only when actually selected and verified.
- [ ] 16 KB compatibility and APK/AAB packaging are verified.
- [ ] Device acceptance, crash symbols and release evidence are complete.

---

## 22. Immediate next actions

Do not begin by writing a large engine implementation. Execute these in order:

1. Reconfirm Beta's independent root history and document the current repository baseline.
2. Perform Phase 0 inventory against the actual source available to Beta's intended application build.
3. Produce the media compatibility matrix and golden fixture manifest.
4. Write and review the Rust/C++ ownership and FFI contract.
5. Decide the supported ABI/API matrix from the real app requirements.
6. Pin candidate NDK, CMake, Rust and FFmpeg toolchains.
7. Build only the minimal proof-of-load runtime.
8. Pass Phase 1 exit criteria before implementing the media pipeline.

**Historical status note:** The original masterplan was authored before the current native implementation. Sections 27–29 below supersede its initial planning-only status and immediate-action sequence where they conflict. The target architecture and isolation charter remain the long-term design; the repository baseline is not yet at that target.

---

## 23. Normative ownership matrix — mandatory implementation contract

The following matrix is normative. A component may call another layer through its documented interface, but it may not take over that layer's authority.

| Concern | Sole authority | Permitted collaborators | Forbidden duplicate owner |
|---|---|---|---|
| UI/editor interaction | Kotlin | Rust receives validated commands | Rust or C++ UI state |
| Android lifecycle/process state | Kotlin | Rust/C++ receive lifecycle commands | Native Activity/lifecycle controller |
| URI grants and SAF permissions | Kotlin | C++ consumes an explicitly transferred descriptor | Rust/C++ permission manager |
| Native session state machine | Rust | C++ owns session-scoped adapter resources | Kotlin or C++ session scheduler |
| Project schema and validation | Rust | Kotlin performs UI validation hints | C++ project parser/model |
| Timeline semantics and rational time | Rust | C++ receives resolved media tasks | Kotlin or C++ timeline engine |
| Render graph and dependency planning | Rust | C++ executes a supplied node operation | C++ graph planner |
| Project-job scheduling/backpressure | Rust | FFmpeg may use its own internal codec threads | Kotlin/C++ second scheduler |
| Global/session resource budgets | Rust | C++ reports measured native allocations | C++/Kotlin competing budget policy |
| FFmpeg contexts, packets, frames, AVIO | C++ | Rust holds opaque handles only | Rust direct FFmpeg ownership |
| Codec/container execution | C++/FFmpeg | Rust supplies validated operation plan | Rust duplicate codec pipeline |
| Platform hardware adapter | C++ | Rust selects from reported capabilities | Multiple independent backend selectors |
| Export orchestration and success state | Rust | C++ executes encode/mux; Kotlin presents state | Kotlin/C++ export state machine |
| User-visible progress presentation | Kotlin | Rust aggregates; C++ reports stage events | Native UI/progress presentation |
| Cross-language ABI contract | C header + versioned contract | Rust and C++ implement it | Private, drifting declarations |

### 23.1 Forbidden-responsibility rules

A change is architecturally invalid and must not merge into Beta if it does any of the following without a reviewed ADR changing this masterplan:

1. Adds a second timeline, project model, render-graph planner or project scheduler in C++ or Kotlin.
2. Lets Rust allocate/free FFmpeg objects or retain raw FFmpeg struct pointers beyond a documented opaque handle.
3. Lets C++ independently decide project-level job order, queue policy or global memory budgets.
4. Lets Kotlin own native worker threads or coordinate media pipeline stages directly.
5. Lets C++ or Rust request Android runtime permissions or own persisted SAF grants.
6. Adds a second authoritative export/session state machine.
7. Shares mutable ownership of a packet, frame, descriptor, callback context or native handle across languages without a single owner and explicit borrow/lifetime contract.
8. Exposes C++/Rust implementation types, exceptions, panics, STL/Rust containers or FFmpeg structs through the public ABI.
9. Silently falls back to a different processing backend after an error.
10. Introduces an independent scheduler/runtime solely because a module is written in another language.

### 23.2 Change-control rule

Any proposed exception must include an Architecture Decision Record containing: exact responsibility being moved, reason, alternatives considered, resource/lifetime implications, concurrency implications, migration plan, tests and rollback plan. Until that ADR is approved and this matrix is updated, the existing owner remains authoritative.

---

## 24. Required cross-language API contracts

Before the first production media operation crosses a boundary, document and test these contracts in `docs/RUST_CPP_BOUNDARY.md`.

### 24.1 ABI header requirements

- One canonical C-compatible header is the source of truth; do not hand-maintain divergent Rust and C++ copies.
- Every public function has explicit input/output types, nullability, ownership, thread-safety and error behavior.
- Every extensible struct begins with `struct_size` and `abi_version`.
- Use fixed-width integer types; do not use platform-dependent `long`, C++ `bool` or implicit enum widths in the ABI.
- Strings are UTF-8 byte spans with explicit lengths; no implicit NUL-termination assumption.
- Buffers specify pointer, capacity and actual length; validate all arithmetic and bounds.
- Handles are opaque, generation-checked and invalidated on destroy.
- Every allocated result has exactly one matching release function.
- No callback is invoked after unregister returns or session destruction completes.
- Every API declares whether concurrent calls are allowed, serialized or rejected.

### 24.2 Minimum API surface

The initial API should remain deliberately small and include equivalents of:

- `dx_get_abi_version`
- `dx_get_capabilities`
- `dx_engine_create` / `dx_engine_destroy`
- `dx_session_create` / `dx_session_destroy`
- `dx_session_cancel`
- `dx_session_get_state`
- `dx_session_set_callbacks` / `dx_session_clear_callbacks`
- `dx_media_probe`
- `dx_operation_start`
- `dx_operation_get_progress`
- `dx_buffer_release` (only if the ABI allocates returned buffers)

Names are illustrative until the canonical header is reviewed. Do not implement speculative APIs before their ownership and behavior are defined.

### 24.3 Canonical error contract

Use stable numeric error categories, including invalid argument, incompatible ABI, invalid/stale handle, unsupported input/operation, permission or I/O failure, resource limit, cancellation, media decode/encode failure and internal failure. Preserve native/FFmpeg diagnostic codes as secondary metadata. Never use localized display text as a machine-readable error.

### 24.4 Ownership transfer template

For every handle/buffer/descriptor/callback, the contract must answer all five questions:

1. Who creates it?
2. Who owns and destroys it?
3. Who may borrow it, and for how long?
4. Which thread(s) may access it?
5. What happens on cancellation, failure and session destruction?

An unanswered question blocks implementation of that interface.

---

## 25. Automated architecture and branch-isolation enforcement

The following checks are required gates, not optional advisory jobs. They must run on Beta and must fail closed.

### 25.1 Branch policy gate

- Pull requests targeting this line must have base branch `Beta`.
- A PR whose head branch is `Alpha` is rejected.
- No merge commits are allowed in the proposed Beta change range; use reviewed fast-forward/linear history.
- Push workflows must run only for `Beta`.
- The policy check must not checkout, fetch, merge or use Alpha as an input.
- A repository administrator must separately configure hosting rules to restrict Beta deletion/force-push and reject cross-line PRs in both directions, if the available GitHub plan/permissions support it.
- The CI check is not proof that hosting-side rules are configured. Record a separate administrative verification.

### 25.2 Responsibility boundary gate

Once source code exists, add automated checks that:

- Restrict FFmpeg headers and direct `av*` calls to the approved C++ FFmpeg adapter directories.
- Restrict exported C ABI symbols to the canonical ABI implementation/header.
- Reject Rust `unsafe` outside explicitly allowlisted FFI/platform modules unless reviewed.
- Reject JNI references and Android framework APIs from Rust core crates.
- Reject project/timeline/scheduler implementations from C++ adapter directories.
- Reject Android permission/SAF APIs from Rust and C++ core/media modules.
- Reject new scheduler/runtime dependencies unless approved in an ADR.
- Detect duplicate definitions of authoritative project/timeline state types.
- Verify each native resource wrapper has one owner and a tested release path.

Use AST-aware tooling where practical; text grep is only a preliminary guard and must not be treated as a complete semantic proof.

### 25.3 ABI contract gate

- Compile the canonical header as both C and C++.
- Compile Rust bindings against that header using the selected binding-generation strategy.
- Compare exported symbols against an allowlist.
- Test ABI version mismatch and struct-size forward/backward compatibility.
- Run FFI ownership, stale-handle, callback lifetime and concurrent-call tests.
- Fail on unreviewed public ABI changes.

### 25.4 Required review evidence

Every architecture-affecting PR must state: owner for each changed responsibility, resources created/destroyed, thread/cancellation behavior, ABI impact, tests executed and whether an ADR is required. Reviewers must reject unclear ownership rather than infer it.

---

## 26. Enforcement status and limitations

- The ownership matrix and API rules in Sections 23–25 are mandatory design constraints from this revision onward.
- The Beta policy workflow and script are the first executable repository guard; they do not constitute a native implementation or prove the full architecture checks are already available.
- Semantic Rust/C++/JNI ownership checks become enforceable as source modules are added; until then they remain explicitly pending gates, not falsely green checks.
- Hosting-side branch protection/ruleset configuration is separate from repository code. It must be independently configured and verified by a repository administrator. If API permissions do not permit reading or changing those settings, report that limitation rather than claiming protection.
- No workflow on Beta can technically prevent a repository administrator from force-pushing or creating a PR from Beta to another branch. Administrative rules are needed for that final control.
- No change in this revision authorizes any operation on Alpha.

**Status after this revision:** Architecture ownership and interface constraints are normative. Executable branch-policy checks are being added. Native semantic architecture checks remain pending until implementation files exist.


---

## 27. Current repository baseline and architecture reconciliation (2026-12-22)

This section is authoritative for the current implementation state. The target architecture in earlier sections remains the intended long-term architecture, not a claim about code already present.

### 27.1 Implemented baseline

- Android media operations have a Kotlin compatibility/feature layer and a C++ JNI bridge.
- The C++ bridge directly integrates the standalone FFmpeg C APIs.
- The native runtime is described by `third_party/ffmpeg/native-lock.json` and `third_party/ffmpeg/LOCKED_ABI_ARTIFACTS.json`.
- The application has typed native operation contracts and native job lifecycle/cancellation paths.
- Existing native operations include probe, stream-copy trim, subtitle extraction, concatenate, WAV/PCM extraction, PCM-to-M4A, editing proxy/transcode, and frame-rate normalization (subject to runtime and device validation).
- The legacy FFmpegKit Java/AAR execution path is intended to remain removed. Raw command-string execution must remain unavailable.
- Media3 remains a separate application composition path; do not silently replace it with the native bridge.

### 27.2 Not implemented or not proven

- Rust workspace, Rust engine core, Rust/C++ C ABI and Rust-owned scheduler: **not present/proven in the current baseline**.
- Reverse video/audio, image-sequence encoding, subtitle burn-in, loudness normalization: **not implemented**.
- Full feature-consumer migration and behavior parity: **not proven**.
- All-ABI native runtime loading and real-device media acceptance: **not proven by source inspection**.
- Instrumentation execution on physical devices/emulators: **not proven**.
- Production-quality progress reporting for every native operation: **incomplete**.
- SAF output destination support across the typed dispatcher: **incomplete; verify operation by operation**.

Until Rust is integrated, C++/Kotlin implementation must not pretend that the Rust ownership matrix is already enforced. The current implementation is a transitional C++/JNI baseline. A reviewed ADR is required before promoting that transitional ownership model as the permanent architecture.

### 27.3 Conflicts that must be resolved

1. **Native library identity:** Phase 1 documentation names `libdirectorx_media.so`; the masterplan target names `libdirectorx_native.so`. Current CMake project/target uses `directorx_media`. Treat `libdirectorx_media.so` as the current artifact; any rename requires a coordinated Gradle, JNI, keep-rule, test and documentation change.
2. **Media3 boundary:** Phase 1/3 says Media3 retains preview/final composition/export; the masterplan's broader target assigns export orchestration to Rust/C++ while Kotlin presents state. Keep the current Media3 behavior until a separately reviewed migration proves parity. Do not infer that all export is already native.
3. **Rust ownership matrix:** The normative Rust ownership rules are target-state constraints. They are not current executable architecture because Rust sources and FFI integration are absent.
4. **FFmpeg dependency inventory:** The six-library set is currently configured in CMake. The final shipped set must still be checked against actual DT_NEEDED closure, enabled filters/codecs, and each ABI's immutable artifact.
5. **Phase completion language:** Phase 0/1/2/3 documents are implementation notes, not acceptance certificates. Their unchecked build/device gates remain open.

### 27.4 CI and runtime integration state

- Android CI now includes Beta in push and pull-request branch filters and invokes the existing `scripts/guard_no_legacy_ffmpeg_api.py`.
- Native integration CI now includes Beta and is configured to download immutable FFmpeg ABI artifacts from `AssayFluxIndia/Director-X`.
- Native artifact download requires the destination repository Actions secret `SOURCE_REPO_ARTIFACT_TOKEN`, with Actions read permission on the source repository. Until configured and a run passes, cross-repository artifact retrieval is **configured but unverified**.
- The native workflow selects `ffmpeg-abi-armeabi-v7a-neon` for packaged `armeabi-v7a`, matching the artifact lock's NEON variant. This mapping still requires workflow execution.
- The ordinary Android QA workflow does not download the locked FFmpeg runtime before `:app:assembleQa`; CMake can therefore build its diagnostic-only stub in non-Release configurations. That job is not proof of a linked FFmpeg runtime.
- The CMake configuration currently fails closed for Release when the complete six-library runtime is absent, but debug/QA stub mode remains possible. Native-runtime validation must be a distinct required CI gate.

### 27.5 Packaging test repair

The Beta test suite referenced `scripts/package_ffmpeg_native_runtime.py`, which was absent. A helper module has now been added to provide ELF identity, LOAD segment alignment, and ARMv7 NEON AAR naming validation helpers. This repair is not considered validated until the packaging test suite runs successfully in CI.

---

## 28. Beta delivery plan — execution order

This execution plan supplements, and does not discard, the original target architecture.

### Gate 0 — Baseline and branch integrity
- Keep all work on Beta; do not merge, rebase, cherry-pick or synchronize with Alpha.
- Keep the original backup branch untouched.
- Run repository audit and record exact commit SHA, source tree state and toolchain versions.
- Resolve documentation naming and ownership contradictions before expanding architecture.
**Exit:** reproducible baseline report; no cross-line history dependency.

### Gate 1 — CI and locked runtime delivery
- Configure `SOURCE_REPO_ARTIFACT_TOKEN` with source-repository Actions read permission.
- Run native integration workflow and verify all four ABI artifacts, artifact IDs, checksums and ARMv7 NEON selection.
- Require real FFmpeg libraries/headers in native QA integration; fail instead of accepting a stub for native-enabled jobs.
- Run Android QA assembly, unit tests, lint and migration guard.
- Run `scripts/test_ffmpeg_native_runtime.py` and the installed-runtime verification tests.
- Retain artifact provenance and workflow evidence.
**Exit:** green CI with actual FFmpeg linked for all four ABIs; no stub accepted as native success.

### Gate 2 — JNI and runtime contract
- Verify Kotlin external declarations against C++ JNI exports.
- Test library load and `nativeBuildInfo` for each ABI on emulator/device.
- Verify all six required libraries and their transitive dependencies; inspect SONAME/DT_NEEDED and 16 KB page alignment.
- Test UTF-8 paths including non-BMP characters, SAF descriptors, seekability, descriptor ownership, cancellation and repeated create/destroy.
- Add runtime capability checks; filter presence alone must not imply operation support.
**Exit:** no unresolved JNI mismatch, missing symbol, loader error, descriptor leak or lifecycle crash.

### Gate 3 — Complete the four deferred media operations
Implement each operation as a typed Kotlin → JNI → C++ operation. No command-string fallback.

1. Reverse video/audio: define trim/timebase behavior; decode and spool bounded frames/audio; reverse presentation order and sample order; re-encode/mux; preserve A/V sync and optional-audio semantics.
2. Image-sequence encoding: typed ordered frame descriptors, rational PTS, explicit frame rate/dimensions, gap/duplicate policy, optional audio mapping and offset; safe validation and bounded decode/encode.
3. Subtitle burn-in: staged inputs, libavfilter subtitles/libass availability, ASS/SSA styling, font fallback, safe path escaping, audio preservation and video re-encode.
4. Loudness normalization: define EBU R128 target semantics (integrated LUFS, true peak, LRA), two-pass/one-pass policy, silence behavior, clipping limits, channel layouts and audio/video handling.

For every operation:
- Use RAII for FFmpeg contexts/frames/packets/filter graphs.
- Use explicit time bases and timestamp rescaling.
- Bound memory/disk staging and queue sizes.
- Make cancellation interrupt demux/decode/filter/encode loops.
- Write to temporary output and atomically publish only after mux finalization and output validation.
- Return stable typed errors and truthful progress.
- Reject unsupported codecs/filters with a typed error; never silently route to another engine.

**Exit:** native unit/instrumentation tests and real media fixture parity pass for each operation on supported ABIs.

### Gate 4 — Existing operation hardening and consumer migration
- Audit every FFmpegEngine caller and map it to a typed native operation or explicitly retained Media3 path.
- Verify no caller depends on removed raw command execution.
- Test VFR, non-zero start times, B-frame timestamps, rotation metadata, odd dimensions, HDR/10-bit, AAC encoder availability, audio channel layouts, malformed/truncated files, large files and cancellation races.
- Verify SAF input and output separately; document provider limitations.
- Ensure output metadata, timestamps, audio sync, orientation and destination preservation.
**Exit:** feature-level regression suite and project workflows pass; no silent unsupported behavior.

### Gate 5 — Rust control-plane decision and integration
- Do not add Rust merely to satisfy a diagram. First write an ADR describing measurable value and migration cost against the working C++/JNI baseline.
- If approved, introduce the canonical versioned C ABI and Rust workspace in small steps: types/errors → project/time model → scheduler/cancellation → render graph/export orchestration.
- Keep all FFmpeg resource ownership in C++ behind opaque handles.
- Add ABI compatibility, panic containment, stale-handle, callback lifetime and concurrency tests.
**Exit:** Rust is either deliberately deferred with an approved ADR or integrated with proven ownership boundaries. Documentation must reflect the actual choice.

### Gate 6 — Acceptance and release-quality evidence
- Full Android QA build, unit tests, lint, native packaging tests, native instrumentation tests and device matrix.
- Verify ABI packaging, 16 KB page compatibility, symbols, SBOM, license notices and source offer.
- Stress memory, thermal behavior, concurrent jobs, process death and cancellation cleanup.
- Publish a final acceptance report with exact commit SHA and workflow links.
**Exit:** every supported feature/ABI has test evidence. No release claim from compile-only evidence.

### Required status vocabulary
Use only:
- **Implemented:** code path exists.
- **Compiled:** relevant target built successfully.
- **Unit-tested:** named tests passed.
- **Instrumented:** Android instrumentation test passed.
- **Device-verified:** real device test evidence exists.
- **Accepted:** all operation-specific acceptance criteria passed.

Never use “complete”, “ready” or “production-ready” as a synonym for source code existing.

---

## 29. Current action ledger (2026-12-22)

| Item | Status | Evidence / next action |
|---|---|---|
| Beta-only work | Active | Keep all changes on Beta |
| Native C++/JNI baseline | Implemented in source | Runtime/device behavior still requires validation |
| Standalone FFmpeg lock and ABI manifest | Present | Verify exact artifact checksums and provenance in CI |
| Android CI Beta trigger | Updated | Await successful Beta workflow |
| FFmpeg migration guard path | Updated | Await successful Beta workflow |
| Native CI Beta trigger | Updated | Await successful Beta workflow |
| Cross-repository FFmpeg artifact retrieval | Configured, unverified | Add `SOURCE_REPO_ARTIFACT_TOKEN`, then run workflow |
| ARMv7 NEON artifact selection | Updated | Verify download and link in native CI |
| Missing packaging helper | Restored | Run packaging tests |
| Reverse video/audio | Not implemented | Gate 3 |
| Image-sequence encoding | Not implemented | Gate 3 |
| Subtitle burn-in | Not implemented | Gate 3 |
| Loudness normalization | Not implemented | Gate 3 |
| Rust control plane | Not integrated | ADR and Gate 5 |
| Device-level validation | Not evidenced | Gate 2–6 |

