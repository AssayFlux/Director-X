# Director X — Current Project Baseline

**Last audited:** 18 December 2026  
**Integration branch:** `Alpha`  
**Audited source baseline:** `06ed7835a661910e31d79e44b49d433be66dc2fe`  
**Current documentation head at refresh:** `c9a6764c7ff0c23e3a0e113e417d74defd16b045`  
**Release status:** **NO-GO**

This is the concise entry point for contributors and project owners. The detailed evidence is in [the 18 December repository audit](REPOSITORY_AUDIT_2026-12-18.md). The audited source SHA is the rollback baseline; subsequent documentation-only commits do not change that source audit boundary.

## What is verified

- Alpha was at the rollback baseline SHA stated above before the documentation-only refresh.
- Production AAB workflow [50034623292](https://github.com/AssayFlux/Director-X/actions/runs/50034623292) completed successfully on that source SHA.
- Full Android verification [50033695730](https://github.com/AssayFlux/Director-X/actions/runs/50033695730) failed overall. Firebase backend checks and QA APK/native alignment passed; JVM, API 35, API 36, API 37 and static/supply-chain gates failed.
- Manual audit [50033856980](https://github.com/AssayFlux/Director-X/actions/runs/50033856980) passed its repository-wide source/hygiene job but failed the QA JVM test portion.
- FFmpeg native promotion remains anchored to [run 50002537752](https://github.com/AssayFlux/Director-X/actions/runs/50002537752). Keep its native artifacts and provenance unchanged during unrelated work.

## Product implementation gaps confirmed on the baseline

1. **Timeline workspace:** individual track-row sizing exists, but the overall timeline workspace vertical resize, lock/persist behavior and adaptive preview reflow are not implemented as a complete feature.
2. **Branding:** the newer requested PNG assets are absent from this baseline; watermark generation still includes the logo mark alongside the wordmark; animated GIF preservation is not established.
3. **CI reliability:** full verification has unresolved JVM, instrumentation and static/supply-chain failures. Diagnose each from the exact job logs; do not guess at root causes.
4. **Audit workflow:** scanner findings are not consistently enforced and the manual audit checks out a branch ref instead of pinning the dispatch SHA.
5. **Native symbols:** a dedicated AAB native-debug-symbol verification gate was not found.

## Work order

Use [the implementation master plan](IMPLEMENTATION_MASTER_PLAN.md) for sequencing and acceptance criteria. Do not mark work complete from source presence alone: require exact-SHA tests and, where relevant, emulator/physical-device evidence.

## Documentation map

- [Repository audit](REPOSITORY_AUDIT_2026-12-18.md) — detailed source/CI findings and limitations.
- [Engineering status](ENGINEERING_STATUS.md) — short current status.
- [Audit issue register](AUDIT_ISSUE_REGISTER.md) — findings and closure evidence.
- [Implementation master plan](IMPLEMENTATION_MASTER_PLAN.md) — ordered engineering tasks.
- [Deferred release work](DEFERRED_RELEASE_WORK.md) — owner/deployment release gates.
- [Documentation index](README.md) — operational, stage and historical records.

## Protected scope

The documentation cleanup must not edit licence texts/status, security or certificate files, signing/key records, or FFmpeg native promotion assets. Historical evidence documents remain intact unless their references and retention requirements have been reviewed explicitly.
