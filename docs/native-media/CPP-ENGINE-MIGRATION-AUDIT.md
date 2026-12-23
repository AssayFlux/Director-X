# Director X — Alpha Baseline and C++ Media Engine Migration Audit

**Audit date:** 2026-12-23  
**Reference branch:** Alpha at b760ca04b597af4525644af0479c06b5ecbe7dd7  
**Implementation branch:** Beta at audit start 0c89dfae3a9b90c63c1e25432fe638402986ac04  
**Scope:** Media engine behavior, native implementation, branch parity, build/runtime readiness  
**Authority:** This document records the C++-only direction confirmed by the project owner. It supersedes conflicting Rust-control-plane target statements in the earlier Beta architecture masterplan for media-engine architecture. It does not authorize any Alpha changes.

---

## 1. Executive finding

Beta is a native FFmpeg integration prototype, not yet a C++ replacement for Alpha's media engine.

The current native C++ bridge contains direct libav* implementations for probing, stream-copy trim, subtitle extraction, concatenation, WAV/PCM audio extraction, PCM-to-M4A encoding, and video transcoding. The Kotlin layer still owns dispatch, operation policy, SAF staging, temporary-file handling, job scheduling/state, and much of the application media pipeline. Alpha's much larger VideoEngine continues to represent the behavioral baseline.

The required destination architecture is:

- **C++ owns the media engine:** media job dispatch, validated media-operation execution, timeline/render graph, decode/filter/compose/encode/mux, audio processing, subtitle rendering, export orchestration, cancellation/progress aggregation, and native resource ownership.
- **Kotlin remains the Android shell and a thin platform adapter:** UI, editor interaction, Android lifecycle, permission requests, SAF/MediaStore access, foreground-service/notification integration, and passing Android-granted file descriptors/requests across JNI.
- **JNI is a narrow transport boundary**, not a second business-logic layer.
- **FFmpeg remains a set of C libraries** called directly from C++ with RAII ownership. “C++ engine” means Director X's engine logic is C++, not that FFmpeg itself is C++.
- Rust is not part of the target media-engine control plane. Existing Rust scaffolding is not a reason to split engine ownership across languages. Any Rust code not used by the application can be evaluated separately and retired only after dependency/caller checks.

The migration must preserve Alpha's user-visible behavior and project compatibility. No Alpha code is to be changed, merged, rebased, cherry-picked, or used as a Beta build dependency.

## 2. Branch integrity and source comparison

The live branch heads were re-read from GitHub during this audit:

| Branch | SHA | Role |
|---|---|---|
| Alpha | b760ca04b597af4525644af0479c06b5ecbe7dd7 | Untouched behavioral baseline |
| Beta | 0c89dfae3a9b90c63c1e25432fe638402986ac04 | C++ migration target at audit start |

Recursive tree comparison at those heads:

| Measure | Result |
|---|---:|
| Alpha tracked blobs | 988 |
| Beta tracked blobs | 970 |
| Same path and same blob | 859 |
| Same path but different blob | 69 |
| Alpha-only paths | 60 |
| Beta-only paths | 42 |

The branches have unrelated histories. These counts are a file-tree comparison, not a claim that the branches are merge-compatible.

Important differences include:

- Beta adds the native C++/JNI bridge, native engine Kotlin contracts/adapter, native runtime packaging and migration checks.
- Alpha contains its FFmpegKit-based implementation and the complete established media/export behavior.
- Beta's VideoEngine.kt remains approximately the same size as Alpha's (about 149 KB) and still imports/uses Media3 Transformer and ExoPlayer. It is not a C++ render engine.
- Beta's FFmpegEngine.kt is reduced from about 42 KB in Alpha to about 11 KB, but the removed behavior has not all been replaced natively.
- Several media-facing Kotlin files remain shared or substantially Kotlin-owned, including audio processing, caption/subtitle, timeline import/export, preview, and render coordination.
- There are also unrelated branch differences. These must be reviewed separately; they are not automatically justified by the FFmpeg migration.

**Parity rule:** Alpha is the source of expected behavior, not a source branch to merge from. For each behavior, document the Alpha contract and tests, then implement/reimplement it natively on Beta and compare results.

## 3. Alpha behavioral inventory

The following Alpha components are representative of the media-engine surface and must be included in the parity inventory.

### 3.1 FFmpeg-backed operations

Alpha FFmpegEngine.kt exposes these public operations:

