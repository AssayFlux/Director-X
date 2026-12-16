# Director X — Repository-wide Alpha audit

**Audit date:** 16 December 2026 (UTC)  
**Repository:** `AssayFlux/Director-X`  
**Branch:** `Alpha`  
**Audited commit:** `71161c5cb45698595bf895e7152f29d02e129235`  
**Decision:** **NO-GO for Google Play publication; documentation/source audit only**

## Executive result

Alpha is a substantial Android video-editor codebase, but it is not a fully completed seven-stage product or a verified production release. The repository contains broad editing, project, rendering, audio, AI, privacy, backend and reliability source. Several capabilities remain model-gated, partially integrated, planned, or awaiting external acceptance. Stage 2 and Stage 3 are integrated into Alpha through PRs #41 and #42. Work merged between other stage branches is not automatically present in Alpha.

This audit made documentation-only changes on Alpha under the owner's explicit instruction. No application source, tests, build configuration, workflows, model artifacts, secrets, signing material or binary assets were changed. No branches were created and no PRs were merged.

## Repository inventory

- Complete Git tree inspected: **1,082 entries**, `truncated=false`.
- JVM unit test source files: **324**.
- Android instrumentation test source files: **28**.
- QA instrumentation test source files: **2**.
- Backend test source files: **1**.
- Room database schema: **version 11**, with migration source for versions 1→2 through 10→11 and a migration instrumentation test.
- Runtime capability registry: **15 AI capabilities** and **11 dependency records**.

These are tracked-file counts, not executed test counts.

## Current CI evidence

