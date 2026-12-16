# Director X — Engineering Status

**Updated:** 16 December 2026, 12:40 UTC  
**Working branch:** `Beta` · **Integration branch:** `Alpha` (unchanged)  
**Source snapshot at last observed CI:** `1ec27ab284569ebc9ac9afb903930e7db7478d0b`  
**Decision:** **NO-GO for production / Google Play release**

> This is the live engineering summary for the current Beta task. See [Beta completion status](BETA_COMPLETION_STATUS_2026-12-16.md) for implementation details and the exact verification boundary. [Repository audit](REPOSITORY_AUDIT_2026-12-16.md) remains a historical Alpha snapshot.

## Current task and architecture

The owner requested completion on Beta. Do not commit directly to Alpha, merge Beta, or create a PR until the requested work and exact-head verification are complete.

The approved AI Green Screen architecture is MediaPipe + Kotlin for standard segmentation and MODNet quantized ONNX Runtime + Kotlin for HD portrait matting. C++/JNI and Rust/JNI are explicitly not requirements. Consider native code only if measured profiling demonstrates a specific bottleneck that cannot be solved in the current stack.

## Beta implementation

- MODNet is checksum-pinned and explicitly downloaded; no model weights are bundled.
- MODNet inference is bounded to 4K UHD and uses centered aspect-preserving preprocessing/mask reconstruction.
- Temporal smoothing resets across seeks, timestamp gaps and dimension changes.
- Feather and shrink parameters are saved in the BG_REMOVAL effect and applied in the GL mask shader.
- A selected, verified MODNet model is used consistently in preview and export. Export fails closed if the selected model is unavailable.
- Preview decoder recovery retries targeted transient Media3 decoder failures once, preserving position and playback intent.
- Android instrumentation fixtures were updated after CI exposed missing `videoMattingEngine` constructor arguments.

## CI findings and follow-up

- Beta run [#1302](https://github.com/AssayFlux/Director-X/actions/runs/49797390823) successfully assembled the QA APK and passed Firebase backend checks, but Android test compilation failed in six instrumentation fixtures because they omitted the new matting-engine dependency. Those fixtures were updated in subsequent Beta commits.
- The same run's static/supply-chain step failed because the README lacked required Android 17 audio-hardening smoke-test wording. The required README section was added.
- API 37 reported zero observed tests because instrumentation compilation failed. The three `@RequiresDevice` exclusions are explicitly physical-device checks, not observed emulator test failures.
- Run [#1319](https://github.com/AssayFlux/Director-X/actions/runs/49798722813) targeted the then-current source snapshot and was pending when this update was prepared. It is not a pass; subsequent commits require a new exact-SHA run.

## Stage / product status

| Area | Source status | Remaining acceptance |
|---|---|---|
| Core editing and media | Timeline, project persistence, import/relink, preview and export source present | Exact-SHA CI, media round-trip, codec/device and process-death acceptance |
| AI Green Screen | MediaPipe standard path; MODNet ONNX/Kotlin HD path; aspect-safe mapping, smoothing, feather/shrink and selected-model preview/export wiring | Exact model graph/reference parity, Pro entitlement, commercial artifact review, physical-device quality/performance |
| Other AI engines | Registry-gated model paths for upscaling, interpolation, style transfer and SAM image-mode segmentation | Model parity, quality, performance, license and device acceptance |
| Professional editing | OTIO, batch-export and C2PA draft foundations present | External-NLE round trips, process-death recovery, real C2PA signing/binding/independent verification |
| Billing/security | Firebase and Play Billing source integrated | Production deployment, Play product setup, IAM/App Check/RTDN and full purchase lifecycle |
| Release readiness | CI/release workflows and policy checks present | Protected refs, signed AAB, split validation, provenance, privacy/legal/store evidence |

## Release blockers

1. Exact current Beta CI must pass JVM, static/supply-chain, QA APK, API 35, API 36 and API 37 gates.
2. MODNet graph parity, output quality, memory/thermal behavior and 1080p/4K export need real-device evidence.
3. Pro entitlement enforcement needs new/imported/restored-project preview and export acceptance.
4. Exact MODNet ONNX conversion provenance and commercial redistribution terms require owner/legal review.
5. Firebase production deployment and Play Console billing configuration/lifecycle tests remain outstanding.
6. No production-signed AAB tied to the current candidate, matching signer evidence, checksum and bundle-derived split validation is established.
7. Privacy/Data Safety, root LICENSE placeholders, FFmpeg provenance/source-offer obligations, C2PA signing and Play listing remain owner-controlled gates.

## Evidence discipline

A workflow is a pass only when it is completed with `conclusion=success` on the exact candidate SHA. Pending, waiting, skipped, cancelled or partially green runs are not passes. Source inspection and tests blocked by compilation are not runtime acceptance. Do not weaken or skip checks to obtain green CI.