- generic FFmpeg command execution (legacy surface; Beta intentionally removes raw command execution)
- image-sequence encoding with source audio
- WAV audio extraction
- editing proxy creation
- reverse clip rendering
- frame-rate normalization
- PCM16LE audio extraction
- PCM16LE-to-M4A encoding
- subtitle burn-in
- subtitle stream extraction
- loudness normalization
- stream-copy trim
- concatenation

Beta retains compatibility method names, but image-sequence encoding, reverse, subtitle burn-in, and loudness normalization deliberately return unsupported/failure until native implementations exist. Those are real feature gaps, not completed migrations.

### 3.2 Video and timeline pipeline

Alpha VideoEngine.kt is about 3,272 lines and includes:

- preview player creation, preparation, recovery, seek/play/pause and playback state
- timeline composition and clip sequencing
- still-image and video source handling
- thumbnail and frame extraction
- clip transforms, effects, color grading, opacity, masks, keyframes, transitions and speed curves
- reverse pre-render and export fallback policy
- export orchestration, mixed render, audio-only export and stems
- progress, cancellation, interruption and foreground-service timeout handling
- Media3 Transformer/Composition and Android media integration

Beta still has a similarly sized VideoEngine.kt, still imports Media3 APIs, and has not moved this complete behavior into C++. This is the largest architectural migration, not a four-function patch.

### 3.3 Audio, captions, subtitles, import/export

Alpha also has substantial Kotlin media logic in:

- AudioEngine.kt: waveform extraction/cache, PCM decode, audio probing and conformance reporting.
- AudioEffectsEngine.kt: processing chains, effects, beat/speech-region analysis and VU analysis.
- AudioMasteringEngine.kt: mastering presets and effect-chain construction.
- SubtitleExporter.kt: subtitle serialization/ASS line generation.
- TimelineImportEngine.kt, TimelineExchangeEngine.kt and validators: timeline interchange parsing, validation, media relinking and preview-first commit.
- TimelineExportCoordinator.kt, MixedRenderComposer.kt, SmartRenderEngine.kt and related planners: render planning and export composition.

Not every Kotlin class should be mechanically translated. UI policy, Android permissions, persistence, and pure presentation code can remain Kotlin. Media algorithms, media graph execution, codec operations and render decisions must move behind the C++ engine API.

## 4. Beta native implementation inventory

### 4.1 C++ implementation currently present

app/src/main/cpp/jni/native_media_bridge.cpp is about 1,482 lines. Its direct FFmpeg C API implementation functions include:

- media probe by path and file descriptor
- stream-copy trim
- subtitle stream extraction
- stream-compatible input concatenation
- audio decode/resample to WAV or raw PCM16LE
- PCM16LE-to-M4A encoding
- video transcode/proxy/frame-rate normalization

The JNI surface exposes build/capability diagnostics, native job create/cancel/release, probe, trim, subtitle extraction, concatenation, audio extraction, PCM-to-M4A and transcode.

CMake builds libdirectorx_media.so as C++20 and links the configured FFmpeg shared-library set when present. Debug can build a diagnostic stub without FFmpeg; Release is intended to fail closed if the pinned native runtime is missing.

### 4.2 Current typed dispatcher coverage

The Beta NativeMediaOperation contract lists 13 operation kinds including PROBE. The Kotlin dispatcher currently admits the existing native implementations and rejects the remaining operations explicitly. The four missing operations are:

1. REVERSE_CLIP
2. ENCODE_IMAGE_SEQUENCE
3. BURN_SUBTITLES
4. NORMALIZE_LOUDNESS

They need full C++ implementation, JNI contract, typed request validation, artifact validation, cancellation handling, and parity tests. Merely checking that FFmpeg filters exist is not proof that an operation works.

### 4.3 Kotlin still owns too much of the native subsystem

Even for implemented operations, Kotlin currently performs important engine work:

- operation dispatch in NativeMediaEngineImpl.kt
- concurrency admission/semaphore
- timeout and job lifecycle state machine
- SAF content-URI staging and temporary input/output files
- output validation and atomic publication
- orchestration of probe-after-transcode
- source/destination policy and operation-specific validation

Some Android I/O responsibilities should remain in the Android shell, but dispatch, engine job state, operation execution planning, cancellation semantics and media artifact validation should ultimately be native C++ responsibilities. Kotlin should submit a typed request and observe events/results; it should not decide how the media graph runs.

## 5. Confirmed build blocker found and corrected

The previous Beta Android/native QA run 51152726171 failed during buildCMakeDebug[arm64-v8a]. The failure was a malformed C++ string literal in the FFmpeg-absent diagnostic branch of nativeFilterCapabilities (line 1192): the JSON quotes were over-escaped, so Clang parsed them as invalid user-defined literal suffixes.