Workflow: [Android full verification run #49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318)  
Head SHA: `71161c5cb45698595bf895e7152f29d02e129235`  
Status at audit: **in progress**.

| Job | Observed result |
|---|---|
| Firebase backend policy and type checks | **Passed** |
| JVM unit tests | In progress |
| Android instrumentation API 35 | In progress |
| Android instrumentation API 36 | In progress |
| Android API 37 managed-device acceptance | In progress |
| Static analysis and supply chain | In progress; repository/native/branding checks had passed within the job, Android lint had not completed |
| QA APK assembly and native alignment | In progress |

No in-progress job is counted as a pass. The current run does not yet establish full CI success or failure. Older run results in the historical reports are not results for this SHA.

## What is implemented in Alpha source

### Editing, projects and media
- Multi-track timeline and clip-editing UI/source, trim/split, timing/speed, transitions, keyframes, undo/history, markers and timeline navigation.
- Room-backed project database, schema version 11, migration chain 1–11, project persistence, autosave/recovery and project archive transfer.
- Media import, managed-media asset records, dependency manifests, relinking and proxy generation/resolution workflows.
- Preview composition/player and Media3/FFmpeg rendering/export paths.
- Effects, transforms, masks, drawing, text and image overlays, title/Lottie templates, stickers and blend-mode policies.

### Audio and visual processing
- Audio mixer/effects, voiceover recording, pan/volume processing, loudness/beat/silence analysis.
- DeepFilterNet noise-reduction path with a spectral-gate fallback.
- Color grading/LUT infrastructure and effect rendering.
- Scene detection, auto color, motion tracking, smart reframe and stabilization source paths.
- LaMa-Dilated object-removal path with explicit model download and mask shapes.

### AI capability registry — exact registry state

| Registry status | Capabilities |
|---|---|
| Available, model-gated | Auto Captions (Whisper tiny.en, English); Background Removal (MediaPipe Selfie Segmentation); Object Removal (LaMa-Dilated) |
| Available, reachable | Stabilization; Smart Reframe; Scene Detection; Auto Color; HDR Encoder Feature Gate; Motion Tracking; Audio Denoise |
| Planned / dependency missing | AI Green Screen (RVM); Video Upscaling (Real-ESRGAN); Frame Interpolation (RIFE/NCNN); Style Transfer (AnimeGANv2/Fast NST); Tap-to-Segment (SAM 2.1/MobileSAM) |

"Available" is the registry's source-level state, not a claim that a model is already downloaded or that all hardware, input formats and export paths passed device acceptance. Pencil Sketch is a deterministic model-free preset and does not constitute AnimeGAN/Fast NST integration. Moonshine v2 ASR and Kokoro Pro TTS remain future work; Android system TextToSpeech is the current TTS path.

### Backend and security source
- Firebase Functions and Firestore rules, anonymous Firebase identity/App Check integration, Play purchase verification and acknowledgement source, RTDN re-query, account-deletion and secret-code/device-key flows.
- Fail-closed entitlement policy and billing/entitlement unit tests.
- Privacy dashboard, explicit MediaPipe metrics consent policy, diagnostic export, crash/process-exit records and redacted logging.

Source presence does not prove backend deployment, Play Console setup, live subscription acceptance, or a verified network/privacy declaration.

## Partly implemented or awaiting acceptance

| Area | Source present | Remaining acceptance / completion |
|---|---|---|
| Background-removal entitlement | Policy and project/export checks | Verify every direct API, imported project, preview, export and background job against production entitlement state |
| Play Billing / Plus / Pro | BillingClient and Firebase Functions source | Deploy Firebase, configure products/base plans/IAM/App Check/RTDN, run full Play license-tester lifecycle and audit all paid-feature boundaries |
| OTIO | Kotlin adapter and import/export support | Round-trip representative real projects, relink media, compare timing/effects/transitions/overlays and record external NLE/version results |
| Batch export and recovery | Batch plan, export persistence and interruption/resume components | Process-death/crash recovery and multi-project acceptance on representative devices |
| C2PA | Export engine/source | Verify generated manifests/signatures and validate exported artifacts with independent readers |
| Privacy/Data Safety | Source disclosures and engineering worksheet | Exact release merged-manifest and SDK reconciliation, device network capture, provider/retention review, published policy and Play Console declaration |
| Android release verification | CI gates and packaging scripts | Complete API35/36/37/JVM/static/QA gates on exact SHA; signed AAB, AAB/split alignment, install/upgrade and Play internal testing |

## Planned / not integrated

- RVM AI Green Screen.
- Real-ESRGAN video upscaling.
- RIFE v4.6 frame interpolation and NCNN native runtime.
- Learned AnimeGANv2/Fast NST style transfer.
- SAM 2.1 Hiera Tiny / MobileSAM tap-to-segment.
- Kokoro-82M Pro TTS, including model/voice/G2P integration.
- Moonshine v2 ASR through the future Sherpa-ONNX path.

Stubs, candidate model URLs, target dependencies and UI entries are not completed features.

## Platform and build configuration

- Application ID: `com.directorx.editor`.
- `minSdk=26`, `compileSdk=37`, `targetSdk=37`.
- Version name `v0.1.0`, version code `1` (Play Console version history must be checked by the owner).
- Current required Android matrix: API 35 and API 36 emulators, plus a separate API 37 managed-device gate. API 33/34 are not in the current required matrix.
- Runtime dependency/capability tables are generated from `scripts/capability_registry.json`; run the generator/check rather than editing generated registry sections manually.

## Release and governance blockers

1. **Branch protection:** GitHub reported Alpha `protected=false`; no repository rulesets were returned. This contradicts the intended protected/read-only governance. Owner/admin action is required to configure protection and required checks.
2. **Current CI:** run #49717397318 is in progress; full green is not established.
3. **Production artifact:** no signed production AAB, SHA-256 tied to this commit, AAB-derived APK split report, Play upload or internal-track acceptance was evidenced in this audit.
4. **Firebase/Play:** source integration is not deployed or verified against a live project/Play Console. Do not advertise Plus/Pro as live for sale.
5. **Privacy:** Data Safety worksheet and privacy notice are engineering drafts; no exact-release network capture or final Play declaration was evidenced.
6. **Licensing:** root `LICENSE` contains unresolved owner/legal placeholders. Do not guess legal entity, ownership schedule, jurisdiction or contact details. Third-party/native/model rights require release-specific reconciliation and owner/legal approval.
7. **Signing:** repository-pinned public certificate identity and owner-provided keystore notes are not proof that the current upload keystore matches Play Console or that this commit has produced a valid signed AAB.
8. **Store readiness:** listing, account verification, content rating, target audience, app access, declarations, pre-launch report and rollout remain owner-controlled.

## Stage/PR integration boundary

- PR #41 (Stage 2) merged into Alpha.
- PR #42 (Stage 3) merged into Alpha at this audited head.
- PR #40 (Stage 1), PR #43 (Stage 4) and PR #47 (Stage 6) were closed without merge at the time of the audit.
- PR #44 (Stage 5) and PR #46 (Stage 7) represented merges into other stage branches, not direct merges into Alpha.

Therefore Alpha must not be described as containing all seven stages. Branch-to-branch integration is not Alpha integration. No stage branch was changed or merged during this audit.

## Documentation refresh

The following project documents were refreshed with a current-audit pointer and explicit historical-evidence boundary: README, agents.md, Engineering Status, Audit Issue Register, Deferred Release Work, Google Play Release Master Checklist, the 12/13 December readiness report, the 12 December readiness audit, Licensing Status, Model Registry, Play Store AAB Release, Android Upload Signing Key Record, Firebase Backend Setup, Google Play Billing Implementation, Secret Code Admin Guide, Stage 2 AI Integration, Stage 3 Partly Implemented Completion, upstream ClearCut CI baseline, Play Data Safety worksheet, Privacy Notice, NOTICE and ACKNOWLEDGMENTS.

Historical reports were not rewritten to falsify their original dates or test outcomes. The root LICENSE was intentionally not edited because its unresolved legal fields require owner/legal input.

## Audit limits

This was a GitHub repository tree/source/documentation/configuration and Actions metadata audit. No local build, Gradle test, emulator, physical device, Firebase deployment, Play Console inspection, device network capture, private keystore access, or production AAB validation was performed in this session. Do not interpret source presence, test-file counts, CI setup steps or historical CI results as passing current acceptance.
