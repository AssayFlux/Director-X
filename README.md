# Director X

> **Engineering status — 18 December 2026:** The audited application/source baseline is `06ed7835a661910e31d79e44b49d433be66dc2fe`; subsequent commits through `568d7ebe794830a667193bc3e01608ff2995b9a9` are documentation-only. Production AAB workflow [50034623292](https://github.com/AssayFlux/Director-X/actions/runs/50034623292) succeeded, but full Android verification [50033695730](https://github.com/AssayFlux/Director-X/actions/runs/50033695730) failed in JVM, API 35/36/37 and static/supply-chain gates. The release decision remains **NO-GO**. Read [agent and contributor rules](agents.md) before changes. See the [18 December repository audit](docs/REPOSITORY_AUDIT_2026-12-18.md) and [engineering status](docs/ENGINEERING_STATUS.md).

<p align="center">
  <img src="Assets/Director X Logo .png" alt="Director X — AssayFlux" width="420">
</p>

### Package identity and upgrade policy

The Android application uses the stable package identity `com.directorx.editor`. Preserve this application ID for upgrades; package identity changes require an explicit migration and release-policy review. Installing with a different application ID is a **new install with an explicit export/import path**, not an in-place upgrade.

**Designed by AssayFlux** · Android-first non-linear video editor.

- **Application ID:** `com.directorx.editor`
- **Integration branch:** `Alpha`
- **Version configuration:** `v0.1.0` / version code `1` (verify Play Console history before any upload)
- **Minimum Android:** API 26
- **Compile / target SDK:** 37 / 37

Director X is a multi-track video editor with project persistence, media management, preview, effects, audio processing, AI-assisted tools, timeline interchange and export. Capability labels below describe checked-in source and explicit runtime gates; they are not a promise that every model is installed or every device path has passed acceptance.

## Tech Stack

| Area | Technology |
|---|---|
| Language | Kotlin 2.4.10 |
| Video | AndroidX Media3 1.11.1 |
| Speech-to-Text | ONNX Runtime 1.28.0 |
| Noise Reduction | DeepFilterNet Android 0.0.8 |
| Segmentation | MediaPipe Tasks Vision 1.0.0 |
| Animated Titles | Lottie Compose 6.7.1 |
| Startup performance | AndroidX Benchmark 1.5.0-beta01 |
| Database | Room 3.0.1 |

## Architecture

The editor keeps UI, project state and media processing in separate layers. The following paths are representative entry points, not a complete source-tree inventory.

```text
app/src/main/java/com/directorx/editor/
├── engine/
│   ├── VideoEngine.kt
│   ├── CompositionBuilder.kt
│   ├── EffectBuilder.kt
│   ├── VideoMattingEngine.kt
│   ├── MattingInputGeometry.kt
│   ├── ModelDownloadManager.kt
│   ├── SegmentationMaskVectorizer.kt
│   ├── UpscaleEngine.kt
│   ├── FrameInterpolationEngine.kt
│   ├── StyleTransferEngine.kt
│   ├── TapToSegmentEngine.kt
│   ├── ProjectArchive.kt
│   ├── ProjectAutoSave.kt
│   ├── TimelineExchangeEngine.kt
│   ├── ExportWatermarkOverlay.kt
│   ├── AudioEngine.kt
│   └── C2paExportEngine.kt
├── model/
│   ├── Effect.kt
│   ├── Project.kt
│   └── Timeline.kt
└── ui/
    ├── editor/
    │   ├── EditorScreen.kt
    │   ├── EditorViewModel.kt
    │   ├── PreviewPanel.kt
    │   └── Timeline.kt
    └── projects/
        ├── ProjectListScreen.kt
        └── ProjectListViewModel.kt
```

## Project archive and backup boundaries

**Archive Transfer** creates a portable local project archive; it is not a cloud-sync service. Android automatic cloud backup is separate and excludes imported/generated media. Users remain responsible for retaining source media and exported archives.

## Current implementation overview

| Area | Source status | Important boundary |
|---|---|---|
| Timeline and editing | Multi-track timeline, clip trim/split, speed, transitions, keyframes, markers, undo/history and editor navigation | Exact-device accessibility, lifecycle and editing acceptance remain CI gates |
| Projects and media | Room persistence, schema v11 migrations, autosave/recovery, archive transfer, media manifests, relinking, proxy and import flows | Process-death, migration and round-trip evidence must pass on the candidate |
| Preview and export | Media3 preview/render paths, FFmpegKitNext, export verification/history, batch-plan and recovery components | Codec/device coverage, process-death recovery and output parity are not fully accepted |
| Visual and audio tools | Effects, LUT/color, transforms, masks, drawing, text/stickers, audio mix/effects, voiceover and denoise | Performance and output fidelity require device testing |
| AI tools | Capability registry with model-download and dependency gates | See the generated registry and model notices below |
| Backend and monetization | Firebase Functions/Firestore rules, anonymous identity, purchase verification and entitlement source | Source is not deployed production service; Play products, IAM, RTDN and license-tester evidence remain external gates |
| Interchange and provenance | OTIO adapter, batch export/recovery and C2PA draft source | OTIO round-trip validation and independently verifiable signed C2PA output are not complete |

## AI capability registry

The following table is generated from `scripts/capability_registry.json`. “Available” means the capability has a source implementation and its stated runtime reachability; model-gated features still require explicit model download and device acceptance. Planned/dependency-missing tools are not shipped capabilities.

<!-- capability-registry:ai-tools:begin -->
| Tool | Engine | On-Device? |
|------|--------|------------|
| **Auto Captions** | ONNX Runtime Whisper tiny.en (English; multilingual Sherpa/Whisper path gated) | Yes |
| **Background Removal** | MediaPipe Selfie Segmentation (Free preview/export) + MODNet quantized ONNX (Pro portrait matting) | Yes |
| **AI Background / HD Portrait Matting** | MODNet quantized ONNX via ONNX Runtime Android; XNNPACK with CPU fallback | Yes |
| **Object Removal** | LaMa-Dilated inpainting with rectangle, ellipse, and freehand mask rendering for stills and motion clips | Yes (explicit ~174 MB model download) |
| **Video Upscaling** | Real-ESRGAN x4plus ONNX tiled frame inference and audio-aware video export; device acceptance pending | Yes (explicit 67 MB model download; device validation pending) |
| **Frame Interpolation** | RIFE v4.9 ONNX frame-pair inference and audio-aware video export; device acceptance pending | Yes (explicit 21 MB model download; device validation pending) |
| **Style Transfer** | Udnie Fast Neural Style ONNX image and video inference; model notice review and device acceptance pending | Yes (explicit 6.7 MB model download; license review pending) |
| **Stabilization** | Built-in offline motion analysis with bounded translation search and shared preview/export transforms | Yes |
| **Smart Reframe** | MediaPipe BlazeFace detection, EMA-smoothed crop trajectory, 3 strategies (stationary/pan/track) | Yes |
| **Tap-to-Segment** | SAM 2.1 Hiera Tiny image-mode point prompts and editable FREEHAND masks; video propagation and device acceptance pending | Yes (explicit 130 MB encoder/decoder download; image mode only) |
| **Scene Detection** | Content-aware frame difference analysis with auto-split | Yes |
| **Auto Color** | Histogram-based brightness/contrast/saturation/temperature | Yes |
| **HDR Encoder Feature Gate** | MediaCodecInfo.CodecCapabilities FEATURE_HdrEditing / FEATURE_HlgEditing | Yes |
| **Motion Tracking** | Template matching with position keyframe generation | Yes |
| **Audio Denoise** | DeepFilterNet 3 with spectral-gate fallback | Yes |
<!-- capability-registry:ai-tools:end -->

### Additional AI work not yet integrated

MODNet HD matting is integrated through Kotlin and ONNX Runtime. Beta now includes aspect-preserving preprocessing, temporal smoothing, saved feather/shrink controls, and a shared selected-model preview/export path. Exact graph parity, Pro entitlement, commercial artifact review and physical-device acceptance remain open. Additional licensed learned-style presets, SAM video temporal propagation, Moonshine v2 ASR, Kokoro/Piper/XTTS speech generation and voice cloning, Demucs source separation, cloud generative video, lip synchronization and offline translation remain planned or incomplete. Any model addition requires a verified source, checksum, runtime compatibility, model/weight license review, attribution and explicit user download/consent where appropriate. Do not ship weights with unclear commercial rights.

See [AI model notices](docs/AI_MODEL_NOTICES.md), [model catalogue](docs/models.md), and [licensing status](docs/LICENSING_STATUS.md).

## Stage integration status

| Stage | Integration/source status | Remaining work |
|---|---|---|
| 1 — Core reliability | PRs #53 and #54 merged; PR #54 fixes the import callback/retry regression and reconciles selected overlap-sensitive changes. | Fix current static repository-regression failure; complete exact-SHA JVM/QA/API35/API36/API37 acceptance and remaining overlap/device review |
| 2 — AI engine integration | PR #41 integrated; registry-driven capability/model gates and several on-device engines are present | Complete remaining models/features, license review, model-download validation and device performance/quality acceptance |
| 3 — Partly implemented capabilities | PR #42 integrated; capability paths and runtime wiring expanded | Verify feature completeness and acceptance for every exposed tool |
| 4 — Professional editing | Stage 4 source integrated through PRs #50–#52 | OTIO external round trips, batch process-death recovery and signed/independently verified C2PA |
| 5 — Billing and security | Billing/Firebase source integrated through PRs #50–#51 | Deploy/configure Firebase and Play Console; run full purchase, restore, renewal, refund and revocation lifecycle tests |
| 6 — Release readiness | Workflow, release artifact and policy safeguards integrated | Branch protection, exact signed AAB, 16 KB split validation, provenance, Data Safety, licensing and Play Console evidence |
| 7 — Editor reliability | Editor lifecycle/accessibility/recovery source integrated through PRs #50–#52 | Resolve current CI compile failure and pass full exact-SHA Android acceptance |

**No stage is declared release-complete solely because its PR merged.** The [18 December Alpha audit](docs/REPOSITORY_AUDIT_2026-12-18.md) is the current baseline; older dated Beta records are historical snapshots. See [Stage 1 status](docs/STAGE_1_CORE_RELIABILITY_COMPLETION.md) and the [stage reports](#engineering-and-release-documents).

## Runtime dependencies

This table is generated from the capability registry. “Target” entries are not necessarily packaged in the application.

<!-- capability-registry:dependencies:begin -->
| Dependency | Version | Purpose |
|-----------|---------|---------|
| ONNX Runtime | 1.28.0 | Whisper ASR, LaMa inpainting, and MODNet portrait matting |
| MediaPipe | 1.0.0 | Selfie segmentation and smart reframe |
| Lottie Compose | 6.7.1 | Animated title templates |
| OkHttp | 5.5.0 | Model downloads and future opt-in provider calls |
| Media3 | 1.11.1 | Transformer, ExoPlayer, effects, and muxing |
| Coil Compose | 3.5.0 | Image and video thumbnails |
| Hilt / Dagger | 2.60.1 | Dependency injection |
| Android DeepFilterNet | 0.0.8 | On-device voiceover noise reduction |
| FFmpegKitNext / FFmpeg | 9.0.2 (FFmpeg 9.0.2) | LGPL FFmpeg paths not covered by Media3 Transformer |
| AndroidX Benchmark/ProfileInstaller | 1.5.0-beta01 / 1.4.1 | Baseline profile generation and installation |
| Sherpa-ONNX | 1.13.2 target | Future native Moonshine v2 ASR path (target) |
| SAM 2.1 ONNX | Targeted | Future tracked-mask path; MobileSAM fallback (target) |
<!-- capability-registry:dependencies:end -->

## Build and verification

Use the checked-in Gradle wrapper and JDK 17. The CI workflow is the authoritative list of build variants and acceptance tasks.

```bash
./gradlew --no-daemon :app:testQaUnitTest
./gradlew --no-daemon :app:lintQa
./gradlew --no-daemon :app:assembleQa
```

The required Android acceptance matrix is API 35 and API 36 emulators plus API 37 managed-device acceptance. The full workflow also runs Firebase backend checks, static/supply-chain policy, repository regression checks, native alignment and QA APK packaging. A green Firebase-only job does not make the Android build green.

### Android 17 audio hardening smoke test

For the Target SDK 37 build, run the Android 17 audio hardening check with `adb shell cmd audio set-hardening throw`. Exercise TTS preview, voiceover, and export while monitoring `AudioHardening` logs. Confirm that visible TTS preview and voiceover request audio focus before starting, while background export does not start microphone or text-to-speech APIs.

- [Android full verification workflow](.github/workflows/android-full-ci.yml)
- [Production AAB workflow](.github/workflows/production-aab.yml)
- [Repository audit](docs/REPOSITORY_AUDIT_2026-12-16.md)
- [Engineering status](docs/ENGINEERING_STATUS.md)
- [Audit issue register](docs/AUDIT_ISSUE_REGISTER.md)

## Manual deep code audit

The **Manual Deep Code Audit** workflow is available under GitHub Actions. It is deliberately triggered only by an owner through `workflow_dispatch`; it does not run on pushes, pull requests, schedules or releases. Open [Manual Deep Code Audit](.github/workflows/manual-deep-code-audit.yml), choose the `Alpha` branch, and select **Run workflow**.

The audit scans tracked source/configuration text line by line for unfinished markers, suppression directives, suspicious placeholder patterns, empty exception handlers and merge-conflict markers. It also runs Gitleaks, Semgrep, Trivy, actionlint and repository-specific validation scripts. An optional Android job runs `:app:lintQa` and `:app:testQaUnitTest`. Reports are uploaded as workflow artifacts.

Pattern matches are leads for review, not automatically confirmed defects. Static analysis cannot guarantee discovery of every semantic bug, unreachable path or unrelated implementation. Review all reports and logs; a skipped or continue-on-error tool is not a pass. This workflow does not assemble APK/AAB release artifacts, publish or deploy.

## Release and service boundaries

**Current release decision: NO-GO.** Beta feature work is not release acceptance. No production-signed AAB tied to the current candidate, successful Play internal-track installation, deployed Firebase project, or completed Play Console submission evidence is established.

Before release, the owner must supply/configure the private upload keystore securely, confirm the registered upload certificate, configure Firebase/App Check/Functions/Firestore/RTDN and Play products if paid features are offered, complete privacy/Data Safety and licensing review, validate the exact signed AAB and all device splits, and complete Play Console testing/declarations. The root `LICENSE` contains owner/legal placeholders and must not be guessed or silently replaced.

Core editing works offline. Network use is explicit for optional model downloads, provider-backed assets, cloud-capable tools, remote signing, LAN streaming, and user-directed share/export handoff.

Content Credentials are a **draft/unsigned** provenance path; they are not currently an independently verifiable signed MP4 claim. Publishing integrations provide platform presets/share handoff, not direct API upload.

## Engineering and release documents

- [Documentation index](docs/README.md)
- [Current project baseline](docs/CURRENT_PROJECT_BASELINE.md)
- [Implementation master plan](docs/IMPLEMENTATION_MASTER_PLAN.md)
- [Current repository audit](docs/REPOSITORY_AUDIT_2026-12-18.md)
- [Engineering status](docs/ENGINEERING_STATUS.md)
- [Audit issue register](docs/AUDIT_ISSUE_REGISTER.md)
- [Stage 1 — Core reliability](docs/STAGE_1_CORE_RELIABILITY_COMPLETION.md)
- [Stage 2 — AI engine integration](docs/STAGE_2_AI_ENGINE_INTEGRATION.md)
- [Stage 3 — Partly implemented capabilities](docs/STAGE_3_PARTLY_IMPLEMENTED_COMPLETION.md)
- [Stage 4 — Professional editing and interoperability](docs/STAGE_4_PROFESSIONAL_EDITING_COMPLETION.md)
- [Stage 5 — Billing and security](docs/STAGE_5_BILLING_SECURITY_COMPLETION.md)
- [Stage 6 — Release readiness](docs/STAGE_6_RELEASE_READINESS_COMPLETION.md)
- [Stage 7 — Editor reliability](docs/STAGE_7_EDITOR_RELIABILITY_COMPLETION.md)
- [Google Play release checklist](docs/GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md)
- [Firebase backend setup](docs/FIREBASE_BACKEND_SETUP.md)
- [Google Play Billing implementation](docs/GOOGLE_PLAY_BILLING_IMPLEMENTATION.md)
- [Privacy policy draft](docs/privacy-policy.md)
- [Play Data Safety worksheet](docs/play-data-safety.md)
- [Signing key record](docs/ANDROID_UPLOAD_SIGNING_KEY_RECORD.md)
- [Upstream/native CI baseline](docs/UPSTREAM_CLEARCUT_CI_BASELINE.md)

## Branding, licensing and acknowledgments

The app branding assets live in `Assets/`, `branding/` and Android resources. Use the checked-in branding validation/generation scripts when changing icons or logos; do not restore obsolete texture or logo references. Third-party notices and upstream attribution are recorded in [NOTICE](NOTICE), [ACKNOWLEDGMENTS](ACKNOWLEDGMENTS.md), [MIT upstream license](UPSTREAM-LICENSE-MIT.txt) and [licensing status](docs/LICENSING_STATUS.md).

## Repository maintenance

- Keep secrets, private signing material, purchase tokens and personal account data out of Git.
- Update the capability registry first, then run `python3 scripts/generate_capability_registry.py` to refresh generated surfaces.
- Never weaken, skip or delete a failing acceptance gate to obtain a green workflow.
- Treat historical dated audits as historical evidence; use the current repository audit for live status.
- Keep PRs focused, reviewable and based on the latest Alpha head.
