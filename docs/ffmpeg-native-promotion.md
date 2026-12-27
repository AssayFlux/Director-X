# Gamma — direct FFmpeg native integration

## Source of truth

Gamma vendors the FFmpeg source tree at `third_party/Media/Codecs/FFmpeg/`. Its checked-in `RELEASE` file identifies it as `9.1.git`. Its `LICENSE.md` explains that the default source is generally LGPL-2.1-or-later, while optional GPL components and external libraries can change the resulting binary licence.

The intended Android architecture is:

`FFmpeg upstream source → per-ABI libav* shared libraries → directorx_media JNI → Android media adapter → MOLI worker registration → application job API`

FFmpegKit is not the target architecture. The old FFmpegKitNext promotion procedure is obsolete for Gamma and must not be used to produce Gamma runtime artifacts.

## Android FFmpeg build procedure

The source-build entry point is `scripts/build_ffmpeg_android.sh`. It accepts exactly one ABI per invocation and uses the checked-in FFmpeg source tree, Android NDK 27.3.13750724, Android API 26, shared libraries, PIC, and 16 KB linker page alignment. Autodetection, network support, GPL, LGPLv3-only and nonfree components are disabled; no external codec libraries are autodetected.

Example (manual operation only):

```bash
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.3.13750724"
FFMPEG_BUILD_JOBS=2 bash scripts/build_ffmpeg_android.sh arm64-v8a
```

The script records the FFmpeg source subtree SHA, release label, NDK/API, configure command and SHA-256 for each library in `directorx-ffmpeg-build-manifest.json`. It verifies ELF machine type and 16 KB LOAD alignment before promotion. Outputs are staged first, and the script refuses to overwrite an existing ABI library/header set; archive and review an existing set before replacing it.

Gamma's `Gamma Integration` workflow has a manual-only per-ABI build lane. Normal pushes and pull requests never compile ABI targets. Select one ABI when explicitly dispatching the workflow.

## Current Gamma integration status

The native JNI bridge in `app/src/main/cpp/jni/native_media_bridge.cpp` contains direct libav* implementations for media operations. Android CMake expects these shared libraries for each ABI:

- `libavutil.so`
- `libswresample.so`
- `libswscale.so`
- `libavcodec.so`
- `libavformat.so`
- `libavfilter.so`

Expected library directory: `app/src/main/jniLibs/<ABI>/`.

Expected configured public headers: `app/src/main/cpp/third_party/ffmpeg/<ABI>/include/`, including `config.h` and the public headers for all six libraries.

If the libraries are absent, CMake deliberately builds a diagnostic-only stub with `DIRECTORX_FFMPEG_AVAILABLE=0`. A successful compilation of that stub is not a successful FFmpeg integration and must not be advertised as a working media worker. When the six-library runtime and configured headers are present, the MOLI JNI target links the same FFmpeg C runtime and registers the Android `LENS` probe worker.

## Required build policy

1. Build from the checked-in FFmpeg source and record its exact source commit/tree identity.
2. Pin the Android NDK, API level, compiler, configure arguments, and external dependency revisions.
3. Build each required Android ABI separately and retain logs, configure output, hashes, and a machine-readable build manifest.
4. Start with a reviewed LGPL-only profile. Do not pass `--enable-gpl`, `--enable-version3`, or `--enable-nonfree` unless the resulting licence and distribution consequences are separately approved.
5. Disable autodetected external libraries and explicitly enable only the reviewed components required by the JNI bridge.
6. Package the six shared libraries and matching configured headers for each ABI. Verify ELF architecture, dynamic dependencies, 16 KB page-size compatibility, symbol visibility, and loadability on Android.
7. Retain corresponding source, patches, build scripts, licence texts, and any required relinking/source-access materials for every distributed binary.

## MOLI Android job vertical slice

