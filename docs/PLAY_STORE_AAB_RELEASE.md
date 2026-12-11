# Google Play AAB release workflow

The manual workflow at `.github/workflows/android-release-aab.yml` is intended to create a signed Android App Bundle. It does not upload to Play Console, complete declarations or publish a release.

## Current status — 11 December 2026

**Do not use the current Alpha head as a Play release candidate.**

- Alpha: `38cf7530dbbb19e6368a51465d0a00a0db25441a`.
- QA compilation currently fails in `TimelineToolbar.kt` because `Icons.Default.SelectAll` and `Icons.AutoMirrored.Filled.VolumeOff` are unresolved.
- Latest AAB workflow run [48783288080](https://github.com/AssayFlux/Director-X/actions/runs/48783288080) concluded failure. Its job-level failure detail was not available in the audit response; a new run with accessible logs is required to diagnose it.
- No successful signed AAB and SHA-256 from this candidate have been verified.
- Full Android acceptance is not complete; JVM/API 35/API 37 jobs are currently manual-only.

## Signing setup

The workflow expects these GitHub Actions secrets:

| Secret | Purpose |
|---|---|
| `DIRECTORX_KEYSTORE_BASE64` | Base64-encoded PKCS#12 upload keystore |
| `DIRECTORX_STORE_PASSWORD` | Keystore password |
| `DIRECTORX_KEY_ALIAS` | Upload-key alias |
| `DIRECTORX_KEY_PASSWORD` | Private-key password |

Never commit keystore files, passwords, tokens or private signing material. Keep an encrypted backup and recovery procedure outside GitHub. Compare the actual certificate fingerprint with the upload certificate in Play Console and the repository's pinned release identity. Do not generate a replacement key without understanding Play App Signing and update continuity.

## Build procedure after blockers are cleared

1. Select an immutable, reviewed Alpha commit.
2. Confirm the application ID remains `com.directorx.editor`.
3. Confirm the version code is greater than every version code already uploaded to every Play track.
4. Confirm the expected Play upload certificate and signing secrets are available.
5. Run the complete Android verification workflow and require all mandatory JVM, API 35, API 37, lint, static, supply-chain and package checks to pass on that same SHA.
6. Run **Android Play Store AAB** manually against that exact commit.
7. Verify exactly one AAB was produced, inspect its signature/certificate and bundle contents, run the repository artifact checks, and retain its SHA-256.
8. Preserve workflow run URL, source SHA, version code/name, signature fingerprints, SBOM, native alignment and license notices in the private release record.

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
