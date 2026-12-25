# Gamma integration map

## Verified baseline
- Gamma retains the Alpha-derived Android UI baseline.
- The full MOLI source tree is mirrored under `moli/`, including engine, memory manager, process runner, worker implementations, tests, third-party sources and licence material.
- Android currently compiles the MOLI engine and memory manager as a static library. JNI exposes engine metadata and a descriptive 15-entry worker catalogue; it does not yet submit jobs or register Android workers.
- Beta's direct-libav* JNI implementation is staged as a separate `directorx_media` library. It is diagnostic-only when the pinned per-ABI FFmpeg libraries and configured headers are absent.
- FFmpegKit remains in the Android dependency graph until replacement parity is demonstrated.

## Target ownership
| Layer | Canonical location | Responsibility |
|---|---|---|
| Product UI and Android lifecycle | `app/src/main/java`, `app/src/main/res` | Alpha UI, navigation, permissions and presentation |
| Application use cases | `directorx/application/` | UI-facing orchestration and job state |
| Typed integration contracts | `directorx/contracts/` | Job requests, worker capabilities, progress/events and results |
| MOLI orchestration | `moli/include/moli/engine`, `moli/src/engine.cpp` | Plan validation, dispatch, retries, cancellation and result hand-off |
| MOLI memory policy | `moli/include/moli/memory`, `moli/src/memory_manager.cpp` | Admission estimates and memory reservations |
| Worker implementations | `moli/include/moli`, `moli/src` | Reusable worker logic; Android-incompatible process adapters remain excluded |
| Android native boundary | `app/src/main/cpp/jni` | JNI ownership, typed calls and descriptor handling |
| Native media runtime | `app/src/main/cpp/core`, `jni/native_media_bridge.cpp` | Direct libav* media operations |
| Upstream projects | `moli/third_party/` | Pinned source mirrors, selectively built per target |
| Models and assets | `moli/Assets/Models` | Model files and manifests |

## Integration gates

### 1. Complete Android MOLI engine
- Compile the actual engine and memory manager as a PIC static library.
- Add a JNI-owned immutable tool registry and engine instance.
- Add typed job submission, cancellation and event/result serialization.
- Keep process-runner and command-backed workers out of the Android target.
- Derive registered worker count from the actual registry.

### 2. Android platform services
- Supply Android memory telemetry instead of assuming Linux `/proc` semantics.
- Implement SAF/MediaStore URI-to-descriptor input and safe output publication.
- Bound queued jobs, payload sizes, temporary storage and concurrent native work.
- Tie cancellation and native object lifetime to Android lifecycle owners.

### 3. First native media worker
- Register the direct-libav* media bridge through a typed MOLI Tool adapter.
- Report LENS/WAVE/FORGE ready only when ABI runtime, headers, capabilities and tests are present.
- Add probe, transcode/export and cancellation acceptance tests.
- Preserve FFmpegKit as fallback until parity is proven.

### 4. Remaining workers
- Port ORBIT and SCRIBE to Android-safe in-process implementations.
- Add optional AI/vision/audio backends individually with pinned revisions, model manifests, ABI checks and license notices.
- Do not enable POSIX command workers, Linux deployment services or Python model adapters in the Android APK.

### 5. UI and legacy retirement
- Route editor operations through application use cases and typed MOLI jobs.
- Expose progress, cancellation, partial failure and output artifacts in existing UI.
- Remove FFmpegKit only after every production caller has moved and regression tests pass.

## Non-goals
- Do not flatten all 25 upstream projects into one Android binary.
- Do not treat a catalogue entry as a working backend.
- Do not rebuild previously passing FFmpeg ABI artifacts without a demonstrated need.
- Do not change Alpha, Beta or MOLI branches as part of Gamma integration.
