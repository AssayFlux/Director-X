# Product, features and user workflows

**Product:** Director X for Android  
**Project phase:** Alpha  
**Product owner/brand supplied to the project:** AssayFlux™

## 1. Product purpose

Director X is a mobile video editor for building and refining editable video projects. The application combines media organisation, a multitrack timeline, composition preview, visual/audio controls and export workflows. SABNAM adds constrained AI assistance to an existing editing project; it is not a text-to-video generator.

## 2. Core user journey

1. Create or open a project.
2. Import media from Android-supported sources.
3. Organise assets and resolve missing or moved source files.
4. Place and arrange clips, audio and overlays on the timeline.
5. Preview the composition using project-aware geometry.
6. Refine timing, transforms, effects, keyframes, colour and sound.
7. Save and recover the editable project.
8. Review export settings and explicitly start export.
9. Validate the resulting output before sharing it.

The saved project document, not a flattened preview or exported file, is the editable source of truth.

## 3. Feature areas present in the codebase

These are source-level capability areas. Their presence does not mean every control, codec, device or asset combination is fully accepted.

| Area | Scope |
|---|---|
| Projects | Project creation, persistence and project-level state |
| Timeline | Multitrack arrangement, clip operations, timeline navigation and interchange foundations |
| Preview | Media3-backed composition preview and project-aware aspect-ratio handling |
| Media Manager | Asset discovery, recursive clip references, missing-source detection, relinking, filters and metadata/annotation foundations |
| Visual editing | Transform/effect, overlay, keyframe and colour-related controls |
| Audio | Mixer, audio effects, denoise and mastering foundations |
| AI tools | SABNAM workflow, local analysis workers and model-gated specialist capabilities |
| Export | Export configuration, processing paths and output verification foundations |
| Settings | Application preferences, membership/billing surfaces and open-source notices |

## 4. Editing invariants

- Manual actions and AI actions must update the same canonical project model.
- Every committed edit must be revision-safe and participate in undo/redo where applicable.
- Preview must represent the current project state; stale asynchronous results must not overwrite newer state.
- Preview fitting must preserve aspect ratio, centre the image and avoid unintended crop/stretch.
- Timeline resizing must update the actual preview surface, not merely its surrounding panel.
- Export is an explicit user action. No AI operation may silently start export.
- Missing media must be visible and recoverable; do not silently substitute unrelated files.
- Unsupported interchange semantics must be reported, not silently discarded.

## 5. Important feature gaps and acceptance work

The Alpha roadmap remains in [ALPHA_UPGRADATION_PLAN.md](ALPHA_UPGRADATION_PLAN.md). The following are product-level areas that require staged engineering and validation, not claims that they are all absent:

- Scalable multicamera angle management and synchronized switching.
- More complete adjustment layers, nested sequences, compositing and masking.
- Expanded keyframe interpolation and motion controls.
- Proxy generation, relinking reliability and project consolidation.
- Caption/transcript editing, visual search and batch operations.
- More comprehensive audio automation, EQ, loudness and true-peak validation.
- Better interchange fidelity reports and round-trip fixtures.
- Device-specific performance, thermal, storage and long-project acceptance.
- Accessible operation at compact widths, landscape, tablets/foldables and large font scales.

## 6. Capability state vocabulary

Use distinct states in UI, logs and documentation:

1. Catalogued.
2. Payload present.
3. Integrity verified.
4. Licence/provenance reviewed.
5. Runtime available.
6. Inference/operation tested.
7. Device and quality accepted.
8. Enabled for the intended release channel.

Never collapse these into a single “supported” boolean when the underlying evidence differs.
