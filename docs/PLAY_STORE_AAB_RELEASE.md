# Google Play AAB release workflow

The workflow at `.github/workflows/android-release-aab.yml` is manual-dispatch-only. It builds and signs an Android App Bundle; it does not upload to Play Console, complete declarations or publish a release.

## Current status — 11 December 2026

**Do not use Alpha as a Play release candidate yet.**

- Audited Alpha source: `1a9d3ac78e67bcacc840f7acf0ae2b82689e037d`.
- The source fixes add missing `SelectAll` / mirrored `VolumeOff` imports and correct the custom-canvas validation helper's range message. The AAB workflow was also corrected: `runner.temp` is no longer referenced at job-level env, and Python renderers install in a venv.
- [Android full verification #48794239332](https://github.com/AssayFlux/Director-X/actions/runs/48794239332) and [Code quality #48794239375](https://github.com/AssayFlux/Director-X/actions/runs/48794239375) are running on the current source SHA; neither is yet a pass.
- The AAB workflow is manual-dispatch-only. An earlier zero-job run [#48789697563](https://github.com/AssayFlux/Director-X/actions/runs/48789697563) did not execute a build. The invalid job-level runner context and system-Python installation have now been corrected; a manual run against the reviewed SHA is still required.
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
