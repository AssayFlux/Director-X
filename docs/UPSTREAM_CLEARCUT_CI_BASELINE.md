> **Current status — 16 Dec 2026:** This is historical upstream/provenance context. Verify the exact native artifact, upstream workflow run, attestation, source revision, checksums and LGPL offer for the release candidate; local CI self-tests are not independent upstream provenance. See [current repository audit](REPOSITORY_AUDIT_2026-12-16.md).

# ClearCut upstream comparison and Director X CI policy

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Historical comparison date:** 11 December 2026
**Current status check:** 12 December 2026  
**Director X Alpha at previous comparison:** `38cf7530dbbb19e6368a51465d0a00a0db25441a`  
**ClearCut master:** `b9e6430daba1fb781dc7bb9a1c532a78b63228dd`

## Evidence boundary

The latest available ClearCut CI run previously examined was run #44639993931. It checked out `4f494c5806421f6181d2a561961be20ee7c98254` (tag `v3.74.108`, 25 June 2026), not the current ClearCut master SHA above. Its failures therefore do not establish that current ClearCut master has the same failures as Director X.

That older ClearCut run failed unit-test setup during Gradle dependency verification for JUnit BOM 5.9.2/5.9.3 and kotlinx-coroutines BOM 1.8.0, before test assertions. Its instrumentation smoke job failed because the emulator did not boot. This is not test-by-test parity evidence.

## Latest Director X CI evidence

The comparison below is a historical snapshot for the SHA named in this document, not the current Alpha head. Current Alpha is `ac334ea02c2fea30d426940ae15043c61dba3143`; the timeline toolbar imports were corrected after the historical compile failure. Current verification is [acceptance run 48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987) and is tracked in [Engineering Status](ENGINEERING_STATUS.md).

At Alpha commit `38cf7530`:
- Code quality run [48783290377](https://github.com/AssayFlux/Director-X/actions/runs/48783290377): Python CodeQL passed; Java/Kotlin CodeQL failed because QA compilation failed.
- Android full verification [48783290434](https://github.com/AssayFlux/Director-X/actions/runs/48783290434): failed/incomplete. JVM, API 35 instrumentation and API 37 managed-device jobs were skipped because they are conditioned on manual workflow dispatch.
- Release AAB run [48783288080](https://github.com/AssayFlux/Director-X/actions/runs/48783288080): failed; detailed job logs were not available in this audit response.

The Java/Kotlin compile errors observed in the CodeQL log:
- `TimelineToolbar.kt:96`: unresolved `Icons.Default.SelectAll`.
- `TimelineToolbar.kt:110`: unresolved `Icons.AutoMirrored.Filled.VolumeOff`.

These were Director X compile blockers at the historical `38cf7530` snapshot. They were corrected before the current Alpha head; QA compilation passed in run 48985898987. They are not shown to be inherited from ClearCut.

## CI policy correction required

Historical workflow state: the following acceptance jobs were manual-only:
- JVM unit tests;
- API 35 Android instrumentation and Room migration tests;
- API 37 managed-device acceptance and macrobenchmark.

On 11 Dec 2026 the product owner explicitly authorized restoring all three suites. Commit `a460dc26` removed their manual-dispatch-only conditions. They now execute on normal Alpha pushes and Alpha pull requests. This historical baseline is not a current status report; use the latest Actions run for results. Do not mark skipped jobs as passed or waive Director X-specific assertions merely because a different ClearCut workflow failed for a different reason.

## Source comparison notes

Previous normalized source comparison found the following files identical after package/branding normalization:
- `GlobalTransitionEffect.kt`
- `NoiseReductionEngine.kt`
- `EditorProjectTransferCoordinator.kt`
- `ProjectPersistenceCoordinator.kt`

Previous comparison found Director X modifications in:
- `AudioMixerDelegate.kt`
- `AiToolsDelegate.kt`

The audio effect add/remove/parameter mutation paths were observed in both current repositories without a preview refresh immediately after mutation. Treat this as inherited shared behavior pending a dedicated fix and regression test; it is not a reason to leave a user-visible defect unfixed.

The fade-to-white transition issue was previously observed in the shared `GlobalTransitionEffect.kt) implementation. Reconfirm behavior with preview/export tests before claiming it fixed.

## Comparison rules

1. Compare current source SHAs, not branch names alone.
2. Normalize package and branding changes before declaring source equivalence.
3. Separate inherited defects, Director X-specific regressions and CI infrastructure failures.
4. A ClearCut failure before test execution does not prove the same tests fail in Director X.
5. Keep a failing Director X test unless there is evidence the test is invalid; document justified exclusions with owner approval.
6. Require complete Director X acceptance independently of upstream CI status.

See [Engineering Status](ENGINEERING_STATUS.md) and [Google Play Release Master Checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md).
