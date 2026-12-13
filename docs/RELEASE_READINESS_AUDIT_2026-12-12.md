# Director X — Release Readiness and Security Audit

**Audit date:** 12 December 2026  
**Repository:** `AssayFlux/Director-X`  
**Branch reviewed:** `Alpha`  
**Source SHA reviewed:** `ac334ea02c2fea30d426940ae15043c61dba3143`  
**CI evidence:** [Acceptance run 48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987)  
**Decision:** **NO-GO — not ready for Google Play publication or production signing.**

This is the current evidence-based audit snapshot. It supersedes earlier 11 December status statements where they conflict. It records confirmed failures, source-level risks, owner-controlled release gates and positive controls. A passing static check or QA APK is not a release approval.

## 1. Executive summary

The source has several strong safeguards: release signing identity is pinned and verified by Gradle; native AAR and POM hashes are locked; model downloads have byte ceilings and active model checksum requirements; project archive extraction has path/size/ratio controls; XML import rejects entity declarations and external DTDs; cleartext networking is disabled; FileProvider and ExportService are not exported.

The current release candidate is nevertheless blocked by:
1. API 35 and API 37 instrumentation failures, including real 48dp accessibility failures.
2. A signed-AAB workflow that exposes signing secrets at job scope and does not require a protected release ref/environment approval.
3. Autosave writer/reader size-limit mismatch and unbounded aggregate cloud-backup size.
4. No release-AAB-specific 16 KB alignment and install/installability evidence.
5. Native FFmpeg build provenance not independently authenticated against the upstream workflow run.
6. No exact AAB per-device download-size report; the local 200 MB APK budget comment is stale relative to current Play AAB limits.
7. Outstanding privacy/Data Safety, legal/licensing, Play Console, version-code, and (if paid features are offered) Billing acceptance.

Ten actionable findings have been filed as GitHub issues #12–#20 and #22. See [Audit issue register](AUDIT_ISSUE_REGISTER.md).

## 2. Source and repository baseline

- Current Alpha SHA: `ac334ea02c2fea30d426940ae15043c61dba3143`.
- Latest commit at audit time: 12 December 2026, 14:31 UTC.
- `Alpha` was reported unprotected in the repository branch listing; the repository rulesets endpoint returned an empty list.
- The repository had zero open issues before this audit. This audit created issues #12–#20.
- The single active workflow is `.github/workflows/director-x-acceptance.yml`. Older documents referring to `.github/workflows/android-release-aab.yml` or `.github/workflows/android-full-ci.yml` are stale and are being corrected.
- This review examines critical release, security, persistence, import, accessibility and CI paths. It is not a claim that every line of every source file has been exhaustively reviewed; remaining modules still require systematic review and device acceptance.

## 3. Latest CI evidence

### 3.1 Run 48985898987

| Job | Result | Interpretation |
|---|---|---|
| JVM unit tests | Passed | JVM suite passed on this SHA. |
| CodeQL Java/Kotlin | Passed | Static security analysis passed. |
| CodeQL Python | Passed | Python static security analysis passed. |
| Repository/source policy checks | Passed | Automated repository policy checks passed. |
| Native supply-chain/advisory checks | Passed | Hash/policy/advisory checks passed; not independent upstream provenance attestation. |
| QA APK build and native alignment | Passed | QA APKs passed the configured alignment checker. |
| Android API 35 instrumentation | Failed | 57 tests, 6 failures. |
| Android API 37 managed-device acceptance | Failed | 63 results: 52 passed, 10 failed, 1 known-assumption. |
| Signed AAB | Skipped | No AAB was built by this run; it is not a signed-release pass. |

### 3.2 API 35 failures

