# Director X — Audit Issue Register

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Updated:** 12 December 2026  
**Reviewed branch/SHA:** `Alpha` / `ac334ea02c2fea30d426940ae15043c61dba3143`  
**CI evidence:** [Run 48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987)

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

Ten engineering findings are tracked in GitHub issues #12–#20 and #22.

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
