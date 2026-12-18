# Deferred Release Work — Current Gates

**Updated:** 18 December 2026  
**Integration branch:** `Alpha`  
**Audited source baseline:** `06ed7835a661910e31d79e44b49d433be66dc2fe`  
**Decision:** **NO-GO**

This is the owner/deployment acceptance checklist for the current Alpha baseline. See [Current project baseline](CURRENT_PROJECT_BASELINE.md), [Repository audit](REPOSITORY_AUDIT_2026-12-18.md), and [Implementation master plan](IMPLEMENTATION_MASTER_PLAN.md). Historical reports retain their original evidence and are not current status.

## 1. CI and source acceptance

- [ ] Diagnose JVM unit-test failures from run [50033695730](https://github.com/AssayFlux/Director-X/actions/runs/50033695730).
- [ ] Diagnose API 35, API 36 and API 37 instrumentation failures independently.
- [ ] Inspect the native promotion provenance guard's exact failing output; the missing `actions: read` permission is a hypothesis until proven.
- [ ] Fix scanner enforcement and pin manual audit checkout to the dispatch SHA.
- [ ] Run the complete mandatory CI matrix on one exact candidate SHA; retain test reports and artifacts.
- [ ] Do not disable, filter, skip or weaken acceptance tests to obtain a green result.

## 2. Product and device acceptance

- [ ] Complete timeline workspace resizing, lock/persistence and adaptive preview acceptance.
- [ ] Complete requested branding asset placement and wordmark-only watermark verification.
- [ ] Verify AAB native debug-symbol packaging and retain matching symbol artifacts.
- [ ] Test media import, project save/reopen, relink, preview, timeline editing, undo/redo, export and cancellation.
- [ ] Test process death, Activity recreation, storage exhaustion, codec recovery and large media.
- [ ] Validate enabled AI model integrity, cancellation, offline behavior, preview/export parity and physical-device performance.

## 3. Backend and billing deployment

- [ ] Deploy Firebase Functions, Firestore rules/indexes, Auth and App Check to the intended production project.
- [ ] Configure Play Console subscription products, base plans, prices, service-account IAM and RTDN Pub/Sub.
- [ ] Run Play license-tester lifecycle cases: pending, active, grace, canceled, paused/on-hold, expired, revoked, refunded, restore, reinstall, process death, account/device change and offline states.
- [ ] Verify server-authoritative entitlements at UI, direct engine, imported-project, preview, export and background-work boundaries.
- [ ] Keep paid features fail-closed until live verification is complete.

## 4. Privacy, legal and release-owner gates

These are owner-controlled acceptance items, not tasks that can be inferred or completed from source inspection alone. Refer to the separately maintained privacy, Data Safety, licence/legal and signing records; those protected records are not modified by this documentation cleanup.

- [ ] Reconcile exact release manifest, SDK inventory, permissions and observed network traffic with privacy/Data Safety declarations.
- [ ] Verify account deletion and retention behavior against the deployed backend.
- [ ] Complete store listing, content rating, target audience, ads, app access and permissions declarations.
- [ ] Confirm release version history, signed AAB identity, checksum, bundle-derived split alignment and device installability using the approved release procedure.
- [ ] Complete required third-party/native/model rights review and source-offer obligations with owner/legal approval.
- [ ] Complete internal-track testing, Play pre-launch report review and staged rollout approval.

## 5. Release decision

**NO-GO until every applicable gate is evidenced on the exact candidate or explicitly marked not applicable with owner approval.** A successful AAB packaging workflow, source implementation, Firebase-only check, pending job or historical green run does not authorize publication or paid-feature activation.
