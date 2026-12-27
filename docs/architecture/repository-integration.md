# Director X repository architecture

Director X is one Android application. MOLI is its internal C++20 orchestration and worker subsystem; MADAM owns memory telemetry, admission, allocation policy and pressure response.

## Canonical layout

| Responsibility | Canonical location |
|---|---|
| Android application, Compose UI and platform services | `app/` |
| Portable MOLI engine | `engine/core/` |
| Android JNI and native platform adapters | `app/src/main/cpp/` |
| MADAM native governor, Android policies and tooling | `MADAM/` |
| Model catalogue and runtime assets | `Models/`, app-private model storage and verified bundled assets |
| Upstream source snapshots | `third_party/` |
| Architecture, integration and release documentation | `docs/` |
| Product and upstream licensing materials | `Licences/`, `Notices/`, `Acknowledgements/` |

## Integration boundaries

- One Director X application identity and one canonical editor/project model.
- MOLI validates and dispatches typed jobs; it does not own a duplicate project database or memory manager.
- MADAM owns memory telemetry, admission, reservations, trim/pressure response and model/cache resource policy.
- Android host workers are dispatched through the attached Kotlin host boundary. Host-only POSIX process adapters and Python deployment tooling must not be packaged into Android.
- Model catalogue presence is not model readiness. Exact weights, sidecars, checksums, provenance/licensing, adapter, resource estimate and runtime health are all required.
- Granite TTM-R2 forecasting is advisory; deterministic live memory admission remains authoritative.
- Preview and export must derive from the same canonical ProjectDocument/timeline semantics.

## MOLI Android worker inventory

The current catalogue has 18 identities: PIXEL, VOX, VISION, TRACK, FLOW, UPSCALE, CHROMA, DENOISE, BEAT, SCENE and GRANITE_EDIT are Android-hosted Kotlin workers; LENS, ORBIT, FORGE, WAVE, SCRIBE and GRANITE are native workers; SAGE is a planner role, not a media Tool. Native registration, Android dispatcher attachment, FFmpeg ABI readiness, model readiness and device acceptance are distinct states.

See [the Android MOLI integration notes](../../app/src/main/cpp/README.md) for worker boundaries and capability limits.

## FFmpeg and native media

Direct FFmpeg JNI and the six shared libraries, configured headers and manifests are present in the repository for all four configured Android ABIs. CMake performs package/provenance checks before enabling FFmpeg-dependent native paths. This repository evidence does not prove that the current source builds, libraries load on target devices, or every editor operation has runtime acceptance.

The Kotlin media facade uses typed NativeMediaBridge operations rather than arbitrary command strings. Keep SAF staging bounded and cancellation-aware. Preserve atomic output publication and explicit cleanup/recovery semantics. Route media work through MOLI when it materially improves admission, cancellation, progress or lifecycle consistency; retain direct typed calls where that is the safer boundary.

## AI editing architecture

- Granite 3.3 2B Instruct interprets the editing brief and returns structured JSON only.
- Strict decoders convert output into versioned, allowlisted AI edit operations.
- MOLI validates and executes permitted work; MADAM admits resources.
- Canonical ProjectDocument transactions own mutations, revisions, undo and persistence.
- Media3/FFmpeg provide preview and export using shared timeline semantics.
- User approval is required before export; manual editing remains available on the same project.

Current AI-edit operations are PlaceClip, AddCaption, SetAudioGain and AddTransition. Broader effects, keyframes, masks, speed curves and advanced transforms are not implied by the current schema.

## Current integration work

1. Extend stable user-visible progress and actionable native error categories across editor media workflows.
2. Complete transaction recovery and stage-level cancellation/resource declarations in AI editing.
3. Expand preview validation to full playback and measured A/V sync in the verification stage.
4. Complete model-specific adapters and readiness only for assets with verified weights, sidecars and licensing.
5. Continue routing media operations through MOLI selectively, without adding redundant orchestration layers.
6. Validate all runtime claims through the authorized build/test/device stage.

Do not infer runtime readiness from a source directory, catalogue entry, model checkpoint, LFS pointer, native Tool registration or build manifest alone.
