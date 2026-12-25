# Gamma — Integration and cleanup status

**Branch:** `Gamma`  
**Purpose:** integration/testing workspace  
**Audited starting point:** Gamma integration audit; see [GAMMA-IMPLEMENTATION-AUDIT.md](GAMMA-IMPLEMENTATION-AUDIT.md).  
**Status:** integration work in progress — not a release candidate

Gamma combines the Alpha Android application/UI with MOLI's shared orchestration core, host runtime, Android JNI boundary, upstream source catalogue, assets, workflows and licence records. Alpha, Beta and MOLI are authoritative working branches and must remain untouched by Gamma work.

## Confirmed repository layout

- Alpha application source, Compose UI/UX, navigation, branding, certificates, signing identity record and important product/release/privacy documents remain in Gamma.
- Shared MOLI engine and memory manager: `native/moli-core/`.
- Host-only POSIX runtime and command-backed worker adapters: `native/moli-host/`.
- Android JNI: `app/src/main/cpp/jni/`; Android CMake compiles the shared MOLI core.
- Host tests: `tests/moli/`; MOLI workflows: `.github/workflows/moli-*.yml`.
- MOLI assets/models: `Assets/MOLI/`; upstream source catalogue: `third_party/`; notices: `LICENSES/MOLI/`; MOLI documentation: `docs/MOLI/`.
- The 25 upstream projects are source mirrors, not proof that all 25 are Android-built, packaged, or registered as Android workers.

## Current integration boundaries

1. The Android MOLI JNI bridge exposes engine diagnostics and a descriptive worker catalogue. It does not yet expose the complete typed job submit/cancel/event/progress/result lifecycle to Kotlin.
2. The Android worker registry currently has no concrete registered Android workers. Catalogue entries must remain unavailable until a real adapter and acceptance checks exist.
3. The host runtime contains POSIX/process-backed adapters; those are host-only and must not be linked into the Android APK.
4. FFmpeg upstream source is present at `third_party/Media/Codecs/FFmpeg/` (RELEASE identifies `9.1.git`). Android CMake expects six per-ABI libav* shared libraries and matching configured headers. Without them, it builds a diagnostic-only media stub.
5. The old FFmpegKit AAR, lock/provenance bundle, promotion workflow, source-offer resource and wrapper build scripts have been removed from Gamma. Kotlin `FFmpegEngine.kt` still contains FFmpegKit imports/call sites and is migration debt; direct JNI and MOLI worker parity is not complete.
6. RIFE is a separate upstream worker/runtime, not a feature supplied by FFmpeg.

## Cleanup policy for Gamma

- Keep Alpha UI/UX, certificates, signing records, privacy/legal/release documents and upstream licence texts.
- Keep one canonical MOLI core, one host runtime, one Android JNI integration and one root `third_party/` catalogue.
- Remove obsolete wrapper binaries, duplicate promotion tooling, stale generated notices and documentation that describes the old wrapper as the active architecture.
- Preserve upstream project source trees and their own tests/notices unless a specific duplicate or unrelated artifact is proven.
- Do not run ABI builds automatically. Retain existing verified artifacts and make ABI builds manual.
- Do not change Alpha, Beta or MOLI branches.

## Next integration sequence

1. Define the typed Kotlin/JNI job API for submit, cancel, progress/events, structured results and lifecycle shutdown.
2. Add Android-safe worker registration and capability reporting based on actual runtime readiness.
3. Integrate the direct FFmpeg JNI implementation with the pinned upstream source, per-ABI libraries/headers and operation-level tests.
4. Migrate Kotlin media call sites to typed native/MOLI operations; remove remaining wrapper references only as those call sites are replaced.
5. Add and validate the other upstream workers one at a time, including RIFE as a separate worker.

No Android build, ABI build, emulator test or device acceptance is claimed by this status document.
