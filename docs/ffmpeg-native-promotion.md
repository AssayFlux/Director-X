# Gamma — direct FFmpeg native integration

## Source of truth

Gamma vendors the FFmpeg source tree at `third_party/Media/Codecs/FFmpeg/`. Its checked-in `RELEASE` file identifies it as `9.1.git`. Its `LICENSE.md` explains that the default source is generally LGPL-2.1-or-later, while optional GPL components and external libraries can change the resulting binary licence.

The intended Android architecture is:

`FFmpeg upstream source → per-ABI libav* shared libraries → directorx_media JNI → Android media adapter → MOLI worker registration → application job API`

FFmpegKit is not the target architecture. The old FFmpegKitNext promotion procedure is obsolete for Gamma and must not be used to produce Gamma runtime artifacts.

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

If the libraries are absent, CMake deliberately builds a diagnostic-only stub with `DIRECTORX_FFMPEG_AVAILABLE=0`. A successful compilation of that stub is not a successful FFmpeg integration and must not be advertised as a working media worker.

## Required build policy

1. Build from the checked-in FFmpeg source and record its exact source commit/tree identity.
2. Pin the Android NDK, API level, compiler, configure arguments, and external dependency revisions.
3. Build each required Android ABI separately and retain logs, configure output, hashes, and a machine-readable build manifest.
4. Start with a reviewed LGPL-only profile. Do not pass `--enable-gpl`, `--enable-version3`, or `--enable-nonfree` unless the resulting licence and distribution consequences are separately approved.
5. Disable autodetected external libraries and explicitly enable only the reviewed components required by the JNI bridge.
6. Package the six shared libraries and matching configured headers for each ABI. Verify ELF architecture, dynamic dependencies, 16 KB page-size compatibility, symbol visibility, and loadability on Android.
7. Retain corresponding source, patches, build scripts, licence texts, and any required relinking/source-access materials for every distributed binary.

## Remaining migration work after FFmpegKit removal

The FFmpegKit Gradle/AAR/provenance integration and its dedicated build workflow/scripts have been removed from Gamma. `FFmpegEngine.kt` still contains legacy imports and call sites and must be migrated before the Android app can build against the new dependency set. Complete these gates in order:

1. Build and package the direct FFmpeg runtime for all configured ABIs.
2. Route each existing `FFmpegEngine` operation to a typed JNI/native operation or a documented Android platform API.
3. Remove generic command-string execution only after all call sites have migrated.
4. Add parity tests for trim, concatenate, probe, subtitle extraction/burn-in, audio extraction/encoding, reverse, proxy/transcode, image-sequence encoding, and loudness normalization.
5. Verify cancellation, SAF/content-URI handling, atomic output, memory limits, error mapping, and progress reporting.
6. Route the native media operations through a registered MOLI Android worker and the app's job lifecycle.
7. Keep the obsolete FFmpegKit wrapper artifacts removed; do not reintroduce the AAR or promotion workflow. Close the remaining Kotlin migration debt.

ABI builds remain manual. Do not trigger them automatically on ordinary commits, and do not replace any previously verified passing artifact without recording the new verification evidence.
