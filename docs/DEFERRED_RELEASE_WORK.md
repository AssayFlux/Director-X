# Deferred Release Work — Google Play, Billing, Security and Privacy

**Status:** Test suites previously deferred by product-owner direction were re-enabled on 11 Dec 2026 after explicit authorization; this record does not waive publication requirements.  
**Audit update:** 11 December 2026  
**Branch:** Alpha  
**Current release decision:** NO-GO until the applicable gates below are completed.

This document records scope and outstanding acceptance. Deferral is not completion, approval to publish, or permission to weaken existing safeguards/tests. See [Google Play Release Master Checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md).

## Current engineering facts

- Current Alpha: `1a9d3ac78e67bcacc840f7acf0ae2b82689e037d`.
- The missing timeline toolbar icon imports and custom-canvas validation helper message were corrected. The AAB workflow's job-level runner context and system-Python installation were corrected; latest full CI is running.
- The previous Android full verification run `48794239332` did not include the three suites. On 11 Dec 2026 the product owner authorized them; their manual-only conditions have been removed in `.github/workflows/android-full-ci.yml`. Await the new run on the updated Alpha SHA for actual results.
- The AAB workflow is manual-dispatch-only; its invalid job-level runner reference and Python system-install issue were corrected. No signed bundle from this candidate is verified. A manual dispatch against the exact reviewed SHA is required.
- Billing is not production-complete; entitlement state is an in-memory fail-closed projection.
- Privacy worksheet is not a submitted Play Data Safety declaration.
- Root LICENSE still contains legal placeholders.

## Owner-directed test deferrals\n\nThe product owner explicitly deferred JVM unit tests, API 35 instrumentation/Room migration tests, and API 37 managed-device acceptance for this work phase. Do not change or represent these jobs as passing. This deferral does not waive eventual release acceptance.\n\n## 1. Google Play Console and distribution

Deferred owner tasks:
- Confirm developer account ownership, verification, account type and authorized access.
- Confirm application identity `com.directorx.editor` and any existing listing/track history.
- Confirm Play App Signing, app-signing certificate and upload certificate.
- Confirm highest version code uploaded to any track.
- Complete listing, screenshots, content rating, target audience, ads declaration, app access and all policy/permission forms.
- Satisfy any account-specific internal/closed testing requirements shown in Play Console.
- Review pre-launch report, device catalogue, policy warnings, crashes and ANRs.
- Plan staged rollout, monitoring and rollback.

Acceptance evidence: owner-reviewed Console state; monotonic version code; correct upload certificate; completed declarations; internal-track install/update tests; candidate AAB SHA-256 and commit recorded.

## 2. Billing and paid entitlements

Current source state:
- Tier policy types, feature mapping and an in-memory fail-closed entitlement projection exist.
- Production Play Billing integration and trusted purchase-token verification are not established.
- A process restart can return the projection to Free until a verified snapshot is republished.

If Plus/Pro will be sold or unlock features:
- Define product IDs, subscriptions/base plans/offers and tier mapping.
- Integrate supported Play Billing client, acknowledgement and restore/re-query.
- Verify purchase tokens using a trusted verification design.
- Handle pending, active, grace, canceled, expired, revoked, refunded, chargeback, offline, reinstall, process-death and account/device-change states.
- Enforce at UI, direct engine, imported project, preview, export and background-work boundaries.
- Test with Play license testers and backend event replay/idempotency.

Until complete, do not represent Plus/Pro as purchasable or production-activated. If first release is free-only, remove/disable misleading purchase and unlock paths in the release variant and document the free feature set accurately.

## 3. Security

Outstanding:
- Release threat model and attack-surface review.
- Verify signing key provenance, custody, backup and recovery.
- Adversarial ZIP/archive, XML, JSON, media parser, URI, deep-link, exported-component and backup/restore tests.
- Reconcile permissions and exported components in release merged manifest.
- Review network endpoints, TLS/redirects, logs and diagnostic bundles.
- Review dependency/native binary advisories, SBOM, provenance and exact release artifact.
- Enforce branch protection and release workflow permissions.

Existing checks must remain. Do not suppress or downgrade CI tests merely to make the workflow green.

## 4. Privacy and Data Safety

Outstanding:
- Reconcile source data inventory with exact release merged manifest and resolved SDK graph.
- Capture device traffic for clean install, editing, model download, diagnostics, metrics consent off/on, update check and configured providers.
- Verify retention, deletion, opt-in/out and any provider sharing.
- Publish a reachable, accurate privacy-policy URL.
- Complete Play Data Safety and relevant SDK/provider declarations from observed behavior.
- Confirm account deletion answers accurately; do not invent an account system.

The current `docs/play-data-safety.md` is an engineering worksheet only.

## 5. Licensing and intellectual property

Outstanding:
- Replace legal placeholders in root LICENSE only after owner/legal approval.
- Confirm ownership/permissions for original and inherited code, branding, assets, fonts, audio, model and voice files.
- Preserve ClearCut MIT notices for inherited portions.
- Reconcile generated runtime notices and exact release dependency inventory.
- Review FFmpegKitNext/FFmpeg LGPL source and source-offer obligations, DeepFilterNet and each model license.
- Obtain qualified legal review of commercial distribution rights.

## 6. Re-entry and completion record

For every workstream, record owner, source commit, candidate artifact, test method, evidence URL, completion date and reviewer. Keep credentials, keystores, private legal records and account data in secure private storage, never this public repository.

**Deferral boundary:** Engineering work may continue on Alpha, but no Play release, paid-access claim or privacy/security/legal completion may be inferred from this deferral record.