The malformed literal was corrected on **Beta only** in commit:

- d72222f889c22811e384952d9f67d1ef5b5d6846
- message: Beta: fix C++ JSON literal in diagnostic build

A new CI run was triggered by that Beta commit. Its result must be checked before declaring the fix validated. The correction is a source fix, not proof of a successful native build or device runtime.

## 6. Target C++ architecture

The intended runtime boundary:

```text
Android app (Kotlin)
  UI / editor interaction / lifecycle / permissions / SAF / MediaStore
                         |
                   typed JNI request
                         v
C++ Director X Media Engine
  ├── request validation and operation registry
  ├── native job/session state machine
  ├── scheduler, bounded queues, cancellation and progress
  ├── project/timeline model and rational timebase
  ├── render graph and export planner
  ├── video decode / filter / transform / compose / encode / mux
  ├── audio decode / DSP / mix / resample / encode
  ├── subtitle parse / layout / burn-in / export
  ├── image sequence / still-image / proxy / thumbnail paths
  ├── output verification and diagnostics
  ├── Android FD/SAF adapters at the platform boundary
  └── FFmpeg libav* adapters with RAII ownership
                         |
                 FFmpeg shared libraries
```

Suggested C++ source modules (initially linked into one shared library):

- engine/api: versioned request/result/event types; stable C ABI for JNI boundary.
- engine/jobs: job registry, lifecycle, cancellation, deadlines, bounded scheduling.
- engine/io: path and duplicated-FD I/O, seekable/non-seekable sources, atomic outputs.
- engine/probe: stream metadata and capability inspection.
- engine/audio: decode, resample, PCM, WAV, effects, loudness, mixing and mastering.
- engine/video: decode, frame conversion, transforms, reverse, proxy and image-sequence encode.
- engine/subtitles: parse, ASS/libass rendering, burn-in and subtitle stream extraction.
- engine/timeline: validated timeline, rational timestamps, render graph and segment planning.
- engine/render: preview/export graph execution, compositing, transitions, overlays, muxing.
- engine/platform/android: JNI and Android descriptor adapters only.

Use C++20 RAII wrappers for every FFmpeg object. Do not expose FFmpeg pointers or command strings to Kotlin. Keep FFmpeg contexts owned by the C++ layer. Keep the public JNI API versioned and small; use opaque job handles and structured results/events rather than proliferating one JNI method for every internal helper.

## 7. Migration plan — preserve Alpha behavior, rebuild Beta

### Phase 0 — Baseline and parity ledger

1. Freeze the Alpha baseline SHA and capture its test inventory for each media feature.
2. Build a behavior ledger: inputs, output format, timestamps, stream mapping, metadata, color/HDR, rotation, orientation, audio sync, subtitle styling, errors, cancellation and cleanup.
3. Map every Kotlin media-engine public method to all call sites and UI workflows.
4. Record existing Alpha golden media fixtures and expected probe/output properties.
5. Categorize Kotlin classes into: Android shell, pure policy/model, media algorithm, media graph/orchestration, persistence/UI.
6. Add a Beta parity test for every ledger row before replacing its implementation.

**Exit:** No media feature is migrated based only on source resemblance; each has a measurable Alpha contract.

### Phase 1 — Stabilize the current native foundation

1. Fix and pass CMake/JNI compilation for every supported ABI, both FFmpeg-present and diagnostic-stub configurations.
2. Verify runtime artifact checksums, ABI/header compatibility, SONAME/DT_NEEDED closure, 16 KB page alignment and load on real Android devices.
3. Correct capability reporting so it distinguishes compiled filters from fully implemented operations.
4. Make native job ownership, cancellation, deadlines and output publication race-safe.
5. Replace JSON string concatenation with a structured/escaped result serializer or a rigorously tested minimal serializer.
6. Test SAF file-descriptor access without assuming all content URIs are seekable regular files.
7. Establish native unit/instrumentation test fixtures and sanitizer-capable host tests where possible.

**Exit:** All existing native operations pass unit, instrumentation and real-device artifact tests; no debug stub can be mistaken for a functioning engine.

### Phase 2 — Complete the four missing native operations

Implement in C++ with typed JNI requests:

- Reverse: decode selected audio/video streams, reverse video frames and audio samples with bounded memory/windowing, preserve intended timestamps, mux valid output, enforce the same Alpha duration/format policies.
- Image sequence: read ordered frame pattern/sequence, validate dimensions and cadence, encode video, preserve/map optional source audio and synchronize duration.
- Subtitle burn-in: parse subtitle input, resolve fonts/style, render via the selected subtitle renderer/filter path, preserve output color/rotation/timing and validate the produced video.
- Loudness normalization: measure and normalize according to Alpha's loudness target/true-peak behavior; support two-pass analysis where required, cancellation and metadata/reporting.

