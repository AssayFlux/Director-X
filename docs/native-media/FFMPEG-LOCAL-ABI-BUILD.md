# Director X — Local FFmpeg Android ABI Build

**Branch:** Beta  
**Workflow:** .github/workflows/ffmpeg-native-build.yml  
**FFmpeg:** 9.0.2  
**Build wrapper commit:** 9f04bf1e3c97def70b98e198cb80a57b43ef5b45  
**FFmpeg source commit:** 946fcce07b6dcd0331c8cc609192aeff5e1924f8  
**Android NDK:** 27.3.13750724

## Ownership

FFmpeg ABI runtimes are built by GitHub Actions in the Director-X repository. The workflow no longer downloads ABI payloads from AssayFluxIndia/Director-X and does not require SOURCE_REPO_ARTIFACT_TOKEN.

The FFmpegKitNext AAR is temporary build transport only. Packaging extracts six FFmpeg C shared libraries and configured public headers; it excludes the FFmpegKit JNI wrapper and Java classes. C++ links directly to the FFmpeg C libraries.

## Build matrix

| Build variant | Packaged Android ABI |
|---|---|
| armeabi-v7a | build/validation only |
| armeabi-v7a-neon | armeabi-v7a |
| arm64-v8a | arm64-v8a |
| x86 | x86 |
| x86_64 | x86_64 |

Five variants are built independently; four ABIs are assembled into the application runtime.

## Gates

1. Check out the exact build-wrapper commit.
2. Prepare the pinned FFmpeg 9.0.2 source and verify its commit.
3. Apply Director X hardening and pinned security backports.
4. Build each ABI with the pinned Nix Android r27d toolchain.
5. Extract libavutil, libswresample, libswscale, libavcodec, libavformat and libavfilter.
6. Validate ELF identity and 16 KB LOAD-segment alignment for every library.
7. Copy configured public headers and validate required API headers.
8. Assemble the four-ABI runtime and generate SHA-256 manifests.
9. Install generated files into the expected JNI/CMake layout.
10. Compile JNI for all four packaged ABIs, run the installed-runtime verifier, build the Android QA variant and compile instrumentation-test Kotlin.

## Output

The final artifact is directorx-ffmpeg-native-runtime-<commit SHA>, containing the runtime ZIP, native-runtime manifest and SHA-256 sums. Per-ABI outputs are retained for 30 days; the final runtime is retained for 90 days.

A queued or running workflow is not a successful ABI build. Completion requires all five matrix jobs, assembly, all four CMake builds, installed-runtime verification, QA assembly and instrumentation-test compilation to pass. A successful compile alone does not prove device runtime behavior.
