# Gamma MOLI Android integration

Gamma links the shared MOLI C++20 orchestration core into the Android application. The catalogue contains 15 identities, but SAGE is a planner role rather than a Tool. Catalogue presence, Tool registration, Android dispatcher attachment, model readiness, and ABI runtime readiness are separate states.

## Runtime registration

| Identity | Implementation | Availability gate |
|---|---|---|
| SAGE | Native deterministic intent/worker planner | Native MOLI library loaded; not an LLM backend |
| GRANITE | Native bounded least-squares memory trend forecaster | Native MOLI library loaded; advisory only, not IBM Granite TTM-R2 |
| PIXEL, VOX, VISION | Registered JNI Tools dispatched into Phase 1 Kotlin hosts | Android dispatcher attached; verified models/consent where required |
| TRACK, FLOW, UPSCALE | Registered JNI Tools dispatched into Phase 2 Kotlin hosts | Android dispatcher attached; FLOW/UPSCALE additionally require verified model/runtime |
| CHROMA, DENOISE | Registered JNI Tools dispatched into Phase 3 Kotlin hosts | Android dispatcher attached; DENOISE audio additionally requires FFmpeg |
| WAVE, SCRIBE | Native PCM16 WAV Tool (including Android-dispatched MIX) and subtitle writer | Native MOLI library loaded; MIX additionally requires FFmpeg and attached Android host |
| LENS, ORBIT, FORGE | Native in-process FFmpeg C API Tools | All pinned FFmpeg shared libraries, configured headers and manifest must pass CMake validation |

The eight Kotlin-hosted Tools are PIXEL, VOX, VISION, TRACK, FLOW, UPSCALE, CHROMA and DENOISE. The native Tools are WAVE, SCRIBE, GRANITE, plus LENS/ORBIT/FORGE when the FFmpeg runtime is linked. SAGE owns plan construction and is not counted as a Tool.

## Android host lifecycle

MoliMediaOrchestrator is a Hilt singleton. Inject it into application/editor owners; do not instantiate it manually. Its initializer attaches the Kotlin dispatcher to MoliEngineBridge. Without that attachment, registered Android-hosted Tools fail closed rather than reporting success.

The editor injects this singleton for LENS media probing, SCRIBE subtitle artifact creation, ORBIT timeline preflight, FORGE export validation and CHROMA analysis. The existing Auto Color and background-key actions call the registered CHROMA Tool first and retain their established Android analyzer as a fallback. CHROMA descriptors are committed to the selected clip as undoable editor effects.

## Implemented Android workflows and boundaries

- **PIXEL:** SAF URI decode, bounded image transform, PNG staging and private-cache publication.
- **VOX / SCRIBE:** timestamped transcription and SRT/WebVTT writing; the native SCRIBE Tool can consume the immediately preceding VOX output.
- **VISION:** consent/model-gated smart-reframe analysis.
- **TRACK:** object-region tracking and motion/stabilization analysis. The result is analysis data; callers still decide whether to apply stabilization.
- **FLOW / UPSCALE:** RIFE interpolation and Real-ESRGAN x4plus video processing through existing Kotlin engines. Both remain unavailable until model files are verified.
- **CHROMA:** auto-colour and background-key analysis. It returns bounded descriptors; the editor transaction applies them to the project. It does not itself render a flattened video.
- **DENOISE:** bounded still-image spatial denoise; audio processing uses DeepFilterNet/spectral-gate through the FFmpeg audio path. Published artifacts are app-private; callers own editor replacement/export decisions.
- **WAVE:** native PCM16 gain, peak normalization and MIX operation. MIX dispatches through the registered WAVE Tool into the Android streaming mixer, which decodes up to 16 SAF sources with the verified FFmpeg runtime and publishes a bounded PCM16 WAV. The Audio Mixer exposes a MOLI WAVE bounce action only when the native WAVE Tool and verified direct FFmpeg runtime are available. It accepts up to 16 audible, untrimmed, normal-speed clips with centered pan, no fades and no track/clip audio effects. It honors mute/solo, clip and track gain, and timeline offsets. The action runs the SAGE plan, atomically retains the mix under app files, awaits a validated AUDIO timeline import (undo/autosave), and publishes a Gallery-visible WAV copy through MediaStore. The project references the durable app-private copy; the MediaStore copy is a separate user-facing export.
- **LENS:** staged app-private media probing; not a general-purpose decode/encode service.
- **ORBIT:** validates staged source ranges and builds a structured OTIO document. The current editor path uses this as a preflight and retains the richer Kotlin OTIO exporter as the authoritative export, so ORBIT is not yet the editor's timeline commit path.
- **FORGE:** validates the completed export artifact from the export delegate after the normal output verifier. It does not render or mux the export; failed validation rejects the export before it is reported complete.
- **GRANITE:** bounded linear memory trend extrapolation with telemetry validation and fit-based confidence. It is advisory and never replaces the memory admission controller.
- **SAGE:** deterministic local routing and explicit worker input validation. No llama.cpp runtime or language model is bundled.

## FFmpeg Android runtime

The direct libav* integration is optional per ABI. scripts/build_ffmpeg_android.sh builds the pinned vendored source with the LGPL-only, offline, no-autodetect configuration and disables x86 assembly for a consistent NDK cross-build. It requires Android NDK 27.3.13750724 and API level 26 or newer, validates the source tree is unmodified, checks the ELF machine and 16 KB LOAD alignment, captures each versioned DT_SONAME, packages both linker and loader filenames, checks the DT_NEEDED dependency closure, and stages six shared libraries, configured headers and a schema-2 SHA-256 build manifest.

CMake rejects partial or unproven runtime packages. It verifies ABI, FFmpeg release, source-tree SHA, exact NDK/API, license profile, offline/no-autodetect flags, all six library hashes, versioned SONAME files and required headers before enabling LENS/ORBIT/FORGE and the direct media bridge. Do not check in placeholder .so files or manifests. A worker remains unavailable when the runtime is absent.

## Gamma build workflows

- `.github/workflows/gamma-ffmpeg-abi.yml` is a manual-only, Gamma-ref-guarded four-ABI FFmpeg build and promotion workflow. It commits only the validated native packages and configured headers back to Gamma.
- `.github/workflows/gamma-android-verify.yml` is a manual-only, Gamma-ref-guarded Gradle/native verification workflow. It checks all four promoted manifests before running Android unit tests and building the debug APK matrix.
- Neither workflow has been dispatched by this source update. FFmpeg remains unavailable until the promotion workflow has produced and committed its verified packages.

## Remaining product gates

1. Make ORBIT's OTIO result an explicit preview/import/commit workflow, preserving the existing canonical ProjectDocument and fidelity gates.
2. Complete MediaStore/SAF publication and recovery for private-cache artifacts outside the WAVE workflow, including retry/cleanup policy.
3. Add native unit/contract tests for SAGE, GRANITE, WAVE, SCRIBE, LENS, ORBIT and FORGE, plus Android host tests for all eight Kotlin workers.
4. Dispatch the manual Gamma-only FFmpeg promotion workflow to build and promote the four-ABI package; inspect the resulting manifests and commit. Then dispatch the Gamma-only Android verification workflow to run Gradle tests and compile/package all four ABIs. Device acceptance for cancellation, malformed media, memory admission, model readiness, thermal limits and output integrity remains a separate release gate.

## Verification discipline

Source integration is not build verification. A worker is production-ready only after its required runtime/model assets are present, native and Android builds pass, automated tests pass, and device acceptance passes on supported ABIs. Do not report those gates as complete based only on registration or source code.