Each operation needs negative tests, malformed-input tests, cancellation tests, no-audio/optional-audio tests, output stream verification and Alpha-vs-Beta golden comparisons. Filter availability alone is not acceptance.

**Exit:** All four operations are fully available through the native engine contract; no Kotlin FFmpeg implementation or hidden fallback remains.

### Phase 3 — Move operation orchestration out of Kotlin

Move dispatcher, request validation, job state, scheduler, deadlines, cancellation and progress aggregation into C++. Keep Kotlin as a thin Android adapter that:
- requests URI permissions,
- opens/duplicates descriptors,
- submits a typed request,
- observes progress/state,
- handles app lifecycle and user-facing notifications.

Define atomic output publication and failure cleanup in the native engine, with Android storage operations delegated only where the platform requires them.

**Exit:** Kotlin does not choose media execution paths or own media job semantics.

### Phase 4 — Native audio engine

Migrate Alpha AudioEngine/AudioEffectsEngine/AudioMasteringEngine algorithms and processing paths:
- PCM decode and format negotiation
- waveform extraction and deterministic cache data
- fades, gain, pan, volume, EQ/dynamics and effect chains
- beat/transient and speech-region analysis where these are media algorithms
- mastering presets, loudness and audio stems/mixes

Keep UI controls and Android audio focus/lifecycle in Kotlin. Validate sample-accurate timing, channel layouts, clipping/true peak, resampling quality and deterministic output.

### Phase 5 — Native video/timeline/render engine

This is the largest phase. Build the native timeline model and render graph, then move feature groups incrementally:
1. media probe, frame extraction and thumbnails
2. still-image/video decode and timebase
3. trim, speed and speed curves
4. orientation, transform, crop, scale, opacity and blend modes
5. color processing, effects and masks
6. captions, text overlays and subtitle layout
7. transitions and multi-track composition
8. preview graph and seekable playback bridge
9. export graph, muxing, HDR/color policy and resumable/failure handling
10. smart-render/stream-copy decisions and mixed exports

Use Android MediaCodec/NDK hardware paths only behind a backend abstraction and only after parity/codec-device validation. C++ owns the media graph; Kotlin owns Android player surface/lifecycle plumbing if needed.

**Exit:** Media3 Transformer is no longer the authoritative export/render engine for the migrated features. Remove individual legacy paths only after native parity tests pass.

### Phase 6 — Import/export and interchange

Move media-specific parsing/probing, timebase conversion, timeline validation, media relink probing and interchange execution into native C++. Kotlin may retain file picker, preview UI, user confirmation and database transaction boundaries. Preserve existing project schema and import-preview/atomic-commit behavior; no destructive project migration without explicit approval.

### Phase 7 — Retire Kotlin media engine implementations

For each migrated subsystem:
- verify all call sites use the native contract,
- prove no legacy implementation is reachable,
- remove dead Kotlin media processing code,
- retain thin compatibility facades only when needed for API stability,
- run the complete Beta test matrix and compare with the frozen Alpha baseline.

Do not delete Kotlin classes wholesale. Remove only media-engine logic whose native replacement has passed the full parity gate.

## 8. Non-negotiable correctness gates

- **Behavior parity:** same project inputs produce equivalent timeline duration, frame cadence, audio sync, stream layout, orientation, color behavior and user-visible output.
- **No silent fallback:** a missing native operation reports a structured unsupported error; it never silently routes to a removed legacy runtime.
- **Cancellation:** cancellation interrupts blocking FFmpeg I/O and waits for native workers to finish before freeing descriptors or temporary files.
- **Resource limits:** bound frame queues, reverse windows, decoded audio buffers, filter graphs, worker count and temporary storage.
- **SAF:** use Android-granted descriptors/URI permissions; do not assume every content URI maps to a filesystem path.
- **Atomic outputs:** write temporary artifacts, verify streams and only then publish final output.
- **Codec/device coverage:** test supported API levels, ABIs, MediaCodec implementations and software fallback behavior.
- **HDR/color:** explicitly test SDR, HDR10/HLG, pixel formats, color primaries/transfer/matrix, rotation and tone mapping.
- **Licensing/provenance:** retain pinned FFmpeg source/build metadata, license notices, ABI provenance and runtime checks.
- **Alpha isolation:** verify Alpha branch SHA and tree remain unchanged after every Beta work batch.

## 9. Current blockers and risks

