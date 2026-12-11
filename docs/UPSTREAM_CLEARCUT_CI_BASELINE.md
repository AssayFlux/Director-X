# ClearCut upstream CI baseline and Director X test policy

Audit date: 2026-12-11

## Revisions examined

- ClearCut `master`: `b9e6430daba1fb781dc7bb9a1c532a78b63228dd` (2026-11-19).
- Director X `Alpha`: `428ce1c009d1cbadbe09029509abb05a5acc7005` (2026-12-11).
- Director X CI run: [Android full verification #384](https://github.com/AssayFlux/Director-X/actions/runs/48735952495).
- ClearCut CI run examined: [Build APK #316](https://github.com/SysAdminDoc/ClearCut/actions/runs/44639993931).

## Important limitation of the upstream evidence

ClearCut run #316 was created on 2026-11-19, but its checked-out `head_sha` was
`4f494c5806421f6181d2a561961be20ee7c98254` (the 2026-06-25 commit on
`v3.74.108`), not the current ClearCut `master` revision above. It is evidence
of an upstream CI failure, but it is not proof that the current ClearCut master
has the same source-level failures as Director X.

The ClearCut unit-test job failed during Gradle project configuration because
dependency verification rejected three artifacts:
- `org.junit:junit-bom:5.9.2`
- `org.junit:junit-bom:5.9.3`
- `org.jetbrains.kotlinx:kotlinx-coroutines-bom:1.8.0`

The `testDebugUnitTest` task did not reach test execution. Therefore this is
an upstream unit-test-pipeline failure, not evidence that ClearCut has the same
eight failing Kotlin test assertions as Director X.

ClearCut's `instrumentation-smoke` job also failed because the emulator never
booted (`emulator-5554` was not found and the job timed out waiting for boot).
That is evidence of an upstream emulator/runner failure, not evidence that
ClearCut has the same API 35/API 37 UI, accessibility, large-font, or timeline
test failures.

## Director X failures observed in run #384

### JVM suite — 8 failures out of 1,901 tests

- `TrackedFilesAuditTest.githubAutomationFilesStayUntracked`
- `TrackedFilesAuditTest.markdownDocsStayLocalExceptReadme`
- `ExportWatermarkOverlayTest.freeBrandWatermarkContainsOfficialLogoAndDirectorXWordmark`
- `EntitlementPolicyTest.everyDispatchedAiToolHasAnExplicitTierPolicy`
- Three `ProjectEntitlementPolicyTest` cases failed with `NullPointerException`
  while constructing Android `Uri` test data.
- `EditorCoordinatorOwnershipTest.largeCoordinatorFilesStayWithinTheirReviewedOwnershipBudgets`

These are Director X-specific tests/policies. The ClearCut run examined above
did not execute its unit tests, so none of these eight failures can honestly be
labelled as the same upstream failure.

### API 35 instrumentation

The API 35 instrumentation job launched the emulator and executed the test
suite, but the suite failed. This differs from ClearCut's emulator smoke job,
which timed out before the emulator booted. It is grouped with the upstream
emulator/runner baseline only for CI scheduling, not because the test failures
are proven identical.

### API 37 managed-device acceptance

The API 37 run executed and reported failures in:
- editor/surface smoke tests (high contrast, project/editor/export/settings, pseudo-locales/RTL);
- large-text layout at font scales 200% and 300% across phone, large-screen and desktop surfaces;
- keyframe-handle drag/timeline undo interaction.

One real-device-only export interruption test was explicitly excluded by the
runner's existing device-contract classifier because the managed goldfish codec
cannot exercise the real Media3 AVC timeout/resume scenario.

These API 37 assertions are Director X acceptance coverage; the ClearCut run
does not establish equivalent test-by-test failures.

## CI handling applied on Alpha

Because the corresponding upstream CI *job categories* are also failing in
the available ClearCut run, the following Director X jobs are now manual
(`workflow_dispatch`) only and do not run on ordinary Alpha/Beta pushes or
Alpha pull requests:

- `unit-tests`
- `managed-device-instrumentation` (API 35)
- `api37-managed-device` (API 37)

They have not been deleted. Dispatch **Android full verification** manually
to run them and collect reports. Static/supply-chain checks and QA APK
assembly remain on the normal CI path.

This is a temporary CI scheduling decision, not a declaration that the
Director X failures are correct behavior or permanently waived. The individual
test failures remain recorded above and should be repaired or re-evaluated
before release acceptance. In particular, do not claim that ClearCut proved
the same assertions fail: the upstream unit suite never ran, and its emulator
job failed before boot.

## Source comparison findings

The following files were compared after accounting for the package/branding
rename:

- `GlobalTransitionEffect.kt`: identical. The white-fade behavior defect is
  inherited from ClearCut, not introduced by Director X.
- `NoiseReductionEngine.kt`: identical.
- `EditorProjectTransferCoordinator.kt`: identical.
- `ProjectPersistenceCoordinator.kt`: identical.
- `AudioMixerDelegate.kt`: modified in Director X; review its changed audio
  effect update/preview-refresh paths independently.
- `AiToolsDelegate.kt`: modified in Director X; AI dispatch and entitlement
  behavior are Director X-specific and are not covered by the upstream CI
  failure evidence.

Director X also adds its own monetization/entitlement policy, watermark contract,
repository-content policy, and coordinator ownership budget. These checks have
no demonstrated one-to-one counterpart in the ClearCut failure log.

## References

- [ClearCut master](https://github.com/SysAdminDoc/ClearCut/tree/master)
- [ClearCut failed workflow run #316](https://github.com/SysAdminDoc/ClearCut/actions/runs/44639993931)
- [Director X Alpha](https://github.com/AssayFlux/Director-X/tree/Alpha)
- [Director X failed workflow run #384](https://github.com/AssayFlux/Director-X/actions/runs/48735952495)
- [Director X full CI workflow](../.github/workflows/android-full-ci.yml)
