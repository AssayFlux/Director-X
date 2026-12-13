# Android API 35 and API 37 acceptance

This repository has independent GitHub Actions workflows for the two Android acceptance targets:

- **API 35:** `.github/workflows/android-api35.yml` runs `:app:connectedQaAndroidTest` on a Google APIs API 35 emulator.
- **API 37:** `.github/workflows/android-api37.yml` runs `scripts/run_api37_qa.py` against the API 37 managed device and retains the JUnit XML, logcat, and classifier reports.

Both workflows run on pull requests targeting `Alpha`, pushes to `Alpha`, and manual dispatch. Their concurrency groups are separate, so one API run does not cancel the other.

## Failure analysis from acceptance run 79

Source commit: `f8d6184a5aa3615f34151b5b410dd3d88148d0ae`.

### API 35

The test APK compiled and the emulator executed the suite. The connected test task failed with these six regressions:

- Three `DirectorXSmokeTest` checks reported timeline toolbar targets only 22dp high (zoom controls and Split).
- `QaTimelineGestureTest.draggingAKeyframeHandleMovesItAndRecordsOneUndoEntry` timed out waiting for the keyframe panel.
- `QaTimelineGestureTest.draggingATrimEdgeTrimsTheClipAndRecordsOneUndoEntry` timed out waiting for undo history.
- `QaTimelineInstrumentationTest.importEditUndoRedoAndRelaunchStayInsideQaStorage` timed out waiting for the expected post-import UI.

### API 37

The managed-device suite executed 63 tests: 52 passed, 11 regressed, and one preview boundary-frame issue was classified as an emulator assumption. Regressions included:

- Smoke and large-text layout checks reported undersized touch targets; observed widths included 42dp.
- The project/editor smoke test found clickable semantic nodes with zero-sized bounds.
- The keyframe gesture timed out while closing its panel.
- A preview fixture failed to decode its requested boundary frame on the managed goldfish player.

The emulator's H.264 codec warnings are recorded separately from app/UI regressions. They must not be used to waive accessibility or interaction failures.

## Acceptance rule

A green result requires the complete expected test manifest to execute, no unclassified failures, and successful API 35 and API 37 workflows. Emulator-only codec assumptions remain explicitly reported and do not convert app regressions into passes. Device-only tests marked `@RequiresDevice` still require physical-device coverage.

## Follow-up corrections

The next acceptance patch addresses three concrete causes from the failed reports:

- The bottom tool-tab `selectable` modifier previously preceded its minimum width/height modifiers. Compose could therefore expose the intrinsic icon/label bounds (about 22dp) as the clickable node even when the visible tab was larger. The tab now establishes its 48dp-minimum dimensions before adding selectable semantics.
- A selected clip with the default Trim tool was treated as a reason to lock the entire bottom tool rail. This hid the Edit/More action list on compact single-pane phones, blocking Trim and Keyframes. The rail now locks only during an active timeline gesture or while a preview-critical panel/effect is open; normal selected-tool navigation remains available.
- The API 37 classifier previously searched only the managed-device output tree. The runner now searches both Gradle's managed-device output and report trees, removes stale results from both locations before execution, and still fails closed when the current run has no JUnit XML.

The primary Add Media button also applies its minimum size before its accessibility semantics node, addressing the 47dp API 35 report. All accessibility checks remain enabled with the 48dp threshold.

### Follow-up run 83 observation

The API 37 managed-device run triggered from the JVM-audit correction did not produce a test result: the hosted runner received a shutdown signal immediately after starting the managed-device Gradle task. That run is classified as an infrastructure cancellation, not as a passing test run or an application regression. A separate earlier run did reach the result classifier and exposed the JUnit-location mismatch; the new dual-location search specifically addresses that independent failure mode.

### Candidate verification

PR #31 contains the touch-target modifier-order fix, the compact tool-rail availability fix, the API 37 JUnit path fix and focused regression tests. Run #87 is the fresh combined acceptance run for that candidate. Its final JVM/API 35/API 37 results are still required before closing the issues.

### CI follow-up from run 87

Run 87's first JVM attempt found one additional tracked-doc audit failure: `ANDROID_API_ACCEPTANCE.md` was not yet in the approved public Markdown list. The document has now been added to that list; the audit itself remains intact. The Android API 35 dedicated workflow also lacked the KVM initialization used by the main workflow, and the earlier dedicated attempt timed out before emulator boot. PR #31 now enables KVM, verifies `/dev/kvm`, wipes stale AVD state, and allows a 900-second boot window.

The run 87 lint job failed before analysis because Maven Central returned HTTP 429 while resolving `org.apache.groovy:groovy:4.0.29`; this is a dependency-host rate-limit failure, not a lint finding. A retry is required. Run 87's device jobs are still executing; their final results are not yet known.

## Fresh acceptance evidence — 13 December 2026

Release Acceptance run [49068879751](https://github.com/AssayFlux/Director-X/actions/runs/49068879751) reached both device suites. This replaces earlier statements that API 37 had not executed:

- **JVM:** PASS.
- **QA APK build/native alignment:** PASS.
- **API 35:** FAIL — 57 tests, 6 failures. Three smoke/accessibility failures plus trim/undo-history close, keyframe action-list open, and import/edit Trim-action timeouts. The pseudo-locale report still measures timeline toolbar hit regions at 22dp high.
- **API 37:** FAIL — 63 results, 10 failed and 1 known emulator assumption. Three smoke/accessibility failures, six large-text viewport failures, and one batch-export history failure. The reports show 42dp-wide targets and zero-bounds clickable tool tabs/actions. The batch test completed both outputs but found one history row instead of two.
- **Preview boundary-frame decoder:** known API 37 managed-emulator assumption, not a pass. Device log shows c2.goldfish.h264.decoder fails while queuing codec configuration (queueCSDInputBuffer error 14).
- **Repository/supply-chain/lint job:** failed resolving the published Kotlin Compose compiler plugin artifact 2.4.10 on the hosted runner. This is dependency resolution, not a Kotlin source diagnostic.
- **Signed AAB:** skipped.

PR #37 is the consolidated candidate for these failures. It serializes export-history writes, makes compact editor content scroll rather than compressing controls, removes off-screen OnClick semantics until actions are fully visible, and scrolls QA gesture targets into view. It has not yet passed device acceptance. Do not close the API 35/API 37 findings until the consolidated candidate has fresh passing evidence.

PR #37 verification note: the first PR-open workflows ran against the earlier head 1478a0620625c67a7c45657928ad0228887fef24 and stopped at QA test compilation because three new performScrollTo calls lacked imports. Those imports are now present on the current candidate head 5303f12dd8ddd41928193a2af3f883c4f494bf2c. The old run is not runtime-test evidence for the final candidate; a fresh run against the current head is required. The export batch wait now joins a chained history-write job before advancing to the next item; QA can scroll lazy tool tabs to the requested tag before tapping.
