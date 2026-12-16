> **Historical snapshot — 13 Dec 2026:** This report preserves the evidence and conclusions available on its original assessment date. Its old source SHAs and CI run links are not current Alpha status. For the live 16 Dec 2026 integration/CI/release state, use [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md). Do not rewrite historical pass/fail observations as current results.

# Director X — First Release Readiness and Next-Version Backlog

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Assessment date:** 2026-12-13  
**Release branch:** `Alpha`  
**Package:** `com.directorx.editor`  
**Current reviewed source:** `143b70c63f7b8d63f690c5053d9f71bc98d8e26f` (followed by the current Alpha head; verify the exact head before producing a release)

## Release decision

Director X is a functioning Android editor with a QA APK build and JVM suite that passed in workflow run [49096184009](https://github.com/AssayFlux/Director-X/actions/runs/49096184009). That is useful evidence, but it is **not a signed production AAB verification**.

Do not treat the repository's open issue count as a Play Console publication prohibition. The issues below are intentionally retained as an engineering backlog for the next version. They are not being closed or described as fixed. A first public release can proceed once the actual release artifact, signing identity, store declarations, and any monetization integration have been checked. Play Console's own submission review remains authoritative.

### Verified in run 49096184009

- JVM unit-test job: **passed**.
- QA APK assembly and packaged native-library verification: **passed**.
- Static/supply-chain job: policy checks and macrobenchmark instrumentation compilation passed; lint was still running at the time of this report.
- API 35 instrumentation: did **not** run because the instrumentation Kotlin source failed compilation.
- API 37 managed-device suite: did **not** run because the same instrumentation source compilation failure prevented test compilation.

The compile failure was two PixelCopy callback arguments passing a `HandlerThread` where Android requires a `Handler`. The two call sites were corrected in commit `143b70c63f7b8d63f690c5053d9f71bc98d8e26f` by passing `Handler(imageThread.looper)`. The next workflow must confirm this correction compiles and that both device suites actually execute.

Latest known workflow for the then-current Alpha head: [49096450544](https://github.com/AssayFlux/Director-X/actions/runs/49096450544). Check its final status before cutting a release.

## Work completed in the current preparation pass

- Resizable editor preview/options boundary and shared boundary preference across editing panels.
- Timeline constrained-height policy raised to protect toolbar touch targets.
- Preview boundary-frame instrumentation moved to a SurfaceTexture/PixelCopy capture path; API 37 test waiver removed.
- JVM incoming-intent source-boundary helper placement corrected.
- APK size-budget checker self-test corrected.
- Branding migration fallbacks added for legacy database/settings storage; old data is retained if migration fails.
- Remaining temporary-workspace prefixes in the reviewed paths renamed to Director X.
- CI split into JVM, QA APK/native verification, API 35 instrumentation, API 37 managed-device acceptance, and static/supply-chain gates.

These are implementation changes, not blanket proof that every corresponding runtime edge case has passed on a physical device.

## Next-version issues — deliberately open

The following 13 GitHub issues are retained as actionable follow-up work. Do not close them until their stated acceptance evidence is produced.

| Issue | Area | Next-version work / release note |
|---|---|---|
| [#12](https://github.com/AssayFlux/Director-X/issues/12) | Release signing security | Restrict signed release builds to approved refs, protect signing secrets, and record artifact/source identity. Do not expose a private keystore in the repository. |
| [#13](https://github.com/AssayFlux/Director-X/issues/13) | Accessibility | Complete 48dp touch-target verification for timeline/editor surfaces across API 35/37, RTL, high contrast, and large font scales. The latest timeline height change still needs fresh device evidence. |
| [#14](https://github.com/AssayFlux/Director-X/issues/14) | Recovery/autosave | Enforce matching writer/reader byte limits, preserve last-good recovery data, and measure aggregate Android Auto Backup payload budget. |
| [#15](https://github.com/AssayFlux/Director-X/issues/15) | Export cancellation | Make transformer shutdown non-blocking to UI callers and prove output ownership/cleanup ordering under delayed shutdown. |
| [#16](https://github.com/AssayFlux/Director-X/issues/16) | Keyframe editor | Verify repeat open/drag/close state transitions and exactly one undo transaction on API 35 and 37. API 35 drag coverage previously passed in a separate completed run, but full cross-API lifecycle acceptance remains open. |
| [#17](https://github.com/AssayFlux/Director-X/issues/17) | Trim/import QA | Resolve API 35/37 trim-history and import/edit/relaunch instrumentation timeouts with state-based synchronization and repeatable device tests. |
| [#18](https://github.com/AssayFlux/Director-X/issues/18) | AAB/16 KB | Validate the exact signed production AAB, bundle-derived APK splits, ELF/ZIP alignment, installation and startup on 16 KB and standard-page devices. |
| [#19](https://github.com/AssayFlux/Director-X/issues/19) | Native provenance | Independently authenticate the upstream FFmpeg build run and artifact attestation; local checksum matching alone is not upstream provenance. |
| [#20](https://github.com/AssayFlux/Director-X/issues/20) | Share/import durability | Persist incoming share work idempotently across Activity/process death and prove exactly-once import behavior. |
| [#22](https://github.com/AssayFlux/Director-X/issues/22) | Bundle size | Generate device-specific compressed download-size reports from the exact release AAB; describe 200 MB as an internal budget, not the current Play hard limit. |
| [#24](https://github.com/AssayFlux/Director-X/issues/24) | API 37 CI | Keep the clean-runner Compose plugin resolution regression covered; verify a clean-cache API 37 run end-to-end. |
| [#25](https://github.com/AssayFlux/Director-X/issues/25) | Preview responsiveness | Investigate Media3 composition replacement/release timeouts during trim; preserve committed edits and responsive UI. |
| [#27](https://github.com/AssayFlux/Director-X/issues/27) | API 37 preview test | Verify the SurfaceTexture/PixelCopy trim-boundary test on API 37 without suppressing decoder failures. |

### Which are publication gates?

- **Play policy / store submission gates:** declarations, target API compliance, privacy/data safety, content rating, app access instructions, listing assets, signed upload, and any required account testing. These are checked by Play Console.
- **Release engineering gates recommended before public production:** produce and verify the exact signed AAB, confirm the correct upload key, run install/startup smoke tests, and retain artifact checksums. Issues #12 and #18 are especially relevant here.
- **Engineering backlog for a later app update:** #13–17, #19–20, #22, #24–25, #27. They remain important quality/reliability work, but an open GitHub issue does not automatically block Play Console submission. Do not knowingly ship a reproducible data-loss, security, or severe accessibility defect simply because Play Console permits upload.

## Monetization status

A Google Play developer account and a Play Integrity/developer certificate are not a payment integration. A certificate is for app identity/signing verification; it does not configure purchases or receive payments.

The original audit snapshot found no BillingClient. A subsequent 13 Dec 2026 implementation added the Play Billing 9.2.1 client, anonymous Firebase identity/App Check, server-side `subscriptionsv2.get` verification, acknowledgement, restore/re-query, RTDN processing, plan replacement, and administrator secret-code source flows. **This source integration is not yet production-verified or live:** Firebase has not been deployed/configured, Play Console products and RTDN are not evidenced, and real license-tester purchase/renewal/cancellation/refund tests have not passed. Do not sell Plus/Pro until those gates are complete. If the intended model is a one-time paid download instead, set the app's price in Play Console; that is different from in-app Pro/Plus upgrades.

## Play Console release checklist

1. Confirm the app record/package is `com.directorx.editor`; never change package name for this release.
2. Choose Play App Signing and upload a production-signed AAB using the correct private **upload keystore**. A public `.der` certificate/fingerprint cannot sign an AAB.
3. Confirm the upload certificate fingerprint matches the upload key registered in Play Console. Keep the private keystore and passwords outside GitHub/source control.
4. Increment `versionCode` for every uploaded build. Current app configuration shows `versionCode = 1` and `versionName = "v0.1.0"`; verify the actual release candidate.
5. Complete store listing: app name, short/full descriptions, icon, phone screenshots, feature graphic, support email, and privacy policy URL.
6. Complete App content: privacy/data safety, ads declaration, app access, content rating, target audience, permissions/declarations and any applicable financial/health/government declarations.
7. Complete account identity and package registration checks shown in Play Console.
8. Start with internal testing. If this is a personal developer account created after 2023-11-13, complete the required closed test (at least 12 opted-in testers continuously for 14 days) and apply for production access. Organization accounts are not subject to that specific personal-account rule.
9. Upload the AAB to the appropriate track, resolve all Play Console errors, review warnings, and roll out when ready.
10. For in-app subscriptions/one-time digital Pro features, separately complete Billing integration and product setup before advertising paid features as purchasable.

## Required owner-supplied release inputs

- The actual upload keystore file (not the public DER certificate), alias, and passwords, stored securely.
- Confirmation whether the Play Console app-signing key is Google-managed or an existing key, and the registered upload certificate SHA-256.
- Store listing artwork, descriptions, support contact, and public privacy-policy URL.
- Confirmation of monetization model: paid download, one-time in-app Pro unlock, or recurring subscription.
- If the Play Console account is personal and newly created, the closed-testing tester cohort and 14-day test completion.

**Release status at this report:** QA APK and JVM gate passed on run 49096184009; API 35/API 37 instrumentation did not execute due the subsequently corrected test-source compile error. A production-signed AAB, actual Play signing match, AAB-derived 16 KB/device-size verification, and in-app Billing are not yet evidenced. This document intentionally does not call the release fully verified or monetization-ready.


## 13 December 2026 — monetization implementation follow-up

The Alpha source now includes an Android membership screen and BillingClient repository, anonymous Firebase initialization from owner-supplied Gradle properties, release Play Integrity App Check, a Firebase Functions/Firestore backend, subscription-token verification and acknowledgement, RTDN re-query, account restoration, server-time/monotonic expiry, and administrator-issued single-device secret codes.

This is an implementation update, not a release approval. Firebase project deployment, Play Console product/base-plan creation, Android Publisher service-account permissions, RTDN topic/IAM, App Check registration, license-tester lifecycle tests, and complete feature-gate audit remain outstanding. The existing API35/API37, signing and AAB gates remain independent.