The downloaded JUnit XML contains 57 tests and 6 failures:
- `DirectorXSmokeTest.highContrastPhoneAndDesktopEditorSurfacesRender` — accessibility touch-target failures.
- `DirectorXSmokeTest.projectEditorExportAndSettingsSurfacesOpen` — accessibility touch-target failures.
- `DirectorXSmokeTest.pseudoLocalesRenderExpandedAndRtlExportSurfaces` — 5 touch-target failures: Add Media 47dp and timeline actions at 18dp.
- `QaTimelineGestureTest.draggingATrimEdgeTrimsTheClipAndRecordsOneUndoEntry` — timeout waiting for undo-history state.
- `QaTimelineGestureTest.draggingAKeyframeHandleMovesItAndRecordsOneUndoEntry` — timeout opening the keyframe curve panel.
- `QaTimelineInstrumentationTest.importEditUndoRedoAndRelaunchStayInsideQaStorage` — timeout waiting for the Trim tool action.

The emulator logs include incidental platform/ADB noise, but the XML proves the suite ran and these six tests failed. Do not classify the entire API 35 failure as infrastructure-only.

### 3.3 API 37 failures

The structured report contains 63 results: 52 passed, 10 failed and 1 known-assumption.
- 3 smoke tests failed: high-contrast editor, editor/export/settings surfaces, pseudo-locales/RTL.
- 6 large-text layout cases failed: 200% and 300% font scale across phone, large-screen and desktop viewports.
- 1 keyframe gesture case failed while waiting for the panel to close after a drag.
- The remaining known-assumption result is `PreviewCompositionPlayerTest.trimmedAndExtendedCompositionsDecodeTheirBoundaryFrames`; it is not counted as a pass or an application regression.

The API 37 accessibility failures are actual `TouchTargetSizeCheck` findings. The keyframe failure is a state/interaction timeout.

## 4. Confirmed engineering findings

### 4.1 Accessibility and responsive layout — P1

Measured touch targets:
- API 35 pseudo-locales: 18dp for timeline actions; Add Media 47dp.
- API 37 pseudo-locales: 29dp for timeline actions.
- API 37 at 300% font scale: 39dp for three controls.

Primary paths:
- `app/src/main/java/com/directorx/editor/ui/editor/Timeline.kt:491-531`
- `app/src/main/java/com/directorx/editor/ui/editor/TimelineToolbar.kt:58-70`
- `app/src/main/java/com/directorx/editor/ui/editor/TimelineChrome.kt:48-72`
- `app/src/main/java/com/directorx/editor/ui/theme/AppChrome.kt:360-430`
- `app/src/main/java/com/directorx/editor/ui/editor/PreviewPanel.kt:575-582`

The toolbar declares a 48dp row and 48dp icon targets, but measured clickable semantics bounds are clipped by an ancestor constraint in compact/pseudo-localized/large-font layouts. Fix the parent/scroll/clip constraints and verify the clickable semantics node, not just its decorative surface. Do not lower or suppress the 48dp threshold.