`MoliEngineBridge.runJob(jobId, requestJson)` submits a bounded MOLI plan on `Dispatchers.IO`; `cancelJob(jobId)` requests cooperative cancellation. The JNI bridge parses the job/step plan, runs it through the shared `moli::engine::Engine`, and returns structured step status, outputs and errors.

The concrete Android MOLI workers are currently `LENS`, `SCRIBE`, and `WAVE`. `LENS` (media probe) is registered only when the direct FFmpeg runtime is linked; it accepts a staged input path plus an allowed app-private root, canonicalizes both paths, rejects paths outside that root, and uses FFmpeg's interrupt callback to honor job cancellation. `SCRIBE` writes bounded SRT artifacts and is now connected to the editor's SRT sidecar export with parser validation and the existing local exporter as fallback. `WAVE` applies bounded gain to PCM16 RIFF/WAVE inputs and refuses output overwrite. SAF staging for LENS and WAVE checks cancellation between bounded reads and removes partial staging files on failure. Catalogue identities without registered adapters remain unavailable.

These three workers are the current native job vertical slice, not completion of every editor operation or all 15 MOLI catalogue roles.

## Remaining integration work after FFmpegKit removal

The Kotlin application facade has been migrated: `FFmpegEngine.kt` now uses typed `NativeMediaBridge` calls for WAV/PCM extraction, PCM-to-M4A encoding, video transcode, reverse, image-sequence encoding, subtitle burn/extraction, loudness normalization, stream-copy trim, and concatenation. The old FFmpegKit imports, AAR calls, command argument execution helpers, and SAF parameter adapter have been removed from this application class.

SAF content URIs are opened through Android file descriptors and passed to native operations as live `/proc/self/fd/<n>` paths. Native job IDs are cancelled when the calling coroutine is cancelled; the FFmpeg facade now waits for the native operation to stop and release its job before unwinding the caller, keeping borrowed SAF descriptors and staged inputs alive through cancellation. The MOLI JNI bridge drains per-step lifecycle events (status, attempt and message) while jobs run and delivers them to an optional Kotlin callback. The current editor workflows do not yet surface these events as user-visible progress. The direct media bridge still reports start/completion only; granular native media progress callbacks remain outstanding. The generic legacy `execute(command)` API deliberately rejects raw command strings rather than introducing an unsafe compatibility shim.

The remaining gates are:

1. **MOLI worker routing:** most typed media operations still call `directorx_media` directly. The Android MOLI registry has concrete `LENS`, `SCRIBE`, and `WAVE` workers; SCRIBE is connected to SRT sidecar export, while WAVE is available through the Android orchestrator but is not yet the general editor audio-processing backend. Register typed `FORGE` and additional adapters, then route the remaining application media jobs through the MOLI job planner before calling the native media core.
2. **Subtitle sidecar parity:** native subtitle extraction is intentionally packet-preserving, not a transcoder. It now accepts only SubRip-to-SRT and WebVTT-to-VTT, rejects unsupported embedded codecs, and the Kotlin facade checks that the requested format matches the output extension. Explicit conversion of MOV_TEXT/ASS/PGS and other subtitle codecs remains future work.
3. **Native progress and error mapping:** add operation progress callbacks, stable error categories, and atomic output promotion.
4. **Runtime promotion:** the six FFmpeg shared libraries and matching configured headers are not yet present for the Android ABI matrix. Until each ABI is manually built and promoted, CMake intentionally emits a diagnostic-only media stub.
5. **Device acceptance:** test SAF-backed input, cancellation during long-running jobs, reverse/transcode output validity, audio preservation, subtitle paths, and memory behaviour on supported Android ABIs.
6. **Parity tests:** add operation-level tests for trim, concatenate, probe, subtitle extraction/burn-in, audio extraction/encoding, reverse, proxy/transcode, image-sequence encoding, and loudness normalization.

ABI builds remain manual. Do not trigger them automatically on ordinary commits, and do not replace any previously verified passing artifact without recording the new verification evidence.