1. **Architecture mismatch in the historical Beta plan:** it describes Rust as the engine control plane and C++ as an adapter. That conflicts with the confirmed C++-owned media engine target. This audit supersedes that target for media-engine implementation. Do not add new Rust media orchestration.
2. **Build failure:** the prior CMake debug build failed on an over-escaped C++ diagnostic JSON literal. A Beta-only fix is committed; CI must validate it.
3. **Incomplete native operations:** four declared media operations are still unsupported.
4. **Kotlin dispatcher remains central:** Beta has not yet moved dispatch/job semantics into C++.
5. **Media3 remains active:** preview/export/composition behavior is still substantially Kotlin/Media3-owned.
6. **Runtime/device proof is incomplete:** source code and a successful compile do not prove packaged FFmpeg artifacts load or work on device.
7. **SAF output path:** native typed operations currently require file-path destinations in several dispatcher cases. Content-URI input staging exists in helper code, but full destination/descriptor support needs a consistent native I/O contract.
8. **Feature scope is larger than FFmpeg wrappers:** timeline, preview, audio DSP, captions, compositing, export, recovery and storage contracts all need migration and parity tests.

## 10. Acceptance definition

Beta is not “C++ media engine complete” until:

- every Alpha media-engine behavior has an explicit parity-ledger entry,
- every in-scope media algorithm and execution path is implemented in C++,
- Kotlin is limited to Android shell/platform integration and a thin request/event adapter,
- all native operations have positive, negative, cancellation and artifact-verification tests,
- all supported ABIs build with the pinned FFmpeg runtime,
- device tests cover real media files and platform codec paths,
- project compatibility and import/export behavior are preserved,
- the legacy Kotlin/Media3 processing path is unreachable for migrated features and retired only after parity proof,
- Alpha's recorded SHA and tree are unchanged.

**Current status:** foundation prototype only. The four missing operations, native orchestration, audio migration, video/timeline/render migration, device validation and final Kotlin retirement remain open.


---

## 13. Source-status refresh — 2026-12-23

This addendum updates operation status without rewriting the historical audit snapshot above.

### 13.1 Four-operation implementation status

Since the initial audit, Beta now contains C++ implementations and JNI exports for:
- reverse video/audio (`reverseClipNative` / `nativeReverseClip`);
- ordered image-sequence encoding with optional audio (`encodeImageSequenceNative` / `nativeEncodeImageSequence`);
- ASS/SSA subtitle burn-in (`burnSubtitlesNative` / `nativeBurnSubtitles`);
- loudness normalization with video/subtitle stream copy (`normalizeLoudnessNative` / `nativeNormalizeLoudness`).

The typed Kotlin dispatcher has branches for all four, and `FFmpegEngine` compatibility methods now route existing feature callers into the typed native operations. The image-sequence compatibility adapter resolves the existing `%0Nd` frame-pattern callers into an explicit ordered frame descriptor. Reverse rendering now honors the caller's audio-track selection and handles a known trim range wholly after the audio stream as a silent video reverse.

Instrumentation tests have been added for reverse, silent-range reverse, image sequence with source audio, subtitle burn-in, and loudness normalization preserving video/audio. These tests are **not yet proven passing**. Native capability flags remain false for all four until the retained FFmpeg 9.0.2 runtime tests pass.

### 13.2 Remaining architectural gaps

The four operations do not complete the C++ media-engine migration. Kotlin still owns or substantially coordinates:
- media operation dispatch, admission/semaphore and job lifecycle/state;
- SAF URI staging, Android file access, temporary file policy and output publication;
- timeline composition/render graph, transitions, effects and export coordination;
- audio mixing, effects, mastering and DSP workflows;
- proxy creation and several preview/thumbnail/contact-sheet paths;
- subtitle/timeline interchange parsing and portions of render planning.

The next migration should be staged behind typed contracts. Move media algorithms and media-job orchestration into C++ while keeping Android permissions, SAF/MediaStore, lifecycle, UI and foreground-service integration in Kotlin. Do not mechanically translate Android shell code or overwrite Beta's current back-navigation, accessibility or editor behavior.

### 13.3 Validation status at this refresh

- Beta-only policy workflow passed for the workflow-rename commit; later commits have their own policy run.
- Android QA CI is compiling the latest Beta changes; JVM tests and lint are still pending at the time of this source refresh.
- Native media validation is configured to download and reuse retained FFmpeg ABI artifacts from run `51183506652`; it must not rebuild FFmpeg ABI packages automatically.
- No real-device acceptance, capability enablement, billing production readiness or signed production AAB is claimed.