Tracked: [#13](https://github.com/AssayFlux/Director-X/issues/13).

### 4.2 Keyframe panel/gesture state — P2

- API 35 fails waiting for the curve canvas while opening the keyframe panel.
- API 37 moves the keyframe but fails waiting for the panel to close after the drag.
- Test path: `app/src/androidTestQa/java/com/directorx/editor/QaTimelineGestureTest.kt:179-255`.
- UI close action: `app/src/main/java/com/directorx/editor/ui/editor/KeyframeCurveEditor.kt`, wired to `KEYFRAME_EDITOR_CLOSE`.

Inspect panel visibility state, action routing, post-drag interaction and state-flow emission. Do not merely increase test timeouts.

Tracked: [#16](https://github.com/AssayFlux/Director-X/issues/16).

### 4.3 Trim undo and import/relaunch acceptance — P2

- API 35 trim test times out waiting for undo history at `QaTimelineGestureTest.kt:113`.
- API 35 import/edit/undo/relaunch test times out waiting for the Trim action at `QaTimelineInstrumentationTest.kt:104`.
- Harness state/tag waits are in `QaEditorHarness.kt:158-205` and `QaTimelineInstrumentationTest.kt:259-265`.

Determine whether the missing state is a production behavior bug or test synchronization race. Preserve the assertions and use explicit state/idling conditions.

Tracked: [#17](https://github.com/AssayFlux/Director-X/issues/17).

### 4.4 Autosave and Android backup size — P1

- `ProjectAutoSave.kt:20` defines a 25,000,000-byte maximum.
- `ProjectAutoSave.kt:400-423` writes the full contents to a temporary file and promotes it without checking that maximum.
- `ProjectAutoSave.kt:452-459` rejects files larger than that maximum on read.
- `app/src/main/res/xml/backup_rules.xml:5-17` and `data_extraction_rules.xml:4-15` include the Room database, autosave documents and stabilization profiles in cloud backup.
- `app/src/main/java/com/directorx/editor/engine/PrivacyDashboard.kt:108` claims this selection keeps Auto Backup within 25 MB, but the autosave writer has no hard byte guard and the database/profile payload shares the same aggregate quota.

The writer can commit a document that the reader later refuses. Android Auto Backup's 25 MB per-app quota also applies to the aggregate cloud payload, not to each autosave independently. Enforce the write limit before rotating the last valid copy and measure the aggregate backup budget.

Tracked: [#14](https://github.com/AssayFlux/Director-X/issues/14).

### 4.5 Export cancellation blocking — P2

`VideoEngine.cancelExport()` at `app/src/main/java/com/directorx/editor/engine/VideoEngine.kt:3045-3068` synchronizes and invokes `cancelTransformerAndAwaitTermination`. This can block its caller while codec/exporter/muxer shutdown completes. The method is reachable from editor and service cancellation paths.

Move termination waiting off the main thread while preserving the export state fence, output ownership and partial-file ordering.

Tracked: [#15](https://github.com/AssayFlux/Director-X/issues/15).

### 4.6 Incoming share lifecycle recovery — P2

`MainActivity.kt:39-44` holds pending incoming share state in Activity fields. `MainActivity.kt:95-111` processes the launch intent only when `shouldProcessLaunchIntent` permits it; `MainActivity.kt:326-327` and `503-507` skip replay on recreation to avoid duplicate imports. There is no durable pending-import transaction visible in this path.

Persist an idempotent pending-share record before starting work, resume it after process death, and mark it consumed only after import commit.

Tracked: [#20](https://github.com/AssayFlux/Director-X/issues/20).

### 4.7 Signed AAB workflow and credential scope — P1

- Workflow dispatch does not require a reviewed immutable SHA/ref allowlist.
- Signing secrets are set at the release job environment, so they are available to all job steps, including Gradle execution.
- No protected GitHub Environment reviewer gate is declared.
- `Alpha` is unprotected and the repository has no rulesets.

A malicious build script on a manually selected unreviewed ref could access the signing credentials. Restrict release refs, require environment approval, scope secrets to the minimum signing steps and protect the release branch.

Tracked: [#12](https://github.com/AssayFlux/Director-X/issues/12).

### 4.8 Release AAB validation and 16 KB page alignment — P1

The QA APK job assembles QA APKs and runs `scripts/check_16kb_alignment.py` against each APK at `.github/workflows/director-x-acceptance.yml:239-260`. The release job builds the AAB, verifies its signature and calculates SHA-256, but does not run the equivalent checks against the actual release AAB or bundle-derived release APK splits.

The app targets API 37 and includes native code. Android's current guidance requires apps targeting API 35+ with native libraries to support 16 KB page-size devices. Google Play's update restriction for non-compliant apps starts 1 February 2027. Verify the actual signed AAB, all ABI splits, ELF/ZIP alignment and installation on a 16 KB environment.

Tracked: [#18](https://github.com/AssayFlux/Director-X/issues/18).

### 4.9 FFmpeg upstream build provenance — P1

The native lock records upstream run ID `44905134014`, source commits, build head SHA and AAR/POM hashes. `scripts/verify_ffmpeg_promotion_provenance.py:16-44` validates source-file content and local artifact hashes against the lock, but the current CI creates and verifies a manifest using the Director X run ID; it does not independently validate the upstream workflow run or a signed artifact attestation. The upstream Actions run endpoint for the recorded ID currently returned 404 during this audit.

The vendored SHA-256 check is useful and passed; it is not equivalent to authenticated upstream build provenance. Verify upstream workflow identity, head SHA, successful run, artifact digest and attestation.

Tracked: [#19](https://github.com/AssayFlux/Director-X/issues/19).

## 5. Security and permission review

### 5.1 Source manifest permissions

`app/src/main/AndroidManifest.xml:1-35` declares:
- `RECORD_AUDIO` — user-invoked voice recording.
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROCESSING` — long-running media export.
- `FOREGROUND_SERVICE_DATA_SYNC` capped at API 34 — compatibility fallback for API 34.
- `POST_NOTIFICATIONS` — foreground-work notification behavior where required.
- `VIBRATE` — haptics.
- `INTERNET`, `ACCESS_NETWORK_STATE` — model downloads and enabled network functions.
- Optional camera hardware feature and required GLES 3 feature.

No `CAMERA`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `MANAGE_EXTERNAL_STORAGE`, contacts, location, SMS or call-log permission appears in this source manifest. This is a source-manifest review, not a substitute for checking the release merged manifest and Play Console permission declarations.

### 5.2 Components and content import

- `MainActivity` is exported for launcher and explicit content-share/import intent filters; it validates content URI scheme, read grants, metadata, MIME/extension and per-format size ceilings in `IncomingDocumentIntentParser.kt`.
- `ExportService` is not exported.
- `FileProvider` is not exported and grants URI permissions; `file_paths.xml` exposes app-owned paths rather than a broad root.
- FileProvider paths and external-share flows still require adversarial tests with hostile URIs and malformed content.

### 5.3 Network and local data

- `android:usesCleartextTraffic="false"` and `network_security_config.xml` trust system roots and disallow cleartext.
- Model downloads require HTTPS on every redirect, cap redirect count and bytes, use temporary files and enforce SHA-256 for active model paths.
- Normal build flags set update check and local-network streaming to false.
- The optional streaming build type enables local-network streaming and must not be confused with the Play release variant.
- Device network capture is still required to reconcile actual SDK/provider traffic with privacy and Data Safety disclosures.

### 5.4 Import/parser hardening

Positive controls found:
- Project archive limits: 4,096 entries, 5 MB text entries, 4 GB aggregate expanded size, compression-ratio ceiling 200, bounded preview, canonical path traversal checks, staging and cleanup.
- FCPXML parsing rejects internal entity declarations and external DTDs before parsing, disables external entity features where supported, disables XInclude and installs an empty entity resolver.
- Incoming document parsers apply format-specific size ceilings.
- Active model engines set `checksumRequired = true` and use pinned SHA-256 values.

Continue adversarial fuzzing for archive metadata inconsistencies, nested media parser formats, URI providers, oversized content streams, malformed project JSON and cancellation during extraction.

### 5.5 Privacy and diagnostic controls

Positive controls: `MediaPipeUsageGate.kt` keeps segmentation/face-detector construction fail-closed until versioned explicit consent is persisted; revocation closes registered live Tasks instances and blocks recreation. The disclosure names Google Play Services DataTransport metrics while stating that input frames/pixels remain on device. `DiagnosticExportEngine.kt` is user-initiated, writes a local ZIP and explicitly does not phone home or upload; it redacts PII/URI patterns and excludes project JSON, captions, transcripts and media paths by default. Raw encoder error text requires explicit Settings consent. Verify these behaviors with exact-release network capture and consent/revocation tests.

### 5.6 Foreground service requirements

The manifest and service use `mediaProcessing` on API 35+ and the API 34 `dataSync` fallback. `ExportService` implements both timeout callbacks and fails/terminates active export on timeout. Android limits `mediaProcessing` services to six hours in a 24-hour period for apps targeting API 35+. Test timeout, restart, partial preservation, repeated exports and cancellation on physical devices.

## 6. Android and Google Play configuration

- `app/build.gradle.kts:80-95`: application ID `com.directorx.editor`, minSdk 26, targetSdk 37, versionCode 1, versionName `v0.1.0`.
- Google Play's current mobile submission requirement from 31 August 2026 is API 36 or higher for new apps and updates; targetSdk 37 exceeds that minimum. Confirm the exact current Play Console requirement at submission time.
- Version code 1 must be checked against every existing Play track; Play Console history is owner-controlled and not visible in this repository.
- Release build enables R8 minification and resource shrinking. QA variant inherits debug; QA green status does not prove the minified release variant works.
- ABI splits for APK builds include armeabi-v7a, arm64-v8a, x86 and x86_64; AAB bundle behavior and delivered splits need exact artifact inspection.
- Actual release merged manifest, release variant instrumentation, Play pre-launch report, install/upgrade, crash/ANR, thermal/memory and supported device matrix remain outstanding.

### 6.1 App bundle download-size verification — P2

`scripts/check_apk_size.py:24-48` enforces a 200 MB per-device APK ceiling and describes it as a Google Play hard refusal threshold. Current Play App Bundle guidance instead sets a 500 MB base-module limit and a 4 GB cumulative compressed install-time download limit; above 200 MB can trigger a non-blocking mobile-data warning. The 200 MB ceiling can remain as a stricter Director X budget, but its comment is inaccurate. The local `verify_release_artifacts.py` checks APKs; normal CI runs only its self-test, and the AAB job has no `bundletool get-size total` report.

Tracked: [#22](https://github.com/AssayFlux/Director-X/issues/22). Official guidance: [AAB FAQ](https://developer.android.com/guide/app-bundle/faq) · [Play app size limits](https://support.google.com/googleplay/android-developer/answer/9859372).

## 7. Privacy, Data Safety and permissions declarations

`docs/play-data-safety.md` remains an engineering worksheet only. `docs/privacy-policy.md` remains a draft and must not be published as verified until exact release behavior is checked.

Required before submission:
- Capture network traffic on the exact release build for clean launch, editing, import/export, model downloads, diagnostics, metrics consent off/on, update checks and any configured provider.
- Reconcile all SDKs and third-party native code, declared permissions, endpoints, purposes, sharing recipients, retention and deletion.
- Verify microphone permission is requested only at the user-invoked recording flow and that permission denial/revocation is handled.
- Publish a stable, public, worldwide-accessible HTTPS privacy policy and link it in the app and Play Console.
- Complete the Play Data Safety form from observed release behavior, including third-party SDK collection.
- Complete content rating, target audience, ads declaration, app access, and any sensitive-permission or special-feature declarations.
- If the app has no account system, state that accurately; if account creation is added, implement Play-compliant account deletion.

Official guidance:
- [Google Play target API policy](https://support.google.com/googleplay/android-developer/answer/11926878)
- [Google Play User Data and privacy policy](https://support.google.com/googleplay/android-developer/answer/10144311)
- [Google Play Data Safety form](https://support.google.com/googleplay/android-developer/answer/10787469)
- [16 KB page-size support](https://developer.android.com/guide/practices/page-sizes)
- [Android mediaProcessing FGS timeout](https://developer.android.com/develop/background-work/services/fgs/timeout)

## 8. Signing, AAB SHA-256 and artifact record

Positive control: `app/build.gradle.kts` registers `verifyReleaseSigningIdentity`, reads `app/release-signing-identity.json`, verifies the keystore certificate SHA-256 and fails release builds if the resolved signer differs. There is no debug-key fallback.

However, run 48985898987 skipped the signed AAB job. It produced no signed AAB or AAB SHA-256 evidence. The workflow's existing AAB checksum command remains unchanged: `sha256sum "${bundles[0]}" | tee app/build/outputs/bundle/release/SHA256SUMS`. It is separate from the native FFmpeg AAR SHA-256 and runs only when the optional AAB job executes.

The owner previously supplied an AAB SHA-256/build procedure in the conversation; the repository's current `sha256sum` step was preserved unchanged in this audit. The exact supplied value/procedure was not present in the repository files or the skipped AAB job artifacts available to this audit. **Do not replace, regenerate or invent that owner-supplied value.** Record the exact AAB SHA-256 alongside the exact AAB filename, source SHA, versionCode/versionName, workflow run, signing certificate fingerprint and build time when the owner-provided artifact is available. A checksum verifies byte identity, not that the bundle is safe, signed by the expected key, or Play-ready.

## 9. Licensing and commercial readiness

- Root `LICENSE` still contains owner/legal placeholders. Do not fill them with invented entity or jurisdiction details.
- FFmpegKitNext/FFmpeg is recorded as LGPL-3.0-or-later; verify exact binary/component licenses, corresponding source and source-offer obligations.
- Review model rights individually, especially Qualcomm LaMa metadata marked `other`, and all fonts, media assets, voices, icons, store listing images and contributor submissions.
- Runtime notices are generated from the resolved release runtime classpath plus native lock. Review the exact generated notice report from the release build and verify that the app's in-app OSS notices are complete.
- Obtain qualified legal review and record owner approval privately.

## 10. Billing and monetization

Production Play Billing integration, trusted purchase-token verification, lifecycle handling and durable entitlement verification are not established in the current release evidence. If paid tiers or in-app purchases are offered, this is a blocker. If the first Play release is free-only, ensure purchase/upgrade UI and claims are disabled or accurately disclosed and test that no client-only entitlement unlocks paid features.

## 11. Release gate and required sequence

1. Resolve issues #12–#20, or record an owner-approved reason with evidence for any item intentionally not applicable.
2. Fix API 35/37 accessibility and functional failures; rerun all suites on the same immutable candidate SHA.
3. Enable branch protection/rulesets and protected signing environment; isolate signing secrets.
4. Build the exact release AAB; validate signature, bundle contents, ABI delivery, 16 KB alignment and bundle-derived APK installation.
5. Run release-variant smoke/instrumentation and real-device acceptance (import, save/reopen, archive, undo/redo, export, interruption, thermal, memory and network).
6. Verify upstream native provenance, generate SBOM/notices and review dependency advisories.
7. Finalize privacy policy/Data Safety, Play Console declarations, licensing, app listing, version history, signing identity and monetization model.
8. Upload to internal testing, resolve pre-launch report findings, then obtain explicit owner approval for staged rollout.

**Decision remains NO-GO.** A successful QA APK, green JVM suite or checksum alone does not satisfy these gates.


## 11. Follow-up audit — 13 December 2026

This addendum preserves the 12 December Alpha audit as a historical baseline and records the first fix-branch verification. The candidate is PR #28, branch `fix/api35-compose-accessibility-2026-12-13-final`; it remains a draft and is not merged.

### 11.1 CI evidence: run 48998276140

| Gate | Result | Evidence / interpretation |
|---|---|---|
| JVM unit tests | PASS | Full suite passed; the tracked Markdown allowlist failure is resolved. |
| QA APK build and native alignment | PASS | QA artifacts built and configured native alignment checks passed. |
| Repository, supply-chain, advisory, lint and release-policy checks | PASS | All corresponding jobs passed. |
| CodeQL Java/Kotlin and Python | PASS | Both analyses passed. |
| API 35 instrumentation | FAIL | 57 tests, 6 failures remain. |
| API 37 managed-device acceptance | BLOCKED before tests | Clean runner failed resolving Compose compiler plugin marker 2.4.10; no JUnit test results were produced. Track in issue #24. |
| Optional signed Play AAB | SKIPPED | No signed release artifact was produced. |

API 35's remaining failures are: three smoke/accessibility tests; trim-edge gesture failing while the undo-history panel is being closed; keyframe editor open failing to expose its curve canvas after a 30-second wait; and import/edit acceptance failing to expose the Trim tool action after the editor has opened. The import failure is not an initial editor-navigation timeout.

The trim-edge log also records Media3 `ExoTimeoutException: Player release timed out` while rebuilding the timeline after trim. Treat this as a production playback-lifecycle lead, not merely a Compose synchronization issue. This is now separately tracked as [issue #25](https://github.com/AssayFlux/Director-X/issues/25). Trace player ownership/release ordering and ensure timeline edits do not synchronously wait on a wedged codec/player thread.

### 11.2 Accessibility interpretation and new mitigation

The toolbar's Compose clickable nodes are declared at 48dp, but the API 35 validator measured 22dp bounds for Fit, Zoom In, Split and More during the pseudo-locale/export-sheet scenario. The evidence indicates the controls were partially obscured by the modal Export sheet while their background semantics remained exposed. PR #28 now clears the underlying editor content's semantics while a modal editor panel is open, leaving the modal panel's controls available. This is the correct modal accessibility model; the 48dp threshold remains unchanged. The change has not yet been verified by a subsequent API 35 run.

The Add Media target measured 62dp in the captured API 35 failure output after the intrinsic padding adjustment. This is encouraging but does not close issue #13; all screens, locales and font scales must pass.

### 11.3 API 37 clean-runner dependency failure

The API 37 job stopped during Gradle plugin resolution for `org.jetbrains.kotlin.plugin.compose:org.jetbrains.kotlin.plugin.compose.gradle.plugin:2.4.10`. The API 35 and QA build jobs had a warm cache, so their success does not prove clean resolution. PR #28 adds a plugin-management resolution mapping directly to `org.jetbrains.kotlin:compose-compiler-gradle-plugin:<requested version>`, which is published in Maven Central. Issue #24 remains open until the managed-device suite actually executes on a clean cache and emits test results. Prior API 37 runtime failures from run 48985898987 remain unverified by this run.

### 11.4 Acceptance decision

**NO-GO.** JVM and static/build checks are green, but API 35 runtime/accessibility acceptance remains red, API 37 runtime acceptance has not yet executed on the updated candidate, and the signed AAB job was skipped. Keep PR #28 in draft and do not merge or publish. Closure requires a fresh CI run on the final PR head, API 35/37 test results with all required touch targets at least 48dp, successful keyframe/undo/import flows, and separate release-owner sign-off for signing, privacy, legal, Play Console and AAB verification.


### 11.5 Large-text preview sizing defect found after run 49043584235 started

The prior API 37 logcat has explicit preview transport target failures: 39dp at 300% phone scale and 10dp at 200% desktop scale. The controls request 48dp; the clipping originates in `editorPreviewModifier` scrollable mode, where `.height(scrollableHeight)` is followed by `.heightIn(min = previewMinHeight)`. If the measured minimum is larger, the child overflows the fixed slot and the parent clips its controls. PR #28 now uses the larger of the two heights and adds a 460dp-vs-380dp layout contract test. This fix was added after acceptance run 49043584235 began and is not verified by that run; a fresh clean API 35/API 37 run is mandatory.


### 11.6 API 37 H.264 decoder test-surface failure

The prior API 37 logcat identifies `c2.goldfish.h264.decoder` failing `queueInputBuffer()` while `PreviewCompositionPlayerTest.trimmedAndExtendedCompositionsDecodeTheirBoundaryFrames` rendered to an `ImageReader` surface. Issue #27 records the evidence. PR #28 switches the test output to a `SurfaceTexture`-backed `Surface` and uses `PixelCopy`, matching the sibling test's working surface path while retaining the expected boundary-color assertions. This mitigation is unverified until API 37 completes the test successfully.


## 12. Follow-up CI run 49043584235 — 13 December 2026

This run executed against an earlier candidate head before the final changes now in draft PR #28. JVM tests, QA APK/native alignment, repository/supply-chain/lint/release-policy checks and both CodeQL analyses passed. API 35 and API 37 instrumentation both stopped at `compileQaAndroidTestKotlin` because the QA test source lacked the `performScrollToNode` import. No device tests executed, so this run does not verify accessibility, gestures, keyframes, import, preview decoding or runtime stability. The missing import is corrected in PR #28.

The API 37 clean-runner Compose plugin resolution succeeded and its managed-device QA command started, confirming the dependency-resolution mitigation; test compilation then stopped the job before JUnit. The optional signed AAB job was skipped. The final candidate also includes the large-text preview sizing correction and the SurfaceTexture/PixelCopy decoder-test adjustment; all require fresh device CI. **NO-GO remains in force.**


### 11.7 Export quick-preset chip targets

The API 37 `projectEditorExportAndSettingsSurfacesOpen` accessibility log identified two 30dp targets in the Export quick-preset row. They were Material3 `FilterChip` clickable semantics nodes; the outer `heightIn(min = 48.dp)` did not enlarge the reported click bounds. PR #28 replaces those chips with explicit 48dp-minimum clickable `Surface` controls, preserving selected state and actions. This fix was committed after run 49044445298 began and is not covered by that run; fresh API 37 accessibility verification is required.

### 11.8 API 35/API 37 touch-target and compact tool-rail correction — 13 December 2026

The API 35 pseudo-locale report measured the timeline action targets at 18dp and Add Media at 47dp. The API 37 large-text matrix also found undersized clickable bounds. A source audit found the bottom tab's `selectable` modifier was applied before its minimum dimensions, allowing Compose to expose the intrinsic icon/label bounds rather than the visual tab bounds. The correction in PR #31 applies minimum width/height before `selectable`. The Add Media primary button similarly applies its minimum size before the content-description semantics node.

The API 35 Trim/Keyframes action timeouts also had a deterministic UI cause: selecting the Trim tool alone marked the preview critical and locked the bottom tool rail, so the Edit/More action list was unavailable. PR #31 changes the lock to apply only during an active timeline gesture or while a preview-critical panel/effect is open, and adds a policy regression test.

These changes retain the 48dp threshold and accessibility checks. They require fresh API 35/API 37 device verification; they are not closed based on source inspection alone.

### 11.9 Fresh API 35/API 37 run and consolidated remediation candidate — 13 December 2026

Release Acceptance run [49068879751](https://github.com/AssayFlux/Director-X/actions/runs/49068879751) reached both device suites. JVM unit tests, QA APK build/native alignment, and CodeQL passed. API 35 failed 6/57 tests; API 37 failed 10/63 with one separate emulator assumption. API 35 still reports 22dp-high timeline toolbar targets. API 37 reports 42dp-wide targets and zero-bounds clickable tool tabs/actions under large font scales. Its batch export test completed both outputs but persisted only one of the two expected history rows.

The batch-history failure is consistent with concurrent asynchronous read-modify-write operations in recordExportHistory; the candidate serializes the history append/remove and StateFlow publication with a dedicated mutex. The zero-bounds reports show that invisibleToUser() alone leaves OnClick semantics attached to off-screen tabs/actions; the candidate exposes click semantics only when the complete action is visible. Compact editor content now scrolls rather than constraining timeline actions, and gesture QA scrolls tabs/panel close actions into view before tapping.

The API 37 preview boundary-frame test's log shows the managed c2.goldfish.h264.decoder failing while queuing codec configuration (queueCSDInputBuffer, error 14). The existing runner classifies this as an emulator assumption; this is not counted as a product pass and still needs physical-device decode evidence. The repository-quality job also failed to resolve the published Kotlin Compose compiler plugin 2.4.10 on the hosted runner; that is a dependency-resolution failure, not a source compilation diagnostic.

PR #37 contains the consolidated candidate. Its new device acceptance is pending; none of these findings are closed based on source edits alone. Release remains NO-GO until the full API 35/API 37/JVM matrix and release-owner gates have passing evidence.

PR #37 verification note: the first PR-open workflows ran against the earlier head 1478a0620625c67a7c45657928ad0228887fef24 and stopped at QA test compilation because three new performScrollTo calls lacked imports. Those imports are now present on the current candidate head 5303f12dd8ddd41928193a2af3f883c4f494bf2c. The old run is not runtime-test evidence for the final candidate; a fresh run against the current head is required. The export batch wait now joins a chained history-write job before advancing to the next item; QA can scroll lazy tool tabs to the requested tag before tapping.
