# Director X — Audit Issue Register

**Updated:** 13 December 2026  
**Reviewed branch:** `fix/api35-compose-accessibility-2026-12-13-final` (draft PR #28); baseline remains `Alpha` / `ac334ea02c2fea30d426940ae15043c61dba3143`  
**Latest CI evidence:** [Run 48998276140](https://github.com/AssayFlux/Director-X/actions/runs/48998276140); see follow-up ledger below.

This is the durable source-linked queue for audit findings. Issue status is authoritative in GitHub; this file records the latest audited source locations and closure evidence required. Do not close an issue merely because a code change was committed. Require the listed tests/evidence.

| Priority | Issue | Finding | Primary source locations | Required closure evidence |
|---|---:|---|---|---|
| P1 | [#12](https://github.com/AssayFlux/Director-X/issues/12) | Signed AAB ref/secret protection | `.github/workflows/director-x-acceptance.yml:1-15, 300-355`; branch `Alpha` unprotected | Unapproved refs rejected; protected environment approval; secrets unavailable to non-signing steps; required branch checks |
| P1 | [#13](https://github.com/AssayFlux/Director-X/issues/13) | Touch targets clipped below 48dp | `Timeline.kt:491-531`; `TimelineToolbar.kt:58-70`; `TimelineChrome.kt:48-72`; `AppChrome.kt:360-430`; `PreviewPanel.kt:575-582` | API 35/37 accessibility suites pass at RTL, pseudo-locales and 200/300% font scales with clickable semantics bounds >=48dp |
| P1 | [#14](https://github.com/AssayFlux/Director-X/issues/14) | Autosave writer lacks reader byte limit; cloud backup aggregate budget | `ProjectAutoSave.kt:20,400-423,452-459`; `PrivacyDashboard.kt:108`; `backup_rules.xml:5-17`; `data_extraction_rules.xml:4-15` | Boundary tests max-1/max/max+1; last valid recovery preserved; aggregate backup budget and restore test |
| P1 | [#18](https://github.com/AssayFlux/Director-X/issues/18) | Actual release AAB not checked for 16 KB alignment/installability | `.github/workflows/director-x-acceptance.yml:239-260,337-355`; `app/build.gradle.kts:80-95` | `bundletool validate`, AAB alignment, all APK splits ELF/ZIP alignment and 16 KB device install test |
| P1 | [#19](https://github.com/AssayFlux/Director-X/issues/19) | Upstream FFmpeg build provenance not independently authenticated | `native-lock.json:1-30`; `verify_ffmpeg_promotion_provenance.py:16-44`; workflow lines 77-90 | Verify upstream run, workflow identity, head SHA, artifact digest and signed attestation |
| P2 | [#15](https://github.com/AssayFlux/Director-X/issues/15) | Synchronous export cancellation may block main thread | `VideoEngine.kt:3045-3068`; `ExportService.kt:53-91,350-380` | Delayed transformer shutdown test proves main-thread cancellation stays responsive and output ownership remains safe |
| P2 | [#16](https://github.com/AssayFlux/Director-X/issues/16) | Keyframe panel open/close timeouts | `QaTimelineGestureTest.kt:179-255`; `KeyframeCurveEditor.kt` close action | API 35/37 repeated open, drag, close and one-undo-entry tests pass |
| P2 | [#17](https://github.com/AssayFlux/Director-X/issues/17) | API 35 trim undo-history and import/relaunch timeouts | `QaTimelineGestureTest.kt:113`; `QaEditorHarness.kt:158-205`; `QaTimelineInstrumentationTest.kt:104,259-265` | Repeated API 35/37 tests verify trim, undo, import, relaunch and persistence |
| P2 | [#20](https://github.com/AssayFlux/Director-X/issues/20) | Pending incoming shares lost across Activity recreation | `MainActivity.kt:39-44,95-111,326-327,503-507` | Process-death tests across receive/queue/copy/commit create exactly one project and never silently drop a valid share |
| P2 | [#22](https://github.com/AssayFlux/Director-X/issues/22) | AAB per-device download size not measured; APK size-limit comment is stale | `scripts/check_apk_size.py:24-48`; `scripts/verify_release_artifacts.py:147-167`; workflow `:70-75,337-355` | Exact AAB has bundletool per-device size report; 500 MB base module / 4 GB install-time limits and 200 MB warning are distinguished from internal budget |
| P2 | [#24](https://github.com/AssayFlux/Director-X/issues/24) | API 37 clean runner cannot resolve Compose compiler plugin marker | `settings.gradle.kts:1-16`; `gradle/libs.versions.toml` Kotlin 2.4.10 | Empty-cache API 37 job resolves plugin, executes full managed-device suite and produces JUnit results |
| P2 | [#25](https://github.com/AssayFlux/Director-X/issues/25) | Trim rebuild hits Media3 player-release timeout on API 35 | `ClipEditingDelegate.kt:endTrim`; `EditorViewModel.kt:rebuildPlayerTimeline`; `VideoEngine.kt:prepareTimeline` | API 35/37 repeated trim tests and physical-device reproduction show no main-thread stall, release timeout or preview corruption |
| P2 | [#27](https://github.com/AssayFlux/Director-X/issues/27) | API 37 goldfish H.264 decoder fails on ImageReader preview test surface | `PreviewCompositionPlayerTest.kt:trimmedAndExtendedCompositionsDecodeTheirBoundaryFrames` | Trimmed and extended boundary frames decode through SurfaceTexture/PixelCopy on API 37; decoder errors remain asserted |

Thirteen engineering findings are tracked in GitHub issues #12–#20, #22, #24, #25 and #27.

## CI failure ledger

Run [48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987):
- API 35: 57 tests, 6 failures — 3 accessibility smoke tests, trim undo-history timeout, keyframe open timeout, import/edit/relaunch timeout.
- API 37: 63 results — 52 passed, 10 failed, 1 known-assumption. Failures: 3 smoke/accessibility tests, 6 large-text layout cases, 1 keyframe close timeout.
- JVM, CodeQL Java/Kotlin, CodeQL Python, QA APK build/native alignment, repository policy and native advisory checks passed.
- Signed AAB job was skipped; there is no AAB artifact/checksum from this run.

## Release-owner gates not represented as source bugs

These remain publication blockers and must be tracked in the release checklist:
- Confirm Play Console account identity, app listing, version-code history, app-signing/upload certificates and internal testing requirements.
- Publish and verify the privacy policy; complete Data Safety and app-content declarations from exact-release network capture and merged manifest.
- Complete legal owner/licensor identity and placeholders in root LICENSE; verify LGPL source-offer and model/asset rights.
- Decide whether first release is free-only or includes paid tiers; complete Play Billing/entitlement verification if paid.
- Obtain exact signed release AAB, its SHA-256, signer fingerprint, version values and immutable source SHA. Preserve the owner-supplied AAB checksum/procedure; never substitute the FFmpeg AAR checksum.

## Closure discipline

For each issue, record the fix commit, tests run on the same candidate SHA, device/API/font/locale conditions, artifact and relevant logs. Keep failures visible until acceptance evidence exists. Do not suppress accessibility checks, delete tests, lower thresholds or classify application failures as infrastructure-only without evidence.


## Follow-up CI ledger — 13 December 2026

**Candidate code SHA at this follow-up:** `e36da3e94f8e7a2a8b6a5542549370060efbc1e7` (PR #26; draft, not merged).  
**Evidence:** [PR acceptance run 48998276140](https://github.com/AssayFlux/Director-X/actions/runs/48998276140).

- **JVM unit tests: PASS.** The complete JVM suite passed, including the tracked-Markdown allowlist test that originally failed.
- **QA APK build/native alignment: PASS.**
- **Repository, supply-chain, dependency advisory, lint and release-policy checks: PASS.**
- **Java/Kotlin and Python CodeQL: PASS.**
- **API 35 instrumentation: FAIL — 57 tests, 6 failures.** Three smoke/accessibility tests failed; the trim-edge test timed out while closing undo history; the keyframe test did not render the curve canvas even after 30 seconds; and the import/edit test reached the editor but did not expose the Trim tool action within its 10-second action wait. The Add Media semantic target measured 62dp in the captured output, but the complete accessibility gate remains failed.
- **API 37 managed-device acceptance: BLOCKED BEFORE TEST EXECUTION.** The clean runner could not resolve the Kotlin Compose plugin marker for version 2.4.10. No API 37 JUnit results were produced by this run; it is not a runtime test pass or runtime regression. Issue [#24](https://github.com/AssayFlux/Director-X/issues/24) records the clean-runner dependency-resolution failure.
- **Signed AAB: SKIPPED.** This run produced no signed Play AAB and provides no release-signing evidence.

### Changes added after this run

PR #28 now also removes the obscured editor background from the accessibility tree while a modal editor sheet is open. This directly addresses the clipped timeline controls reported while Export is displayed: a partially covered background control must not remain an actionable accessibility node. The PR also maps the Compose compiler plugin ID directly to its published Maven Central implementation artifact to avoid dependence on a prewarmed plugin-marker cache. Neither change is verified until a new clean CI run passes.

### Corrected failure interpretation

The import/edit test's recorded timeout is on the Trim tool action after entering the editor, not on the initial editor-screen wait. The trim-edge log also records a Media3 `ExoTimeoutException` during player release/recomposition; this is tracked separately in [#25](https://github.com/AssayFlux/Director-X/issues/25) and must be investigated alongside the undo-panel state. Do not treat longer test timeouts as a fix for either issue.

### Current acceptance decision

**NO-GO remains in force.** Keep PR #28 in draft. Do not merge until API 35 accessibility and interaction tests pass, API 37 runs its full suite on a clean dependency cache, and all release-owner gates in the checklist have evidence.


### Additional large-text preview clipping lead — 13 December 2026

The previous API 37 run 48985898987 logs show the preview transport controls (loop, previous frame, play/next) measured at 39dp at 300% phone scale and as low as 10dp at 200% desktop scale. Those controls request `TouchTarget.minimum` (48dp). The actual parent sizing defect was in `editorPreviewModifier`: scrollable mode applied `.height(scrollableHeight)` and then `.heightIn(min = previewMinHeight)`, creating conflicting constraints whenever the measured minimum exceeded the fixed slot. PR #28 now uses `height(maxOf(scrollableHeight, previewMinHeight))` and adds a Robolectric contract test for a 460dp minimum over a 380dp scroll slot. This remediation was committed after run 49043584235 started; it is not covered by that run and requires a fresh API 35/API 37 run.


### API 37 video decoder test-surface failure — 13 December 2026

The prior API 37 run 48985898987 failed `PreviewCompositionPlayerTest.trimmedAndExtendedCompositionsDecodeTheirBoundaryFrames` because the `c2.goldfish.h264.decoder` entered an error state while outputting to `ImageReader` (`queueInputBuffer() failed as MediaCodec already in error`). The sibling composition test uses `SurfaceTexture` + `PixelCopy`. PR #28 switches the boundary-frame test to that surface path while preserving both decode and color assertions. Tracked in [#27](https://github.com/AssayFlux/Director-X/issues/27); it is not considered fixed until a fresh API 37 suite passes.


## Follow-up CI ledger — run 49043584235 (13 December 2026)

This run tested an earlier PR #26 candidate before the final sizing/decoder/test-import changes now in PR #28.

- JVM suite: PASS.
- QA APK build/native alignment: PASS.
- Repository/supply-chain/lint/release-policy checks: PASS.
- CodeQL Java/Kotlin and Python: PASS.
- API 35 and API 37 instrumentation: both stopped during `compileQaAndroidTestKotlin` because `QaTimelineInstrumentationTest.kt` was missing the `performScrollToNode` import. **No device test cases executed and no accessibility/runtime result can be inferred from this run.** The import is corrected in PR #28.
- API 37 clean-runner Compose plugin resolution: PASS; the managed-device QA command started after direct plugin implementation resolution, then compilation stopped before JUnit execution.
- Signed Play AAB: SKIPPED.

The final PR #28 candidate additionally fixes the scrollable preview height/minimum conflict (including a 460dp-vs-380dp regression test) and changes the API 37 video boundary test output from ImageReader to SurfaceTexture + PixelCopy. Fresh API 35/API 37 runs are required for those changes.


### Export preset chip touch-target correction — 13 December 2026

The prior API 37 `projectEditorExportAndSettingsSurfacesOpen` log found two 30dp targets in the Export quick-preset row. The Material3 `FilterChip` controls retained 30dp clickable semantics despite a `heightIn(min = 48.dp)` outer modifier. PR #28 replaces these with a `Surface` whose clickable semantics node is constrained to at least 48dp, preserving selected state and preset actions. This was added after run 49044445298 started and requires a new API 37 accessibility run.

### API 35/API 37 touch target and tool navigation correction — 13 December 2026

PR #31 fixes the clickable semantics modifier order in `BottomTabBarItem`: the 48dp minimum dimensions now precede `selectable`, so the semantics node itself receives the full hit region. The Add Media primary button also moves its required size constraints before its content-description semantics. The 48dp acceptance threshold is unchanged.

The API 35 Trim and Keyframes navigation timeouts were traced to `PreviewFirstEditorLayoutPolicy`: a selected clip with the Trim tool set was sufficient to lock the bottom tool rail even when no gesture or preview-critical panel was active. The rail now remains available until an actual gesture or panel/effect requires it to lock. A policy regression test covers this state.

PR #31 also fixes API 37 JUnit discovery to search both Gradle managed-device output and report trees, clears stale XML before each run, and tests both output locations. API 37 run #13 was separately canceled by a hosted-runner shutdown before test execution; that cancellation is not counted as a test result. All source changes remain pending fresh device acceptance.

### Fresh API 35/API 37 evidence and consolidated candidate — 13 December 2026

Release Acceptance run [49068879751](https://github.com/AssayFlux/Director-X/actions/runs/49068879751) executed both device suites. JVM and QA APK/native alignment passed. API 35 failed 6 of 57 tests; API 37 failed 10 of 63, with one separate known emulator assumption. The failure set is not the same as the prior run:

- API 35: three smoke/accessibility failures; trim test timed out waiting for undo-history panel close; keyframe test timed out waiting for the More action list; import/edit test timed out waiting for the Trim action.
- API 37: three smoke/accessibility failures; all six 200%/300% large-text viewport tests failed; batch export produced both outputs but only one history row was present.
- API 37 preview boundary-frame log: goldfish H.264 decoder fails at codec-configuration queueing (queueCSDInputBuffer, error 14). Keep this as a managed-emulator assumption pending physical-device verification; do not weaken the preview assertion.
- Repository-quality job: hosted runner could not resolve the Kotlin Compose compiler Gradle plugin artifact 2.4.10. The version is published; this run does not establish a source compilation failure.

PR #37 consolidates the corrective candidate: serialized export-history persistence, scrollable compact editor content, off-screen action semantics gating, and QA scroll-to interactions. These are candidate fixes only; the issue register remains open until API 35, API 37 and JVM acceptance complete successfully.

PR #37 verification note: the first PR-open workflows ran against the earlier head 1478a0620625c67a7c45657928ad0228887fef24 and stopped at QA test compilation because three new performScrollTo calls lacked imports. Those imports are now present on the current candidate head 5303f12dd8ddd41928193a2af3f883c4f494bf2c. The old run is not runtime-test evidence for the final candidate; a fresh run against the current head is required. The export batch wait now joins a chained history-write job before advancing to the next item; QA can scroll lazy tool tabs to the requested tag before tapping.
