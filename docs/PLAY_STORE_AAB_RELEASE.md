# Google Play AAB release workflow

The workflow at `.github/workflows/android-release-aab.yml` is manual-dispatch-only. It builds and signs an Android App Bundle; it does not upload to Play Console, complete declarations or publish a release.

## Current status — 11 December 2026

**Do not use Alpha as a Play release candidate yet.**

- Audited Alpha source: `0cbe4b1448162e781354c694e4c55e2feb7dbaf3`.
- The latest source changes add missing `SelectAll` / mirrored `VolumeOff` imports and correct the custom-canvas validation helper's range message. QA compilation is awaiting confirmation from [Android full verification #48788433323](https://github.com/AssayFlux/Director-X/actions/runs/48788433323).
- [Code quality #48788433304](https://github.com/AssayFlux/Director-X/actions/runs/48788433304) was pending at the audit snapshot.
- Push-created AAB workflow runs, including [#48788431245](https://github.com/AssayFlux/Director-X/actions/runs/48788431245), have no jobs because this workflow only declares `workflow_dispatch`. Their failure conclusion is not evidence that Gradle or signing failed; no AAB build was executed.
- No signed release AAB and SHA-256 from the audited source have been verified.
- JVM, API 35 instrumentation/Room migration and API 37 managed-device suites are explicitly deferred by the product owner for this work phase. They are skipped, not passed, and remain separate release acceptance considerations.

## Signing setup

The workflow expects these GitHub Actions secrets:

| Secret | Purpose |
|---|---|
| `DIRECTORX_KEYSTORE_BASE64` | Base64-encoded PKCS#12 upload keystore |
| `DIRECTORX_STORE_PASSWORD` | Keystore password |
| `DIRECTORX_KEY_ALIAS` | Upload-key alias |
| `DIRECTORX_KEY_PASSWORD` | Private-key password |

Never commit keystore files, passwords, tokens or private signing material. Keep an encrypted backup and recovery procedure outside GitHub. Compare the actual certificate fingerprint with the upload certificate in Play Console and the repository's pinned release identity. Do not generate a replacement key without understanding Play App Signing and update continuity.

## Build procedure

1. Select an immutable, reviewed Alpha commit.
2. Confirm the application ID remains `com.directorx.editor`.
3. Confirm the version code is greater than every version code already uploaded to every Play track.
4. Confirm the expected Play upload certificate and all four signing secrets are available.
5. Run the in-scope CI checks on that same SHA; the three owner-deferred test suites are explicitly excluded from this phase and must not be reported as passed.
6. Use **Actions → Android Play Store AAB → Run workflow** and supply the exact reviewed SHA in `release_ref`.
7. Confirm the job actually starts and completes; do not interpret a push-created zero-job run as an AAB build.
8. Verify exactly one AAB was produced, inspect its signature/certificate and bundle contents, and retain its SHA-256.
9. Preserve workflow run URL, source SHA, artifact SHA-256, signing certificate, version values, SBOM, native alignment and license notices in the private release record.

## Before uploading to Play Console

- Inspect the release merged manifest and resolved runtime SDK inventory.
- Complete privacy policy and Data Safety reconciliation against observed release-build network behavior.
- Complete content rating, target audience, ads, app access and permissions declarations.
- Confirm store listing assets and claims accurately represent the submitted build.
- Confirm licenses, attribution, native source-offer obligations and model rights.
- If paid tiers are offered, complete and test the full Play Billing lifecycle and premium enforcement. Otherwise ensure the release is genuinely free-only without misleading paid unlocks.
- Upload to internal testing first; test clean install, upgrade, media import, project save/reopen, export, crash/ANR, supported devices and any billing flow.
- Resolve Play pre-launch report and policy issues before staged rollout.

A successful AAB build is only a packaging milestone, not proof of release readiness. See [Google Play Release Master Checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md).
