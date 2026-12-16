# Director X — Audit Issue Register

**Updated:** 16 December 2026  
**Current work branch:** `Beta` (Alpha unchanged)  
**Live task status:** [Beta completion and verification status](BETA_COMPLETION_STATUS_2026-12-16.md)  
**Status:** Active engineering/release register. The current source and CI audit is [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md).

## Historical Stage 1 blocker — corrected in Alpha

The incoming-media callback mismatch was corrected by PR #54 on Alpha. Do not track it as a current open compile failure. The current Beta CI issue is separate: run #1302 found six instrumentation fixtures missing the new `videoMattingEngine` constructor argument; those fixtures have been updated on Beta. See the live Beta status for exact-head rerun evidence.

## Newly confirmed integration blocker

| Finding | Evidence | Required correction |
|---|---|---|
| Beta instrumentation fixtures omitted the new matting engine dependency | Run [#1302](https://github.com/AssayFlux/Director-X/actions/runs/49797390823) identified six `No value passed for parameter 'videoMattingEngine'` compile errors | Six affected fixtures were updated on Beta; verify the next exact-head run before closure |
| README omitted Android 17 audio hardening smoke-test terms | Static/supply-chain log for run #1302 listed missing README terms | Required smoke-test section added; verify the next exact-head static check |

## Open engineering findings

The historical issue IDs below remain the tracked repository backlog. Their current GitHub state must be checked before closing; this register does not assume that a code change alone resolves an issue.

| Issue | Area | Required evidence |
|---|---|---|
| [#12](https://github.com/AssayFlux/Director-X/issues/12) | Release signing security | Protected release refs, least-privilege signing workflow, secure secrets and signed artifact identity |
| [#13](https://github.com/AssayFlux/Director-X/issues/13) | Accessibility | 48dp touch-target and navigation acceptance across constrained layouts, RTL and font scaling |
| [#14](https://github.com/AssayFlux/Director-X/issues/14) | Autosave/backup | Writer/reader size limits, last-good recovery and measured backup budget |
| [#15](https://github.com/AssayFlux/Director-X/issues/15) | Export cancellation | Non-blocking cancellation and deterministic output cleanup/ownership |
| [#16](https://github.com/AssayFlux/Director-X/issues/16) | Keyframes | Repeat open/drag/close state transitions and one undo transaction |
| [#17](https://github.com/AssayFlux/Director-X/issues/17) | Trim/import/relaunch | Deterministic API35/API37 editing and process-relaunch acceptance |
| [#18](https://github.com/AssayFlux/Director-X/issues/18) | AAB / 16 KB | Validate exact signed AAB and every generated split on 16 KB and standard-page devices |
| [#19](https://github.com/AssayFlux/Director-X/issues/19) | FFmpeg provenance | Independently authenticated upstream workflow run and attestation |
| [#20](https://github.com/AssayFlux/Director-X/issues/20) | Incoming share durability | Exactly-once import across Activity recreation and process death, including retry |
| [#22](https://github.com/AssayFlux/Director-X/issues/22) | Bundle size | Device-specific compressed download-size evidence from the actual AAB |
| [#24](https://github.com/AssayFlux/Director-X/issues/24) | API37 CI | Clean-cache plugin resolution and repeatable managed-device run |
| [#25](https://github.com/AssayFlux/Director-X/issues/25) | Preview responsiveness | Composition replacement/codec release does not stall editing or lose committed changes |
| [#27](https://github.com/AssayFlux/Director-X/issues/27) | Preview boundary test | API37 SurfaceTexture/PixelCopy boundary acceptance without suppressing decoder failures |

## Release-owner gates (not source bugs)

- Configure Alpha branch protection and required status checks.
- Configure and deploy Firebase project, Functions, Firestore rules/indexes, App Check, IAM and RTDN.
- Configure Play Console subscription products/base plans and run license-tester lifecycle.
- Supply secure upload-keystore custody and verify the registered upload certificate.
- Complete privacy/Data Safety declarations from exact release manifest, SDK graph and observed network traffic.
- Resolve root LICENSE placeholders and review third-party/native/model commercial rights.
- Produce and validate a production-signed AAB, checksum, split alignment report and Play internal-track install/update evidence.
- Complete store listing, content rating, audience, app access and any account-specific testing.

## Closure discipline

Close an issue only after the exact acceptance criteria are demonstrated on the current source and, where relevant, on a device or deployed service. Record source SHA, CI run, test/artifact link and reviewer. A PR merge, passing unrelated job or historical green run is not sufficient.
