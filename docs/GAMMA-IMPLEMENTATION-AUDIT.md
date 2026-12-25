# Gamma repository audit — integration/testing branch

**Branch:** `Gamma`  
**Audited head before this cleanup:** `f040f351e070f665b8a4113f1effc1eb5b24f5b6`  
**Purpose:** prepare a unified repository layout for Alpha's app/UI and MOLI's engine plus upstream tools. Gamma is a testing/integration branch; Alpha, Beta and MOLI remain the working source branches.

## 1. Preservation boundaries

- Preserve Alpha's Android application, Compose UI/UX, navigation, themes, branding, certificate assets and important privacy, licensing, signing and release documents.
- Preserve MOLI's shared engine, host-side tooling, tests, upstream source trees, models/assets, workflows and every applicable upstream licence/notice.
- Do not modify Alpha, Beta or MOLI while cleaning Gamma.
- Do not remove upstream project examples, build metadata, submodule declarations or licence files merely because they are not yet part of the Android APK. They remain source/provenance material for later tool integration.

The previous Alpha/Gamma comparison found the complete Alpha app path set present in Gamma, with the Compose UI files byte-identical at that comparison baseline. This cleanup is not a reason to copy Alpha over Gamma again.

## 2. Canonical filesystem

| Concern | Canonical location |
|---|---|
| Android app and Alpha UI/UX | `app/src/main/**` |
| MOLI portable engine and memory manager | `native/moli-core/**` |
| Android CMake and JNI | `app/src/main/cpp/**` |
| Host runtime and POSIX adapters | `native/moli-host/**` |
| Host engine tests | `tests/moli/**` |
| All upstream tool source trees | `third_party/**` |
| MOLI branding and model assets | `Assets/MOLI/**` |
| MOLI documentation | `docs/MOLI/**` |
| MOLI workflows | `.github/workflows/moli-*.yml` |
| MOLI licences and notices | `LICENSES/MOLI/**` |
| MOLI host scripts and deployment | `tools/moli/**`, `deploy/moli/**` |

There is no need for a second root `moli/` project or another copy of the shared core.

## 3. MOLI engine status

The Android CMake configuration builds the shared C++20 MOLI engine from `native/moli-core` and links `directorx_moli` through `app/src/main/cpp/jni/moli_bridge.cpp`.

The current JNI bridge exposes engine diagnostics and a worker catalogue. It does **not** yet expose the full Kotlin job lifecycle: typed submission, cancellation, progress/events, structured results or app-level service integration. The catalogue correctly reports tools as unavailable until concrete Android `Tool` registrations exist.

The host runtime under `native/moli-host` includes POSIX process execution and command-backed adapters. Those are host-only and must not be linked into the Android APK.

## 4. Upstream tools

Gamma retains the MOLI upstream source catalogue under `third_party/` and the corresponding notices under `LICENSES/MOLI/`. The catalogue includes AI inference, speech, vision, media, timeline and supporting libraries.

A source directory is not an Android worker. Each upstream project still needs its own dependency/configuration review, Android build or runtime packaging, ABI/model assets, licence review, adapter, resource limits, cancellation/error handling and acceptance tests.

RIFE is an independent upstream frame-interpolation project. It is not an FFmpeg component and needs its own worker/runtime integration.

## 5. FFmpeg and obsolete wrapper cleanup

- Direct upstream FFmpeg source is retained under `third_party/Media/Codecs/FFmpeg/`; its upstream licence texts are retained under `LICENSES/MOLI/`.
- Android media JNI source and RAII/filter helpers remain under `app/src/main/cpp/jni/` and `app/src/main/cpp/core/`.
- CMake expects six shared libraries (`avutil`, `swresample`, `swscale`, `avcodec`, `avformat`, `avfilter`) plus generated headers for each Android ABI. Those configured runtime inputs are not present in the audited Gamma tree, so the media target selects its diagnostic-only stub.
- The Kotlin media implementation still contains FFmpegKit imports and call sites. The FFmpegKit AAR dependency, Gradle checksum/provenance wiring, capability-registry record, source-offer resource, dedicated workflow and wrapper build/promotion scripts have now been removed from Gamma. The remaining Kotlin references are migration debt; the direct native runtime is not yet a drop-in replacement.
- No ABI build was triggered. Preserve any separately verified ABI artifacts; do not run ABI builds automatically.

## 6. Cleanup performed

- Removed the FFmpegKit-specific build workflow, AAR dependency/checksum gate, native-lock references from Gradle notice generation, wrapper capability entry, corresponding-source offer resource and obsolete wrapper build/merge/promotion scripts and tests.
- Kept direct FFmpeg upstream source, Android JNI implementation, MOLI engine/host code, 25-project upstream catalogue, model assets, upstream licences, app UI and essential release/privacy/signing documentation.
- Corrected the native architecture and MOLI integration documents to reflect the current filesystem and the wrapper-removal state.

## 7. Remaining integration work (not performed by this cleanup)

1. Add the typed Kotlin-to-JNI MOLI job API and application service lifecycle.
2. Register Android-safe in-process workers from the actual upstream libraries.
3. Configure/build direct FFmpeg libraries and headers for the intended Android ABIs when explicitly requested; do not assume the current stub is functional media processing.
4. Migrate Kotlin media call sites to the direct native API and MOLI worker contracts.
5. Add worker initialization, cancellation, progress, result/error mapping, resource limits and Android acceptance tests.
6. Reconcile all runtime and model licences against the exact binaries/assets before any distribution claim.

**Verification boundary:** this is a repository/source audit and cleanup record. It does not claim that Gamma currently builds, that FFmpeg runtime libraries are packaged, that any MOLI worker is Android-ready, or that release licensing has been cleared.
